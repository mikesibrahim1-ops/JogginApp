import CoreLocation
import CoreMotion
import Foundation

/// Records one activity: GPS through PointFilter, barometer heights, moving time,
/// and the voice coach's kilometre cues. Keeps going with the screen off.
@MainActor
final class RunTracker: NSObject, ObservableObject, CLLocationManagerDelegate {
    enum State { case idle, running, paused }

    @Published private(set) var state: State = .idle
    @Published private(set) var points: [Point] = []
    @Published private(set) var distanceM = 0.0
    @Published private(set) var elapsedSec: Int64 = 0
    @Published private(set) var climbM: Float = 0
    /// Steps while recording (paused time left out), from the phone's pedometer.
    @Published private(set) var steps = 0
    @Published private(set) var authorization: CLAuthorizationStatus = .notDetermined
    @Published private(set) var lastLocation: CLLocation?
    @Published var mode: ActivityMode = .walk
    /// Ahead (negative) or behind (positive) the best earlier activity on the same route,
    /// checked at each whole kilometre; nil when this isn't a repeat (RouteStatusBus on Android).
    @Published private(set) var routeDeltaSec: Int64?

    var voiceOn = false
    var language: AppLanguage = .english

    private let manager = CLLocationManager()
    private let altimeter = CMAltimeter()
    private let pedometer = CMPedometer()
    /// Steps from earlier stretches, before the last pause.
    private var bankedSteps = 0
    /// Steps in the stretch since the last start or resume.
    private var stretchSteps = 0
    /// Bumped at each pause, so a late pedometer reading from an old stretch is ignored.
    private var stretch = 0
    private let coach = VoiceCoach()
    private var filter = PointFilter()
    private var baroAlt: Double?          // metres relative to the start, from the barometer
    private var activeSince: Date?
    private var banked: TimeInterval = 0   // moving time before the last pause
    private var lastSplitSec: Int64 = 0
    private var maxSpeed: Float = 0
    private var minSpeed: Float = .greatestFiniteMagnitude
    private var startedAt = Date()
    private var resumedSincePause = false
    private var ticker: Timer?
    private var routeCompare: SameRoute.Live?

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyBest
        manager.activityType = .fitness
        manager.distanceFilter = kCLDistanceFilterNone
        manager.pausesLocationUpdatesAutomatically = false
        authorization = manager.authorizationStatus
    }

    var canTrack: Bool { authorization == .authorizedWhenInUse || authorization == .authorizedAlways }

    func requestPermission() { manager.requestWhenInUseAuthorization() }

    /// Shows the blue dot before a run starts.
    func startPreview() {
        if canTrack { manager.startUpdatingLocation() } else { requestPermission() }
    }

    /// The saved activities, for the same-route comparison (set by JogginApp).
    var history: @MainActor () -> [SavedRoute] = { [] }

    func start() {
        guard canTrack else { requestPermission(); return }
        routeDeltaSec = nil
        routeCompare = nil
        let history = history()
        // Preparing every saved route can take a moment, so keep it off the main thread.
        Task { [weak self] in
            let live = await Task.detached(priority: .utility) { SameRoute.Live(history: history) }.value
            if self?.state != .idle { self?.routeCompare = live }
        }
        points = []; distanceM = 0; elapsedSec = 0; climbM = 0
        banked = 0; lastSplitSec = 0; maxSpeed = 0; minSpeed = .greatestFiniteMagnitude
        filter = PointFilter(); baroAlt = nil; resumedSincePause = false
        startedAt = Date(); activeSince = Date()
        state = .running
        manager.allowsBackgroundLocationUpdates = true
        manager.showsBackgroundLocationIndicator = true
        manager.startUpdatingLocation()
        if CMAltimeter.isRelativeAltitudeAvailable() {
            altimeter.startRelativeAltitudeUpdates(to: .main) { [weak self] data, _ in
                guard let m = data?.relativeAltitude.doubleValue else { return }
                MainActor.assumeIsolated { self?.baroAlt = m }
            }
        }
        steps = 0; bankedSteps = 0; stretchSteps = 0
        startSteps()
        startTicker()
    }

    /// Counts steps from now until the next pause (Android reads its step counter only while tracking).
    private func startSteps() {
        guard CMPedometer.isStepCountingAvailable() else { return }
        stretch += 1
        stretchSteps = 0
        let mine = stretch
        pedometer.startUpdates(from: Date()) { [weak self] data, _ in
            guard let n = data?.numberOfSteps.intValue else { return }
            Task { @MainActor in
                guard let self, self.stretch == mine, self.state == .running else { return }
                self.stretchSteps = n
                self.steps = self.bankedSteps + n
            }
        }
    }

    private func stopSteps() {
        pedometer.stopUpdates()
        stretch += 1
        bankedSteps += stretchSteps
        stretchSteps = 0
        steps = bankedSteps
    }

    func pause() {
        guard state == .running else { return }
        banked += Date().timeIntervalSince(activeSince ?? Date())
        activeSince = nil
        stopSteps()
        state = .paused
        filter.resetAfterPause()
    }

    func resume() {
        guard state == .paused else { return }
        activeSince = Date()
        resumedSincePause = true
        state = .running
        startSteps()
    }

    /// Ends the activity and returns it, or nil when there was nothing worth saving.
    func finish() -> SavedRoute? {
        if state == .running { pause() }
        state = .idle
        ticker?.invalidate(); ticker = nil
        altimeter.stopRelativeAltitudeUpdates()
        manager.allowsBackgroundLocationUpdates = false
        coach.stop()
        routeCompare = nil
        routeDeltaSec = nil
        guard points.count >= 2 else { return nil }
        let sec = RunMath.movingDurationSec(points)
        let avg = sec > 0 ? Float(distanceM / Double(sec)) : 0
        let elev = RunMath.elevation(points)
        var finalMode = mode
        if finalMode == .walk && avg * 3.6 > RunMath.walkRunThresholdKmh { finalMode = .run }
        return SavedRoute(
            id: UUID().uuidString, points: points, avgSpeed: avg,
            minSpeed: minSpeed == .greatestFiniteMagnitude ? 0 : minSpeed, maxSpeed: maxSpeed,
            calories: RunMath.calories(mode: finalMode, avgSpeedMs: avg, durationSec: sec),
            timestamp: Int64(startedAt.timeIntervalSince1970 * 1000), activityType: finalMode.rawValue,
            steps: steps, elevGain: elev?.gain, elevLoss: elev?.loss)
    }

    private func startTicker() {
        ticker?.invalidate()
        ticker = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in
            MainActor.assumeIsolated { self?.tick() }
        }
    }

    private func tick() {
        let live = activeSince.map { Date().timeIntervalSince($0) } ?? 0
        elapsedSec = Int64(banked + live)
    }

    private func handle(_ loc: CLLocation) {
        lastLocation = loc
        guard state == .running else { return }
        let fix = PointFilter.Fix(lat: loc.coordinate.latitude, lon: loc.coordinate.longitude,
                                  timeMs: Int64(loc.timestamp.timeIntervalSince1970 * 1000),
                                  accuracyM: loc.horizontalAccuracy, speedMs: loc.speed)
        guard case let .accepted(addedM, speed) = filter.offer(fix) else { return }

        let alt: Double? = baroAlt ?? (loc.verticalAccuracy > 0 ? loc.altitude : nil)
        let p = Point(lat: fix.lat, lon: fix.lon, timeMs: Int64(Date().timeIntervalSince1970 * 1000),
                      speed: Float(speed), alt: alt, baro: alt == nil ? nil : (baroAlt != nil),
                      afterPause: resumedSincePause && !points.isEmpty ? true : nil)
        resumedSincePause = false
        points.append(p)
        if speed > 0 { maxSpeed = max(maxSpeed, Float(speed)); minSpeed = min(minSpeed, Float(speed)) }

        let before = distanceM
        distanceM += addedM
        climbM = RunMath.elevation(points)?.gain ?? 0
        tick()
        guard let km = VoiceCoach.kmCrossed(prevM: before, newM: distanceM) else { return }
        // Each whole kilometre: compare with earlier activities on this route, then speak.
        let avgKmh = elapsedSec > 0 ? Float(distanceM / Double(elapsedSec)) * 3.6 : 0
        // Same walk/run inference as saved activities.
        let types: Set<Int> = mode == .walk && avgKmh > RunMath.walkRunThresholdKmh ? [ActivityMode.run.rawValue] : [mode.rawValue]
        routeDeltaSec = routeCompare?.deltaSec(points, types: types)
        guard voiceOn else { return }
        let split = elapsedSec - lastSplitSec
        lastSplitSec = elapsedSec
        let s = AppStrings(lang: language)
        coach.speak(VoiceCoach.kmCue(s, km: km, elapsedSec: elapsedSec, splitSec: split), language: language)
        if let d = routeDeltaSec { coach.speak(s.spokenRouteText(d, finished: false), language: language) }
    }

    // MARK: CLLocationManagerDelegate (delivered on the main thread, where the manager was made)

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        MainActor.assumeIsolated { locations.forEach { handle($0) } }
    }

    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        MainActor.assumeIsolated {
            authorization = manager.authorizationStatus
            if canTrack { manager.startUpdatingLocation() }
        }
    }
}

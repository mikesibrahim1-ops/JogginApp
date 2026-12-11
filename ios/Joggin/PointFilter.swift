import Foundation

/// Decides which GPS fixes join the route. Same rules as the Android service
/// (ForegroundLocationService.broadcastIfValid). Pure, tested in PointFilterTests.
struct PointFilter {
    static let maxAccuracyM = 15.0
    static let minDistanceM = 8.0
    static let minSpeedMs = 0.8
    static let warmupPoints = 8
    static let maxPlausibleSpeedMs = 12.0

    struct Fix {
        var lat: Double
        var lon: Double
        var timeMs: Int64
        var accuracyM: Double   // negative = unknown
        var speedMs: Double     // negative = unknown
    }

    enum Result: Equatable {
        case dropped
        /// Accepted, with the metres added and the cleaned speed (m/s).
        case accepted(addedM: Double, speedMs: Double)
    }

    private(set) var received = 0
    private var last: Fix?

    /// After a pause the next fix starts a new stretch: no distance joins it to the old one.
    mutating func resetAfterPause() { last = nil }

    mutating func offer(_ fix: Fix) -> Result {
        received += 1
        if fix.accuracyM < 0 || fix.accuracyM > Self.maxAccuracyM { return .dropped }
        if received <= Self.warmupPoints { return .dropped }
        guard let prev = last else { last = fix; return .accepted(addedM: 0, speedMs: 0) }

        let dist = RunMath.haversineKm(Point(lat: prev.lat, lon: prev.lon, timeMs: 0, speed: 0),
                                       Point(lat: fix.lat, lon: fix.lon, timeMs: 0, speed: 0)) * 1000
        if dist < Self.minDistanceM { return .dropped }
        let dt = Double(fix.timeMs - prev.timeMs) / 1000
        let implied = dt > 0 ? dist / dt : 0
        let reported = max(fix.speedMs, 0)
        let effective = (reported > Self.maxPlausibleSpeedMs || reported > implied * 2.5) ? implied : reported
        last = fix
        return .accepted(addedM: dist, speedMs: effective < Self.minSpeedMs ? 0 : effective)
    }
}

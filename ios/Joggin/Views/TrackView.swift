import MapKit
import SwiftUI

struct TrackView: View {
    let s: AppStrings
    @EnvironmentObject private var tracker: RunTracker
    @EnvironmentObject private var store: RouteStore
    @EnvironmentObject private var targets: TargetStore
    @EnvironmentObject private var buddy: BuddyService
    @EnvironmentObject private var walk: WalkTogether
    @EnvironmentObject private var medalWatch: MedalWatch
    @AppStorage(RouteColours.storageKey) private var routeColour = 0
    @AppStorage(AppTheme.storageKey) private var theme = AppTheme.forest.rawValue
    @State private var inviting = false
    @AppStorage("voiceCoach") private var voiceOn = false
    @AppStorage("language") private var language = AppLanguage.english.rawValue
    @State private var camera: MapCameraPosition = .userLocation(fallback: .automatic)
    @State private var newMedals: [MedalProgress] = []
    @State private var pendingMedals: [MedalProgress] = []
    @State private var summary: SavedRoute?
    /// The buddy whose pin bubble is open.
    @State private var pinBuddy: String?
    /// A short note after a pin action, shown for a moment.
    @State private var pinMessage: String?
    @AppStorage("buddyName") private var buddyName = ""
    /// The map keeps me in the middle until it is moved by hand.
    @State private var following = true
    /// The zoom to keep while following, as last left by the user or by locate().
    @State private var followSpan: MKCoordinateSpan?
    /// The first fix zooms in close, once.
    @State private var zoomedOnce = false
    /// A buddy the map follows ("buddy online" tap or "Show on map") until the map is moved
    /// by hand or locate is tapped.
    @State private var focused: String?
    @AppStorage(BatterySaver.storageKey) private var saveBattery = false
    /// Last touch anywhere on this screen, for Save battery's dimming.
    @State private var lastTouch = Date()
    /// About 1.6 km across: Android's zoom 16 for a focused buddy.
    private static let buddyMetres: CLLocationDistance = 1600

    /// About 400 m across: what zoom 18 shows on an Android phone of the same size.
    private static let closeMetres: CLLocationDistance = 400

    /// Centres on me at the close zoom and follows from there.
    private func locate() {
        following = true
        focused = nil
        guard let here = tracker.lastLocation?.coordinate else {
            camera = .userLocation(fallback: .automatic)
            return
        }
        let region = MKCoordinateRegion(center: here, latitudinalMeters: Self.closeMetres, longitudinalMeters: Self.closeMetres)
        followSpan = region.span
        withAnimation { camera = .region(region) }
    }

    /// Starts following a buddy; they come into view as soon as they have a fresh position.
    private func focus(on id: String) {
        focused = id
        following = false
        zoomedOnce = true       // the first fix mustn't pull the map back to me
        pinBuddy = nil
        guard let loc = focusedLocation else { return }
        let c = CLLocationCoordinate2D(latitude: loc.lat, longitude: loc.lon)
        let region = MKCoordinateRegion(center: c, latitudinalMeters: Self.buddyMetres, longitudinalMeters: Self.buddyMetres)
        followSpan = region.span
        withAnimation { camera = .region(region) }
    }

    private var focusedLocation: BuddyLocation? {
        guard let focused else { return nil }
        return liveBuddies.first { $0.view.id == focused }?.loc
    }

    /// Keeps me in the middle at the zoom the map is at now.
    private func recentre(on here: CLLocationCoordinate2D) {
        guard let span = followSpan else { return }
        camera = .region(MKCoordinateRegion(center: here, span: span))
    }

    var body: some View {
        ZStack(alignment: .bottom) {
            Map(position: $camera) {
                UserAnnotation()
                ForEach(Array(RunMath.segments(tracker.points).enumerated()), id: \.offset) { _, seg in
                    MapPolyline(coordinates: seg.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) })
                        .stroke(RouteColours.colour(routeColour), lineWidth: 5)
                }
                // Walk together: each partner's route so far, dotted.
                ForEach(partnerLines, id: \.id) { line in
                    MapPolyline(coordinates: line.coords)
                        .stroke(.blue, style: StrokeStyle(lineWidth: 4, lineCap: .round, dash: [2, 8]))
                }
                // Buddies who share their route: the path they're taking (Android visibleTrailFor).
                ForEach(buddyLines, id: \.id) { line in
                    MapPolyline(coordinates: line.coords).stroke(.purple.opacity(0.8), lineWidth: 4)
                }
                // Buddies who share with me (both switches on) and have a fresh position.
                // Tap a buddy's picture for their bubble: invite and cheer (Android V1.79).
                ForEach(liveBuddies, id: \.view.id) { b in
                    Annotation(b.view.name, coordinate: b.loc.coordinate, anchor: .bottom) {
                        VStack(spacing: 6) {
                            if pinBuddy == b.view.id { pinBubble(b.view, updated: b.loc.at) }
                            Button { pinBuddy = pinBuddy == b.view.id ? nil : b.view.id } label: {
                                avatar(buddy.photos[b.view.id], name: b.view.name, size: 34)
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel(b.view.name)
                        }
                    }
                }
            }
            .mapControls { MapCompass() }
            // Tapping the map away from a bubble closes it.
            .onTapGesture { pinBuddy = nil }
            .onMapCameraChange(frequency: .onEnd) { ctx in
                // Moving the map by hand stops the follow until locate is tapped again.
                if camera.positionedByUser { following = false; focused = nil }
                followSpan = ctx.region.span
            }
            .onChange(of: tracker.lastLocation) { _, loc in
                guard let loc else { return }
                if !zoomedOnce { zoomedOnce = true; locate(); return }
                if following && !camera.positionedByUser { recentre(on: loc.coordinate) }
            }
            // Show a buddy: on request, and again each time their position moves.
            .onChange(of: medalWatch.focusNonce) { _, _ in
                if let id = medalWatch.focusBuddyId { focus(on: id) }
            }
            .onChange(of: focusedLocation) { old, loc in
                guard let loc, !camera.positionedByUser else { return }
                if old == nil, let id = focused { focus(on: id); return }   // first position: zoom in
                recentre(on: CLLocationCoordinate2D(latitude: loc.lat, longitude: loc.lon))
            }
            .ignoresSafeArea(edges: .top)
            .overlay(alignment: .topTrailing) {
                // Our own locate button: back to me at the close zoom (Android V1.79 uses zoom 18).
                Button(action: locate) {
                    Image(systemName: following && !camera.positionedByUser ? "location.fill" : "location")
                        .font(.title3)
                        .frame(width: 44, height: 44)
                        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 10))
                }
                .accessibilityLabel(s.locateMe)
                .padding(.trailing, 8)
                .padding(.top, 110)
            }
            .overlay(alignment: .top) {
                if let pinMessage {
                    Text(pinMessage)
                        .font(.subheadline).foregroundStyle(.white).multilineTextAlignment(.center)
                        .padding(.horizontal, 14).padding(.vertical, 8)
                        .background(.black.opacity(0.8), in: Capsule())
                        .padding(.top, 64).padding(.horizontal, 24)
                        .task(id: pinMessage) {
                            try? await Task.sleep(for: .seconds(2.5))
                            self.pinMessage = nil
                        }
                }
            }
            // Ahead / behind on a repeated route, updated each km.
            .overlay(alignment: .top) {
                if tracker.state != .idle, let d = tracker.routeDeltaSec {
                    RouteBanner(s: s, deltaSec: d, live: true).padding(.horizontal, 60).padding(.top, 8)
                }
            }

            VStack(spacing: 12) {
                HStack {
                    BatterySaverChip(s: s)
                    Spacer()
                    // 👁 a buddy can see me; tap for the Buddies tab (Android: bottom of the map).
                    if buddy.hasWatchers && tracker.canTrack {
                        Button { medalWatch.tab = 2 } label: {
                            Label(s.buddyEyesOnYou, systemImage: "eye.fill").font(.caption.weight(.medium))
                                .foregroundStyle(.white).padding(.horizontal, 12).padding(.vertical, 6)
                                .background(Color(hex: 0xEF6C00).opacity(0.8), in: Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }
                walkCard
                if !tracker.canTrack && tracker.authorization != .notDetermined {
                    permissionCard
                } else {
                    if tracker.state != .idle { statsCard }
                    controls
                }
            }
            .padding()
        }
        .simultaneousGesture(DragGesture(minimumDistance: 0).onChanged { _ in lastTouch = Date() })
        .overlay {
            DimScreen(s: s, active: saveBattery && tracker.state == .running, lastTouch: lastTouch,
                      time: RunMath.clock(tracker.elapsedSec), distance: String(format: "%.2f km", tracker.distanceM / 1000))
        }
        .onAppear { tracker.startPreview() }
        .sheet(isPresented: $inviting) {
            WalkInviteSheet(s: s, picked: [], type: tracker.mode.rawValue)
        }
        .alert(walk.notice ?? "", isPresented: Binding(get: { walk.notice != nil }, set: { if !$0 { walk.notice = nil } })) {
            Button("OK", role: .cancel) {}
        }
        .fullScreenCover(item: $summary, onDismiss: {
            newMedals = pendingMedals
            pendingMedals = []
        }) { r in
            SummaryView(s: s, route: r, language: AppLanguage(rawValue: language) ?? .english)
        }
        .sheet(isPresented: Binding(get: { !newMedals.isEmpty }, set: { if !$0 { newMedals = [] } })) {
            NewMedalsSheet(s: s, medals: newMedals).presentationDetents([.medium])
        }
    }

    /// Live buddies' shared routes; walk partners are drawn dotted by partnerLines instead.
    private var buddyLines: [(id: String, coords: [CLLocationCoordinate2D])] {
        buddy.buddyTrails.keys.sorted().compactMap { id -> (id: String, coords: [CLLocationCoordinate2D])? in
            guard walk.trails[id] == nil else { return nil }
            let pts = buddy.visibleTrail(id)
            return pts.count >= 2 ? (id, pts.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) }) : nil
        }
    }

    private var partnerLines: [(id: String, coords: [CLLocationCoordinate2D])] {
        walk.trails.compactMap { id, pts -> (id: String, coords: [CLLocationCoordinate2D])? in
            pts.count >= 2 ? (id, pts.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) }) : nil
        }
    }

    /// Walk together: who I'm waiting on (with Cancel), or who I'm walking with.
    @ViewBuilder private var walkCard: some View {
        if let o = walk.outgoing {
            HStack {
                ProgressView()
                Text(o.invitees.count == 1 ? s.runWaiting(o.invitees[0].name) : s.runWaitingGroup(o.joined.count, o.pending.count))
                    .font(.subheadline)
                Spacer()
                Button(s.cancel) { walk.cancelInvite() }.buttonStyle(.bordered)
            }
            .padding(12)
            .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 14))
        } else if walk.active {
            Text("👥 " + s.runWalkingWith(walk.group.values.sorted().joined(separator: ", ")))
                .font(.subheadline.bold())
                .padding(.horizontal, 14).padding(.vertical, 8)
                .background(.regularMaterial, in: Capsule())
        }
    }

    /// Buddies who share with me (both switches on) and have a fresh position.
    private var liveBuddies: [(view: BuddyView, loc: BuddyLocation)] {
        buddy.activeBuddies.compactMap { v -> (view: BuddyView, loc: BuddyLocation)? in
            guard v.isLive(), let loc = v.location else { return nil }
            return (v, loc)
        }
    }

    /// The bubble over a buddy's pin: name, how fresh the position is, then Invite and Cheer.
    /// Each button closes the bubble and says what happened, as the Android toast does.
    private func pinBubble(_ v: BuddyView, updated: Date) -> some View {
        let mins = Int(Date().timeIntervalSince(updated) / 60)
        let orange = Color(red: 0xFB / 255, green: 0x8C / 255, blue: 0x00 / 255)   // the buddy pin colour
        return VStack(spacing: 6) {
            VStack(spacing: 1) {
                Text(v.name).font(.subheadline.bold())
                Text(mins <= 0 ? s.buddyJustNow : s.buddyMinutesAgo(mins)).font(.caption).foregroundStyle(.secondary)
            }
            .foregroundStyle(.black)
            Button {
                pinBuddy = nil
                switch walk.blockReason(v.id) {
                case .waitingOnThis?: pinMessage = s.runWaiting(v.name)
                case .otherInviteOut?: pinMessage = s.runBlockOther
                case .busy?: pinMessage = s.runBlockBusy
                case nil: walk.invite([v], type: tracker.mode.rawValue)
                }
            } label: {
                Text("🤝 \(s.runInvite(tracker.mode.rawValue))").frame(maxWidth: .infinity, minHeight: 44)
            }
            Button {
                pinBuddy = nil
                // My name goes with the cheer: it is what the buddy is told.
                pinMessage = buddy.sendCheer(to: v, name: buddyName)
            } label: {
                Text(s.buddyCheerButton).frame(maxWidth: .infinity, minHeight: 44)
            }
        }
        .buttonStyle(PinButtonStyle(colour: orange))
        .font(.subheadline)
        .padding(10)
        .frame(width: 230)
        .background(.white, in: RoundedRectangle(cornerRadius: 10))
        .overlay(RoundedRectangle(cornerRadius: 10).stroke(.black.opacity(0.2)))
        .shadow(radius: 4)
    }

    private var statsCard: some View {
        let km = tracker.distanceM / 1000
        return VStack(spacing: 8) {
            HStack {
                stat(String(format: "%.2f km", km), s.distance)
                stat(RunMath.clock(tracker.elapsedSec), s.time)
            }
            HStack {
                stat(RunMath.pace(km: km, sec: tracker.elapsedSec), s.pace)
                stat(String(format: "%.0f m", tracker.climbM), s.climb)
                stat("\(tracker.steps)", "👟 \(s.steps)")
            }
            if tracker.points.isEmpty {
                Text(s.waitingForGps).font(.footnote).foregroundStyle(.secondary)
            }
        }
        .padding()
        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 16))
    }

    private func stat(_ value: String, _ label: String) -> some View {
        VStack(spacing: 2) {
            Text(value).font(.title2.monospacedDigit().bold())
            Text(label).font(.caption).foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity)
    }

    @ViewBuilder private var controls: some View {
        switch tracker.state {
        case .idle:
            VStack(spacing: 10) {
                Picker("", selection: $tracker.mode) {
                    ForEach(ActivityMode.allCases) { Text("\($0.emoji) \(s.modeLabel($0))").tag($0) }
                }
                .pickerStyle(.segmented)
                TargetRingsView(s: s)
                bigButton(s.start, AppTheme.load(theme).primary) {
                    tracker.voiceOn = voiceOn
                    tracker.language = AppLanguage(rawValue: language) ?? .english
                    tracker.start()
                }
                if buddy.status == .on && !buddy.activeBuddies.isEmpty && walk.outgoing == nil {
                    Button("👥 \(s.runInvite(tracker.mode.rawValue))") { inviting = true }
                        .buttonStyle(.bordered)
                }
            }
            .padding()
            .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 16))
        case .running:
            HStack { bigButton(s.pause, .orange) { tracker.pause() }; finishButton }
        case .paused:
            HStack { bigButton(s.resume, .green) { tracker.resume() }; finishButton }
        }
    }

    private var finishButton: some View {
        bigButton(s.finish, .red) {
            guard let finished = tracker.finish() else { walk.end(); return }
            let route = walk.finish(finished)
            let before = Set(Medals.evaluate(store.routes).filter { $0.earned != nil }.map(\.id))
            store.add(route)
            targets.recordCompletions(routes: store.routes)
            // The summary first; any new medals follow once it is closed.
            pendingMedals = Medals.evaluate(store.routes).filter { $0.earned != nil && !before.contains($0.id) }
            medalWatch.shownOnScreen(pendingMedals.map(\.id))
            summary = route
        }
    }

    private func bigButton(_ title: String, _ color: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title).font(.headline).frame(maxWidth: .infinity).padding(.vertical, 14)
        }
        .buttonStyle(.borderedProminent)
        .tint(color)
    }

    private var permissionCard: some View {
        VStack(spacing: 10) {
            Text(s.locationOff).multilineTextAlignment(.center)
            Button(s.openSettings) {
                if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
            }
            .buttonStyle(.borderedProminent)
        }
        .padding()
        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 16))
    }
}

/// The orange buttons in a buddy pin's bubble (the pin colour on Android).
private struct PinButtonStyle: ButtonStyle {
    let colour: Color
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .foregroundStyle(.white)
            .background(colour.opacity(configuration.isPressed ? 0.7 : 1), in: RoundedRectangle(cornerRadius: 8))
    }
}

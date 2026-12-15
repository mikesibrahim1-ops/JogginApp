import MapKit
import SwiftUI

struct TrackView: View {
    let s: AppStrings
    @EnvironmentObject private var tracker: RunTracker
    @EnvironmentObject private var store: RouteStore
    @EnvironmentObject private var targets: TargetStore
    @EnvironmentObject private var buddy: BuddyService
    @EnvironmentObject private var walk: WalkTogether
    @State private var inviting = false
    @AppStorage("voiceCoach") private var voiceOn = false
    @AppStorage("language") private var language = AppLanguage.english.rawValue
    @State private var camera: MapCameraPosition = .userLocation(fallback: .automatic)
    @State private var newMedals: [MedalProgress] = []
    @State private var pendingMedals: [MedalProgress] = []
    @State private var summary: SavedRoute?

    var body: some View {
        ZStack(alignment: .bottom) {
            Map(position: $camera) {
                UserAnnotation()
                ForEach(Array(RunMath.segments(tracker.points).enumerated()), id: \.offset) { _, seg in
                    MapPolyline(coordinates: seg.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) })
                        .stroke(.green, lineWidth: 5)
                }
                // Walk together: each partner's route so far, dotted.
                ForEach(partnerLines, id: \.id) { line in
                    MapPolyline(coordinates: line.coords)
                        .stroke(.blue, style: StrokeStyle(lineWidth: 4, lineCap: .round, dash: [2, 8]))
                }
                // Buddies who share with me (both switches on) and have a fresh position.
                ForEach(liveBuddies, id: \.id) { b in
                    Annotation(b.name, coordinate: b.coordinate) {
                        avatar(buddy.photos[b.id], name: b.name, size: 34)
                    }
                }
            }
            .mapControls { MapUserLocationButton(); MapCompass() }
            .ignoresSafeArea(edges: .top)
            // Ahead / behind on a repeated route, updated each km.
            .overlay(alignment: .top) {
                if tracker.state != .idle, let d = tracker.routeDeltaSec {
                    RouteBanner(s: s, deltaSec: d, live: true).padding(.horizontal, 60).padding(.top, 8)
                }
            }

            VStack(spacing: 12) {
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

    private var liveBuddies: [(id: String, name: String, coordinate: CLLocationCoordinate2D)] {
        buddy.activeBuddies.compactMap { v -> (id: String, name: String, coordinate: CLLocationCoordinate2D)? in
            guard v.isLive(), let loc = v.location else { return nil }
            return (v.id, v.name, loc.coordinate)
        }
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
                bigButton(s.start, .green) {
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

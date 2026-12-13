import Charts
import MapKit
import SwiftUI

struct HistoryView: View {
    let s: AppStrings
    @EnvironmentObject private var store: RouteStore
    @State private var showStats = false

    var body: some View {
        NavigationStack {
            Group {
                if store.routes.isEmpty {
                    ContentUnavailableView(s.noActivities, systemImage: "figure.walk")
                } else {
                    List {
                        ForEach(store.routes) { r in
                            NavigationLink(value: r.id) { row(r) }
                                .swipeActions {
                                    Button(s.delete, role: .destructive) { store.delete(r) }
                                }
                        }
                    }
                }
            }
            .navigationTitle(s.tabHistory)
            .toolbar {
                Button { showStats = true } label: { Image(systemName: "chart.bar.xaxis") }
                    .accessibilityLabel(s.statsTitle)
            }
            .sheet(isPresented: $showStats) { StatsView(s: s) }
            .navigationDestination(for: String.self) { id in
                if let r = store.routes.first(where: { $0.id == id }) { RouteDetailView(s: s, route: r) }
            }
        }
    }

    private func row(_ r: SavedRoute) -> some View {
        HStack(spacing: 12) {
            Text(r.mode.emoji).font(.title)
            VStack(alignment: .leading) {
                Text(r.title ?? s.modeLabel(r.mode)).font(.headline)
                Text(r.date.formatted(date: .abbreviated, time: .shortened)).font(.caption).foregroundStyle(.secondary)
            }
            Spacer()
            VStack(alignment: .trailing) {
                Text(String(format: "%.2f km", r.distanceKm)).font(.headline.monospacedDigit())
                Text(RunMath.clock(r.durationSec)).font(.caption.monospacedDigit()).foregroundStyle(.secondary)
            }
        }
    }
}

struct RouteDetailView: View {
    static let partnerColours: [Color] = [.blue, .purple, .orange, .pink]
    let s: AppStrings
    let route: SavedRoute
    @EnvironmentObject private var store: RouteStore
    @State private var renaming = false
    @State private var newTitle = ""

    var body: some View {
        let km = route.distanceKm, sec = route.durationSec
        let profile = RunStats.heightProfile(route.points)
        List {
            Section {
                Map(initialPosition: .automatic, interactionModes: [.pan, .zoom]) {
                    ForEach(Array(RunMath.segments(route.points).enumerated()), id: \.offset) { _, seg in
                        MapPolyline(coordinates: seg.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) })
                            .stroke(.green, lineWidth: 5)
                    }
                    // Walked together: each partner's route, dotted, as on Android.
                    ForEach(Array(route.partnerRoutes.enumerated()), id: \.offset) { i, p in
                        MapPolyline(coordinates: p.points.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) })
                            .stroke(Self.partnerColours[i % Self.partnerColours.count],
                                    style: StrokeStyle(lineWidth: 4, lineCap: .round, dash: [2, 8]))
                    }
                }
                .frame(height: 280)
                .listRowInsets(EdgeInsets())
            }
            Section {
                LabeledContent(s.distance, value: String(format: "%.2f km", km))
                LabeledContent(s.time, value: RunMath.clock(sec))
                LabeledContent(s.pace, value: RunMath.pace(km: km, sec: sec))
                if let gain = route.elevGain { LabeledContent(s.climb, value: String(format: "%.0f m", gain)) }
                LabeledContent(s.calories, value: String(format: "%.0f kcal", route.calories))
                if let buddy = route.buddyName, !buddy.isEmpty { LabeledContent(s.with, value: buddy) }
            }
            if !profile.isEmpty {
                Section(s.height) {
                    let low = profile.map(\.alt).min()!, high = profile.map(\.alt).max()!
                    Chart(Array(profile.enumerated()), id: \.offset) { _, p in
                        AreaMark(x: .value("km", p.km), yStart: .value("m", low - 2), yEnd: .value("m", p.alt))
                            .foregroundStyle(.green.opacity(0.25))
                        LineMark(x: .value("km", p.km), y: .value("m", p.alt)).foregroundStyle(.green)
                    }
                    .chartYScale(domain: (low - 2)...(max(high, low + 10) + 2))
                    .frame(height: 150)
                }
            }
            let splits = RunMath.kmSplitsSec(route.points)
            if !splits.isEmpty {
                Section(s.splits) {
                    ForEach(Array(splits.enumerated()), id: \.offset) { i, sec in
                        LabeledContent("km \(i + 1)", value: RunMath.clock(sec))
                    }
                }
            }
        }
        .navigationTitle(route.title ?? s.modeLabel(route.mode))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ShareLink(item: s.shareText(route))
                .simultaneousGesture(TapGesture().onEnded { store.markShared(route) })
            Button(s.rename) { newTitle = route.title ?? ""; renaming = true }
        }
        .alert(s.rename, isPresented: $renaming) {
            TextField(s.modeLabel(route.mode), text: $newTitle)
            Button(s.cancel, role: .cancel) {}
            Button(s.save) { store.rename(route, to: newTitle) }
        }
    }
}

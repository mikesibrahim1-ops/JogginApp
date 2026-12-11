import MapKit
import SwiftUI

struct HistoryView: View {
    let s: AppStrings
    @EnvironmentObject private var store: RouteStore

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
    let s: AppStrings
    let route: SavedRoute

    var body: some View {
        let km = route.distanceKm, sec = route.durationSec
        List {
            Section {
                Map(initialPosition: .automatic, interactionModes: [.pan, .zoom]) {
                    ForEach(Array(RunMath.segments(route.points).enumerated()), id: \.offset) { _, seg in
                        MapPolyline(coordinates: seg.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) })
                            .stroke(.green, lineWidth: 5)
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
    }
}

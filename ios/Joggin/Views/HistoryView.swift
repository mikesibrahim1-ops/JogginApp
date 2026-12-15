import Charts
import MapKit
import SwiftUI

struct HistoryView: View {
    let s: AppStrings
    @EnvironmentObject private var store: RouteStore
    @State private var showStats = false
    /// Gold (1) / silver (2) on repeated routes, worked out off the main thread.
    @State private var medals: [String: Int] = [:]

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
            .task(id: store.routes.map(\.id)) {
                let routes = store.routes
                medals = await Task.detached(priority: .utility) { SameRoute.medals(routes) }.value
            }
            .navigationDestination(for: String.self) { id in
                if let r = store.routes.first(where: { $0.id == id }) { RouteDetailView(s: s, route: r) }
            }
        }
    }

    private func row(_ r: SavedRoute) -> some View {
        HStack(spacing: 12) {
            Text(r.mode.emoji).font(.title)
            VStack(alignment: .leading) {
                HStack(spacing: 4) {
                    Text(r.title ?? s.modeLabel(r.mode)).font(.headline)
                    if let m = medals[r.id] {
                        Text(m == 1 ? "🥇" : "🥈").accessibilityLabel(m == 1 ? s.medalGold : s.medalSilver)
                    }
                }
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
    @State private var result: RouteResult?
    @State private var fullScreen = false
    @State private var medalNote: String?
    /// Whether the earlier best is drawn; remembered, as on Android.
    @AppStorage("show_old_route") private var showOld = true

    /// Gold or silver triangle across the map's top-right corner; tap for its meaning.
    @ViewBuilder private var cornerMedal: some View {
        if let rank = result?.rank, rank <= 2 {
            let meaning = rank == 1 ? s.medalGold : s.medalSilver
            Button { medalNote = meaning } label: {
                ZStack(alignment: .topTrailing) {
                    Path { p in
                        p.move(to: .zero); p.addLine(to: CGPoint(x: 64, y: 0))
                        p.addLine(to: CGPoint(x: 64, y: 64)); p.closeSubpath()
                    }
                    .fill(rank == 1 ? Color(red: 1, green: 0.76, blue: 0.03) : Color(red: 0.69, green: 0.75, blue: 0.77))
                    Text(rank == 1 ? "🥇" : "🥈").font(.title2).padding(.top, 3).padding(.trailing, 4)
                }
                .frame(width: 64, height: 64)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(meaning)
        }
    }

    var body: some View {
        let km = route.distanceKm, sec = route.durationSec
        let profile = RunStats.heightProfile(route.points)
        List {
            if let result {
                Section { RouteBanner(s: s, deltaSec: result.deltaSec).listRowInsets(EdgeInsets()) }
                    .listRowBackground(Color.clear)
            }
            Section {
                RouteMapView(s: s, route: route, oldPoints: showOld ? result?.best.points : nil)
                    .frame(height: 280)
                    .overlay(alignment: .topTrailing) { cornerMedal }
                    .overlay(alignment: .bottomTrailing) {
                        Button { fullScreen = true } label: {
                            Image(systemName: "arrow.up.left.and.arrow.down.right")
                                .foregroundStyle(.white).padding(8)
                                .background(.black.opacity(0.6), in: Circle())
                        }
                        .padding(8)
                    }
                    .listRowInsets(EdgeInsets())
                if let result { OldRouteLegend(s: s, best: result.best, shown: $showOld) }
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
        .task(id: route.id) {
            let r = route, all = store.routes
            result = await Task.detached(priority: .userInitiated) { SameRoute.result(r, history: all) }.value
        }
        .fullScreenCover(isPresented: $fullScreen) { FullScreenRouteMap(s: s, route: route, result: result) }
        .alert(medalNote ?? "", isPresented: Binding(get: { medalNote != nil }, set: { if !$0 { medalNote = nil } })) {
            Button("OK", role: .cancel) {}
        }
        .alert(s.rename, isPresented: $renaming) {
            TextField(s.modeLabel(route.mode), text: $newTitle)
            Button(s.cancel, role: .cancel) {}
            Button(s.save) { store.rename(route, to: newTitle) }
        }
    }
}

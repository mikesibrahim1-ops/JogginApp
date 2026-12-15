import Charts
import MapKit
import SwiftUI

struct HistoryView: View {
    let s: AppStrings
    @EnvironmentObject private var store: RouteStore
    @State private var showStats = false
    @State private var drawing = false
    /// Newest first, as Android's default; the arrow flips it.
    @AppStorage("history_newest_first") private var newestFirst = true
    @State private var confirmClear = false
    /// Gold (1) / silver (2) on repeated routes, worked out off the main thread.
    @State private var medals: [String: Int] = [:]

    var body: some View {
        NavigationStack {
            Group {
                if store.routes.isEmpty {
                    ContentUnavailableView(s.noActivities, systemImage: "figure.walk")
                } else {
                    List {
                        ForEach(newestFirst ? store.routes : store.routes.reversed()) { r in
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
                Button { drawing = true } label: { Text("✍️") }
                    .accessibilityLabel(s.manualButton)
                Button { showStats = true } label: { Image(systemName: "chart.bar.xaxis") }
                    .accessibilityLabel(s.statsTitle)
                Menu {
                    Picker(selection: $newestFirst) {
                        Text("↓ \(s.newest)").tag(true)
                        Text("↑ \(s.oldest)").tag(false)
                    } label: { EmptyView() }
                    Button(s.clearAllRuns, systemImage: "trash", role: .destructive) { confirmClear = true }
                        .disabled(store.routes.isEmpty)
                } label: { Image(systemName: "ellipsis.circle") }
            }
            .confirmationDialog(s.clearAllConfirm(store.routes.count), isPresented: $confirmClear, titleVisibility: .visible) {
                Button(s.clearAllRuns, role: .destructive) { store.deleteAll() }
                Button(s.cancel, role: .cancel) {}
            }
            .sheet(isPresented: $showStats) { StatsView(s: s) }
            .fullScreenCover(isPresented: $drawing) {
                RouteEditorView(s: s, existing: nil) { store.saveManual($0, replacing: nil) }
            }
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
                if r.manual == true {
                    Text("✍️ \(s.manualBadge)").font(.caption.bold()).foregroundStyle(RouteEditorView.ink)
                }
            }
            Spacer()
            // Hand-drawn figures are only rough.
            let approx = r.manual == true ? "≈ " : ""
            VStack(alignment: .trailing) {
                Text(approx + String(format: "%.2f km", r.distanceKm)).font(.headline.monospacedDigit())
                Text(approx + RunMath.clock(r.durationSec)).font(.caption.monospacedDigit()).foregroundStyle(.secondary)
            }
        }
    }
}

/// Height against distance; draws nothing useful with an empty profile, so check first.
struct HeightChart: View {
    let profile: [(km: Double, alt: Double)]
    /// Where the finger is on the graph (Android: touch or drag to scrub).
    @State private var scrubKm: Double?

    var body: some View {
        let s = AppStrings.current
        let low = profile.map(\.alt).min() ?? 0, high = profile.map(\.alt).max() ?? 0
        let start = profile.first?.alt ?? 0
        // Heights are relative to the start: the absolute values aren't sea-level heights.
        let rel: (Double) -> String = { "\(Heights.relativeToStart($0, start)) \(s.metres)" }
        let at = scrubKm.flatMap { km in profile.min { abs($0.km - km) < abs($1.km - km) } }
        VStack(alignment: .leading, spacing: 6) {
            Text(at.map { "\(rel($0.alt))  •  \(String(format: "%.2f", $0.km)) km" } ?? s.elevationRange(rel(low), rel(high)))
                .font(.caption).fontWeight(at == nil ? .regular : .semibold)
                .foregroundStyle(at == nil ? .secondary : .primary)
            Chart {
                ForEach(Array(profile.enumerated()), id: \.offset) { _, p in
                    AreaMark(x: .value("km", p.km), yStart: .value("m", low - 2), yEnd: .value("m", p.alt))
                        .foregroundStyle(.green.opacity(0.25))
                    LineMark(x: .value("km", p.km), y: .value("m", p.alt)).foregroundStyle(.green)
                }
                RuleMark(y: .value("m", start))
                    .foregroundStyle(.secondary)
                    .lineStyle(StrokeStyle(lineWidth: 1, dash: [4, 4]))
                    .annotation(position: .top, alignment: .leading) {
                        Text(s.heightStartLine).font(.caption2).foregroundStyle(.secondary)
                    }
                if let at {
                    RuleMark(x: .value("km", at.km)).foregroundStyle(.primary.opacity(0.4))
                    PointMark(x: .value("km", at.km), y: .value("m", at.alt)).foregroundStyle(.primary)
                }
            }
            .chartYScale(domain: (low - 2)...(max(high, low + 10) + 2))
            .chartOverlay { proxy in
                GeometryReader { geo in
                    Rectangle().fill(.clear).contentShape(Rectangle())
                        .gesture(DragGesture(minimumDistance: 0)
                            .onChanged { g in
                                guard let plot = proxy.plotFrame else { return }
                                let x = g.location.x - geo[plot].origin.x
                                scrubKm = proxy.value(atX: x, as: Double.self)
                            }
                            .onEnded { _ in scrubKm = nil })
                }
            }
            .frame(height: 150)
            .accessibilityLabel(s.elevationRange(rel(low), rel(high)))
        }
    }
}

struct RouteDetailView: View {
    static let partnerColours: [Color] = [.blue, .purple, .orange, .pink]
    let s: AppStrings
    let route: SavedRoute
    @EnvironmentObject private var store: RouteStore
    @State private var editing = false
    @State private var renaming = false
    @State private var newTitle = ""
    @State private var result: RouteResult?
    @State private var fullScreen = false
    @State private var medalNote: String?
    /// Whether the earlier best is drawn; remembered, as on Android.
    @AppStorage("show_old_route") private var showOld = true

    private var cornerMedal: some View { CornerMedal(s: s, rank: result?.rank) { medalNote = $0 } }

    var body: some View {
        let km = route.distanceKm, sec = route.durationSec
        let manual = route.manual == true
        let approx = manual ? "≈ " : ""
        let profile = manual ? [] : RunStats.heightProfile(route.points)
        List {
            if manual {
                Section {
                    Text("✍️ \(s.manualBanner)")
                        .font(.footnote.bold()).foregroundStyle(.white)
                        .frame(maxWidth: .infinity).padding(.vertical, 8)
                        .background(RouteEditorView.ink, in: RoundedRectangle(cornerRadius: 12))
                        .listRowInsets(EdgeInsets())
                }
                .listRowBackground(Color.clear)
            }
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
                LabeledContent(s.distance, value: approx + String(format: "%.2f km", km))
                LabeledContent(s.time, value: approx + RunMath.clock(sec))
                // No speed, climb or calories on a hand-drawn route, as on Android.
                if !manual {
                    LabeledContent(s.pace, value: RunMath.pace(km: km, sec: sec))
                    if let gain = route.elevGain { LabeledContent(s.climb, value: String(format: "%.0f m", gain)) }
                    LabeledContent(s.calories, value: String(format: "%.0f kcal", route.calories))
                    if route.steps > 0 { Text(s.stepsCount(route.steps)) }
                }
                if let buddy = route.buddyName, !buddy.isEmpty { LabeledContent(s.with, value: buddy) }
            }
            if !profile.isEmpty {
                Section(s.height) { HeightChart(profile: profile) }
            }
            let splits = manual ? [] : RunMath.kmSplitsSec(route.points)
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
            ShareRouteButton(s: s, route: route) { Image(systemName: "square.and.arrow.up") }
            Button(s.rename) { newTitle = route.title ?? ""; renaming = true }
            if route.manual == true { Button(s.manualEditRoute) { editing = true } }
        }
        .fullScreenCover(isPresented: $editing) {
            RouteEditorView(s: s, existing: route) { store.saveManual($0, replacing: route.id) }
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

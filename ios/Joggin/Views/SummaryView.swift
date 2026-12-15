import SwiftUI

/// Shown after Finish, as SummaryScreen on Android: same-route result (spoken once when the
/// voice coach is on), the map with medal corner and earlier best, the figures, the height
/// graph, then Share and Done.
struct SummaryView: View {
    let s: AppStrings
    let route: SavedRoute
    let language: AppLanguage
    @EnvironmentObject private var store: RouteStore
    @AppStorage("voiceCoach") private var voiceOn = false
    @AppStorage("show_old_route") private var showOld = true
    @Environment(\.dismiss) private var dismiss
    @State private var result: RouteResult?
    @State private var medalNote: String?
    @State private var coach: VoiceCoach?

    private var modes: [ActivityMode] {
        var seen: [ActivityMode] = []
        for t in route.activityTypes ?? [route.activityType] {
            if let m = ActivityMode(rawValue: t), !seen.contains(m) { seen.append(m) }
        }
        return seen.isEmpty ? [route.mode] : seen
    }

    var body: some View {
        let label = modes.map { s.modeLabel($0) }.joined(separator: " + ")
        let profile = RunStats.heightProfile(route.points)
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Text(s.complete(label)).font(.title.bold())
                Text(route.date.formatted(date: .complete, time: .shortened)).font(.footnote).foregroundStyle(.secondary)
                if let result { RouteBanner(s: s, deltaSec: result.deltaSec) }
                RouteMapView(s: s, route: route, oldPoints: showOld ? result?.best.points : nil)
                    .frame(height: 220)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                    .overlay(alignment: .topTrailing) {
                        CornerMedal(s: s, rank: result?.rank) { medalNote = $0 }
                            .clipShape(UnevenRoundedRectangle(topTrailingRadius: 12))
                    }
                if let result { OldRouteLegend(s: s, best: result.best, shown: $showOld) }
                BuddyRouteLegend(s: s, route: route)
                figures
                if !profile.isEmpty {
                    Text(s.height).font(.headline)
                    HeightChart(profile: profile)
                }
                HStack(spacing: 12) {
                    ShareLink(item: s.shareText(route)) {
                        Text("📤 \(s.share)").font(.headline).frame(maxWidth: .infinity).padding(.vertical, 14)
                    }
                    .buttonStyle(.bordered)
                    .simultaneousGesture(TapGesture().onEnded { store.markShared(route) })
                    Button { dismiss() } label: {
                        Text(s.done).font(.headline).frame(maxWidth: .infinity).padding(.vertical, 14)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(.green)
                }
            }
            .padding(24)
        }
        .task(id: route.id) {
            let r = route, all = store.routes
            result = await Task.detached(priority: .userInitiated) { SameRoute.result(r, history: all) }.value
            if let d = result?.deltaSec, voiceOn {
                let c = VoiceCoach()
                coach = c
                c.speak(s.spokenRouteText(d, finished: true), language: language)
            }
        }
        .onDisappear { coach?.stop() }
        .alert(medalNote ?? "", isPresented: Binding(get: { medalNote != nil }, set: { if !$0 { medalNote = nil } })) {
            Button("OK", role: .cancel) {}
        }
    }

    private var figures: some View {
        let km = route.distanceKm
        let boost = Medals.hillBoostKm(route.elevGain)
        return VStack(spacing: 12) {
            row("\(modes.map(\.emoji).joined())  \(s.activity)", modes.map { s.modeLabel($0) }.joined(separator: " + "))
            row("⏱  \(s.time)", RunMath.clock(route.durationSec))
            row("📍  \(s.distance)", String(format: "%.2f km", km))
            row("⚡  \(s.avgSpeed)", String(format: "%.1f %@", route.avgSpeed * 3.6, s.kmh))
            row("🔼  \(s.maxSpeed)", String(format: "%.1f %@", route.maxSpeed * 3.6, s.kmh))
            row("🔽  \(s.minSpeed)", String(format: "%.1f %@", route.minSpeed * 3.6, s.kmh))
            // Always listed, with a dash when no height was recorded.
            row("↗  \(s.climb)", route.elevGain.map { String(format: "%.0f %@", $0, s.metres) } ?? "—")
            row("↘  \(s.descent)", route.elevLoss.map { String(format: "%.0f %@", $0, s.metres) } ?? "—")
            if boost > 0 { row("⛰  \(s.hillBoost)", String(format: "+%.2f km", boost)) }
            row("👟  \(s.steps.prefix(1).uppercased() + s.steps.dropFirst())", "\(route.steps)")
            row("🔥  \(s.calories)", String(format: "%.0f kcal", route.calories))
        }
        .padding(20)
        .background(.background.secondary, in: RoundedRectangle(cornerRadius: 12))
    }

    private func row(_ label: String, _ value: String) -> some View {
        VStack(spacing: 12) {
            HStack {
                Text(label).font(.subheadline).foregroundStyle(.secondary)
                Spacer()
                Text(value).font(.subheadline.weight(.semibold).monospacedDigit())
            }
            Divider()
        }
    }
}

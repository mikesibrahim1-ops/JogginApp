import SwiftUI

/// Up to three exercise-target rings above the Start button (Android TargetRings.kt): today
/// first, then this week, then this month. Nothing shows without targets. Tapping opens the
/// Exercise Targets screen. Hidden with "Rings on the home screen" in Options.
struct TargetRingsView: View {
    let s: AppStrings
    @EnvironmentObject private var store: RouteStore
    @EnvironmentObject private var targets: TargetStore
    @AppStorage(TargetRingsView.storageKey) private var shown = true
    @AppStorage(AppTheme.storageKey) private var theme = AppTheme.forest.rawValue
    @State private var open = false

    static let storageKey = "show_target_rings"
    private static let maxRings = 3

    var body: some View {
        let order = TargetPeriod.allCases
        let progress = Targets.evaluate(targets.targets, routes: store.routes, repLog: targets.repLog,
                                        now: Date(), calendar: .current)
            .sorted { order.firstIndex(of: $0.target.period)! < order.firstIndex(of: $1.target.period)! }
            .prefix(Self.maxRings)
        if shown && !progress.isEmpty {
            Button { open = true } label: {
                HStack(alignment: .top) {
                    ForEach(Array(progress)) { ring($0).frame(maxWidth: .infinity) }
                }
                .padding(.vertical, 4)
            }
            .buttonStyle(.plain)
            .sheet(isPresented: $open) { NavigationStack { TargetsView(s: s) } }
        }
    }

    private func ring(_ p: TargetProgress) -> some View {
        let distance = p.target.type.isDistance
        let fmt: (Float) -> String = { distance ? String(format: "%.1f", $0) : String(Int($0)) }
        let value = "\(fmt(p.current))/\(fmt(p.target.amount))\(distance ? " km" : "")"
        let label = "\(s.exType(p.target.type)) · \(s.exPeriod(p.target.period))"
        let t = AppTheme.load(theme)
        return VStack(spacing: 4) {
            ZStack {
                Circle().stroke(Color.primary.opacity(0.18), lineWidth: 6)
                Circle().trim(from: 0, to: p.fraction)
                    .stroke(p.isMet ? Color(hex: 0x3F8B55) : t.primary, style: StrokeStyle(lineWidth: 6, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                Text(p.isMet ? "✓" : "\(Int(p.fraction * 100))%").font(.caption.bold())
            }
            .frame(width: 52, height: 52)
            Text(value).font(.caption2.weight(.semibold)).lineLimit(1)
            Text(label).font(.system(size: 10)).foregroundStyle(.secondary).lineLimit(1)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(label): \(value)")
    }
}

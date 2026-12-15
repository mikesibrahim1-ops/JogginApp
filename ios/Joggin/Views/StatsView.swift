import Charts
import SwiftUI

/// Records per activity type and trends across all of them (Android's 📊 panel).
struct StatsView: View {
    let s: AppStrings
    @EnvironmentObject private var store: RouteStore
    @Environment(\.dismiss) private var dismiss
    @State private var mode: ActivityMode = .run

    var body: some View {
        let rec = RunStats.records(store.routes, mode: mode)
        let tr = RunStats.trends(store.routes, now: Date(), calendar: .current)
        NavigationStack {
            List {
                Section(s.records) {
                    Picker("", selection: $mode) {
                        ForEach(ActivityMode.allCases) { Text("\($0.emoji) \(s.modeLabel($0))").tag($0) }
                    }
                    .pickerStyle(.segmented)
                    row(s.fastest1k, rec.fastest1kMs.map { RunMath.clock($0.value / 1000) }, rec.fastest1kMs?.timestamp)
                    row(s.fastest5k, rec.fastest5kMs.map { RunMath.clock($0.value / 1000) }, rec.fastest5kMs?.timestamp)
                    row(s.longestDistance, rec.longestKm.map { String(format: "%.2f km", $0.value) }, rec.longestKm?.timestamp)
                    row(s.longestTime, rec.longestDurationSec.map { RunMath.clock($0.value) }, rec.longestDurationSec?.timestamp)
                    row(s.biggestClimb, rec.biggestClimbM.map { String(format: "%.0f m", $0.value) }, rec.biggestClimbM?.timestamp)
                    row(s.mostSteps, rec.mostSteps.map { "\($0.value)" }, rec.mostSteps?.timestamp)
                }
                Section(s.trends) {
                    LabeledContent(s.thisWeek, value: String(format: "%.1f km", tr.thisWeekKm))
                    LabeledContent(s.thisMonth, value: String(format: "%.1f km", tr.thisMonthKm))
                    LabeledContent(s.currentStreak, value: s.days(tr.currentStreakDays))
                    LabeledContent(s.longestStreak, value: s.days(tr.longestStreakDays))
                    VStack(alignment: .leading) {
                        Text(s.last8Weeks).font(.caption).foregroundStyle(.secondary)
                        Chart(Array(tr.weeklyKm.enumerated()), id: \.offset) { i, km in
                            BarMark(x: .value("week", i), y: .value("km", km))
                                .foregroundStyle(i == tr.weeklyKm.count - 1 ? Color.green : Color.green.opacity(0.45))
                        }
                        .chartXAxis(.hidden)
                        .frame(height: 140)
                    }
                    .padding(.vertical, 4)
                }
            }
            .navigationTitle(s.statsTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { Button(s.done) { dismiss() } }
        }
    }

    private func row(_ label: String, _ value: String?, _ ts: Int64?) -> some View {
        HStack {
            Text(label)
            Spacer()
            VStack(alignment: .trailing) {
                Text(value ?? s.noRecordYet).monospacedDigit().foregroundStyle(value == nil ? .secondary : .primary)
                if let ts {
                    Text(Date(timeIntervalSince1970: Double(ts) / 1000).formatted(date: .abbreviated, time: .omitted))
                        .font(.caption2).foregroundStyle(.secondary)
                }
            }
        }
    }
}

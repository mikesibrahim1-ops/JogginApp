import SwiftUI

/// Exercise targets: reps logged by hand, walking/running distance read from activities.
struct TargetsView: View {
    let s: AppStrings
    @EnvironmentObject private var targets: TargetStore
    @EnvironmentObject private var store: RouteStore
    @State private var adding = false
    @State private var logging: ExerciseTarget?
    @State private var congrats: [CompletedTarget] = []

    var body: some View {
        let progress = targets.progress(routes: store.routes)
        List {
            if progress.isEmpty {
                Text(s.exerciseTargetsEmpty).foregroundStyle(.secondary)
            }
            ForEach(progress) { p in
                card(p)
                    .swipeActions { Button(s.delete, role: .destructive) { targets.delete(p.target) } }
            }
            Section(s.exPersonalTargets) {
                if targets.completed.isEmpty {
                    Text(s.exPersonalTargetsEmpty).font(.footnote).foregroundStyle(.secondary)
                }
                ForEach(targets.completed.prefix(50)) { c in
                    HStack {
                        Text(c.type.emoji)
                        Text("\(amountText(c.amount, c.type)) \(s.exType(c.type)) · \(s.exPeriod(c.period))")
                        Spacer()
                        Text(s.exAchievedOn(Date(timeIntervalSince1970: Double(c.achievedAt) / 1000)))
                            .font(.caption).foregroundStyle(.secondary)
                    }
                }
            }
        }
        .navigationTitle(s.exerciseTargets)
        .toolbar {
            Button { adding = true } label: { Image(systemName: "plus") }
                .disabled(targets.targets.count >= Targets.maxTargets)
                .accessibilityLabel(s.exAddTarget)
        }
        .sheet(isPresented: $adding) { NewTargetSheet(s: s) }
        .sheet(item: $logging) { t in LogRepsSheet(s: s, target: t) { checkCompletions() } }
        .onAppear { checkCompletions() }
        .alert(s.exCongratsTitle, isPresented: Binding(get: { !congrats.isEmpty }, set: { if !$0 { congrats = [] } })) {
            Button(s.done) {}
        } message: {
            Text(congrats.map { s.exCongratsBody(s.exType($0.type)) }.joined(separator: "\n"))
        }
    }

    private func checkCompletions() {
        let new = targets.recordCompletions(routes: store.routes)
        if !new.isEmpty { congrats = new }
    }

    private func amountText(_ a: Float, _ type: ExerciseType) -> String {
        type.isDistance ? String(format: "%g km", a) : "\(Int(a))"
    }

    private func card(_ p: TargetProgress) -> some View {
        let t = p.target
        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(t.type.emoji).font(.title2)
                VStack(alignment: .leading) {
                    Text(s.exType(t.type)).font(.headline)
                    Text(s.exPeriod(t.period)).font(.caption).foregroundStyle(.secondary)
                }
                Spacer()
                if !t.type.isDistance {
                    Button(s.exLog) { logging = t }.buttonStyle(.borderedProminent)
                }
            }
            ProgressView(value: p.fraction).tint(p.isMet ? .green : .accentColor)
            HStack {
                Text(t.type.isDistance ? s.exProgressKm(p.current, t.amount)
                                       : s.exProgressReps(Int(p.current), Int(t.amount)))
                    .font(.subheadline.monospacedDigit())
                Spacer()
                if p.isMet { Text(s.exDone).font(.subheadline).foregroundStyle(.green) }
                else if t.type.isDistance { Text(s.exAutoTracked).font(.caption).foregroundStyle(.secondary) }
            }
        }
        .padding(.vertical, 4)
    }
}

struct NewTargetSheet: View {
    let s: AppStrings
    @EnvironmentObject private var targets: TargetStore
    @Environment(\.dismiss) private var dismiss
    @State private var type: ExerciseType = .PUSHUPS
    @State private var period: TargetPeriod = .DAILY
    @State private var amount = ""

    private var value: Float? {
        guard let v = Float(amount.replacingOccurrences(of: ",", with: ".")), v > 0, v < 100_000 else { return nil }
        return v
    }

    var body: some View {
        NavigationStack {
            Form {
                Picker(s.exExerciseLabel, selection: $type) {
                    ForEach(ExerciseType.allCases) { Text("\($0.emoji) \(s.exType($0))").tag($0) }
                }
                Picker(s.exPeriodLabel, selection: $period) {
                    ForEach(TargetPeriod.allCases) { Text(s.exPeriod($0)).tag($0) }
                }
                .pickerStyle(.segmented)
                TextField(type.isDistance ? s.exAmountKm : s.exAmountReps, text: $amount)
                    .keyboardType(type.isDistance ? .decimalPad : .numberPad)
            }
            .navigationTitle(s.exNewTarget)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button(s.cancel) { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button(s.save) {
                        if let v = value { targets.add(ExerciseTarget(type: type, period: period, amount: v)) }
                        dismiss()
                    }
                    .disabled(value == nil)
                }
            }
        }
        .presentationDetents([.medium])
    }
}

struct LogRepsSheet: View {
    let s: AppStrings
    let target: ExerciseTarget
    let onLogged: () -> Void
    @EnvironmentObject private var targets: TargetStore
    @Environment(\.dismiss) private var dismiss
    @State private var count = 10

    var body: some View {
        NavigationStack {
            VStack(spacing: 20) {
                Text(target.type.emoji).font(.system(size: 56))
                Stepper(value: $count, in: 1...1000) {
                    Text("\(count)").font(.largeTitle.monospacedDigit().bold())
                }
                .padding(.horizontal, 40)
                HStack(spacing: 16) {
                    Button(s.exDeduct) { save(-count) }.buttonStyle(.bordered)
                    Button(s.exLog) { save(count) }.buttonStyle(.borderedProminent)
                }
            }
            .navigationTitle(s.exLogTitle(s.exType(target.type)))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(s.cancel) { dismiss() } } }
        }
        .presentationDetents([.medium])
    }

    private func save(_ n: Int) {
        targets.log(target.type, count: n)
        dismiss()
        onLogged()
    }
}

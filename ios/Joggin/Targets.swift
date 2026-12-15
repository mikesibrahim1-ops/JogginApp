import Foundation

/// Exercise targets, ported from Android ExerciseTargets.kt. JSON matches Android's Gson
/// output (enum names as strings, times in ms) so they travel in the same backup file.
enum ExerciseType: String, Codable, CaseIterable, Identifiable {
    case SITUPS, PUSHUPS, SQUATS, BICEP_CURLS, TRICEP_DIPS, LUNGES, CRUNCHES, BURPEES,
         JUMPING_JACKS, PLANK_SECONDS, WALKING, RUNNING
    var id: String { rawValue }
    var isDistance: Bool { self == .WALKING || self == .RUNNING }
    /// The activity type a distance target reads from (0 walk, 1 run).
    var activityMode: Int? { self == .WALKING ? 0 : self == .RUNNING ? 1 : nil }
    var emoji: String {
        switch self {
        case .SITUPS: return "🧎"
        case .PUSHUPS: return "💪"
        case .SQUATS: return "🏋️"
        case .BICEP_CURLS: return "💪"
        case .TRICEP_DIPS: return "🙆"
        case .LUNGES: return "🦵"
        case .CRUNCHES: return "🤸"
        case .BURPEES: return "🤾"
        case .JUMPING_JACKS: return "⭐"
        case .PLANK_SECONDS: return "🧘"
        case .WALKING: return "🚶"
        case .RUNNING: return "🏃"
        }
    }
}

enum TargetPeriod: String, Codable, CaseIterable, Identifiable {
    case DAILY, WEEKLY, MONTHLY
    var id: String { rawValue }
}

struct ExerciseTarget: Codable, Identifiable, Equatable {
    var id = UUID().uuidString
    var type: ExerciseType = .SITUPS
    var period: TargetPeriod = .DAILY
    /// Reps, seconds for plank, or km for distance types.
    var amount: Float = 0
    var createdAt = Int64(Date().timeIntervalSince1970 * 1000)
}

struct RepLogEntry: Codable, Identifiable, Equatable {
    var id = UUID().uuidString
    var type: ExerciseType = .SITUPS
    var count: Int = 0
    var timestamp = Int64(Date().timeIntervalSince1970 * 1000)
}

struct CompletedTarget: Codable, Identifiable, Equatable {
    var id = UUID().uuidString
    var targetId = ""
    var periodKey = ""
    var type: ExerciseType = .SITUPS
    var period: TargetPeriod = .DAILY
    var amount: Float = 0
    var achievedAt = Int64(Date().timeIntervalSince1970 * 1000)
}

struct TargetProgress: Identifiable {
    let target: ExerciseTarget
    let current: Float
    var id: String { target.id }
    var fraction: Double { target.amount <= 0 ? 0 : min(Double(current / target.amount), 1) }
    var isMet: Bool { target.amount > 0 && current >= target.amount }
}

enum Targets {
    static let maxTargets = 20

    /// Completed targets in buckets by when they were achieved, newest first (Android
    /// groupCompleted): Day, Week or Month.
    static func groupCompleted(_ done: [CompletedTarget], by period: TargetPeriod,
                               calendar cal: Calendar = .current) -> [(start: Date, items: [CompletedTarget])] {
        Dictionary(grouping: done) { periodStart(period, now: Date(timeIntervalSince1970: Double($0.achievedAt) / 1000), calendar: cal) }
            .map { (start: $0.key, items: $0.value.sorted { $0.achievedAt > $1.achievedAt }) }
            .sorted { $0.start > $1.start }
    }
    static func ms(_ d: Date) -> Int64 { Int64(d.timeIntervalSince1970 * 1000) }

    static func periodStart(_ p: TargetPeriod, now: Date, calendar cal: Calendar) -> Date {
        switch p {
        case .DAILY: cal.startOfDay(for: now)
        case .WEEKLY: cal.dateInterval(of: .weekOfYear, for: now)!.start
        case .MONTHLY: cal.dateInterval(of: .month, for: now)!.start
        }
    }

    /// Same key format as Android: "WEEKLY:<period start ms>".
    static func periodKey(_ p: TargetPeriod, now: Date, calendar cal: Calendar) -> String {
        "\(p.rawValue):\(ms(periodStart(p, now: now, calendar: cal)))"
    }

    /// Progress counts only this period and only since the target was made, so a new
    /// target starts at zero.
    static func evaluate(_ targets: [ExerciseTarget], routes: [SavedRoute], repLog: [RepLogEntry],
                         now: Date, calendar cal: Calendar) -> [TargetProgress] {
        let nowMs = ms(now)
        return targets.map { t in
            let start = max(ms(periodStart(t.period, now: now, calendar: cal)), t.createdAt)
            var current: Float = 0
            if let mode = t.type.activityMode {
                var km: Double = 0
                for r in routes where r.manual != true && r.timestamp >= start && r.timestamp <= nowMs {
                    let types: [Int] = r.activityTypes ?? [r.activityType]
                    if types.contains(mode) { km += r.distanceKm }
                }
                current = Float(km)
            } else {
                var reps: Int = 0
                for e in repLog where e.type == t.type && e.timestamp >= start && e.timestamp <= nowMs { reps += e.count }
                current = Float(reps)
            }
            return TargetProgress(target: t, current: max(current, 0))
        }
    }
}

/// Targets, the rep log and achieved targets, kept in one JSON file on this phone.
@MainActor
final class TargetStore: ObservableObject {
    private struct FileData: Codable {
        var targets: [ExerciseTarget] = []
        var repLog: [RepLogEntry] = []
        var completed: [CompletedTarget] = []
    }

    @Published private(set) var targets: [ExerciseTarget] = []
    @Published private(set) var repLog: [RepLogEntry] = []
    @Published private(set) var completed: [CompletedTarget] = []
    private let url: URL
    var calendar = Calendar.current

    init(fileName: String = "targets.json") {
        url = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent(fileName)
        if let data = try? Data(contentsOf: url), let f = try? JSONDecoder().decode(FileData.self, from: data) {
            targets = f.targets; repLog = f.repLog; completed = f.completed
        }
    }

    func add(_ t: ExerciseTarget) {
        guard targets.count < Targets.maxTargets else { return }
        targets.insert(t, at: 0); save()
    }

    func delete(_ t: ExerciseTarget) { targets.removeAll { $0.id == t.id }; save() }

    /// Positive adds reps, negative takes them off.
    func log(_ type: ExerciseType, count: Int) {
        guard count != 0 else { return }
        repLog.insert(RepLogEntry(type: type, count: count), at: 0)
        let cutoff = Targets.ms(Date()) - 400 * 86_400_000
        repLog.removeAll { $0.timestamp < cutoff }
        save()
    }

    func progress(routes: [SavedRoute], now: Date = Date()) -> [TargetProgress] {
        Targets.evaluate(targets, routes: routes, repLog: repLog, now: now, calendar: calendar)
    }

    /// Records each target met for the first time this period. Returns the new ones.
    @discardableResult
    func recordCompletions(routes: [SavedRoute], now: Date = Date()) -> [CompletedTarget] {
        var new: [CompletedTarget] = []
        for p in progress(routes: routes, now: now) where p.isMet {
            let key = Targets.periodKey(p.target.period, now: now, calendar: calendar)
            if completed.contains(where: { $0.targetId == p.target.id && $0.periodKey == key }) { continue }
            let c = CompletedTarget(targetId: p.target.id, periodKey: key, type: p.target.type,
                                    period: p.target.period, amount: p.target.amount, achievedAt: Targets.ms(now))
            completed.insert(c, at: 0)
            new.append(c)
        }
        if !new.isEmpty { save() }
        return new
    }

    /// Merges a backup's exercise data by id. Returns how many items were added.
    func importData(targets inT: [ExerciseTarget], repLog inR: [RepLogEntry], completed inC: [CompletedTarget]) -> Int {
        let tIds = Set(targets.map(\.id)), rIds = Set(repLog.map(\.id))
        let cIds = Set(completed.map(\.id)), cKeys = Set(completed.map { "\($0.targetId)|\($0.periodKey)" })
        let addT = inT.filter { !tIds.contains($0.id) }
        let addR = inR.filter { !rIds.contains($0.id) }
        let addC = inC.filter { !cIds.contains($0.id) && !cKeys.contains("\($0.targetId)|\($0.periodKey)") }
        targets = Array((addT + targets).prefix(Targets.maxTargets))
        repLog = (addR + repLog).sorted { $0.timestamp > $1.timestamp }
        completed = (addC + completed).sorted { $0.achievedAt > $1.achievedAt }
        save()
        return addT.count + addR.count + addC.count
    }

    private func save() {
        guard let data = try? JSONEncoder().encode(FileData(targets: targets, repLog: repLog, completed: completed)) else { return }
        try? data.write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    }
}

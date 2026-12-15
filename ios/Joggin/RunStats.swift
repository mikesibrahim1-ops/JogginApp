import Foundation

/// Personal records and trends, ported from Android RunStats.kt. Pure (now + calendar
/// passed in), tested in RunStatsTests.
struct RecordEntry<T> { let value: T; let timestamp: Int64 }

struct PersonalRecords {
    var fastest1kMs: RecordEntry<Int64>?
    var fastest5kMs: RecordEntry<Int64>?
    var longestKm: RecordEntry<Double>?
    var longestDurationSec: RecordEntry<Int64>?
    var biggestClimbM: RecordEntry<Float>?
    var mostSteps: RecordEntry<Int>?
}

struct Trends {
    /// Distance per calendar week, oldest first; the last is this week.
    var weeklyKm: [Double]
    var thisWeekKm: Double
    var thisMonthKm: Double
    var currentStreakDays: Int
    var longestStreakDays: Int
}

enum RunStats {
    /// The activity types a route counts as: a walk faster than 6.5 km/h counts as a run.
    static func type(of r: SavedRoute) -> ActivityMode {
        if r.mode == .walk && r.avgSpeed * 3.6 > RunMath.walkRunThresholdKmh { return .run }
        return r.mode
    }

    static func records(_ routes: [SavedRoute], mode: ActivityMode) -> PersonalRecords {
        let typed = routes.filter { $0.manual != true && type(of: $0) == mode }
        func best<T: Comparable>(_ pick: (SavedRoute) -> T?, lowerIsBetter: Bool) -> RecordEntry<T>? {
            let scored = typed.compactMap { r in pick(r).map { RecordEntry(value: $0, timestamp: r.timestamp) } }
            return lowerIsBetter ? scored.min { $0.value < $1.value } : scored.max { $0.value < $1.value }
        }
        return PersonalRecords(
            fastest1kMs: best({ RunMath.fastestSplitMs($0.points, targetKm: 1) }, lowerIsBetter: true),
            fastest5kMs: best({ RunMath.fastestSplitMs($0.points, targetKm: 5) }, lowerIsBetter: true),
            longestKm: best({ r -> Double? in let d = r.distanceKm; return d > 0 ? d : nil }, lowerIsBetter: false),
            longestDurationSec: best({ r -> Int64? in let s = r.durationSec; return s > 0 ? s : nil }, lowerIsBetter: false),
            biggestClimbM: best({ r -> Float? in (r.elevGain ?? 0) > 0 ? r.elevGain : nil }, lowerIsBetter: false),
            mostSteps: best({ r -> Int? in r.steps > 0 ? r.steps : nil }, lowerIsBetter: false))
    }

    static func trends(_ all: [SavedRoute], now: Date, calendar cal: Calendar, weeks: Int = 8) -> Trends {
        let routes = all.filter { $0.manual != true }
        let thisWeek = cal.dateInterval(of: .weekOfYear, for: now)!.start
        let starts = (0..<weeks).reversed().map { cal.date(byAdding: .weekOfYear, value: -$0, to: thisWeek)! }
        var weekly = [Double](repeating: 0, count: weeks)
        var monthKm = 0.0
        for r in routes {
            let km = r.distanceKm
            if let ws = cal.dateInterval(of: .weekOfYear, for: r.date)?.start, let i = starts.firstIndex(of: ws) {
                weekly[i] += km
            }
            if cal.isDate(r.date, equalTo: now, toGranularity: .month) && r.date <= now { monthKm += km }
        }

        let days = Set(routes.map { cal.startOfDay(for: $0.date) }).sorted()
        var longest = 0, run = 0
        var prev: Date?
        for d in days {
            run = (prev.flatMap { cal.date(byAdding: .day, value: 1, to: $0) } == d) ? run + 1 : 1
            longest = max(longest, run)
            prev = d
        }
        let daySet = Set(days)
        let today = cal.startOfDay(for: now)
        var cursor = daySet.contains(today) ? today : cal.date(byAdding: .day, value: -1, to: today)!
        var current = 0
        while daySet.contains(cursor) { current += 1; cursor = cal.date(byAdding: .day, value: -1, to: cursor)! }

        return Trends(weeklyKm: weekly, thisWeekKm: weekly.last ?? 0, thisMonthKm: monthKm,
                      currentStreakDays: current, longestStreakDays: longest)
    }

    /// Height against distance for the graph: (km, metres). Empty when there is too little.
    static func heightProfile(_ points: [Point]) -> [(km: Double, alt: Double)] {
        var out: [(Double, Double)] = []
        var km = 0.0
        for (i, p) in points.enumerated() {
            if i > 0 && p.afterPause != true { km += RunMath.haversineKm(points[i - 1], p) }
            if let a = p.alt { out.append((km, a)) }
        }
        return out.count >= 2 ? out : []
    }
}

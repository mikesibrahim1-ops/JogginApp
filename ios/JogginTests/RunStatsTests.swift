import XCTest
@testable import Joggin

final class RunStatsTests: XCTestCase {
    private var cal: Calendar = {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = TimeZone(identifier: "Europe/London")!
        c.firstWeekday = 2   // Monday
        return c
    }()

    /// A straight `km` route starting at `start`, 300 s per km.
    private func route(_ id: String, km: Double, start: Date, mode: ActivityMode = .run, manual: Bool? = nil) -> SavedRoute {
        let n = Int(km * 20)
        let t0 = Int64(start.timeIntervalSince1970 * 1000)
        let pts = (0...n).map { i in
            Point(lat: 51.5 + Double(i) * 50 / 111_195, lon: -0.1, timeMs: t0 + Int64(i) * 15_000, speed: 3.3)
        }
        return SavedRoute(id: id, points: pts, avgSpeed: 3.3, minSpeed: 3, maxSpeed: 4, calories: 0,
                          timestamp: t0, activityType: mode.rawValue, manual: manual)
    }

    private func day(_ y: Int, _ m: Int, _ d: Int, _ h: Int = 9) -> Date {
        cal.date(from: DateComponents(year: y, month: m, day: d, hour: h))!
    }

    func testRecordsPickBestAndSkipManualAndOtherTypes() {
        let routes = [
            route("a", km: 2, start: day(2026, 12, 1)),
            route("b", km: 6, start: day(2026, 12, 3)),
            route("c", km: 20, start: day(2026, 12, 4), manual: true),
            route("d", km: 30, start: day(2026, 12, 5), mode: .cycle),
        ]
        let r = RunStats.records(routes, mode: .run)
        XCTAssertEqual(r.longestKm?.value ?? 0, 6, accuracy: 0.05)
        XCTAssertEqual(r.longestKm?.timestamp, routes[1].timestamp)
        XCTAssertNotNil(r.fastest5kMs)
        XCTAssertNil(RunStats.records([routes[0]], mode: .run).fastest5kMs)
    }

    func testMostStepsSkipsZeroAndHandDrawn() {
        var a = route("a", km: 2, start: day(2026, 12, 1)); a.steps = 2400
        var b = route("b", km: 3, start: day(2026, 12, 2)); b.steps = 3100
        var c = route("c", km: 9, start: day(2026, 12, 3), manual: true); c.steps = 9000
        let d = route("d", km: 4, start: day(2026, 12, 4))          // no steps recorded
        let r = RunStats.records([a, b, c, d], mode: .run)
        XCTAssertEqual(r.mostSteps?.value, 3100)
        XCTAssertEqual(r.mostSteps?.timestamp, b.timestamp)
        XCTAssertNil(RunStats.records([d], mode: .run).mostSteps)
        XCTAssertTrue(AppStrings(lang: .english).shareText(b).hasSuffix("👟 3100 steps"))
    }

    func testFastWalkCountsAsRun() {
        var w = route("w", km: 1, start: day(2026, 12, 1), mode: .walk)
        w.avgSpeed = 2.5   // 9 km/h
        XCTAssertEqual(RunStats.type(of: w), .run)
    }

    func testTrendsWeeksMonthAndStreaks() {
        // Thu 10 Dec 2026 is "now". Mon 7 Dec starts this week.
        let now = day(2026, 12, 10, 18)
        let routes = [
            route("1", km: 3, start: day(2026, 12, 8)),
            route("2", km: 2, start: day(2026, 12, 9)),
            route("3", km: 1, start: day(2026, 12, 10)),
            route("4", km: 5, start: day(2026, 12, 2)),    // last week, same month
            route("5", km: 4, start: day(2026, 11, 20)),   // last month
            route("6", km: 4, start: day(2026, 11, 21)),
        ]
        let t = RunStats.trends(routes, now: now, calendar: cal)
        XCTAssertEqual(t.weeklyKm.count, 8)
        XCTAssertEqual(t.thisWeekKm, 6, accuracy: 0.05)
        XCTAssertEqual(t.weeklyKm[6], 5, accuracy: 0.05)
        XCTAssertEqual(t.thisMonthKm, 11, accuracy: 0.05)
        XCTAssertEqual(t.currentStreakDays, 3)
        XCTAssertEqual(t.longestStreakDays, 3)
    }

    func testStreakStillCountsIfLastRunWasYesterday() {
        let t = RunStats.trends([route("1", km: 1, start: day(2026, 12, 9))], now: day(2026, 12, 10, 8), calendar: cal)
        XCTAssertEqual(t.currentStreakDays, 1)
    }

    func testHeightProfile() {
        var r = route("h", km: 1, start: day(2026, 12, 1))
        for i in r.points.indices { r.points[i].alt = Double(i) }
        let p = RunStats.heightProfile(r.points)
        XCTAssertEqual(p.count, r.points.count)
        XCTAssertEqual(p.last!.km, 1, accuracy: 0.01)
        XCTAssertTrue(RunStats.heightProfile(route("x", km: 1, start: day(2026, 12, 1)).points).isEmpty)
    }
}


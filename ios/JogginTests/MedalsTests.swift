import XCTest
@testable import Joggin

final class MedalsTests: XCTestCase {
    private var cal: Calendar = {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = TimeZone(identifier: "Europe/London")!
        return c
    }()

    private func at(_ d: Int, _ h: Int = 10) -> Date { cal.date(from: DateComponents(year: 2026, month: 12, day: d, hour: h))! }

    /// `km` north from (lat, lon), 300 s per km, average speed 3.3 m/s unless given.
    private func route(_ id: String, km: Double, _ date: Date, _ mode: ActivityMode = .run,
                       speed: Float = 3.3, climb: Float? = nil, lat: Double = 51.5, lon: Double = -0.1) -> SavedRoute {
        let t0 = Int64(date.timeIntervalSince1970 * 1000)
        let pts = (0...Int(km * 20)).map { i in
            Point(lat: lat + Double(i) * 50 / 111_195, lon: lon, timeMs: t0 + Int64(i) * 15_000, speed: speed)
        }
        return SavedRoute(id: id, points: pts, avgSpeed: speed, minSpeed: 0, maxSpeed: speed, calories: 0,
                          timestamp: t0, activityType: mode.rawValue, elevGain: climb)
    }

    private func earned(_ routes: [SavedRoute]) -> [String: MedalProgress] {
        Dictionary(uniqueKeysWithValues: Medals.evaluate(routes, calendar: cal).map { ($0.id, $0) })
    }

    func testCatalogueMatchesAndroid() {
        XCTAssertEqual(Medals.all.count, 43)
        XCTAssertEqual(Set(Medals.all.map(\.id)).count, 43)
        XCTAssertTrue(Medals.all.allSatisfy { !$0.titleEl.isEmpty && !$0.descEl.isEmpty })
    }

    /// Android AchievementTransitionsTest: first look is silent, then only new medals alert, once.
    func testMedalTransitions() {
        let one = Medals.evaluate([route("r1", km: 1.2, at(1))], calendar: cal)
        let five = Medals.evaluate([route("r1", km: 1.2, at(1)), route("r2", km: 5.2, at(2))], calendar: cal)
        XCTAssertTrue(MedalTransitions.newlyEarned(nil, five).isEmpty)
        let base = MedalTransitions.earnedSnapshot(one)
        XCTAssertFalse(base.isEmpty)
        let fresh = MedalTransitions.newlyEarned(base, five)
        XCTAssertFalse(fresh.isEmpty)
        XCTAssertTrue(fresh.allSatisfy { $0.earned != nil && !base.contains($0.id) })
        XCTAssertTrue(MedalTransitions.newlyEarned(MedalTransitions.earnedSnapshot(five), five).isEmpty)
        XCTAssertEqual(AppStrings(lang: .english).achievementNotifBody("First Steps"), "You earned \"First Steps\"!")
    }

    /// Android achievementLadder: same category and unit, easiest first; none for specials.
    func testLadder() throws {
        let first = try XCTUnwrap(Medals.all.first { $0.id == "walk_first" })
        let ladder = Medals.ladder(first)
        XCTAssertTrue(ladder.contains { $0.id == "walk_first" } && ladder.contains { $0.id == "walk_5single" })
        XCTAssertTrue(ladder.allSatisfy { $0.unit == "km_single" && $0.category == .walking && $0.tier != .special })
        XCTAssertEqual(ladder.map(\.requirement), ladder.map(\.requirement).sorted())
        let special = try XCTUnwrap(Medals.all.first { $0.tier == .special })
        XCTAssertTrue(Medals.ladder(special).isEmpty)
    }

    func testNothingWithNoRoutes() {
        XCTAssertTrue(Medals.evaluate([], calendar: cal).allSatisfy { $0.earned == nil && $0.progress == 0 })
    }

    func testSingleTotalAndDayDistance() {
        let m = earned([route("a", km: 3, at(1)), route("b", km: 3, at(1, 18))])
        XCTAssertNotNil(m["run_first"]?.earned)
        XCTAssertNil(m["run_5single"]?.earned)
        XCTAssertEqual(m["run_5single"]!.progress, 0.6, accuracy: 0.02)
        XCTAssertEqual(m["run_5total"]?.earned, at(1, 18))   // crossed on the second run
        XCTAssertEqual(m["run_5day"]?.earned, cal.startOfDay(for: at(1)))
        XCTAssertNil(m["walk_first"]?.earned)
    }

    func testHillsCountExtraOnTotalsOnly() {
        // 4 km + 120 m climbed = 5.2 km for the total medal, but still 4 km in one event.
        let m = earned([route("a", km: 4, at(2), climb: 120)])
        XCTAssertNotNil(m["run_5total"]?.earned)
        XCTAssertNil(m["run_5single"]?.earned)
        XCTAssertNotNil(m["climb_100"]?.earned)
    }

    func testStreaksAndComeback() {
        let m = earned([route("1", km: 1, at(1)), route("2", km: 1, at(2)), route("3", km: 1, at(3)),
                        route("4", km: 1, at(12))])
        XCTAssertEqual(m["streak_2"]?.earned, cal.startOfDay(for: at(2)))
        XCTAssertEqual(m["run_streak3"]?.earned, cal.startOfDay(for: at(3)))
        XCTAssertNil(m["streak_7"]?.earned)
        XCTAssertEqual(m["streak_comeback"]?.earned, cal.startOfDay(for: at(12)))
    }

    func testSpecials() {
        var shared = route("s", km: 1, at(5, 6), .walk, speed: 1.4)
        shared.sharedAt = 1_765_000_000_000
        let m = earned([
            shared,                                                   // walk at 6am
            route("r", km: 1, at(6, 19), .run, speed: 3.5),          // fast run, evening
            route("c", km: 1, at(7, 9), .cycle, speed: 6, lat: 52.5),
            route("x", km: 1, at(8, 7), .walk, speed: 1.4, lat: 53.5),
            route("y", km: 1, at(8, 21), .walk, speed: 1.4),
        ])
        XCTAssertNotNil(m["walk_early"]?.earned)
        XCTAssertNotNil(m["walk_night"]?.earned)
        XCTAssertNotNil(m["run_speed"]?.earned)
        XCTAssertNil(m["cycle_speed"]?.earned)
        XCTAssertNotNil(m["special_social"]?.earned)
        XCTAssertNotNil(m["special_allround"]?.earned)
        XCTAssertNotNil(m["special_explore"]?.earned)
        XCTAssertEqual(m["special_sunrise"]?.earned, cal.startOfDay(for: at(8)))
    }

    func testManualRoutesEarnNothing() {
        var r = route("m", km: 30, at(1))
        r.manual = true
        XCTAssertTrue(Medals.evaluate([r], calendar: cal).allSatisfy { $0.earned == nil })
    }
}

import XCTest
@testable import Joggin

final class BackupTests: XCTestCase {
    func testReadsAndroidV3Envelope() {
        let json = """
        {"version":3,"buddyAppId":"abc","routes":[{"id":"r1","points":[{"lat":51.5,"lon":-0.1,"timeMs":0,"speed":0.0},
        {"lat":51.51,"lon":-0.1,"timeMs":60000,"speed":3.0,"afterPause":true}],"avgSpeed":3.0,"minSpeed":0.0,"maxSpeed":3.0,
        "calories":10.0,"timestamp":1765400000000,"activityType":0,"steps":120,"activityTypes":[0,1],"elevGain":4.5}],
        "exerciseTargets":[{"id":"t1","type":"PUSHUPS","period":"WEEKLY","amount":100.0,"createdAt":1765000000000}],
        "repLog":[{"id":"l1","type":"PUSHUPS","count":20,"timestamp":1765400000000}],
        "completedTargets":[{"id":"c1","targetId":"t1","periodKey":"WEEKLY:1764500000000","type":"PUSHUPS","period":"WEEKLY","amount":100.0,"achievedAt":1765400000000}],
        "buddyRecoveryKey":"k"}
        """
        let b = Backup.parse(Data(json.utf8))
        XCTAssertEqual(b?.routes?.count, 1)
        XCTAssertEqual(b?.routes?.first?.points.last?.afterPause, true)
        XCTAssertEqual(b?.routes?.first?.activityTypes, [0, 1])
        XCTAssertEqual(b?.exerciseTargets?.first?.type, .PUSHUPS)
        XCTAssertEqual(b?.exerciseTargets?.first?.period, .WEEKLY)
        XCTAssertEqual(b?.repLog?.first?.count, 20)
        XCTAssertEqual(b?.completedTargets?.first?.targetId, "t1")
    }

    func testReadsV2WithoutExerciseAndV1ArrayAndRejectsJunk() {
        let v2 = Backup.parse(Data(#"{"version":2,"routes":[]}"#.utf8))
        XCTAssertEqual(v2?.routes?.count, 0)
        XCTAssertNil(v2?.exerciseTargets)
        XCTAssertEqual(Backup.parse(Data("[]".utf8))?.routes?.count, 0)
        XCTAssertNil(Backup.parse(Data("hello".utf8)))
        XCTAssertNil(Backup.parse(Data(#"{"foo":1}"#.utf8)))
    }

    func testRoundTripUsesAndroidKeys() throws {
        let r = SavedRoute(id: "x", points: [Point(lat: 1, lon: 2, timeMs: 3, speed: 4, alt: 5, baro: true)],
                           avgSpeed: 1, minSpeed: 0, maxSpeed: 2, calories: 9, timestamp: 100, activityType: 2, title: "Hill")
        let t = ExerciseTarget(type: .PLANK_SECONDS, period: .MONTHLY, amount: 300)
        let data = try Backup.export(routes: [r], targets: [t], repLog: [], completed: [])
        let back = Backup.parse(data)
        XCTAssertEqual(back?.routes, [r])
        XCTAssertEqual(back?.exerciseTargets, [t])
        let obj = try JSONSerialization.jsonObject(with: data) as! [String: Any]
        XCTAssertEqual(obj["version"] as? Int, 3)
        let saved = (obj["exerciseTargets"] as! [[String: Any]])[0]
        XCTAssertEqual(saved["type"] as? String, "PLANK_SECONDS")
        XCTAssertEqual(saved["period"] as? String, "MONTHLY")
    }
}

final class TargetsTests: XCTestCase {
    private var cal: Calendar = {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = TimeZone(identifier: "Europe/London")!
        c.firstWeekday = 2
        return c
    }()
    private func at(_ d: Int, _ h: Int = 10) -> Date { cal.date(from: DateComponents(year: 2026, month: 12, day: d, hour: h))! }
    private func ms(_ d: Date) -> Int64 { Targets.ms(d) }

    private func walk(_ km: Double, _ date: Date, mode: Int = 0) -> SavedRoute {
        let t0 = ms(date)
        let pts = (0...Int(km * 20)).map { Point(lat: 51.5 + Double($0) * 50 / 111_195, lon: 0, timeMs: t0 + Int64($0) * 30_000, speed: 1.4) }
        return SavedRoute(id: UUID().uuidString, points: pts, avgSpeed: 1.4, minSpeed: 0, maxSpeed: 2, calories: 0,
                          timestamp: t0, activityType: mode)
    }

    func testRepsCountOnlyThisPeriodAndSinceCreated() {
        let t = ExerciseTarget(type: .PUSHUPS, period: .DAILY, amount: 50, createdAt: ms(at(10, 8)))
        let log = [
            RepLogEntry(type: .PUSHUPS, count: 30, timestamp: ms(at(10, 7))),   // before the target existed
            RepLogEntry(type: .PUSHUPS, count: 30, timestamp: ms(at(10, 9))),
            RepLogEntry(type: .PUSHUPS, count: 25, timestamp: ms(at(10, 11))),
            RepLogEntry(type: .PUSHUPS, count: -5, timestamp: ms(at(10, 12))),
            RepLogEntry(type: .SQUATS, count: 99, timestamp: ms(at(10, 12))),
        ]
        let p = Targets.evaluate([t], routes: [], repLog: log, now: at(10, 20), calendar: cal)[0]
        XCTAssertEqual(p.current, 50)
        XCTAssertTrue(p.isMet)
        // Next day starts again from zero.
        XCTAssertEqual(Targets.evaluate([t], routes: [], repLog: log, now: at(11, 9), calendar: cal)[0].current, 0)
    }

    func testDistanceTargetReadsMatchingActivities() {
        let t = ExerciseTarget(type: .WALKING, period: .WEEKLY, amount: 5, createdAt: ms(at(1)))
        let routes = [walk(2, at(7)), walk(2, at(9)), walk(3, at(9), mode: 1), walk(4, at(5))]  // Mon 7 starts the week
        let p = Targets.evaluate([t], routes: routes, repLog: [], now: at(10), calendar: cal)[0]
        XCTAssertEqual(Double(p.current), 4, accuracy: 0.05)
        XCTAssertFalse(p.isMet)
    }

    func testNeverNegative() {
        let t = ExerciseTarget(type: .SQUATS, period: .MONTHLY, amount: 10, createdAt: ms(at(1)))
        let p = Targets.evaluate([t], routes: [], repLog: [RepLogEntry(type: .SQUATS, count: -20, timestamp: ms(at(2)))],
                                 now: at(3), calendar: cal)[0]
        XCTAssertEqual(p.current, 0)
    }

    func testPeriodKeyMatchesAndroidFormat() {
        let key = Targets.periodKey(.WEEKLY, now: at(10), calendar: cal)
        XCTAssertEqual(key, "WEEKLY:\(ms(cal.startOfDay(for: at(7))))")
    }

    /// Android groupCompleted: buckets by when achieved, newest bucket first.
    func testGroupCompletedByDayAndMonth() {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(identifier: "Europe/London")!
        func at(_ m: Int, _ d: Int) -> Int64 {
            Int64(cal.date(from: DateComponents(year: 2026, month: m, day: d, hour: 12))!.timeIntervalSince1970 * 1000)
        }
        let done = [CompletedTarget(achievedAt: at(11, 2)), CompletedTarget(achievedAt: at(12, 3)),
                    CompletedTarget(achievedAt: at(12, 3) + 1000), CompletedTarget(achievedAt: at(12, 14))]
        let days = Targets.groupCompleted(done, by: .DAILY, calendar: cal)
        XCTAssertEqual(days.map(\.items.count), [1, 2, 1])
        XCTAssertTrue(zip(days, days.dropFirst()).allSatisfy { $0.start > $1.start })
        XCTAssertEqual(Targets.groupCompleted(done, by: .MONTHLY, calendar: cal).map(\.items.count), [3, 1])
    }
}
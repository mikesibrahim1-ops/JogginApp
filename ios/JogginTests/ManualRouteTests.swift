import XCTest
@testable import Joggin

/// Same cases as Android ManualRouteTest.kt.
final class ManualRouteTests: XCTestCase {
    private let start: Int64 = 1_700_000_000_000
    private let loop = RouteDraft().add(51.50, -0.12).add(51.51, -0.12).add(51.51, -0.10).close()

    func testClosingNeedsThreePointsAndEndsTheDrawing() {
        let two = RouteDraft().add(51.5, -0.1).add(51.6, -0.1)
        XCTAssertEqual(two, two.close())
        XCTAssertTrue(loop.closed && loop.finished)
        XCTAssertEqual(loop.points.first, loop.line.last)
    }

    func testDeletingKeepsTheDraftValid() {
        let open = loop.delete(1)
        XCTAssertFalse(open.closed)          // two points can't be a loop
        XCTAssertTrue(open.finished)
        XCTAssertFalse(open.delete(0).finished)
    }

    func testInsertOnTheClosingLineGoesLast() {
        XCTAssertEqual(loop.insert(3, 1.0, 2.0).points.last?.lat, 1.0)
    }

    func testBuiltRouteCarriesOnlyDistanceAndRoughTime() throws {
        let r = try XCTUnwrap(ManualRoute.build(id: "1", draft: loop, activityType: 1, startMs: start, durationMin: 30))
        XCTAssertEqual(r.manual, true)
        XCTAssertEqual(RunMath.movingDurationSec(r.points), 1800)
        XCTAssertEqual(RunMath.distanceKm(r.points), RunMath.distanceKm(loop.line), accuracy: 1e-9)
        for i in 1..<r.points.count { XCTAssertLessThanOrEqual(r.points[i - 1].timeMs, r.points[i].timeMs) }
        XCTAssertEqual(r.calories, 0)
        XCTAssertNil(r.elevGain)
        XCTAssertNil(ManualRoute.build(id: "x", draft: loop, activityType: 1, startMs: start, durationMin: 0))
    }

    func testEditingRoundTripsALoopAndSurvivesBackup() throws {
        let r = try XCTUnwrap(ManualRoute.build(id: "1", draft: loop, activityType: 0, startMs: start, durationMin: 10))
        let data = try Backup.export(routes: [r], targets: [], repLog: [], completed: [], buddyAppId: nil, buddyRecoveryKey: nil)
        let parsed = try XCTUnwrap(Backup.parse(data)?.routes?.first)
        XCTAssertEqual(parsed.manual, true)
        let draft = RouteDraft(of: parsed)
        XCTAssertTrue(draft.closed && draft.finished)
        XCTAssertEqual(draft.points.count, 3)
    }

    func testManualRoutesCountForNothing() throws {
        let routes = [
            try XCTUnwrap(ManualRoute.build(id: "1", draft: loop, activityType: 1, startMs: start, durationMin: 10)),
            try XCTUnwrap(ManualRoute.build(id: "2", draft: loop, activityType: 1, startMs: start + 3_600_000, durationMin: 9)),
        ]
        XCTAssertTrue(Medals.evaluate(routes).allSatisfy { $0.progress == 0 && $0.earned == nil })
        XCTAssertNil(RunStats.records(routes, mode: .run).longestKm)
        XCTAssertEqual(RunStats.trends(routes, now: Date(timeIntervalSince1970: Double(start) / 1000 + 7200),
                                       calendar: Calendar(identifier: .gregorian)).thisMonthKm, 0)
        XCTAssertTrue(SameRoute.medals(routes).isEmpty)
    }

    func testHitTestPrefersPointsThenLine() {
        let square = [CGPoint(x: 0, y: 0), CGPoint(x: 100, y: 0), CGPoint(x: 100, y: 100)]
        XCTAssertEqual(ManualRoute.hitTest(square, closed: false, at: CGPoint(x: 95, y: 3), radius: 20), .point(1))
        XCTAssertEqual(ManualRoute.hitTest(square, closed: false, at: CGPoint(x: 50, y: 5), radius: 20), .line(insertAt: 1))
        XCTAssertEqual(ManualRoute.hitTest(square, closed: false, at: CGPoint(x: 50, y: 50), radius: 20), .nothing)
        XCTAssertEqual(ManualRoute.hitTest(square, closed: true, at: CGPoint(x: 50, y: 50), radius: 20), .line(insertAt: 3))
    }
}

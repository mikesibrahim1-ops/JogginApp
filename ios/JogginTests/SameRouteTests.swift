import XCTest
@testable import Joggin

/// Same cases as Android SameRouteTest.kt, plus the height colours (Elevation.kt).
final class SameRouteTests: XCTestCase {
    typealias LL = (lat: Double, lon: Double)

    /// A path through `corners`, a point every ~22 m, `secPerPoint` apart.
    private func path(_ corners: [LL], secPerPoint: Int64 = 10) -> [Point] {
        var out: [LL] = [corners[0]]
        for k in 1..<corners.count {
            let a = corners[k - 1], b = corners[k]
            let n = Int(max(abs(b.lat - a.lat), abs(b.lon - a.lon)) / 0.0002)
            for i in 1...n {
                out.append((a.lat + (b.lat - a.lat) * Double(i) / Double(n), a.lon + (b.lon - a.lon) * Double(i) / Double(n)))
            }
        }
        return out.enumerated().map { i, c in Point(lat: c.lat, lon: c.lon, timeMs: Int64(i) * secPerPoint * 1000, speed: 2) }
    }

    private let start: LL = (51.500, -0.100)
    private let north: LL = (51.506, -0.100)
    private let east: LL = (51.506, -0.090)
    private let corner: LL = (51.500, -0.090)

    private func loop(_ secPerPoint: Int64 = 10) -> [Point] { path([start, north, east, corner, start], secPerPoint: secPerPoint) }

    private func run(_ id: Int64, _ points: [Point], type: Int = 1, manual: Bool? = nil) -> SavedRoute {
        SavedRoute(id: "r\(id)", points: points, avgSpeed: 3, minSpeed: 1, maxSpeed: 4, calories: 1,
                   timestamp: id, activityType: type, manual: manual)
    }

    private func shifted(_ points: [Point]) -> [Point] { points.map { var p = $0; p.lat += 0.0001; return p } }

    func testRepeatWithDriftIsRecognisedAndRanked() {
        let old = run(1, loop(10)), faster = run(2, shifted(loop(9)))
        let r = SameRoute.result(faster, history: [old, faster])
        XCTAssertEqual(r?.best.id, old.id)
        XCTAssertEqual(r?.rank, 1)
        XCTAssertLessThan(r?.deltaSec ?? 0, 0)
        XCTAssertEqual(SameRoute.medals([old, faster]), ["r2": 1, "r1": 2])
    }

    func testOnlyTheTwoFastestGetMedals() {
        let all = [run(1, loop(10)), run(2, loop(9)), run(3, loop(11))]
        XCTAssertEqual(SameRoute.medals(all), ["r2": 1, "r1": 2])
        let third = SameRoute.result(all[2], history: all)
        XCTAssertEqual(third?.rank, 3)
        XCTAssertGreaterThan(third?.deltaSec ?? 0, 0)
    }

    func testFirstAttemptAndLaterActivities() {
        let only = run(1, loop())
        XCTAssertNil(SameRoute.result(only, history: [only]))
        XCTAssertTrue(SameRoute.medals([only]).isEmpty)
        XCTAssertNil(SameRoute.result(only, history: [only, run(2, loop(9))]))
    }

    func testReverseAndOtherPathAreDifferent() {
        XCTAssertNil(SameRoute.result(run(2, path([start, corner, east, north, start])), history: [run(1, loop())]))
        XCTAssertNil(SameRoute.result(run(2, path([start, corner, east])), history: [run(1, path([start, north, east]))]))
    }

    func testOtherTypeAndHandDrawnAreNotCompared() {
        XCTAssertNil(SameRoute.result(run(2, loop(), type: 2), history: [run(1, loop(), type: 1)]))
        XCTAssertNil(SameRoute.result(run(2, loop()), history: [run(1, loop(), manual: true)]))
    }

    func testOutAndBackMatchesItself() {
        let there = path([start, north, start])
        XCTAssertNotNil(SameRoute.result(run(2, shifted(there)), history: [run(1, there)]))
    }

    // MARK: live comparison during an activity

    func testLiveSaysAheadWhenQuickerAtTheSamePlace() {
        let live = SameRoute.Live(history: [run(1, loop(10))])
        let full = loop(9), half = Array(full.prefix(full.count / 2))
        XCTAssertEqual(live.deltaSec(half, types: [1]), -Int64(half.count - 1))
    }

    func testLiveComparesWithTheBestAttempt() {
        let live = SameRoute.Live(history: [run(1, loop(12)), run(2, loop(8))])
        let full = loop(10), half = Array(full.prefix(full.count / 2))
        XCTAssertGreaterThan(live.deltaSec(half, types: [1]) ?? 0, 0)
    }

    func testLiveIsNilForOtherTypeOrOffRoute() {
        let live = SameRoute.Live(history: [run(1, loop(10))])
        let full = loop(10), half = Array(full.prefix(full.count / 2))
        XCTAssertNil(live.deltaSec(half, types: [2]))
        XCTAssertNil(live.deltaSec(half + path([north, (51.506, -0.110)]).dropFirst(), types: [1]))
    }

    func testSpokenRouteText() {
        let s = AppStrings(lang: .english)
        XCTAssertEqual(s.spokenRouteText(-25, finished: false), "Same route. 25 seconds ahead of your best.")
        XCTAssertEqual(s.liveRouteText(65), "1m 05s behind your best")
    }

    func testDeltaFormat() {
        XCTAssertEqual(SameRoute.delta(-25), "25s")
        XCTAssertEqual(SameRoute.delta(65), "1m 05s")
    }

    // MARK: height colours

    func testRisingRouteUsesEveryLevelLowToHigh() {
        var pts = path([start, north])
        for i in pts.indices { pts[i].alt = 100 + Double(i); pts[i].baro = true }
        let h = Heights.colouring(pts)!
        XCTAssertEqual(h.pieces.first?.level, 0)
        XCTAssertEqual(h.pieces.last?.level, Heights.levels - 1)
        XCTAssertEqual(h.lowM, 100)
        XCTAssertEqual(h.startM, 100)
        XCTAssertEqual(Set(h.pieces.map(\.level)).count, Heights.levels)
        // Neighbouring pieces share their end point, so the line has no gaps.
        for k in 1..<h.pieces.count {
            XCTAssertEqual(h.pieces[k - 1].coords.last!.lat, h.pieces[k].coords.first!.lat)
        }
    }

    func testFlatRouteIsMiddleAndNoHeightsIsNil() {
        var pts = path([start, north])
        XCTAssertNil(Heights.colouring(pts))
        for i in pts.indices { pts[i].alt = 50; pts[i].baro = true }
        let h = Heights.colouring(pts)!
        XCTAssertEqual(h.pieces.count, 1)
        XCTAssertEqual(h.pieces[0].level, Heights.levels / 2)
    }

    func testNothingJoinsAcrossAPause() {
        var pts = path([start, north])
        for i in pts.indices { pts[i].alt = 10; pts[i].baro = true }
        pts[pts.count / 2].afterPause = true
        XCTAssertEqual(Heights.colouring(pts)?.pieces.count, 2)
    }

    func testRelativeToStartAndColours() {
        XCTAssertEqual(Heights.relativeToStart(112.4, 100), "+12")
        XCTAssertEqual(Heights.relativeToStart(95.6, 100), "-4")
        XCTAssertEqual(Heights.relativeToStart(100.2, 100), "0")
        let low = Heights.rgb(0), high = Heights.rgb(Heights.levels - 1)
        XCTAssertEqual(low.g, 0x7D / 255.0, accuracy: 0.001)
        XCTAssertEqual(high.r, 0xC6 / 255.0, accuracy: 0.001)
    }
}

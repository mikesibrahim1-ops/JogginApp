import XCTest
@testable import Joggin

final class RunMathTests: XCTestCase {
    /// About 0.009 degrees of latitude is 1 km.
    private func line(km: Double, every stepM: Double = 50, secPerKm: Double = 300, startLat: Double = 51.5) -> [Point] {
        let n = Int(km * 1000 / stepM)
        return (0...n).map { i in
            let d = Double(i) * stepM
            return Point(lat: startLat + d / 111_195, lon: -0.1, timeMs: Int64(d / 1000 * secPerKm * 1000), speed: 3)
        }
    }

    func testDistanceOfStraightLine() {
        XCTAssertEqual(RunMath.distanceKm(line(km: 2)), 2.0, accuracy: 0.01)
    }

    func testNoDistanceOrTimeAcrossPause() {
        var a = line(km: 1)
        var b = line(km: 1, startLat: 52.0)       // far away: a car ride between
        let shift = a.last!.timeMs + 600_000       // 10 min break
        b = b.map { var p = $0; p.timeMs += shift; return p }
        b[0].afterPause = true
        a += b
        XCTAssertEqual(RunMath.distanceKm(a), 2.0, accuracy: 0.01)
        XCTAssertEqual(Double(RunMath.movingDurationSec(a)), 600, accuracy: 2)
        XCTAssertEqual(RunMath.segments(a).count, 2)
    }

    func testFastestSplit() {
        let ms = RunMath.fastestSplitMs(line(km: 3), targetKm: 1)
        XCTAssertNotNil(ms)
        XCTAssertEqual(Double(ms!) / 1000, 300, accuracy: 16)   // within one 50 m step
        XCTAssertNil(RunMath.fastestSplitMs(line(km: 0.5), targetKm: 1))
    }

    func testKmSplits() {
        let splits = RunMath.kmSplitsSec(line(km: 3.2))
        XCTAssertEqual(splits.count, 3)
        splits.forEach { XCTAssertEqual(Double($0), 300, accuracy: 16) }
    }

    func testElevationIgnoresNoise() {
        let alts: [Double] = [0, 1, 0, 1, 3, 5, 4, 6, 2]
        let pts = alts.enumerated().map { Point(lat: 51.5, lon: Double($0.offset) * 0.001, timeMs: Int64($0.offset * 1000), speed: 2, alt: $0.element, baro: true) }
        let e = RunMath.elevation(pts)!
        XCTAssertEqual(e.gain, 5, accuracy: 0.01)
        XCTAssertEqual(e.loss, 3, accuracy: 0.01)
    }

    func testPaceAndClock() {
        XCTAssertEqual(RunMath.pace(km: 2, sec: 660), "5:30")
        XCTAssertEqual(RunMath.pace(km: 0, sec: 60), "--")
        XCTAssertEqual(RunMath.clock(65), "01:05")
        XCTAssertEqual(RunMath.clock(3725), "1:02:05")
    }

    func testReadsAndroidJson() throws {
        let json = """
        [{"id":"a","points":[{"lat":51.5,"lon":-0.1,"timeMs":0,"speed":0.0},{"lat":51.51,"lon":-0.1,"timeMs":60000,"speed":3.1,"alt":12.0,"baro":true}],
          "avgSpeed":3.0,"minSpeed":0.0,"maxSpeed":4.0,"calories":50.0,"timestamp":1765400000000,"activityType":1,"steps":0,"buddyName":"Sam"}]
        """
        let routes = try JSONDecoder().decode([SavedRoute].self, from: Data(json.utf8))
        XCTAssertEqual(routes.first?.mode, .run)
        XCTAssertEqual(routes.first?.points.count, 2)
    }
}

final class PointFilterTests: XCTestCase {
    private func fix(_ i: Int, metres: Double, acc: Double = 5, speed: Double = 3) -> PointFilter.Fix {
        PointFilter.Fix(lat: 51.5 + metres / 111_195, lon: -0.1, timeMs: Int64(i * 3000), accuracyM: acc, speedMs: speed)
    }

    func testWarmupThenAccept() {
        var f = PointFilter()
        for i in 1...8 { XCTAssertEqual(f.offer(fix(i, metres: Double(i) * 10)), .dropped) }
        XCTAssertEqual(f.offer(fix(9, metres: 90)), .accepted(addedM: 0, speedMs: 0))
        guard case let .accepted(m, _) = f.offer(fix(10, metres: 100)) else { return XCTFail() }
        XCTAssertEqual(m, 10, accuracy: 0.1)
    }

    func testDropsPoorAccuracyAndTinyMoves() {
        var f = PointFilter()
        for i in 1...9 { _ = f.offer(fix(i, metres: 0)) }
        XCTAssertEqual(f.offer(fix(10, metres: 30, acc: 40)), .dropped)
        XCTAssertEqual(f.offer(fix(11, metres: 3)), .dropped)
    }

    func testImplausibleSpeedReplacedByImplied() {
        var f = PointFilter()
        for i in 1...9 { _ = f.offer(fix(i, metres: 0)) }
        guard case let .accepted(_, speed) = f.offer(fix(10, metres: 9, speed: 30)) else { return XCTFail() }
        XCTAssertEqual(speed, 3, accuracy: 0.1)   // 9 m in 3 s
    }
}

final class CoachTests: XCTestCase {
    func testKmCrossed() {
        XCTAssertEqual(VoiceCoach.kmCrossed(prevM: 990, newM: 1005), 1)
        XCTAssertNil(VoiceCoach.kmCrossed(prevM: 1005, newM: 1100))
    }

    func testCueWording() {
        let en = VoiceCoach.kmCue(AppStrings(lang: .english), km: 2, elapsedSec: 610, splitSec: 300)
        XCTAssertEqual(en, "2 kilometres. Time 10 minutes 10 seconds. Last kilometre 5 minutes.")
        let el = VoiceCoach.kmCue(AppStrings(lang: .greek), km: 1, elapsedSec: 3900, splitSec: 61)
        XCTAssertEqual(el, "1 χιλιόμετρο. Χρόνος 1 ώρα 5 λεπτά. Τελευταίο χιλιόμετρο 1 λεπτό 1 δευτερόλεπτο.")
    }
}

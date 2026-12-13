import XCTest
@testable import Joggin

final class UsernamesTests: XCTestCase {
    func testKeyShape() {
        XCTAssertEqual(Usernames.key("@Mike_1 "), "mike_1")
        XCTAssertEqual(Usernames.clean(" @Mike_1"), "Mike_1")   // capitals kept for display
        XCTAssertNil(Usernames.key("ab"))
        XCTAssertNil(Usernames.key("has space"))
        XCTAssertNil(Usernames.key(String(repeating: "a", count: 21)))
        XCTAssertNil(Usernames.key("ελληνικά"))
    }

    func testFilterSameAsAndroid() {
        XCTAssertTrue(Usernames.allowed("runner_jo"))
        XCTAssertTrue(Usernames.allowed("classic_jewels"))   // "jewel" is let through
        XCTAssertTrue(Usernames.allowed("bassist"))          // "ass" only as a word of its own
        XCTAssertFalse(Usernames.allowed("big_ass"))
        XCTAssertFalse(Usernames.allowed("ass99"))
        XCTAssertFalse(Usernames.allowed("admin"))
        XCTAssertFalse(Usernames.allowed("4dm1n"))           // digits as letters
        XCTAssertFalse(Usernames.allowed("j_o_g_g_i_n"))     // underscores between letters
        XCTAssertFalse(Usernames.allowed("sh1t_happens"))
    }

    func testBadgeFromServer() {
        XCTAssertEqual(BadgeStats.from(["km": 12, "activities": 3, "achievements": 5]),
                       BadgeStats(km: 12, activities: 3, achievements: 5))
        XCTAssertNil(BadgeStats.from(["km": 12, "activities": 3]))
        XCTAssertNil(BadgeStats.from(["km": -1, "activities": 3, "achievements": 5]))
        XCTAssertNil(BadgeStats.from("nope"))
    }

    func testBadgeLeavesOutCyclingAndHandDrawn() {
        let p = [Point(lat: 51.5, lon: 0, timeMs: 0, speed: 0), Point(lat: 51.52, lon: 0, timeMs: 600_000, speed: 3)]
        func route(_ type: Int, manual: Bool? = nil) -> SavedRoute {
            var r = SavedRoute(id: UUID().uuidString, points: p, avgSpeed: 3, minSpeed: 0, maxSpeed: 3, calories: 1,
                               timestamp: 1_765_000_000_000, activityType: type)
            r.manual = manual
            return r
        }
        let b = BadgeStats.from(routes: [route(0), route(1), route(2), route(0, manual: true)])
        XCTAssertEqual(b.activities, 2)
        XCTAssertEqual(b.km, 4)   // 2 × ~2.2 km, rounded down
    }

    func testThumbnailIsSmallSquare() throws {
        let big = UIGraphicsImageRenderer(size: CGSize(width: 900, height: 600)).image { ctx in
            UIColor.red.setFill(); ctx.fill(CGRect(x: 0, y: 0, width: 900, height: 600))
        }
        let b64 = try XCTUnwrap(PhotoThumbnail.make(big))
        XCTAssertLessThanOrEqual(b64.count, 40_000)
        let back = try XCTUnwrap(PhotoThumbnail.decode(b64))
        XCTAssertEqual(back.size.width, 128)
        XCTAssertEqual(back.size.height, 128)
        XCTAssertNil(PhotoThumbnail.decode("not base64"))
    }
}

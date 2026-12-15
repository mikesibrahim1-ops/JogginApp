import XCTest
@testable import Joggin

/// Same cases as Android BuddyTransitionsTest.kt (the location-request cooldown is tested
/// in BuddyTests).
final class BuddyTransitionsTests: XCTestCase {
    private let now = Date(timeIntervalSince1970: 1_800_000_000)
    private var nowMs: Int64 { Int64(now.timeIntervalSince1970 * 1000) }

    private func pending(_ id: String, _ count: Int = 1) -> BuddyLink {
        BuddyLink(linkId: id, a: "req", b: "me", state: .pending, fromName: "Sam", reqCount: count)
    }

    /// A buddy; `live` = both sharing with a fresh fix.
    private func buddy(_ id: String, _ name: String = "", live: Bool = false) -> BuddyView {
        let link = BuddyLink(linkId: "me_\(id)", a: "me", b: id, state: .accepted,
                             shareA: live ? now : nil, shareB: live ? now : nil)
        return BuddyView(user: BuddyUser(appId: id, displayName: name, sharing: live), link: link,
                         location: live ? BuddyLocation(lat: 51, lon: 0, at: now.addingTimeInterval(-60)) : nil,
                         iShare: live, theyShare: live)
    }

    // MARK: requests

    func testFirstPendingSnapshotIsSilent() {
        XCTAssertTrue(BuddyTransitions.pendingEvents(nil, [pending("x_y")]).isEmpty)
    }

    func testNewRequestAlerts() {
        let ev = BuddyTransitions.pendingEvents([:], [pending("x_y")])
        XCTAssertEqual(ev, [.requestReceived(pending("x_y"))])
    }

    func testUnchangedRequestIsSilentAndReRequestAlertsWithinCap() {
        XCTAssertTrue(BuddyTransitions.pendingEvents(["x_y": 1], [pending("x_y", 1)]).isEmpty)
        XCTAssertEqual(BuddyTransitions.pendingEvents(["x_y": 1], [pending("x_y", 2)]).count, 1)
        XCTAssertTrue(BuddyTransitions.pendingEvents(["x_y": 2], [pending("x_y", 3)]).isEmpty)   // over the cap
    }

    func testPendingSnapshot() {
        XCTAssertEqual(BuddyTransitions.pendingSnapshot([pending("x_y", 2), pending("p_q")]), ["x_y": 2, "p_q": 1])
    }

    func testPhoneSideCapTwoPerRequestPerDay() throws {
        let first = try XCTUnwrap(BuddyTransitions.recordRequestAlert([], linkId: "x_y", nowMs: nowMs))
        let second = try XCTUnwrap(BuddyTransitions.recordRequestAlert(first, linkId: "x_y", nowMs: nowMs))
        XCTAssertEqual(second.count, 2)      // same millisecond still counts twice
        XCTAssertNil(BuddyTransitions.recordRequestAlert(second, linkId: "x_y", nowMs: nowMs + 1000))
        XCTAssertEqual(BuddyTransitions.recordRequestAlert(second, linkId: "p_q", nowMs: nowMs + 1000)?.count, 3)
        // A day later the old alerts have expired.
        let later = nowMs + BuddyConstants.requestAlertWindowMs
        XCTAssertEqual(BuddyTransitions.recordRequestAlert(second, linkId: "x_y", nowMs: later), ["x_y@\(later)"])
    }

    // MARK: accepted / unlinked

    func testBuddyEvents() {
        XCTAssertTrue(BuddyTransitions.buddyEvents(nil, [buddy("id1", "Alice")]).isEmpty)
        XCTAssertEqual(BuddyTransitions.buddyEvents([], [buddy("id1", "Alice")]), [.accepted(appId: "id1", name: "Alice")])
        XCTAssertEqual(BuddyTransitions.buddyEvents([], [buddy("abcdef1234567890")]),
                       [.accepted(appId: "abcdef1234567890", name: "abcdef…7890")])
        XCTAssertEqual(BuddyTransitions.buddyEvents(["id2"], [], previous: [buddy("id2", "Bob")]), [.unlinked(name: "Bob")])
        XCTAssertTrue(BuddyTransitions.buddyEvents(["id1"], [buddy("id1", "Alice")]).isEmpty)
        XCTAssertEqual(BuddyTransitions.buddySnapshot([buddy("id1"), buddy("id2")]), ["id1", "id2"])
    }

    // MARK: online

    func testOnlineEvents() {
        XCTAssertTrue(BuddyTransitions.onlineEvents(nil, [buddy("id1", "Alice", live: true)], now: now).isEmpty)
        XCTAssertTrue(BuddyTransitions.onlineEvents([], [buddy("id1", "Alice")], now: now).isEmpty)        // not live
        XCTAssertEqual(BuddyTransitions.onlineEvents([], [buddy("id1", "Alice", live: true)], now: now),
                       [.cameOnline(appId: "id1", name: "Alice")])
        XCTAssertTrue(BuddyTransitions.onlineEvents(["id1"], [buddy("id1", "Alice", live: true)], now: now).isEmpty)
        XCTAssertEqual(BuddyTransitions.onlineSnapshot([buddy("id1", live: true), buddy("id2")], now: now), ["id1"])
    }

    func testOnlineAlertsOnceUntilOfflineAgain() {
        let live = [buddy("id1", "Alice", live: true)]
        let e1 = BuddyTransitions.onlineEvents([], live, now: now)
        let e2 = BuddyTransitions.onlineEvents(BuddyTransitions.onlineSnapshot(live, now: now), live, now: now)
        XCTAssertEqual(e1.count, 1)
        XCTAssertTrue(e2.isEmpty)
    }

    func testShortAppId() {
        XCTAssertEqual(BuddyTransitions.shortAppId("short"), "short")
        XCTAssertEqual(BuddyTransitions.shortAppId("abcdef1234567890"), "abcdef…7890")
    }
}

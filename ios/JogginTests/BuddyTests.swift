import CoreLocation
import XCTest
@testable import Joggin

final class BuddyTests: XCTestCase {
    private let id = "0123456789abcdef0123456789abcdef"

    func testInviteRoundTripBothForms() {
        let now = Date(timeIntervalSince1970: 1_765_000_000)
        XCTAssertEqual(BuddyInvite.parse(BuddyInvite.appLink(id, now: now), now: now), .valid(appId: id))
        XCTAssertEqual(BuddyInvite.parse(BuddyInvite.httpsLink(id, now: now), now: now), .valid(appId: id))
    }

    func testInviteMatchesAndroidFormat() {
        // Exactly what BuddyInvite.kt builds, so links cross between the two apps.
        let now = Date(timeIntervalSince1970: 1_765_000_000)
        XCTAssertEqual(BuddyInvite.appLink(id, now: now), "joggin://buddy/v1/\(id)?exp=1765604800000")
        XCTAssertEqual(BuddyInvite.parse("https://joggin-a69a7.web.app/buddy?id=\(id)&exp=1765604800000&app=play", now: now),
                       .valid(appId: id))
    }

    func testInviteExpiredAndMalformed() {
        let later = Date(timeIntervalSince1970: 1_765_000_000 + 8 * 24 * 3600)
        let link = BuddyInvite.appLink(id, now: Date(timeIntervalSince1970: 1_765_000_000))
        XCTAssertEqual(BuddyInvite.parse(link, now: later), .expired)
        XCTAssertEqual(BuddyInvite.parse("joggin://buddy/v1/\(id)"), .malformed)        // no exp
        XCTAssertEqual(BuddyInvite.parse("joggin://other/v1/\(id)?exp=9999999999999"), .malformed)
        XCTAssertEqual(BuddyInvite.parse("mailto:x@y.z"), .malformed)
    }

    func testCodeFormatAndNormalize() {
        XCTAssertEqual(BuddyCode.format(id), "0123 4567 89ab cdef 0123 4567 89ab cdef")
        XCTAssertEqual(BuddyCode.normalize("0123 4567-89AB cdef 0123 4567 89ab cdef"), id)
        XCTAssertTrue(BuddyCode.isValid(id))
        XCTAssertFalse(BuddyCode.isValid("xyz"))
        XCTAssertFalse(BuddyCode.isValid(String(id.dropLast()) + "g"))
    }

    func testLinkIdIsSortedPair() {
        XCTAssertEqual(buddyLinkId("b", "a"), "a_b")
        XCTAssertEqual(buddyLinkId("a", "b"), "a_b")
    }

    func testDecisionsMatchAndroid() {
        XCTAssertEqual(BuddyLinkDecisions.inviteAction(me: "me", state: .accepted, b: "x"), .alreadyConnected)
        XCTAssertEqual(BuddyLinkDecisions.inviteAction(me: "me", state: .pending, b: "me"), .acceptExisting)
        XCTAssertEqual(BuddyLinkDecisions.inviteAction(me: "me", state: .pending, b: "other"), .sendRequest)
        XCTAssertEqual(BuddyLinkDecisions.inviteAction(me: "me", state: nil, b: nil), .sendRequest)
        XCTAssertEqual(BuddyLinkDecisions.requestAction(nil), .createNew)
        XCTAssertEqual(BuddyLinkDecisions.requestAction(.declined), .recreatePending)
        XCTAssertEqual(BuddyLinkDecisions.requestAction(.removed), .recreatePending)
        XCTAssertEqual(BuddyLinkDecisions.requestAction(.pending), .bumpExisting)
        XCTAssertEqual(BuddyLinkState.parse("weird"), .pending)
        XCTAssertNil(BuddyLinkState.parse(nil))
    }

    func testBuddyViewLiveOnlyWhenBothShareAndFresh() {
        let now = Date()
        let link = BuddyLink(linkId: "a_b", a: "a", b: "b", state: .accepted, shareA: now, shareB: now)
        var v = BuddyView(user: BuddyUser(appId: "b", sharing: true), link: link,
                          location: BuddyLocation(lat: 51, lon: 0, at: now.addingTimeInterval(-60)),
                          iShare: link.iShare("a"), theyShare: link.theyShare("a"))
        XCTAssertTrue(v.isLive(now: now))
        v.location?.at = now.addingTimeInterval(-16 * 60)
        XCTAssertFalse(v.isLive(now: now))
        v.location?.at = now
        v.theyShare = false
        XCTAssertFalse(v.isLive(now: now))
    }

    func testLiveWriteGate() {
        var gate = LiveWriteGate()
        let t0 = Date(timeIntervalSince1970: 1_000_000)
        func at(_ sec: Double, north m: Double) -> CLLocation {
            CLLocation(coordinate: .init(latitude: 51.5 + m / 111_320, longitude: 0), altitude: 0,
                       horizontalAccuracy: 5, verticalAccuracy: 5, timestamp: t0.addingTimeInterval(sec))
        }
        XCTAssertTrue(gate.shouldWrite(at(0, north: 0)))      // first fix
        XCTAssertFalse(gate.shouldWrite(at(5, north: 50)))    // under 10 s
        XCTAssertFalse(gate.shouldWrite(at(20, north: 3)))    // moved under 10 m
        XCTAssertTrue(gate.shouldWrite(at(25, north: 30)))    // moved enough
        XCTAssertTrue(gate.shouldWrite(at(90, north: 30)))    // heartbeat while still
    }

    func testRecoveryKeyMovesOutOfUserDefaults() {
        let d = UserDefaults(suiteName: "buddy-test-\(UUID().uuidString)")!
        let old = String(repeating: "ab", count: 32)
        d.set(old, forKey: "buddy_recovery_key")
        let secrets = MemorySecretStore()
        let ident = BuddyIdentity(defaults: d, secrets: secrets)
        XCTAssertEqual(ident.recoveryKey, old)
        XCTAssertNil(d.string(forKey: "buddy_recovery_key"))
        XCTAssertEqual(secrets.get("buddy_recovery_key"), old)
    }

    func testIdentityRecoveryKeyFlow() {
        let d = UserDefaults(suiteName: "buddy-test-\(UUID().uuidString)")!
        let ident = BuddyIdentity(defaults: d, secrets: MemorySecretStore())
        let appId = ident.ensureId()
        XCTAssertTrue(appId.range(of: "^[0-9a-f]{32}$", options: .regularExpression) != nil)
        XCTAssertEqual(ident.ensureId(), appId)
        let key = ident.ensureRecoveryKey()
        XCTAssertTrue(BuddyIdentity.isValidKey(key))
        let next = ident.newPendingRecoveryKey()
        ident.promotePendingRecoveryKey()
        XCTAssertEqual(ident.recoveryKey, next)
        XCTAssertNil(ident.pendingRecoveryKey)
        ident.adopt(appId: id, recoveryKey: "bad")
        XCTAssertEqual(ident.appId, id)
        XCTAssertNil(ident.recoveryKey)
        XCTAssertTrue(ident.isRestorePending)
        XCTAssertNotEqual(ident.replaceRefusedId(), id)
        XCTAssertFalse(ident.isRestorePending)
    }

    func testCheerRateLimit() {
        var limit = CheerRateLimit()
        let t0 = Date(timeIntervalSince1970: 1_765_000_000)
        XCTAssertEqual(limit.decide("b1", now: t0), .allowed)
        XCTAssertEqual(limit.decide("b1", now: t0.addingTimeInterval(10)), .cooldown)
        XCTAssertEqual(limit.decide("b2", now: t0.addingTimeInterval(10)), .allowed)   // per buddy
        var sent = 1
        var t = t0
        while sent < CheerRateLimit.dailyCap {
            t = t.addingTimeInterval(31)
            XCTAssertEqual(limit.decide("b1", now: t), .allowed)
            sent += 1
        }
        XCTAssertEqual(limit.decide("b1", now: t.addingTimeInterval(31)), .dailyCap)
    }

    func testBackupCarriesBuddyIdentityLikeAndroid() throws {
        let data = try Backup.export(routes: [], targets: [], repLog: [], completed: [],
                                     buddyAppId: id, buddyRecoveryKey: String(repeating: "a", count: 64))
        let json = try XCTUnwrap(JSONSerialization.jsonObject(with: data) as? [String: Any])
        XCTAssertEqual(json["buddyAppId"] as? String, id)                 // Android field names
        XCTAssertEqual((json["buddyRecoveryKey"] as? String)?.count, 64)
        let back = Backup.parse(data)
        XCTAssertEqual(back?.buddyAppId, id)
        XCTAssertNil(Backup.parse(try Backup.export(routes: [], targets: [], repLog: [], completed: []))?.buddyAppId)
    }

    func testWebLinkTokenAndUrl() {
        let t = LiveWebLink.newToken()
        XCTAssertEqual(t.count, 22)                                     // same shape as ShareToken.kt
        XCTAssertNotNil(t.range(of: "^[A-Za-z0-9_-]{22}$", options: .regularExpression))
        XCTAssertNotEqual(t, LiveWebLink.newToken())
        XCTAssertEqual(LiveWebLink.url("abc"), "https://joggin-a69a7.web.app/s?t=abc")
        let now = Date()
        XCTAssertEqual(LiveWebLink.remaining(until: now.addingTimeInterval(-5), now: now), 0)
        XCTAssertEqual(ShareLinkSection.minutes(3600), "1 h 0 min")
        XCTAssertEqual(ShareLinkSection.minutes(47 * 60 + 30), "47 min")
    }

    func testSha256MatchesRulesFormat() {
        XCTAssertEqual(BuddyIdentity.sha256Hex("abc"),
                       "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
    }
}

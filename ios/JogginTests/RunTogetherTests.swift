import XCTest
@testable import Joggin

final class RunTogetherTests: XCTestCase {
    private let now = Date(timeIntervalSince1970: 1_765_000_000)

    private func signal(_ kind: RunSignalKind, from: String = "bob", invite: String = "inv-1", age: TimeInterval = 5) -> RunSignal {
        RunSignal(id: UUID().uuidString, fromAppId: from, fromName: "", kind: kind, inviteId: invite,
                  activityType: 0, at: now.addingTimeInterval(-age))
    }

    private var waitingOnBob: OutgoingRunInvite {
        OutgoingRunInvite(inviteId: "inv-1", invitees: [Invitee(appId: "bob", name: "Bob")], activityType: 0)
    }

    // MARK: runsWith (Android InviteRulesTest)

    private func together(_ id: String, _ ts: Int64, name: String? = nil, partner: String? = nil, withBuddy: Bool = true) -> SavedRoute {
        var r = SavedRoute(id: id, points: [], avgSpeed: 0, minSpeed: 0, maxSpeed: 0, calories: 0, timestamp: ts)
        r.buddyPoints = withBuddy ? [Point(lat: 51, lon: 0, timeMs: 1, speed: 0), Point(lat: 51.001, lon: 0, timeMs: 2, speed: 0)] : nil
        r.buddyName = name
        r.partnerAppId = partner
        return r
    }

    func testRunsWithMatchesByAppIdNewestFirst() {
        let routes = [together("a", 1, name: "Peach", partner: "peach"), together("b", 3, name: "Peach", partner: "peach"),
                      together("c", 2, name: "Peach", partner: "other")]
        XCTAssertEqual(RunTogether.runsWith(routes, buddyAppId: "peach", buddyName: "Peach").map(\.id), ["b", "a"])
    }

    func testRunsWithOlderSavesMatchByNameAndIdBeatsName() {
        XCTAssertEqual(RunTogether.runsWith([together("old", 1, name: " peach "), together("x", 2, name: "Plum")],
                                            buddyAppId: "peach", buddyName: "Peach").map(\.id), ["old"])
        XCTAssertTrue(RunTogether.runsWith([together("same-name", 1, name: "Peach", partner: "someone-else")],
                                           buddyAppId: "peach", buddyName: "Peach").isEmpty)
    }

    func testRunsWithSoloAndBlankNamesNeverMatch() {
        let routes = [together("solo", 1, name: "Peach", withBuddy: false), together("blank", 2, name: "")]
        XCTAssertTrue(RunTogether.runsWith(routes, buddyAppId: "peach", buddyName: "").isEmpty)
        XCTAssertTrue(RunTogether.runsWith(Array(routes.prefix(1)), buddyAppId: "peach", buddyName: "Peach").isEmpty)
    }

    func testInviteShownUnlessStaleOrCrossed() {
        XCTAssertEqual(RunTogether.decide(signal(.invite), outgoing: nil, incoming: nil, now: now), .showInvite)
        XCTAssertEqual(RunTogether.decide(signal(.invite, age: 121), outgoing: nil, incoming: nil, now: now), .ignore)
        // Both tapped invite at once: straight to the walk.
        XCTAssertEqual(RunTogether.decide(signal(.invite, invite: "theirs"), outgoing: waitingOnBob, incoming: nil, now: now),
                       .acceptCrossedInvite)
    }

    func testOnlyInviteesAnswerOnce() {
        XCTAssertEqual(RunTogether.decide(signal(.accept), outgoing: waitingOnBob, incoming: nil, now: now), .outgoingAccepted)
        XCTAssertEqual(RunTogether.decide(signal(.decline), outgoing: waitingOnBob, incoming: nil, now: now), .outgoingDeclined)
        XCTAssertEqual(RunTogether.decide(signal(.accept, from: "eve"), outgoing: waitingOnBob, incoming: nil, now: now), .ignore)
        XCTAssertEqual(RunTogether.decide(signal(.accept, invite: "old"), outgoing: waitingOnBob, incoming: nil, now: now), .ignore)
        let answered = waitingOnBob.answered("bob", .accepted)
        XCTAssertTrue(answered.finished)
        XCTAssertEqual(RunTogether.decide(signal(.accept), outgoing: answered, incoming: nil, now: now), .ignore)
        XCTAssertEqual(answered.answered("bob", .declined).joined.count, 1)   // a later answer changes nothing
    }

    func testOnlyTheInviterCancels() {
        let open = signal(.invite)
        XCTAssertEqual(RunTogether.decide(signal(.cancel), outgoing: nil, incoming: open, now: now), .incomingCancelled)
        XCTAssertEqual(RunTogether.decide(signal(.cancel, from: "eve"), outgoing: nil, incoming: open, now: now), .ignore)
    }

    func testBlockReasons() {
        XCTAssertEqual(RunTogether.blockReason("bob", outgoing: waitingOnBob, idle: true), .waitingOnThis)
        XCTAssertEqual(RunTogether.blockReason("amy", outgoing: waitingOnBob, idle: true), .otherInviteOut)
        XCTAssertEqual(RunTogether.blockReason("amy", outgoing: nil, idle: false), .busy)
        XCTAssertNil(RunTogether.blockReason("amy", outgoing: nil, idle: true))
    }

    func testMultiwalkMaskMatchesAndroid() {
        let id = "0123456789abcdef0123456789abcdef"
        // sha256("joggin-multiwalk:inv-1:<id>") cut to 32 hex, as MultiwalkGroup.kt makes it.
        XCTAssertEqual(MultiwalkGroup.mask(inviteId: "inv-1", appId: id), "11a809dd428e85dce3fef5b17fa41c5c")
        let all = ["host", "me", id]
        let sent = MultiwalkGroup.forRecipient(all, inviteId: "inv-1", host: "host", recipient: "me")
        XCTAssertEqual(sent[0], "host")
        XCTAssertEqual(sent[1], "me")
        XCTAssertNotEqual(sent[2], id)                                       // the other is hidden…
        XCTAssertTrue(MultiwalkGroup.contains(sent, inviteId: "inv-1", appId: id))   // …but recognisable
        XCTAssertTrue(MultiwalkGroup.contains([id], inviteId: "inv-1", appId: id))   // older plain lists
        XCTAssertFalse(MultiwalkGroup.contains(sent, inviteId: "inv-2", appId: id))
    }

    func testPartnerRoutesReadEitherForm() {
        let p = [Point(lat: 1, lon: 1, timeMs: 0, speed: 0), Point(lat: 1.001, lon: 1, timeMs: 1000, speed: 0)]
        var r = SavedRoute(id: "r", points: p, avgSpeed: 1, minSpeed: 0, maxSpeed: 1, calories: 1, timestamp: 0)
        XCTAssertTrue(r.partnerRoutes.isEmpty)
        r.buddyPoints = p; r.buddyName = "Bob"; r.partnerAppId = "bob"
        XCTAssertEqual(r.partnerRoutes, [PartnerRoute(appId: "bob", name: "Bob", points: p)])
        r.groupRoutes = [PartnerRoute(appId: "a", name: "A", points: p), PartnerRoute(appId: "b", name: "B", points: p)]
        XCTAssertEqual(r.partnerRoutes.count, 2)
    }

    // Android BuddyLiveRouteTest (segments)
    private func trailPoint(_ min: Double) -> BuddyTrailPoint {
        BuddyTrailPoint(lat: 0, lon: 0, at: Date(timeIntervalSince1970: min * 60))
    }
    private func at(_ min: Double) -> Date { Date(timeIntervalSince1970: min * 60) }

    func testSegmentEmptyTrail() {
        XCTAssertTrue(BuddyLiveRoute.currentSegment([], now: at(100)).isEmpty)
    }

    func testSegmentDrinkStopStaysInOneRoute() {
        let trail = [0, 1, 21, 22].map { trailPoint($0) }
        XCTAssertEqual(BuddyLiveRoute.currentSegment(trail, now: at(23)).count, 4)
    }

    func testSegmentDropsEarlierFinishedActivity() {
        let trail = [0, 1, 40, 41].map { trailPoint($0) }
        XCTAssertEqual(BuddyLiveRoute.currentSegment(trail, now: at(42)).map(\.at), [at(40), at(41)])
    }

    func testSegmentHiddenOnceNewestPointIsOld() {
        XCTAssertTrue(BuddyLiveRoute.currentSegment([trailPoint(0), trailPoint(1)], now: at(32)).isEmpty)
    }

    func testSegmentSortsOutOfOrderPoints() {
        let trail = [2, 0, 1].map { trailPoint($0) }
        XCTAssertEqual(BuddyLiveRoute.currentSegment(trail, now: at(3)).map(\.at), [at(0), at(1), at(2)])
    }
}
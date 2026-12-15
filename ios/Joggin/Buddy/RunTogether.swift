import CryptoKit
import Foundation

// Walk together: the handshake between buddies, ported from RunTogether.kt so an iPhone
// and an Android phone can invite each other. Firebase-free, so it is unit-tested.

enum RunSignalKind: String { case invite, accept, decline, cancel }

/// One received handshake message. activityType: 0 walk, 1 run, 2 cycle.
struct RunSignal: Equatable {
    var id: String
    var fromAppId: String
    var fromName: String
    var kind: RunSignalKind
    var inviteId: String
    var activityType: Int
    var at: Date
    /// Multiwalk: everyone invited (others masked, see MultiwalkGroup).
    var group: [String] = []
}

enum InviteAnswer { case pending, accepted, declined }

struct Invitee: Equatable {
    var appId: String
    var name: String
    var answer: InviteAnswer = .pending
}

/// The invite I sent (one buddy, or up to 4 for a multiwalk) and am waiting on.
struct OutgoingRunInvite: Equatable {
    var inviteId: String
    var invitees: [Invitee]
    var activityType: Int

    var pending: [Invitee] { invitees.filter { $0.answer == .pending } }
    var joined: [Invitee] { invitees.filter { $0.answer == .accepted } }
    var finished: Bool { pending.isEmpty }
    func isPending(_ appId: String) -> Bool { pending.contains { $0.appId == appId } }

    /// Records the answer once; a later answer from them, or a stranger's, changes nothing.
    func answered(_ appId: String, _ answer: InviteAnswer) -> OutgoingRunInvite {
        var copy = self
        copy.invitees = invitees.map { $0.appId == appId && $0.answer == .pending ? Invitee(appId: $0.appId, name: $0.name, answer: answer) : $0 }
        return copy
    }
}

/// A buddy's breadcrumb, read from locations/{id}/trail while walking together.
struct BuddyTrailPoint: Equatable {
    var lat: Double
    var lon: Double
    var at: Date
}

/// A buddy's current route (Android BuddyLiveRoute.currentSegment): the newest run of
/// points with no gap over 30 minutes, or nothing once the newest point is that old. Keeps a
/// drink stop in the same route while hiding an earlier, finished activity.
enum BuddyLiveRoute {
    static let gapSec: TimeInterval = 30 * 60

    static func currentSegment(_ trail: [BuddyTrailPoint], now: Date) -> [BuddyTrailPoint] {
        let sorted = trail.sorted { $0.at < $1.at }
        guard let newest = sorted.last, now.timeIntervalSince(newest.at) <= gapSec else { return [] }
        var start = sorted.count - 1
        while start > 0 && sorted[start].at.timeIntervalSince(sorted[start - 1].at) <= gapSec { start -= 1 }
        return Array(sorted[start...])
    }
}

enum RunTogether {
    /// My saved activities done with this buddy, newest first (Android InviteRules.runsWith):
    /// in a multiwalk group, or a walk-together whose partner id matches (older saves with no
    /// id match by name).
    static func runsWith(_ routes: [SavedRoute], buddyAppId: String, buddyName: String) -> [SavedRoute] {
        let name = buddyName.trimmingCharacters(in: .whitespaces)
        return routes.filter { r in
            if r.groupRoutes?.contains(where: { $0.appId == buddyAppId }) == true { return true }
            guard r.buddyPoints != nil else { return false }
            if let partner = r.partnerAppId { return partner == buddyAppId }
            return !name.isEmpty && r.buddyName?.trimmingCharacters(in: .whitespaces).caseInsensitiveCompare(name) == .orderedSame
        }
        .sorted { $0.timestamp > $1.timestamp }
    }

    /// How long an invite waits for an answer.
    static let inviteTTL: TimeInterval = 120
    /// Longest wait for the backend to take a signal before telling the sender it failed.
    static let sendTimeout: TimeInterval = 15
    /// Most buddies in one multiwalk invite (5 people with me).
    static let maxInvitees = 4
    /// A partner's point written just before my tracking started still belongs to the walk.
    static let saveSlack: TimeInterval = 60

    enum Action: Equatable { case ignore, showInvite, acceptCrossedInvite, outgoingAccepted, outgoingDeclined, incomingCancelled }

    static func decide(_ s: RunSignal, outgoing: OutgoingRunInvite?, incoming: RunSignal?, now: Date) -> Action {
        switch s.kind {
        case .invite:
            // Sent while one of us was offline: nobody is still waiting on it.
            if now.timeIntervalSince(s.at) > inviteTTL { return .ignore }
            // We both tapped: each has already agreed, so go straight to the walk.
            if outgoing?.isPending(s.fromAppId) == true { return .acceptCrossedInvite }
            return .showInvite
        case .accept:
            return outgoing?.inviteId == s.inviteId && outgoing?.isPending(s.fromAppId) == true ? .outgoingAccepted : .ignore
        case .decline:
            return outgoing?.inviteId == s.inviteId && outgoing?.isPending(s.fromAppId) == true ? .outgoingDeclined : .ignore
        case .cancel:
            // Only the buddy who sent the invite can withdraw it.
            return incoming?.inviteId == s.inviteId && incoming?.fromAppId == s.fromAppId ? .incomingCancelled : .ignore
        }
    }

    /// Why a buddy can't be invited right now (nil = they can).
    enum Block: Equatable { case waitingOnThis, otherInviteOut, busy }
    static func blockReason(_ buddy: String, outgoing: OutgoingRunInvite?, idle: Bool) -> Block? {
        if outgoing?.isPending(buddy) == true { return .waitingOnThis }
        if outgoing != nil { return .otherInviteOut }
        if !idle { return .busy }
        return nil
    }
}

/// A multiwalk invite tells each invitee who else is in it, but not as App IDs: everyone except
/// the host and the recipient is a one-way code tied to the invite, so the recipient can spot
/// its own buddies but learns nobody else's App ID (same as MultiwalkGroup.kt).
enum MultiwalkGroup {
    static func mask(inviteId: String, appId: String) -> String {
        String(SHA256.hash(data: Data("joggin-multiwalk:\(inviteId):\(appId)".utf8))
            .map { String(format: "%02x", $0) }.joined().prefix(32))
    }

    static func forRecipient(_ all: [String], inviteId: String, host: String?, recipient: String) -> [String] {
        all.map { $0 == host || $0 == recipient ? $0 : mask(inviteId: inviteId, appId: $0) }
    }

    /// Matches both masked lists and older apps' plain ones.
    static func contains(_ group: [String], inviteId: String, appId: String) -> Bool {
        let masked = mask(inviteId: inviteId, appId: appId)
        return group.contains { $0 == appId || $0 == masked }
    }
}

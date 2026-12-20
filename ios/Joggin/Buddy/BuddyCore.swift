import Security
import CoreLocation
import Foundation

// Buddy Link pieces with no Firebase in them, ported from the Android app
// (BuddyConstants.kt, BuddyModels.kt, BuddyInvite.kt, BuddyLinkDecisions.kt) so both apps
// read and write the same Firestore documents and the same invite links.

enum BuddyConstants {
    /// A buddy fix older than this is not live.
    static let staleSec: TimeInterval = 15 * 60
    /// Stored positions expire after this (expireAt on the doc).
    static let retentionSec: TimeInterval = 7 * 24 * 3600
    /// My last position is removed once it is older than this (LOCATION_RETENTION_MS).
    static let locationRetentionSec: TimeInterval = 24 * 3600
    static let inviteExpirySec: TimeInterval = 7 * 24 * 3600
    static let requestAlertWindowMs: Int64 = 24 * 3600 * 1000
    /// At most this many alerts per request in the window (REQUEST_ALERT_MAX_PER_24H).
    static let requestAlertMax = 2
    /// Live sharing: at most one write per 10 s, skipped under 10 m, refreshed every 60 s.
    static let liveIntervalSec: TimeInterval = 10
    static let liveMinMoveM: CLLocationDistance = 10
    static let liveHeartbeatSec: TimeInterval = 60
    /// A denied Firestore listener never fires again; re-attach after this.
    static let listenerRetrySec: TimeInterval = 30
    static let inviteScheme = "joggin"
    static let inviteHttpsFallback = "https://joggin-a69a7.web.app/buddy"
}

enum BuddyLinkState: String { case pending, accepted, declined, removed
    /// Firestore `state` string; anything unknown counts as pending, as on Android.
    static func parse(_ raw: String?) -> BuddyLinkState? {
        guard let raw else { return nil }
        return BuddyLinkState(rawValue: raw) ?? .pending
    }
}

struct BuddyUser: Equatable {
    var appId: String
    var displayName = ""
    var buddyEnabled = false
    var sharing = false
    /// "Member since" (users/{id}.createdAt).
    var createdAt: Date?
    /// "route" when they share the path they take, else "ping" (users/{id}.shareMode).
    var shareMode = "ping"
    var sharesRoute: Bool { shareMode == "route" }
}

struct BuddyLink: Equatable {
    var linkId: String
    var a: String           // requester
    var b: String           // recipient
    var state: BuddyLinkState = .pending
    var fromName = ""
    var shareA: Date?       // when each side switched sharing with the other on
    var shareB: Date?
    /// Requests sent in the current 24 h window (written by the requester).
    var reqCount = 1
    /// "Buddies since" (links/{id}.createdAt).
    var createdAt: Date?

    func other(than me: String) -> String { a == me ? b : a }
    func iShare(_ me: String) -> Bool { (a == me ? shareA : shareB) != nil }
    func theyShare(_ me: String) -> Bool { (a == me ? shareB : shareA) != nil }
}

struct BuddyLocation: Equatable {
    var lat: Double
    var lon: Double
    var at: Date
    var coordinate: CLLocationCoordinate2D { .init(latitude: lat, longitude: lon) }
}

struct BuddyView: Identifiable, Equatable {
    var user: BuddyUser
    var link: BuddyLink
    var location: BuddyLocation?
    var iShare: Bool
    var theyShare: Bool
    var id: String { user.appId }
    var bothShare: Bool { iShare && theyShare }
    var name: String { user.displayName.isEmpty ? "Buddy" : user.displayName }

    func isLive(now: Date = Date()) -> Bool {
        guard let location, bothShare, user.sharing else { return false }
        return now.timeIntervalSince(location.at) <= BuddyConstants.staleSec
    }
}

enum BuddyFailure: Error, Equatable { case notFound, permission, unavailable, alreadyConnected, unknown }

/// The link doc id is the sorted pair, so two people can only ever have one link.
func buddyLinkId(_ x: String, _ y: String) -> String { [x, y].sorted().joined(separator: "_") }

/// The Buddy code shown to the user is the App ID: 32 hex characters.
enum BuddyCode {
    static func format(_ id: String) -> String {
        stride(from: 0, to: id.count, by: 4).map { i in
            let s = id.index(id.startIndex, offsetBy: i)
            return String(id[s..<id.index(s, offsetBy: min(4, id.count - i))])
        }.joined(separator: " ")
    }
    static func normalize(_ input: String) -> String {
        input.filter { $0 != " " && $0 != "-" && !$0.isNewline }.lowercased()
    }
    static func isValid(_ normalized: String) -> Bool {
        normalized.count == 32 && normalized.allSatisfy { ("0"..."9").contains($0) || ("a"..."f").contains($0) }
    }
}

/// Invite links, the same two forms as Android:
///   joggin://buddy/v1/<appId>?exp=<epochMillis>
///   https://joggin-a69a7.web.app/buddy?id=<appId>&exp=<epochMillis>
enum BuddyInvite {
    enum Parsed: Equatable { case valid(appId: String), malformed, expired }

    static func appLink(_ appId: String, now: Date = Date()) -> String {
        "\(BuddyConstants.inviteScheme)://buddy/v1/\(appId)?exp=\(expiry(now))"
    }
    static func httpsLink(_ appId: String, now: Date = Date()) -> String {
        "\(BuddyConstants.inviteHttpsFallback)?id=\(appId)&exp=\(expiry(now))"
    }
    private static func expiry(_ now: Date) -> Int64 {
        Int64((now.timeIntervalSince1970 + BuddyConstants.inviteExpirySec) * 1000)
    }

    static func parse(_ raw: String, now: Date = Date()) -> Parsed {
        guard let c = URLComponents(string: raw.trimmingCharacters(in: .whitespacesAndNewlines)) else { return .malformed }
        let id: String?
        switch c.scheme?.lowercased() {
        case BuddyConstants.inviteScheme:
            let parts = c.path.split(separator: "/").map(String.init)
            id = (c.host == "buddy" && parts.count >= 2 && parts[0] == "v1") ? parts[1] : nil
        case "https", "http":
            id = c.queryItems?.first { $0.name == "id" }?.value
        default:
            return .malformed
        }
        guard let id, !id.isEmpty,
              let exp = c.queryItems?.first(where: { $0.name == "exp" })?.value.flatMap(Int64.init)
        else { return .malformed }
        if Int64(now.timeIntervalSince1970 * 1000) > exp { return .expired }
        return .valid(appId: id)
    }
}

enum BuddyLinkDecisions {
    enum InviteAction: Equatable { case acceptExisting, alreadyConnected, sendRequest }
    enum RequestAction: Equatable { case createNew, bumpExisting, recreatePending }

    /// Only the recipient (side b) may accept, and only a pending link (matches the rules).
    static func canAccept(me: String, state: BuddyLinkState?, b: String?) -> Bool {
        state == .pending && b == me
    }
    static func inviteAction(me: String, state: BuddyLinkState?, b: String?) -> InviteAction {
        if state == .accepted { return .alreadyConnected }
        return canAccept(me: me, state: state, b: b) ? .acceptExisting : .sendRequest
    }
    /// A declined/removed link can't go back to pending in place, so it is deleted and remade.
    static func requestAction(_ state: BuddyLinkState?) -> RequestAction {
        switch state {
        case nil: .createNew
        case .declined, .removed: .recreatePending
        default: .bumpExisting
        }
    }
}

/// Decides when a live position goes to Firestore: never twice within 10 s, skipped when
/// moved under 10 m, but refreshed at least every 60 s so a buddy standing still stays live.
struct LiveWriteGate {
    private var last: CLLocation?

    /// `minInterval` is 30 s with Save battery on (Android BUDDY_INTERVAL_MS).
    mutating func shouldWrite(_ loc: CLLocation, minInterval: TimeInterval = BuddyConstants.liveIntervalSec) -> Bool {
        guard let last else { self.last = loc; return true }
        let dt = loc.timestamp.timeIntervalSince(last.timestamp)
        guard dt >= minInterval else { return false }
        if dt >= BuddyConstants.liveHeartbeatSec || loc.distance(from: last) >= BuddyConstants.liveMinMoveM {
            self.last = loc
            return true
        }
        return false
    }

    mutating func reset() { last = nil }
}

/// Per-buddy cheer limits (CheerRateLimit on Android): 30 s apart, 20 a day. Anti-spam only.
struct CheerRateLimit {
    enum Decision: Equatable { case allowed, cooldown, dailyCap }
    static let cooldownSec: TimeInterval = 30
    static let dailyCap = 20

    private var last: [String: Date] = [:]
    private var today: [String: Int] = [:]
    private var day = ""

    mutating func decide(_ buddy: String, now: Date = Date()) -> Decision {
        let key = Self.dayKey(now)
        if key != day { day = key; today = [:] }
        if let l = last[buddy], now.timeIntervalSince(l) < Self.cooldownSec { return .cooldown }
        if today[buddy, default: 0] >= Self.dailyCap { return .dailyCap }
        last[buddy] = now
        today[buddy, default: 0] += 1
        return .allowed
    }

    private static func dayKey(_ d: Date) -> String {
        let c = Calendar.current.dateComponents([.year, .month, .day], from: d)
        return "\(c.year ?? 0)-\(c.month ?? 0)-\(c.day ?? 0)"
    }
}

/// Report reasons, stored lowercase as on Android.
enum ReportReason: String, CaseIterable, Identifiable { case name, picture, harassment, other
    var id: String { rawValue }
}

/// The live web link for people without the app (S2 on Android): a random token, a public
/// page at joggin-a69a7.web.app/s?t=<token>, live for 1 hour, stoppable at any time.
enum LiveWebLink {
    static let lifetimeSec: TimeInterval = 3600

    /// 16 random bytes as unpadded URL-safe base64: 22 characters of [A-Za-z0-9_-] (ShareToken.kt).
    static func newToken() -> String {
        var bytes = [UInt8](repeating: 0, count: 16)
        _ = SecRandomCopyBytes(kSecRandomDefault, bytes.count, &bytes)
        return Data(bytes).base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }

    static func url(_ token: String) -> String { "https://joggin-a69a7.web.app/s?t=\(token)" }

    /// "47 min" / "1 h 0 min" style time left; never negative.
    static func remaining(until expires: Date, now: Date = Date()) -> TimeInterval {
        max(0, expires.timeIntervalSince(now))
    }
}

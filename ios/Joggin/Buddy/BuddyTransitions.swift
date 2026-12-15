import Foundation

/// Which Buddy Link alerts should fire, given the previous and new state. A straight port
/// of Android BuddyTransitions.kt; pure, tested in BuddyTransitionsTests. BuddyService keeps
/// the snapshots and posts the alerts. A nil `prev` is the first emission after listening
/// starts: it sets the baseline and never alerts.
enum BuddyTransitions {
    enum Event: Equatable {
        /// A new incoming request, or a re-request within the alert cap.
        case requestReceived(BuddyLink)
        /// A buddy appeared in the accepted set.
        case accepted(appId: String, name: String)
        /// A buddy vanished from the accepted set (unlinked them, or removed).
        case unlinked(name: String)
        /// A buddy went from not live to live (mutual sharing + a fresh fix).
        case cameOnline(appId: String, name: String)
    }

    /// One event per pending link newly seen or whose reqCount went up, while reqCount ≤ max.
    static func pendingEvents(_ prev: [String: Int]?, _ pending: [BuddyLink],
                              max: Int = BuddyConstants.requestAlertMax) -> [Event] {
        guard let prev else { return [] }
        return pending.compactMap { link in
            let before = prev[link.linkId]
            let isNew = before == nil
            let bumped = before.map { link.reqCount > $0 } ?? false
            return (isNew || bumped) && link.reqCount <= max ? .requestReceived(link) : nil
        }
    }

    static func pendingSnapshot(_ pending: [BuddyLink]) -> [String: Int] {
        Dictionary(pending.map { ($0.linkId, $0.reqCount) }, uniquingKeysWith: { a, _ in a })
    }

    /// The cap as kept on this phone (the requester controls reqCount and can delete and
    /// re-send). `log` holds one "linkId@ms" per alert. Returns the log with this alert added,
    /// or nil when the request has used up its alerts.
    static func recordRequestAlert(_ log: Set<String>, linkId: String, nowMs: Int64) -> Set<String>? {
        let recent = log.filter { entry in
            guard let at = entry.split(separator: "@").last.flatMap({ Int64($0) }) else { return false }
            return nowMs - at >= 0 && nowMs - at < BuddyConstants.requestAlertWindowMs
        }
        let used = recent.filter { $0.split(separator: "@").dropLast().joined(separator: "@") == linkId }.count
        if used >= BuddyConstants.requestAlertMax { return nil }
        // Two alerts in the same millisecond must still count as two.
        var at = nowMs
        while recent.contains("\(linkId)@\(at)") { at -= 1 }
        return recent.union(["\(linkId)@\(at)"])
    }

    /// A buddy appearing → accepted; vanishing → unlinked (named from the previous list).
    static func buddyEvents(_ prev: Set<String>?, _ buddies: [BuddyView], previous: [BuddyView] = []) -> [Event] {
        guard let prev else { return [] }
        let now = Dictionary(buddies.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
        let before = Dictionary(previous.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
        var events: [Event] = []
        for id in now.keys.sorted() where !prev.contains(id) {
            events.append(.accepted(appId: id, name: displayName(now[id], id)))
        }
        for id in prev.sorted() where now[id] == nil {
            events.append(.unlinked(name: displayName(before[id], id)))
        }
        return events
    }

    static func buddySnapshot(_ buddies: [BuddyView]) -> Set<String> { Set(buddies.map(\.id)) }

    /// Online is the map's own idea of it (isLive), so a buddy with sharing on but no fresh
    /// fix isn't announced early; one who stays online alerts once.
    static func onlineEvents(_ prev: Set<String>?, _ buddies: [BuddyView], now: Date = Date()) -> [Event] {
        guard let prev else { return [] }
        return buddies.filter { $0.isLive(now: now) && !prev.contains($0.id) }
            .map { .cameOnline(appId: $0.id, name: displayName($0, $0.id)) }
    }

    static func onlineSnapshot(_ buddies: [BuddyView], now: Date = Date()) -> Set<String> {
        Set(buddies.filter { $0.isLive(now: now) }.map(\.id))
    }

    /// Compact form of an App ID for someone without a display name.
    static func shortAppId(_ id: String) -> String {
        id.count <= 10 ? id : String(id.prefix(6)) + "…" + String(id.suffix(4))
    }

    private static func displayName(_ v: BuddyView?, _ id: String) -> String {
        guard let n = v?.user.displayName, !n.isEmpty else { return shortAppId(id) }
        return n
    }
}

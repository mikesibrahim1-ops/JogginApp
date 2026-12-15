import Combine
import FirebaseFirestore
import Foundation

/// Walk together and multiwalk on the iPhone, following BuddyLinkController.kt:
/// invites go through runSignals/{recipient}/inbox; once a buddy agrees, both phones switch
/// sharing with each other on for this walk only, turn Route on (trail points) for this walk
/// only, start tracking, draw each other's route, and save the partners' routes with the activity.
@MainActor
final class WalkTogether: ObservableObject {
    @Published private(set) var outgoing: OutgoingRunInvite?
    @Published private(set) var incoming: RunSignal?
    @Published var notice: String?
    /// Everyone walked with in this walk (App ID -> name).
    @Published private(set) var group: [String: String] = [:]
    @Published private(set) var trails: [String: [BuddyTrailPoint]] = [:]

    var active: Bool { !group.isEmpty }

    private let buddy: BuddyService
    private weak var tracker: RunTracker?
    private var db: Firestore { Firestore.firestore() }
    private var signalListener: ListenerRegistration?
    private var trailListeners: [String: ListenerRegistration] = [:]
    private var seen: Set<String> = []
    private var startedAt: Date?
    private var session = 0
    private var outgoingTimeout: Task<Void, Never>?
    private var incomingTimeout: Task<Void, Never>?
    /// Multiwalk: the invite I accepted, my buddies in it not yet seen accepting, and accepts
    /// that arrived before I answered.
    private var joinedInviteId: String?
    private var joinedType = 0
    private var waitingGroup: [String: String] = [:]
    private var groupAccepts: [String: Set<String>] = [:]
    private var bag: Set<AnyCancellable> = []

    init(buddy: BuddyService) {
        self.buddy = buddy
        buddy.$status
            .removeDuplicates()
            .sink { [weak self] s in
                Task { @MainActor in
                    guard let self else { return }
                    if s == .on { self.listen() } else { self.stopListening() }
                }
            }
            .store(in: &bag)
        buddy.$buddies
            .sink { [weak self] _ in
                Task { @MainActor in
                    self?.refreshTrails()
                    self?.retryLeftovers()
                }
            }
            .store(in: &bag)
    }

    func attach(to tracker: RunTracker) { self.tracker = tracker }

    private var myName: String { UserDefaults.standard.string(forKey: "buddyName") ?? "" }
    private var trackerIdle: Bool { tracker?.state == .idle }

    func blockReason(_ appId: String) -> RunTogether.Block? {
        RunTogether.blockReason(appId, outgoing: outgoing, idle: trackerIdle && !active)
    }

    // MARK: Sending

    /// Invites one buddy, or up to 4 for a multiwalk, in one go.
    func invite(_ views: [BuddyView], type: Int) {
        guard outgoing == nil, !views.isEmpty, let me = buddy.myId else { return }
        var picked: [Invitee] = []
        for v in views where !picked.contains(where: { $0.appId == v.id }) { picked.append(Invitee(appId: v.id, name: v.name)) }
        let invitees = Array(picked.prefix(RunTogether.maxInvitees))
        let invite = OutgoingRunInvite(inviteId: UUID().uuidString.lowercased(), invitees: invitees, activityType: type)
        // Members learn who else is invited; a single invite carries no list (older rules/apps).
        let all = invitees.count > 1 ? invitees.map(\.appId) + [me] : []
        outgoing = invite
        notice = nil
        outgoingTimeout = Task { [weak self] in
            try? await Task.sleep(for: .seconds(RunTogether.inviteTTL))
            guard let self, !Task.isCancelled, let still = self.outgoing, still.inviteId == invite.inviteId else { return }
            self.closeOutgoing()
            self.notice = AppStrings.current.runNoAnswer(still.pending.map(\.name).joined(separator: ", "))
            still.pending.forEach { self.send($0.appId, .cancel, invite.inviteId, type) }
        }
        for inv in invitees {
            Task {
                let ok = await sendNow(inv.appId, .invite, invite.inviteId, type, fromName: myName,
                                       group: MultiwalkGroup.forRecipient(all, inviteId: invite.inviteId, host: me, recipient: inv.appId))
                if !ok, outgoing?.inviteId == invite.inviteId, let o = outgoing {
                    update(o.answered(inv.appId, .declined))
                    notice = AppStrings.current.runSendFailed
                }
            }
        }
    }

    func cancelInvite() {
        guard let invite = outgoing else { return }
        closeOutgoing()
        invite.pending.forEach { send($0.appId, .cancel, invite.inviteId, invite.activityType) }
    }

    /// inviteId: the invite the user was shown, so a newer one can't be accepted by mistake.
    func accept(_ inviteId: String) {
        guard let invite = incoming, invite.inviteId == inviteId else { return }
        closeIncoming()
        send(invite.fromAppId, .accept, invite.inviteId, invite.activityType)
        // The others in a multiwalk are only walked with once they accept too: tell my buddies
        // among them that I'm in; theirs tell me.
        let others = groupBuddies(invite)
        others.keys.forEach { send($0, .accept, invite.inviteId, invite.activityType) }
        let already = groupAccepts[invite.inviteId] ?? []
        joinedInviteId = invite.inviteId
        joinedType = invite.activityType
        waitingGroup = others.filter { !already.contains($0.key) }
        begin(type: invite.activityType,
              partners: [invite.fromAppId: invite.fromName].merging(others.filter { already.contains($0.key) }) { a, _ in a })
    }

    func decline() {
        guard let invite = incoming else { return }
        closeIncoming()
        send(invite.fromAppId, .decline, invite.inviteId, invite.activityType)
    }

    /// The names of my buddies in a multiwalk invite, and how many others (strangers to me).
    func groupInfo(_ invite: RunSignal) -> (names: [String], others: Int) {
        let mine = groupBuddies(invite)
        let me = buddy.myId ?? ""
        let others = invite.group.filter {
            $0 != invite.fromAppId && !MultiwalkGroup.contains([$0], inviteId: invite.inviteId, appId: me)
        }.count - mine.count
        return (Array(mine.values), max(0, others))
    }

    private func send(_ to: String, _ kind: RunSignalKind, _ inviteId: String, _ type: Int) {
        Task { _ = await sendNow(to, kind, inviteId, type, fromName: "", group: []) }
    }

    /// Writes one signal; false if the backend didn't take it within 15 s (offline it would
    /// only queue, and arrive too late to mean anything).
    private func sendNow(_ to: String, _ kind: RunSignalKind, _ inviteId: String, _ type: Int,
                         fromName: String, group: [String]) async -> Bool {
        guard let me = buddy.myId else { return false }
        let now = Date()
        var data: [String: Any] = [
            "from": me, "fromName": String(fromName.prefix(200)), "kind": kind.rawValue,
            "inviteId": inviteId, "activityType": type,
            "at": Timestamp(date: now), "expireAt": Timestamp(date: now.addingTimeInterval(24 * 3600))
        ]
        if !group.isEmpty { data["group"] = Array(group.prefix(RunTogether.maxInvitees + 1)) }
        let ref = db.collection("runSignals").document(to).collection("inbox")
        return await withCheckedContinuation { (cont: CheckedContinuation<Bool, Never>) in
            let once = ResumeOnce(cont)
            _ = ref.addDocument(data: data) { err in once.resume(err == nil) }
            Task {
                try? await Task.sleep(for: .seconds(RunTogether.sendTimeout))
                once.resume(false)
            }
        }
    }

    // MARK: Receiving

    private func listen() {
        guard signalListener == nil, let me = buddy.myId else { return }
        signalListener = db.collection("runSignals").document(me).collection("inbox")
            .order(by: "at")
            .addSnapshotListener { [weak self] qs, err in
                MainActor.assumeIsolated {
                    guard let self else { return }
                    if err != nil {
                        // A refused listener is dead for good: re-attach after a pause.
                        self.stopListening()
                        Task { @MainActor in
                            try? await Task.sleep(for: .seconds(BuddyConstants.listenerRetrySec))
                            if self.buddy.status == .on { self.listen() }
                        }
                        return
                    }
                    let signals: [RunSignal] = (qs?.documents ?? []).compactMap { d in
                        defer { d.reference.delete() }
                        guard let from = d.get("from") as? String,
                              let kind = (d.get("kind") as? String).flatMap { RunSignalKind(rawValue: $0) },
                              let inviteId = d.get("inviteId") as? String,
                              let at = (d.get("at") as? Timestamp)?.dateValue() else { return nil }
                        return RunSignal(id: d.documentID, fromAppId: from, fromName: d.get("fromName") as? String ?? "",
                                         kind: kind, inviteId: inviteId,
                                         activityType: (d.get("activityType") as? NSNumber)?.intValue ?? 0, at: at,
                                         group: Array(((d.get("group") as? [Any]) ?? []).compactMap { $0 as? String }
                                            .prefix(RunTogether.maxInvitees + 1)))
                    }
                    self.handle(signals)
                }
            }
        retryLeftovers()
    }

    private func stopListening() {
        signalListener?.remove(); signalListener = nil
    }

    private func handle(_ signals: [RunSignal]) {
        let now = Date()
        for s in signals where seen.insert(s.id).inserted {
            // Blocked people's signals are dropped (the rules refuse new ones anyway).
            guard buddy.blocked[s.fromAppId] == nil else { continue }
            if s.kind == .accept && outgoing?.inviteId != s.inviteId {
                groupAccept(s, now: now)     // a fellow multiwalk invitee saying they're in
                continue
            }
            let o = outgoing
            let name = o?.invitees.first(where: { $0.appId == s.fromAppId })?.name ?? trustedName(s.fromAppId)
            switch RunTogether.decide(s, outgoing: o, incoming: incoming, now: now) {
            case .showInvite: show(s)
            case .acceptCrossedInvite:
                // They invited me while I was inviting them: both have agreed.
                if let o { update(o.answered(s.fromAppId, .accepted)) }
                send(s.fromAppId, .accept, s.inviteId, s.activityType)
                begin(type: o?.activityType ?? s.activityType, partners: [s.fromAppId: name])
            case .outgoingAccepted:
                if let o {
                    LocalAlerts.post(.runAccepted, title: AppStrings.current.runNotifAccepted(name),
                                     body: AppStrings.current.buddyNotifCheerBody)
                    update(o.answered(s.fromAppId, .accepted))
                    begin(type: o.activityType, partners: [s.fromAppId: name])
                }
            case .outgoingDeclined:
                if let o {
                    update(o.answered(s.fromAppId, .declined))
                    notice = AppStrings.current.runDeclined(name)
                }
            case .incomingCancelled: closeIncoming()
            case .ignore: break
            }
        }
    }

    private func groupAccept(_ s: RunSignal, now: Date) {
        guard now.timeIntervalSince(s.at) <= 2 * RunTogether.inviteTTL else { return }
        groupAccepts[s.inviteId, default: []].insert(s.fromAppId)
        if groupAccepts.count > 5, let k = groupAccepts.keys.first { groupAccepts[k] = nil }
        guard s.inviteId == joinedInviteId, let name = waitingGroup.removeValue(forKey: s.fromAppId) else { return }
        // Join only a walk still under way, never start a new one from here.
        guard active else { return }
        begin(type: joinedType, partners: [s.fromAppId: name])
    }

    /// The other people in a multiwalk invite who are my buddies: I walk with them too.
    private func groupBuddies(_ invite: RunSignal) -> [String: String] {
        var out: [String: String] = [:]
        for v in buddy.activeBuddies where v.id != buddy.myId && v.id != invite.fromAppId
            && MultiwalkGroup.contains(invite.group, inviteId: invite.inviteId, appId: v.id) {
            out[v.id] = v.name
        }
        return out
    }

    /// The name shown comes from my buddy list, never the sender-written fromName, so a buddy
    /// can't pose as another buddy.
    private func trustedName(_ appId: String) -> String {
        buddy.buddyView(appId)?.name ?? BuddyCode.format(String(appId.prefix(8)))
    }

    private func show(_ s: RunSignal) {
        // An open invite from one buddy is never swapped for another's while it is on screen.
        if let open = incoming, open.fromAppId != s.fromAppId { return }
        closeIncoming()
        var shown = s
        shown.fromName = trustedName(s.fromAppId)
        incoming = shown
        LocalAlerts.post(.runInvite, title: AppStrings.current.runInviteTitle(s.activityType, shown.fromName),
                         body: AppStrings.current.buddyNotifCheerBody)
        incomingTimeout = Task { [weak self] in
            try? await Task.sleep(for: .seconds(RunTogether.inviteTTL))
            guard let self, !Task.isCancelled, self.incoming?.id == s.id else { return }
            self.incoming = nil
        }
    }

    private func update(_ o: OutgoingRunInvite) { if o.finished { closeOutgoing() } else { outgoing = o } }
    private func closeOutgoing() { outgoingTimeout?.cancel(); outgoingTimeout = nil; outgoing = nil }
    private func closeIncoming() { incomingTimeout?.cancel(); incomingTimeout = nil; incoming = nil }

    // MARK: The walk

    /// Agreement reached. The first one starts the walk (and tracking); later ones, in a
    /// multiwalk, add people to the walk under way.
    private func begin(type: Int, partners: [String: String]) {
        let joining = active
        if !joining { session += 1; startedAt = nil; trails = [:] }
        for (id, name) in partners {
            group[id] = name
            turnOnShare(id)
        }
        refreshTrails()
        if joining { return }
        if let tracker, tracker.state == .idle {
            tracker.mode = ActivityMode(rawValue: type) ?? .walk
            tracker.voiceOn = UserDefaults.standard.bool(forKey: "voiceCoach")
            tracker.language = AppLanguage(rawValue: UserDefaults.standard.string(forKey: "language") ?? "") ?? .english
            tracker.start()
            // No permission or no tracker: the walk-only sharing must not stay on.
            guard tracker.state != .idle else { end(); return }
        }
        startedAt = Date()
        turnOnRoute()
    }

    /// Sharing with a partner for this walk only, when my switch for them is off. The
    /// partner's phone does the same on its side; undone when the walk ends.
    private func turnOnShare(_ id: String) {
        guard let v = buddy.buddyView(id), !v.iShare else { return }
        BuddyService.tempShares.insert(v.link.linkId)
        Task { _ = await buddy.setShareRaw(linkId: v.link.linkId, a: v.link.a, on: true) }
    }

    /// Route for this walk only. My older trail points are deleted first, so partners see
    /// this walk and nothing before it.
    private func turnOnRoute() {
        guard !buddy.routeMode else { return }
        let s = session
        Task {
            let cleared = await buddy.clearMyTrail()
            guard cleared, s == session, active, tracker?.state != .idle else { return }
            _ = await buddy.setRouteMode(true)
        }
    }

    /// Finish: the partners' routes go with my activity, then the walk ends.
    func finish(_ route: SavedRoute) -> SavedRoute {
        var r = route
        if active, let since = startedAt?.addingTimeInterval(-RunTogether.saveSlack) {
            let partnerRoutes: [PartnerRoute] = group.compactMap { id, name in
                let pts = (trails[id] ?? []).filter { $0.at >= since }
                guard pts.count >= 2 else { return nil }
                return PartnerRoute(appId: id, name: name, points: pts.map {
                    Point(lat: $0.lat, lon: $0.lon, timeMs: Int64($0.at.timeIntervalSince1970 * 1000), speed: 0)
                })
            }
            if partnerRoutes.count == 1, let p = partnerRoutes.first {
                r.buddyPoints = p.points; r.buddyName = p.name; r.partnerAppId = p.appId
            } else if !partnerRoutes.isEmpty {
                r.groupRoutes = partnerRoutes
                r.buddyName = partnerRoutes.map(\.name).joined(separator: ", ")
            }
        }
        end()
        return r
    }

    /// Ends the walk: walk-only sharing and Route are switched back off.
    func end() {
        guard active || !BuddyService.tempShares.isEmpty || walkOnlyRoute else { return }
        group = [:]; trails = [:]; startedAt = nil
        joinedInviteId = nil; waitingGroup = [:]
        session += 1
        trailListeners.values.forEach { $0.remove() }; trailListeners = [:]
        restore()
    }

    /// A walk that ended offline left sharing or Route on: retry once nothing is running.
    private func retryLeftovers() {
        if !active && trackerIdle { restore() }
    }

    private var restoring: Set<String> = []
    /// Route that was switched on just for the walk; the user's own "Share my route" stays on.
    private var walkOnlyRoute: Bool { buddy.routeMode && !buddy.shareRoute }

    private func restore() {
        if walkOnlyRoute, restoring.insert("route").inserted {
            Task { _ = await buddy.setRouteMode(false); restoring.remove("route") }
        }
        for linkId in BuddyService.tempShares where !restoring.contains(linkId) {
            guard let v = buddy.activeBuddies.first(where: { $0.link.linkId == linkId }) else { continue }
            restoring.insert(linkId)
            Task {
                // Stays on the list until the server has it, so it is retried next time.
                if await buddy.setShareRaw(linkId: linkId, a: v.link.a, on: false) {
                    BuddyService.tempShares.remove(linkId)
                }
                restoring.remove(linkId)
            }
        }
    }

    // MARK: Partners' routes

    /// Listens to each partner's trail once both switches are on (the rules allow only points
    /// written since both were).
    private func refreshTrails() {
        guard active else { return }
        for id in group.keys where trailListeners[id] == nil {
            guard let v = buddy.buddyView(id), v.bothShare,
                  let a = v.link.shareA, let b = v.link.shareB else { continue }
            let since = max(Date().addingTimeInterval(-BuddyConstants.retentionSec), max(a, b).addingTimeInterval(0.001))
            watchTrail(id, since: since)
        }
    }

    private func watchTrail(_ id: String, since: Date) {
        trailListeners[id] = db.collection("locations").document(id).collection("trail")
            .whereField("at", isGreaterThanOrEqualTo: Timestamp(date: since))
            .order(by: "at")
            .limit(toLast: 1500)
            .addSnapshotListener { [weak self] qs, err in
                MainActor.assumeIsolated {
                    guard let self else { return }
                    if err != nil {
                        // Refused (their Route isn't on yet): try again shortly.
                        self.trailListeners.removeValue(forKey: id)?.remove()
                        Task { @MainActor in
                            try? await Task.sleep(for: .seconds(BuddyConstants.listenerRetrySec))
                            if self.group[id] != nil, self.trailListeners[id] == nil { self.watchTrail(id, since: since) }
                        }
                        return
                    }
                    self.trails[id] = (qs?.documents ?? []).compactMap { d in
                        guard let lat = d.get("lat") as? Double, let lon = d.get("lon") as? Double,
                              let at = (d.get("at") as? Timestamp)?.dateValue() else { return nil }
                        return BuddyTrailPoint(lat: lat, lon: lon, at: at)
                    }
                }
            }
    }
}

/// Resumes a continuation exactly once (the write's answer or the timeout, whichever is first).
final class ResumeOnce: @unchecked Sendable {
    private var cont: CheckedContinuation<Bool, Never>?
    private let lock = NSLock()
    init(_ cont: CheckedContinuation<Bool, Never>) { self.cont = cont }
    func resume(_ value: Bool) {
        lock.lock(); let c = cont; cont = nil; lock.unlock()
        c?.resume(returning: value)
    }
}
import Combine
import CoreLocation
import FirebaseAuth
import FirebaseCore
import FirebaseFirestore
import Foundation
import UIKit

/// Buddy Link on the iPhone, talking to the same Firestore as the Android app
/// (FirebaseBuddyRepository.kt). Documents are keyed by our own App ID; the anonymous
/// Firebase sign-in is only the session, mapped to the App ID through authMap/{uid}.
///
/// Stage 1: identity + session, requests by code or invite link, accept/decline/remove,
/// the buddy list with the per-buddy share switch, and live position while sharing.
/// Stage 2: cheers, block/unblock, report, delete my data, identity carried in backups.
/// Not yet: walk together, usernames, push alerts, route trail.
@MainActor
final class BuddyService: ObservableObject {
    enum Status: Equatable { case off, connecting, on, failed(BuddyFailure) }

    @Published private(set) var status: Status = .off
    @Published private(set) var buddies: [BuddyView] = []
    @Published private(set) var incoming: [BuddyLink] = []
    @Published private(set) var outgoing: [BuddyLink] = []
    @Published var notice: String?
    /// Who I have blocked: App ID -> the name they had when blocked.
    @Published private(set) var blocked: [String: String] = [:]
    /// A cheer just arrived; shown as a banner for a few seconds.
    @Published var cheerBanner: String?
    /// Buddies' pictures (accepted, unblocked buddies who chose to show one).
    @Published private(set) var photos: [String: UIImage] = [:]

    var activeBuddies: [BuddyView] { buddies.filter { blocked[$0.id] == nil } }
    /// A buddy can see me: both switches on and they are sharing (Android hasWatchers).
    /// The caller adds "and my GPS is on".
    var hasWatchers: Bool { status == .on && activeBuddies.contains { $0.bothShare && $0.user.sharing } }
    var invites: [BuddyLink] { incoming.filter { blocked[$0.a] == nil } }

    /// False when the build has no GoogleService-Info.plist (CI builds), so nothing touches Firebase.
    let available: Bool
    private let identity = BuddyIdentity()
    private var enabledFlag: Bool {
        get { UserDefaults.standard.bool(forKey: "buddy_enabled") }
        set { UserDefaults.standard.set(newValue, forKey: "buddy_enabled") }
    }
    var isEnabled: Bool { enabledFlag }
    var myId: String? { identity.appId }

    private var db: Firestore { Firestore.firestore() }
    private var listeners: [ListenerRegistration] = []
    private var userListeners: [String: ListenerRegistration] = [:]
    private var locListeners: [String: ListenerRegistration] = [:]
    private var links: [String: BuddyLink] = [:]
    private var users: [String: BuddyUser] = [:]
    private var locations: [String: BuddyLocation] = [:]
    private var visible: Set<String> = []
    private var reportedA = false, reportedB = false
    private var gate = LiveWriteGate()
    private var bag: Set<AnyCancellable> = []
    private var authorized = false
    private var pendingInvite: String?
    /// App ID of an opened invite waiting for the user's Accept or Ignore.
    @Published var inviteToConfirm: String?
    private var sessionTask: Task<Bool, Never>?
    private var cheerLimit = CheerRateLimit()
    private var seenCheers: Set<String> = []
    /// Background alerts (BuddyTransitions): nil = no snapshot yet, so the first one is silent.
    private var prevPending: [String: Int]?
    private var prevBuddyIds: Set<String>?
    private var prevBuddies: [BuddyView] = []
    private var prevOnline: Set<String>?
    /// Request alerts per request in the last 24 h, kept on the phone ("linkId@ms").
    private var requestAlertLog: Set<String> {
        get { Set(UserDefaults.standard.stringArray(forKey: "buddy_request_alert_log") ?? []) }
        set { UserDefaults.standard.set(Array(newValue), forKey: "buddy_request_alert_log") }
    }
    /// Buddies I accepted myself on this phone: no "accepted" alert for my own tap.
    private var acceptedByMe: Set<String> = []
    private var cheerListener: ListenerRegistration?
    private var photoListeners: [String: ListenerRegistration] = [:]
    private var locReqListener: ListenerRegistration?
    private var lastLocation: CLLocation?
    private var lastAnswerAt: Date?
    private var lastAskAt: [String: Date] = [:]
    private weak var tracker: RunTracker?
    private var shareGate = LiveWriteGate()
    private var sharePingWaiting = false

    init() {
        available = Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil
        if available && FirebaseApp.app() == nil { FirebaseApp.configure() }
    }

    // MARK: Hooks into the rest of the app

    /// Follows the tracker so a fresh position goes to buddies while sharing.
    func attach(to tracker: RunTracker) {
        self.tracker = tracker
        tracker.$authorization
            .sink { [weak self] a in self?.authorized = (a == .authorizedWhenInUse || a == .authorizedAlways) }
            .store(in: &bag)
        tracker.$lastLocation
            .compactMap { $0 }
            .sink { [weak self] loc in self?.lastLocation = loc; self?.maybeWrite(loc); self?.mirrorShare(loc) }
            .store(in: &bag)
    }

    /// Called at launch: picks up where the user left Buddy Link.
    func resume(name: String) {
        guard available, enabledFlag else { return }
        start(name: name)
    }

    // MARK: On / off

    func enable(name: String) {
        guard available else { status = .failed(.unavailable); return }
        _ = identity.ensureId()
        enabledFlag = true
        // Android req 5b: reminded on every enable while my route is shared.
        if shareRoute { routeActiveAlert = true }
        start(name: name)
    }

    func disable() {
        enabledFlag = false
        stopListening()
        status = .off
        Task { try? await updateMyUser(["buddyEnabled": false, "sharing": false]) }
    }

    private func start(name: String) {
        status = .connecting
        Task {
            guard await ensureSession() else { return }
            try? await updateMyUser(["displayName": String(name.prefix(200)), "buddyEnabled": true, "sharing": authorized])
            status = .on
            LocalAlerts.prepare()
            startListening()
            Task { await pruneOldPositions() }
            if let link = pendingInvite { pendingInvite = nil; await openInvite(link, name: name) }
        }
    }

    func updateName(_ name: String) {
        guard status == .on else { return }
        Task { try? await updateMyUser(["displayName": String(name.prefix(200))]) }
    }

    // MARK: Session (ensureSession on Android)

    /// One at a time: two parallel sign-ins would make two users.
    private func ensureSession() async -> Bool {
        if let t = sessionTask { return await t.value }
        let t = Task { await runSession() }
        sessionTask = t
        let ok = await t.value
        sessionTask = nil
        return ok
    }

    private func runSession() async -> Bool {
        do {
            let appId = identity.ensureId()
            let uid: String
            if let user = Auth.auth().currentUser { uid = user.uid }
            else { uid = try await Auth.auth().signInAnonymously().user.uid }
            let authMap = db.collection("authMap").document(uid)
            let selfRef = db.collection("users").document(appId).collection("private").document("self")
            // The authMap claim must come first: the rules resolve the caller's App ID from it.
            do {
                try await authMap.setData(["appId": appId])
            } catch let denied where isDenied(denied) {
                // Owned by another sign-in: a restored backup. Prove it with the recovery key.
                let recovered = try await recover(appId: appId, uid: uid, authMap: authMap, selfRef: selfRef)
                if !recovered {
                    if identity.isRestorePending { identity.replaceRefusedId() }
                    throw denied
                }
            }
            identity.promotePendingRecoveryKey()
            let key = identity.ensureRecoveryKey()
            try await selfRef.setData([
                "authUid": uid,
                "recoveryHash": BuddyIdentity.sha256Hex(key),
                "updatedAt": FieldValue.serverTimestamp()
            ], merge: true)
            identity.clearRestorePending()
            // createdAt ("member since") only when the profile has none yet.
            let userRef = db.collection("users").document(appId)
            let existing = try? await userRef.getDocument()
            var data: [String: Any] = [
                "updatedAt": FieldValue.serverTimestamp(),
                "authUid": FieldValue.delete(),
                "fcmToken": FieldValue.delete(),
                "perBuddy": true
            ]
            if existing?.exists != true || existing?.get("createdAt") == nil {
                data["createdAt"] = FieldValue.serverTimestamp()
            }
            try await userRef.setData(data, merge: true)
            return true
        } catch {
            status = .failed(map(error))
            return false
        }
    }

    private func recover(appId: String, uid: String, authMap: DocumentReference, selfRef: DocumentReference) async throws -> Bool {
        let keys = [identity.recoveryKey, identity.pendingRecoveryKey].compactMap { $0 }
        for key in Set(keys) {
            do {
                try await authMap.setData(["appId": appId, "recoveryKey": key])
                let next = identity.newPendingRecoveryKey()
                try await selfRef.setData([
                    "authUid": uid,
                    "recoveryHash": BuddyIdentity.sha256Hex(next),
                    "updatedAt": FieldValue.serverTimestamp()
                ], merge: true)
                identity.promotePendingRecoveryKey()
                try await authMap.setData(["appId": appId])   // drop the key from the server copy
                return true
            } catch { continue }
        }
        return false
    }

    private func updateMyUser(_ fields: [String: Any]) async throws {
        guard available, let id = identity.appId, Auth.auth().currentUser != nil else { return }
        var data = fields
        data["updatedAt"] = FieldValue.serverTimestamp()
        try await db.collection("users").document(id).setData(data, merge: true)
    }

    // MARK: Requests

    /// Add a buddy by their code.
    func requestLink(code: String, name: String) async -> Result<Void, BuddyFailure> {
        let target = BuddyCode.normalize(code)
        guard let me = identity.appId, status == .on else { return .failure(.unavailable) }
        guard target != me, BuddyCode.isValid(target) else { return .failure(.notFound) }
        let ref = db.collection("links").document(buddyLinkId(me, target))
        var creating = true
        do {
            let pre = try await ref.getDocument()
            let preState = pre.exists ? BuddyLinkState.parse(pre.get("state") as? String) : nil
            if preState == .accepted { return .failure(.alreadyConnected) }
            let action = BuddyLinkDecisions.requestAction(preState)
            creating = action != .bumpExisting
            if action == .recreatePending { try await ref.delete() }
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let fromName = String(name.prefix(200))
            // @Sendable: Firestore runs this off the main thread.
            _ = try await db.runTransaction { @Sendable tx, errorPointer -> Any? in
                let snap: DocumentSnapshot
                do { snap = try tx.getDocument(ref) } catch { errorPointer?.pointee = error as NSError; return nil }
                if !snap.exists {
                    tx.setData([
                        "a": me, "b": target, "state": "pending",
                        "reqCount": 1, "reqWindowStart": now, "fromName": fromName,
                        "createdAt": FieldValue.serverTimestamp(), "updatedAt": FieldValue.serverTimestamp()
                    ], forDocument: ref)
                } else {
                    // Live link: bump the 24 h alert counter, keep the state.
                    let start = (snap.get("reqWindowStart") as? NSNumber)?.int64Value ?? 0
                    let within = now - start <= BuddyConstants.requestAlertWindowMs
                    let count = (snap.get("reqCount") as? NSNumber)?.int64Value ?? 0
                    var upd: [String: Any] = [
                        "reqCount": within ? count + 1 : 1,
                        "reqWindowStart": within ? start : now,
                        "updatedAt": FieldValue.serverTimestamp()
                    ]
                    if !fromName.isEmpty { upd["fromName"] = fromName }
                    tx.updateData(upd, forDocument: ref)
                }
                return nil
            }
            return .success(())
        } catch {
            // The create rule refuses a code with no profile behind it: "no one found".
            let f = map(error)
            return .failure(creating && f == .permission ? .notFound : f)
        }
    }

    /// An invite link was opened (joggin://buddy/v1/<id>?exp=…).
    func openInvite(_ raw: String, name: String) async {
        let s = AppStrings.current
        switch BuddyInvite.parse(raw) {
        case .malformed: notice = s.buddyInviteInvalid
        case .expired: notice = s.buddyInviteExpired
        case .valid(let from):
            guard status == .on else {
                pendingInvite = raw
                notice = s.buddyInviteNeedsEnable
                return
            }
            guard let me = identity.appId, from != me else { notice = s.buddySelfInvite; return }
            // SECURITY (2026-12-23): ask first, as Android does. Opening a link must never
            // link the user to someone by itself (a stranger's request plus their link).
            inviteToConfirm = from
        }
    }

    /// The user tapped Accept on the invite question: accept the inviter's pending request
    /// if there is one, otherwise send them a request.
    func acceptInvite(from: String, name: String) async {
        let s = AppStrings.current
        inviteToConfirm = nil
        guard status == .on, let me = identity.appId, from != me else { return }
        acceptedByMe.insert(from)
        let ref = db.collection("links").document(buddyLinkId(me, from))
        do {
            let result = try await db.runTransaction { @Sendable tx, errorPointer -> Any? in
                let snap: DocumentSnapshot
                do { snap = try tx.getDocument(ref) } catch { errorPointer?.pointee = error as NSError; return nil }
                let state = snap.exists ? BuddyLinkState.parse(snap.get("state") as? String) : nil
                let act = BuddyLinkDecisions.inviteAction(me: me, state: state, b: snap.get("b") as? String)
                if act == .acceptExisting {
                    tx.updateData(["state": "accepted", "updatedAt": FieldValue.serverTimestamp()], forDocument: ref)
                }
                return act == .sendRequest ? "send" : "connected"
            }
            if result as? String == "send" {
                switch await requestLink(code: from, name: name) {
                case .success: notice = s.buddyRequestSentToInviter
                case .failure(let f): notice = s.buddyFailure(f)
                }
            } else {
                notice = s.buddyAdded
            }
        } catch {
            notice = s.buddyFailure(map(error))
        }
    }

    func accept(_ link: BuddyLink) {
        guard let me = identity.appId, BuddyLinkDecisions.canAccept(me: me, state: link.state, b: link.b) else { return }
        acceptedByMe.insert(link.a)
        setState(link, "accepted")
    }
    func decline(_ link: BuddyLink) { setState(link, "declined") }
    func remove(_ link: BuddyLink) { setState(link, "removed") }

    private func setState(_ link: BuddyLink, _ state: String) {
        Task {
            do {
                try await db.collection("links").document(link.linkId)
                    .updateData(["state": state, "updatedAt": FieldValue.serverTimestamp()])
            } catch { notice = AppStrings.current.buddyFailure(map(error)) }
        }
    }

    /// The per-buddy switch: they see each other only when both sides are on. Set by the
    /// user, so a walk together ending no longer undoes it.
    func setShare(_ view: BuddyView, on: Bool) {
        Self.tempShares.remove(view.link.linkId)
        Task {
            if !(await setShareRaw(linkId: view.link.linkId, a: view.link.a, on: on)) {
                notice = AppStrings.current.buddyUnavailable
            }
        }
    }

    /// My side of a link's share switch. True once the server has it.
    func setShareRaw(linkId: String, a: String, on: Bool) async -> Bool {
        guard let me = identity.appId else { return false }
        do {
            try await db.collection("links").document(linkId).updateData([
                (a == me ? "shareA" : "shareB"): on ? FieldValue.serverTimestamp() : FieldValue.delete(),
                "updatedAt": FieldValue.serverTimestamp()
            ])
            if on { gate.reset() }   // send a fresh position straight away
            return true
        } catch { return false }
    }

    /// Links whose switch is on only for the current walk together (Android's key, kept
    /// until the switch-off reaches the server so a walk ending offline is retried).
    static var tempShares: Set<String> {
        get { Set(UserDefaults.standard.stringArray(forKey: "buddy_run_shares_temporary") ?? []) }
        set { UserDefaults.standard.set(Array(newValue), forKey: "buddy_run_shares_temporary") }
    }

    // MARK: Share my route (Android BuddyShareMode, kept on until switched back)

    /// The user's own "Share my route" switch, kept across launches and Buddy Link off/on.
    @Published private(set) var shareRoute = UserDefaults.standard.bool(forKey: "buddy_share_route")
    /// Shown once after Buddy Link is turned on while my route is shared.
    @Published var routeActiveAlert = false

    func setShareRoute(_ on: Bool) async -> Bool {
        guard await setRouteMode(on) else { return false }
        shareRoute = on
        UserDefaults.standard.set(on, forKey: "buddy_share_route")
        return true
    }

    // MARK: Buddies' routes (Android refreshTrailSubscription / visibleTrailFor)

    /// Trails of live buddies who share their route, since both switches were on.
    @Published private(set) var buddyTrails: [String: [BuddyTrailPoint]] = [:]
    /// "Show history": every loaded point, not only the current activity.
    @Published var showHistory = false
    private var trailListeners: [String: (since: Date, listener: ListenerRegistration)] = [:]

    /// What the map draws for a buddy: their current route, or all of it with history on.
    func visibleTrail(_ id: String, now: Date = Date()) -> [BuddyTrailPoint] {
        let trail = buddyTrails[id] ?? []
        return showHistory ? trail : BuddyLiveRoute.currentSegment(trail, now: now)
    }

    /// Listens to each live buddy in Route mode; the rules allow only points written since
    /// both switched on. A buddy switching back to location-only stops it and clears the line.
    private func refreshBuddyTrails() {
        var wanted: [String: Date] = [:]
        for v in activeBuddies where v.isLive() && v.bothShare && v.user.sharesRoute {
            guard let a = v.link.shareA, let b = v.link.shareB else { continue }
            wanted[v.id] = max(Date().addingTimeInterval(-BuddyConstants.retentionSec), max(a, b).addingTimeInterval(0.001))
        }
        for (id, entry) in trailListeners where wanted[id] == nil || abs(wanted[id]!.timeIntervalSince(entry.since)) > 1 {
            entry.listener.remove(); trailListeners[id] = nil; buddyTrails[id] = nil
        }
        for (id, since) in wanted where trailListeners[id] == nil {
            let l = db.collection("locations").document(id).collection("trail")
                .whereField("at", isGreaterThanOrEqualTo: Timestamp(date: since))
                .order(by: "at").limit(toLast: 1500)
                .addSnapshotListener { [weak self] qs, err in
                    MainActor.assumeIsolated {
                        guard let self else { return }
                        // Refused (not readable yet): dropped, so the next buddy update retries.
                        if err != nil { self.trailListeners.removeValue(forKey: id)?.listener.remove(); return }
                        self.buddyTrails[id] = (qs?.documents ?? []).compactMap { d in
                            guard let lat = d.get("lat") as? Double, let lon = d.get("lon") as? Double,
                                  let at = (d.get("at") as? Timestamp)?.dateValue() else { return nil }
                            return BuddyTrailPoint(lat: lat, lon: lon, at: at)
                        }
                    }
                }
            trailListeners[id] = (since, l)
        }
    }

    // MARK: Route mode (trail points: my own switch, or just for a walk together)

    /// When on, each position also goes to my trail, which partners draw as a line.
    private(set) var routeMode = UserDefaults.standard.bool(forKey: "buddy_run_route_temporary")

    func setRouteMode(_ on: Bool) async -> Bool {
        do {
            try await updateMyUser(["shareMode": on ? "route" : "ping"])
            routeMode = on
            UserDefaults.standard.set(on, forKey: "buddy_run_route_temporary")
            return true
        } catch { return false }
    }

    /// Deletes my trail points, so Route for this walk shows this walk only, not older ones.
    func clearMyTrail() async -> Bool {
        guard let me = identity.appId else { return false }
        do {
            try await deleteAll(db.collection("locations").document(me).collection("trail")
                .whereField("at", isLessThan: Timestamp(date: Date())))
            return true
        } catch { return false }
    }

    /// Keeps the retention promise from the phone (pruneOldTrail on Android): nothing on the
    /// server expires old positions. Tried again at the next start if it fails.
    private func pruneOldPositions() async {
        guard let me = identity.appId else { return }
        let ref = db.collection("locations").document(me)
        let oldest = Date().addingTimeInterval(-BuddyConstants.locationRetentionSec)
        // A transaction, so a fresh position written meanwhile is never the one deleted.
        _ = try? await db.runTransaction { @Sendable tx, errorPointer -> Any? in
            do {
                if let at = try tx.getDocument(ref).get("at") as? Timestamp, at.dateValue() < oldest {
                    tx.deleteDocument(ref)
                }
            } catch { errorPointer?.pointee = error as NSError }
            return nil
        }
        try? await deleteAll(ref.collection("trail").whereField("at", isLessThan:
            Timestamp(date: Date().addingTimeInterval(-BuddyConstants.retentionSec))))
    }

    // MARK: Live position

    private func maybeWrite(_ loc: CLLocation) {
        guard status == .on, authorized, let me = identity.appId,
              activeBuddies.contains(where: { $0.iShare }),
              gate.shouldWrite(loc, minInterval: BatterySaver.isOn ? BatterySaver.buddyIntervalSec : BuddyConstants.liveIntervalSec)
        else { return }
        let at = loc.timestamp
        let data: [String: Any] = [
            "lat": loc.coordinate.latitude, "lon": loc.coordinate.longitude,
            "at": Timestamp(date: at),
            "expireAt": Timestamp(date: at.addingTimeInterval(BuddyConstants.retentionSec))
        ]
        // One batch, so an offline trail point isn't held back behind the fix's ack.
        let ref = db.collection("locations").document(me)
        let batch = db.batch()
        batch.setData(data, forDocument: ref)
        // Route points only while recording, not paused or idle (Android shouldAppendTrailPoint).
        if routeMode && tracker?.state == .running {
            batch.setData(data, forDocument: ref.collection("trail").document())
        }
        batch.commit()
    }

    /// Accepted, unblocked buddy by App ID.
    func buddyView(_ appId: String) -> BuddyView? { activeBuddies.first { $0.id == appId } }

    // MARK: Listening (observeBuddies / observePendingRequests on Android)

    private func startListening() {
        stopListening()
        guard let me = identity.appId else { return }
        let linksRef = db.collection("links")
        listeners.append(linksRef.whereField("state", isEqualTo: "accepted").whereField("a", isEqualTo: me)
            .addSnapshotListener(includeMetadataChanges: true) { [weak self] qs, _ in
                MainActor.assumeIsolated { self?.reportedA = true; self?.onLinks(qs, me: me) }
            })
        listeners.append(linksRef.whereField("state", isEqualTo: "accepted").whereField("b", isEqualTo: me)
            .addSnapshotListener(includeMetadataChanges: true) { [weak self] qs, _ in
                MainActor.assumeIsolated { self?.reportedB = true; self?.onLinks(qs, me: me) }
            })
        listeners.append(linksRef.whereField("b", isEqualTo: me).whereField("state", isEqualTo: "pending")
            .addSnapshotListener { [weak self] qs, _ in
                MainActor.assumeIsolated {
                    guard let self else { return }
                    let now = qs?.documents.map(Self.link) ?? []
                    self.alertNewRequests(now)
                    self.incoming = now
                }
            })
        listeners.append(linksRef.whereField("a", isEqualTo: me).whereField("state", isEqualTo: "pending")
            .addSnapshotListener { [weak self] qs, _ in
                MainActor.assumeIsolated { self?.outgoing = qs?.documents.map(Self.link) ?? [] }
            })
        listeners.append(db.collection("users").document(me).collection("blocked")
            .addSnapshotListener { [weak self] qs, _ in
                MainActor.assumeIsolated {
                    self?.blocked = Dictionary(uniqueKeysWithValues: (qs?.documents ?? []).map {
                        ($0.documentID, $0.get("name") as? String ?? "")
                    })
                }
            })
        watchCheers(me)
        watchLocationRequests(me)
        if photoShared, let jpeg = myPhoto { Task { _ = await uploadPhoto(jpeg) } }
    }

    private func stopListening() {
        listeners.forEach { $0.remove() }; listeners = []
        userListeners.values.forEach { $0.remove() }; userListeners = [:]
        locListeners.values.forEach { $0.remove() }; locListeners = [:]
        cheerListener?.remove(); cheerListener = nil
        photoListeners.values.forEach { $0.remove() }; photoListeners = [:]; photos = [:]
        locReqListener?.remove(); locReqListener = nil
        links = [:]; users = [:]; locations = [:]; visible = []
        reportedA = false; reportedB = false
        buddies = []; incoming = []; outgoing = []; blocked = [:]
        prevPending = nil; prevBuddyIds = nil; prevBuddies = []; prevOnline = nil
        trailListeners.values.forEach { $0.listener.remove() }; trailListeners = [:]; buddyTrails = [:]
        showHistory = false
    }

    /// My cheer inbox: each cheer is shown once, then deleted (TTL is the backstop).
    private func watchCheers(_ me: String) {
        cheerListener = db.collection("cheers").document(me).collection("inbox")
            .order(by: "at")
            .addSnapshotListener { [weak self] qs, err in
                MainActor.assumeIsolated {
                    guard let self else { return }
                    if err != nil {
                        // A refused listener is dead for good: re-attach after a pause.
                        self.cheerListener?.remove(); self.cheerListener = nil
                        Task { @MainActor in
                            try? await Task.sleep(for: .seconds(BuddyConstants.listenerRetrySec))
                            if self.status == .on, self.cheerListener == nil { self.watchCheers(me) }
                        }
                        return
                    }
                    for d in qs?.documents ?? [] {
                        defer { d.reference.delete() }
                        guard self.seenCheers.insert(d.documentID).inserted,
                              let from = d.get("from") as? String, self.blocked[from] == nil,
                              let at = (d.get("at") as? Timestamp)?.dateValue(),
                              Date().timeIntervalSince(at) < BuddyConstants.staleSec else { continue }
                        let name = (d.get("fromName") as? String).flatMap { $0.isEmpty ? nil : $0 }
                            ?? self.users[from]?.displayName ?? "Buddy"
                        self.cheerBanner = AppStrings.current.buddyCheerReceived(name)
                        LocalAlerts.post(.cheer, title: AppStrings.current.buddyNotifCheerTitle(name),
                                         body: AppStrings.current.buddyNotifCheerBody)
                    }
                }
            }
    }

    // MARK: Cheers, blocking, reports

    /// Returns the message to show the sender.
    func sendCheer(to v: BuddyView, name: String) -> String {
        let s = AppStrings.current
        switch cheerLimit.decide(v.id) {
        case .cooldown: return s.buddyCheerCooldown
        case .dailyCap: return s.buddyCheerDailyCap
        case .allowed: break
        }
        let now = Date()
        _ = db.collection("cheers").document(v.id).collection("inbox").addDocument(data: [
            "from": identity.appId ?? "",
            "fromName": String(name.prefix(200)),
            "at": Timestamp(date: now),
            "expireAt": Timestamp(date: now.addingTimeInterval(24 * 3600))
        ])
        return s.buddyCheerSent(v.name)
    }

    /// Blocking keeps the link, so unblocking brings the buddy back; the rules hide
    /// location and cheers both ways while the block is there.
    func block(_ appId: String, name: String) async throws {
        guard let me = identity.appId else { throw BuddyFailure.unavailable }
        try await db.collection("users").document(me).collection("blocked").document(appId)
            .setData(["at": FieldValue.serverTimestamp(), "name": String(name.prefix(200))])
    }

    func unblock(_ appId: String) {
        guard let me = identity.appId else { return }
        db.collection("users").document(me).collection("blocked").document(appId).delete()
    }

    /// Blocks straight away, then files the report (one per pair, so a repeat replaces it).
    func report(_ appId: String, name: String, reason: ReportReason) async -> String {
        let s = AppStrings.current
        guard let me = identity.appId else { return s.buddyUnavailable }
        do { try await block(appId, name: name) } catch { return s.buddyUnavailable }
        do {
            try await db.collection("reports").document("\(me)_\(appId)").setData([
                "from": me, "target": appId, "name": String(name.prefix(200)),
                "reason": reason.rawValue, "at": FieldValue.serverTimestamp()
            ])
            return s.reportSent
        } catch {
            return s.reportFailed
        }
    }

    // MARK: Delete my data (deleteAllMyData on Android)

    /// Removes everything this App ID has on the server, retires the ID for good and
    /// turns Buddy Link off. Any failure stops with ownership intact, so a retry can finish.
    func deleteMyData() async -> Bool {
        guard let me = identity.appId, await ensureSession() else { return false }
        // First, while I still own it: a live web link would go on showing my last position.
        if activeShare != nil {
            guard await stopShareLink() else { return false }
        }
        do {
            let loc = db.collection("locations").document(me)
            let user = db.collection("users").document(me)
            try await deleteAll(loc.collection("trail"))
            try await deleteAll(loc.collection("locReq"))
            try await loc.delete()
            try await deleteAll(db.collection("cheers").document(me).collection("inbox"))
            try await deleteAll(db.collection("runSignals").document(me).collection("inbox"))
            try await deleteAll(user.collection("blocked"))
            try await user.collection("shared").document("photo").delete()
            try await db.collection("profiles").document(me).delete()
            try await deleteAll(db.collection("links").whereField("a", isEqualTo: me))
            try await deleteAll(db.collection("links").whereField("b", isEqualTo: me))
            // One write: the retired mark is what lets the rules delete the profile and free the username.
            let handle = db.collection("handles").document(me)
            let batch = db.batch()
            batch.setData(["at": FieldValue.serverTimestamp()], forDocument: db.collection("retired").document(me))
            if let key = try await handle.getDocument(source: .server).get("key") as? String {
                batch.deleteDocument(db.collection("usernames").document(key))
                batch.deleteDocument(handle)
            }
            batch.deleteDocument(user)
            batch.deleteDocument(user.collection("private").document("self"))
            try await batch.commit()
            if let uid = Auth.auth().currentUser?.uid { try await db.collection("authMap").document(uid).delete() }
        } catch {
            return false
        }
        stopListening()
        identity.reset()
        enabledFlag = false
        // Android: only deleting my data resets the share mode.
        shareRoute = false; routeMode = false
        UserDefaults.standard.set(false, forKey: "buddy_share_route")
        UserDefaults.standard.set(false, forKey: "buddy_run_route_temporary")
        UserDefaults.standard.set(false, forKey: "buddy_show_stats")
        status = .off
        return true
    }

    private func deleteAll(_ query: Query) async throws {
        while true {
            let docs = try await query.limit(to: 400).getDocuments(source: .server).documents
            if docs.isEmpty { return }
            try await withThrowingTaskGroup(of: Void.self) { group in
                for d in docs { group.addTask { try await d.reference.delete() } }
                try await group.waitForAll()
            }
        }
    }

    // MARK: Restore

    /// Takes on the Buddy Link identity from a backup (after the user agreed). Only when
    /// this phone has none yet, as on Android.
    func adoptFromBackup(appId: String, recoveryKey: String?, name: String) {
        guard identity.appId == nil else { return }
        identity.adopt(appId: appId, recoveryKey: recoveryKey)
        if enabledFlag { start(name: name) }
    }

    var hasIdentity: Bool { identity.appId != nil }
    var recoveryKeyForBackup: String? { identity.recoveryKey }

    private func onLinks(_ qs: QuerySnapshot?, me: String) {
        guard let qs else { return }
        for ch in qs.documentChanges where ch.type == .removed {
            let link = Self.link(ch.document)
            links[link.linkId] = nil
            setVisible(link.other(than: me), false)
        }
        for d in qs.documents {
            let link = Self.link(d)
            let other = link.other(than: me)
            links[link.linkId] = link
            watchUser(other)
            // Switching on waits for the server (the read is refused before then); off is immediate.
            if link.shareA == nil || link.shareB == nil { setVisible(other, false) }
            else if !d.metadata.hasPendingWrites { setVisible(other, true) }
        }
        emit(me: me)
    }

    private func emit(me: String) {
        // Wait for both halves, or buddies from the second query would look new every start.
        guard reportedA, reportedB else { return }
        buddies = links.values.map { link in
            let other = link.other(than: me)
            return BuddyView(user: users[other] ?? BuddyUser(appId: other), link: link,
                             location: visible.contains(other) ? locations[other] : nil,
                             iShare: link.iShare(me), theyShare: link.theyShare(me))
        }.sorted { $0.name.localizedCaseInsensitiveCompare($1.name) == .orderedAscending }
        alertNewBuddies()
        refreshBuddyTrails()
    }

    /// Accepted, unlinked and online alerts from the change in my buddy list (Android:
    /// detectBuddyTransitions).
    private func alertNewBuddies() {
        let s = AppStrings.current
        for ev in BuddyTransitions.buddyEvents(prevBuddyIds, buddies, previous: prevBuddies) {
            switch ev {
            case .accepted(let id, let name) where !acceptedByMe.contains(id):
                // Their name loads just after the link does, so give it a moment.
                Task { @MainActor [weak self] in
                    try? await Task.sleep(for: .seconds(3))
                    guard let self, let v = self.buddyView(id) else { return }
                    LocalAlerts.post(.accepted, title: s.buddyNotifAcceptedTitle,
                                     body: s.buddyNotifAcceptedBody(v.user.displayName.isEmpty ? name : v.user.displayName))
                }
            case .unlinked(let name):
                LocalAlerts.post(.unlinked, title: s.buddyNotifUnlinkedTitle, body: s.buddyUnlinkedWarning(name))
            default: break
            }
        }
        prevBuddyIds = BuddyTransitions.buddySnapshot(buddies)
        prevBuddies = buddies
        let unblocked = activeBuddies
        for case let .cameOnline(id, name) in BuddyTransitions.onlineEvents(prevOnline, unblocked) {
            // Tapping it shows them on the map (MedalWatch routes the tap).
            LocalAlerts.post(.online, title: s.buddyNotifOnlineTitle, body: s.buddyNotifOnlineBody(name),
                             userInfo: [MedalWatch.buddyKey: id])
        }
        prevOnline = BuddyTransitions.onlineSnapshot(unblocked)
    }

    /// New requests and re-requests, at most twice per request in 24 h (Android:
    /// pendingEvents + mayAlertRequest).
    private func alertNewRequests(_ now: [BuddyLink]) {
        defer { prevPending = BuddyTransitions.pendingSnapshot(now) }
        let s = AppStrings.current
        for case let .requestReceived(l) in BuddyTransitions.pendingEvents(prevPending, now) where blocked[l.a] == nil {
            guard let log = BuddyTransitions.recordRequestAlert(requestAlertLog, linkId: l.linkId,
                                                                nowMs: Int64(Date().timeIntervalSince1970 * 1000)) else { continue }
            requestAlertLog = log
            LocalAlerts.post(.request, title: l.fromName.isEmpty ? s.buddyNotifRequestTitle : s.buddyNotifRequestFrom(l.fromName),
                             body: s.buddyNotifRequestBody)
        }
    }
    private func watchUser(_ other: String) {
        guard userListeners[other] == nil, let me = identity.appId else { return }
        watchPhoto(other)
        userListeners[other] = db.collection("users").document(other).addSnapshotListener { [weak self] s, _ in
            MainActor.assumeIsolated {
                guard let self, let s, s.exists else { return }
                let user = BuddyUser(appId: other,
                                     displayName: s.get("displayName") as? String ?? "",
                                     buddyEnabled: s.get("buddyEnabled") as? Bool ?? false,
                                     sharing: s.get("sharing") as? Bool ?? false,
                                     createdAt: (s.get("createdAt") as? Timestamp)?.dateValue(),
                                     shareMode: s.get("shareMode") as? String ?? "ping")
                self.users[other] = user
                if user.sharing && self.visible.contains(other) { self.watchLocation(other) }
                self.emit(me: me)
            }
        }
    }

    private func setVisible(_ other: String, _ on: Bool) {
        if on {
            visible.insert(other)
            watchLocation(other)
        } else if visible.remove(other) != nil {
            locListeners.removeValue(forKey: other)?.remove()
            locations[other] = nil
        }
    }

    /// The rules refuse a location read while either side isn't sharing, and a refused
    /// listener is dead for good, so it is re-attached after a pause.
    private func watchLocation(_ other: String) {
        guard locListeners[other] == nil, let me = identity.appId else { return }
        locListeners[other] = db.collection("locations").document(other).addSnapshotListener { [weak self] s, err in
            MainActor.assumeIsolated {
                guard let self else { return }
                if err != nil {
                    self.locListeners.removeValue(forKey: other)?.remove()
                    Task { @MainActor in
                        try? await Task.sleep(for: .seconds(BuddyConstants.listenerRetrySec))
                        if self.visible.contains(other) { self.watchLocation(other) }
                    }
                    return
                }
                guard let s, let lat = s.get("lat") as? Double, let lon = s.get("lon") as? Double,
                      let at = (s.get("at") as? Timestamp)?.dateValue() else { return }
                self.locations[other] = BuddyLocation(lat: lat, lon: lon, at: at)
                self.emit(me: me)
            }
        }
    }

    // MARK: Pictures

    /// My picture (base64 thumbnail), kept on the phone; shared only while photoShared is on.
    var myPhoto: String? { UserDefaults.standard.string(forKey: "buddy_photo_jpeg") }
    var photoShared: Bool { UserDefaults.standard.bool(forKey: "buddy_show_photo") }

    /// New picture chosen (nil = removed). Returns false if the server didn't take it.
    func setMyPhoto(_ jpeg: String?) async -> Bool {
        UserDefaults.standard.set(jpeg, forKey: "buddy_photo_jpeg")
        objectWillChange.send()
        guard photoShared else { return true }
        return await uploadPhoto(jpeg)
    }

    /// "Show my picture to others": off also removes it from the server.
    func setPhotoShared(_ on: Bool) async -> Bool {
        UserDefaults.standard.set(on, forKey: "buddy_show_photo")
        objectWillChange.send()
        return await uploadPhoto(on ? myPhoto : nil)
    }

    private func uploadPhoto(_ jpeg: String?) async -> Bool {
        guard status == .on, let me = identity.appId else { return false }
        let ref = db.collection("users").document(me).collection("shared").document("photo")
        do {
            if let jpeg { try await ref.setData(["jpeg": jpeg, "updatedAt": FieldValue.serverTimestamp()]) }
            else { try await ref.delete() }
            _ = await refreshPublicProfile()
            return true
        } catch { return false }
    }

    private func watchPhoto(_ other: String) {
        guard photoListeners[other] == nil else { return }
        photoListeners[other] = db.collection("users").document(other).collection("shared").document("photo")
            .addSnapshotListener { [weak self] s, err in
                MainActor.assumeIsolated {
                    guard let self else { return }
                    if err != nil {
                        // Refused (e.g. their Buddy Link is off): try again later.
                        self.photoListeners.removeValue(forKey: other)?.remove()
                        self.photos[other] = nil
                        Task { @MainActor in
                            try? await Task.sleep(for: .seconds(5 * BuddyConstants.listenerRetrySec))
                            if self.userListeners[other] != nil { self.watchPhoto(other) }
                        }
                        return
                    }
                    self.photos[other] = (s?.get("jpeg") as? String).flatMap(PhotoThumbnail.decode)
                }
            }
    }

    // MARK: Location requests

    /// Ask a buddy's phone for a fresh position (at most every 2 minutes per buddy).
    /// False when asked too recently.
    func requestLocation(_ v: BuddyView) -> Bool {
        guard let me = identity.appId else { return false }
        if let last = lastAskAt[v.id], Date().timeIntervalSince(last) < 120 { return false }
        lastAskAt[v.id] = Date()
        db.collection("locations").document(v.id).collection("locReq").document(me)
            .setData(["at": FieldValue.serverTimestamp()])
        return true
    }

    /// A buddy asked where I am: answer with one fix while the app is open or recording,
    /// at most once a minute whoever asks.
    private func watchLocationRequests(_ me: String) {
        locReqListener = db.collection("locations").document(me).collection("locReq")
            .addSnapshotListener { [weak self] qs, _ in
                MainActor.assumeIsolated {
                    guard let self, let docs = qs?.documents, !docs.isEmpty else { return }
                    docs.forEach { $0.reference.delete() }
                    let open = UIApplication.shared.applicationState == .active
                    let recording = self.tracker.map { $0.state != .idle } ?? false
                    guard open || recording else { return }
                    if let last = self.lastAnswerAt, Date().timeIntervalSince(last) < 60 { return }
                    self.lastAnswerAt = Date()
                    self.gate.reset()
                    LocalAlerts.post(.locationShared, title: AppStrings.current.buddyNotifLocationSharedTitle,
                                     body: AppStrings.current.buddyNotifLocationSharedBody, quiet: true)
                    if let loc = self.lastLocation, Date().timeIntervalSince(loc.timestamp) < 120 {
                        self.maybeWrite(loc)
                    } else {
                        self.tracker?.startPreview()   // the next fix goes out (gate was reset)
                    }
                }
            }
    }

    // MARK: Usernames (permanent once claimed; public only while profiles/{me} exists)

    /// My claimed username (nil if none) and whether I can be found by it.
    func myUsername() async -> (name: String?, isPublic: Bool)? {
        guard let me = identity.appId else { return nil }
        do {
            let handle = try await db.collection("handles").document(me).getDocument(source: .server)
            let profile = try await db.collection("profiles").document(me).getDocument(source: .server)
            let name = handle.get("name") as? String ?? profile.get("username") as? String ?? handle.get("key") as? String
            return (name, profile.exists)
        } catch { return nil }
    }

    enum UsernameResult: Equatable { case ok, taken, failed }

    /// Claims the name (if not yet) and publishes the profile. A taken name fails the whole batch.
    func goPublic(_ typed: String, stats: BadgeStats?) async -> UsernameResult {
        guard let me = identity.appId, let key = Usernames.key(typed), Usernames.allowed(key) else { return .taken }
        let handle = db.collection("handles").document(me)
        do {
            let mine = try await handle.getDocument(source: .server)
            let claimed = mine.get("key") as? String
            if let claimed, claimed != key { return .taken }   // a username is permanent
            let shown = mine.get("name") as? String ?? Usernames.clean(typed)
            let batch = db.batch()
            if claimed == nil {
                batch.setData(["appId": me], forDocument: db.collection("usernames").document(key))
                batch.setData(["key": key, "name": shown], forDocument: handle)
            }
            batch.setData(profileData(shown, stats: stats), forDocument: db.collection("profiles").document(me))
            try await batch.commit()
            UserDefaults.standard.set(stats != nil, forKey: "buddy_show_stats")
            return .ok
        } catch {
            let e = error as NSError
            return e.domain == FirestoreErrorDomain && e.code == FirestoreErrorCode.permissionDenied.rawValue ? .taken : .failed
        }
    }

    func goPrivate() async -> Bool {
        guard let me = identity.appId else { return false }
        do { try await db.collection("profiles").document(me).delete(); return true } catch { return false }
    }

    var statsShown: Bool { UserDefaults.standard.bool(forKey: "buddy_show_stats") }

    /// Re-publishes my public profile when the picture or badge changed (only while public).
    func refreshPublicProfile(stats: BadgeStats? = nil) async -> Bool {
        guard let me = identity.appId else { return false }
        let ref = db.collection("profiles").document(me)
        do {
            let p = try await ref.getDocument(source: .server)
            guard let name = p.get("username") as? String else { return true }
            let badge = stats ?? (statsShown ? BadgeStats.from(p.get("stats")) : nil)
            try await ref.setData(profileData(name, stats: badge))
            return true
        } catch { return false }
    }

    func setStatsShown(_ on: Bool, stats: BadgeStats) async -> Bool {
        UserDefaults.standard.set(on, forKey: "buddy_show_stats")
        objectWillChange.send()
        guard let me = identity.appId else { return false }
        let ref = db.collection("profiles").document(me)
        do {
            let p = try await ref.getDocument(source: .server)
            guard let name = p.get("username") as? String else { return true }
            try await ref.setData(profileData(name, stats: on ? stats : nil))
            return true
        } catch { return false }
    }

    private func profileData(_ name: String, stats: BadgeStats?) -> [String: Any] {
        var d: [String: Any] = ["username": name, "updatedAt": FieldValue.serverTimestamp()]
        if photoShared, let jpeg = myPhoto { d["jpeg"] = jpeg }
        if let stats { d["stats"] = stats.map }
        return d
    }

    /// Looks up a public user by exact username. Unknown, private and blocking users all
    /// read as "not found" (the rules refuse them alike).
    func findPublic(_ typed: String) async -> Result<PublicProfile?, BuddyFailure> {
        guard let key = Usernames.key(typed) else { return .success(nil) }
        do {
            guard let owner = try await db.collection("usernames").document(key).getDocument(source: .server)
                .get("appId") as? String else { return .success(nil) }
            let p = try await db.collection("profiles").document(owner).getDocument(source: .server)
            guard let name = p.get("username") as? String else { return .success(nil) }
            return .success(PublicProfile(appId: owner, username: name, jpeg: p.get("jpeg") as? String,
                                          stats: BadgeStats.from(p.get("stats"))))
        } catch {
            let f = map(error)
            return f == .permission ? .success(nil) : .failure(f)
        }
    }

    // MARK: Live web link (for people without the app)

    struct ActiveShare: Equatable { var token: String; var expiresMs: Int64; var label: String?
        var expires: Date { Date(timeIntervalSince1970: Double(expiresMs) / 1000) }
        var url: String { LiveWebLink.url(token) }
    }

    /// The link that is live now, if any (Android's jog_prefs keys).
    var activeShare: ActiveShare? {
        let d = UserDefaults.standard
        guard let token = d.string(forKey: "buddy_share_token") else { return nil }
        let share = ActiveShare(token: token, expiresMs: Int64(d.double(forKey: "buddy_share_expires_at")),
                                label: d.string(forKey: "buddy_share_label"))
        return share.expires > Date() ? share : nil
    }

    private func saveShare(_ s: ActiveShare?) {
        let d = UserDefaults.standard
        d.set(s?.token, forKey: "buddy_share_token")
        d.set(s.map { Double($0.expiresMs) }, forKey: "buddy_share_expires_at")
        d.set(s?.label, forKey: "buddy_share_label")
        objectWillChange.send()
    }

    /// Exactly the same Timestamp every time for the same ms, as the rules compare expiresAt.
    private static func timestamp(ms: Int64) -> Timestamp {
        Timestamp(seconds: ms / 1000, nanoseconds: Int32((ms % 1000) * 1_000_000))
    }

    /// Makes the link and sends the first position. False if it couldn't be made.
    func createShareLink(label: String?) async -> Bool {
        guard status == .on, let me = identity.appId else { return false }
        let token = LiveWebLink.newToken()
        let expiresMs = Int64((Date().timeIntervalSince1970 + LiveWebLink.lifetimeSec) * 1000)
        let expires = Self.timestamp(ms: expiresMs)
        let shownLabel = label.map { String($0.trimmingCharacters(in: .whitespacesAndNewlines).prefix(40)) }
            .flatMap { $0.isEmpty ? nil : $0 }
        do {
            // The owner record first: the share's create rule checks the caller owns the token.
            try await db.collection("shareOwners").document(token).setData([
                "ownerAppId": me, "createdAt": FieldValue.serverTimestamp(), "expiresAt": expires
            ])
            var data: [String: Any] = ["expiresAt": expires, "revoked": false]
            if let shownLabel { data["label"] = shownLabel }
            try await db.collection("shares").document(token).setData(data)
        } catch { return false }
        saveShare(ActiveShare(token: token, expiresMs: expiresMs, label: shownLabel))
        shareGate.reset()
        _ = await pingShareLink()
        return true
    }

    /// Sends one position to the link now. False if none could be sent within 15 s.
    func pingShareLink() async -> Bool {
        guard activeShare != nil else { return false }
        if let loc = lastLocation, Date().timeIntervalSince(loc.timestamp) < 120 {
            return await writeShareFix(loc)
        }
        // No fresh fix: the next one goes out.
        sharePingWaiting = true
        tracker?.startPreview()
        return true
    }

    /// While an activity runs, the link follows me (same 10 s / 10 m / 60 s rule as buddies).
    private func mirrorShare(_ loc: CLLocation) {
        guard activeShare != nil else { return }
        let recording = tracker.map { $0.state != .idle } ?? false
        if sharePingWaiting {
            sharePingWaiting = false
            Task { _ = await writeShareFix(loc) }
        } else if recording, shareGate.shouldWrite(loc) {
            Task { _ = await writeShareFix(loc) }
        }
    }

    private func writeShareFix(_ loc: CLLocation) async -> Bool {
        guard let share = activeShare else { return false }
        var data: [String: Any] = [
            "lat": loc.coordinate.latitude, "lon": loc.coordinate.longitude,
            "at": Timestamp(date: loc.timestamp),
            "expiresAt": Self.timestamp(ms: share.expiresMs)   // unchanged: the rules make it write-once
        ]
        if let label = share.label { data["label"] = label }
        let ref = db.collection("shares").document(share.token)
        // Offline the write would only queue: don't leave the user waiting.
        return await withCheckedContinuation { (cont: CheckedContinuation<Bool, Never>) in
            let once = ResumeOnce(cont)
            ref.setData(data, merge: true) { err in once.resume(err == nil) }
            Task {
                try? await Task.sleep(for: .seconds(15))
                once.resume(false)
            }
        }
    }

    /// Stops the link: revoked first so viewers lose it at once. The owner record stays as a
    /// tombstone, so nobody can register the same token again.
    func stopShareLink() async -> Bool {
        guard let token = UserDefaults.standard.string(forKey: "buddy_share_token") else { return true }
        let ref = db.collection("shares").document(token)
        do {
            if activeShare != nil { try await ref.updateData(["revoked": true]) }
        } catch { return false }
        saveShare(nil)
        try? await ref.delete()
        return true
    }

    // MARK: Helpers

    private static func link(_ d: DocumentSnapshot) -> BuddyLink {
        // The other side writes these docs, so every field is read defensively.
        BuddyLink(linkId: d.documentID,
                  a: d.get("a") as? String ?? "",
                  b: d.get("b") as? String ?? "",
                  state: BuddyLinkState.parse(d.get("state") as? String) ?? .pending,
                  fromName: d.get("fromName") as? String ?? "",
                  shareA: (d.get("shareA", serverTimestampBehavior: .estimate) as? Timestamp)?.dateValue(),
                  shareB: (d.get("shareB", serverTimestampBehavior: .estimate) as? Timestamp)?.dateValue(),
                  reqCount: (d.get("reqCount") as? NSNumber)?.intValue ?? 1,
                  createdAt: (d.get("createdAt") as? Timestamp)?.dateValue())
    }

    private func isDenied(_ error: Error) -> Bool {
        let e = error as NSError
        return e.domain == FirestoreErrorDomain && e.code == FirestoreErrorCode.permissionDenied.rawValue
    }

    private func map(_ error: Error) -> BuddyFailure {
        let e = error as NSError
        guard e.domain == FirestoreErrorDomain else { return .unknown }
        switch e.code {
        case FirestoreErrorCode.permissionDenied.rawValue: return .permission
        case FirestoreErrorCode.unavailable.rawValue: return .unavailable
        case FirestoreErrorCode.notFound.rawValue: return .notFound
        default: return .unknown
        }
    }
}

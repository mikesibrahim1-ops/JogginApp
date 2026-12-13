import Combine
import CoreLocation
import FirebaseAuth
import FirebaseCore
import FirebaseFirestore
import Foundation

/// Buddy Link on the iPhone, talking to the same Firestore as the Android app
/// (FirebaseBuddyRepository.kt). Documents are keyed by our own App ID; the anonymous
/// Firebase sign-in is only the session, mapped to the App ID through authMap/{uid}.
///
/// Stage 1: identity + session, requests by code or invite link, accept/decline/remove,
/// the buddy list with the per-buddy share switch, and live position while sharing.
/// Not yet: cheers, walk together, blocking, usernames, push alerts, route trail.
@MainActor
final class BuddyService: ObservableObject {
    enum Status: Equatable { case off, connecting, on, failed(BuddyFailure) }

    @Published private(set) var status: Status = .off
    @Published private(set) var buddies: [BuddyView] = []
    @Published private(set) var incoming: [BuddyLink] = []
    @Published private(set) var outgoing: [BuddyLink] = []
    @Published var notice: String?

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
    private var sessionTask: Task<Bool, Never>?

    init() {
        available = Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil
        if available && FirebaseApp.app() == nil { FirebaseApp.configure() }
    }

    // MARK: Hooks into the rest of the app

    /// Follows the tracker so a fresh position goes to buddies while sharing.
    func attach(to tracker: RunTracker) {
        tracker.$authorization
            .sink { [weak self] a in self?.authorized = (a == .authorizedWhenInUse || a == .authorizedAlways) }
            .store(in: &bag)
        tracker.$lastLocation
            .compactMap { $0 }
            .sink { [weak self] loc in self?.maybeWrite(loc) }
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
            startListening()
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
    }

    func accept(_ link: BuddyLink) {
        guard let me = identity.appId, BuddyLinkDecisions.canAccept(me: me, state: link.state, b: link.b) else { return }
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

    /// The per-buddy switch: they see each other only when both sides are on.
    func setShare(_ view: BuddyView, on: Bool) {
        guard let me = identity.appId else { return }
        let field = view.link.a == me ? "shareA" : "shareB"
        Task {
            do {
                try await db.collection("links").document(view.link.linkId).updateData([
                    field: on ? FieldValue.serverTimestamp() : FieldValue.delete(),
                    "updatedAt": FieldValue.serverTimestamp()
                ])
                if on { gate.reset() }   // send a fresh position straight away
            } catch { notice = AppStrings.current.buddyFailure(map(error)) }
        }
    }

    // MARK: Live position

    private func maybeWrite(_ loc: CLLocation) {
        guard status == .on, authorized, let me = identity.appId,
              buddies.contains(where: { $0.iShare }),
              gate.shouldWrite(loc) else { return }
        let at = loc.timestamp
        let data: [String: Any] = [
            "lat": loc.coordinate.latitude, "lon": loc.coordinate.longitude,
            "at": Timestamp(date: at),
            "expireAt": Timestamp(date: at.addingTimeInterval(BuddyConstants.retentionSec))
        ]
        db.collection("locations").document(me).setData(data)
    }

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
                MainActor.assumeIsolated { self?.incoming = qs?.documents.map(Self.link) ?? [] }
            })
        listeners.append(linksRef.whereField("a", isEqualTo: me).whereField("state", isEqualTo: "pending")
            .addSnapshotListener { [weak self] qs, _ in
                MainActor.assumeIsolated { self?.outgoing = qs?.documents.map(Self.link) ?? [] }
            })
    }

    private func stopListening() {
        listeners.forEach { $0.remove() }; listeners = []
        userListeners.values.forEach { $0.remove() }; userListeners = [:]
        locListeners.values.forEach { $0.remove() }; locListeners = [:]
        links = [:]; users = [:]; locations = [:]; visible = []
        reportedA = false; reportedB = false
        buddies = []; incoming = []; outgoing = []
    }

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
    }

    private func watchUser(_ other: String) {
        guard userListeners[other] == nil, let me = identity.appId else { return }
        userListeners[other] = db.collection("users").document(other).addSnapshotListener { [weak self] s, _ in
            MainActor.assumeIsolated {
                guard let self, let s, s.exists else { return }
                let user = BuddyUser(appId: other,
                                     displayName: s.get("displayName") as? String ?? "",
                                     buddyEnabled: s.get("buddyEnabled") as? Bool ?? false,
                                     sharing: s.get("sharing") as? Bool ?? false)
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

    // MARK: Helpers

    private static func link(_ d: DocumentSnapshot) -> BuddyLink {
        // The other side writes these docs, so every field is read defensively.
        BuddyLink(linkId: d.documentID,
                  a: d.get("a") as? String ?? "",
                  b: d.get("b") as? String ?? "",
                  state: BuddyLinkState.parse(d.get("state") as? String) ?? .pending,
                  fromName: d.get("fromName") as? String ?? "",
                  shareA: (d.get("shareA", serverTimestampBehavior: .estimate) as? Timestamp)?.dateValue(),
                  shareB: (d.get("shareB", serverTimestampBehavior: .estimate) as? Timestamp)?.dateValue())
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

import CryptoKit
import Foundation
import Security

/// This phone's Buddy Link ID (App ID), made the first time Buddy Link is switched on.
/// Same rules as Android's BuddyIdentity.kt: a dash-free UUID, plus a random recovery key
/// whose SHA-256 goes to Firestore so a restored backup can prove it owns the ID.
struct BuddyIdentity {
    private let defaults: UserDefaults
    init(defaults: UserDefaults = .standard) { self.defaults = defaults }

    private enum Key {
        static let appId = "buddy_app_id"
        static let recovery = "buddy_recovery_key"
        static let recoveryPending = "buddy_recovery_key_pending"
        static let restorePending = "buddy_restore_pending"
    }

    var appId: String? { defaults.string(forKey: Key.appId) }

    func ensureId() -> String {
        if let id = appId { return id }
        let id = Self.generateId()
        defaults.set(id, forKey: Key.appId)
        return id
    }

    /// Restore: take the ID from a backup. Without a valid key the server will refuse it,
    /// and the next session falls back to a fresh ID.
    func adopt(appId: String, recoveryKey: String?) {
        let id = appId.trimmingCharacters(in: .whitespaces)
        guard !id.isEmpty else { return }
        defaults.set(id, forKey: Key.appId)
        defaults.removeObject(forKey: Key.recoveryPending)
        defaults.set(true, forKey: Key.restorePending)
        if Self.isValidKey(recoveryKey) { defaults.set(recoveryKey, forKey: Key.recovery) }
        else { defaults.removeObject(forKey: Key.recovery) }
    }

    func reset() {
        [Key.appId, Key.recovery, Key.recoveryPending, Key.restorePending].forEach(defaults.removeObject(forKey:))
    }

    var recoveryKey: String? { defaults.string(forKey: Key.recovery).flatMap { Self.isValidKey($0) ? $0 : nil } }
    var pendingRecoveryKey: String? {
        defaults.string(forKey: Key.recoveryPending).flatMap { Self.isValidKey($0) ? $0 : nil }
    }

    func ensureRecoveryKey() -> String {
        if let k = recoveryKey { return k }
        let k = Self.generateKey()
        defaults.set(k, forKey: Key.recovery)
        return k
    }

    func newPendingRecoveryKey() -> String {
        let k = Self.generateKey()
        defaults.set(k, forKey: Key.recoveryPending)
        return k
    }

    func promotePendingRecoveryKey() {
        guard let p = pendingRecoveryKey else { return }
        defaults.set(p, forKey: Key.recovery)
        defaults.removeObject(forKey: Key.recoveryPending)
    }

    var isRestorePending: Bool { defaults.bool(forKey: Key.restorePending) }
    func clearRestorePending() { defaults.removeObject(forKey: Key.restorePending) }

    /// The server refused this ID: start a fresh identity (buddies have to be re-added).
    @discardableResult
    func replaceRefusedId() -> String {
        let id = Self.generateId()
        defaults.set(id, forKey: Key.appId)
        [Key.recovery, Key.recoveryPending, Key.restorePending].forEach(defaults.removeObject(forKey:))
        return id
    }

    /// Lowercase hex SHA-256, as the rules compute it.
    static func sha256Hex(_ s: String) -> String {
        SHA256.hash(data: Data(s.utf8)).map { String(format: "%02x", $0) }.joined()
    }

    static func isValidKey(_ k: String?) -> Bool {
        guard let k, k.count == 64 else { return false }
        return k.allSatisfy { ("0"..."9").contains($0) || ("a"..."f").contains($0) }
    }

    static func generateId() -> String { UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased() }

    static func generateKey() -> String {
        var bytes = [UInt8](repeating: 0, count: 32)
        _ = SecRandomCopyBytes(kSecRandomDefault, bytes.count, &bytes)
        return bytes.map { String(format: "%02x", $0) }.joined()
    }
}

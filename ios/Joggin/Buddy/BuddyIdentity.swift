import CryptoKit
import Foundation
import Security

/// This phone's Buddy Link ID (App ID), made the first time Buddy Link is switched on.
/// Same rules as Android's BuddyIdentity.kt: a dash-free UUID, plus a random recovery key
/// whose SHA-256 goes to Firestore so a restored backup can prove it owns the ID.
struct BuddyIdentity {
    private let defaults: UserDefaults
    private let secrets: SecretStore
    /// SECURITY (2026-12-23): the recovery keys live in the Keychain, on this phone only, so
    /// they are not copied into iCloud or computer backups (Android keeps them out of backups
    /// too). Keys an older build left in UserDefaults are moved across on first use.
    init(defaults: UserDefaults = .standard, secrets: SecretStore = KeychainSecretStore()) {
        self.defaults = defaults
        self.secrets = secrets
        for key in [Key.recovery, Key.recoveryPending] {
            guard let old = defaults.string(forKey: key) else { continue }
            if secrets.get(key) == nil { secrets.set(old, for: key) }
            if secrets.get(key) == old { defaults.removeObject(forKey: key) }
        }
    }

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
        secrets.remove(Key.recoveryPending)
        defaults.set(true, forKey: Key.restorePending)
        if let recoveryKey, Self.isValidKey(recoveryKey) { secrets.set(recoveryKey, for: Key.recovery) }
        else { secrets.remove(Key.recovery) }
    }

    func reset() {
        [Key.appId, Key.restorePending].forEach(defaults.removeObject(forKey:))
        [Key.recovery, Key.recoveryPending].forEach(secrets.remove)
    }

    var recoveryKey: String? { secrets.get(Key.recovery).flatMap { Self.isValidKey($0) ? $0 : nil } }
    var pendingRecoveryKey: String? {
        secrets.get(Key.recoveryPending).flatMap { Self.isValidKey($0) ? $0 : nil }
    }

    func ensureRecoveryKey() -> String {
        if let k = recoveryKey { return k }
        let k = Self.generateKey()
        secrets.set(k, for: Key.recovery)
        return k
    }

    func newPendingRecoveryKey() -> String {
        let k = Self.generateKey()
        secrets.set(k, for: Key.recoveryPending)
        return k
    }

    func promotePendingRecoveryKey() {
        guard let p = pendingRecoveryKey else { return }
        secrets.set(p, for: Key.recovery)
        secrets.remove(Key.recoveryPending)
    }

    var isRestorePending: Bool { defaults.bool(forKey: Key.restorePending) }
    func clearRestorePending() { defaults.removeObject(forKey: Key.restorePending) }

    /// The server refused this ID: start a fresh identity (buddies have to be re-added).
    @discardableResult
    func replaceRefusedId() -> String {
        let id = Self.generateId()
        defaults.set(id, forKey: Key.appId)
        defaults.removeObject(forKey: Key.restorePending)
        [Key.recovery, Key.recoveryPending].forEach(secrets.remove)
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

/// Small string store for secrets, so tests can use memory instead of the Keychain.
protocol SecretStore {
    func get(_ key: String) -> String?
    func set(_ value: String, for key: String)
    func remove(_ key: String)
}

/// Generic-password Keychain items, readable after the first unlock, never leaving this phone.
struct KeychainSecretStore: SecretStore {
    var service = "uk.joggin.app.buddy"

    private func query(_ key: String) -> [String: Any] {
        [kSecClass as String: kSecClassGenericPassword,
         kSecAttrService as String: service,
         kSecAttrAccount as String: key]
    }

    func get(_ key: String) -> String? {
        var q = query(key)
        q[kSecReturnData as String] = true
        q[kSecMatchLimit as String] = kSecMatchLimitOne
        var out: AnyObject?
        guard SecItemCopyMatching(q as CFDictionary, &out) == errSecSuccess, let data = out as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    func set(_ value: String, for key: String) {
        let data = Data(value.utf8)
        let attrs: [String: Any] = [kSecValueData as String: data,
                                    kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly]
        if SecItemUpdate(query(key) as CFDictionary, attrs as CFDictionary) == errSecItemNotFound {
            var q = query(key)
            attrs.forEach { q[$0.key] = $0.value }
            SecItemAdd(q as CFDictionary, nil)
        }
    }

    func remove(_ key: String) { SecItemDelete(query(key) as CFDictionary) }
}

/// In-memory store for unit tests.
final class MemorySecretStore: SecretStore {
    private var values: [String: String] = [:]
    func get(_ key: String) -> String? { values[key] }
    func set(_ value: String, for key: String) { values[key] = value }
    func remove(_ key: String) { values[key] = nil }
}

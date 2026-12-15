import UIKit
import UserNotifications

/// Buddy alerts posted by the app itself (BuddyNotifier on Android). They reach the lock
/// screen while the app is in the background but still running, as it is while recording.
/// A killed app gets nothing until server push exists (needs an APNs key from a paid Apple
/// account, the Firebase Blaze plan and the Cloud Functions deployed).
@MainActor
enum LocalAlerts {
    /// One id per kind, so a newer alert replaces the older one (Android's NOTIF_ID_*).
    enum Kind: String {
        case request = "buddy.request", accepted = "buddy.accepted", cheer = "buddy.cheer"
        case runInvite = "buddy.run", runAccepted = "buddy.runAccepted", locationShared = "buddy.locationShared"
        case unlinked = "buddy.unlinked", online = "buddy.online"
    }

    private static let category = "buddy"

    /// Asks once (iOS shows its prompt only the first time) and sets the lock-screen wording.
    static func prepare() {
        let center = UNUserNotificationCenter.current()
        // Shown instead of the text when previews are hidden, like Android's private lock-screen version.
        center.setNotificationCategories([UNNotificationCategory(
            identifier: category, actions: [], intentIdentifiers: [],
            hiddenPreviewsBodyPlaceholder: AppStrings.current.buddyNotifLockScreen, options: [])])
        center.requestAuthorization(options: [.alert, .sound]) { _, _ in }
    }

    /// Posts only when the app isn't on screen: in the app the banner or alert already shows.
    static func post(_ kind: Kind, title: String, body: String, quiet: Bool = false, userInfo: [String: String] = [:]) {
        guard UIApplication.shared.applicationState != .active else { return }
        let c = UNMutableNotificationContent()
        c.title = title
        c.body = body
        c.categoryIdentifier = category
        c.threadIdentifier = "buddy"
        c.userInfo = userInfo
        if !quiet { c.sound = .default }
        // A location answer is low-key, like Android's low-importance channel.
        c.interruptionLevel = quiet ? .passive : .active
        UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: kind.rawValue, content: c, trigger: nil))
    }
}

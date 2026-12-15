import SwiftUI
import UserNotifications

/// Which medals were just earned (AchievementTransitions.kt on Android). Pure; tested in
/// MedalsTests. A nil `prev` is the first look after launch: medals already earned then
/// never alert.
enum MedalTransitions {
    static func newlyEarned(_ prev: Set<String>?, _ now: [MedalProgress]) -> [MedalProgress] {
        guard let prev else { return [] }
        return now.filter { $0.earned != nil && !prev.contains($0.id) }
    }

    static func earnedSnapshot(_ now: [MedalProgress]) -> Set<String> {
        Set(now.filter { $0.earned != nil }.map(\.id))
    }
}

/// "Achievement unlocked" notifications, as on Android: one per medal newly earned after
/// any change to the saved activities (a share earning Social Butterfly, a restore, …).
/// Medals the Finish sheet already showed are not announced again. Shown as a banner even
/// with the app open; tapping one opens the Medals tab on that medal. Also routes a
/// "buddy online" tap to the Track map, focused on that buddy.
@MainActor
final class MedalWatch: NSObject, ObservableObject, UNUserNotificationCenterDelegate {
    static let category = "medal"
    private static let medalKey = "medalId"

    /// The tab to show; tags match JogginApp's TabView.
    @Published var tab = 0
    /// A medal to open on the Medals tab (from a notification tap).
    @Published var openMedalId: String?
    /// A buddy to show on the Track map ("buddy online" tap or "Show on map"); the nonce
    /// changes on every request so asking again re-centres (Android BuddyFocusBus).
    private(set) var focusBuddyId: String?
    @Published private(set) var focusNonce = 0
    static let buddyKey = "buddyId"

    func focusBuddy(_ id: String) {
        focusBuddyId = id
        tab = 0
        focusNonce += 1
    }

    private var prevEarned: Set<String>?
    /// Already shown on screen (the Finish sheet), so not announced again.
    private var shownInApp: Set<String> = []

    override init() {
        super.init()
        UNUserNotificationCenter.current().delegate = self
    }

    /// The Finish sheet is about to show these.
    func shownOnScreen(_ ids: [String]) { shownInApp.formUnion(ids) }

    /// Call at launch and after every change to the saved activities.
    func check(_ routes: [SavedRoute], language: AppLanguage) {
        let progress = Medals.evaluate(routes)
        let s = AppStrings(lang: language)
        let fresh = MedalTransitions.newlyEarned(prevEarned, progress).filter { !shownInApp.contains($0.id) }
        prevEarned = MedalTransitions.earnedSnapshot(progress)
        shownInApp = []
        guard !fresh.isEmpty else { return }
        let center = UNUserNotificationCenter.current()
        // Asked the first time there is a medal to announce (no prompt once answered).
        center.requestAuthorization(options: [.alert, .sound]) { _, _ in }
        for p in fresh {
            let c = UNMutableNotificationContent()
            c.title = s.achievementNotifTitle
            c.body = s.achievementNotifBody(p.medal.title(language))
            c.sound = .default
            c.categoryIdentifier = Self.category
            c.userInfo = [Self.medalKey: p.id]
            // One per medal, so several earned at once don't replace each other.
            center.add(UNNotificationRequest(identifier: "medal.\(p.id)", content: c, trigger: nil))
        }
    }

    // MARK: UNUserNotificationCenterDelegate

    /// With the app open, medal alerts still show as a banner (Android shows them heads-up).
    /// Buddy alerts are only ever posted with the app in the background.
    nonisolated func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification,
                                            withCompletionHandler done: @escaping (UNNotificationPresentationOptions) -> Void) {
        done(notification.request.content.categoryIdentifier == Self.category ? [.banner, .sound, .list] : [])
    }

    /// A medal alert opens that medal; any other alert just opens the app.
    nonisolated func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse,
                                            withCompletionHandler done: @escaping () -> Void) {
        let info = response.notification.request.content.userInfo
        let medal = info[Self.medalKey] as? String
        let buddy = info[Self.buddyKey] as? String
        Task { @MainActor in
            if let medal {
                self.tab = MedalWatch.medalsTab
                self.openMedalId = medal
            } else if let buddy {
                self.focusBuddy(buddy)
            }
            done()
        }
    }

    static let medalsTab = 3
}

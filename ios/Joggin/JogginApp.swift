import SwiftUI

@main
struct JogginApp: App {
    @StateObject private var store = RouteStore()
    @StateObject private var tracker = RunTracker()
    @StateObject private var targets = TargetStore()
    @StateObject private var buddy: BuddyService
    @StateObject private var walk: WalkTogether
    @StateObject private var medalWatch = MedalWatch()
    @AppStorage("language") private var language = AppLanguage.english.rawValue
    @AppStorage("appearance") private var appearance = 0   // 0 system, 1 light, 2 dark
    @AppStorage("buddyName") private var buddyName = ""
    @AppStorage(AppTheme.storageKey) private var theme = AppTheme.forest.rawValue
    /// The name was just typed in this session, so no "welcome back" pill.
    @State private var welcomed = false

    init() {
        let b = BuddyService()
        _buddy = StateObject(wrappedValue: b)
        _walk = StateObject(wrappedValue: WalkTogether(buddy: b))
    }

    var body: some Scene {
        WindowGroup {
            let s = AppStrings(lang: AppLanguage(rawValue: language) ?? .english)
            TabView(selection: $medalWatch.tab) {
                TrackView(s: s).tabItem { Label(s.tabTrack, systemImage: "figure.run") }.tag(0)
                HistoryView(s: s).tabItem { Label(s.tabHistory, systemImage: "clock.arrow.circlepath") }.tag(1)
                BuddiesView(s: s).tabItem { Label(s.tabBuddies, systemImage: "person.2") }.tag(2)
                MedalsView(s: s).tabItem { Label(s.tabMedals, systemImage: "medal") }.tag(MedalWatch.medalsTab)
                OptionsView(s: s).tabItem { Label(s.tabOptions, systemImage: "gearshape") }.tag(4)
            }
            .environmentObject(store)
            .environmentObject(tracker)
            .environmentObject(targets)
            .environmentObject(buddy)
            .environmentObject(walk)
            .environmentObject(medalWatch)
            // Medals earned by any change to the saved activities (Android: achievement alerts).
            .onChange(of: store.routes, initial: true) { _, routes in
                medalWatch.check(routes, language: AppLanguage(rawValue: language) ?? .english)
            }
            .preferredColorScheme(appearance == 1 ? .light : appearance == 2 ? .dark : nil)
            .tint(AppTheme.load(theme).primary)
            .onAppear {
                buddy.attach(to: tracker)
                walk.attach(to: tracker)
                let routes = store   // lives as long as the app
                tracker.history = { routes.routes }
                buddy.resume(name: buddyName)
            }
            // Buddy invite links: joggin://buddy/v1/<id>?exp=…, and as universal links
            // https://joggin-a69a7.web.app/buddy?id=…&exp=… (Joggin.entitlements).
            .onOpenURL { url in Task { await buddy.openInvite(url.absoluteString, name: buddyName) } }
            // First launch: ask for a name. Later launches: a short welcome.
            .overlay {
                if buddyName.trimmingCharacters(in: .whitespaces).isEmpty {
                    WelcomeNameCard(s: s) { name in
                        buddyName = name
                        welcomed = true
                        if buddy.isEnabled { buddy.updateName(name) }
                    }
                }
            }
            .overlay(alignment: .top) {
                if !welcomed && !buddyName.isEmpty { WelcomePill(text: s.welcomeUser(buddyName)) }
            }
            // A cheer from a buddy: a banner at the top for a few seconds.
            .overlay(alignment: .top) {
                if let cheer = buddy.cheerBanner {
                    Text(cheer)
                        .font(.headline)
                        .padding(.horizontal, 18).padding(.vertical, 12)
                        .background(.green, in: Capsule())
                        .foregroundStyle(.white)
                        .padding(.top, 8)
                        .transition(.move(edge: .top).combined(with: .opacity))
                        .task(id: cheer) {
                            try? await Task.sleep(for: .seconds(4))
                            withAnimation { buddy.cheerBanner = nil }
                        }
                }
            }
            .animation(.spring, value: buddy.cheerBanner)
            // An opened Buddy invite link: nothing happens until the user accepts (as Android).
            .alert(s.buddyInviteDialogTitle,
                   isPresented: Binding(get: { buddy.inviteToConfirm != nil },
                                        set: { if !$0 { buddy.inviteToConfirm = nil } })) {
                Button(s.buddyInviteAccept) {
                    if let from = buddy.inviteToConfirm {
                        Task { await buddy.acceptInvite(from: from, name: buddyName) }
                    }
                }
                Button(s.buddyInviteIgnore, role: .cancel) { buddy.inviteToConfirm = nil }
            } message: {
                if let from = buddy.inviteToConfirm {
                    Text(s.buddyInviteDialogBody(BuddyTransitions.shortAppId(from)))
                }
            }
            // A buddy's walk-together invite.
            .alert(walk.incoming.map { s.runInviteTitle($0.activityType, $0.fromName) } ?? "",
                   isPresented: Binding(get: { walk.incoming != nil }, set: { _ in })) {
                Button(s.runAccept) { if let i = walk.incoming { walk.accept(i.inviteId) } }
                Button(s.runNotNow, role: .cancel) { walk.decline() }
            } message: {
                if let i = walk.incoming {
                    let g = walk.groupInfo(i)
                    Text(s.runInviteBody(i.fromName) + (i.group.isEmpty ? "" : "\n\n" + s.runAlsoInvited(g.names, g.others)))
                }
            }
            .alert(buddy.notice ?? "", isPresented: Binding(
                get: { buddy.notice != nil }, set: { if !$0 { buddy.notice = nil } })) {
                Button("OK", role: .cancel) {}
            }
        }
    }
}

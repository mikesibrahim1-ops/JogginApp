import SwiftUI

@main
struct JogginApp: App {
    @StateObject private var store = RouteStore()
    @StateObject private var tracker = RunTracker()
    @StateObject private var targets = TargetStore()
    @AppStorage("language") private var language = AppLanguage.english.rawValue
    @AppStorage("appearance") private var appearance = 0   // 0 system, 1 light, 2 dark

    var body: some Scene {
        WindowGroup {
            let s = AppStrings(lang: AppLanguage(rawValue: language) ?? .english)
            TabView {
                TrackView(s: s).tabItem { Label(s.tabTrack, systemImage: "figure.run") }
                HistoryView(s: s).tabItem { Label(s.tabHistory, systemImage: "clock.arrow.circlepath") }
                MedalsView(s: s).tabItem { Label(s.tabMedals, systemImage: "medal") }
                OptionsView(s: s).tabItem { Label(s.tabOptions, systemImage: "gearshape") }
            }
            .environmentObject(store)
            .environmentObject(tracker)
            .environmentObject(targets)
            .preferredColorScheme(appearance == 1 ? .light : appearance == 2 ? .dark : nil)
            .tint(.green)
        }
    }
}

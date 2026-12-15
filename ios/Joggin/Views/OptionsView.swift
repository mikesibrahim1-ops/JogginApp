import SwiftUI
import UniformTypeIdentifiers

struct OptionsView: View {
    let s: AppStrings
    @AppStorage("voiceCoach") private var voiceOn = false
    @AppStorage("language") private var language = AppLanguage.english.rawValue
    @AppStorage("appearance") private var appearance = 0
    @AppStorage(AppTheme.storageKey) private var theme = AppTheme.forest.rawValue
    @AppStorage(RouteColours.storageKey) private var routeColour = 0
    @AppStorage("share_with_map") private var shareWithMap = true
    @AppStorage(TargetRingsView.storageKey) private var ringsShown = true
    @EnvironmentObject private var store: RouteStore
    @EnvironmentObject private var targets: TargetStore
    @EnvironmentObject private var buddy: BuddyService
    @AppStorage("buddyName") private var buddyName = ""
    /// A Buddy Link identity found in a restored backup, waiting for the user's yes.
    @State private var offeredBuddy: (appId: String, key: String?)?
    @State private var exporting = false
    @State private var importing = false
    @State private var exportDoc: BackupDocument?
    @State private var restoreMessage: String?

    private var version: String {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "?"
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("👤 \(s.myProfile)") {
                    TextField(s.enterYourName, text: $buddyName)
                        .textContentType(.givenName)
                        .onSubmit {
                            buddyName = buddyName.trimmingCharacters(in: .whitespacesAndNewlines)
                            if buddy.isEnabled && !buddyName.isEmpty { buddy.updateName(buddyName) }
                        }
                }

                Section {
                    Toggle("🔊 \(s.voiceCoach)", isOn: $voiceOn)
                } footer: { Text(s.voiceCoachExplain) }

                Section {
                    Toggle("🗺 \(s.includeMapWhenSharing)", isOn: $shareWithMap)
                } footer: { Text(s.mapShareExplain) }

                Section {
                    NavigationLink {
                        TargetsView(s: s)
                    } label: {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("🎯 \(s.exerciseTargets)")
                            Text(s.exerciseTargetsSubtitle).font(.caption).foregroundStyle(.secondary)
                        }
                    }
                    Toggle("⭕ \(s.targetRingsHomeTitle)", isOn: $ringsShown)
                } footer: { Text(s.targetRingsHomeExplain) }

                Section("🎨 \(s.appTheme)") {
                    ForEach(AppTheme.allCases) { t in
                        Button { theme = t.rawValue } label: {
                            HStack(spacing: 10) {
                                Circle().fill(t.primary).frame(width: 16, height: 16)
                                Circle().fill(t.accent).frame(width: 16, height: 16)
                                Text("\(t.emoji) \(t.displayName)").foregroundStyle(.primary)
                                    .fontWeight(theme == t.rawValue ? .bold : .regular)
                                Spacer()
                                if theme == t.rawValue { Image(systemName: "checkmark").foregroundStyle(t.primary) }
                            }
                        }
                    }
                    Picker("🖌️ \(s.routeColour)", selection: $routeColour) {
                        ForEach(Array(RouteColours.names(s).enumerated()), id: \.offset) { i, name in
                            Label {
                                Text(name)
                            } icon: {
                                Image(systemName: "circle.fill").foregroundStyle(RouteColours.colour(i))
                            }
                            .tag(i)
                        }
                    }
                    Picker(s.appearance, selection: $appearance) {
                        Text(s.system).tag(0); Text(s.light).tag(1); Text(s.dark).tag(2)
                    }
                }

                Section {
                    Button("💾 \(s.backupRuns)") {
                        if let data = try? Backup.export(routes: store.routes, targets: targets.targets,
                                                         repLog: targets.repLog, completed: targets.completed,
                                                         buddyAppId: buddy.myId, buddyRecoveryKey: buddy.recoveryKeyForBackup) {
                            exportDoc = BackupDocument(data: data)
                            exporting = true
                        }
                    }
                    .disabled(store.routes.isEmpty && targets.targets.isEmpty)
                    Button("📂 \(s.restoreRuns)") { importing = true }
                    if let restoreMessage { Text(restoreMessage).font(.footnote).foregroundStyle(.secondary) }
                } header: { Text(s.backup) } footer: { Text(s.backupExplain) }

                Section("🔒 \(s.privacyTitle)") {
                    Text(s.privacyLead).bold()
                    Text(s.privacyIntro)
                    ForEach(s.privacyPoints, id: \.label) { p in
                        Text("• ") + Text(p.label).bold() + Text(" \(p.rest)")
                    }
                    Text(s.privacyNoTracking).bold()
                    Text(s.privacyWhy).foregroundStyle(.secondary)
                    Text(s.privacyDelete).foregroundStyle(.secondary)
                }
                Section("👋 \(s.aboutMeTitle)") {
                    Text(s.aboutMeBody).font(.callout)
                }
            }
            .navigationTitle(s.tabOptions)
            .fileExporter(isPresented: $exporting, document: exportDoc, contentType: .json,
                          defaultFilename: "joggin-backup-\(Date().formatted(.iso8601.year().month().day()))") { _ in }
            .fileImporter(isPresented: $importing, allowedContentTypes: [.json, .data]) { result in
                guard case let .success(url) = result else { return }
                let access = url.startAccessingSecurityScopedResource()
                defer { if access { url.stopAccessingSecurityScopedResource() } }
                if let data = try? Data(contentsOf: url), let b = Backup.parse(data) {
                    let runs = store.importRoutes(b.routes ?? [])
                    let ex = targets.importData(targets: b.exerciseTargets ?? [], repLog: b.repLog ?? [],
                                                completed: b.completedTargets ?? [])
                    restoreMessage = ex > 0 ? s.restoredWithExercise(runs, ex) : s.restored(runs)
                    // As on Android: only offered when this phone has no Buddy Link identity yet.
                    if let id = b.buddyAppId, !id.isEmpty, !buddy.hasIdentity { offeredBuddy = (id, b.buddyRecoveryKey) }
                } else {
                    restoreMessage = s.restoreFailed
                }
            }
            .alert(s.restoreBuddyTitle, isPresented: Binding(
                get: { offeredBuddy != nil }, set: { if !$0 { offeredBuddy = nil } })) {
                Button(s.restoreBuddyAdopt) {
                    if let o = offeredBuddy { buddy.adoptFromBackup(appId: o.appId, recoveryKey: o.key, name: buddyName) }
                }
                Button(s.restoreBuddySkip, role: .cancel) {}
            } message: {
                Text(s.restoreBuddyBody(BuddyCode.format(String((offeredBuddy?.appId ?? "").prefix(8)))))
            }
            // Version and language stay pinned at the bottom, as on Android.
            .safeAreaInset(edge: .bottom) {
                HStack {
                    Text("\(s.version) \(version)").font(.footnote).foregroundStyle(.secondary)
                    Spacer()
                    Picker("🌐", selection: $language) {
                        Text("English").tag(AppLanguage.english.rawValue)
                        Text("Ελληνικά").tag(AppLanguage.greek.rawValue)
                    }
                }
                .padding(.horizontal, 24)
                .padding(.vertical, 8)
                .background(.bar)
            }
        }
    }
}

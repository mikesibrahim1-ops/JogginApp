import SwiftUI
import UniformTypeIdentifiers

struct OptionsView: View {
    let s: AppStrings
    @AppStorage("voiceCoach") private var voiceOn = false
    @AppStorage("language") private var language = AppLanguage.english.rawValue
    @AppStorage("appearance") private var appearance = 0
    @EnvironmentObject private var store: RouteStore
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
                Section {
                    Toggle("🔊 \(s.voiceCoach)", isOn: $voiceOn)
                } footer: { Text(s.voiceCoachExplain) }

                Section {
                    Picker(s.appearance, selection: $appearance) {
                        Text(s.system).tag(0); Text(s.light).tag(1); Text(s.dark).tag(2)
                    }
                }

                Section {
                    Button("💾 \(s.backupRuns)") {
                        if let data = try? Backup.export(store.routes) {
                            exportDoc = BackupDocument(data: data)
                            exporting = true
                        }
                    }
                    .disabled(store.routes.isEmpty)
                    Button("📂 \(s.restoreRuns)") { importing = true }
                    if let restoreMessage { Text(restoreMessage).font(.footnote).foregroundStyle(.secondary) }
                } header: { Text(s.backup) } footer: { Text(s.backupExplain) }

                Section("🔒 \(s.privacyTitle)") {
                    Text(s.privacyLead).bold()
                    Text(s.privacyIntro)
                    Text("• \(s.privacyLocation)")
                    Text(s.privacyNoTracking).bold()
                    Text(s.privacyWhy).foregroundStyle(.secondary)
                }
            }
            .navigationTitle(s.tabOptions)
            .fileExporter(isPresented: $exporting, document: exportDoc, contentType: .json,
                          defaultFilename: "joggin-backup-\(Date().formatted(.iso8601.year().month().day()))") { _ in }
            .fileImporter(isPresented: $importing, allowedContentTypes: [.json, .data]) { result in
                guard case let .success(url) = result else { return }
                let access = url.startAccessingSecurityScopedResource()
                defer { if access { url.stopAccessingSecurityScopedResource() } }
                if let data = try? Data(contentsOf: url), let routes = Backup.parse(data) {
                    restoreMessage = s.restored(store.importRoutes(routes))
                } else {
                    restoreMessage = s.restoreFailed
                }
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

import SwiftUI
import UniformTypeIdentifiers

/// Backup files in the Android app's v3 format (BackupData in RouteStorage.kt), so runs and
/// exercise targets can move between an Android phone and an iPhone. The Buddy Link identity
/// (App ID + recovery key) travels too, and is only taken on after the user agrees.
enum Backup {
    struct Contents: Codable, Equatable {
        var version: Int = 3
        var routes: [SavedRoute]? = []
        var exerciseTargets: [ExerciseTarget]? = []
        var repLog: [RepLogEntry]? = []
        var completedTargets: [CompletedTarget]? = []
        var buddyAppId: String? = nil
        var buddyRecoveryKey: String? = nil
    }

    static func export(routes: [SavedRoute], targets: [ExerciseTarget], repLog: [RepLogEntry],
                       completed: [CompletedTarget], buddyAppId: String? = nil, buddyRecoveryKey: String? = nil) throws -> Data {
        try JSONEncoder().encode(Contents(routes: routes, exerciseTargets: targets, repLog: repLog, completedTargets: completed,
                                          buddyAppId: buddyAppId, buddyRecoveryKey: buddyRecoveryKey))
    }

    /// Accepts the v2/v3 envelope or a v1 bare array of routes. Nil when the file is neither.
    static func parse(_ data: Data) -> Contents? {
        let d = JSONDecoder()
        if let routes = try? d.decode([SavedRoute].self, from: data) { return Contents(version: 1, routes: routes) }
        return try? d.decode(Contents.self, from: data)
    }
}

struct BackupDocument: FileDocument {
    static var readableContentTypes: [UTType] { [.json] }
    var data: Data
    init(data: Data) { self.data = data }
    init(configuration: ReadConfiguration) throws { data = configuration.file.regularFileContents ?? Data() }
    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper { FileWrapper(regularFileWithContents: data) }
}

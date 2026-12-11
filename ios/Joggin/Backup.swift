import SwiftUI
import UniformTypeIdentifiers

/// Backup files in the Android app's v3 format (BackupData in RouteStorage.kt), so runs and
/// exercise targets can move between an Android phone and an iPhone. A Buddy Link identity
/// in an Android backup is ignored.
enum Backup {
    struct Contents: Codable, Equatable {
        var version: Int = 3
        var routes: [SavedRoute]? = []
        var exerciseTargets: [ExerciseTarget]? = []
        var repLog: [RepLogEntry]? = []
        var completedTargets: [CompletedTarget]? = []
    }

    static func export(routes: [SavedRoute], targets: [ExerciseTarget], repLog: [RepLogEntry],
                       completed: [CompletedTarget]) throws -> Data {
        try JSONEncoder().encode(Contents(routes: routes, exerciseTargets: targets, repLog: repLog, completedTargets: completed))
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

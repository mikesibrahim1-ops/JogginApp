import SwiftUI
import UniformTypeIdentifiers

/// Backup files in the Android app's format (BackupData in RouteStorage.kt), so runs can move
/// between an Android phone and an iPhone. Only routes are read and written here; a Buddy Link
/// identity in an Android backup is ignored.
enum Backup {
    private struct Envelope: Codable {
        var version: Int
        var routes: [SavedRoute]?
    }

    static func export(_ routes: [SavedRoute]) throws -> Data {
        try JSONEncoder().encode(Envelope(version: 3, routes: routes))
    }

    /// Accepts the v2/v3 envelope or a v1 bare array. Nil when the file is neither.
    static func parse(_ data: Data) -> [SavedRoute]? {
        let d = JSONDecoder()
        if let routes = try? d.decode([SavedRoute].self, from: data) { return routes }
        if let env = try? d.decode(Envelope.self, from: data) { return env.routes ?? [] }
        return nil
    }
}

struct BackupDocument: FileDocument {
    static var readableContentTypes: [UTType] { [.json] }
    var data: Data
    init(data: Data) { self.data = data }
    init(configuration: ReadConfiguration) throws { data = configuration.file.regularFileContents ?? Data() }
    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper { FileWrapper(regularFileWithContents: data) }
}

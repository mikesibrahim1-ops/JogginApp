import Foundation

/// Saved activities, kept as one JSON file in the app's Documents folder (on this phone only).
@MainActor
final class RouteStore: ObservableObject {
    @Published private(set) var routes: [SavedRoute] = []
    private let url: URL

    init(fileName: String = "routes.json") {
        url = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent(fileName)
        if let data = try? Data(contentsOf: url),
           let saved = try? JSONDecoder().decode([SavedRoute].self, from: data) {
            routes = saved.sorted { $0.timestamp > $1.timestamp }
        }
    }

    func add(_ route: SavedRoute) {
        routes.insert(route, at: 0)
        save()
    }

    func delete(_ route: SavedRoute) {
        routes.removeAll { $0.id == route.id }
        save()
    }

    private func save() {
        guard let data = try? JSONEncoder().encode(routes) else { return }
        try? data.write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    }
}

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

    /// Saves a hand-drawn route, replacing the one it was edited from. Its date can be in the
    /// past, so the list is put back in date order.
    func saveManual(_ route: SavedRoute, replacing oldId: String?) {
        if let oldId { routes.removeAll { $0.id == oldId } }
        routes.append(route)
        routes.sort { $0.timestamp > $1.timestamp }
        save()
    }

    /// Every saved activity (Android "Clear all runs"; the screen asks first).
    func deleteAll() {
        routes = []
        save()
    }

    func delete(_ route: SavedRoute) {
        routes.removeAll { $0.id == route.id }
        save()
    }

    func rename(_ route: SavedRoute, to title: String) {
        guard let i = routes.firstIndex(where: { $0.id == route.id }) else { return }
        let t = title.trimmingCharacters(in: .whitespacesAndNewlines)
        routes[i].title = t.isEmpty ? nil : String(t.prefix(60))
        save()
    }

    func markShared(_ route: SavedRoute) {
        guard let i = routes.firstIndex(where: { $0.id == route.id }), routes[i].sharedAt == nil else { return }
        routes[i].sharedAt = Int64(Date().timeIntervalSince1970 * 1000)
        save()
    }

    /// Adds the routes not already here (matched by id). Returns how many were added.
    func importRoutes(_ incoming: [SavedRoute]) -> Int {
        let have = Set(routes.map(\.id))
        let new = incoming.filter { !have.contains($0.id) && $0.points.count >= 2 }
        routes = (routes + new).sorted { $0.timestamp > $1.timestamp }
        save()
        return new.count
    }

    private func save() {
        guard let data = try? JSONEncoder().encode(routes) else { return }
        try? data.write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    }
}

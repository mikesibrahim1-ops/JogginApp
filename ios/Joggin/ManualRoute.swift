import CoreGraphics
import Foundation

/// Routes drawn by hand on the map, for an activity done without the phone. Ported from
/// Android ManualRoute.kt. They are saved with `manual = true` and never count towards
/// medals, targets, records, trends, route medals or the stats badge. Pure; tested in ManualRouteTests.

/// A route being drawn. A closed loop keeps its start only once; `line` repeats it at the end.
struct RouteDraft: Equatable {
    var points: [Point] = []
    var closed = false
    var finished = false

    var line: [Point] { closed && !points.isEmpty ? points + [points[0]] : points }

    private static func pt(_ lat: Double, _ lon: Double) -> Point { Point(lat: lat, lon: lon, timeMs: 0, speed: 0) }

    func add(_ lat: Double, _ lon: Double) -> RouteDraft { var d = self; d.points.append(Self.pt(lat, lon)); return d }

    func move(_ index: Int, _ lat: Double, _ lon: Double) -> RouteDraft {
        guard points.indices.contains(index) else { return self }
        var d = self; d.points[index] = Self.pt(lat, lon); return d
    }

    /// `index` is the position the new point takes; points.count is on a loop's closing line.
    func insert(_ index: Int, _ lat: Double, _ lon: Double) -> RouteDraft {
        var d = self; d.points.insert(Self.pt(lat, lon), at: min(max(index, 0), points.count)); return d
    }

    func delete(_ index: Int) -> RouteDraft {
        var left = points
        if left.indices.contains(index) { left.remove(at: index) }
        return RouteDraft(points: left, closed: closed && left.count >= 3, finished: finished && left.count >= 2)
    }

    /// Joins the end back to the start, which also ends the drawing.
    func close() -> RouteDraft { points.count >= 3 ? RouteDraft(points: points, closed: true, finished: true) : self }

    func finish() -> RouteDraft { points.count >= 2 ? RouteDraft(points: points, closed: closed, finished: true) : self }

    /// Back to adding points; a loop opens again so new points go on the end.
    func resume() -> RouteDraft { RouteDraft(points: points, closed: false, finished: false) }

    /// The draft behind a saved manual route, for editing it again.
    init(of route: SavedRoute) {
        let p = route.points
        let closed = p.count >= 4 && p[0].lat == p.last!.lat && p[0].lon == p.last!.lon
        self.init(points: (closed ? Array(p.dropLast()) : p).map { Self.pt($0.lat, $0.lon) }, closed: closed, finished: true)
    }

    init(points: [Point] = [], closed: Bool = false, finished: Bool = false) {
        self.points = points; self.closed = closed; self.finished = finished
    }
}

enum ManualRoute {
    static let maxMinutes = 24 * 60

    /// The saved form of a finished draft. `durationMin` is the user's rough time, spread along
    /// the line by distance so the usual duration code reads it. No speed, calories or climb.
    static func build(id: String, draft: RouteDraft, activityType: Int, startMs: Int64,
                      durationMin: Int, title: String? = nil) -> SavedRoute? {
        let line = draft.line
        guard line.count >= 2, durationMin > 0 else { return nil }
        var along = [0.0]
        for i in 1..<line.count { along.append(along[i - 1] + RunMath.haversineKm(line[i - 1], line[i])) }
        let total = along.last!
        let points = line.enumerated().map { i, p -> Point in
            let share = total > 0 ? along[i] / total : Double(i) / Double(line.count - 1)
            return Point(lat: p.lat, lon: p.lon, timeMs: startMs + Int64(Double(durationMin) * 60_000 * share), speed: 0)
        }
        return SavedRoute(id: id, points: points, avgSpeed: 0, minSpeed: 0, maxSpeed: 0, calories: 0,
                          timestamp: startMs, activityType: activityType, title: title, manual: true,
                          activityTypes: [activityType])
    }

    /// What a finger at a screen position is on.
    enum Hit: Equatable {
        case point(Int)
        /// On the line: a new point goes in at this index.
        case line(insertAt: Int)
        case nothing
    }

    /// `screen` holds each draft point's screen position. Points win over the line.
    static func hitTest(_ screen: [CGPoint], closed: Bool, at p: CGPoint, radius: CGFloat) -> Hit {
        // Newest first, so a point stacked on an older one can still be picked up.
        var best = -1
        var bestD = radius
        for i in screen.indices.reversed() {
            let d = hypot(screen[i].x - p.x, screen[i].y - p.y)
            if d < bestD { best = i; bestD = d }
        }
        if best >= 0 { return .point(best) }

        var at = -1
        bestD = radius
        let segments = closed ? screen.count : screen.count - 1
        if segments > 0 {
            for i in 0..<segments {
                let a = screen[i], b = screen[(i + 1) % screen.count]
                let dx = b.x - a.x, dy = b.y - a.y
                let len2 = dx * dx + dy * dy
                let t = len2 > 0 ? min(max(((p.x - a.x) * dx + (p.y - a.y) * dy) / len2, 0), 1) : 0
                let d = hypot(a.x + t * dx - p.x, a.y + t * dy - p.y)
                if d < bestD { at = i + 1; bestD = d }
            }
        }
        return at >= 0 ? .line(insertAt: at) : .nothing
    }
}

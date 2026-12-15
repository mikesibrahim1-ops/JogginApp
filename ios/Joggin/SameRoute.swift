import Foundation

/// Recognising a repeat of an earlier route and how its time compares. A straight port of
/// Android SameRoute.kt, so both apps pick the same "best" and the same medals. Pure; tested
/// in SameRouteTests. "Same" means: same activity type, starting and ending in about the
/// same places, about the same length, and following the same path in the same direction.
struct RouteResult {
    /// 1 = fastest so far on this route, 2 = second fastest, and so on.
    let rank: Int
    /// This time minus the best earlier time; negative is faster.
    let deltaSec: Int64
    /// The earlier activity that deltaSec compares with: the fastest one on this route.
    let best: SavedRoute
}

enum SameRoute {
    private static let endRadiusKm = 0.15
    private static let nearKm = 0.05
    private static let minMatched = 0.85
    private static let minLengthRatio = 0.93
    private static let minRouteKm = 0.3
    private static let lookaheadKm = 0.3
    private static let backtrackKm = 0.05
    private static let sampleKm = 0.02

    /// Every type a route counts as (routeTypes on Android): a fast plain walk counts as a run.
    static func types(_ r: SavedRoute) -> Set<Int> {
        let t = Set(r.activityTypes ?? [r.activityType])
        return t == [0] && r.avgSpeed * 3.6 > RunMath.walkRunThresholdKmh ? [1] : t
    }

    private struct Sample { let at: Point; let km: Double; let ms: Int64 }

    /// A saved route prepared for matching.
    private final class Track {
        let route: SavedRoute
        let points: [Point]
        let types: Set<Int>
        let km: Double
        let sec: Int64
        let usable: Bool

        init(_ r: SavedRoute) {
            route = r
            points = r.points.filter { !$0.lat.isNaN }
            types = SameRoute.types(r)
            km = RunMath.distanceKm(r.points)
            sec = RunMath.movingDurationSec(r.points)
            usable = r.manual != true && points.count >= 2 && !(points[0].lat == 0 && points[0].lon == 0)
                && km >= SameRoute.minRouteKm && sec > 0
        }

        /// The path every ~20 m, with distance and active time from the start.
        lazy var samples: [Sample] = {
            var out: [Sample] = []
            var dist = 0.0
            var ms: Int64 = 0
            var prev: Point?
            for p in points {
                if let a = prev, p.afterPause != true {
                    let d = RunMath.haversineKm(a, p)
                    let n = max(1, Int((d / SameRoute.sampleKm).rounded(.up)))
                    for i in 1...n {
                        let f = Double(i) / Double(n)
                        let at = Point(lat: a.lat + (p.lat - a.lat) * f, lon: a.lon + (p.lon - a.lon) * f, timeMs: 0, speed: 0)
                        out.append(Sample(at: at, km: dist + d * f, ms: ms + Int64(Double(p.timeMs - a.timeMs) * f)))
                    }
                    dist += d
                    ms += p.timeMs - a.timeMs
                } else {
                    out.append(Sample(at: p, km: dist, ms: ms))
                }
                prev = p
            }
            return out
        }()
    }

    /// How far `points` got along a reference track.
    private struct Follow { let matched: Double; let first: Sample?; let last: Sample?; let firstIndex: Int; let lastOnRoute: Bool }

    private static func follow(_ ref: Track, _ points: [Point]) -> Follow {
        var hits = 0
        var first: Sample?
        var firstIndex = 0
        var last: Sample?
        var onRoute = false
        var sinceHit = 0.0
        var prev: Point?
        let samples = ref.samples
        for (i, p) in points.enumerated() {
            if let a = prev, p.afterPause != true { sinceHit += RunMath.haversineKm(a, p) }
            prev = p
            let at = last?.km ?? 0
            let expected = at + sinceHit
            // Of the nearby samples within reach, take the one closest to the expected
            // progress, so loops and out-and-back routes aren't matched to the wrong leg.
            var best: Sample?
            for s in samples {
                if s.km < at - backtrackKm { continue }
                if s.km > expected + lookaheadKm { break }
                if RunMath.haversineKm(p, s.at) > nearKm { continue }
                if best == nil || abs(s.km - expected) < abs(best!.km - expected) { best = s }
            }
            onRoute = best != nil
            if let hit = best {
                hits += 1
                if first == nil { first = hit; firstIndex = i }
                last = hit
                sinceHit = 0
            }
        }
        return Follow(matched: points.isEmpty ? 0 : Double(hits) / Double(points.count),
                      first: first, last: last, firstIndex: firstIndex, lastOnRoute: onRoute)
    }

    private static func same(_ ref: Track, _ other: Track) -> Bool {
        guard ref.usable, other.usable, ref.types == other.types else { return false }
        if min(ref.km, other.km) / max(ref.km, other.km) < minLengthRatio { return false }
        if RunMath.haversineKm(ref.points[0], other.points[0]) > endRadiusKm { return false }
        if RunMath.haversineKm(ref.points.last!, other.points.last!) > endRadiusKm { return false }
        let f = follow(ref, other.points)
        return f.matched >= minMatched && (f.last?.km ?? 0) >= ref.km - endRadiusKm
    }

    /// Routes grouped by path, oldest first; each joins the first group whose oldest member it matches.
    private static func groups(_ routes: [SavedRoute]) -> [[Track]] {
        var out: [[Track]] = []
        for t in routes.sorted(by: { $0.timestamp < $1.timestamp }).map(Track.init) where t.usable {
            if let g = out.firstIndex(where: { same($0[0], t) }) { out[g].append(t) } else { out.append([t]) }
        }
        return out
    }

    /// Route id → 1 (fastest) or 2 (second fastest), for routes done at least twice.
    static func medals(_ routes: [SavedRoute]) -> [String: Int] {
        var medals: [String: Int] = [:]
        for group in groups(routes) where group.count >= 2 {
            for (i, t) in group.sorted(by: { $0.sec < $1.sec }).prefix(2).enumerated() { medals[t.route.id] = i + 1 }
        }
        return medals
    }

    /// How `route` did against the earlier activities on the same path, or nil if it is new.
    static func result(_ route: SavedRoute, history: [SavedRoute]) -> RouteResult? {
        let earlier = history.filter { $0.id != route.id && $0.timestamp < route.timestamp }
        guard let group = groups(earlier + [route]).first(where: { $0.contains { $0.route.id == route.id } }),
              let mine = group.first(where: { $0.route.id == route.id }) else { return nil }
        let others = group.filter { $0 !== mine }
        guard let best = others.min(by: { $0.sec < $1.sec }) else { return nil }
        return RouteResult(rank: 1 + others.filter { $0.sec < mine.sec }.count,
                           deltaSec: mine.sec - best.sec, best: best.route)
    }

    /// Compares an activity in progress with earlier ones that took the same path so far
    /// (LiveRouteCompare on Android). Build it off the main thread: it prepares every route.
    final class Live {
        private let tracks: [Track]

        init(history: [SavedRoute]) {
            tracks = history.map(Track.init).filter(\.usable)
        }

        /// Seconds ahead of (negative) or behind (positive) the best earlier activity at the
        /// same place, or nil when the path so far matches none or has just left it.
        func deltaSec(_ points: [Point], types: Set<Int>) -> Int64? {
            let real = points.filter { !$0.lat.isNaN }
            guard real.count >= 2 else { return nil }
            // "Best" is the quickest average pace among the routes being followed.
            let candidates = tracks
                .filter { $0.types == types && RunMath.haversineKm($0.points[0], real[0]) <= SameRoute.endRadiusKm }
                .sorted { Double($0.sec) / $0.km < Double($1.sec) / $1.km }
            for ref in candidates {
                let f = SameRoute.follow(ref, real)
                guard f.matched >= SameRoute.minMatched, f.lastOnRoute, let first = f.first, let last = f.last else { continue }
                return RunMath.movingDurationSec(Array(real[f.firstIndex...])) - (last.ms - first.ms) / 1000
            }
            return nil
        }
    }

    /// "25s" / "1m 05s".
    static func delta(_ sec: Int64) -> String {
        let s = abs(sec)
        return s < 60 ? "\(s)s" : String(format: "%dm %02ds", s / 60, s % 60)
    }
}

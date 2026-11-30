package com.example.joggingapp

import kotlin.math.abs
import kotlin.math.ceil

/**
 * Recognising a repeat of an earlier route, and how its time compares. Android-free
 * (SameRouteTest). "Same" means: same activity type, starting and ending in about the same
 * places, about the same length, and following the same path in the same direction.
 */

/** Result of a finished activity against earlier ones on the same route. */
data class RouteResult(
    /** 1 = fastest so far on this route, 2 = second fastest, and so on. */
    val rank: Int,
    /** This time minus the best earlier time; negative is faster. */
    val deltaSec: Long,
    /** The earlier activity that [deltaSec] compares with: the fastest one on this route. */
    val best: SavedRoute
)

private const val END_RADIUS_KM = 0.15
private const val NEAR_KM = 0.05
private const val MIN_MATCHED = 0.85
private const val MIN_LENGTH_RATIO = 0.93
private const val MIN_ROUTE_KM = 0.3
private const val LOOKAHEAD_KM = 0.3
private const val BACKTRACK_KM = 0.05
private const val SAMPLE_KM = 0.02

/** A saved route prepared for matching. */
private class Track(val route: SavedRoute) {
    val points = route.points.filter { !it.lat.isNaN() }
    val types = routeTypes(route)
    val km = calcDistanceKm(route.points)
    val sec = movingDurationSec(route.points)
    val usable = !route.isManual && points.size >= 2 && !(points.first().lat == 0.0 && points.first().lon == 0.0) &&
        km >= MIN_ROUTE_KM && sec > 0

    /** The path every ~20 m, with distance and active time from the start. */
    val samples: List<Sample> by lazy {
        val out = ArrayList<Sample>()
        var dist = 0.0
        var ms = 0L
        var prev: Point? = null
        for (p in points) {
            val a = prev
            if (a == null || p.afterPause == true) {
                out.add(Sample(p, dist, ms))
            } else {
                val d = haversineKm(a, p)
                val n = maxOf(1, ceil(d / SAMPLE_KM).toInt())
                for (i in 1..n) {
                    val f = i.toDouble() / n
                    val at = Point(a.lat + (p.lat - a.lat) * f, a.lon + (p.lon - a.lon) * f, 0L, 0f)
                    out.add(Sample(at, dist + d * f, ms + ((p.timeMs - a.timeMs) * f).toLong()))
                }
                dist += d
                ms += p.timeMs - a.timeMs
            }
            prev = p
        }
        out
    }
}

private class Sample(val at: Point, val km: Double, val ms: Long)

/** How far [points] got along a reference track. */
private class Follow(val matched: Double, val first: Sample?, val last: Sample?, val firstIndex: Int, val lastOnRoute: Boolean)

private fun follow(ref: Track, points: List<Point>): Follow {
    var hits = 0
    var first: Sample? = null
    var firstIndex = 0
    var last: Sample? = null
    var onRoute = false
    var sinceHit = 0.0
    var prev: Point? = null
    val samples = ref.samples
    points.forEachIndexed { i, p ->
        prev?.let { if (p.afterPause != true) sinceHit += haversineKm(it, p) }
        prev = p
        val at = last?.km ?: 0.0
        val expected = at + sinceHit
        // Of the nearby samples within reach, take the one closest to the expected progress,
        // so loops and out-and-back routes aren't matched to the wrong leg.
        var best: Sample? = null
        for (s in samples) {
            if (s.km < at - BACKTRACK_KM) continue
            if (s.km > expected + LOOKAHEAD_KM) break
            if (haversineKm(p, s.at) > NEAR_KM) continue
            if (best == null || abs(s.km - expected) < abs(best!!.km - expected)) best = s
        }
        val hit = best
        onRoute = hit != null
        if (hit != null) {
            hits++
            if (first == null) { first = hit; firstIndex = i }
            last = hit
            sinceHit = 0.0
        }
    }
    return Follow(if (points.isEmpty()) 0.0 else hits.toDouble() / points.size, first, last, firstIndex, onRoute)
}

private fun sameRoute(ref: Track, other: Track): Boolean {
    if (!ref.usable || !other.usable || ref.types != other.types) return false
    if (minOf(ref.km, other.km) / maxOf(ref.km, other.km) < MIN_LENGTH_RATIO) return false
    if (haversineKm(ref.points.first(), other.points.first()) > END_RADIUS_KM) return false
    if (haversineKm(ref.points.last(), other.points.last()) > END_RADIUS_KM) return false
    val f = follow(ref, other.points)
    return f.matched >= MIN_MATCHED && (f.last?.km ?: 0.0) >= ref.km - END_RADIUS_KM
}

/** Routes grouped by path, oldest first; each joins the first group whose oldest member it matches. */
private fun groups(routes: List<SavedRoute>): List<List<Track>> {
    val out = ArrayList<ArrayList<Track>>()
    for (t in routes.sortedBy { it.timestamp }.map { Track(it) }) {
        if (!t.usable) continue
        val group = out.firstOrNull { sameRoute(it.first(), t) }
        if (group != null) group.add(t) else out.add(arrayListOf(t))
    }
    return out
}

/** Route id → 1 (fastest) or 2 (second fastest), for routes done at least twice. */
fun routeMedals(routes: List<SavedRoute>): Map<String, Int> {
    val medals = HashMap<String, Int>()
    for (group in groups(routes)) {
        if (group.size < 2) continue
        group.sortedBy { it.sec }.take(2).forEachIndexed { i, t -> medals[t.route.id] = i + 1 }
    }
    return medals
}

/** How [route] did against the earlier activities on the same path, or null if it is new. */
fun routeResult(route: SavedRoute, history: List<SavedRoute>): RouteResult? {
    val earlier = history.filter { it.id != route.id && it.timestamp < route.timestamp }
    val group = groups(earlier + route).firstOrNull { g -> g.any { it.route.id == route.id } } ?: return null
    val mine = group.first { it.route.id == route.id }
    val others = group.filter { it !== mine }
    if (others.isEmpty()) return null
    val best = others.minByOrNull { it.sec }!!
    return RouteResult(rank = 1 + others.count { it.sec < mine.sec }, deltaSec = mine.sec - best.sec, best = best.route)
}

/** Compares an activity in progress with earlier ones that took the same path so far. */
class LiveRouteCompare(history: List<SavedRoute>) {
    private val tracks = history.map { Track(it) }.filter { it.usable }

    /**
     * Seconds ahead of (negative) or behind (positive) the best earlier activity at the same
     * place, or null when the path so far matches none or has just left it.
     */
    fun deltaSec(points: List<Point>, types: Set<Int>): Long? {
        val real = points.filter { !it.lat.isNaN() }
        if (real.size < 2) return null
        // "Best" is the quickest average pace among the routes being followed.
        return tracks
            .filter { it.types == types && haversineKm(it.points.first(), real.first()) <= END_RADIUS_KM }
            .sortedBy { it.sec / it.km }
            .firstNotNullOfOrNull { ref ->
                val f = follow(ref, real)
                val first = f.first
                val last = f.last
                if (f.matched < MIN_MATCHED || !f.lastOnRoute || first == null || last == null) null
                else movingDurationSec(real.subList(f.firstIndex, real.size)) - (last.ms - first.ms) / 1000L
            }
    }
}

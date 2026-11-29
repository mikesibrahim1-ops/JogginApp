package com.example.joggingapp

import kotlin.math.hypot

/**
 * Routes drawn by hand on the map (for an activity done without the phone). They are marked
 * [SavedRoute.manual] and never count towards achievements, targets, records, trends or route
 * medals. Android-free (ManualRouteTest).
 */
val SavedRoute.isManual: Boolean get() = manual == true

/** A route being drawn. A closed loop keeps its start only once; [line] repeats it at the end. */
data class RouteDraft(
    val points: List<Point> = emptyList(),
    val closed: Boolean = false,
    val finished: Boolean = false
) {
    val line: List<Point> get() = if (closed && points.isNotEmpty()) points + points.first() else points

    fun add(lat: Double, lon: Double) = copy(points = points + Point(lat, lon, 0L, 0f))

    fun move(index: Int, lat: Double, lon: Double) =
        copy(points = points.mapIndexed { i, p -> if (i == index) Point(lat, lon, 0L, 0f) else p })

    /** [index] is the position the new point takes; points.size is on a loop's closing line. */
    fun insert(index: Int, lat: Double, lon: Double) =
        copy(points = points.toMutableList().apply { add(index, Point(lat, lon, 0L, 0f)) })

    fun delete(index: Int): RouteDraft {
        val left = points.filterIndexed { i, _ -> i != index }
        return RouteDraft(left, closed && left.size >= 3, finished && left.size >= 2)
    }

    /** Joins the end back to the start, which also ends the drawing. */
    fun close() = if (points.size >= 3) copy(closed = true, finished = true) else this

    fun finish() = if (points.size >= 2) copy(finished = true) else this

    /** Back to adding points; a loop opens again so new points go on the end. */
    fun resume() = copy(closed = false, finished = false)
}

/** The draft behind a saved manual route, for editing it again. */
fun draftOf(route: SavedRoute): RouteDraft {
    val p = route.points
    val closed = p.size >= 4 && p.first().lat == p.last().lat && p.first().lon == p.last().lon
    return RouteDraft(if (closed) p.dropLast(1) else p, closed, finished = true)
}

/**
 * The saved form of a finished draft. [durationMin] is the user's rough time, spread along the
 * line by distance so the existing duration code reads it. No speed, steps, calories or climb.
 */
fun buildManualRoute(id: String, draft: RouteDraft, activityType: Int, startMs: Long,
                     durationMin: Int, title: String? = null): SavedRoute {
    val line = draft.line
    require(line.size >= 2 && durationMin > 0)
    val along = line.indices.drop(1).runningFold(0.0) { sum, i -> sum + haversineKm(line[i - 1], line[i]) }
    val total = along.last()
    val points = line.mapIndexed { i, p ->
        val share = if (total > 0.0) along[i] / total else i.toDouble() / line.lastIndex
        Point(p.lat, p.lon, startMs + (durationMin * 60_000L * share).toLong(), 0f)
    }
    return SavedRoute(id = id, points = points, avgSpeed = 0f, minSpeed = 0f, maxSpeed = 0f,
        calories = 0f, timestamp = startMs, activityType = activityType,
        activityTypes = listOf(activityType), title = title, manual = true)
}

/** What a finger at a screen position is on. */
sealed class DraftHit {
    data class OnPoint(val index: Int) : DraftHit()
    /** On the line: a new point goes in at [insertAt]. */
    data class OnLine(val insertAt: Int) : DraftHit()
    object Nothing : DraftHit()
}

/** [screen] holds each draft point's pixel position. Points win over the line. */
fun hitTest(screen: List<Pair<Float, Float>>, closed: Boolean, x: Float, y: Float, radius: Float): DraftHit {
    // Newest first, so a point stacked on an older one can still be picked up.
    var best = -1
    var bestD = radius
    for (i in screen.indices.reversed()) {
        val d = hypot(screen[i].first - x, screen[i].second - y)
        if (d < bestD) { best = i; bestD = d }
    }
    if (best >= 0) return DraftHit.OnPoint(best)

    var at = -1
    bestD = radius
    val segments = if (closed) screen.size else screen.size - 1
    for (i in 0 until segments) {
        val (ax, ay) = screen[i]
        val (bx, by) = screen[(i + 1) % screen.size]
        val dx = bx - ax; val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 > 0f) (((x - ax) * dx + (y - ay) * dy) / len2).coerceIn(0f, 1f) else 0f
        val d = hypot(ax + t * dx - x, ay + t * dy - y)
        if (d < bestD) { at = i + 1; bestD = d }
    }
    return if (at >= 0) DraftHit.OnLine(at) else DraftHit.Nothing
}

package com.example.joggingapp

/**
 * The stretches of a route to draw as separate lines, so no line crosses a pause: split at the
 * NaN markers of a route being recorded and at [Point.afterPause] in a saved one. Stretches of
 * a single point are left out, having no line to draw. Android-free (RouteSegmentsTest).
 */
fun routeSegments(points: List<Point>): List<List<Point>> {
    val out = ArrayList<List<Point>>()
    var current = ArrayList<Point>()
    fun close() {
        if (current.size >= 2) out.add(current)
        current = ArrayList()
    }
    for (p in points) {
        if (p.lat.isNaN() || p.afterPause == true) close()
        if (!p.lat.isNaN()) current.add(p)
    }
    close()
    return out
}

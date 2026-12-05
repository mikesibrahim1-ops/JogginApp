package com.example.joggingapp

/**
 * Climb and descent from the altitude stored on each [Point]. Android-free (ElevationTest).
 *
 * Altitudes are only meaningful relative to each other within one activity: barometer heights
 * assume standard sea-level pressure and GPS heights are above the WGS84 ellipsoid.
 */

data class ElevationTotals(val gainM: Float, val lossM: Float)

/** Height at a distance along the route. */
data class ProfilePoint(val km: Double, val alt: Double, val lat: Double = Double.NaN, val lon: Double = Double.NaN)

/** The profile at [km], blended between the two nearest points so a scrub moves smoothly. */
fun profileAt(profile: List<ProfilePoint>, km: Double): ProfilePoint? {
    if (profile.isEmpty()) return null
    if (km <= profile.first().km) return profile.first()
    if (km >= profile.last().km) return profile.last()
    var hi = profile.indexOfFirst { it.km >= km }
    if (hi <= 0) hi = 1
    val a = profile[hi - 1]; val b = profile[hi]
    val t = if (b.km > a.km) (km - a.km) / (b.km - a.km) else 0.0
    fun mix(x: Double, y: Double) = x + (y - x) * t
    return ProfilePoint(km, mix(a.alt, b.alt), mix(a.lat, b.lat), mix(a.lon, b.lon))
}

/** A change smaller than this is treated as sensor noise. GPS height is far noisier. */
private const val BARO_STEP_M = 2.0
private const val GPS_STEP_M = 10.0
private const val GPS_SMOOTH_POINTS = 5

/** The route's heights split at pause breaks and changes of source, with GPS heights smoothed. */
private fun segments(points: List<Point>): List<List<Pair<Point, Double>>> {
    val out = ArrayList<List<Pair<Point, Double>>>()
    var seg = ArrayList<Pair<Point, Double>>()
    fun close() {
        if (seg.isEmpty()) return
        out.add(if (seg.first().first.baro == true) seg else smooth(seg))
        seg = ArrayList()
    }
    for (p in points) {
        if (p.lat.isNaN() || p.afterPause == true) close()
        if (p.lat.isNaN()) continue
        val alt = p.alt ?: continue
        if (seg.isNotEmpty() && (p.baro == true) != (seg.first().first.baro == true)) close()
        seg.add(p to alt)
    }
    close()
    return out
}

private fun smooth(seg: List<Pair<Point, Double>>): List<Pair<Point, Double>> =
    seg.indices.map { i ->
        // Window shrinks evenly at the ends so a steady slope isn't flattened there.
        val r = minOf(GPS_SMOOTH_POINTS / 2, i, seg.lastIndex - i)
        seg[i].first to seg.subList(i - r, i + r + 1).sumOf { it.second } / (2 * r + 1)
    }

/**
 * Total climb and descent, or null when the route has too few heights to say. Nothing is
 * counted across a pause break (the user may have taken a lift or a car).
 */
fun elevationTotals(points: List<Point>): ElevationTotals? {
    var gain = 0.0
    var loss = 0.0
    var measured = false
    for (seg in segments(points)) {
        if (seg.size < 2) continue
        measured = true
        val step = if (seg.first().first.baro == true) BARO_STEP_M else GPS_STEP_M
        var ref = seg.first().second
        for ((_, alt) in seg) {
            val d = alt - ref
            if (d >= step) { gain += d; ref = alt }
            else if (d <= -step) { loss -= d; ref = alt }
        }
    }
    return if (measured) ElevationTotals(gain.toFloat(), loss.toFloat()) else null
}

/** Height against distance for the graph. Empty when there is nothing worth drawing. */
fun elevationProfile(points: List<Point>): List<ProfilePoint> {
    var km = 0.0
    val out = ArrayList<ProfilePoint>()
    var offset = 0.0            // lines a new source up with the height drawn so far
    var wasBaro: Boolean? = null
    for (seg in segments(points)) {
        val baro = seg.first().first.baro == true
        if (wasBaro != null && baro != wasBaro) offset = out.last().alt - seg.first().second
        wasBaro = baro
        var prev: Point? = null
        for ((p, alt) in seg) {
            prev?.let { km += haversineKm(it, p) }
            prev = p
            out.add(ProfilePoint(km, alt + offset, p.lat, p.lon))
        }
    }
    return if (out.size >= 2 && km > 0.0) out else emptyList()
}

/** How many colour steps a height-coloured route uses, low (0) to high (HEIGHT_LEVELS - 1). */
const val HEIGHT_LEVELS = 10

/** One stretch of route drawn in one colour step. */
data class HeightPiece(val points: List<Pair<Double, Double>>, val level: Int)

/** The route split into colour steps by height, with the lowest, highest and starting height. */
data class HeightColouring(val pieces: List<HeightPiece>, val lowM: Double, val highM: Double, val startM: Double)

/** A height as metres above (+) or below (-) the start: the absolute values aren't sea-level heights. */
fun relativeToStart(alt: Double, start: Double): String =
    Math.round(alt - start).let { if (it > 0) "+$it" else "$it" }

/**
 * The route cut into pieces coloured by height (V1.78). Heights are lined up across a change of
 * source the same way as the graph; nothing joins across a pause. Null when there are too few
 * heights. Neighbouring pieces share their end point so the line has no gaps.
 */
fun heightColouring(points: List<Point>): HeightColouring? {
    val segs = ArrayList<List<Triple<Double, Double, Double>>>()
    var offset = 0.0
    var wasBaro: Boolean? = null
    var lastAlt: Double? = null
    val parts = segments(points)
    for (seg in parts) {
        val baro = seg.first().first.baro == true
        if (wasBaro != null && baro != wasBaro && lastAlt != null) offset = lastAlt - seg.first().second
        wasBaro = baro
        val line = seg.map { (p, alt) -> Triple(p.lat, p.lon, alt + offset) }
        lastAlt = line.last().third
        if (line.size >= 2) segs.add(line)
    }
    if (segs.isEmpty()) return null
    val all = segs.flatten().map { it.third }
    val low = all.min(); val high = all.max()
    val span = high - low
    fun level(alt: Double): Int =
        if (span < 1.0) HEIGHT_LEVELS / 2
        else Math.round((alt - low) / span * (HEIGHT_LEVELS - 1)).toInt().coerceIn(0, HEIGHT_LEVELS - 1)
    val pieces = ArrayList<HeightPiece>()
    for (line in segs) {
        var cur = arrayListOf(line[0].first to line[0].second)
        var curLevel = level((line[0].third + line[1].third) / 2)
        for (i in 1 until line.size) {
            val lv = level((line[i - 1].third + line[i].third) / 2)
            if (lv != curLevel) {
                if (cur.size >= 2) pieces.add(HeightPiece(cur, curLevel))
                cur = arrayListOf(line[i - 1].first to line[i - 1].second)
                curLevel = lv
            }
            cur.add(line[i].first to line[i].second)
        }
        if (cur.size >= 2) pieces.add(HeightPiece(cur, curLevel))
    }
    // The same starting point as the graph: the very first height.
    return HeightColouring(pieces, low, high, parts.first().first().second)
}

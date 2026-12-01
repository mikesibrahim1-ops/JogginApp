package com.example.joggingapp

import android.graphics.Bitmap
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.tan

/** A history card's map image and where places fall on it. */
class RouteSnapshot(val bitmap: Bitmap, val frame: SnapshotFrame)

/**
 * Turns a lat/lon into a pixel on a route snapshot. The map is Web Mercator, so x is linear in
 * longitude and y is linear in the Mercator y of the latitude; two known corners fix both lines.
 */
data class SnapshotFrame(val ax: Double, val bx: Double, val ay: Double, val by: Double) {

    fun toPx(lat: Double, lon: Double): Pair<Float, Float> =
        (ax * lon + bx).toFloat() to (ay * mercY(lat) + by).toFloat()

    /** "ax,bx,ay,by", for the file kept beside the cached image. */
    fun encode() = "$ax,$bx,$ay,$by"

    companion object {
        fun mercY(lat: Double) = ln(tan(PI / 4 + Math.toRadians(lat) / 2))

        fun fit(lat1: Double, lon1: Double, x1: Int, y1: Int, lat2: Double, lon2: Double, x2: Int, y2: Int): SnapshotFrame {
            val ax = (x2 - x1) / (lon2 - lon1)
            val ay = (y2 - y1) / (mercY(lat2) - mercY(lat1))
            return SnapshotFrame(ax, x1 - ax * lon1, ay, y1 - ay * mercY(lat1))
        }

        fun decode(s: String): SnapshotFrame? =
            s.trim().split(",").mapNotNull { it.toDoubleOrNull() }.takeIf { it.size == 4 && it.all { v -> v.isFinite() } }
                ?.let { SnapshotFrame(it[0], it[1], it[2], it[3]) }
    }
}

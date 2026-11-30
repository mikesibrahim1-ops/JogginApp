package com.example.joggingapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SameRouteTest {

    /** A path through [corners] (lat to lon), a point every ~22 m, [secPerPoint] apart. */
    private fun path(vararg corners: Pair<Double, Double>, secPerPoint: Long = 10): List<Point> {
        val out = ArrayList<Pair<Double, Double>>()
        out.add(corners.first())
        for ((a, b) in corners.toList().zipWithNext()) {
            val n = (maxOf(Math.abs(b.first - a.first), Math.abs(b.second - a.second)) / 0.0002).toInt()
            for (i in 1..n) out.add((a.first + (b.first - a.first) * i / n) to (a.second + (b.second - a.second) * i / n))
        }
        return out.mapIndexed { i, (lat, lon) -> Point(lat, lon, i * secPerPoint * 1000L, 2f) }
    }

    private val start = 51.500 to -0.100
    private val north = 51.506 to -0.100
    private val east = 51.506 to -0.090
    private val corner = 51.500 to -0.090

    private fun loop(secPerPoint: Long = 10) = path(start, north, east, corner, start, secPerPoint = secPerPoint)

    private fun run(id: Long, points: List<Point>, type: Int = 1) = SavedRoute(
        id = "r$id", points = points, avgSpeed = 3f, minSpeed = 1f, maxSpeed = 4f,
        calories = 1f, timestamp = id, activityType = type)

    private fun shifted(points: List<Point>) = points.map { it.copy(lat = it.lat + 0.0001) }  // ~11 m

    @Test fun `a repeat with gps drift is recognised and ranked`() {
        val old = run(1, loop(10))
        val faster = run(2, shifted(loop(9)))
        val r = routeResult(faster, listOf(old, faster))!!
        assertEquals(old.id, r.best.id)
        assertEquals(1, r.rank)
        assertTrue(r.deltaSec < 0)
        assertEquals(mapOf("r2" to 1, "r1" to 2), routeMedals(listOf(old, faster)))
    }

    @Test fun `only the two fastest get medals`() {
        val all = listOf(run(1, loop(10)), run(2, loop(9)), run(3, loop(11)))
        assertEquals(mapOf("r2" to 1, "r1" to 2), routeMedals(all))
        val third = routeResult(all[2], all)!!
        assertEquals(3, third.rank)
        assertTrue(third.deltaSec > 0)
    }

    @Test fun `a first attempt has no result`() {
        val only = run(1, loop())
        assertNull(routeResult(only, listOf(only)))
        assertTrue(routeMedals(listOf(only)).isEmpty())
    }

    @Test fun `later activities don't count against an earlier one`() {
        val first = run(1, loop(10))
        assertNull(routeResult(first, listOf(first, run(2, loop(9)))))
    }

    @Test fun `the reverse direction is a different route`() {
        val reversed = path(start, corner, east, north, start)
        assertNull(routeResult(run(2, reversed), listOf(run(1, loop()))))
    }

    @Test fun `a different path between the same ends is a different route`() {
        val viaNorth = path(start, north, east)
        val viaCorner = path(start, corner, east)
        assertNull(routeResult(run(2, viaCorner), listOf(run(1, viaNorth))))
    }

    @Test fun `a different activity type is not compared`() {
        assertNull(routeResult(run(2, loop(), type = 2), listOf(run(1, loop(), type = 1))))
    }

    @Test fun `an out and back route matches itself`() {
        val there = path(start, north, start)
        assertNotNull(routeResult(run(2, shifted(there)), listOf(run(1, there))))
    }

    @Test fun `live comparison says ahead when quicker at the same place`() {
        val live = LiveRouteCompare(listOf(run(1, loop(10))))
        val half = loop(9).let { it.take(it.size / 2) }
        assertEquals(-(half.size - 1L), live.deltaSec(half, setOf(1))!!.toLong(), )
    }

    @Test fun `live comparison compares with the best attempt`() {
        val live = LiveRouteCompare(listOf(run(1, loop(12)), run(2, loop(8))))
        val half = loop(10).let { it.take(it.size / 2) }
        assertTrue(live.deltaSec(half, setOf(1))!! > 0)
    }

    @Test fun `live comparison stops once the user leaves the route`() {
        val live = LiveRouteCompare(listOf(run(1, loop())))
        assertNull(live.deltaSec(path(start, north, 51.512 to -0.100), setOf(1)))
    }
}

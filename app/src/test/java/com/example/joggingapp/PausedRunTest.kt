package com.example.joggingapp

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PausedRunTest {

    private fun at(lat: Double, sec: Long, alt: Double) = Point(lat, -0.1, sec * 1000L, 1f, alt, true)

    private val pause = Point(Double.NaN, Double.NaN, 0L, 0f)

    // Two 60 s stretches of about 111 m, with a 10 minute pause and a 1 km, 50 m-higher move between.
    private val path = listOf(
        at(51.500, 0, 10.0), at(51.501, 60, 10.0),
        pause, pause,   // the screen can add two markers for one pause
        at(51.510, 660, 60.0), at(51.511, 720, 60.0)
    )

    private val saved = Gson().let { g ->
        g.fromJson(g.toJson(ActiveRun.pointsForSave(path)), Array<Point>::class.java).toList()
    }

    @Test fun `saved paused run leaves out the paused time`() {
        assertEquals(120, calcDurationSeconds(saved))
    }

    @Test fun `saved paused run leaves out the paused distance`() {
        assertEquals(calcDistanceKm(path), calcDistanceKm(saved), 1e-9)
        assertEquals(0.222, calcDistanceKm(saved), 0.002)
    }

    @Test fun `saved paused run keeps the break for climb and graph`() {
        assertEquals(0f, elevationTotals(saved)!!.gainM, 0.01f)
        assertEquals(calcDistanceKm(saved), elevationProfile(saved).last().km, 1e-9)
    }

    @Test fun `a pause before the first point marks nothing`() {
        assertTrue(ActiveRun.pointsForSave(listOf(pause) + path.take(2)).none { it.afterPause == true })
    }

    @Test fun `already marked points stay marked`() {
        assertEquals(saved, ActiveRun.pointsForSave(saved))
    }
}

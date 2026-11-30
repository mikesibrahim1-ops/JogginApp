package com.example.joggingapp

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ElevationTest {

    private fun route(vararg alts: Double?, baro: Boolean = true) = alts.mapIndexed { i, a ->
        Point(51.5 + i * 0.0001, -0.1, i * 3000L, 1f, a, baro)
    }

    private val pause = Point(Double.NaN, Double.NaN, 0L, 0f)

    @Test fun `climb and descent are totalled separately`() {
        val t = elevationTotals(route(10.0, 15.0, 20.0, 12.0))!!
        assertEquals(10f, t.gainM, 0.01f)
        assertEquals(8f, t.lossM, 0.01f)
    }

    @Test fun `small wobbles count for nothing`() {
        val t = elevationTotals(route(10.0, 11.0, 9.5, 11.5, 10.0))!!
        assertEquals(0f, t.gainM, 0.01f)
        assertEquals(0f, t.lossM, 0.01f)
    }

    @Test fun `a slow steady climb still adds up`() {
        val t = elevationTotals(route(*Array<Double?>(21) { it * 0.5 }))!!
        assertEquals(10f, t.gainM, 0.01f)
    }

    @Test fun `height gained during a pause is not counted`() {
        val t = elevationTotals(route(10.0, 10.0) + pause + route(60.0, 60.0))!!
        assertEquals(0f, t.gainM, 0.01f)
    }

    @Test fun `noisy gps heights on flat ground count for nothing`() {
        val t = elevationTotals(route(50.0, 62.0, 44.0, 58.0, 47.0, 60.0, 45.0, 55.0, 50.0, baro = false))!!
        assertEquals(0f, t.gainM, 0.01f)
    }

    @Test fun `a real gps climb is measured`() {
        val t = elevationTotals(route(*Array<Double?>(21) { it * 5.0 }, baro = false))!!
        assertEquals(100f, t.gainM, 10f)
    }

    // GPS and barometer heights have different zero points: the jump between them is not a climb.
    private val switched = route(73.0, 73.0, 73.0, baro = false) + route(-45.0, -40.0, -35.0)

    @Test fun `changing from gps to barometer is not a climb or descent`() {
        val t = elevationTotals(switched)!!
        assertEquals(10f, t.gainM, 0.01f)
        assertEquals(0f, t.lossM, 0.01f)
    }

    @Test fun `the graph carries on from the same height after the change`() {
        assertEquals(listOf(73.0, 73.0, 73.0, 73.0, 78.0, 83.0), elevationProfile(switched).map { it.alt })
    }

    @Test fun `no height data gives null, not zero`() {
        assertNull(elevationTotals(route(null, null, null)))
        assertTrue(elevationProfile(route(null, null)).isEmpty())
    }

    @Test fun `old saved points load without height`() {
        val p = Gson().fromJson("""{"lat":51.5,"lon":-0.1,"timeMs":1,"speed":1.0}""", Point::class.java)
        assertNull(p.alt)
        assertNull(p.baro)
    }

    @Test fun `hill climber unlocks from one ride with 500m of climb`() {
        fun ride(gain: Float) = SavedRoute(id = "r", points = route(0.0, 1.0), avgSpeed = 5f, minSpeed = 1f,
            maxSpeed = 8f, calories = 1f, timestamp = 1L, activityType = 2, elevGain = gain)
        fun hill(r: SavedRoute) = evaluateAchievements(listOf(r)).first { it.achievement.id == "cycle_hill" }
        assertNull(hill(ride(499f)).earnedDate)
        assertNotNull(hill(ride(500f)).earnedDate)
    }
}

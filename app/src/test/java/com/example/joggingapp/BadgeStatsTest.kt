package com.example.joggingapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BadgeStatsTest {
    /** About 1.1 km due north. */
    private fun route(id: String, type: Int, types: List<Int>? = null, manual: Boolean? = null) = SavedRoute(
        id = id, title = id, timestamp = 1_760_000_000_000L,
        points = (0..10).map { Point(51.0 + it * 0.001, 0.0, it * 60_000L, 2f) },
        avgSpeed = 2f, minSpeed = 1f, maxSpeed = 3f, calories = 50f,
        activityType = type, activityTypes = types, manual = manual
    )

    @Test fun `walks and runs count, cycling and hand-drawn routes do not`() {
        val stats = badgeStats(listOf(
            route("walk", 0), route("run", 1), route("walkrun", 0, listOf(0, 1)),
            route("ride", 2), route("walked and rode", 0, listOf(0, 2)), route("by hand", 0, manual = true)))
        assertEquals(3, stats.activities)
        assertEquals(3, stats.km)
    }

    @Test fun `no activities is a badge of zeros`() =
        assertEquals(BadgeStats(0, 0, 0), badgeStats(emptyList()))

    @Test fun `the server's numbers are read back`() =
        assertEquals(BadgeStats(142, 38, 12), BadgeStats.from(mapOf("km" to 142L, "activities" to 38L, "achievements" to 12L)))

    @Test fun `anything odd from the server is no badge`() {
        assertNull(BadgeStats.from(null))
        assertNull(BadgeStats.from("142"))
        assertNull(BadgeStats.from(mapOf("km" to "142", "activities" to 38L, "achievements" to 12L)))
        assertNull(BadgeStats.from(mapOf("km" to -1L, "activities" to 38L, "achievements" to 12L)))
        assertNull(BadgeStats.from(mapOf("km" to 1L, "activities" to 1L)))
    }
}

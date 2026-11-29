package com.example.joggingapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class RouteSegmentsTest {

    private fun p(t: Long, afterPause: Boolean? = null) = Point(51.0, 0.0, t, 1f, afterPause = afterPause)
    private val gap = Point(Double.NaN, Double.NaN, 0, 0f)
    private fun times(points: List<Point>) = routeSegments(points).map { s -> s.map { it.timeMs } }

    @Test fun splitsASavedRouteAtAPause() =
        assertEquals(listOf(listOf(1L, 2L), listOf(3L, 4L)), times(listOf(p(1), p(2), p(3, true), p(4))))

    @Test fun splitsARecordingAtItsMarker() =
        assertEquals(listOf(listOf(1L, 2L), listOf(3L, 4L)), times(listOf(p(1), p(2), gap, p(3), p(4))))

    @Test fun leavesOutStretchesWithNoLine() =
        assertEquals(listOf(listOf(2L, 3L)), times(listOf(p(1), p(2, true), p(3))))

    @Test fun sharingEarnsSocialButterfly() {
        val route = SavedRoute("1", listOf(p(1), p(2)), 0f, 0f, 0f, 0f, 1_000, sharedAt = 2_000)
        assertNotNull(evaluateAchievements(listOf(route))
            .first { it.achievement.id == "special_social" }.earnedDate)
    }
}

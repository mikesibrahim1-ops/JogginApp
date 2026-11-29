package com.example.joggingapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ClimbAchievementTest {

    /** A walk of about 1.11 km that climbed [climb] metres. */
    private fun walk(climb: Float?, at: Long) = SavedRoute(
        id = at.toString(),
        points = listOf(Point(51.0, 0.0, at, 1f), Point(51.01, 0.0, at + 600_000, 1f)),
        avgSpeed = 1f, minSpeed = 1f, maxSpeed = 1f, calories = 0f, timestamp = at,
        activityType = 0, elevGain = climb
    )

    private fun result(routes: List<SavedRoute>, id: String) =
        evaluateAchievements(routes).first { it.achievement.id == id }

    @Test fun singleClimbUsesTheBestActivityOnly() {
        val routes = listOf(walk(15f, 1_000), walk(15f, 2_000_000))
        assertNull(result(routes, "climb_20").earnedDate)
        assertEquals(0.75f, result(routes, "climb_20").progress, 0.001f)
        assertNotNull(result(listOf(walk(20f, 1_000)), "climb_20").earnedDate)
    }

    @Test fun totalClimbAddsUp() {
        val routes = List(5) { walk(100f, 1_000L + it * 1_000_000) }
        assertNotNull(result(routes, "climb_500total").earnedDate)
        assertNull(result(routes.drop(1), "climb_500total").earnedDate)
    }

    @Test fun climbBoostsTotalDistanceButNotSingleDistance() {
        val hilly = listOf(walk(400f, 1_000))   // 1.11 km + 4 km boost
        assertNotNull(result(hilly, "walk_5total").earnedDate)
        assertNull(result(hilly, "walk_5single").earnedDate)
        assertNull(result(listOf(walk(null, 1_000)), "walk_5total").earnedDate)
    }

    private fun ladder(id: String) =
        achievementLadder(ALL_ACHIEVEMENTS.first { it.id == id }).map { it.id }

    @Test fun laddersGroupTheLevelsEasiestFirst() {
        assertEquals(listOf("climb_20", "climb_50", "climb_100"), ladder("climb_50"))
        assertEquals(listOf("walk_5total", "walk_50total"), ladder("walk_50total"))
        assertEquals(listOf("streak_2", "streak_7", "streak_14", "streak_30"), ladder("streak_7"))
        assertEquals(emptyList<String>(), ladder("run_streak3"))
    }
}

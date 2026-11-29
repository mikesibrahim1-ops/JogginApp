package com.example.joggingapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ManualRouteTest {
    private val start = 1_700_000_000_000L
    private val loop = RouteDraft().add(51.50, -0.12).add(51.51, -0.12).add(51.51, -0.10).close()

    @Test fun closingNeedsThreePointsAndEndsTheDrawing() {
        val two = RouteDraft().add(51.5, -0.1).add(51.6, -0.1)
        assertEquals(two, two.close())
        assertTrue(loop.closed && loop.finished)
        assertEquals(loop.points.first(), loop.line.last())
    }

    @Test fun deletingKeepsTheDraftValid() {
        val open = loop.delete(1)
        assertFalse(open.closed)          // two points can't be a loop
        assertTrue(open.finished)
        assertFalse(open.delete(0).finished)
    }

    @Test fun insertOnTheClosingLineGoesLast() {
        assertEquals(1.0, loop.insert(3, 1.0, 2.0).points.last().lat, 0.0)
    }

    @Test fun builtRouteCarriesOnlyDistanceAndRoughTime() {
        val r = buildManualRoute("1", loop, 1, start, 30)
        assertTrue(r.isManual)
        assertEquals(1800L, movingDurationSec(r.points))
        assertEquals(calcDistanceKm(loop.line), calcDistanceKm(r.points), 1e-9)
        assertTrue(r.points.zipWithNext().all { (a, b) -> a.timeMs <= b.timeMs })
        assertEquals(0f, r.calories, 0f)
        assertEquals(0, r.steps)
        assertNull(r.elevGain)
    }

    @Test fun editingRoundTripsALoopAndSurvivesBackup() {
        val r = buildManualRoute("1", loop, 0, start, 10)
        val parsed = BackupData.parse(BackupData.toJson(listOf(r), null))!!.routes.single()
        assertTrue(parsed.isManual)
        val draft = draftOf(parsed)
        assertTrue(draft.closed && draft.finished)
        assertEquals(3, draft.points.size)
    }

    @Test fun manualRoutesCountForNothing() {
        val routes = listOf(buildManualRoute("1", loop, 1, start, 10), buildManualRoute("2", loop, 1, start + 3_600_000L, 9))
        assertTrue(evaluateAchievements(routes).none { it.progress > 0f || it.earnedDate != null })
        assertNull(personalRecords(routes, 1).longestKm)
        assertEquals(0.0, trends(routes, start + 7_200_000L, Calendar.getInstance()).thisMonthKm, 0.0)
        assertTrue(routeMedals(routes).isEmpty())
        val target = ExerciseTarget(id = "t", type = ExerciseType.RUNNING, period = TargetPeriod.DAILY, amount = 1f, createdAt = 0L)
        assertEquals(0f, evaluateTargets(listOf(target), routes, emptyList(), start + 7_200_000L).single().current, 0f)
    }

    @Test fun hitTestPrefersPointsThenLine() {
        val square = listOf(0f to 0f, 100f to 0f, 100f to 100f)
        assertEquals(DraftHit.OnPoint(1), hitTest(square, false, 95f, 3f, 20f))
        assertEquals(DraftHit.OnLine(1), hitTest(square, false, 50f, 5f, 20f))
        assertEquals(DraftHit.Nothing, hitTest(square, false, 50f, 50f, 20f))
        assertEquals(DraftHit.OnLine(3), hitTest(square, true, 50f, 50f, 20f))  // closing line
    }
}

package com.example.joggingapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeightColouringTest {
    private fun pt(i: Int, alt: Double?, baro: Boolean = true, afterPause: Boolean? = null) =
        Point(51.0 + i * 0.0001, 0.0, i * 1000L, 1f, alt = alt, baro = baro, afterPause = afterPause)

    @Test fun `no heights means no colouring`() =
        assertNull(heightColouring(listOf(pt(0, null), pt(1, null), pt(2, null))))

    @Test fun `a steady climb runs from the lowest step to the highest`() {
        val c = heightColouring((0..20).map { pt(it, 10.0 + it * 5) })!!
        assertEquals(10.0, c.lowM, 0.01); assertEquals(110.0, c.highM, 0.01)
        assertEquals(0, c.pieces.first().level)
        assertEquals(HEIGHT_LEVELS - 1, c.pieces.last().level)
        assertTrue(c.pieces.zipWithNext().all { (a, b) -> b.level >= a.level })
    }

    @Test fun `heights are told from the start, not from sea level`() {
        // Starts at -40 m on the sensor, dips to -48 and climbs to -38.
        val c = heightColouring(listOf(-40.0, -48.0, -38.0).mapIndexed { i, a -> pt(i, a) })!!
        assertEquals("-8", relativeToStart(c.lowM, c.startM))
        assertEquals("+2", relativeToStart(c.highM, c.startM))
        assertEquals("0", relativeToStart(c.startM, c.startM))
    }

    @Test fun `pieces join without gaps`() {
        val c = heightColouring((0..20).map { pt(it, 10.0 + it * 5) })!!
        c.pieces.zipWithNext().forEach { (a, b) -> assertEquals(a.points.last(), b.points.first()) }
    }

    @Test fun `a flat route is one middle colour`() {
        val c = heightColouring((0..10).map { pt(it, 42.0) })!!
        assertEquals(1, c.pieces.size)
        assertEquals(HEIGHT_LEVELS / 2, c.pieces.single().level)
    }

    @Test fun `nothing is drawn across a pause`() {
        val pts = (0..5).map { pt(it, 10.0) } + (6..10).map { pt(it, 10.0, afterPause = if (it == 6) true else null) }
        val c = heightColouring(pts)!!
        assertEquals(2, c.pieces.size)
        assertTrue(c.pieces[0].points.last() != c.pieces[1].points.first())
    }
}

package com.example.joggingapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScrubTest {

    private val profile = listOf(
        ProfilePoint(0.0, 10.0, 51.0, -0.1),
        ProfilePoint(1.0, 20.0, 51.01, -0.1),
        ProfilePoint(2.0, 0.0, 51.01, -0.08),
    )

    @Test fun profileAt_blendsBetweenPoints() {
        val p = profileAt(profile, 0.5)!!
        assertEquals(15.0, p.alt, 1e-9)
        assertEquals(51.005, p.lat, 1e-9)
        assertEquals(0.5, p.km, 1e-9)
    }

    @Test fun profileAt_clampsToTheEnds() {
        assertEquals(10.0, profileAt(profile, -3.0)!!.alt, 1e-9)
        assertEquals(0.0, profileAt(profile, 9.0)!!.alt, 1e-9)
        assertNull(profileAt(emptyList(), 1.0))
    }

    @Test fun frame_putsTheCornersBackWhereTheyWere() {
        val f = SnapshotFrame.fit(51.02, -0.12, 10, 20, 50.99, -0.07, 590, 340)
        val (ax, ay) = f.toPx(51.02, -0.12)
        val (bx, by) = f.toPx(50.99, -0.07)
        assertEquals(10f, ax, 0.01f); assertEquals(20f, ay, 0.01f)
        assertEquals(590f, bx, 0.01f); assertEquals(340f, by, 0.01f)
        assertEquals(f, SnapshotFrame.decode(f.encode()))
        assertNull(SnapshotFrame.decode("1,2,x"))
    }
}

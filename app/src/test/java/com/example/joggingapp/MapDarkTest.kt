package com.example.joggingapp

import org.junit.Assert.assertTrue
import org.junit.Test

class MapDarkTest {
    @Test fun `white map background becomes dark`() {
        val (r, g, b) = MapDark.apply(242, 239, 233)   // OSM land colour
        assertTrue("got $r,$g,$b", r < 40 && g < 40 && b < 40)
    }

    @Test fun `black labels become light`() {
        val (r, g, b) = MapDark.apply(0, 0, 0)
        assertTrue("got $r,$g,$b", r > 180 && g > 180 && b > 180)
    }

    @Test fun `water stays blue`() {
        val (r, g, b) = MapDark.apply(170, 211, 223)   // OSM water
        assertTrue("got $r,$g,$b", b > r)
    }

    @Test fun `parks stay green`() {
        val (r, g, b) = MapDark.apply(200, 250, 204)   // OSM park
        assertTrue("got $r,$g,$b", g > r && g > b)
    }
}

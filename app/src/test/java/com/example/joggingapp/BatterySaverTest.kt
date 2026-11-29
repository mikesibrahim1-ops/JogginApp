package com.example.joggingapp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatterySaverTest {

    @Test fun warnsOnlyWhenPowerSavingCanReachGps() {
        assertFalse(BatterySaver.mayStopRoute(powerSaving = false, mode = 1))
        assertTrue(BatterySaver.mayStopRoute(true, 1))     // GPS off with the screen
        assertTrue(BatterySaver.mayStopRoute(true, 2))     // all location off with the screen
        assertTrue(BatterySaver.mayStopRoute(true, 4))     // throttled with the screen off
        assertTrue(BatterySaver.mayStopRoute(true, null))  // older Android can't say
        assertFalse(BatterySaver.mayStopRoute(true, 0))
        assertFalse(BatterySaver.mayStopRoute(true, 3))
    }
}

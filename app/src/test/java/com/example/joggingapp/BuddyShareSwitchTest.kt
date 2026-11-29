package com.example.joggingapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuddyShareSwitchTest {

    private val now = 1_000_000L

    private fun view(iShare: Boolean, theyShare: Boolean) = BuddyView(
        user = BuddyUser(appId = "x", buddyEnabled = true, sharing = true),
        location = BuddyLocation(51.5, -0.1, now), iShare = iShare, theyShare = theyShare)

    @Test fun `a buddy shows only when both switches are on`() {
        assertTrue(view(true, true).isLiveNow(now))
        assertFalse(view(true, false).isLiveNow(now))
        assertFalse(view(false, true).isLiveNow(now))
        assertFalse(view(false, false).isLiveNow(now))
    }

    @Test fun `tapping a switched-off buddy explains the switch`() {
        assertEquals(BuddyLocate.Outcome.REASON_SWITCH_OFF, BuddyLocate.decide(view(false, true), now))
        assertEquals(BuddyLocate.Outcome.LOCATE, BuddyLocate.decide(view(true, true), now))
    }

    @Test fun `a web link lasts one hour`() {
        assertEquals(3_600_000L, BuddyConstants.SHARE_LIFETIME_MS)
    }
}

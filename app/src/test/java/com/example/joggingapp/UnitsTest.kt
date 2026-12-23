package com.example.joggingapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnitsTest {
    private val en = stringsFor(Language.ENGLISH)

    @Test fun `miles is the default when nothing is saved or the value is unknown`() {
        assertEquals(DistanceUnit.MILES, DistanceUnit.fromCode(null))
        assertEquals(DistanceUnit.MILES, DistanceUnit.fromCode("junk"))
        assertEquals(DistanceUnit.KILOMETRES, DistanceUnit.fromCode("km"))
    }

    @Test fun `distance converts km to miles and leaves km alone`() {
        assertEquals(3.107, DistanceUnit.MILES.fromKm(5.0), 0.001)
        assertEquals(5.0, DistanceUnit.KILOMETRES.fromKm(5.0), 0.0)
    }

    @Test fun `speed converts metres per second to mph or km per h`() {
        assertEquals(22.37, DistanceUnit.MILES.speedFromMs(10.0), 0.01)
        assertEquals(36.0, DistanceUnit.KILOMETRES.speedFromMs(10.0), 0.0001)
    }

    @Test fun `labels follow the unit`() {
        assertEquals("mph", DistanceUnit.MILES.speedLabel(en))
        assertEquals("km/h", DistanceUnit.KILOMETRES.speedLabel(en))
        assertEquals("mi", DistanceUnit.MILES.distLabel(en))
    }

    @Test fun `a target typed in miles is stored in km and shown back the same`() {
        val storedKm = DistanceUnit.MILES.toKm(5f)
        assertEquals(8.047f, storedKm, 0.001f)
        assertEquals("5", DistanceUnit.MILES.amountText(storedKm))
        assertEquals("6.2", DistanceUnit.MILES.amountText(10f))
        assertEquals("10", DistanceUnit.KILOMETRES.amountText(10f))
    }

    @Test fun `target progress text uses the chosen unit`() {
        assertEquals("1.6 / 5 mi", DistanceUnit.MILES.progressText(en, 2.5f, DistanceUnit.MILES.toKm(5f)))
        assertEquals("2.5 / 10 km", DistanceUnit.KILOMETRES.progressText(en, 2.5f, 10f))
    }

    @Test fun `voice cue fires on each whole mile`() {
        val mile = DistanceUnit.MILES.metres
        assertNull(CoachCues.unitCrossed(0.0, 1500.0, mile))
        assertEquals(1, CoachCues.unitCrossed(1600.0, 1615.0, mile))
        assertEquals("1 mile. Time 9 minutes. Last mile 9 minutes.",
            CoachCues.unitCue(en, DistanceUnit.MILES, 1, 540, 540))
    }
}

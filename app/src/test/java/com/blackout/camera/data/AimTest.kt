package com.blackout.camera.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AimTest {
    @Test
    fun uprightAndSidewaysBothReadLevel() {
        assertTrue(Aim.isLevel(Aim.roll(0f, 9.81f), Aim.pitch(0f, 9.81f, 0f)))
        assertTrue(Aim.isLevel(Aim.roll(9.81f, 0f), Aim.pitch(9.81f, 0f, 0f)))
    }

    @Test
    fun tiltIsReportedInDegrees() {
        assertEquals(10f, Aim.roll(1.7035f, 9.661f), 0.1f)
        assertEquals(30f, Aim.pitch(0f, 8.496f, 4.905f), 0.1f)
    }

    @Test
    fun groundTapAtScreenCenterUsesTheTilt() {
        // Camera looking 45 degrees down from 1.5 m up: the ground in the center is 1.5 m away.
        assertEquals(1.5f, Aim.groundDistance(0f, 6.937f, 6.937f, 0f, 0f, 2000f, 1.5f)!!, 0.01f)
        // Held upright, a tap below center looks down: 100 px at focal 2000 from 1.5 m = 30 m.
        assertEquals(30f, Aim.groundDistance(0f, 9.81f, 0f, 0f, 100f, 2000f, 1.5f)!!, 0.1f)
        assertTrue(Aim.groundDistance(0f, 9.81f, 0f, 0f, -100f, 2000f, 1.5f) == null)
    }

    @Test
    fun knownHeightGivesDistance() {
        // A 1.7 m person covering 136 px at focal 2000 is 25 m away.
        assertEquals(25f, Aim.sizeDistance(0f, -68f, 0f, 68f, 2000f, 1.7f)!!, 0.1f)
    }

    @Test
    fun converterMatchesTheCheatSheet() {
        assertTrue(Aim.convert(25f) == "= 82 ft · 27 yd · 0.016 mi")
        assertTrue(Aim.convert(1000f).endsWith("0.621 mi"))
    }
}

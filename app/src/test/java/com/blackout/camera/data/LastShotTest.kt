package com.blackout.camera.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Bug: the last-shot square next to the shutter did nothing most of the time, because it only knew
 * about a picture taken since Camera was opened. Every fresh open left it empty and switched off.
 */
class LastShotTest {
    private val saved = LastShot.Shot("content://media/external/images/media/7", video = false, date = 1_000)

    @Test
    fun freshOpenStillKnowsYourLastSavedPicture() {
        assertEquals(saved, LastShot.pick(session = null, saved = saved))
    }

    @Test
    fun aPictureJustTakenWins() {
        val now = LastShot.Shot("content://media/external/video/media/9", video = true, date = 2_000)
        assertEquals(now, LastShot.pick(session = now, saved = saved))
    }

    @Test
    fun noPicturesYetMeansOpenGalleryItself() {
        assertNull(LastShot.pick(session = null, saved = null))
    }
}

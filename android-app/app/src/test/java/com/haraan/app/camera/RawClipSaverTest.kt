package com.haraan.app.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RawClipSaverTest {

    private val stamp = Regex(""" \d{4}-\d\d-\d\d \d\d-\d\d-\d\d\.mp4$""")

    private fun named(label: String, ball: String?, pitchM: Double?): String {
        val name = RawClipSaver.fileName(label, ball, pitchM, 1_766_000_000_000L)
        assertTrue(name, stamp.containsMatchIn(name))
        return name.replace(stamp, "")
    }

    @Test
    fun carriesWhatASpeedNeeds() {
        assertEquals("Raw Ball 3 tennis 16.5m", named("Ball 3", "tennis", 16.5))
    }

    @Test
    fun aSessionWithNoLengthIsAFullPitch() {
        assertEquals("Raw No ball called tennis 20.1m", named(RawClipSaver.NO_BALL, "tennis", null))
    }

    @Test
    fun aMatchClipClaimsNeither() {
        assertEquals("Raw Over 4.2", named("Over 4.2", null, null))
        assertEquals("Raw Ball", named("", null, null))
    }

    @Test
    fun nothingThatBreaksAFileName() {
        assertEquals("Raw Over 42", named("Over 4/2:", null, null))
    }
}

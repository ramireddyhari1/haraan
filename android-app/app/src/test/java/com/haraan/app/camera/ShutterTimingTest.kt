package com.haraan.app.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * With auto-exposure off, the frame duration ShutterControl sends IS the frame rate. It was a
 * constant 33.3 ms, which silently turned a 60 fps camera into 30 at night.
 */
class ShutterTimingTest {

    @Test
    fun frameDurationFollowsTheBoundRate() {
        assertEquals(16_666_666L, ShutterControl.frameDurationFor(60))
        assertEquals(33_333_333L, ShutterControl.frameDurationFor(30))
        assertEquals(8_333_333L, ShutterControl.frameDurationFor(120))
    }

    @Test
    fun nonsenseRatesFallBackTo30() {
        assertEquals(ShutterControl.DEFAULT_FRAME_DURATION_NS, ShutterControl.frameDurationFor(0))
        assertEquals(ShutterControl.DEFAULT_FRAME_DURATION_NS, ShutterControl.frameDurationFor(-5))
    }

    @Test
    fun theShutterNeverOutlastsAFrame() {
        val at60 = ShutterControl.frameDurationFor(60)
        assertTrue(ShutterControl.longestShutterNs(at60) < at60)
        // At 30 fps the old ceiling still holds.
        assertTrue(ShutterControl.longestShutterNs(ShutterControl.frameDurationFor(30)) <= ShutterControl.MAX_SHUTTER_NS)
    }
}

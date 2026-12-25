package com.haraan.app.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PinFollowTest {
    private val aspect = 9f / 16f
    private fun moved(dx: Float = 0f, dy: Float = 0f) = FrameMotion(dx, dy, 1f, 0f, inliers = 30, total = 32)
    private fun follow() = PinFollow(listOf(Point2(0.52, 0.53), Point2(0.52, 0.74)))

    @Test
    fun aBowlerWalkingAcrossDoesNotMoveTheStumps() {
        val f = follow()
        // Fits that chase him: a different answer each time.
        for (i in 0 until 40) assertNull(f.offer(moved(dx = 0.004f * i), true, 0.0, aspect, i * 100L))
        // And one that lingers, up the picture, with the phone's tilt unchanged.
        for (i in 40 until 90) assertNull(f.offer(moved(dy = -0.012f), true, 0.0, aspect, i * 100L))
    }

    @Test
    fun aNudgedTripodIsFollowedOnceItsNewPlaceHolds() {
        val f = follow()
        val m = moved(dx = 0.02f)
        assertNull(f.offer(m, true, 0.0, aspect, 0))
        assertNull(f.offer(m, true, 0.0, aspect, 500))
        assertEquals(m, f.offer(m, true, 0.0, aspect, 1_000))
        assertNull("there already", f.offer(m, true, 0.0, aspect, 1_100))
    }

    @Test
    fun aTiltGravityAlsoFeltIsFollowed() {
        val f = follow()
        val m = moved(dy = -0.012f)
        f.offer(m, true, -0.012, aspect, 0)
        assertNotNull(f.offer(m, true, -0.012, aspect, 1_000))
    }

    @Test
    fun aPhoneInAHandIsFollowedAtOnce() {
        assertNotNull(follow().offer(moved(dx = 0.01f), false, null, aspect, 0))
    }
}

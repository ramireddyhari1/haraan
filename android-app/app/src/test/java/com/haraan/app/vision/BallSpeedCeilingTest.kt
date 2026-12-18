package com.haraan.app.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A soft tennis ball cannot be bowled at 130+ km/h. Users saw such readings (2026-12-18):
 * carrying a light ball's fitted pace back to the hand multiplies any error. The readout
 * ([Flight3d.shownKmh]) never shows a speed the ball cannot reach.
 */
class BallSpeedCeilingTest {

    /** A steady-pace flight whose ground speed is [mps] m/s. */
    private fun flight(mps: Double, ball: BallDrag) = Flight3d(
        bounceX = 0.0, bounceY = 2.0, bounceMs = 1000.0,
        inVx = 0.0, inVy = -mps, inVzDown = 5.0,
        outVx = null, outVy = null, outVzUp = null,
        firstSeenMs = 400.0, lastSeenMs = 1000.0, cameraHeightM = 1.3,
        ball = ball,
    )

    @Test
    fun `a believable tennis ball shows its release speed`() {
        val f = flight(24.0, BallDrag.TENNIS) // ~86 km/h over the ground
        assertTrue("release ${f.speedKmh}", f.speedKmh <= BallDrag.TENNIS.maxKmh)
        assertEquals(f.speedKmh, f.shownKmh!!, 1e-9)
    }

    @Test
    fun `a tennis release past what anyone bowls falls back to the ground pace`() {
        val f = flight(30.0, BallDrag.TENNIS) // 108 km/h ground, release well over 120
        assertTrue("release ${f.speedKmh}", f.speedKmh > BallDrag.TENNIS.maxKmh)
        val shown = f.shownKmh
        assertNotNull(shown)
        assertEquals(f.groundKmh, shown!!, 1e-9)
        assertTrue(shown <= BallDrag.TENNIS.maxKmh)
    }

    @Test
    fun `an impossible tennis ball shows no speed at all`() {
        assertNull(flight(38.0, BallDrag.TENNIS).shownKmh) // 137 km/h over the ground
    }

    @Test
    fun `the same pace with a leather ball is a real fast bowler`() {
        val f = flight(38.0, BallDrag.LEATHER)
        assertEquals(f.speedKmh, f.shownKmh!!, 1e-9)
    }
}

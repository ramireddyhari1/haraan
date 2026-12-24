package com.haraan.app.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * When the ball reached the batter's stumps — the pin the 3D fit hangs the far end on. A few
 * tens of milliseconds of missing track there moved IMG_6056's speed from 98 to 70 km/h.
 */
class StumpsArrivalTest {
    private val aspect = 9f / 16f

    /** IMG_6056's lock: stump centres either side of 0.603, base at 0.497. */
    private val lock = WicketLock(
        anchor = WicketAnchor(Point2(0.603 - 0.00655, 0.497), Point2(0.603 + 0.00655, 0.497)),
        kind = WicketKind.STUMPS,
        source = WicketLockSource.DETECTED,
        state = WicketTrackState.CONFIRMED,
        confidence = 0.9f,
        ageFrames = 0,
        jitter = 0.001f,
        heldFrames = 30,
        aspect = aspect,
        subPixel = true,
    )

    private fun s(ms: Long, x: Double, y: Double) = BallSighting(ms, x.toFloat(), y.toFloat(), 1f, 10)

    @Test
    fun aYorkerLostBesideTheStumpsStillArrives() {
        // IMG_6056 under simulated floodlight flicker: lost at 1900 ms, level with the stumps, a hair wide.
        val run = listOf(s(1875, 0.587, 0.478), s(1884, 0.587, 0.480), s(1892, 0.588, 0.482), s(1900, 0.588, 0.484))
        val at = FlightMetrics.reachedStumps(run, lock, aspect)
        assertNotNull("lost a hair wide of the stumps, still closing: must count as arriving", at)
        // Daylight saw it get there at 1934 ms; the carry must land in that neighbourhood, not far past.
        assertEquals(1934.0, at!!, 40.0)
    }

    @Test
    fun theYorkerAt120FpsReadsItsSpeedOverTheLast100Ms() {
        // IMG_6056 at 120 fps under flicker: twelve points, the last four only 25 ms apart in all.
        val run = listOf(
            s(1767, 0.577, 0.452), s(1825, 0.583, 0.467), s(1834, 0.584, 0.469), s(1842, 0.586, 0.471),
            s(1850, 0.586, 0.473), s(1859, 0.587, 0.474), s(1867, 0.587, 0.476), s(1875, 0.587, 0.478),
            s(1884, 0.587, 0.480), s(1892, 0.588, 0.482), s(1900, 0.588, 0.484),
        )
        val at = FlightMetrics.reachedStumps(run, lock, aspect)
        assertNotNull(at)
        assertEquals(1934.0, at!!, 40.0)
    }

    @Test
    fun theSameYorkerAt30FpsStillArrives() {
        // IMG_6056 at 30 fps, picture 25 % darker: the last four points, every 33 ms.
        val run = listOf(s(1767, 0.579, 0.452), s(1834, 0.585, 0.469), s(1867, 0.588, 0.477), s(1900, 0.588, 0.484))
        val at = FlightMetrics.reachedStumps(run, lock, aspect)
        assertNotNull("at 30 fps the line through the tail is already inside; the ball is not — still arriving", at)
        assertEquals(1934.0, at!!, 40.0)
    }

    @Test
    fun aBallLevelWithTheStumpsButMovingAwayDoesNotArrive() {
        // Every point outside the outline (wider than 0.0144 from 0.603), drifting further out.
        val run = listOf(s(1875, 0.586, 0.478), s(1884, 0.585, 0.480), s(1892, 0.584, 0.482), s(1900, 0.583, 0.484))
        assertNull(FlightMetrics.reachedStumps(run, lock, aspect))
    }

    @Test
    fun aBallPassingWellWideDoesNotArrive() {
        val run = listOf(s(1875, 0.540, 0.478), s(1884, 0.541, 0.480), s(1892, 0.542, 0.482), s(1900, 0.543, 0.484))
        assertNull(FlightMetrics.reachedStumps(run, lock, aspect))
    }

    @Test
    fun aBallSeenInsideTheOutlineIsTakenAsBefore() {
        val run = listOf(s(1909, 0.589, 0.486), s(1917, 0.589, 0.488), s(1925, 0.589, 0.490), s(1934, 0.590, 0.491))
        assertEquals(1934.0, FlightMetrics.reachedStumps(run, lock, aspect)!!, 0.01)
    }

    /** net08: lowest just under the stumps' foot, 1.1 spans to the side, then hit back up by the bat. */
    @Test
    fun aBallLowerThanTheStumpsFootIsStillInFrontOfThem() {
        val run = listOf(s(1880, 0.5895, 0.489), s(1897, 0.590, 0.493), s(1914, 0.5905, 0.495), s(1934, 0.591, 0.4976))
        assertNull(FlightMetrics.reachedStumps(run, lock, aspect))
    }
}

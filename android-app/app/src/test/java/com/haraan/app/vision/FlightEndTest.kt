package com.haraan.app.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The call that puts a delivery's numbers on screen a second after the ball, instead of
 * whenever the scorer taps. Calling too early truncates the flight the metrics are measured
 * from, so the refusals matter as much as the calls.
 */
class FlightEndTest {

    private val aspect = 16f / 9f

    /** Behind the arm: up the picture from [fromY] to [toY], 33 ms a frame. */
    private fun flight(
        count: Int = 10,
        fromY: Double = 0.80,
        toY: Double = 0.40,
        x: Double = 0.5,
        stepMs: Long = 33L,
    ): List<BallSighting> = (0 until count).map { i ->
        val t = if (count == 1) 0.0 else i.toDouble() / (count - 1)
        BallSighting(
            timestampMs = i * stepMs,
            x = x.toFloat(),
            y = (fromY + (toY - fromY) * t).toFloat(),
            trackingConfidence = 0.8f,
            areaPx = 40,
        )
    }

    private fun lock(baseY: Double = 0.30, span: Double = 0.06): WicketLock {
        val tracker = WicketTracker()
        tracker.lockManually(
            baseLeft = Point2(0.5 - span / 2, baseY),
            baseRight = Point2(0.5 + span / 2, baseY),
            frameAspect = aspect,
        )
        return tracker.lock()!!
    }

    @Test
    fun `nothing tracked is never done`() {
        assertNull(FlightEnd.check(emptyList(), 5_000L, aspect))
    }

    @Test
    fun `a ball still being seen is not done`() {
        val track = flight()
        assertNull(FlightEnd.check(track, track.last().timestampMs + 33L, aspect))
    }

    @Test
    fun `a real flight that goes quiet is done`() {
        val track = flight()
        val at = track.last().timestampMs + FlightEnd.QUIET_MS
        assertEquals(FlightEnd.Reason.BALL_GONE, FlightEnd.check(track, at, aspect))
    }

    @Test
    fun `one dropped frame mid-flight does not end it`() {
        val track = flight()
        assertNull(FlightEnd.check(track, track.last().timestampMs + 100L, aspect))
    }

    @Test
    fun `too few sightings is not a delivery`() {
        val track = flight(count = FlightEnd.MIN_FLIGHT_POINTS - 1)
        assertNull(FlightEnd.check(track, track.last().timestampMs + 2_000L, aspect))
    }

    @Test
    fun `something that barely moved is not a delivery`() {
        val track = flight(fromY = 0.50, toY = 0.52)
        assertNull(FlightEnd.check(track, track.last().timestampMs + 2_000L, aspect))
    }

    @Test
    fun `last seen at the stumps ends sooner`() {
        val wicket = lock(baseY = 0.30)
        val track = flight(toY = 0.31)
        val at = track.last().timestampMs + FlightEnd.AT_WICKET_QUIET_MS
        assertEquals(FlightEnd.Reason.AT_WICKET, FlightEnd.check(track, at, aspect, wicket))
    }

    @Test
    fun `stopped short of the stumps waits the full quiet gap`() {
        val wicket = lock(baseY = 0.30)
        val track = flight(toY = 0.50)
        val at = track.last().timestampMs + FlightEnd.AT_WICKET_QUIET_MS
        assertNull(FlightEnd.check(track, at, aspect, wicket))
    }

    @Test
    fun `a run that outlasts any delivery is called`() {
        val track = flight(count = 60, stepMs = 33L)
        assertEquals(
            FlightEnd.Reason.TOO_LONG,
            FlightEnd.check(track, track.last().timestampMs + 1L, aspect),
        )
    }

    @Test
    fun `only the latest run counts`() {
        // An old flight, a long gap, then two sightings of something new: the new run is
        // too short to be a delivery, so the old one must not be re-called.
        val old = flight()
        val fresh = flight(count = 2).map { it.copy(timestampMs = it.timestampMs + 5_000L) }
        assertNull(FlightEnd.check(old + fresh, fresh.last().timestampMs + 2_000L, aspect))
    }

    // ---- towards the stumps ----------------------------------------------------------------

    @Test
    fun `a ball bowled at the stumps travels towards them`() {
        // Behind the arm: up the picture from 0.80 to 0.40, wicket base at 0.30.
        assertTrue(FlightEnd.travelsToward(flight(), lock(baseY = 0.30), aspect))
    }

    @Test
    fun `filmed from behind the batter a ball coming down the picture travels towards them`() {
        assertTrue(FlightEnd.travelsToward(flight(fromY = 0.45, toY = 0.75), lock(baseY = 0.85), aspect))
    }

    /** The screenshot: something rising at the far end, away from the striker's stumps. */
    @Test
    fun `something moving away from the stumps is not a delivery`() {
        assertFalse(FlightEnd.travelsToward(flight(fromY = 0.55, toY = 0.38), lock(baseY = 0.85), aspect))
    }

    @Test
    fun `a throw across the pitch is not a delivery`() {
        val across = (0 until 10).map { i ->
            BallSighting(timestampMs = i * 33L, x = 0.2f + i * 0.06f, y = 0.5f, trackingConfidence = 0.8f, areaPx = 40)
        }
        assertFalse(FlightEnd.travelsToward(across, lock(baseY = 0.85), aspect))
    }

    @Test
    fun `a ball the bat sends back is still a delivery before it`() {
        val inbound = flight(fromY = 0.45, toY = 0.75)
        val back = flight(fromY = 0.75, toY = 0.50).map { it.copy(timestampMs = it.timestampMs + 2_000L) }
        assertTrue(FlightEnd.travelsToward(inbound + back, lock(baseY = 0.85), aspect))
    }

    /** One unbroken run: in from the hand to [meet], then away to [end]. */
    private fun hit(meet: Pair<Double, Double>, end: Pair<Double, Double>): List<BallSighting> {
        val hand = 0.30 to 0.30
        val legs = (0..20).map { hand to meet to it / 20.0 } + (1..20).map { meet to end to it / 20.0 }
        return legs.mapIndexed { i, (leg, t) ->
            val (a, b) = leg
            BallSighting(i * 16L, (a.first + (b.first - a.first) * t).toFloat(), (a.second + (b.second - a.second) * t).toFloat(), 0.8f, 20)
        }
    }

    /** net06, net08: the bat sends it as far from the stumps as the hand was, all in one track. */
    @Test
    fun `a ball hit away in one unbroken track is a delivery`() {
        val far = lock(baseY = 0.50, span = 0.0135)
        assertTrue(FlightEnd.travelsToward(hit(0.51 to 0.50, 0.89 to 0.30), far, aspect))
        assertTrue(FlightEnd.travelsToward(hit(0.51 to 0.50, 0.30 to 0.32), far, aspect))
    }

    @Test
    fun `out and back without coming near the stumps is not a delivery`() {
        assertFalse(FlightEnd.travelsToward(hit(0.38 to 0.36, 0.25 to 0.20), lock(baseY = 0.50, span = 0.0135), aspect))
    }

    @Test
    fun `something leaving the stumps is not a delivery`() {
        val far = lock(baseY = 0.50, span = 0.0135)
        val leaving = hit(0.51 to 0.50, 0.89 to 0.30).drop(20).mapIndexed { i, s -> s.copy(timestampMs = i * 16L) }
        assertFalse(FlightEnd.travelsToward(leaving, far, aspect))
    }
}

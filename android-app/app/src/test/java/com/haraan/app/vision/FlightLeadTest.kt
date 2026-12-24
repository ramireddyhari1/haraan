package com.haraan.app.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The start of the flight followed back through what the detector saw, and nothing else joined on. */
class FlightLeadTest {
    private val aspect = 9f / 16f

    /** A lob across the picture at 30 fps: up from the left, over, and down to the right. */
    private fun ball(f: Int): Point2 = Point2(0.10 + 0.018 * f, 0.30 - 0.010 * f + 0.0005 * f * f)
    private fun ms(f: Int) = f * 33L
    private fun seen(from: Int, to: Int) = (from..to).map { f -> ball(f).let { BallSighting(ms(f), it.x.toFloat(), it.y.toFloat(), 1f, 40) } }
    private fun cand(p: Point2) = WholeFlightFit.Cand(p.x, p.y, 40)

    @Test
    fun followsTheBallBackThroughClutterAndAMissedFrame() {
        val frames = (0..11).map { f ->
            val specks = listOf(cand(Point2(0.8, 0.5)), cand(Point2(0.2, 0.7)))
            WholeFlightFit.FrameCands(ms(f), if (f == 6) specks else specks + cand(ball(f)))
        }
        val lead = FlightLead.before(seen(12, 25), frames, aspect)
        assertEquals(11, lead.size)
        assertEquals(0L, lead.first().timestampMs)
        lead.forEach { s ->
            val p = ball((s.timestampMs / 33).toInt())
            assertEquals(p.x, s.x.toDouble(), 1e-4)
            assertEquals(p.y, s.y.toDouble(), 1e-4)
        }
    }

    @Test
    fun stopsAtTheHand() {
        // Before frame 8 the ball is in a hand that swings up from below, off the flight's curve.
        val frames = (0..11).map { f ->
            WholeFlightFit.FrameCands(ms(f), listOf(cand(if (f >= 8) ball(f) else ball(8).let { Point2(it.x + 0.01 * (8 - f), it.y + 0.05 * (8 - f)) })))
        }
        val lead = FlightLead.before(seen(12, 25), frames, aspect)
        assertEquals(listOf(8, 9, 10, 11).map(::ms), lead.map { it.timestampMs })
    }

    @Test
    fun nothingBeforeItMeansNothingAdded() {
        val frames = (0..11).map { WholeFlightFit.FrameCands(ms(it), listOf(cand(Point2(0.9, 0.9)))) }
        assertTrue(FlightLead.before(seen(12, 25), frames, aspect).isEmpty())
    }
}

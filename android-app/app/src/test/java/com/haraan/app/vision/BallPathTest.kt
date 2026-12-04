package com.haraan.app.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The geometry three callers share, so they cannot quietly disagree about a delivery.
 */
class BallPathTest {

    private val aspect = 16f / 9f

    private fun flat(vararg pairs: Pair<Double, Double>) =
        pairs.map { BallPath.Flat(it.first, it.second) }

    @Test
    fun `a line is fitted through points on a line with no residual`() {
        val line = BallPath.fitLine(flat(0.1 to 0.1, 0.2 to 0.2, 0.3 to 0.3, 0.4 to 0.4))!!
        assertEquals(0.0, line.residual, 1e-9)
        assertEquals(1.0, abs(line.dirX * line.dirY) * 2, 1e-6)
    }

    /**
     * The whole reason the fit is total least squares rather than the ordinary kind. A ball
     * bowled from behind the arm travels almost straight up the picture, which is the exact
     * case where fitting y against x divides by nothing.
     */
    @Test
    fun `a vertical path is fitted exactly`() {
        val line = BallPath.fitLine(flat(0.5 to 0.9, 0.5 to 0.7, 0.5 to 0.5, 0.5 to 0.3))!!
        assertEquals(0.0, line.residual, 1e-9)
        assertEquals(0.0, abs(line.dirX), 1e-6)
        assertEquals(1.0, abs(line.dirY), 1e-6)
    }

    @Test
    fun `the direction points the way the points travel`() {
        val up = BallPath.fitLine(flat(0.5 to 0.9, 0.5 to 0.6, 0.5 to 0.3))!!
        val down = BallPath.fitLine(flat(0.5 to 0.3, 0.5 to 0.6, 0.5 to 0.9))!!
        assertTrue(up.dirY < 0)
        assertTrue(down.dirY > 0)
    }

    @Test
    fun `a scattered set reports its own residual`() {
        val line = BallPath.fitLine(flat(0.1 to 0.10, 0.2 to 0.22, 0.3 to 0.28, 0.4 to 0.41))!!
        assertTrue(line.residual > 0.0)
        assertTrue(line.residual < 0.02)
    }

    @Test
    fun `too few points is refused`() {
        assertNull(BallPath.fitLine(flat(0.1 to 0.1, 0.2 to 0.2)))
    }

    // ---- the bounce ---------------------------------------------------------------------

    private fun sighting(i: Int, x: Float, y: Float) = BallSighting(i * 33L, x, y, 0.8f, 40)

    @Test
    fun `a bounce is found where the ball stops falling and starts rising`() {
        // y grows downward: the ball falls to 0.8 and comes back up.
        val ys = listOf(0.40f, 0.55f, 0.68f, 0.76f, 0.80f, 0.74f, 0.64f, 0.52f, 0.40f)
        val run = ys.mapIndexed { i, y -> sighting(i, 0.5f + i * 0.005f, y) }

        val at = BallPath.bounceIndex(run, aspect)
        assertNotNull(at)
        assertEquals(4, at)
    }

    @Test
    fun `a full toss has no bounce`() {
        val run = (0 until 10).map { sighting(it, 0.5f, 0.8f - it * 0.05f) }
        assertNull(BallPath.bounceIndex(run, aspect))
    }

    @Test
    fun `a wobble in the detections is not a bounce`() {
        // Falling throughout, with one frame a hair out of line.
        val ys = listOf(0.30f, 0.40f, 0.50f, 0.599f, 0.70f, 0.80f, 0.90f)
        val run = ys.mapIndexed { i, y -> sighting(i, 0.5f, y) }
        assertNull(BallPath.bounceIndex(run, aspect))
    }

    @Test
    fun `a short track cannot show a bounce`() {
        val run = (0 until 3).map { sighting(it, 0.5f, 0.5f) }
        assertNull(BallPath.bounceIndex(run, aspect))
    }

    // ---- the hand is not a bounce (user's net clip, 19 Nov 2026) --------------------------

    private val portrait = 9f / 16f

    /** The far stumps as that clip had them: feet at y 0.527, outer stumps 0.46..0.48 across. */
    private val farStumps = WicketAnchor(Point2(0.460, 0.527), Point2(0.480, 0.527))

    /**
     * The clip's track: the arm swinging down to the release at (0.36, 0.43), the tennis ball
     * going up out of the hand to 0.38, then down to the batter at 0.484 — never on the
     * ground before the stumps (a full toss into the batter).
     */
    private fun armThenBall(): List<BallSighting> {
        val arm = (0..5).map { k -> 0.18f + k * 0.036f to 0.31f + k * 0.024f }
        val up = listOf(0.375f to 0.405f, 0.39f to 0.385f, 0.40f to 0.38f)
        val down = (1..8).map { k -> 0.40f + k * 0.0025f to 0.38f + k * 0.013f }
        return (arm + up + down).mapIndexed { i, (x, y) -> sighting(i, x, y) }
    }

    @Test
    fun `without stumps the hand still reads as a bounce, as it did`() {
        assertEquals(5, BallPath.bounceIndex(armThenBall(), portrait))
    }

    @Test
    fun `with the stumps a turn up in the air is not a bounce`() {
        val ground = BallPath.groundLine(farStumps, portrait)!!
        assertTrue("ground line just above the stumps' feet", ground.line in 0.50..0.527)
        assertNull(BallPath.bounceIndex(armThenBall(), portrait, ground))
    }

    @Test
    fun `the flight starts where the ball left the hand`() {
        val run = armThenBall()
        val ground = BallPath.groundLine(farStumps, portrait)
        val flight = BallPath.fromRelease(run, portrait, ground)
        assertEquals(run.size - 5, flight.size)
        assertEquals(run[5], flight.first())
    }

    @Test
    fun `a real bounce below the stumps' feet is kept, and nothing is cut`() {
        // Down from the hand to the pitch at 0.56 (nearer the lens than the stumps), up to the batter.
        val ys = listOf(0.30f, 0.36f, 0.42f, 0.48f, 0.53f, 0.56f, 0.545f, 0.53f, 0.515f)
        val run = ys.mapIndexed { i, y -> sighting(i, 0.40f + i * 0.008f, y) }
        val ground = BallPath.groundLine(farStumps, portrait)
        assertEquals(5, BallPath.bounceIndex(run, portrait, ground))
        assertEquals(run, BallPath.fromRelease(run, portrait, ground))
    }

    @Test
    fun `a turn near the stumps at the end of the track is not the hand`() {
        // The bench's img6056 at 30 fps: down to the stumps' feet, then on to the bat.
        val pts = listOf(
            0.363f to 0.260f, 0.410f to 0.289f, 0.445f to 0.313f, 0.471f to 0.332f, 0.492f to 0.348f,
            0.523f to 0.374f, 0.534f to 0.386f, 0.543f to 0.397f, 0.551f to 0.407f, 0.559f to 0.417f,
            0.564f to 0.427f, 0.569f to 0.435f, 0.574f to 0.445f, 0.579f to 0.452f, 0.585f to 0.469f,
            0.587f to 0.477f, 0.588f to 0.484f, 0.591f to 0.491f, 0.614f to 0.465f, 0.617f to 0.485f,
        )
        val run = pts.mapIndexed { i, (x, y) -> sighting(i, x, y) }
        val stumps = WicketAnchor(Point2(0.575, 0.505), Point2(0.595, 0.505))
        assertEquals(run, BallPath.fromRelease(run, portrait, BallPath.groundLine(stumps, portrait)))
    }

    @Test
    fun `a turn up in the air after the bounce does not cut the flight`() {
        // Bounce at 0.56, then up into the bat at 0.50 and a deflection dropping and lifting again.
        val ys = listOf(0.30f, 0.38f, 0.46f, 0.53f, 0.56f, 0.53f, 0.50f, 0.505f, 0.512f, 0.49f, 0.47f)
        val run = ys.mapIndexed { i, y -> sighting(i, 0.40f + i * 0.008f, y) }
        assertEquals(run, BallPath.fromRelease(run, portrait, BallPath.groundLine(farStumps, portrait)))
    }

    // ---- angles -------------------------------------------------------------------------

    @Test
    fun `the angle between two paths is measured in the corrected space`() {
        val a = BallPath.fitLine(flat(0.0 to 0.0, 0.1 to 0.0, 0.2 to 0.0))!!
        val b = BallPath.fitLine(flat(0.0 to 0.0, 0.0 to 0.1, 0.0 to 0.2))!!
        assertEquals(90.0, BallPath.angleBetween(a, b), 1e-6)
    }

    @Test
    fun `the signed angle tells the two ways of turning apart`() {
        val into = BallPath.fitLine(flat(0.5 to 0.9, 0.5 to 0.7, 0.5 to 0.5))!!
        val leg = BallPath.fitLine(flat(0.5 to 0.5, 0.55 to 0.3, 0.60 to 0.1))!!
        val off = BallPath.fitLine(flat(0.5 to 0.5, 0.45 to 0.3, 0.40 to 0.1))!!

        assertTrue(BallPath.signedAngleBetween(into, leg) * BallPath.signedAngleBetween(into, off) < 0)
    }

    @Test
    fun `flattening and unflattening a point is a round trip`() {
        val point = Point2(0.37, 0.62)
        val back = BallPath.unflatten(BallPath.flatten(point, aspect), aspect)
        assertEquals(point.x, back.x, 1e-12)
        assertEquals(point.y, back.y, 1e-12)
    }
}

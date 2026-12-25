package com.haraan.app.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class WholeFlightFitTest {

    private val aspect = 720f / 1280f

    /** Batter's stumps at the top of the picture, as from behind the bowler. */
    private fun lock(): WicketLock {
        val tracker = WicketTracker()
        tracker.lockManually(baseLeft = Point2(0.49, 0.30), baseRight = Point2(0.51, 0.30), frameAspect = aspect)
        return tracker.lock()!!
    }

    /** A delivery's picture path: from near the bowler (y 0.70) up to the stumps (y 0.30) in [durMs], a little bend. */
    private fun ballAt(tMs: Double, durMs: Double = 600.0): Pair<Double, Double> {
        val s = tMs / durMs
        return (0.40 + 0.10 * s + 0.02 * s * s) to (0.70 - 0.55 * s + 0.15 * s * s)
    }

    private fun frames(
        fps: Int,
        durMs: Double = 600.0,
        missEvery: Int = 0,
        junkPerFrame: Int = 0,
        noiseFw: Double = 0.0,
        seed: Int = 1,
    ): List<WholeFlightFit.FrameCands> {
        val r = Random(seed)
        val dt = 1000.0 / fps
        val out = ArrayList<WholeFlightFit.FrameCands>()
        var t = -200.0
        var i = 0
        while (t <= durMs + 200) {
            val cands = ArrayList<WholeFlightFit.Cand>()
            if (t in 0.0..durMs && (missEvery == 0 || i % missEvery != missEvery - 1)) {
                val (x, y) = ballAt(t, durMs)
                fun jitter() = if (noiseFw > 0) r.nextDouble(-noiseFw, noiseFw) else 0.0
                cands += WholeFlightFit.Cand(x + jitter(), y + jitter(), 6)
            }
            repeat(junkPerFrame) { cands += WholeFlightFit.Cand(r.nextDouble(0.05, 0.95), r.nextDouble(0.1, 0.95), 10) }
            cands.shuffle(r)
            out += WholeFlightFit.FrameCands(1000L + t.toLong(), cands)
            t += dt
            i++
        }
        return out
    }

    private fun onBall(s: BallSighting, durMs: Double = 600.0): Boolean {
        val (x, y) = ballAt((s.timestampMs - 1000).toDouble(), durMs)
        return abs(s.x - x) < 0.01 && abs(s.y - y) < 0.01
    }

    private fun sighting(f: WholeFlightFit.FrameCands, c: WholeFlightFit.Cand) = BallSighting(f.ms, c.x.toFloat(), c.y.toFloat(), 0.9f, c.areaPx)

    @Test
    fun `a clean flight is kept as the tracker called it`() {
        val fr = frames(60)
        val called = fr.filter { it.cands.isNotEmpty() }.map { sighting(it, it.cands[0]) }
        val p = WholeFlightFit.pick(fr, called, lock(), aspect)
        assertFalse(p.replaced)
        assertEquals(called, p.track)
    }

    @Test
    fun `a track broken by missed frames is joined and its start recovered`() {
        val fr = frames(60, missEvery = 4, junkPerFrame = 2, noiseFw = 0.001)
        // The tracker held only the second half.
        val ball = fr.flatMap { f -> f.cands.filter { c -> onBall(sighting(f, c)) }.map { sighting(f, it) } }
        val called = ball.drop(ball.size / 2)
        val p = WholeFlightFit.pick(fr, called, lock(), aspect)
        assertTrue(p.replaced)
        assertTrue("all on the ball", p.track.all { onBall(it) })
        assertTrue("most of the flight: ${p.track.size} of ${ball.size}", p.track.size >= ball.size - 2)
    }

    @Test
    fun `junk the tracker called is swapped for the real flight`() {
        val fr = frames(120, junkPerFrame = 3, noiseFw = 0.001, seed = 7).toMutableList()
        // A hand near the bowler's end drifting sideways, called as the delivery.
        val junk = (0 until 8).map { k -> BallSighting(800L + k * 8, 0.20f + k * 0.01f, 0.80f, 0.9f, 20) }
        val called = junk
        val p = WholeFlightFit.pick(fr, called, lock(), aspect)
        assertTrue(p.replaced)
        assertTrue(p.track.all { onBall(it) })
        assertTrue(p.track.size > 50)
    }

    @Test
    fun `thirty frames a second with noise still holds the flight`() {
        val fr = frames(30, durMs = 700.0, junkPerFrame = 2, noiseFw = 0.002, seed = 3)
        val ball = fr.flatMap { f -> f.cands.filter { c -> onBall(sighting(f, c), 700.0) }.map { sighting(f, it) } }
        val called = ball.take(5)
        val p = WholeFlightFit.pick(fr, called, lock(), aspect)
        assertTrue(p.track.all { onBall(it, 700.0) })
        assertTrue("${p.track.size} of ${ball.size}", p.track.size >= ball.size - 1)
    }

    @Test
    fun `nothing heading for the stumps is never swapped in`() {
        // Only junk: random points and a sideways walker.
        val r = Random(5)
        val fr = (0 until 60).map { i ->
            WholeFlightFit.FrameCands(1000L + i * 16, listOf(WholeFlightFit.Cand(0.1 + i * 0.01, 0.85, 30), WholeFlightFit.Cand(r.nextDouble(), r.nextDouble(), 5)))
        }
        val called = fr.take(10).map { sighting(it, it.cands[0]) }
        val p = WholeFlightFit.pick(fr, called, lock(), aspect)
        assertFalse(p.replaced)
    }

    @Test
    fun `quadratic prediction is exact on a parabola`() {
        val ts = doubleArrayOf(0.0, 0.01, 0.02, 0.03, 0.04)
        val vs = DoubleArray(5) { 1.0 + 2.0 * ts[it] - 3.0 * ts[it] * ts[it] }
        assertEquals(1.0 + 2.0 * 0.06 - 3.0 * 0.0036, WholeFlightFit.predict(ts, vs, 0.06), 1e-9)
    }

    // ---- off the pitch (turf ball 2, 2026-12-25) ------------------------------------------

    /** Down the picture to a bounce at 500 ms, a frame or two lost there, then [after]. */
    private fun bouncing(after: (Double) -> Pair<Double, Double>?): Pair<List<WholeFlightFit.FrameCands>, List<BallSighting>> {
        val fr = (0 until 45).map { i ->
            val t = i * 1000.0 / 60
            val p = when {
                t <= 470 -> (0.55 - 0.00002 * t) to (0.35 + 0.0005 * t)
                t < 510 -> null
                else -> after(t)
            }
            WholeFlightFit.FrameCands(1000L + t.toLong(), listOfNotNull(p?.let { WholeFlightFit.Cand(it.first, it.second, 5) }))
        }
        return fr to fr.filter { it.ms < 1480 && it.cands.isNotEmpty() }.map { sighting(it, it.cands[0]) }
    }

    private fun farLock() = WicketTracker().apply {
        lockManually(baseLeft = Point2(0.58, 0.545), baseRight = Point2(0.60, 0.545), frameAspect = aspect)
    }.lock()!!

    @Test
    fun `the climb off the pitch is kept with the flight`() {
        val (fr, called) = bouncing { t -> (0.55 - 0.00002 * t) to (0.60 - 0.00028 * (t - 500)) }
        val off = WholeFlightFit.offThePitch(called, fr, farLock(), aspect)
        assertTrue("only ${off.size}", off.size >= 8)
        assertTrue(off.zipWithNext().all { (a, b) -> b.y < a.y })
        assertTrue(off.first().timestampMs > called.last().timestampMs)
    }

    @Test
    fun `what is not a ball coming up is left out`() {
        // A batter's feet beside it, something still going down, something leaping up.
        for (after in listOf<(Double) -> Pair<Double, Double>?>(
            { t -> (0.62 + 0.0001 * (t - 500)) to 0.59 - 0.0002 * (t - 500) },
            { t -> 0.54 to 0.60 + 0.0003 * (t - 500) },
            { t -> 0.54 to 0.58 - 0.002 * (t - 500) },
            { null },
        )) {
            val (fr, called) = bouncing(after)
            assertEquals(emptyList<BallSighting>(), WholeFlightFit.offThePitch(called, fr, farLock(), aspect))
        }
    }

    // ---- a ball nobody called (night clips, 2026-12-26) -----------------------------------

    /** The hand above the stumps, down to the pitch in 300 ms at 60 fps, then [quietMs] of nothing; an arm beside it. */
    private fun uncalled(quietMs: Long = 400, area: (Int) -> Int = { 40 - it * 2 }): List<WholeFlightFit.FrameCands> =
        (0..(18 + (quietMs / 17).toInt())).map { i ->
            val c = ArrayList<WholeFlightFit.Cand>()
            if (i <= 18) c += WholeFlightFit.Cand(0.56 + i * 0.001, 0.40 + i * 0.006 + i * i * 0.0001, area(i).coerceAtLeast(3))
            if (i < 12) c += WholeFlightFit.Cand(0.30 + i * 0.004, 0.60 - i * 0.012, 60)
            WholeFlightFit.FrameCands(1000L + i * 17, c)
        }

    private fun look(fr: List<WholeFlightFit.FrameCands>, known: (List<BallSighting>) -> Boolean = { false }) =
        WholeFlightFit.find(fr, farLock(), aspect, fr.last().ms, known)

    @Test
    fun `a ball the tracker never followed is found, and the arm beside it is not`() {
        val t = look(uncalled())!!
        assertTrue("only ${t.size}", t.size >= 15)
        assertTrue(t.all { it.x > 0.5f })
    }

    @Test
    fun `it is not found while still in the air, nor a second time`() {
        assertEquals(null, look(uncalled(quietMs = 60)))
        assertEquals(null, look(uncalled()) { true })
    }

    @Test
    fun `something jerky that does not get smaller is not a ball`() {
        val t = look(uncalled())!!
        assertTrue(WholeFlightFit.ballLike(t, farLock(), aspect))
        val head = t.mapIndexed { i, p -> p.copy(y = p.y + (if (i % 2 == 0) 0.0009f else -0.0009f), areaPx = 20) }
        assertFalse(WholeFlightFit.ballLike(head, farLock(), aspect))
        assertFalse("too short", WholeFlightFit.ballLike(t.take(6), farLock(), aspect))
        assertFalse("going up", WholeFlightFit.ballLike(t.mapIndexed { i, p -> p.copy(y = t[t.lastIndex - i].y) }, farLock(), aspect))
    }

    /** As the phone read it: the arm's six points, then the ball. */
    @Test
    fun `the arm in front of the ball is cut off, and a ball alone is left whole`() {
        val arm = listOf(0.305f to 0.402f, 0.320f to 0.402f, 0.341f to 0.415f, 0.373f to 0.427f, 0.429f to 0.488f, 0.439f to 0.390f)
        val ball = listOf(0.404f, 0.416f, 0.431f, 0.440f, 0.449f, 0.460f, 0.466f, 0.472f, 0.491f, 0.498f, 0.503f, 0.507f, 0.513f).map { 0.522f to it }
        val all = (arm + ball).mapIndexed { i, (x, y) -> BallSighting(i * 17L, x, y, 1f, 20) }
        assertEquals(all.drop(arm.size), WholeFlightFit.withoutArm(all, aspect))
        assertEquals(all.drop(arm.size), WholeFlightFit.withoutArm(all.drop(arm.size), aspect))
        // A few frames lost on the way is not a jump: the pace is the same.
        val gap = all.drop(arm.size).filterIndexed { i, _ -> i !in 2..4 }
        assertEquals(gap, WholeFlightFit.withoutArm(gap, aspect))
    }
}

package com.haraan.app.vision

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The batter's stumps kept while a batter hides them, and dropped when the phone moves. */
class SteadyWicketTest {
    private val aspect = 9f / 16f

    private fun lock(x: Double = 0.60) = WicketLock(
        anchor = WicketAnchor(Point2(x - 0.0068, 0.50), Point2(x + 0.0068, 0.50)),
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

    private val near = BowlersEnd(Point2(0.42, 0.77), 0.087)

    /** Two seconds of clear view, ten a second. Returns the clock after. */
    private fun setUp(s: SteadyWicket): Long {
        var t = 0L
        repeat(20) { s.add(lock(), t, near); t += 100 }
        return t
    }

    @Test
    fun keptWhileTheBatterHidesThemAndTheBowlersStumpsStay() {
        val s = SteadyWicket()
        var t = setUp(s)
        // Thirty seconds hidden: no lock at all, the bowler's stumps seen where they were.
        repeat(300) { s.add(null, t, near); t += 100 }
        assertNotNull("forgotten while only hidden", s.value())
    }

    @Test
    fun forgottenWhenNothingAtAllIsSeen() {
        val s = SteadyWicket()
        var t = setUp(s)
        // Pointed at the pavilion: neither set in view.
        repeat(120) { s.add(null, t, null); t += 100 }
        assertNull(s.value())
    }

    /** Never having seen the bowler's set must not mean "never forget". */
    @Test
    fun forgottenWhenTheBowlersStumpsWereNeverSeen() {
        val s = SteadyWicket()
        var t = 0L
        repeat(20) { s.add(lock(), t, null); t += 100 }
        repeat(120) { s.add(null, t, null); t += 100 }
        assertNull(s.value())
    }

    @Test
    fun droppedAtOnceWhenTheBowlersStumpsMove() {
        val s = SteadyWicket()
        var t = setUp(s)
        val moved = BowlersEnd(Point2(0.52, 0.74), 0.087)
        repeat(SteadyWicket.NEAR_MOVED_SIGHTINGS) { s.add(null, t, moved); t += 100 }
        assertNull("the phone moved; the held place is wrong now", s.value())
        org.junit.Assert.assertEquals(1, s.moves)
    }

    @Test
    fun aLegAcrossTheBowlersStumpsIsNotAMove() {
        val s = SteadyWicket()
        var t = setUp(s)
        val leg = BowlersEnd(Point2(0.47, 0.79), 0.12)
        repeat(SteadyWicket.NEAR_MOVED_SIGHTINGS - 1) { s.add(null, t, leg); t += 100 }
        s.add(null, t, near)
        t += 100
        repeat(SteadyWicket.NEAR_MOVED_SIGHTINGS - 1) { s.add(null, t, leg); t += 100 }
        assertNotNull(s.value())
    }

    /** net06, net09, net10: seen in the right place for a few checks, then the batter covers them. */
    @Test
    fun aBriefSightingIsRememberedForSearchingButNotForMeasuring() {
        val s = SteadyWicket()
        var t = 0L
        fun step(l: WicketLock?, n: BowlersEnd?) { s.add(l, t, n); s.addFirst(l, t, n); t += 100 }
        repeat(3) { step(lock().copy(heldFrames = it + 1), near) }
        repeat(100) { step(null, near) }
        assertNull("too brief to measure from", s.value())
        val early = s.early()
        assertNotNull(early)
        val cam = CameraIntrinsics(1.4, "test", assumed = true)
        assertNull(com.haraan.app.camera.deliveryCorridor(early, cam, 720, aspect))
        assertNotNull(com.haraan.app.camera.deliveryCorridor(early, cam, 720, aspect, minHeldFrames = 0))
        // The phone moves: the remembered place is wrong and goes.
        repeat(SteadyWicket.NEAR_MOVED_SIGHTINGS) { step(null, BowlersEnd(Point2(0.52, 0.74), 0.087)) }
        assertNull(s.early())
    }

    @Test
    fun onlyALockTheBowlersStumpsAgreeWithIsVouchedFor() {
        val search = FarWicketSearch(1.4)
        assert(search.agrees(lock(), near, aspect))
        assert(!search.agrees(lock(), null, aspect))
        assert(!search.agrees(lock(x = 0.90), near, aspect))
        val wide = lock().copy(anchor = WicketAnchor(Point2(0.58, 0.50), Point2(0.62, 0.50)))
        assert(!search.agrees(wide, near, aspect))
    }

    /** net02 at 120 fps: one shaky look as the ball arrived, and nothing was measured from the stumps. */
    @Test
    fun oneShakyLookDoesNotMakeThemUnfitToMeasureFrom() {
        val s = SteadyWicket()
        repeat(30) { s.add(lock().copy(heldFrames = 20 + it), it * 100L, near) }
        s.add(lock().copy(heldFrames = 50, jitter = 0.05f), 3_000L, near)
        org.junit.Assert.assertTrue(s.value()!!.isMeasurable)
    }

    @Test
    fun stumpsThatKeepMovingAboutAreNotMeasuredFrom() {
        val s = SteadyWicket()
        repeat(30) {
            val x = 0.60 + 0.012 * ((it % 3) - 1)
            val l = lock().copy(anchor = WicketAnchor(Point2(x - 0.0068, 0.50), Point2(x + 0.0068, 0.50)), heldFrames = 20 + it, jitter = 0f)
            s.add(l, it * 100L, near)
        }
        org.junit.Assert.assertFalse(s.value()!!.isMeasurable)
    }
}

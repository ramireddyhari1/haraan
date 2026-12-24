package com.haraan.app.vision

import com.haraan.app.camera.deliveryCorridor
import com.haraan.app.camera.stumpsReady
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the screen says READY the ball tracker must be able to use the stumps (testers, 2026-12-24). */
class ReadyMeansReadyTest {
    private val aspect = 9f / 16f
    private val camera = CameraIntrinsics(focalFw = 1.4, source = "test")

    private fun lock(source: WicketLockSource, held: Int, state: WicketTrackState = WicketTrackState.CONFIRMED, x: Double = 0.60) = WicketLock(
        anchor = WicketAnchor(Point2(x - 0.0068, 0.50), Point2(x + 0.0068, 0.50)),
        kind = WicketKind.STUMPS,
        source = source,
        state = state,
        confidence = 0.9f,
        ageFrames = 0,
        jitter = 0f,
        heldFrames = held,
        aspect = aspect,
        subPixel = true,
    )

    @Test
    fun stumpsPlacedByHandAreUsedAtOnce() {
        val placed = lock(WicketLockSource.MANUAL, held = 1)
        assertTrue(stumpsReady(placed, null))
        assertNotNull("no search box for the first ball", deliveryCorridor(placed, camera, 720, aspect))
        val steady = SteadyWicket()
        steady.add(placed, 0L)
        assertNotNull("nothing to measure the first ball from", steady.value())
    }

    @Test
    fun detectedStumpsAreReadyOnlyWhenTheTrackerWouldUseThem() {
        for (held in 1..30) {
            val l = lock(WicketLockSource.DETECTED, held)
            val steady = SteadyWicket().apply { add(l, 0L) }.value()
            assertEquals("held $held", deliveryCorridor(l, camera, 720, aspect) != null, stumpsReady(l, steady))
        }
        assertFalse(stumpsReady(lock(WicketLockSource.DETECTED, 30, WicketTrackState.TENTATIVE), null))
        assertFalse(stumpsReady(null, null))
        assertTrue("hidden by the batter, still known", stumpsReady(null, lock(WicketLockSource.DETECTED, 30)))
    }

    @Test
    fun stumpsOnAGridLineDoNotRestartTheTracker() {
        val step = BallStep(OpenCvBallTracker(), keepLooking = true)
        fun at(x: Double, ms: Long) = step.refreshCorridor(lock(WicketLockSource.MANUAL, 30, x = x), null, camera, 720, aspect, ms)
        at(0.6101, 0)
        val first = step.corridor!!.toList()
        at(0.6099, 1_100)
        assertEquals("one grid step is noise", first, step.corridor!!.toList())
        // Really somewhere else, and Adjust does not wait for the once-a-second turn.
        step.stumpsPlaced()
        at(0.50, 1_200)
        assertTrue(first != step.corridor!!.toList())
    }
}

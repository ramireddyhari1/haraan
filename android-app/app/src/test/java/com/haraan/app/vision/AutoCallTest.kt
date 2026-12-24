package com.haraan.app.vision

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What Auto takes for a ball, and what may take a ball's place (phone run, 2026-12-24). */
class AutoCallTest {
    private fun track(points: Int, fromMs: Long = 0L) =
        (0 until points).map { BallSighting(fromMs + it * 33L, 0.3f + it * 0.01f, 0.3f + it * 0.01f, 1f, 30) }

    /** Pitched 6 m from the bat at [bounceMs]; [down] sets how high it was out of the hand. */
    private fun flight(down: Double = 5.0) = Flight3d(
        bounceX = 0.0, bounceY = 6.0, bounceMs = 400.0, inVx = 0.0, inVy = -30.0, inVzDown = down,
        outVx = null, outVy = null, outVzUp = null, firstSeenMs = 0.0, lastSeenMs = 400.0, cameraHeightM = 1.4,
    )

    @Test
    fun aScrapThatFitsNoBallIsNotOne() {
        assertFalse(AutoCall.isDelivery(track(9), null, judged = true))
        assertTrue("a long clean track is shown as seen", AutoCall.isDelivery(track(15), null, judged = true))
        assertTrue("nothing to judge it by", AutoCall.isDelivery(track(6), null, judged = false))
    }

    @Test
    fun aBallComesOutOfAHand() {
        assertTrue(AutoCall.isDelivery(track(7), flight(), judged = true))
        assertFalse("over everybody's head", AutoCall.isDelivery(track(7), flight(down = 14.0), judged = true))
    }

    @Test
    fun somebodyWalkingAfterTheBallDoesNotTakeItsPlace() {
        val ball = track(5)
        assertFalse(AutoCall.replaces(ball, flight(), track(9, fromMs = 2_000), flight()))
        assertFalse(AutoCall.replaces(ball, flight(), track(9, fromMs = 300), null))
        assertTrue("the arm called first, then the ball", AutoCall.replaces(ball, flight(), track(9, fromMs = 300), flight()))
    }

    @Test
    fun aTrainBehindTheGroundIsNotABall() {
        val train = listOf(
            0.324f to 0.371f, 0.406f to 0.431f, 0.443f to 0.445f, 0.458f to 0.445f, 0.480f to 0.445f, 0.493f to 0.443f,
            0.517f to 0.445f, 0.533f to 0.444f, 0.546f to 0.445f, 0.548f to 0.429f, 0.552f to 0.435f,
        ).mapIndexed { i, (x, y) -> BallSighting(i * 33L, x, y, 1f, 30) }
        assertFalse("even with a speed", AutoCall.isDelivery(train, flight(), judged = true))
        assertTrue("a ball falls", AutoCall.isDelivery(track(9), flight(), judged = true))
    }
}

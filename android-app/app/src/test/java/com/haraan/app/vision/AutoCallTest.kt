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
        assertTrue("a long clean track is shown as seen", AutoCall.isDelivery(track(15).mapIndexed { i, p -> p.copy(areaPx = 45 - i * 2) }, null, judged = true))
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

    /** Slides from [x0] at [height] for [flat] points, after [falling] points coming down to it. */
    private fun joined(atMs: Long, height: Float, falling: Int, flat: Int): List<BallSighting> =
        (0 until falling).map { BallSighting(atMs + it * 33L, 0.30f + it * 0.03f, height - (falling - it) * 0.025f, 1f, 30) } +
            (0 until flat).map { BallSighting(atMs + (falling + it) * 33L, 0.42f + it * 0.03f, height, 1f, 30) }

    @Test
    fun aPieceOfTheTrainThatBendsIsKnownByTheTrainBeforeIt() {
        val bent = joined(3_000, 0.445f, falling = 5, flat = 4)
        assertFalse("on its own it could be a ball", AutoCall.Passing().isMoreOfIt(bent))
        val passing = AutoCall.Passing()
        passing.isMoreOfIt(joined(0, 0.444f, falling = 0, flat = 8))
        assertTrue(passing.isMoreOfIt(bent))
    }

    @Test
    fun aBallBowledWhileTheTrainGoesPastIsStillABall() {
        val passing = AutoCall.Passing()
        passing.isMoreOfIt(joined(0, 0.444f, falling = 0, flat = 8))
        // The first ball of the net clip, as the phone saw it with the train behind.
        val ball = listOf(0.398f to 0.311f, 0.421f to 0.340f, 0.450f to 0.378f, 0.459f to 0.395f, 0.468f to 0.408f, 0.474f to 0.422f, 0.480f to 0.435f)
            .mapIndexed { i, (x, y) -> BallSighting(1_500 + i * 33L, x, y, 1f, 30) }
        assertFalse(passing.isMoreOfIt(ball))
        assertFalse("long gone", passing.isMoreOfIt(joined(20_000, 0.445f, falling = 5, flat = 4)))
        assertFalse("somewhere else in the picture", AutoCall.Passing().also { it.isMoreOfIt(joined(0, 0.30f, 0, 8)) }.isMoreOfIt(joined(900, 0.445f, 5, 4)))
    }

    @Test
    fun whatWasRefusedStaysRefusedUnlessMoreOfItIsSeen() {
        val refused = AutoCall.Refused()
        val train = joined(1_000, 0.445f, falling = 2, flat = 7)
        assertFalse(train in refused)
        refused.add(train)
        assertTrue(train in refused)
        assertTrue("a piece of it", train.dropLast(2) in refused)
        assertFalse("seen for longer: judged afresh", joined(1_000, 0.445f, falling = 2, flat = 12) in refused)
        assertFalse("another ball", track(9, fromMs = 5_000) in refused)
        assertFalse(emptyList<BallSighting>() in refused)
    }

    /** Falling to the stumps evenly; [area] says how big it was at each point, [wobble] how jerkily it went. */
    private fun falling(points: Int, wobble: Float = 0f, area: (Int) -> Int) = (0 until points).map {
        BallSighting(it * 17L, 0.45f + (if (it % 2 == 0) wobble else -wobble), 0.40f + it * 0.008f, 1f, area(it))
    }

    @Test
    fun aBallGetsSmallerOnItsWay() {
        assertTrue("away from the phone", AutoCall.isDelivery(falling(14) { 40 - it * 2 }, null, judged = true))
        assertFalse("thrown back to the bowler", AutoCall.isDelivery(falling(14) { 12 + it * 2 }, null, judged = true))
        assertFalse("specks joined up", AutoCall.isDelivery(falling(14, wobble = 0.01f) { 40 - it * 2 }, null, judged = true))
    }

    /** The bowler's arm coming over was shown as a 138 km/h ball (night clip, 2026-12-26). */
    @Test
    fun anArmOnItsWayUpIsNotABall() {
        val up = falling(9) { 23 }.map { it.copy(y = 0.9f - it.y) }
        assertFalse(AutoCall.isDelivery(up, flight(), judged = true))
        assertTrue(AutoCall.isDelivery(falling(9) { 23 }, flight(), judged = true))
    }
}

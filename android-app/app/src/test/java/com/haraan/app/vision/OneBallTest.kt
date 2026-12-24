package com.haraan.app.vision

import org.junit.Assert.assertEquals
import org.junit.Test

class OneBallTest {
    private fun ball(fromMs: Long, toMs: Long, n: Int) =
        (0 until n).map { BallSighting(fromMs + (toMs - fromMs) * it / (n - 1), 0.5f, 0.4f, 0.8f, 4) }

    private fun kept(vararg calls: List<BallSighting>) =
        ArrayList<List<BallSighting>>().also { k -> calls.forEach { c -> OneBall.add(k, c) { it } } }

    /** net08 at 30 fps: called from its first seven points, then whole. */
    @Test
    fun partOfABallGivesWayToTheWhole() {
        val part = ball(45838, 46038, 7)
        val whole = ball(45871, 46305, 14)
        assertEquals(listOf(whole), kept(part, whole))
        assertEquals(listOf(whole), kept(whole, part))
    }

    /** net08 at 60 fps: five points while the phone was picked up, 0.4 s after the ball. */
    @Test
    fun strayPointsRightAfterABallAreNotAnother() {
        val real = ball(45821, 47071, 41)
        assertEquals(listOf(real), kept(real, ball(47471, 47621, 5)))
    }

    @Test
    fun theNextBallIsKept() {
        val first = ball(10_000, 10_700, 30)
        val next = ball(15_000, 15_600, 12)
        assertEquals(listOf(first, next), kept(first, next))
    }
}

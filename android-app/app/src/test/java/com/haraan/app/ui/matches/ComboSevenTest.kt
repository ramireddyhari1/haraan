package com.haraan.app.ui.matches

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 5 and then 2 in the combo box is 7 off one ball; every other pair works as it did. */
class ComboSevenTest {

    private fun box(vararg keys: String): Pair<ComboDrag, String?> {
        val box = ComboDrag()
        var out: String? = null
        keys.forEach { out = box.drop(it) }
        return box to out
    }

    @Test
    fun fiveThenTwoIsSevenAndEmptiesTheBox() {
        val (box, event) = box("5", "2")
        assertEquals("7", event)
        assertNull(box.runs)
        assertNull(box.extra)
    }

    @Test
    fun extrasStillPairWithRuns() {
        assertEquals("WD+2", box("WD", "2").second)
        assertEquals("NB+4", box("4", "NB").second)
        assertEquals("WD+5", box("5", "WD").second)
        assertEquals("NB+5", box("NB", "5").second)
        assertEquals("WD", box("WD", "0").second)
    }

    @Test
    fun anyOtherSecondRunReplacesTheFirst() {
        for (pair in listOf("5" to "3", "2" to "5", "1" to "2", "5" to "5")) {
            val (box, event) = box(pair.first, pair.second)
            assertNull(event)
            assertEquals(pair.second.toInt(), box.runs)
        }
    }

    private fun board(balls: Int) = ScorerState(
        title = "", toss = "", runs = 10, wickets = 0, balls = balls, maxOvers = 20,
        striker = ScorerBatter("A", 4, 3), nonStriker = ScorerBatter("B", 6, 4),
        bowler = ScorerBowler("C", balls, 10, 0), thisOver = List(balls % 6) { "1" },
    )

    @Test
    fun sevenIsOneBallToTheBatterAndSwapsTheStrike() {
        val next = reduce(board(2), "7")
        assertEquals(17, next.runs)
        assertEquals(3, next.balls)
        assertEquals("B", next.striker.name)
        assertEquals(ScorerBatter("A", 11, 4), next.nonStriker)
        assertEquals(17, next.bowler.runs)
        assertEquals(3, next.bowler.balls)
        assertEquals("7", next.thisOver.last())
    }

    @Test
    fun sevenOffTheLastBallKeepsTheBatterOnStrikeForTheNewOver() {
        val next = reduce(board(5), "7")
        assertEquals(6, next.balls)
        assertEquals("A", next.striker.name)
        assertEquals(emptyList<String>(), next.thisOver)
    }
}

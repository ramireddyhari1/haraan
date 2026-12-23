package com.haraan.app.ui.matches.tabs

import com.haraan.app.data.InningsInsight
import com.haraan.app.data.ScoringBreakdown
import com.haraan.app.ui.matches.InningsCard
import com.haraan.app.ui.matches.InningsExtras
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoringBreakdownTest {
    private fun inn(team: Int, runs: Int, b: ScoringBreakdown, overs: String = "10.0", dot: Int = 25) = InningsInsight(
        battingName = "T$team", battingTeam = team, runs = runs, wickets = 0, overs = overs, runRate = 0.0,
        fours = b.fours, sixes = b.sixes, boundaryPercent = 0, dotPercent = dot, phases = emptyList(),
        bestOverNumber = 0, bestOverRuns = 0, bestStandRuns = 0, bestStandBalls = 0, progress = emptyList(),
        changingOvers = emptyList(), partnerships = emptyList(), faceoffs = emptyList(), breakdown = b,
        shots = emptyList(), shotZones = emptyList(),
    )

    private fun card(team: Int, e: InningsExtras) = InningsCard(1, team, "T$team", 0, 0, "1.0", "0", e, emptyList(), emptyList(), emptyList())

    private val first = inn(1, 107, ScoringBreakdown(15, 14, 8, 5, 9, 4, 2))
    private val second = inn(2, 108, ScoringBreakdown(12, 19, 9, 2, 11, 3, 3))

    @Test fun `team 1 is always on the left, with the runs each hit made`() {
        val fours = battingRows(listOf(second, first)).first { it.label == "4s" }
        assertEquals(SplitFigure(9, "36 runs"), fours.left)
        assertEquals(SplitFigure(11, "44 runs"), fours.right)
    }

    @Test fun `no Other row when the hits already explain the total`() =
        assertTrue(battingRows(listOf(first, second)).none { it.label == "Other" })

    @Test fun `runs off a no-ball are shown as Other, not lost`() {
        val rows = battingRows(listOf(inn(1, 13, ScoringBreakdown(0, 0, 0, 0, 0, 1, 1)), second))
        assertEquals(6, rows.last().left?.count)
        assertEquals("Other", rows.last().label)
    }

    @Test fun `a side that has not batted has no figures rather than zeros`() {
        assertTrue(battingRows(listOf(first)).all { it.left != null && it.right == null })
        assertTrue(battingRows(listOf(first, inn(2, 0, ScoringBreakdown(0, 0, 0, 0, 0, 0, 0), overs = "0.0"))).all { it.right == null })
    }

    @Test fun `the rows add up to the total above them`() {
        val each = mapOf("1s" to 1, "2s" to 2, "3s" to 3, "4s" to 4, "6s" to 6, "Other" to 1)
        val innings = listOf(first, inn(2, 115, second.breakdown)) // 7 runs the counts do not explain
        val rows = battingRows(innings).filter { it.label in each }
        assertEquals(105, battingTotal(innings, 1))
        assertEquals(battingTotal(innings, 1), rows.sumOf { it.left!!.count * each.getValue(it.label) })
        assertEquals(battingTotal(innings, 2), rows.sumOf { it.right!!.count * each.getValue(it.label) })
    }

    @Test fun `two innings by one side are added up, without a made up dot share`() {
        val rows = battingRows(listOf(first, second, first))
        assertEquals(SplitFigure(30, "balls"), rows.first().left)
        assertEquals(18, rows.first { it.label == "4s" }.left?.count)
    }

    @Test fun `extras belong to the side that bowled them`() {
        val rows = extrasRows(listOf(card(1, InningsExtras(6, 4, 2, 0, 0)), card(2, InningsExtras(1, 1, 0, 0, 0))))
        assertEquals(1, rows.first { it.label == "Wides" }.left?.count)
        assertEquals(4, rows.first { it.label == "Wides" }.right?.count)
        assertEquals(2, rows.first { it.label == "No-balls" }.right?.count)
        assertNull(extrasRows(listOf(card(1, InningsExtras(0, 0, 0, 0, 0)))).first().left)
    }
}

package com.haraan.app.ui.matches

import com.haraan.app.data.SquadMember
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WinProbabilityTest {

    private fun card(number: Int, team: Int, runs: Int, wickets: Int, overs: String) = InningsCard(
        number = number, battingTeam = team, battingName = "T$team", runs = runs, wickets = wickets,
        overs = overs, runRate = "0", extras = InningsExtras(0, 0, 0, 0, 0),
        batters = emptyList(), bowlers = emptyList(), fallOfWickets = emptyList(),
    )

    private fun side(n: Int) = List(n) { SquadMember(id = "p$it", name = "P$it") }

    private fun state(vararg cards: InningsCard, away: Int = 11, lastMan: Boolean = false) = MatchUiState(
        team1 = "", team1FullName = "", team1Logo = "", team2 = "", team2FullName = "", team2Logo = "",
        score = "", overs = "", target = "", crr = "", rrr = "", status = "",
        competition = "6 Over Match", inningsCards = cards.toList(),
        homeSquad = side(11), awaySquad = side(away), lastMan = lastMan,
    )

    private val set = card(1, 1, 40, 3, "6.0")

    @Test
    fun `unknown in the first innings`() {
        assertNull(WinProbability.estimate(state(set)))
    }

    /** The server sends no runsNeeded / ballsLeft: the two innings alone must be enough. */
    @Test
    fun `a live chase is worked from the scorecards`() {
        val s = state(set, card(2, 2, 10, 1, "1.0"))
        assertNull(s.runsNeeded)
        assertNotNull(WinProbability.estimate(s))
    }

    @Test
    fun `the number is team one's, whichever side chases`() {
        val cruising = WinProbability.estimate(state(set, card(2, 2, 38, 1, "3.0")))!!
        assertTrue("team1 defending a lost cause: $cruising", cruising < 20)
        val flipped = WinProbability.estimate(
            state(card(1, 2, 40, 3, "6.0"), card(2, 1, 38, 1, "3.0")),
        )!!
        assertEquals(100, cruising + flipped)
    }

    @Test
    fun `a small side runs out of wickets sooner, and last man gives one back`() {
        val chase = card(2, 2, 20, 5, "3.0")
        val eleven = WinProbability.estimate(state(set, chase))!!
        val six = WinProbability.estimate(state(set, chase, away = 6))!!
        assertTrue(six > eleven)
        assertEquals("all out: team1 has it", 99, six)
        assertTrue(WinProbability.estimate(state(set, chase, away = 6, lastMan = true))!! < 99)
    }
}

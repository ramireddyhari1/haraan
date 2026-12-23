package com.haraan.app.ui.matches

import kotlin.math.exp

/**
 * Single source of truth for the win-probability shown on the Live and Graphs tabs.
 *
 * Priority:
 *  1. If the backend supplied [MatchUiState.winProbability] (0..100 for team1), use it verbatim.
 *  2. Else, during a run chase, estimate it with a small logistic model from runs needed,
 *     balls left and wickets in hand. Those come from the two innings on the scorecard
 *     (the same ones the scorebug's "NEED" uses): the server sends no equation of its own.
 *  3. Otherwise it's genuinely unknown (e.g. 1st innings with no model) → null, and the UI
 *     shows a "not available yet" state rather than a fabricated number.
 *
 * The returned value is always team1's win percentage (0..100).
 */
object WinProbability {

    /** @return team1's win chance as 0..100, or null when it can't be known. */
    fun estimate(state: MatchUiState): Int? {
        if (state.winProbability in 0..100) return state.winProbability

        val chase = state.inningsCards.maxByOrNull { it.number } ?: return null
        val first = state.inningsCards.firstOrNull { it !== chase && it.battingTeam != chase.battingTeam } ?: return null

        val maxOvers = Regex("(\\d+)").find(state.competition)?.value?.toIntOrNull()?.takeIf { it > 0 } ?: 20
        val bowled = chase.overs.split(".").let { (it.getOrNull(0)?.toIntOrNull() ?: 0) * 6 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
        val runsNeeded = (first.runs + 1 - chase.runs).coerceAtLeast(0)
        val ballsLeft = (maxOvers * 6 - bowled).coerceAtLeast(0)

        // A gully side of seven is all out at six, not ten.
        val squad = if (chase.battingTeam == 1) state.homeSquad else state.awaySquad
        val allOut = squad.count { !it.isBench }.let { if (it >= 2) (it - 1).coerceAtMost(10) else 10 }
        // Last man stands: one wicket later than usual.
        val wicketsInHand = (allOut + (if (state.lastMan) 1 else 0) - chase.wickets).coerceIn(0, 10)

        val chasingPct = chaseWinPct(runsNeeded, ballsLeft, wicketsInHand)
        val team1Pct = if (chase.battingTeam == 1) chasingPct else 100 - chasingPct
        return team1Pct.coerceIn(1, 99)
    }

    /** Logistic model: balances required run rate against what the wickets in hand can sustain. */
    private fun chaseWinPct(runsNeeded: Int, ballsLeft: Int, wicketsInHand: Int): Int {
        if (ballsLeft <= 0) return if (runsNeeded <= 0) 100 else 0
        if (runsNeeded <= 0) return 100
        if (wicketsInHand <= 0) return 0

        val requiredRate = runsNeeded * 6f / ballsLeft          // runs/over the chase needs
        val sustainableRate = 6.5f + (wicketsInHand - 5) * 0.7f // runs/over those wickets can push
        val edge = sustainableRate - requiredRate               // +ve favours the chasing side
        val p = 1f / (1f + exp(-(0.45f * edge)))
        return (p * 100f).toInt().coerceIn(1, 99)
    }
}

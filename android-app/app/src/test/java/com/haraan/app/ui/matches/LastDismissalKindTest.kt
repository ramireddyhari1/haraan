package com.haraan.app.ui.matches

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LastDismissalKindTest {

    private fun stateWith(vararg dismissals: String): List<InningsCard> {
        val batters = dismissals.mapIndexed { i, how ->
            ScorecardBatter("P$i", 10, 8, 1, 0, out = how != "not out", dismissal = how)
        }
        val fow = dismissals.withIndex().filter { it.value != "not out" }
            .mapIndexed { n, it -> FallOfWicket(n + 1, 10 * (n + 1), "1.${n + 1}", "P${it.index}") }
        val card = InningsCard(
            number = 1, battingTeam = 1, battingName = "A", runs = 30, wickets = fow.size,
            overs = "2.0", runRate = "15.0", extras = InningsExtras(0, 0, 0, 0, 0),
            batters = batters, bowlers = emptyList(), fallOfWickets = fow,
        )
        return listOf(card)
    }

    @Test fun names_the_latest_wicket() {
        assertEquals("RUN OUT", lastDismissalKind(stateWith("c X b Y", "run out (K Chandra Mohan)")))
        assertEquals("LBW", lastDismissalKind(stateWith("lbw b M Siva")))
        assertEquals("BOWLED", lastDismissalKind(stateWith("b M Siva")))
        assertEquals("CAUGHT", lastDismissalKind(stateWith("c K Chandra Mohan b Sai kumarreddy")))
        assertEquals("CAUGHT & BOWLED", lastDismissalKind(stateWith("c & b M Siva")))
        assertEquals("STUMPED", lastDismissalKind(stateWith("st Keeper b Spinner")))
        assertEquals("HIT WICKET", lastDismissalKind(stateWith("hit wicket b M Siva")))
    }

    @Test fun no_wicket_yet_falls_back() {
        assertNull(lastDismissalKind(stateWith("not out")))
        assertNull(lastDismissalKind(emptyList()))
    }
}

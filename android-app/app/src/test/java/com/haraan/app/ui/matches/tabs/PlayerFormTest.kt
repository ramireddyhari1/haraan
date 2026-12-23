package com.haraan.app.ui.matches.tabs

import com.haraan.app.data.FormBlock
import com.haraan.app.data.FormInnings
import com.haraan.app.data.FormTotal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerFormTest {
    @Test fun `the opponent is named from the player's side`() {
        assertEquals("vs Tigers", opponentOf("Lions vs Tigers", "Lions"))
        assertEquals("vs Lions", opponentOf("Lions vs Tigers", "tigers"))
        assertEquals("Lions vs Tigers", opponentOf("Lions vs Tigers", "Bears"))
    }

    @Test fun `dates read as dates`() {
        assertEquals("21 Dec 2026", formDate("21/12/26"))
        assertEquals("", formDate(""))
        assertEquals("yesterday", formDate("yesterday"))
    }

    @Test fun `an innings and a spell each read as a score`() {
        assertEquals("20*" to "12 balls", formFigures(FormInnings("20*", "(12)", "", ""), bowling = false))
        assertEquals("0" to "1 ball", formFigures(FormInnings("0", "(1)", "", ""), bowling = false))
        assertEquals("2/38" to "4.0 overs", formFigures(FormInnings("4.0-0-38-2", "4.0 ov", "", ""), bowling = true))
    }

    @Test fun `bowling leads with wickets`() {
        val block = FormBlock(emptyList(), listOf(FormTotal("R", "38"), FormTotal("W", "0"), FormTotal("SR", "-"), FormTotal("Eco", "9.50")))
        assertEquals(
            listOf("Wickets" to "0", "Runs given" to "38", "Economy" to "9.50", "Balls/wkt" to "–"),
            formStats(block, bowling = true),
        )
    }

    @Test fun `a score is judged only once the innings is over`() {
        assertEquals("68 was 17 more than usual here", groundVerdict(68, true, 51, 97))
        assertEquals("40 was 11 fewer than usual here", groundVerdict(40, true, 51, 97))
        assertNull(groundVerdict(40, false, 51, 97))
        assertEquals("98 is the highest total made here", groundVerdict(98, false, 51, 97))
        assertEquals("97 is the highest total made here", groundVerdict(97, true, 51, 97))
        assertNull(groundVerdict(0, true, 51, 97))
    }

    @Test fun `the scoreboard shows only what is known`() {
        assertEquals(listOf("1st innings" to 68, "Usual" to 51, "Highest" to 97), boardFigures(GroundScore(68, true), 51, 97))
        assertEquals(listOf("So far" to 98, "Usual" to 51, "Old best" to 97), boardFigures(GroundScore(98, false), 51, 97))
        assertEquals(listOf("Usual" to 51), boardFigures(null, 51, 0))
    }
}

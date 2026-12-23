package com.haraan.app.ui.matches.tabs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WicketRingTest {
    @Test fun `a touch finds the slice drawn there, clockwise from the top`() {
        val counts = listOf(2, 1) // 0-240 degrees, then 240-360
        assertEquals(0, sliceAt(10f, counts))
        assertEquals(0, sliceAt(239f, counts))
        assertEquals(1, sliceAt(241f, counts))
        assertEquals(1, sliceAt(-10f, counts))
    }

    @Test fun `one way out fills the ring, none has no slice`() {
        assertEquals(0, sliceAt(359.9f, listOf(3)))
        assertNull(sliceAt(90f, emptyList()))
    }

    @Test fun `the scorecard's lines sort into the right slices`() {
        val lines = listOf("c Ravi b Imran", "c & b Imran", "b Imran", "run out (Ravi)", "lbw b Imran", "st Ravi b Imran")
        assertEquals(
            listOf(HowOut.CAUGHT, HowOut.CAUGHT_BOWLED, HowOut.BOWLED, HowOut.RUN_OUT, HowOut.LBW, HowOut.STUMPED),
            lines.map { howOut(it) },
        )
        assertNull(howOut("not out"))
    }
}

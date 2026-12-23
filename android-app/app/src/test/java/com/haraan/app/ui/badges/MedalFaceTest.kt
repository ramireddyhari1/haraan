package com.haraan.app.ui.badges

import org.junit.Assert.assertEquals
import org.junit.Test

class MedalFaceTest {
    @Test fun `the number a badge stands for is the one on its face`() {
        assertEquals("25", medalFace("25 matches", 0).first)
        assertEquals("1,000", medalFace("1,000 runs", 0).first)
        assertEquals("4", medalFace("4-Week Streak", 0).first)
        assertEquals("1", medalFace("First Win", 0).first)
        assertEquals("5", medalFace("MVP x5", 0).first)
        assertEquals("100", medalFace("District Top 100", 0).first)
    }

    @Test fun `feats named in words still carry their number`() {
        assertEquals("50", medalFace("Half-Century", 0).first)
        assertEquals("3", medalFace("Hat-trick", 0).first)
        assertEquals("5", medalFace("Five-for", 0).first)
    }
}

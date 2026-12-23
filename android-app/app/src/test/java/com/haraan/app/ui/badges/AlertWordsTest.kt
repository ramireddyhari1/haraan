package com.haraan.app.ui.badges

import com.haraan.app.data.JoinNotice
import com.haraan.app.ui.main.badgeWords
import com.haraan.app.ui.main.joinOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertWordsTest {
    @Test fun `counts read as a phrase and names keep their capitals`() {
        assertEquals("10 matches", badgeWords("10 Matches"))
        assertEquals("4-week streak", badgeWords("4-Week Streak"))
        assertEquals("First Win", badgeWords("First Win"))
        assertEquals("MVP x5", badgeWords("MVP x5"))
    }

    @Test fun `only a pending request can be answered`() {
        assertTrue(JoinNotice("7", "pending", null, null).open)
        assertFalse(JoinNotice("7", "closed", null, null).open)
        assertFalse(JoinNotice(null, "pending", null, null).open)
        assertEquals("Added to Bulls", joinOutcome(JoinNotice("7", "accepted", "Bulls", null)))
        assertEquals("Match is over", joinOutcome(JoinNotice("7", "ended", null, null)))
        assertEquals("No longer open", joinOutcome(JoinNotice(null, "closed", null, null)))
    }
}

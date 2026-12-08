package com.haraan.app.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The link contract: every haraan.app path the manifest claims must land somewhere, and
 * nothing else may be swallowed. A claimed path with no mapping would open the app on its
 * home screen with the tapped page nowhere in sight; an unclaimed one mapped here is
 * harmless but means the website keeps a link the app could have shown.
 */
class DeepLinksTest {

    @Test
    fun `event link opens that event`() {
        assertEquals(
            DeepLinkTarget.Event("31"),
            DeepLinks.parse("https://haraan.app/events/31-sunburn-arena-goa"),
        )
        // The older bare-id spelling still in WhatsApp history.
        assertEquals(DeepLinkTarget.Event("31"), DeepLinks.parse("https://haraan.app/events/31"))
    }

    @Test
    fun `event list and city list open the events tab`() {
        assertEquals(DeepLinkTarget.Events, DeepLinks.parse("https://haraan.app/events"))
        assertEquals(DeepLinkTarget.Events, DeepLinks.parse("https://haraan.app/events/in/kadapa"))
    }

    @Test
    fun `venue link opens that venue`() {
        assertEquals(
            DeepLinkTarget.Venue("5"),
            DeepLinks.parse("https://haraan.app/gamehub/5-green-turf-kadapa"),
        )
        assertEquals(DeepLinkTarget.GameHub, DeepLinks.parse("https://haraan.app/gamehub"))
        assertEquals(DeepLinkTarget.GameHub, DeepLinks.parse("https://haraan.app/venues/kadapa/cricket"))
    }

    @Test
    fun `every match tab lands on the match`() {
        for (tab in listOf("", "/live", "/scorecard", "/commentary", "/mvp", "/insights", "/squads")) {
            assertEquals(
                "tab '$tab'",
                DeepLinkTarget.Match("88"),
                DeepLinks.parse("https://haraan.app/gamehub/actionboard/match/88$tab"),
            )
        }
    }

    @Test
    fun `player id keeps its case`() {
        assertEquals(
            DeepLinkTarget.Player("HRN4K2"),
            DeepLinks.parse("https://haraan.app/player/HRN4K2"),
        )
        assertEquals(
            DeepLinkTarget.Player("HRN4K2"),
            DeepLinks.parse("https://haraan.app/gamehub/actionboard/player/HRN4K2"),
        )
    }

    @Test
    fun `actionboard and plans`() {
        assertEquals(DeepLinkTarget.ActionBoard, DeepLinks.parse("https://haraan.app/gamehub/actionboard"))
        assertEquals(DeepLinkTarget.ActionBoard, DeepLinks.parse("https://haraan.app/gamehub/leaderboard"))
        assertEquals(DeepLinkTarget.CreateMatch, DeepLinks.parse("https://haraan.app/gamehub/actionboard/create"))
        assertEquals(DeepLinkTarget.Membership, DeepLinks.parse("https://haraan.app/membership"))
    }

    /**
     * Claimed in the manifest, so these WILL arrive as intents — each one has to resolve to
     * something, or the app opens on home having eaten the link.
     */
    @Test
    fun `no claimed path is left unrouted`() {
        val claimed = listOf(
            "/events", "/events/", "/events/31", "/events/in/kadapa",
            "/gamehub", "/gamehub/", "/gamehub/5-green-turf", "/gamehub/actionboard",
            "/gamehub/actionboard/", "/gamehub/actionboard/match", "/gamehub/actionboard/match/88",
            "/gamehub/actionboard/player", "/gamehub/actionboard/player/HRN1", "/gamehub/leaderboard",
            "/venues/kadapa", "/venues/kadapa/cricket", "/player/HRN1", "/player/", "/membership",
            // The web checkout sits under the claimed /events/ prefix; the app shows the
            // event instead, with its own booking bar.
            "/events/31/book",
        )
        for (path in claimed) {
            assertTrue(path, DeepLinks.parse("https://haraan.app$path") != null)
        }
    }

    /** Everything else on the site stays on the site: these never reach the app. */
    @Test
    fun `pages only the web can show are not claimed`() {
        val webOnly = listOf(
            "/", "/control", "/control/events", "/partner/app", "/legal/terms", "/login",
            "/t/ABC123", "/bookings", "/profile", "/ball-tracking", "/become-a-partner",
            "/host/some-host",
        )
        for (path in webOnly) {
            assertNull(path, DeepLinks.parse("https://haraan.app$path"))
        }
    }

    @Test
    fun `another site is never ours to open`() {
        assertNull(DeepLinks.parse("https://example.com/events/31"))
        assertTrue(DeepLinks.isSiteUrl("https://haraan.app/events/31"))
        assertTrue(!DeepLinks.isSiteUrl("https://example.com/events/31"))
    }

    @Test
    fun `app scheme links still work`() {
        assertEquals(DeepLinkTarget.Events, DeepLinks.parse("haraan://events"))
        assertEquals(DeepLinkTarget.GameHub, DeepLinks.parse("haraan://gamehub"))
        assertEquals(DeepLinkTarget.Inbox, DeepLinks.parse("haraan://notifications"))
        assertEquals(DeepLinkTarget.CreateMatch, DeepLinks.parse("haraan://actionboard/create"))
        assertEquals(DeepLinkTarget.MatchRewards("88"), DeepLinks.parse("haraan://rewards/match/88"))
        assertEquals(DeepLinkTarget.Chat(12L), DeepLinks.parse("haraan://chat/12"))
        assertEquals(DeepLinkTarget.Match("88"), DeepLinks.parse("haraan://match/88"))
        assertEquals(DeepLinkTarget.Player("HRN4K2"), DeepLinks.parse("haraan://player/HRN4K2"))
        assertNull(DeepLinks.parse("haraan://nonsense"))
        assertNull(DeepLinks.parse(null))
        assertNull(DeepLinks.parse("   "))
    }
}

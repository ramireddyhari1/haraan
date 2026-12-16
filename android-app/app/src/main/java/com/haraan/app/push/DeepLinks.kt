package com.haraan.app.push

/**
 * Where a notification's `deep_link` string — or a tapped haraan.app web link — should
 * take the user inside the app.
 *
 * Two shapes arrive here:
 *  - `haraan://…`, used by push payloads, in-app buttons and the camera QR;
 *  - `https://haraan.app/…`, the real website URL somebody shared in WhatsApp.
 *
 * The second is the point of [DeepLinks.fromWebUrl]: one link that opens the app when
 * Haraan is installed and the site when it is not. Android does the choosing (verified
 * App Links, see AndroidManifest + /.well-known/assetlinks.json); this file only says
 * where inside the app each claimed path lands.
 */
sealed interface DeepLinkTarget {
    /** Open the in-app bell inbox. */
    data object Inbox : DeepLinkTarget

    /** Home / the Events tab. */
    data object Events : DeepLinkTarget

    /** The GameHub (matches) tab. */
    data object GameHub : DeepLinkTarget

    /** Open the ActionBoard's create-match wizard: `haraan://actionboard/create`. */
    data object CreateMatch : DeepLinkTarget

    /** The ActionBoard itself: `haraan://actionboard`, /gamehub/actionboard. */
    data object ActionBoard : DeepLinkTarget

    /** Member plans: /membership. */
    data object Membership : DeepLinkTarget

    /** The Haraan support chat: `haraan://support` — a tapped "Haraan support replied" push. */
    data object Support : DeepLinkTarget

    /** A player's post-match rewards: `haraan://rewards/match/{id}`. */
    data class MatchRewards(val matchId: String) : DeepLinkTarget

    /** One ActionBoard conversation: `haraan://chat/{id}` — a tapped message notification. */
    data class Chat(val conversationId: Long) : DeepLinkTarget

    // ── Entity links. Pushed onto the back stack by MainNavigation, which has to load the
    // entity first: the detail NavKeys carry display data, not just an id. ───────────────

    /** One event's detail page: /events/31-sunburn-arena-goa. */
    data class Event(val eventId: String) : DeepLinkTarget

    /** One venue (Pulse) detail page: /gamehub/5-green-turf-kadapa. */
    data class Venue(val venueId: String) : DeepLinkTarget

    /** One match: /gamehub/actionboard/match/88 (and its per-tab URLs). */
    data class Match(val matchId: String) : DeepLinkTarget

    /** A player's public profile: /player/42. */
    data class Player(val playerId: String) : DeepLinkTarget
}

/**
 * Parses a `deep_link` payload or a haraan.app URL into a [DeepLinkTarget].
 * Unknown links return null — the caller then opens them in a browser (web URLs)
 * or simply brings the app to the foreground.
 */
object DeepLinks {
    /** The one host whose links this app may open. */
    const val SITE_HOST = "haraan.app"

    fun parse(raw: String?): DeepLinkTarget? {
        val trimmed = raw?.trim() ?: return null
        if (trimmed.isEmpty()) return null
        // A website URL is routed by path, not by keyword.
        if (isWebUrl(trimmed)) return fromWebUrl(trimmed)

        val link = trimmed.lowercase()
        REWARDS_MATCH.matchEntire(link)?.let { return DeepLinkTarget.MatchRewards(it.groupValues[1]) }
        CHAT.matchEntire(link)?.let { m -> m.groupValues[1].toLongOrNull()?.let { return DeepLinkTarget.Chat(it) } }
        MATCH_SCHEME.matchEntire(link)?.let { return DeepLinkTarget.Match(it.groupValues[1]) }
        EVENT_SCHEME.matchEntire(link)?.let { return DeepLinkTarget.Event(it.groupValues[1]) }
        VENUE_SCHEME.matchEntire(link)?.let { return DeepLinkTarget.Venue(it.groupValues[1]) }
        PLAYER_SCHEME.matchEntire(trimmed)?.let { return DeepLinkTarget.Player(it.groupValues[1]) }
        if (link.removePrefix("haraan://").trim('/') == "actionboard/create") return DeepLinkTarget.CreateMatch

        // Normalise "haraan://events", "/events", "events" to a bare keyword.
        val key = link
            .removePrefix("haraan://")
            .trim('/')
            .substringBefore('/')
            .substringBefore('?')

        return when (key) {
            "notifications", "inbox", "bell", "rewards" -> DeepLinkTarget.Inbox
            "events", "home", "" -> DeepLinkTarget.Events
            "gamehub", "matches", "play" -> DeepLinkTarget.GameHub
            "actionboard", "board" -> DeepLinkTarget.ActionBoard
            "membership", "plans", "pro" -> DeepLinkTarget.Membership
            "support", "help" -> DeepLinkTarget.Support
            else -> null
        }
    }

    /**
     * A haraan.app URL → the screen that shows the same thing.
     *
     * Only the paths the manifest claims are mapped; anything else returns null so the
     * link stays on the website. The two must agree — a claimed path with no case here
     * would open the app on its home screen with the tapped page nowhere in sight.
     *
     * Entity segments are SEO slugs ("31-sunburn-arena-goa", see Support\SeoUrl) whose
     * leading number is the id; a bare "31" is the older spelling and still works.
     */
    fun fromWebUrl(raw: String): DeepLinkTarget? {
        // java.net.URI, not android.net.Uri, so this whole mapping is a plain JVM unit test.
        val uri = runCatching { java.net.URI(raw.trim()) }.getOrNull() ?: return null
        if (hostOf(uri) != SITE_HOST) return null

        // Segments with their case intact, because a player id is a string ("HRN4K2"), not
        // a number; `seg` is only for matching the fixed path words.
        val parts = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
        val seg = parts.map { it.lowercase() }
        return when (seg.firstOrNull()) {
            // /events · /events/in/kadapa · /events/31-sunburn-arena-goa
            "events" -> when {
                seg.size == 1 -> DeepLinkTarget.Events
                seg[1] == "in" -> DeepLinkTarget.Events // a city list: the Events tab is the app's version
                else -> idOf(seg[1])?.let { DeepLinkTarget.Event(it) } ?: DeepLinkTarget.Events
            }
            // /venues/kadapa · /venues/kadapa/cricket — city hubs with no app screen of their own.
            "venues" -> DeepLinkTarget.GameHub
            // /player/HRN4K2 — ids are short alphanumeric strings, not numbers.
            "player" -> parts.getOrNull(1)?.let { DeepLinkTarget.Player(it) } ?: DeepLinkTarget.GameHub
            "membership" -> DeepLinkTarget.Membership
            "gamehub" -> when (seg.getOrNull(1)) {
                null -> DeepLinkTarget.GameHub
                "leaderboard" -> DeepLinkTarget.ActionBoard
                "actionboard" -> when (seg.getOrNull(2)) {
                    // /gamehub/actionboard/match/88[/live|/scorecard|…] — the app's match page
                    // carries every one of those as a tab, so they all land in the same place.
                    "match" -> idOf(seg.getOrNull(3))?.let { DeepLinkTarget.Match(it) } ?: DeepLinkTarget.ActionBoard
                    "player" -> parts.getOrNull(3)?.let { DeepLinkTarget.Player(it) } ?: DeepLinkTarget.ActionBoard
                    "create" -> DeepLinkTarget.CreateMatch
                    else -> DeepLinkTarget.ActionBoard
                }
                // /gamehub/5-green-turf-kadapa
                else -> idOf(seg[1])?.let { DeepLinkTarget.Venue(it) } ?: DeepLinkTarget.GameHub
            }
            else -> null
        }
    }

    /** "31-sunburn-arena-goa" or "31" → "31". Null when the segment carries no id. */
    private fun idOf(segment: String?): String? =
        segment?.takeWhile { it.isDigit() }?.takeIf { it.isNotEmpty() }

    private val REWARDS_MATCH = Regex("^(?:haraan://)?/?rewards/match/(\\d+)/?$")
    private val CHAT = Regex("^(?:haraan://)?/?chat/(\\d+)/?$")
    private val MATCH_SCHEME = Regex("^(?:haraan://)?/?match(?:es)?/(\\d+)/?$")
    private val EVENT_SCHEME = Regex("^(?:haraan://)?/?events?/(\\d+)[^/]*/?$")
    private val VENUE_SCHEME = Regex("^(?:haraan://)?/?venues?/(\\d+)[^/]*/?$")
    private val PLAYER_SCHEME = Regex("^(?:haraan://)?/?[Pp]layers?/([^/?]+)/?$")

    /**
     * True when this is one of OUR web URLs. Such a link is never handed back to
     * [android.content.Intent.ACTION_VIEW]: the App Link filter would route it straight
     * back to this app, round and round.
     */
    fun isSiteUrl(raw: String?): Boolean {
        if (!isWebUrl(raw)) return false
        val uri = runCatching { java.net.URI(raw!!.trim()) }.getOrNull() ?: return false
        return hostOf(uri) == SITE_HOST
    }

    /** "WWW.Haraan.app" → "haraan.app". Null when the URL carries no host. */
    private fun hostOf(uri: java.net.URI): String? =
        uri.host?.lowercase()?.removePrefix("www.")

    /** True when the payload is a web URL rather than an app-scheme link. */
    fun isWebUrl(raw: String?): Boolean {
        val link = raw?.trim()?.lowercase() ?: return false
        return link.startsWith("http://") || link.startsWith("https://")
    }

    /**
     * True when a web URL must be handed to the browser: anything this app can't show,
     * haraan.app's own /control, /legal and checkout pages included.
     */
    fun opensInBrowser(raw: String?): Boolean = isWebUrl(raw) && parse(raw) == null
}

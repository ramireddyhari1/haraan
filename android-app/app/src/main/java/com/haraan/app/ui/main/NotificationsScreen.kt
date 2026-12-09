package com.haraan.app.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonAddAlt1
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haraan.app.data.ApiConfig
import com.haraan.app.data.NotificationInbox
import com.haraan.app.data.NotificationItem
import com.haraan.app.data.NotificationRepository
import com.haraan.app.data.NotificationUnread
import com.haraan.app.data.RealtimeBus
import com.haraan.app.data.TokenStore
import com.haraan.app.ui.components.AutoRefresh
import com.haraan.app.ui.components.HaraanPullRefreshBox
import com.haraan.app.ui.pressable
import com.haraan.app.ui.theme.HaraanColors
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/**
 * The in-app notification inbox — a full page, not a sheet.
 *
 * It used to be a ModalBottomSheet half-covering whatever was behind it, with the list
 * capped at 520dp and nowhere to pull-refresh. Alerts is a bottom-bar destination on the
 * ActionBoard, so it now reads like one: its own header, the whole screen, day sections,
 * an All / Unread filter and pull-to-refresh.
 *
 * Backed by /api/notifications: the Haraan team composes messages in /control targeted at a
 * segment (everyone / district / state / sport / a user); open apps refetch live via the
 * Reverb `notifications` signal. Opening the page marks everything read (and clears the bell
 * dot); the rows that were unread on arrival keep their blue tint for this visit, under a
 * "New" heading, so nothing vanishes from under the eye. A notice with a link opens it.
 *
 * As a tab (`showBack = false`) the floating nav stays on screen and the Scaffold body has
 * already inset the status bar; as a pushed screen (the header bell) it insets itself and
 * draws a back arrow.
 */
@Composable
fun NotificationsScreen(
    onClose: () -> Unit,
    /** True when this is a pushed screen: pad for the status bar and show a back arrow. */
    showBack: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { NotificationRepository() }
    // null = still loading; then a snapshot (possibly empty).
    var inbox by remember { mutableStateOf<NotificationInbox?>(null) }
    // Ids that were unread when they first reached this page — they stay "New" while it's
    // open, even after the server marks them read.
    val freshIds = remember { mutableStateListOf<Long>() }
    // false = All, true = the ones that were new this visit. Two states only: that is all
    // our data honestly supports.
    var unreadOnly by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var refreshFailed by remember { mutableStateOf(false) }

    suspend fun load(): Boolean {
        val token = TokenStore.getToken(context)
        if (token == null) {
            inbox = NotificationInbox(0, emptyList())
            return true
        }
        val loaded = runCatching { repo.getInbox(token) }.getOrNull()
        if (loaded == null) {
            // Keep what's showing on a failed live refresh; only the first load falls back to empty.
            if (inbox == null) inbox = NotificationInbox(0, emptyList())
            return false
        }
        loaded.items.filter { !it.read && it.id !in freshIds }.forEach { freshIds.add(it.id) }
        inbox = loaded
        NotificationUnread.clear()
        if (loaded.unread > 0) runCatching { repo.markRead(token, null) }
        return true
    }

    LaunchedEffect(Unit) { load() }
    // A message sent while the page is open drops straight in.
    LaunchedEffect(Unit) {
        RealtimeBus.updates
            .filter { it == "notifications" || it == RealtimeBus.RECONNECTED }
            .collect { load() }
    }
    BackHandler { onClose() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .then(if (showBack) Modifier.statusBarsPadding() else Modifier),
    ) {
        val current = inbox
        val newCount = freshIds.size

        // ── Header ───────────────────────────────────────────────────────────
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = if (showBack) 12.dp else 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBack) {
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(HaraanColors.Field).pressable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        "Back",
                        tint = HaraanColors.TextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "Notifications",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = HaraanColors.TextPrimary,
                )
                val line = when {
                    current == null -> "Loading…"
                    newCount > 0 -> "$newCount new"
                    current.items.isEmpty() -> "Nothing yet"
                    else -> "All caught up"
                }
                Text(line, fontSize = 12.sp, color = HaraanColors.TextMuted, modifier = Modifier.padding(top = 1.dp))
            }
            if (newCount > 0) {
                Text(
                    "$newCount",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(HaraanColors.EventsBlue)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }

        // ── All / Unread ─────────────────────────────────────────────────────
        // Only worth showing once there is something to filter.
        if (current != null && current.items.isNotEmpty() && newCount > 0) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterPill("All", selected = !unreadOnly) { unreadOnly = false }
                FilterPill("Unread · $newCount", selected = unreadOnly) { unreadOnly = true }
            }
        } else {
            Spacer(Modifier.height(6.dp))
        }

        HaraanPullRefreshBox(
            isRefreshing = refreshing,
            lastFailed = refreshFailed,
            onRefresh = {
                if (!refreshing) {
                    refreshing = true
                    scope.launch {
                        val started = System.currentTimeMillis()
                        val ok = load()
                        val elapsed = System.currentTimeMillis() - started
                        if (elapsed < 900) kotlinx.coroutines.delay(900 - elapsed)
                        refreshFailed = !ok
                        refreshing = false
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                current == null -> NotificationsLoading()
                current.items.isEmpty() -> NotificationsEmpty()
                else -> {
                    val fresh = current.items.filter { it.id in freshIds }
                    val earlier = current.items.filter { it.id !in freshIds }
                    // Bottom clearance: the floating nav sits over this page when it is a tab.
                    val bottomPad = if (showBack) 32.dp else 120.dp
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = bottomPad),
                    ) {
                        if (fresh.isNotEmpty()) {
                            item(key = "h-new") { SectionLabel("New") }
                            groupRewards(fresh).forEach { group ->
                                item(key = group.first().id) {
                                    NoticeEntry(group, isNew = true, context = context, onClose = onClose)
                                }
                            }
                        }
                        if (!unreadOnly) {
                            // Older notices read as a timeline: Today, Yesterday, then the rest.
                            var lastBucket = ""
                            groupRewards(earlier).forEach { group ->
                                val notice = group.first()
                                val bucket = dayBucket(notice.createdAt)
                                if (bucket != lastBucket) {
                                    lastBucket = bucket
                                    item(key = "h-$bucket-${notice.id}") { SectionLabel(bucket) }
                                }
                                item(key = notice.id) {
                                    NoticeEntry(group, isNew = false, context = context, onClose = onClose)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Keeps [NotificationUnread] honest so the bell can show a real dot: fetches the count
 * whenever the app comes to the foreground, and again on the Reverb `notifications`
 * signal (a new message composed in /control) or a socket reconnect. Put it once in
 * the signed-in shell.
 */
@Composable
fun NotificationUnreadSync(token: String) {
    if (token.isBlank()) return
    val repo = remember { NotificationRepository() }
    AutoRefresh(intervalMs = 0L, refreshOnResume = true, token) {
        runCatching { repo.getInbox(token) }.getOrNull()?.let { NotificationUnread.set(it.unread) }
    }
    LaunchedEffect(token) {
        RealtimeBus.updates
            .filter { it == "notifications" || it == RealtimeBus.RECONNECTED }
            .collect {
                runCatching { repo.getInbox(token) }.getOrNull()?.let { NotificationUnread.set(it.unread) }
            }
    }
}

@Composable
private fun FilterPill(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (selected) Color.White else HaraanColors.TextSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) HaraanColors.GameHubDeep else HaraanColors.Field)
            .pressable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        color = HaraanColors.TextMuted,
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White)
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
    )
}

@Composable
private fun NotificationsLoading() {
    Box(
        modifier = Modifier.fillMaxSize().padding(vertical = 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(strokeWidth = 2.dp, color = HaraanColors.GameHubDeep)
    }
}

/**
 * A notice with a link opens it the way its push would have: a web URL in the browser, an
 * in-app link through [com.haraan.app.push.DeepLinkState] (e.g. a player's match rewards).
 */
private fun openLink(context: android.content.Context, link: String, onDismiss: () -> Unit) {
    if (com.haraan.app.push.DeepLinks.isWebUrl(link)) {
        com.haraan.app.ui.openExternalUrl(context, link)
    } else {
        com.haraan.app.push.DeepLinkState.set(link)
    }
    onDismiss()
}

/**
 * What a notice is about. Decided from the server's `source` first, then the deep link, then
 * the words — never invented: every branch here maps to a real sender in the backend
 * (RewardNotifier, MatchJoinController, the host-follower fan-out, the /control composer).
 */
private enum class NoticeKind { Reward, JoinRequest, Squad, Event, Chat, Announcement }

private data class NoticeStyle(
    val kind: NoticeKind,
    /** The small caps line above the title: what sort of thing this is. */
    val label: String,
    val accent: Color,
    val tint: Color,
    val glyph: ImageVector,
    /** What the card's button says when the notice links somewhere. */
    val action: String,
)

private fun classify(item: NotificationItem): NoticeStyle {
    val link = item.deepLink
    val target = com.haraan.app.push.DeepLinks.parse(link)
    val words = (item.title + " " + item.body).lowercase()
    val amber = Color(0xFFA16207)
    return when {
        // Badges, streaks, XP and claimable rewards — RewardNotifier stamps source=rewards.
        item.source == "rewards" || target is com.haraan.app.push.DeepLinkTarget.MatchRewards ->
            NoticeStyle(NoticeKind.Reward, "Reward", amber, HaraanColors.WarningTint, Icons.Filled.EmojiEvents, "View rewards")
        target is com.haraan.app.push.DeepLinkTarget.Chat ->
            NoticeStyle(NoticeKind.Chat, "Message", HaraanColors.EventsBlue, HaraanColors.AccentTint, Icons.Filled.ChatBubble, "Open chat")
        // Someone asking to get into your match: the one notice that is about a person.
        words.contains("wants to join") || words.contains("join request") ->
            NoticeStyle(NoticeKind.JoinRequest, "Join request", HaraanColors.EventsBlue, HaraanColors.AccentTint, Icons.Filled.PersonAddAlt1, "Review request")
        // The answer to one, or a player walking in with the match code.
        words.contains("you're in") || words.contains("joined") ->
            NoticeStyle(NoticeKind.Squad, "Squad", HaraanColors.Success, HaraanColors.SuccessTint, Icons.Filled.Groups, "View match")
        target is com.haraan.app.push.DeepLinkTarget.GameHub || target is com.haraan.app.push.DeepLinkTarget.CreateMatch ->
            NoticeStyle(NoticeKind.Squad, "Match", HaraanColors.GameHubDeep, HaraanColors.AccentTint, Icons.Filled.SportsCricket, "Open match")
        target is com.haraan.app.push.DeepLinkTarget.Events || words.contains("event") ->
            NoticeStyle(NoticeKind.Event, "Event", HaraanColors.EventsBlue, HaraanColors.AccentTint, Icons.Filled.ConfirmationNumber, "Open event")
        else ->
            NoticeStyle(NoticeKind.Announcement, "From Haraan", HaraanColors.GameHubDeep, HaraanColors.Field, Icons.Filled.Campaign, linkLabel(link))
    }
}

/** One row of the list: a run of rewards from one match, or any single notice. */
@Composable
private fun NoticeEntry(
    group: List<NotificationItem>,
    isNew: Boolean,
    context: android.content.Context,
    onClose: () -> Unit,
) {
    val first = group.first()
    val open = first.deepLink?.let { link -> { openLink(context, link, onClose) } }
    val kind = classify(first).kind
    if (kind == NoticeKind.Reward && rewardMatch(first) != null) {
        RewardCard(group, isNew = isNew, onOpen = open)
    } else if (kind == NoticeKind.JoinRequest || kind == NoticeKind.Squad) {
        PersonCard(first, isNew = isNew, onOpen = open)
    } else {
        NotificationCard(first, isNew = isNew, onOpen = open)
    }
}

/**
 * Rewards from the same match on the same day become one entry. RewardNotifier sends one
 * message per event (the finish, then the result being confirmed), so a single match used to
 * stack up as two or three identical "New badge unlocked" cards.
 */
private fun groupRewards(list: List<NotificationItem>): List<List<NotificationItem>> {
    val out = mutableListOf<MutableList<NotificationItem>>()
    list.forEach { n ->
        val last = out.lastOrNull()?.first()
        val match = if (classify(n).kind == NoticeKind.Reward) rewardMatch(n) else null
        if (last != null && match != null && rewardMatch(last) == match &&
            classify(last).kind == NoticeKind.Reward && dayBucket(last.createdAt) == dayBucket(n.createdAt)
        ) {
            out.last().add(n)
        } else {
            out.add(mutableListOf(n))
        }
    }
    return out
}

/** "Power vs Current: 1 reward · new badge: 10 Matches" → "Power vs Current". */
private fun rewardMatch(item: NotificationItem): String? =
    item.body.trim().substringBefore(": ", "").trim().takeIf { it.isNotEmpty() }

/** The pieces after the match, split on " · ". */
private fun rewardParts(item: NotificationItem): List<String> =
    item.body.trim().substringAfter(": ", "").split(" · ").map { it.trim() }.filter { it.isNotEmpty() }

/** One thing won, as the card shows it. */
private data class Won(val name: String, val figure: String?, val unit: String?)

/** Every badge and streak in the group, in the order they came, without repeats. */
private fun wonIn(group: List<NotificationItem>): Pair<List<Won>, List<String>> {
    val won = linkedMapOf<String, Won>()
    val other = linkedSetOf<String>()
    group.forEach { n ->
        rewardParts(n).forEach { part ->
            val lower = part.lowercase()
            when {
                lower.startsWith("new badge:") -> part.substringAfter(":").split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { b ->
                    val num = Regex("\\d+").find(b)?.value
                    won.getOrPut(b.lowercase()) { Won(b.replaceFirstChar { it.uppercase() }, num, null) }
                }
                lower.endsWith("-week streak") -> {
                    val num = Regex("\\d+").find(part)?.value
                    won.getOrPut(lower) { Won("${num ?: ""}-week streak".trimStart('-'), num, "WK") }
                }
                else -> other.add(part.replaceFirstChar { it.uppercase() })
            }
        }
    }
    return won.values.toList() to other.toList()
}

/**
 * A reward, led by what was won. The old card spent its first three lines on "REWARD",
 * "New badge unlocked" and the match, and left the badge itself in a small chip under a big
 * button — every badge looked like a form letter. Now the medal and its name ARE the card;
 * the match and time sit under it, and the whole card opens the match rewards.
 */
@Composable
private fun RewardCard(group: List<NotificationItem>, isNew: Boolean, onOpen: (() -> Unit)?) {
    val first = group.first()
    val (won, other) = wonIn(group)
    val shape = RoundedCornerShape(18.dp)
    val headline = when {
        won.isNotEmpty() -> won.joinToString("  ·  ") { it.name }
        else -> first.title
    }
    val badges = won.count { it.unit != "WK" }
    val streak = won.any { it.unit == "WK" }
    val kicker = when {
        badges > 1 && streak -> "$badges new badges · streak kept"
        badges > 1 -> "$badges new badges"
        badges == 1 && streak -> "New badge · streak kept"
        badges == 1 -> "New badge"
        streak -> "Streak kept"
        else -> "Reward"
    }
    val time = first.createdAt?.let { formatNotificationTime(it) }.orEmpty()

    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(if (isNew) Color(0xFFFFFBEB) else Color.White)
                .border(1.dp, if (isNew) Color(0xFFF3DFA2) else HaraanColors.Hairline, shape)
                .pressable(onClick = onOpen ?: {})
                .padding(start = 14.dp, end = 10.dp, top = 14.dp, bottom = 14.dp),
        ) {
            MedalStack(won)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    kicker,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF8A5A0B),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    headline,
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Bold,
                    color = HaraanColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (other.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        other.joinToString(" · "),
                        fontSize = 12.5.sp,
                        color = HaraanColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.SportsCricket, null, tint = HaraanColors.TextMuted, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        listOfNotNull(rewardMatch(first), time.takeIf { it.isNotEmpty() }).joinToString("  ·  "),
                        fontSize = 12.sp,
                        color = HaraanColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (isNew) {
                Box(Modifier.padding(horizontal = 4.dp).size(7.dp).clip(CircleShape).background(Color(0xFFD97706)))
            }
            if (onOpen != null) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "View rewards",
                    tint = HaraanColors.TextMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * A join request or squad notice, in the reward card's shape: who, what they want, the match
 * and when — one tap to review. The old card stacked a caps label, a generic title, a fixture
 * chip and a big "Review request" pill, and the person was a letter in a corner.
 */
@Composable
private fun PersonCard(item: NotificationItem, isNew: Boolean, onOpen: (() -> Unit)?) {
    val style = classify(item)
    val who = personName(item)
    val shape = RoundedCornerShape(18.dp)
    val text = item.body.trim()
    val fixture = fixtureIn(text) ?: fixtureIn(item.title)
    // The player's own words, when they wrote any ("Looking for a game this weekend!").
    val said = text.split(" · ").map { it.trim() }
        .firstOrNull { it.isNotEmpty() && it != fixture && !it.contains(" wants to join") && !it.contains(" joined ") }
    val headline = when {
        who != null && style.kind == NoticeKind.JoinRequest && !item.title.contains(who) -> "$who wants to join"
        else -> item.title
    }
    val kicker = if (style.kind == NoticeKind.JoinRequest) "Join request" else style.label
    val time = item.createdAt?.let { formatNotificationTime(it) }.orEmpty()

    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(if (isNew) style.tint.copy(alpha = 0.55f) else Color.White)
                .border(1.dp, if (isNew) style.accent.copy(alpha = 0.22f) else HaraanColors.Hairline, shape)
                .pressable(onClick = onOpen ?: {})
                .padding(start = 14.dp, end = 10.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(style.tint),
                contentAlignment = Alignment.Center,
            ) {
                if (!who.isNullOrBlank()) {
                    Text(who.trim().take(1).uppercase(), fontSize = 19.sp, fontWeight = FontWeight.Bold, color = style.accent)
                } else {
                    Icon(style.glyph, null, tint = style.accent, modifier = Modifier.size(22.dp))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(kicker, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = style.accent)
                Spacer(Modifier.height(2.dp))
                Text(
                    headline,
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Bold,
                    color = HaraanColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!said.isNullOrEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "\u201C$said\u201D",
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = HaraanColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val meta = listOfNotNull(fixture, time.takeIf { it.isNotEmpty() })
                if (meta.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (fixture != null) {
                            Icon(Icons.Filled.SportsCricket, null, tint = HaraanColors.TextMuted, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(5.dp))
                        }
                        Text(
                            meta.joinToString("  ·  "),
                            fontSize = 12.sp,
                            color = HaraanColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (isNew) {
                Box(Modifier.padding(horizontal = 4.dp).size(7.dp).clip(CircleShape).background(style.accent))
            }
            if (onOpen != null) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = style.action,
                    tint = HaraanColors.TextMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * The first badge's medal, with "+N" for the rest. Overlapped medals were tried: the one
 * behind showed as a sliver with half a number, which looked broken; the names are all in
 * the headline anyway.
 */
@Composable
private fun MedalStack(won: List<Won>) {
    val size = 48.dp
    Box(Modifier.size(size + 6.dp)) {
        val lead = won.firstOrNull()
        Medal(lead?.figure, lead?.unit, Modifier.size(size))
        if (won.size > 1) {
            Text(
                "+${won.size - 1}",
                fontSize = 10.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White)
                    .padding(2.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF8A5A0B))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
    }
}

/**
 * The badge's mark: a flat amber disc with a thin gold ring and the badge's number. Flat on
 * purpose — shiny gradient coins and 3D trophies read as stickers here, and the number is the
 * news ("10" matches, "5" wins, a "2" week streak).
 */
@Composable
private fun Medal(figure: String?, unit: String?, modifier: Modifier = Modifier) {
    val ink = Color(0xFF7A4A06)
    Box(
        modifier
            .clip(CircleShape)
            .background(Color(0xFFFDF1D3))
            .border(1.5.dp, Color(0xFFE2B04C), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (figure != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    figure,
                    fontSize = if (figure.length > 2) 13.sp else 17.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ink,
                    fontFamily = com.haraan.app.theme.ArchivoDisplay,
                )
                if (unit != null) {
                    Text(unit, fontSize = 7.sp, lineHeight = 8.sp, fontWeight = FontWeight.ExtraBold, color = ink, letterSpacing = 0.6.sp)
                }
            }
        } else {
            Icon(Icons.Filled.EmojiEvents, null, tint = ink, modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * One notice as a card of its own kind.
 *
 * Every notice used to be the same grey slab with the same words, so a badge you earned and a
 * stranger asking to join your match looked identical. Each kind now carries its own mark,
 * its own small-caps label, and the one line that matters for it: a reward breaks its body
 * into the match it came from and a chip per thing you won; a join request leads with who is
 * asking and what they said; a notice with a picture leads with the picture.
 */
@Composable
private fun NotificationCard(item: NotificationItem, isNew: Boolean, onOpen: (() -> Unit)? = null) {
    var expanded by remember(item.id) { mutableStateOf(false) }
    // A card with a link opens it; one without expands a long body instead.
    val tap: (() -> Unit) = onOpen ?: { expanded = !expanded }
    val style = classify(item)
    val shape = RoundedCornerShape(18.dp)
    val image = item.imageUrl?.let { resolveImageUrl(it) }

    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(if (isNew) style.tint.copy(alpha = 0.55f) else Color.White)
                .border(1.dp, if (isNew) style.accent.copy(alpha = 0.22f) else HaraanColors.Hairline, shape)
                .pressable(onClick = tap),
        ) {
            // A notice that came with a picture leads with it: a poster is the message.
            if (image != null) {
                AsyncImage(
                    model = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(Color(0xFFE6EBF2)),
                )
            }
            Row(Modifier.padding(14.dp)) {
                NoticeMark(item, style)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            style.label.uppercase(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp,
                            color = style.accent,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.weight(1f))
                        val time = item.createdAt?.let { formatNotificationTime(it) }.orEmpty()
                        if (time.isNotEmpty()) {
                            Text(time, fontSize = 11.sp, color = HaraanColors.TextMuted)
                        }
                        if (isNew) {
                            Spacer(Modifier.width(7.dp))
                            Box(Modifier.size(7.dp).clip(CircleShape).background(style.accent))
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        item.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        color = HaraanColors.TextPrimary,
                    )
                    when (style.kind) {
                        NoticeKind.Reward -> RewardLines(item.body, style.accent)
                        NoticeKind.JoinRequest, NoticeKind.Squad -> PeopleLines(item.body, style.accent)
                        else -> if (item.body.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                item.body,
                                fontSize = 13.sp,
                                color = HaraanColors.TextSecondary,
                                lineHeight = 19.sp,
                                maxLines = if (expanded) Int.MAX_VALUE else 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (onOpen != null) {
                        Spacer(Modifier.height(11.dp))
                        ActionPill(style.action, style.accent, if (isNew) Color.White.copy(alpha = 0.7f) else style.tint)
                    }
                }
            }
        }
    }
}

/**
 * The card's mark. A join request is about a person, so it shows that person's initial the way
 * every other player in the app is shown; everything else gets its kind's glyph.
 */
@Composable
private fun NoticeMark(item: NotificationItem, style: NoticeStyle) {
    val who = if (style.kind == NoticeKind.JoinRequest || style.kind == NoticeKind.Squad) personName(item) else null
    if (!who.isNullOrBlank()) {
        Box(
            modifier = Modifier.size(42.dp).clip(CircleShape).background(style.tint),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                who.trim().take(1).uppercase(),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = style.accent,
            )
        }
    } else {
        Box(
            modifier = Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(style.tint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(style.glyph, contentDescription = null, tint = style.accent, modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * A reward body is written by RewardNotifier as "Home vs Away: 2 rewards · new badge: X".
 * Read that back: the match on its own quiet line, then one chip per thing you actually won.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RewardLines(body: String, accent: Color) {
    val text = body.trim()
    if (text.isEmpty()) return
    val match = text.substringBefore(": ", "").trim()
    val parts = if (match.isEmpty()) emptyList() else text.substringAfter(": ").split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.isEmpty()) {
        Spacer(Modifier.height(4.dp))
        Text(text, fontSize = 13.sp, color = HaraanColors.TextSecondary, lineHeight = 19.sp)
        return
    }
    Spacer(Modifier.height(5.dp))
    Text(match, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = HaraanColors.TextSecondary)
    Spacer(Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        parts.forEach { part ->
            Text(
                part.replaceFirstChar { c -> c.uppercase() },
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(accent.copy(alpha = 0.10f))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            )
        }
    }
}

/**
 * A join request or squad notice: the match it is about as a chip, and anything the player
 * actually wrote kept as their own words.
 */
@Composable
private fun PeopleLines(body: String, accent: Color) {
    val text = body.trim()
    if (text.isEmpty()) return
    val fixture = fixtureIn(text)
    // What's left once the fixture and the "X wants to join" scaffolding are taken out is the
    // player's own message ("Looking for a game this weekend!"), which is worth keeping.
    val said = text
        .split(" · ")
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() && it != fixture && !it.contains(" wants to join") && !it.contains(" joined ") }
    if (!said.isNullOrEmpty()) {
        Spacer(Modifier.height(5.dp))
        Text(said, fontSize = 13.sp, color = HaraanColors.TextSecondary, lineHeight = 19.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
    if (fixture != null) {
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(accent.copy(alpha = 0.10f))
                .padding(horizontal = 9.dp, vertical = 4.dp),
        ) {
            Icon(Icons.Filled.SportsCricket, null, tint = accent, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(5.dp))
            Text(fixture, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = accent)
        }
    }
}

/** The card's one button: quiet, but unmistakably a thing to press. */
@Composable
private fun ActionPill(text: String, accent: Color, background: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
    ) {
        Text(text, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = accent)
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * The match a person notice is about: "FFF vs HH" out of "TEST VENUE 1 wants to join FFF vs
 * HH" or "HARIHARAN joined Reds in FFF vs HH with your match code." Walks out from " vs "
 * and cuts the sentence off each side, because a plain regex happily swallows the words
 * before it ("1 wants to join FFF vs HH"). Null when nothing sensible is left.
 */
private fun fixtureIn(text: String): String? {
    val at = text.indexOf(" vs ")
    if (at < 0) return null
    var home = text.substring(0, at)
    listOf(" wants to join ", " joined ", " to join ", " · ", ": ", " in ", "! ").forEach { sep ->
        val k = home.lastIndexOf(sep)
        if (k >= 0) home = home.substring(k + sep.length)
    }
    var away = text.substring(at + 4)
    listOf("·", ".", ",", ";", " with ", " was", " is ", " on ").forEach { sep ->
        val k = away.indexOf(sep)
        if (k >= 0) away = away.substring(0, k)
    }
    home = home.trim()
    away = away.trim()
    if (home.isEmpty() || away.isEmpty() || home.length > 28 || away.length > 28) return null
    return "$home vs $away"
}

/**
 * Who a person notice is about: "Test User wants to join …" / "HARIHARAN wants to join …".
 * Null when the copy names nobody, which is what sends the card back to its glyph.
 */
private fun personName(item: NotificationItem): String? {
    val from = listOf(item.title, item.body)
        .map { it.trim() }
        .firstOrNull { it.contains(" wants to join") || it.contains(" joined ") }
        ?: return null
    val name = if (from.contains(" wants to join")) from.substringBefore(" wants to join") else from.substringBefore(" joined ")
    val clean = name.trim().trim('"', '’', '\'')
    return clean.takeIf { it.isNotEmpty() && it.length <= 40 && !it.contains(':') }
}

/** The quiet action line on a plain notice: "Open link" for the web, "View" in-app. */
private fun linkLabel(link: String?): String =
    if (com.haraan.app.push.DeepLinks.isWebUrl(link)) "Open link" else "View"

/** The composer takes a URL; tolerate a bare storage path by resolving it against the API host. */
private fun resolveImageUrl(raw: String): String? {
    val url = raw.trim()
    if (url.isEmpty()) return null
    if (url.startsWith("http://") || url.startsWith("https://")) return url
    return ApiConfig.BASE_URL.trimEnd('/') + "/" + url.trimStart('/')
}

@Composable
private fun NotificationsEmpty() {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(84.dp).clip(CircleShape).background(Color(0xFFEFF3F8)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.NotificationsNone,
                contentDescription = null,
                tint = HaraanColors.GameHubDeep,
                modifier = Modifier.size(38.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text("You're all caught up", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = HaraanColors.TextPrimary)
        Spacer(Modifier.height(7.dp))
        Text(
            "We'll let you know here about match invites, booking updates and new events near you.",
            fontSize = 13.sp,
            color = HaraanColors.TextSecondary,
            lineHeight = 19.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/** The day heading a notice falls under: "Today" / "Yesterday" / "This week" / "Earlier". */
private fun dayBucket(iso: String?): String {
    val days = daysAgo(iso) ?: return "Earlier"
    return when {
        days <= 0 -> "Today"
        days == 1 -> "Yesterday"
        days <= 6 -> "This week"
        days <= 30 -> "This month"
        else -> "Earlier"
    }
}

/** Whole days between a notice and now; null when the stamp can't be read. */
private fun daysAgo(iso: String?): Int? = runCatching {
    val text = iso ?: return@runCatching null
    val en = java.util.Locale.ENGLISH
    val instant = runCatching {
        java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", en).parse(text.replace(Regex("\\.\\d+"), ""))
    }.getOrNull() ?: java.text.SimpleDateFormat("yyyy-MM-dd", en).parse(text.take(10)) ?: return@runCatching null
    val midnight = { millis: Long ->
        java.util.Calendar.getInstance().apply {
            timeInMillis = millis
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    ((midnight(System.currentTimeMillis()) - midnight(instant.time)) / 86_400_000L).toInt()
}.getOrNull()

/**
 * ISO-8601 (`2026-07-15T09:43:18+00:00`) → "Just now" / "12m" / "3h" / "Yesterday" /
 * "Tue" (this week) / "5 Jul" / "5 Jul 2025". Best-effort, never throws. SimpleDateFormat,
 * not java.time, because minSdk is 24 without desugaring.
 */
private fun formatNotificationTime(iso: String): String = runCatching {
    val en = java.util.Locale.ENGLISH
    val instant = runCatching { java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", en).parse(iso.replace(Regex("\\.\\d+"), "")) }.getOrNull()
        ?: java.text.SimpleDateFormat("yyyy-MM-dd", en).parse(iso.take(10))
        ?: return@runCatching ""
    val now = System.currentTimeMillis()
    val mins = (now - instant.time) / 60_000L
    val cal = java.util.Calendar.getInstance()
    val today = cal.apply { timeInMillis = now }.get(java.util.Calendar.DAY_OF_YEAR) to cal.get(java.util.Calendar.YEAR)
    val then = java.util.Calendar.getInstance().apply { time = instant }
    val dayDiff = daysAgo(iso) ?: 0
    when {
        mins < 1 -> "Just now"
        mins < 60 -> "${mins}m"
        dayDiff == 0 -> "${mins / 60}h"
        dayDiff == 1 -> "Yesterday"
        dayDiff in 2..6 -> java.text.SimpleDateFormat("EEE", en).format(instant)
        then.get(java.util.Calendar.YEAR) == today.second -> java.text.SimpleDateFormat("d MMM", en).format(instant)
        else -> java.text.SimpleDateFormat("d MMM yyyy", en).format(instant)
    }
}.getOrDefault("")

// The old "My Schedule" sheet lived here: a second surface over the same
// /api/bookings data, and the only place an entry pass could actually be opened.
// Bookings now have exactly one home — the account screen's Tickets lane — and the
// header calendar icon opens it directly.

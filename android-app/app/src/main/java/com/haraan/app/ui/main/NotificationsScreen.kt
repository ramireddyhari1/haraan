package com.haraan.app.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonAddAlt1
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
    // Requests that were waiting for an answer on this visit. They keep their place once
    // answered, so the row says "Accepted" where the buttons were instead of jumping away.
    val askedIds = remember { mutableStateListOf<Long>() }
    // null = everything; else only that kind of notice.
    var filter by remember { mutableStateOf<AlertGroup?>(null) }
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
        loaded.items.filter { it.join?.open == true && it.id !in askedIds }.forEach { askedIds.add(it.id) }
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

        // ── Header ───────────────────────────────────────────────────────────
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = if (showBack) 12.dp else 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBack) {
                Box(
                    Modifier.size(38.dp).clip(CircleShape).pressable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        "Back",
                        tint = HaraanColors.TextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
            }
            Text(
                "Notifications",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 25.sp,
                color = HaraanColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
        }

        // ── What it's about: All · Players · Rewards · Matches · From Haraan ──
        // A chip shows only when there is something under it.
        val present = current?.items?.map { groupOf(it) }?.toSet().orEmpty()
        if (present.size > 1) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterPill("All", selected = filter == null) { filter = null }
                AlertGroup.entries.filter { it in present }.forEach { g ->
                    FilterPill(g.label, selected = filter == g) { filter = if (filter == g) null else g }
                }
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
                    val shown = current.items.filter { filter == null || groupOf(it) == filter }
                    val asks = shown.filter { it.id in askedIds }
                    val fresh = shown.filter { it.id in freshIds && it.id !in askedIds }
                    val earlier = shown.filter { it.id !in freshIds && it.id !in askedIds }
                    // Bottom clearance: the floating nav sits over this page when it is a tab.
                    val bottomPad = if (showBack) 32.dp else 120.dp
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = bottomPad),
                    ) {
                        if (asks.isNotEmpty()) {
                            item(key = "h-asks") { SectionLabel("Needs your reply") }
                            asks.forEach { ask ->
                                item(key = ask.id) {
                                    PersonRow(ask, isNew = ask.id in freshIds, onOpen = ask.deepLink?.let { l -> { openLink(context, l, onClose) } }, onSettled = { load() })
                                }
                            }
                        }
                        if (fresh.isNotEmpty()) {
                            item(key = "h-new") { SectionLabel("New") }
                            groupRewards(fresh).forEach { group ->
                                item(key = group.first().id) {
                                    NoticeEntry(group, isNew = true, context = context, onClose = onClose)
                                }
                            }
                        }
                        run {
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
        fontSize = 13.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (selected) Color.White else HaraanColors.TextPrimary,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) HaraanColors.EventsBlue else HaraanColors.Field)
            .pressable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        color = HaraanColors.TextPrimary,
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White)
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp),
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
private enum class NoticeKind { Reward, Match, JoinRequest, Squad, Event, Chat, Announcement }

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
        // Your own match: starting soon, started, how it ended, the XP it gave (MatchNotifier).
        item.source == "milestone" || item.source == "match_xp" || item.source == "top_score" ->
            NoticeStyle(NoticeKind.Match, "Match", amber, HaraanColors.WarningTint, Icons.Filled.EmojiEvents, "Open match")
        item.source == "match_soon" || item.source == "match_start" || item.source == "match_result" || item.source == "comeback" ->
            NoticeStyle(NoticeKind.Match, "Match", HaraanColors.GameHubDeep, HaraanColors.AccentTint, Icons.Filled.SportsCricket, "Open match")
        // Badges, streaks, XP and claimable rewards — RewardNotifier stamps source=rewards.
        item.source == "rewards" || target is com.haraan.app.push.DeepLinkTarget.MatchRewards ->
            NoticeStyle(NoticeKind.Reward, "Reward", amber, HaraanColors.WarningTint, Icons.Filled.EmojiEvents, "View rewards")
        target is com.haraan.app.push.DeepLinkTarget.Chat ->
            NoticeStyle(NoticeKind.Chat, "Message", HaraanColors.EventsBlue, HaraanColors.AccentTint, Icons.Filled.ChatBubble, "Open chat")
        // Someone asking to get into your match: the one notice that is about a person.
        // ("Join request update" is the answer to your own, and has nothing to review.)
        words.contains("wants to join") ->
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

/** The player alerts the server writes with the other player's face (SocialNotifier, RankPassNotifier). */
private val PLAYER_ALERTS = setOf("follow", "congrats", "like", "comment", "rank_pass")

private fun isPlayerAlert(item: NotificationItem) = item.source in PLAYER_ALERTS

/** The filter chips: what a notice is about, in words a player uses. */
private enum class AlertGroup(val label: String) { Players("Players"), Rewards("Rewards"), Matches("Matches"), Updates("From Haraan") }

private fun groupOf(item: NotificationItem): AlertGroup = when {
    isPlayerAlert(item) -> AlertGroup.Players
    else -> when (classify(item).kind) {
        NoticeKind.Reward -> AlertGroup.Rewards
        NoticeKind.Match, NoticeKind.JoinRequest, NoticeKind.Squad, NoticeKind.Chat -> AlertGroup.Matches
        else -> AlertGroup.Updates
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
    when {
        isPlayerAlert(first) -> PlayerAlertRow(first, isNew, open, context, onClose)
        kind == NoticeKind.Reward && rewardMatch(first) != null -> RewardRow(group, isNew, open)
        kind == NoticeKind.JoinRequest || kind == NoticeKind.Squad -> PersonRow(first, isNew, open)
        else -> UpdateRow(first, isNew, open)
    }
}

/**
 * The shape every row shares, Instagram-style: a 52dp mark on the left, one block of text
 * that reads as a sentence, and at most one quiet thing on the right. No card, no border —
 * a new row is told apart by a faint blue wash, nothing louder.
 */
@Composable
private fun AlertRowFrame(
    isNew: Boolean,
    onOpen: (() -> Unit)?,
    leading: @Composable BoxScope.() -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isNew) Color(0xFFF4F8FF) else Color.White)
            .pressable(onClick = onOpen ?: {})
            .padding(horizontal = 16.dp, vertical = 11.dp),
    ) {
        Box(Modifier.size(54.dp), contentAlignment = Alignment.Center, content = leading)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), content = content)
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        } else if (isNew) {
            Spacer(Modifier.width(10.dp))
            Box(Modifier.size(8.dp).clip(CircleShape).background(HaraanColors.EventsBlue))
        }
    }
}

/** "**Name** did a thing  2h" — the sentence every row reads as. */
@Composable
private fun AlertSentence(lead: String, rest: String, time: String, maxLines: Int = 3) {
    val text = androidx.compose.ui.text.buildAnnotatedString {
        if (lead.isNotEmpty()) {
            pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold, color = HaraanColors.TextPrimary))
            append(lead)
            pop()
            if (rest.isNotEmpty()) append(" ")
        }
        append(rest)
        if (time.isNotEmpty()) {
            pushStyle(androidx.compose.ui.text.SpanStyle(color = HaraanColors.TextSecondary))
            append("  ")
            append(time.replace(' ', '\u00A0')) // "23 Aug" never breaks in two
            pop()
        }
    }
    Text(
        text,
        fontSize = 14.5.sp,
        lineHeight = 20.sp,
        color = HaraanColors.TextPrimary,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A face: the photo when there is one, else the initial on a quiet blue disc. */
@Composable
private fun PersonFace(name: String?, photo: String?, size: androidx.compose.ui.unit.Dp = 52.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(HaraanColors.AccentTint),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name?.trim()?.take(1)?.uppercase().orEmpty(),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = HaraanColors.EventsBlue,
        )
        val url = photo?.let { resolveImageUrl(it) }
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/**
 * Someone did something to you: followed you, congratulated you, liked or commented on your
 * photo. Their face leads, a small mark on it says what they did, and a follow offers
 * "Follow back" right in the row.
 */
@Composable
private fun PlayerAlertRow(
    item: NotificationItem,
    isNew: Boolean,
    onOpen: (() -> Unit)?,
    context: android.content.Context,
    onClose: () -> Unit,
) {
    val (glyph, tint) = when (item.source) {
        "follow" -> Icons.Filled.PersonAddAlt1 to HaraanColors.EventsBlue
        "congrats" -> Icons.Filled.EmojiEvents to Color(0xFFD97706)
        "like" -> Icons.Filled.Favorite to Color(0xFFE11D48)
        "rank_pass" -> Icons.Filled.EmojiEvents to HaraanColors.EventsBlue
        else -> Icons.Filled.ChatBubble to HaraanColors.EventsBlue
    }
    val time = item.createdAt?.let { formatNotificationTime(it) }.orEmpty()
    AlertRowFrame(
        isNew = isNew,
        onOpen = onOpen,
        leading = {
            PersonFace(item.title, item.imageUrl)
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(tint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(glyph, null, tint = Color.White, modifier = Modifier.size(11.dp))
            }
        },
        trailing = when {
            item.source == "follow" && item.actorId != null -> {
                { FollowBackButton(item) }
            }
            item.source == "congrats" && onOpen != null -> {
                { SmallButton("Reply", filled = false, onClick = onOpen) }
            }
            else -> null
        },
    ) {
        AlertSentence(item.title, item.body, time)
    }
}

/** Follow back, in place — the server decides the final state, a failure rolls back. */
@Composable
private fun FollowBackButton(item: NotificationItem) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { com.haraan.app.data.PlayerRepository() }
    var following by remember(item.id) { mutableStateOf(item.following == true) }
    var busy by remember(item.id) { mutableStateOf(false) }
    SmallButton(
        if (following) "Following" else "Follow back",
        filled = !following,
        onClick = {
            val token = TokenStore.getToken(context) ?: return@SmallButton
            val actor = item.actorId ?: return@SmallButton
            if (busy) return@SmallButton
            busy = true
            val want = !following
            following = want
            scope.launch {
                val settled = runCatching { repo.setFollowing(token, actor, want) }.getOrNull()
                following = settled ?: !want
                busy = false
            }
        },
    )
}

@Composable
private fun SmallButton(text: String, filled: Boolean, onClick: () -> Unit) {
    Text(
        text,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (filled) Color.White else HaraanColors.TextPrimary,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (filled) HaraanColors.EventsBlue else HaraanColors.Field)
            .pressable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** Badges and streaks from one match: the medal leads, the sentence names what you won. */
@Composable
private fun RewardRow(group: List<NotificationItem>, isNew: Boolean, onOpen: (() -> Unit)?) {
    val first = group.first()
    val (won, other) = wonIn(group)
    val badges = won.filter { it.unit != "WK" }
    val streak = won.firstOrNull { it.unit == "WK" }
    val lead = when {
        badges.size > 1 -> "${badges.size} new badges:"
        badges.size == 1 -> "New badge:"
        streak != null -> "Streak kept:"
        else -> first.title
    }
    val rest = buildList {
        if (badges.isNotEmpty()) add(badges.joinToString(", ") { it.name })
        if (streak != null) add(if (badges.isEmpty()) streak.name else "plus a ${streak.name}")
        if (won.isEmpty()) addAll(other)
    }.joinToString(" ")
    val time = first.createdAt?.let { formatNotificationTime(it) }.orEmpty()
    AlertRowFrame(
        isNew = isNew,
        onOpen = onOpen,
        leading = { RewardMedal(group, won, other, streakWeeks = streak?.figure?.toIntOrNull()) },
    ) {
        AlertSentence(lead, rest, time, maxLines = 2)
        rewardMatch(first)?.let { match ->
            Text(
                match,
                fontSize = 12.5.sp,
                color = HaraanColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/**
 * Someone asking to join your match, or joining it. A request still open is answered right
 * here; one that isn't says how it ended. [onSettled] re-reads the inbox after an answer.
 */
@Composable
private fun PersonRow(item: NotificationItem, isNew: Boolean, onOpen: (() -> Unit)?, onSettled: suspend () -> Unit = {}) {
    val style = classify(item)
    val who = personName(item)
    val time = item.createdAt?.let { formatNotificationTime(it) }.orEmpty()
    val text = item.body.trim().ifEmpty { item.title }
    val sentence = when {
        who != null && text.startsWith(who) -> text.removePrefix(who).trim()
        who != null && item.title.startsWith(who) -> item.title.removePrefix(who).trim()
        else -> text
    }
    AlertRowFrame(
        isNew = isNew,
        onOpen = onOpen,
        leading = { PersonFace(who ?: item.title, item.join?.avatar) },
        // Only an older server, which can't say where the request stands, still needs this.
        trailing = if (style.kind == NoticeKind.JoinRequest && item.join == null && onOpen != null) {
            { SmallButton("Review", filled = true, onClick = onOpen) }
        } else null,
    ) {
        AlertSentence(who.orEmpty(), sentence, time)
        val join = item.join
        if (join?.open == true) {
            JoinAnswer(join.requestId.orEmpty(), onSettled)
        } else if (join != null) {
            Text(
                joinOutcome(join),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (join.state == "accepted") HaraanColors.Success else HaraanColors.TextSecondary,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}

/** How a join request ended, in the owner's words. */
internal fun joinOutcome(join: com.haraan.app.data.JoinNotice): String = when (join.state) {
    "accepted" -> if (join.team != null) "Added to ${join.team}" else "Accepted"
    "declined" -> "Declined"
    "cancelled" -> "Request withdrawn"
    "ended" -> "Match is over"
    else -> "No longer open"
}

/** Accept or Decline, in the row. The server has the last word: the inbox is read again after. */
@Composable
private fun JoinAnswer(requestId: String, onSettled: suspend () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { com.haraan.app.data.MatchRepository() }
    var sending by remember(requestId) { mutableStateOf(false) }
    var failed by remember(requestId) { mutableStateOf(false) }
    fun answer(accept: Boolean) {
        val token = TokenStore.getToken(context) ?: return
        if (sending) return
        sending = true
        failed = false
        scope.launch {
            failed = !repo.respondToJoinRequest(token, requestId, accept)
            onSettled()
            sending = false
        }
    }
    Row(
        Modifier.padding(top = 8.dp).alpha(if (sending) 0.5f else 1f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SmallButton("Accept", filled = true) { answer(true) }
        SmallButton("Decline", filled = false) { answer(false) }
    }
    if (failed) {
        Text("Couldn't send your answer. Try again.", fontSize = 12.5.sp, color = Color(0xFFB91C1C), modifier = Modifier.padding(top = 4.dp))
    }
}

/**
 * A notice from Haraan or about a match or event: a quiet glyph tile, the title in bold and
 * the message after it. A notice with a picture shows it as a small square on the right, the
 * way a post thumbnail sits in other apps — not a banner that shoves the list down.
 */
@Composable
private fun UpdateRow(item: NotificationItem, isNew: Boolean, onOpen: (() -> Unit)?) {
    var expanded by remember(item.id) { mutableStateOf(false) }
    val style = classify(item)
    val image = item.imageUrl?.let { resolveImageUrl(it) }
    val time = item.createdAt?.let { formatNotificationTime(it) }.orEmpty()
    AlertRowFrame(
        isNew = isNew,
        onOpen = onOpen ?: { expanded = !expanded },
        leading = {
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(style.tint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(style.glyph, null, tint = style.accent, modifier = Modifier.size(22.dp))
            }
        },
        trailing = if (image != null) {
            {
                AsyncImage(
                    model = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)).background(HaraanColors.Field),
                )
            }
        } else null,
    ) {
        AlertSentence(item.title.trimEnd('.'), item.body, time, maxLines = if (expanded) Int.MAX_VALUE else 3)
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

/** "10 Matches", "4-Week Streak" → "10 matches", "4-week streak": counts read as a phrase, names keep their capitals. */
internal fun badgeWords(name: String): String =
    if (name.firstOrNull()?.isDigit() == true) name.lowercase() else name.replaceFirstChar { it.uppercase() }

/** Every badge and streak in the group, in the order they came, without repeats. */
private fun wonIn(group: List<NotificationItem>): Pair<List<Won>, List<String>> {
    val won = linkedMapOf<String, Won>()
    val other = linkedSetOf<String>()
    group.forEach { n ->
        rewardParts(n).forEach { part ->
            val lower = part.lowercase()
            when {
                lower.startsWith("new badge:") -> part.substringAfter(":").split(", ").map { it.trim() }.filter { it.isNotEmpty() }.forEach { b ->
                    val num = Regex("\\d+").find(b)?.value
                    won.getOrPut(b.lowercase()) { Won(badgeWords(b), num, null) }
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
 * The reward's medal: the round milestone coin the Showcase and Milestones draw
 * ([com.haraan.app.ui.matches.tabs.MedalCoin]), with the number that was reached on its face.
 * Its metal is the badge's tier, which the server looks up from the badge's name; a streak's
 * rises with the weeks. More than one → the first; the sentence beside it
 * counts and names them all.
 */
@Composable
private fun RewardMedal(group: List<NotificationItem>, won: List<Won>, other: List<String>, streakWeeks: Int?) {
    val art = group.flatMap { it.badges }
    val badge = won.firstOrNull { it.unit != "WK" }
    val tier = when {
        badge != null -> art.firstOrNull { it.name.equals(badge.name, ignoreCase = true) }?.tier ?: "bronze"
        streakWeeks != null -> when {
            streakWeeks >= 12 -> "platinum"
            streakWeeks >= 8 -> "gold"
            streakWeeks >= 4 -> "silver"
            else -> "bronze"
        }
        else -> "bronze"
    }
    val figure = when {
        badge != null -> com.haraan.app.ui.badges.medalFace(badge.name.substringBefore(" ×"), 0).first
        streakWeeks != null -> "$streakWeeks"
        // Rewards with no badge: how many ("2 rewards are ready to claim").
        else -> other.firstNotNullOfOrNull { Regex("\\d+").find(it)?.value } ?: "1"
    }
    com.haraan.app.ui.matches.tabs.MedalCoin(
        figure, word = "", tier = com.haraan.app.ui.badges.normalTier(tier), career = false, size = 52.dp,
    )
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
            "When someone follows you, congratulates you or asks to join your match, you'll see it here.",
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

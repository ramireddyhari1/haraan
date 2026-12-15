@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.haraan.app.ui.social

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.ui.res.painterResource
import com.haraan.app.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.animation.core.animateFloat
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import com.haraan.app.ui.components.AutoRefresh
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.filled.Block
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Close
import com.haraan.app.data.ChatMessage
import com.haraan.app.data.ChatThread
import com.haraan.app.data.SharedCard
import androidx.compose.material.icons.filled.Add
import androidx.compose.animation.animateContentSize
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import com.haraan.app.ui.Feel
import com.haraan.app.ui.pressable
import com.haraan.app.ui.theme.HaraanColors
import kotlinx.coroutines.launch

/**
 * The Chat destination: every conversation this player is in.
 *
 * Messaging is gated on a MUTUAL follow, which is why there is no "new message"
 * button here — you start a conversation from the person's profile, where the
 * relationship that permits it is visible. A compose button on this screen would open
 * a picker whose only honest contents are the people you already have threads with.
 *
 * The layout is a modern messaging list — search, an All / Unread filter, and rows that
 * surface the last-message time and a numeric unread badge. Everything shown is real:
 * there is no presence ring or "groups" lane because the backend models neither, and a
 * fabricated one would be worse than its absence.
 *
 * [showBack] is false when this renders as a bottom-bar TAB (the bar stays visible and
 * carries navigation, so a back arrow would be redundant) and true when it is a pushed
 * screen that owns its own way back. Hardware back still calls [onClose] either way.
 */
@Composable
fun ChatListScreen(
    load: suspend () -> com.haraan.app.data.DirectMessageRepository.ThreadsResult,
    onOpenThread: (ChatThread) -> Unit,
    onClose: () -> Unit,
    /** The signed-in account's username, shown as the title with a ▾ (null → "Messages"). */
    accountLabel: String? = null,
    /** Opens the account switcher. */
    onOpenAccounts: (() -> Unit)? = null,
    onNewGroup: () -> Unit = {},
    showBack: Boolean = true,
    /**
     * Requests from players asking to join one of your matches.
     *
     * These live here rather than under Scheduled because they are someone reaching OUT to
     * you and waiting on an answer — the same thing every other row on this screen is. Buried
     * three taps deep in a Scheduled sub-tab, they were easy to leave unanswered.
     */
    joinRequests: List<com.haraan.app.data.IncomingJoinRequest> = emptyList(),
    onOpenRequests: () -> Unit = {},
    // Bumped by the caller after creating or leaving a group, to force a reload so the
    // list reflects the change without the user having to leave and come back.
    reloadKey: Int = 0,
    /** Extra work a pull-to-refresh should also do (the caller re-reads join requests). */
    onPullRefresh: suspend () -> Unit = {},
    /**
     * Long-press actions on a row (pin, archive, mute, delete chat). Returns null when it
     * took, or the sentence to show when it didn't. Null hides the long-press menu.
     */
    onAction: (suspend (ChatThread, ChatListAction) -> String?)? = null,
    modifier: Modifier = Modifier,
) {
    var result by remember {
        mutableStateOf<com.haraan.app.data.DirectMessageRepository.ThreadsResult?>(null)
    }
    // Pull-to-refresh. A failed pull keeps the inbox already on screen (and says so on the
    // indicator); it only shows "Couldn't load messages" if there was nothing to keep.
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var pullRefreshing by remember { mutableStateOf(false) }
    var pullFailed by remember { mutableStateOf(false) }
    fun pullRefresh() {
        if (pullRefreshing) return
        pullRefreshing = true
        scope.launch {
            val started = System.currentTimeMillis()
            val fresh = load()
            runCatching { onPullRefresh() }
            val ok = fresh is com.haraan.app.data.DirectMessageRepository.ThreadsResult.Ready
            if (ok || result !is com.haraan.app.data.DirectMessageRepository.ThreadsResult.Ready) result = fresh
            val elapsed = System.currentTimeMillis() - started
            if (elapsed < 900) kotlinx.coroutines.delay(900 - elapsed)
            pullFailed = !ok
            pullRefreshing = false
        }
    }
    var query by remember { mutableStateOf("") }
    // false = All, true = Unread only. A two-state filter is honest to our data; a
    // "Groups"/"Others" set would be labels for things that don't exist.
    var unreadOnly by remember { mutableStateOf(false) }

    // The archived view, the row a long press opened its menu on, and that menu's dialogs.
    var showArchived by remember { mutableStateOf(false) }
    // Message requests from people who don't follow you back wait in their own folder.
    var showRequests by remember { mutableStateOf(false) }
    var actionsFor by remember { mutableStateOf<ChatThread?>(null) }
    var muteFor by remember { mutableStateOf<ChatThread?>(null) }
    var deleteFor by remember { mutableStateOf<ChatThread?>(null) }
    val listContext = androidx.compose.ui.platform.LocalContext.current
    val drafts by com.haraan.app.data.ChatDrafts.drafts.collectAsState()
    LaunchedEffect(Unit) { com.haraan.app.data.ChatDrafts.all(listContext) }
    fun act(t: ChatThread, a: ChatListAction) {
        val handler = onAction ?: return
        scope.launch {
            val problem = handler(t, a)
            if (problem != null) {
                android.widget.Toast.makeText(listContext, problem, android.widget.Toast.LENGTH_LONG).show()
            } else {
                val fresh = load()
                if (fresh is com.haraan.app.data.DirectMessageRepository.ThreadsResult.Ready) result = fresh
            }
        }
    }

    BackHandler(enabled = true) {
        when {
            showRequests -> showRequests = false
            showArchived -> showArchived = false
            else -> onClose()
        }
    }
    LaunchedEffect(reloadKey) { result = load() }

    // ── Live inbox ───────────────────────────────────────────────────────────────
    //
    // The list used to load when the tab opened and then sit still — a reply arriving while
    // you looked at it didn't move its row or its badge until you left and came back. The
    // server now nudges this player's own keyed channel whenever one of their threads moves,
    // and the list re-reads itself. The channel name comes from the list response, so a
    // /control switch that turns the live inbox off simply sends no channel.
    val inboxChannel = (result as? com.haraan.app.data.DirectMessageRepository.ThreadsResult.Ready)?.inboxChannel
    if (inboxChannel != null) {
        DisposableEffect(inboxChannel) {
            com.haraan.app.data.RealtimeClient.subscribe(inboxChannel)
            onDispose { com.haraan.app.data.RealtimeClient.unsubscribe(inboxChannel) }
        }
    }
    // Threads where the other side is typing right now, with when the signal runs out. Fed by
    // the same inbox channel; a message landing clears it (that is what the typing became).
    var typingIn by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    LaunchedEffect(Unit) {
        com.haraan.app.data.ChatRealtimeBus.typing.collect { t ->
            typingIn = typingIn + (t.conversationId to System.currentTimeMillis() + TYPING_HOLD_MS)
        }
    }
    LaunchedEffect(typingIn) {
        if (typingIn.isEmpty()) return@LaunchedEffect
        val next = typingIn.values.min() - System.currentTimeMillis()
        kotlinx.coroutines.delay(next.coerceAtLeast(0L) + 50L)
        val now = System.currentTimeMillis()
        typingIn = typingIn.filterValues { it > now }
    }
    LaunchedEffect(Unit) {
        com.haraan.app.data.ChatRealtimeBus.inbox.collectLatest {
            typingIn = emptyMap()
            // A burst (a group where five people answer at once) collapses into one reload.
            kotlinx.coroutines.delay(350)
            // Only a good answer replaces the list: a dropped connection mid-burst must not
            // swap a full inbox for "Couldn't load messages".
            val fresh = load()
            if (fresh is com.haraan.app.data.DirectMessageRepository.ThreadsResult.Ready) result = fresh
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            // As a tab, the Scaffold body already insets for the status bar; only pad
            // ourselves when we are a standalone pushed screen.
            .then(if (showBack) Modifier.statusBarsPadding() else Modifier),
    ) {
        // ── Title row ────────────────────────────────────────────────────────
        Row(
            Modifier.fillMaxWidth().padding(
                start = if (showBack) 12.dp else 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 6.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBack) {
                Box(
                    Modifier.size(38.dp).pressable(onClick = onClose).clip(CircleShape)
                        .background(HaraanColors.Field),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = HaraanColors.TextPrimary, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(10.dp))
            }
            if (showArchived || showRequests) {
                Box(
                    Modifier.size(38.dp).pressable { showArchived = false; showRequests = false }.clip(CircleShape)
                        .background(HaraanColors.Field),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to messages", tint = HaraanColors.TextPrimary, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(10.dp))
            }
            if (!showRequests && !showArchived && accountLabel != null && onOpenAccounts != null) {
                // Who you're messaging as — tap to switch account, the way Instagram's DMs do.
                Box(Modifier.weight(1f)) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .pressable(haptic = Feel.SELECT) { onOpenAccounts() }
                        .padding(end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        accountLabel, color = HaraanColors.TextPrimary, fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        Icons.Filled.KeyboardArrowDown, "Switch account",
                        tint = HaraanColors.TextPrimary, modifier = Modifier.size(24.dp),
                    )
                }
                }
            } else {
                Text(if (showRequests) "Requests" else if (showArchived) "Archived" else "Messages", color = HaraanColors.TextPrimary, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.weight(1f))
            }
            // New group — the one honest compose action here: 1:1s start from a profile
            // (mutual-follow rule), but a group is something only this screen can begin.
            Box(
                Modifier.size(40.dp).pressable(onClick = onNewGroup).clip(CircleShape)
                    .background(HaraanColors.Field),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.GroupAdd, "New group", tint = HaraanColors.EventsBlue, modifier = Modifier.size(20.dp))
            }
        }

        // The search + filter chrome only earns its space once there are threads to
        // act on. Empty / loading / failed states render clean, without dead controls.
        val ready = result as? com.haraan.app.data.DirectMessageRepository.ThreadsResult.Ready
        val hasThreads = ready != null && ready.threads.isNotEmpty()

        // A single summary row, not the cards themselves: the inbox is a list of
        // conversations, and stacking accept/decline cards on top of it would bury the
        // messages under a queue of chores.
        if (joinRequests.isNotEmpty() && !showArchived) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(HaraanColors.EventsBlue.copy(alpha = 0.08f))
                    .pressable(onClick = onOpenRequests)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(HaraanColors.EventsBlue),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.GroupAdd,
                        null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Join requests",
                        color = HaraanColors.TextPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (joinRequests.size == 1) {
                            "${joinRequests.first().playerName} wants to join your match"
                        } else {
                            "${joinRequests.size} players want to join your matches"
                        },
                        color = HaraanColors.TextSecondary,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(HaraanColors.EventsBlue)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                ) {
                    Text(
                        "${joinRequests.size}",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        if (hasThreads) {
            SearchField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip("All", selected = !unreadOnly) { unreadOnly = false }
                val unreadTotal = ready.unreadTotal
                FilterChip(
                    if (unreadTotal > 0) "Unread $unreadTotal" else "Unread",
                    selected = unreadOnly,
                ) { unreadOnly = true }
            }
            Spacer(Modifier.height(6.dp))
        }

        com.haraan.app.ui.components.HaraanPullRefreshBox(
            isRefreshing = pullRefreshing,
            onRefresh = { pullRefresh() },
            lastFailed = pullFailed,
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) {
        when (val r = result) {
            null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = HaraanColors.EventsBlue)
            }
            // A failed call must never be dressed up as "you have no messages".
            is com.haraan.app.data.DirectMessageRepository.ThreadsResult.Failed ->
                PullableFill(Modifier.padding(horizontal = 40.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Couldn't load messages", color = HaraanColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Check your connection and try again.",
                            color = HaraanColors.TextSecondary,
                            fontSize = 13.5.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            is com.haraan.app.data.DirectMessageRepository.ThreadsResult.Ready -> if (r.threads.isEmpty()) {
                // An empty inbox used to be two grey lines floating in the vertical centre
                // of a blank screen, and the copy pointed only at profiles — while a New
                // group button sat unmentioned in the corner. Now it has something to look
                // at and names BOTH ways to start a conversation.
                PullableFill(Modifier.padding(horizontal = 32.dp)) {
                    Box(
                        Modifier.size(66.dp).clip(CircleShape).background(HaraanColors.Field),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            null,
                            tint = HaraanColors.EventsBlue.copy(alpha = 0.75f),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("No messages yet", color = HaraanColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(7.dp))
                    Text(
                        "Open a player's profile to message them. If they don't follow you back, it reaches them as a request.",
                        color = HaraanColors.TextSecondary,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(HaraanColors.EventsBlue.copy(alpha = 0.10f))
                            .pressable(onClick = onNewGroup)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.GroupAdd, null, tint = HaraanColors.EventsBlue, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Start a group", color = HaraanColors.EventsBlue, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                val q = query.trim()
                val archivedCount = r.threads.count { it.archived && it.request != "incoming" }
                val requestCount = r.threads.count { it.request == "incoming" }
                val filtered = r.threads.filter { t ->
                    (if (showRequests) t.request == "incoming" else t.request != "incoming" && t.archived == showArchived) &&
                    (!unreadOnly || t.unreadCount > 0) &&
                        (q.isEmpty() || t.name.contains(q, ignoreCase = true) ||
                            (t.lastMessage?.contains(q, ignoreCase = true) == true))
                }
                if (filtered.isEmpty() && (showArchived || showRequests || (archivedCount == 0 && requestCount == 0))) {
                    PullableFill(Modifier.padding(horizontal = 40.dp)) {
                        Text(
                            when {
                                showRequests -> "No message requests."
                                showArchived -> "No archived chats."
                                unreadOnly -> "You're all caught up."
                                q.isEmpty() -> "No chats here."
                                else -> "No matches for \"$q\"."
                            },
                            color = HaraanColors.TextMuted,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        // People who don't follow you back can't land in your inbox: their first
                        // messages wait here until you accept or delete them.
                        if (!showArchived && !showRequests && requestCount > 0 && q.isEmpty()) {
                            item(key = "requests") {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .pressable { showRequests = true }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier.size(54.dp).clip(CircleShape).background(HaraanColors.EventsBlue.copy(alpha = 0.10f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Filled.MarkEmailUnread, null, tint = HaraanColors.EventsBlue, modifier = Modifier.size(24.dp))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("Message requests", color = HaraanColors.TextPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                                        Text("From players who don't follow you back", color = HaraanColors.TextMuted, fontSize = 12.5.sp)
                                    }
                                    Box(
                                        Modifier.clip(RoundedCornerShape(50)).background(HaraanColors.EventsBlue).padding(horizontal = 9.dp, vertical = 3.dp),
                                    ) { Text("$requestCount", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                                }
                            }
                        }
                        // Archived chats wait one tap away, not mixed into the inbox.
                        if (!showArchived && !showRequests && archivedCount > 0 && q.isEmpty() && !unreadOnly) {
                            item(key = "archived") {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .pressable { showArchived = true }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.Archive, null, tint = HaraanColors.TextSecondary, modifier = Modifier.size(24.dp))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text("Archived", color = HaraanColors.TextPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    Text("$archivedCount", color = HaraanColors.TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        items(filtered, key = { it.id }) { t ->
                            ThreadRow(
                                t,
                                typing = typingIn.containsKey(t.id.toString()),
                                draft = drafts[t.id],
                                onLongClick = if (onAction != null && t.request != "incoming") { { actionsFor = t } } else null,
                            ) { onOpenThread(t) }
                            // Hairline inset to the text column — the premium messaging
                            // rhythm, and it keeps avatars from crowding the eye.
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 82.dp)
                                    .height(1.dp)
                                    .background(HaraanColors.BorderLight.copy(alpha = 0.6f)),
                            )
                        }
                    }
                }
            }
        }
        }
    }

    actionsFor?.let { t ->
        ThreadActionsSheet(
            thread = t,
            onPin = { actionsFor = null; act(t, ChatListAction.Pin(!t.pinned)) },
            onMute = {
                actionsFor = null
                if (t.muted) act(t, ChatListAction.Mute(0)) else muteFor = t
            },
            onArchive = { actionsFor = null; act(t, ChatListAction.Archive(!t.archived)) },
            onDelete = { actionsFor = null; deleteFor = t },
            onDismiss = { actionsFor = null },
        )
    }
    muteFor?.let { t ->
        MutePicker(onPick = { hours -> muteFor = null; act(t, ChatListAction.Mute(hours)) }, onDismiss = { muteFor = null })
    }
    deleteFor?.let { t ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { deleteFor = null },
            title = { Text("Delete this chat?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Its messages are removed from your phone only — ${if (t.isGroup) "everyone else" else t.name} still has them. " +
                        if (t.isGroup) "You stay in the group." else "It comes back if either of you writes again.",
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    deleteFor = null
                    com.haraan.app.data.ChatDrafts.set(listContext, t.id, "")
                    act(t, ChatListAction.Clear)
                }) { Text("Delete", color = HaraanColors.Danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { deleteFor = null }) {
                    Text("Cancel", color = HaraanColors.TextSecondary)
                }
            },
            containerColor = Color.White,
        )
    }
}

/**
 * A centred, non-list state (empty inbox, failed load, no search hits) that can still be
 * pulled to refresh: it scrolls, with a minimum height of the space it sits in so the
 * content stays centred.
 */
@Composable
private fun PullableFill(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewport = maxHeight
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = viewport)
                .then(modifier),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            content = content,
        )
    }
}

/** Filled, borderless search — the messaging-app pill, not a form field. */
@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(HaraanColors.Field)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, null, tint = HaraanColors.TextMuted, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text("Search messages", color = HaraanColors.TextMuted, fontSize = 14.5.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(
                    color = HaraanColors.TextPrimary,
                    fontSize = 14.5.sp,
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(HaraanColors.EventsBlue),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) HaraanColors.EventsBlue else HaraanColors.Field)
            .pressable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) Color.White else HaraanColors.TextSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Composable
private fun ThreadRow(
    thread: ChatThread,
    typing: Boolean = false,
    /** Words typed here and not sent — shown instead of the last message. */
    draft: String? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val unread = thread.unreadCount > 0
    val rowView = androidx.compose.ui.platform.LocalView.current
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick?.let { l -> { rowView.performHapticFeedback(Feel.SELECT); l() } },
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (thread.isGroup && thread.avatar.isNullOrBlank()) GroupAvatar(thread, 54.dp)
        else Avatar(thread.avatar, thread.name, 54.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    thread.name,
                    color = HaraanColors.TextPrimary,
                    fontSize = 15.5.sp,
                    // Unread threads sit heavier — the list is scanned, not read.
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // Muted: say so where the name is, so a quiet phone isn't a mystery.
                if (thread.muted) {
                    Spacer(Modifier.width(5.dp))
                    Icon(
                        Icons.Filled.NotificationsOff,
                        "Muted",
                        tint = HaraanColors.TextMuted,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            // While they type, the preview says so — the reason to open this thread NOW.
            if (typing) {
                TypingLabel("typing", 13.5f)
            } else if (!draft.isNullOrBlank()) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = HaraanColors.Danger, fontWeight = FontWeight.SemiBold)) { append("Draft: ") }
                        append(draft.replace('\n', ' '))
                    },
                    color = HaraanColors.TextMuted,
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    thread.lastMessage ?: "Say hello",
                    color = if (unread) HaraanColors.TextPrimary else HaraanColors.TextMuted,
                    fontSize = 13.5.sp,
                    fontWeight = if (unread) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        // Time above, unread badge below — the standard right rail. A fixed-width
        // column keeps names from jittering as timestamps change length.
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(min = 40.dp)) {
            val time = relativeTime(thread.lastMessageAt)
            if (time.isNotEmpty()) {
                Text(
                    time,
                    color = if (unread) HaraanColors.EventsBlue else HaraanColors.TextMuted,
                    fontSize = 11.5.sp,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
            // Pinned: a small pin where the badge would be, so it's clear why it sits on top.
            if (thread.pinned && !unread) {
                Spacer(Modifier.height(6.dp))
                Icon(Icons.Filled.PushPin, "Pinned", tint = HaraanColors.TextMuted, modifier = Modifier.size(15.dp))
            }
            if (unread) {
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .heightIn(min = 20.dp)
                        .widthIn(min = 20.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (thread.muted) HaraanColors.TextMuted else HaraanColors.EventsBlue)
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (thread.unreadCount > 99) "99+" else thread.unreadCount.toString(),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
internal fun Avatar(url: String?, name: String, size: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(HaraanColors.Field),
        contentAlignment = Alignment.Center,
    ) {
        // The default face sits underneath, so a photo that is missing OR fails to load
        // (a dead link, no network) still shows a face rather than an empty circle.
        Image(
            painter = painterResource(id = R.drawable.ic_default_player_avatar),
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clip(CircleShape),
        )
        // Older servers send "/storage/…" paths; qualify them with the API host.
        val full = com.haraan.app.data.ApiConfig.mediaUrl(url)
        if (full != null) {
            AsyncImage(
                model = full,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
        }
    }
}

/**
 * A group's row art: two members' avatars overlapped, so a group reads as a group at a
 * glance without a photo of its own. Falls back to a people glyph when we have no member
 * art (e.g. a brand-new group before anyone with a photo is shown).
 */
@Composable
private fun GroupAvatar(thread: ChatThread, size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        val names = thread.memberNames
        val avatars = thread.memberAvatars
        val shown = maxOf(names.size, avatars.size)
        if (shown == 0) {
            Box(
                Modifier.size(size).clip(CircleShape).background(HaraanColors.Field),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Group, null, tint = HaraanColors.EventsBlue, modifier = Modifier.size(size * 0.5f))
            }
        } else {
            val small = size * 0.68f
            // Back avatar (second member) top-start, front avatar (first) bottom-end, with
            // a white ring on the front so the overlap reads cleanly on any background.
            if (shown > 1) {
                Box(Modifier.align(Alignment.TopStart)) {
                    MiniAvatar(avatars.getOrNull(1), names.getOrNull(1) ?: "", small)
                }
            }
            Box(
                Modifier.align(if (shown > 1) Alignment.BottomEnd else Alignment.Center)
                    .then(if (shown > 1) Modifier.background(Color.White, CircleShape).padding(1.5.dp) else Modifier),
            ) {
                MiniAvatar(avatars.getOrNull(0), names.getOrNull(0) ?: "", small)
            }
        }
    }
}

@Composable
private fun MiniAvatar(url: String?, name: String, size: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(HaraanColors.Field),
        contentAlignment = Alignment.Center,
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
        } else {
            Text(
                name.trim().take(1).uppercase().ifBlank { "?" },
                color = HaraanColors.EventsBlue,
                fontSize = (size.value / 2.4f).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * ISO-8601 → a short, human "when": "now", "12min", "5h", "Yesterday", "Mon", or a
 * date. SimpleDateFormat keeps parsing safe on minSdk 24 (no java.time desugaring
 * dependency). Returns "" for a missing/unparseable stamp so the caller skips it —
 * matching [com.haraan.app.ui.main.SupportChatScreen]'s formatter philosophy.
 */
private fun relativeTime(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    return runCatching {
        val parser = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", java.util.Locale.ENGLISH).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        val then = parser.parse(iso) ?: return ""
        val now = java.util.Date()
        val diffMs = now.time - then.time
        val minutes = diffMs / 60_000L
        val hours = diffMs / 3_600_000L
        val days = diffMs / 86_400_000L
        when {
            diffMs < 0 -> java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(then)
            minutes < 1 -> "now"
            minutes < 60 -> "${minutes}min"
            hours < 24 -> "${hours}h"
            days < 2 -> "Yesterday"
            days < 7 -> java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault()).format(then)
            else -> java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(then)
        }
    }.getOrDefault("")
}

/**
 * One conversation.
 *
 * Sending is optimistic — the bubble appears immediately — but a failed send REMOVES
 * it again rather than leaving a message on screen that no one received. A chat that
 * lies about delivery is worse than one that is slow.
 */
@Composable
fun ChatThreadScreen(
    title: String,
    avatar: String?,
    /** Opens with these words already in the box (a Congratulate) — replaces any saved draft. */
    draftText: String? = null,
    /** Opens with this card attached above the box; sent with the message, removable. */
    draftShare: SharedCard? = null,
    /** Null loads the whole thread; an id loads only what arrived after it. */
    load: suspend (sinceId: Long?) -> List<ChatMessage>,
    send: suspend (body: String, replyToId: Long?, share: SharedCard?) -> ChatMessage?,
    onClose: () -> Unit,
    /**
     * One page of history: the newest page when [beforeId] is null, else the page above that
     * message. Null falls back to [load] for everything (no scrolling back past one load).
     */
    loadPage: (suspend (beforeId: Long?) -> com.haraan.app.data.DirectMessageRepository.ThreadPage)? = null,
    /** Shows the + button that shares a match, venue or player — a /control switch. */
    shareEnabled: Boolean = false,
    /** What the share picker lists for one type and search. */
    searchShare: suspend (type: String, q: String) -> List<SharedCard> = { _, _ -> emptyList() },
    /** Re-reads one card; a LIVE match card calls it while on screen so the score moves. */
    refreshCard: suspend (SharedCard) -> SharedCard? = { null },
    /** A card was tapped: open the match, venue or profile. */
    onOpenShare: (SharedCard) -> Unit = {},
    /** Tell the other side this viewer is typing. Null when "typing…" is off in /control. */
    onTyping: (suspend () -> Unit)? = null,
    /** This viewer's user id — their own typing signal comes back on the channel and is ignored. */
    viewerId: Long = 0L,
    isGroup: Boolean = false,
    /**
     * How many messages were unread when this thread was opened, so the reader can be
     * shown where they left off. Opening the thread marks it read server-side, so this
     * value is only ever true at the moment of opening — it is captured, not polled.
     */
    unreadCount: Int = 0,
    /** The conversation's id — what the realtime channel is named after. 0 disables it. */
    conversationId: Long = 0L,
    /** How far the other side has got, refreshed with every fetch. Null in a group. */
    theirDeliveredAt: String? = null,
    theirReadAt: String? = null,
    /** Unsend one of your own. Returns false when the server refused. Null hides the action. */
    onUnsend: (suspend (Long) -> Boolean)? = null,
    /** React to a message. Sending the same emoji again clears it, server-side. */
    onReact: (suspend (Long, String) -> Boolean)? = null,
    /** Forward a message into another conversation. Null hides the action. */
    onForward: (suspend (messageId: Long, toConversationId: Long) -> Boolean)? = null,
    /** The threads a message can be forwarded INTO — this one excluded by the caller. */
    forwardTargets: List<com.haraan.app.data.ChatThread> = emptyList(),
    /** e.g. "5 members" — shown under a group's title. */
    subtitle: String? = null,
    /** Present only for groups: returns true if the leave took, so we can close then. */
    onLeave: (suspend () -> Boolean)? = null,
    /** Shows the photo button — a /control switch. */
    photosEnabled: Boolean = false,
    /** Send a photo (shrunk JPEG) with an optional caption and reply. Null = it did not send. */
    sendPhoto: (suspend (jpeg: ByteArray, caption: String, replyToId: Long?) -> ChatMessage?)? = null,
    /** Whether this viewer has the thread muted when it opens. */
    muted: Boolean = false,
    /** Mute for hours (8 / 168 / -1 forever), 0 to unmute. Returns the new state, null on failure. */
    onMute: (suspend (hours: Int) -> Boolean?)? = null,
    /** The header was tapped: a 1:1 opens their profile, a group its info screen. */
    onOpenInfo: (() -> Unit)? = null,
    /** 1:1 only: block them. True when it took — the caller closes the thread. */
    onBlock: (suspend () -> Boolean)? = null,
    /** 1:1 only: report them. True when the report was filed. */
    onReport: (suspend (reason: String, details: String?) -> Boolean)? = null,
    /** Correct one of your own messages. Null hides Edit. */
    onEdit: (suspend (messageId: Long, body: String) -> com.haraan.app.data.DirectMessageRepository.Outcome)? = null,
    /** Minutes after sending that Edit is offered (0 = never) — from /control, via the page. */
    editWindowMinutes: Int = 0,
    /** Search this thread. Null hides Search in the menu. */
    searchMessages: (suspend (String) -> List<com.haraan.app.data.ChatSearchHit>)? = null,
    /** 1:1: the other person's last activity, and whether that counts as online now. */
    theirLastSeenAt: String? = null,
    theirOnline: Boolean = false,
    /** Send a recorded voice note. Null hides the microphone (switched off in /control). */
    sendVoice: (suspend (bytes: ByteArray, durationMs: Int, replyToId: Long?) -> ChatMessage?)? = null,
    voiceMaxSeconds: Int = 120,
    /** Send a poll. Null hides Poll (switched off in /control). */
    createPoll: (suspend (question: String, options: List<String>, multiple: Boolean) -> ChatMessage?)? = null,
    /** Vote in a poll; returns the poll as it now stands. */
    onVote: (suspend (pollId: Long, optionIds: List<Long>) -> com.haraan.app.data.ChatPoll?)? = null,
    /** "incoming" (answer the request) / "outgoing" (waiting on them) / null. */
    request: String? = null,
    /** Outgoing request: messages left before they answer. */
    requestMessagesLeft: Int? = null,
    /** False when this viewer can't post here (the composer gives way to the reason). */
    canSend: Boolean = true,
    onAcceptRequest: (suspend () -> Boolean)? = null,
    onDeclineRequest: (suspend () -> Boolean)? = null,
    modifier: Modifier = Modifier,
) {
    var messages by remember { mutableStateOf<List<ChatMessage>?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    // ── Thread menu, mute, block/report, photos ─────────────────────────────────────
    var isMuted by remember(conversationId, muted) { mutableStateOf(muted) }
    var menuOpen by remember { mutableStateOf(false) }
    var showMutePicker by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    var showReport by remember { mutableStateOf(false) }
    // The photo being looked at full-screen, and the one waiting for a caption.
    var viewingPhoto by remember { mutableStateOf<String?>(null) }
    var photoToSend by remember { mutableStateOf<PreparedPhoto?>(null) }
    var preparingPhoto by remember { mutableStateOf(false) }
    val pickPhoto = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            preparingPhoto = true
            // Shrinking happens off the main thread; the preview opens once it's ready.
            kotlinx.coroutines.MainScope().launch {
                val prepared = prepareChatPhoto(context, uri)
                preparingPhoto = false
                if (prepared == null) {
                    android.widget.Toast.makeText(context, "Couldn't open that photo.", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    photoToSend = prepared
                }
            }
        }
    }

    // While this thread is on screen, a push for it would be noise: the message is already
    // here. Also clears any notification already sitting in the shade for it.
    if (conversationId > 0L) {
        DisposableEffect(conversationId) {
            com.haraan.app.push.ChatPresence.open(context, conversationId)
            onDispose { com.haraan.app.push.ChatPresence.close(conversationId) }
        }
    }
    // What's in the box survives leaving the chat (and shows as "Draft:" on the list).
    val draftContext = androidx.compose.ui.platform.LocalContext.current
    var draft by remember(conversationId) {
        mutableStateOf(draftText ?: com.haraan.app.data.ChatDrafts.get(draftContext, conversationId))
    }
    // A card waiting to go with the next message (the Congratulate award card).
    var attached by remember(conversationId) { mutableStateOf(draftShare) }
    // The message being corrected, if any. While editing, the box holds ITS words, so the
    // real draft is parked here and put back afterwards.
    var editing by remember { mutableStateOf<ChatMessage?>(null) }
    var parkedDraft by remember { mutableStateOf("") }
    LaunchedEffect(draft, editing) {
        if (editing != null) return@LaunchedEffect
        kotlinx.coroutines.delay(400)
        com.haraan.app.data.ChatDrafts.set(draftContext, conversationId, draft)
    }
    val latestDraft by androidx.compose.runtime.rememberUpdatedState(if (editing != null) parkedDraft else draft)
    DisposableEffect(conversationId) {
        onDispose { com.haraan.app.data.ChatDrafts.set(draftContext, conversationId, latestDraft) }
    }
    // In-thread search, the hit being jumped to, and the "new messages below" count.
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchHits by remember { mutableStateOf<List<com.haraan.app.data.ChatSearchHit>?>(null) }
    var highlightId by remember { mutableStateOf<Long?>(null) }
    var newBelow by remember { mutableStateOf(0) }
    var confirmLeave by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    // Messages this viewer has sent that the server hasn't confirmed yet.
    //
    // Before this, tapping Send cleared the box and NOTHING appeared until the round trip
    // came back — on a slow connection your own message simply vanished for a second, which
    // is the single worst thing a chat can do. Now the bubble appears instantly, dimmed,
    // and either settles into the thread or turns into a tappable "Tap to retry".
    var outbox by remember { mutableStateOf<List<PendingMessage>>(emptyList()) }

    // The index of the first message the reader hadn't seen, worked out from the unread
    // count the LIST row carried. Captured on first load and then left alone: opening the
    // thread marks it read, so recomputing on every poll would erase the marker while the
    // reader is still looking at it.
    //
    // Held as the message's ID, not its index: loading older history puts messages above it,
    // and an index would then point the line at the wrong message.
    var unreadFromId by remember { mutableStateOf<Long?>(null) }
    var unreadMarked by remember { mutableStateOf(false) }

    // History above the loaded page. A thread opens on its newest page; scrolling to the top
    // asks for the one before it until the server says there is no more.
    var hasMore by remember { mutableStateOf(false) }
    var loadingOlder by remember { mutableStateOf(false) }
    var showSharePicker by remember { mutableStateOf(false) }

    // Who on the other side is typing (their user id), and a tick that restarts the timeout on
    // every fresh signal. There is no "stopped" signal to wait for: the dots fold away on their
    // own [TYPING_HOLD_MS] after the last one, or the moment that person's message lands.
    var typingFrom by remember { mutableStateOf<String?>(null) }
    var typingTick by remember { mutableStateOf(0) }
    LaunchedEffect(typingTick) {
        if (typingTick == 0) return@LaunchedEffect
        kotlinx.coroutines.delay(TYPING_HOLD_MS)
        typingFrom = null
    }
    if (conversationId > 0L) {
        LaunchedEffect(conversationId, viewerId) {
            com.haraan.app.data.ChatRealtimeBus.typing.collect { t ->
                if (t.conversationId == conversationId.toString() && t.senderId != viewerId.toString() && viewerId > 0L) {
                    typingFrom = t.senderId
                    typingTick++
                }
            }
        }
    }
    // Typing pings go out at most every 3 seconds — the server throttles too, this just keeps
    // the phone from making calls it would drop.
    var lastTypingPing by remember { mutableStateOf(0L) }

    // The message a long press opened the sheet on, and whatever the last action had to say.
    var sheetFor by remember { mutableStateOf<ChatMessage?>(null) }
    var actionNote by remember { mutableStateOf("") }
    // Set when the overlay hands off to the fuller "Message info" sheet.
    var showInfoFor by remember { mutableStateOf<ChatMessage?>(null) }
    // The message the composer is currently answering, and the one waiting for a target.
    var replyingTo by remember { mutableStateOf<ChatMessage?>(null) }
    var forwarding by remember { mutableStateOf<ChatMessage?>(null) }
    // ── Tier 3: requests, voice, polls ────────────────────────────────────────────
    var requestState by remember(conversationId, request) { mutableStateOf(request) }
    var answeringRequest by remember { mutableStateOf(false) }
    var showAttach by remember { mutableStateOf(false) }
    var showPollComposer by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var recordMs by remember { mutableStateOf(0) }
    val recorder = remember { VoiceRecorder(draftContext.applicationContext) }
    DisposableEffect(Unit) { onDispose { recorder.cancel() } }
    StopVoiceOnLeave()
    fun startRecording() {
        if (recorder.start()) {
            recordMs = 0
            recording = true
        } else {
            android.widget.Toast.makeText(draftContext, "Couldn't start the microphone.", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val micPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startRecording()
        else android.widget.Toast.makeText(draftContext, "Allow the microphone to send voice messages.", android.widget.Toast.LENGTH_LONG).show()
    }
    // A tick while recording; it stops itself at the /control limit and sends.
    fun finishRecording(send: Boolean) {
        val result = if (send) recorder.finish() else { recorder.cancel(); null }
        recording = false
        if (send && result == null) {
            android.widget.Toast.makeText(draftContext, "Hold on a little longer — that was too short.", android.widget.Toast.LENGTH_SHORT).show()
        }
        if (result != null) {
            val quoted = replyingTo?.id
            replyingTo = null
            scope.launch {
                sendWithOutbox("", quoted, null, { outbox }, { outbox = it }, send = { _, _, _ -> null },
                    voice = PendingVoice(result.first, result.second), sendVoice = sendVoice) { update ->
                    messages = update(messages)
                }
            }
        }
    }
    LaunchedEffect(recording) {
        while (recording) {
            kotlinx.coroutines.delay(200)
            recordMs = recorder.elapsedMs
            if (recordMs >= voiceMaxSeconds * 1000) finishRecording(true)
        }
    }
    fun vote(pollId: Long, ids: List<Long>) {
        val handler = onVote ?: return
        scope.launch {
            val updated = handler(pollId, ids)
            if (updated != null) {
                messages = messages?.map { if (it.poll?.id == pollId) it.copy(poll = updated) else it }
            } else {
                android.widget.Toast.makeText(draftContext, "Couldn't save your vote. Try again.", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    LaunchedEffect(messages != null) {
        val loaded = messages
        if (!unreadMarked && loaded != null) {
            unreadMarked = true
            if (unreadCount > 0 && unreadCount < loaded.size) {
                val candidate = loaded[loaded.size - unreadCount]
                // Only when it really points at incoming messages — a count that has drifted
                // must not draw a line above something this viewer wrote themselves.
                if (!candidate.mine) unreadFromId = candidate.id
            }
        }
    }

    // The first page. With paging it is the newest page and whether there is more above it;
    // without, the whole thread as before.
    suspend fun loadFirst(): List<ChatMessage> {
        val pager = loadPage ?: return load(null)
        val page = pager(null)
        hasMore = page.hasMore
        return page.messages
    }

    // Resize, don't pan, while a conversation is open.
    //
    // The manifest's adjustResize sits on <application>, where Android ignores it, so the
    // activity falls back to PANNING the whole window up when the keyboard opens — and this
    // screen's imePadding then lifts the composer a second time: the header slid off the top
    // and a keyboard-high gap opened under the box (seen on a Motorola edge 70 pro). Scoped
    // to this screen rather than fixed in the manifest, because other screens may lean on the
    // pan; the previous mode is put back on the way out.
    val chatView = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(Unit) {
        val window = (chatView.context as? android.app.Activity)?.window
        val previous = window?.attributes?.softInputMode
        @Suppress("DEPRECATION")
        window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        onDispose { if (window != null && previous != null) window.setSoftInputMode(previous) }
    }

    BackHandler(enabled = true) { onClose() }
    LaunchedEffect(Unit) { messages = loadFirst() }

    // ── Realtime ──────────────────────────────────────────────────────────────────
    //
    // The server pushes "conversation {id} moved" over the same Reverb socket the live
    // match boards already use, and we pull the new messages the moment it lands. That is
    // the difference between a message appearing when it is sent and appearing up to five
    // seconds later, which is most of what makes a chat feel alive.
    //
    // The frame carries no body: the channel is public, so the fetch below — authenticated,
    // membership-checked — is what actually delivers the words.
    if (conversationId > 0L) {
        DisposableEffect(conversationId) {
            com.haraan.app.data.RealtimeClient.subscribe("conversation.$conversationId")
            onDispose { com.haraan.app.data.RealtimeClient.unsubscribe("conversation.$conversationId") }
        }
        LaunchedEffect(conversationId) {
            com.haraan.app.data.ChatRealtimeBus.updates.collect { id ->
                if (id == conversationId.toString()) {
                    val current = messages
                    val fresh = load(current?.lastOrNull()?.id)
                    if (fresh.isNotEmpty()) {
                        val known = current?.map { it.id }?.toSet() ?: emptySet()
                        messages = (current ?: emptyList()) + fresh.filterNot { it.id in known }
                        if (fresh.any { !it.mine && it.senderId.toString() == typingFrom }) typingFrom = null
                    } else if (current != null && loadPage != null) {
                        val page = loadPage(null)
                        if (page.ok) {
                            val byId = page.messages.associateBy { it.id }
                            messages = messages?.map { byId[it.id] ?: it }
                        }
                    }
                }
            }
        }
    }

    // The socket is the fast path; this is the safety net for when it is down, the phone
    // has just woken, or a frame was missed. It used to run every 5s as the ONLY delivery
    // mechanism — at that rate on every open thread it was also the app's chattiest poll.
    AutoRefresh(20_000L, true) {
        val current = messages
        if (current == null) {
            messages = loadFirst()
        } else {
            val fresh = load(current.lastOrNull()?.id)
            if (fresh.isNotEmpty()) {
                // De-duplicate on id: a message this device just sent can arrive back from
                // the server too, and two copies of your own line is worse than a slow one.
                val known = current.map { it.id }.toSet()
                messages = current + fresh.filterNot { it.id in known }
            }
        }
    }

    // Keep the newest message in view. The FIRST load jumps — animating a long scroll
    // through a year of history on open looks like a bug — and everything after animates.
    //
    // Keyed on the LAST message, not the count: older history arriving at the top changes the
    // count too, and must leave the reader where they are rather than throw them to the bottom.
    // The list's item 0 is the history header, so the newest row sits at index n.
    var settledOnce by remember { mutableStateOf(false) }
    var lastKnownId by remember { mutableStateOf<Long?>(null) }
    var lastOutbox by remember { mutableStateOf(0) }
    LaunchedEffect(messages?.lastOrNull()?.id, outbox.size) {
        val n = (messages?.size ?: 0) + outbox.size
        val before = lastKnownId
        val sentSomething = outbox.size > lastOutbox
        lastKnownId = messages?.lastOrNull()?.id
        lastOutbox = outbox.size
        if (n <= 0) return@LaunchedEffect
        if (!settledOnce) {
            listState.scrollToItem(n); settledOnce = true
            return@LaunchedEffect
        }
        // Someone reading back through history isn't thrown to the bottom by every new line —
        // they get a "↓ 2 new" pill instead. Your own sends always follow you down.
        val info = listState.layoutInfo
        val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
        val atEnd = lastVisible >= info.totalItemsCount - 4
        val newest = messages?.lastOrNull()
        if (atEnd || sentSomething || newest?.mine == true) {
            listState.animateScrollToItem(n)
        } else if (before != null) {
            newBelow += messages.orEmpty().count { it.id > before && !it.mine && !it.system }
        }
    }
    // Far enough up that a way back down is worth offering.
    val awayFromEnd by remember {
        androidx.compose.runtime.derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && lastVisible < info.totalItemsCount - 4
        }
    }
    LaunchedEffect(awayFromEnd) { if (!awayFromEnd) newBelow = 0 }

    // Jump to a search hit: page back through history until it is loaded, then bring it into
    // view and light it up for a moment.
    suspend fun jumpTo(id: Long) {
        var guard = 0
        while ((messages?.none { it.id == id } != false) && hasMore && loadPage != null && guard < 40) {
            val current = messages ?: break
            loadingOlder = true
            val page = try { loadPage(current.first().id) } finally { loadingOlder = false }
            if (!page.ok) break
            val known = current.map { it.id }.toSet()
            messages = page.messages.filterNot { it.id in known } + current
            hasMore = page.hasMore
            guard++
        }
        val at = messages?.indexOfFirst { it.id == id } ?: -1
        if (at < 0) {
            android.widget.Toast.makeText(draftContext, "That message isn't available any more.", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        listState.scrollToItem(1 + at, -200)
        highlightId = id
        kotlinx.coroutines.delay(2200)
        if (highlightId == id) highlightId = null
    }
    LaunchedEffect(searchQuery, searchOpen) {
        if (!searchOpen) { searchHits = null; return@LaunchedEffect }
        val q = searchQuery.trim()
        if (q.length < 2) { searchHits = null; return@LaunchedEffect }
        kotlinx.coroutines.delay(300)
        searchHits = searchMessages?.invoke(q) ?: emptyList()
    }

    // Keyboard up: keep the conversation's end in view. The list shrinks from the bottom as the
    // keyboard rises, so without this the newest messages — and any "typing…" dots — slid
    // under it the moment you tapped to reply. Only when you were already at the end; someone
    // reading back through history stays where they are.
    LaunchedEffect(listState) {
        var lastHeight = 0
        var wasAtEnd = true
        androidx.compose.runtime.snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.viewportSize.height to (last >= info.totalItemsCount - 2)
        }.collect { (height, atEnd) ->
            if (lastHeight > 0 && height < lastHeight && wasAtEnd) {
                val total = listState.layoutInfo.totalItemsCount
                if (total > 0) listState.scrollToItem(total - 1)
            } else {
                wasAtEnd = atEnd
            }
            lastHeight = height
        }
    }

    LaunchedEffect(typingFrom != null) {
        if (typingFrom == null) return@LaunchedEffect
        val info = listState.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@LaunchedEffect
        if (last >= info.totalItemsCount - 3) {
            // Let the bubble start expanding, then follow it down.
            kotlinx.coroutines.delay(60)
            listState.animateScrollToItem(info.totalItemsCount - 1)
        }
    }

    // ── Older history ─────────────────────────────────────────────────────────────
    //
    // Reaching the top loads the page above. The rows are put back under the reader's thumb
    // afterwards — without that, the header row stays at the top, the list still reads as
    // "at the top", and it would pull the whole history in one go.
    //
    // Keyed on whether paging EXISTS, not on the lambda: the caller builds a new lambda on
    // every recomposition, and restarting here mid-load cancelled the fetch and left
    // `loadingOlder` stuck on, so history stopped loading altogether.
    val currentLoadPage by androidx.compose.runtime.rememberUpdatedState(loadPage)
    LaunchedEffect(loadPage != null, settledOnce) {
        if (currentLoadPage == null || !settledOnce) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { listState.firstVisibleItemIndex <= 2 }
            .collect { nearTop ->
                val current = messages
                val pager = currentLoadPage
                if (!nearTop || !hasMore || loadingOlder || current.isNullOrEmpty() || pager == null) return@collect
                loadingOlder = true
                try {
                    val page = pager(current.first().id)
                    if (!page.ok) return@collect
                    val known = current.map { it.id }.toSet()
                    val older = page.messages.filterNot { it.id in known }
                    hasMore = page.hasMore
                    if (older.isEmpty()) return@collect
                    // Pin the MESSAGE the reader is looking at, not a row number. Counting
                    // indexes raced the list's own key-anchoring on a fast fling and threw
                    // the reader a whole page down; a message id means the same row after.
                    val anchor = listState.layoutInfo.visibleItemsInfo
                        .firstOrNull { (it.key as? Long)?.let { k -> k > 0 } == true }
                    messages = older + (messages ?: emptyList())
                    androidx.compose.runtime.snapshotFlow { listState.layoutInfo.totalItemsCount }
                        .first { it >= 1 + current.size + older.size }
                    if (anchor != null) {
                        val at = messages?.indexOfFirst { it.id == anchor.key } ?: -1
                        if (at >= 0) listState.scrollToItem(1 + at, maxOf(0, -anchor.offset))
                    }
                } finally {
                    loadingOlder = false
                }
            }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .statusBarsPadding()
            .imePadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(38.dp).pressable(onClick = onClose).clip(CircleShape)
                    .background(HaraanColors.Field),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = HaraanColors.TextPrimary, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            // Avatar + name are one target: tapping who you're talking to opens them.
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .then(if (onOpenInfo != null) Modifier.pressable(onClick = onOpenInfo) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
            if (isGroup && avatar.isNullOrBlank()) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(HaraanColors.Field),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Group, null, tint = HaraanColors.EventsBlue, modifier = Modifier.size(18.dp))
                }
            } else {
                Avatar(avatar, title, 34.dp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = HaraanColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // "typing…" takes the line under the name while it lasts — where people look.
                val typist = typingFrom
                if (typist != null) {
                    val who = if (isGroup) {
                        messages?.lastOrNull { it.senderId.toString() == typist }?.senderName?.substringBefore(' ')
                    } else null
                    TypingLabel(if (who != null) "$who is typing" else "typing", 12f)
                } else if (!subtitle.isNullOrBlank() || isMuted || (!isGroup && theirLastSeenAt != null)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isMuted) {
                            Icon(Icons.Filled.NotificationsOff, null, tint = HaraanColors.TextMuted, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            listOfNotNull(
                                subtitle?.takeIf { it.isNotBlank() }
                                    ?: if (!isGroup) presenceLabel(theirLastSeenAt, theirOnline) else null,
                                if (isMuted) "Muted" else null,
                            ).joinToString(" · "),
                            color = if (!isGroup && theirOnline && subtitle.isNullOrBlank()) HaraanColors.EventsBlue else HaraanColors.TextMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
            }
            // Everything about the conversation itself lives behind one quiet ⋮ — Leave and
            // Block are destructive and shouldn't sit one stray tap from the back arrow.
            val hasMenu = onOpenInfo != null || onMute != null || onLeave != null || onBlock != null || onReport != null
            if (hasMenu) {
                Box {
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).pressable(haptic = Feel.SELECT) { menuOpen = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.MoreVert, "Chat options", tint = HaraanColors.TextPrimary, modifier = Modifier.size(21.dp))
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = Color.White,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        if (onOpenInfo != null) {
                            ThreadMenuItem(if (isGroup) "Group info" else "View profile", if (isGroup) Icons.Filled.Info else Icons.Filled.Person) {
                                menuOpen = false; onOpenInfo()
                            }
                        }
                        if (onMute != null) {
                            ThreadMenuItem(
                                if (isMuted) "Unmute notifications" else "Mute notifications",
                                if (isMuted) Icons.Filled.Notifications else Icons.Filled.NotificationsOff,
                            ) {
                                menuOpen = false
                                if (isMuted) {
                                    scope.launch {
                                        val now = onMute(0)
                                        if (now != null) isMuted = now
                                        else android.widget.Toast.makeText(context, "Couldn't unmute. Try again.", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    showMutePicker = true
                                }
                            }
                        }
                        if (searchMessages != null) {
                            ThreadMenuItem("Search", Icons.Filled.Search) { menuOpen = false; searchQuery = ""; searchOpen = true }
                        }
                        if (onReport != null) {
                            ThreadMenuItem("Report", Icons.Filled.Flag) { menuOpen = false; showReport = true }
                        }
                        if (onBlock != null) {
                            ThreadMenuItem("Block", Icons.Filled.Block, danger = true) { menuOpen = false; confirmBlock = true }
                        }
                        if (isGroup && onLeave != null) {
                            ThreadMenuItem("Leave group", Icons.AutoMirrored.Filled.Logout, danger = true) { menuOpen = false; confirmLeave = true }
                        }
                    }
                }
            }
        }

        if (searchOpen) {
            BackHandler { searchOpen = false }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(HaraanColors.Field)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Search, null, tint = HaraanColors.TextMuted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) Text("Search this chat", color = HaraanColors.TextMuted, fontSize = 14.5.sp)
                        val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it.take(60) },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(color = HaraanColors.TextPrimary, fontSize = 14.5.sp),
                            cursorBrush = SolidColor(HaraanColors.EventsBlue),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    "Cancel",
                    color = HaraanColors.EventsBlue,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).pressable { searchOpen = false }.padding(8.dp),
                )
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (searchOpen && searchQuery.trim().length >= 2) {
                SearchResults(
                    hits = searchHits,
                    query = searchQuery.trim(),
                    otherName = title,
                    onPick = { hit ->
                        searchOpen = false
                        scope.launch { jumpTo(hit.id) }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else
            when (val list = messages) {
                null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = HaraanColors.EventsBlue)
                }
                // A thread with nothing in it used to be a blank white void between the
                // header and the composer — the screen looked broken at the exact moment a
                // new conversation begins. Now it says whose thread this is.
                else -> if (list.isEmpty() && outbox.isEmpty()) Column(
                    Modifier.fillMaxSize().padding(horizontal = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (isGroup) {
                        Box(
                            Modifier.size(72.dp).clip(CircleShape).background(HaraanColors.Field),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.Group, null, tint = HaraanColors.EventsBlue, modifier = Modifier.size(30.dp)) }
                    } else {
                        Avatar(avatar, title, 72.dp)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        if (isGroup) title else "Say hello to $title",
                        color = HaraanColors.TextPrimary,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (isGroup) "No messages yet — start the conversation."
                        else "This is the beginning of your conversation.",
                        color = HaraanColors.TextSecondary,
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center,
                    )
                } else LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    // Always present, so the newest row's index is stable (see the scroll
                    // effect): a spinner while older messages load, a quiet marker once the
                    // whole history is on screen, nothing in between.
                    item(key = "history") {
                        HistoryHeader(
                            loading = loadingOlder,
                            reachedStart = !hasMore && loadPage != null && list.size >= 20,
                        )
                    }
                    // In a group, an incoming bubble shows WHO sent it (grouped: only the
                    // first of a run from the same sender carries the name).
                    itemsIndexed(list, key = { _, m -> m.id }) { i, m ->
                        // A group event ("Ravi added Kiran") is not anyone's bubble and breaks a run.
                        if (m.system) {
                            val day = dayLabel(m.sentAt)
                            if (day != null && day != dayLabel(list.getOrNull(i - 1)?.sentAt)) DaySeparator(day)
                            SystemLine(m.body)
                            return@itemsIndexed
                        }
                        val prev = list.getOrNull(i - 1)?.takeUnless { it.system }
                        val next = list.getOrNull(i + 1)?.takeUnless { it.system }
                        val showSender = isGroup && !m.mine &&
                            (prev == null || prev.mine || prev.senderName != m.senderName)
                        // A date rule whenever the day changes — without it a thread reads
                        // as one endless conversation and "9:41" could be from any week.
                        val day = dayLabel(m.sentAt)
                        if (day != null && day != dayLabel(prev?.sentAt)) DaySeparator(day)
                        // Where the reader left off. Drawn once, at the first message they
                        // hadn't seen — the single most useful line in any messenger, and
                        // the data (unread_count) was already on the thread row.
                        if (unreadFromId != null && m.id == unreadFromId) UnreadDivider(unreadCount)
                        // Consecutive bubbles from the same side hug; a change of speaker
                        // opens a gap. That rhythm is what makes a thread scannable.
                        val tight = prev != null && prev.mine == m.mine && day == dayLabel(prev.sentAt)
                        Spacer(Modifier.height(if (tight) 3.dp else 10.dp))
                        // One timestamp per RUN, on its last bubble. Stamping every bubble
                        // meant four lines sent in one breath carried four near-identical
                        // times — noise that made the thread look like a log file.
                        val endsRun = next == null || next.mine != m.mine ||
                            dayLabel(next.sentAt) != day
                        // In a group, the speaker's face sits beside the LAST bubble of their run,
                        // so a busy thread reads as people, not a column of grey.
                        val lastOfSpeaker = next == null || next.senderId != m.senderId ||
                            dayLabel(next.sentAt) != day
                        val glow by androidx.compose.animation.animateColorAsState(
                            if (highlightId == m.id) HaraanColors.EventsBlue.copy(alpha = 0.12f) else Color.Transparent,
                            label = "hitGlow",
                        )
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(glow),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                        if (isGroup && !m.mine) {
                            if (lastOfSpeaker) {
                                Box(Modifier.padding(bottom = if (m.reactions.isNotEmpty()) 18.dp else 0.dp)) {
                                    Avatar(m.senderAvatar?.let { com.haraan.app.data.ApiConfig.mediaUrl(it) }, m.senderName ?: "", 28.dp)
                                }
                            } else {
                                Spacer(Modifier.width(28.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                        Box(Modifier.weight(1f)) {
                        Bubble(
                            m,
                            showSenderName = showSender,
                            showTime = endsRun,
                            // Ticks only on your OWN messages, and only where the answer is
                            // real: a group has many recipients, so the server sends null
                            // and nothing is drawn rather than a tick that means "someone".
                            status = if (m.mine && !m.deleted) {
                                receiptFor(m.sentAt, theirDeliveredAt, theirReadAt)
                            } else {
                                null
                            },
                            onLongPress = { sheetFor = m },
                            onOpenShare = onOpenShare,
                            refreshCard = refreshCard,
                            onOpenPhoto = { url -> viewingPhoto = url },
                            onVote = if (onVote != null && requestState != "incoming") { poll, ids -> vote(poll.id, ids) } else null,
                        )
                        }
                        }
                    }
                    // In flight, below everything that has landed.
                    items(outbox, key = { it.tempId }) { p ->
                        Spacer(Modifier.height(3.dp))
                        PendingBubble(p) {
                            // Retry: drop it from the outbox and send it again.
                            outbox = outbox.filterNot { it.tempId == p.tempId }
                            scope.launch {
                                sendWithOutbox(p.body, p.replyToId, p.share, { outbox }, { outbox = it }, send, photo = p.photo, sendPhoto = sendPhoto, voice = p.voice, sendVoice = sendVoice, poll = p.poll, createPoll = createPoll) {
                                    messages = it(messages)
                                }
                            }
                        }
                    }
                    // Their dots, where their next message will land. Springs up from the
                    // composer and folds away; always present as an item so the list's
                    // indexes don't shift when it comes and goes.
                    item(key = "typing") {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = typingFrom != null,
                            enter = androidx.compose.animation.expandVertically(
                                androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = 500f),
                                expandFrom = Alignment.Top,
                            ) + androidx.compose.animation.fadeIn() +
                                androidx.compose.animation.slideInVertically(
                                    androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 420f),
                                ) { it / 2 },
                            exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut(),
                        ) {
                            val typist = typingFrom
                            val from = messages?.lastOrNull { it.senderId.toString() == typist }
                            TypingBubble {
                                if (isGroup) Avatar(from?.senderAvatar, from?.senderName ?: "", 26.dp)
                                else Avatar(avatar, title, 26.dp)
                            }
                        }
                    }
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = !searchOpen && messages != null && (awayFromEnd || newBelow > 0),
                enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.7f),
                exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut(targetScale = 0.7f),
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 12.dp),
            ) {
                Row(
                    Modifier
                        .shadow(6.dp, RoundedCornerShape(50))
                        .clip(RoundedCornerShape(50))
                        .background(if (newBelow > 0) HaraanColors.EventsBlue else Color.White)
                        .pressable(haptic = Feel.SELECT) {
                            newBelow = 0
                            scope.launch {
                                val total = listState.layoutInfo.totalItemsCount
                                if (total > 0) listState.animateScrollToItem(total - 1)
                            }
                        }
                        .padding(horizontal = if (newBelow > 0) 14.dp else 11.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        "Jump to the latest message",
                        tint = if (newBelow > 0) Color.White else HaraanColors.EventsBlue,
                        modifier = Modifier.size(20.dp),
                    )
                    if (newBelow > 0) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (newBelow == 1) "1 new" else "$newBelow new",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        // Long press: the thread falls back and the message stays lit, with a reaction row
        // above it and its actions below — the gesture people already know. "Message info"
        // opens the fuller sheet underneath, which is where the receipt timeline lives.
        sheetFor?.let { target ->
            if (showInfoFor?.id == target.id) {
                MessageSheet(
                    message = target,
                    deliveredAt = theirDeliveredAt,
                    readAt = theirReadAt,
                    note = actionNote,
                    canUnsend = target.mine && !target.deleted && onUnsend != null,
                    onCopy = {
                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(target.body.ifBlank { target.share?.title.orEmpty() }))
                        sheetFor = null; showInfoFor = null; actionNote = ""
                    },
                    onUnsend = {
                        scope.launch {
                            val ok = onUnsend?.invoke(target.id) ?: false
                            if (ok) {
                                messages = messages?.map {
                                    if (it.id == target.id) it.copy(body = "", deleted = true) else it
                                }
                                sheetFor = null; showInfoFor = null; actionNote = ""
                            } else {
                                actionNote = "Couldn't unsend that message."
                            }
                        }
                    },
                    onDismiss = { sheetFor = null; showInfoFor = null; actionNote = "" },
                )
            } else {
                MessageActionOverlay(
                    message = target,
                    receiptLine = receiptDetail(target, theirDeliveredAt, theirReadAt),
                    canUnsend = target.mine && !target.deleted && onUnsend != null,
                    onReact = { emoji ->
                        scope.launch {
                            onReact?.invoke(target.id, emoji)
                            // Re-read so the count is the server's, not a local guess. Merged
                            // by id rather than replacing the list, which would drop any older
                            // history the reader had scrolled back to.
                            val fresh = (loadPage?.invoke(null)?.messages ?: load(null)).associateBy { it.id }
                            if (fresh.isNotEmpty()) {
                                messages = messages?.map { fresh[it.id] ?: it }
                            }
                            sheetFor = null
                        }
                    },
                    onCopy = {
                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(target.body.ifBlank { target.share?.title.orEmpty() }))
                        sheetFor = null
                    },
                    onUnsend = {
                        scope.launch {
                            val ok = onUnsend?.invoke(target.id) ?: false
                            if (ok) {
                                messages = messages?.map {
                                    if (it.id == target.id) it.copy(body = "", deleted = true) else it
                                }
                                sheetFor = null
                            } else {
                                actionNote = "Couldn't unsend that message."
                            }
                        }
                    },
                    onReply = { replyingTo = target; sheetFor = null },
                    onForward = if (onForward != null && forwardTargets.isNotEmpty()) {
                        { forwarding = target; sheetFor = null }
                    } else {
                        null
                    },
                    onInfo = { showInfoFor = target },
                    onDismiss = { sheetFor = null; actionNote = "" },
                    onEdit = if (onEdit != null && canEdit(target, editWindowMinutes)) {
                        {
                            sheetFor = null
                            if (editing == null) parkedDraft = draft
                            editing = target
                            replyingTo = null
                            draft = target.body
                        }
                    } else {
                        null
                    },
                )
            }
        }

        forwarding?.let { target ->
            ForwardPicker(
                threads = forwardTargets,
                onPick = { thread ->
                    scope.launch {
                        val ok = onForward?.invoke(target.id, thread.id) ?: false
                        forwarding = null
                        actionNote = if (ok) "" else "Couldn't forward that message."
                    }
                },
                onDismiss = { forwarding = null },
            )
        }

        if (showPollComposer) {
            PollComposer(
                onCreate = { q, options, multiple ->
                    showPollComposer = false
                    scope.launch {
                        sendWithOutbox(q, null, null, { outbox }, { outbox = it }, send,
                            poll = PendingPoll(q, options, multiple), createPoll = createPoll) { update ->
                            messages = update(messages)
                        }
                    }
                },
                onDismiss = { showPollComposer = false },
            )
        }

        if (showSharePicker) {
            SharePicker(
                search = searchShare,
                onPick = { card ->
                    showSharePicker = false
                    // Goes through the same outbox as typed text, so a card on a bad
                    // connection shows "Sending" and "Tap to retry" like any other line.
                    val quoted = replyingTo?.id
                    replyingTo = null
                    scope.launch {
                        sendWithOutbox("", quoted, card, { outbox }, { outbox = it }, send) { update ->
                            messages = update(messages)
                        }
                    }
                },
                onDismiss = { showSharePicker = false },
            )
        }

        if (showMutePicker) {
            MutePicker(
                onPick = { hours ->
                    showMutePicker = false
                    scope.launch {
                        val now = onMute?.invoke(hours)
                        if (now != null) isMuted = now
                        else android.widget.Toast.makeText(context, "Couldn't mute. Try again.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { showMutePicker = false },
            )
        }

        if (confirmBlock) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { confirmBlock = false },
                title = { Text("Block $title?", fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "They won't be able to message you or follow you, and you'll stop following each other. " +
                            "They aren't told. You can unblock them from their profile.",
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        confirmBlock = false
                        scope.launch {
                            val ok = onBlock?.invoke() ?: false
                            android.widget.Toast.makeText(
                                context,
                                if (ok) "$title is blocked." else "Couldn't block. Try again.",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                            if (ok) onClose()
                        }
                    }) { Text("Block", color = HaraanColors.Danger, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { confirmBlock = false }) {
                        Text("Cancel", color = HaraanColors.TextSecondary)
                    }
                },
                containerColor = Color.White,
            )
        }

        if (showReport) {
            com.haraan.app.ui.profile.PlayerReportSheet(
                name = title,
                onDismiss = { showReport = false },
                onSubmit = { reason, details ->
                    showReport = false
                    scope.launch {
                        val ok = onReport?.invoke(reason, details) ?: false
                        android.widget.Toast.makeText(
                            context,
                            if (ok) "Thanks — our team will look into it." else "Couldn't send the report. Try again.",
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    }
                },
            )
        }

        photoToSend?.let { photo ->
            ChatPhotoPreview(
                photo = photo,
                recipient = title,
                onSend = { caption ->
                    photoToSend = null
                    val quoted = replyingTo?.id
                    replyingTo = null
                    scope.launch {
                        sendWithOutbox(caption, quoted, null, { outbox }, { outbox = it }, send, photo = photo, sendPhoto = sendPhoto) { update ->
                            messages = update(messages)
                        }
                    }
                },
                onCancel = { photoToSend = null },
            )
        }

        viewingPhoto?.let { url -> ChatPhotoViewer(url) { viewingPhoto = null } }

        if (confirmLeave) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { if (!leaving) confirmLeave = false },
                title = { Text("Leave group?", fontWeight = FontWeight.Bold) },
                text = { Text("You'll stop receiving messages from \"$title\". You can be added back by a member.") },
                confirmButton = {
                    androidx.compose.material3.TextButton(
                        enabled = !leaving,
                        onClick = {
                            leaving = true
                            scope.launch {
                                val ok = onLeave?.invoke() ?: false
                                leaving = false
                                confirmLeave = false
                                if (ok) onClose()
                            }
                        },
                    ) { Text("Leave", color = HaraanColors.Danger, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(enabled = !leaving, onClick = { confirmLeave = false }) {
                        Text("Cancel", color = HaraanColors.TextSecondary)
                    }
                },
                containerColor = Color.White,
            )
        }

        // ── Composer ──────────────────────────────────────────────────────────────
        //
        // Was a Material OutlinedTextField: a boxed form field with a floating border, in
        // an app whose every other input is a filled pill (the search field twenty lines
        // up in this same file). It read as a settings screen, not a conversation.
        // What you are answering, above the input — so the quote is visible while you type
        // rather than a mode you have to remember you are in.
        editing?.let { e ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(HaraanColors.Field)
                    .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Edit, null, tint = HaraanColors.EventsBlue, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Editing message", color = HaraanColors.EventsBlue, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Text(e.body, color = HaraanColors.TextSecondary, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    Modifier.size(30.dp).clip(CircleShape).pressable { editing = null; draft = parkedDraft; parkedDraft = "" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Close, "Cancel edit", tint = HaraanColors.TextMuted, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        replyingTo?.let { q ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(HaraanColors.Field)
                    .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .width(3.dp)
                        .heightIn(min = 28.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(HaraanColors.EventsBlue),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (q.mine) "Replying to yourself" else "Replying to ${q.senderName ?: title}",
                        color = HaraanColors.EventsBlue,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        q.body,
                        color = HaraanColors.TextSecondary,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    Modifier.size(30.dp).clip(CircleShape).pressable { replyingTo = null },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Close, "Cancel reply", tint = HaraanColors.TextMuted, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        val requestLeft = if (requestState == "outgoing") requestMessagesLeft else null
        val mayPost = requestState != "incoming" && canSend && (requestLeft == null || requestLeft > 0)
        if (requestState == "incoming") {
            RequestPanel(
                name = title,
                busy = answeringRequest,
                onAccept = {
                    answeringRequest = true
                    scope.launch {
                        val ok = onAcceptRequest?.invoke() ?: false
                        answeringRequest = false
                        if (ok) requestState = null
                        else android.widget.Toast.makeText(draftContext, "Couldn't accept. Try again.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                onDelete = {
                    answeringRequest = true
                    scope.launch {
                        val ok = onDeclineRequest?.invoke() ?: false
                        answeringRequest = false
                        if (ok) onClose()
                        else android.widget.Toast.makeText(draftContext, "Couldn't delete. Try again.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                onBlock = if (onBlock != null) { { confirmBlock = true } } else null,
            )
        } else if (recording) {
            RecordingBar(
                elapsedMs = recordMs,
                maxMs = voiceMaxSeconds * 1000,
                onCancel = { finishRecording(false) },
                onSend = { finishRecording(true) },
            )
        } else if (!mayPost) {
            Text(
                when {
                    requestState == "outgoing" -> "Waiting for $title to accept your request."
                    else -> "You can't reply in this chat."
                },
                color = HaraanColors.TextSecondary,
                fontSize = 13.5.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 18.dp),
            )
        } else {
        if (requestLeft != null) {
            Text(
                "$title hasn't accepted yet · $requestLeft more ${if (requestLeft == 1) "message" else "messages"} until they do",
                color = HaraanColors.TextMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            // Share a match, venue or player. Beside the field, not inside a menu: in a sports
            // chat "here's the match" is as common as a typed line.
            //
            // It folds away while you type — the field takes its room, the way a camera app's
            // tools step aside once you start a caption — and springs back when the box is empty.
            androidx.compose.animation.AnimatedVisibility(
                visible = photosEnabled && sendPhoto != null && draft.isEmpty() && editing == null && attached == null,
                enter = androidx.compose.animation.expandHorizontally(
                    androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 500f),
                ) + androidx.compose.animation.scaleIn(initialScale = 0.6f) + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.shrinkHorizontally() +
                    androidx.compose.animation.scaleOut(targetScale = 0.6f) + androidx.compose.animation.fadeOut(),
            ) {
                Row {
                    Box(
                        Modifier
                            .size(46.dp)
                            .pressable(enabled = !preparingPhoto, haptic = Feel.SELECT) {
                                pickPhoto.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                                    )
                                )
                            }
                            .clip(CircleShape)
                            .background(HaraanColors.Field),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (preparingPhoto) {
                            CircularProgressIndicator(color = HaraanColors.EventsBlue, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Filled.Photo, "Send a photo", tint = HaraanColors.EventsBlue, modifier = Modifier.size(22.dp))
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = (shareEnabled || createPoll != null) && draft.isEmpty() && editing == null && attached == null,
                enter = androidx.compose.animation.expandHorizontally(
                    androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 500f),
                ) + androidx.compose.animation.scaleIn(initialScale = 0.6f) + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.shrinkHorizontally() +
                    androidx.compose.animation.scaleOut(targetScale = 0.6f) + androidx.compose.animation.fadeOut(),
            ) {
                Row {
                    Box {
                        Box(
                            Modifier
                                .size(46.dp)
                                .pressable(haptic = Feel.SELECT) {
                                    when {
                                        shareEnabled && createPoll != null -> showAttach = true
                                        createPoll != null -> showPollComposer = true
                                        else -> showSharePicker = true
                                    }
                                }
                                .clip(CircleShape)
                                .background(HaraanColors.Field),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Add, "Add a poll or share a match, venue or player", tint = HaraanColors.EventsBlue, modifier = Modifier.size(22.dp))
                        }
                        androidx.compose.material3.DropdownMenu(
                            expanded = showAttach,
                            onDismissRequest = { showAttach = false },
                            containerColor = Color.White,
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            ThreadMenuItem("Poll", Icons.Filled.Poll) { showAttach = false; showPollComposer = true }
                            ThreadMenuItem("Match, venue or player", Icons.Filled.Share) { showAttach = false; showSharePicker = true }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                }
            }
            val composerView = androidx.compose.ui.platform.LocalView.current
            Column(
                Modifier
                    .weight(1f)
                    // Grows line by line as you write instead of snapping taller.
                    .animateContentSize(androidx.compose.animation.core.spring(stiffness = 600f))
                    .clip(RoundedCornerShape(if (attached != null) 18.dp else 22.dp))
                    .background(HaraanColors.Field),
            ) {
            // The card going with this message, as it will arrive — ✕ takes it off.
            attached?.let { card ->
                Box(Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp)) {
                    SharedCardView(card, onOpen = null)
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC111318))
                            .pressable(haptic = Feel.SELECT) { attached = null },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Close, "Remove card", tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp)) {
                if (draft.isEmpty()) {
                    Text("Message", color = HaraanColors.TextMuted, fontSize = 14.5.sp)
                }
                BasicTextField(
                    value = draft,
                    onValueChange = { next ->
                        val text = next.take(MAX_MESSAGE_CHARS)
                        // A light tick on the first character: the thread has noticed you.
                        if (draft.isEmpty() && text.isNotEmpty()) composerView.performHapticFeedback(Feel.SELECT)
                        draft = text
                        val now = System.currentTimeMillis()
                        if (onTyping != null && text.isNotBlank() && now - lastTypingPing > 3_000L) {
                            lastTypingPing = now
                            scope.launch { onTyping() }
                        }
                    },
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = HaraanColors.TextPrimary,
                        fontSize = 14.5.sp,
                        lineHeight = 20.sp,
                    ),
                    cursorBrush = SolidColor(HaraanColors.EventsBlue),
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                // Only near the limit, where it is useful — a counter from the first letter
                // turns chatting into form-filling.
                if (draft.length > MAX_MESSAGE_CHARS - 200) {
                    Text(
                        "${draft.length}/$MAX_MESSAGE_CHARS",
                        color = if (draft.length >= MAX_MESSAGE_CHARS) HaraanColors.Danger else HaraanColors.TextMuted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.BottomEnd).offset(y = 9.dp),
                    )
                }
            }
            }
            Spacer(Modifier.width(9.dp))
            val showMic = sendVoice != null && draft.isEmpty() && editing == null && attached == null
            if (showMic) {
                Box(
                    Modifier
                        .size(46.dp)
                        .pressable(haptic = Feel.COMMIT) {
                            val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                                draftContext, android.Manifest.permission.RECORD_AUDIO,
                            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                            if (granted) startRecording() else micPermission.launch(android.Manifest.permission.RECORD_AUDIO)
                        }
                        .clip(CircleShape)
                        .background(HaraanColors.EventsBlue),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Mic, "Record a voice message", tint = Color.White, modifier = Modifier.size(21.dp))
                }
            } else {
            val canSend = draft.trim().isNotEmpty() || (attached != null && editing == null)
            // Grows into place when there is something to send, so the control answers the
            // typing rather than sitting there greyed out.
            val sendScale by animateFloatAsState(
                targetValue = if (canSend) 1f else 0.88f,
                animationSpec = spring(dampingRatio = 0.6f, stiffness = 420f),
                label = "sendScale",
            )
            Box(
                Modifier
                    .size(46.dp)
                    .graphicsLayer { scaleX = sendScale; scaleY = sendScale }
                    .pressable(enabled = canSend, haptic = Feel.COMMIT) {
                        val fixing = editing
                        if (fixing != null) {
                            val text = draft.trim()
                            editing = null
                            draft = parkedDraft
                            parkedDraft = ""
                            if (text == fixing.body.trim()) return@pressable
                            scope.launch {
                                when (val r = onEdit?.invoke(fixing.id, text)) {
                                    com.haraan.app.data.DirectMessageRepository.Outcome.Ok ->
                                        messages = messages?.map { if (it.id == fixing.id) it.copy(body = text, edited = true) else it }
                                    is com.haraan.app.data.DirectMessageRepository.Outcome.Refused ->
                                        android.widget.Toast.makeText(draftContext, r.message, android.widget.Toast.LENGTH_LONG).show()
                                    else ->
                                        android.widget.Toast.makeText(draftContext, "Couldn't save the edit. Try again.", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                            return@pressable
                        }
                        val text = draft.trim()
                        val card = attached
                        draft = ""
                        attached = null
                        com.haraan.app.data.ChatDrafts.set(draftContext, conversationId, "")
                        val quoted = replyingTo?.id
                        replyingTo = null
                        scope.launch {
                            sendWithOutbox(text, quoted, card, { outbox }, { outbox = it }, send) { update ->
                                messages = update(messages)
                            }
                        }
                    }
                    .clip(CircleShape)
                    .background(if (canSend) HaraanColors.EventsBlue else HaraanColors.Field),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (editing != null) Icons.Filled.Check else Icons.AutoMirrored.Filled.Send,
                    if (editing != null) "Save edit" else "Send",
                    tint = if (canSend) Color.White else HaraanColors.TextMuted,
                    modifier = Modifier.size(19.dp),
                )
            }
            }
        }
        }
    }
}

/** The server's limit on one message (`max:2000`); the box stops there rather than failing on send. */
private const val MAX_MESSAGE_CHARS = 2000

/** A message this viewer sent that the server has not confirmed yet. */
data class PendingMessage(
    val tempId: Long,
    val body: String,
    val failed: Boolean = false,
    val replyToId: Long? = null,
    /** A card being shared — the pending bubble shows it, and a retry sends it again. */
    val share: SharedCard? = null,
    /** A photo being sent; [body] is its caption. Held as bytes so a retry re-uploads it. */
    val photo: PreparedPhoto? = null,
    /** A voice note being sent. */
    val voice: PendingVoice? = null,
    /** A poll being sent; [body] is its question. */
    val poll: PendingPoll? = null,
)

/** A recorded voice note waiting to upload. */
class PendingVoice(val bytes: ByteArray, val durationMs: Int)

/** A poll waiting to send. */
data class PendingPoll(val question: String, val options: List<String>, val multiple: Boolean)

/**
 * Send one message through the outbox: show it immediately, then either fold it into the
 * thread or mark it failed. Pulled out of the composable so the retry tap and the send tap
 * are literally the same code path — two copies of this logic is how a retry ends up
 * behaving subtly differently from a first attempt.
 */
private suspend fun sendWithOutbox(
    text: String,
    replyToId: Long?,
    share: SharedCard?,
    outbox: () -> List<PendingMessage>,
    setOutbox: (List<PendingMessage>) -> Unit,
    send: suspend (String, Long?, SharedCard?) -> ChatMessage?,
    photo: PreparedPhoto? = null,
    sendPhoto: (suspend (ByteArray, String, Long?) -> ChatMessage?)? = null,
    voice: PendingVoice? = null,
    sendVoice: (suspend (ByteArray, Int, Long?) -> ChatMessage?)? = null,
    poll: PendingPoll? = null,
    createPoll: (suspend (String, List<String>, Boolean) -> ChatMessage?)? = null,
    updateMessages: ((List<ChatMessage>?) -> List<ChatMessage>) -> Unit,
) {
    if (text.isBlank() && share == null && photo == null && voice == null && poll == null) return
    val tempId = -System.currentTimeMillis()
    // The quote rides with the pending row, so a retry answers the same message rather than
    // quietly becoming a stray line.
    setOutbox(outbox() + PendingMessage(tempId, text, replyToId = replyToId, share = share, photo = photo, voice = voice, poll = poll))
    val sent = when {
        voice != null -> sendVoice?.invoke(voice.bytes, voice.durationMs, replyToId)
        poll != null -> createPoll?.invoke(poll.question, poll.options, poll.multiple)
        photo != null -> sendPhoto?.invoke(photo.jpeg, text, replyToId)
        else -> send(text, replyToId, share)
    }
    if (sent == null) {
        setOutbox(outbox().map { if (it.tempId == tempId) it.copy(failed = true) else it })
    } else {
        setOutbox(outbox().filterNot { it.tempId == tempId })
        updateMessages { current -> (current ?: emptyList()) + sent }
    }
}

/** Where one of your own messages has got to. Null when the answer isn't knowable. */
enum class Receipt { SENT, DELIVERED, READ }

@Composable
private fun Bubble(
    m: ChatMessage,
    showSenderName: Boolean = false,
    showTime: Boolean = true,
    status: Receipt? = null,
    onLongPress: (() -> Unit)? = null,
    onOpenShare: (SharedCard) -> Unit = {},
    refreshCard: suspend (SharedCard) -> SharedCard? = { null },
    onOpenPhoto: (String) -> Unit = {},
    onVote: ((com.haraan.app.data.ChatPoll, List<Long>) -> Unit)? = null,
) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start,
    ) {
        // In a group, name the speaker above the first bubble of their run.
        if (showSenderName && !m.senderName.isNullOrBlank()) {
            Text(
                m.senderName,
                color = HaraanColors.EventsBlue,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
            )
        }
        // An unsent message keeps its place but says plainly what happened — a message that
        // simply disappeared leaves the other person wondering what they missed.
        if (m.deleted) {
            BubbleShell(mine = m.mine, ghost = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Block,
                        null,
                        tint = HaraanColors.TextMuted,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (m.mine) "You unsent this message" else "This message was unsent",
                        color = HaraanColors.TextMuted,
                        fontSize = 13.sp,
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    )
                }
            }
            return@Column
        }
        BubbleShell(mine = m.mine, onLongPress = onLongPress) {
            // "Forwarded" says these aren't the sender's words — the honest half of the
            // label. It deliberately does NOT link back: following a pointer into a thread
            // the reader may not belong to is exactly the leak this app shouldn't have.
            if (m.forwarded) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        null,
                        tint = if (m.mine) Color.White.copy(alpha = 0.7f) else HaraanColors.TextMuted,
                        modifier = Modifier.size(11.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "Forwarded",
                        color = if (m.mine) Color.White.copy(alpha = 0.7f) else HaraanColors.TextMuted,
                        fontSize = 10.5.sp,
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    )
                }
                Spacer(Modifier.height(5.dp))
            }
            // The message being answered, inside the reply's own bubble — so the thread
            // reads top to bottom without hunting upwards for what "yes, that one" meant.
            m.replyTo?.let { q ->
                Row(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (m.mine) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.05f)
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Box(
                        Modifier
                            .width(2.5.dp)
                            .heightIn(min = 24.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (m.mine) Color.White.copy(alpha = 0.8f) else HaraanColors.EventsBlue),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            if (q.mine) "You" else (q.senderName ?: "Them"),
                            color = if (m.mine) Color.White else HaraanColors.EventsBlue,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            if (q.deleted) "Unsent message" else q.body,
                            color = if (m.mine) Color.White.copy(alpha = 0.85f) else HaraanColors.TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            fontStyle = if (q.deleted) androidx.compose.ui.text.font.FontStyle.Italic
                                else androidx.compose.ui.text.font.FontStyle.Normal,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            m.share?.let { card ->
                SharedCardView(card, onOpen = onOpenShare, refresh = refreshCard)
                if (m.body.isNotBlank()) Spacer(Modifier.height(8.dp))
            }
            m.image?.let { url ->
                ChatPhoto(url, m.imageWidth, m.imageHeight, onClick = { onOpenPhoto(url) }, onLongPress = onLongPress)
                if (m.body.isNotBlank()) Spacer(Modifier.height(6.dp))
            }
            m.audio?.let { url -> VoiceNote(url, m.audioDurationMs ?: 0, m.mine) }
            m.poll?.let { poll -> PollCard(poll, m.mine, onVote?.let { v -> { ids -> v(poll, ids) } }) }
            // A card, photo, voice note or poll sent on its own has no words of its own;
            // an empty Text would still take a line (and a poll's body IS its question).
            if (m.poll == null && m.audio == null && (m.body.isNotBlank() || (m.share == null && m.image == null))) {
                // Links open in the browser; the rest of the bubble still long-presses.
                val annotated = remember(m.body, m.mine) { linkified(m.body, m.mine) }
                Text(
                    annotated,
                    color = if (m.mine) Color.White else HaraanColors.TextPrimary,
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp,
                )
            }
            // Time, and — on your own messages — how far it has got. Both live inside the
            // bubble, on one line, so a run of messages doesn't grow a column of metadata.
            val time = timeLabel(m.sentAt).takeIf { showTime }
            if (time != null || status != null || m.edited) {
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    if (m.edited) {
                        Text(
                            "edited",
                            color = if (m.mine) Color.White.copy(alpha = 0.75f) else HaraanColors.TextMuted,
                            fontSize = 10.5.sp,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                        )
                        if (time != null) Spacer(Modifier.width(5.dp))
                    }
                    if (time != null) {
                        Text(
                            time,
                            color = if (m.mine) Color.White.copy(alpha = 0.75f) else HaraanColors.TextMuted,
                            fontSize = 10.5.sp,
                        )
                    }
                    if (status != null) {
                        Spacer(Modifier.width(4.dp))
                        ReceiptTicks(status)
                    }
                }
            }
        }
        // Reactions hang under the bubble they belong to, overlapping it slightly — the
        // convention that says "this is ON the message" rather than a reply beneath it.
        if (m.reactions.isNotEmpty()) {
            Row(
                Modifier.offset(y = (-6).dp).padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                m.reactions.forEach { r ->
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White)
                            .border(
                                1.dp,
                                if (r.mine) HaraanColors.EventsBlue.copy(alpha = 0.5f) else HaraanColors.BorderLight,
                                RoundedCornerShape(50),
                            )
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(r.emoji, fontSize = 12.sp)
                        // The count only earns its place once more than one person reacted.
                        if (r.count > 1) {
                            Spacer(Modifier.width(3.dp))
                            Text(
                                "${r.count}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = HaraanColors.TextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * One tick sent, two delivered, two blue read — the convention everybody already knows, so
 * it needs no legend. Drawn as two overlapping checks rather than a "✓✓" string, which
 * renders differently on every device font.
 */
@Composable
private fun ReceiptTicks(status: Receipt) {
    val tint = when (status) {
        Receipt.READ -> Color(0xFF7DD3FC)          // the blue that reads on a blue bubble
        else -> Color.White.copy(alpha = 0.75f)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Check, null, tint = tint, modifier = Modifier.size(12.dp))
        if (status != Receipt.SENT) {
            Icon(
                Icons.Filled.Check,
                null,
                tint = tint,
                modifier = Modifier.size(12.dp).offset(x = (-6).dp),
            )
        }
    }
}

/**
 * Which tick a message has earned, by comparing when it was sent against how far the other
 * side has got. Anything unknowable — no timestamps, a group, an unparseable date — returns
 * SENT rather than inventing a stronger claim.
 */
private fun receiptFor(sentAt: String?, deliveredAt: String?, readAt: String?): Receipt {
    val sent = parseIso(sentAt)?.time ?: return Receipt.SENT
    val read = parseIso(readAt)?.time
    if (read != null && read >= sent) return Receipt.READ
    val delivered = parseIso(deliveredAt)?.time
    if (delivered != null && delivered >= sent) return Receipt.DELIVERED
    return Receipt.SENT
}

/** The same fact in words, for the long-press sheet: "Sent 3:14 PM · Read 3:15 PM". */
private fun receiptDetail(m: ChatMessage, deliveredAt: String?, readAt: String?): String {
    val parts = mutableListOf<String>()
    timeLabel(m.sentAt)?.let { parts += "Sent $it" }
    if (m.mine && !m.deleted) {
        when (receiptFor(m.sentAt, deliveredAt, readAt)) {
            Receipt.READ -> timeLabel(readAt)?.let { parts += "Read $it" }
            Receipt.DELIVERED -> timeLabel(deliveredAt)?.let { parts += "Delivered $it" }
            Receipt.SENT -> parts += "Not delivered yet"
        }
    }
    return parts.joinToString("  ·  ").ifBlank { "No timestamp" }
}

/**
 * The long-press sheet: what this message is, how far it got, and what you can do about it.
 *
 * Rises from the bottom with the platform's own spring, carries a drag handle, and puts the
 * destructive action last behind a divider — the shape of the menus people already use every
 * day, rather than a dialog box that could belong to any app.
 */
@Composable
private fun MessageSheet(
    message: ChatMessage,
    deliveredAt: String?,
    readAt: String?,
    note: String,
    canUnsend: Boolean,
    onCopy: () -> Unit,
    onUnsend: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState()
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        dragHandle = { androidx.compose.material3.BottomSheetDefaults.DragHandle() },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 26.dp)) {
            if (!message.deleted) {
                // The message itself, quoted the way a reply would quote it — so there is
                // never a doubt about which bubble the actions apply to.
                Row(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .heightIn(min = 20.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(HaraanColors.EventsBlue.copy(alpha = 0.5f)),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        message.body,
                        color = HaraanColors.TextPrimary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(18.dp))
            }

            // Receipt timeline. Three fixed rows, so the message's progress reads as a
            // journey with a next step rather than a single word that changes meaning.
            if (message.mine && !message.deleted) {
                val state = receiptFor(message.sentAt, deliveredAt, readAt)
                ReceiptRow(
                    "Sent", timeLabel(message.sentAt), reached = true, ticks = 1,
                )
                ReceiptRow(
                    "Delivered",
                    timeLabel(deliveredAt),
                    reached = state != Receipt.SENT,
                    ticks = 2,
                )
                ReceiptRow(
                    "Read",
                    timeLabel(readAt),
                    reached = state == Receipt.READ,
                    ticks = 2,
                    blue = true,
                )
            } else {
                ReceiptRow("Sent", timeLabel(message.sentAt), reached = true, ticks = 0)
            }

            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(HaraanColors.BorderLight))
            Spacer(Modifier.height(6.dp))

            if (!message.deleted) {
                SheetAction(Icons.Filled.ContentCopy, "Copy text", onClick = onCopy)
            }
            if (canUnsend) {
                SheetAction(
                    Icons.Filled.Block,
                    "Unsend for everyone",
                    tint = HaraanColors.Danger,
                    onClick = onUnsend,
                )
            }

            if (note.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(note, color = HaraanColors.Danger, fontSize = 12.5.sp)
            }
        }
    }
}

/** One step of the receipt timeline. Unreached steps are present but visibly not yet true. */
@Composable
private fun ReceiptRow(
    label: String,
    time: String?,
    reached: Boolean,
    ticks: Int,
    blue: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = when {
            !reached -> HaraanColors.BorderLight
            blue -> HaraanColors.EventsBlue
            else -> HaraanColors.TextSecondary
        }
        Box(Modifier.width(26.dp), contentAlignment = Alignment.CenterStart) {
            if (ticks > 0) {
                Row {
                    Icon(Icons.Filled.Check, null, tint = tint, modifier = Modifier.size(14.dp))
                    if (ticks > 1) {
                        Icon(
                            Icons.Filled.Check,
                            null,
                            tint = tint,
                            modifier = Modifier.size(14.dp).offset(x = (-7).dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            color = if (reached) HaraanColors.TextPrimary else HaraanColors.TextMuted,
            fontSize = 13.5.sp,
            fontWeight = if (reached) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        Text(
            // A step that hasn't happened says so, instead of showing a blank where a
            // time should be.
            if (reached) (time ?: "—") else "Not yet",
            color = if (reached) HaraanColors.TextSecondary else HaraanColors.TextMuted,
            fontSize = 12.5.sp,
        )
    }
}

/** One tappable row in the sheet: icon, label, full-width press target. */
@Composable
private fun SheetAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = HaraanColors.TextPrimary,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .pressable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, color = tint, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Where to forward a message: your other conversations, newest first.
 *
 * The list comes from the threads already loaded for the inbox, minus this one — so the
 * picker can never offer a thread you are not in, and the server checks it again anyway.
 */
@Composable
private fun ForwardPicker(
    threads: List<com.haraan.app.data.ChatThread>,
    onPick: (com.haraan.app.data.ChatThread) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState()
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(
                "Forward to",
                color = HaraanColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            if (threads.isEmpty()) {
                Text(
                    "You have no other conversations to forward this to.",
                    color = HaraanColors.TextSecondary,
                    fontSize = 13.5.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
            threads.take(20).forEach { thread ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .pressable(haptic = Feel.COMMIT) { onPick(thread) }
                        .padding(horizontal = 20.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (thread.isGroup) GroupAvatar(thread, 40.dp) else Avatar(thread.avatar, thread.name, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        thread.name,
                        color = HaraanColors.TextPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        null,
                        tint = HaraanColors.EventsBlue,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

/** A message in flight, or one that failed and can be tapped to retry. */
@Composable
private fun PendingBubble(p: PendingMessage, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        BubbleShell(mine = true, dimmed = !p.failed, failed = p.failed, onClick = if (p.failed) onRetry else null) {
            // The card as picked — not tappable while in flight, so a tap means "retry".
            p.share?.let { SharedCardView(it, onOpen = null) }
            p.photo?.let { ph ->
                ChatPhoto(ph.uri, ph.width, ph.height, onClick = if (p.failed) onRetry else null)
                if (p.body.isNotBlank()) Spacer(Modifier.height(6.dp))
            }
            p.voice?.let { v -> VoiceNote(null, v.durationMs, mine = true, pending = true) }
            p.poll?.let { pl ->
                Text("📊 Poll", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            if (p.voice == null && (p.body.isNotBlank() || (p.share == null && p.photo == null))) {
                Text(
                    p.body,
                    color = Color.White,
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp,
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.align(Alignment.End)) {
                Icon(
                    if (p.failed) Icons.Filled.ErrorOutline else Icons.Filled.Schedule,
                    null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(11.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (p.failed) "Tap to retry" else "Sending",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 10.5.sp,
                    fontWeight = if (p.failed) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

/**
 * The bubble itself.
 *
 * Width is a FRACTION of the screen, not a fixed 280dp: on a 720px-wide phone that constant
 * was almost the entire width, so a two-word reply and a paragraph looked the same size and
 * the thread lost its shape.
 */
@Composable
private fun BubbleShell(
    mine: Boolean,
    dimmed: Boolean = false,
    failed: Boolean = false,
    /** An unsent message: no fill, just an outline, so it reads as an absence. */
    ghost: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(
        topStart = 16.dp,
        topEnd = 16.dp,
        // The squared corner points at its sender, so who said what is readable
        // without colour alone carrying it.
        bottomStart = if (mine) 16.dp else 4.dp,
        bottomEnd = if (mine) 4.dp else 16.dp,
    )
    val fill = when {
        ghost -> Color.Transparent
        failed -> HaraanColors.Danger
        mine && dimmed -> HaraanColors.EventsBlue.copy(alpha = 0.55f)
        mine -> HaraanColors.EventsBlue
        else -> HaraanColors.Field
    }
    // widthIn(max), NOT fillMaxWidth(fraction): a fraction makes every bubble that width,
    // so a two-word reply blew out to the same slab as a paragraph and the thread lost its
    // shape entirely. A max lets short messages hug their text and long ones wrap.
    val maxBubble = (LocalConfiguration.current.screenWidthDp * 0.78f).dp
    val view = androidx.compose.ui.platform.LocalView.current
    Column(
        Modifier
            .widthIn(max = maxBubble)
            .clip(shape)
            .background(fill)
            .then(
                if (!mine || ghost) Modifier.border(1.dp, HaraanColors.BorderLight, shape) else Modifier
            )
            .then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier)
            .then(
                if (onLongPress != null) {
                    Modifier.combinedClickable(
                        onClick = {},
                        onLongClick = { view.performHapticFeedback(Feel.SELECT); onLongPress() },
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        content = content,
    )
}

/** "3 new messages" — where the reader left off, in the app's own blue. */
@Composable
private fun UnreadDivider(count: Int) {
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).height(1.dp).background(HaraanColors.EventsBlue.copy(alpha = 0.35f)))
        Text(
            if (count == 1) "1 new message" else "$count new messages",
            color = HaraanColors.EventsBlue,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        Box(Modifier.weight(1f).height(1.dp).background(HaraanColors.EventsBlue.copy(alpha = 0.35f)))
    }
}

/**
 * The top of the loaded history: a small spinner while the page above loads, and — once the
 * server says there is nothing older — a quiet line saying so, so an empty scroll upwards
 * reads as "that's everything" rather than "it's stuck".
 */
@Composable
private fun HistoryHeader(loading: Boolean, reachedStart: Boolean) {
    when {
        loading -> Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                color = HaraanColors.EventsBlue,
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp),
            )
        }
        reachedStart -> Text(
            "Start of your conversation",
            color = HaraanColors.TextMuted,
            fontSize = 11.5.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        )
        // Zero height, but a real item: the scroll maths counts on it being there.
        else -> Spacer(Modifier.height(1.dp))
    }
}

/** The date rule between days — a centred, quiet marker, not a heading. */
@Composable
private fun DaySeparator(label: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(HaraanColors.Field)
                .padding(horizontal = 12.dp, vertical = 5.dp),
        ) {
            Text(label, color = HaraanColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** "9:41 pm" for one message. Null when the server sent no timestamp — never a guess. */
private fun timeLabel(iso: String?): String? {
    val at = parseIso(iso) ?: return null
    return java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(at)
}

/** "Today" / "Yesterday" / "12 Aug 2026" — what the date rule shows. */
private fun dayLabel(iso: String?): String? {
    val at = parseIso(iso) ?: return null
    val cal = java.util.Calendar.getInstance().apply { time = at }
    val now = java.util.Calendar.getInstance()
    fun sameDay(a: java.util.Calendar, b: java.util.Calendar) =
        a.get(java.util.Calendar.YEAR) == b.get(java.util.Calendar.YEAR) &&
            a.get(java.util.Calendar.DAY_OF_YEAR) == b.get(java.util.Calendar.DAY_OF_YEAR)
    if (sameDay(cal, now)) return "Today"
    val yesterday = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, -1) }
    if (sameDay(cal, yesterday)) return "Yesterday"
    val sameYear = cal.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR)
    val pattern = if (sameYear) "d MMM" else "d MMM yyyy"
    return java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault()).format(at)
}

/** The server sends ISO-8601; a value it can't parse yields null rather than a wrong date. */
private fun parseIso(iso: String?): java.util.Date? {
    if (iso.isNullOrBlank()) return null
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd HH:mm:ss",
    )
    for (p in patterns) {
        runCatching {
            return java.text.SimpleDateFormat(p, java.util.Locale.US).parse(iso)
        }
    }
    return null
}

/**
 * Create a group: name it, then pick members from your mutual follows.
 *
 * The picker's only contents are people who follow you back — the same rule as a 1:1,
 * applied per member — so nobody can be dropped into a group by someone they haven't
 * connected with. An empty picker says why rather than showing a dead list.
 */
@Composable
fun NewGroupScreen(
    loadCandidates: suspend () -> List<com.haraan.app.data.ChatCandidate>,
    create: suspend (String, List<String>) -> com.haraan.app.data.DirectMessageRepository.GroupResult,
    onCreated: (ChatThread) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var candidates by remember { mutableStateOf<List<com.haraan.app.data.ChatCandidate>?>(null) }
    var name by remember { mutableStateOf("") }
    val selected = remember { mutableStateListOf<String>() }
    var creating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    BackHandler(enabled = true) { onClose() }
    LaunchedEffect(Unit) { candidates = loadCandidates() }

    val canCreate = name.trim().isNotEmpty() && selected.isNotEmpty() && !creating

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .statusBarsPadding()
            .imePadding(),
    ) {
        // Header with an inline Create action.
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(38.dp).pressable(onClick = onClose).clip(CircleShape).background(HaraanColors.Field),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = HaraanColors.TextPrimary, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text("New group", color = HaraanColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (canCreate) HaraanColors.EventsBlue else HaraanColors.Field)
                    .pressable(enabled = canCreate, haptic = Feel.COMMIT) {
                        creating = true
                        error = null
                        scope.launch {
                            when (val r = create(name.trim(), selected.toList())) {
                                is com.haraan.app.data.DirectMessageRepository.GroupResult.Ready -> onCreated(r.thread)
                                is com.haraan.app.data.DirectMessageRepository.GroupResult.NotAllowed ->
                                    error = "You can only add players who follow you back."
                                else -> error = "Couldn't create the group. Try again."
                            }
                            creating = false
                        }
                    }
                    .padding(horizontal = 18.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Create",
                    color = if (canCreate) Color.White else HaraanColors.TextMuted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // Group name.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(48.dp)
                .clip(RoundedCornerShape(14.dp)).background(HaraanColors.Field).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Group, null, tint = HaraanColors.TextMuted, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (name.isEmpty()) Text("Group name", color = HaraanColors.TextMuted, fontSize = 15.sp)
                BasicTextField(
                    value = name,
                    onValueChange = { if (it.length <= 80) name = it },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(color = HaraanColors.TextPrimary, fontSize = 15.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(HaraanColors.EventsBlue),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (error != null) {
            Text(
                error!!,
                color = HaraanColors.Danger,
                fontSize = 12.5.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                textAlign = TextAlign.Center,
            )
        }

        Text(
            if (selected.isEmpty()) "Add members" else "Add members · ${selected.size} selected",
            color = HaraanColors.TextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 6.dp),
        )

        when (val list = candidates) {
            null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = HaraanColors.EventsBlue)
            }
            else -> if (list.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(horizontal = 40.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No one to add yet", color = HaraanColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "You can add players who follow you back. Follow some players and have them follow you to start a group.",
                            color = HaraanColors.TextSecondary,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(list, key = { it.playerId }) { cand ->
                        val isSel = selected.contains(cand.playerId)
                        CandidateRow(cand, isSel) {
                            if (isSel) selected.remove(cand.playerId) else selected.add(cand.playerId)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CandidateRow(cand: com.haraan.app.data.ChatCandidate, selected: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressable(onClick = onToggle).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(cand.avatar, cand.name, 46.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(cand.name, color = HaraanColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!cand.username.isNullOrBlank()) {
                Text("@${cand.username}", color = HaraanColors.TextMuted, fontSize = 12.5.sp, maxLines = 1)
            }
        }
        Spacer(Modifier.width(10.dp))
        // Selection check — filled blue when picked, hollow ring when not.
        Box(
            Modifier.size(24.dp).clip(CircleShape)
                .background(if (selected) HaraanColors.EventsBlue else Color.White)
                .then(if (selected) Modifier else Modifier.border(1.5.dp, HaraanColors.BorderLight, CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
        }
    }
}

/** One row of the thread's ⋮ menu. */
@Composable
private fun ThreadMenuItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    androidx.compose.material3.DropdownMenuItem(
        text = {
            Text(
                label,
                color = if (danger) HaraanColors.Danger else HaraanColors.TextPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
            )
        },
        leadingIcon = {
            Icon(icon, null, tint = if (danger) HaraanColors.Danger else HaraanColors.TextSecondary, modifier = Modifier.size(19.dp))
        },
        onClick = onClick,
    )
}

/** How long to mute for — the three answers people actually want. */
@Composable
internal fun MutePicker(onPick: (hours: Int) -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mute notifications", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    "You'll still get the messages — your phone just won't ring for them. They aren't told.",
                    color = HaraanColors.TextSecondary,
                    fontSize = 13.5.sp,
                )
                Spacer(Modifier.height(10.dp))
                listOf(8 to "For 8 hours", 168 to "For a week", -1 to "Until I turn it back on").forEach { (hours, label) ->
                    Text(
                        label,
                        color = HaraanColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .pressable(haptic = Feel.SELECT) { onPick(hours) }
                            .padding(horizontal = 8.dp, vertical = 13.dp),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel", color = HaraanColors.TextSecondary) }
        },
        containerColor = Color.White,
    )
}

/** A long-press action on a chat-list row. */
sealed interface ChatListAction {
    data class Pin(val pinned: Boolean) : ChatListAction
    data class Archive(val archived: Boolean) : ChatListAction
    /** Hours to mute (8 / 168 / -1 forever), 0 to unmute. */
    data class Mute(val hours: Int) : ChatListAction
    /** "Delete chat" — for this viewer only. */
    data object Clear : ChatListAction
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
private fun ThreadActionsSheet(
    thread: ChatThread,
    onPin: () -> Unit,
    onMute: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (thread.isGroup && thread.avatar.isNullOrBlank()) GroupAvatar(thread, 36.dp) else Avatar(thread.avatar, thread.name, 36.dp)
                Spacer(Modifier.width(12.dp))
                Text(thread.name, color = HaraanColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(6.dp))
            if (!thread.archived) {
                SheetRow(Icons.Filled.PushPin, if (thread.pinned) "Unpin" else "Pin to top", onClick = onPin)
            }
            SheetRow(
                if (thread.muted) Icons.Filled.Notifications else Icons.Filled.NotificationsOff,
                if (thread.muted) "Unmute notifications" else "Mute notifications",
                onClick = onMute,
            )
            SheetRow(Icons.Filled.Archive, if (thread.archived) "Move back to Messages" else "Archive", onClick = onArchive)
            SheetRow(Icons.Filled.Delete, "Delete chat", danger = true, onClick = onDelete)
        }
    }
}

@Composable
private fun SheetRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().pressable(onClick = onClick).padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (danger) HaraanColors.Danger else HaraanColors.TextSecondary, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(16.dp))
        Text(label, color = if (danger) HaraanColors.Danger else HaraanColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

/** Found messages; tap one to jump to it in the thread. */
@Composable
private fun SearchResults(
    hits: List<com.haraan.app.data.ChatSearchHit>?,
    query: String,
    otherName: String,
    onPick: (com.haraan.app.data.ChatSearchHit) -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        hits == null -> Box(modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = HaraanColors.EventsBlue, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
        }
        hits.isEmpty() -> Box(modifier.padding(32.dp), contentAlignment = Alignment.TopCenter) {
            Text("No messages with \"$query\".", color = HaraanColors.TextMuted, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
        else -> LazyColumn(modifier) {
            items(hits, key = { it.id }) { h ->
                Column(Modifier.fillMaxWidth().pressable { onPick(h) }.padding(horizontal = 18.dp, vertical = 11.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (h.mine) "You" else (h.senderName ?: otherName),
                            color = HaraanColors.TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(listOfNotNull(dayLabel(h.sentAt), timeLabel(h.sentAt)).joinToString(" "), color = HaraanColors.TextMuted, fontSize = 11.5.sp)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(highlighted(h.body, query), color = HaraanColors.TextSecondary, fontSize = 13.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The query in bold blue inside a result line. */
private fun highlighted(body: String, query: String): androidx.compose.ui.text.AnnotatedString = buildAnnotatedString {
    var i = 0
    val lower = body.lowercase()
    val q = query.lowercase()
    while (i < body.length) {
        val at = if (q.isEmpty()) -1 else lower.indexOf(q, i)
        if (at < 0) { append(body.substring(i)); break }
        append(body.substring(i, at))
        withStyle(SpanStyle(color = HaraanColors.EventsBlue, fontWeight = FontWeight.Bold)) { append(body.substring(at, at + q.length)) }
        i = at + q.length
    }
}

/** Your own words, still inside the edit window. Photos keep their caption editable. */
private fun canEdit(m: ChatMessage, windowMinutes: Int): Boolean {
    if (!m.mine || m.deleted || m.system || m.forwarded || windowMinutes <= 0) return false
    if (m.body.isBlank()) return false
    val sent = parseIso(m.sentAt) ?: return false
    return System.currentTimeMillis() - sent.time < windowMinutes * 60_000L
}

/** "online", "last seen today at 5:40 PM", "last seen yesterday", "last seen 12 Nov". */
private fun presenceLabel(lastSeenIso: String?, online: Boolean): String? {
    if (online) return "online"
    if (parseIso(lastSeenIso) == null) return null
    val time = timeLabel(lastSeenIso)
    return when (val day = dayLabel(lastSeenIso)) {
        "Today" -> "last seen today at $time"
        "Yesterday" -> "last seen yesterday at $time"
        null -> null
        else -> "last seen $day"
    }
}

/**
 * What a message REQUEST shows instead of a composer: who it's from, the promise that they
 * can't tell it was read, and the three answers.
 */
@Composable
private fun RequestPanel(name: String, busy: Boolean, onAccept: () -> Unit, onDelete: () -> Unit, onBlock: (() -> Unit)?) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(HaraanColors.Field)
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("$name wants to message you", color = HaraanColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(
            "They don't follow you back. They won't know you've read this unless you accept.",
            color = HaraanColors.TextSecondary,
            fontSize = 12.5.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            if (onBlock != null) {
                Text(
                    "Block",
                    color = HaraanColors.Danger,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Color.White)
                        .pressable(enabled = !busy, onClick = onBlock).padding(vertical = 12.dp),
                )
            }
            Text(
                "Delete",
                color = HaraanColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Color.White)
                    .pressable(enabled = !busy, haptic = Feel.REMOVE, onClick = onDelete).padding(vertical = 12.dp),
            )
            Text(
                "Accept",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(HaraanColors.EventsBlue)
                    .pressable(enabled = !busy, haptic = Feel.COMMIT, onClick = onAccept).padding(vertical = 12.dp),
            )
        }
    }
}

/** Recording a voice note: a pulsing dot, the time against the limit, cancel and send. */
@Composable
private fun RecordingBar(elapsedMs: Int, maxMs: Int, onCancel: () -> Unit, onSend: () -> Unit) {
    val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "rec")
    val alpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(650),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "recDot",
    )
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(HaraanColors.Field).pressable(haptic = Feel.REMOVE, onClick = onCancel),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Delete, "Cancel recording", tint = HaraanColors.Danger, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(10.dp))
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(HaraanColors.Field).padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(10.dp).graphicsLayer { this.alpha = alpha }.clip(CircleShape).background(HaraanColors.Danger))
            Spacer(Modifier.width(10.dp))
            Text(voiceClock(elapsedMs), color = HaraanColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text("max ${voiceClock(maxMs)}", color = HaraanColors.TextMuted, fontSize = 12.sp)
        }
        Spacer(Modifier.width(9.dp))
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(HaraanColors.EventsBlue).pressable(haptic = Feel.COMMIT, onClick = onSend),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, "Send voice message", tint = Color.White, modifier = Modifier.size(19.dp))
        }
    }
}

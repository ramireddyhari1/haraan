package com.haraan.app.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import com.haraan.app.data.ApiConfig
import com.haraan.app.data.NotificationInbox
import com.haraan.app.data.NotificationUnread
import com.haraan.app.data.RealtimeBus
import com.haraan.app.ui.components.AutoRefresh
import kotlinx.coroutines.flow.filter
import com.haraan.app.data.NotificationItem
import com.haraan.app.data.NotificationRepository
import com.haraan.app.data.TokenStore
import com.haraan.app.ui.pressable
import com.haraan.app.ui.theme.HaraanColors

/**
 * Bell icon → the in-app notification inbox. Backed by /api/notifications: the
 * admin/Haraan team composes messages in the Filament control panel targeted at a
 * segment (everyone / district / state / sport / a user); open apps refetch live
 * via the Reverb `notifications` signal. Opening the sheet marks everything read
 * (and clears the bell dot); the rows that were new keep their blue tint for this
 * glance, under a "New" heading. A notice with a link shows a chevron and opens it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { NotificationRepository() }
    // null = still loading; then a snapshot (possibly empty).
    var inbox by remember { mutableStateOf<NotificationInbox?>(null) }
    // Ids that were unread when they first reached this sheet — they stay "New" while it's open,
    // even after the server marks them read.
    val freshIds = remember { mutableStateListOf<Long>() }

    suspend fun load() {
        val token = TokenStore.getToken(context)
        if (token == null) {
            inbox = NotificationInbox(0, emptyList())
            return
        }
        val loaded = runCatching { repo.getInbox(token) }.getOrNull()
        if (loaded == null) {
            // Keep what's showing on a failed live refresh; only the first load falls back to empty.
            if (inbox == null) inbox = NotificationInbox(0, emptyList())
            return
        }
        loaded.items.filter { !it.read && it.id !in freshIds }.forEach { freshIds.add(it.id) }
        inbox = loaded
        NotificationUnread.clear()
        if (loaded.unread > 0) runCatching { repo.markRead(token, null) }
    }

    LaunchedEffect(Unit) { load() }
    // A message sent while the sheet is open drops straight in.
    LaunchedEffect(Unit) {
        RealtimeBus.updates
            .filter { it == "notifications" || it == RealtimeBus.RECONNECTED }
            .collect { load() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            val current = inbox
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Notifications", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = HaraanColors.TextPrimary)
                if (freshIds.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${freshIds.size} new",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HaraanColors.EventsBlue,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFFEAF2FF))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            when {
                current == null -> NotificationsLoading()
                current.items.isEmpty() -> NotificationsEmpty()
                else -> {
                    val fresh = current.items.filter { it.id in freshIds }
                    val earlier = current.items.filter { it.id !in freshIds }
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
                    ) {
                        if (fresh.isNotEmpty() && earlier.isNotEmpty()) {
                            item(key = "h-new") { SectionLabel("New") }
                        }
                        items(fresh, key = { it.id }) { item ->
                            NotificationRow(item, isNew = true, onOpen = item.deepLink?.let { link -> { openLink(context, link, onDismiss) } })
                        }
                        if (fresh.isNotEmpty() && earlier.isNotEmpty()) {
                            item(key = "h-earlier") { SectionLabel("Earlier") }
                        }
                        items(earlier, key = { it.id }) { item ->
                            NotificationRow(item, isNew = false, onOpen = item.deepLink?.let { link -> { openLink(context, link, onDismiss) } })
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
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp,
        color = HaraanColors.TextMuted,
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
    )
}

@Composable
private fun NotificationsLoading() {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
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

@Composable
private fun NotificationRow(item: NotificationItem, isNew: Boolean, onOpen: (() -> Unit)? = null) {
    var expanded by remember(item.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    // A row with a link opens it; a row without one expands a long body instead.
    val tap: (() -> Unit) = onOpen ?: { expanded = !expanded }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .pressable(onClick = tap)
            .background(if (isNew) Color(0xFFEAF2FF) else Color(0xFFF6F8FB))
            .padding(14.dp),
    ) {
        // Unread dot — quiet blue, only on the ones that were new this glance.
        Box(
            modifier = Modifier
                .padding(top = 5.dp, end = 12.dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(if (isNew) HaraanColors.EventsBlue else Color.Transparent),
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    item.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = HaraanColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                val time = item.createdAt?.let { formatNotificationTime(it) }.orEmpty()
                if (time.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Text(time, fontSize = 11.sp, color = HaraanColors.TextMuted, modifier = Modifier.padding(top = 2.dp))
                }
            }
            if (item.body.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    item.body,
                    fontSize = 13.sp,
                    color = HaraanColors.TextSecondary,
                    lineHeight = 18.sp,
                    maxLines = if (expanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val image = item.imageUrl?.let { resolveImageUrl(it) }
            if (image != null) {
                Spacer(Modifier.height(10.dp))
                AsyncImage(
                    model = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFE6EBF2)),
                )
            }
            if (onOpen != null) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        linkLabel(item.deepLink),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HaraanColors.EventsBlue,
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = HaraanColors.EventsBlue,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/** The quiet action line under a linked notice: "Open link" for the web, "View" in-app. */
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
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(72.dp).clip(CircleShape).background(Color(0xFFEFF3F8)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.NotificationsNone,
                contentDescription = null,
                tint = HaraanColors.GameHubDeep,
                modifier = Modifier.size(34.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text("You're all caught up", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = HaraanColors.TextPrimary)
        Spacer(Modifier.height(6.dp))
        Text(
            "We'll let you know here about match invites, booking updates and new events near you.",
            fontSize = 13.sp,
            color = HaraanColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 24.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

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
    val dayDiff = run {
        val a = java.util.Calendar.getInstance().apply { timeInMillis = now; set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }
        val b = (then.clone() as java.util.Calendar).apply { set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }
        ((a.timeInMillis - b.timeInMillis) / 86_400_000L).toInt()
    }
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

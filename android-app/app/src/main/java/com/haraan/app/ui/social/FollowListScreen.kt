package com.haraan.app.ui.social

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haraan.app.R
import com.haraan.app.data.ApiConfig
import com.haraan.app.data.DiscoveredPlayer
import com.haraan.app.data.DiscoveryOutcome
import com.haraan.app.ui.pressable
import com.haraan.app.ui.theme.HaraanColors
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

// Mirrors PlayerSearchScreen's palette. Repeated rather than shared because those are
// file-private there; the two screens are siblings and must not drift apart in colour.
private val Ink = HaraanColors.TextPrimary
private val Muted = HaraanColors.TextSecondary
private val Faint = HaraanColors.TextMuted
private val Accent = HaraanColors.EventsBlue
private val Field = HaraanColors.Field
private val Hairline = Color(0xFFE8EDF3)

/** Which side of the graph a tab shows. */
enum class FollowRelation(val slug: String, val title: String) {
    FOLLOWERS("followers", "Followers"),
    FOLLOWING("following", "Following"),
}

/**
 * A player's followers and following, as ONE screen with two swipeable tabs.
 *
 * It used to be two separate single lists, each opened from its own count on the profile,
 * with rows that said only "HRN00104". Now both sides load together so the tabs carry
 * their counts, and each row says who the person is as a player (handle, name, sport,
 * place) with the action that fits: Message for someone you follow (a non-mutual message
 * arrives as a request, so it always works), Follow / Follow back otherwise, and the
 * rest of the actions behind ⋯.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FollowListScreen(
    playerId: String,
    relation: FollowRelation,
    /** Whose lists these are — the centred title. */
    playerName: String,
    token: String?,
    load: suspend (playerId: String, relation: String) -> DiscoveryOutcome,
    onToggleFollow: suspend (playerId: String, follow: Boolean) -> Boolean?,
    onOpenPlayer: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** Open a chat with a player. Null hides the Message button. */
    onMessage: ((playerId: String, name: String) -> Unit)? = null,
    /** The signed-in player, so their own row (in someone else's list) carries no buttons. */
    myPlayerId: String? = null,
) {
    val relations = FollowRelation.entries
    val outcomes = remember(playerId) { mutableStateMapOf<FollowRelation, DiscoveryOutcome>() }
    // Follow state is per-row and optimistic, keyed by player id so a row settling does not
    // disturb its neighbours — and shared by both tabs, so following someone back on the
    // Followers tab shows on the Following tab too.
    val overrides = remember(playerId) { mutableStateMapOf<String, Boolean>() }
    val pending = remember(playerId) { mutableStateMapOf<String, Boolean>() }
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = relations.indexOf(relation)) { relations.size }
    val isMyList = myPlayerId != null && myPlayerId == playerId

    BackHandler(enabled = true) { onClose() }

    LaunchedEffect(playerId) {
        outcomes.clear()
        // Both sides at once: the tab labels need both counts, and swiping across should
        // not hit a spinner.
        val followers = async { load(playerId, FollowRelation.FOLLOWERS.slug) }
        val following = async { load(playerId, FollowRelation.FOLLOWING.slug) }
        outcomes[FollowRelation.FOLLOWERS] = followers.await()
        outcomes[FollowRelation.FOLLOWING] = following.await()
    }

    fun toggle(player: DiscoveredPlayer, currently: Boolean) {
        val next = !currently
        overrides[player.playerId] = next
        pending[player.playerId] = true
        scope.launch {
            val settled = onToggleFollow(player.playerId, next)
            // Roll back a request that never landed rather than leaving a button that lies.
            overrides[player.playerId] = settled ?: currently
            pending[player.playerId] = false
        }
    }

    Column(modifier = modifier.fillMaxSize().background(Color.White)) {
        // ── Top bar: back, whose lists, balanced ─────────────────────────────────
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .size(40.dp)
                    .pressable(onClick = onClose)
                    .clip(CircleShape)
                    .background(Field),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Ink, modifier = Modifier.size(19.dp))
            }
            Text(
                playerName.ifBlank { "Player" },
                color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 56.dp),
            )
        }

        // ── Tabs: "3 followers | 12 following" ───────────────────────────────────
        Row(Modifier.fillMaxWidth()) {
            relations.forEachIndexed { i, rel ->
                val selected = pager.currentPage == i
                val count = (outcomes[rel] as? DiscoveryOutcome.Success)?.players?.size
                val label = when {
                    count == null -> rel.title
                    // The server returns at most 100 per side.
                    count >= 100 -> "100+ ${rel.title.lowercase()}"
                    else -> "$count ${rel.title.lowercase()}"
                }
                Column(
                    Modifier
                        .weight(1f)
                        .clickable { scope.launch { pager.animateScrollToPage(i) } }
                        .padding(top = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        label,
                        color = if (selected) Ink else Faint,
                        fontSize = 15.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                    )
                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier.fillMaxWidth(0.62f).height(2.5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) Ink else Color.Transparent),
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))

        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            val rel = relations[page]
            when (val o = outcomes[rel]) {
                null -> CenterMessage { CircularProgressIndicator(color = Accent) }
                is DiscoveryOutcome.Unauthorized -> CenterMessage {
                    Message("Sign in to see this", "Follower lists are only visible to signed-in players.")
                }
                is DiscoveryOutcome.Failed -> CenterMessage {
                    Message("Couldn't load this list", "Check your connection and try again.")
                }
                is DiscoveryOutcome.Success -> if (o.players.isEmpty()) {
                    CenterMessage {
                        if (rel == FollowRelation.FOLLOWERS) {
                            Message(
                                "No followers yet",
                                if (isMyList) "When someone follows you, they'll show up here." else "When someone follows this player, they'll show up here.",
                            )
                        } else {
                            Message(
                                "Not following anyone yet",
                                if (isMyList) "Players you follow will show up here." else "Players they follow will show up here.",
                            )
                        }
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 6.dp)) {
                        items(o.players, key = { it.playerId }) { player ->
                            val following = overrides[player.playerId] ?: (player.isFollowing == true)
                            FollowRow(
                                player = player,
                                following = following,
                                isPending = pending[player.playerId] == true,
                                isMe = player.playerId == myPlayerId,
                                signedIn = player.isFollowing != null,
                                // On your OWN followers tab, someone you don't follow yet is
                                // someone who follows you — so the button says "Follow back".
                                followLabel = if (isMyList && rel == FollowRelation.FOLLOWERS) "Follow back" else "Follow",
                                onOpen = { onOpenPlayer(player.playerId) },
                                onToggleFollow = { toggle(player, following) },
                                onMessage = onMessage?.let { m -> { m(player.playerId, player.name) } },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * One person in the list: a 56dp photo, then handle / name / what they play, then the
 * action. The first line is what people know each other by on here (the @handle when
 * there is one); the third line is the thing this app knows that a generic list doesn't.
 */
@Composable
private fun FollowRow(
    player: DiscoveredPlayer,
    following: Boolean,
    isPending: Boolean,
    isMe: Boolean,
    signedIn: Boolean,
    followLabel: String,
    onOpen: () -> Unit,
    onToggleFollow: () -> Unit,
    onMessage: (() -> Unit)?,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = 16.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Photo, with the default player art always underneath so a dead URL is never
        // an empty grey disc.
        Box(Modifier.size(56.dp).clip(CircleShape).background(Field)) {
            Image(
                painter = painterResource(id = R.drawable.ic_default_player_avatar),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            ApiConfig.mediaUrl(player.avatar)?.let { url ->
                AsyncImage(model = url, contentDescription = player.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.width(13.dp))

        val handle = player.username?.takeIf { it.isNotBlank() }
        val sport = player.primarySport?.trim()?.takeIf { it.isNotBlank() }
        val playLine = listOfNotNull(
            sport?.replaceFirstChar { it.uppercase() },
            player.district?.takeIf { it.isNotBlank() },
            player.matches.takeIf { it > 0 }?.let { "$it ${if (it == 1) "match" else "matches"}" },
        ).joinToString(" · ")
        Column(Modifier.weight(1f)) {
            Text(
                handle ?: player.name,
                color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (handle != null) {
                Text(player.name, color = Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (playLine.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (sport != null) {
                        Icon(playerSportIcon(sport), null, tint = Accent, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(playLine, color = Faint, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else if (handle == null) {
                // Nothing else known: the ID is at least something they can be added by.
                Text(player.playerId, color = Faint, fontSize = 12.5.sp, maxLines = 1)
            }
        }

        if (isMe || !signedIn) return@Row
        Spacer(Modifier.width(10.dp))

        // The one action that fits: Message someone you follow; Follow (back) anyone else.
        if (following && onMessage != null) {
            RowButton("Message", filled = false, onClick = onMessage)
        } else if (!following) {
            RowButton(followLabel, filled = true, busy = isPending, onClick = onToggleFollow)
        } else {
            RowButton("Following", filled = false, busy = isPending, onClick = onToggleFollow)
        }

        // Everything else lives behind ⋯ — including Unfollow, which must not be one
        // mis-tap away on a list you scroll with your thumb.
        Box {
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable { menu = true },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.MoreHoriz, "More", tint = Ink, modifier = Modifier.size(20.dp)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = Color.White) {
                DropdownMenuItem(text = { Text("View profile", color = Ink) }, onClick = { menu = false; onOpen() })
                if (!following && onMessage != null) {
                    DropdownMenuItem(text = { Text("Message", color = Ink) }, onClick = { menu = false; onMessage() })
                }
                if (following) {
                    DropdownMenuItem(
                        text = { Text("Unfollow", color = HaraanColors.Danger) },
                        onClick = { menu = false; onToggleFollow() },
                    )
                }
            }
        }
    }
}

/** A row's action: a soft grey "Message"/"Following", or a filled blue "Follow". */
@Composable
private fun RowButton(label: String, filled: Boolean, busy: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (filled) Accent else Field)
            .then(if (filled) Modifier else Modifier.border(1.dp, Hairline, RoundedCornerShape(10.dp)))
            .clickable(enabled = !busy, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp, color = if (filled) Color.White else Muted)
        } else {
            Text(label, color = if (filled) Color.White else Ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun CenterMessage(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun Message(title: String, body: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.padding(horizontal = 40.dp),
    ) {
        Text(title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, color = Muted, fontSize = 13.5.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
    }
}

package com.haraan.app.ui.profile

import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.res.painterResource
import com.haraan.app.R
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import androidx.compose.runtime.rememberCoroutineScope
import com.haraan.app.data.AccountStore
import com.haraan.app.data.PlayerPost
import com.haraan.app.data.PlayerRepository
import com.haraan.app.data.ProfileRepository
import com.haraan.app.data.TokenStore
import com.haraan.app.ui.Feel
import com.haraan.app.ui.components.HaraanImage
import com.haraan.app.ui.pressable
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.SportsVolleyball
import androidx.compose.material.icons.filled.SportsKabaddi
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.haraan.app.data.ApiConfig
import kotlinx.coroutines.launch
import com.haraan.app.data.PlayerProfile
import com.haraan.app.data.RecentMatch
import com.haraan.app.data.Tournament
import com.haraan.app.data.TournamentRepository
import com.haraan.app.ui.theme.HaraanColors
import com.haraan.app.ui.theme.premiumCardShadow
import androidx.compose.ui.draw.shadow

// ─── Palette ─────────────────────────────────────────────────────────────────
// These are ALIASES onto the design system, not a private palette. This file used to
// define twelve of its own hexes — including a `Green = 0xFF00B140` that directly
// contradicted a decision already recorded in HaraanColors ("green is for actions
// only"; GameHubGreen was deliberately made blue). Local names are kept because they
// are referenced ~200 times here; only their SOURCE changed.
private val Bg        = HaraanColors.Background
private val Surface   = HaraanColors.Surface
private val Blue      = HaraanColors.GameHubDeep
private val BlueBright= HaraanColors.EventsBlue
/** Success — a win, a verification. No longer the ring, the tier pill or a gradient stop. */
private val Green     = HaraanColors.Success
private val GreenTint = HaraanColors.SuccessTint
private val BlueTint  = HaraanColors.AccentTint
private val Text1     = HaraanColors.TextPrimary
private val Text2     = HaraanColors.TextSecondary
private val Text3     = HaraanColors.TextMuted
private val Stroke    = HaraanColors.BorderLight
/** Inside a card. Lighter than [Stroke], which is a divider between things. */
private val Hairline  = Color(0xFFEDF1F6)
/** The neutral an empty track or an unfilled marker sits on. */
private val Track     = Color(0xFFEEF2F7)
private val Danger    = HaraanColors.Danger
// Achievement metals stay local: they are medal materials, not brand colours, and
// nothing outside this screen uses them.
private val Bronze    = Color(0xFFCD7F32)
private val Silver    = Color(0xFF8E99A8)
private val Gold      = Color(0xFFB8860B)
private val GoldTint  = Color(0xFFFAF3E0)

/**
 * ONE hue, top to bottom. Was `linearGradient(Navy, Blue, Green)` — a gradient
 * travelling across the colour wheel, which is the most reliable tell of a stock
 * template. Both stops come from the system, so going near-black is a one-value edit
 * in [HaraanColors.HeroSurface] rather than a change here.
 */
private val HeroGradient = Brush.verticalGradient(
    listOf(HaraanColors.HeroSurfaceTop, HaraanColors.HeroSurface),
)

// Level, tier, profile-completion, win streak and recognition chips are all DERIVED from
// real profile data (XP, filled fields, recent results). Only [achievements] remain a
// static list — real milestone tracking is a later batch.
private data class PlayerExtras(
    val level: Int,
    val tier: String,
    val profilePct: Int,
    val profileSteps: List<String>,
    val role: String,
    val streakWins: Int,
    val chips: List<RepChip>,
    val achievements: List<Achievement>,
)

private enum class BadgeTier(val label: String, val color: Color) {
    BRONZE("Bronze", Bronze), SILVER("Silver", Silver), GOLD("Gold", Gold)
}

private data class RepChip(val icon: ImageVector, val label: String, val green: Boolean)
private data class Achievement(val icon: ImageVector, val label: String, val tier: BadgeTier, val unlocked: Boolean, val progress: String? = null, val iconKey: String = "", val tierKey: String = "bronze")

/** Backend sends a stable icon key + tier string; map them to Compose icons / tiers. */
private fun achievementIcon(key: String): ImageVector = when (key) {
    "SportsCricket" -> Icons.Default.SportsCricket
    "EmojiEvents" -> Icons.Default.EmojiEvents
    "Star" -> Icons.Default.Star
    "WorkspacePremium" -> Icons.Default.WorkspacePremium
    "MilitaryTech" -> Icons.Default.MilitaryTech
    "Whatshot" -> Icons.Default.Whatshot
    "Shield" -> Icons.Default.Shield
    "TrendingUp" -> Icons.Default.TrendingUp
    "Verified" -> Icons.Default.Verified
    else -> Icons.Default.EmojiEvents
}

private fun achievementTier(tier: String): BadgeTier = when (tier.lowercase()) {
    "gold" -> BadgeTier.GOLD
    "silver" -> BadgeTier.SILVER
    else -> BadgeTier.BRONZE
}

/**
 * Wording for a missing-field key. The server names the FACT ("foot"); the sentence
 * lives here, so a label can be reworded without a backend deploy — same split as
 * the per-sport career cells.
 */
private fun completionStepLabel(key: String): String = when (key) {
    "avatar" -> "Add photo"
    "state" -> "Set state"
    "district" -> "Set district"
    // Cricket
    "role" -> "Set role"
    "batting" -> "Batting style"
    "bowling" -> "Bowling style"
    // Football
    "position" -> "Set position"
    "foot" -> "Strong foot"
    // Badminton
    "format" -> "Singles or doubles"
    "hand" -> "Playing hand"
    // Table tennis
    "grip" -> "Set grip"
    // A key this build has no wording for is better shown readably than dropped.
    else -> key.replaceFirstChar { it.uppercase() }
}

/** Derive the gamified layer from REAL profile fields — no invented numbers. */
private fun deriveExtras(p: PlayerProfile): PlayerExtras {
    val xp = p.rankedXp
    val level = 1 + xp / 250
    val tier = when {
        xp >= 5000 -> "Elite"
        xp >= 2000 -> "Pro"
        xp >= 750 -> "Rising Player"
        xp >= 200 -> "Prospect"
        else -> "Rookie"
    }
    // Completion comes from the server, which knows what each SPORT requires. This used
    // to be worked out here against cricket's fields — so a footballer was asked for a
    // "Batting style" they cannot set, and capped at 37% however complete they were.
    // The fallback is the old cricket count, for a server too old to send the block.
    val profilePct = p.completion?.pct ?: run {
        val fields = listOf(p.avatar, p.district, p.state, p.playerRole, p.battingStyle, p.bowlingStyle, p.gender, p.dateOfBirth)
        fields.count { !it.isNullOrBlank() } * 100 / fields.size
    }
    val steps = p.completion?.missing?.map(::completionStepLabel)
        ?: buildList {
            if (p.avatar.isNullOrBlank()) add("Add photo")
            if (p.playerRole.isNullOrBlank()) add("Set role")
            if (p.recentMatches.isEmpty()) add("Play a match")
        }
    // Current win streak = leading run of wins in the (newest-first) recent list.
    val streakWins = p.recentMatches.takeWhile { it.won }.count()
    // Recognition earns its place only for things the screen does not already say.
    //
    // "Verified" was the blue tick beside the name, printed a second time as a chip;
    // "Top 2 YSR Kadapa" was the district-ranking card immediately above it, printed a
    // third way. A section that repeats its neighbours makes both of them feel less
    // like the answer, so those two are gone. What is left is genuinely nowhere else:
    // the organiser status, and a live win streak.
    val chips = buildList {
        if (p.isOrganizer) add(RepChip(Icons.Default.WorkspacePremium, "Organizer", green = false))
        if (streakWins >= 2) add(RepChip(Icons.Default.Whatshot, "$streakWins-win streak", green = false))
    }
    val achievements = p.achievements.map {
        Achievement(achievementIcon(it.icon), it.label, achievementTier(it.tier), it.unlocked, it.progress, iconKey = it.icon, tierKey = it.tier)
    }
    return PlayerExtras(level, tier, profilePct, steps, p.playerRole ?: "Cricketer", streakWins, chips, achievements)
}

// ─────────────────────────────────────────────────────────── Action menu ───────
private sealed interface MenuHeaderState {
    data object Loading : MenuHeaderState
    data object Error : MenuHeaderState
    data class Loaded(val profile: PlayerProfile) : MenuHeaderState
}

@Composable
fun ActionMenuScreen(
    onClose: () -> Unit,
    onProfile: () -> Unit,
    onLeaderboards: () -> Unit,
    onSettings: () -> Unit,
    onSignOut: () -> Unit,
    fetchProfile: suspend () -> PlayerProfile,
    modifier: Modifier = Modifier,
) {
    var header by remember { mutableStateOf<MenuHeaderState>(MenuHeaderState.Loading) }
    var confirmSignOut by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        header = try {
            MenuHeaderState.Loaded(fetchProfile())
        } catch (_: Exception) {
            MenuHeaderState.Error
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Bg)
    ) {
        TopBar(title = "Menu", leadingIcon = Icons.Default.Close, onLeading = onClose)

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            MenuIdentityCard(header, onProfile)

            Spacer(Modifier.height(20.dp))
            MenuSectionLabel("Play")
            Spacer(Modifier.height(10.dp))
            MenuItem(Icons.Default.EmojiEvents, "Leaderboards", "District · State · India", onLeaderboards)
            Spacer(Modifier.height(12.dp))
            MenuItem(Icons.Default.Person, "My Profile", "ID, XP, trust & stats", onProfile)

            Spacer(Modifier.height(20.dp))
            MenuSectionLabel("App")
            Spacer(Modifier.height(10.dp))
            MenuItem(Icons.Default.Settings, "Settings", "Notifications & preferences", onSettings)

            Spacer(Modifier.height(20.dp))
            MenuItem(Icons.AutoMirrored.Filled.ExitToApp, "Sign out", null, { confirmSignOut = true }, danger = true)

            Spacer(Modifier.height(28.dp))
            MenuFooter()
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            confirmButton = {
                TextButton(onClick = { confirmSignOut = false; onSignOut() }) {
                    Text("Sign out", color = Color(0xFFD23F57), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) {
                    Text("Cancel", color = Text2)
                }
            },
            title = { Text("Sign out?", color = Text1, fontWeight = FontWeight.Bold) },
            text = { Text("You'll need to sign in again to create or verify matches.", color = Text2, fontSize = 14.sp) },
            containerColor = Surface,
        )
    }
}

@Composable
private fun MenuIdentityCard(state: MenuHeaderState, onProfile: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(HeroGradient)
            .clickable(enabled = state is MenuHeaderState.Loaded, onClick = onProfile)
            .padding(18.dp)
    ) {
        when (state) {
            MenuHeaderState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
                Text("Loading your profile…", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
            }
            MenuHeaderState.Error -> Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) { Text("?", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Player", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Tap My Profile to sign in", color = Color.White.copy(alpha = 0.8f), fontSize = 12.5.sp)
                }
            }
            is MenuHeaderState.Loaded -> {
                val p = state.profile
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            p.name.take(1).uppercase().ifBlank { "?" },
                            color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name.ifBlank { "Player" }, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { clipboard.setText(AnnotatedString(p.playerId)) },
                        ) {
                            Text(p.playerId, color = Color.White.copy(alpha = 0.85f), fontSize = 12.5.sp, maxLines = 1)
                            Spacer(Modifier.width(5.dp))
                            Icon(Icons.Default.ContentCopy, "Copy ID", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(13.dp))
                        }
                    }
                    Icon(Icons.Default.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    HeaderStat("XP", p.rankedXp.toString(), Modifier.weight(1f))
                    HeaderStat("Trust", p.trustScore.toString(), Modifier.weight(1f))
                    HeaderStat("District", p.rankDistrict?.let { "#$it" } ?: "—", Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HeaderStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp)
    }
}

@Composable
private fun MenuSectionLabel(text: String) {
    Text(
        text.uppercase(),
        color = Text3,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 4.dp),
    )
}

@Composable
private fun MenuFooter() {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("ActionBoard", color = Text3, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(Modifier.height(2.dp))
        Text("Version 1.0", color = Text3, fontSize = 11.sp)
    }
}

@Composable
private fun MenuItem(
    icon: ImageVector,
    title: String,
    sub: String?,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Surface)
            .border(1.dp, Stroke, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (danger) Color(0xFFFDECEF) else BlueTint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = if (danger) Color(0xFFD23F57) else BlueBright, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = if (danger) Color(0xFFD23F57) else Text1, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (sub != null) {
                Text(sub, color = Text3, fontSize = 12.5.sp)
            }
        }
        if (!danger) {
            Icon(Icons.Default.KeyboardArrowRight, null, tint = Text3, modifier = Modifier.size(22.dp))
        }
    }
}

// ─────────────────────────────────────────────────────────── Settings ───────────
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var matchAlerts by remember { mutableStateOf(true) }
    var leaderboardAlerts by remember { mutableStateOf(true) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Bg)
    ) {
        TopBar(title = "Settings", leadingIcon = Icons.AutoMirrored.Filled.ArrowBack, onLeading = onBack)

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            MenuSectionLabel("Notifications")
            Spacer(Modifier.height(10.dp))
            SettingsToggleRow("Match alerts", "Live score & verification updates", matchAlerts) { matchAlerts = it }
            Spacer(Modifier.height(12.dp))
            SettingsToggleRow("Leaderboard alerts", "When your rank changes", leaderboardAlerts) { leaderboardAlerts = it }

            Spacer(Modifier.height(22.dp))
            MenuSectionLabel("About")
            Spacer(Modifier.height(10.dp))
            SettingsInfoRow("Version", "1.0")
            Spacer(Modifier.height(12.dp))
            SettingsInfoRow("Help & support", "hariharanram56@gmail.com")

            Spacer(Modifier.height(28.dp))
            MenuFooter()
        }
    }
}

@Composable
private fun SettingsToggleRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Surface)
            .border(1.dp, Stroke, RoundedCornerShape(14.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = Text3, fontSize = 12.5.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = BlueBright,
                uncheckedTrackColor = Stroke,
            ),
        )
    }
}

@Composable
private fun SettingsInfoRow(title: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Surface)
            .border(1.dp, Stroke, RoundedCornerShape(14.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(value, color = Text3, fontSize = 13.sp)
    }
}

// ─────────────────────────────────────────────────────── Main sport ─────────────
// The profile front is built around ONE sport: the one the player chose at setup, or —
// for an account that never chose — the one they have played most. A cricketer sees
// cricket details, a footballer football details; every other sport they play stays
// in the Stats tab's switch. (User decision 2026-12-01.)

/** Normalised key: "Table Tennis" → "table_tennis". Null when nothing is known. */
private fun mainSportKey(p: PlayerProfile): String? {
    p.primarySport?.trim()?.lowercase()?.replace(' ', '_')?.takeIf { it.isNotBlank() }?.let { return it }
    val book = p.careerBook?.sports.orEmpty()
    book.filter { it.matches > 0 }.maxByOrNull { it.matches }?.let { return it.key.lowercase() }
    // Nothing chosen and nothing played: say nothing. The server's sport_career falls back
    // to "cricket" for such accounts, and trusting it labelled people who never picked a
    // sport as cricketers — exactly the cricket-by-default this screen must not do.
    return null
}

/** This player's record in their main sport, from the career book. */
private fun mainSportRecord(p: PlayerProfile): com.haraan.app.data.SportRecord? {
    val key = mainSportKey(p) ?: return null
    return p.careerBook?.sports?.firstOrNull { it.key.lowercase().replace(' ', '_') == key }
}

/** One icon per sport. Football is the round ball, never the American one. */
internal fun sportIcon(key: String?): ImageVector = when (key) {
    "cricket" -> Icons.Filled.SportsCricket
    "football" -> Icons.Filled.SportsSoccer
    "basketball" -> Icons.Filled.SportsBasketball
    "volleyball" -> Icons.Filled.SportsVolleyball
    "kabaddi" -> Icons.Filled.SportsKabaddi
    // Material has one racket glyph; the three racket sports share it honestly.
    "tennis", "table_tennis", "badminton" -> Icons.Filled.SportsTennis
    else -> Icons.Filled.SportsScore
}

internal fun sportName(key: String?): String? = when (key) {
    null -> null
    "table_tennis" -> "Table Tennis"
    else -> key.split('_').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
}

/**
 * What the player said about how they play their main sport, in the order a reader
 * would ask: cricket "Batsman · Right-hand bat · Off spin"; football "Striker · Left
 * foot". Comes from setup's sport_attributes, with cricket's older columns as fallback
 * for accounts made before those existed.
 */
/**
 * "RHB · RM" for a cricketer: batting hand and bowling style in the shorthand scorecards use,
 * short enough to sit on the "Cricket · Batter" line. Null for other sports or when unset.
 */
internal fun cricketStyleLine(p: PlayerProfile, key: String?): String? {
    if (key != "cricket") return null
    val a = p.sportAttributes
    val bat = (a["batting"] ?: p.battingStyle)?.trim()?.takeIf { it.isNotBlank() }?.let {
        when {
            it.startsWith("right", ignoreCase = true) -> "RHB"
            it.startsWith("left", ignoreCase = true) -> "LHB"
            else -> it
        }
    }
    val bowl = (a["bowling"] ?: p.bowlingStyle)?.trim()?.takeIf { it.isNotBlank() }?.let(::bowlingCode)
    return listOfNotNull(bat, bowl).joinToString("  ·  ").ifBlank { null }
}

/** "right-hand bat" for the Stats heading; null when not set. */
private fun cricketBattingWords(p: PlayerProfile): String? =
    (p.sportAttributes["batting"] ?: p.battingStyle)?.trim()?.takeIf { it.isNotBlank() }?.let {
        when {
            it.startsWith("right", ignoreCase = true) -> "right-hand bat"
            it.startsWith("left", ignoreCase = true) -> "left-hand bat"
            else -> it
        }
    }

/** "right arm medium" for the Stats heading; null when not set or they do not bowl. */
private fun cricketBowlingWords(p: PlayerProfile): String? =
    (p.sportAttributes["bowling"] ?: p.bowlingStyle)?.trim()
        ?.takeIf { it.isNotBlank() && !it.startsWith("doesn", ignoreCase = true) && !it.equals("none", ignoreCase = true) }

/** "Right-arm medium" → "RM", "Left-arm orthodox" → "SLA" … ; null for "Doesn't bowl". */
private fun bowlingCode(style: String): String? {
    val s = style.lowercase().replace('-', ' ')
    if (s.startsWith("doesn") || s == "none" || s == "no") return null
    val left = s.startsWith("left")
    val side = if (left) "L" else "R"
    return when {
        "orthodox" in s -> "SLA"
        "chinaman" in s || "wrist" in s -> "SLC"
        "off" in s -> if (left) "SLA" else "OB"
        "leg" in s -> if (left) "SLC" else "LB"
        "fast" in s && "medium" in s -> "${side}FM"
        "fast" in s -> "${side}F"
        "medium" in s -> "${side}M"
        else -> style
    }
}

private fun mainSportDetails(p: PlayerProfile, key: String?): List<Pair<String, String>> {
    val a = p.sportAttributes
    fun pick(vararg pairs: Pair<String, String>) = pairs.mapNotNull { (k, label) ->
        a[k]?.takeIf { it.isNotBlank() }?.let { label to it }
    }
    return when (key) {
        "cricket" -> buildList {
            (a["role"] ?: p.playerRole)?.takeIf { it.isNotBlank() }?.let { add("Role" to it) }
            (a["batting"] ?: p.battingStyle)?.takeIf { it.isNotBlank() }?.let { add("Bats" to it) }
            (a["bowling"] ?: p.bowlingStyle)?.takeIf { it.isNotBlank() }?.let { add("Bowls" to it) }
        }
        "football" -> pick("position" to "Position", "foot" to "Preferred foot")
        "basketball" -> pick("position" to "Position", "hand" to "Shooting hand")
        "badminton" -> pick("format" to "Plays", "hand" to "Hand")
        "volleyball" -> pick("position" to "Position", "hand" to "Hitting hand")
        "kabaddi" -> pick("role" to "Role")
        "tennis" -> pick("format" to "Plays", "hand" to "Hand")
        "table_tennis" -> pick("grip" to "Grip", "hand" to "Hand")
        // A sport setup doesn't ask anything specific for yet: show whatever it saved.
        else -> a.entries.filter { it.value.isNotBlank() }
            .map { (k, v) -> k.replaceFirstChar { it.uppercase() } to v }
    }
}

// ─────────────────────────────────────────────────────────── Profile ────────────
/**
 * What the screen that opened a profile already knows about the player — a search row
 * has their photo, name and handle. Painting those at once means the profile arrives
 * as a person, not a blank page with a spinner that becomes a person a second later.
 */
data class ProfilePreview(
    val name: String,
    val avatar: String?,
    val handle: String?,
    val place: String?,
)

private sealed interface ProfileState {
    data object Loading : ProfileState
    data class Error(val message: String) : ProfileState
    data class Loaded(val profile: PlayerProfile) : ProfileState
}

@Composable
fun PlayerProfileScreen(
    onBack: () -> Unit,
    fetchProfile: suspend () -> PlayerProfile,
    modifier: Modifier = Modifier,
    /**
     * False when the profile is a bottom-bar TAB (the bar carries navigation, so the
     * "Player Profile" app bar and its back arrow are redundant). True for a pushed
     * screen — another player opened from search or a leaderboard — which owns its back.
     */
    showTopBar: Boolean = true,
    /**
     * Opens the create-match flow from the empty state. Null when this is somebody
     * ELSE's profile — which also switches the empty-state copy, since you cannot
     * play another player's first match for them.
     */
    /** True when this is the signed-in player's own profile. */
    isSelf: Boolean = false,
    onCreateMatch: (() -> Unit)? = null,
    /**
     * Follow/unfollow this player, returning the state the SERVER settled on (null =
     * the call failed, so the optimistic toggle rolls back). Null callback means the
     * caller cannot act on the follow graph and the button is not offered.
     */
    onToggleFollow: (suspend (Boolean) -> Boolean?)? = null,
    /** Open the follower / following lists. Null leaves the counts inert. */
    onOpenFollowers: ((playerId: String, name: String) -> Unit)? = null,
    onOpenFollowing: ((playerId: String, name: String) -> Unit)? = null,
    /** Open a DM with this player. Null hides the button entirely. */
    onMessage: ((playerId: String, name: String) -> Unit)? = null,
    /**
     * Opens the account switcher from the "@handle ⌄" chip above your own profile. Null
     * on anyone else's profile — there is no account to switch to from there — which is
     * what keeps the chip off other players' screens.
     */
    onOpenAccounts: (() -> Unit)? = null,
    /**
     * Told the profile that just loaded, so the caller can adopt a pre-existing session
     * into the account roster. Fires on every load; the caller makes it idempotent.
     */
    onProfileLoaded: ((PlayerProfile) -> Unit)? = null,
    /**
     * Block or unblock this player, returning the state the SERVER settled on (null =
     * the call failed). Null callback hides the item — there is nothing to block on
     * your own profile, and a signed-out viewer has no graph to act on.
     */
    onSetBlocked: (suspend (Boolean) -> Boolean?)? = null,
    /** File a report. Returns whether it landed. Null hides the item. */
    onReport: (suspend (reason: String, details: String?) -> Boolean)? = null,
    /** Open a tournament's page by id. Null leaves the Tournaments tab's cards inert. */
    onOpenTournament: ((tournamentId: String) -> Unit)? = null,
    /** Opens a match's scorecard — from the Stats tab's Highest, Best and Debut. Null leaves them plain. */
    onOpenMatch: ((matchId: String) -> Unit)? = null,
    /** Start the host-a-tournament wizard. Only offered on your own profile. */
    onCreateTournament: (() -> Unit)? = null,
    /** What the opener already knows, painted while the full profile loads. */
    preview: ProfilePreview? = null,
    /**
     * Stop / restart this player's posts in MY Home feed, returning the settled state
     * (null = failed, the bell rolls back). Null hides the bell.
     */
    onSetFeedMuted: (suspend (Boolean) -> Boolean?)? = null,
) {
    var state by remember { mutableStateOf<ProfileState>(ProfileState.Loading) }
    var reloadKey by remember { mutableStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    var refreshFailed by remember { mutableStateOf(false) }
    // Hoisted so the top-bar overflow can raise the same share sheet the profile owns.
    var showShare by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var showReport by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    val screenScope = rememberCoroutineScope()
    val screenContext = LocalContext.current

    LaunchedEffect(reloadKey) {
        // Only blank to a spinner on the FIRST load. A pull-to-refresh keeps the
        // profile on screen and lets the refresh indicator do the talking —
        // otherwise pulling down throws away the thing you were looking at.
        if (state !is ProfileState.Loaded) state = ProfileState.Loading
        val started = System.currentTimeMillis()
        val next = try {
            val loaded = fetchProfile()
            onProfileLoaded?.invoke(loaded)
            ProfileState.Loaded(loaded)
        } catch (e: Exception) {
            ProfileState.Error(e.message ?: "Unable to load profile.")
        }
        // A failed PULL keeps the profile on screen; the indicator says it couldn't refresh.
        val failedPull = refreshing && next is ProfileState.Error && state is ProfileState.Loaded
        if (!failedPull) state = next
        if (refreshing) {
            // Let the ball hop at least one stretch, even when the server answers instantly.
            val elapsed = System.currentTimeMillis() - started
            if (elapsed < 900) kotlinx.coroutines.delay(900 - elapsed)
            refreshFailed = next is ProfileState.Error
        }
        refreshing = false
    }

    // A pushed profile (search, leaderboard, feed) slides in from the right like every
    // other screen you drill into. It used to cut in on the same frame as the tap, which
    // read as the list behind it glitching rather than as navigating to a person. The
    // bottom-bar tab (showTopBar = false) is not navigated TO, so it never slides.
    val enter = remember { androidx.compose.animation.core.Animatable(if (showTopBar) 0f else 1f) }
    val statusTopPx = androidx.compose.foundation.layout.WindowInsets.statusBars
        .getTop(androidx.compose.ui.platform.LocalDensity.current).toFloat()
    // White status-bar icons over the navy; put back what was there when the profile closes.
    val hostView = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(Unit) {
        val window = (hostView.context as? android.app.Activity)?.window
        val ctl = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, hostView) }
        val before = ctl?.isAppearanceLightStatusBars
        ctl?.isAppearanceLightStatusBars = false
        onDispose { if (before != null) ctl.isAppearanceLightStatusBars = before }
    }
    LaunchedEffect(Unit) {
        if (enter.value < 1f) enter.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
    }
    Column(
        // The caller's modifier (it carries statusBarsPadding) is applied LAST, inside the
        // background: the sky wash then runs up behind the status bar instead of stopping
        // under a white strip.
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                // Opaque, full-width push: a translucent page sliding over the list would
                // show both screens' text through each other mid-flight.
                translationX = (1f - enter.value) * size.width
            }
            // White page with the ActionBoard header's sky wash across the top, so the
            // profile has a top instead of starting in a white void — and reads as the same
            // app as the board it was opened from. Fixed behind the list: the hero scrolls
            // up over it, and cards/tabs carry their own white.
            .background(Surface)
            .drawBehind {
                // The header band's navy runs up behind the status bar and the top bar, so
                // the bar and the band below read as one dark head, as on a player page.
                // +2dp overlaps the band item below, so no hairline of white shows at the seam.
                // The Player tab (no top bar) already sits below the main screen's own status
                // bar, so a status-bar-tall band here would land under the pinned tabs.
                val h = (if (showTopBar) statusTopPx + 62.dp.toPx() else 0f).coerceAtMost(size.height)
                drawRect(ProfileBandColor, size = androidx.compose.ui.geometry.Size(size.width, h))
            }
            .then(modifier)
    ) {
        if (showTopBar) {
            // Name the person, not the screen type. "Player Profile" is a label for a
            // template; once the profile has loaded, the bar can say whose it is — and
            // it stays generic while loading rather than flashing a wrong name.
            val loaded = (state as? ProfileState.Loaded)?.profile
            // The handle is the identity people actually share, so it leads. Most accounts
            // still have none, and a bar reading "@" of nothing helps nobody — those fall
            // back to the display name, and only a profile that hasn't loaded is generic.
            //
            // Never the display name, though: the hero directly below prints it in full, so
            // the bar showed the same name twice — the first copy cut off ("HARIHARAN
            // REDDY …"). With no handle the bar carries just back and the overflow.
            //
            // The bar carries who this is: the @username, or — for the many accounts without
            // one yet — their name (user decision 2026-12-01: the empty bar read as missing).
            val barTitle = loaded?.username?.takeIf { it.isNotBlank() }?.let { "@$it" }
                ?: preview?.handle?.takeIf { it.isNotBlank() }?.let { "@$it" }
                ?: loaded?.name?.takeIf { it.isNotBlank() }
                ?: preview?.name?.takeIf { it.isNotBlank() }
                ?: ""
            // The overflow exists only on somebody ELSE's loaded profile: there is
            // nothing to block or report on your own, and nothing to act on until the
            // profile has said who this is.
            val otherPlayer = loaded != null && loaded.social?.isSelf != true && !isSelf
            // The bell: "stop seeing their posts". Optimistic, rolls back on failure, and says
            // what it did — a bell that silently changes icon leaves people unsure.
            var feedMuted by remember(loaded?.playerId, loaded?.social?.feedMuted) { mutableStateOf(loaded?.social?.feedMuted) }
            var muteBusy by remember { mutableStateOf(false) }
            val bellState = if (otherPlayer && onSetFeedMuted != null) feedMuted else null
            TopBar(
                title = barTitle,
                leadingIcon = Icons.AutoMirrored.Filled.ArrowBack,
                onLeading = onBack,
                onDark = true,
                verified = loaded?.isVerified == true,
                onMore = if (otherPlayer) ({ showMore = true }) else null,
                feedMuted = bellState,
                onBell = {
                    val muted = feedMuted
                    if (!muteBusy && muted != null && onSetFeedMuted != null) {
                        val next = !muted
                        val who = loaded?.username?.let { "@$it" } ?: loaded?.name?.ifBlank { null } ?: "this player"
                        feedMuted = next
                        muteBusy = true
                        screenScope.launch {
                            val settled = onSetFeedMuted(next)
                            feedMuted = settled ?: muted
                            muteBusy = false
                            Toast.makeText(
                                screenContext,
                                when (settled) {
                                    null -> "Couldn't update. Check your connection."
                                    true -> "You won't see $who's posts in your feed."
                                    false -> "$who's posts will show in your feed again."
                                },
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
            )
        }

        when (val s = state) {
            is ProfileState.Loading ->
                if (preview != null) ProfileLoadingHeader(preview)
                else CenterBox { CircularProgressIndicator(color = BlueBright) }
            is ProfileState.Error -> CenterBox {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(s.message, color = Text2, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier
                            .pressable { reloadKey++ }
                            .clip(RoundedCornerShape(10.dp))
                            .background(BlueBright)
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    ) { Text("Retry", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
            is ProfileState.Loaded -> ProfileContent(
                s.profile,
                deriveExtras(s.profile),
                onOpenAccounts = onOpenAccounts,
                refreshing = refreshing,
                refreshFailed = refreshFailed,
                // As a bottom-bar tab the floating nav sits over the list's end: leave room
                // for it so the last card scrolls clear instead of stopping under the bar.
                bottomClearance = if (showTopBar) 16.dp else 120.dp,
                onRefresh = { if (!refreshing) { refreshing = true; reloadKey++ } },
                isSelf = isSelf,
                onCreateMatch = onCreateMatch,
                onToggleFollow = onToggleFollow,
                onOpenFollowers = onOpenFollowers,
                onOpenFollowing = onOpenFollowing,
                onMessage = onMessage,
                onSetBlocked = onSetBlocked,
                onOpenTournament = onOpenTournament,
                onOpenMatch = onOpenMatch,
                onCreateTournament = onCreateTournament,
                showShare = showShare,
                onShowShare = { showShare = it },
            )
        }
    }

    val loadedProfile = (state as? ProfileState.Loaded)?.profile
    if (showMore && loadedProfile != null) {
        val alreadyBlocked = loadedProfile.social?.isBlocked == true
        ProfileMoreSheet(
            name = loadedProfile.name,
            blocked = alreadyBlocked,
            canBlock = onSetBlocked != null,
            canReport = onReport != null,
            onShare = { showMore = false; showShare = true },
            onBlock = {
                showMore = false
                // Blocking is destructive and silent — it tears down both follows and
                // the other person is never told, so it gets a confirmation. Unblocking
                // only restores the status quo, so it does not.
                if (alreadyBlocked) {
                    screenScope.launch {
                        val settled = onSetBlocked?.invoke(false)
                        if (settled == null) {
                            Toast.makeText(screenContext, "Couldn't unblock. Check your connection.", Toast.LENGTH_LONG).show()
                        } else {
                            reloadKey++
                        }
                    }
                } else {
                    confirmBlock = true
                }
            },
            onReport = { showMore = false; showReport = true },
            onDismiss = { showMore = false },
        )
    }

    if (confirmBlock && loadedProfile != null) {
        BlockConfirmDialog(
            name = loadedProfile.name,
            onDismiss = { confirmBlock = false },
            onConfirm = {
                confirmBlock = false
                screenScope.launch {
                    val settled = onSetBlocked?.invoke(true)
                    if (settled == null) {
                        Toast.makeText(screenContext, "Couldn't block. Check your connection.", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(screenContext, "Blocked.", Toast.LENGTH_SHORT).show()
                        // The server severed both follows, so the cached counts are now
                        // wrong. Re-read the profile rather than patching it locally.
                        reloadKey++
                    }
                }
            },
        )
    }

    if (showReport && loadedProfile != null) {
        ReportSheet(
            name = loadedProfile.name,
            onDismiss = { showReport = false },
            onSubmit = { reason, details ->
                showReport = false
                screenScope.launch {
                    val ok = onReport?.invoke(reason, details) ?: false
                    Toast.makeText(
                        screenContext,
                        if (ok) "Report sent. Our team will review it." else "Couldn't send that report. Please try again.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
        )
    }
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
private fun ProfileContent(
    p: PlayerProfile,
    e: PlayerExtras,
    // A rank and an XP total change while you are looking at them. Until now the only
    // way to re-fetch was to force an error and hit Retry. Both hoisted to the caller,
    // which owns the fetch and so is the only thing that knows when it finished.
    onOpenAccounts: (() -> Unit)? = null,
    refreshing: Boolean,
    bottomClearance: androidx.compose.ui.unit.Dp = 16.dp,
    onRefresh: () -> Unit,
    /** The last pull failed and the profile on screen is the one from before it. */
    refreshFailed: Boolean = false,
    isSelf: Boolean = false,
    onCreateMatch: (() -> Unit)? = null,
    onToggleFollow: (suspend (Boolean) -> Boolean?)? = null,
    onOpenFollowers: ((playerId: String, name: String) -> Unit)? = null,
    onOpenFollowing: ((playerId: String, name: String) -> Unit)? = null,
    onMessage: ((playerId: String, name: String) -> Unit)? = null,
    onSetBlocked: (suspend (Boolean) -> Boolean?)? = null,
    onOpenTournament: ((tournamentId: String) -> Unit)? = null,
    /** Opens a match's scorecard — from the Stats tab's Highest, Best and Debut. Null leaves them plain. */
    onOpenMatch: ((matchId: String) -> Unit)? = null,
    onCreateTournament: (() -> Unit)? = null,
    /** Owned by the screen so the top-bar overflow can raise the same sheet. */
    showShare: Boolean = false,
    onShowShare: (Boolean) -> Unit = {},
) {
    val clipboard = LocalClipboardManager.current
    var showEditProfile by remember { mutableStateOf(false) }
    // Which content tab is open: see the TAB_* ids (4 = Insights, which replaced Posts).
    var selectedTab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
    // The player's own line in each recent cricket match (runs, wickets), for the Matches tab.
    var matchLines by remember(p.playerId) { mutableStateOf<Map<Long, com.haraan.app.data.MatchLine>?>(null) }
    LaunchedEffect(p.playerId) {
        if (p.recentMatches.any { it.card?.sport.equals("cricket", ignoreCase = true) }) {
            matchLines = runCatching { com.haraan.app.data.PlayerRepository().fetchForm(p.playerId)?.matches }.getOrNull()
        }
    }
    val view = LocalView.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Drives whether the chip gets a chevron. Keyed on the player so it recomputes after
    // a switch lands, when this composable is showing a different account.
    val accountCount = remember(p.playerId) { AccountStore.accounts(context).size }

    // ── Photo posts ──────────────────────────────────────────────────────────
    // null = not loaded yet (or the fetch failed); an empty list = genuinely no posts.
    // Collapsing the two would turn a network blip into "No posts yet", which invites
    // someone to re-upload a photo that is already there.
    var posts by remember(p.playerId) { mutableStateOf<List<PlayerPost>?>(null) }
    var postsFailed by remember(p.playerId) { mutableStateOf(false) }
    var uploadingPost by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PlayerPost?>(null) }
    // Picked image(s) awaiting the compose screen (review + caption), so a pick no longer
    // uploads blind.
    var pendingPostUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

    suspend fun loadPosts() {
        // Token is optional — the grid is public — but sending ours is what makes the
        // server mark our own posts `mine`, which is what shows the delete affordance.
        val fetched = PlayerRepository().posts(TokenStore.getToken(context), p.playerId)
        postsFailed = fetched == null
        if (fetched != null) posts = fetched
    }

    // ── Tournaments ──────────────────────────────────────────────────────────
    // Same null-vs-empty contract as posts: a failed fetch must not read as "never hosted".
    var tournaments by remember(p.playerId) { mutableStateOf<List<Tournament>?>(null) }
    var tournamentsFailed by remember(p.playerId) { mutableStateOf(false) }

    suspend fun loadTournaments() {
        // Public list; our token only marks our own as `mine`.
        val fetched = TournamentRepository().forPlayer(TokenStore.getToken(context), p.playerId)
        tournamentsFailed = fetched == null
        if (fetched != null) tournaments = fetched
    }

    // ── Teams (own profile only) ─────────────────────────────────────────────
    // The same saved teams Create Match offers. /control can switch them off, and the tab
    // goes with them. Null = not loaded, or the fetch failed (teamsFailed).
    val ownProfile = p.social?.isSelf ?: isSelf
    var teamsPage by remember(p.playerId) { mutableStateOf<com.haraan.app.data.SavedTeamsPage?>(null) }
    var teamsFailed by remember(p.playerId) { mutableStateOf(false) }
    var teamEditor by remember(p.playerId) { mutableStateOf<TeamEditorTarget?>(null) }
    val showTeams = ownProfile && teamsPage?.enabled != false
    suspend fun loadTeams() {
        val token = TokenStore.getSignedInToken(context) ?: run { teamsFailed = true; return }
        val fetched = com.haraan.app.data.SavedTeamRepository().search(token, "", "")
        teamsFailed = fetched == null
        if (fetched != null) teamsPage = fetched
    }
    LaunchedEffect(p.playerId, refreshing, ownProfile) { if (ownProfile && !refreshing) loadTeams() }
    LaunchedEffect(showTeams) { if (!showTeams && selectedTab == TAB_TEAMS) selectedTab = TAB_MATCHES }

    // ── Trophies + Badges ────────────────────────────────────────────────────
    // Same null-vs-empty contract: a failed fetch says so instead of an empty cabinet.
    var trophies by remember(p.playerId) { mutableStateOf<com.haraan.app.data.TrophyCase?>(null) }
    var trophiesFailed by remember(p.playerId) { mutableStateOf(false) }
    var badgeBook by remember(p.playerId) { mutableStateOf<com.haraan.app.data.BadgeBook?>(null) }
    var badgesFailed by remember(p.playerId) { mutableStateOf(false) }
    LaunchedEffect(p.playerId, refreshing) {
        if (refreshing) return@LaunchedEffect
        val repo = com.haraan.app.data.CareerRepository()
        val token = TokenStore.getToken(context)
        if (p.careerTabs.trophies) repo.trophies(token, p.playerId).let { trophiesFailed = it == null; if (it != null) trophies = it }
        if (p.careerTabs.badges) repo.badges(token, p.playerId).let { badgesFailed = it == null; if (it != null) badgeBook = it }
    }

    // ── Milestones (cricket) ─────────────────────────────────────────────
    val showMilestones = mainSportKey(p) == "cricket" ||
        p.careerBook?.sports.orEmpty().any { it.key.equals("cricket", true) && it.matches > 0 }
    var milestones by remember(p.playerId) { mutableStateOf<PlayerMilestones?>(null) }
    var milestonesFailed by remember(p.playerId) { mutableStateOf(false) }
    LaunchedEffect(p.playerId, refreshing, showMilestones) {
        if (refreshing || !showMilestones) return@LaunchedEffect
        fetchPlayerMilestones(TokenStore.getToken(context), p.playerId).let {
            milestonesFailed = it == null
            if (it != null) milestones = it
        }
    }

    // ── Showcase ─────────────────────────────────────────────────────────
    // The pinned (or rarest) badges at the top; your own pins change in place on save.
    var showcase by remember(p.playerId, p.badgeShowcase) { mutableStateOf(p.badgeShowcase) }
    var pinOpen by remember { mutableStateOf(false) }
    var pinSaving by remember { mutableStateOf(false) }
    val pinBook = badgeBook
    if (pinOpen && pinBook != null) {
        com.haraan.app.ui.badges.PinBadgesSheet(
            book = pinBook,
            current = showcase.filter { it.pinned }.map { it.key },
            saving = pinSaving,
            onDismiss = { pinOpen = false },
            onSave = { keys ->
                scope.launch {
                    pinSaving = true
                    val saved = TokenStore.getToken(context)?.let { ProfileRepository().setBadgeShowcase(it, keys) }
                    pinSaving = false
                    if (saved != null) { showcase = saved; pinOpen = false }
                }
            },
        )
    }

    LaunchedEffect(p.playerId) { loadPosts() }
    // Re-read whenever a pull-to-refresh settles too: a tournament created a minute ago, or
    // one that just went live, should appear without leaving the screen.
    LaunchedEffect(p.playerId, refreshing) { if (!refreshing) loadTournaments() }

    val postPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(10),
    ) { uris ->
        // Open the compose screen (review + caption) instead of uploading on the spot.
        if (uris.isNotEmpty()) pendingPostUris = uris
    }
    // The same H + ball pull as the ActionBoard; the ball is the player's main sport.
    // (The indicator gives its own tick when the pull arms, so none here.)
    com.haraan.app.ui.components.HaraanPullRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        ball = com.haraan.app.ui.components.pullBallFor(p.careerBook?.primary ?: p.sportCareer?.sport),
        lastFailed = refreshFailed,
        // The navy band stretches down with the pull instead of tearing open to white.
        backdrop = ProfileBandColor,
        modifier = Modifier.fillMaxSize(),
    ) {
    val played = hasAnyHistory(p)
    val about = aboutRows(p)
    // Career/rank/XP/recognition/achievements all live under the Stats tab.
    // The full record when the server sends it, the two legacy cells when it does not.
    val careerBook = p.careerBook
    val hasCareer = careerBook != null || careerCells(p).isNotEmpty()
    val statsHasAny = played || hasCareer || e.chips.isNotEmpty() || e.achievements.isNotEmpty()
    // Tabs only earn their place once there's something under them. A brand-new player
    // with no history and no details keeps the single purposeful first-match card.
    //
    // `isSelf` counts as content because Posts is a WRITE surface: without it, a player
    // with no matches yet has no route to their own photo grid and could never make the
    // first post. Their empty Matches tab still leads with the first-match card, so the
    // purposeful onboarding moment survives — it just lives one tab in.
    val showTabs = played || about.isNotEmpty() || e.achievements.isNotEmpty() ||
        e.chips.isNotEmpty() || !posts.isNullOrEmpty() || !tournaments.isNullOrEmpty() || isSelf

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = bottomClearance),
    ) {
        // The dark name + headshot band, edge to edge (the list's side padding is undone).
        item {
            Box(
                Modifier.layout { measurable, constraints ->
                    val bleed = 16.dp.roundToPx()
                    val w = constraints.maxWidth + bleed * 2
                    val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                    layout(constraints.maxWidth, placeable.height) { placeable.place(-bleed, 0) }
                },
            ) {
                ProfileBand(
                    p, e,
                    isSelf = p.social?.isSelf ?: isSelf,
                    accountLabel = if (onOpenAccounts != null) (p.username?.let { "@$it" } ?: p.name) else null,
                    onOpenAccounts = onOpenAccounts,
                )
            }
            Spacer(Modifier.height(14.dp))
        }
        // Your own handle, as the tappable account chip. Above the hero rather than
        // inside it: the hero describes the player, this switches WHICH player the app
        // is acting as, and merging the two invites a mis-tap on identity.
        // Identity — photo, tier, level, trust+ID, and now the social counts, all in
        // one hero block (each fact appears once, only here).
        item {
            HeroCard(
                p, e,
                matches = matchesPlayed(p),
                followers = p.social?.followersCount ?: 0,
                following = p.social?.followingCount ?: 0,
                // The server's own answer when it has one; the caller's flag is the
                // fallback for a profile opened before `social` loaded.
                isSelf = p.social?.isSelf ?: isSelf,
                onCopyId = { clipboard.setText(AnnotatedString(p.playerId)) },
                onOpenFollowers = onOpenFollowers?.let { cb -> { cb(p.playerId, p.name) } },
                onOpenFollowing = onOpenFollowing?.let { cb -> { cb(p.playerId, p.name) } },
                onOpenRank = if (showTabs) ({ selectedTab = TAB_STATS }) else null,
            )
        }

        // The action the identity implies: Follow / Message on someone else, Share on
        // your own. The counts that used to sit here moved up into the hero.
        item {
            Spacer(Modifier.height(12.dp))
            ProfileActions(
                p = p,
                onToggleFollow = onToggleFollow,
                onShare = { onShowShare(true) },
                onMessage = onMessage,
                onSetBlocked = onSetBlocked,
                onEdit = if (isSelf) ({ showEditProfile = true }) else null,
            )
        }

        // The badges this player shows off, and any live form badge (On Fire…).
        if (showcase.isNotEmpty() || p.formBadges.isNotEmpty()) {
            item {
                Spacer(Modifier.height(14.dp))
                com.haraan.app.ui.badges.BadgeShowcaseCard(
                    showcase = showcase,
                    form = p.formBadges,
                    onEdit = if ((p.social?.isSelf ?: isSelf) && badgeBook != null) ({ pinOpen = true }) else null,
                )
            }
        }

        if (!showTabs) {
            // One purposeful card instead of a rank that says "Unranked", a stat strip
            // of zeros, an XP card at 0 and an empty match list.
            item { Spacer(Modifier.height(14.dp)); FirstMatchCard(p, isSelf, onCreateMatch) }
            item { Spacer(Modifier.height(16.dp)) }
            return@LazyColumn
        }

        // The hero + social block scroll away; the tab switcher pins to the top so the
        // section you're reading is always labelled — the Instagram-style profile.
        item { Spacer(Modifier.height(14.dp)) }
        stickyHeader {
            ProfileTabs(
                selectedTab,
                matchesIcon = sportIcon(mainSportKey(p)),
                showTrophies = p.careerTabs.trophies,
                showBadges = p.careerTabs.badges,
                showMilestones = showMilestones,
                showTeams = showTeams,
            ) { selectedTab = it }
        }

        when (selectedTab) {
            // ── Matches ──────────────────────────────────────────────────────
            0 -> if (p.recentMatches.isEmpty()) {
                item {
                    // Self with nothing played gets the first-match card here rather than a
                    // flat "no matches" line — it is the same purposeful card the tab-less
                    // profile used to lead with, just relocated under its own tab.
                    if (isSelf && !played) {
                        Spacer(Modifier.height(14.dp)); FirstMatchCard(p, true, onCreateMatch)
                    } else {
                        TabEmpty(
                            "No matches yet",
                            if (isSelf) "Your settled matches will show up here." else "This player hasn't played a settled match yet.",
                        )
                    }
                }
            } else {
                // Form needs a run to say anything. One or two results drew a big card around a
                // single grey "L" — the emptiest block on the page — repeating the match right
                // below it. From three, the W/L strip is a real read on the player.
                val decided = formResults(p.recentMatches)
                if (decided.size >= 3) {
                    item { Spacer(Modifier.height(6.dp)); SectionTitle("Recent form"); Spacer(Modifier.height(12.dp)); FormGuide(p.recentMatches, matchLines.orEmpty()) }
                }
                item {
                    Spacer(Modifier.height(if (decided.size >= 3) 20.dp else 6.dp))
                    SectionTitle("Match history"); Spacer(Modifier.height(12.dp))
                }
                item {
                    MatchLedger(
                        p.recentMatches,
                        // Null until the player's lines load (or for a non-cricket history): rows then skip the figures.
                        lines = matchLines?.takeIf { it.isNotEmpty() },
                        onOpen = onOpenMatch?.let { o -> { m: com.haraan.app.data.RecentMatch -> o(m.matchId.toString()) } },
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }
            // ── Tournaments ──────────────────────────────────────────────────
            1 -> {
                val list = tournaments
                when {
                    list == null && !tournamentsFailed -> item {
                        Box(Modifier.fillMaxWidth().padding(vertical = 44.dp), Alignment.Center) {
                            CircularProgressIndicator(color = BlueBright, modifier = Modifier.size(26.dp))
                        }
                    }
                    list == null -> item {
                        TabEmpty("Couldn't load tournaments", "Check your connection and pull down to refresh.")
                    }
                    list.isEmpty() -> item {
                        if (isSelf && onCreateTournament != null) {
                            Spacer(Modifier.height(14.dp)); HostTournamentCard(onCreateTournament)
                        } else {
                            TabEmpty(
                                "No tournaments yet",
                                if (isSelf) "Tournaments you host will show up here." else "This player hasn't hosted a tournament yet.",
                            )
                        }
                    }
                    else -> {
                        val running = list.count { it.phase == "ongoing" }
                        item {
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) {
                                    SectionTitle(
                                        if (isSelf) "My tournaments" else "Tournaments",
                                        if (running > 0) "$running live · ${list.size} total" else "${list.size} total",
                                    )
                                }
                            }
                            if (isSelf && onCreateTournament != null) {
                                HostTournamentButton(onCreateTournament)
                            } else {
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                        items(list.size, key = { i -> "tournament-${list[i].id}" }) { i ->
                            val t = list[i]
                            TournamentRow(t = t, onOpen = onOpenTournament?.let { open -> { open(t.id) } })
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
            }
            // ── Stats ────────────────────────────────────────────────────────
            2 -> if (!statsHasAny) {
                item { TabEmpty("No stats yet", "Play a match to start building a record.") }
            } else {
                if (played) item { Spacer(Modifier.height(6.dp)); DistrictRankCard(p) }
                if (hasCareer) item {
                    Spacer(Modifier.height(16.dp))
                    SectionTitle("Career")
                    Spacer(Modifier.height(12.dp))
                    if (careerBook != null) CareerBookSection(
                        careerBook,
                        showUpgrade = isSelf || p.social?.isSelf == true,
                        battingStyle = cricketBattingWords(p),
                        bowlingStyle = cricketBowlingWords(p),
                        onOpenMatch = onOpenMatch,
                    ) else StatRow(p)
                }
                if (played) item { Spacer(Modifier.height(20.dp)); SectionTitle("Experience"); Spacer(Modifier.height(12.dp)); XpCard(p) }
                if (e.chips.isNotEmpty()) item { Spacer(Modifier.height(20.dp)); SectionTitle("Recognition"); Spacer(Modifier.height(12.dp)); ReputationChips(e.chips) }
                if (e.achievements.isNotEmpty() && !p.careerTabs.badges) {
                    item { Spacer(Modifier.height(20.dp)); SectionTitle("Achievements", "${e.achievements.count { it.unlocked }}/${e.achievements.size} unlocked"); Spacer(Modifier.height(12.dp)); Achievements(e.achievements) }
                }
            }
            // ── About ────────────────────────────────────────────────────────
            // The player's details, then their photos (moved here when Insights took the
            // Posts tab — the grid and its owner-only Add / delete are unchanged).
            TAB_ABOUT -> {
                if (about.isEmpty()) {
                    item {
                        TabEmpty(
                            "No details yet",
                            if (isSelf) "Add how you play your sport from Edit profile." else "This player hasn't added any details.",
                        )
                    }
                } else {
                    item { Spacer(Modifier.height(6.dp)); AboutCard(about) }
                }
                val rows = posts.orEmpty().chunked(3)
                // Someone else's profile with no photos shows no Photos heading at all.
                if (isSelf || !posts.isNullOrEmpty()) {
                    item {
                        Spacer(Modifier.height(20.dp))
                        SectionTitle("Photos", posts?.size?.takeIf { it > 0 }?.let { "$it" })
                        if (isSelf) {
                            AddPostRow(uploading = uploadingPost) {
                                postPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        } else {
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
                when {
                    posts == null && !postsFailed -> if (isSelf) item {
                        Box(Modifier.fillMaxWidth().padding(vertical = 30.dp), Alignment.Center) {
                            CircularProgressIndicator(color = BlueBright, modifier = Modifier.size(24.dp))
                        }
                    }
                    // Say the fetch failed rather than showing an empty grid, which would
                    // read as "this player has never posted".
                    posts == null -> if (isSelf) item {
                        TabEmpty("Couldn't load photos", "Check your connection and pull down to refresh.")
                    }
                    rows.isEmpty() && isSelf -> item {
                        TabEmpty("No photos yet", "Share a photo from a match, a ground, or your kit.")
                    }
                }
                items(rows.size) { r ->
                    PostGridRow(
                        row = rows[r],
                        // Trust the server's answer, not a local id comparison — it is the
                        // same authority that will accept or reject the delete.
                        onDelete = { post -> if (post.mine) pendingDelete = post },
                    )
                    Spacer(Modifier.height(3.dp))
                }
            }
            // ── Teams ────────────────────────────────────────────────────────
            TAB_TEAMS -> {
                val page = teamsPage
                when {
                    page == null && !teamsFailed -> item {
                        Box(Modifier.fillMaxWidth().padding(vertical = 44.dp), Alignment.Center) {
                            CircularProgressIndicator(color = BlueBright, modifier = Modifier.size(26.dp))
                        }
                    }
                    page == null -> item { TabEmpty("Couldn't load your teams", "Check your connection and pull down to refresh.") }
                    else -> item {
                        ProfileTeamsContent(
                            teams = page.teams,
                            onNew = { teamEditor = TeamEditorTarget(null) },
                            onOpen = { teamEditor = TeamEditorTarget(it) },
                        )
                    }
                }
            }
            // ── Trophies ─────────────────────────────────────────────────────
            TAB_TROPHIES -> {
                val case = trophies
                when {
                    case == null && !trophiesFailed -> item {
                        Box(Modifier.fillMaxWidth().padding(vertical = 44.dp), Alignment.Center) {
                            CircularProgressIndicator(color = BlueBright, modifier = Modifier.size(26.dp))
                        }
                    }
                    case == null -> item { TabEmpty("Couldn't load trophies", "Check your connection and pull down to refresh.") }
                    case.trophies.isEmpty() -> item {
                        TabEmpty(
                            "No trophies yet",
                            if (isSelf) firstTrophyHint(mainSportKey(p)) else "This player hasn't won a match award yet.",
                        )
                    }
                    else -> item { TrophiesContent(case) }
                }
            }
            // ── Badges ───────────────────────────────────────────────────────
            TAB_BADGES -> {
                val book = badgeBook
                when {
                    book == null && !badgesFailed -> item {
                        Box(Modifier.fillMaxWidth().padding(vertical = 44.dp), Alignment.Center) {
                            CircularProgressIndicator(color = BlueBright, modifier = Modifier.size(26.dp))
                        }
                    }
                    book == null -> item { TabEmpty("Couldn't load badges", "Check your connection and pull down to refresh.") }
                    book.ladders.isEmpty() -> item { TabEmpty("No badges yet", "Badges appear here as you play.") }
                    else -> item { BadgesContent(book) }
                }
            }
            // ── Milestones ───────────────────────────────────────────────────
            TAB_MILESTONES -> {
                val data = milestones
                when {
                    data == null && !milestonesFailed -> item {
                        Box(Modifier.fillMaxWidth().padding(vertical = 44.dp), Alignment.Center) {
                            CircularProgressIndicator(color = BlueBright, modifier = Modifier.size(26.dp))
                        }
                    }
                    data == null -> item { TabEmpty("Couldn't load milestones", "Check your connection and pull down to refresh.") }
                    else -> item { ProfileMilestonesContent(data, p.avatar.orEmpty(), onOpenMatch) }
                }
            }
            // ── Insights ─────────────────────────────────────────────────────
            // This one player's own game, drawn from real figures only (ProfileInsights.kt).
            TAB_INSIGHTS -> item {
                PlayerInsights(p, isSelf = isSelf || p.social?.isSelf == true, onOpenMatch = onOpenMatch)
            }
            else -> {}
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
    }

    teamEditor?.let { target ->
        SavedTeamEditor(
            team = target.team,
            defaultSport = mainSportKey(p),
            onDismiss = { teamEditor = null },
            onSaved = { saved ->
                teamsPage = teamsPage?.let { page -> page.copy(teams = listOf(saved) + page.teams.filterNot { it.id == saved.id }) }
                teamEditor = null
                view.performHapticFeedback(Feel.COMMIT)
                Toast.makeText(context, "${saved.name} saved", Toast.LENGTH_SHORT).show()
            },
            onDeleted = { id ->
                teamsPage = teamsPage?.let { page -> page.copy(teams = page.teams.filterNot { it.id == id }) }
                teamEditor = null
            },
        )
    }

    if (showShare) ShareCardSheet(p, e, onDismiss = { onShowShare(false) })
    if (showEditProfile) {
        EditProfileSheet(
            currentName = p.name,
            currentBio = p.bio,
            onDismiss = { showEditProfile = false },
            onSave = { newName, newBio ->
                val token = TokenStore.getToken(context)
                val ok = TokenStore.isSignedIn(token) &&
                    ProfileRepository().updateBasics(token!!, newName, newBio)
                if (ok) {
                    view.performHapticFeedback(Feel.COMMIT)
                    showEditProfile = false
                    onRefresh()
                }
                ok
            },
        )
    }

    // Deleting a photo is not undoable, so it asks first — and only ever offers on a post
    // the server told us is ours.
    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete this post?", color = Text1, fontWeight = FontWeight.Bold) },
            text = { Text("The photo is removed from your profile. This can't be undone.", color = Text2, fontSize = 14.sp) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch {
                        val token = TokenStore.getToken(context)
                        val ok = TokenStore.isSignedIn(token) &&
                            PlayerRepository().deletePost(token!!, target.id)
                        if (ok) {
                            posts = posts?.filterNot { it.id == target.id }
                            view.performHapticFeedback(Feel.TICK)
                        } else {
                            Toast.makeText(context, "Couldn't delete that post.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) { Text("Delete", color = HaraanColors.Danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel", color = Text2) }
            },
            containerColor = Surface,
        )
    }

    // Compose-a-post overlay: review + caption + Share for the picked image(s). Prepends the
    // created post to the grid so it appears instantly.
    if (pendingPostUris.isNotEmpty()) {
        com.haraan.app.ui.DismissOnBack(true) { pendingPostUris = emptyList() }
        com.haraan.app.ui.social.CreatePostScreen(
            imageUris = pendingPostUris,
            onClose = { pendingPostUris = emptyList() },
            onPosted = { created ->
                pendingPostUris = emptyList()
                posts = listOf(created) + (posts ?: emptyList())
                postsFailed = false
                view.performHapticFeedback(Feel.TICK)
            },
        )
    }
}

/**
 * The owner-only "Add photo" affordance above their grid. A bordered, self-width button
 * rather than a full-width block — the grid below is the subject, this is the tool.
 */
@Composable
private fun AddPostRow(uploading: Boolean, onPick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .then(if (uploading) Modifier else Modifier.pressable(haptic = Feel.SELECT) { onPick() })
                .background(if (uploading) Stroke else BlueBright)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (uploading) {
                CircularProgressIndicator(color = Text2, strokeWidth = 2.dp, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(8.dp))
                Text("Posting…", color = Text2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            } else {
                Icon(Icons.Filled.AddAPhoto, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add photo", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * One row of the 3-up photo grid.
 *
 * Rows of three rather than a nested LazyVerticalGrid: this lives inside the profile's
 * LazyColumn, and a lazy grid inside a lazy column has no bounded height to measure
 * against. Short final rows are padded with empty weight so cells stay square and
 * left-aligned instead of stretching.
 */
@Composable
private fun PostGridRow(row: List<PlayerPost>, onDelete: (PlayerPost) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        row.forEach { post ->
            Box(
                Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Stroke)
                    .then(if (post.mine) Modifier.pressable(haptic = Feel.SELECT) { onDelete(post) } else Modifier),
            ) {
                HaraanImage(
                    model = ApiConfig.mediaUrl(post.image),
                    contentDescription = post.caption ?: "Post",
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // Keep the last row's cells the same size as a full row's.
        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

/**
 * The profile's content switcher — Matches / Trophies / Badges / Stats / Insights / Tournaments / About as
 * tabs: an icon over a label, a hairline across the top, and an underline bar under the
 * active one. Opaque (white) so list content scrolls cleanly beneath it when pinned.
 */
@Composable
private fun ProfileTabs(
    selected: Int,
    /** The player's main sport — a footballer's Matches tab wore a cricket bat. */
    matchesIcon: ImageVector = Icons.Filled.SportsScore,
    showTrophies: Boolean = true,
    showBadges: Boolean = true,
    showMilestones: Boolean = false,
    showTeams: Boolean = false,
    onSelect: (Int) -> Unit,
) {
    // Display order; each tab keeps its stable id (the `when` in the list switches on it).
    // The career story reads left to right: what they played, what they won, what they're
    // working towards, then the numbers behind it.
    val tabs = buildList {
        // Matches, then the player's game read back as pictures (Insights, which took Posts'
        // place; photos live under About), then the numbers behind it — the three a visitor
        // opens most — then the rest. (Icons stay in the model; the row draws words only.)
        add(Triple(TAB_MATCHES, "Matches", matchesIcon))
        add(Triple(TAB_INSIGHTS, "Insights", Icons.Filled.Insights))
        add(Triple(TAB_STATS, "Stats", Icons.Filled.BarChart))
        if (showTeams) add(Triple(TAB_TEAMS, "Teams", Icons.Filled.Groups))
        if (showMilestones) add(Triple(TAB_MILESTONES, "Milestones", Icons.Filled.MilitaryTech))
        if (showTrophies) add(Triple(TAB_TROPHIES, "Trophies", Icons.Filled.EmojiEvents))
        if (showBadges) add(Triple(TAB_BADGES, "Badges", Icons.Filled.MilitaryTech))
        add(Triple(TAB_TOURNAMENTS, "Tournaments", Icons.Filled.Groups))
        add(Triple(TAB_ABOUT, "About", Icons.Filled.Person))
    }
    val scroll = rememberScrollState()
    // Edge to edge, like the band above it: the list's 16dp side padding is undone so a
    // pinned bar is one plain white strip across the screen, not a card floating on navy.
    Column(
        Modifier
            .layout { measurable, constraints ->
                val bleed = 16.dp.roundToPx()
                val w = constraints.maxWidth + bleed * 2
                val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                layout(constraints.maxWidth, placeable.height) { placeable.place(-bleed, 0) }
            }
            .background(Surface)
            .drawBehind {
                // A hairline under the bar, so pinned content slides beneath a clean edge.
                drawRect(Stroke, topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - 1.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx()))
            },
    ) {
        // Seven tabs don't fit a phone's width at a readable size, so the row scrolls; each
        // tab is sized to its label, and the last one peeks to say there's more.
        Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 6.dp)) {
            tabs.forEach { (i, label, icon) ->
                val sel = i == selected
                // The unselected tab was as faint as a disabled control. One step darker
                // on the label keeps the selected tab obviously selected while leaving
                // the other three legible.
                val labelTint by androidx.compose.animation.animateColorAsState(
                    if (sel) BlueBright else Text3,
                    label = "tabLabel",
                )
                val underline by androidx.compose.animation.animateColorAsState(
                    if (sel) BlueBright else Color.Transparent,
                    label = "tabRule",
                )
                Column(
                    Modifier.pressable(haptic = Feel.SELECT) { onSelect(i) }.padding(top = 14.dp, start = 14.dp, end = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // One line, never wrapping into a two-line tab.
                    Text(
                        label,
                        color = labelTint,
                        fontSize = 15.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                        letterSpacing = 0.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(11.dp))
                    Box(
                        Modifier.height(3.dp).width(32.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(underline),
                    )
                }
            }
        }
    }
}

/** Honest per-tab empty state — never a spinner or a lie about having content. */
@Composable
private fun TabEmpty(title: String, sub: String) {
    // An empty tab used to be one grey sentence floating 44dp down an otherwise blank
    // screen, which is what "cheap" looks like: nothing holds the eye, so the emptiness
    // reads as the page failing rather than as a player with no history yet. A quiet
    // rounded panel gives the words something to sit on without inventing content.
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 22.dp, bottom = 20.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(HaraanColors.Field.copy(alpha = 0.55f))
            .padding(horizontal = 22.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(Surface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Insights, null, tint = Text3, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(title, color = Text1, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(5.dp))
        Text(
            sub,
            color = Text2,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/**
 * The action the identity implies — Instagram's split button row: Follow / Message for
 * another player, Share for your own. The follow relationship is optimistic and rolls
 * back on failure; the follower COUNT lives in the hero and reconciles on next load.
 */
@Composable
private fun ProfileActions(
    p: PlayerProfile,
    onToggleFollow: (suspend (Boolean) -> Boolean?)?,
    onShare: () -> Unit,
    onMessage: ((playerId: String, name: String) -> Unit)? = null,
    onSetBlocked: (suspend (Boolean) -> Boolean?)? = null,
    onEdit: (() -> Unit)? = null,
) {
    val social = p.social ?: return
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val context = LocalContext.current
    var unblocking by remember(p.playerId) { mutableStateOf(false) }
    var following by remember(p.playerId, social.isFollowing) { mutableStateOf(social.isFollowing) }
    var busy by remember(p.playerId) { mutableStateOf(false) }
    // Message shows only when BOTH follow each other — exactly when the server permits a
    // conversation, so the button never exists to be refused.
    val mutual = following && social.followsMe

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // A blocked profile has no follow state to offer — the server refuses it — so the
        // row becomes the one action that IS available. Without this the row renders
        // nothing at all and the screen is a dead end you can only back out of.
        if (social.isBlocked) {
            ActionButton(
                modifier = Modifier.weight(1f),
                label = if (unblocking) "Unblocking…" else "Unblock",
                filled = false,
                enabled = !unblocking && onSetBlocked != null,
            ) {
                unblocking = true
                scope.launch {
                    val settled = onSetBlocked?.invoke(false)
                    unblocking = false
                    if (settled == null) {
                        Toast.makeText(context, "Couldn't unblock. Check your connection.", Toast.LENGTH_LONG).show()
                    }
                }
            }
        } else if (social.canFollow && onToggleFollow != null) {
            ActionButton(
                modifier = Modifier.weight(1f),
                label = if (following) "Following" else "Follow",
                filled = !following,
                enabled = !busy,
                haptic = null,
            ) {
                val next = !following
                view.performHapticFeedback(if (next) Feel.COMMIT else Feel.REMOVE)
                following = next
                busy = true
                scope.launch {
                    val settled = onToggleFollow(next)
                    if (settled == null) following = !next
                    else if (settled != next) following = settled
                    busy = false
                }
            }
            // Message appears only once you've followed. Before that the row is the one
            // action the screen is actually for; Share moved to the top-bar overflow, so
            // it no longer needs to pad this row out.
            if (following && onMessage != null) {
                ActionButton(
                    modifier = Modifier.weight(1f),
                    label = "Message",
                    filled = false,
                    // The server refuses a conversation unless you BOTH follow. The button
                    // holds its place so the row doesn't jump the moment they follow back,
                    // but it reads as unavailable and says why instead of opening a thread
                    // that would be rejected.
                    dim = !mutual,
                ) {
                    if (mutual) {
                        onMessage(p.playerId, p.name)
                    } else {
                        Toast.makeText(
                            context,
                            "You can message ${p.name.trim().ifBlank { "them" }} once they follow you back.",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }
        } else if (social.isSelf) {
            ActionButton(modifier = Modifier.weight(1f), label = "Share profile", filled = false, onClick = onShare)
            if (onEdit != null) {
                ActionButton(modifier = Modifier.weight(1f), label = "Edit profile", filled = false, onClick = onEdit)
            }
        }
    }
}

/** One outlined/filled action button — the pieces of the Instagram split row. */
@Composable
private fun ActionButton(
    modifier: Modifier = Modifier,
    label: String,
    filled: Boolean,
    enabled: Boolean = true,
    /** Reads as unavailable but still takes a tap, so it can explain itself. */
    dim: Boolean = false,
    haptic: Int? = Feel.SELECT,
    onClick: () -> Unit,
) {
    Box(
        modifier
            // Subtle lift so the button reads as a physical control, not flat text.
            .shadow(
                elevation = if (filled) 5.dp else 2.dp,
                shape = RoundedCornerShape(12.dp),
                clip = false,
                ambientColor = (if (filled) BlueBright else Color.Black).copy(alpha = 0.08f),
                spotColor = (if (filled) BlueBright else Color.Black).copy(alpha = if (filled) 0.34f else 0.08f),
            )
            .pressable(enabled = enabled, haptic = haptic, onClick = onClick)
            .clip(RoundedCornerShape(12.dp))
            .background(if (filled) BlueBright else Surface)
            .then(if (filled) Modifier else Modifier.border(1.dp, Stroke, RoundedCornerShape(12.dp)))
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = when {
                filled -> Color.White
                dim -> Text3
                else -> Text1
            },
            fontSize = 14.sp,
            // A secondary control set in the same weight as the player's own name makes
            // the row shout; SemiBold reads as deliberate rather than loud.
            fontWeight = if (filled) FontWeight.Bold else FontWeight.SemiBold,
            letterSpacing = (-0.1).sp,
        )
    }
}

/**
 * The top-bar overflow on someone else's profile.
 *
 * A sheet rather than a dropdown: these are three unequal actions, one of them
 * destructive, and a 4dp-tall dropdown row is the wrong target for the one you must
 * not hit by accident. Block is drawn in the destructive colour and sits LAST, below
 * a rule, so the harmless action isn't adjacent to the irreversible one.
 */
@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
private fun ProfileMoreSheet(
    name: String,
    blocked: Boolean,
    canBlock: Boolean,
    canReport: Boolean,
    onShare: () -> Unit,
    onBlock: () -> Unit,
    onReport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Surface) {
        Column(Modifier.fillMaxWidth().padding(bottom = 28.dp)) {
            SheetRow(Icons.Default.Share, "Share profile", onClick = onShare)
            if (canReport) {
                SheetRow(Icons.Default.Flag, "Report", onClick = onReport)
            }
            if (canBlock) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp).height(1.dp).background(Stroke))
                SheetRow(
                    if (blocked) Icons.Default.LockOpen else Icons.Default.Block,
                    if (blocked) "Unblock ${name.trim().ifBlank { "player" }}" else "Block ${name.trim().ifBlank { "player" }}",
                    destructive = !blocked,
                    onClick = onBlock,
                )
            }
        }
    }
}

/** One row in a sheet: icon, label, whole row is the target. */
@Composable
private fun SheetRow(
    icon: ImageVector,
    label: String,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = if (destructive) Danger else Text1
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(16.dp))
        Text(label, color = tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * Blocking is silent and severs both follows, so it says exactly what will happen
 * before it happens rather than asking "Are you sure?" about an unnamed consequence.
 */
@Composable
private fun BlockConfirmDialog(name: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val who = name.trim().ifBlank { "this player" }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        title = { Text("Block $who?", color = Text1, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "You will stop following each other and neither of you can message the " +
                    "other. They are not told you blocked them. You can unblock any time.",
                color = Text2,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Block", color = Danger, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Text2) } },
    )
}

/** The same report sheet, for the chat's ⋮ menu — one sheet, one set of reason keys. */
@Composable
internal fun PlayerReportSheet(
    name: String,
    onDismiss: () -> Unit,
    onSubmit: (reason: String, details: String?) -> Unit,
) = ReportSheet(name, onDismiss, onSubmit)

/**
 * Report a player. A reason is required — an unlabelled report is one a moderator has
 * to guess at — and the free-text box stays optional so filing one is never a chore.
 */
@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
private fun ReportSheet(
    name: String,
    onDismiss: () -> Unit,
    onSubmit: (reason: String, details: String?) -> Unit,
) {
    // Keys the server validates against; the wording is the app's to change.
    val reasons = listOf(
        "spam" to "Spam or scam",
        "harassment" to "Harassment or bullying",
        "fake_profile" to "Fake or impersonating profile",
        "inappropriate" to "Inappropriate content",
        "cheating" to "Cheating in matches",
        "other" to "Something else",
    )
    var chosen by remember { mutableStateOf<String?>(null) }
    var details by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 28.dp)) {
            Text("Report ${name.trim().ifBlank { "player" }}", color = Text1, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Reports go to our team. They are not told who reported them.",
                color = Text2,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(16.dp))

            reasons.forEach { (key, label) ->
                val selected = chosen == key
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) BlueBright.copy(alpha = 0.08f) else Color.Transparent)
                        .pressable { chosen = key }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(19.dp)
                            .clip(CircleShape)
                            .background(if (selected) BlueBright else Color.Transparent)
                            .then(if (selected) Modifier else Modifier.border(1.5.dp, Stroke, CircleShape)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(12.dp))
                    }
                    Spacer(Modifier.width(13.dp))
                    Text(
                        label,
                        color = if (selected) Text1 else Text2,
                        fontSize = 14.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = details,
                onValueChange = { if (it.length <= 1000) details = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Anything else we should know? (optional)", color = Text3, fontSize = 13.5.sp) },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(10.dp),
            )

            Spacer(Modifier.height(16.dp))
            // Submit stays inert until a reason is picked — a report with no reason is
            // one a moderator has to guess at, so it is not worth accepting.
            ActionButton(
                modifier = Modifier.fillMaxWidth(),
                label = "Submit report",
                filled = chosen != null,
                enabled = chosen != null,
                dim = chosen == null,
            ) {
                chosen?.let { onSubmit(it, details.takeIf { d -> d.isNotBlank() }) }
            }
        }
    }
}

/**
 * One count. Tappable only when there is a list behind it — a control that looks
 * pressable and does nothing is the hollowness this work has been removing, so
 * Matches (which has no list screen) stays inert.
 */
@Composable
private fun SocialCount(
    value: Int,
    label: String,
    onClick: (() -> Unit)? = null,
    onHero: Boolean = false,
    modifier: Modifier = Modifier,
) {
    // On the blue hero the counts must read white; on a light card they read dark.
    val valueColor = if (onHero) Color.White else Text1
    val labelColor = if (onHero) Color.White.copy(alpha = 0.82f) else Text2
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
    ) {
        Text(
            "${AnimatedInt(value)}",
            color = valueColor,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.5).sp,
            // Lining figures: without them the three counts shift sideways against each
            // other while they animate up, and the row never settles square.
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            label.uppercase(),
            color = labelColor,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
        )
    }
}

/**
 * Has this player actually done anything yet?
 *
 * Matters because the profile was designed for someone with a season behind them,
 * and almost nobody is: a new player was shown "Unranked", 0 matches, 0 runs,
 * 0 wickets, — rank, 0 XP and "No settled matches yet" — six separate ways of
 * saying *you have nothing*, with no route out of it.
 */
private fun hasAnyHistory(p: PlayerProfile): Boolean =
    matchesPlayed(p) > 0 || p.recentMatches.isNotEmpty() || p.rankDistrict != null || p.rankedXp > 0

/** Matches in the player's own sport, falling back to cricket's column on an old server. */
private fun matchesPlayed(p: PlayerProfile): Int =
    maxOf(
        p.sportCareer?.stats?.firstOrNull { it.label == "Matches" }?.value ?: p.careerMatches,
        // The career counter only moves for some match types (a casual game can be in
        // the history without touching it), which printed "0 MATCHES" directly above a
        // played match. The header must never claim fewer matches than the list shows.
        p.recentMatches.size,
    )

/**
 * Performance cells for the Career strip — the sport's own figures MINUS Matches,
 * which now lives in the social triplet (showing it twice was the same mistake the
 * duplicated rank was).
 *
 * Can legitimately come back EMPTY: badminton records points per side, so it reports
 * matches and nothing else. The section hides rather than printing a bare heading.
 */
private fun careerCells(p: PlayerProfile): List<com.haraan.app.data.CareerStat> =
    (
        p.sportCareer?.stats
            ?: listOf(
                com.haraan.app.data.CareerStat("Matches", p.careerMatches),
                com.haraan.app.data.CareerStat("Runs", p.careerRuns),
                com.haraan.app.data.CareerStat("Wickets", p.careerWickets),
            )
        ).filterNot { it.label == "Matches" }

/**
 * The one card a brand-new player sees in place of the zeros. States plainly what
 * fills the profile in, and — on your own profile — offers the action that does it.
 *
 * [isSelf] drives the copy and [onCreateMatch] the button, and they are deliberately
 * SEPARATE: this screen is opened for your own profile from two different places, and
 * only one of them sits in a scope that can open the create-match flow. Deriving
 * "is this me" from the callback put "hasn't completed a match" on your own profile.
 */
@Composable
private fun FirstMatchCard(p: PlayerProfile, isSelf: Boolean, onCreateMatch: (() -> Unit)?) {
    Column(
        Modifier
            .fillMaxWidth()
            // Soft floating shadow (the app's card language) instead of a flat hairline —
            // this is what gives the card physical lift.
            .premiumCardShadow(radius = 20.dp, ambient = 16.dp, contact = 2.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Surface)
            .padding(20.dp),
    ) {
        Text(
            if (isSelf) "Play your first match" else "No matches yet",
            color = Text1, fontSize = 18.sp, fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (isSelf) {
                "Your rank, career figures and XP all start the moment a match you played " +
                    "is completed and both captains confirm the result."
            } else {
                "${p.name.ifBlank { "This player" }} hasn't completed a match on Haraan yet, " +
                    "so there's nothing to rank."
            },
            color = Text2, fontSize = 14.sp, lineHeight = 20.sp,
        )

        if (isSelf) {
            // The ladder, so "nothing yet" still shows a next rung rather than a void.
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(BlueTint)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Level 1", color = BlueBright, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("250 XP to Level 2", color = BlueBright.copy(alpha = 0.8f), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }

        }

        if (onCreateMatch != null) {
            Spacer(Modifier.height(16.dp))
            // Blue: this moves you forward. Green is reserved for something landing.
            Box(
                Modifier
                    .fillMaxWidth()
                    // Blue-tinted lift on the primary CTA so it reads as a raised button.
                    .shadow(8.dp, RoundedCornerShape(14.dp), clip = false, ambientColor = BlueBright.copy(alpha = 0.35f), spotColor = BlueBright.copy(alpha = 0.5f))
                    .pressable { onCreateMatch() }
                    .clip(RoundedCornerShape(14.dp))
                    .background(BlueBright)
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Create a match", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Count-up number — the big stats animate to their value instead of snapping in. */
@Composable
private fun AnimatedInt(target: Int): Int {
    val v by animateIntAsState(
        targetValue = target,
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "countUp",
    )
    return v
}

/** Absolute avatar URL (backend may hand back a relative /storage path). */
private fun avatarModel(raw: String?): String? {
    val s = raw?.trim().orEmpty()
    if (s.isBlank() || s == "null") return null
    return if (s.startsWith("http")) s else ApiConfig.BASE_URL.trimEnd('/') + "/" + s.trimStart('/')
}

// ─────────────────────────────────────────────────────── Recent form ────────────
/**
 * The results that count toward form, newest first: W, L or T. A live match or one with
 * no readable winner is not a result yet, and must not read as a loss.
 */
private fun formResults(matches: List<RecentMatch>): List<Char> = matches.mapNotNull { m ->
    when (m.outcome) {
        "won" -> 'W'
        "lost" -> 'L'
        "tied" -> 'T'
        null -> if (m.xpPending) null else if (m.won) 'W' else 'L' // older server: best it can say
        else -> null
    }
}

@Composable
private fun RecentForm(results: List<Char>) {
    val last = results.take(5)
    val wins = last.count { it == 'W' }
    val losses = last.count { it == 'L' }
    val ties = last.count { it == 'T' }
    Column(
        Modifier
            .fillMaxWidth()
            .premiumCardShadow(radius = 20.dp, ambient = 16.dp, contact = 2.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Surface)
            .border(1.dp, Hairline, RoundedCornerShape(20.dp))
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // "Last 5" is the heading of this card, so it reads as ink; the tally beside
            // it is the supporting figure and steps back.
            Text(
                "Last ${last.size}",
                color = Text1,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                "$wins W · $losses L" + if (ties > 0) " · $ties T" else "",
                color = Text2,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            last.forEach { r ->
                val won = r == 'W'
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        // A loss is a quiet marker, not a red one — the same neutral the
                        // rest of the screen uses for an empty track.
                        .background(if (won) Green else Track),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        r.toString(),
                        color = if (won) Color.White else Text2,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────── About ──────────────
private fun prettyDob(iso: String?): String? {
    if (iso.isNullOrBlank()) return null
    return runCatching {
        val parsed = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(iso)
        java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.US).format(parsed!!)
    }.getOrDefault(iso)
}

private fun aboutRows(p: PlayerProfile): List<Pair<String, String>> = buildList {
    p.gender?.takeIf { it.isNotBlank() }?.let { add("Gender" to it) }
    prettyDob(p.dateOfBirth)?.let { add("Born" to it) }
    p.birthPlace?.takeIf { it.isNotBlank() }?.let { add("Birth Place" to it) }
    p.height?.takeIf { it.isNotBlank() }?.let { add("Height" to it) }
    p.nationality?.takeIf { it.isNotBlank() }?.let { add("Nationality" to it) }
    // How they play, in THEIR sport. This was role/batting/bowling for everyone, so a
    // footballer's About tab could only ever list cricket fields (or nothing).
    val key = mainSportKey(p)
    sportName(key)?.let { add("Sport" to it) }
    addAll(mainSportDetails(p, key))
}

@Composable
private fun AboutCard(rows: List<Pair<String, String>>) {
    Column(
        Modifier
            .fillMaxWidth()
            .premiumCardShadow(radius = 20.dp, ambient = 16.dp, contact = 2.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Surface)
            .border(1.dp, Hairline, RoundedCornerShape(20.dp))
            .padding(vertical = 6.dp),
    ) {
        rows.forEachIndexed { i, (label, value) ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label,
                    color = Text2,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.width(104.dp),
                )
                // The answer is the primary information on the row and reads as ink.
                // Eight blue values down a card made blue mean "a field", not "an
                // accent", and left the label and the answer at the same volume.
                Text(
                    value,
                    color = Text1,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
            if (i != rows.lastIndex) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(Hairline))
            }
        }
    }
}

/** The profile header band — the brand navy the AI avatar is made on, so the two meet. */
internal val ProfileBandColor = Color(0xFF0D2B4A)

/** Whole years since a yyyy-MM-dd birth date, or null. */
private fun ageYears(dob: String?): Int? {
    val parts = dob?.take(10)?.split("-")?.mapNotNull { it.toIntOrNull() } ?: return null
    if (parts.size != 3) return null
    val now = java.util.Calendar.getInstance()
    var age = now.get(java.util.Calendar.YEAR) - parts[0]
    val m = now.get(java.util.Calendar.MONTH) + 1
    if (m < parts[1] || (m == parts[1] && now.get(java.util.Calendar.DAY_OF_MONTH) < parts[2])) age--
    return age.takeIf { it in 5..90 }
}

/**
 * The top of a player profile, the way cricket apps draw a player page: a dark band with the
 * first name small, the surname big, "sport · role · style · age" under it, and the player's
 * headshot standing on the band's bottom edge at the right. The headshot is the AI avatar
 * (made on this same navy); a swipe shows the profile photo.
 */
@Composable
private fun ProfileBand(
    p: PlayerProfile,
    e: PlayerExtras,
    isSelf: Boolean,
    accountLabel: String? = null,
    onOpenAccounts: (() -> Unit)? = null,
) {
    var uploadedAvatar by remember(p.playerId) { mutableStateOf<String?>(null) }
    var uploading by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf(false) }
    var photoMenu by remember { mutableStateOf(false) }
    val photo = avatarModel(uploadedAvatar ?: p.avatar)
    var madeAvatar by remember(p.playerId) { mutableStateOf<String?>(null) }
    var makeAvatarOpen by remember { mutableStateOf(false) }
    var sentPhoto by remember(p.playerId) { mutableStateOf(false) }
    val avatarPic = avatarModel(madeAvatar ?: p.playerAvatar)
    val pics = listOfNotNull(avatarPic, photo)
    val pager = androidx.compose.foundation.pager.rememberPagerState { pics.size.coerceAtLeast(1) }
    val shown = pics.getOrNull(pager.currentPage) ?: photo
    val onAvatarPage = avatarPic != null && pager.currentPage == 0
    val avatarComing = isSelf && avatarPic == null && (sentPhoto || p.avatarSetup.waiting)
    val canMakeAvatar = isSelf && avatarPic == null && p.avatarSetup.canMake && !avatarComing
    val ctx = LocalContext.current
    val photoScope = rememberCoroutineScope()
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        uploading = true
        photoScope.launch {
            val url = runCatching {
                val token = TokenStore.getSignedInToken(ctx) ?: error("signed out")
                val jpeg = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { profileJpeg(ctx, uri) }
                ProfileRepository().uploadAvatar(token, jpeg, "image/jpeg")
            }.getOrNull()
            uploading = false
            if (url != null) {
                uploadedAvatar = url
                Toast.makeText(ctx, "Profile photo updated", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(ctx, "Couldn't upload the photo. Try again.", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val changePhoto = {
        pickPhoto.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    // "Nitish / KUMAR REDDY": the first word small, the rest big.
    val words = p.name.trim().ifBlank { "Player" }.split(Regex("\\s+"))
    val first = if (words.size > 1) words.first() else null
    val last = (if (words.size > 1) words.drop(1) else words).joinToString(" ").uppercase()
    val sportKey = mainSportKey(p)
    val details = mainSportDetails(p, sportKey)
    val how = (if (sportKey == "cricket") details.firstOrNull { it.first == "Role" } else details.firstOrNull())?.second
    val line = listOfNotNull(
        sportName(sportKey), how, cricketStyleLine(p, sportKey), ageYears(p.dateOfBirth)?.let { "$it yrs" },
    ).joinToString("  ·  ")
    val onBand = Color.White

    Column(Modifier.fillMaxWidth().background(ProfileBandColor)) {
        if (onOpenAccounts != null && accountLabel != null) {
            Row(
                Modifier.padding(start = 14.dp, top = 6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .pressable { onOpenAccounts() }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(accountLabel, color = onBand, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Icon(Icons.Default.KeyboardArrowDown, "Switch account", tint = onBand.copy(alpha = 0.8f), modifier = Modifier.size(20.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 22.dp)) {
                if (first != null) {
                    Text(first, color = onBand.copy(alpha = 0.9f), fontSize = 19.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        last,
                        color = onBand, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold,
                        lineHeight = 30.sp, letterSpacing = 0.2.sp, maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (p.isVerified) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Default.Verified, "Verified", tint = Color(0xFF6FA8FF), modifier = Modifier.padding(top = 6.dp).size(19.dp))
                    }
                }
                if (line.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(sportIcon(sportKey), null, tint = onBand.copy(alpha = 0.75f), modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(line, color = onBand.copy(alpha = 0.8f), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 2, lineHeight = 17.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "LVL ${e.level}",
                        color = onBand, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp,
                        modifier = Modifier.clip(RoundedCornerShape(999.dp))
                            .border(1.dp, onBand.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                    p.memberBadge?.let { badge ->
                        val tier = com.haraan.app.ui.membership.MemberTier.fromBadge(badge)
                        if (tier.isMember) {
                            Spacer(Modifier.width(8.dp))
                            com.haraan.app.ui.membership.MemberTierChip(tier, compact = true)
                        }
                    }
                    // Likes their award cards collected across all their matches.
                    val likes = p.social?.likesCount ?: 0
                    if (likes > 0) {
                        Spacer(Modifier.width(8.dp))
                        Row(
                            Modifier.clip(RoundedCornerShape(999.dp))
                                .border(1.dp, onBand.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Favorite, "Likes", tint = Color(0xFFFF5A6E), modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                java.text.NumberFormat.getIntegerInstance(java.util.Locale("en", "IN")).format(likes),
                                color = onBand, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
            // The headshot stands on the band's bottom edge, like a player cut-out.
            Box(
                Modifier.padding(end = 14.dp, top = 12.dp).width(132.dp).height(152.dp)
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .pressable(enabled = !uploading && (isSelf || shown != null)) {
                        if (isSelf) photoMenu = true else viewing = true
                    },
                contentAlignment = Alignment.BottomCenter,
            ) {
                if (avatarPic != null) {
                    androidx.compose.foundation.pager.HorizontalPager(
                        state = pager,
                        beyondViewportPageCount = 1,
                        modifier = Modifier.fillMaxSize(),
                    ) { i ->
                        AsyncImage(
                            model = pics.getOrNull(i),
                            contentDescription = if (i == 0) "Avatar" else "Profile photo",
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (pics.size > 1) {
                        Row(
                            Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp)
                                .clip(RoundedCornerShape(999.dp)).background(Color.Black.copy(alpha = 0.35f))
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            repeat(pics.size) { i ->
                                Box(
                                    Modifier.size(6.dp).clip(CircleShape)
                                        .background(if (i == pager.currentPage) Color.White else Color.White.copy(alpha = 0.45f)),
                                )
                            }
                        }
                    }
                } else if (photo != null) {
                    AsyncImage(
                        model = photo, contentDescription = "Profile photo",
                        contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    // No picture yet: a quiet silhouette slot, and on your own profile the way in.
                    Column(
                        Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Default.PhotoCamera, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(26.dp))
                        if (canMakeAvatar) {
                            Spacer(Modifier.height(6.dp))
                            Text("Make your\navatar", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, lineHeight = 15.sp)
                        }
                    }
                }
                if (avatarComing) {
                    Text(
                        "Avatar on its way",
                        color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.5f)).padding(vertical = 6.dp),
                    )
                }
                if (uploading) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    }
                }
                if (isSelf && (avatarPic != null || photo != null)) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(6.dp).size(28.dp)
                            .clip(CircleShape).background(Color.Black.copy(alpha = 0.38f))
                            .pressable(enabled = !uploading) { photoMenu = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.PhotoCamera, "Change picture", tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }

    if (photoMenu) {
        ProfilePhotoMenu(
            hasPhoto = shown != null,
            viewLabel = if (onAvatarPage) "View avatar" else "View photo",
            onView = { photoMenu = false; viewing = true },
            onChange = { photoMenu = false; changePhoto() },
            onMakeAvatar = if (canMakeAvatar) ({ photoMenu = false; makeAvatarOpen = true }) else null,
            onDismiss = { photoMenu = false },
        )
    }
    if (viewing && shown != null) {
        ProfilePhotoViewer(shown, p.name, onClose = { viewing = false })
    }
    if (makeAvatarOpen) {
        MakeAvatarSheet(
            problem = p.avatarSetup.problem,
            onMade = { madeAvatar = it },
            onQueued = { sentPhoto = true },
            onDismiss = { makeAvatarOpen = false },
        )
    }
}

// ─────────────────────────────────────────────────────────── Hero card ──────────
@Composable
private fun HeroCard(
    p: PlayerProfile,
    e: PlayerExtras,
    matches: Int,
    followers: Int,
    following: Int,
    /**
     * Whose profile this is. Several things here are addressed to the owner — the
     * completion ring and the "finish setting up" line — and reading them on a stranger's
     * profile is nonsense ("Complete your profile: Set district" about someone else).
     */
    isSelf: Boolean,
    onCopyId: () -> Unit,
    onOpenFollowers: (() -> Unit)? = null,
    onOpenFollowing: (() -> Unit)? = null,
    /** Opens the Stats tab, where the full rank card lives. Null hides the rank pill. */
    onOpenRank: (() -> Unit)? = null,
) {
    // What the figures say this player is (Hard hitter, Six hitter): two tags at most, on the
    // credentials line beside the rank.
    val tags = p.careerPath?.tags.orEmpty()
    var openTag by remember { mutableStateOf<String?>(null) }
    // Flat, Instagram-style header: avatar left, the three counts on the same row to its
    // right, then name / tier / handle / location as plain text below — no blue card.
    Column(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 8.dp)) {
        // Name and picture live in the dark band above (ProfileBand); the hero starts with
        // the three counts.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SocialCount(matches, "Matches", modifier = Modifier.weight(1f))
            SocialCount(followers, "Followers", onClick = onOpenFollowers, modifier = Modifier.weight(1f))
            SocialCount(following, "Following", onClick = onOpenFollowing, modifier = Modifier.weight(1f))
        }

        // The player's OWN words first, then the metadata that describes them.
        //
        // The bio used to sit under the "@handle · district" line, which put the one
        // sentence the person actually wrote below a line the system generated — and left
        // it stranded between two grey rows. Now it reads straight off the name: bio,
        // then handle + location, then the credentials row.
        val handle = p.username?.takeIf { it.isNotBlank() }?.let { "@$it" }
        val loc = listOfNotNull(p.district, p.state).joinToString(", ")
        // "264 views" — people, not page loads (one per viewer per day, never the owner).
        val views = p.profileViews?.takeIf { it > 0 }?.let { v ->
            val n = if (v >= 1000) String.format(java.util.Locale.US, "%.1fk", v / 1000f).replace(".0k", "k") else v.toString()
            if (v == 1) "1 view" else "$n views"
        }
        val sub = listOfNotNull(handle, loc.ifBlank { null }, views).joinToString("  ·  ")
        if (!p.bio.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(p.bio!!, color = Text1, fontSize = 13.5.sp, lineHeight = 19.sp)
        }
        if (sub.isNotBlank()) {
            Spacer(Modifier.height(if (!p.bio.isNullOrBlank()) 6.dp else 12.dp))
            Text(sub, color = Text2, fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp)
        }

        // Trust + ID + tier — the three "credentials" facts on one line. The tier chip used
        // to sit under the name, where it pushed the counts down and competed with the
        // person's own name; here it reads with the other things the system says ABOUT the
        // player. It sits OUTSIDE the pressable so it can't be mistaken for part of the
        // copy-the-ID target.
        Spacer(Modifier.height(6.dp))
        var copied by remember { mutableStateOf(false) }
        LaunchedEffect(copied) { if (copied) { delay(1600); copied = false } }
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.pressable(haptic = Feel.COMMIT) { onCopyId(); copied = true }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Shield, null, tint = if (copied) Green else Text3.copy(alpha = 0.8f), modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    if (copied) "Copied to clipboard" else "${p.playerId}  ·  Trust ${p.trustScore}",
                    color = Text3, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                    if (copied) "Copied" else "Copy",
                    tint = Text3, modifier = Modifier.size(13.dp),
                )
                // The tap target reaches past the glyph, so the whole line is grabbable
                // without the ink moving.
                Spacer(Modifier.width(2.dp))
            }
            // The tier pill (ROOKIE) is gone: it restated the LVL badge on the photo and was the
            // sixth marker around one name. Organiser stays — it says something nothing else does.
            if (p.isOrganizer) { Spacer(Modifier.width(10.dp)); Pill("ORGANIZER", Gold, GoldTint) }
            // The district rank as a door to the full rank card — once there is a rank.
            val rank = p.rankDistrict?.takeIf { it > 0 }
            if (rank != null && onOpenRank != null) {
                Spacer(Modifier.width(10.dp))
                // A plain outlined button, like the rest of the profile's actions — not a badge.
                Text(
                    "Rank #$rank",
                    color = Text1, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .border(1.dp, Stroke, RoundedCornerShape(999.dp))
                        .pressable(haptic = Feel.SELECT) { onOpenRank() }
                        .padding(horizontal = 11.dp, vertical = 4.dp),
                )
            }
            if (tags.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CareerTagPills(tags, openTag) { k -> openTag = if (openTag == k) null else k }
                }
            }
        }
        CareerTagMeaning(tags, openTag)
        if (isSelf && tags.isEmpty()) CareerTagsLockedLine(p.careerPath?.locked)
        // Setup nudge — yours only. It used to render on every profile, so opening a
        // stranger told you to go "Set state · Set district" about a person you don't know.
        if (isSelf && e.profilePct < 100 && e.profileSteps.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Complete your profile:  ${e.profileSteps.joinToString("  ·  ")}",
                color = Text3,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
    }
}

/**
 * The profile head, drawn from what the opener already knew, while the profile loads. Same
 * geometry as [ProfileBand] (navy band, name left, headshot slot right) and the counts under
 * it, so the real header lands in place instead of replacing a spinner. Only the facts we don't
 * have yet — the counts and the action row — breathe as placeholders.
 */
@Composable
private fun ProfileLoadingHeader(preview: ProfilePreview) {
    val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "loadPulse")
    val a by pulse.animateFloat(
        initialValue = 0.45f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            tween(700, easing = FastOutSlowInEasing),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "loadAlpha",
    )
    @Composable
    fun Bar(w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp) = Box(
        Modifier.width(w).height(h).graphicsLayer { alpha = a }
            .clip(RoundedCornerShape(6.dp)).background(Track),
    )

    // The same navy band as the loaded profile (ProfileBand), so the real one lands in place:
    // the name we already know, a breathing slot where the headshot will stand.
    val words = preview.name.trim().ifBlank { "Player" }.split(Regex("\\s+"))
    val first = if (words.size > 1) words.first() else null
    val last = (if (words.size > 1) words.drop(1) else words).joinToString(" ").uppercase()
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().background(ProfileBandColor), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 22.dp)) {
                if (first != null) Text(first, color = Color.White.copy(alpha = 0.9f), fontSize = 19.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(
                    last, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold,
                    lineHeight = 30.sp, letterSpacing = 0.2.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                Box(Modifier.width(150.dp).height(10.dp).graphicsLayer { alpha = a * 0.5f }.clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.3f)))
            }
            Box(
                Modifier.padding(end = 14.dp, top = 12.dp).width(132.dp).height(152.dp)
                    .graphicsLayer { alpha = a }
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(Color.White.copy(alpha = 0.10f)),
            )
        }
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(Modifier.fillMaxWidth()) {
                repeat(3) {
                    Column(Modifier.weight(1f).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Bar(26.dp, 22.dp)
                        Spacer(Modifier.height(6.dp))
                        Bar(46.dp, 8.dp)
                    }
                }
            }
            val sub = listOfNotNull(
                preview.handle?.takeIf { it.isNotBlank() }?.let { "@$it" },
                preview.place?.takeIf { it.isNotBlank() },
            ).joinToString("  ·  ")
            if (sub.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(sub, color = Text2, fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp)
            }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth().height(46.dp).graphicsLayer { alpha = a }
                    .clip(RoundedCornerShape(12.dp)).background(Track),
            )
        }
    }
}

// ─────────────────────────────────────────────────────── Reputation chips ───────
@Composable
private fun ReputationChips(chips: List<RepChip>) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chips.forEach { c ->
            val (fg, bg) = if (c.green) Green to GreenTint else BlueBright to BlueTint
            Row(
                Modifier.clip(RoundedCornerShape(20.dp)).background(bg)
                    .border(1.dp, fg.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(c.icon, null, tint = fg, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(c.label, color = fg, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ─────────────────────────────────────────────────────── Stat row (REAL) ────────
@Composable
private fun StatRow(p: PlayerProfile) {
    // Cells come from the player's own sport. Falling back to cricket only when the
    // server is too old to send the block — this screen used to show every player
    // Runs and Wickets, so a footballer's career read "0 runs, 0 wickets" forever.
    val cells = careerCells(p)

    // No box, no border, no dividers. A bordered card of centred numbers separated by
    // hairlines is the single most generic thing on this screen — and the "Career"
    // heading already provides the grouping the box was doing. Left-aligned so the
    // numbers sit on the same optical margin as every heading down the page.
    //
    // Rank is deliberately NOT here any more: it is the whole point of the card
    // directly above, and showing it twice made neither instance feel like the answer.
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cells.forEach { stat ->
            StatCell("${AnimatedInt(stat.value)}", stat.label)
        }
    }
}

@Composable
private fun StatCell(value: String, label: String) {
    Column(horizontalAlignment = Alignment.Start) {
        // Ink, not green. Green had been doing five unrelated jobs on this screen —
        // completion ring, tier pill, every career number, both gradients — so it had
        // stopped meaning anything. It is reserved now for a good thing landing.
        Text(value, color = Text1, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(2.dp))
        Text(label.uppercase(), color = Text3, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
    }
}

// ─────────────────────────────────────────────── Stats tab feel pass ───────────
// 2026-11-12. The Stats tab read as a form: a rank with two stacked chips, a huge blue
// "0" over an empty bar, and grey squares with padlocks. Each card now has ONE drawn
// object that carries a real number (medal = rank, ring = level progress, badge rings =
// achievement progress), numbers count up from zero once, and every drawing answers a
// tap: the medal swings, the ring refills, a badge shines. Nothing here is invented:
// no medal past #3, no progress ring without a server "a/b" to draw.

/** Counts from 0 to [target] once, when first shown (AnimatedInt starts AT the target). */
@Composable
private fun countUp(target: Int, delayMs: Int = 0, durationMs: Int = 800): Int {
    val a = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(target) {
        a.animateTo(target.toFloat(), tween(durationMs, delayMillis = delayMs, easing = FastOutSlowInEasing))
    }
    return (a.value + 0.5f).toInt()
}

// ─────────────────────────────────────────────── District ranking (REAL) ────────
@Composable
private fun DistrictRankCard(p: PlayerProfile) {
    val view = androidx.compose.ui.platform.LocalView.current
    val rank = p.rankDistrict
    // Swing from a tilt into rest the first time; a tap knocks it again.
    val swing = remember { androidx.compose.animation.core.Animatable(-24f) }
    var knocks by remember { mutableStateOf(0) }
    LaunchedEffect(knocks) {
        if (knocks > 0) swing.snapTo(16f)
        swing.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.22f, stiffness = 55f))
    }

    Row(
        Modifier
            .fillMaxWidth()
            .premiumCardShadow(radius = 18.dp, ambient = 14.dp, contact = 2.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Surface)
            .pressable(haptic = Feel.TICK) { knocks++ }
            .padding(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("DISTRICT RANK", color = Text3, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(2.dp))
            if (rank != null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("#", color = BlueBright.copy(alpha = 0.55f), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(bottom = 5.dp))
                    Text("${countUp(rank, durationMs = 600)}", color = BlueBright, fontSize = 40.sp, lineHeight = 42.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp)
                }
            } else {
                Text("Unranked", color = Text3, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            }
            Text(
                p.district?.let { "in $it" } ?: "in your district",
                color = Text1, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            // The wider ranks, as a sentence, not two more boxes.
            val wider = buildList {
                p.rankState?.let { add("#$it in ${p.state ?: "state"}") }
                p.rankCountry?.let { add("#$it in India") }
            }
            if (wider.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    wider.forEachIndexed { i, w ->
                        if (i > 0) {
                            Box(Modifier.padding(horizontal = 8.dp).size(3.dp).clip(CircleShape).background(Stroke))
                        }
                        Text(w, color = Text2, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            } else if (rank == null) {
                Spacer(Modifier.height(4.dp))
                Text("Play a ranked match to get on the board.", color = Text3, fontSize = 12.sp)
            }
        }
        // A medal only for a podium place — past #3 there is nothing to hang.
        if (rank != null && rank in 1..3) {
            Spacer(Modifier.width(10.dp))
            RankMedal(
                rank = rank,
                modifier = Modifier.graphicsLayer {
                    rotationZ = swing.value
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                },
            )
        }
    }
}

/** A medal on a ribbon, metal by place. The number on it is the rank itself. */
@Composable
private fun RankMedal(rank: Int, modifier: Modifier = Modifier) {
    val (light, dark) = when (rank) {
        1 -> Color(0xFFF2CF6B) to Color(0xFFB8860B)
        2 -> Color(0xFFDDE3EA) to Color(0xFF8E99A8)
        else -> Color(0xFFEDB07F) to Color(0xFFA8642B)
    }
    Box(modifier.width(58.dp).height(78.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val r = 24.dp.toPx()
            val cy = size.height - r - 2.dp.toPx()
            // Ribbon: two tails meeting behind the disc.
            val tail = 13.dp.toPx()
            fun strip(x0: Float, x1: Float, c: Color) {
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(x0 - tail / 2, 0f); lineTo(x0 + tail / 2, 0f)
                    lineTo(x1 + tail / 2, cy - r * 0.4f); lineTo(x1 - tail / 2, cy - r * 0.4f); close()
                }
                drawPath(path, c)
            }
            strip(w * 0.22f, w * 0.40f, Blue)
            strip(w * 0.78f, w * 0.60f, BlueBright)
            // Disc: soft drop, metal body, darker rim, inner ring.
            drawCircle(Color.Black.copy(alpha = 0.10f), r, Offset(w / 2, cy + 2.dp.toPx()))
            drawCircle(
                Brush.linearGradient(listOf(light, dark), start = Offset(w / 2 - r, cy - r), end = Offset(w / 2 + r, cy + r)),
                r, Offset(w / 2, cy),
            )
            drawCircle(dark.copy(alpha = 0.55f), r, Offset(w / 2, cy), style = DrawStroke(1.5.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.55f), r * 0.74f, Offset(w / 2, cy), style = DrawStroke(1.dp.toPx()))
            // A highlight across the top-left, the way metal catches light.
            drawArc(
                Color.White.copy(alpha = 0.45f), startAngle = 200f, sweepAngle = 70f, useCenter = false,
                topLeft = Offset(w / 2 - r * 0.86f, cy - r * 0.86f), size = androidx.compose.ui.geometry.Size(r * 1.72f, r * 1.72f),
                style = DrawStroke(2.dp.toPx(), cap = StrokeCap.Round),
            )
        }
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp).size(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("$rank", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                style = androidx.compose.ui.text.TextStyle(
                    shadow = androidx.compose.ui.graphics.Shadow(dark.copy(alpha = 0.8f), Offset(0f, 1.5f), 2f),
                ))
        }
    }
}

// ─────────────────────────────────────────────────────────── XP card (REAL) ─────
@Composable
private fun XpCard(p: PlayerProfile) {
    // Level curve mirrors deriveExtras: one level per 250 ranked XP.
    val perLevel = 250
    val level = 1 + p.rankedXp / perLevel
    val into = p.rankedXp % perLevel
    val toNext = perLevel - into
    val pct = (into.toFloat() / perLevel).coerceIn(0f, 1f)

    // The ring fills once on entrance; a tap empties and refills it.
    val fill = remember { androidx.compose.animation.core.Animatable(0f) }
    var refills by remember { mutableStateOf(0) }
    LaunchedEffect(pct, refills) {
        if (refills > 0) fill.snapTo(0f)
        fill.animateTo(pct, tween(1000, delayMillis = if (refills == 0) 200 else 0, easing = FastOutSlowInEasing))
    }

    Row(
        Modifier
            .fillMaxWidth()
            .premiumCardShadow(radius = 18.dp, ambient = 14.dp, contact = 2.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Surface)
            .pressable(haptic = Feel.TICK) { refills++ }
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Level ring: the only drawing, and it is the progress to the next level.
        Box(Modifier.size(78.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val sw = 7.dp.toPx()
                val inset = sw / 2
                val arcSize = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw)
                drawArc(Color(0xFFEEF1F5), -90f, 360f, false, Offset(inset, inset), arcSize, style = DrawStroke(sw))
                // A dot even at 0%, so the ring reads as "starting here", not broken.
                val sweep = (360f * fill.value).coerceAtLeast(0.5f)
                drawArc(BlueBright, -90f, sweep, false, Offset(inset, inset), arcSize, style = DrawStroke(sw, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("LEVEL", color = Text3, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text("$level", color = Text1, fontSize = 24.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text("RANKED XP", color = Text3, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "%,d".format(countUp(p.rankedXp)),
                    color = Text1, fontSize = 30.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp,
                )
                if (p.monthRankedXp > 0) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "+${countUp(p.monthRankedXp, delayMs = 300)} this month",
                        color = Green, fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .padding(bottom = 5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(GreenTint)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    withStyle(androidx.compose.ui.text.SpanStyle(color = Text1, fontWeight = FontWeight.Bold)) { append("$toNext XP") }
                    append(" to Level ${level + 1}")
                },
                color = Text2, fontSize = 12.5.sp,
            )
            if (p.casualXp > 0) {
                Text("${"%,d".format(p.casualXp)} casual XP · not ranked", color = Text3, fontSize = 11.5.sp)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────── Achievements ───────
@Composable
private fun Achievements(items: List<Achievement>) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.forEachIndexed { i, a -> AchievementBadge(a, index = i) }
    }
}

/** "12/50" → 0.24; null when the server sent no fraction to draw. */
private fun progressFraction(progress: String?): Float? {
    val parts = progress?.split("/") ?: return null
    if (parts.size != 2) return null
    val have = parts[0].trim().toFloatOrNull() ?: return null
    val need = parts[1].trim().toFloatOrNull()?.takeIf { it > 0f } ?: return null
    return (have / need).coerceIn(0f, 1f)
}

@Composable
private fun AchievementBadge(item: Achievement, index: Int = 0) {
    val locked = !item.unlocked
    val tint = com.haraan.app.ui.badges.tierInk(item.tierKey)

    // Earned badges catch the light once, in turn; a tap catches it again.
    val shine = remember { androidx.compose.animation.core.Animatable(0f) }
    var taps by remember { mutableStateOf(0) }
    LaunchedEffect(taps) {
        if (locked) return@LaunchedEffect
        shine.snapTo(0f)
        shine.animateTo(1f, tween(900, delayMillis = if (taps == 0) 300 + index * 140 else 0, easing = FastOutSlowInEasing))
    }

    Column(
        Modifier
            .width(82.dp)
            .clip(RoundedCornerShape(14.dp))
            .pressable(haptic = if (locked) Feel.TICK else Feel.SELECT) { taps++ }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The cast-metal medal; one still to be earned is struck in grey with a lock.
        com.haraan.app.ui.badges.BadgeMedal(
            tier = item.tierKey, icon = item.iconKey, size = 70.dp, unlocked = !locked,
            modifier = Modifier.graphicsLayer { val s = 1f + 0.06f * kotlin.math.sin(shine.value * Math.PI.toFloat()); scaleX = s; scaleY = s },
        )
        Spacer(Modifier.height(7.dp))
        Text(
            item.label,
            color = if (locked) Text2 else Text1,
            fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 2, textAlign = TextAlign.Center, lineHeight = 13.sp,
        )
        // Locked: how far ("0/50"); earned: the metal.
        val metal = com.haraan.app.ui.badges.tierLabel(item.tierKey)
        val sub = if (locked) item.progress ?: metal else metal
        Text(
            sub,
            color = if (locked) Text3 else tint,
            fontSize = 10.sp, fontWeight = FontWeight.Bold,
        )
    }
}

// ─────────────────────────────────────────────────────── Recent match (REAL) ────
@Composable
private fun RecentMatchRow(m: RecentMatch, onOpen: (() -> Unit)? = null) {
    val card = m.card
    // A player's own history was the poorest view of a match in the app: one line of
    // text and an XP number, for the same game the feed draws as a scorecard. It is
    // the feed's card now — the actual composable, not a copy of it — with the badges
    // and the XP this screen owns added underneath in the same box.
    if (card == null) {
        Box(if (onOpen != null) Modifier.pressable(haptic = Feel.SELECT) { onOpen() } else Modifier) {
            RecentMatchTextRow(m)
        }
        return
    }
    com.haraan.app.ui.main.MatchGroup {
        // The whole card opens the match - the same tap the feed's card answers to.
        Column(if (onOpen != null) Modifier.pressable(haptic = Feel.SELECT) { onOpen() } else Modifier) {
            com.haraan.app.ui.main.MatchLiveContent(
                modifier = Modifier.fillMaxWidth(),
                team1 = card.team1,
                team1Logo = card.team1Logo.ifBlank { card.team1Emblem },
                score1 = card.score1,
                overs1 = card.overs1,
                team2 = card.team2,
                team2Logo = card.team2Logo.ifBlank { card.team2Emblem },
                score2 = card.score2,
                overs2 = card.overs2,
                // The match's own result line, as the feed shows it ("Babu Bulls won · ended
                // early"). A bare "Completed" (or nothing) says no more than WON / RESULT.
                statusLine = when {
                    card.isLive -> "LIVE"
                    card.status.isNotBlank() && card.status.trim().lowercase() !in
                        setOf("completed", "finished", "live", "scheduled", "upcoming") -> card.status.trim()
                    m.won -> "WON"
                    else -> "RESULT"
                },
                statusSub = card.competition,
                sport = card.sport,
                isLive = card.isLive,
                venue = card.venue,
                district = card.district,
                locality = card.locality,
                battingTeam = card.battingTeam,
                cricketInnings = card.sport.equals("cricket", ignoreCase = true),
                // The star means "man of the match" here, which is the one thing on a
                // player's own history worth marking before anything else.
                isFeatured = m.mom,
                onClick = onOpen,
            )
            MatchBadgeFooter(m)
        }
    }
}

/**
 * What the profile knows about the match that the feed does not: how it was graded,
 * and what it paid. Sits inside the same card, below a hairline, so it reads as the
 * player's own footnote on the scoreboard rather than as a second row.
 */
@Composable
private fun MatchBadgeFooter(m: RecentMatch) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(Hairline))
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val typeLabel = m.matchType.uppercase()
        Pill(typeLabel, Text2, Bg)
        // A casual match carries matchType "casual" AND isRanked=false, which printed
        // "CASUAL  CASUAL" side by side on every one of them. The second chip only earns
        // its place when it says something the first didn't.
        val rankedLabel = if (m.isRanked) "RANKED" else "CASUAL"
        if (!rankedLabel.equals(typeLabel, ignoreCase = true)) {
            Spacer(Modifier.width(6.dp))
            val (tColor, tBg) = trustColors(m.trustLevel)
            Pill(rankedLabel, tColor, tBg)
        }
        if (m.won) { Spacer(Modifier.width(6.dp)); Pill("WON", Green, GreenTint) }
        if (m.mom) { Spacer(Modifier.width(6.dp)); Pill("MOM", Gold, GoldTint) }
        Spacer(Modifier.weight(1f))
        if (m.xpPending) {
            // The result is waiting on the captains (or the 72h window), so the XP is not in yet.
            Text("XP pending", color = Text3, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            return@Row
        }
        Text(
            "+${m.xp}",
            color = BlueBright,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
            // Lining figures, so a +9 and a +140 hang off the same right edge down the
            // list instead of each finding its own.
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

/**
 * One tournament the player hosts: its banner with the logo over the lower edge, then the
 * name, dates, place and format — the tournament page in miniature, so the tap is expected.
 */
@Composable
private fun TournamentRow(t: Tournament, onOpen: (() -> Unit)?) {
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (onOpen != null) Modifier.pressable(haptic = Feel.SELECT) { onOpen() } else Modifier)
            .premiumCardShadow(radius = 18.dp, ambient = 12.dp, contact = 2.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Surface),
    ) {
        Box(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(2.4f)
                    .background(Brush.linearGradient(listOf(Color(0xFF0F2A5C), Color(0xFF1D4ED8)))),
            ) {
                if (t.banner != null) {
                    HaraanImage(
                        model = ApiConfig.mediaUrl(t.banner),
                        contentDescription = "${t.name} banner",
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                    com.haraan.app.ui.tournaments.TournamentPhasePill(t.phase)
                }
            }
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = 14.dp, y = 26.dp)
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Surface)
                    .padding(2.5.dp)
                    .clip(CircleShape)
                    .background(BlueTint),
                contentAlignment = Alignment.Center,
            ) {
                if (t.logo != null) {
                    HaraanImage(
                        model = ApiConfig.mediaUrl(t.logo),
                        contentDescription = "${t.name} logo",
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(Icons.Filled.EmojiEvents, null, tint = BlueBright, modifier = Modifier.size(24.dp))
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 80.dp, end = 14.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Pill(t.sportLabel.uppercase(), BlueBright, BlueTint)
            Spacer(Modifier.width(6.dp))
            Pill(t.formatShort.uppercase(), Text2, Bg)
        }
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 14.dp)) {
            Text(
                t.name,
                color = Text1,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                listOf(
                    com.haraan.app.ui.tournaments.tournamentDateRange(t.startDate, t.endDate),
                    t.city,
                    t.teamsCount?.let { if (t.entryNoun == "team") "$it teams" else "$it entries" },
                ).filterNotNull().joinToString("  ·  "),
                color = Text2,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}

/** The host's "new tournament" affordance above their list — a tool, so self-width. */
@Composable
private fun HostTournamentButton(onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp)) {
        Row(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .pressable(haptic = Feel.SELECT) { onClick() }
                .background(BlueBright)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.EmojiEvents, null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("Host a tournament", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** The host's empty Tournaments tab: say what lands here, and offer the way to make one. */
@Composable
private fun HostTournamentCard(onCreateTournament: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .premiumCardShadow(radius = 20.dp, ambient = 16.dp, contact = 2.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Surface)
            .padding(20.dp),
    ) {
        Text("Host a tournament", color = Text1, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Give it a banner and logo, set the dates and format, and add the organiser's " +
                "number so teams can call to enter. It lives here once it's created.",
            color = Text2, fontSize = 14.sp, lineHeight = 20.sp,
        )
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(BlueBright)
                .pressable(haptic = Feel.SELECT) { onCreateTournament() }
                .padding(vertical = 13.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Host a tournament", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** The old text row, kept for a server that cannot describe the scoreboard yet. */
@Composable
private fun RecentMatchTextRow(m: RecentMatch) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Surface)
            .border(1.dp, Hairline, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                m.title,
                color = Text1,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val typeLabel = m.matchType.uppercase()
                Pill(typeLabel, Text2, Bg)
                val rankedLabel = if (m.isRanked) "RANKED" else "CASUAL"
                if (!rankedLabel.equals(typeLabel, ignoreCase = true)) {
                    Spacer(Modifier.width(6.dp))
                    val (tColor, tBg) = trustColors(m.trustLevel)
                    Pill(rankedLabel, tColor, tBg)
                }
                if (m.won) { Spacer(Modifier.width(6.dp)); Pill("WON", Green, GreenTint) }
                if (m.mom) { Spacer(Modifier.width(6.dp)); Pill("MOM", Gold, GoldTint) }
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            "+${m.xp}",
            color = BlueBright,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

// ─────────────────────────────────────────────────────────── Shared bits ────────
@Composable
private fun TopBar(
    title: String,
    leadingIcon: ImageVector,
    onLeading: () -> Unit,
    /** Draws the blue tick right after the title — same badge the hero shows. */
    verified: Boolean = false,
    /** Opens the overflow. Null draws no button at all, rather than a dead one. */
    onMore: (() -> Unit)? = null,
    /** Feed mute state for the bell: true = muted, false = on, null = no bell. */
    feedMuted: Boolean? = null,
    onBell: () -> Unit = {},
    /** White icons and title for the navy profile head; the light screens keep dark ink. */
    onDark: Boolean = false,
) {
    // One button language for the whole bar: back, bell and ⋯ are the SAME 40dp frosted
    // circle with a 20dp icon. They used to be three different things (a 36dp white disc
    // with an 18dp arrow, then two bare icons at 22 and 20) and the bar looked assembled
    // from parts.
    Row(
        Modifier
            .fillMaxWidth()
            .height(60.dp)
            // Transparent: it sits on the profile's sky band.
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarButton(onClick = onLeading, onDark = onDark) {
            Icon(leadingIcon, "Back", tint = if (onDark) Color.White else Text1, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        // Title + tick live in ONE weighted slot that fills the middle, so the buttons on
        // the right always sit on the edge whatever the title's length.
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (title.isNotBlank()) Text(
                title,
                color = if (onDark) Color.White else Text1,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (verified && title.isNotBlank()) {
                Spacer(Modifier.width(5.dp))
                Icon(Icons.Default.Verified, "Verified", tint = if (onDark) Color(0xFF6FA8FF) else BlueBright, modifier = Modifier.size(16.dp))
            }
        }
        if (feedMuted != null) {
            Spacer(Modifier.width(8.dp))
            BarButton(onClick = onBell, onDark = onDark) {
                Icon(
                    if (feedMuted) Icons.Outlined.NotificationsOff else Icons.Outlined.NotificationsNone,
                    contentDescription = if (feedMuted) "Show their posts in my feed" else "Stop seeing their posts",
                    tint = if (onDark) (if (feedMuted) Color.White.copy(alpha = 0.6f) else Color.White) else (if (feedMuted) Text3 else Text1),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (onMore != null) {
            Spacer(Modifier.width(8.dp))
            BarButton(onClick = onMore, onDark = onDark) {
                Icon(Icons.Default.MoreVert, "More options", tint = if (onDark) Color.White else Text1, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** The profile bar's one button shape: a 40dp frosted circle. */
@Composable
private fun BarButton(onClick: () -> Unit, onDark: Boolean = false, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (onDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.78f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun CenterBox(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun SectionTitle(title: String, trailing: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Text1, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Text(trailing, color = Text3, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun Pill(text: String, color: Color, bg: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(text, color = color, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp)
    }
}

@Composable
private fun StatMini(label: String, value: String) {
    Column(horizontalAlignment = Alignment.End) {
        Text(value, color = Text1, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Text3, fontSize = 11.sp)
    }
}

private fun trustColors(trust: String): Pair<Color, Color> = when (trust) {
    "verified" -> Green to GreenTint
    "high" -> Green to GreenTint
    "medium" -> Gold to GoldTint
    else -> Text3 to Bg
}

// ─────────────────────────────────────────────── Edit name + bio ─────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditProfileSheet(
    currentName: String,
    currentBio: String?,
    onDismiss: () -> Unit,
    onSave: suspend (name: String, bio: String?) -> Boolean,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(currentName) }
    var bio by remember { mutableStateOf(currentBio ?: "") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Surface) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(20.dp)) {
            Text("Edit profile", color = Text1, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))

            Text("Name", color = Text2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 40) name = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                enabled = !saving,
            )

            Spacer(Modifier.height(14.dp))
            Text("Bio", color = Text2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = bio,
                onValueChange = { if (it.length <= 160) bio = it },
                placeholder = { Text("Add a short bio…", color = Text3) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                shape = RoundedCornerShape(12.dp),
                enabled = !saving,
            )
            Text("${bio.length}/160", color = Text3, fontSize = 11.sp, modifier = Modifier.align(Alignment.End).padding(top = 4.dp))

            error?.let { Spacer(Modifier.height(6.dp)); Text(it, color = HaraanColors.Danger, fontSize = 13.sp) }

            Spacer(Modifier.height(18.dp))
            val canSave = name.isNotBlank() && !saving
            Box(
                Modifier
                    .fillMaxWidth()
                    .pressable(enabled = canSave) {
                        saving = true
                        error = null
                        scope.launch {
                            val ok = onSave(name.trim(), bio.trim().ifBlank { null })
                            saving = false
                            if (!ok) error = "Couldn't save. Check your connection and try again."
                        }
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (canSave) BlueBright else Color(0xFFCBD2DC))
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (saving) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Text("Save", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

// ─────────────────────────────────────────────── Shareable player card ───────────
/** The public profile page — any phone camera opens it; Haraan's own scanner opens the profile in-app. */
internal fun profileShareUrl(playerId: String): String = "https://haraan.app/player/$playerId"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareCardSheet(p: PlayerProfile, e: PlayerExtras, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val graphicsLayer = rememberGraphicsLayer()
    var sharing by remember { mutableStateOf(false) }
    val url = profileShareUrl(p.playerId)
    val shareText = buildString {
        append("${p.name.ifBlank { "My" }} on Haraan")
        p.username?.takeIf { it.isNotBlank() }?.let { append(" (@$it)") }
        append(" — see my profile and stats: ")
        append(url)
    }
    fun share(toPackage: String?) {
        if (sharing) return
        sharing = true
        scope.launch {
            val ok = runCatching { captureAndShare(ctx, graphicsLayer, shareText, toPackage) }.isSuccess
            if (!ok && toPackage != null) {
                android.widget.Toast.makeText(ctx, "WhatsApp isn't installed — use Share.", android.widget.Toast.LENGTH_SHORT).show()
            }
            sharing = false
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Surface) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Share profile", color = Text1, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("Anyone can scan the code or open the link.", color = Text3, fontSize = 12.5.sp)
            Spacer(Modifier.height(16.dp))

            // Capture exactly what's drawn here into the graphics layer.
            Box(
                Modifier.drawWithContent {
                    graphicsLayer.record { this@drawWithContent.drawContent() }
                    drawLayer(graphicsLayer)
                }
            ) { ShareablePlayerCard(p, e, url) }

            Spacer(Modifier.height(18.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
                    .background(if (sharing) Color(0xFFBFC8D2) else BlueBright)
                    .clickable(enabled = !sharing) { share(null) }
                    .padding(vertical = 15.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Share, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (sharing) "Preparing…" else "Share", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ShareSecondaryButton("WhatsApp", Modifier.weight(1f)) { share("com.whatsapp") }
                ShareSecondaryButton("Copy link", Modifier.weight(1f)) {
                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(url))
                    android.widget.Toast.makeText(ctx, "Link copied", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

@Composable
private fun ShareSecondaryButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(13.dp))
            .border(1.dp, Color(0xFFD5DCE5), RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Text1, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * The card that gets rendered to an image: the profile band (name, sport line, avatar), the
 * lead numbers, and a big QR to the profile — so a screenshot in a group chat is enough.
 */
@Composable
private fun ShareablePlayerCard(p: PlayerProfile, e: PlayerExtras, url: String) {
    val words = p.name.trim().ifBlank { "Player" }.split(Regex("\\s+"))
    val first = if (words.size > 1) words.first() else null
    val last = (if (words.size > 1) words.drop(1) else words).joinToString(" ").uppercase()
    val sportKey = mainSportKey(p)
    val details = mainSportDetails(p, sportKey)
    val how = (if (sportKey == "cricket") details.firstOrNull { it.first == "Role" } else details.firstOrNull())?.second
    val line = listOfNotNull(sportName(sportKey), how, cricketStyleLine(p, sportKey)).joinToString("  ·  ")
    val picture = avatarModel(p.playerAvatar) ?: avatarModel(p.avatar)

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(ProfileBandColor)) {
        // Band: name on the left, the headshot standing on the band's bottom edge on the right.
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 18.dp, end = 14.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).padding(bottom = 16.dp)) {
                Image(
                    painter = painterResource(id = R.drawable.haraan_logo_white),
                    contentDescription = "Haraan",
                    modifier = Modifier.height(14.dp),
                )
                Spacer(Modifier.height(14.dp))
                if (first != null) Text(first, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(
                    last, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold,
                    lineHeight = 25.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (line.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(line, color = Color.White.copy(alpha = 0.78f), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "LVL ${e.level}  ·  ${e.tier}",
                    color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(50))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
            Box(
                Modifier.size(width = 104.dp, height = 120.dp)
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(Color.White.copy(alpha = 0.06f)),
                contentAlignment = Alignment.BottomCenter,
            ) {
                if (picture != null) {
                    AsyncImage(picture, "Photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.ic_default_player_avatar),
                        contentDescription = "Photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // The numbers, on a slightly lighter strip.
        Row(
            Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.07f)).padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            val lead = mainSportRecord(p)?.headline?.take(3)
            if (!lead.isNullOrEmpty()) {
                lead.forEach { f -> ShareStat(f.label.uppercase(), f.value) }
            } else {
                ShareStat("RUNS", "${p.careerRuns}")
                ShareStat("WICKETS", "${p.careerWickets}")
            }
            ShareStat("RANK", p.rankDistrict?.let { "#$it" } ?: "—")
        }

        // QR to the profile, Haraan H in the middle (QrImage encodes at ECC level H).
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(128.dp).clip(RoundedCornerShape(14.dp)).background(Color.White).padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                com.haraan.app.ui.components.QrImage(content = url, sizePx = 560, modifier = Modifier.fillMaxSize())
                Box(
                    Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)).background(Color.White).padding(4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.haraan_copy),
                        contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Scan to see my profile", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("Matches, stats and trophies on Haraan.", color = Color.White.copy(alpha = 0.72f), fontSize = 11.5.sp)
                Spacer(Modifier.height(10.dp))
                p.username?.takeIf { it.isNotBlank() }?.let {
                    Text("@$it", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    url.removePrefix("https://"), color = Color.White.copy(alpha = 0.6f), fontSize = 10.5.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ShareStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp)
    }
}

/** Render the captured layer to a PNG in cache and fire a share-image chooser. */
private suspend fun captureAndShare(
    context: android.content.Context,
    graphicsLayer: GraphicsLayer,
    text: String,
    toPackage: String? = null,
) {
    val bitmap = graphicsLayer.toImageBitmap().asAndroidBitmap()
    val dir = java.io.File(context.cacheDir, "shared").apply { mkdirs() }
    val file = java.io.File(dir, "player_card.png")
    java.io.FileOutputStream(file).use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(android.content.Intent.EXTRA_STREAM, uri)
        // The link rides along as the caption, so the chat gets a tappable profile link too.
        putExtra(android.content.Intent.EXTRA_TEXT, text)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    if (toPackage != null) {
        context.startActivity(send.setPackage(toPackage)) // throws if the app isn't installed
    } else {
        context.startActivity(android.content.Intent.createChooser(send, "Share profile"))
    }
}

/**
 * Your own photo tapped: look at it big, or put a new one up. A small sheet at the bottom,
 * the way Instagram asks — never a silent jump straight into the gallery.
 */
@Composable
private fun ProfilePhotoMenu(
    hasPhoto: Boolean,
    viewLabel: String = "View photo",
    onView: () -> Unit,
    onChange: () -> Unit,
    onMakeAvatar: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().pressable(haptic = null) { onDismiss() }, contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .background(Color.White)
                    .navigationBarsPadding()
                    .padding(vertical = 10.dp),
            ) {
                Box(
                    Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)
                        .size(width = 36.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFD9DEE7)),
                )
                @Composable
                fun Choice(label: String, onClick: () -> Unit) = Text(
                    label,
                    color = Text1, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.fillMaxWidth().pressable { onClick() }.padding(horizontal = 22.dp, vertical = 15.dp),
                )
                if (onMakeAvatar != null) Choice("Make your Haraan avatar", onMakeAvatar)
                if (hasPhoto) Choice(viewLabel, onView)
                Choice(if (hasPhoto) "Change profile photo" else "Add a profile photo", onChange)
            }
        }
    }
}

/**
 * For a player who set up their profile before avatars existed (or whose avatar /control
 * cleared): the same face-photo step as profile setup, in a bottom sheet.
 */
@Composable
private fun MakeAvatarSheet(problem: String?, onMade: (String) -> Unit, onQueued: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // Opens with why the last photo was turned down, if it was.
    var face by remember { mutableStateOf(FaceAvatarUi(error = problem)) }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { if (!face.making) onDismiss() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().pressable(haptic = null) { if (!face.making) onDismiss() }, contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .background(Color.White)
                    .pressable(haptic = null) { }
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Your player avatar", color = Text1, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(18.dp))
                FaceAvatarPicker(
                    ui = face,
                    onPicked = { uri ->
                        face = FaceAvatarUi(photo = uri, making = true)
                        scope.launch {
                            val token = TokenStore.getSignedInToken(ctx)
                            val jpeg = readFaceJpeg(ctx, uri)
                            face = when {
                                token == null -> FaceAvatarUi(error = "Please sign in again.")
                                jpeg == null -> FaceAvatarUi(error = "Couldn't read that photo. Try another one.")
                                else -> when (val r = ProfileRepository().makePlayerAvatar(token, jpeg, "image/jpeg", wait = false)) {
                                    is com.haraan.app.data.AvatarResult.Made -> {
                                        onMade(r.playerAvatar)
                                        face.copy(making = false, avatarUrl = r.playerAvatar)
                                    }
                                    is com.haraan.app.data.AvatarResult.Rejected -> FaceAvatarUi(error = r.message)
                                    is com.haraan.app.data.AvatarResult.Unavailable -> FaceAvatarUi(error = r.message.ifBlank { "Couldn't make your avatar just now. Try again in a minute." })
                                    is com.haraan.app.data.AvatarResult.Queued -> {
                                        onQueued()
                                        face.copy(making = false, queued = true, queuedNote = r.message)
                                    }
                                }
                            }
                        }
                    },
                )
                // Once the photo passes, the AI paints in the background (a push says when it
                // is ready) — the sheet no longer holds the player on a spinner for minutes.
                if (face.avatarUrl != null || face.queued) {
                    Spacer(Modifier.height(18.dp))
                    Text(
                        if (face.queued) "OK" else "Done",
                        color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(HaraanColors.EventsBlue)
                            .pressable { onDismiss() }.padding(vertical = 13.dp),
                    )
                }
            }
        }
    }
}

/**
 * Someone's profile photo, full screen on black, like tapping a photo on Instagram. Pinch to
 * zoom and drag while zoomed; a tap or Back closes it.
 */
@Composable
private fun ProfilePhotoViewer(photo: String, name: String, onClose: () -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        var scale by remember { mutableStateOf(1f) }
        var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        offset = if (scale == 1f) androidx.compose.ui.geometry.Offset.Zero else offset + pan
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onClose() },
                        // Double tap: in to 2.5x, or back out.
                        onDoubleTap = {
                            if (scale > 1f) { scale = 1f; offset = androidx.compose.ui.geometry.Offset.Zero } else scale = 2.5f
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                // Google sign-in pictures are stored small; full screen asks Google for a
                // sharp copy of the same picture.
                model = remember(photo) {
                    if ("googleusercontent.com/" in photo) photo.replace(Regex("=s\\d+(-c)?$"), "") + "=s1200-c" else photo
                },
                contentDescription = "$name's photo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = scale; scaleY = scale
                        translationX = offset.x; translationY = offset.y
                    },
            )
            Text(
                name,
                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
            )
            Icon(
                Icons.Default.Close, "Close",
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(8.dp)
                    .size(44.dp)
                    .pressable { onClose() }
                    .padding(10.dp),
            )
        }
    }
}

/**
 * The picked image as a JPEG of at most 1080px on its long side, upright. Phone photos are
 * often over the server's 4 MB limit, and a profile photo never needs more than this.
 */
internal fun profileJpeg(context: android.content.Context, uri: Uri): ByteArray {
    val resolver = context.contentResolver
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1080) sample *= 2
    val raw = resolver.openInputStream(uri)?.use {
        android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: error("unreadable image")
    // Camera photos carry their rotation in EXIF; without this they upload sideways.
    val degrees = runCatching {
        resolver.openInputStream(uri)?.use {
            when (android.media.ExifInterface(it).getAttributeInt(
                android.media.ExifInterface.TAG_ORIENTATION,
                android.media.ExifInterface.ORIENTATION_NORMAL,
            )) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
    }.getOrDefault(0f)
    val long = maxOf(raw.width, raw.height).toFloat()
    val k = if (long > 1080f) 1080f / long else 1f
    val m = android.graphics.Matrix().apply { postScale(k, k); postRotate(degrees) }
    val out = android.graphics.Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
    return java.io.ByteArrayOutputStream().use { s ->
        out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, s)
        s.toByteArray()
    }
}

// Stable ids for the profile tabs. The tab row orders them for reading; these never move,
// so code that jumps to a tab (the figures row → Stats, the career card → Badges) stays right.
private const val TAB_MATCHES = 0
private const val TAB_TOURNAMENTS = 1
private const val TAB_STATS = 2
private const val TAB_ABOUT = 3
private const val TAB_INSIGHTS = 4
private const val TAB_TROPHIES = 5
private const val TAB_BADGES = 6
private const val TAB_MILESTONES = 7
private const val TAB_TEAMS = 8

package com.haraan.app.ui.profile

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.res.painterResource
import com.haraan.app.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.runtime.produceState
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
// Aliased: the file-private palette already owns the name `Stroke` (a Color).
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haraan.app.ui.components.AutoRefresh
import com.haraan.app.data.AccountInfo
import com.haraan.app.data.ApiConfig
import com.haraan.app.data.BookingLite
import com.haraan.app.data.PlayerProfile
import com.haraan.app.data.PrivacyRepository
import com.haraan.app.data.PrivacySettings
import com.haraan.app.data.ProfileRepository
import com.haraan.app.data.TokenStore
import com.haraan.app.data.VenueApiItem
import com.haraan.app.data.VenueRepository
import kotlinx.coroutines.launch
import com.haraan.app.ui.theme.HaraanColors

// ─── Palette: blue + green, light/business feel (file-private) ───────────────────
private val Bg        = HaraanColors.Background
private val Surface   = HaraanColors.Surface
private val Navy      = Color(0xFF07111F)
private val NavyMid   = Color(0xFF102B52)
private val Blue      = HaraanColors.GameHubDeep
private val BlueBright= HaraanColors.EventsBlue
private val Green     = HaraanColors.Success
private val GreenTint = HaraanColors.SuccessTint
private val BlueTint  = HaraanColors.AccentTint
private val Text1     = HaraanColors.TextPrimary
private val Text2     = HaraanColors.TextSecondary
private val Text3     = HaraanColors.TextMuted
private val Stroke    = HaraanColors.BorderLight
private val DangerBg  = Color(0xFFFEF2F2)
private val Danger    = Color(0xFFDC2626)

/**
 * Premium membership identity card surface.
 * Clean white luminous canvas with subtle Haraan blue radial aura, delicate
 * guilloché security arcs, and a refined border.
 */
private fun Modifier.identityCardSurface(edge: Color = Stroke): Modifier = this
    .clip(RoundedCornerShape(22.dp))
    .background(
        Brush.linearGradient(
            colors = listOf(Color(0xFFFFFFFF), Color(0xFFFAFCFF), Color(0xFFF4F7FB)),
            start = Offset(0f, 0f),
            end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
        )
    )
    .border(1.dp, edge, RoundedCornerShape(22.dp))
    .drawWithCache {
        val glow = Brush.radialGradient(
            colors = listOf(Color(0xFF2563EB).copy(alpha = 0.05f), Color.Transparent),
            center = Offset(size.width * 0.90f, size.height * 0.10f),
            radius = size.minDimension * 1.15f,
        )
        val origin = Offset(size.width * 1.08f, size.height * 1.32f)
        val arc = StrokeStyle(width = 1.dp.toPx())
        onDrawBehind {
            drawRect(glow)
            repeat(7) { i ->
                drawCircle(
                    color = Color(0xFF2563EB).copy(alpha = 0.038f - i * 0.0045f),
                    radius = size.height * (0.50f + i * 0.26f),
                    center = origin,
                    style = arc,
                )
            }
        }
    }

// One spacing scale instead of ad-hoc 14/18/24/28dp per item: air between
// groups, a tighter beat from a heading to the card it labels.
private val GroupGap = 24.dp
private val HeadingGap = 12.dp

private sealed interface AccountState {
    data object Loading : AccountState
    data class Error(val message: String) : AccountState

    /** Browsing after "Skip" — there is no session to load, so this is not an error. */
    data object Guest : AccountState

    /**
     * [player] is optional on purpose: the ActionBoard profile is a second endpoint,
     * and a user who has never played should still get a complete account screen.
     * Null simply means the Play lane invites instead of reporting.
     */
    data class Loaded(
        val account: AccountInfo,
        val bookings: List<BookingLite>,
        val player: PlayerProfile?,
    ) : AccountState
}

private val CANCELLED_STATUSES = setOf("CANCELLED", "REFUNDED", "FAILED")

/** Today as `yyyy-MM-dd`. SimpleDateFormat keeps this safe on minSdk 24 (no java.time). */
private fun todayIso(): String =
    java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())

private fun BookingLite.isCancelled(): Boolean = status.uppercase() in CANCELLED_STATUSES

/**
 * Upcoming vs past is a question about *time*, not payment. The old summary
 * counted CONFIRMED as "Active" and PENDING as "Upcoming", so a confirmed gig
 * that happened last month read as Active forever and Upcoming only ever counted
 * tickets you hadn't paid for. Dates are stored `yyyy-MM-dd…`, so a lexicographic
 * compare against today is both correct and cheap. A booking with no date is
 * treated as upcoming — better to over-show a live ticket than to bury it.
 */
private fun BookingLite.isPast(today: String): Boolean {
    val day = eventDate?.take(10)?.takeIf { it.length == 10 } ?: return false
    return day < today
}

/**
 * Bookings for the same event on the same day, collapsed into one entry. Seven
 * tickets to one concert is one row that says "7 tickets", not seven rows.
 */
private data class BookingGroup(val bookings: List<BookingLite>) {
    val head: BookingLite get() = bookings.first()
    val totalTickets: Int get() = bookings.sumOf { it.quantity }
    val isGrouped: Boolean get() = bookings.size > 1
}

private fun List<BookingLite>.grouped(): List<BookingGroup> =
    groupBy { Triple(it.type, it.eventTitle, it.eventDate?.take(10)) }
        .values.map { BookingGroup(it) }

/**
 * Unified Haraan account — shared by Events + GameHub. It reads as a membership
 * dashboard rather than a settings page: an identity hero carrying the member ID,
 * the two lanes the platform actually offers (Tickets and Play), a standing strip
 * of earned numbers, and a quiet utility list. The gamified cricket dashboard
 * itself lives in [PlayerProfileScreen].
 */
@Composable
fun AccountProfileScreen(
    onClose: () -> Unit,
    fetchAccount: suspend () -> AccountInfo,
    fetchBookings: suspend () -> List<BookingLite>,
    fetchPlayer: suspend () -> PlayerProfile?,
    onOpenPlayerProfile: () -> Unit,
    onOpenPass: (BookingLite) -> Unit,
    onOpenSupport: () -> Unit,
    /** "Book a venue slot" hands off here — booking lives on the venue page, not in a sheet. */
    onOpenVenue: (VenueApiItem) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    isGuest: Boolean = false,
) {
    var state by remember { mutableStateOf<AccountState>(AccountState.Loading) }
    var reloadKey by remember { mutableStateOf(0) }

    // Bookings is a full page, not a section: it owns its own header. Both it and
    // the venue sheet are hoisted above the account chrome so the page replaces the
    // "Account" bar instead of stacking a second header beneath it.
    var showBookings by remember { mutableStateOf(false) }
    var showVenueSheet by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    var showDevices by remember { mutableStateOf(false) }
    var legalSlug by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reloadKey, isGuest) {
        if (isGuest) {
            state = AccountState.Guest
            return@LaunchedEffect
        }
        state = AccountState.Loading
        state = try {
            val account = fetchAccount()
            val bookings = runCatching { fetchBookings() }.getOrDefault(emptyList())
            val player = runCatching { fetchPlayer() }.getOrNull()
            AccountState.Loaded(account, bookings, player)
        } catch (e: Exception) {
            AccountState.Error(e.message ?: "Unable to load account.")
        }
    }

    // Keep bookings current without a manual refresh: silently re-fetch on screen
    // re-focus / app foreground and every 30s while open. Unlike the reloadKey path
    // above this never flips back to Loading — on success it swaps in fresh data, on
    // failure it keeps what's on screen — so there's no spinner flash mid-view.
    AutoRefresh(intervalMs = 30_000L) {
        if (isGuest) return@AutoRefresh
        val account = runCatching { fetchAccount() }.getOrNull() ?: return@AutoRefresh
        val bookings = runCatching { fetchBookings() }.getOrDefault(emptyList())
        val player = runCatching { fetchPlayer() }.getOrNull()
        state = AccountState.Loaded(account, bookings, player)
    }

    if (showVenueSheet) {
        VenueBookingSheet(
            onDismiss = { showVenueSheet = false },
            onPickVenue = { v -> showVenueSheet = false; onOpenVenue(v) },
        )
    }

    // Each sub-page and sheet is a place the user navigated into, so Back has to
    // unwind it rather than fall through to the Activity (which closed the app).
    // Innermost first: the venue sheet sits ON TOP of bookings, so while it is open
    // Back must close only the sheet — hence the `!showVenueSheet` guards below.
    com.haraan.app.ui.DismissOnBack(showVenueSheet) { showVenueSheet = false }
    com.haraan.app.ui.DismissOnBack(legalSlug != null) { legalSlug = null }
    com.haraan.app.ui.DismissOnBack(showPrivacy && !showVenueSheet) { showPrivacy = false }
    com.haraan.app.ui.DismissOnBack(showDevices) { showDevices = false }
    com.haraan.app.ui.DismissOnBack(showBookings && !showVenueSheet) { showBookings = false }
    // Nothing open → Back leaves the account screen entirely.
    com.haraan.app.ui.DismissOnBack(
        !showVenueSheet && !showPrivacy && !showDevices && !showBookings && legalSlug == null
    ) { onClose() }

    // Full pages, each carrying its own header — never nested inside the account's.
    legalSlug?.let { slug ->
        LegalScreen(slug = slug, onClose = { legalSlug = null }, modifier = modifier)
        return
    }

    if (showPrivacy) {
        PrivacySettingsScreen(onClose = { showPrivacy = false }, onSignOut = onSignOut, modifier = modifier)
        return
    }

    if (showDevices) {
        com.haraan.app.ui.devices.SignedInDevicesRoute(
            onClose = { showDevices = false },
            onSignedOutHere = { showDevices = false; onSignOut() },
            onOpenPlans = { com.haraan.app.data.membership.MembershipNav.open() },
        )
        return
    }

    val loaded = state as? AccountState.Loaded
    if (loaded != null && showBookings) {
        MyBookingsScreen(
            bookings = loaded.bookings,
            onClose = { showBookings = false },
            onOpenPass = onOpenPass,
            onBookVenue = { showVenueSheet = true },
            modifier = modifier,
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Bg)
    ) {
        Row(
            Modifier.fillMaxWidth().background(Surface).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(Color(0xFFF1F5F9)).clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.Close, "Close", tint = Text1, modifier = Modifier.size(18.dp)) }
            Spacer(Modifier.width(12.dp))
            Text("Account", color = Text1, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF1F5F9)))

        when (val s = state) {
            is AccountState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = BlueBright) }
            // Not signed in by choice, not a failure: an invitation, no "Retry".
            is AccountState.Guest -> Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("You're browsing as a guest", color = Text1, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Sign in to see your tickets, bookings and player profile.",
                        color = Text2,
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(10.dp)).background(BlueBright).clickable(onClick = onSignOut)
                            .padding(horizontal = 24.dp, vertical = 11.dp),
                    ) { Text("Sign in", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
            is AccountState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(s.message, color = Text2, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(10.dp)).background(BlueBright).clickable { reloadKey++ }
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    ) { Text("Retry", color = Color.White, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier.clickable(onClick = onSignOut).padding(horizontal = 20.dp, vertical = 10.dp),
                    ) { Text("Sign out", color = Danger, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                }
            }
            is AccountState.Loaded -> Content(
                account = s.account,
                bookings = s.bookings,
                player = s.player,
                onOpenBookings = { showBookings = true },
                onOpenPlayerProfile = onOpenPlayerProfile,
                onOpenPrivacy = { showPrivacy = true },
                onOpenDevices = { showDevices = true },
                onOpenLegal = { legalSlug = it },
                onOpenSupport = onOpenSupport,
                onSignOut = onSignOut,
                onReload = { reloadKey++ },
            )
        }
    }
}

@Composable
private fun Content(
    account: AccountInfo,
    bookings: List<BookingLite>,
    player: PlayerProfile?,
    onOpenBookings: () -> Unit,
    onOpenPlayerProfile: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenLegal: (String) -> Unit,
    onOpenSupport: () -> Unit,
    onSignOut: () -> Unit,
    onReload: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // The only thing "edit" does here: pick a photo and upload it as the profile avatar.
    var uploadingPhoto by remember { mutableStateOf(false) }
    val photoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        uploadingPhoto = true
        scope.launch {
            val ok = try {
                val token = TokenStore.getToken(context) ?: ""
                // A 1080px JPEG, not the camera original (several MB over mobile data).
                val jpeg = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    profileJpeg(context, uri)
                }
                ProfileRepository().uploadAvatar(token, jpeg, "image/jpeg"); true
            } catch (_: Exception) {
                false
            }
            uploadingPhoto = false
            if (ok) {
                Toast.makeText(context, "Photo updated.", Toast.LENGTH_SHORT).show()
                onReload()
            } else {
                Toast.makeText(context, "Couldn't upload photo. Try again.", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val editPhoto: () -> Unit = {
        photoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    val today = remember { todayIso() }
    val upcomingCount = bookings.filterNot { it.isCancelled() }.count { !it.isPast(today) }

    // The member's plan, read once for the passport card and the Membership row. It loads on its
    // own so a slow or failed call never holds up the account: until it answers (or if it never
    // does) both render exactly as they do for a regular member.
    val membership by produceState<com.haraan.app.data.membership.Membership?>(initialValue = null, account.playerId) {
        val token = TokenStore.getSignedInToken(context) ?: return@produceState
        value = runCatching { com.haraan.app.data.membership.MembershipRepository().membership(token) }.getOrNull()
    }
    val tier = com.haraan.app.ui.membership.MemberTier.identityOf(membership)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
    ) {
        // ── Identity hero — the one moment that dominates the screen ──
        item { IdentityHero(account, uploadingPhoto, onEditPhoto = editPhoto, tier = tier) }

        // ── The two lanes. This is the screen's whole proposition: one identity,
        // two things to do with it. Each lane owns its accent and its own number,
        // so neither repeats what the hero already said.
        item {
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // A lane never buries what the user has. With nothing upcoming we
                // still count the bookings they've made — the old screen's "7" badge
                // must not vanish just because those events have happened.
                LaneCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.ConfirmationNumber,
                    accent = BlueBright,
                    tint = BlueTint,
                    label = "Tickets",
                    subtitle = "Events & Passes",
                    value = when {
                        upcomingCount > 0 -> upcomingCount.toString()
                        bookings.isNotEmpty() -> bookings.size.toString()
                        else -> null
                    },
                    caption = when {
                        upcomingCount > 0 -> "upcoming"
                        bookings.isNotEmpty() -> "past bookings"
                        else -> "Book first event"
                    },
                    onClick = onOpenBookings,
                )
                LaneCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.SportsCricket,
                    accent = Color(0xFF1E3A8A),
                    tint = Color(0xFFEFF6FF),
                    label = "Play",
                    subtitle = "Pulse & GameHub",
                    value = player?.careerMatches?.takeIf { it > 0 }?.toString(),
                    caption = if (player != null && player.careerMatches > 0) "matches played" else "Join a match",
                    onClick = onOpenPlayerProfile,
                )
            }
        }

        // ── Standing — only earned numbers, and only once there are any. An
        // all-zero strip would be decoration; absence is the honest state.
        if (player != null && (player.rankedXp > 0 || player.careerMatches > 0)) {
            item { Spacer(Modifier.height(12.dp)); StandingStrip(player) }
        }

        item { Spacer(Modifier.height(GroupGap)); SectionTitle("Account Settings") }
        item {
            Spacer(Modifier.height(HeadingGap))
            SettingsCard {
                MembershipRow(membership)
                ThinDivider()
                SettingRow(
                    icon = Icons.Default.Shield,
                    title = "Privacy",
                    subtitle = "Profile visibility & discovery",
                    iconBg = Color(0xFFF8FAFC),
                    iconTint = Color(0xFF334155),
                    onClick = onOpenPrivacy,
                )
                ThinDivider()
                SettingRow(
                    icon = Icons.Default.PhoneAndroid,
                    title = "Signed-in devices",
                    subtitle = "Phones and browsers on your account",
                    iconBg = Color(0xFFF8FAFC),
                    iconTint = Color(0xFF334155),
                    onClick = onOpenDevices,
                )
                ThinDivider()
                SettingRow(
                    icon = Icons.Default.SupportAgent,
                    title = "Support",
                    subtitle = "Concierge, FAQs & chat",
                    iconBg = BlueTint,
                    iconTint = BlueBright,
                    onClick = onOpenSupport,
                )
            }
        }

        // Legal is its own group: these are documents you read, not settings you
        // change, and they're the two links an app store review looks for.
        item { Spacer(Modifier.height(GroupGap)); SectionTitle("Legal") }
        item {
            Spacer(Modifier.height(HeadingGap))
            SettingsCard {
                SettingRow(
                    icon = Icons.AutoMirrored.Filled.Article,
                    title = "Terms & Conditions",
                    subtitle = "User agreement & policies",
                    iconBg = Color(0xFFF8FAFC),
                    iconTint = Color(0xFF64748B),
                ) { onOpenLegal("terms") }
                ThinDivider()
                SettingRow(
                    icon = Icons.Default.PrivacyTip,
                    title = "Privacy Policy",
                    subtitle = "Data protection & standards",
                    iconBg = Color(0xFFF8FAFC),
                    iconTint = Color(0xFF64748B),
                ) { onOpenLegal("privacy") }
            }
        }

        // The destructive action gets its own container. It shouldn't share a card
        // edge with a help link.
        item {
            Spacer(Modifier.height(GroupGap))
            SignOutCard(account = account, onSignOut = onSignOut)
        }

        item {
            Spacer(Modifier.height(20.dp))
            Text(
                "Haraan v${com.haraan.app.BuildConfig.VERSION_NAME}",
                color = Text3,
                fontSize = 11.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ─────────────────────────────────────────────── Identity hero (card) ───────
@Composable
private fun IdentityHero(
    a: AccountInfo,
    uploadingPhoto: Boolean,
    onEditPhoto: () -> Unit,
    tier: com.haraan.app.ui.membership.MemberTier = com.haraan.app.ui.membership.MemberTier.REGULAR,
) {
    // Only a server-confirmed Pro or Hero badge changes this card; REGULAR keeps it exactly as is.
    val tierStyle = com.haraan.app.ui.membership.MemberTierStyles.of(tier)
    Column(
        Modifier
            .fillMaxWidth()
            .identityCardSurface(edge = tierStyle?.rim ?: Stroke)
            .padding(18.dp),
    ) {
        // Top credential header
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(BlueBright),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "HARAAN PASSPORT",
                    color = BlueBright,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                )
            }
            if (tierStyle != null) {
                com.haraan.app.ui.membership.MemberTierChip(
                    tier,
                    modifier = Modifier.clickable { com.haraan.app.data.membership.MembershipNav.open() },
                )
            } else Box(
                Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .background(Color(0xFFEFF6FF))
                    .border(1.dp, Color(0xFFDBEAFE), RoundedCornerShape(100.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    "OFFICIAL MEMBER",
                    color = Color(0xFF1E3A8A),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Avatar + Member details
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.BottomEnd) {
                Box(
                    Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF8FAFC))
                        .border(2.dp, tierStyle?.tint ?: Color(0xFFEFF6FF), CircleShape)
                        .border(1.dp, tierStyle?.rim ?: Stroke, CircleShape)
                        .clickable(onClick = onEditPhoto),
                    contentAlignment = Alignment.Center,
                ) {
                    val photo = avatarUrl(a.avatar)
                    when {
                        uploadingPhoto -> CircularProgressIndicator(color = BlueBright, modifier = Modifier.size(22.dp))
                        photo != null -> AsyncImage(
                            model = photo,
                            contentDescription = "Profile photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                        )
                        else -> Image(
                            painter = painterResource(id = R.drawable.ic_default_player_avatar),
                            contentDescription = "Profile photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                        )
                    }
                }
                // Camera edit badge with Haraan blue accent
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(BlueBright)
                        .border(2.dp, Color.White, CircleShape)
                        .clickable(onClick = onEditPhoto),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.PhotoCamera,
                        contentDescription = "Upload photo",
                        tint = Color.White,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    a.name.ifBlank { "Haraan Member" },
                    color = Text1,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                a.email?.takeIf { it.isNotBlank() }?.let { email ->
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Email, null, tint = Text3, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            email,
                            color = Text2,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val since = memberSinceYear(a.memberSince)?.let { "Member since $it" }
                val place = a.district?.takeIf { it.isNotBlank() }
                val subtitle = listOfNotNull(place, since).joinToString(" · ")
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        subtitle,
                        color = Text3,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Member ID Band
        a.playerId?.let { id ->
            Spacer(Modifier.height(14.dp))
            MemberIdBand(id)
        }
    }
}

@Composable
private fun MemberIdBand(id: String) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFF8FAFC))
            .border(1.dp, Stroke, RoundedCornerShape(14.dp))
            .clickable {
                clipboard.setText(AnnotatedString(id))
                Toast.makeText(context, "Member ID copied.", Toast.LENGTH_SHORT).show()
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "MEMBER ID",
                color = Text3,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                id,
                color = Text1,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.2.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
        Box(
            Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(BlueTint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.ContentCopy,
                contentDescription = "Copy member ID",
                tint = BlueBright,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

// ───────────────────────────────────────────────────────────── Lanes ────────────
/**
 * One identity, two ecosystem lanes. Quick action cards for Tickets (Events)
 * and Play (Pulse/GameHub).
 */
@Composable
private fun RowScope.LaneCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    accent: Color,
    tint: Color,
    label: String,
    subtitle: String,
    value: String?,
    caption: String,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(18.dp))
            .background(Surface)
            .border(1.dp, Stroke, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(15.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(tint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(19.dp))
            }
            Box(
                Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF8FAFC))
                    .border(1.dp, Color(0xFFF1F5F9), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    null,
                    tint = Text3,
                    modifier = Modifier.size(14.dp),
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Text(label, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(1.dp))
        Text(subtitle, color = Text3, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)

        Spacer(Modifier.weight(1f).height(10.dp))

        if (value != null) {
            Text(value, color = Text1, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(caption, color = Text2, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    caption,
                    color = accent,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ───────────────────────────────────────────────── Standing (earned stats) ──────
/** XP, district rank and trust — three numbers you can only get by playing. */
@Composable
private fun StandingStrip(p: PlayerProfile) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Surface)
            .border(1.dp, Stroke, RoundedCornerShape(16.dp))
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatCell(Modifier.weight(1f), Icons.AutoMirrored.Filled.TrendingUp, BlueBright, p.rankedXp.formatted(), "Match XP")
        StatDivider()
        StatCell(Modifier.weight(1f), Icons.Default.EmojiEvents, Green, p.rankDistrict?.let { "#$it" } ?: "—", "In district")
        StatDivider()
        StatCell(Modifier.weight(1f), Icons.Default.Shield, Text2, p.trustScore.toString(), "Trust")
    }
}

/** 1240 → "1,240". Big numbers should not be read digit by digit. */
private fun Int.formatted(): String = java.text.NumberFormat.getInstance(java.util.Locale.US).format(this)

@Composable
private fun StatCell(modifier: Modifier, icon: ImageVector, accent: Color, value: String, label: String) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(15.dp))
        Spacer(Modifier.height(6.dp))
        Text(value, color = Text1, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, color = Text3, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun StatDivider() {
    Box(Modifier.width(1.dp).height(30.dp).background(Stroke))
}

// ─────────────────────────────────────────────── Bookings summary ───────────────
/**
 * The three counters are also the filter. Buckets are time-based (and cancellation),
 * never payment status — see [BookingLite.isPast]. A null [selected] means nothing is
 * filtered (the profile's read-only glance); tapping a cell there opens the bookings
 * page instead.
 */
@Composable
private fun BookingsSummary(
    upcoming: Int,
    past: Int,
    cancelled: Int,
    selected: String?,
    onSelect: (String) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Surface)
            .border(1.dp, Stroke, RoundedCornerShape(16.dp))
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // With no filter applied, every cell reads at full strength; the underline
        // only appears once a cell is actually the active filter.
        val filtering = selected != null
        SummaryCell(Modifier.weight(1f), upcoming, "Upcoming", Green, !filtering || selected == "upcoming", filtering && selected == "upcoming") { onSelect("upcoming") }
        StatDivider()
        SummaryCell(Modifier.weight(1f), past, "Past", Text2, !filtering || selected == "past", filtering && selected == "past") { onSelect("past") }
        StatDivider()
        SummaryCell(Modifier.weight(1f), cancelled, "Cancelled", Danger, !filtering || selected == "cancelled", filtering && selected == "cancelled") { onSelect("cancelled") }
    }
}

@Composable
private fun SummaryCell(
    modifier: Modifier,
    value: Int,
    label: String,
    accent: Color,
    active: Boolean,
    indicator: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            value.toString(),
            color = if (active) accent else Text3,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            color = if (active) Text1 else Text3,
            fontSize = 11.5.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
        )
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .height(2.dp)
                .width(if (indicator) 22.dp else 0.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(if (indicator) accent else Color.Transparent),
        )
    }
}

/** Booking a venue is a different job from reviewing what you've booked. */
@Composable
private fun BookVenueButton(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Surface)
            .border(1.dp, Stroke, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.SportsCricket, null, tint = BlueBright, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text("Book a venue slot", color = BlueBright, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
    }
}

// ─────────────────────────────────────────────── Booking group ──────────────────
/**
 * One entry per event-day. A single booking is just a tappable row that opens its
 * pass; several bookings to the same event collapse into one row that expands to
 * reveal a pass per booking — each has its own QR, so they can't be merged.
 */
@Composable
private fun BookingGroupCard(group: BookingGroup, onOpenPass: (BookingLite) -> Unit) {
    var expanded by remember(group.head.id) { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Surface)
            .border(1.dp, Stroke, RoundedCornerShape(14.dp)),
    ) {
        BookingRow(
            b = group.head,
            ticketsOverride = if (group.isGrouped) group.totalTickets else null,
            trailing = if (group.isGrouped) "${group.bookings.size} passes" else null,
            onClick = { if (group.isGrouped) expanded = !expanded else onOpenPass(group.head) },
        )
        if (expanded) {
            group.bookings.forEach { b ->
                ThinDivider()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpenPass(b) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.ConfirmationNumber, null, tint = BlueBright, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${b.quantity} ticket${if (b.quantity == 1) "" else "s"}",
                            color = Text1, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        )
                        b.ticketCode?.takeIf { it.isNotBlank() }?.let {
                            Text(it.take(8), color = Text3, fontSize = 11.sp)
                        }
                    }
                    Text("View pass", color = BlueBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun EmptyLaneNote(title: String, sub: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Surface)
            .border(1.dp, Stroke, RoundedCornerShape(16.dp))
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(5.dp))
        Text(
            sub, color = Text3, fontSize = 12.5.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/** 44dp gradient icon container — gives the rows personality instead of flat Material chips. */
@Composable
private fun GradientIcon(icon: ImageVector) {
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFEAF1FE), Color(0xFFE7F7EE)))),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = BlueBright, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun BookingRow(
    b: BookingLite,
    ticketsOverride: Int? = null,
    trailing: String? = null,
    onClick: () -> Unit,
) {
    val isVenue = b.type == "venue"
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The real poster makes a row recognisable at a glance; the tinted icon
        // tile is the fallback when there's no creative.
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(if (isVenue) GreenTint else BlueTint),
            contentAlignment = Alignment.Center,
        ) {
            if (!b.imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = b.imageUrl,
                    contentDescription = b.eventTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(11.dp)),
                )
            } else {
                Icon(
                    if (isVenue) Icons.Default.SportsCricket else Icons.Default.ConfirmationNumber,
                    null, tint = if (isVenue) Green else BlueBright, modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(b.eventTitle, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(b.eventVenue, b.eventDate?.take(10)).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(meta, color = Text3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val tickets = ticketsOverride ?: b.quantity
            val line = if (isVenue) (b.slotLabel ?: "Venue slot") else "$tickets ticket${if (tickets == 1) "" else "s"}"
            Text(line, color = Text2, fontSize = 12.sp, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        if (trailing != null) {
            Text(trailing, color = Text3, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Text3, modifier = Modifier.size(18.dp))
        } else if (b.isCancelled()) {
            // Only alarm when there's something to alarm about; an upcoming ticket's
            // "CONFIRMED" pill was noise on every single row.
            StatusPill(b.status)
        } else {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Text3, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun StatusPill(status: String) {
    val (c, bg) = when (status.uppercase()) {
        "CONFIRMED" -> Green to GreenTint
        "CANCELLED" -> Danger to DangerBg
        else -> BlueBright to BlueTint
    }
    Box(
        Modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 8.dp, vertical = 4.dp),
    ) { Text(status.uppercase(), color = c, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
}

// ─────────────────────────────────────────────────────────── Settings ───────────
@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Surface)
            .border(1.dp, Stroke, RoundedCornerShape(18.dp)),
        content = content,
    )
}

@Composable
private fun SignOutCard(account: AccountInfo, onSignOut: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Surface)
            .border(1.dp, Stroke, RoundedCornerShape(18.dp))
            .clickable(onClick = onSignOut)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color(0xFFFEF2F2)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Logout,
                    contentDescription = null,
                    tint = Danger,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Sign out", color = Danger, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                val emailOrUser = account.email?.takeIf { it.isNotBlank() } ?: account.name.takeIf { it.isNotBlank() }
                if (emailOrUser != null) {
                    Spacer(Modifier.height(1.dp))
                    Text(
                        "Signed in as $emailOrUser",
                        color = Text3,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Text3.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Premium setting row with icon squircle, title, optional subtitle, and chevron.
 */
@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    iconBg: Color = Color(0xFFF8FAFC),
    iconTint: Color = Text2,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = iconTint, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) {
                Spacer(Modifier.height(1.dp))
                Text(subtitle, color = Text2, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Text3, modifier = Modifier.size(18.dp))
    }
}

/**
 * The member's plan, stated where they manage their account: the plan name, and the one line
 * that matters about it (renews / ends / payment failed). Loads on its own so a slow or failed
 * membership call never holds up the account screen — it simply reads "Membership" until then.
 */
@Composable
private fun MembershipRow(membership: com.haraan.app.data.membership.Membership?) {
    val m = membership
    val failed = m?.attention == "payment_failed"
    // A Pro or Hero plan shows its own mark in place of the generic icon, and its chip in the
    // tier's colours. Everyone else, and a paused plan, keeps the regular row.
    val tier = if (failed) com.haraan.app.ui.membership.MemberTier.REGULAR
        else com.haraan.app.ui.membership.MemberTier.identityOf(m)
    val tierStyle = com.haraan.app.ui.membership.MemberTierStyles.of(tier)

    Row(
        Modifier
            .fillMaxWidth()
            .clickable { com.haraan.app.data.membership.MembershipNav.open() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (tierStyle != null) {
            com.haraan.app.ui.membership.MemberMark(tier, 38.dp)
        } else Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (failed) DangerBg else BlueTint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.WorkspacePremium,
                null,
                tint = if (failed) Danger else BlueBright,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Membership", color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(1.dp))
            Text(
                if (m != null) com.haraan.app.ui.membership.MembershipFormat.statusLine(m) else "Manage plan & ecosystem perks",
                color = if (failed) Danger else Text2,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (m != null) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(tierStyle?.tint ?: if (m.plan.rank > 0) BlueTint else Color(0xFFEFF2F7))
                    .border(1.dp, tierStyle?.rim ?: if (m.plan.rank > 0) Color(0xFFDBEAFE) else Color(0xFFE2E8F0), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    m.plan.name,
                    color = tierStyle?.accent ?: if (m.plan.rank > 0) BlueBright else Text2,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Text3, modifier = Modifier.size(18.dp))
    }
}

// ──────────────────────────────────────────────────── Sub-pages (full screen) ───
/** Shared chrome for the account's child pages: a back arrow and a title. */
@Composable
private fun PageHeader(title: String, onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Surface)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(Color(0xFFF1F5F9)).clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Text1, modifier = Modifier.size(18.dp)) }
            Spacer(Modifier.width(12.dp))
            Text(title, color = Text1, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF1F5F9)))
    }
}

/**
 * Terms & Conditions / Privacy Policy, fetched from `/api/legal/{slug}` so an
 * admin can republish the wording without an app release.
 */
@Composable
private fun LegalScreen(slug: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    var doc by remember(slug) { mutableStateOf<com.haraan.app.data.LegalDocument?>(null) }
    var error by remember(slug) { mutableStateOf<String?>(null) }
    var attempt by remember(slug) { mutableStateOf(0) }

    LaunchedEffect(slug, attempt) {
        error = null
        doc = null
        runCatching { com.haraan.app.data.LegalRepository().fetch(slug) }
            .onSuccess { doc = it }
            .onFailure { error = it.message ?: "Couldn't load this document." }
    }

    // The title comes from the server, but the header must say something while the
    // fetch is in flight — so fall back to the slug's known name.
    val fallbackTitle = if (slug == "terms") "Terms & Conditions" else "Privacy Policy"

    Column(modifier.fillMaxSize().background(Bg)) {
        PageHeader(doc?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle, onClose)
        when {
            error != null -> Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error!!, color = Text2, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(10.dp)).background(BlueBright).clickable { attempt++ }
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    ) { Text("Retry", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
            doc == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = BlueBright) }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
                item {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Surface)
                            .border(1.dp, Stroke, RoundedCornerShape(18.dp)).padding(20.dp),
                    ) {
                        // Blank lines separate paragraphs; a short line ending in ":"
                        // is a heading. That's the whole format — enough structure for
                        // legal copy without shipping a markdown renderer.
                        doc!!.body.split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }.forEachIndexed { i, para ->
                            if (i > 0) Spacer(Modifier.height(14.dp))
                            val isHeading = para.endsWith(":") && para.length < 60 && !para.contains("\n")
                            Text(
                                para,
                                color = if (isHeading) Text1 else Text2,
                                fontSize = if (isHeading) 14.5.sp else 13.5.sp,
                                fontWeight = if (isHeading) FontWeight.Bold else FontWeight.Normal,
                                lineHeight = 21.sp,
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

/**
 * Account → Privacy. Each toggle writes immediately (there is no Save button), so
 * the switch flips optimistically and rolls back if the server refuses — a toggle
 * that lies about what the server stored is worse than a slow one.
 */
@Composable
private fun PrivacySettingsScreen(onClose: () -> Unit, onSignOut: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var settings by remember { mutableStateOf<PrivacySettings?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(attempt) {
        error = null
        settings = null
        val token = TokenStore.getToken(context) ?: ""
        runCatching { PrivacyRepository().fetch(token) }
            .onSuccess { settings = it }
            .onFailure { error = it.message ?: "Couldn't load your privacy settings." }
    }

    fun save(field: String, value: Boolean, apply: (PrivacySettings, Boolean) -> PrivacySettings) {
        val before = settings ?: return
        settings = apply(before, value)          // optimistic
        scope.launch {
            val token = TokenStore.getToken(context) ?: ""
            runCatching { PrivacyRepository().update(token, field, value) }
                .onSuccess { settings = it }     // trust the server's echo
                .onFailure {
                    settings = before            // roll back
                    Toast.makeText(context, "Couldn't save that. Try again.", Toast.LENGTH_SHORT).show()
                }
        }
    }

    Column(modifier.fillMaxSize().background(Bg)) {
        PageHeader("Privacy", onClose)
        when {
            error != null -> Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error!!, color = Text2, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(10.dp)).background(BlueBright).clickable { attempt++ }
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    ) { Text("Retry", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
            settings == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = BlueBright) }
            else -> {
                val s = settings!!
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
                    item {
                        Text(
                            "Haraan is a public leaderboard. These controls decide how much of your play other people can see.",
                            color = Text2, fontSize = 13.sp, lineHeight = 19.sp,
                        )
                        Spacer(Modifier.height(GroupGap))
                    }
                    item { SectionTitle("Your profile") }
                    item {
                        Spacer(Modifier.height(HeadingGap))
                        SettingsCard {
                            ToggleRow(
                                "Public profile",
                                "Anyone can open your player profile from a match or a leaderboard.",
                                s.publicProfile,
                            ) { save("publicProfile", it) { p, v -> p.copy(publicProfile = v) } }
                            ThinDivider()
                            ToggleRow(
                                "Show career stats",
                                "Your runs, wickets and matches appear on your profile.",
                                s.showStats,
                            ) { save("showStats", it) { p, v -> p.copy(showStats = v) } }
                            ThinDivider()
                            ToggleRow(
                                "Show my district",
                                "Your district and state are shown next to your name.",
                                s.showDistrict,
                            ) { save("showDistrict", it) { p, v -> p.copy(showDistrict = v) } }
                        }
                    }
                    item { Spacer(Modifier.height(GroupGap)); SectionTitle("Discovery") }
                    item {
                        Spacer(Modifier.height(HeadingGap))
                        SettingsCard {
                            ToggleRow(
                                "Findable in search",
                                "Other players can find you by name or Member ID to add you to a squad.",
                                s.discoverable,
                            ) { save("discoverable", it) { p, v -> p.copy(discoverable = v) } }
                        }
                    }
                    // Deletion sits at the FOOT of Privacy, behind everything else, because
                    // haraan.app/account/delete tells people to look for it here — Google
                    // fetches that page at review time, so the two must agree. It is also
                    // the correct place: it is the last and largest privacy control there is.
                    item { Spacer(Modifier.height(GroupGap)); SectionTitle("Delete account") }
                    item {
                        Spacer(Modifier.height(HeadingGap))
                        DeleteAccountSection(onSignOut = onSignOut)
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }
}

/**
 * Account → Privacy → Delete account. The in-app half of what Google Play requires;
 * haraan.app/account/delete is the twin for someone who has already uninstalled.
 *
 * The card states what goes and what stays BEFORE the button, because the honest answer
 * is not "everything": bookings and payments survive as financial records that have to be
 * kept, with nothing on them pointing at a person any more. A screen that says "delete
 * everything" and then keeps rows would be the kind of promise that fails a review — and
 * deserves to.
 */
@Composable
private fun DeleteAccountSection(onSignOut: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(DangerBg)
            .border(1.dp, Danger.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.WarningAmber, null, tint = Danger, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("This cannot be undone", color = Danger, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Deleting your account removes your name, email, phone, photo and player profile, " +
                "and takes you off every leaderboard and search. Your matches stay on record " +
                "without your name on them.",
            color = Text2, fontSize = 13.sp, lineHeight = 19.sp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Bookings and payments are kept — tax law requires it — but nothing on them points " +
                "at you any more. You will be signed out on every device.",
            color = Text3, fontSize = 12.sp, lineHeight = 18.sp,
        )
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Danger)
                .clickable { confirming = true }
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.DeleteForever, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
            Text("Delete my account", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
        }
    }

    if (confirming) {
        DeleteAccountDialog(onDismiss = { confirming = false }, onDeleted = onSignOut)
    }
}

/**
 * Type-to-confirm. A single red button is one mis-tap away from an irreversible act, so
 * the word has to be typed — the same bar the server sets by refusing a DELETE that does
 * not carry an explicit confirmation flag.
 */
@Composable
private fun DeleteAccountDialog(onDismiss: () -> Unit, onDeleted: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var typed by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val armed = typed.trim().equals("DELETE", ignoreCase = true) && !busy

    Dialog(onDismissRequest = { if (!busy) onDismiss() }) {
        Column(
            Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .padding(20.dp),
        ) {
            Text("Delete your account?", color = Text1, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                "This erases your profile and signs you out everywhere. It cannot be undone.",
                color = Text2, fontSize = 13.sp, lineHeight = 19.sp,
            )

            Spacer(Modifier.height(16.dp))
            Text("Type DELETE to confirm", color = Text3, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            ConfirmField(
                value = typed,
                onValueChange = { typed = it; error = null },
                placeholder = "DELETE",
                caps = true,
                enabled = !busy,
            )

            Spacer(Modifier.height(12.dp))
            Text("Why are you leaving? (optional)", color = Text3, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            ConfirmField(
                value = reason,
                onValueChange = { reason = it },
                placeholder = "Tell us if you like",
                caps = false,
                enabled = !busy,
            )

            error?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = Danger, fontSize = 12.5.sp, lineHeight = 18.sp)
            }

            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !busy) { onDismiss() }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Keep my account", color = Text2, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        // Stays visibly inert until the word is typed, rather than looking
                        // ready and then refusing.
                        .background(if (armed) Danger else Danger.copy(alpha = 0.35f))
                        .clickable(enabled = armed) {
                            busy = true
                            error = null
                            scope.launch {
                                val token = TokenStore.getToken(context) ?: ""
                                val outcome = com.haraan.app.data.AccountDeletionRepository()
                                    .delete(token, reason)
                                when (outcome) {
                                    is com.haraan.app.data.DeleteAccountOutcome.Deleted -> {
                                        // Forget every stored session on this device. The
                                        // switcher keeps its own roster beside the token, and
                                        // an entry left behind would offer a door into a row
                                        // that no longer belongs to anyone.
                                        com.haraan.app.data.AccountStore.active(context)?.let {
                                            com.haraan.app.data.RememberedAccounts.remove(context, it.playerId)
                                        }
                                        com.haraan.app.data.AccountStore.clearAll(context)
                                        Toast.makeText(
                                            context,
                                            "Your account has been deleted.",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                        onDismiss()
                                        onDeleted()
                                    }
                                    is com.haraan.app.data.DeleteAccountOutcome.Refused -> {
                                        busy = false
                                        error = outcome.message
                                    }
                                    is com.haraan.app.data.DeleteAccountOutcome.Failed -> {
                                        busy = false
                                        error = outcome.message
                                    }
                                }
                            }
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Text("Delete", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** A filled pill input — the app's input shape everywhere else, not a boxed form field. */
@Composable
private fun ConfirmField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    caps: Boolean,
    enabled: Boolean,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Bg)
            .border(1.dp, Stroke, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        if (value.isEmpty()) {
            Text(placeholder, color = Text3, fontSize = 14.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(
                color = Text1,
                fontSize = 14.sp,
                fontWeight = if (caps) FontWeight.Bold else FontWeight.Normal,
            ),
            keyboardOptions = KeyboardOptions(
                capitalization = if (caps) KeyboardCapitalization.Characters else KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(BlueBright),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** A switch row. The whole row is the target — a 32dp switch is a poor one. */
@Composable
private fun ToggleRow(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(3.dp))
            Text(description, color = Text3, fontSize = 12.sp, lineHeight = 17.sp)
        }
        Spacer(Modifier.width(14.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = BlueBright,
                checkedBorderColor = BlueBright,
            ),
        )
    }
}

/**
 * The one place bookings live. Reached from the Account list; the header calendar
 * icon lands here too. Kept in this file so it shares the profile's colour tokens
 * and the booking row/group composables rather than duplicating them.
 */
@Composable
private fun MyBookingsScreen(
    bookings: List<BookingLite>,
    onClose: () -> Unit,
    onOpenPass: (BookingLite) -> Unit,
    onBookVenue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = remember { todayIso() }
    val cancelled = bookings.filter { it.isCancelled() }
    val live = bookings.filterNot { it.isCancelled() }
    val upcoming = live.filterNot { it.isPast(today) }
    val past = live.filter { it.isPast(today) }

    // Land on whichever bucket actually has something in it, so a user whose
    // events have all happened doesn't open to an empty screen.
    var bucket by remember { mutableStateOf(if (upcoming.isEmpty() && past.isNotEmpty()) "past" else "upcoming") }

    val shown = when (bucket) {
        "past" -> past
        "cancelled" -> cancelled
        else -> upcoming
    }

    Column(modifier.fillMaxSize().background(Bg)) {
        PageHeader("My bookings", onClose)

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            item {
                BookingsSummary(
                    upcoming = upcoming.size,
                    past = past.size,
                    cancelled = cancelled.size,
                    selected = bucket,
                    onSelect = { bucket = it },
                )
            }

            if (shown.isNotEmpty()) {
                val groups = shown.grouped()
                item { Spacer(Modifier.height(12.dp)) }
                items(groups.size) { i ->
                    BookingGroupCard(groups[i], onOpenPass = onOpenPass)
                    Spacer(Modifier.height(8.dp))
                }
            } else {
                item {
                    Spacer(Modifier.height(12.dp))
                    when (bucket) {
                        "past" -> EmptyLaneNote("Nothing here yet", "Events and slots you've already attended will move here.")
                        "cancelled" -> EmptyLaneNote("No cancellations", "Bookings you cancel or that get refunded show up here.")
                        else -> EmptyLaneNote("Nothing coming up", "Book an event or a venue slot and your entry pass lands here.")
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)); BookVenueButton(onClick = onBookVenue) }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun ThinDivider() {
    Box(Modifier.fillMaxWidth().padding(start = 68.dp).height(1.dp).background(Color(0xFFF1F5F9)))
}

// ─────────────────────────────────────────────────────────── Shared ─────────────
@Composable
private fun SectionTitle(title: String, trailing: String? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = Text1, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Text(trailing, color = Text3, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/** Absolute avatar URL (backend may hand back a relative /storage path). */
private fun avatarUrl(raw: String?): String? = ApiConfig.mediaUrl(raw)

/** Pull the year out of an ISO-ish createdAt string ("2025-06-01T…" → "2025"). */
private fun memberSinceYear(raw: String?): String? {
    val s = raw?.trim().orEmpty()
    if (s.length < 4) return null
    val year = s.take(4)
    return year.takeIf { it.all(Char::isDigit) }
}

// ───────────────────────────────────────── Venue picker ───────
/**
 * "Book a venue slot" from the Tickets lane — a list of bookable venues that hands
 * the chosen one to the venue page.
 *
 * It used to book here as well: pick a date, pick a slot, confirm. That was a second
 * booking flow beside the venue page's, and it had fallen behind the product on all
 * three things that matter. It couldn't pick a court, so on a multi-court turf it
 * wrote a court-less booking that the conflict engine checks against nothing (two
 * people could hold the same 7 PM), and that the partner's day grid has no cell to
 * draw. It couldn't set a duration. And it answered every paid venue with "Payment
 * isn't supported for venue slots yet" — after the server had already reserved the
 * court, so a customer who tried left the slot held for fifteen minutes and walked
 * away with nothing.
 *
 * One booking flow, on the screen that owns it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VenueBookingSheet(onDismiss: () -> Unit, onPickVenue: (VenueApiItem) -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var venues by remember { mutableStateOf<List<VenueApiItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        venues = runCatching { VenueRepository().getVenues().filter { it.isBookable } }.getOrDefault(emptyList())
        loading = false
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Surface) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
            Text("Book a venue slot", color = Text1, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Text("Choose a venue — courts, timings and prices are on its page.", color = Text3, fontSize = 12.5.sp)
            Spacer(Modifier.height(16.dp))

            when {
                loading -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) {
                    CircularProgressIndicator(color = BlueBright)
                }
                venues.isEmpty() -> Text("No bookable venues right now.", color = Text3, fontSize = 13.sp)
                else -> venues.forEach { v ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .border(1.dp, Stroke, RoundedCornerShape(12.dp))
                            .clickable { onPickVenue(v) }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GradientIcon(Icons.Default.Place)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(v.name, color = Text1, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text("${v.category} · ${v.location}", color = Text3, fontSize = 12.sp, maxLines = 1)
                        }
                        Text("₹${v.price}", color = Text2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

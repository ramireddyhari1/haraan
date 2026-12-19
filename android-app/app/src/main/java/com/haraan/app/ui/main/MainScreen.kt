package com.haraan.app.ui.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.SportsFootball
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.SportsKabaddi
import androidx.compose.material.icons.filled.SportsVolleyball
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.SportsCricket
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Stadium
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Scoreboard
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Scoreboard
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.material.icons.outlined.SportsTennis
import androidx.compose.material.icons.outlined.SportsFootball
import androidx.compose.material.icons.filled.Stadium
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAddAlt1
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.ui.text.style.TextOverflow
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import com.haraan.app.ui.matches.tourTarget
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.haraan.app.EventDetail
import androidx.navigation3.runtime.NavKey
import com.haraan.app.data.DefaultDataRepository
import com.haraan.app.data.hasFinished
import com.haraan.app.data.isInPlay
import com.haraan.app.data.BookingRepository
import com.haraan.app.data.BookingResult
import com.haraan.app.data.TokenStore
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.haraan.app.theme.ThannaTheme
import com.haraan.app.theme.Poppins
import android.widget.Toast
import android.app.Activity
import androidx.core.view.WindowCompat
import com.haraan.app.ui.components.AutoRefresh
import com.haraan.app.ui.components.SectionHeader
import com.haraan.app.ui.theme.HaraanColors
import com.haraan.app.ui.theme.LocalSectionTheme
import com.haraan.app.ui.theme.ProvideSectionTheme
import com.haraan.app.ui.theme.SectionTheme
import com.haraan.app.ui.components.CampaignHeaderStrip
import com.haraan.app.ui.components.bleedHorizontal
import com.haraan.app.ui.theme.HaraanRadius
import com.haraan.app.ui.theme.premiumCardShadow
import com.haraan.app.ui.theme.overlapAbove
import com.haraan.app.ui.theme.HaraanSpacing
import com.haraan.app.ui.theme.HaraanTypography
import com.haraan.app.ui.components.HaraanSearchBar
import com.haraan.app.ui.components.HaraanSegmentedControl
import com.haraan.app.ui.components.HaraanEventCard
import com.haraan.app.ui.components.HaraanCategoryCard
import com.haraan.app.ui.components.HaraanButton
import com.haraan.app.ui.components.HaraanCard
import com.haraan.app.ui.components.HaraanImage
import com.haraan.app.ui.animations.pressScale
import com.haraan.app.ui.animations.haraanShimmer
import com.haraan.app.ui.pressable
import androidx.compose.material.icons.filled.ChatBubble

private val Maroon = Color(0xFF7A1D2A)
private val DeepMaroon = Color(0xFF4D1019)
private val Gold = Color(0xFFC79A2D)
private val Cream = Color(0xFFF9F1E8)
private val Saffron = Color(0xFFE78A2F)
private val SoftRose = Color(0xFFF2D9DE)
private val SoftBlue = Color(0xFFE4F1F8)
private val AccentBlue = Color(0xFF7FB8D8)

private val LightBackground = Color(0xFFF5F5F5)
private val LightCard = Color.White
private val LightPrimaryText = HaraanColors.TextPrimary
private val LightSecondaryText = HaraanColors.TextSecondary
private val LightMutedText = HaraanColors.TextMuted
private val LightDivider = HaraanColors.Hairline
private val LightAccentBlue = HaraanColors.EventsBlue
private val LightNavIndicator = HaraanColors.Field

// Premium Light/Hybrid Color Palette
private val Midnight = HaraanColors.Background        // Slate 50 background
private val MidnightAlt = HaraanColors.Field     // Slate 100 card backgrounds
private val CardTint = HaraanColors.Surface        // Card container color
private val CardStroke = HaraanColors.BorderLight      // Slate 200 borders
private val MIBlue = Color(0xFF0F62FE)
private val MIGreen = HaraanColors.EventsBlue
private val AccentWhite = HaraanColors.Surface
private val BorderGray = HaraanColors.BorderLight
private val TextMuted = HaraanColors.TextSecondary       // Slate 500 secondary text
private val UnifiedCornerRadius = 20.dp

// ─────────────────────────────────────────────────────────────────────────────
// Design tokens  — one place to change everything
// ─────────────────────────────────────────────────────────────────────────────
private object T {
    // Brand
    val Red = Color(0xFFE8315A)

    // Surfaces
    val BgPage  = Color(0xFFEBEBF0)   // slightly cooler than pure grey — less cheap
    val Surface = Color(0xFFFFFFFF)
    val Divider = Color(0xFFEBEBEF)

    // Type
    val Text1   = Color(0xFF0A0A0A)   // headings, names, scores
    val Text2   = Color(0xFF5A5A6A)   // secondary values (Avg number, HS number)
    val Text3   = Color(0xFF9A9AA8)   // muted  (meta, district, inn)
    val TextTab = Color(0xFFA0A0AE)   // inactive tabs

    // Podium bar tints  (bg + border per rank)
    val Bar1Bg  = Color(0xFFFFF8E6); val Bar1Bdr = Color(0xFFF0D58A)
    val Bar2Bg  = Color(0xFFF5F5F8); val Bar2Bdr = Color(0xFFDCDCE6)
    val Bar3Bg  = Color(0xFFFAF8F5); val Bar3Bdr = Color(0xFFE0D0B8)

    // Rank chip (bg + text per rank)
    val Chip1Bg = Color(0xFFEAB308); val Chip1Tx = Color(0xFF5A3F00)
    val Chip2Bg = Color(0xFFDCDCE6); val Chip2Tx = Color(0xFF3A3A52)
    val Chip3Bg = Color(0xFFE0D0B8); val Chip3Tx = Color(0xFF6E4820)

    // Avatar rings
    val Ring1 = Color(0xFFEAB308)
    val Ring2 = Color(0xFFC5C5D0)
    val Ring3 = Color(0xFFC8A878)
}


@Composable
fun MainScreen(
  onItemClick: (NavKey) -> Unit,
  modifier: Modifier = Modifier,
  viewModel: MainScreenViewModel = viewModel { MainScreenViewModel(DefaultDataRepository()) },
) {
  val context = LocalContext.current
  val loginState by viewModel.loginUiState.collectAsStateWithLifecycle()
  
  var cachedToken by remember { mutableStateOf<String?>(null) }
  var hasCheckedCache by remember { mutableStateOf(false) }
  // Incremented on every account switch to force a full rebuild of the signed-in shell.
  var sessionEpoch by remember { mutableStateOf(0) }

  LaunchedEffect(Unit) {
    cachedToken = com.haraan.app.data.TokenStore.getToken(context)
    hasCheckedCache = true
  }

  if (!hasCheckedCache) {
    Box(
      modifier = modifier.fillMaxSize().background(Midnight),
      contentAlignment = Alignment.Center
    ) {
      androidx.compose.material3.CircularProgressIndicator(color = MIBlue)
    }
    return
  }

  val isUserLoggedIn = !cachedToken.isNullOrBlank() || loginState.stage == LoginStage.Success || !loginState.token.isNullOrBlank()

  if (isUserLoggedIn) {
    val activeToken = cachedToken ?: loginState.token ?: ""
    // Rebuilt from scratch whenever the active account changes. The container holds a
    // large amount of per-session state in `remember` (feeds, profiles, chat threads,
    // gate results); keying it means a switch discards all of it at once rather than
    // relying on every screen to notice the account moved.
    val logoutLocally: () -> Unit = {
      com.haraan.app.data.TokenStore.saveToken(context, "")
      cachedToken = null
      viewModel.onPhoneChanged("")
      viewModel.onOtpChanged("")
    }
    val reloadSession: () -> Unit = {
      // Re-read rather than trusting a passed-in value: AccountStore is the thing
      // that just wrote the active slot, so it is the authority on what it now holds.
      cachedToken = com.haraan.app.data.TokenStore.getToken(context)
      sessionEpoch++
    }
    // One-tap "Continue as …" after sign-out: give this session a key the sign-in screen can
    // use later. Once per session (keyed by its hash), so app starts cost nothing.
    androidx.compose.runtime.LaunchedEffect(activeToken) {
      val session = activeToken
      if (!com.haraan.app.data.TokenStore.isSignedIn(session)) return@LaunchedEffect
      if (com.haraan.app.data.RememberedAccounts.hasKeyFor(context, session)) return@LaunchedEffect
      val profile = runCatching { com.haraan.app.data.ProfileRepository().fetchMe(session) }.getOrNull() ?: return@LaunchedEffect
      val key = com.haraan.app.data.HaraanAuthRepository().rememberThisPhone(session) ?: return@LaunchedEffect
      // The session may have changed while we were asking.
      if (com.haraan.app.data.TokenStore.getToken(context) != session) return@LaunchedEffect
      com.haraan.app.data.RememberedAccounts.upsert(
        context,
        com.haraan.app.data.RememberedAccount(
          playerId = profile.playerId,
          name = profile.name,
          username = profile.username,
          avatar = profile.avatar,
          quickToken = key,
          sessionHash = com.haraan.app.data.RememberedAccounts.hashOf(session),
          lastUsedAt = System.currentTimeMillis(),
        ),
      )
    }
    androidx.compose.runtime.key(sessionEpoch) {
      // The plan's device limit (Free 1, Pro 1, Hero 3): a phone past it sees the device
      // chooser instead of the shell; one signed out from elsewhere drops this account.
      com.haraan.app.ui.devices.DeviceGate(
        token = activeToken,
        onSessionEnded = { message ->
          android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
          val active = com.haraan.app.data.AccountStore.active(context)
          val next = active?.let { com.haraan.app.data.AccountStore.remove(context, it.playerId) }
          if (next != null) reloadSession() else logoutLocally()
        },
        onTokenReplaced = { reloadSession() },
      ) {
        MainAppContainer(
          token = activeToken,
          onItemClick = onItemClick,
          onLogout = logoutLocally,
          onSessionChanged = reloadSession,
        )
      }
    }
  } else {
    com.haraan.app.ui.LoginRoute(
      onSkipClick = {
        com.haraan.app.data.TokenStore.saveToken(context, com.haraan.app.data.TokenStore.GUEST_TOKEN)
        cachedToken = com.haraan.app.data.TokenStore.GUEST_TOKEN
      },
      onLoginSuccess = { token ->
        com.haraan.app.data.TokenStore.saveToken(context, token)
        cachedToken = token
        // Register this device for push now that there's a real session.
        com.haraan.app.push.PushRegistrar.syncToken(context)
      },
      modifier = Modifier.fillMaxSize()
    )
  }
}

private data class MatchRow(
  val teamA: String,
  val scoreA: String,
  val oversA: String,
  val teamB: String,
  val scoreB: String,
  val oversB: String,
  val resultTitle: String,
  val resultSubtitle: String
)



@Composable
private fun MatchCard(match: MatchRow) {
  Card(
    modifier = Modifier
      .fillMaxWidth()
      .height(IntrinsicSize.Min),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = Color(0xFF0E161D)),
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.04f))
  ) {
    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
      // Left teams column
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier = Modifier
              .size(28.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(Color(0xFF0B1220)),
            contentAlignment = Alignment.Center
          ) {
            Text(text = match.teamA.take(1), color = Color(0xFF9BE7FF), fontWeight = FontWeight.Bold)
          }
          Spacer(modifier = Modifier.width(8.dp))
          Text(text = match.teamA, color = Color.White, fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.weight(1f))
          if (match.scoreA.isNotEmpty()) {
            Text(text = match.scoreA, color = Color.White, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = match.oversA, color = Color(0xFF94A3B8), fontSize = 12.sp)
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier = Modifier
              .size(28.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(Color(0xFF0B1220)),
            contentAlignment = Alignment.Center
          ) {
            Text(text = match.teamB.take(1), color = Color(0xFFFFC2D0), fontWeight = FontWeight.Bold)
          }
          Spacer(modifier = Modifier.width(8.dp))
          Text(text = match.teamB, color = Color.White, fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.weight(1f))
          if (match.scoreB.isNotEmpty()) {
            Text(text = match.scoreB, color = Color.White, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = match.oversB, color = Color(0xFF94A3B8), fontSize = 12.sp)
          }
        }
      }

      // Divider
      Box(modifier = Modifier.width(1.dp).height(48.dp).background(Color.White.copy(alpha = 0.03f)))
      Spacer(modifier = Modifier.width(12.dp))

      // Right result area
      Column(horizontalAlignment = Alignment.End) {
        Text(text = match.resultTitle, color = Color(0xFFFF7A9A), fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = match.resultSubtitle, color = Color(0xFF94A3B8))
      }
    }
  }
}

// LoginScreen and its local helper methods have been migrated to com.haraan.app.ui package.


private data class TabInfo(val title: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
internal fun MainAppContainer(
  token: String,
  onItemClick: (NavKey) -> Unit,
  onLogout: () -> Unit,
  /**
   * The active account changed underneath us (switched, added, or signed out into
   * another one). The caller tears this whole container down and rebuilds it — see the
   * `key(sessionEpoch)` at the call site. Nothing here tries to surgically refresh the
   * dozens of caches inside; discarding them all is the only way to be sure none of the
   * previous account's data survives under the new account's name.
   */
  onSessionChanged: () -> Unit = {},
) {
  val localContext = LocalContext.current
  // Saveable so returning from a pushed screen (e.g. Match Details) lands back on the
  // SAME place — GameHub/ActionBoard — instead of resetting to the Events/home tab.
  var selectedTab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
  var searchQuery by remember { mutableStateOf("") }
  var showLogoutDialog by remember { mutableStateOf(false) }
  var isSearchExpanded by remember { mutableStateOf(false) }
  var activeSubTab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("Events") }
  var showActionBoardDetail by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
  // Common account profile (shared by Events + GameHub) + linked cricket profile.
  // Saveable: a profile can open a match (Stats → Highest / Best / Debut), and Back from
  // that match must land on the profile again, not on the screen beneath it.
  var showAccountProfile by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
  var showCricketProfile by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
  // A ranked player opened from GameHub's "Top players near you" rail (null = none).
  var gameHubPlayerId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
  // Header utility icons: bell → notifications, calendar → the account's bookings.
  // Shared by both the Events and GameHub headers so the icons work wherever they appear.
  var showNotifications by remember { mutableStateOf(false) }
  // The booking whose entry-pass QR is currently open (null = none). Set from booking taps.
  var ticketPass by remember { mutableStateOf<com.haraan.app.data.BookingLite?>(null) }

  // Route a deep link from a tapped push into the right place. Held in DeepLinkState
  // by HomeActivity; applied here since this composable owns the tab + inbox state.
  // A link tapped while signed out lands here once the user reaches this screen.
  val pendingDeepLink by com.haraan.app.push.DeepLinkState.pending.collectAsState()
  LaunchedEffect(pendingDeepLink) {
    val link = pendingDeepLink ?: return@LaunchedEffect
    when (val target = com.haraan.app.push.DeepLinks.parse(link)) {
      com.haraan.app.push.DeepLinkTarget.Inbox -> { selectedTab = 0; showNotifications = true }
      com.haraan.app.push.DeepLinkTarget.Events -> { selectedTab = 0; activeSubTab = "Events" }
      com.haraan.app.push.DeepLinkTarget.GameHub -> { selectedTab = 0; activeSubTab = "GameHub" }
      is com.haraan.app.push.DeepLinkTarget.Chat -> {
        // A tapped message notification: into the ActionBoard, which opens the thread itself.
        selectedTab = 0
        showActionBoardDetail = true
        com.haraan.app.ui.matches.ActionBoardNav.requestChat(target.conversationId)
      }
      com.haraan.app.push.DeepLinkTarget.CreateMatch -> {
        // "Play again": open the ActionBoard; it opens its create wizard (ranked-access gate included).
        selectedTab = 0
        showActionBoardDetail = true
        com.haraan.app.ui.matches.ActionBoardNav.requestCreate()
      }
      // haraan.app/gamehub/actionboard (and the leaderboard, one tap inside it).
      com.haraan.app.push.DeepLinkTarget.ActionBoard -> {
        selectedTab = 0
        showActionBoardDetail = true
      }
      // haraan.app/player/HRN4K2 — the same profile sheet a ranked row opens.
      is com.haraan.app.push.DeepLinkTarget.Player -> {
        selectedTab = 0
        activeSubTab = "GameHub"
        gameHubPlayerId = target.playerId
      }
      // An event, a venue, a match, the plans: pushed screens, so MainNavigation routes
      // them AND consumes the link. Returning here without consuming is what stops this
      // effect from swallowing it first.
      is com.haraan.app.push.DeepLinkTarget.Event,
      is com.haraan.app.push.DeepLinkTarget.Venue,
      is com.haraan.app.push.DeepLinkTarget.Match,
      is com.haraan.app.push.DeepLinkTarget.MatchRewards,
      com.haraan.app.push.DeepLinkTarget.Membership,
      com.haraan.app.push.DeepLinkTarget.Support -> return@LaunchedEffect
      null -> {} // unknown link: just bring the app to the foreground
    }
    com.haraan.app.push.DeepLinkState.consume()
  }
  val accountRepository = remember { com.haraan.app.data.AccountRepository() }
  val playerProfileRepository = remember { com.haraan.app.data.ProfileRepository() }
  // Keeps the bell's unread dot real: refetched on foreground + on the Reverb signal.
  NotificationUnreadSync(token)

  // Current user identity for the greeting header (avatar + name), shared by Events + GameHub.
  var accountName by remember { mutableStateOf("") }
  var accountAvatar by remember { mutableStateOf("") }
  LaunchedEffect(token) {
    if (token.isNotBlank()) {
      runCatching { accountRepository.fetchAccount(token) }.getOrNull()?.let {
        accountName = it.name
        // The API hands back a root-relative "/storage/…" path; Coil needs the host,
        // or the header silently falls through to the initial-letter placeholder.
        accountAvatar = com.haraan.app.data.ApiConfig.mediaUrl(it.avatar) ?: ""
      }
    }
  }

  // --- Location button state ---------------------------------------------------------------
  val locationRepository = remember { com.haraan.app.data.LocationRepository(localContext) }
  val locationScope = rememberCoroutineScope()
  var locationState by remember {
    mutableStateOf<com.haraan.app.data.LocationState>(
      locationRepository.cached() ?: com.haraan.app.data.LocationState.Idle
    )
  }
  var showLocationSheet by remember { mutableStateOf(false) }
  com.haraan.app.ui.DismissOnBack(showLocationSheet) { showLocationSheet = false }
  // Search radius for nearby content; 0 == "Any distance". Fixed at 30 km: it's a
  // tuning knob, not a decision worth putting in front of someone who only wants to
  // set their city, so the location sheet no longer exposes it.
  val searchRadiusKm = 30
  // Pull the latest city catalog (cities.json) once so the picker + normaliser are current.
  LaunchedEffect(Unit) { runCatching { locationRepository.refreshCatalog() } }

  fun detectLocation() {
    locationState = com.haraan.app.data.LocationState.Locating
    locationScope.launch {
      locationState = locationRepository.detectCurrent()
    }
  }

  val locationPermissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions()
  ) { grants ->
    if (grants.values.any { it }) detectLocation()
    else locationState = com.haraan.app.data.LocationState.Denied
  }

  // Re-detect on every open when the saved place came from GPS: the header used to show
  // wherever the phone was LAST detected (say Tadepalle) until the user tapped "Use my
  // current location". Silent — the cached place stays up, no "Locating…" flash — and
  // only a real result replaces it, so a failed fix never blanks a good city.
  LaunchedEffect(Unit) {
    if (locationRepository.shouldAutoRefresh()) {
      val fresh = runCatching { locationRepository.detectCurrent() }.getOrNull()
      if (fresh is com.haraan.app.data.LocationState.Resolved) locationState = fresh
    }
  }

  fun requestCurrentLocation() {
    // Under Android 12+'s "Approximate location" the fix is snapped to a ~2 km grid —
    // enough to put a Vaddeswaram user in Tadepalle. Asking for FINE again shows the
    // system's "change to precise" dialog; whatever they answer, detection still runs.
    if (locationRepository.hasPrecisePermission()) {
      detectLocation()
    } else {
      locationPermissionLauncher.launch(
        arrayOf(
          android.Manifest.permission.ACCESS_FINE_LOCATION,
          android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
      )
    }
  }

  if (showLocationSheet) {
    LocationPickerSheet(
      state = locationState,
      recents = locationRepository.recents(),
      onUseCurrentLocation = { requestCurrentLocation() },
      onSelectCity = { option ->
        // Show the city immediately, then upgrade it with Google-geocoded coordinates
        // so distance-based sorting (events) and the 30 km venue filter work for a
        // manually-picked city too — not just a GPS fix.
        locationState = locationRepository.selectCityQuick(option)
        locationScope.launch {
          // Held open just long enough to see the pin land on the new place.
          kotlinx.coroutines.delay(PIN_LANDING_MS)
          showLocationSheet = false
        }
        locationScope.launch {
          locationState = locationRepository.selectCity(option)
        }
      },
      onDismiss = { showLocationSheet = false },
      popularCities = locationRepository.popularCities(),
      allCities = locationRepository.allCities(),
      onSelectPlace = { place, token ->
        val resolved = locationRepository.selectPlace(place, token)
        if (resolved != null) {
          locationState = resolved
          kotlinx.coroutines.delay(PIN_LANDING_MS)
          showLocationSheet = false
        }
        resolved != null
      },
      pickedByHand = locationRepository.pickedByHand()
    )
  }

  if (showLogoutDialog) {
    androidx.compose.material3.AlertDialog(
      onDismissRequest = { showLogoutDialog = false },
      title = { Text("Logout", fontWeight = FontWeight.Bold) },
      text = { Text("Are you sure you want to log out of Haraan?") },
      confirmButton = {
        androidx.compose.material3.TextButton(
          onClick = {
            showLogoutDialog = false
            onLogout()
          }
        ) {
          Text("Logout", color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        androidx.compose.material3.TextButton(onClick = { showLogoutDialog = false }) {
          Text("Cancel", color = Color(0xFF64748B))
        }
      }
    )
  }

  val isEventsTab = (selectedTab == 0 && activeSubTab == "Events")
  // Store lane: shares the Events header (band, greeting, search, lane tabs), never a takeover.
  val isStoreTab = (selectedTab == 0 && activeSubTab == "Store")

  // Server-driven campaign skin for whichever lane is showing. Cached themes paint from the
  // first frame; revalidation runs on resume, on a slow tick, and on a realtime "themes" push.
  val sectionThemeViewModel: SectionThemeViewModel = viewModel()
  val eventsSectionTheme by sectionThemeViewModel.events.collectAsStateWithLifecycle()
  val pulseSectionTheme by sectionThemeViewModel.pulse.collectAsStateWithLifecycle()
  // Every return to the app refetches (a campaign published while it was backgrounded must
  // show on return); the slow tick only fills gaps and respects the freshness window.
  AutoRefresh(intervalMs = 0L) { sectionThemeViewModel.revalidate(force = true) }
  AutoRefresh(
    intervalMs = com.haraan.app.data.theme.SectionThemeRepository.FRESH_FOR_MS,
    refreshOnResume = false,
  ) {
    sectionThemeViewModel.revalidate()
  }
  val onPulseLane = activeSubTab == "GameHub"
  // A live campaign turns the lane header into a dark, campaign-coloured takeover.
  val immersiveHeader = selectedTab == 0 && !showActionBoardDetail && activeSubTab != "Store" &&
    (if (onPulseLane) pulseSectionTheme else eventsSectionTheme)?.campaign != null
  val takeoverView = androidx.compose.ui.platform.LocalView.current
  // Pulse (green) and Store (black) sit under dark bands.
  val pulseBlackHeader = selectedTab == 0 && !showActionBoardDetail &&
    (activeSubTab == "GameHub" || activeSubTab == "Store")
  androidx.compose.runtime.DisposableEffect(immersiveHeader, pulseBlackHeader) {
    val window = (takeoverView.context as? android.app.Activity)?.window
    val insets = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, takeoverView) }
    // Light status-bar icons over the dark takeover and Pulse's black band; dark icons again
    // when neither is showing.
    val darkTop = immersiveHeader || pulseBlackHeader
    if (darkTop) insets?.isAppearanceLightStatusBars = false
    onDispose { if (darkTop) insets?.isAppearanceLightStatusBars = true }
  }

  val containerBackground = Brush.verticalGradient(
    colors = listOf(
      Color.White,
      Color(0xFFF8FAFC),
      Color.White
    )
  )

  ProvideSectionTheme(
    theme = if (onPulseLane) pulseSectionTheme else eventsSectionTheme,
    fallback = if (onPulseLane) SectionTheme.PulseDefault else SectionTheme.EventsDefault,
  ) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(containerBackground)
  ) {
    if (showActionBoardDetail) {
      DistrictActionBoardScreen(
        onBack = { showActionBoardDetail = false },
        onMatchClick = { matchId -> onItemClick(com.haraan.app.MatchDetails(id = matchId)) },
        onTournamentClick = { id -> onItemClick(com.haraan.app.TournamentDetails(id)) },
        onVenueClick = { venue -> onItemClick(venue) },
        onJoinByCode = { code -> onItemClick(com.haraan.app.MatchDetails(code = code)) },
        onHomeClick = {
          showActionBoardDetail = false
          activeSubTab = "GameHub"
        },
        onOpenChat = { onItemClick(com.haraan.app.SupportChat) },
        // The account switcher lives on the self-profile tab, which this screen owns.
        onSignedOutCompletely = onLogout,
        onSessionChanged = onSessionChanged,
      )
    } else {
      val isGameHubTab = (selectedTab == 0 && activeSubTab == "GameHub")
      // Collapsing lane header (Events / Store): scrolling up folds the greeting row and the
      // lane tabs away so only the blue strip with the search bar stays pinned; scrolling back
      // to the top brings them back. The campaign takeover keeps its fixed header.
      val headerCollapses = (isEventsTab || isStoreTab) && !immersiveHeader
      val headerCollapse = rememberCollapsingHeader(enabled = headerCollapses, resetKey = activeSubTab)
      Column(
        modifier = Modifier
          .fillMaxSize()
          .then(if (headerCollapses) Modifier.nestedScroll(headerCollapse.connection) else Modifier)
      ) {
        if (!isGameHubTab) {
          // Events sits on the ActionBoard Matches header band — the same band Pulse uses —
          // and its lane tabs rise out of the band's bottom edge into the feed.
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .zIndex(1f)
              // A soft edge appears as the header folds, so the feed reads as passing under it.
              .shadow((6f * headerCollapse.fraction).dp)
              .background(
                if (isEventsTab && immersiveHeader) {
                  // Campaign takeover: flat deep colour, closed by CampaignHeaderStrip below.
                  SolidColor(LocalSectionTheme.current.deep)
                } else if (isStoreTab) {
                  StoreBand
                } else if (isEventsTab) {
                  LaneBand
                } else {
                  Brush.horizontalGradient(
                    colors = listOf(
                      Color(0xFFF8FAFC),
                      Color(0xFFEFF6FF),
                      Color(0xFFF5F3FF)
                    )
                  )
                }
              )
          ) {
            if (isEventsTab || isStoreTab) {
          // Clean Minimal Header
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .statusBarsPadding()
              .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 0.dp)
          ) {
            // Personalized greeting header — folds away on scroll (see headerCollapse).
            Column(Modifier.collapseBy(headerCollapse, slot = 0)) {
              GreetingHeader(
                name = accountName,
                avatarUrl = accountAvatar,
                locationState = locationState,
                // White type on the campaign takeover and on Store's black band.
                onDark = immersiveHeader || isStoreTab,
                outlinedIcons = !immersiveHeader,
                onAvatarClick = { showAccountProfile = true },
                onLocationClick = { showLocationSheet = true },
                onChatClick = { onItemClick(com.haraan.app.SupportChat) },
                onNotificationClick = { showNotifications = true },
                onCalendarClick = { showAccountProfile = true },
              )

              Spacer(modifier = Modifier.height(16.dp))
            }

            // A white search field on the blue band, like the Matches header. Typing filters
            // the Events feed below in place. The campaign takeover keeps it raised on its band.
            HaraanSearchBar(
              query = searchQuery,
              onQueryChange = { searchQuery = it },
              placeholder = if (isStoreTab) "Search bats, shoes, kits…" else "Search events, artists, venues…",
              activeColor = LocalSectionTheme.current.primary,
              modifier = Modifier.fillMaxWidth(),
              fillColor = Color.White,
              restingBorder = Color.Transparent,
              raised = immersiveHeader,
            )
          }
        } else {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .statusBarsPadding()
              .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            if (isSearchExpanded) {
              // Expanded search state
              Row(
                modifier = Modifier
                  .weight(1f)
                  .height(40.dp)
                  .background(Color(0xFFF1F5F9), RoundedCornerShape(UnifiedCornerRadius))
                  .border(BorderStroke(1.dp, Color(0xFFE2E8F0)), RoundedCornerShape(UnifiedCornerRadius))
                  .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                // Close / back icon
                androidx.compose.material3.Icon(
                  imageVector = Icons.Default.ArrowBack,
                  contentDescription = "Close Search",
                  tint = Color(0xFF64748B),
                  modifier = Modifier
                    .size(20.dp)
                    .clickable { 
                      isSearchExpanded = false 
                      searchQuery = "" // Reset query when closing
                    }
                )
                Spacer(modifier = Modifier.width(8.dp))
                androidx.compose.foundation.text.BasicTextField(
                  value = searchQuery,
                  onValueChange = { searchQuery = it },
                  modifier = Modifier.fillMaxWidth(),
                  singleLine = true,
                  textStyle = androidx.compose.ui.text.TextStyle(
                    fontFamily = Poppins,
                    color = Color(0xFF0F172A),
                    fontSize = 13.sp
                  ),
                  decorationBox = { innerTextField ->
                    if (searchQuery.isEmpty()) {
                      Text(
                        text = "Search events, venues...",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp
                      )
                    }
                    innerTextField()
                  }
                )
              }
              
              Spacer(modifier = Modifier.width(12.dp))
              
              // Profile avatar
              Box(
                modifier = Modifier
                  .size(36.dp)
                  .clip(RoundedCornerShape(UnifiedCornerRadius))
                  .background(Color(0xFFE2E8F0))
                  .clickable { showAccountProfile = true },
                contentAlignment = Alignment.Center
              ) {
                androidx.compose.material3.Icon(
                  imageVector = Icons.Default.Person,
                  contentDescription = "Profile",
                  tint = Color(0xFF64748B),
                  modifier = Modifier.size(20.dp)
                )
              }
            } else {
              // Normal state with location pill on left, logo in center, and search/profile icons on right
              // Left Column (Location pill)
              Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
              ) {
                LocationPill(
                  state = locationState,
                  expanded = showLocationSheet,
                  style = LocationPillStyle.Home,
                  onClick = { showLocationSheet = true }
                )
              }

              // Center Column (Logo)
              Box(
                modifier = Modifier
                  .weight(1f)
                  .height(36.dp),
                contentAlignment = Alignment.Center
              ) {
                Image(
                  painter = painterResource(id = com.haraan.app.R.drawable.haraan),
                  contentDescription = "Haraan Logo",
                  modifier = Modifier.fillMaxHeight(),
                  contentScale = ContentScale.Fit
                )
              }

              // Right Column (Search & Profile actions Row)
              Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
              ) {
                // Search button
                Box(
                  modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(UnifiedCornerRadius))
                    .background(Color(0xFFF1F5F9))
                    .clickable { isSearchExpanded = true },
                  contentAlignment = Alignment.Center
                ) {
                  androidx.compose.material3.Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Open Search",
                    tint = Color(0xFF64748B),
                    modifier = Modifier.size(20.dp)
                  )
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Avatar/Logout trigger
                Box(
                  modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(UnifiedCornerRadius))
                    .background(Color(0xFFE2E8F0))
                    .clickable { showAccountProfile = true },
                  contentAlignment = Alignment.Center
                ) {
                  androidx.compose.material3.Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "Profile",
                    tint = Color(0xFF64748B),
                    modifier = Modifier.size(20.dp)
                  )
                }
              }
            }
          }
        }

        // Switch button for Events and GameHub
        if (selectedTab == 0 && !isSearchExpanded) {
          if ((isEventsTab || isStoreTab) && !immersiveHeader) {
            // The Matches tab strip on the band's bottom edge; the selected tab is cut from
            // the feed's colour so it opens straight into "For You".
            LaneTabs(
              selectedTab = activeSubTab,
              onTabSelected = { activeSubTab = it },
              sheetColor = HaraanColors.Background,
              modifier = Modifier
                .collapseBy(headerCollapse, slot = 1)
                .padding(horizontal = 16.dp),
              // Store is black & white; Events keeps the soft blue.
              onDarkBand = isStoreTab,
              accent = if (isStoreTab) Color(0xFF0A0A0A) else Color(0xFF2563EB),
            )
            Spacer(modifier = Modifier.height((12f * headerCollapse.fraction).dp))
          } else {
            Spacer(modifier = Modifier.height(12.dp))
            PremiumSegmentedSwitch(
              selectedTab = activeSubTab,
              onTabSelected = { activeSubTab = it },
              onDark = immersiveHeader,
            )
          }
        }

        // Campaign takeover closes the header with its decoration strip + scalloped edge.
        if (immersiveHeader && isEventsTab) {
          Spacer(modifier = Modifier.height(10.dp))
          CampaignHeaderStrip(pageBackground = HaraanColors.Background)
        }
      }
      }

      // Screen switcher
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
      ) {
        when (selectedTab) {
          0 -> {
            if (activeSubTab == "Store") {
              StoreTabScreen(
                searchQuery = searchQuery,
                onListShopClick = { onItemClick(com.haraan.app.SupportChat) },
              )
            } else if (activeSubTab == "Events") {
              EventsTabScreen(
                searchQuery = searchQuery,
                currentCity = (locationState as? com.haraan.app.data.LocationState.Resolved)?.city?.trim().orEmpty(),
                userLat = (locationState as? com.haraan.app.data.LocationState.Resolved)?.latitude,
                userLng = (locationState as? com.haraan.app.data.LocationState.Resolved)?.longitude,
                onEventClick = { event ->
                  onItemClick(
                    EventDetail(
                      id = event.id,
                      title = event.title,
                      date = event.date,
                      venue = event.venue,
                      price = event.price,
                      category = event.category,
                      imageUrl = event.imageUrl,
                      description = eventDescription(event.category, event.title, event.venue),
                      infoNotes = listOf(
                        "Valid ID required at entry.",
                        "Standard safety guidelines apply.",
                        "Tickets are non-refundable.",
                      ),
                      organizer = "Haraan Events",
                      organizerSubtitle = "Verified ticketing partner",
                    )
                  )
                }
              )
            } else {
              val bannerCtx = LocalContext.current
              GameHubTabScreen(
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                onProfileClick = { showAccountProfile = true },
                activeSubTab = activeSubTab,
                onTabSelected = { activeSubTab = it },
                onActionBoardClick = { showActionBoardDetail = true },
                locationState = locationState,
                showLocationSheet = showLocationSheet,
                onLocationClick = { showLocationSheet = true },
                searchRadiusKm = searchRadiusKm,
                onLocateClick = { requestCurrentLocation() },
                onMatchClick = { id -> onItemClick(com.haraan.app.MatchDetails(id)) },
                onSupportClick = { onItemClick(com.haraan.app.SupportChat) },
                onNotificationsClick = { showNotifications = true },
                onCalendarClick = { showAccountProfile = true },
                onVenueClick = { v ->
                  onItemClick(
                    com.haraan.app.VenueDetail(
                      id = v.id, title = v.title, location = v.location, rating = v.rating,
                      category = v.category, price = v.price, imageUrl = v.imageUrl,
                      tagline = v.tagline, distance = v.distance
                    )
                  )
                },
                onPlayerClick = { id -> gameHubPlayerId = id },
                onBannerAction = { key ->
                  when {
                    key == "create" || key == "create_match" -> {
                      showActionBoardDetail = true
                      com.haraan.app.ui.matches.ActionBoardNav.requestCreate()
                    }
                    key == "create_tournament" -> {
                      showActionBoardDetail = true
                      com.haraan.app.ui.matches.ActionBoardNav.requestTournament()
                    }
                    key == "support" -> onItemClick(com.haraan.app.SupportChat)
                    key == "store" -> activeSubTab = "Store"
                    key == "events" -> activeSubTab = "Events"
                    key == "membership" -> com.haraan.app.data.membership.MembershipNav.open()
                    key == "invite" -> {
                      val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(android.content.Intent.EXTRA_TEXT, "Let's play! I score our matches on Haraan — live scores and stats for all of us. Join me: https://haraan.app")
                      runCatching { bannerCtx.startActivity(android.content.Intent(send).setPackage("com.whatsapp")) }
                        .onFailure { runCatching { bannerCtx.startActivity(android.content.Intent.createChooser(send, "Invite friends")) } }
                    }
                    key.startsWith("url:") -> runCatching {
                      bannerCtx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(key.removePrefix("url:"))))
                    }
                  }
                },
                userName = accountName,
                avatarUrl = accountAvatar
              )
            }
          }
          1 -> LeaderboardTabScreen()
        }
      }
    }

    // Back unwinds these overlays from the topmost down. Order matters: the ticket
    // pass renders above everything, so it must be the first to consume Back, and
    // each lower layer is disabled while a higher one is open. AccountProfileScreen
    // owns Back for its OWN sub-pages, so it is only listed here for its base state.
    com.haraan.app.ui.DismissOnBack(ticketPass != null) { ticketPass = null }
    com.haraan.app.ui.DismissOnBack(showNotifications && ticketPass == null) { showNotifications = false }
    com.haraan.app.ui.DismissOnBack(showCricketProfile && ticketPass == null) { showCricketProfile = false }
    com.haraan.app.ui.DismissOnBack(gameHubPlayerId != null && ticketPass == null) { gameHubPlayerId = null }

    if (showAccountProfile) {
      com.haraan.app.ui.profile.AccountProfileScreen(
        onClose = { showAccountProfile = false },
        fetchAccount = { accountRepository.fetchAccount(token) },
        fetchBookings = { accountRepository.fetchBookings(token) },
        // Optional: the account screen degrades to an invitation when there's no
        // ActionBoard profile yet, so a failure here must not fail the screen.
        fetchPlayer = { runCatching { com.haraan.app.data.ProfileRepository().fetchMe(token) }.getOrNull() },
        onOpenPlayerProfile = { showCricketProfile = true },
        onOpenPass = { b -> ticketPass = b },
        onOpenSupport = { showAccountProfile = false; onItemClick(com.haraan.app.SupportChat) },
        // The venue page is the one place a slot is booked — courts, duration, coupon
        // and payment all live there. The account screen only points at it.
        onOpenVenue = { v ->
          showAccountProfile = false
          onItemClick(
            com.haraan.app.VenueDetail(
              id = v.id, title = v.name, location = v.location, rating = v.rating,
              category = v.category, price = v.price, imageUrl = v.image.orEmpty(),
              tagline = v.tagline, distance = v.distance,
            )
          )
        },
        onSignOut = { showAccountProfile = false; onLogout() },
        // Guests carry a marker, not a credential — the screen must invite them to
        // sign in rather than call the API and surface the backend's 401.
        isGuest = com.haraan.app.data.TokenStore.isGuest(token),
        modifier = Modifier.statusBarsPadding(),
      )
    }

    if (showCricketProfile) {
      com.haraan.app.ui.profile.PlayerProfileScreen(
        onOpenMatch = { id -> onItemClick(com.haraan.app.MatchDetails(id)) },
        onBack = { showCricketProfile = false },
        fetchProfile = { playerProfileRepository.fetchMe(token) },
        // Own profile — so the empty state speaks in second person. No create-match
        // CTA here: this scope has no handle on the ActionBoard wizard.
        isSelf = true,
        modifier = Modifier.statusBarsPadding(),
      )
    }

    // A player tapped in GameHub's "Top players near you" rail opens the SAME real
    // profile screen as the leaderboard — loaded by their Player ID, never a mock.
    gameHubPlayerId?.let { playerId ->
      com.haraan.app.ui.profile.PlayerProfileScreen(
        onOpenMatch = { id -> onItemClick(com.haraan.app.MatchDetails(id)) },
        onBack = { gameHubPlayerId = null },
        fetchProfile = { playerProfileRepository.fetchPlayer(token, playerId) },
        // Follow straight from the profile — the follow API was only reachable from a
        // search row before this.
        onToggleFollow = { follow ->
          com.haraan.app.data.PlayerRepository().setFollowing(token.orEmpty(), playerId, follow)
        },
        // Safety actions live in the profile's top-bar overflow.
        onSetBlocked = { blocked ->
          val signedIn = com.haraan.app.data.TokenStore.getSignedInToken(localContext)
          if (signedIn == null) null else com.haraan.app.data.PlayerRepository().setBlocked(signedIn, playerId, blocked)
        },
        onReport = { reason, details ->
          val signedIn = com.haraan.app.data.TokenStore.getSignedInToken(localContext)
          signedIn != null && com.haraan.app.data.PlayerRepository().reportPlayer(signedIn, playerId, reason, details)
        },
        modifier = Modifier.statusBarsPadding(),
      )
    }

    // Header bell → notifications. The calendar icon used to open a separate
    // "My Schedule" sheet over the same /api/bookings data; bookings now live in
    // exactly one place, so it opens the account's Tickets lane instead.
    if (showNotifications) {
      NotificationsScreen(
        onClose = { showNotifications = false },
        showBack = true,
        modifier = Modifier.fillMaxSize(),
      )
    }
    // Full-screen entry pass (QR) for a tapped booking — shown above everything else.
    ticketPass?.let { b ->
      TicketPassScreen(booking = b, onClose = { ticketPass = null })
    }
  }
  }
}
}



@Composable
private fun EventsTabScreen(
  searchQuery: String,
  currentCity: String = "",
  userLat: Double? = null,
  userLng: Double? = null,
  onEventClick: (EventItem) -> Unit
) {
  var selectedCategory by remember { mutableStateOf("All") }
  val sectionTheme = LocalSectionTheme.current
  val localContext = LocalContext.current
  
  val bannerEvents = listOf(
    BannerItem(
      "13",
      "Karthik Live In Hyderabad",
      "Quake Arena, Kondapur, Hyderabad",
      "Sat, 13 Jun • 7:00 PM",
      "₹2,999 onwards",
      "https://media.insider.in/image/upload/c_crop,g_custom,q_auto/v1777470598/ikf8alfkn0vutbb1ugxz.jpg"
    ),
    BannerItem(
      "14",
      "Amaal Mallik Live at Quake Arena",
      "Quake | Kondapur, Hyderabad",
      "Fri, 12 Jun • 7:00 PM",
      "₹599 onwards",
      "https://media.insider.in/image/upload/c_crop,g_custom,q_auto/v1778825095/gvfqqsvogxamj88yijun.jpg"
    ),
    BannerItem(
      "15",
      "Saturday Soiree ft. Merakee Live",
      "Raasta | Hitech City, Hyderabad",
      "Sat, 13 Jun • 9:30 PM",
      "₹1,000 onwards",
      "https://cdn.district.in/assets/events/publisher/event_cover_image_horizontal/01KTEMTANYJC4WW9B7XGPZKQM3.png"
    ),
    BannerItem(
      "16",
      "Tribute to Arijit Singh (Edition 2) Ft. Root 35",
      "Hard Rock Cafe | GVK One Mall, Banjara Hills",
      "Sat, 27 Jun • 9:00 PM",
      "₹249 onwards",
      "https://cdn.district.in/assets/events/publisher/event_cover_image_horizontal/01KS7X3SFGYW02JHNBXEYYB7KJ.jpg"
    )
  )

  val spotlightItems = listOf(
    SpotlightItem(
      "1",
      "Dune: Part Three",
      "Denis Villeneuve's highly anticipated sci-fi continuation.",
      "Now in theatres",
      "https://images.unsplash.com/photo-1536440136628-849c177e76a1?w=500&q=80"
    ),
    SpotlightItem(
      "2",
      "Spider-Man: Beyond the Spider-Verse",
      "Miles Morales returns in the epic conclusion to the trilogy.",
      "Now in theatres",
      "https://images.unsplash.com/photo-1635805737707-575885ab0820?w=500&q=80"
    ),
    SpotlightItem(
      "3",
      "The Batman Part II",
      "Matt Reeves' dark thriller continuation in Gotham City.",
      "Now in theatres",
      "https://images.unsplash.com/photo-1509248961158-e54f6934749c?w=500&q=80"
    ),
    SpotlightItem(
      "4",
      "Interstellar (70mm Re-release)",
      "Experience Christopher Nolan's space masterpiece again on the big screen.",
      "Now in theatres",
      "https://images.unsplash.com/photo-1451187580459-43490279c0fa?w=500&q=80"
    )
  )
  
  // Events tab is backend-driven: only real, admin-published events ever show
  // (GET /api/events, mapped to the card model → real ids → real booking). There is
  // no bundled sample fallback — an unreachable or empty API leaves the list empty
  // rather than showing demo events that aren't in the admin. A transient refresh
  // failure keeps the last good load, so the tab doesn't blank on a network blip.
  var eventsData by remember { mutableStateOf<List<EventItem>>(emptyList()) }
  // Flips once the first fetch returns, so the empty stage never flashes while loading.
  var eventsLoaded by remember { mutableStateOf(false) }
  val eventRepo = remember { com.haraan.app.data.EventRepository() }
  val loadEvents: suspend () -> Unit = remember {
    {
      val fetched = runCatching { eventRepo.getEvents() }.getOrNull().orEmpty()
      eventsLoaded = true
      if (fetched.isNotEmpty()) {
        eventsData = fetched.map {
          EventItem(it.id, it.title, it.date, it.venue, it.price, it.category, it.imageUrl, it.isFillingFast, it.rating, it.placements, it.city, it.latitude, it.longitude, it.soldOut)
        }
      }
    }
  }
  LaunchedEffect(Unit) { loadEvents() }
  // Refresh events when the tab is re-focused / app returns to foreground, and every
  // 30s while open — so newly published events appear without reopening the app.
  AutoRefresh(intervalMs = 30_000L) { loadEvents() }

  val filteredEvents = eventsData.filter {
    val matchesSearch = searchQuery.isEmpty() || it.title.contains(searchQuery, ignoreCase = true) || it.venue.contains(searchQuery, ignoreCase = true)
    val matchesCategory = when (selectedCategory) {
      "Concerts" -> it.category == "Concerts"
      "Standup" -> it.category == "Comedy"
      else -> true
    }
    matchesSearch && matchesCategory
  }.let { list ->
    // Location-wise ordering — every event stays visible, nothing is filtered out.
    //  1. With a location fix (GPS or a Google-geocoded chosen city), sort by real
    //     km distance from the user to each event's venue coordinates. Events the
    //     host never pinned (no lat/lng) sink to the end, city-first.
    //  2. No fix at all → old behaviour: float the chosen city to the top.
    when {
      userLat != null && userLng != null -> {
        val (pinned, unpinned) = list.partition { it.latitude != null && it.longitude != null }
        val nearest = pinned.sortedBy { haversineKm(userLat, userLng, it.latitude!!, it.longitude!!) }
        val rest = if (currentCity.isBlank()) unpinned
          else unpinned.sortedByDescending { it.city.equals(currentCity, ignoreCase = true) }
        nearest + rest
      }
      currentCity.isBlank() -> list
      else -> list.sortedByDescending { it.city.equals(currentCity, ignoreCase = true) }
    }
  }

  val feedListState = rememberLazyListState()

  androidx.compose.foundation.lazy.LazyColumn(
    state = feedListState,
    modifier = Modifier
      .fillMaxSize()
      .background(HaraanColors.Background),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    // No edge stretch on the feed. Android 12+'s overscroll is a RenderEffect that
    // warps every pixel in the container, and the Trending rail's oversized rank
    // glyphs smear badly when the list is pulled past its top. The list now stops
    // cleanly at both ends instead.
    overscrollEffect = null
  ) {
    // 1. "Haraan special" band — the feed's opening slab, in the slot the
    //    sponsored ad used to hold. The most valuable space on the feed now
    //    carries our own brand rather than someone else's.
    //    While a campaign is live the header itself is dressed for it, so the band steps aside
    //    and the feed starts right under the header's scalloped edge.
    // The "Haraan SPECIAL" band is gone: the header now matches Pulse's white panel, and a
    // branded slab between it and "For You" read as filler. The feed starts under the panel.
    item {
      Spacer(modifier = Modifier.height(4.dp))
    }

    // Per-rail placement: an event shows in a rail when its admin-set `placements`
    // include that rail's key. Empty placements (older/untagged events) show
    // everywhere. The .ifEmpty guard keeps a rail from ever rendering blank.
    fun showsIn(rail: String, e: EventItem) = e.placements.isEmpty() || rail in e.placements
    val forYouEvents = filteredEvents.filter { showsIn("for_you", it) }.ifEmpty { filteredEvents }
    val trendingEvents = filteredEvents.filter { showsIn("trending", it) }.ifEmpty { filteredEvents }
    val nearbyEvents = filteredEvents.filter { showsIn("nearby", it) }.ifEmpty { filteredEvents }

    // Nothing to list → one illustrated card instead of four headings over empty rails
    // (and a Categories row whose counts are hardcoded).
    if (filteredEvents.isEmpty()) {
      if (eventsLoaded) {
        item {
          EventsNoShows(
            filterLabel = selectedCategory.takeIf { it != "All" && eventsData.isNotEmpty() }
              ?.lowercase()?.removeSuffix("s"),
            searchQuery = searchQuery,
            onClearFilter = { selectedCategory = "All" }
          )
        }
      }
      item { Spacer(modifier = Modifier.height(96.dp)) }
      return@LazyColumn
    }

    // 2. Hero Section: "Featured For You" with Infinite 3D Loop Pager
    item {
      SectionHeader(
        title = "For You",
        // Bond to the "Haraan special" band directly above — the default 12dp top plus the
        // band's spacing left a dead gap here (flagged in review).
        topPadding = 0.dp
      )
    }

    item {
      InfiniteLoopBookPager(events = forYouEvents, onEventClick = onEventClick)
    }

    // 3. Trending Section
    item {
      SectionHeader(
        title = "Trending"
      )
    }
    item {
      TrendingRowSection(events = trendingEvents, onEventClick = onEventClick)
    }

    // 4. Categories Section (Concerts, Standup, All)
    item {
      SectionHeader(
        title = "Categories"
      )
    }

    item {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        HaraanCategoryCard(
          title = "Concerts",
          statText = "245 Events",
          painter = painterResource(id = com.haraan.app.R.drawable.ic_live_music),
          selected = selectedCategory == "Concerts",
          onClick = { selectedCategory = "Concerts" },
          activeColor = sectionTheme.primary,
          modifier = Modifier.weight(1f)
        )
        HaraanCategoryCard(
          title = "Standup",
          statText = "54 Shows",
          painter = painterResource(id = com.haraan.app.R.drawable.ic_standup_comedy),
          selected = selectedCategory == "Standup",
          onClick = { selectedCategory = "Standup" },
          activeColor = sectionTheme.primary,
          modifier = Modifier.weight(1f)
        )
        HaraanCategoryCard(
          title = "All",
          statText = "310 Total",
          painter = painterResource(id = com.haraan.app.R.drawable.ic_select_all),
          selected = selectedCategory == "All",
          onClick = { selectedCategory = "All" },
          activeColor = sectionTheme.primary,
          modifier = Modifier.weight(1f)
        )
      }
    }

    // 5. Nearby Section / Grid Listings
    item {
      SectionHeader(
        title = "Explore Nearby",
        subtitle = "Handpicked experiences"
      )
    }

    if (nearbyEvents.isEmpty()) {
      item {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp, horizontal = 24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center
        ) {
          Text(
            text = "No events found nearby",
            style = HaraanTypography.TitleMedium,
            color = HaraanColors.TextPrimary
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "Try searching in adjacent cities or browse all categories.",
            style = HaraanTypography.BodyMedium,
            color = HaraanColors.TextSecondary,
            textAlign = TextAlign.Center
          )
          Spacer(modifier = Modifier.height(16.dp))
          HaraanButton(
            text = "Explore Vijayawada",
            onClick = { selectedCategory = "All" },
            containerColor = sectionTheme.primary
          )
        }
      }
    } else {
      val eventChunks = nearbyEvents.chunked(2)
      items(eventChunks.size) { i ->
        val chunk = eventChunks[i]
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          EventListCard(
            event = chunk[0],
            modifier = Modifier.weight(1f),
            onClick = { onEventClick(chunk[0]) }
          )
          if (chunk.size > 1) {
            EventListCard(
              event = chunk[1],
              modifier = Modifier.weight(1f),
              onClick = { onEventClick(chunk[1]) }
            )
          } else {
            Spacer(modifier = Modifier.weight(1f))
          }
        }
      }
    }

    // 6. Continue Exploring Section
    item {
      SectionHeader(
        title = "Continue Exploring"
      )
    }

    item {
      LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        item {
          ContinueExploringCard(
            title = "Saved Events",
            subtitle = "3 items saved",
            icon = Icons.Default.Bookmark,
            backgroundColor = sectionTheme.tint,
            iconColor = sectionTheme.primary,
            onClick = { /* action */ }
          )
        }
        item {
          ContinueExploringCard(
            title = "Recently Viewed",
            subtitle = "Karthik Live In Hyd...",
            icon = Icons.Default.Movie,
            backgroundColor = Color(0xFFF0FDF4),
            iconColor = HaraanColors.GameHubGreen,
            onClick = { /* action */ }
          )
        }
        item {
          ContinueExploringCard(
            title = "Top Venues",
            subtitle = "Search near you",
            icon = Icons.Default.LocationOn,
            backgroundColor = Color(0xFFFFF7ED),
            iconColor = Color(0xFFF97316),
            onClick = { /* action */ }
          )
        }
      }
    }

    item {
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

private data class BannerItem(
  val id: String,
  val title: String,
  val venue: String,
  val meta: String,
  val price: String,
  val imageUrl: String
)

private data class SpotlightItem(
  val id: String,
  val title: String,
  val description: String,
  val badge: String,
  val imageUrl: String
)


@Immutable
private data class EventItem(
  val id: String,
  val title: String,
  val date: String,
  val venue: String,
  val price: String,
  val category: String,
  val imageUrl: String,
  val isFillingFast: Boolean = false,
  val rating: Double = 0.0,
  val placements: List<String> = emptyList(),
  val city: String = "",
  val latitude: Double? = null,
  val longitude: Double? = null,
  val soldOut: Boolean = false
)

// Category-aware blurb so the detail page reads about THIS event instead of one
// hardcoded music paragraph. (Replace with real backend copy when available.)
private fun eventDescription(category: String, title: String, venue: String): String = when {
  category.contains("Comedy", true) || category.contains("Standup", true) ->
    "A live stand-up night with $title at $venue. Expect sharp sets, crowd work and a packed house — come early for the best seats."
  category.contains("Concert", true) || category.contains("Music", true) ->
    "$title brings a full live production to $venue — a night of hits, lights and energy. Tickets are limited, so grab yours before they sell out."
  category.contains("Sport", true) || category.contains("Cricket", true) || category.contains("Turf", true) ->
    "Book your slot for $title at $venue. Quality turf, floodlights and gear on request — perfect for an evening game with your crew."
  else ->
    "Join $title at $venue for a memorable live experience. Reserve your spot now — popular dates fill up fast."
}

// Stable, varied "booked this week" count derived from the event id (so it's not a
// flat literal on every page). Swap for a real popularity metric when wired up.

@Composable
private fun EventListCard(
  event: EventItem,
  modifier: Modifier = Modifier,
  onClick: () -> Unit
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = ripple(color = Color(0xFF1A202C).copy(alpha = 0.08f)),
        onClick = onClick
      )
  ) {
    // Image Section
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(0.9f) // Tight, intentional modern image box
        .clip(RoundedCornerShape(16.dp))
        .background(Color(0xFFF7F7F9))
    ) {
      AsyncImage(
        model = event.imageUrl,
        contentDescription = event.title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )

      // Sold-out events get a dim scrim so the card reads as unavailable at a glance.
      if (event.soldOut) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
        )
      }

      // Sold-out badge wins over "filling fast" — a closed event can't be filling.
      if (event.soldOut) {
        Box(
          modifier = Modifier
            .padding(10.dp)
            .background(
              color = Color(0xFFDC2626), // red — sales closed
              shape = RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .align(Alignment.TopStart)
        ) {
          Text(
            text = "SOLD OUT",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            letterSpacing = 0.5.sp
          )
        }
      }

      // High-End Frosted Dark Badge (Sleek, minimalist, premium app execution)
      if (event.isFillingFast && !event.soldOut) {
        Box(
          modifier = Modifier
            .padding(10.dp)
            .background(
              color = Color.Black.copy(alpha = 0.75f), // Dark premium overlay
              shape = RoundedCornerShape(6.dp) // Subtle curve matches high-end tech layouts
            )
            .border(
              width = 0.5.dp, 
              color = Color.White.copy(alpha = 0.15f), 
              shape = RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .align(Alignment.TopStart)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Text(
              text = "⚡",
              fontSize = 10.sp,
              color = Color(0xFFF6AD55) // Clean premium amber tint
            )
            Text(
              text = "FILLING FAST",
              fontSize = 9.sp,
              fontWeight = FontWeight.Bold,
              color = Color.White,
              letterSpacing = 0.5.sp
            )
          }
        }
      }
    }

    // Compressed Content Layer - Eliminates large layout gaps
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 8.dp, start = 2.dp, end = 2.dp) // Tightened entry gap
    ) {
      // 1. Date
      Text(
        text = event.date.uppercase(),
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        color = LocalSectionTheme.current.accentText, // Lane accent, contrast-safe on white
        letterSpacing = 0.4.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )

      // Extremely tight spacing to lock text groups together
      Spacer(modifier = Modifier.height(2.dp))

      // 2. Title - Dynamic wrap content to completely eliminate artificial blank spaces under 1-line titles
      Text(
        text = event.title,
        fontSize = 14.5.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF1A202C), // Ink Black
        lineHeight = 18.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth()
      )

      Spacer(modifier = Modifier.height(2.dp))

      // 3. Venue
      Text(
        text = event.venue,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Normal,
        color = Color(0xFF4A5568),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )

      Spacer(modifier = Modifier.height(3.dp))

      // 4. Price Layout
      Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        val priceDisplay = if (event.price.endsWith(" onwards")) {
          event.price.substringBefore(" onwards")
        } else {
          event.price
        }
        val hasOnwards = event.price.endsWith(" onwards")

        Text(
          text = priceDisplay,
          fontSize = 14.sp,
          fontWeight = FontWeight.ExtraBold,
          color = LocalSectionTheme.current.accentText, // Lane accent, contrast-safe on white
          letterSpacing = (-0.2).sp
        )
        if (hasOnwards) {
          Text(
            text = "onwards",
            fontSize = 11.sp,
            fontWeight = FontWeight.Normal,
            color = LocalSectionTheme.current.accentText.copy(alpha = 0.8f),
            modifier = Modifier.padding(bottom = 0.5.dp) // Precision alignment to currency baseline
          )
        }
      }
    }
  }
}








// Data models initialization structures
private data class Performer(val name: String, val type: String)

private val performersList = listOf(
  Performer("Main Artist", "Singer"),
  Performer("Supporting Act", "Band"),
  Performer("Opening DJ", "Musician")
)

@Composable
private fun GameHubTabScreen(
  searchQuery: String,
  onSearchQueryChange: (String) -> Unit,
  onProfileClick: () -> Unit,
  activeSubTab: String,
  onTabSelected: (String) -> Unit,
  onActionBoardClick: () -> Unit,
  locationState: com.haraan.app.data.LocationState,
  showLocationSheet: Boolean,
  onLocationClick: () -> Unit,
  searchRadiusKm: Int = 30,
  onLocateClick: () -> Unit = {},
  onMatchClick: (String) -> Unit = {},
  onVenueClick: (VenueItem) -> Unit = {},
  onSupportClick: () -> Unit = {},
  onNotificationsClick: () -> Unit = {},
  onCalendarClick: () -> Unit = {},
  // Opens a ranked player's profile by their Player ID (HRN…) — used by the
  // "Top players near you" rail.
  onPlayerClick: (String) -> Unit = {},
  // A Pulse banner's key: "create" (new match).
  onBannerAction: (String) -> Unit = {},
  userName: String = "",
  avatarUrl: String = ""
) {
  var selectedSport by remember { mutableStateOf("All") }
  val sectionTheme = LocalSectionTheme.current

  // Full-screen search overlay (Phase 2): recents are kept for the session.
  var showSearch by remember { mutableStateOf(false) }
  var recentSearches by remember { mutableStateOf(listOf<String>()) }
  // "See all" on Popular venues opens the full venue list.
  var showAllVenues by remember { mutableStateOf(false) }
  com.haraan.app.ui.DismissOnBack(showAllVenues) { showAllVenues = false }

  // A full-screen overlay must swallow Back, or dismissing the search closes the app.
  com.haraan.app.ui.DismissOnBack(showSearch) { showSearch = false }

  // Server keys, not labels — the ActionBoard card filters `it.sport` on this value.
  val sports = listOf(
    "All", "cricket", "football", "basketball",
    "volleyball", "kabaddi", "tennis", "table_tennis", "badminton",
  )
  
  // Real live matches for the ActionBoard card — no scripted/mock fallback. Empty when
  // nothing is live, so the card shows an honest "no live matches" state instead. Loaded in
  // the main effect below so it shares the Reverb collector (refreshes on a "matches" push).
  val gameHubCtx = LocalContext.current
  var liveMatches by remember { mutableStateOf<List<com.haraan.app.data.LiveMatchRow>>(emptyList()) }
  // Finished matches from the same feed, nearest first (server order) — the ActionBoard card
  // shows the latest nearby result when nothing is live, instead of an empty card.
  var finishedMatches by remember { mutableStateOf<List<com.haraan.app.data.LiveMatchRow>>(emptyList()) }
  // Made but not started yet, soonest first — the ActionBoard card's "next match".
  var upcomingMatches by remember { mutableStateOf<List<com.haraan.app.data.LiveMatchRow>>(emptyList()) }

  // Live venues from the Filament admin (GET /api/venues). null = still loading (shows a
  // skeleton); an empty list after load means "none / unreachable" — an honest empty state.
  // No fake seed data: the old fallback showed Mumbai turfs (Andheri/Powai/…) with bogus
  // distances to every district user on first paint and on any network failure.
  var venuesData by remember { mutableStateOf<List<VenueItem>?>(null) }
  // Listed venues (GET /api/venues/listed): places to play whose owners aren't on Haraan, so
  // nothing to book. Shown after the bookable list; tapping one opens [ListedVenueSheet].
  var listedData by remember { mutableStateOf<List<com.haraan.app.data.ListedVenueItem>>(emptyList()) }
  var openListed by remember { mutableStateOf<com.haraan.app.data.ListedVenueItem?>(null) }
  // Phase 0 — server-driven home layout (GET /api/home/layout). Empty/failed fetch keeps the
  // built-in order, so the screen is unchanged offline or against an old backend.
  var remoteBlocks by remember { mutableStateOf<List<com.haraan.app.data.HomeBlock>>(emptyList()) }
  // Curated feed (Trending) — only rendered when the remote layout includes a feed_section
  // block, so it costs nothing when that block is absent. (The home ad strip that used to
  // load alongside it is gone: GameHub's sponsored slot is now the ranked-players rail.)
  var feedSections by remember { mutableStateOf<Map<String, List<com.haraan.app.data.FeedCard>>>(emptyMap()) }
  // Banners for the strip above the sport filters — /control ▸ Ads, placement "pulse_banner".
  var pulseBanners by remember { mutableStateOf<List<com.haraan.app.data.AdItem>>(emptyList()) }
  // Loaders hoisted so three refresh triggers can share them: the initial load, the
  // Reverb push (admin/content edits), and AutoRefresh (screen re-focus / app foreground
  // / periodic tick). remember{} keeps one instance each; they capture the MutableState
  // setters above, which are stable across recomposition.
  val venueRepo = remember { com.haraan.app.data.VenueRepository() }
  val listedRepo = remember { com.haraan.app.data.ListedVenueRepository() }
  val loadListed: suspend () -> Unit = remember {
    { listedData = runCatching { listedRepo.getListed() }.getOrDefault(emptyList()) }
  }
  val layoutRepo = remember { com.haraan.app.data.HomeLayoutRepository() }
  val contentRepo = remember { com.haraan.app.data.ContentRepository() }
  val matchRepo = remember { com.haraan.app.data.MatchRepository() }
  val loadVenues: suspend () -> Unit = remember {
    {
      val api = runCatching { venueRepo.getVenues() }.getOrNull()
      // Always assign (even on failure → emptyList) so `null` strictly means "still loading"
      // and the skeleton gives way to a real list or an honest empty state.
      venuesData = api?.map { c ->
        VenueItem(
          id = c.id, title = c.name, location = c.location, rating = c.rating,
          category = c.category, sports = c.sports, price = c.price,
          imageUrl = c.image.orEmpty(),
          images = c.images.ifEmpty { if (c.image.isNullOrBlank()) emptyList() else listOf(c.image) },
          tagline = c.tagline, distance = c.distance,
          latitude = c.latitude, longitude = c.longitude, city = c.city,
          ratingsCount = c.ratingsCount,
        )
      } ?: emptyList()
    }
  }
  val loadLive: suspend () -> Unit = remember {
    {
      val token = com.haraan.app.data.TokenStore.getToken(gameHubCtx)
      // The cached fix only (never a fresh detect), so the server ranks by true distance.
      val here = com.haraan.app.data.LocationRepository(gameHubCtx).cached()
        as? com.haraan.app.data.LocationState.Resolved
      val all = runCatching {
        matchRepo.getLiveMatches(
          token = token,
          latitude = here?.latitude,
          longitude = here?.longitude,
          locality = here?.area.orEmpty(),
          district = here?.district.orEmpty(),
        )
      }.getOrDefault(emptyList())
      liveMatches = all.filter { it.isInPlay }
      finishedMatches = all.filter { it.hasFinished && it.status.isNotBlank() }
      // Only fixtures that are really coming up: due from 3h ago to a week ahead, or — with
      // no time picked — made in the last 12h. Old fixtures nobody started never count.
      val now = System.currentTimeMillis() / 1000
      upcomingMatches = all.filter { m ->
        !m.isLive && !m.hasFinished && (
          m.scheduledAt?.let { it in (now - 3 * 3600)..(now + 7 * 86400) }
            ?: (m.createdAt?.let { it >= now - 12 * 3600 } ?: false)
        )
      }.sortedBy { it.scheduledAt ?: it.createdAt ?: Long.MAX_VALUE }
    }
  }
  val loadLayout: suspend () -> Unit = remember {
    { remoteBlocks = layoutRepo.fetch(com.haraan.app.data.TokenStore.getToken(gameHubCtx)) }
  }
  val loadFeed: suspend () -> Unit = remember {
    { feedSections = runCatching { contentRepo.getFeed() }.getOrDefault(emptyMap()) }
  }
  val loadBanners: suspend () -> Unit = remember {
    {
      pulseBanners = runCatching {
        contentRepo.getAds("pulse_banner", com.haraan.app.data.TokenStore.getToken(gameHubCtx))
      }.getOrDefault(pulseBanners)
    }
  }
  LaunchedEffect(Unit) {
    loadVenues()
    loadListed()
    loadLayout()
    loadFeed()
    loadLive()
    loadBanners()
    // Live: re-pull when /control pushes a change over Reverb. `config` (incl. the
    // server_driven_home flag) is refreshed globally by RealtimeClient, which recomposes us.
    // The feed doesn't broadcast its own domain, so we refresh it alongside the layout.
    com.haraan.app.data.RealtimeBus.updates.collect { domain ->
      when (domain) {
        "home" -> { loadLayout(); loadFeed(); loadBanners() }
        "venues" -> { loadVenues(); loadListed() }
        // Keep the ActionBoard live score fresh when a match/score is broadcast.
        "matches", "live" -> loadLive()
      }
    }
  }
  // No-manual-refresh: re-pull the volatile data (live scores, venue availability)
  // whenever the user returns to this screen or the app comes back to the foreground,
  // and tick every 20s while it's on-screen. Paused entirely in the background.
  AutoRefresh(intervalMs = 20_000L) {
    loadLive()
    loadVenues()
    loadListed()
    // Cheap (a handful of rows) — and it means a banner edited in /control shows up on the
    // next foreground/return even when no Reverb "home" signal fires for the Ads table.
    loadBanners()
  }

  val isVenuesLoading = venuesData == null
  // Listed venues join the same list as ordinary venue items — same cards, same distance
  // ordering, same sport chips — only marked not bookable.
  val listedById = remember(listedData) { listedData.associateBy { it.id } }
  val listedAsVenues = remember(listedData) {
    listedData.map { l ->
      VenueItem(
        id = l.id, title = l.name, location = l.area.ifBlank { l.city }, rating = "",
        category = l.sports.firstOrNull().orEmpty(), sports = l.sports, price = 0,
        imageUrl = l.image.orEmpty(), images = listOfNotNull(l.image),
        tagline = l.openState.orEmpty(), distance = "",
        latitude = l.latitude, longitude = l.longitude, bookable = false, city = l.city,
      )
    }
  }
  val allVenueItems = venuesData.orEmpty() + listedAsVenues.filter { l -> venuesData.orEmpty().none { it.id == l.id } }
  val openVenue: (VenueItem) -> Unit = { v ->
    if (v.bookable) onVenueClick(v) else listedById[v.id]?.let { openListed = it }
  }
  // A sport chip matches its own variants too: the Cricket chip keeps "Cricket Nets" venues
  // (nets are cricket), so a nets-only venue doesn't vanish from the cricket filter.
  fun offersSport(s: String) = s.equals(selectedSport, ignoreCase = true) ||
    s.startsWith("$selectedSport ", ignoreCase = true) ||
    s.trim().replace(' ', '_').equals(selectedSport, ignoreCase = true)
  val sportSearchVenues = allVenueItems.filter {
    (selectedSport == "All" || offersSport(it.category) || it.sports.any(::offersSport)) &&
    (searchQuery.isEmpty() || it.title.contains(searchQuery, ignoreCase = true) || it.location.contains(searchQuery, ignoreCase = true))
  }
  // Location-aware ordering. Preference order:
  //  1. If we have a GPS fix AND the venue is pinned → real haversine distance: radius-filter
  //     (searchRadiusKm, 0 = Any) and sort nearest-first, with a live "1.2 km"/"800 m" label.
  //  2. Venues without coordinates (unpinned) are never radius-dropped — they fall to the end,
  //     city-first, keeping their static distance string.
  //  3. No GPS fix at all → old behaviour: chosen city floated to the top, nothing hidden.
  val resolvedLoc = locationState as? com.haraan.app.data.LocationState.Resolved
  val selectedCity = resolvedLoc?.city
  val userLat = resolvedLoc?.latitude
  val userLng = resolvedLoc?.longitude

  fun cityFirst(list: List<VenueItem>): List<VenueItem> =
    if (selectedCity.isNullOrBlank()) list
    else list.partition { it.isInCity(selectedCity) }.let { it.first + it.second }

  val filteredVenues = if (userLat == null || userLng == null) {
    cityFirst(sportSearchVenues)
  } else {
    // Pair each venue with its real distance (null when unpinned).
    val (pinned, unpinned) = sportSearchVenues
      .map { v ->
        val km = if (v.latitude != null && v.longitude != null)
          haversineKm(userLat, userLng, v.latitude, v.longitude) else null
        v to km
      }
      .partition { it.second != null }

    val withinRadius = pinned.filter { searchRadiusKm <= 0 || it.second!! <= searchRadiusKm }
    // If no venues within 30 km, expand gracefully up to 50 km so venues around ~30-35 km are not hidden
    val nearbyList = if (withinRadius.isNotEmpty() || searchRadiusKm <= 0) withinRadius
      else pinned.filter { it.second!! <= 50.0 }
    val nearby = nearbyList
      .sortedBy { it.second }
      .map { (v, km) -> v.copy(distance = formatKm(km!!)) }

    nearby + cityFirst(unpinned.map { it.first })
  }

  openListed?.let { v -> ListedVenueSheet(venue = v, onDismiss = { openListed = null }) }

  // Collapsing header: the greeting row and the lane tabs fold away as the list scrolls up,
  // leaving the blue strip with the search bar pinned; they return at the top of the list.
  // The campaign takeover keeps a fixed header.
  val pulseTakeoverHeader = sectionTheme.campaign != null
  val pulseCollapse = rememberCollapsingHeader(enabled = !pulseTakeoverHeader, resetKey = activeSubTab)
  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFFF5F6F8))
      .then(if (!pulseTakeoverHeader) Modifier.nestedScroll(pulseCollapse.connection) else Modifier)
  ) {
    // 1. Header — greeting · search · lane tabs, above the list (was the list's first item).
      val pulseTakeover = sectionTheme.campaign != null
      // Pulse is green & white: a deep green header band with white type, the lane tabs rising
      // out of its bottom edge in the page colour. (Events is soft blue, Store black & white.)
      // The campaign takeover keeps its own deep band and ends in scallops instead.
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .zIndex(1f)
          // A soft edge appears as the header folds, so the feed reads as passing under it.
          .shadow((6f * pulseCollapse.fraction).dp)
          .then(
            if (pulseTakeover) Modifier.background(sectionTheme.deep)
            else Modifier.background(PulseBand)
          )
      ) {
      Column(
        modifier = Modifier
          .statusBarsPadding()
          .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 0.dp)
      ) {
        // Personalized greeting header (avatar + name + location + utility icons) on the
        // dark hero. Replaces the old location-pill / bell / profile row.
        Column(Modifier.collapseBy(pulseCollapse, slot = 0)) {
          GreetingHeader(
            name = userName,
            avatarUrl = avatarUrl,
            locationState = locationState,
            // White type on the black band (and on the takeover).
            onDark = true,
            outlinedIcons = !pulseTakeover,
            onAvatarClick = onProfileClick,
            onLocationClick = onLocationClick,
            onChatClick = onSupportClick,
            onNotificationClick = onNotificationsClick,
            onCalendarClick = onCalendarClick,
          )

          Spacer(modifier = Modifier.height(16.dp))
        }

        // Search Bar (using HaraanSearchBar) — tapping opens the full-screen overlay.
        val voiceCtx = androidx.compose.ui.platform.LocalContext.current
        Box(modifier = Modifier.fillMaxWidth()) {
          HaraanSearchBar(
            query = searchQuery,
            onQueryChange = onSearchQueryChange,
            placeholder = "Search grounds, matches, players…",
            activeColor = sectionTheme.primary,
            modifier = Modifier.fillMaxWidth(),
            // A white field on the blue band, like the Matches header.
            fillColor = Color.White,
            restingBorder = Color.Transparent,
            raised = false,
          )
          // Transparent tap layer — the header bar behaves as a button into search.
          Box(
            modifier = Modifier
              .matchParentSize()
              .clip(RoundedCornerShape(HaraanRadius.Large))
              .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
              ) { showSearch = true }
          )
        }

        if (showAllVenues) {
          Dialog(
            onDismissRequest = { showAllVenues = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
          ) {
            AllVenuesScreen(
              venues = filteredVenues.distinctBy { it.id },
              place = resolvedLoc?.let { r ->
                fun clean(x: String) = x.split(' ').filterNot { '+' in it }.joinToString(" ").trim().trim(',')
                clean(r.area).ifBlank { clean(r.city) }
              }.orEmpty(),
              sports = sports,
              selectedSport = selectedSport,
              onSportSelected = { selectedSport = it },
              onVenueClick = { showAllVenues = false; openVenue(it) },
              onBack = { showAllVenues = false },
            )
          }
        }

        if (showSearch) {
          Dialog(
            onDismissRequest = { showSearch = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
          ) {
            GameHubSearchOverlay(
              query = searchQuery,
              onQueryChange = onSearchQueryChange,
              venues = allVenueItems,
              nearbyVenues = filteredVenues.distinctBy { it.id },
              recents = recentSearches,
              onRecentsChange = { recentSearches = it },
              onVenueClick = { showSearch = false; openVenue(it) },
              onMatchClick = { showSearch = false; onMatchClick(it) },
              onDismiss = { showSearch = false },
              accent = sectionTheme.primary
            )
          }
        }

        // Tab switcher below the search bar: the Matches tab strip on the band's bottom edge,
        // its selected tab cut from the page colour so it opens into the content. The
        // campaign takeover keeps the translucent switch made for its dark band.
        if (pulseTakeover) {
          Spacer(modifier = Modifier.height(12.dp))
          GameHubSegmentedSwitch(
            selectedTab = activeSubTab,
            onTabSelected = onTabSelected,
            onLight = false,
          )
          Spacer(modifier = Modifier.height(HaraanSpacing.Small))
        } else {
          LaneTabs(
            selectedTab = activeSubTab,
            onTabSelected = onTabSelected,
            sheetColor = Color(0xFFF5F6F8),
            modifier = Modifier.collapseBy(pulseCollapse, slot = 1),
            onDarkBand = true,
            accent = PulseGreen,
          )
          Spacer(modifier = Modifier.height((12f * pulseCollapse.fraction).dp))
        }

        if (pulseTakeover) {
          CampaignHeaderStrip(
            pageBackground = Color(0xFFF5F6F8),
            modifier = Modifier.bleedHorizontal(16.dp),
          )
        }
      }
      }

  androidx.compose.foundation.lazy.LazyColumn(
    modifier = Modifier
      .weight(1f)
      .fillMaxWidth()
      // Soft, clean off-white canvas so white cards lift with just a whisper of a shadow —
      // the premium "content floats on light" look, not a heavy slate slab.
      .background(Color(0xFFF5F6F8)),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    // ── Server-driven content blocks ─────────────────────────────────────────────
    // Each entry renders one home block. Order comes from /control (GET /api/home/layout)
    // when `server_driven_home` is on and the fetch succeeded; otherwise the built-in order
    // below — so the screen is byte-for-byte unchanged when remote layout is off, empty, or
    // unreachable. Types we don't render yet (hero/feed_section/ad_strip) resolve to null in
    // the map and are skipped, so the backend can add blocks that an old app safely ignores.
    // Order is resolved up-front so each block knows its position. Remote layout wins when the
    // server_driven_home flag is on and the fetch succeeded; otherwise this built-in order:
    // ActionBoard hugs the bottom of the hero (straddling the green seam), then the Top Player
    // leaderboard, then the sport chips, then venues. Chips no longer lead — that caused the
    // ActionBoard's seam-straddle to overlap them (the mess seen on device); the server layout
    // is kept in sync with this order so both paths look identical.
    val useRemoteLayout = com.haraan.app.data.RemoteConfigStore.isEnabled("server_driven_home") &&
      remoteBlocks.isNotEmpty()
    val orderedBlocks: List<com.haraan.app.data.HomeBlock> =
      (if (useRemoteLayout) remoteBlocks
      else listOf("actionboard", "leaderboard", "sports_chips", "venues")
        .map { com.haraan.app.data.HomeBlock(id = it, type = it, title = null) })
        // The "For You" curated rail was cut — it duplicated the Events "For You" and added
        // clutter without pulling its weight on GameHub. Drop any for_you feed_section from
        // either the remote or built-in layout so it never renders here.
        .filterNot { it.type == "feed_section" && (it.config["section"] ?: "for_you") == "for_you" }
        // The ranked-players cards were taken off Pulse (12-11): they crowded the page's
        // sign-off. The retired ad strip goes with them, and a /control layout that still
        // lists either is ignored. Top players stay on the leaderboard and the ActionBoard.
        .filterNot { it.type == "top_players" || it.type == "ad_strip" }
        // "Games looking for players" no longer lives on Pulse — the venue list runs straight
        // into "All Venues". A /control layout saved while it existed may still carry the block;
        // drop it so it can never reappear between the venue sections. (Open games are still on
        // ActionBoard → Scheduled → "Open near me".)
        .filterNot { it.type == "open_games" }
    // The sport tabs render inside the venues block but stay switchable from /control
    // through the "sports_chips" block, as before.
    val showSportTabs = orderedBlocks.any { it.type == "sports_chips" }
    // Only sports some venue here actually offers get a tab, so no tab ever opens an empty
    // list. Until venues load, every sport shows.
    val offeredSportKeys: Set<String>? = allVenueItems.takeIf { it.isNotEmpty() }?.let { vs ->
      PulseSportKeys.filter { key ->
        vs.any { v -> (listOf(v.category) + v.sports).any { it.equals(key, true) || it.startsWith("$key ", true) || it.replace(' ', '_').equals(key, true) } }
      }.toSet()
    }
    // Real per-sport filter now that /api/live-matches tags each row (it defaults to
    // cricket, so matches created before the column existed still show). This used to
    // be hard-coded to hand back an empty list for anything but cricket, which made
    // the Badminton and Football boards permanently empty by construction.
    val actionBoardMatches = if (selectedSport == "All") liveMatches
      else liveMatches.filter { it.sport.equals(selectedSport, ignoreCase = true) }

    val homeBlocks: Map<String, androidx.compose.foundation.lazy.LazyListScope.() -> Unit> = mapOf(
    "actionboard" to {
    // 1b. ActionBoard — lifted onto the light content surface, straddling the green seam with
    // a soft shadow so it reads as THE elevated hero card instead of one more stacked layer.
    item {
      val abInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
      val abPressed by abInteraction.collectIsPressedAsState()
      val abScale by animateFloatAsState(
        targetValue = if (abPressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
        label = "abCardPress"
      )
      Card(
        modifier = Modifier
          .fillMaxWidth()
          // A clear 14dp gap under the lane tabs so the card doesn't butt against them.
          .padding(start = 16.dp, end = 16.dp, top = 14.dp)
          .graphicsLayer { scaleX = abScale; scaleY = abScale }
          .shadow(
            6.dp,
            RoundedCornerShape(UnifiedCornerRadius),
            ambientColor = Color.Black.copy(alpha = 0.06f),
            spotColor = Color(0xFF0B6B3C).copy(alpha = 0.18f),
          )
          .clickable(interactionSource = abInteraction, indication = null) { onActionBoardClick() },
        shape = RoundedCornerShape(UnifiedCornerRadius), // one card language — matches venue + widget cards (20dp)
        colors = CardDefaults.cardColors(containerColor = Color.White),
        // A pale-green hairline so the white card stands off the light page.
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCFE3D7)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            // 16dp sides as every card; 12dp top and bottom keeps the board card short.
            .padding(horizontal = HaraanSpacing.Medium, vertical = 12.dp)
        ) {
          // Title + live/venue stat row.
          Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
              painter = painterResource(id = com.haraan.app.R.drawable.haraan_copy),
              contentDescription = "Haraan",
              contentScale = ContentScale.Fit,
              modifier = Modifier.padding(end = 6.dp).size(22.dp)
            )
            Text(
              text = "ActionBoard",
              color = HaraanColors.TextPrimary,
              style = HaraanTypography.TitleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold),
              letterSpacing = 0.3.sp,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.weight(1f))
            // Single live signal: "N LIVE" count (the per-match LIVE pill below is enough; the
            // venue count was redundant chrome, so it's gone).
            if (actionBoardMatches.isNotEmpty()) {
              Box(modifier = Modifier.size(6.dp).background(HaraanColors.LiveRed, CircleShape))
              Spacer(modifier = Modifier.width(5.dp))
              Text(
                text = "${actionBoardMatches.size} LIVE",
                color = HaraanColors.LiveRed,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.3.sp
              )
            }
          }

          // Real live score; with nothing live, the next match coming up near the viewer
          // (same district or within ~60 km) — a finished result is old news once a new
          // game is on the way; then the latest result; only with none, the empty line.
          val featuredLive = actionBoardMatches.firstOrNull()
          val myDistrict = (locationState as? com.haraan.app.data.LocationState.Resolved)?.district.orEmpty()
          fun nearby(pool: List<com.haraan.app.data.LiveMatchRow>) =
            (if (selectedSport == "All") pool else pool.filter { it.sport.equals(selectedSport, ignoreCase = true) })
              .firstOrNull { m ->
                (m.distanceKm != null && m.distanceKm <= 60.0) ||
                  (myDistrict.isNotBlank() && m.district.equals(myDistrict, ignoreCase = true))
              }
          val nextNearby = if (featuredLive != null) null else nearby(upcomingMatches)
          val latestNearby = if (featuredLive != null || nextNearby != null) null else nearby(finishedMatches)
          if (featuredLive != null) {
            Spacer(modifier = Modifier.height(10.dp))
            ActionboardLiveStrip(match = featuredLive, onClick = onActionBoardClick)
          } else if (nextNearby != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = listOfNotNull("NEXT MATCH", nextNearby.locality.ifBlank { nextNearby.district }.takeIf { it.isNotBlank() })
                .joinToString(" · ").uppercase(),
              color = HaraanColors.TextSecondary,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              letterSpacing = 0.6.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(6.dp))
            ActionboardLiveStrip(match = nextNearby, onClick = onActionBoardClick, upcoming = true)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = nextNearby.scheduledAt?.let { startsLabel(it) } ?: "Starting soon",
              color = Color(0xFF0B6B3C),
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          } else if (latestNearby != null) {
            // The finished match set the way its own page sets a result.
            val m = latestNearby
            val batted1 = !hasNotBatted(m.score1, m.overs1)
            val batted2 = !hasNotBatted(m.score2, m.overs2)
            // battingTeam is whoever batted last: with both innings in, the other side went first.
            val firstBat = when {
              batted1 && batted2 -> if (m.battingTeam == 2) 1 else 2
              batted2 -> 2
              else -> 1
            }
            val status = m.status.trim()
            val winner = when {
              !status.contains(" won", ignoreCase = true) -> if (status.contains("tie", ignoreCase = true)) 0 else null
              listOf(m.team1Full, m.team1).any { it.isNotBlank() && status.startsWith(it, ignoreCase = true) } -> 1
              listOf(m.team2Full, m.team2).any { it.isNotBlank() && status.startsWith(it, ignoreCase = true) } -> 2
              else -> null
            }
            val header = listOf(
              m.competition.trim(),
              m.groundLabel.trim(),
              m.locality.ifBlank { m.district }.trim(),
            ).filter { it.isNotBlank() }.joinToString("  ·  ")
            val date = m.completedAt?.let {
              java.time.Instant.ofEpochSecond(it).atZone(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.ENGLISH))
            }.orEmpty()
            Spacer(modifier = Modifier.height(8.dp))
            com.haraan.app.ui.matches.FinishedResultCard(
              header = header,
              team1 = m.team1, team1Logo = m.team1Logo.ifBlank { m.team1Emblem },
              score1 = if (batted1) m.score1 else "", overs1 = if (batted1) m.overs1 else "",
              team2 = m.team2, team2Logo = m.team2Logo.ifBlank { m.team2Emblem },
              score2 = if (batted2) m.score2 else "", overs2 = if (batted2) m.overs2 else "",
              firstBat = firstBat,
              winner = winner,
              result = status,
              date = date,
            )
          } else {
            Text(
              text = if (selectedSport == "All") "No live matches right now · tap to open the board"
                     else "No live ${sportDisplayName(selectedSport)} matches right now · tap to open the board",
              color = HaraanColors.TextSecondary,
              style = HaraanTypography.BodyMedium,
              modifier = Modifier.padding(top = 8.dp)
            )
          }
        }
      }
    }

    },
    "leaderboard" to {
    // 2. Leaderboard — sits right under the live ActionBoard (both are competitive/live in
    // flavor) so it no longer splits the two venue sections below.
    item {
      val homeDistrict = (locationState as? com.haraan.app.data.LocationState.Resolved)
        ?.let { it.district.ifBlank { it.city } }
      LeaderboardHomeWidget(district = homeDistrict)
    }

    },
    "sports_chips" to {
    // Sport filter chips — lead the content, directly under the hero, as a global filter for the
    // screen (venues + the ActionBoard). (The "Sports" section title was removed; the icon chips
    // are self-evident and a heading over-weighted it.)
    // Same chips as the ActionBoard Matches board (SportFilterRow): a solid-blue selected pill
    // with a soft glow, white pills with a hairline and a blue sport icon. The keys match, so
    // the venue + ActionBoard filtering is unchanged.
    // Scrolling banner strip, directly above the sport filters. /control banners win; with
    // none set it falls back to house banners built from real data on this screen.
    // An ad-free plan gets no strip at all: with no ad allowed there, anything in its place
    // reads as a promo they paid to be rid of.
    // Playo-style spotlight carousel: big photo banners that scroll on their own. /control
    // banners lead (not for ad-free plans — those paid to be rid of promos); after them, real
    // venues near the player, each shown with a different photo from its card below.
    item(key = "pulse-spotlight") {
      val adFree = com.haraan.app.data.RemoteConfigStore.config.adFree
      val bannerPlace = (locationState as? com.haraan.app.data.LocationState.Resolved)
        ?.let { r -> r.area.split(' ').filterNot { '+' in it }.joinToString(" ").trim().ifBlank { r.city } }
        .orEmpty()
      val ctx = LocalContext.current
      val remote = if (adFree) emptyList() else pulseBanners.filter { !it.image.isNullOrBlank() }.map { ad ->
        PulseSpot(
          kicker = listOfNotNull("Sponsored", ad.sponsor?.takeIf { it.isNotBlank() }).joinToString(" · "),
          title = ad.title,
          subtitle = ad.subtitle ?: ad.ctaText,
          image = ad.image.orEmpty(),
          onClick = {
            ad.ctaUrl?.takeIf { it.startsWith("http", ignoreCase = true) }?.let { url ->
              runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
            }
          },
        )
      }
      // Store products from /api/store/products (the Store tab's own list).
      val storeAll by androidx.compose.runtime.produceState(initialValue = emptyList<PulseStorePick>()) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
          runCatching {
            val conn = (java.net.URL("${com.haraan.app.data.ApiConfig.BASE_URL}/api/store/products").openConnection()
              as java.net.HttpURLConnection).apply { connectTimeout = 8000; readTimeout = 8000 }
            val arr = org.json.JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optJSONArray("products")
            (0 until (arr?.length() ?: 0)).map { arr!!.getJSONObject(it) }
              .filter { it.optString("image").isNotBlank() }
              .map { PulseStorePick(it.optString("image"), it.optString("sport"), it.optString("title"), it.optString("category")) }
          }.getOrDefault(emptyList())
        }
      }
      // Store: one real product per sport (sports played nearby first) for the tiles page, and
      // a hero product, as Amazon shows it, from a sport other than cricket.
      val nearbySports = offeredSportKeys.orEmpty()
      val onePerSport = storeAll.filter { it.sport.isNotBlank() && it.sport != "any" }.distinctBy { it.sport }
        .sortedByDescending { it.sport.lowercase() in nearbySports }
      val hero = onePerSport.firstOrNull { it.sport != "cricket" } ?: onePerSport.firstOrNull()
      // Invites: real photos of grounds near the user, from venues on Haraan.
      val photoVenues = filteredVenues.filter { it.imageUrl.startsWith("http") || it.imageUrl.startsWith("/") }.distinctBy { it.imageUrl }
      val groundA = photoVenues.getOrNull(0)
      val groundB = photoVenues.getOrNull(1)
      val waCtx = LocalContext.current
      val inviteText = "Let's play! I score our matches on Haraan — live scores and stats for all of us. Join me: https://haraan.app"
      val openWhatsApp: () -> Unit = {
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
          .putExtra(android.content.Intent.EXTRA_TEXT, inviteText)
        runCatching { waCtx.startActivity(android.content.Intent(send).setPackage("com.whatsapp")) }
          .onFailure { runCatching { waCtx.startActivity(android.content.Intent.createChooser(send, "Invite friends")) } }
      }
      // Haraan's own Store and invites, not third-party ads: shown on ad-free plans too.
      val heroSpot = hero?.let { h ->
        PulseSpot(kicker = "", title = "Haraan Store", subtitle = null, image = "", onClick = { onTabSelected("Store") },
          custom = { PulseStoreHeroSlide(product = h, onOpen = { onTabSelected("Store") }) })
      }
      // The sport-tiles Store page (one real product per sport, on its own surface).
      val tilesSpot = if (onePerSport.size < 3) null else
        PulseSpot(kicker = "", title = "Haraan Store", subtitle = null, image = "", onClick = { onTabSelected("Store") },
          custom = { PulseStoreSlide(picks = onePerSport, onOpen = { onTabSelected("Store") }) })
      val gameSpot = groundA?.let { g ->
        PulseSpot(kicker = "", title = "Start a match", subtitle = null, image = "", onClick = { onBannerAction("create") },
          custom = { PulseGroundSlide(ground = g, onOpen = { onBannerAction("create") }) })
      }
      val waSpot = PulseSpot(kicker = "", title = "Invite on WhatsApp", subtitle = null, image = "", onClick = openWhatsApp,
        custom = { PulseWhatsAppSlide(ground = groundB ?: groundA, onOpen = openWhatsApp) })
      // /control banners first, then Haraan's own: Store, invite, Store, invite.
      PulseSpotlight(spots = remote + listOfNotNull(tilesSpot, gameSpot, heroSpot, waSpot))
    }
    // Google fills its own strip only when /control has no Haraan banner running.
    val googleUnit = com.haraan.app.data.RemoteConfigStore.config.ads.pulseUnitId
    if (!com.haraan.app.data.RemoteConfigStore.config.adFree && pulseBanners.isEmpty() && googleUnit != null) {
      item(key = "pulse-google-banner") { PulseBannerStrip(slides = emptyList(), googleUnitId = googleUnit) }
    }
    // The sport tabs themselves now sit under the "Popular venues" heading (venues block),
    // on the list they filter. This block still owns the /control switch for them.

    },
    "venues" to {
    // The reel is a top-rated highlight; "More venues" is the location-ordered rest the user
    // scrolls straight into (the mobile web's split — a reel pick never repeats below).
    // Same split as the mobile web: the reel is the top five by rating (unrated venues still
    // count, so a new town's only ground isn't hidden), and "More venues" is strictly the rest,
    // so nothing repeats. distinctBy guards the lazy keys — a duplicated API id must not crash.
    val uniqueVenues = filteredVenues.distinctBy { it.id }
    // With a GPS fix, filteredVenues is already nearest-first — keep that order (stable sort,
    // bookable first) so a 5.0★ ground 27 km away never outranks one 2 km away. Without a
    // fix there's no "near", so rating decides.
    val popularVenues = (if (userLat != null && userLng != null)
        uniqueVenues.sortedByDescending { it.bookable }
      else uniqueVenues
        .sortedWith(compareByDescending<VenueItem> { it.bookable }.thenByDescending { it.rating.toFloatOrNull() ?: 0f }))
      .take(5)
    val popularIds = popularVenues.map { it.id }.toSet()
    val allVenues = uniqueVenues.filterNot { it.id in popularIds }
    // The geocoder sometimes hands back a Google plus code ("92VG+VVG") as the area — that
    // reads like machine output, so drop any plus-code word and fall back to the city.
    val nearPlace = (locationState as? com.haraan.app.data.LocationState.Resolved)
      ?.let { r ->
        fun clean(s: String) = s.split(' ').filterNot { '+' in it }.joinToString(" ").trim().trim(',')
        clean(r.area).ifBlank { clean(r.city) }
      }.orEmpty()

    // 4. Header, then the sport tabs that filter it — one block, the way a listings page
    // sets its filter bar on the list rather than floating it above.
    item {
      Column {
      GameHubSectionHeader(
        // "Popular venues" with a green caps kicker naming where — no "11 venues in X" stats
        // line (a template tell that also advertised thin inventory).
        title = "Popular venues",
        eyebrow = when {
          nearPlace.isNotBlank() -> "Near $nearPlace"
          userLat != null && userLng != null -> "Near you"
          else -> "Top rated"
        },
        subtitle = if (isVenuesLoading) "Finding venues near you…" else null,
        // Only when there's somewhere to go — with five or fewer the reel is the whole list.
        actionText = if (allVenues.isNotEmpty()) "See all" else null,
        onActionClick = if (allVenues.isNotEmpty()) ({ showAllVenues = true }) else null,
        topPadding = 4.dp,
      )
      if (showSportTabs) {
        Spacer(Modifier.height(6.dp))
        PulseSportTabs(
          selected = selectedSport,
          onSelected = { selectedSport = it },
          offered = offeredSportKeys,
        )
      }
      }
    }

    // 5. Highlight reel — skeleton while loading (null), honest empty note once loaded empty.
    item {
      when {
        isVenuesLoading -> GameHubVenuesSkeleton()
        filteredVenues.isEmpty() -> PulseNoVenues(
          place = nearPlace,
          sport = selectedSport,
          radiusKm = if (userLat != null && searchRadiusKm > 0) searchRadiusKm else null,
          onChangeLocation = onLocationClick,
        )
        // overlapAbove eats most of the list's 16dp item gap so the cards sit right under
        // their "Popular venues" header instead of floating below it.
        else -> Box(modifier = Modifier.fillMaxWidth().overlapAbove(12.dp)) {
          androidx.compose.foundation.lazy.LazyRow(
            // Vertical room so the cards' blue drop shadow isn't clipped by the row.
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            items(popularVenues.size) { i ->
              PopularArenaCard(
                venue = popularVenues[i],
                onClick = { openVenue(popularVenues[i]) },
                index = i
              )
            }
          }
        }
      }
    }


    },
    )

    // Render in the resolved order (hoisted above). Singleton blocks come from `homeBlocks`;
    // config-bearing blocks (feed/ad) read their `config` here. Unknown types match nothing and
    // are skipped (forward-compatible).
    orderedBlocks.forEach { block ->
      when (block.type) {
        // /control → Home layout: a colour panel of a photo + three tiles, and a rail of
        // promo cards. All words, photos and destinations come from the block.
        "tile_group" -> {
          val tiles = parsePulseTiles(block.config["items"]).take(3)
          if (tiles.isNotEmpty()) item(key = "pulse-tiles-${block.id}") {
            PulseTilePanel(
              color = block.config["color"], heroImage = block.config["hero_image"],
              heroText = block.config["hero_text"] ?: block.title.orEmpty(),
              tiles = tiles, fallbackPhoto = pulseFallbackPhotos(filteredVenues).firstOrNull(),
              onTile = { onBannerAction(it.actionKey()) },
            )
          }
        }
        "promo_cards" -> {
          val cards = parsePulseTiles(block.config["items"])
          if (cards.isNotEmpty()) item(key = "pulse-promo-${block.id}") {
            Column {
              if (!block.title.isNullOrBlank()) GameHubSectionHeader(title = block.title, topPadding = 8.dp)
              Spacer(Modifier.height(10.dp))
              PulsePromoCards(cards = cards, photos = pulseFallbackPhotos(filteredVenues).let { if (it.size > 1) it.drop(1) else it }, onCard = { onBannerAction(it.actionKey()) })
            }
          }
        }
        "feed_section" -> {
          val cards = feedSections[block.config["section"] ?: "for_you"].orEmpty()
          if (cards.isNotEmpty()) {
            // overlapAbove trims the LazyColumn's inter-item spacing so "For you" sits closer
            // to the venue reel above it instead of leaving a wide dead band.
            item {
              Box(modifier = Modifier.overlapAbove(10.dp)) {
                GameHubSectionHeader(title = block.title ?: "For you")
              }
            }
            item {
              androidx.compose.foundation.lazy.LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
              ) {
                items(cards.size) { i -> FeedCardView(card = cards[i], onMatchClick = onMatchClick) }
              }
            }
          }
        }
        "top_players" -> {
          item {
            val boardDistrict = (locationState as? com.haraan.app.data.LocationState.Resolved)
              ?.let { it.district.ifBlank { it.city } }
            TopPlayersNearYouSection(district = boardDistrict, onPlayerClick = onPlayerClick)
          }
        }
        else -> homeBlocks[block.type]?.invoke(this)
      }
    }

    // The page signs off like the website and the ActionBoard do.
    item(key = "pulse-made-with-love") {
      // Its own breathing room under the venue cards (it used to tuck under the ranked
      // players section, which has left Pulse).
      Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)) { MadeWithLoveMark(topPadding = 0.dp) }
    }
    item {
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
  }
}

// Animated shimmer brush for image placeholders — a soft diagonal sweep over a slate base so
// venue cards read as "loading" instead of popping in from a flat gray block.
@Composable
private fun rememberShimmerBrush(): Brush {
  val transition = rememberInfiniteTransition(label = "shimmer")
  val x by transition.animateFloat(
    initialValue = 0f,
    targetValue = 900f,
    animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
    label = "shimmerX"
  )
  return Brush.linearGradient(
    colors = listOf(Color(0xFFE7EBF1), Color(0xFFF3F6FA), Color(0xFFE7EBF1)),
    start = Offset(x - 300f, 0f),
    end = Offset(x, 0f)
  )
}

// Loading placeholder for the venues reel — a row of shimmering card shells matching
// PopularArenaCard's footprint (220dp wide, 120dp image), so the section reserves its space
// instead of popping in (and no fake seed venues are shown while the API resolves).
/**
 * Pulse with nothing listed nearby. A drawn ground waiting for its first booking: mowing
 * stripes, white lines, two floodlights that come on, and the Haraan H painted on the centre
 * spot the way a club paints its crest. It is a ground, not a map — nothing here pretends to
 * be the viewer's real streets. Every line under it is a fact or a door: where we looked, and
 * two real ways on (change the location, or list a ground on the partner page).
 */
@Composable
private fun PulseNoVenues(
  place: String,
  sport: String,
  radiusKm: Int?,
  onChangeLocation: () -> Unit,
) {
  val ctx = LocalContext.current
  val blue = PulseGreen
  val mark = painterResource(id = com.haraan.app.R.drawable.ic_haraan_ribbon_mark)

  // One entrance, never looping: lines chalk in, the lights come on, then the crest lands.
  val lines = remember { Animatable(0f) }
  val lights = remember { Animatable(0f) }
  val crest = remember { Animatable(0f) }
  LaunchedEffect(Unit) {
    lines.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
    launch { lights.animateTo(1f, tween(450)) }
    crest.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f))
  }

  val sportWord = if (sport == "All") "" else sportDisplayName(sport).lowercase() + " "
  val where = place.ifBlank { "you" }
  val title = if (radiusKm != null) "No ${sportWord}venues within $radiusKm km of $where"
    else "No ${sportWord}venues near $where yet"

  val cardShape = RoundedCornerShape(22.dp)
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 4.dp)
      .shadow(10.dp, cardShape, ambientColor = blue.copy(alpha = 0.18f), spotColor = blue.copy(alpha = 0.28f))
      .background(Color.White, cardShape)
      .border(1.5.dp, blue, cardShape)
      .padding(6.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(168.dp)
        .clip(RoundedCornerShape(17.dp))
    ) {
      val w = size.width
      val h = size.height
      // Night sky over the ground, so the floodlights have something to light.
      drawRect(Brush.verticalGradient(listOf(Color(0xFF0B3D24), Color(0xFF13603A))))

      // The ground in gentle perspective: a trapezoid, narrower at the far end.
      val top = h * 0.30f
      val bottom = h * 1.04f
      val farHalf = w * 0.30f
      val nearHalf = w * 0.60f
      val cx = w / 2f
      fun pt(u: Float, v: Float): Offset {
        val y = top + (bottom - top) * v
        val half = farHalf + (nearHalf - farHalf) * v
        return Offset(cx + (u - 0.5f) * 2f * half, y)
      }
      fun quad(u0: Float, v0: Float, u1: Float, v1: Float) = androidx.compose.ui.graphics.Path().apply {
        val a = pt(u0, v0); val b = pt(u1, v0); val c = pt(u1, v1); val d = pt(u0, v1)
        moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close()
      }

      // Mowing stripes — the grass reads as a looked-after ground, not a flat slab.
      val stripes = 8
      for (i in 0 until stripes) {
        drawPath(
          quad(-0.06f, i / stripes.toFloat(), 1.06f, (i + 1) / stripes.toFloat()),
          if (i % 2 == 0) Color(0xFF1E8A52) else Color(0xFF1A7F4B)
        )
      }

      // Floodlight pools on the grass — faint, they only lift the turf where the lamps aim.
      for (side in listOf(0.08f, 0.92f)) {
        val pool = pt(side, 0.45f)
        drawCircle(
          brush = Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.16f * lights.value), Color.Transparent),
            center = pool, radius = w * 0.32f
          ),
          radius = w * 0.32f, center = pool
        )
      }

      // Chalk lines: boundary, halfway, centre circle and the two boxes.
      val chalk = Color.White.copy(alpha = 0.92f * lines.value)
      val sw = 1.6.dp.toPx()
      val lineStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = sw)
      drawPath(quad(0.04f, 0.06f, 0.96f, 0.96f), chalk, style = lineStyle)
      drawLine(chalk, pt(0.04f, 0.5f), pt(0.96f, 0.5f), sw)
      drawPath(quad(0.32f, 0.06f, 0.68f, 0.18f), chalk, style = lineStyle)
      drawPath(quad(0.30f, 0.84f, 0.70f, 0.96f), chalk, style = lineStyle)
      val centre = pt(0.5f, 0.5f)
      val rx = (pt(0.66f, 0.5f).x - centre.x)
      val ry = rx * 0.42f
      drawOval(chalk, Offset(centre.x - rx, centre.y - ry), Size(rx * 2, ry * 2), style = lineStyle)

      // The crest on the centre spot, painted flat onto the grass (squashed by the same
      // perspective) and landing with a small settle.
      val markH = ry * 1.45f
      val markW = markH * (mark.intrinsicSize.width / mark.intrinsicSize.height)
      val settle = 1.25f - 0.25f * crest.value
      withTransform({
        translate(centre.x - markW / 2f, centre.y - markH / 2f)
        scale(settle, settle * 0.92f, pivot = Offset(markW / 2f, markH / 2f))
      }) {
        with(mark) {
          draw(Size(markW, markH), alpha = crest.value.coerceIn(0f, 1f), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White))
        }
      }

      // Two floodlight masts at the far corners; their heads warm up once.
      for (side in listOf(-1f, 1f)) {
        val base = pt(if (side < 0) -0.02f else 1.02f, 0.02f)
        val headY = h * 0.08f
        drawLine(Color(0xFF9FD9B8), base, Offset(base.x, headY + 6.dp.toPx()), 1.6.dp.toPx())
        val headW = 18.dp.toPx(); val headH = 7.dp.toPx()
        val head = Offset(base.x - headW / 2f, headY)
        drawCircle(
          brush = Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.35f * lights.value), Color.Transparent),
            center = Offset(base.x, headY + headH / 2f), radius = 26.dp.toPx()
          ),
          radius = 26.dp.toPx(), center = Offset(base.x, headY + headH / 2f)
        )
        drawRoundRect(
          color = androidx.compose.ui.graphics.lerp(Color(0xFF3F8F65), Color(0xFFFFFBEB), lights.value),
          topLeft = head, size = Size(headW, headH),
          cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
        )
      }
    }

    Text(
      text = title,
      color = Color(0xFF0F172A),
      fontSize = 15.5.sp,
      fontWeight = FontWeight.ExtraBold,
      textAlign = TextAlign.Center,
      modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp)
    )
    Text(
      text = "The lights are on. Grounds show up here the moment one opens on Haraan.",
      color = Color(0xFF64748B),
      fontSize = 13.sp,
      lineHeight = 18.sp,
      textAlign = TextAlign.Center,
      modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp)
    )
    Spacer(modifier = Modifier.height(14.dp))
    Row(
      modifier = Modifier
        .height(40.dp)
        .clip(CircleShape)
        .background(blue)
        .clickable { onChangeLocation() }
        .padding(horizontal = 18.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
      Text(text = "Change location", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
    }
    Text(
      text = "Own a ground? List it on Haraan",
      color = PulseGreenInk,
      fontSize = 13.sp,
      fontWeight = FontWeight.Bold,
      modifier = Modifier
        .padding(top = 6.dp, bottom = 10.dp)
        .clip(RoundedCornerShape(8.dp))
        .clickable {
          runCatching {
            ctx.startActivity(
              android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://haraan.app/become-a-partner"))
            )
          }
        }
        .padding(horizontal = 10.dp, vertical = 8.dp)
    )
  }
}

/**
 * Events tab with nothing to show. An empty stage rather than a sad icon: the curtains part,
 * the spot comes on over a lone mic, and a ticket carrying the crest drops in — the room is
 * ready, the show just isn't listed yet. Same card family as [PulseNoVenues].
 *
 * [filterLabel] is the active category or search ("Comedy", "“karaoke”"); when set, the
 * copy names it and the button clears it instead of pointing at hosting.
 */
@Composable
private fun EventsNoShows(
  filterLabel: String?,
  searchQuery: String,
  onClearFilter: () -> Unit,
) {
  val ctx = LocalContext.current
  val blue = Color(0xFF2563EB)
  val mark = painterResource(id = com.haraan.app.R.drawable.ic_haraan_ribbon_mark)

  // One entrance, never looping: curtains part, the spot warms up, then the ticket lands.
  val curtains = remember { Animatable(0f) }
  val spot = remember { Animatable(0f) }
  val ticket = remember { Animatable(0f) }
  LaunchedEffect(Unit) {
    curtains.animateTo(1f, tween(750, easing = FastOutSlowInEasing))
    launch { spot.animateTo(1f, tween(520)) }
    kotlinx.coroutines.delay(180)
    ticket.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 220f))
  }

  val q = searchQuery.trim()
  val filtered = filterLabel != null
  val title = when {
    q.isNotEmpty() -> "Nothing matches “$q”"
    filtered -> "No $filterLabel events right now"
    else -> "No events listed right now"
  }
  val body = when {
    q.isNotEmpty() -> "Try another name, venue or artist — or clear the search to see every show."
    filtered -> "Nothing on the bill for that yet. Everything else is one tap away."
    else -> "The stage is set. New shows land here the moment a host publishes one."
  }

  val cardShape = RoundedCornerShape(22.dp)
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 4.dp)
      .shadow(10.dp, cardShape, ambientColor = blue.copy(alpha = 0.18f), spotColor = blue.copy(alpha = 0.28f))
      .background(Color.White, cardShape)
      .border(1.5.dp, blue, cardShape)
      .padding(6.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(176.dp)
        .clip(RoundedCornerShape(17.dp))
    ) {
      val w = size.width
      val h = size.height
      val cx = w / 2f
      val warm = Color(0xFFFFF4D6)

      // Back wall of the hall.
      drawRect(Brush.verticalGradient(listOf(Color(0xFF15296B), Color(0xFF1E3A8A))))

      // Stage floor — a shallow trapezoid with boards running toward the back.
      val floorTop = h * 0.70f
      val floor = androidx.compose.ui.graphics.Path().apply {
        moveTo(w * 0.10f, floorTop); lineTo(w * 0.90f, floorTop); lineTo(w * 1.02f, h * 0.90f); lineTo(-w * 0.02f, h * 0.90f); close()
      }
      drawPath(floor, Brush.verticalGradient(listOf(Color(0xFF2B4FB8), Color(0xFF3563D2)), startY = floorTop, endY = h * 0.9f))
      for (i in 1..7) {
        val u = i / 8f
        drawLine(
          Color.White.copy(alpha = 0.07f),
          Offset(w * (0.10f + 0.80f * u), floorTop),
          Offset(w * (-0.02f + 1.04f * u), h * 0.90f),
          1.dp.toPx()
        )
      }
      // Front lip of the stage.
      drawRect(Color(0xFF142766), topLeft = Offset(0f, h * 0.90f), size = Size(w, h * 0.10f))
      drawLine(Color.White.copy(alpha = 0.18f), Offset(0f, h * 0.90f), Offset(w, h * 0.90f), 1.dp.toPx())

      // The spot: a soft cone from the rig down to a pool on the boards.
      val poolC = Offset(cx, h * 0.80f)
      val poolRx = w * 0.17f
      val poolRy = poolRx * 0.22f
      val cone = androidx.compose.ui.graphics.Path().apply {
        moveTo(cx - 7.dp.toPx(), h * 0.10f); lineTo(cx + 7.dp.toPx(), h * 0.10f)
        lineTo(cx + poolRx, poolC.y); lineTo(cx - poolRx, poolC.y); close()
      }
      drawPath(
        cone,
        Brush.verticalGradient(
          listOf(warm.copy(alpha = 0.05f * spot.value), warm.copy(alpha = 0.30f * spot.value)),
          startY = h * 0.10f, endY = poolC.y
        )
      )
      drawOval(
        brush = Brush.radialGradient(
          listOf(warm.copy(alpha = 0.75f * spot.value), warm.copy(alpha = 0f)),
          center = poolC, radius = poolRx
        ),
        topLeft = Offset(poolC.x - poolRx, poolC.y - poolRy), size = Size(poolRx * 2, poolRy * 2)
      )
      // Dust caught in the beam.
      for ((dx, dy, r) in listOf(Triple(-0.04f, 0.36f, 1.4f), Triple(0.05f, 0.47f, 1.1f), Triple(-0.02f, 0.58f, 1.6f), Triple(0.07f, 0.64f, 1.0f), Triple(-0.08f, 0.70f, 1.2f))) {
        drawCircle(warm.copy(alpha = 0.55f * spot.value), r.dp.toPx(), Offset(cx + w * dx, h * dy))
      }
      // The lamp itself, hanging from the rig.
      drawLine(Color(0xFF5B7FD0), Offset(cx - w * 0.30f, h * 0.06f), Offset(cx + w * 0.30f, h * 0.06f), 2.dp.toPx())
      drawRoundRect(
        color = androidx.compose.ui.graphics.lerp(Color(0xFF5B7FD0), Color(0xFFFFFBEB), spot.value),
        topLeft = Offset(cx - 9.dp.toPx(), h * 0.06f), size = Size(18.dp.toPx(), 8.dp.toPx()),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.5.dp.toPx())
      )

      // A lone mic stand in the pool — the act hasn't walked on yet.
      val steel = androidx.compose.ui.graphics.lerp(Color(0xFF7D98D8), Color(0xFFE8EEF9), spot.value)
      val sw = 2.dp.toPx()
      drawLine(steel, Offset(cx - 9.dp.toPx(), poolC.y), Offset(cx + 9.dp.toPx(), poolC.y), sw, cap = androidx.compose.ui.graphics.StrokeCap.Round)
      drawLine(steel, Offset(cx, poolC.y), Offset(cx, h * 0.47f), sw, cap = androidx.compose.ui.graphics.StrokeCap.Round)
      drawLine(steel, Offset(cx, h * 0.47f), Offset(cx + 7.dp.toPx(), h * 0.43f), sw, cap = androidx.compose.ui.graphics.StrokeCap.Round)
      val micPivot = Offset(cx + 9.dp.toPx(), h * 0.41f)
      withTransform({ rotate(-30f, pivot = micPivot) }) {
        drawRoundRect(
          steel, topLeft = Offset(cx + 4.dp.toPx(), h * 0.41f - 4.dp.toPx()), size = Size(12.dp.toPx(), 8.dp.toPx()),
          cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
        )
      }

      // Curtains, swagged back to the wings as `curtains` runs 0 → 1.
      val open = curtains.value
      for (side in listOf(-1f, 1f)) {
        val edgeX = if (side < 0) 0f else w
        val reach = w * (0.50f - 0.33f * open)   // how far into the stage the curtain still hangs
        val tieY = h * (0.62f + 0.06f * (1f - open))
        val inner = edgeX - side * reach
        val curtain = androidx.compose.ui.graphics.Path().apply {
          moveTo(edgeX, 0f)
          lineTo(inner, 0f)
          quadraticBezierTo(inner + side * reach * 0.10f, tieY * 0.55f, edgeX - side * reach * 0.42f, tieY)
          quadraticBezierTo(edgeX - side * reach * 0.30f, h * 0.80f, edgeX - side * reach * 0.48f, h * 0.90f)
          lineTo(edgeX, h * 0.90f)
          close()
        }
        drawPath(curtain, Brush.horizontalGradient(
          if (side < 0) listOf(Color(0xFF2F5FCF), Color(0xFF3B6FE0)) else listOf(Color(0xFF3B6FE0), Color(0xFF2F5FCF)),
          startX = minOf(edgeX, inner), endX = maxOf(edgeX, inner)
        ))
        // Folds.
        for (f in 1..3) {
          val fx = edgeX - side * reach * (f / 4f)
          drawLine(Color.White.copy(alpha = 0.10f), Offset(fx, 0f), Offset(edgeX - side * reach * (f / 4f) * 0.55f, tieY), 1.dp.toPx())
        }
        // Tie-back.
        drawCircle(Color(0xFFFFD27A).copy(alpha = 0.9f), 2.6.dp.toPx(), Offset(edgeX - side * reach * 0.42f, tieY))
      }
      // Valance across the top, scalloped.
      val valH = h * 0.10f
      drawRect(Color(0xFF2950C2), size = Size(w, valH))
      val scallops = 9
      val sW = w / scallops
      for (i in 0 until scallops) {
        drawOval(Color(0xFF2950C2), topLeft = Offset(i * sW, valH - sW * 0.22f), size = Size(sW, sW * 0.44f))
      }

      // The ticket, dropping in from above and settling at a tilt. Notched with a real
      // cut-out so the hall shows through, perforation line before the stub, crest on the face.
      val t = ticket.value
      val tW = 64.dp.toPx(); val tH = 34.dp.toPx()
      val tC = Offset(w * 0.80f, h * (0.12f + 0.30f * t))
      withTransform({
        rotate(-14f + 6f * (1f - t), pivot = tC)
        translate(tC.x - tW / 2f, tC.y - tH / 2f)
      }) {
        val body = androidx.compose.ui.graphics.Path().apply {
          addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, tW, tH, androidx.compose.ui.geometry.CornerRadius(5.dp.toPx())))
        }
        val notchX = tW * 0.70f
        val notches = androidx.compose.ui.graphics.Path().apply {
          addOval(androidx.compose.ui.geometry.Rect(Offset(notchX, 0f), 4.dp.toPx()))
          addOval(androidx.compose.ui.geometry.Rect(Offset(notchX, tH), 4.dp.toPx()))
        }
        val shape = androidx.compose.ui.graphics.Path().apply {
          op(body, notches, androidx.compose.ui.graphics.PathOperation.Difference)
        }
        drawPath(shape, Color.White, alpha = t.coerceIn(0f, 1f))
        var y = 6.dp.toPx()
        while (y < tH - 6.dp.toPx()) {
          drawLine(blue.copy(alpha = 0.45f * t.coerceIn(0f, 1f)), Offset(notchX, y), Offset(notchX, y + 2.dp.toPx()), 1.dp.toPx())
          y += 4.dp.toPx()
        }
        val markH = tH * 0.52f
        val markW = markH * (mark.intrinsicSize.width / mark.intrinsicSize.height)
        translate(notchX / 2f - markW / 2f, tH / 2f - markH / 2f) {
          with(mark) { draw(Size(markW, markH), alpha = t.coerceIn(0f, 1f), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(blue)) }
        }
        // Stub: three short "admit" bars.
        for (k in 0..2) {
          val by = tH * (0.32f + 0.18f * k)
          drawLine(blue.copy(alpha = 0.35f * t.coerceIn(0f, 1f)), Offset(notchX + 5.dp.toPx(), by), Offset(tW - 5.dp.toPx(), by), 1.6.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
      }
    }

    Text(
      text = title,
      color = Color(0xFF0F172A),
      fontSize = 15.5.sp,
      fontWeight = FontWeight.ExtraBold,
      textAlign = TextAlign.Center,
      modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp)
    )
    Text(
      text = body,
      color = Color(0xFF64748B),
      fontSize = 13.sp,
      lineHeight = 18.sp,
      textAlign = TextAlign.Center,
      modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp)
    )
    Spacer(modifier = Modifier.height(14.dp))
    Row(
      modifier = Modifier
        .height(40.dp)
        .clip(CircleShape)
        .background(blue)
        .clickable {
          if (filtered) onClearFilter()
          else runCatching {
            ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://haraan.app/become-a-partner")))
          }
        }
        .padding(horizontal = 18.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = if (filtered) "Show all events" else "Host an event on Haraan",
        color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold
      )
    }
    Spacer(modifier = Modifier.height(14.dp))
  }
}

@Composable
private fun GameHubVenuesSkeleton() {
  androidx.compose.foundation.lazy.LazyRow(
    contentPadding = PaddingValues(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxWidth(),
    userScrollEnabled = false
  ) {
    items(3) {
      Card(
        modifier = Modifier
          .width(220.dp)
          .premiumCardShadow(radius = UnifiedCornerRadius, ambient = 14.dp, contact = 2.dp),
        shape = RoundedCornerShape(UnifiedCornerRadius),
        colors = CardDefaults.cardColors(containerColor = Color.White),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          Box(Modifier.fillMaxWidth().height(140.dp).haraanShimmer())
          Column(
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Box(Modifier.fillMaxWidth(0.7f).height(14.dp).clip(RoundedCornerShape(4.dp)).haraanShimmer())
            Box(Modifier.fillMaxWidth(0.45f).height(12.dp).clip(RoundedCornerShape(4.dp)).haraanShimmer())
          }
        }
      }
    }
  }
}

// Personalized greeting header — avatar + "Hey {name}!" on the left, a tappable location line
// (Plus Code + place) below, and a unified line-icon utility row (chat / bell / calendar) on the
// right. Shared by Events + GameHub; `onDark` flips colors for the green hero vs light surfaces.
@Composable
private fun GreetingHeader(
  name: String,
  avatarUrl: String,
  locationState: com.haraan.app.data.LocationState,
  onDark: Boolean,
  onAvatarClick: () -> Unit,
  onLocationClick: () -> Unit,
  // Pulse's white panel: the utility icons sit in outlined circles on a whisper of blue and
  // the avatar gets a blue ring, matching the mobile web hero.
  outlinedIcons: Boolean = false,
  onChatClick: () -> Unit = {},
  onNotificationClick: () -> Unit = {},
  onCalendarClick: () -> Unit = {},
  // Real unread count from /api/notifications, kept fresh by NotificationUnreadSync.
  hasUnread: Boolean = com.haraan.app.data.NotificationUnread.count.collectAsState().value > 0,
  modifier: Modifier = Modifier,
) {
  val ink = if (onDark) Color.White else HaraanColors.TextPrimary
  // Location line sits on the mid-green gradient — keep it readable (was 0.72, too faint).
  val sub = if (onDark) Color.White.copy(alpha = 0.85f) else HaraanColors.TextSecondary
  val iconTint = if (onDark) Color.White.copy(alpha = 0.92f) else HaraanColors.TextPrimary.copy(alpha = 0.85f)
  val ringColor = if (onDark) Color.White.copy(alpha = 0.35f) else HaraanColors.BorderLight
  // Outlined wells: navy-on-white on a light header; frosted white on the blue band
  // (the same frosted-glass language as the login screen).
  val iconInk = when {
    outlinedIcons && onDark -> Color.White
    outlinedIcons -> Color(0xFF1E3A8A)
    else -> iconTint
  }
  val iconWell: Modifier = when {
    outlinedIcons && onDark ->
      Modifier.background(Color.White.copy(alpha = 0.16f), CircleShape).border(1.dp, Color.White.copy(alpha = 0.30f), CircleShape)
    outlinedIcons ->
      Modifier.background(Color.White, CircleShape).border(1.dp, Color(0xFFD3E1FA), CircleShape)
    else -> Modifier
  }

  val firstName = name.trim().substringBefore(' ').takeIf { it.isNotBlank() } ?: "there"

  // Location line: a place name people actually say ("Vontimitta, Kadapa"). Google plus codes
  // ("XRQ5+F66") read as machine output, so they're never shown — and any that slipped into a
  // saved area/city are dropped word by word.
  fun noPlusCode(s: String) = s.split(' ').filterNot { '+' in it }.joinToString(" ").trim().trim(',').trim()
  val resolved = locationState as? com.haraan.app.data.LocationState.Resolved
  val city = when (locationState) {
    is com.haraan.app.data.LocationState.Resolved ->
      noPlusCode(locationState.city).takeUnless { it.equals("Unknown", ignoreCase = true) }.orEmpty()
    com.haraan.app.data.LocationState.Locating -> "Locating…"
    else -> "Set location"
  }
  val area = noPlusCode(resolved?.area.orEmpty())
  val locationText = when {
    area.isNotBlank() && city.isNotBlank() && !area.equals(city, ignoreCase = true) -> "$area, $city"
    area.isNotBlank() -> area
    city.isNotBlank() -> city
    else -> "Location set"
  }

  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically
  ) {
    // Avatar — real photo with a subtle ring; initial-letter fallback when none.
    Box(
      modifier = Modifier
        .size(44.dp)
        .then(
          if (outlinedIcons) Modifier.border(1.5.dp, if (onDark) Color.White else Color(0xFF2563EB), CircleShape).padding(3.dp)
          else Modifier
        )
        .clip(CircleShape)
        .background(if (onDark) Color.White.copy(alpha = 0.14f) else HaraanColors.BorderLight)
        .border(1.5.dp, if (outlinedIcons) Color.Transparent else ringColor, CircleShape)
        .clickable { onAvatarClick() },
      contentAlignment = Alignment.Center
    ) {
      // Initial-letter fallback always sits underneath, so a blank OR failed/loading photo
      // still shows the letter instead of an empty circle (the "profile pic not showing" bug).
      Text(
        text = firstName.take(1).uppercase(),
        color = ink,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp
      )
      if (avatarUrl.isNotBlank()) {
        AsyncImage(
          model = avatarUrl,
          contentDescription = "Profile",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize().clip(CircleShape)
        )
      }
    }

    Spacer(modifier = Modifier.width(12.dp))

    // Name + location lockup.
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = "Hey $firstName!",
        color = ink,
        style = HaraanTypography.TitleLarge.copy(fontSize = 17.sp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Spacer(modifier = Modifier.height(2.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .clickable { onLocationClick() }
      ) {
        Text(
          text = locationText,
          color = sub,
          style = HaraanTypography.SectionSubtitle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.widthIn(max = 180.dp)
        )
        Icon(
          imageVector = Icons.Default.KeyboardArrowDown,
          contentDescription = "Change location",
          tint = sub,
          modifier = Modifier.size(18.dp)
        )
      }
    }

    // Utility icon row — one unified line-icon family (no emoji). Each icon sits in a 40dp
    // circular tap target (24dp glyph + padding) so the touch area clears the accessibility
    // minimum instead of being a bare 24dp hit box.
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(HaraanSpacing.Micro)
    ) {
      Box(
        modifier = Modifier
          .size(40.dp)
          .then(iconWell)
          .clip(CircleShape)
          .clickable { onChatClick() },
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Outlined.SupportAgent,
          contentDescription = "Customer care",
          tint = iconInk,
          modifier = Modifier.size(if (outlinedIcons) 20.dp else 24.dp)
        )
      }
      Box(
        modifier = Modifier
          .size(40.dp)
          .then(iconWell)
          .clip(CircleShape)
          .clickable { onNotificationClick() },
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Outlined.Notifications,
          contentDescription = "Notifications",
          tint = iconInk,
          modifier = Modifier.size(if (outlinedIcons) 20.dp else 24.dp)
        )
        if (hasUnread) {
          Box(
            modifier = Modifier
              .align(Alignment.Center)
              .offset(x = 9.dp, y = (-9).dp)
              .size(8.dp)
              .clip(CircleShape)
              .background(if (onDark) HaraanColors.GameHubDeep else Color.White)
              .padding(1.5.dp)
              .clip(CircleShape)
              .background(HaraanColors.LiveRed)
          )
        }
      }
      Box(
        modifier = Modifier
          .size(40.dp)
          .then(iconWell)
          .clip(CircleShape)
          .clickable { onCalendarClick() },
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Outlined.CalendarMonth,
          contentDescription = "Calendar",
          tint = iconInk,
          modifier = Modifier.size(if (outlinedIcons) 20.dp else 24.dp)
        )
      }
    }
  }
}

// Shared on-page section header for the GameHub list — title (+ optional subtitle below) on
// the left, an optional tappable action on the right. Replaces three hand-rolled, near-identical
// header blocks so spacing, type and color stay consistent and the "View all" link is real.
@Composable
private fun GameHubSectionHeader(
  title: String,
  subtitle: String? = null,
  actionText: String? = null,
  onActionClick: (() -> Unit)? = null,
  // Space ABOVE the title. Defaults to 12dp (separates from an unrelated previous section);
  // pass a smaller value when the header should BOND to what precedes it — e.g. the venues
  // header sits right under the sport-filter chips that filter it, so the standard 12dp left a
  // dead band there (the extra gap flagged on GameHub).
  topPadding: androidx.compose.ui.unit.Dp = 12.dp,
  // Optional small letterspaced caps line ABOVE the title (e.g. "NEAR VONTIMITTA") — the
  // editorial kicker a printed sports page puts over a heading, instead of a stats subtitle.
  eyebrow: String? = null,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      // Asymmetric padding: [topPadding] above (separates from the previous section) and none
      // below (bonds the title tightly to its own content) so sections read as groups.
      .padding(start = 16.dp, end = 16.dp, top = topPadding, bottom = 0.dp)
  ) {
    if (!eyebrow.isNullOrBlank()) {
      Text(
        text = eyebrow.uppercase(),
        color = PulseGreen,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.4.sp,
        // Tight line box so the kicker hugs the title below it.
        lineHeight = 12.sp,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
      )
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      // Link and title share a baseline (alignByBaseline below), not a centre line.
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = title,
        color = HaraanColors.TextPrimary,
        style = HaraanTypography.SectionTitle,
        // Long place names ("…near Rama Krishna Nagar") must not push the link off the row.
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
      )
      if (actionText != null && onActionClick != null) {
        // A plain text link, the way store/maps apps do it — the tinted pill with a chevron
        // read as a generated "action chip". Kept slim so it does not push the title row taller.
        Text(
          text = actionText,
          color = PulseGreen,
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier
            .alignByBaseline()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onActionClick() }
            .padding(horizontal = 6.dp, vertical = 2.dp),
        )
      }
    }
    if (!subtitle.isNullOrBlank()) {
      Text(
        text = subtitle,
        color = HaraanColors.TextSecondary,
        style = HaraanTypography.SectionSubtitle,
        modifier = Modifier.padding(top = 2.dp)
      )
    }
  }
}

// One curated feed card (For You / Trending), rendered for a `feed_section` home block.
// Image with optional badge, then title/subtitle/rating. A `match` link opens the match.
@Composable
private fun FeedCardView(
  card: com.haraan.app.data.FeedCard,
  onMatchClick: (String) -> Unit = {},
) {
  val feedCtx = LocalContext.current
  Card(
    modifier = Modifier
      // Fixed footprint so every "For you" card is identical — a title-only card and a
      // card with subtitle + rating no longer render at different heights in the row.
      .width(260.dp)
      .height(228.dp)
      .premiumCardShadow(radius = UnifiedCornerRadius)
      .clickable {
        // Central deep-link routing: match → in-app, url → browser, unknown → no-op.
        com.haraan.app.ui.openContentLink(feedCtx, card.linkType, card.linkId, onMatch = onMatchClick)
      },
    shape = RoundedCornerShape(UnifiedCornerRadius),
    colors = CardDefaults.cardColors(containerColor = Color.White),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(132.dp)
      ) {
        if (card.image.isNullOrBlank()) {
          // No creative supplied — a branded gradient + faint monogram instead of blank white.
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(
                Brush.linearGradient(listOf(HaraanColors.GameHubDeep, HaraanColors.GameHubGreen))
              ),
            contentAlignment = Alignment.Center,
          ) {
            Image(
              painter = painterResource(id = com.haraan.app.R.drawable.haraan_copy),
              contentDescription = null,
              colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White.copy(alpha = 0.55f)),
              contentScale = ContentScale.Fit,
              modifier = Modifier.size(44.dp),
            )
          }
        } else {
          HaraanImage(
            model = card.image,
            contentDescription = card.title,
            modifier = Modifier.fillMaxSize(),
          )
        }
        if (!card.badge.isNullOrBlank()) {
          Text(
            text = card.badge,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
              .align(Alignment.TopStart)
              .padding(10.dp)
              .background(HaraanColors.GameHubDeep, RoundedCornerShape(6.dp))
              .padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }
      Column(modifier = Modifier.fillMaxWidth().weight(1f).padding(12.dp)) {
        Text(
          text = card.title,
          color = HaraanColors.TextPrimary,
          style = HaraanTypography.TitleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!card.subtitle.isNullOrBlank()) {
          Text(
            text = card.subtitle,
            color = HaraanColors.TextSecondary,
            style = HaraanTypography.BodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
          )
        }
        if (!card.rating.isNullOrBlank()) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 6.dp),
          ) {
            Icon(
              imageVector = Icons.Default.Star,
              contentDescription = null,
              tint = Color(0xFFF5A623),
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = card.rating,
              color = HaraanColors.TextPrimary,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(start = 4.dp),
            )
          }
        }
      }
    }
  }
}

// One sponsored card in an `ad_strip` home block. Sponsor label + headline over a creative;
// tapping the CTA opens the ad's URL. Honest "Sponsored" marker so it never masquerades as content.
@Composable
private fun AdStripCard(ad: com.haraan.app.data.AdItem) {
  val adCtx = LocalContext.current
  Card(
    modifier = Modifier
      // Same width as the "For you" feed cards so the sponsored row lines up with them
      // instead of reading as a differently-sized strip.
      .width(260.dp)
      .premiumCardShadow(radius = UnifiedCornerRadius)
      .clickable { com.haraan.app.ui.openExternalUrl(adCtx, ad.ctaUrl) },
    shape = RoundedCornerShape(UnifiedCornerRadius),
    colors = CardDefaults.cardColors(containerColor = Color.White),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(120.dp)
      ) {
        HaraanImage(
          model = ad.image,
          contentDescription = ad.title,
          modifier = Modifier.fillMaxSize(),
        )
        Text(
          text = "Sponsored",
          color = Color.White,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.4.sp,
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(10.dp)
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
      Column(modifier = Modifier.padding(12.dp)) {
        if (!ad.sponsor.isNullOrBlank()) {
          Text(
            text = ad.sponsor.uppercase(),
            color = HaraanColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
          )
        }
        Text(
          text = ad.title,
          color = HaraanColors.TextPrimary,
          style = HaraanTypography.TitleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(top = 2.dp),
        )
        if (!ad.ctaText.isNullOrBlank()) {
          Text(
            text = ad.ctaText,
            color = HaraanColors.GameHubDeep,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(top = 8.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun ActionboardLiveStrip(
  match: com.haraan.app.data.LiveMatchRow,
  onClick: () -> Unit,
  /** Not started yet: the two sides only, no scores. */
  upcoming: Boolean = false,
) {
  // Real live match. Batting side leads the card (top row), mirroring the live list.
  val battingSecond = match.battingTeam == 2
  val topCode = com.haraan.app.ui.matches.teamShortCode(if (battingSecond) match.team2 else match.team1)
  val topName = if (battingSecond) match.team2 else match.team1
  val topScore = (if (battingSecond) match.score2 else match.score1).ifBlank { "0" }
  val topOvers = (if (battingSecond) match.overs2 else match.overs1)
  val botCode = com.haraan.app.ui.matches.teamShortCode(if (battingSecond) match.team1 else match.team2)
  val botName = if (battingSecond) match.team1 else match.team2
  val botScore = (if (battingSecond) match.score1 else match.score2)
  val botOvers = (if (battingSecond) match.overs1 else match.overs2)
  val botYetToBat = hasNotBatted(botScore, botOvers)
  // Team icon chosen at create time — uploaded logo URL wins, else the default emblem key.
  val topIcon = (if (battingSecond) match.team2Logo else match.team1Logo).ifBlank { if (battingSecond) match.team2Emblem else match.team1Emblem }
  val botIcon = (if (battingSecond) match.team1Logo else match.team2Logo).ifBlank { if (battingSecond) match.team1Emblem else match.team2Emblem }
  // The format only: each side's overs are already on its own row.
  val meta = match.competition.trim()

  // Flat content block — no nested bordered box. It lives directly inside the ActionBoard card
  // now, separated by a hairline divider, so the screen drops one level of container nesting.
  Column(modifier = Modifier.fillMaxWidth()) {
    androidx.compose.material3.HorizontalDivider(color = HaraanColors.BorderLight, thickness = 1.dp)
    Spacer(modifier = Modifier.height(10.dp))
    if (meta.isNotBlank()) {
      Text(meta, color = HaraanColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
      Spacer(modifier = Modifier.height(8.dp))
    }
    if (upcoming) {
      ActionboardLiveTeamRow(abbr = topCode, name = topName, score = "", overs = "", emphasize = true, iconRef = topIcon)
      Spacer(modifier = Modifier.height(6.dp))
      ActionboardLiveTeamRow(abbr = botCode, name = botName, score = "", overs = "", emphasize = true, iconRef = botIcon)
    } else {
    ActionboardLiveTeamRow(abbr = topCode, name = topName, score = topScore, overs = topOvers.takeIf { it.isNotBlank() }?.let { "($it)" } ?: "", emphasize = true, iconRef = topIcon)
    Spacer(modifier = Modifier.height(6.dp))
    ActionboardLiveTeamRow(abbr = botCode, name = botName, score = if (botYetToBat) "Yet to bat" else botScore.ifBlank { "0" }, overs = if (botYetToBat) "" else botOvers.takeIf { it.isNotBlank() }?.let { "($it)" } ?: "", emphasize = false, iconRef = botIcon)
    }
  }
}

/** "Starts 4:30 PM" today, "Starts tomorrow, 4:30 PM", else "Starts Fri 19 Dec, 4:30 PM". */
private fun startsLabel(epochSeconds: Long): String {
  val zone = java.time.ZoneId.systemDefault()
  val at = java.time.Instant.ofEpochSecond(epochSeconds).atZone(zone)
  val today = java.time.LocalDate.now(zone)
  val time = at.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH))
  return when (at.toLocalDate()) {
    today -> if (at.toInstant().isBefore(java.time.Instant.now())) "Starting soon" else "Starts $time"
    today.plusDays(1) -> "Starts tomorrow, $time"
    else -> "Starts " + at.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.ENGLISH)) + ", $time"
  }
}

@Composable
private fun ActionboardLiveTeamRow(
  abbr: String,
  name: String,
  score: String,
  overs: String,
  emphasize: Boolean,
  scoreScale: Float = 1f,
  iconRef: String = ""
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically
  ) {
    // Team icon chosen at create time (logo URL / emblem key), else monogram fallback.
    TeamLogo(team = abbr, logoUrl = iconRef, modifier = Modifier.size(24.dp))
    Spacer(modifier = Modifier.width(8.dp))
    // The team's own name, once. (The short code beside it read "POW POW" whenever a team's
    // name was already short.)
    Text(
      text = name.ifBlank { abbr },
      color = HaraanColors.TextPrimary,
      fontSize = 14.sp,
      fontWeight = if (emphasize) FontWeight.ExtraBold else FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f).padding(end = 6.dp)
    )
    // Trailing score column — right-aligned so the score's right edge sits on a
    // consistent vertical line across both team rows (Crex-style dense alignment).
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        text = score,
        color = HaraanColors.TextPrimary,
        fontSize = 15.sp,
        fontWeight = if (emphasize) FontWeight.ExtraBold else FontWeight.Bold,
        textAlign = TextAlign.End,
        style = TextStyle(fontFeatureSettings = "tnum"),
        modifier = Modifier.graphicsLayer { scaleX = scoreScale; scaleY = scoreScale }
      )
      // The overs column is always there (blank when unknown) so both scores line up.
      run {
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = overs,
          color = HaraanColors.TextMuted,
          fontSize = 11.sp,
          fontWeight = FontWeight.Medium,
          textAlign = TextAlign.Start,
          style = TextStyle(fontFeatureSettings = "tnum"),
          modifier = Modifier.widthIn(min = 44.dp)
        )
      }
    }
  }
}



/** Pill slide for the Events/Pulse switch: quick ease-out, no overshoot to wobble at the swap. */
private val TabPillSlideSpec = tween<androidx.compose.ui.unit.Dp>(durationMillis = 240, easing = FastOutSlowInEasing)

/**
 * Events and Pulse each render their own copy of the switch, so calling onTabSelected straight
 * away replaces the screen before the pill has moved, and the pill appears to teleport. This
 * slides the pill to [index] first and only hands the selection up once the slide has landed.
 * Returns the index the pill should show and the tap handler.
 */
@Composable
private fun rememberSlideThenSelect(
  selectedIndex: Int,
  keys: List<String>,
  onTabSelected: (String) -> Unit,
): Pair<Int, (Int) -> Unit> {
  var pending by remember { mutableStateOf<Int?>(null) }
  val scope = rememberCoroutineScope()
  val currentOnSelected by androidx.compose.runtime.rememberUpdatedState(onTabSelected)
  val select: (Int) -> Unit = { index ->
    if (index != selectedIndex && pending == null) {
      pending = index
      scope.launch {
        delay(250)
        currentOnSelected(keys[index])
        pending = null
      }
    }
  }
  return (pending ?: selectedIndex) to select
}

/**
 * Scroll-linked collapse for a lane header. Blocks wrapped in [collapseBy] report their natural
 * height; scrolling the feed up folds them (all together, by one [fraction]) before the feed
 * itself scrolls, and scrolling down unfolds them only once the feed is back at its top.
 */
internal class CollapsingHeaderState {
  private val natural = IntArray(4)
  private var collapsedPx by androidx.compose.runtime.mutableFloatStateOf(0f)
  private val maxPx: Float get() = natural.sum().toFloat()

  /** 0 = fully open, 1 = folded down to the pinned search bar. */
  val fraction: Float get() = if (maxPx <= 0f) 0f else (collapsedPx / maxPx).coerceIn(0f, 1f)

  internal fun report(slot: Int, height: Int) { natural[slot] = height }
  internal fun reset() { collapsedPx = 0f }

  val connection = object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
    override fun onPreScroll(
      available: androidx.compose.ui.geometry.Offset,
      source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
    ): androidx.compose.ui.geometry.Offset {
      val dy = available.y
      if (dy >= 0f) return androidx.compose.ui.geometry.Offset.Zero
      val next = (collapsedPx - dy).coerceAtMost(maxPx)
      val used = next - collapsedPx
      collapsedPx = next
      return androidx.compose.ui.geometry.Offset(0f, -used)
    }

    override fun onPostScroll(
      consumed: androidx.compose.ui.geometry.Offset,
      available: androidx.compose.ui.geometry.Offset,
      source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
    ): androidx.compose.ui.geometry.Offset {
      val dy = available.y
      if (dy <= 0f) return androidx.compose.ui.geometry.Offset.Zero
      val next = (collapsedPx - dy).coerceAtLeast(0f)
      val used = collapsedPx - next
      collapsedPx = next
      return androidx.compose.ui.geometry.Offset(0f, used)
    }
  }
}

@Composable
internal fun rememberCollapsingHeader(enabled: Boolean, resetKey: Any?): CollapsingHeaderState {
  val state = remember { CollapsingHeaderState() }
  // A new lane (or the collapse switching off) always starts fully open.
  LaunchedEffect(enabled, resetKey) { state.reset() }
  return state
}

/** Folds this block upward by the header's collapse fraction, clipped, sliding under what's above. */
internal fun Modifier.collapseBy(state: CollapsingHeaderState, slot: Int): Modifier =
  this
    .clipToBounds()
    .layout { measurable, constraints ->
      val placeable = measurable.measure(constraints.copy(minHeight = 0))
      state.report(slot, placeable.height)
      val h = (placeable.height * (1f - state.fraction)).toInt()
      layout(placeable.width, h) { placeable.place(0, h - placeable.height) }
    }

/**
 * Events / Pulse lane tabs — the ActionBoard Matches strip (CrexTabsSection) with two tabs.
 * They sit on the bottom edge of the light-blue header band: icon over label, blue when
 * selected, and one raised card filled with the page colour ([sheetColor]) that slides
 * between them, open at the bottom so the selected tab and the feed read as one sheet.
 * The lane tabs split the row equally, with larger icons and labels than the six-tab board.
 */
@Composable
private fun LaneTabs(
  selectedTab: String,
  onTabSelected: (String) -> Unit,
  sheetColor: Color,
  modifier: Modifier = Modifier,
  // On a dark band (Pulse green, Store black): white tabs, the selected one in the page colour
  // with [accent] ink.
  onDarkBand: Boolean = false,
  accent: Color = Color(0xFF2563EB),
) {
  data class Lane(val key: String, val title: String, val icon: ImageVector)
  val lanes = listOf(
    Lane("Events", "Events", Icons.Outlined.ConfirmationNumber),
    Lane("GameHub", "Pulse", Icons.Outlined.Stadium),
    Lane("Store", "Store", Icons.Outlined.Storefront),
  )
  // Navy on the soft blue band; the selected tab is cut from the page colour with [accent] ink.
  // On a dark band: white tabs.
  val ink = if (onDarkBand) Color.White.copy(alpha = 0.85f) else Color(0xFF1E293B)
  val edge = if (onDarkBand) Color.White.copy(alpha = 0.20f) else Color(0xFFB9CDF2)
  val selectedIndex = lanes.indexOfFirst { it.key == selectedTab }.coerceAtLeast(0)
  // Slide first, then swap the lane — each lane owns its own header, so swapping at once
  // would cut the slide off.
  val (shownIndex, select) = rememberSlideThenSelect(selectedIndex, lanes.map { it.key }, onTabSelected)

  Box(
    modifier = modifier
      .fillMaxWidth()
      .padding(top = 14.dp)
      .height(72.dp)
  ) {
    BoxWithConstraints(Modifier.matchParentSize()) {
    // Equal slots across the row.
    val slot = maxWidth / lanes.size
    val pos by animateDpAsState(
      targetValue = slot * shownIndex,
      // Emphasized easing — fast out, gentle settle (same as the Matches strip).
      animationSpec = tween(250, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)),
      label = "laneTabSlide",
    )
    Box(
      Modifier
        .offset(x = pos)
        .width(slot)
        .fillMaxHeight()
        .drawBehind {
          val r = 14.dp.toPx()
          val w = size.width
          val h = size.height
          val sheet = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, h)
            lineTo(0f, r)
            quadraticBezierTo(0f, 0f, r, 0f)
            lineTo(w - r, 0f)
            quadraticBezierTo(w, 0f, w, r)
            lineTo(w, h)
            close()
          }
          drawPath(sheet, sheetColor)
          // Hairline on the sides and top only — the bottom stays open into the feed.
          val rim = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, h)
            lineTo(0f, r)
            quadraticBezierTo(0f, 0f, r, 0f)
            lineTo(w - r, 0f)
            quadraticBezierTo(w, 0f, w, r)
            lineTo(w, h)
          }
          drawPath(rim, edge, style = Stroke(width = 1.dp.toPx()))
        }
    )
    }

    Row(Modifier.fillMaxSize()) {
      lanes.forEachIndexed { index, lane ->
        val isSelected = shownIndex == index
        val tabColor by androidx.compose.animation.animateColorAsState(
          targetValue = if (isSelected) accent else ink,
          animationSpec = tween(200),
          label = "laneTabColor",
        )
        Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
            ) { select(index) },
          contentAlignment = Alignment.TopCenter,
        ) {
          Column(
            modifier = Modifier.padding(top = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Icon(
              imageVector = lane.icon,
              contentDescription = null,
              tint = tabColor,
              modifier = Modifier.size(28.dp),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = lane.title,
              fontSize = 14.sp,
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              color = tabColor,
              maxLines = 1,
              softWrap = false,
            )
          }
        }
      }
    }
  }
}

/**
 * The lane header band: a soft, clear sky blue (light theme, navy text). Bluer than the old
 * grey-blue wash so it reads as a colour, but far from the full brand blue. The lane tabs
 * rise out of its bottom edge.
 */
private val LaneBand = Brush.verticalGradient(listOf(Color(0xFFA9CBFF), Color(0xFFD2E4FF)))

/** Pulse's green & white theme: a deep pitch green (not neon), a touch darker at the bottom. */
private val PulseGreen = Color(0xFF0F8A4E)
private val PulseGreenInk = Color(0xFF14532D)
private val PulseGreenTint = Color(0xFFE7F5ED)
private val PulseBand = Brush.verticalGradient(listOf(Color(0xFF0F8A4E), Color(0xFF0B6B3C)))

/**
 * "Made with ♥ in Andhra Pradesh" — the website's watermark (`.mwmark` in site/layout.blade.php),
 * drawn the same way: heavy, tight type in a faint slate ink, so it reads as a signature in
 * the background; only the heart carries colour.
 */
@Composable
internal fun MadeWithLoveMark(topPadding: androidx.compose.ui.unit.Dp = 40.dp) {
  val ink = Color(0xFF0F172A).copy(alpha = 0.11f)
  val style = androidx.compose.ui.text.TextStyle(
    fontFamily = com.haraan.app.ui.theme.PlusJakartaSans,
    fontWeight = FontWeight.ExtraBold,
    fontSize = 40.sp,
    lineHeight = 40.sp,
    letterSpacing = (-1.8).sp,
    color = ink,
  )
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 4.dp, top = topPadding, bottom = 8.dp)
      .semantics(mergeDescendants = true) { contentDescription = "Made with love in Andhra Pradesh" },
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text("Made with", style = style)
      Icon(
        imageVector = Icons.Filled.Favorite,
        contentDescription = null,
        tint = Color(0xFFE11D48).copy(alpha = 0.78f),
        modifier = Modifier.padding(start = 6.dp).size(34.dp),
      )
    }
    Text("in Andhra Pradesh", style = style)
  }
}

/**
 * The banner at the top of the ActionBoard, framed like the plan banner above it (22dp corners,
 * soft shadow, hairline edge). Haraan sponsors from /control win; otherwise Google fills it.
 * Collapsed to nothing until something has actually loaded, so there is never an empty card.
 * Re-checks /control every 30s while on screen, so sponsors <-> Google switch with no update.
 */
@Composable
private fun ActionBoardTopBanner(modifier: Modifier = Modifier) {
  val ctx = LocalContext.current
  var sponsors by remember { mutableStateOf<List<com.haraan.app.data.AdItem>>(emptyList()) }
  LaunchedEffect(Unit) {
    val repo = com.haraan.app.data.ContentRepository()
    while (true) {
      sponsors = runCatching {
        repo.getAds("actionboard_banner", com.haraan.app.data.TokenStore.getToken(ctx))
      }.getOrDefault(sponsors)
      delay(30_000)
    }
  }
  val googleUnit = if (sponsors.isEmpty()) com.haraan.app.data.RemoteConfigStore.config.ads.actionboardUnitId else null
  if (sponsors.isEmpty() && googleUnit == null) return

  val shape = RoundedCornerShape(12.dp)
  var googleLoaded by remember(googleUnit) { mutableStateOf(false) }
  val shown = sponsors.isNotEmpty() || googleLoaded
  Box(
    modifier = modifier
      .fillMaxWidth()
      .then(if (shown) Modifier else Modifier.height(1.dp).alpha(0f))
      .shadow(10.dp, shape, ambientColor = Color.Black.copy(alpha = 0.06f), spotColor = Color(0xFF1D4ED8).copy(alpha = 0.16f))
      .clip(shape)
      .background(Color.White)
      .border(1.dp, Color(0xFFDCE4F2), shape),
  ) {
    if (sponsors.isNotEmpty()) {
      Box(Modifier.fillMaxWidth().height(PULSE_BANNER_HEIGHT.dp)) {
        PulseBannerPager(slides = sponsors.map { PulseBannerSlide.Remote(it) }, shape = shape, paused = false)
      }
    } else if (googleUnit != null) {
      Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(
          "ADVERTISEMENT",
          color = HaraanColors.TextSecondary.copy(alpha = 0.7f),
          fontSize = 9.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 1.sp,
          modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        )
        com.haraan.app.ui.ads.PulseGoogleBanner(
          unitId = googleUnit,
          heightDp = 90,
          onLoaded = { googleLoaded = it },
          modifier = Modifier.fillMaxWidth(),
          // 16dp page margins + 10dp card padding, each side.
          horizontalInsetDp = 52,
        )
      }
    }
  }
}

/** One page of the Pulse banner strip. */
private sealed interface PulseBannerSlide {
  /** A banner booked in /control → Ads (placement "pulse_banner"). Opens its CTA link. */
  data class Remote(val ad: com.haraan.app.data.AdItem) : PulseBannerSlide
  /** Haraan's own banner, written from real data on the screen (live match, venue prices). */
  data class House(val kicker: String, val title: String, val subtitle: String, val onClick: () -> Unit) : PulseBannerSlide
  /** A real bookable venue near the user — its own photo and facts, opened on tap. */
  data class Venue(
    val place: String, val name: String, val photo: String, val sport: String,
    val distance: String, val price: Int, val rating: String, val onClick: () -> Unit,
  ) : PulseBannerSlide
}

/** One page of the Pulse spotlight carousel. */
private data class PulseSpot(
  val kicker: String, val title: String, val subtitle: String?, val image: String, val onClick: () -> Unit,
  // A Haraan-drawn campaign page (e.g. the Store slide) instead of a photo banner.
  val custom: (@Composable () -> Unit)? = null,
)

/** One Store product for the Pulse Store slide: its photo and sport. */
private data class PulseStorePick(val image: String, val sport: String, val title: String, val category: String = "")

/**
 * The frame every Haraan banner shares, laid out like a printed poster: light stone ground
 * with faint court arcs, one big line, a short second line, one green key, then the
 * banner's own picture in the space below.
 */
@Composable
private fun PulsePoster(
  headline: String,
  cta: String,
  onOpen: () -> Unit,
  subline: @Composable () -> Unit,
  picture: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
  Box(
    Modifier
      .fillMaxSize()
      .background(Brush.verticalGradient(listOf(Color(0xFFF4F4F1), Color(0xFFE6E7E2))))
      .clickable(onClick = onOpen)
  ) {
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
      val line = Color(0xFF0F172A).copy(alpha = 0.06f)
      val sw = 1.5.dp.toPx()
      for (k in 0..3) {
        val r = size.height * (0.28f + 0.16f * k)
        drawCircle(line, r, androidx.compose.ui.geometry.Offset(-size.height * 0.05f, size.height * 0.12f), style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
        drawCircle(line, r, androidx.compose.ui.geometry.Offset(size.width + size.height * 0.05f, size.height * 0.12f), style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
      }
    }
    Column(
      Modifier.fillMaxSize().padding(top = 12.dp, bottom = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        headline,
        color = Color(0xFF0B0F14),
        fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp, lineHeight = 24.sp,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 14.dp),
      )
      Box(Modifier.padding(top = 3.dp)) { subline() }
      Row(
        Modifier
          .padding(top = 8.dp)
          .height(30.dp)
          .background(PulseGreen, CircleShape)
          .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(cta, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(6.dp))
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
      }
      Spacer(Modifier.height(10.dp))
      Box(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp), content = picture)
    }
  }
}

@Composable
private fun PosterSubline(text: String) {
  Text(text, color = Color(0xFF3F4652), fontSize = 12.5.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/**
 * Haraan Store: each real Store product laid on its own sport's surface, and where it is
 * bought said with Amazon's own mark (the products are Amazon Associate links).
 */
@Composable
private fun PulseStoreSlide(picks: List<PulseStorePick>, onOpen: () -> Unit) {
  PulsePoster(
    headline = "Ready for your next game?",
    cta = "Shop the Haraan Store",
    onOpen = onOpen,
    subline = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Gear for every sport · Buy on", color = Color(0xFF3F4652), fontSize = 12.5.sp, lineHeight = 16.sp, maxLines = 1)
        Spacer(Modifier.width(5.dp))
        Image(
          painter = painterResource(id = com.haraan.app.R.drawable.ic_amazon_mark),
          contentDescription = "Amazon",
          modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(3.dp))
        Text("amazon.in", color = Color(0xFF232F3E), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.2).sp, maxLines = 1)
      }
    },
  ) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      picks.take(5).forEach { p -> PulseGearTile(p, Modifier.weight(1f).fillMaxHeight()) }
    }
  }
}

/** The playing surface a sport's gear is laid on: base colours and how it is marked. */
private data class SportSurface(val top: Color, val bottom: Color, val stripes: Boolean, val mark: Int)

private fun sportSurface(sport: String): SportSurface = when (sport.lowercase()) {
  "cricket" -> SportSurface(Color(0xFF4A9A3C), Color(0xFF2E6E27), stripes = true, mark = 0)
  "football" -> SportSurface(Color(0xFF55A83F), Color(0xFF357A2A), stripes = true, mark = 2)
  "badminton" -> SportSurface(Color(0xFF2F8C5A), Color(0xFF1D6941), stripes = false, mark = 1)
  "pickleball" -> SportSurface(Color(0xFF3C7F5C), Color(0xFF285E43), stripes = false, mark = 1)
  "tennis" -> SportSurface(Color(0xFF3473B8), Color(0xFF23558D), stripes = false, mark = 1)
  "table_tennis" -> SportSurface(Color(0xFF24457F), Color(0xFF16305C), stripes = false, mark = 3)
  "basketball" -> SportSurface(Color(0xFFCF6232), Color(0xFFA6461F), stripes = false, mark = 2)
  "volleyball" -> SportSurface(Color(0xFFE2953F), Color(0xFFBC6F26), stripes = false, mark = 1)
  "kabaddi" -> SportSurface(Color(0xFFC9773E), Color(0xFF9E5729), stripes = false, mark = 3)
  else -> SportSurface(Color(0xFF474D57), Color(0xFF2B2F36), stripes = false, mark = 0)
}

/** Paints a sport's surface: base colours, mowing stripes on turf, its white line. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSportSurface(surf: SportSurface) {
  drawRect(Brush.verticalGradient(listOf(surf.top, surf.bottom)))
  if (surf.stripes) {
    val band = size.width / 3f
    for (i in 0 until 3 step 2) drawRect(Color.White.copy(alpha = 0.06f), androidx.compose.ui.geometry.Offset(band * i, 0f), Size(band, size.height))
  }
  val white = Color.White.copy(alpha = 0.85f)
  val sw = 2.dp.toPx()
  when (surf.mark) {
    1 -> drawLine(white, androidx.compose.ui.geometry.Offset(0f, size.height * 0.52f), androidx.compose.ui.geometry.Offset(size.width, size.height * 0.40f), sw)
    2 -> drawCircle(white, size.width * 0.62f, androidx.compose.ui.geometry.Offset(size.width * 1.05f, size.height * 1.02f), style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
    3 -> drawLine(white, androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * 0.3f), androidx.compose.ui.geometry.Offset(size.width / 2f, size.height), sw)
    else -> {}
  }
  // Light falls from above: a touch of shade at the foot of the tile.
  drawRect(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.18f)))
}

/**
 * One gear tile: the sport's surface (turf with mowing stripes, or a court with its white
 * line), the sport named in white at the top, and the real product laid on it — its white
 * catalogue background cut away so it sits on the surface with a soft shadow.
 */
@Composable
private fun PulseGearTile(pick: PulseStorePick, modifier: Modifier) {
  val surf = sportSurface(pick.sport)
  val cut = rememberProductCutout(pick.image)
  Box(modifier.clip(RoundedCornerShape(9.dp))) {
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { drawSportSurface(surf) }
    if (cut != null) {
      Box(Modifier.fillMaxSize().padding(start = 6.dp, end = 6.dp, top = 22.dp, bottom = 6.dp)) {
        // Shadow: the same silhouette in black, nudged down-right and softened.
        Image(
          bitmap = cut,
          contentDescription = null,
          contentScale = ContentScale.Fit,
          colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.Black.copy(alpha = 0.32f)),
          modifier = Modifier.fillMaxSize().offset(x = 2.dp, y = 3.dp).blur(3.dp),
        )
        Image(
          bitmap = cut,
          contentDescription = pick.title,
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
    Text(
      sportDisplayName(pick.sport),
      color = Color.White,
      // Five tiles share a narrow banner: sized in dp (and a hair tighter) so "Badminton" and
      // "Volleyball" fit whole on a 360 dp phone instead of reading "Badmi…".
      fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { 10.5.dp.toSp() }, fontWeight = FontWeight.ExtraBold,
      letterSpacing = (-0.2).sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
      style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.35f), androidx.compose.ui.geometry.Offset(0f, 1f), 3f)),
      modifier = Modifier.align(Alignment.TopCenter).padding(top = 5.dp, start = 2.dp, end = 2.dp),
    )
  }
}

/**
 * Loads a Store product photo and cuts away its white catalogue background: a flood fill
 * from the edges over near-white pixels (so white inside the product — a ball's panels, a
 * shuttle's feathers behind its outline — stays), then crops to the product.
 */
@Composable
private fun rememberProductCutout(url: String): androidx.compose.ui.graphics.ImageBitmap? {
  val ctx = LocalContext.current
  val result by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(initialValue = null, url) {
    value = runCatching {
      val req = coil.request.ImageRequest.Builder(ctx).data(url).allowHardware(false).size(320).build()
      val d = (coil.Coil.imageLoader(ctx).execute(req) as? coil.request.SuccessResult)?.drawable
      val src = (d as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return@runCatching null
      kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { cutWhiteBackground(src) }?.asImageBitmap()
    }.getOrNull()
  }
  return result
}

private fun cutWhiteBackground(src: android.graphics.Bitmap): android.graphics.Bitmap? {
  val w = src.width; val h = src.height
  if (w < 4 || h < 4) return null
  val px = IntArray(w * h)
  src.copy(android.graphics.Bitmap.Config.ARGB_8888, false).getPixels(px, 0, w, 0, 0, w, h)
  fun nearWhite(c: Int): Boolean {
    val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
    // Only true catalogue white: a white ball's own panels sit at ~236-246 where they meet
    // the ground, so a looser cut ran inside the ball (seen on the Nivia football).
    return minOf(r, g, b) >= 248 && maxOf(r, g, b) - minOf(r, g, b) <= 8
  }
  val bg = BooleanArray(w * h)
  val queue = IntArray(w * h)
  var head = 0; var tail = 0
  fun seed(i: Int) { if (!bg[i] && nearWhite(px[i])) { bg[i] = true; queue[tail++] = i } }
  for (x in 0 until w) { seed(x); seed((h - 1) * w + x) }
  for (y in 0 until h) { seed(y * w); seed(y * w + w - 1) }
  while (head < tail) {
    val i = queue[head++]; val x = i % w; val y = i / w
    if (x > 0) seed(i - 1); if (x < w - 1) seed(i + 1)
    if (y > 0) seed(i - w); if (y < h - 1) seed(i + w)
  }
  var minX = w; var minY = h; var maxX = -1; var maxY = -1
  for (y in 0 until h) for (x in 0 until w) {
    val i = y * w + x
    if (bg[i]) { px[i] = 0; continue }
    // Feather the rim: a pale pixel touching the cut-away ground fades with its brightness.
    val touches = (x > 0 && bg[i - 1]) || (x < w - 1 && bg[i + 1]) || (y > 0 && bg[i - w]) || (y < h - 1 && bg[i + w])
    if (touches) {
      val c = px[i]; val lum = (((c shr 16) and 0xFF) + ((c shr 8) and 0xFF) + (c and 0xFF)) / 3
      val a = (255 - ((lum - 180).coerceIn(0, 75) * 255 / 75)).coerceIn(60, 255)
      px[i] = (a shl 24) or (c and 0xFFFFFF)
    }
    if (x < minX) minX = x; if (x > maxX) maxX = x; if (y < minY) minY = y; if (y > maxY) maxY = y
  }
  if (maxX < 0) return null
  val out = android.graphics.Bitmap.createBitmap(px, w, h, android.graphics.Bitmap.Config.ARGB_8888)
  return android.graphics.Bitmap.createBitmap(out, minX, minY, maxX - minX + 1, maxY - minY + 1)
}

/** One tile or card from a /control tile block. */
private data class PulseTile(
  val title: String, val subtitle: String, val cta: String, val image: String, val action: String, val url: String,
) {
  /** The key the parent's banner handler understands ("url:<link>" for links). */
  fun actionKey(): String = if (action == "url") "url:$url" else action
}

private fun parsePulseTiles(json: String?): List<PulseTile> = runCatching {
  val arr = org.json.JSONArray(json ?: return emptyList())
  (0 until arr.length()).map { arr.getJSONObject(it) }.map {
    PulseTile(it.optString("title"), it.optString("subtitle"), it.optString("cta"),
      it.optString("image"), it.optString("action"), it.optString("url"))
  }.filter { it.title.isNotBlank() && it.action.isNotBlank() && (it.action != "url" || it.url.startsWith("http")) }
}.getOrDefault(emptyList())

/** Photos of grounds near the player (their own listing photos) for tiles with no upload. */
private fun pulseFallbackPhotos(venues: List<VenueItem>): List<String> =
  venues.map { it.imageUrl }.filter { it.startsWith("http") || it.startsWith("/") }.distinct()
    .map { com.haraan.app.data.ApiConfig.mediaUrl(it) ?: it }

/** Which drawing a tile gets when /control gave it no photo. */
private fun PulseTile.art(): String = when (action) {
  "create_tournament" -> "trophy"
  "create_match" -> "scoreboard"
  "support" -> "chat"
  "invite" -> "squad"
  "store" -> "gear"
  "membership" -> "trophy"
  "events" -> "stadium"
  else -> if (listOf("venue", "turf", "ground", "court").any { title.contains(it, true) }) "stadium" else "court"
}

/**
 * Drawings for Pulse tiles and cards: one line colour plus one fill colour (two-tone, the
 * way printed sports posters are inked), round caps, on a 100x100 grid scaled into the box.
 */
@Composable
private fun PulseLineArt(kind: String, color: Color, modifier: Modifier = Modifier, weight: Float = 2.2f, fill: Color? = null) {
  androidx.compose.foundation.Canvas(modifier) {
    val u = minOf(size.width, size.height) / 100f
    val ox = (size.width - 100f * u) / 2f
    val oy = (size.height - 100f * u) / 2f
    fun M(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(ox + x * u, oy + y * u)
    val st = androidx.compose.ui.graphics.drawscope.Stroke(weight.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
    val thin = androidx.compose.ui.graphics.drawscope.Stroke((weight * 0.6f).dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
    fun poly(vararg pts: Float, close: Boolean = true) = androidx.compose.ui.graphics.Path().apply {
      moveTo(M(pts[0], pts[1]).x, M(pts[0], pts[1]).y)
      var i = 2; while (i < pts.size) { lineTo(M(pts[i], pts[i + 1]).x, M(pts[i], pts[i + 1]).y); i += 2 }
      if (close) close()
    }
    fun ink(path: androidx.compose.ui.graphics.Path, s: androidx.compose.ui.graphics.drawscope.Stroke = st, f: Color? = fill) {
      if (f != null) drawPath(path, f)
      drawPath(path, color, style = s)
    }
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, s: androidx.compose.ui.graphics.drawscope.Stroke = st) =
      drawLine(color, M(x1, y1), M(x2, y2), s.width, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    fun circle(x: Float, y: Float, r: Float, s: androidx.compose.ui.graphics.drawscope.Stroke = st, f: Color? = null) {
      if (f != null) drawCircle(f, r * u, M(x, y))
      drawCircle(color, r * u, M(x, y), style = s)
    }
    fun rect(x: Float, y: Float, w: Float, h: Float, r: Float = 3f, s: androidx.compose.ui.graphics.drawscope.Stroke = st, f: Color? = null) {
      if (f != null) drawRoundRect(f, M(x, y), Size(w * u, h * u), androidx.compose.ui.geometry.CornerRadius(r * u))
      drawRoundRect(color, M(x, y), Size(w * u, h * u), androidx.compose.ui.geometry.CornerRadius(r * u), style = s)
    }
    fun curve(x0: Float, y0: Float, cx: Float, cy: Float, x1: Float, y1: Float) = androidx.compose.ui.graphics.Path().apply {
      moveTo(M(x0, y0).x, M(x0, y0).y); quadraticTo(M(cx, cy).x, M(cx, cy).y, M(x1, y1).x, M(x1, y1).y)
    }
    when (kind) {
      "court" -> {
        // Floodlit ground: light beams from both towers, the outfield filled, pitch, stumps, fence.
        for (x in listOf(14f, 86f)) {
          drawPath(poly(x, 12f, if (x < 50) 30f else 70f, 92f, 50f, 92f),
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), startY = M(0f, 12f).y, endY = M(0f, 92f).y))
        }
        ink(poly(28f, 48f, 72f, 48f, 98f, 94f, 2f, 94f))
        ink(poly(44f, 48f, 56f, 48f, 64f, 94f, 36f, 94f), thin, color.copy(alpha = 0.18f))
        line(42f, 55f, 58f, 55f, thin); line(35f, 86f, 65f, 86f, thin)
        for (x in listOf(48f, 50f, 52f)) line(x, 48f, x, 55f, thin)
        for (x in listOf(14f, 86f)) { line(x, 48f, x, 12f); rect(x - 8f, 6f, 16f, 8f, 1.5f, f = fill); for (k in 0..2) circle(x - 4.5f + k * 4.5f, 10f, 1f, thin) }
        line(24f, 36f, 76f, 36f, thin); for (k in 0..6) line(26f + k * 8f, 36f, 26f + k * 8f, 48f, thin)
      }
      "trophy" -> {
        val cup = androidx.compose.ui.graphics.Path().apply {
          moveTo(M(30f, 16f).x, M(30f, 16f).y); lineTo(M(70f, 16f).x, M(70f, 16f).y)
          cubicTo(M(70f, 46f).x, M(70f, 46f).y, M(62f, 56f).x, M(62f, 56f).y, M(50f, 58f).x, M(50f, 58f).y)
          cubicTo(M(38f, 56f).x, M(38f, 56f).y, M(30f, 46f).x, M(30f, 46f).y, M(30f, 16f).x, M(30f, 16f).y); close()
        }
        ink(cup)
        drawPath(curve(30f, 23f, 14f, 24f, 33f, 44f), color, style = st)
        drawPath(curve(70f, 23f, 86f, 24f, 67f, 44f), color, style = st)
        line(50f, 58f, 50f, 70f); rect(38f, 70f, 24f, 8f, 2f, f = fill); rect(30f, 78f, 40f, 10f, 2f, f = fill)
        val star = androidx.compose.ui.graphics.Path(); for (i in 0..9) { val r = if (i % 2 == 0) 8f else 3.6f
          val ang = Math.toRadians((-90 + i * 36).toDouble()); val pt = M(50f + r * Math.cos(ang).toFloat(), 34f + r * Math.sin(ang).toFloat())
          if (i == 0) star.moveTo(pt.x, pt.y) else star.lineTo(pt.x, pt.y) }; star.close()
        drawPath(star, color); 
        line(18f, 10f, 22f, 14f, thin); line(82f, 10f, 78f, 14f, thin); line(50f, 4f, 50f, 9f, thin)
      }
      "scoreboard" -> {
        rect(8f, 14f, 84f, 54f, 5f, f = fill); line(8f, 28f, 92f, 28f, thin)
        for (k in 0..2) circle(18f + k * 6f, 21f, 1.4f, thin)
        rect(16f, 36f, 32f, 8f, 2f, thin, color.copy(alpha = 0.25f)); rect(16f, 50f, 24f, 8f, 2f, thin, color.copy(alpha = 0.25f))
        for ((x, y) in listOf(58f to 34f, 72f to 34f, 58f to 48f, 72f to 48f)) rect(x, y, 10f, 12f, 1.5f, thin)
        line(30f, 68f, 26f, 92f); line(70f, 68f, 74f, 92f); line(16f, 92f, 84f, 92f)
      }
      "stadium" -> {
        ink(curve(6f, 60f, 50f, 26f, 94f, 60f).apply { lineTo(M(86f, 70f).x, M(86f, 70f).y)
          quadraticTo(M(50f, 44f).x, M(50f, 44f).y, M(14f, 70f).x, M(14f, 70f).y); close() })
        drawPath(curve(20f, 76f, 50f, 56f, 80f, 76f), color, style = thin)
        for (k in 0..6) { val x = 17f + k * 11f; val t = 1f - kotlin.math.abs(x - 50f) / 44f; line(x, 60f - 17f * t, x, 70f - 13f * t, thin) }
        if (fill != null) drawOval(fill.copy(alpha = 0.6f), M(24f, 76f), Size(52f * u, 16f * u))
        drawOval(color, M(24f, 76f), Size(52f * u, 16f * u), style = st)
        line(50f, 76f, 50f, 92f, thin)
        line(90f, 56f, 90f, 12f); rect(83f, 6f, 14f, 8f, 1.5f, f = fill)
        line(2f, 94f, 98f, 94f)
      }
      "chat" -> {
        val b1 = androidx.compose.ui.graphics.Path().apply {
          addRoundRect(androidx.compose.ui.geometry.RoundRect(M(6f, 14f).x, M(6f, 14f).y, M(62f, 52f).x, M(62f, 52f).y, androidx.compose.ui.geometry.CornerRadius(9f * u)))
        }
        ink(b1); ink(poly(18f, 51f, 14f, 64f, 30f, 51f))
        for (k in 0..2) circle(22f + k * 12f, 33f, 2.6f, thin, color)
        val b2 = androidx.compose.ui.graphics.Path().apply {
          addRoundRect(androidx.compose.ui.geometry.RoundRect(M(38f, 50f).x, M(38f, 50f).y, M(92f, 82f).x, M(92f, 82f).y, androidx.compose.ui.geometry.CornerRadius(9f * u)))
        }
        drawPath(b2, color, style = st); drawPath(poly(78f, 81f, 86f, 92f, 70f, 81f, close = false), color, style = st)
        line(48f, 62f, 80f, 62f, thin); line(48f, 70f, 72f, 70f, thin)
        circle(82f, 22f, 9f, f = fill); line(78.5f, 32f, 85.5f, 32f); line(79.5f, 36f, 84.5f, 36f)
        line(82f, 4f, 82f, 8f, thin); line(95f, 22f, 98f, 22f, thin); line(92f, 12f, 94.5f, 9.5f, thin); line(70f, 12f, 67.5f, 9.5f, thin)
      }
      "squad" -> {
        for ((x, y, r) in listOf(Triple(22f, 38f, 9f), Triple(78f, 38f, 9f), Triple(50f, 30f, 11f))) {
          val body = androidx.compose.ui.graphics.Path().apply {
            moveTo(M(x - r * 2f, y + r * 4.6f).x, M(x - r * 2f, y + r * 4.6f).y)
            quadraticTo(M(x - r * 2f, y + r * 1.4f).x, M(x - r * 2f, y + r * 1.4f).y, M(x, y + r * 1.4f).x, M(x, y + r * 1.4f).y)
            quadraticTo(M(x + r * 2f, y + r * 1.4f).x, M(x + r * 2f, y + r * 1.4f).y, M(x + r * 2f, y + r * 4.6f).x, M(x + r * 2f, y + r * 4.6f).y)
            close()
          }
          // Back players first so the captain overlaps them.
          ink(body, f = if (x == 50f) fill else fill?.copy(alpha = 0.55f))
          circle(x, y, r, f = if (x == 50f) fill else fill?.copy(alpha = 0.55f))
          if (x == 50f) { line(44f, 56f, 56f, 56f, thin); line(50f, 50f, 50f, 62f, thin) }
        }
        line(2f, 94f, 98f, 94f)
      }
      "gear" -> {
        val bat = poly(31f, 10f, 37f, 10f, 37f, 32f, 43f, 37f, 43f, 86f, 34f, 94f, 25f, 86f, 25f, 37f, 31f, 32f)
        ink(bat, f = fill?.copy(alpha = 0.55f))
        rect(30f, 10f, 8f, 20f, 2f, thin, fill)
        for (k in 0..3) line(30f, 14f + k * 4.5f, 38f, 14f + k * 4.5f, thin)
        circle(70f, 78f, 15f, f = fill)
        drawPath(curve(55.4f, 75f, 70f, 80f, 84.6f, 75f), color, style = thin)
        drawPath(curve(55.4f, 81f, 70f, 86f, 84.6f, 81f), color, style = thin)
        for (k in 0..4) { val x = 60f + k * 5f; val y = 77.6f + 2.2f * (1f - kotlin.math.abs(x - 70f) / 14f); line(x, y, x, y + 3f, thin) }
        // stumps behind
        for (x in listOf(58f, 64f, 70f)) line(x, 30f, x, 62f, thin); line(56f, 30f, 72f, 30f, thin)
        line(2f, 94f, 98f, 94f)
      }
    }
  }
}

/** Faint net lines on a card's picture area, the way a court is marked behind the art. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNetLines(color: Color) {
  val step = 18.dp.toPx()
  var x = -size.height
  while (x < size.width) {
    drawLine(color, androidx.compose.ui.geometry.Offset(x, size.height), androidx.compose.ui.geometry.Offset(x + size.height, 0f), 1.dp.toPx())
    x += step
  }
}

/**
 * A green panel holding a 2x2 grid: a drawn floodlit ground with the panel's line on it, then
 * three white tiles — a title in caps, one plain line, and a small drawing of what it opens.
 */
@Composable
private fun PulseTilePanel(
  color: String?, heroImage: String?, heroText: String, tiles: List<PulseTile>,
  @Suppress("UNUSED_PARAMETER") fallbackPhoto: String?, onTile: (PulseTile) -> Unit,
) {
  val panel = runCatching { Color(android.graphics.Color.parseColor(color ?: "")) }.getOrDefault(PulseGreen)
  val cellShape = RoundedCornerShape(14.dp)
  Column(
    Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(panel).padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    val cells: List<PulseTile?> = listOf(null) + tiles
    cells.chunked(2).forEach { row ->
      Row(Modifier.fillMaxWidth().height(122.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        row.forEach { tile ->
          if (tile == null) {
            Box(Modifier.weight(1f).fillMaxHeight().clip(cellShape).border(1.dp, Color.White.copy(alpha = 0.18f), cellShape)) {
              if (!heroImage.isNullOrBlank()) {
                AsyncImage(model = heroImage, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f))))
              } else {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B7A43), Color(0xFF0A6B3B)))))
                PulseLineArt("court", Color.White, Modifier.fillMaxWidth().fillMaxHeight(0.78f).padding(horizontal = 4.dp).offset(y = 2.dp),
                  weight = 1.6f, fill = Color(0xFFB9F05A).copy(alpha = 0.28f))
              }
              Text(
                heroText, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 21.sp,
                letterSpacing = (-0.3).sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 10.dp, vertical = 8.dp),
              )
            }
          } else {
            Box(Modifier.weight(1f).fillMaxHeight().clip(cellShape).background(Color.White).clickable { onTile(tile) }) {
              Box(Modifier.align(Alignment.BottomEnd).offset(x = 22.dp, y = 22.dp).size(96.dp).background(Color(0xFFE3F4EA), CircleShape))
              PulseLineArt(tile.art(), PulseGreen, Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 6.dp).size(58.dp),
                weight = 1.7f, fill = Color(0xFFC9EBD7))
              Column(Modifier.fillMaxSize().padding(14.dp)) {
                Text(tile.title.uppercase(), color = PulseGreenInk, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold,
                  lineHeight = 17.sp, letterSpacing = 0.3.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (tile.subtitle.isNotBlank()) Text(tile.subtitle, color = Color(0xFF52606D), fontSize = 12.sp,
                  lineHeight = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.padding(top = 6.dp, end = 56.dp))
              }
            }
          }
        }
        if (row.size == 1) Spacer(Modifier.weight(1f))
      }
    }
  }
}

/**
 * Swipeable promo cards in green and white: the line in white, a white line drawing of what
 * the card opens over faint net lines (or the card's own photo from /control), and the button
 * as a darker strip along the bottom.
 */
@Composable
private fun PulsePromoCards(cards: List<PulseTile>, @Suppress("UNUSED_PARAMETER") photos: List<String>, onCard: (PulseTile) -> Unit) {
  // Two cards split the row exactly on the 16dp page margins, so their outer edges line up
  // with every section above; three or more scroll at a fixed width.
  val cardW = if (cards.size <= 2) ((LocalConfiguration.current.screenWidthDp - 32 - 12) / 2).dp else 206.dp
  androidx.compose.foundation.lazy.LazyRow(
    contentPadding = PaddingValues(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    userScrollEnabled = cards.size > 2,
  ) {
    items(cards.size) { i ->
      val card = cards[i]
      Column(
        Modifier.width(cardW).height(252.dp).clip(RoundedCornerShape(16.dp)).background(PulseGreen).clickable { onCard(card) },
      ) {
        Text(
          card.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 22.sp,
          letterSpacing = (-0.3).sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 2.dp),
        )
        Box(Modifier.fillMaxWidth().weight(1f)) {
          if (card.image.isNotBlank()) {
            AsyncImage(model = card.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
          } else {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
              drawNetLines(Color.White.copy(alpha = 0.06f))
              // A court edge sweeping in from the corner, as on a printed match poster.
              drawLine(Color.White.copy(alpha = 0.22f), androidx.compose.ui.geometry.Offset(0f, size.height * 0.30f),
                androidx.compose.ui.geometry.Offset(size.width, size.height * 0.86f), 3.dp.toPx())
            }
            PulseLineArt(card.art(), Color.White, Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.96f).padding(horizontal = 18.dp),
              weight = 2f, fill = Color(0xFFB9F05A).copy(alpha = 0.9f))
          }
        }
        Text(
          card.cta.ifBlank { "Open" }, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold,
          textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
          modifier = Modifier.fillMaxWidth().background(PulseGreenInk).padding(vertical = 12.dp, horizontal = 10.dp),
        )
      }
    }
  }
}

/** A venue photo, from the venue's own listing. */
@Composable
private fun VenuePhoto(ground: VenueItem, modifier: Modifier = Modifier) {
  AsyncImage(
    model = com.haraan.app.data.ApiConfig.mediaUrl(ground.imageUrl) ?: ground.imageUrl,
    contentDescription = ground.title, contentScale = ContentScale.Crop, modifier = modifier,
  )
}

/** Whose ground this is ("S3 Sports, Tirupati"), small, over the photo. */
@Composable
private fun PhotoCredit(ground: VenueItem, modifier: Modifier = Modifier) {
  Text(
    ground.title,
    color = Color.White.copy(alpha = 0.9f), fontSize = 10.sp,
    maxLines = 1, overflow = TextOverflow.Ellipsis,
    modifier = modifier.background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
  )
}

/** Invite 1: a real ground near the player, full bleed; the line low on the left. */
@Composable
private fun PulseGroundSlide(ground: VenueItem, onOpen: () -> Unit) {
  Box(Modifier.fillMaxSize().background(Color(0xFF1B2430)).clickable(onClick = onOpen)) {
    VenuePhoto(ground, Modifier.fillMaxSize())
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))))
    PhotoCredit(ground, Modifier.align(Alignment.TopEnd).padding(10.dp))
    Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.Bottom) {
      Column(Modifier.weight(1f)) {
        Text("Got a game this week?", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp)
        Text("Start the match on Haraan. Friends join with the code.", color = Color.White.copy(alpha = 0.88f),
          fontSize = 12.5.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 3.dp))
      }
      Spacer(Modifier.width(12.dp))
      Text(
        "Start a match", color = Color(0xFF111111), fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.background(Color.White, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 9.dp),
      )
    }
  }
}

/** Invite 2: white panel with the WhatsApp key on the left, another nearby ground on the right. */
@Composable
private fun PulseWhatsAppSlide(ground: VenueItem?, onOpen: () -> Unit) {
  // A fixed-height banner: its words are sized in dp so a bigger system font on a narrow phone
  // can't wrap "Invite on WhatsApp" onto a second line that the banner then cuts off.
  val d = androidx.compose.ui.platform.LocalDensity.current
  fun fixed(v: Float) = with(d) { v.dp.toSp() }
  Row(Modifier.fillMaxSize().background(Color.White).clickable(onClick = onOpen)) {
    Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.Center) {
      Text("Playing with friends?", color = Color(0xFF111B21), fontSize = fixed(20f), fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp, lineHeight = fixed(23f))
      Text("Get them on Haraan — scores and stats for the whole team.", color = Color(0xFF54656F),
        fontSize = fixed(12.5f), lineHeight = fixed(16f), maxLines = 2, modifier = Modifier.padding(top = 4.dp))
      Row(
        Modifier.padding(top = 10.dp).background(Color(0xFF25D366), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Image(painterResource(id = com.haraan.app.R.drawable.ic_whatsapp_mark), contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Invite on WhatsApp", color = Color.White, fontSize = fixed(12.5f), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
      }
    }
    if (ground != null) {
      Box(Modifier.weight(0.68f).fillMaxHeight()) {
        VenuePhoto(ground, Modifier.fillMaxSize())
        PhotoCredit(ground, Modifier.align(Alignment.BottomEnd).padding(8.dp))
      }
    }
  }
}

/** Store 1: Amazon navy on the left with the product's own name, its photo on white on the right. */
@Composable
private fun PulseStoreHeroSlide(product: PulseStorePick, onOpen: () -> Unit) {
  // Fixed-height banner: words in dp, so the Amazon key stays on one line on a narrow phone.
  val d = androidx.compose.ui.platform.LocalDensity.current
  fun fixed(v: Float) = with(d) { v.dp.toSp() }
  Row(Modifier.fillMaxSize().background(Color.White).clickable(onClick = onOpen)) {
    Column(
      Modifier.weight(1.1f).fillMaxHeight().background(Color(0xFF232F3E)).padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.Center,
    ) {
      Text("${sportDisplayName(product.sport)} · Haraan Store", color = Color(0xFFFF9900), fontSize = fixed(11f), fontWeight = FontWeight.Bold,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(product.title, color = Color.White, fontSize = fixed(18f), fontWeight = FontWeight.Bold, lineHeight = fixed(22f),
        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
      Row(
        Modifier.padding(top = 10.dp).background(Color(0xFFFFD814), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("See it on ", color = Color(0xFF0F1111), fontSize = fixed(12.5f), fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        Image(painterResource(id = com.haraan.app.R.drawable.ic_amazon_mark), contentDescription = "Amazon", modifier = Modifier.size(14.dp))
        Text(" amazon.in", color = Color(0xFF0F1111), fontSize = fixed(12.5f), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
      }
    }
    AsyncImage(model = product.image, contentDescription = product.title, contentScale = ContentScale.Fit,
      modifier = Modifier.weight(0.8f).fillMaxHeight().padding(12.dp))
  }
}

/**
 * The Pulse spotlight: full-width photo banners that move on by themselves every few
 * seconds, the next one peeking in at the right edge, page marks underneath. Pauses while
 * the finger is on it. Draws nothing when there is nothing real to show.
 */
@Composable
private fun PulseSpotlight(spots: List<PulseSpot>) {
  if (spots.isEmpty()) return
  val n = spots.size
  val pageCount = if (n > 1) 10_000 else 1
  val pager = rememberPagerState(initialPage = if (n > 1) 5_000 - 5_000 % n else 0) { pageCount }
  val dragged by pager.interactionSource.collectIsDraggedAsState()
  if (n > 1) {
    LaunchedEffect(pager.settledPage, dragged) {
      if (dragged) return@LaunchedEffect
      delay(4_000)
      pager.animateScrollToPage(pager.currentPage + 1, animationSpec = tween(600, easing = FastOutSlowInEasing))
    }
  }
  val shape = RoundedCornerShape(20.dp)
  Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
    HorizontalPager(
      state = pager,
      contentPadding = PaddingValues(start = 16.dp, end = if (n > 1) 36.dp else 16.dp),
      pageSpacing = 10.dp,
      modifier = Modifier.fillMaxWidth().height(180.dp),
    ) { page ->
      val spot = spots[page % n]
      if (spot.custom != null) {
        Box(Modifier.fillMaxSize().clip(shape)) { spot.custom.invoke() }
      } else
      Box(
        Modifier
          .fillMaxSize()
          .clip(shape)
          .background(Color(0xFF0B6B3C))
          .clickable(onClick = spot.onClick)
      ) {
        AsyncImage(
          model = spot.image,
          contentDescription = spot.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        // Ink rising from the bottom so the words read over any photo.
        Box(
          Modifier.fillMaxSize().background(
            Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.10f), 0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.80f))
          )
        )
        if (spot.kicker.isNotBlank()) {
          Text(
            text = spot.kicker.uppercase(),
            color = Color.White,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
              .align(Alignment.TopStart)
              .padding(12.dp)
              .background(Color.Black.copy(alpha = 0.42f), RoundedCornerShape(6.dp))
              .padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        Row(
          modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 16.dp, end = 14.dp, bottom = 14.dp),
          verticalAlignment = Alignment.Bottom,
        ) {
          Column(Modifier.weight(1f)) {
            Text(
              text = spot.title,
              color = Color.White,
              fontSize = 20.sp,
              fontWeight = FontWeight.ExtraBold,
              lineHeight = 24.sp,
              letterSpacing = (-0.3).sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (!spot.subtitle.isNullOrBlank()) {
              Text(
                text = spot.subtitle,
                color = Color.White.copy(alpha = 0.86f),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
              )
            }
          }
          Spacer(Modifier.width(10.dp))
          Box(
            Modifier.size(38.dp).background(Color.White, CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = PulseGreen, modifier = Modifier.size(18.dp))
          }
        }
      }
    }
    if (n > 1) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        horizontalArrangement = Arrangement.Center,
      ) {
        val current = pager.currentPage % n
        repeat(n) { i ->
          val w by animateDpAsState(if (i == current) 18.dp else 6.dp, tween(280), label = "spotDot")
          Box(
            Modifier
              .padding(horizontal = 2.5.dp)
              .size(width = w, height = 6.dp)
              .clip(CircleShape)
              .background(if (i == current) PulseGreen else Color(0xFFCBD5E1))
          )
        }
      }
    }
  }
}

private const val PULSE_BANNER_HEIGHT = 84

/**
 * The scrolling banner strip above the sport filters. Order of who fills it:
 * 1. Haraan banners from /control (placement "pulse_banner") — auto-scrolling pages.
 * 2. Otherwise a Google AdMob banner (/control → Marketing → Ad networks → Pulse unit), drawn
 *    over Haraan's own house slides, so a "no fill" from Google leaves the house slides showing.
 * 3. Otherwise the house slides alone. Nothing at all when there is nothing true to say.
 */
@Composable
private fun PulseBannerStrip(slides: List<PulseBannerSlide>, googleUnitId: String?) {
  if (slides.isEmpty() && googleUnitId == null) return
  var googleLoaded by remember(googleUnitId) { mutableStateOf(false) }
  val shape = RoundedCornerShape(18.dp)
  // Until Google actually fills it, the strip takes no room: an empty 84dp band read as a
  // layout gap between the spotlight and the venues. The ad still loads underneath.
  val stripH by animateDpAsState(
    if (slides.isNotEmpty() || googleLoaded) PULSE_BANNER_HEIGHT.dp else 0.dp, tween(280), label = "pulseStripH",
  )
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
      .height(stripH)
      .clip(shape)
      .background(if (googleLoaded) Color.White else Color.Transparent)
  ) {
    if (slides.isNotEmpty()) PulseBannerPager(slides = slides, shape = shape, paused = googleLoaded)
    if (googleUnitId != null) {
      com.haraan.app.ui.ads.PulseGoogleBanner(
        unitId = googleUnitId,
        heightDp = PULSE_BANNER_HEIGHT,
        onLoaded = { googleLoaded = it },
        modifier = Modifier.align(Alignment.Center).requiredHeight(PULSE_BANNER_HEIGHT.dp),
      )
    }
  }
}

@Composable
private fun PulseBannerPager(slides: List<PulseBannerSlide>, shape: androidx.compose.ui.graphics.Shape, paused: Boolean) {
  val n = slides.size
  // A long virtual run so the strip wraps forward (…3 → 1 → 2…) instead of rewinding.
  val pageCount = if (n > 1) 10_000 else 1
  val pager = rememberPagerState(initialPage = if (n > 1) 5_000 - 5_000 % n else 0) { pageCount }
  val dragged by pager.interactionSource.collectIsDraggedAsState()
  if (n > 1 && !paused) {
    LaunchedEffect(pager.settledPage, dragged) {
      if (dragged) return@LaunchedEffect
      delay(4_500)
      pager.animateScrollToPage(pager.currentPage + 1, animationSpec = tween(520, easing = FastOutSlowInEasing))
    }
  }
  Box(Modifier.fillMaxSize()) {
    HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), pageSpacing = 10.dp) { page ->
      when (val s = slides[page % n]) {
        is PulseBannerSlide.Venue -> PulseVenueSlide(s, shape)
        else -> PulseBannerPage(s, shape)
      }
    }
    if (n > 1) {
      val onLight = slides.first() is PulseBannerSlide.Venue
      // Page marks: the current one stretches into a short bar, like a story strip.
      Row(
        modifier = Modifier.align(Alignment.BottomStart)
          .padding(start = if (onLight) (VENUE_PHOTO_W + 12).dp else 16.dp, bottom = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        val current = pager.currentPage % n
        repeat(n) { i ->
          val w by animateDpAsState(if (i == current) 14.dp else 5.dp, tween(260), label = "pulseBannerDot")
          Box(
            Modifier
              .size(width = w, height = 4.dp)
              .clip(CircleShape)
              .background(
                if (onLight) PulseGreen.copy(alpha = if (i == current) 0.9f else 0.22f)
                else Color.White.copy(alpha = if (i == current) 0.95f else 0.45f)
              )
          )
        }
      }
    }
  }
}

@Composable
private fun PulseBannerPage(slide: PulseBannerSlide, shape: androidx.compose.ui.graphics.Shape) {
  val ctx = LocalContext.current
  val kicker: String
  val title: String
  val subtitle: String?
  val image: String?
  val onClick: () -> Unit
  when (slide) {
    is PulseBannerSlide.Remote -> {
      val ad = slide.ad
      // A paid slot says so — "Sponsored", plus who paid when /control names them.
      kicker = listOfNotNull("Sponsored", ad.sponsor?.takeIf { it.isNotBlank() }).joinToString(" · ")
      title = ad.title
      subtitle = ad.subtitle ?: ad.ctaText
      image = ad.image
      onClick = {
        ad.ctaUrl?.takeIf { it.startsWith("http", ignoreCase = true) }?.let { url ->
          runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
        }
      }
    }
    is PulseBannerSlide.House -> {
      kicker = slide.kicker; title = slide.title; subtitle = slide.subtitle; image = null; onClick = slide.onClick
    }
    is PulseBannerSlide.Venue -> { PulseVenueSlide(slide, shape); return }
  }
  val haraanMark = painterResource(id = com.haraan.app.R.drawable.ic_haraan_ribbon_mark)
  Box(
    modifier = Modifier
      .fillMaxSize()
      .clip(shape)
      .background(PulseBand)
      .clickable(onClick = onClick)
  ) {
    if (image != null) {
      AsyncImage(
        model = image,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
      // Ink from the left so the words stay readable over any photo.
      Box(
        Modifier.fillMaxSize().background(
          Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.74f), 0.75f to Color.Black.copy(alpha = 0.05f))
        )
      )
    } else {
      // House slides: the big H, cropped off the right edge — the same mark as the strip below.
      androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val h = size.height * 1.5f
        val w = h * (37.44f / 43f)
        translate(left = size.width - w * 0.72f, top = (size.height - h) / 2f) {
          with(haraanMark) { draw(Size(w, h), alpha = 0.12f) }
        }
      }
    }
    Column(
      modifier = Modifier
        .align(Alignment.CenterStart)
        .padding(start = 16.dp, end = 68.dp, bottom = 8.dp),
    ) {
      Text(
        text = kicker.uppercase(),
        color = Color.White.copy(alpha = 0.8f),
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
        lineHeight = 12.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = title,
        color = Color.White,
        fontSize = 16.sp,
        fontWeight = FontWeight.ExtraBold,
        lineHeight = 20.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 2.dp),
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          color = Color.White.copy(alpha = 0.86f),
          fontSize = 12.sp,
          lineHeight = 15.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    // Same white disc + green arrow as the venue cards' Book button.
    Box(
      modifier = Modifier
        .align(Alignment.CenterEnd)
        .padding(end = 16.dp)
        .size(36.dp)
        .background(Color.White, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
        contentDescription = null,
        tint = PulseGreen,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

private const val VENUE_PHOTO_W = 92

/**
 * A real venue in the strip: its own photo on the left, then what a player decides on —
 * name, sport, how far, what an hour costs — and a plain Book button. Drawn like the venue
 * cards below it, so it reads as a place you can go to, not as an advert.
 */
@Composable
private fun PulseVenueSlide(slide: PulseBannerSlide.Venue, shape: androidx.compose.ui.graphics.Shape) {
  Row(
    modifier = Modifier
      .fillMaxSize()
      .clip(shape)
      .background(Color.White)
      .border(1.dp, Color(0xFFE3E8EF), shape)
      .clickable(onClick = slide.onClick),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    AsyncImage(
      model = slide.photo,
      contentDescription = slide.name,
      contentScale = ContentScale.Crop,
      modifier = Modifier.width(VENUE_PHOTO_W.dp).fillMaxHeight().background(Color(0xFFEEF2F6)),
    )
    Column(
      Modifier.weight(1f).padding(start = 12.dp, end = 8.dp, bottom = 8.dp),
    ) {
      val near = listOfNotNull(
        slide.place.takeIf { it.isNotBlank() }?.let { "Near $it" } ?: "Near you",
        slide.distance.takeIf { it.isNotBlank() },
      ).joinToString(" · ")
      Text(
        near.uppercase(),
        color = PulseGreen, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
      )
      Text(
        slide.name,
        color = HaraanColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 19.sp,
        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp),
      )
      Row(verticalAlignment = Alignment.CenterVertically) {
        val r = slide.rating.toDoubleOrNull()?.takeIf { it > 0 }
        if (r != null) {
          Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(12.dp))
          Text(
            " ${"%.1f".format(r)} · ", color = HaraanColors.TextSecondary, fontSize = 12.sp,
          )
        }
        Text(
          "${slide.sport} · ₹${slide.price}/hr",
          color = HaraanColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
      }
    }
    Box(
      Modifier
        .padding(end = 12.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(PulseGreenTint)
        .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
      Text("Book", color = PulseGreenInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
  }
}

/** Store's black & white header band: near-black, a touch lighter at the bottom edge. */
private val StoreBand = Brush.verticalGradient(listOf(Color(0xFF0A0A0A), Color(0xFF18181B)))

@Composable
private fun GameHubSegmentedSwitch(
  selectedTab: String,
  onTabSelected: (String) -> Unit,
  modifier: Modifier = Modifier,
  // Light hero variant: a neutral track with a white active pill and dark text, instead of
  // the translucent-white-on-green treatment used on the old dark hero band.
  onLight: Boolean = false,
) {
  val tabs = listOf("Events" to "Events", "GameHub" to "Pulse", "Store" to "Store")
  val containerBg = if (onLight) Color(0xFFEEF2F8) else Color.White.copy(alpha = 0.15f)
  val activeBg = Color.White

  BoxWithConstraints(
    modifier = modifier
      .fillMaxWidth()
      .height(44.dp)
      .background(containerBg, RoundedCornerShape(22.dp))
      .padding(3.dp)
  ) {
    val containerWidth = maxWidth
    val tabWidth = containerWidth / tabs.size
    val selectedIndex = tabs.indexOfFirst { it.first == selectedTab }.coerceAtLeast(0)
    val (shownIndex, select) = rememberSlideThenSelect(selectedIndex, tabs.map { it.first }, onTabSelected)

    val indicatorOffset by animateDpAsState(
      targetValue = tabWidth * shownIndex,
      animationSpec = TabPillSlideSpec,
      label = "SwitchSliderOffset"
    )
    
    Box(modifier = Modifier.fillMaxSize()) {
      Box(
        modifier = Modifier
          .offset(x = indicatorOffset)
          .width(tabWidth)
          .fillMaxHeight()
          // Soft lift so the active chip reads as a crafted physical pill on the header.
          // Lighter spot/ambient than before — on the dark-green band a heavy black shadow
          // read as a muddy halo; this keeps the lift but cleans the edge.
          .shadow(4.dp, RoundedCornerShape(19.dp), ambientColor = Color.Black.copy(0.10f), spotColor = Color.Black.copy(0.16f))
          .background(activeBg, RoundedCornerShape(19.dp))
      )
      
      Row(modifier = Modifier.fillMaxSize()) {
        tabs.forEachIndexed { index, (_, label) ->
          val isSelected = index == shownIndex
          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxHeight()
              .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null
              ) { select(index) },
            contentAlignment = Alignment.Center
          ) {
            val labelColor by animateColorAsState(
              targetValue = when {
                // Lane deep accent (#1E3A8A by default); ink if a campaign's is too light for the white pill.
                isSelected -> LocalSectionTheme.current.deep
                  .takeIf { SectionTheme.contrastRatio(it, Color.White) >= SectionTheme.MIN_TEXT_CONTRAST }
                  ?: HaraanColors.TextPrimary
                onLight -> HaraanColors.TextSecondary
                else -> Color.White.copy(alpha = 0.75f)
              },
              animationSpec = tween(durationMillis = 180),
              label = "SwitchLabelColor"
            )
            Text(
              text = label,
              color = labelColor,
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PopularArenaCard(
  venue: VenueItem,
  onClick: () -> Unit,
  index: Int = 0
) {
  // The mobile web's reel card (.mhub__arena--v2): the photo sits in an inset frame, the card
  // carries the hero's fine blue edge, sports are words, and a real Book key closes the foot.
  val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val press by animateFloatAsState(
    targetValue = if (pressed) 1f else 0f,
    animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
    label = "venuePress"
  )
  // Staggered entrance — each card fades up with a small index-based delay.
  var appeared by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    kotlinx.coroutines.delay(index * 70L)
    appeared = true
  }
  val enter by animateFloatAsState(
    targetValue = if (appeared) 1f else 0f,
    animationSpec = spring(dampingRatio = 0.85f, stiffness = 220f),
    label = "venueEnter"
  )
  val blue = Color(0xFF2563EB)
  val cardShape = RoundedCornerShape(22.dp)
  Column(
    modifier = Modifier
      .width(244.dp)
      .graphicsLayer {
        // A press sinks the card 2dp and the Book key's lip closes with it.
        val s = 1f - 0.01f * press
        scaleX = s; scaleY = s
        alpha = enter
        translationY = (1f - enter) * 24f + press * 2.dp.toPx()
      }
      // A fine cool hairline and a soft neutral lift: the photo and the name carry the card,
      // not a saturated blue rim (the full lit rim read as "over glow").
      .shadow(8.dp, cardShape, ambientColor = Color.Black.copy(alpha = 0.06f), spotColor = Color.Black.copy(alpha = 0.14f))
      .background(Color.White, cardShape)
      .border(1.dp, Color(0xFFE4E4E7), cardShape)
      .clip(cardShape)
      .clickable(interactionSource = interaction, indication = null) { onClick() }
      .padding(6.dp)
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(138.dp)
        .clip(RoundedCornerShape(17.dp))
        .background(rememberShimmerBrush())
    ) {
      AsyncImage(
        model = venue.imageUrl,
        contentDescription = venue.title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().graphicsLayer { val z = 1f + 0.03f * press; scaleX = z; scaleY = z }
      )
      // A soft band of shade at the top so the white rating chip never floats on a bright sky.
      Box(
        Modifier
          .matchParentSize()
          .background(Brush.verticalGradient(0f to Color(0x380F172A), 0.34f to Color.Transparent))
      )
      val ratingValue = venue.rating.toFloatOrNull()
      if (ratingValue != null && ratingValue > 0f) {
        Row(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(8.dp)
            .shadow(2.dp, CircleShape)
            .background(Color.White.copy(alpha = 0.95f), CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(text = "★", color = HaraanColors.RatingGold, fontSize = 11.sp)
          Spacer(modifier = Modifier.width(3.dp))
          Text(text = venue.rating, color = HaraanColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
          // How many rated it, so a perfect score from two players doesn't pass as a verdict.
          if (venue.ratingsCount > 0) Text(text = " (${venue.ratingsCount})", color = HaraanColors.TextSecondary, fontSize = 11.sp)
        }
      }
    }

    Column(modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 11.dp, bottom = 4.dp)) {
      Text(
        text = venue.title,
        color = Color(0xFF0F172A),
        style = HaraanTypography.TitleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.2).sp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      // Where it is · how far — the distance only when there is one.
      val distanceText = venue.distance.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
        ?.let { if (it.endsWith("km") || it.endsWith(" m")) "$it away" else it }
      val meta = listOfNotNull(venue.location.takeIf { it.isNotBlank() }, distanceText).joinToString(" · ")
      if (meta.isNotBlank()) {
        Row(modifier = Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Outlined.LocationOn,
            contentDescription = null,
            tint = Color(0xFF94A3B8),
            modifier = Modifier.size(13.dp)
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = meta,
            color = Color(0xFF64748B),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
      // Sports as words (two, then +N) — a lone racket glyph read as a magnifier.
      val sports = venue.sports.ifEmpty { listOfNotNull(venue.category.takeIf { it.isNotBlank() }) }
        .map { sportDisplayName(it) }.distinct()
      if (sports.isNotEmpty()) {
        Row(
          modifier = Modifier.padding(top = 9.dp),
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          sports.take(2).forEach { sport ->
            Box(
              modifier = Modifier
                .height(22.dp)
                .background(PulseGreenTint, RoundedCornerShape(7.dp))
                .padding(horizontal = 8.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(text = sport, color = PulseGreenInk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
          }
          if (sports.size > 2) {
            Text(text = "+${sports.size - 2}", color = Color(0xFF64748B), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
          }
        }
      }

      // Foot: dashed rule, the price on its own baseline, and the Book key.
      Spacer(modifier = Modifier.height(11.dp))
      Box(
        Modifier
          .fillMaxWidth()
          .height(1.dp)
          .drawBehind {
            drawLine(
              color = Color(0xFFE2E8F0),
              start = Offset(0f, size.height / 2),
              end = Offset(size.width, size.height / 2),
              strokeWidth = 1.dp.toPx(),
              pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
            )
          }
      )
      Spacer(modifier = Modifier.height(10.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (venue.bookable) {
        Row(verticalAlignment = Alignment.Bottom) {
          Text(
            text = "₹" + "%,d".format(venue.price),
            color = Color(0xFF0F172A),
            fontWeight = FontWeight.ExtraBold,
            fontSize = 17.sp,
            letterSpacing = (-0.3).sp
          )
          Text(
            text = " /hr",
            color = Color(0xFF64748B),
            fontSize = 11.sp,
            modifier = Modifier.padding(bottom = 2.dp)
          )
        }
        } else {
          NotBookablePill()
        }
        // The key: blue like every action, with a 2dp lip under it that a press closes, and a
        // white round arrow that steps on.
        VenueActionKey(
          primary = venue.bookable,
          label = if (venue.bookable) "Book" else "View",
          press = press,
        )
      }
    }
  }
}

private val PulseSportKeys = listOf(
  "cricket", "football", "badminton", "pickleball", "basketball", "volleyball", "tennis", "table_tennis", "kabaddi",
)

/**
 * Pulse sport tabs: plain words on the page with a hairline under the row, the chosen sport
 * in ink with a short green rule under it — a listings filter bar, not a row of pills.
 * Only sports a nearby venue offers are listed ([offered]; null = all, while loading).
 * The selected sport always stays, so a filter can't vanish from under the user.
 */
@Composable
private fun PulseSportTabs(selected: String, onSelected: (String) -> Unit, offered: Set<String>?) {
  val keys = listOf("All") + PulseSportKeys.filter { offered == null || it in offered || it == selected }
  val listState = androidx.compose.foundation.lazy.rememberLazyListState()
  val selectedIndex = keys.indexOf(selected).coerceAtLeast(0)
  // Keep the chosen sport in view, its left neighbour peeking so the row reads as scrollable.
  LaunchedEffect(selectedIndex) {
    listState.animateScrollToItem((selectedIndex - 1).coerceAtLeast(0))
  }
  Box(Modifier.fillMaxWidth()) {
    // The hairline the tabs stand on, edge to edge.
    Box(
      Modifier
        .align(Alignment.BottomStart)
        .fillMaxWidth()
        .height(1.dp)
        .background(Color(0xFFE5E7EB))
    )
    androidx.compose.foundation.lazy.LazyRow(
      state = listState,
      modifier = Modifier.fillMaxWidth(),
      contentPadding = PaddingValues(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
      items(keys.size) { i ->
        val key = keys[i]
        val on = key == selected
        val rule by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.8f, stiffness = 500f), label = "sportTabRule")
        val ink by animateColorAsState(if (on) Color(0xFF0F172A) else Color(0xFF6B7280), tween(160), label = "sportTabInk")
        // Column at the word's own width (LazyRow items get no max width, so the rule
        // can't fill a parent there — it takes the width of the word instead).
        Column(
          modifier = Modifier
            .height(42.dp)
            .width(androidx.compose.foundation.layout.IntrinsicSize.Max)
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
            ) { onSelected(key) },
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Bottom,
        ) {
          Text(
            text = if (key == "All") "All sports" else sportDisplayName(key),
            color = ink,
            fontSize = 14.5.sp,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
            letterSpacing = (-0.1).sp,
            maxLines = 1,
            modifier = Modifier.padding(bottom = 10.dp),
          )
          // The rule grows out from the centre under the chosen word, sitting on the hairline.
          Box(
            Modifier
              .fillMaxWidth()
              .graphicsLayer { scaleX = rule; alpha = rule }
              .height(2.5.dp)
              .background(PulseGreen, RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
          )
        }
      }
    }
  }
}

/**
 * The venue card's action key, identical on every card: a flat brand-blue pill (#2563EB,
 * the one action colour) when it books, a light-blue pill with blue ink when it only opens
 * the page. The arrow sits in a soft translucent disc; a press sinks the key a touch.
 */
@Composable
private fun VenueActionKey(primary: Boolean, label: String, modifier: Modifier = Modifier, press: Float = 0f) {
  // Pulse is green & white: Book is a green pill with white type, View a pale-green pill;
  // the arrow always sits in a white disc.
  val black = PulseGreen
  Row(
    modifier = modifier
      .graphicsLayer { translationY = press * 1.5.dp.toPx(); val sc = 1f - 0.02f * press; scaleX = sc; scaleY = sc }
      .height(36.dp)
      .background(if (primary) black else PulseGreenTint, CircleShape)
      .padding(start = 15.dp, end = 5.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(text = label, color = if (primary) Color.White else black, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
    Box(
      modifier = Modifier
        .size(26.dp)
        .shadow(if (primary) 0.dp else 1.dp, CircleShape)
        .background(Color.White, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
        contentDescription = null,
        tint = black,
        modifier = Modifier.size(14.dp),
      )
    }
  }
}

/** A listed (not online-bookable) venue, said plainly where the price would be. */
@Composable
private fun NotBookablePill(modifier: Modifier = Modifier) {
  Text(
    text = "Book at the ground",
    color = Color(0xFF64748B),
    fontSize = 12.5.sp,
    fontWeight = FontWeight.Medium,
    maxLines = 1,
    modifier = modifier,
  )
}

// Compact sport-availability row for a venue card: up to two sport icons, then a "+N" when the
// venue offers more. Bare glyphs (no disc) so they stay light and take little width. De-duped by
// glyph so two sports that share an icon (e.g. badminton/tennis) never render the same icon twice.
@Composable
private fun VenueSportsIcons(sports: List<String>) {
  val distinct = sports.distinctBy { sportGlyphKey(it) }
  if (distinct.isEmpty()) return
  val shown = distinct.take(2)
  val extra = (distinct.size - shown.size).coerceAtLeast(0)
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp)
  ) {
    shown.forEach { sport ->
      Icon(
        imageVector = venueSportIcon(sport),
        contentDescription = sport,
        // Neutral slate, not brand green — the sport is metadata here, not an accent, so it
        // stays quiet and lets the rating (gold) and price (ink) carry the hierarchy.
        tint = HaraanColors.TextSecondary,
        modifier = Modifier.size(15.dp)
      )
    }
    if (extra > 0) {
      Text(
        text = "+$extra",
        color = HaraanColors.TextSecondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold
      )
    }
  }
}

// Sport name → glyph. Mirrors the sport-filter chips so a venue's icon matches its chip. Unknown
// sports fall back to a generic ball rather than dropping the icon.
private fun venueSportIcon(sport: String): androidx.compose.ui.graphics.vector.ImageVector = when (sportGlyphKey(sport)) {
  "cricket" -> Icons.Default.SportsCricket
  "football" -> Icons.Default.SportsFootball
  "racket" -> Icons.Default.SportsTennis
  "volleyball" -> Icons.Default.SportsVolleyball
  else -> Icons.Default.SportsBasketball // basketball + generic fallback
}

// Canonical glyph bucket for a sport — used to de-dupe icons (badminton & tennis share the racket
// glyph, so they collapse to one) and to pick the icon above.
private fun sportGlyphKey(sport: String): String = when {
  sport.contains("Cricket", true) -> "cricket"
  sport.contains("Football", true) || sport.contains("Soccer", true) -> "football"
  sport.contains("Badminton", true) || sport.contains("Tennis", true) || sport.contains("Pickle", true) -> "racket"
  sport.contains("Volley", true) -> "volleyball"
  else -> "basketball"
}

private data class VenueItem(
  val id: String,
  val title: String,
  val location: String,
  val rating: String,
  val category: String,
  // All sports playable here (category first). Rendered as icons on the card.
  val sports: List<String> = emptyList(),
  val price: Int,
  val imageUrl: String,
  // Full photo set for the All Venues carousel, cover first. Never empty — falls back to
  // [imageUrl] so a venue with one (or no) uploaded photo still renders a single frame.
  val images: List<String> = listOf(imageUrl),
  val tagline: String,
  val distance: String,
  // Coordinates for real GPS-distance ranking + radius filtering. Null when the venue
  // isn't pinned yet — it then keeps the static [distance] string and dodges the radius cut.
  val latitude: Double? = null,
  val longitude: Double? = null,
  // False for a listed venue (owner not on Haraan): same card and list, no price, no Book —
  // tapping it opens [ListedVenueSheet] instead of the booking screen.
  val bookable: Boolean = true,
  // The city it is filed under (blank on older servers).
  val city: String = "",
  // How many players rated it (0 = unknown / older server).
  val ratingsCount: Int = 0,
) {
  /** Same rule as the website (Venue::isInCity): its city, or its area naming the city. */
  fun isInCity(name: String): Boolean =
    name.isNotBlank() && (city.trim().equals(name.trim(), ignoreCase = true) || location.contains(name.trim(), ignoreCase = true))
}

/** Great-circle distance in km between two lat/lng points (haversine, Earth R = 6371 km). */
private fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
  val dLat = Math.toRadians(lat2 - lat1)
  val dLng = Math.toRadians(lng2 - lng1)
  val a = kotlin.math.sin(dLat / 2).let { it * it } +
    kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
    kotlin.math.sin(dLng / 2).let { it * it }
  return 6371.0 * 2 * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
}

/** Human distance: "800 m" under 1 km, "1.2 km" under 10, "12 km" beyond. */
private fun formatKm(km: Double): String = when {
  km < 1.0 -> "${(km * 1000).toInt().coerceAtLeast(50)} m"
  km < 10.0 -> "%.1f km".format(km)
  else -> "${km.toInt()} km"
}

/**
 * One venue in the Pulse "All Venues" list — a compact, photo-led card.
 *
 * The photo area is a swipeable gallery of the venue's real uploads, so a player can size up the
 * place without leaving the list. Everything else is three tight lines: name + price, what's
 * there, where it is + the booking action. Rating rides on the photo, where it's read first.
 */
@Composable
private fun VenueListCard(venue: VenueItem, onClick: () -> Unit = {}) {
  val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.985f else 1f,
    animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
    label = "venueListPress"
  )
  val cardShape = RoundedCornerShape(UnifiedCornerRadius)
  Card(
    modifier = Modifier
      .fillMaxWidth()
      .graphicsLayer { scaleX = scale; scaleY = scale }
      .premiumCardShadow(radius = UnifiedCornerRadius, ambient = 12.dp, contact = 2.dp)
      .clip(cardShape)
      .clickable(interactionSource = interaction, indication = null) { onClick() },
    shape = cardShape,
    colors = CardDefaults.cardColors(containerColor = Color.White),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(176.dp)
      ) {
        VenuePhotoCarousel(
          images = venue.images,
          contentDescription = venue.title,
          sport = venue.category,
          modifier = Modifier.fillMaxSize(),
        )

        val ratingValue = venue.rating.toFloatOrNull()
        if (ratingValue != null && ratingValue > 0f) {
          Row(
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(10.dp)
              .clip(RoundedCornerShape(50))
              .background(Color.White.copy(alpha = 0.94f))
              .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Filled.Star,
              contentDescription = null,
              tint = HaraanColors.RatingGold,
              modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = venue.rating,
              color = HaraanColors.TextPrimary,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }

      Column(
        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp)
      ) {
        // Line 1 — name, with the hourly price opposite it: the two facts a player compares.
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = venue.title,
            color = HaraanColors.TextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            letterSpacing = (-0.1).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          if (venue.price > 0) {
            Spacer(modifier = Modifier.width(10.dp))
            Row(verticalAlignment = Alignment.Bottom) {
              Text(
                text = "₹${venue.price}",
                color = HaraanColors.TextPrimary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp,
              )
              Text(
                text = "/hr",
                color = HaraanColors.TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 1.dp, bottom = 1.dp),
              )
            }
          }
        }

        if (!venue.bookable) {
          NotBookablePill(Modifier.padding(top = 4.dp))
        }
        // Line 2 — sports played + the venue's own one-liner. Admin copy often arrives with a
        // stray leading " - " separator; trim it so the line starts on a word.
        val tagline = venue.tagline.trim().trimStart('-', '–', '·', '|').trim()
          .takeUnless { it.equals("null", ignoreCase = true) }.orEmpty()
        if (venue.sports.isNotEmpty() || tagline.isNotEmpty()) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 3.dp),
          ) {
            if (venue.sports.isNotEmpty()) {
              VenueSportsIcons(sports = venue.sports)
              if (tagline.isNotEmpty()) Spacer(modifier = Modifier.width(7.dp))
            }
            if (tagline.isNotEmpty()) {
              Text(
                text = tagline,
                color = HaraanColors.TextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        // Line 3 — where it is, with the booking action on the same line.
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Unpinned venues come back with distance serialised as the string "null" — drop it
          // rather than printing "tadepalle • null".
          val place = listOf(venue.location, venue.distance)
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            .joinToString(" · ")
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (place.isNotEmpty()) {
              Icon(
                imageVector = Icons.Default.LocationOn,
                contentDescription = null,
                tint = HaraanColors.TextMuted,
                modifier = Modifier.size(14.dp)
              )
              Spacer(modifier = Modifier.width(3.dp))
              Text(
                text = place,
                color = HaraanColors.TextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          Spacer(modifier = Modifier.width(12.dp))
          // Same destination as tapping the card (the venue page, where slots are picked) — it
          // gets its own ripple so the action reads as a real button, not a painted label.
          // The same key as the Popular cards: solid blue only when it books.
          VenueActionKey(
            primary = venue.bookable,
            label = if (venue.bookable) "Book" else "View",
            modifier = Modifier
              .clip(CircleShape)
              .clickable { onClick() },
          )
        }
      }
    }
  }
}

/**
 * Inline photo gallery for a venue card.
 *
 * HorizontalPager only claims drags that start out horizontal, so a vertical fling on the photo
 * still scrolls the list; taps fall through to the card. Pages compose lazily (the visible one
 * plus whichever is mid-swipe), and a single photo disables paging entirely — no dots, no
 * rubber-band wiggle on a gallery of one.
 */
@Composable
private fun VenuePhotoCarousel(
  images: List<String>,
  contentDescription: String,
  sport: String,
  modifier: Modifier = Modifier,
) {
  val photos = remember(images) { images.filter { it.isNotBlank() }.distinct() }
  val pagerState = rememberPagerState(pageCount = { photos.size.coerceAtLeast(1) })
  val context = LocalContext.current

  Box(modifier = modifier.background(Color(0xFFE9EDF2))) {
    HorizontalPager(
      state = pagerState,
      userScrollEnabled = photos.size > 1,
      key = { page -> photos.getOrNull(page) ?: page },
      modifier = Modifier.fillMaxSize(),
    ) { page ->
      val url = photos.getOrNull(page)
      var failed by remember(url) { mutableStateOf(url == null) }
      var loaded by remember(url) { mutableStateOf(false) }
      Box(modifier = Modifier.fillMaxSize()) {
        if (!loaded && !failed) {
          Box(Modifier.fillMaxSize().haraanShimmer())
        }
        if (url != null) {
          AsyncImage(
            model = remember(url) {
              coil.request.ImageRequest.Builder(context)
                .data(url)
                .crossfade(180)
                .build()
            },
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            onState = { state ->
              loaded = state is AsyncImagePainter.State.Success
              failed = state is AsyncImagePainter.State.Error
            },
            modifier = Modifier.fillMaxSize(),
          )
        }
        // A broken upload shouldn't look like a photo that's still loading forever — show the
        // venue's sport glyph on a quiet ground instead.
        if (failed) {
          Icon(
            imageVector = venueSportIcon(sport),
            contentDescription = null,
            tint = HaraanColors.TextMuted.copy(alpha = 0.55f),
            modifier = Modifier.align(Alignment.Center).size(34.dp),
          )
        }
      }
    }

    if (photos.size > 1) {
      // Soft floor under the dots so they read on bright photos without tinting the whole image.
      Box(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .height(44.dp)
          .background(
            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.28f)))
          )
      )
      VenuePhotoDots(
        count = photos.size,
        pagerState = pagerState,
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(bottom = 10.dp),
      )
    }
  }
}

/** Page indicator: the current photo stretches into a short pill, the rest stay small dots. */
@Composable
private fun VenuePhotoDots(
  count: Int,
  pagerState: androidx.compose.foundation.pager.PagerState,
  modifier: Modifier = Modifier,
) {
  // Long galleries would turn the row into a bar; cap the dots and let the last one stand for
  // "and more" — the swipe itself still reaches every photo.
  val maxDots = 6
  val shown = count.coerceAtMost(maxDots)
  val current = pagerState.currentPage.coerceAtMost(shown - 1)
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    repeat(shown) { i ->
      val selected = i == current
      val width by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (selected) 14.dp else 5.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
        label = "venueDotWidth",
      )
      Box(
        modifier = Modifier
          .height(5.dp)
          .width(width)
          .clip(RoundedCornerShape(50))
          .background(Color.White.copy(alpha = if (selected) 1f else 0.6f))
      )
    }
  }
}

@Composable
private fun LeaderboardTabScreen() {
  val players = listOf(
    LeaderboardItem(1, "Rohan Sharma", 1850, "5 Match Win Streak", "https://cdn-icons-png.flaticon.com/512/2815/2815428.png"),
    LeaderboardItem(2, "Amit Patil", 1720, "2 Match Win Streak", ""),
    LeaderboardItem(3, "Vikram Malhotra", 1680, "Streak Broken", ""),
    LeaderboardItem(4, "Priya Nair", 1590, "3 Match Win Streak", ""),
    LeaderboardItem(5, "Rajesh Iyer", 1450, "1 Match Win Streak", ""),
  )

  androidx.compose.foundation.lazy.LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Spacer(modifier = Modifier.height(8.dp))
      
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(UnifiedCornerRadius),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Text(
            text = "🏆 LEADERS ARENA 🏆",
            color = Gold,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 1.sp
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Monthly Leaderboard",
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 20.sp
          )
          Text(
            text = "Top performing turf players in Mumbai",
            color = Color(0xFF94A3B8),
            fontSize = 12.sp
          )
        }
      }
    }

    item {
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "Top Players",
        color = Color(0xFF0F172A),
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp
      )
    }

    items(players.size) { i ->
      val player = players[i]
      LeaderboardPlayerCard(player)
    }
    
    item {
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

private data class LeaderboardItem(
  val rank: Int,
  val name: String,
  val points: Int,
  val streak: String,
  val avatar: String
)

@Composable
private fun LeaderboardPlayerCard(player: LeaderboardItem) {
  val rankColor = when (player.rank) {
    1 -> Gold
    2 -> Color(0xFFC0C0C0)
    3 -> Color(0xFFCD7F32)
    else -> Color(0xFF64748B)
  }

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(UnifiedCornerRadius),
    colors = CardDefaults.cardColors(containerColor = Color.White),
    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .size(36.dp)
          .clip(RoundedCornerShape(UnifiedCornerRadius))
          .background(rankColor.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = "#${player.rank}",
          color = rankColor,
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp
        )
      }
      
      Spacer(modifier = Modifier.width(12.dp))
      
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(RoundedCornerShape(UnifiedCornerRadius))
          .background(Color(0xFFF1F5F9)),
        contentAlignment = Alignment.Center
      ) {
        androidx.compose.material3.Icon(
          imageVector = Icons.Default.Person,
          contentDescription = "Avatar",
          tint = Color(0xFF94A3B8),
          modifier = Modifier.size(24.dp)
        )
      }
      
      Spacer(modifier = Modifier.width(12.dp))
      
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = player.name,
          color = Color(0xFF0F172A),
          fontWeight = FontWeight.Bold,
          fontSize = 15.sp
        )
        Text(
          text = player.streak,
          color = if (player.streak.contains("Broken")) Color(0xFFDC2626) else MIGreen,
          fontSize = 11.sp,
          fontWeight = FontWeight.Medium
        )
      }
      
      Text(
        text = "${player.points} pts",
        color = Color(0xFF0F172A),
        fontWeight = FontWeight.ExtraBold,
        fontSize = 15.sp
      )
    }
  }
}

@Preview(showBackground = true)
@Composable
fun MainScreenPreview() {
  ThannaTheme {
    com.haraan.app.ui.LoginScreen(
      uiState = com.haraan.app.ui.LoginUiState(),
      onEmailChange = {},
      onPasswordChange = {},
      onNameChange = {},
      onSignUpToggle = {},
      onSubmitClick = {}
    )
  }
}

@Preview(showBackground = true, widthDp = 340)
@Composable
fun MainScreenPortraitPreview() {
  ThannaTheme {
    com.haraan.app.ui.LoginScreen(
      uiState = com.haraan.app.ui.LoginUiState(),
      onEmailChange = {},
      onPasswordChange = {},
      onNameChange = {},
      onSignUpToggle = {},
      onSubmitClick = {}
    )
  }
}

@Composable
private fun DistrictActionBoardScreen(
  onBack: () -> Unit,
  onMatchClick: (String) -> Unit,
  onHomeClick: () -> Unit,
  onJoinByCode: (String) -> Unit = {},
  onOpenChat: () -> Unit = {},
  onSignedOutCompletely: () -> Unit = {},
  onSessionChanged: () -> Unit = {},
  onTournamentClick: (String) -> Unit = {},
  onVenueClick: (com.haraan.app.VenueDetail) -> Unit = {},
) {
  CrexMatchesScreen(
    onBack, onMatchClick, onHomeClick, onJoinByCode, onOpenChat,
    onSignedOutCompletely, onSessionChanged, onTournamentClick, onVenueClick,
  )
}

/**
 * Keeps the open conversation across a pushed screen (a match or venue opened from a chat
 * card). Only what the header needs: the thread reloads its messages, and the unread count is
 * dropped on purpose — the "new messages" line belongs to the first opening, not the return.
 */
private val ChatThreadSaver = androidx.compose.runtime.saveable.listSaver<com.haraan.app.data.ChatThread?, Any>(
  save = { t ->
    if (t == null) emptyList()
    else listOf(t.id, t.playerId.orEmpty(), t.name, t.avatar.orEmpty(), t.isGroup, t.memberCount, t.muted)
  },
  restore = { v ->
    if (v.size < 6) null
    else com.haraan.app.data.ChatThread(
      id = v[0] as Long,
      playerId = (v[1] as String).ifBlank { null },
      name = v[2] as String,
      username = null,
      avatar = (v[3] as String).ifBlank { null },
      lastMessage = null,
      lastMessageAt = null,
      unreadCount = 0,
      isGroup = v[4] as Boolean,
      memberCount = v[5] as Int,
      muted = (v.getOrNull(6) as? Boolean) ?: false,
    )
  },
)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun CrexMatchesScreen(
  onBack: () -> Unit,
  onMatchClick: (String) -> Unit,
  onHomeClick: () -> Unit,
  onJoinByCode: (String) -> Unit = {},
  onOpenChat: () -> Unit = {},
  /** The last account on the device signed out — the app must return to the login wall. */
  onSignedOutCompletely: () -> Unit = {},
  /** A different account is now active; the caller rebuilds the signed-in shell. */
  onSessionChanged: () -> Unit = {},
  /** Opens a tournament's page (a pushed destination, so Back returns here). */
  onTournamentClick: (String) -> Unit = {},
  /** Opens a venue's page — a venue card tapped in a chat. */
  onVenueClick: (com.haraan.app.VenueDetail) -> Unit = {},
) {
  val view = LocalView.current

  SideEffect {
    val activity = view.context as? Activity ?: return@SideEffect
    val window = activity.window
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.statusBarColor = android.graphics.Color.TRANSPARENT
    window.navigationBarColor = android.graphics.Color.TRANSPARENT
  }

  val bg = LightBackground
  // "All" now, not "Cricket": sport is a filter and the honest default is everything.
  var selectedSport by remember { mutableStateOf("All") }
  var selectedTab by remember { mutableStateOf(0) }
  // District/State rank one sport at a time: with "All" picked on the feeds they show cricket.
  val boardSport = if (selectedSport == "All") "cricket" else selectedSport
  // Cricket boards only: "xp" (the ranking), "batting" or "bowling" - the bat/ball switch
  // floating at the bottom right of the District and State tabs.
  var cricketBoard by remember { mutableStateOf("xp") }
  val boardKind = if (boardSport.equals("cricket", ignoreCase = true)) cricketBoard else "xp"
  // Alerts is a bottom-bar destination, so the inbox renders INSIDE the scaffold body as a
  // tab (bar visible, Alerts lit, no back arrow) — not the half-height sheet it used to be.
  var showAlerts by remember { mutableStateOf(false) }
  // Player-to-player DMs. `showChatList` is the destination; `openThread` is the one
  // conversation on top of it. `showNewGroup` is the group-create flow; `chatReload` is
  // bumped after create/leave so the list re-fetches without a manual round trip.
  //
  // Saveable, both of them: a card tapped in a chat opens the match or venue as a pushed
  // screen, and coming Back must land in the same conversation — not on the board.
  var showChatList by androidx.compose.runtime.saveable.rememberSaveable(key = "ab_chat_list") { mutableStateOf(false) }
  var showNewGroup by remember { mutableStateOf(false) }
  var chatReload by remember { mutableStateOf(0) }
  // Fixed keys, not positional ones: this screen composes in stages after it is rebuilt, and a
  // position-derived key came back different, so Back from a card silently lost the chat.
  var openThread by androidx.compose.runtime.saveable.rememberSaveable(key = "ab_open_thread", stateSaver = ChatThreadSaver) {
    mutableStateOf<com.haraan.app.data.ChatThread?>(null)
  }
  // A player card tapped inside a conversation opens their profile OVER the thread, so Back
  // returns to the chat (the search profile sits underneath the thread and would be hidden).
  var chatProfileId by androidx.compose.runtime.saveable.rememberSaveable(key = "ab_chat_profile") { mutableStateOf<String?>(null) }
  // The group whose info screen is open over its thread (0 = none).
  var groupInfoFor by androidx.compose.runtime.saveable.rememberSaveable(key = "ab_group_info") { mutableStateOf(0L) }
  val dmRepository = remember { com.haraan.app.data.DirectMessageRepository() }
  var showCreateWizard by remember { mutableStateOf(false) }
  // "Play again": the played match the wizard opens from, for that one opening.
  var rematchSeed by remember { mutableStateOf<com.haraan.app.data.RematchSeed?>(null) }
  // Asked for from outside (post-match "Play again"): open the wizard through the same gate.
  val createRequested by com.haraan.app.ui.matches.ActionBoardNav.createRequested.collectAsState()
  // Which follower/following list is open, if any: (playerId, relation, display name).
  // The endpoints shipped with the original follow work and nothing ever opened them.
  var followList by remember {
    mutableStateOf<Triple<String, com.haraan.app.ui.social.FollowRelation, String>?>(null)
  }
  var isCreatingMatch by remember { mutableStateOf(false) }
  // Host-a-tournament wizard. null = closed; "" = open and asking for the sport first (from
  // the profile); a sport key = open for that sport (handed over by the match wizard).
  // Saveable so a trip to the photo picker, which can recreate the activity on low-memory
  // phones, doesn't throw the half-filled form away.
  var createTournamentSport by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
  var isCreatingTournament by remember { mutableStateOf(false) }
  // Holds the share code after a private match is created (drives the share dialog).
  var createdJoinCode by remember { mutableStateOf<String?>(null) }
  // The creator's not-yet-started matches, for the Scheduled tab. null = still loading.
  // `scheduledReload` is bumped after creating a scheduled match (or starting one) to
  // re-fetch without a manual pull.
  var scheduledMatches by remember { mutableStateOf<List<com.haraan.app.data.ScheduledMatch>?>(null) }
  var scheduledReload by remember { mutableStateOf(0) }
  // Scheduled sub-tabs: 0 = Mine, 1 = Open near me (join-a-match discovery).
  var scheduledSubTab by remember { mutableStateOf(0) }
  var openMatches by remember { mutableStateOf<List<com.haraan.app.data.OpenMatch>?>(null) }
  var incomingJoinRequests by remember { mutableStateOf<List<com.haraan.app.data.IncomingJoinRequest>>(emptyList()) }
  // The join-request inbox, opened from the row on the Chat tab.
  var showJoinRequests by remember { mutableStateOf(false) }
  var joinReload by remember { mutableStateOf(0) }
  // After a match is created, drive the toss flow (coin flip → bat/bowl → opening lineup → start).
  var tossSetup by remember { mutableStateOf<com.haraan.app.ui.matches.TossSetup?>(null) }
  // Football's counterpart to tossSetup — set after creating a football match, which
  // has no toss to run.
  var footballSetup by remember { mutableStateOf<com.haraan.app.ui.matches.FootballScorerSetup?>(null) }
  // Drives the "Join private match by code" dialog.
  var showJoinDialog by remember { mutableStateOf(false) }
  var joinSheetCode by remember { mutableStateOf("") }
  // Player directory search — opened from the header's search field.
  var showPlayerSearch by remember { mutableStateOf(false) }
  // A player opened FROM search. Layered over it, so backing out returns to the
  // results rather than dumping the user on the board.
  var searchedPlayerId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
  // What the search row already showed about that player, so their profile opens as them.
  var searchedPreview by remember { mutableStateOf<com.haraan.app.ui.profile.ProfilePreview?>(null) }
  // A profile opened from a follower/following row — drawn above that list.
  var listProfileId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val matchRepository = remember { com.haraan.app.data.MatchRepository() }
  val playerRepository = remember { com.haraan.app.data.PlayerRepository() }
  val savedTeamRepository = remember { com.haraan.app.data.SavedTeamRepository() }
  val profileRepository = remember { com.haraan.app.data.ProfileRepository() }
  val accountRepository = remember { com.haraan.app.data.AccountRepository() }
  val authRepository = remember { com.haraan.app.data.HaraanAuthRepository() }
  var showMenu by remember { mutableStateOf(false) }
  var showSettings by remember { mutableStateOf(false) }
  var showProfile by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
  // The Instagram-style social Home feed — a bottom-bar destination opened by the Home
  // button. Renders inside the scaffold (bar stays visible), the same way Chat/Player do.
  var showHomeFeed by remember { mutableStateOf(false) }
  // Create-a-post flow: the picked images awaiting review + caption + Share (empty = not
  // composing). Bumping feedReload after a post re-fetches the Home feed so it appears on top.
  var pendingPostUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
  var feedReload by remember { mutableStateOf(0) }

  // Tint the actual status bar blue (with white icons) while the Home feed is open, so the
  // blue header runs edge-to-edge to the very top. Runs AFTER the transparent-reset SideEffect
  // above, so it wins; reverts to transparent + dark icons when the feed closes.
  SideEffect {
    val activity = view.context as? Activity ?: return@SideEffect
    val window = activity.window
    // Alerts opens over whatever tab was up, so Home's blue must not show above it.
    val blueTop = showHomeFeed && !showAlerts
    window.statusBarColor = if (blueTop) HaraanColors.EventsBlue.toArgb() else android.graphics.Color.TRANSPARENT
    WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !blueTop
  }

  // ── Multi-account switcher ────────────────────────────────────────────────────
  // The roster is state, not a read-through to AccountStore, so the sheet re-renders
  // the moment an account is added or removed.
  var accounts by remember { mutableStateOf(com.haraan.app.data.AccountStore.accounts(context)) }
  // The roster's photo is written once at sign-in. Refresh it quietly per active account so
  // the Player tab shows today's face without the user having to open their profile first.
  val activePlayerId = remember(accounts) { com.haraan.app.data.AccountStore.active(context)?.playerId }
  LaunchedEffect(activePlayerId) {
    val token = com.haraan.app.data.TokenStore.getToken(context)
    if (activePlayerId == null || !com.haraan.app.data.TokenStore.isSignedIn(token)) return@LaunchedEffect
    val profile = runCatching { profileRepository.fetchMe(token!!) }.getOrNull() ?: return@LaunchedEffect
    if (com.haraan.app.data.AccountStore.refreshDisplay(context, profile)) {
      accounts = com.haraan.app.data.AccountStore.accounts(context)
    }
  }
  var showAccounts by remember { mutableStateOf(false) }
  var switchingAccount by remember { mutableStateOf(false) }
  // Set while the "Add account" login is on screen. The existing session stays active
  // and untouched behind it, so cancelling leaves the user exactly where they were.
  var addingAccount by remember { mutableStateOf(false) }
  var selectedLeaderboardPlayer by remember { mutableStateOf<LeaderboardPlayer?>(null) }
  val listState = rememberLazyListState()

  // The full-screen membership poster on opening the board (/control → Finance → Membership
  // settings). It decides for itself whether it is due; Hero members never get one.
  // Then, for everyone but Hero, the full-screen ad in the same frame (/control → Marketing).
  var memberPosterDone by remember { mutableStateOf(false) }
  com.haraan.app.ui.membership.MembershipEntryPoster(onFinished = { memberPosterDone = true })
  // The first-run tour goes between the two: poster, then tour, then the ad. It reports
  // whether it is still owed here; the overlay itself is drawn last, over the whole screen.
  var tourOwed by remember { mutableStateOf(false) }
  com.haraan.app.ui.ads.ActionBoardAdPoster(canShow = memberPosterDone && !tourOwed)

  // Photo picker for creating a post: pick up to 10 images, then open the compose screen
  // (review/crop + caption) rather than uploading blind.
  val postPicker = rememberLauncherForActivityResult(
    ActivityResultContracts.PickMultipleVisualMedia(10),
  ) { uris -> if (uris.isNotEmpty()) pendingPostUris = uris }

  // Back closes whatever is open here, topmost first. The create wizard is NOT listed:
  // it owns Back itself so it can step backwards through the form instead of discarding
  // a half-built match. Everything else is a simple dismiss.
  //
  // Registered FIRST (lowest priority) so the overlay handlers below win while something is
  // open; when nothing is, this returns to Pulse — the system back now does what the old
  // header back arrow did, so that button could be removed.
  com.haraan.app.ui.DismissOnBack(true) { onBack() }
  com.haraan.app.ui.DismissOnBack(pendingPostUris.isNotEmpty()) { pendingPostUris = emptyList() }
  com.haraan.app.ui.DismissOnBack(selectedLeaderboardPlayer != null) { selectedLeaderboardPlayer = null }
  com.haraan.app.ui.DismissOnBack(showJoinDialog) { showJoinDialog = false }
  com.haraan.app.ui.DismissOnBack(showSettings) { showSettings = false }
  // Back cancels adding an account; the session underneath is untouched either way.
  com.haraan.app.ui.DismissOnBack(addingAccount) { addingAccount = false }
  // Not while a switch is in flight — backing out mid-write would leave the sheet's idea
  // of the active account out of step with the token slot.
  com.haraan.app.ui.DismissOnBack(showAccounts && !switchingAccount) { showAccounts = false }
  com.haraan.app.ui.DismissOnBack(showProfile) { showProfile = false }
  // Hardware back from the Home feed returns to the board (Matches), like the Chat tab does.
  com.haraan.app.ui.DismissOnBack(showHomeFeed) { showHomeFeed = false }
  com.haraan.app.ui.DismissOnBack(showMenu && !showSettings && !showProfile) { showMenu = false }

  // Real GameHub live feed — null = still loading. Any failure yields an empty list,
  // so the screen falls back to its demo leagues and never shows an error.
  // The token scopes the feed to the viewer's district (+ FEATURED); admins get all.
  var liveFeed by remember { mutableStateOf<List<com.haraan.app.data.LiveMatchRow>?>(null) }
  val locationRepo = remember { com.haraan.app.data.LocationRepository(context) }
  // Returns whether a fresh feed arrived (the pull-to-refresh result line reads it).
  val loadLiveFeed: suspend () -> Boolean = remember {
    {
      val token = com.haraan.app.data.TokenStore.getToken(context)
      // Rank by the device's cached fix — a real GPS fix or a Google-geocoded chosen
      // city. It's kept current by the one-shot detect below (web parity), so the feed
      // sorts by true km distance. No cache → the server ranks by profile district.
      val here = locationRepo.cached()
        as? com.haraan.app.data.LocationState.Resolved
      // On refresh, keep the last good feed if a fetch fails rather than flashing back
      // to the demo leagues; only the initial null shows the loading state.
      runCatching {
        matchRepository.getLiveMatches(
          token = token,
          latitude = here?.latitude,
          longitude = here?.longitude,
          locality = here?.area.orEmpty(),
          district = here?.district.orEmpty(),
        )
      }.getOrNull()?.let { liveFeed = it } != null
    }
  }
  LaunchedEffect(Unit) { loadLiveFeed() }

  // "Players to follow" cards on the Live tab. Null = not loaded or failed; the row hides.
  var spotlight by remember { mutableStateOf<com.haraan.app.data.PlayerSpotlight?>(null) }
  LaunchedEffect(Unit) {
    com.haraan.app.data.ContactFriends.load(context) // phone-book players lead the row
    spotlight = playerRepository.spotlight(com.haraan.app.data.TokenStore.getSignedInToken(context))
  }

  // Ads between matches: Haraan sponsors booked into `actionboard_feed` first, else the AdMob
  // unit from /control → Marketing → Ad networks. Empty for a member whose plan has no ads.
  var feedHouseAds by remember { mutableStateOf<List<com.haraan.app.data.AdItem>>(emptyList()) }
  LaunchedEffect(Unit) {
    feedHouseAds = runCatching {
      com.haraan.app.data.ContentRepository().getAds("actionboard_feed", com.haraan.app.data.TokenStore.getToken(context))
    }.getOrDefault(emptyList())
  }
  com.haraan.app.ui.ads.ActionBoardAdsLifecycle()

  // Contacts on Haraan: last answer from disk at once, a fresh match at most daily. The
  // ask is answered ONCE PER ACCOUNT — kept on the server, so an app update, reinstall or
  // new phone never brings it back. Hidden until the server confirms it's never been asked.
  var contactsAsk by remember { mutableStateOf(false) }
  val contactsPermission = rememberLauncherForActivityResult(
    androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
  ) { granted ->
    contactsAsk = false
    scope.launch {
      val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
      com.haraan.app.data.ContactFriends.markAnswered(context, token)
      if (granted) com.haraan.app.data.ContactFriends.syncIfDue(context, token, force = true)
    }
  }
  LaunchedEffect(Unit) {
    val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
    com.haraan.app.data.ContactFriends.load(context)
    // Already allowed (on this or an older build): that is an answer too.
    if (com.haraan.app.data.ContactFriends.hasPermission(context)) {
      com.haraan.app.data.ContactFriends.markAnswered(context, token)
    } else {
      contactsAsk = com.haraan.app.data.ContactFriends.shouldAsk(context, token)
    }
    com.haraan.app.data.ContactFriends.syncIfDue(context, token)
  }
  // Keep the live feed ticking without a manual pull: refresh on tab re-focus / app
  // foreground and every 20s while visible; paused entirely in the background.
  AutoRefresh(intervalMs = 20_000L) { loadLiveFeed() }

  // Location-wise sorting, mirroring the website's ActionBoard: grab one precise device
  // fix so "Matches near you" ranks by real distance, then re-sort. We only reach for a
  // fix when we have no coordinates yet (a fresh GPS detect OR a geocoded chosen city) —
  // exactly how the web guards on its hb_geo cookie — so this never re-prompts or burns a
  // GPS read on every visit. If permission isn't granted, ask once; if denied, the server
  // falls back to the profile district and the feed still renders.
  val geoPermissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions()
  ) { grants ->
    if (grants.values.any { it }) scope.launch { locationRepo.detectCurrent(); loadLiveFeed() }
  }
  LaunchedEffect(Unit) {
    val hasCoords = (locationRepo.cached() as? com.haraan.app.data.LocationState.Resolved)
      ?.latitude != null
    if (hasCoords) return@LaunchedEffect
    if (locationRepo.hasPermission()) {
      locationRepo.detectCurrent()
      loadLiveFeed()
    } else {
      geoPermissionLauncher.launch(
        arrayOf(
          android.Manifest.permission.ACCESS_FINE_LOCATION,
          android.Manifest.permission.ACCESS_COARSE_LOCATION,
        )
      )
    }
  }

  // District Home snapshot — lazily loaded the first time the District tab opens.
  // null = not loaded / unavailable (guest or no district set); the card hides itself then.
  val districtRepository = remember { com.haraan.app.data.DistrictRepository() }
  var districtSummary by remember { mutableStateOf<com.haraan.app.data.DistrictSummary?>(null) }
  LaunchedEffect(selectedTab) {
    // District (3) / State (4) leaderboards share the same district summary.
    if ((selectedTab == 3 || selectedTab == 4) && districtSummary == null) {
      // Signed in: the player's own district. Signed out (or no district on the profile):
      // the district the phone is in, so the board still shows the viewer's state.
      val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
      val here = (locationRepo.cached() as? com.haraan.app.data.LocationState.Resolved)
        ?.let { it.district.ifBlank { it.city } }
      districtSummary = (if (token != null) districtRepository.fetchSummary(token) else null)
        ?: here?.let { districtRepository.fetchSummary(null, district = it) }
        // Debug builds only: a demo card so the tabs can be checked without a district.
        ?: com.haraan.app.data.DemoLeaderboard.summary().takeIf { com.haraan.app.data.DemoLeaderboard.enabled }
    }
  }

  // Scheduled tab (2): load the creator's not-yet-started matches. Re-fetches when the
  // tab is opened and whenever `scheduledReload` bumps (after creating/starting one).
  LaunchedEffect(selectedTab, scheduledReload) {
    if (selectedTab == 2) {
      val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
      scheduledMatches = if (token == null) emptyList()
        else runCatching { matchRepository.getScheduledMatches(token) }.getOrDefault(emptyList())
    }
  }

  // Incoming join requests to the viewer's matches.
  //
  // No longer gated on the Scheduled tab: they are shown on the CHAT tab now, so gating the
  // fetch on a board tab meant the row simply never appeared unless you had first visited
  // Scheduled — the data was never fetched, so there was nothing to draw.
  LaunchedEffect(joinReload) {
    val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
    incomingJoinRequests = if (token == null) emptyList()
      else runCatching { matchRepository.getIncomingJoinRequests(token) }.getOrDefault(emptyList())
  }

  // Open matches near the viewer — loaded when the "Open near me" sub-tab is showing.
  LaunchedEffect(selectedTab, scheduledSubTab, joinReload) {
    if (selectedTab == 2 && scheduledSubTab == 1) {
      val token = com.haraan.app.data.TokenStore.getToken(context)
      val here = locationRepo.cached() as? com.haraan.app.data.LocationState.Resolved
      openMatches = runCatching {
        matchRepository.getOpenMatches(
          token = token,
          latitude = here?.latitude,
          longitude = here?.longitude,
          locality = here?.area.orEmpty(),
          district = here?.district.orEmpty(),
        )
      }.getOrDefault(emptyList())
    }
  }

  // Start a scheduled match: cricket runs the toss (same flow as right after create),
  // which flips it Live. Football/badminton open the match itself — their scoring
  // starts there, and reconstructing their scorer setup from a list row isn't wired.
  fun startScheduledMatch(m: com.haraan.app.data.ScheduledMatch) {
    if (m.sport.equals("cricket", ignoreCase = true)) {
      tossSetup = com.haraan.app.ui.matches.TossSetup(
        matchId = m.id,
        teamA = m.teamA,
        teamB = m.teamB,
        squadA = m.squadA,
        squadB = m.squadB,
        isPrivate = m.isPrivate,
        joinCode = m.joinCode,
        teamAEmblem = m.teamAEmblem.ifBlank { null },
        teamBEmblem = m.teamBEmblem.ifBlank { null },
        teamAPhoto = null,
        teamBPhoto = null,
      )
    } else {
      onMatchClick(m.id)
    }
  }

  // Ranked-access gate: 0 = none, 1 = needs login, 2 = needs profile.
  var gateStep by remember { mutableStateOf(0) }
  var pendingRankedAction by remember { mutableStateOf<(() -> Unit)?>(null) }
  // Once we've confirmed this session has a complete player profile, remember it:
  // a player who already has a profile goes straight to Create Match on every later
  // tap, with no network round-trip and no chance of a blip re-showing the wizard.
  var profileReady by remember { mutableStateOf(false) }
  val requireRankedAccess: (() -> Unit) -> Unit = { action ->
    if (profileReady) {
      action()
    } else {
      scope.launch {
        val token = com.haraan.app.data.TokenStore.getToken(context)
        when (val status = profileRepository.profileStatus(token)) {
          is com.haraan.app.data.ProfileStatus.Complete -> { profileReady = true; action() }
          is com.haraan.app.data.ProfileStatus.Incomplete -> { pendingRankedAction = action; gateStep = 2 }
          is com.haraan.app.data.ProfileStatus.NeedsLogin -> { pendingRankedAction = action; gateStep = 1 }
          // Past the device limit: the device chooser takes over; logging in again would loop.
          is com.haraan.app.data.ProfileStatus.DeviceHeld -> com.haraan.app.ui.devices.DeviceGateSignal.recheck()
          // Couldn't check — say so and leave them where they are. Never assume
          // "no profile" from a network failure.
          is com.haraan.app.data.ProfileStatus.Unavailable ->
            Toast.makeText(context, status.message, Toast.LENGTH_LONG).show()
        }
      }
    }
  }

  // Pull-to-refresh on the board. Re-reads what the tab on screen shows, directly (not by
  // bumping a reload key) so the spinner stays up exactly as long as the fetch does.
  // `boardRefreshKey` reaches the leaderboard, which loads its own rows.
  var boardRefreshing by remember { mutableStateOf(false) }
  var boardRefreshFailed by remember { mutableStateOf(false) }
  var boardRefreshKey by remember { mutableStateOf(0) }
  fun refreshBoard() {
    if (boardRefreshing) return
    boardRefreshing = true
    scope.launch {
      val started = System.currentTimeMillis()
      val ok = runCatching {
        when (selectedTab) {
          0, 1 -> {
            val fresh = loadLiveFeed()
            if (selectedTab == 0) {
              playerRepository.spotlight(com.haraan.app.data.TokenStore.getSignedInToken(context))
                ?.let { spotlight = it }
            }
            feedHouseAds = runCatching {
              com.haraan.app.data.ContentRepository().getAds("actionboard_feed", com.haraan.app.data.TokenStore.getToken(context))
            }.getOrDefault(feedHouseAds)
            fresh
          }
          2 -> {
            val signed = com.haraan.app.data.TokenStore.getSignedInToken(context)
            val fresh = if (scheduledSubTab == 0) {
              if (signed == null) { scheduledMatches = emptyList(); true }
              else runCatching { matchRepository.getScheduledMatches(signed) }
                .onSuccess { scheduledMatches = it }.isSuccess
            } else {
              val here = locationRepo.cached() as? com.haraan.app.data.LocationState.Resolved
              runCatching {
                matchRepository.getOpenMatches(
                  token = com.haraan.app.data.TokenStore.getToken(context),
                  latitude = here?.latitude,
                  longitude = here?.longitude,
                  locality = here?.area.orEmpty(),
                  district = here?.district.orEmpty(),
                )
              }.onSuccess { openMatches = it }.isSuccess
            }
            if (signed != null) {
              runCatching { matchRepository.getIncomingJoinRequests(signed) }.getOrNull()
                ?.let { incomingJoinRequests = it }
            }
            fresh
          }
          else -> {
            districtRepository.fetchSummary(com.haraan.app.data.TokenStore.getToken(context))
              ?.let { districtSummary = it }
            boardRefreshKey++
            true
          }
        }
      }.getOrDefault(false)
      // Let the ball hop at least one stretch, even when the server answers instantly.
      val elapsed = System.currentTimeMillis() - started
      if (elapsed < 900) kotlinx.coroutines.delay(900 - elapsed)
      boardRefreshFailed = !ok
      boardRefreshing = false
    }
  }

  // "Host a tournament" from a Pulse tile: the same gated path as the Tournaments tab button.
  val tournamentRequested by com.haraan.app.ui.matches.ActionBoardNav.tournamentRequested.collectAsState()
  LaunchedEffect(tournamentRequested) {
    if (tournamentRequested) {
      com.haraan.app.ui.matches.ActionBoardNav.consumeTournament()
      requireRankedAccess { createTournamentSport = "" }
    }
  }

  // "Play again" from the post-match screen: the same gated path as the Create button.
  LaunchedEffect(createRequested) {
    if (createRequested) {
      com.haraan.app.ui.matches.ActionBoardNav.consumeCreate()
      // From a result screen: start from that match (same sides, squads, format, type).
      // If it can't be fetched the wizard just opens blank, as the Create button does.
      rematchSeed = com.haraan.app.ui.matches.ActionBoardNav.takeRematch()?.let { id ->
        com.haraan.app.data.TokenStore.getSignedInToken(context)?.let { t -> matchRepository.getRematch(t, id) }
      }
      requireRankedAccess { showCreateWizard = true }
    }
  }
  // The seed is for one opening of the wizard: once it closes, Create starts blank again.
  LaunchedEffect(showCreateWizard) { if (!showCreateWizard) rematchSeed = null }

  // A tapped chat notification: land on the Chat tab with that conversation open on top.
  // The row comes from the inbox so the header has the right name, photo and mute state;
  // a thread no longer in the inbox (left, removed) just shows the list.
  val chatRequested by com.haraan.app.ui.matches.ActionBoardNav.chatRequested.collectAsState()
  LaunchedEffect(chatRequested) {
    val wanted = chatRequested
    if (wanted <= 0L) return@LaunchedEffect
    com.haraan.app.ui.matches.ActionBoardNav.consumeChat()
    val token = com.haraan.app.data.TokenStore.getSignedInToken(context) ?: return@LaunchedEffect
    showProfile = false
    showHomeFeed = false
    showChatList = true
    val inbox = dmRepository.threads(token) as? com.haraan.app.data.DirectMessageRepository.ThreadsResult.Ready
    inbox?.threads?.firstOrNull { it.id == wanted }?.let { openThread = it }
  }

  // Instagram-style bar: the floating nav slims as you read down a list and grows back as
  // you scroll up. It FOLLOWS the finger (progress tracks scroll distance, so it moves
  // exactly as fast as the content), then glides to fully slim or fully open when the
  // scroll ends, so it never rests half-way. Listens to every scrollable inside the
  // scaffold (board, feed, chat, profile) via nested scroll, and counts only distance
  // the content actually moved, so an overscroll pull at the top or bottom never moves it.
  val navSlim = remember { Animatable(0f) }
  val navSlimRangePx = with(androidx.compose.ui.platform.LocalDensity.current) { 120.dp.toPx() }
  val navScrollWatcher = remember(navSlimRangePx) {
    object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
      override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
      ): Offset {
        val dy = consumed.y
        if (dy != 0f) {
          val next = (navSlim.value - dy / navSlimRangePx).coerceIn(0f, 1f)
          if (next != navSlim.value) scope.launch { navSlim.snapTo(next) }
        }
        return Offset.Zero
      }

      override suspend fun onPostFling(
        consumed: androidx.compose.ui.unit.Velocity,
        available: androidx.compose.ui.unit.Velocity,
      ): androidx.compose.ui.unit.Velocity {
        val v = navSlim.value
        if (v > 0f && v < 1f) {
          navSlim.animateTo(
            if (v >= 0.5f) 1f else 0f,
            androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 260f),
          )
        }
        return androidx.compose.ui.unit.Velocity.Zero
      }
    }
  }
  // Back at the very top of the board, or on a tab switch, the bar is always full size.
  val boardAtTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
  LaunchedEffect(boardAtTop, showHomeFeed, showProfile, showChatList, showAlerts) {
    if (boardAtTop || showHomeFeed || showProfile || showChatList || showAlerts) {
      navSlim.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 260f))
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .nestedScroll(navScrollWatcher)
  ) {
  Scaffold(
    containerColor = Color.Transparent,
    contentWindowInsets = WindowInsets(0),
    bottomBar = {
      Box(Modifier.tourTarget("nav")) {
      CrexBottomBar(
        slim = navSlim.value,
        // Home (social feed), Chat and Player all render inside this scaffold as tabs, so
        // the active slot follows whichever is up; otherwise the board (Matches) is showing.
        current = if (showAlerts) "Alerts" else if (showHomeFeed) "Home" else if (showProfile) "Player" else if (showChatList) "Chat" else "Matches",
        // Home now opens the Instagram-style social feed (it used to jump back to Pulse —
        // that affordance moved to the header's back arrow). Just another in-scaffold tab.
        onHomeClick = { showAlerts = false; showChatList = false; showProfile = false; showHomeFeed = true },
        // Switching tabs is just clearing the other flags — same scaffold, no nav.
        onMatchesClick = { showAlerts = false; showChatList = false; showProfile = false; showHomeFeed = false; scope.launch { listState.animateScrollToItem(0) } },
        onChatClick = { showAlerts = false; showProfile = false; showHomeFeed = false; requireRankedAccess { showChatList = true } },
        onAlertsClick = { showAlerts = true },
        // Gate the profile behind sign-in + a completed player profile: an un-set-up
        // user is routed to login / profile setup instead of an empty profile screen.
        onOthersClick = { showAlerts = false; showChatList = false; showHomeFeed = false; requireRankedAccess { showProfile = true } },
        // The active account's photo + name, so the Player tab shows a real face (or the
        // name's initial when there's no photo). Keyed on `accounts` so it refreshes when a
        // profile loads or the user switches accounts.
        // Stored root-relative ("/storage/avatars/…"); Coil needs the host.
        avatarUrl = remember(accounts) { com.haraan.app.data.ApiConfig.mediaUrl(com.haraan.app.data.AccountStore.active(context)?.avatar) },
        avatarName = remember(accounts) { com.haraan.app.data.AccountStore.active(context)?.name },
      )
      }
    }
  ) { padding ->
    // Leaderboard tabs (District 3 / State 4) use the page bg; Live/Finished/Scheduled
    // keep the board bg.
    val currentBg = if (selectedTab >= 3) T.BgPage else bg
    Box(
      modifier = Modifier
        .fillMaxSize()
        // Paint the status-bar strip in the header wash's top blue, so the band runs
        // edge-to-edge instead of leaving a white stripe above it.
        // On the Player tab the strip is the profile header's navy, so the dark head runs
        // up under the clock instead of a light band cutting across it.
        // The Chat tab is white edge to edge, so its strip is white too.
        .background(
          when {
            showProfile -> com.haraan.app.ui.profile.ProfileBandColor
            showChatList || showAlerts -> Color.White
            else -> Color(0xFFD9E8FF)
          }
        )
        .statusBarsPadding()
        .background(currentBg)
        // Only reserve the TOP inset, not the bottom bar's — the feed then fills to the
        // screen bottom and scrolls UNDER the floating bar, so match cards show behind it
        // (the list's own bottom contentPadding keeps the last card clear of the bar).
        .padding(top = padding.calculateTopPadding())
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Fixed app bar that lifts (frost + elevation) as the list scrolls beneath it —
        // the scroll-aware top bar that reads as a polished, native-quality app.
        // Index 0 is a 1dp anchor (see the list): the plan banner and ad rows after it are 0dp
        // for Hero, and a list that starts with 0dp rows reports index > 0 while at the top.
        val scrolled = listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8
        val topElev by animateDpAsState(if (scrolled) 6.dp else 0.dp, label = "topBarElev")
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .zIndex(1f)
            // A painted fade under the bar, not .shadow(): an elevation shadow is drawn by the
            // renderer above sibling overlays, so it bled as a grey line across the status-bar
            // edge of the profile and every other screen opened over the board.
            .drawWithContent {
              drawContent()
              val h = topElev.toPx()
              if (h > 0f) {
                drawRect(
                  Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.08f), Color.Transparent),
                    startY = size.height,
                    endY = size.height + h,
                  ),
                  topLeft = androidx.compose.ui.geometry.Offset(0f, size.height),
                  size = androidx.compose.ui.geometry.Size(size.width, h),
                )
              }
            }
            .background(currentBg)
        ) {
          // Header + board strip sit on a soft blue wash; the selected tab is a card of the
          // page colour that rises out of it, so the tab and the feed below read as one sheet.
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .background(Brush.verticalGradient(listOf(Color(0xFFD9E8FF), Color(0xFFEDF4FF))))
              .padding(horizontal = 12.dp)
              .padding(top = 12.dp)
          ) {
            Box(Modifier.padding(horizontal = 4.dp)) {
              CrexHeaderSection(
                onCreateMatch = { requireRankedAccess { showCreateWizard = true } },
                onJoinByCode = { showJoinDialog = true },
                onSearch = { showPlayerSearch = true },
              )
            }
            // Live/Finished/District/State board strip — back up top, directly under the header.
            Box(Modifier.tourTarget("boards")) {
              CrexTabsSection(
                selectedTab = selectedTab,
                onTabSelected = { selectedTab = it },
                sheetColor = currentBg,
              )
            }
          }
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp)
              .padding(bottom = 2.dp)
          ) {
          // Sport is a FILTER over the list, not a destination — it used to occupy
          // three primary nav slots. Shown only on Live/Finished: District and State
          // are leaderboards that do not filter by sport, and a chip row that did
          // nothing there would be a dead control.
          // Shown on Live/Finished (the feeds) and on District/State (the boards, which
          // rank by sport since the XP ledger started recording it). Scheduled keeps its
          // own Mine / Open-near-me toggle, and its cards carry a sport badge instead.
          // The boards rank one sport at a time, so they get no "All" chip.
          if (selectedTab != 2) {
            val isBoard = selectedTab == 3 || selectedTab == 4
            Box(Modifier.tourTarget("sports")) {
              SportFilterRow(
                selected = if (isBoard) boardSport else selectedSport,
                onSelected = { selectedSport = it },
                showAll = !isBoard,
              )
            }
          }
          }
        }

      com.haraan.app.ui.components.HaraanPullRefreshBox(
        isRefreshing = boardRefreshing,
        onRefresh = { refreshBoard() },
        ball = com.haraan.app.ui.components.pullBallFor(if (selectedTab >= 3) boardSport else selectedSport),
        lastFailed = boardRefreshFailed,
        modifier = Modifier.fillMaxSize(),
      ) {
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
          start = 16.dp,
          end = 16.dp,
          top = 0.dp,
          // Clears the floating bar (56dp) + its margins + the system nav inset, so the last
          // card can scroll fully clear of the bar while the rest passes behind it.
          bottom = 116.dp
        )
      ) {
        // 1dp anchor so "at the top" is index 0 / offset 0 even when the rows below are empty.
        item(key = "top-anchor") { Spacer(Modifier.height(1.dp)) }
        if (selectedTab == 0) {
          // ── LIVE: in-progress matches first, then what's coming up ──
          // The membership banner (/control → Finance → Membership settings). The server sends
          // it only to free-plan viewers, so it draws nothing for anyone already paying.
          item(key = "membership-promo") {
            com.haraan.app.ui.membership.MembershipPromoBanner(Modifier.padding(top = 4.dp, bottom = 12.dp))
          }
          // Right under the plan banner: a Haraan sponsor from /control (placement
          // "actionboard_banner"), else a Google banner. Hidden for plans with "No ActionBoard
          // banner ad" (Hero) — the server sends nothing to them.
          item(key = "actionboard-top-banner") { ActionBoardTopBanner(Modifier.padding(bottom = 12.dp)) }
          if (contactsAsk) item {
            ContactsOptInCard(
              onAllow = { contactsPermission.launch(android.Manifest.permission.READ_CONTACTS) },
              onDismiss = {
                contactsAsk = false
                scope.launch { com.haraan.app.data.ContactFriends.markAnswered(context, com.haraan.app.data.TokenStore.getSignedInToken(context)) }
              },
            )
          }
          //
          // Sport is a FILTER over the one ranked feed, not a switch. This used to be
          // `when (selectedSport) { "Cricket" -> feed; else -> empty }`, which was only
          // ever right because the bottom bar defaulted to Cricket — the moment sport
          // became a filter with an "All" default, every match vanished.
          // Only matches actually in play. The feed carries finished and not-yet-started
          // matches too (Finished and Scheduled have their own tabs), and showing them here
          // put "won by 3 wickets" results under a LIVE heading.
          val sportFeed = liveFeed?.let { rows ->
            rows
              .filter { it.isInPlay }
              .filter { selectedSport == "All" || it.sport.equals(selectedSport, ignoreCase = true) }
          }
          // ONE list, already ranked by the server: starred → nearest → live →
          // freshest. The ⭐ on the card carries "an admin picked this" without
          // costing a heading.
          when {
            sportFeed == null -> item { GameHubFeedSkeleton() }
            sportFeed.isEmpty() -> item {
              // The feed also carries not-yet-started matches: the first one is the
              // honest "what's next", and Scheduled is where it lives.
              val sportRows = liveFeed.orEmpty().filter { selectedSport == "All" || it.sport.equals(selectedSport, ignoreCase = true) }
              val next = sportRows.firstOrNull { !it.isInPlay && !it.hasFinished }
              val anyResults = sportRows.any { it.hasFinished }
              BoardEmpty(
                title = emptyLiveLabel(selectedSport),
                finished = false,
                nextLabel = next?.let { "${it.team1.ifBlank { "Team A" }} vs ${it.team2.ifBlank { "Team B" }}" },
                onNext = { selectedTab = 2 },
                onCreate = { requireRankedAccess { showCreateWizard = true } },
                altLabel = if (anyResults) "Recent results" else null,
                onAlt = { selectedTab = 1 },
              )
            }
            else -> {
              item { CrexLeagueTitle("Matches near you") }
              feedWithAds(sportFeed, feedHouseAds, "live") { rows -> LiveFeedGroup(rows = rows, onMatchClick = onMatchClick) }
              item { Spacer(modifier = Modifier.height(8.dp)) }
            }
          }
          // "Players to follow" under the matches — switched, titled and filled from /control.
          spotlight?.takeIf { it.liveEnabled && it.players.isNotEmpty() }?.let { s ->
            item(key = "player-spotlight") {
              com.haraan.app.ui.social.PlayerSpotlightRow(
                spotlight = s,
                repository = playerRepository,
                tokenProvider = { com.haraan.app.data.TokenStore.getSignedInToken(context) },
                onOpenPlayer = { pid -> searchedPlayerId = pid },
                bleed = 16.dp,
                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
              )
            }
          }
        } else if (selectedTab == 1) {
          // ── FINISHED: completed results, from the SAME feed the Live tab reads. ──
          //
          // This tab was hardcoded to an empty state with a note saying no finished feed
          // existed. It did: `/api/live-matches` returns completed matches too, and the
          // app already had them in hand — the Live tab simply filters them out. So every
          // finished match in the district was invisible, on a tab whose only job is to
          // show them.
          val finishedFeed = liveFeed?.let { rows ->
            rows
              .filter { it.hasFinished }
              .filter { selectedSport == "All" || it.sport.equals(selectedSport, ignoreCase = true) }
              // Latest result first. The feed is ranked by distance, which put a match
              // that ended this morning above the one that ended a minute ago.
              // sortedByDescending is stable: undated rows keep the feed order, last.
              .sortedByDescending { it.completedAt ?: Long.MIN_VALUE }
          }
          when {
            finishedFeed == null -> item { GameHubFeedSkeleton() }
            finishedFeed.isEmpty() -> item {
              BoardEmpty(
                title = emptyFinishedLabel(selectedSport),
                finished = true,
                onCreate = { requireRankedAccess { showCreateWizard = true } },
                altLabel = "Scheduled",
                onAlt = { selectedTab = 2 },
              )
            }
            else -> {
              // Distance AND time: results near the viewer first, then the rest - each
              // part latest-finished first. A measured distance decides "near"; with no
              // GPS fix on either side, the viewer's own district stands in for it.
              val (near, far) = finishedFeed.partition { row ->
                row.distanceKm?.let { it <= FINISHED_NEAR_KM } ?: row.isLocalToViewer
              }
              if (near.isNotEmpty() && far.isNotEmpty()) {
                item { CrexLeagueTitle("Near you") }
                feedWithAds(near, feedHouseAds, "finished-near") { rows -> LiveFeedGroup(rows = rows, onMatchClick = onMatchClick) }
                item { Spacer(modifier = Modifier.height(8.dp)) }
                item { CrexLeagueTitle("Other results") }
                feedWithAds(far, feedHouseAds, "finished-far") { rows -> LiveFeedGroup(rows = rows, onMatchClick = onMatchClick) }
              } else {
                item { CrexLeagueTitle(if (near.isNotEmpty()) "Near you" else "Recent results") }
                feedWithAds(finishedFeed, feedHouseAds, "finished") { rows -> LiveFeedGroup(rows = rows, onMatchClick = onMatchClick) }
              }
              item { Spacer(modifier = Modifier.height(8.dp)) }
            }
          }
        } else if (selectedTab == 2) {
          // ── SCHEDULED: "Mine" = your not-yet-started matches + incoming join requests;
          // "Open near me" = nearby matches looking for players you can request to join. ──
          item {
            ScheduledSubToggle(
              selected = scheduledSubTab,
              // Join requests live on the Chat tab now, so badging "Mine" with their count
              // would point at a list that no longer contains them.
              requestCount = 0,
              onSelect = { scheduledSubTab = it },
            )
            Spacer(modifier = Modifier.height(6.dp))
          }
          if (scheduledSubTab == 0) {
            // Join requests used to live here. They moved to the Chat tab: a request is
            // someone reaching out and waiting on an answer, which is what that screen is
            // for — and three taps into a sub-tab is where they went unanswered.
            val scheduled = scheduledMatches
            when {
              scheduled == null -> item { GameHubFeedSkeleton() }
              scheduled.isEmpty() -> item {
                ScheduledEmpty(onCreate = { requireRankedAccess { showCreateWizard = true } })
              }
              else -> {
                item {
                  CrexLeagueTitle(
                    "Your scheduled matches",
                    trailing = if (scheduled.size == 1) "1 match" else "${scheduled.size} matches",
                  )
                }
                items(scheduled, key = { it.id }) { m ->
                  // animateItem: starting one (it leaves for Live) slides the rest up
                  // instead of the list snapping shut under the finger.
                  Box(Modifier.animateItem().padding(bottom = 12.dp)) {
                    ScheduledMatchCard(
                      match = m,
                      onStart = { startScheduledMatch(m) },
                      onOpen = { onMatchClick(m.id) },
                      onTeamChat = {
                        scope.launch {
                          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
                          when (val r = if (token == null) null else dmRepository.teamGroup(token, m.id)) {
                            is com.haraan.app.data.DirectMessageRepository.GroupResult.Ready -> {
                              chatReload++
                              showChatList = true
                              openThread = r.thread
                            }
                            is com.haraan.app.data.DirectMessageRepository.GroupResult.Refused ->
                              Toast.makeText(context, r.message, Toast.LENGTH_LONG).show()
                            else -> Toast.makeText(context, "Couldn't open the team chat. Try again.", Toast.LENGTH_SHORT).show()
                          }
                        }
                      },
                    )
                  }
                }
              }
            }
          } else {
            // ── OPEN NEAR ME: request to join a nearby match looking for players. ──
            val open = openMatches
            when {
              open == null -> item { GameHubFeedSkeleton() }
              open.isEmpty() -> item {
                CrexTabEmpty("No open matches near you right now. Turn on \"Looking for players\" when you create one.")
              }
              else -> {
                item { CrexLeagueTitle("Open matches near you") }
                items(open, key = { "open-" + it.id }) { m ->
                  OpenMatchCard(
                    match = m,
                    onOpen = { onMatchClick(m.id) },
                    onRequest = {
                      scope.launch {
                        val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
                        if (token == null) {
                          Toast.makeText(context, "Please sign in to request to join.", Toast.LENGTH_SHORT).show()
                        } else if (matchRepository.requestToJoin(token, m.id)) {
                          Toast.makeText(context, "Request sent to the match owner.", Toast.LENGTH_SHORT).show()
                          joinReload++
                        } else Toast.makeText(context, "Couldn't send request. Try again.", Toast.LENGTH_SHORT).show()
                      }
                    },
                    onCancel = {
                      scope.launch {
                        val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
                        if (token != null) matchRepository.cancelJoinRequest(token, m.id)
                        joinReload++
                      }
                    },
                  )
                  Spacer(modifier = Modifier.height(10.dp))
                  val openIndex = open.indexOf(m)
                  val every = com.haraan.app.ui.ads.actionBoardFeedEvery()
                  if ((openIndex + 1) % every == 0 && com.haraan.app.ui.ads.actionBoardFeedHasAd(feedHouseAds)) {
                    com.haraan.app.ui.ads.ActionBoardFeedAd(
                      position = openIndex / every,
                      houseAds = feedHouseAds,
                      modifier = Modifier.padding(bottom = 10.dp),
                    )
                  }
                }
              }
            }
          }
        } else if (selectedTab == 3) {
          // Just the board: the "Your district" summary card was removed at the user's ask.
          item {
            CrexLeaderboardSection(
              isStateBoard = false,
              // The District tab ranks every district of the viewer's state together.
              location = districtSummary?.state,
              onPlayerClick = { selectedLeaderboardPlayer = it },
              sport = boardSport,
              refreshKey = boardRefreshKey,
              board = boardKind,
            )
          }
        } else if (selectedTab == 4) {
          item {
            CrexLeaderboardSection(
              isStateBoard = true,
              // The State tab ranks every state together: the all-India board.
              location = null,
              onPlayerClick = { selectedLeaderboardPlayer = it },
              sport = boardSport,
              refreshKey = boardRefreshKey,
              board = boardKind,
            )
          }
        }
        // Same signature as the website's pages: "Made with ♥ in Andhra Pradesh", big and
        // faint at the very end of every ActionBoard tab.
        item(key = "made-with-love") { MadeWithLoveMark() }
      }
      }
      }

      // Bat / ball: switch the cricket boards between the XP ranking, top batters and
      // top bowlers. Tapping the lit one goes back to XP.
      if ((selectedTab == 3 || selectedTab == 4) && boardSport.equals("cricket", ignoreCase = true)) {
        BatBallSwitch(
          selected = cricketBoard,
          onSelect = { cricketBoard = if (cricketBoard == it) "xp" else it },
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .navigationBarsPadding()
            .padding(end = 16.dp, bottom = 92.dp),
        )
      }

      // Chat is a bottom-bar destination, so its list renders INSIDE the scaffold body:
      // the bottom bar stays visible (Chat active) and there is no back arrow. Drawn last
      // in this Box so it sits over the board, above the bar. A single conversation is
      // still a pushed screen with its own back button, rendered outside the scaffold.
      if (showChatList) {
        // Join requests, opened from the Chat tab's row. A full screen rather than a
        // sheet: accepting one puts a stranger in your squad, which deserves the room to
        // read who they are and what they said.
        if (showJoinRequests) {
          com.haraan.app.ui.DismissOnBack(true) { showJoinRequests = false }
          androidx.compose.foundation.layout.Column(
            Modifier
              .fillMaxSize()
              .background(Color.White)
              .zIndex(6f),
          ) {
            Row(
              Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                Modifier.size(38.dp).clip(CircleShape).background(HaraanColors.Field)
                  .pressable { showJoinRequests = false },
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  Icons.Default.ArrowBack,
                  "Back",
                  tint = HaraanColors.TextPrimary,
                  modifier = Modifier.size(18.dp),
                )
              }
              Spacer(Modifier.width(12.dp))
              Text(
                "Join requests",
                color = HaraanColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
              )
            }
            if (incomingJoinRequests.isEmpty()) {
              Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                  "No one is waiting on you.",
                  color = HaraanColors.TextSecondary,
                  fontSize = 13.5.sp,
                )
              }
            } else {
              androidx.compose.foundation.lazy.LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
              ) {
                items(incomingJoinRequests, key = { "req-" + it.id }) { r ->
                  JoinRequestCard(
                    request = r,
                    onAccept = {
                      scope.launch {
                        val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
                        if (token != null && matchRepository.respondToJoinRequest(token, r.id, accept = true)) {
                          Toast.makeText(context, "${r.playerName} added to the match.", Toast.LENGTH_SHORT).show()
                          joinReload++; scheduledReload++
                        } else Toast.makeText(context, "Couldn't accept. Try again.", Toast.LENGTH_SHORT).show()
                      }
                    },
                    onDecline = {
                      scope.launch {
                        val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
                        if (token != null) matchRepository.respondToJoinRequest(token, r.id, accept = false)
                        joinReload++
                      }
                    },
                  )
                  Spacer(modifier = Modifier.height(10.dp))
                }
              }
            }
          }
        }

        // The title shows the active account's username; a session from before the
        // switcher existed isn't in the roster yet, so adopt it here the same way the
        // Player tab does (idempotent — a no-op once the roster knows this token).
        LaunchedEffect(Unit) {
          if (com.haraan.app.data.AccountStore.active(context) == null) {
            val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
            val me = token?.let { runCatching { profileRepository.fetchMe(it) }.getOrNull() }
            if (me != null) {
              com.haraan.app.data.AccountStore.adoptExistingSessionIfNeeded(context, me)
              accounts = com.haraan.app.data.AccountStore.accounts(context)
            }
          }
        }
        com.haraan.app.ui.social.ChatListScreen(
          load = {
            val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
            if (token == null) com.haraan.app.data.DirectMessageRepository.ThreadsResult.Failed
            else dmRepository.threads(token)
          },
          onOpenThread = { openThread = it },
          onNewGroup = { requireRankedAccess { showNewGroup = true } },
          // Instagram-style: the title is who you are, and tapping it switches account.
          accountLabel = remember(accounts) {
            com.haraan.app.data.AccountStore.active(context)?.let { a ->
              a.username?.takeIf { it.isNotBlank() } ?: a.name.takeIf { it.isNotBlank() }
            }
          },
          onOpenAccounts = { showAccounts = true },
          joinRequests = incomingJoinRequests,
          onOpenRequests = { showJoinRequests = true },
          // Hardware back from the Chat tab returns to the board.
          onClose = { showChatList = false },
          showBack = false,
          reloadKey = chatReload,
          // Long-press on a row: pin, mute, archive, delete chat — all per viewer.
          onAction = { t, action ->
            val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
            if (token == null) {
              "Sign in again to do that."
            } else {
              val outcome = when (action) {
                is com.haraan.app.ui.social.ChatListAction.Pin -> dmRepository.pin(token, t.id, action.pinned)
                is com.haraan.app.ui.social.ChatListAction.Archive -> dmRepository.archive(token, t.id, action.archived)
                com.haraan.app.ui.social.ChatListAction.Clear -> dmRepository.clear(token, t.id)
                is com.haraan.app.ui.social.ChatListAction.Mute ->
                  if (dmRepository.mute(token, t.id, action.hours) != null) com.haraan.app.data.DirectMessageRepository.Outcome.Ok
                  else com.haraan.app.data.DirectMessageRepository.Outcome.Failed
              }
              when (outcome) {
                com.haraan.app.data.DirectMessageRepository.Outcome.Ok -> null
                is com.haraan.app.data.DirectMessageRepository.Outcome.Refused -> outcome.message
                com.haraan.app.data.DirectMessageRepository.Outcome.Failed -> "Couldn't reach Haraan. Try again."
              }
            }
          },
          // A pull on the inbox also re-reads join requests (the row at its top).
          onPullRefresh = {
            val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
            if (token != null) {
              runCatching { matchRepository.getIncomingJoinRequests(token) }.getOrNull()
                ?.let { incomingJoinRequests = it }
            }
          },
          modifier = Modifier.fillMaxSize(),
        )
      }

      // Home feed as a bottom-bar tab: the Instagram-style social feed, rendered inside the
      // scaffold body so the bar stays visible (Home active). Drawn over the board.
      if (showHomeFeed) {
        HomeFeedScreen(
          repository = playerRepository,
          tokenProvider = { com.haraan.app.data.TokenStore.getToken(context) },
          onOpenPlayer = { pid -> searchedPlayerId = pid },
          // The + "New" bubble now opens the real create-post flow (pick → preview + caption),
          // gated behind a complete ranked profile.
          onCreatePost = { requireRankedAccess { postPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } },
          reloadKey = feedReload,
          onOpenMatch = onMatchClick,
          // Universal ActionBoard exit: leave the feed AND return to Pulse, and reset the
          // feed flag so re-entry lands on Matches (the chosen default) rather than here.
          onBack = { showHomeFeed = false; onBack() },
          modifier = Modifier.fillMaxSize(),
        )
      }

      // Player profile as a bottom-bar tab: rendered inside the scaffold body so the bar
      // stays visible (Player active) and there's no "Player Profile" back bar. Another
      // player's profile (from search / a leaderboard) stays a pushed screen, below.
      if (showProfile) {
        com.haraan.app.ui.profile.PlayerProfileScreen(
          onOpenMatch = { id -> onMatchClick(id) },
          onBack = { showProfile = false },
          fetchProfile = {
            val token = com.haraan.app.data.TokenStore.getToken(context)
              ?: throw IllegalStateException("Please sign in to view your profile.")
            profileRepository.fetchMe(token)
          },
          isSelf = true,
          showTopBar = false,
          onOpenAccounts = { showAccounts = true },
          // An app that was signed in BEFORE the switcher existed has a live token and an
          // empty roster. Adopting it here — the moment we know whose profile that token
          // belongs to — is what stops the sheet claiming there are no accounts while the
          // user is plainly signed in. Idempotent, so running on every load is fine.
          onProfileLoaded = { profile ->
            com.haraan.app.data.AccountStore.adoptExistingSessionIfNeeded(context, profile)
            com.haraan.app.data.AccountStore.refreshDisplay(context, profile)
            accounts = com.haraan.app.data.AccountStore.accounts(context)
          },
          onCreateMatch = {
            showProfile = false
            requireRankedAccess { showCreateWizard = true }
          },
          // A card in the Tournaments tab opens that tournament's page.
          onOpenTournament = onTournamentClick,
          onCreateTournament = { requireRankedAccess { createTournamentSport = "" } },
          onOpenFollowers = { pid, name -> followList = Triple(pid, com.haraan.app.ui.social.FollowRelation.FOLLOWERS, name) },
          onOpenFollowing = { pid, name -> followList = Triple(pid, com.haraan.app.ui.social.FollowRelation.FOLLOWING, name) },
          onMessage = { pid, name ->
            scope.launch {
              val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
              when (val r = if (token == null) null else dmRepository.openWith(token, pid)) {
                is com.haraan.app.data.DirectMessageRepository.OpenChatResult.Ready ->
                  openThread = com.haraan.app.data.ChatThread(
                    id = r.conversationId, playerId = pid, name = name,
                    username = null, avatar = null, lastMessage = null,
                    lastMessageAt = null, unreadCount = 0,
                  )
                is com.haraan.app.data.DirectMessageRepository.OpenChatResult.NotAllowed ->
                  Toast.makeText(context, "You can't message this player. Follow them first — if they don't follow back, your message goes to them as a request.", Toast.LENGTH_LONG).show()
                else ->
                  Toast.makeText(context, "Couldn't open the chat. Try again.", Toast.LENGTH_SHORT).show()
              }
            }
          },
          modifier = Modifier.fillMaxSize(),
        )
      }

      // Alerts as a bottom-bar tab: the notification inbox, a full page inside the scaffold
      // body so the bar stays visible (Alerts lit) and the list has the whole screen. It
      // used to be a half-height ModalBottomSheet over the board. Drawn last in this Box so
      // it sits over every other tab. Hardware back returns to the board.
      if (showAlerts) {
        NotificationsScreen(
          onClose = { showAlerts = false },
          showBack = false,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }

    if (showCreateWizard) {
      com.haraan.app.ui.matches.create.CreateMatchWizard(
        sport = selectedSport,
        prefill = rematchSeed,
        onDismiss = { showCreateWizard = false },
        onHostTournament = { sport ->
          showCreateWizard = false
          createTournamentSport = sport
        },
        onCreate = { draft ->
          if (!isCreatingMatch) {
            isCreatingMatch = true
            scope.launch {
              try {
                // getSignedInToken, not getToken: a guest's "skipped_guest" token is
                // non-blank. The ranked-access gate should already have caught this;
                // this is the backstop.
                val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
                if (token == null) {
                  Toast.makeText(context, "Please sign in to create a match.", Toast.LENGTH_LONG).show()
                } else {
                  val emblems = com.haraan.app.ui.matches.create.teamEmblems
                  val result = matchRepository.createMatch(
                    token = token,
                    sport = draft.sport,
                    matchType = draft.type.serverValue,
                    overs = draft.overs,
                    ball = draft.ball.serverValue,
                    // The sport's own format, as chosen on the Rules step. Lands in
                    // `sport_state.format` so the scorer reopens on the real numbers
                    // instead of the 45-minute / best-of-3 defaults it used to assume.
                    format = draft.format.toServerMap(),
                    playersPerSide = draft.playersPerSide,
                    venue = draft.venue,
                    locality = draft.locality,
                    onHaraanTurf = draft.onHaraanTurf,
                    teamA = draft.teamA,
                    teamB = draft.teamB,
                    squadA = draft.squadA.toList(),
                    squadB = draft.squadB.toList(),
                    benchA = draft.benchA.toList(),
                    benchB = draft.benchB.toList(),
                    teamAEmblem = emblems.getOrNull(draft.teamAEmblem)?.key,
                    teamBEmblem = emblems.getOrNull(draft.teamBEmblem)?.key,
                    venueBookingId = draft.venueBookingId,
                    isPrivate = draft.isPrivate,
                    latitude = draft.latitude,
                    longitude = draft.longitude,
                    district = draft.locationDistrict,
                    // Future kick-off as ISO-8601 (with offset), or null for "play now".
                    // SimpleDateFormat, not java.time: minSdk 24 has no Instant without
                    // desugaring, and this string is all the server needs.
                    scheduledAtIso = draft.scheduledAt?.let { millis ->
                      java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", java.util.Locale.US)
                        .format(java.util.Date(millis))
                    },
                    openToJoin = draft.openToJoin,
                    slotsNeeded = draft.slotsNeeded,
                  )
                  // Upload any custom team crests now that the match (and its id) exist.
                  // A failed upload doesn't fail the whole creation — the emblem stands in.
                  uploadTeamLogoIfPresent(context, matchRepository, token, result.matchId, "home", draft.teamAPhoto)
                  uploadTeamLogoIfPresent(context, matchRepository, token, result.matchId, "away", draft.teamBPhoto)
                  // A saved team used in a match moves up its search. Off the main path:
                  // a failed count never holds up the toss.
                  listOfNotNull(draft.teamASavedId, draft.teamBSavedId).distinct().forEach { id ->
                    scope.launch { runCatching { savedTeamRepository.markUsed(token, id) } }
                  }
                  showCreateWizard = false

                  // Scheduled for later → don't run the toss/scorer now. The match waits
                  // in the Scheduled tab until the creator starts it. Applies to every
                  // sport; land the user on that tab so they can see it queued.
                  if (draft.scheduledAt != null) {
                    Toast.makeText(context, "Match scheduled — start it from the Scheduled tab.", Toast.LENGTH_LONG).show()
                    if (result.isPrivate && result.joinCode.isNotBlank()) createdJoinCode = result.joinCode
                    selectedTab = 2
                    scheduledReload++
                    return@launch
                  }

                  // Football has no toss and no innings — it goes straight to the goal
                  // scorer. Cricket keeps coin flip → bat/bowl → opening lineup → start.
                  if (draft.sport.equals("football", ignoreCase = true)) {
                    footballSetup = com.haraan.app.ui.matches.FootballScorerSetup(
                      matchId = result.matchId.toString(),
                      teamA = draft.teamA,
                      teamB = draft.teamB,
                      teamAEmblem = emblems.getOrNull(draft.teamAEmblem)?.key ?: "",
                      teamBEmblem = emblems.getOrNull(draft.teamBEmblem)?.key ?: "",
                      formatLabel = "${draft.formatLabel} · ${draft.playersPerSide}-a-side",
                      // The clock runs on the half length the creator actually chose,
                      // not the 45-minute default no gully match plays.
                      halfLengthMin = draft.halfLengthMin,
                      isPrivate = result.isPrivate,
                      joinCode = result.joinCode,
                      // Squads travel with the setup so a goal can be attributed to a
                      // player instead of going down as an anonymous tally.
                      squadA = draft.squadA.toList(),
                      squadB = draft.squadB.toList(),
                    )
                    return@launch
                  }

                  // Volleyball, basketball, kabaddi, tennis and table tennis have no toss
                  // and no innings — the match simply starts. Falling through to the block
                  // below would have opened a CRICKET coin flip on a volleyball match, so
                  // they go straight to their own detail screen, where the creator's Score
                  // button opens the right keypad for the sport.
                  // Badminton joined them: its old scorer posted each whole GAME as one rally point,
                  // which a rally-scored board counts as a single point.
                  val boardSports = setOf("volleyball", "basketball", "kabaddi", "tennis", "table_tennis", "badminton")
                  if (draft.sport.lowercase() in boardSports) {
                    if (result.isPrivate && result.joinCode.isNotBlank()) createdJoinCode = result.joinCode
                    onMatchClick(result.matchId.toString())
                    return@launch
                  }

                  // The share code (private) is surfaced after the toss, not before.
                  tossSetup = com.haraan.app.ui.matches.TossSetup(
                    matchId = result.matchId.toString(),
                    teamA = draft.teamA,
                    teamB = draft.teamB,
                    squadA = draft.squadA.toList(),
                    squadB = draft.squadB.toList(),
                    isPrivate = result.isPrivate,
                    joinCode = result.joinCode,
                    teamAEmblem = emblems.getOrNull(draft.teamAEmblem)?.key,
                    teamBEmblem = emblems.getOrNull(draft.teamBEmblem)?.key,
                    teamAPhoto = draft.teamAPhoto,
                    teamBPhoto = draft.teamBPhoto,
                  )
                }
              } catch (e: Exception) {
                Toast.makeText(context, e.message ?: "Failed to create match.", Toast.LENGTH_LONG).show()
              } finally {
                isCreatingMatch = false
              }
            }
          }
        },
        // Both use getSignedInToken rather than a null/blank check: a guest's
        // "skipped_guest" token is non-blank, so the old checks sent a doomed
        // authenticated request instead of degrading quietly.
        searchPlayers = { query ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) emptyList() else playerRepository.search(token, query, includeSelf = true)
        },
        loadBookings = {
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) emptyList() else accountRepository.fetchBookings(token)
        },
        savedTeams = remember(savedTeamRepository) {
          object : com.haraan.app.data.SavedTeamsAccess {
            override suspend fun search(query: String, sport: String) =
              com.haraan.app.data.TokenStore.getSignedInToken(context)
                ?.let { savedTeamRepository.search(it, query, sport) }
                ?: com.haraan.app.data.SavedTeamsPage(false, emptyList())
            override suspend fun save(
              id: Long?, name: String, sport: String, emblem: Int,
              members: List<com.haraan.app.data.SquadMember>,
            ) = com.haraan.app.data.TokenStore.getSignedInToken(context)
              ?.let { savedTeamRepository.save(it, id, name, sport, emblem, members) }
              ?: com.haraan.app.data.SaveTeamResult.Failed("Sign in to save teams.")
            override suspend fun markUsed(id: Long) {
              com.haraan.app.data.TokenStore.getSignedInToken(context)?.let { savedTeamRepository.markUsed(it, id) }
            }
          }
        },
        modifier = Modifier.statusBarsPadding(),
      )
    }

    createTournamentSport?.let { tournamentSport ->
      com.haraan.app.ui.matches.create.CreateTournamentWizard(
        sport = tournamentSport.ifEmpty { null },
        onDismiss = { createTournamentSport = null },
        creating = isCreatingTournament,
        // The organiser is usually the host: prefill from the signed-in account.
        loadOrganizer = {
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) null
          else runCatching { accountRepository.fetchAccount(token) }.getOrNull()?.let { it.name to it.phone }
        },
        onCreate = { draft ->
          if (!isCreatingTournament) {
            isCreatingTournament = true
            scope.launch {
              try {
                val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
                if (token == null) {
                  Toast.makeText(context, "Please sign in to host a tournament.", Toast.LENGTH_LONG).show()
                } else {
                  val created = com.haraan.app.data.TournamentRepository()
                    .create(context, token, draft.toNewTournament())
                  createTournamentSport = null
                  Toast.makeText(context, "Tournament created", Toast.LENGTH_SHORT).show()
                  onTournamentClick(created.id)
                }
              } catch (e: com.haraan.app.data.TournamentCreateException) {
                Toast.makeText(context, e.message, Toast.LENGTH_LONG).show()
              } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
              } catch (_: Exception) {
                Toast.makeText(context, "Couldn't reach Haraan. Check your connection and try again.", Toast.LENGTH_LONG).show()
              } finally {
                isCreatingTournament = false
              }
            }
          }
        },
        modifier = Modifier.statusBarsPadding(),
      )
    }

    // Football scorer. Every tap records an EVENT — the server counts the goals and
    // hands back the scoreline, so the tally on screen can't drift from the match's
    // own timeline. `null` back means the call failed; the screen keeps its
    // optimistic value rather than snapping backwards mid-match.
    footballSetup?.let { setup ->
      com.haraan.app.ui.matches.FootballScorerScreen(
        setup = setup,
        onGoal = { side, player, _, minute, assist ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) null
          else matchRepository.recordMatchEvent(
            token = token,
            matchId = setup.matchId,
            kind = "goal",
            side = side,
            minute = minute,
            playerName = player,
            relatedName = assist,
          )
        },
        onClock = { clockJson ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token != null) matchRepository.updateSportState(token, setup.matchId, org.json.JSONObject().put("clock", clockJson))
        },
        onMarker = { kind, side, minute, note ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token != null) matchRepository.recordMatchEvent(token = token, matchId = setup.matchId, kind = kind, side = side, minute = minute, note = note)
        },
        onCard = { side, player, kind, minute ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) null
          else matchRepository.recordMatchEvent(
            token = token,
            matchId = setup.matchId,
            kind = kind,
            side = side,
            minute = minute,
            playerName = player,
          )
        },
        onUndoGoal = { side ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) null
          else matchRepository.undoMatchEvent(token, setup.matchId, side)
        },
        onStat = { kind, side, inc ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token != null) matchRepository.adjustStat(token, setup.matchId, kind, side, inc)
        },
        finishMatch = {
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token != null && matchRepository.completeMatch(token, setup.matchId)) {
            // The scorer's post-match rewards; everyone else in the squads gets a push.
            com.haraan.app.data.rewards.RewardsNav.open(setup.matchId)
          }
        },
        onDone = { footballSetup = null },
        modifier = Modifier.statusBarsPadding(),
      )
    }

    tossSetup?.let { setup ->
      com.haraan.app.ui.matches.TossScreen(
        matchId = setup.matchId,
        teamA = setup.teamA,
        teamB = setup.teamB,
        squadA = setup.squadA,
        squadB = setup.squadB,
        teamAEmblem = setup.teamAEmblem,
        teamBEmblem = setup.teamBEmblem,
        teamAPhoto = setup.teamAPhoto,
        teamBPhoto = setup.teamBPhoto,
        onStarted = {
          val startedId = setup.matchId
          val startedPrivate = setup.isPrivate
          val startedCode = setup.joinCode
          tossSetup = null
          // Started from the Scheduled tab? It's Live now — drop it from that list.
          scheduledReload++
          // The match is now Live — open its detail screen so the creator lands on the
          // scorer/scoreboard instead of being dropped back on the list.
          onMatchClick(startedId)
          // Private match → surface the share code so the group can follow it. Shown after
          // the detail screen is pushed; the dialog rides on top of it.
          if (startedPrivate && startedCode.isNotBlank()) createdJoinCode = startedCode
        },
        onCancel = {
          tossSetup = null
          if (setup.isPrivate && setup.joinCode.isNotBlank()) createdJoinCode = setup.joinCode
          else Toast.makeText(context, "Match created — toss it later from the match.", Toast.LENGTH_SHORT).show()
        },
      )
    }

    createdJoinCode?.let { code ->
      PrivateMatchShareDialog(
        code = code,
        onDismiss = { createdJoinCode = null },
      )
    }

    if (showJoinDialog) {
      JoinMatchSheet(
        repository = matchRepository,
        initialCode = joinSheetCode,
        onDismiss = { showJoinDialog = false; joinSheetCode = "" },
        onOpenMatch = { code ->
          showJoinDialog = false
          joinSheetCode = ""
          onJoinByCode(code)
        },
        onOpenPlayer = { pid ->
          showJoinDialog = false
          joinSheetCode = ""
          searchedPlayerId = pid
        },
        // Joining to play is ranked: sign-in + player profile first, then straight back
        // into the sheet with the code they already typed.
        onNeedsAccount = { code ->
          showJoinDialog = false
          joinSheetCode = code
          requireRankedAccess { showJoinDialog = true }
        },
      )
    }

    // Full-screen so the keyboard and a long result list get the whole viewport,
    // rather than fighting the board behind a half-height sheet.
    if (showPlayerSearch) {
      com.haraan.app.ui.social.PlayerSearchScreen(
        onClose = { showPlayerSearch = false },
        // Opens the same real profile the leaderboard uses — no second, lesser
        // profile card for people who arrived via search.
        onOpenPlayer = { playerId -> searchedPreview = null; searchedPlayerId = playerId },
        onOpenPlayerRow = { row ->
          searchedPreview = com.haraan.app.ui.profile.ProfilePreview(
            name = row.name, avatar = row.avatar, handle = row.username,
            place = listOfNotNull(row.district, row.state).filter { it.isNotBlank() }.joinToString(", ").ifBlank { null },
          )
          searchedPlayerId = row.playerId
        },
      )
    }

    // Compose-a-post: review/crop + caption + Share for the picked image(s).
    if (pendingPostUris.isNotEmpty()) {
      com.haraan.app.ui.social.CreatePostScreen(
        imageUris = pendingPostUris,
        onClose = { pendingPostUris = emptyList() },
        onPosted = {
          pendingPostUris = emptyList()
          // Re-fetch the Home feed so the new post shows on top; jump to the feed tab.
          feedReload += 1
          showChatList = false; showProfile = false; showHomeFeed = true
        },
      )
    }

    // Another player's full profile, as one reusable overlay: opened from search (below)
    // and from a follower/following list (further down, ABOVE that list).
    val otherPlayerProfile: @Composable (String, com.haraan.app.ui.profile.ProfilePreview?, () -> Unit) -> Unit = { playerId, preview, back ->
      com.haraan.app.ui.profile.PlayerProfileScreen(
        onOpenMatch = { id -> onMatchClick(id) },
        onBack = back,
        preview = preview,
        onSetFeedMuted = { muted ->
          val t = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (t == null) null else playerRepository.setFeedMuted(t, playerId, muted)
        },
        fetchProfile = {
          val token = com.haraan.app.data.TokenStore.getToken(context)
          profileRepository.fetchPlayer(token, playerId)
        },
        onToggleFollow = { follow ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) null else playerRepository.setFollowing(token, playerId, follow)
        },
        // Safety actions live in the profile's top-bar overflow. Both need a SIGNED-IN
        // token specifically — a guest token would 401, and the menu hides the items
        // rather than offering an action that cannot work.
        onSetBlocked = { blocked ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) null else playerRepository.setBlocked(token, playerId, blocked)
        },
        onReport = { reason, details ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          token != null && playerRepository.reportPlayer(token, playerId, reason, details)
        },
        onOpenFollowers = { pid, name -> listProfileId = null; followList = Triple(pid, com.haraan.app.ui.social.FollowRelation.FOLLOWERS, name) },
        onOpenFollowing = { pid, name -> listProfileId = null; followList = Triple(pid, com.haraan.app.ui.social.FollowRelation.FOLLOWING, name) },
        onMessage = { pid, name ->
          scope.launch {
            val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
            when (val r = if (token == null) null else dmRepository.openWith(token, pid)) {
              is com.haraan.app.data.DirectMessageRepository.OpenChatResult.Ready ->
                openThread = com.haraan.app.data.ChatThread(
                  id = r.conversationId, playerId = pid, name = name,
                  username = null, avatar = null, lastMessage = null,
                  lastMessageAt = null, unreadCount = 0,
                )
              // Say WHY rather than doing nothing — the rule is not obvious.
              is com.haraan.app.data.DirectMessageRepository.OpenChatResult.NotAllowed ->
                Toast.makeText(context, "You can't message this player. Follow them first — if they don't follow back, your message goes to them as a request.", Toast.LENGTH_LONG).show()
              else ->
                Toast.makeText(context, "Couldn't open the chat. Try again.", Toast.LENGTH_SHORT).show()
            }
          }
        },
        onOpenTournament = onTournamentClick,
        modifier = Modifier.statusBarsPadding(),
      )
    }

    searchedPlayerId?.let { pid ->
      // The preview is set only by a search-row tap and cleared on back.
      otherPlayerProfile(pid, searchedPreview) { searchedPlayerId = null; searchedPreview = null }
    }

    if (showMenu) {
      com.haraan.app.ui.profile.ActionMenuScreen(
        onClose = { showMenu = false },
        onProfile = { showProfile = true },
        onLeaderboards = { showMenu = false; selectedTab = 2 },
        onSettings = { showMenu = false; showSettings = true },
        onSignOut = {
          // Signs out the ACTIVE account only and falls through to the next one on the
          // device — it no longer wipes every account just because one was signed out.
          // Reaching the login wall now means the last account is gone.
          val active = com.haraan.app.data.AccountStore.active(context)
          scope.launch {
            if (active != null) runCatching { authRepository.logout(active.token) }
            val fallback = if (active != null) {
              com.haraan.app.data.AccountStore.remove(context, active.playerId)
            } else {
              com.haraan.app.data.AccountStore.clearAll(context); null
            }
            accounts = com.haraan.app.data.AccountStore.accounts(context)
            // Drop the cached gate result with the session, or the next Create tap
            // would sail past a login that is no longer there.
            profileReady = false
            showMenu = false
            if (fallback == null) {
              com.haraan.app.data.TokenStore.clearToken(context)
              Toast.makeText(context, "Signed out.", Toast.LENGTH_SHORT).show()
              onSignedOutCompletely()
            } else {
              com.haraan.app.push.PushRegistrar.syncToken(context)
              Toast.makeText(context, "Now signed in as ${fallback.handleOrId}.", Toast.LENGTH_SHORT).show()
              onSessionChanged()
            }
          }
        },
        fetchProfile = {
          val token = com.haraan.app.data.TokenStore.getToken(context)
            ?: throw IllegalStateException("Please sign in to view your profile.")
          profileRepository.fetchMe(token)
        },
        modifier = Modifier.statusBarsPadding(),
      )
    }

    if (showSettings) {
      com.haraan.app.ui.profile.SettingsScreen(
        onBack = { showSettings = false },
        modifier = Modifier.statusBarsPadding(),
      )
    }

    // ── Account switcher ──────────────────────────────────────────────────────
    if (showAccounts) {
      com.haraan.app.ui.profile.AccountSwitcherSheet(
        accounts = accounts,
        activePlayerId = com.haraan.app.data.AccountStore.active(context)?.playerId,
        canAdd = !com.haraan.app.data.AccountStore.isFull(context),
        switching = switchingAccount,
        onDismiss = { if (!switchingAccount) showAccounts = false },
        onAdd = {
          showAccounts = false
          addingAccount = true
        },
        onSwitch = { target ->
          switchingAccount = true
          scope.launch {
            // Make it active FIRST, then prove the token still works, because every
            // repository reads the session from TokenStore rather than taking it as an
            // argument — there is no way to make an authenticated call "as" an account
            // that isn't the active one.
            com.haraan.app.data.AccountStore.switchTo(context, target.playerId)
            val ok = runCatching { profileRepository.fetchMe(target.token) }.isSuccess

            if (ok) {
              // Re-point this device's push registration at the new account. The backend
              // keys a device row by its FCM token, so this hands notifications over;
              // the previous account stops getting them here, by design.
              com.haraan.app.push.PushRegistrar.syncToken(context)
              switchingAccount = false
              showAccounts = false
              onSessionChanged()
            } else {
              // A stored token can die while it sits here — the account was signed out on
              // another device, or it simply expired. Drop the dead entry and say so,
              // instead of switching into a session that 401s on every screen.
              val fallback = com.haraan.app.data.AccountStore.remove(context, target.playerId)
              accounts = com.haraan.app.data.AccountStore.accounts(context)
              switchingAccount = false
              showAccounts = false
              Toast.makeText(
                context,
                "${target.handleOrId} was signed out. Add the account again to use it.",
                Toast.LENGTH_LONG,
              ).show()
              if (fallback == null) onSignedOutCompletely() else onSessionChanged()
            }
          }
        },
        onSignOut = { target ->
          switchingAccount = true
          scope.launch {
            // Revoke server-side before forgetting locally: once the token is gone from
            // the device there is nothing left to authenticate the logout call with.
            runCatching { authRepository.logout(target.token) }
            val fallback = com.haraan.app.data.AccountStore.remove(context, target.playerId)
            accounts = com.haraan.app.data.AccountStore.accounts(context)
            switchingAccount = false
            showAccounts = false
            if (fallback == null) {
              // That was the last account — back to the login wall.
              onSignedOutCompletely()
            } else {
              com.haraan.app.push.PushRegistrar.syncToken(context)
              Toast.makeText(context, "Now signed in as ${fallback.handleOrId}.", Toast.LENGTH_SHORT).show()
              onSessionChanged()
            }
          }
        },
      )
    }

    // "Add account" — a full sign-in rendered OVER the running app. The current session
    // stays active the whole time, so backing out of this returns to it untouched.
    if (addingAccount) {
      com.haraan.app.ui.LoginRoute(
        onSkipClick = { addingAccount = false },
        skipLabel = "Cancel",
        pickAnyGoogleAccount = true,
        onLoginSuccess = { newToken ->
          scope.launch {
            val profile = runCatching { profileRepository.fetchMe(newToken) }.getOrNull()
            if (profile == null) {
              // Never store a token we could not resolve to a player: it would sit in the
              // switcher as a nameless row that fails the moment it is tapped.
              addingAccount = false
              Toast.makeText(context, "Couldn't finish adding that account.", Toast.LENGTH_LONG).show()
              return@launch
            }
            val handle = profile.username?.let { "@$it" } ?: profile.playerId
            val activeNow = com.haraan.app.data.AccountStore.active(context)
            if (activeNow?.playerId == profile.playerId) {
              // Signed in as the account already in use (Google or the phone number picked
              // the same person). Keep the fresh token so the row stays valid, but there is
              // nothing to switch to — rebuilding the app here used to look like the add
              // silently did nothing and dumped the user on the home tab.
              com.haraan.app.data.AccountStore.replaceActiveToken(context, newToken)
              addingAccount = false
              Toast.makeText(
                context,
                "You're already signed in as $handle. Pick a different account to add one.",
                Toast.LENGTH_LONG,
              ).show()
              return@launch
            }
            val alreadyStored = accounts.any { it.playerId == profile.playerId }
            val added = com.haraan.app.data.AccountStore.upsertAndActivate(
              context,
              com.haraan.app.data.StoredAccount(
                playerId = profile.playerId,
                name = profile.name,
                username = profile.username,
                avatar = profile.avatar,
                token = newToken,
              ),
            )
            if (added is com.haraan.app.data.AddAccountResult.RosterFull) {
              // The sheet greys out "Add account" when full, so this is the race where the
              // roster filled while this sign-in was in flight. The store refused, leaving
              // the current session intact — say so rather than pretending it worked.
              addingAccount = false
              Toast.makeText(
                context,
                "You can only keep ${com.haraan.app.data.AccountStore.MAX_ACCOUNTS} accounts on this device. " +
                  "Remove one, then add ${profile.username?.let { "@$it" } ?: profile.playerId}.",
                Toast.LENGTH_LONG,
              ).show()
              return@launch
            }
            accounts = com.haraan.app.data.AccountStore.accounts(context)
            com.haraan.app.push.PushRegistrar.syncToken(context)
            addingAccount = false
            Toast.makeText(
              context,
              if (alreadyStored) "Switched to $handle." else "Added $handle. You're now signed in as $handle.",
              Toast.LENGTH_SHORT,
            ).show()
            onSessionChanged()
          }
        },
        // No status-bar inset here: the login screen draws its own poster under the status
        // bar and pads its controls itself. The extra inset left a strip of the profile
        // header showing above the login.
        modifier = Modifier.fillMaxSize(),
      )
    }

    selectedLeaderboardPlayer?.let { player ->
      // Tapping any leaderboard player opens the SAME real profile screen used by
      // "Others" in the bottom bar — just loaded for that player by their Player ID.
      // The old fabricated Crex profile card is retired.
      com.haraan.app.ui.profile.PlayerProfileScreen(
        onOpenMatch = { id -> onMatchClick(id) },
        onBack = { selectedLeaderboardPlayer = null },
        fetchProfile = {
          val token = com.haraan.app.data.TokenStore.getToken(context)
          profileRepository.fetchPlayer(token, player.playerId)
        },
        onToggleFollow = { follow ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) null else playerRepository.setFollowing(token, player.playerId, follow)
        },
        // Safety actions live in the profile's top-bar overflow. Both need a SIGNED-IN
        // token specifically — a guest token would 401, and the menu hides the items
        // rather than offering an action that cannot work.
        onSetBlocked = { blocked ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) null else playerRepository.setBlocked(token, player.playerId, blocked)
        },
        onReport = { reason, details ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          token != null && playerRepository.reportPlayer(token, player.playerId, reason, details)
        },
        onOpenFollowers = { pid, name -> followList = Triple(pid, com.haraan.app.ui.social.FollowRelation.FOLLOWERS, name) },
        onOpenFollowing = { pid, name -> followList = Triple(pid, com.haraan.app.ui.social.FollowRelation.FOLLOWING, name) },
        onMessage = { pid, name ->
          scope.launch {
            val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
            when (val r = if (token == null) null else dmRepository.openWith(token, pid)) {
              is com.haraan.app.data.DirectMessageRepository.OpenChatResult.Ready ->
                openThread = com.haraan.app.data.ChatThread(
                  id = r.conversationId, playerId = pid, name = name,
                  username = null, avatar = null, lastMessage = null,
                  lastMessageAt = null, unreadCount = 0,
                )
              // Say WHY rather than doing nothing — the rule is not obvious.
              is com.haraan.app.data.DirectMessageRepository.OpenChatResult.NotAllowed ->
                Toast.makeText(context, "You can't message this player. Follow them first — if they don't follow back, your message goes to them as a request.", Toast.LENGTH_LONG).show()
              else ->
                Toast.makeText(context, "Couldn't open the chat. Try again.", Toast.LENGTH_SHORT).show()
            }
          }
        },
        onOpenTournament = onTournamentClick,
        modifier = Modifier.statusBarsPadding(),
      )
    }

    // Self profile now renders inside the scaffold body (see above) so it keeps the
    // bottom bar and drops the top back bar. Messages list does the same. A single open
    // conversation stays a pushed screen with a back button.
    // Stacking order: the profile the list was opened FROM (above), then the list, then a
    // profile opened FROM the list, then any chat. The list used to be drawn last, so a row
    // tap opened the profile underneath it and looked dead.
    followList?.let { (listPlayerId, relation, listName) ->
      com.haraan.app.ui.social.FollowListScreen(
        playerId = listPlayerId,
        relation = relation,
        playerName = listName,
        token = com.haraan.app.data.TokenStore.getToken(context),
        load = { pid, rel ->
          playerRepository.followList(com.haraan.app.data.TokenStore.getToken(context), pid, rel)
        },
        onToggleFollow = { pid, follow ->
          val t = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (t == null) null else playerRepository.setFollowing(t, pid, follow)
        },
        // Tapping a row opens that player's profile on top of the list.
        onOpenPlayer = { pid -> listProfileId = pid },
        onClose = { followList = null },
        myPlayerId = com.haraan.app.data.AccountStore.active(context)?.playerId,
        // Same rule as the profile's Message: a non-mutual message arrives as a request.
        onMessage = { pid, name ->
          scope.launch {
            val t = com.haraan.app.data.TokenStore.getSignedInToken(context)
            when (val r = if (t == null) null else dmRepository.openWith(t, pid)) {
              is com.haraan.app.data.DirectMessageRepository.OpenChatResult.Ready ->
                openThread = com.haraan.app.data.ChatThread(
                  id = r.conversationId, playerId = pid, name = name,
                  username = null, avatar = null, lastMessage = null,
                  lastMessageAt = null, unreadCount = 0,
                )
              is com.haraan.app.data.DirectMessageRepository.OpenChatResult.NotAllowed ->
                Toast.makeText(context, "You can't message this player. Follow them first — if they don't follow back, your message goes to them as a request.", Toast.LENGTH_LONG).show()
              else ->
                Toast.makeText(context, "Couldn't open the chat. Try again.", Toast.LENGTH_SHORT).show()
            }
          }
        },
        modifier = Modifier.statusBarsPadding(),
      )
    }

    listProfileId?.let { pid ->
      otherPlayerProfile(pid, null) { listProfileId = null }
    }

    openThread?.let { thread ->
      // Receipts for the open thread, refreshed by every fetch below.
      var threadDeliveredAt by remember(thread.id) { mutableStateOf<String?>(null) }
      var threadReadAt by remember(thread.id) { mutableStateOf<String?>(null) }
      // Who is reading and whether "typing…" is on — both arrive with the first page.
      var threadViewerId by remember(thread.id) { mutableStateOf(0L) }
      var threadTyping by remember(thread.id) { mutableStateOf(false) }
      // "online / last seen" and how long edits are allowed — both ride on the page fetches.
      var threadLastSeen by remember(thread.id) { mutableStateOf<String?>(null) }
      var threadOnline by remember(thread.id) { mutableStateOf(false) }
      var threadEditWindow by remember(thread.id) { mutableStateOf(0) }
      // Message-request state and the /control switches for voice and polls, from the page.
      var threadRequest by remember(thread.id) { mutableStateOf(thread.request) }
      var threadRequestLeft by remember(thread.id) { mutableStateOf<Int?>(null) }
      var threadCanSend by remember(thread.id) { mutableStateOf(true) }
      var threadVoice by remember(thread.id) { mutableStateOf(false) }
      var threadVoiceMax by remember(thread.id) { mutableStateOf(120) }
      var threadPolls by remember(thread.id) { mutableStateOf(false) }
      fun takeRules(page: com.haraan.app.data.DirectMessageRepository.ThreadPage) {
        threadRequest = page.request
        threadRequestLeft = page.requestMessagesLeft
        threadCanSend = page.canSend
        threadVoice = page.voiceNotes
        threadVoiceMax = page.voiceMaxSeconds
        threadPolls = page.polls
      }
      // Where a message can be forwarded: the viewer own threads, fetched once when this
      // one opens. Empty on failure, which simply hides the Forward action rather than
      // offering a picker that cannot deliver.
      //
      // The same fetch says whether sharing cards is switched on in /control.
      val inbox by produceState<com.haraan.app.data.DirectMessageRepository.ThreadsResult.Ready?>(initialValue = null, thread.id) {
        val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
        value = if (token == null) null
          else dmRepository.threads(token) as? com.haraan.app.data.DirectMessageRepository.ThreadsResult.Ready
      }
      val chatThreads = inbox?.threads.orEmpty()
      com.haraan.app.ui.social.ChatThreadScreen(
        title = thread.name,
        avatar = thread.avatar,
        isGroup = thread.isGroup,
        subtitle = if (thread.isGroup && thread.memberCount > 0) "${thread.memberCount} members" else null,
        // The unread count as it stood when the row was tapped — the thread draws a
        // "where you left off" line from it, and opening marks it read server-side.
        unreadCount = thread.unreadCount,
        conversationId = thread.id,
        // How far the other side has got. Held here rather than inside the thread screen
        // because it arrives with the SAME fetch as the messages — one call answers both.
        theirDeliveredAt = threadDeliveredAt,
        theirReadAt = threadReadAt,
        load = { sinceId ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) {
            emptyList()
          } else {
            val page = dmRepository.page(token, thread.id, sinceId)
            threadDeliveredAt = page.theirDeliveredAt
            threadReadAt = page.theirReadAt
            if (page.ok) {
              threadLastSeen = page.theirLastSeenAt
              threadOnline = page.theirOnline
              takeRules(page)
            }
            page.messages
          }
        },
        // Opens on the newest 50 and walks back a page at a time; the server caps the size
        // at the /control "Messages per load" setting.
        loadPage = { beforeId ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) {
            com.haraan.app.data.DirectMessageRepository.ThreadPage(emptyList(), ok = false)
          } else {
            val page = dmRepository.page(token, thread.id, beforeId = beforeId, limit = 50)
            if (beforeId == null && page.ok) {
              threadDeliveredAt = page.theirDeliveredAt
              threadReadAt = page.theirReadAt
              threadViewerId = page.viewerId
              threadTyping = page.typingIndicator
              threadLastSeen = page.theirLastSeenAt
              threadOnline = page.theirOnline
              threadEditWindow = page.editWindowMinutes
              takeRules(page)
            }
            page
          }
        },
        shareEnabled = inbox?.shareCards == true,
        viewerId = threadViewerId,
        onTyping = if (threadTyping) {
          {
            val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
            if (token != null) dmRepository.typing(token, thread.id)
          }
        } else null,
        searchShare = { type, q ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) emptyList() else dmRepository.shareSearch(token, type, q)
        },
        refreshCard = { card ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) null else dmRepository.shareCard(token, card.type, card.id)
        },
        onOpenShare = { card ->
          when (card.type) {
            "match" -> onMatchClick(card.id)
            "award" -> onMatchClick(card.id.substringBefore(':'))
            "venue" -> onVenueClick(
              com.haraan.app.VenueDetail(
                id = card.id,
                title = card.title,
                location = card.subtitle,
                imageUrl = card.image.orEmpty(),
              )
            )
            "player" -> chatProfileId = card.id
          }
        },
        onUnsend = { messageId ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          token != null && dmRepository.unsend(token, thread.id, messageId)
        },
        onReact = { messageId, emoji ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          token != null && dmRepository.react(token, thread.id, messageId, emoji)
        },
        send = { body, replyToId, share ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) null else dmRepository.send(token, thread.id, body, replyToId, share)
        },
        onForward = { messageId, target ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          token != null && dmRepository.forward(token, messageId, target)
        },
        // Everything except the thread you are already in.
        forwardTargets = chatThreads.filter { it.id != thread.id },
        // Only groups can be left; leaving refreshes the list so the row disappears.
        onLeave = if (thread.isGroup) {
          {
            val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
            val ok = token != null && dmRepository.leaveGroup(token, thread.id)
            if (ok) chatReload++
            ok
          }
        } else null,
        onEdit = { messageId, body ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) com.haraan.app.data.DirectMessageRepository.Outcome.Failed
          else dmRepository.edit(token, thread.id, messageId, body)
        },
        editWindowMinutes = threadEditWindow,
        searchMessages = { q ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) emptyList() else dmRepository.search(token, thread.id, q)
        },
        sendVoice = if (threadVoice) {
          { bytes, ms, replyTo ->
            val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
            if (token == null) null else dmRepository.sendVoice(token, thread.id, bytes, ms, replyTo)
          }
        } else null,
        voiceMaxSeconds = threadVoiceMax,
        createPoll = if (threadPolls) {
          { q, options, multiple ->
            val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
            if (token == null) null else dmRepository.createPoll(token, thread.id, q, options, multiple)
          }
        } else null,
        onVote = { pollId, ids ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) null else dmRepository.vote(token, thread.id, pollId, ids)
        },
        request = threadRequest,
        requestMessagesLeft = threadRequestLeft,
        canSend = threadCanSend,
        onAcceptRequest = {
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          val ok = token != null && dmRepository.acceptRequest(token, thread.id) == com.haraan.app.data.DirectMessageRepository.Outcome.Ok
          if (ok) {
            threadRequest = null
            threadCanSend = true
            chatReload++
          }
          ok
        },
        onDeclineRequest = {
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          val ok = token != null && dmRepository.declineRequest(token, thread.id) == com.haraan.app.data.DirectMessageRepository.Outcome.Ok
          if (ok) chatReload++
          ok
        },
        theirLastSeenAt = if (thread.isGroup) null else threadLastSeen,
        theirOnline = !thread.isGroup && threadOnline,
        // Photos: the /control switch rides on the inbox fetch, like share cards.
        photosEnabled = inbox?.photos == true,
        sendPhoto = { jpeg, caption, replyToId ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) null else dmRepository.sendPhoto(token, thread.id, jpeg, caption, replyToId)
        },
        muted = thread.muted,
        onMute = { hours ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          val now = if (token == null) null else dmRepository.mute(token, thread.id, hours)
          if (now != null) {
            openThread = thread.copy(muted = now)
            chatReload++
          }
          now
        },
        // Who you're talking to: a 1:1 opens their profile (over the thread), a group its info.
        onOpenInfo = when {
          thread.isGroup -> { { groupInfoFor = thread.id } }
          thread.playerId != null -> { { chatProfileId = thread.playerId } }
          else -> null
        },
        onBlock = thread.playerId?.takeIf { !thread.isGroup }?.let { pid ->
          {
            val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
            val ok = token != null && playerRepository.setBlocked(token, pid, true) == true
            if (ok) chatReload++
            ok
          }
        },
        onReport = thread.playerId?.takeIf { !thread.isGroup }?.let { pid ->
          { reason, details ->
            val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
            token != null && playerRepository.reportPlayer(
              token, pid, reason,
              // Say where it happened, so a moderator knows to look at the conversation.
              listOfNotNull("Reported from a chat.", details).joinToString("\n"),
            )
          }
        },
        onClose = {
          openThread = null
          groupInfoFor = 0L
          // Leaving a thread has almost certainly changed the list behind it — the unread
          // badge is cleared and the preview may be a message you just sent. Without this
          // the list kept showing what it loaded when the tab was first opened.
          chatReload++
        },
        modifier = Modifier.statusBarsPadding(),
      )
    }

    // A group's info screen, over its thread: members, add/remove, rename, photo, mute, leave.
    if (groupInfoFor > 0L) {
      val infoId = groupInfoFor
      com.haraan.app.ui.social.ChatGroupInfoScreen(
        load = {
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) null else dmRepository.info(token, infoId)
        },
        loadCandidates = {
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) emptyList() else dmRepository.eligibleMembers(token)
        },
        rename = { title ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) com.haraan.app.data.DirectMessageRepository.Outcome.Failed
          else dmRepository.renameGroup(token, infoId, title)
        },
        addMembers = { ids ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) com.haraan.app.data.DirectMessageRepository.Outcome.Failed
          else dmRepository.addMembers(token, infoId, ids)
        },
        removeMember = { pid ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) com.haraan.app.data.DirectMessageRepository.Outcome.Failed
          else dmRepository.removeMember(token, infoId, pid)
        },
        setPhoto = { jpeg ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) null else dmRepository.setGroupPhoto(token, infoId, jpeg)
        },
        mute = { hours ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) null else dmRepository.mute(token, infoId, hours)
        },
        leave = {
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          token != null && dmRepository.leaveGroup(token, infoId)
        },
        onOpenProfile = { pid -> chatProfileId = pid },
        // Keep the thread header in step with what the group now is.
        onChanged = { info ->
          openThread?.takeIf { it.id == infoId }?.let { t ->
            openThread = t.copy(name = info.title, avatar = info.avatar, memberCount = info.members.size, muted = info.muted)
          }
          chatReload++
        },
        onLeft = {
          groupInfoFor = 0L
          openThread = null
          chatReload++
        },
        onClose = { groupInfoFor = 0L },
        modifier = Modifier.statusBarsPadding(),
      )
    }

    // A player card tapped in a conversation: their profile, drawn over the thread so Back
    // returns to the chat. Message from here re-points the open thread at that player.
    chatProfileId?.let { playerId ->
      com.haraan.app.ui.profile.PlayerProfileScreen(
        onOpenMatch = { id -> onMatchClick(id) },
        onBack = { chatProfileId = null },
        fetchProfile = {
          val token = com.haraan.app.data.TokenStore.getToken(context)
          profileRepository.fetchPlayer(token, playerId)
        },
        onToggleFollow = { follow ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) null else playerRepository.setFollowing(token, playerId, follow)
        },
        onSetBlocked = { blocked ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) null else playerRepository.setBlocked(token, playerId, blocked)
        },
        onReport = { reason, details ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          token != null && playerRepository.reportPlayer(token, playerId, reason, details)
        },
        onOpenFollowers = { pid, name -> followList = Triple(pid, com.haraan.app.ui.social.FollowRelation.FOLLOWERS, name) },
        onOpenFollowing = { pid, name -> followList = Triple(pid, com.haraan.app.ui.social.FollowRelation.FOLLOWING, name) },
        onMessage = { pid, name ->
          scope.launch {
            val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
            when (val r = if (token == null) null else dmRepository.openWith(token, pid)) {
              is com.haraan.app.data.DirectMessageRepository.OpenChatResult.Ready -> {
                chatProfileId = null
                openThread = com.haraan.app.data.ChatThread(
                  id = r.conversationId, playerId = pid, name = name,
                  username = null, avatar = null, lastMessage = null,
                  lastMessageAt = null, unreadCount = 0,
                )
              }
              is com.haraan.app.data.DirectMessageRepository.OpenChatResult.NotAllowed ->
                Toast.makeText(context, "You can't message this player. Follow them first — if they don't follow back, your message goes to them as a request.", Toast.LENGTH_LONG).show()
              else ->
                Toast.makeText(context, "Couldn't open the chat. Try again.", Toast.LENGTH_SHORT).show()
            }
          }
        },
        onOpenTournament = onTournamentClick,
        modifier = Modifier.statusBarsPadding(),
      )
    }

    // Group-create flow, opened from the New group button on the Chat tab. On success we
    // bump the reload key so the list shows the new group, and open it straight away.
    if (showNewGroup) {
      com.haraan.app.ui.social.NewGroupScreen(
        loadCandidates = {
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) emptyList() else dmRepository.eligibleMembers(token)
        },
        create = { title, ids ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) com.haraan.app.data.DirectMessageRepository.GroupResult.Failed
          else dmRepository.createGroup(token, title, ids)
        },
        onCreated = { thread ->
          showNewGroup = false
          chatReload++
          openThread = thread
        },
        onClose = { showNewGroup = false },
        modifier = Modifier.statusBarsPadding(),
      )
    }


    // Follower / following list, opened from a profile's counts. MUST come after the
    // profile overlays: later children of a Box draw on top, and rendered earlier this
    // sat behind the very profile it was opened from -- present in the semantics tree
    // (so uiautomator saw its header) but invisible on screen.
    // ── Ranked-access gate overlays ──────────────────────────────────────────
    if (gateStep == 1) {
      com.haraan.app.ui.LoginRoute(
        onSkipClick = { gateStep = 0; pendingRankedAction = null },
        onLoginSuccess = { token ->
          com.haraan.app.data.TokenStore.saveToken(context, token)
          com.haraan.app.push.PushRegistrar.syncToken(context)
          scope.launch {
            // A returning player who already has a profile must land on the action
            // they asked for, not on the setup wizard.
            when (val status = profileRepository.profileStatus(token)) {
              is com.haraan.app.data.ProfileStatus.Complete -> {
                profileReady = true
                gateStep = 0
                val a = pendingRankedAction; pendingRankedAction = null; a?.invoke()
              }
              is com.haraan.app.data.ProfileStatus.Incomplete -> gateStep = 2
              is com.haraan.app.data.ProfileStatus.NeedsLogin -> gateStep = 1
              // Signed in fine, but this phone is past the plan's device limit. Close the
              // login and let the device chooser take over — showing login again looped.
              is com.haraan.app.data.ProfileStatus.DeviceHeld -> {
                gateStep = 0
                pendingRankedAction = null
                com.haraan.app.ui.devices.DeviceGateSignal.recheck()
              }
              is com.haraan.app.data.ProfileStatus.Unavailable -> {
                gateStep = 0
                pendingRankedAction = null
                Toast.makeText(context, status.message, Toast.LENGTH_LONG).show()
              }
            }
          }
        },
        modifier = Modifier.statusBarsPadding(),
      )
    }

    if (gateStep == 2) {
      // The AI-avatar rules for this player, read once when setup opens. Until they arrive the
      // setup shows the plain photo picker; an older server never sends them at all.
      var setupAvatar by remember { mutableStateOf(com.haraan.app.data.AvatarSetup()) }
      LaunchedEffect(Unit) {
        val token = com.haraan.app.data.TokenStore.getSignedInToken(context) ?: return@LaunchedEffect
        runCatching { profileRepository.fetchMe(token) }.getOrNull()?.let { setupAvatar = it.avatarSetup }
      }
      com.haraan.app.ui.profile.PlayerProfileSetupScreen(
        avatarSetup = setupAvatar,
        makeAvatar = { jpeg ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) com.haraan.app.data.AvatarResult.Unavailable("Please sign in again.")
          // Setup never waits on the AI: once the photo passes, the player carries on.
          else profileRepository.makePlayerAvatar(token, jpeg, "image/jpeg", wait = false)
        },
        onClose = { gateStep = 0; pendingRankedAction = null },
        onSave = { name, st, district, primarySport, sportAttributes, gender, dob, birthPlace, height, nationality, photoUri, username, isPrivate ->
          val token = com.haraan.app.data.TokenStore.getToken(context)
            ?: throw IllegalStateException("Please sign in again.")
          profileRepository.saveProfile(
            token, name, st, district, primarySport, sportAttributes,
            gender, dob, birthPlace, height, nationality, username,
            isPrivate = isPrivate,
          )
          uploadAvatarIfPresent(context, profileRepository, token, photoUri)
        },
        checkUsername = { candidate ->
          val token = com.haraan.app.data.TokenStore.getSignedInToken(context)
          if (token == null) com.haraan.app.data.UsernameCheck.Unknown
          else profileRepository.checkUsername(token, candidate)
        },
        onDone = {
          // They just created the profile — from here on Create goes straight through.
          profileReady = true
          gateStep = 0
          val a = pendingRankedAction; pendingRankedAction = null; a?.invoke()
        },
        modifier = Modifier.statusBarsPadding(),
      )
    }

    // Paint the status-bar region blue while the Home feed is open, so the feed's blue header
    // runs edge-to-edge to the very top. Drawn last (on top) over the app's light background;
    // the SideEffect above turns the status-bar icons white to match.
    if (showHomeFeed && !showAlerts) {
      Box(
        Modifier
          .fillMaxWidth()
          .windowInsetsTopHeight(WindowInsets.statusBars)
          .background(HaraanColors.EventsBlue),
      )
    }

    // First-run tour (/control → Platform → ActionBoard tour). Only over the bare board:
    // Matches tab, Live list, nothing opened on top of it.
    val boardBare = memberPosterDone && selectedTab == 0 &&
      !showHomeFeed && !showChatList && !showProfile && !showAlerts && !showCreateWizard &&
      !showPlayerSearch && searchedPlayerId == null && listProfileId == null && followList == null &&
      selectedLeaderboardPlayer == null && !showSettings && !showMenu && !showAccounts &&
      !addingAccount && pendingPostUris.isEmpty() && tossSetup == null && footballSetup == null &&
      !showJoinDialog && createTournamentSport == null && openThread == null && !showJoinRequests &&
      createdJoinCode == null
    val owed = com.haraan.app.ui.matches.ActionBoardTourOverlay(canStart = boardBare)
    LaunchedEffect(owed) { tourOwed = owed }
  }
}

// Reads a picked image Uri and uploads it as a team crest. Best-effort: any failure is
// swallowed so a flaky upload never blocks match creation — the chosen emblem stands in.
private suspend fun uploadTeamLogoIfPresent(
  context: android.content.Context,
  repo: com.haraan.app.data.MatchRepository,
  token: String,
  matchId: Long,
  side: String,
  uri: android.net.Uri?,
) {
  if (uri == null || matchId <= 0L) return
  try {
    val resolver = context.contentResolver
    val mime = resolver.getType(uri) ?: "image/jpeg"
    val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
      resolver.openInputStream(uri)?.use { it.readBytes() }
    } ?: return
    repo.uploadTeamLogo(token, matchId, side, bytes, mime)
  } catch (_: Exception) {
    // Non-fatal — the emblem remains the team's icon.
  }
}

// Reads a picked image Uri and uploads it as the player's profile photo. Best-effort: a flaky
// upload never blocks profile creation — the player just keeps the generated portrait for now.
private suspend fun uploadAvatarIfPresent(
  context: android.content.Context,
  repo: com.haraan.app.data.ProfileRepository,
  token: String,
  uri: android.net.Uri?,
) {
  if (uri == null) return
  try {
    // A 1080px JPEG, not the camera original: several MB over mobile data was the slow part.
    val jpeg = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
      com.haraan.app.ui.profile.profileJpeg(context, uri)
    }
    repo.uploadAvatar(token, jpeg, "image/jpeg")
  } catch (_: Exception) {
    // Non-fatal — the profile is already saved; the photo can be added later.
  }
}

// Shown right after a private match is created: the share code is the only way in,
// so we surface it prominently with copy + system-share actions.
@Composable
private fun PrivateMatchShareDialog(code: String, onDismiss: () -> Unit) {
  val localContext = androidx.compose.ui.platform.LocalContext.current
  val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
  val shareText = "Follow my live match on Haraan — open the app and enter code $code"

  androidx.compose.material3.AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Private match created", fontWeight = FontWeight.Bold) },
    text = {
      Column {
        Text(
          "Share this code so your group can follow the score. It's the only way to open this match.",
          fontSize = 14.sp,
          color = Color(0xFF475569),
        )
        Spacer(Modifier.height(16.dp))
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF1F5F9))
            .padding(vertical = 16.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            code,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
            color = Color(0xFF0F172A),
          )
        }
      }
    },
    confirmButton = {
      androidx.compose.material3.TextButton(onClick = {
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
          type = "text/plain"
          putExtra(android.content.Intent.EXTRA_TEXT, shareText)
        }
        localContext.startActivity(android.content.Intent.createChooser(send, "Share match code"))
      }) {
        Text("Share", color = Color(0xFF2563EB), fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      androidx.compose.material3.TextButton(onClick = {
        clipboard.setText(androidx.compose.ui.text.AnnotatedString(code))
        Toast.makeText(localContext, "Code copied", Toast.LENGTH_SHORT).show()
        onDismiss()
      }) {
        Text("Copy & close", color = Color(0xFF64748B))
      }
    },
  )
}

// ═══════════════════════════════════════════════════════════════════════════════
//  Home feed — the Instagram-style social feed behind the bottom bar's Home button.
//  A stories strip of recent public posters over a vertical feed of photo posts with
//  likes. Reads the public feed (/api/posts/feed); like/unlike are optimistic and
//  settle from the server's authoritative count.
// ═══════════════════════════════════════════════════════════════════════════════
/** A Weekly Spotlight post after every this-many real posts in the Home feed. */
private const val WEEKLY_EVERY = 2

@Composable
private fun HomeFeedScreen(
  repository: com.haraan.app.data.PlayerRepository,
  tokenProvider: () -> String?,
  onOpenPlayer: (String) -> Unit,
  onCreatePost: () -> Unit,
  onBack: () -> Unit,
  reloadKey: Int = 0,
  onOpenMatch: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  var feed by remember { mutableStateOf<com.haraan.app.data.HomeFeed?>(null) }
  // Haraan Weekly Spotlight: last week's best nearby performance. The signed-in player's
  // district leads; otherwise the phone's last known place. Null = nothing nearby, no post.
  var weekly by remember { mutableStateOf<List<com.haraan.app.data.WeeklySpotlight>>(emptyList()) }
  val loadWeekly: suspend () -> Unit = {
    val here = com.haraan.app.data.LocationRepository(context).cached() as? com.haraan.app.data.LocationState.Resolved
    repository.weeklySpotlight(com.haraan.app.data.TokenStore.getSignedInToken(context), here?.latitude, here?.longitude)
      ?.let { weekly = it }
  }
  LaunchedEffect(Unit) { loadWeekly() }
  // A spotlight post's likes, comments and shares, the same way the photo posts work:
  // optimistic on tap, settled from the server's count.
  fun updateWeekly(key: String, change: (com.haraan.app.data.WeeklySpotlight) -> com.haraan.app.data.WeeklySpotlight) {
    weekly = weekly.map { if (it.key == key) change(it) else it }
  }
  var weeklyThread by remember { mutableStateOf<com.haraan.app.data.WeeklySpotlight?>(null) }
  // Saved spotlight posts are kept on this phone (there is no server list for them).
  val spotlightPrefs = remember { context.getSharedPreferences("haraan_spotlight", android.content.Context.MODE_PRIVATE) }
  var weeklySaved by remember { mutableStateOf(spotlightPrefs.getStringSet("saved", emptySet()).orEmpty()) }
  val saveWeekly: (com.haraan.app.data.WeeklySpotlight) -> Unit = { w ->
    if (w.key.isNotBlank()) {
      weeklySaved = if (w.key in weeklySaved) weeklySaved - w.key else weeklySaved + w.key
      spotlightPrefs.edit().putStringSet("saved", weeklySaved).apply()
    }
  }
  val likeWeekly: (com.haraan.app.data.WeeklySpotlight) -> Unit = { w ->
    val token = tokenProvider()
    if (!token.isNullOrBlank() && w.key.isNotBlank()) {
      val target = !w.liked
      updateWeekly(w.key) { it.copy(liked = target, likeCount = (it.likeCount + if (target) 1 else -1).coerceAtLeast(0)) }
      scope.launch {
        repository.setSpotlightLike(token, w.key, target)?.let { (liked, count) ->
          updateWeekly(w.key) { it.copy(liked = liked, likeCount = count) }
        }
      }
    }
  }
  val shareWeekly: (com.haraan.app.data.WeeklySpotlight) -> Unit = { w ->
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(android.content.Intent.EXTRA_TEXT, "${w.headline} — Haraan Weekly Spotlight, ${w.weekLabel}. https://haraan.app")
    }
    context.startActivity(android.content.Intent.createChooser(send, "Share post"))
    if (w.key.isNotBlank()) scope.launch {
      repository.spotlightShared(tokenProvider(), w.key)?.let { n -> updateWeekly(w.key) { it.copy(shareCount = n) } }
    }
  }
  var loading by remember { mutableStateOf(true) }
  var posts by remember { mutableStateOf<List<com.haraan.app.data.FeedPost>>(emptyList()) }
  // The post whose comment thread is open (null = closed).
  var commentPost by remember { mutableStateOf<com.haraan.app.data.FeedPost?>(null) }
  // Owner actions: the post being edited (caption) / confirmed for delete.
  var editPost by remember { mutableStateOf<com.haraan.app.data.FeedPost?>(null) }
  var deletePost by remember { mutableStateOf<com.haraan.app.data.FeedPost?>(null) }
  // Someone else's post being reported (null = sheet closed).
  var reportPost by remember { mutableStateOf<com.haraan.app.data.FeedPost?>(null) }
  val rules = feed?.rules ?: com.haraan.app.data.HomeFeedRules()

  /** True when a fresh feed arrived. */
  val reload: suspend () -> Boolean = {
    loading = feed == null
    val result = repository.homeFeed(tokenProvider())
    if (result != null) {
      feed = result
      posts = result.posts
    }
    loading = false
    result != null
  }
  LaunchedEffect(reloadKey) { reload() }
  // "Players to follow" row under the stories. Null = not loaded or failed; the row hides.
  var spotlight by remember { mutableStateOf<com.haraan.app.data.PlayerSpotlight?>(null) }
  LaunchedEffect(Unit) {
    com.haraan.app.data.ContactFriends.load(context) // phone-book players lead the row
    spotlight = repository.spotlight(com.haraan.app.data.TokenStore.getSignedInToken(context))
  }
  // Ad posts between the real ones: a Haraan sponsor booked into `home_feed` first, else the
  // AdMob native unit from /control → Marketing → Ad networks. Empty for an ad-free plan.
  var feedAds by remember { mutableStateOf<List<com.haraan.app.data.AdItem>>(emptyList()) }
  LaunchedEffect(Unit) {
    feedAds = runCatching {
      com.haraan.app.data.ContentRepository().getAds("home_feed", com.haraan.app.data.TokenStore.getToken(context))
    }.getOrDefault(emptyList())
  }

  // Read here, in the composable body: inside the LazyColumn's builder these snapshot reads
  // are not reliably tracked, so a config that lands after the first draw left the feed adless.
  val adEvery = com.haraan.app.ui.ads.homeFeedAdEvery()
  val feedHasAd = com.haraan.app.ui.ads.homeFeedHasAd(feedAds)

  // Pull-to-refresh: the feed and the "Players to follow" row, spinner held for the fetch.
  var pullRefreshing by remember { mutableStateOf(false) }
  var pullFailed by remember { mutableStateOf(false) }
  com.haraan.app.ui.components.HaraanPullRefreshBox(
    isRefreshing = pullRefreshing,
    onRefresh = {
      if (!pullRefreshing) {
        pullRefreshing = true
        scope.launch {
          val started = System.currentTimeMillis()
          val ok = runCatching { reload() }.getOrDefault(false)
          repository.spotlight(com.haraan.app.data.TokenStore.getSignedInToken(context))?.let { spotlight = it }
          loadWeekly()
          val elapsed = System.currentTimeMillis() - started
          if (elapsed < 900) kotlinx.coroutines.delay(900 - elapsed)
          pullFailed = !ok
          pullRefreshing = false
        }
      }
    },
    lastFailed = pullFailed,
    modifier = modifier.background(Color.White),
  ) {
    when {
      loading && feed == null -> {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          androidx.compose.material3.CircularProgressIndicator(color = HaraanColors.EventsBlue)
        }
      }
      // Switched off in /control → ActionBoard Home → Feed rules.
      !rules.enabled -> {
        Column(
          modifier = Modifier.fillMaxSize().padding(32.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Text(
            "Home is taking a break",
            color = HaraanColors.TextPrimary,
            style = HaraanTypography.TitleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
          )
          Spacer(Modifier.height(6.dp))
          Text(
            rules.message ?: "Check back soon.",
            color = HaraanColors.TextSecondary,
            style = HaraanTypography.BodyMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
          )
        }
      }
      posts.isEmpty() && (feed?.stories.isNullOrEmpty()) -> {
        // Scrollable so the empty state can still be pulled to refresh; min height = the
        // viewport so it stays centred (verticalScroll alone would pin it to the top).
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewportHeight = maxHeight
        Column(
          modifier = Modifier.fillMaxWidth()
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .heightIn(min = viewportHeight)
            .padding(32.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Icon(
            imageVector = Icons.Outlined.FavoriteBorder,
            contentDescription = null,
            tint = HaraanColors.TextMuted,
            modifier = Modifier.size(48.dp),
          )
          Spacer(Modifier.height(12.dp))
          Text(
            "No posts yet",
            color = HaraanColors.TextPrimary,
            style = HaraanTypography.TitleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
          )
          Spacer(Modifier.height(6.dp))
          Text(
            "Photos from public players show up here. Be the first to post.",
            color = HaraanColors.TextSecondary,
            style = HaraanTypography.BodyMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
          )
          if (rules.postingEnabled) {
            Spacer(Modifier.height(16.dp))
            HaraanButton(
              text = "Create a post",
              onClick = onCreatePost,
              containerColor = HaraanColors.EventsBlue,
            )
          }
        }
        }
      }
      else -> {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(bottom = 24.dp),
        ) {
          // Brand top bar: a BLUE header with the WHITE Haraan logo + BETA, and soft rounded
          // bottom corners so the white feed tucks under it. No back button — system back
          // returns to the board.
          item {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp))
                .background(HaraanColors.EventsBlue)
                .padding(top = 14.dp, bottom = 16.dp),
              contentAlignment = Alignment.Center,
            ) {
              Row(verticalAlignment = Alignment.Top) {
                Image(
                  painter = painterResource(id = com.haraan.app.R.drawable.haraan_wordmark),
                  contentDescription = "Haraan",
                  contentScale = ContentScale.Fit,
                  colorFilter = ColorFilter.tint(Color.White),
                  modifier = Modifier.height(30.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                  text = "BETA",
                  color = Color.White,
                  fontSize = 9.sp,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.6.sp,
                  modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.White.copy(alpha = 0.22f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                )
              }
            }
          }
          // Stories strip
          feed?.stories?.takeIf { it.isNotEmpty() }?.let { stories ->
            item {
              LazyRow(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                if (rules.postingEnabled) item { StoryBubble(story = null, onClick = onCreatePost) }
                items(stories) { story ->
                  StoryBubble(
                    story = story,
                    onClick = { story.playerId?.let(onOpenPlayer) },
                  )
                }
              }
            }
            item {
              androidx.compose.material3.HorizontalDivider(
                color = HaraanColors.BorderLight,
                thickness = 1.dp,
                modifier = Modifier.padding(top = 4.dp),
              )
            }
          }
          // The week's No. 1 leads the feed; every other featured player's best is its own
          // post further down (see weeklyAfter below).
          weekly.firstOrNull()?.let { w ->
            item(key = "weekly-spotlight-${w.rank}") {
              com.haraan.app.ui.social.WeeklySpotlightPost(
                s = w,
                onOpenPlayer = onOpenPlayer,
                onOpenMatch = { onOpenMatch(it.toString()) },
                onToggleLike = { likeWeekly(w) },
                onComment = { weeklyThread = w },
                onShare = { shareWeekly(w) },
                saved = w.key in weeklySaved,
                onToggleSave = { saveWeekly(w) },
              )
              androidx.compose.material3.HorizontalDivider(color = HaraanColors.BorderLight, thickness = 1.dp)
            }
          }
          // "Players to follow" — switched, titled and filled from /control.
          spotlight?.takeIf { it.homeEnabled && it.players.isNotEmpty() }?.let { s ->
            item(key = "player-spotlight") {
              com.haraan.app.ui.social.PlayerSpotlightRow(
                spotlight = s,
                repository = repository,
                tokenProvider = { com.haraan.app.data.TokenStore.getSignedInToken(context) },
                onOpenPlayer = onOpenPlayer,
                modifier = Modifier.padding(top = 14.dp, bottom = 14.dp),
              )
            }
            item {
              androidx.compose.material3.HorizontalDivider(color = HaraanColors.BorderLight, thickness = 1.dp)
            }
          }
          // Post feed, with an ad post slipped in after every N real ones.
          itemsIndexed(posts, key = { _, p -> p.id }) { postIndex, post ->
            FeedPostCard(
              post = post,
              onOpenAuthor = { post.authorPlayerId?.let(onOpenPlayer) },
              onToggleLike = {
                val token = tokenProvider()
                if (token.isNullOrBlank()) return@FeedPostCard
                // Optimistic flip, settle from the server's authoritative count.
                val target = !post.liked
                posts = posts.map {
                  if (it.id == post.id) it.copy(
                    liked = target,
                    likeCount = (it.likeCount + if (target) 1 else -1).coerceAtLeast(0),
                  ) else it
                }
                scope.launch {
                  val res = repository.setLike(token, post.id, target)
                  if (res != null) {
                    posts = posts.map {
                      if (it.id == post.id) it.copy(liked = res.first, likeCount = res.second) else it
                    }
                  } else {
                    // Roll back on failure.
                    posts = posts.map {
                      if (it.id == post.id) it.copy(
                        liked = post.liked,
                        likeCount = post.likeCount,
                      ) else it
                    }
                  }
                }
              },
              onComment = { commentPost = post },
              onShare = {
                val who = post.authorUsername?.let { "@$it" } ?: post.authorName
                val text = "Check out $who's post on Haraan — https://haraan.app"
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                  type = "text/plain"
                  putExtra(android.content.Intent.EXTRA_TEXT, text)
                }
                context.startActivity(android.content.Intent.createChooser(send, "Share post"))
              },
              onToggleSave = {
                val token = tokenProvider()
                if (token.isNullOrBlank()) return@FeedPostCard
                val target = !post.saved
                posts = posts.map { if (it.id == post.id) it.copy(saved = target) else it }
                scope.launch {
                  val ok = repository.setSave(token, post.id, target)
                  if (!ok) posts = posts.map { if (it.id == post.id) it.copy(saved = post.saved) else it }
                }
              },
              onEditCaption = { editPost = post },
              onDelete = { deletePost = post },
              onReport = { if (!tokenProvider().isNullOrBlank()) reportPost = post },
            )
            // Never after the last post — an ad should sit between posts, not end the feed.
            if (feedHasAd && (postIndex + 1) % adEvery == 0 && postIndex + 1 < posts.size) {
              androidx.compose.material3.HorizontalDivider(color = HaraanColors.BorderLight, thickness = 1.dp)
              com.haraan.app.ui.ads.HomeFeedAdPost(
                position = postIndex / adEvery,
                houseAds = feedAds,
              )
              androidx.compose.material3.HorizontalDivider(color = HaraanColors.BorderLight, thickness = 1.dp)
            }
            // Every other featured player's best is a post of its own, one after every
            // second real post (weekly[0] already leads the feed).
            if ((postIndex + 1) % WEEKLY_EVERY == 0) {
              weekly.getOrNull((postIndex + 1) / WEEKLY_EVERY)?.let { w ->
                androidx.compose.material3.HorizontalDivider(color = HaraanColors.BorderLight, thickness = 1.dp)
                com.haraan.app.ui.social.WeeklySpotlightPost(s = w, onOpenPlayer = onOpenPlayer, onOpenMatch = { onOpenMatch(it.toString()) },
                  onToggleLike = { likeWeekly(w) }, onComment = { weeklyThread = w }, onShare = { shareWeekly(w) },
                  saved = w.key in weeklySaved, onToggleSave = { saveWeekly(w) })
              }
            }
          }
          // The ones the feed ran out of posts for follow the last post.
          val placed = posts.size / WEEKLY_EVERY
          weekly.drop(1 + placed).forEach { w ->
            item(key = "weekly-spotlight-${w.rank}") {
              androidx.compose.material3.HorizontalDivider(color = HaraanColors.BorderLight, thickness = 1.dp)
              com.haraan.app.ui.social.WeeklySpotlightPost(s = w, onOpenPlayer = onOpenPlayer, onOpenMatch = { onOpenMatch(it.toString()) },
                  onToggleLike = { likeWeekly(w) }, onComment = { weeklyThread = w }, onShare = { shareWeekly(w) },
                  saved = w.key in weeklySaved, onToggleSave = { saveWeekly(w) })
            }
          }
        }
      }
    }
  }

  weeklyThread?.let { w ->
    CommentSheet(
      threadKey = w.key,
      load = { repository.spotlightComments(tokenProvider(), w.key) },
      send = { token, body -> repository.addSpotlightComment(token, w.key, body) },
      tokenProvider = tokenProvider,
      onOpenPlayer = onOpenPlayer,
      onDismiss = { weeklyThread = null },
      onCommentAdded = { updateWeekly(w.key) { it.copy(commentCount = it.commentCount + 1) } },
    )
  }
  commentPost?.let { cp ->
    CommentSheet(
      threadKey = cp.id,
      load = { repository.postComments(tokenProvider(), cp.id) },
      send = { token, body -> repository.addComment(token, cp.id, body) },
      tokenProvider = tokenProvider,
      onOpenPlayer = onOpenPlayer,
      onDismiss = { commentPost = null },
      onCommentAdded = {
        posts = posts.map { if (it.id == cp.id) it.copy(commentCount = it.commentCount + 1) else it }
      },
    )
  }

  // Edit caption dialog.
  editPost?.let { ep ->
    var text by remember(ep.id) { mutableStateOf(ep.caption ?: "") }
    androidx.compose.material3.AlertDialog(
      onDismissRequest = { editPost = null },
      title = { Text("Edit caption", fontWeight = FontWeight.Bold) },
      text = {
        OutlinedTextField(
          value = text,
          onValueChange = { if (it.length <= 300) text = it },
          placeholder = { Text("Write a caption…", color = HaraanColors.TextMuted) },
          modifier = Modifier.fillMaxWidth(),
          minLines = 2,
          shape = RoundedCornerShape(12.dp),
        )
      },
      confirmButton = {
        androidx.compose.material3.TextButton(onClick = {
          val token = tokenProvider()
          if (!token.isNullOrBlank()) {
            val newCap = text.trim().ifBlank { null }
            posts = posts.map { if (it.id == ep.id) it.copy(caption = newCap) else it }
            scope.launch { repository.updateCaption(token, ep.id, newCap) }
          }
          editPost = null
        }) { Text("Save", color = HaraanColors.EventsBlue, fontWeight = FontWeight.Bold) }
      },
      dismissButton = {
        androidx.compose.material3.TextButton(onClick = { editPost = null }) { Text("Cancel", color = HaraanColors.TextSecondary) }
      },
      containerColor = Color.White,
    )
  }

  // Report: pick a reason, optional note. Reports go to /control → ActionBoard Home.
  reportPost?.let { rp ->
    var reason by remember(rp.id) { mutableStateOf<String?>(null) }
    var details by remember(rp.id) { mutableStateOf("") }
    var sending by remember(rp.id) { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
      onDismissRequest = { if (!sending) reportPost = null },
      title = { Text("Report this post", fontWeight = FontWeight.Bold) },
      text = {
        Column {
          Text(
            "Haraan's team reviews every report. The player isn't told who reported them.",
            color = HaraanColors.TextSecondary,
            fontSize = 13.sp,
          )
          Spacer(Modifier.height(8.dp))
          com.haraan.app.data.POST_REPORT_REASONS.forEach { (key, label) ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { reason = key }
                .padding(vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              androidx.compose.material3.RadioButton(selected = reason == key, onClick = { reason = key })
              Text(label, color = HaraanColors.TextPrimary, fontSize = 14.sp)
            }
          }
          Spacer(Modifier.height(6.dp))
          OutlinedTextField(
            value = details,
            onValueChange = { if (it.length <= 500) details = it },
            placeholder = { Text("Anything else? (optional)", color = HaraanColors.TextMuted) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            shape = RoundedCornerShape(12.dp),
          )
        }
      },
      confirmButton = {
        androidx.compose.material3.TextButton(
          enabled = reason != null && !sending,
          onClick = {
            val token = tokenProvider() ?: return@TextButton
            val picked = reason ?: return@TextButton
            sending = true
            scope.launch {
              val hidden = repository.reportPost(token, rp.id, picked, details.trim().ifBlank { null })
              sending = false
              if (hidden == null) {
                android.widget.Toast.makeText(context, "Couldn't send the report. Try again.", android.widget.Toast.LENGTH_SHORT).show()
              } else {
                if (hidden) posts = posts.filterNot { it.id == rp.id }
                android.widget.Toast.makeText(context, "Thanks — we'll take a look.", android.widget.Toast.LENGTH_SHORT).show()
                reportPost = null
              }
            }
          },
        ) { Text("Report", color = HaraanColors.EventsBlue, fontWeight = FontWeight.Bold) }
      },
      dismissButton = {
        androidx.compose.material3.TextButton(onClick = { reportPost = null }, enabled = !sending) {
          Text("Cancel", color = HaraanColors.TextSecondary)
        }
      },
      containerColor = Color.White,
    )
  }

  // Delete confirmation.
  deletePost?.let { dp ->
    androidx.compose.material3.AlertDialog(
      onDismissRequest = { deletePost = null },
      title = { Text("Delete this post?", fontWeight = FontWeight.Bold) },
      text = { Text("This removes the photo(s) and can't be undone.", color = HaraanColors.TextSecondary) },
      confirmButton = {
        androidx.compose.material3.TextButton(onClick = {
          val token = tokenProvider()
          if (!token.isNullOrBlank()) {
            posts = posts.filterNot { it.id == dp.id }
            scope.launch { repository.deletePost(token, dp.id) }
          }
          deletePost = null
        }) { Text("Delete", color = HaraanColors.LiveRed, fontWeight = FontWeight.Bold) }
      },
      dismissButton = {
        androidx.compose.material3.TextButton(onClick = { deletePost = null }) { Text("Cancel", color = HaraanColors.TextSecondary) }
      },
      containerColor = Color.White,
    )
  }
}

/** One story bubble: a gradient-ringed avatar. `story == null` is the leading "New" ＋ bubble. */
@Composable
private fun StoryBubble(
  story: com.haraan.app.data.FeedStory?,
  onClick: () -> Unit,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier.width(68.dp).clickable(onClick = onClick),
  ) {
    Box(
      modifier = Modifier
        .size(64.dp)
        .clip(CircleShape)
        .background(
          if (story == null) androidx.compose.ui.graphics.SolidColor(HaraanColors.Field)
          else Brush.linearGradient(listOf(HaraanColors.EventsBlue, HaraanColors.GameHubGreen))
        )
        .padding(2.5.dp),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .clip(CircleShape)
          .background(Color.White)
          .padding(2.dp),
        contentAlignment = Alignment.Center,
      ) {
        if (story == null) {
          Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = "New post",
            tint = HaraanColors.EventsBlue,
            modifier = Modifier.size(26.dp),
          )
        } else {
          val avatar = com.haraan.app.data.ApiConfig.mediaUrl(story.avatar)
          if (avatar != null) {
            HaraanImage(
              model = avatar,
              contentDescription = story.name,
              modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
          } else {
            Box(
              modifier = Modifier.fillMaxSize().clip(CircleShape).background(HaraanColors.Field),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                story.name.take(1).uppercase(),
                color = HaraanColors.TextSecondary,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
              )
            }
          }
        }
      }
    }
    Spacer(Modifier.height(5.dp))
    Text(
      text = if (story == null) "New" else (story.username?.let { "@$it" } ?: story.name),
      color = HaraanColors.TextSecondary,
      fontSize = 11.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

/** One post card: author row, photo, like control + count, caption. */
@Composable
private fun FeedPostCard(
  post: com.haraan.app.data.FeedPost,
  onOpenAuthor: () -> Unit,
  onToggleLike: () -> Unit,
  onComment: () -> Unit = {},
  onShare: () -> Unit = {},
  onToggleSave: () -> Unit = {},
  onEditCaption: () -> Unit = {},
  onDelete: () -> Unit = {},
  onReport: () -> Unit = {},
) {
  var menuOpen by remember { mutableStateOf(false) }
  Column(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
    // Author row
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onOpenAuthor)
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val avatar = com.haraan.app.data.ApiConfig.mediaUrl(post.authorAvatar)
      Box(
        modifier = Modifier.size(38.dp).clip(CircleShape).background(HaraanColors.Field),
        contentAlignment = Alignment.Center,
      ) {
        if (avatar != null) {
          HaraanImage(model = avatar, contentDescription = post.authorName, modifier = Modifier.fillMaxSize().clip(CircleShape))
        } else {
          Text(post.authorName.take(1).uppercase(), color = HaraanColors.TextSecondary, fontWeight = FontWeight.Bold)
        }
      }
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          post.authorName,
          color = HaraanColors.TextPrimary,
          style = HaraanTypography.TitleMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        post.authorUsername?.let {
          Text("@$it", color = HaraanColors.TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
      if (post.pinned || post.featured) {
        Text(
          text = if (post.pinned) "Pinned" else "Featured",
          color = HaraanColors.EventsBlue,
          fontSize = 10.5.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(HaraanColors.EventsBlue.copy(alpha = 0.08f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        )
        Spacer(Modifier.width(4.dp))
      }
      // Overflow menu: the owner can edit the caption or delete; anyone can share.
      Box {
        Icon(
          imageVector = Icons.Filled.MoreVert,
          contentDescription = "Post options",
          tint = HaraanColors.TextSecondary,
          modifier = Modifier
            .clip(CircleShape)
            .clickable { menuOpen = true }
            .padding(6.dp)
            .size(22.dp),
        )
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
          if (post.mine) {
            DropdownMenuItem(
              text = { Text("Edit caption") },
              onClick = { menuOpen = false; onEditCaption() },
            )
            DropdownMenuItem(
              text = { Text("Delete", color = HaraanColors.LiveRed) },
              onClick = { menuOpen = false; onDelete() },
            )
          } else {
            DropdownMenuItem(
              text = { Text("Share") },
              onClick = { menuOpen = false; onShare() },
            )
            DropdownMenuItem(
              text = { Text("Report", color = HaraanColors.LiveRed) },
              onClick = { menuOpen = false; onReport() },
            )
          }
        }
      }
    }
    // Photo(s) — square, edge to edge. Multiple images render a swipeable carousel with dots.
    if (post.images.size > 1) {
      val postPager = androidx.compose.foundation.pager.rememberPagerState(pageCount = { post.images.size })
      Box(modifier = Modifier.fillMaxWidth()) {
        androidx.compose.foundation.pager.HorizontalPager(state = postPager) { page ->
          HaraanImage(
            model = com.haraan.app.data.ApiConfig.mediaUrl(post.images[page]),
            contentDescription = post.caption ?: "Post by ${post.authorName}",
            modifier = Modifier
              .fillMaxWidth()
              .aspectRatio(1f)
              .background(HaraanColors.Field),
          )
        }
        // "1/3" counter chip, top-right.
        Text(
          text = "${postPager.currentPage + 1}/${post.images.size}",
          color = Color.White,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(10.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        )
        // Page dots along the bottom.
        Row(
          modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          repeat(post.images.size) { i ->
            val on = i == postPager.currentPage
            Box(
              modifier = Modifier
                .size(if (on) 6.dp else 5.dp)
                .clip(CircleShape)
                .background(if (on) Color.White else Color.White.copy(alpha = 0.5f)),
            )
          }
        }
      }
    } else {
      HaraanImage(
        model = com.haraan.app.data.ApiConfig.mediaUrl(post.image),
        contentDescription = post.caption ?: "Post by ${post.authorName}",
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(1f)
          .background(HaraanColors.Field),
      )
    }
    // Actions — Instagram layout: like · comment · share on the left, save (bookmark) right.
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      PostActionIcon(
        icon = if (post.liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
        desc = if (post.liked) "Unlike" else "Like",
        tint = if (post.liked) HaraanColors.LiveRed else HaraanColors.TextPrimary,
        onClick = onToggleLike,
      )
      PostActionIcon(icon = Icons.Outlined.ChatBubbleOutline, desc = "Comment", tint = HaraanColors.TextPrimary, onClick = onComment)
      PostActionIcon(icon = Icons.AutoMirrored.Rounded.Send, desc = "Share", tint = HaraanColors.TextPrimary, onClick = onShare)
      Spacer(Modifier.weight(1f))
      PostActionIcon(
        icon = if (post.saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
        desc = if (post.saved) "Unsave" else "Save",
        tint = HaraanColors.TextPrimary,
        onClick = onToggleSave,
      )
    }
    // Like count
    if (post.likeCount > 0) {
      Text(
        text = if (post.likeCount == 1) "1 like" else "${post.likeCount} likes",
        color = HaraanColors.TextPrimary,
        style = HaraanTypography.TitleMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
        modifier = Modifier.padding(start = 16.dp, top = 2.dp),
      )
    }
    // Caption
    if (!post.caption.isNullOrBlank()) {
      Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(
          text = buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
              append(post.authorUsername?.let { "@$it " } ?: (post.authorName + " "))
            }
            append(post.caption)
          },
          color = HaraanColors.TextPrimary,
          style = HaraanTypography.BodyMedium.copy(fontSize = 13.5.sp),
        )
      }
    }
    // Comment count — tap to open the thread.
    if (post.commentCount > 0) {
      Text(
        text = if (post.commentCount == 1) "View 1 comment" else "View all ${post.commentCount} comments",
        color = HaraanColors.TextMuted,
        fontSize = 13.sp,
        modifier = Modifier
          .clickable(onClick = onComment)
          .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 2.dp),
      )
    }
    Spacer(Modifier.height(8.dp))
  }
}

/** One tappable action icon in a post's action row (like/comment/share/save). */
@Composable
private fun PostActionIcon(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  desc: String,
  tint: Color,
  onClick: () -> Unit,
  rotate: Float = 0f,
) {
  Icon(
    imageVector = icon,
    contentDescription = desc,
    tint = tint,
    modifier = Modifier
      .clip(CircleShape)
      .clickable(onClick = onClick)
      .padding(7.dp)
      .size(27.dp)
      .then(if (rotate != 0f) Modifier.graphicsLayer { rotationZ = rotate } else Modifier),
  )
}

// The comment thread for a post: a scrollable list + an input row pinned to the bottom.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentSheet(
  /** Which thread this is (a post id, a spotlight key): a new one reloads the sheet. */
  threadKey: Any,
  /** Loads the thread, oldest first; null on failure. */
  load: suspend () -> List<com.haraan.app.data.FeedComment>?,
  /** Sends one comment as the signed-in player; the created comment, or null. */
  send: suspend (token: String, body: String) -> com.haraan.app.data.FeedComment?,
  tokenProvider: () -> String?,
  onOpenPlayer: (String) -> Unit,
  onDismiss: () -> Unit,
  onCommentAdded: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val scope = rememberCoroutineScope()
  var comments by remember { mutableStateOf<List<com.haraan.app.data.FeedComment>?>(null) }
  var input by remember { mutableStateOf("") }
  var sending by remember { mutableStateOf(false) }

  LaunchedEffect(threadKey) { comments = load() }

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Color.White) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .fillMaxHeight(0.86f)
        .navigationBarsPadding()
        .imePadding(),
    ) {
      Text(
        "Comments",
        color = HaraanColors.TextPrimary,
        style = HaraanTypography.TitleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
      )
      androidx.compose.material3.HorizontalDivider(color = HaraanColors.BorderLight, thickness = 1.dp)

      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        val list = comments
        when {
          list == null -> Box(Modifier.fillMaxSize(), Alignment.Center) {
            androidx.compose.material3.CircularProgressIndicator(color = HaraanColors.EventsBlue, modifier = Modifier.size(26.dp))
          }
          list.isEmpty() -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("No comments yet", color = HaraanColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("Be the first to comment.", color = HaraanColors.TextSecondary, fontSize = 13.sp)
          }
          else -> LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
            items(list, key = { it.id }) { c -> CommentRow(c, onOpenPlayer) }
          }
        }
      }

      androidx.compose.material3.HorizontalDivider(color = HaraanColors.BorderLight, thickness = 1.dp)
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = input,
          onValueChange = { if (it.length <= 500) input = it },
          placeholder = { Text("Add a comment…", color = HaraanColors.TextMuted) },
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(22.dp),
          maxLines = 4,
          enabled = !sending,
        )
        Spacer(Modifier.width(8.dp))
        val canSend = input.isNotBlank() && !sending
        Text(
          text = "Post",
          color = if (canSend) HaraanColors.EventsBlue else HaraanColors.TextMuted,
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = canSend) {
              val token = tokenProvider() ?: return@clickable
              sending = true
              scope.launch {
                val created = send(token, input.trim())
                sending = false
                if (created != null) {
                  comments = (comments ?: emptyList()) + created
                  input = ""
                  onCommentAdded()
                }
              }
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        )
      }
    }
  }
}

/** One comment: avatar, name/handle + body. */
@Composable
private fun CommentRow(c: com.haraan.app.data.FeedComment, onOpenPlayer: (String) -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable { c.authorPlayerId?.let(onOpenPlayer) }
      .padding(horizontal = 16.dp, vertical = 8.dp),
  ) {
    val avatar = com.haraan.app.data.ApiConfig.mediaUrl(c.authorAvatar)
    Box(
      modifier = Modifier.size(34.dp).clip(CircleShape).background(HaraanColors.Field),
      contentAlignment = Alignment.Center,
    ) {
      if (avatar != null) {
        HaraanImage(model = avatar, contentDescription = c.authorName, modifier = Modifier.fillMaxSize().clip(CircleShape))
      } else {
        Text(c.authorName.take(1).uppercase(), color = HaraanColors.TextSecondary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
      }
    }
    Spacer(Modifier.width(10.dp))
    Text(
      text = buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
          append(c.authorUsername?.let { "@$it " } ?: (c.authorName + " "))
        }
        append(c.body)
      },
      color = HaraanColors.TextPrimary,
      style = HaraanTypography.BodyMedium.copy(fontSize = 13.5.sp),
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun CrexHeaderSection(
  onCreateMatch: () -> Unit,
  onJoinByCode: () -> Unit = {},
  onSearch: () -> Unit = {},
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 6.dp, bottom = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    // Brand: the H monogram + a BETA badge. Back-to-Pulse now lives on the system/phone
    // back button (handled by DismissOnBack), so no in-header arrow is needed.
    Row(verticalAlignment = Alignment.Top) {
      Image(
        painter = painterResource(id = com.haraan.app.R.drawable.haraan_copy),
        contentDescription = "Haraan",
        contentScale = ContentScale.Fit,
        colorFilter = ColorFilter.tint(HaraanColors.EventsBlue),
        modifier = Modifier.size(30.dp),
      )
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = "BETA",
        color = HaraanColors.EventsBlue,
        fontSize = 8.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.5.sp,
        modifier = Modifier
          .clip(RoundedCornerShape(4.dp))
          .background(HaraanColors.EventsBlue.copy(alpha = 0.12f))
          .padding(horizontal = 4.dp, vertical = 1.dp),
      )
    }

    // The wordmark used to sit here, repeating a brand the user already knows they
    // are inside, next to a search icon that did nothing. The space now carries the
    // one thing this screen was missing: finding people. Tapping opens the full
    // search screen — an inline field here would fight the keyboard with the board
    // behind it.
    Row(
      modifier = Modifier
        .weight(1f)
        .height(38.dp)
        .tourTarget("search")
        // Soft shadow so the control floats off the page — the physical lift the flat white
        // fields were missing.
        .shadow(3.dp, RoundedCornerShape(8.dp), clip = false, ambientColor = Color.Black.copy(alpha = 0.05f), spotColor = Color.Black.copy(alpha = 0.10f))
        .clip(RoundedCornerShape(8.dp))
        .background(Color.White)
        .border(1.dp, HaraanColors.BorderLight, RoundedCornerShape(8.dp))
        .clickable(onClick = onSearch)
        .padding(horizontal = 12.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Icon(
        imageVector = Icons.Default.Search,
        contentDescription = null,
        tint = Color(0xFF64748B),
        modifier = Modifier.size(17.dp)
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = "Search players",
        fontSize = 13.5.sp,
        color = Color(0xFF64748B),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    Spacer(modifier = Modifier.width(2.dp))

    // One door for joining someone else's match: a private match's share code, or a
    // camera pairing code that turns this phone into the second device.
    JoinHeaderButton(onClick = onJoinByCode)

    Button(
      onClick = onCreateMatch,
      modifier = Modifier.height(38.dp).tourTarget("create"),
      shape = RoundedCornerShape(12.dp),
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
      colors = ButtonDefaults.buttonColors(
        containerColor = LightAccentBlue,
        contentColor = Color.White
      ),
      // A real lift on the primary CTA — presses down on tap for tactile feedback.
      elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp, pressedElevation = 1.dp),
    ) {
      Icon(
        imageVector = Icons.Default.Add,
        contentDescription = null,
        modifier = Modifier.size(16.dp)
      )
      Spacer(modifier = Modifier.width(4.dp))
      Text(text = "Create", fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
    }
    // The menu (≡) that used to sit here now lives on the bottom-bar "Others" button.
  }
}


@Composable
private fun CrexTabsSection(
  selectedTab: Int,
  onTabSelected: (Int) -> Unit,
  // Colour of the feed under the strip — the selected tab is cut from the same sheet.
  sheetColor: Color,
) {
  data class TabItem(val title: String, val icon: ImageVector, val badge: String? = null)

  val tabs = listOf(
    TabItem("Live", Icons.Outlined.PlayCircle),
    TabItem("Finished", Icons.Outlined.CheckCircle),
    TabItem("Scheduled", Icons.Outlined.Event),
    TabItem("District", Icons.Outlined.Apartment),
    TabItem("State", Icons.Outlined.AccountBalance),
    // Pro / Hero, for everyone — free and brand-new players included. It is a door, not a
    // page: the plans screen owns sign-in and checkout, so this tab opens it and the board
    // stays on whichever tab the reader was on.
    // The badge sells the next plan up, from the server's per-viewer promo: Free sees "Go Pro",
    // Pro "Go Hero", and a top-plan (Hero) member nothing — they already have it all.
    TabItem(
      "Plans",
      Icons.Outlined.WorkspacePremium,
      badge = com.haraan.app.data.RemoteConfigStore.config.membershipPromo?.let { "Go ${it.planName}" },
    ),
  )
  val plansIndex = tabs.lastIndex
  val ink = Color(0xFF1E293B)
  val accent = Color(0xFF2563EB)
  val edge = Color(0xFFC7D7F0)

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 14.dp)
      .height(64.dp)
  ) {
    // One raised card that slides between tabs (rather than six that blink on and off) —
    // filled with the feed colour so its open bottom flows straight into the list.
    BoxWithConstraints(Modifier.matchParentSize()) {
      val slot = maxWidth / tabs.size
      val pos by animateDpAsState(
        targetValue = slot * selectedTab,
        // Emphasized easing — fast out, gentle settle.
        animationSpec = tween(300, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)),
        label = "tabSlide",
      )
      Box(
        Modifier
          .offset(x = pos)
          .width(slot)
          .fillMaxHeight()
          .drawBehind {
            val r = 8.dp.toPx()
            val w = size.width
            val h = size.height
            val sheet = androidx.compose.ui.graphics.Path().apply {
              moveTo(0f, h)
              lineTo(0f, r)
              quadraticBezierTo(0f, 0f, r, 0f)
              lineTo(w - r, 0f)
              quadraticBezierTo(w, 0f, w, r)
              lineTo(w, h)
              close()
            }
            drawPath(sheet, sheetColor)
            // Hairline on the sides and top only — the bottom stays open into the feed.
            val rim = androidx.compose.ui.graphics.Path().apply {
              moveTo(0f, h)
              lineTo(0f, r)
              quadraticBezierTo(0f, 0f, r, 0f)
              lineTo(w - r, 0f)
              quadraticBezierTo(w, 0f, w, r)
              lineTo(w, h)
            }
            drawPath(rim, edge, style = Stroke(width = 1.dp.toPx()))
          }
      )
    }

    Row(Modifier.fillMaxSize()) {
      tabs.forEachIndexed { index, tab ->
        val isSelected = selectedTab == index
        val tabColor by androidx.compose.animation.animateColorAsState(
          targetValue = if (isSelected) accent else ink,
          animationSpec = tween(200),
          label = "tabColor"
        )
        Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
            ) {
              if (index == plansIndex) com.haraan.app.data.membership.MembershipNav.open()
              else onTabSelected(index)
            },
          contentAlignment = Alignment.TopCenter,
        ) {
          Column(
            modifier = Modifier.padding(top = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Box(contentAlignment = Alignment.TopEnd) {
              Icon(
                imageVector = tab.icon,
                contentDescription = null,
                tint = tabColor,
                modifier = Modifier.size(22.dp)
              )
              if (tab.title == "Live") {
                LivePulseDot(Modifier.offset(x = 3.dp, y = (-2).dp))
              }
            }
            Spacer(modifier = Modifier.height(5.dp))
            Text(
              text = tab.title,
              // Six tabs share a 360dp phone — "Scheduled" only fits its slot at 11sp, and
              // only if a bigger system font doesn't grow it: the size is fixed in dp so a
              // 1.15× font can't cut it to "Schedulec". The icon above carries the meaning.
              fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { 11.dp.toSp() },
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              color = tabColor,
              maxLines = 1,
              softWrap = false,
            )
          }
          // Dark pill riding the top edge of the tab, like a shelf tag.
          if (tab.badge != null) {
            Text(
              text = tab.badge,
              fontSize = 8.sp,
              fontWeight = FontWeight.Bold,
              color = Color.White,
              maxLines = 1,
              softWrap = false,
              modifier = Modifier
                .offset(y = (-17).dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF0F172A))
                .padding(horizontal = 5.dp, vertical = 2.dp),
            )
          }
        }
      }
    }
  }
}


// Softly pulsing red dot — signals live activity on the Live tab.
@Composable
private fun LivePulseDot(modifier: Modifier = Modifier) {
  val t = rememberInfiniteTransition(label = "livePulse")
  val a by t.animateFloat(
    initialValue = 1f, targetValue = 0.25f,
    animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
    label = "livePulseAlpha",
  )
  Box(
    modifier
      .size(7.dp)
      .graphicsLayer { alpha = a }
      .background(Color(0xFFEF4444), CircleShape)
  )
}


internal data class LeaderboardPlayer(
  val name: String,
  val team: String,
  val primaryStat: String,
  val secondaryStat: String,
  val rank: Int,
  // Uploaded profile photo URL. Blank → the profile falls back to a generated portrait.
  val photoUrl: String = "",
  // Stable Player ID (HRN…) from the ranked board. When present, tapping the row opens
  // the player's real profile (loaded by id); demo/seed rows leave this blank.
  val playerId: String = "",
  // The AI avatar with no background: drawn bare (no circle) on the leaderboard.
  val avatarCutUrl: String = "",
)

@Composable
private fun PlayerTeamDetails(team: String) {
    val parts = team.split(Regex("[•·]"))
    val district = parts.firstOrNull()?.trim() ?: ""
    val extra = parts.getOrNull(1)?.trim() ?: ""
    Row(
        modifier = Modifier.padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (district.isNotEmpty()) {
            Text(text = district, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = T.Text3, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
        if (extra.isNotEmpty()) {
            Box(Modifier.size(3.dp).clip(CircleShape).background(Color(0xFFCACAD5)))
            Text(text = extra, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = T.Text3, maxLines = 1, softWrap = false)
        }
    }
}


// Parse a stat string ("Avg 41.5  HS 76" or "15 inn · Avg 42.8") into (label, value)
// pairs so they can render as aligned columns instead of a cramped middot string.
private fun parseStatPairs(s: String): List<Pair<String, String>> =
    s.split(Regex("\\s{2,}|·|•")).mapNotNull { part ->
        val t = part.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (t.size < 2) return@mapNotNull null
        val firstIsValue = t[0].firstOrNull()?.isDigit() == true
        if (firstIsValue) t.drop(1).joinToString(" ") to t[0]
        else t[0] to t.drop(1).joinToString(" ")
    }

// One stacked stat column: value (tabular, bold) over a small caps label.
@Composable
private fun StatMini(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = T.Text1,
            letterSpacing = (-0.2).sp, style = TextStyle(fontFeatureSettings = "tnum"),
        )
        Spacer(Modifier.height(1.dp))
        Text(
            label.uppercase(), fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold,
            color = T.Text3, letterSpacing = 0.5.sp,
        )
    }
}

// Week-over-week rank movement. Demo data has no history, so derive a stable delta
// from the player so the board reads as "alive / contested" rather than frozen.
/** The AI player avatar with its background removed, drawn bare and bottom-aligned. */
@Composable
private fun CutoutAvatar(url: String, name: String, modifier: Modifier = Modifier) {
    AsyncImage(
        model = coil.request.ImageRequest.Builder(LocalContext.current).data(url).crossfade(true).build(),
        contentDescription = name,
        contentScale = ContentScale.Fit,
        alignment = Alignment.BottomCenter,
        modifier = modifier,
    )
}

/**
 * The player's real profile photo; their initials show underneath while it loads and
 * stay as the face when they have no photo (or it fails to load).
 */
@Composable
private fun LeaderboardAvatarFace(
    photoUrl: String,
    initials: String,
    name: String,
    initialsSize: androidx.compose.ui.unit.TextUnit,
) {
    var loaded by remember(photoUrl) { mutableStateOf(false) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (!loaded) {
            Text(initials, fontSize = initialsSize, fontWeight = FontWeight.ExtraBold, color = Color.White)
        }
        if (photoUrl.isNotBlank()) {
            AsyncImage(
                model = coil.request.ImageRequest.Builder(LocalContext.current)
                    .data(photoUrl).crossfade(true).build(),
                contentDescription = name,
                contentScale = ContentScale.Crop,
                onSuccess = { loaded = true },
                modifier = Modifier.matchParentSize().clip(CircleShape),
            )
        }
    }
}

@Composable
private fun LeaderboardRowContent(player: LeaderboardPlayer, onClick: () -> Unit = {}) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clickable { onClick() }
        .padding(horizontal = 12.dp, vertical = 13.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      // 1. Rank number (no movement arrow until the server keeps last month's rank)
      Column(
        modifier = Modifier.width(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = player.rank.toString(),
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
          color = Color(0xFFB0B0BE),
          textAlign = TextAlign.Center,
          style = TextStyle(fontFeatureSettings = "tnum"),
        )
      }

      Spacer(modifier = Modifier.width(12.dp))

      // 2. Circular Avatar with initials — colour is the player's identity (stable
      // per name), not their current rank, so a player keeps their look across the app.
      val avatarBgColor = playerColor(player.name)
      val initials = player.name.split(" ")
        .mapNotNull { it.firstOrNull() }
        .take(2)
        .joinToString("")
        .uppercase()
      
      if (player.avatarCutUrl.isNotBlank()) {
        // The player-card avatar stands on its own — no circle, like a team sheet.
        CutoutAvatar(player.avatarCutUrl, player.name, Modifier.size(52.dp))
      } else {
        Box(
          modifier = Modifier
            .size(42.dp)
            .shadow(3.dp, CircleShape, ambientColor = Color(0x18000000), spotColor = Color(0x20000000))
            .clip(CircleShape)
            .background(avatarBgColor)
            // Subtle brand ring echoes the medal rings on the podium avatars.
            .border(2.dp, Color(0xFF2563EB).copy(alpha = 0.16f), CircleShape),
          contentAlignment = Alignment.Center
        ) {
          LeaderboardAvatarFace(player.photoUrl, initials, player.name, 12.5.sp)
        }
      }

      Spacer(modifier = Modifier.width(12.dp))

      // 3. Player Details
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = player.name,
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold,
          color = T.Text1,
          letterSpacing = (-0.2).sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        PlayerTeamDetails(player.team)
      }

      // 4. Stats details — aligned columns (Avg / HS) + the headline metric, so the
      // numbers line up down the whole list like a stats terminal.
      val pairs = remember(player.secondaryStat) { parseStatPairs(player.secondaryStat) }
      val pTokens = player.primaryStat.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
      val pValue = pTokens.firstOrNull { tok -> tok.any { it.isDigit() } } ?: player.primaryStat
      val pLabel = pTokens.drop(1).joinToString(" ").ifBlank { null }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Cap to 2 secondary stats so the name/district column isn't squeezed on narrow screens.
        pairs.takeLast(2).forEach { (label, value) -> StatMini(label, value) }
        Column(horizontalAlignment = Alignment.End) {
          Text(
            text = pValue,
            fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = T.Text1,
            letterSpacing = (-0.5).sp, style = TextStyle(fontFeatureSettings = "tnum"),
          )
          if (pLabel != null) {
            Spacer(Modifier.height(1.dp))
            Text(
              pLabel.uppercase(), fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold,
              color = T.Text3, letterSpacing = 0.5.sp,
            )
          }
        }
      }
    }
}

// Deterministic avatar colour from the player's name — gives every player a stable
// identity hue (no pink, to match the app's blue/green/medal system).
private fun playerColor(name: String): Color {
  val palette = listOf(
    Color(0xFF2563EB), // blue
    Color(0xFF6D28D9), // violet
    Color(0xFF0D9488), // teal
    Color(0xFF15803D), // emerald
    Color(0xFFB45309), // amber
    Color(0xFF334155), // slate
    Color(0xFF0E7490), // cyan
    Color(0xFF7C2D12), // brown
  )
  return palette[kotlin.math.abs(name.hashCode()) % palette.size]
}

// Staggered fade-up entrance for list rows — each row eases in slightly after the one
// above, the kind of choreography that reads as a polished, well-funded app.
@Composable
private fun StaggeredAppear(index: Int, content: @Composable () -> Unit) {
  var shown by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    delay(index * 55L)
    shown = true
  }
  val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(280), label = "stagAlpha")
  val dy by animateDpAsState(if (shown) 0.dp else 10.dp, tween(280), label = "stagDy")
  Box(Modifier.offset(y = dy).graphicsLayer { this.alpha = alpha }) { content() }
}

// One grouped surface for the list — rows separated by inset hairlines instead of a
// stack of separate floating cards ("card soup"). Sits below the elevated podium.
@Composable
private fun LeaderboardListGroup(
  players: List<LeaderboardPlayer>,
  onPlayerClick: (LeaderboardPlayer) -> Unit,
) {
  Card(
    modifier = Modifier
      .fillMaxWidth()
      .shadow(2.dp, RoundedCornerShape(10.dp), ambientColor = Color(0x08000000), spotColor = Color(0x0F000000))
      .clip(RoundedCornerShape(10.dp)),
    shape = RoundedCornerShape(10.dp),
    colors = CardDefaults.cardColors(containerColor = T.Surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column {
      players.forEachIndexed { i, p ->
        StaggeredAppear(i) {
          LeaderboardRowContent(p) { onPlayerClick(p) }
        }
        if (i != players.lastIndex) {
          Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(T.Divider))
        }
      }
    }
  }
}

// Small filled crown for the champion slot — a signature flourish drawn as a path
// so it scales crisply and matches the gold medal system.
@Composable
private fun Crown(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, h)
            lineTo(w * 0.06f, h * 0.42f)
            lineTo(w * 0.27f, h * 0.60f)
            lineTo(w * 0.5f, h * 0.04f)
            lineTo(w * 0.73f, h * 0.60f)
            lineTo(w * 0.94f, h * 0.42f)
            lineTo(w, h)
            close()
        }
        drawPath(p, color)
    }
}

@Composable
private fun PodiumSlot(
    player: LeaderboardPlayer,
    pedestalH: androidx.compose.ui.unit.Dp,
    avSize: androidx.compose.ui.unit.Dp,
    isFirst: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    val initials = player.name.split(" ")
        .mapNotNull { it.firstOrNull() }
        .take(2)
        .joinToString("")
        .uppercase()
    val medal = medalTheme(player.rank)
    val avatarBg = playerColor(player.name)

    // Count-up the headline score so the board feels alive on load.
    val target = remember(player) { firstNumber(player.primaryStat) }
    var play by remember { mutableStateOf(false) }
    LaunchedEffect(player) { play = true }
    val shown by animateIntAsState(
        targetValue = if (play) target else 0,
        animationSpec = tween(durationMillis = 850),
        label = "podiumScore",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Crown row — reserved height on all three so names/scores share a baseline.
        Box(Modifier.height(18.dp), contentAlignment = Alignment.Center) {
            if (isFirst && medal != null) Crown(color = medal.grad[1], modifier = Modifier.size(28.dp, 16.dp))
        }
        Spacer(Modifier.height(4.dp))

        // Avatar with a medal coin badge sitting on its lower edge. The player-card cut-out
        // stands bare (no circle); without one, the round face as before.
        Box(contentAlignment = Alignment.BottomEnd) {
            if (player.avatarCutUrl.isNotBlank()) {
                CutoutAvatar(player.avatarCutUrl, player.name, Modifier.size(avSize))
            } else Box(
                modifier = Modifier
                    .size(avSize)
                    .shadow(6.dp, CircleShape, ambientColor = Color(0x22000000), spotColor = Color(0x28000000))
                    .clip(CircleShape)
                    .background(avatarBg)
                    .border(if (isFirst) 3.dp else 2.5.dp, medal?.rim ?: Color(0xFF94A3B8), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                LeaderboardAvatarFace(player.photoUrl, initials, player.name, (avSize.value * 0.265f).sp)
            }
            if (medal != null) {
                Box(
                    Modifier
                        .size(if (isFirst) 22.dp else 19.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(medal.grad))
                        .border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${player.rank}", color = medal.ink, fontSize = if (isFirst) 11.sp else 9.5.sp, fontWeight = FontWeight.Black)
                }
            }
        }

        Spacer(Modifier.height(7.dp))
        Text(
            text = player.name,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            fontSize = if (isFirst) 12.5.sp else 11.sp,
            fontWeight = if (isFirst) FontWeight.Bold else FontWeight.SemiBold,
            color = T.Text1, textAlign = TextAlign.Center, maxLines = 1,
            overflow = TextOverflow.Ellipsis, letterSpacing = (-0.2).sp,
        )
        Spacer(Modifier.height(1.dp))
        Text(
            text = "$shown",
            modifier = Modifier.fillMaxWidth(),
            fontSize = if (isFirst) 27.sp else 20.sp, fontWeight = FontWeight.ExtraBold,
            color = T.Text1, textAlign = TextAlign.Center, letterSpacing = (-1.5).sp,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = player.secondaryStat,
            modifier = Modifier.fillMaxWidth(),
            fontSize = 10.sp, fontWeight = FontWeight.Medium, color = T.Text3, textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(10.dp))

        // Pedestal — a real, stepped, metallic-tinted platform with an embossed rank
        // numeral and a glossy top sheen, so the trio reads as a trophy stand.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(pedestalH)
                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                .background(
                    Brush.verticalGradient(
                        colors = if (medal != null)
                            listOf(medal.grad[0], medal.grad[1], medal.grad.last())
                        else listOf(Color(0xFFE8E8EF), Color(0xFFD8D8E2)),
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0f)),
                        startY = 0f, endY = 46f,
                    )
                )
            )
            Text(
                "${player.rank}",
                color = (medal?.ink ?: Color(0xFF6B7280)).copy(alpha = 0.5f),
                fontSize = if (isFirst) 40.sp else 30.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-2).sp,
            )
        }
    }
}

@Composable
private fun LeaderboardPodium(
  title: String,
  subtitle: String,
  topPlayers: List<LeaderboardPlayer>,
  modifier: Modifier = Modifier,
  onPlayerClick: (LeaderboardPlayer) -> Unit = {}
) {
  val first = topPlayers.find { it.rank == 1 }
  val second = topPlayers.find { it.rank == 2 }
  val third = topPlayers.find { it.rank == 3 }

  Card(
    modifier = modifier
      .fillMaxWidth()
      .padding(bottom = 4.dp)
      .shadow(
        elevation = 6.dp,
        shape = RoundedCornerShape(10.dp),
        ambientColor = Color(0x0F000000),
        spotColor = Color(0x18000000),
      ),
    shape = RoundedCornerShape(10.dp),
    colors = CardDefaults.cardColors(containerColor = T.Surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column {
      // Header
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 18.dp)
          .padding(top = 12.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = T.Text1,
            letterSpacing = (-0.2).sp,
          )
          Spacer(Modifier.height(3.dp))
          // Freshness meta — the "this data is live" signal top apps always surface.
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(Color(0xFF12824A)))
            Text("Updated just now", fontSize = 9.5.sp, color = T.Text3, fontWeight = FontWeight.Medium)
          }
        }
        Row(
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val parts = subtitle.split(Regex("[•·]"))
            val part1 = parts.firstOrNull()?.trim() ?: ""
            val part2 = parts.getOrNull(1)?.trim() ?: ""
            Text(part1, fontSize = 10.5.sp, color = T.Text3, fontWeight = FontWeight.Medium)
            if (part2.isNotEmpty()) {
                Box(Modifier.size(3.dp).clip(CircleShape).background(Color(0xFFCACAD5)))
                Text(part2, fontSize = 10.5.sp, color = T.Text3, fontWeight = FontWeight.Medium)
            }
        }
      }

      // 1dp separator under header
      Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF2F2F5)))

      // Three columns 2nd | 1st | 3rd
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp)
          .padding(top = 20.dp),
        verticalAlignment = Alignment.Bottom,
      ) {
        if (second != null) {
          PodiumSlot(
            player = second,
            pedestalH = 64.dp,
            avSize = 84.dp,
            isFirst = false,
            modifier = Modifier.weight(1f),
            onClick = { onPlayerClick(second) },
          )
        } else {
          Spacer(modifier = Modifier.weight(1f))
        }

        if (first != null) {
          PodiumSlot(
            player = first,
            pedestalH = 90.dp,
            avSize = 112.dp,
            isFirst = true,
            modifier = Modifier.weight(1f),
            onClick = { onPlayerClick(first) },
          )
        } else {
          Spacer(modifier = Modifier.weight(1f))
        }

        if (third != null) {
          PodiumSlot(
            player = third,
            pedestalH = 48.dp,
            avSize = 84.dp,
            isFirst = false,
            modifier = Modifier.weight(1f),
            onClick = { onPlayerClick(third) },
          )
        } else {
          Spacer(modifier = Modifier.weight(1f))
        }
      }

      // Ground line — closes open bar bottoms sitting flush under the bars
      Box(
        Modifier
          .padding(horizontal = 8.dp)
          .fillMaxWidth()
          .height(1.dp)
          .background(T.Divider)
      )
    }
  }
}

// District Home — the local-identity snapshot at the top of the District tab. Turns
// the match list into a community: live activity, population, the district's batting/
// bowling leaders, and where the district ranks within its state.
//
// Feel pass (2026-11-12): the three equal boxed count tiles were the "AI built it" tell,
// so the counts became one line of text, and the only drawing is the state ladder, which
// carries the real rank. Physical: numbers count up once, ladder bars rise in turn,
// "live now" pulses and jumps to the Live tab, leaders open the player, every tap ticks.
private val DistrictBlue = Color(0xFF2563EB)
private val DistrictLive = Color(0xFFE5484D)

@Composable
private fun DistrictHomeCard(
  summary: com.haraan.app.data.DistrictSummary,
  onLiveClick: () -> Unit = {},
  onLeaderClick: (com.haraan.app.data.DistrictTopPlayer, String) -> Unit = { _, _ -> },
) {
  // One entrance per card: counts and ladder animate from zero the first time it shows.
  var shown by remember(summary.district) { mutableStateOf(false) }
  LaunchedEffect(summary.district) { shown = true }

  Card(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 8.dp)
      .premiumCardShadow(radius = 10.dp, ambient = 18.dp, contact = 2.dp),
    shape = RoundedCornerShape(10.dp),
    colors = CardDefaults.cardColors(containerColor = Color.White),
    border = BorderStroke(1.dp, Brush.verticalGradient(listOf(Color(0xFFF3F6FA), Color(0xFFD9DFEA)))),
  ) {
    Column(modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 8.dp)) {
      // ── Identity + where we stand in the state ──
      Row(verticalAlignment = Alignment.Bottom) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "YOUR DISTRICT",
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            color = DistrictBlue,
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text = summary.district,
            fontSize = 28.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.5).sp,
            color = T.Text1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (!summary.state.isNullOrBlank()) {
            Text(
              text = summary.state,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.Medium,
              color = T.Text3,
              maxLines = 1,
            )
          }
        }
        val rank = summary.districtRank
        val total = summary.districtRankTotal
        if (rank != null && total != null && total > 1) {
          Spacer(Modifier.width(12.dp))
          DistrictStateLadder(rank = rank, total = total, shown = shown)
        }
      }

      Spacer(Modifier.height(16.dp))

      // ── Pulse line: live now (a door to the Live tab) + the district's size ──
      Row(verticalAlignment = Alignment.CenterVertically) {
        DistrictLivePill(live = summary.liveMatches, shown = shown, onClick = onLiveClick)
        Spacer(Modifier.width(12.dp))
        val players by animateIntAsState(if (shown) summary.players else 0, tween(700, easing = FastOutSlowInEasing), label = "dPlayers")
        val matches by animateIntAsState(if (shown) summary.totalMatches else 0, tween(800, easing = FastOutSlowInEasing), label = "dMatches")
        Text(
          text = androidx.compose.ui.text.buildAnnotatedString {
            withStyle(androidx.compose.ui.text.SpanStyle(color = T.Text1, fontWeight = FontWeight.Bold)) { append("$players") }
            append(if (summary.players == 1) " player" else " players")
            append("  ·  ")
            withStyle(androidx.compose.ui.text.SpanStyle(color = T.Text1, fontWeight = FontWeight.Bold)) { append("$matches") }
            append(if (summary.totalMatches == 1) " match" else " matches")
          },
          fontSize = 13.sp,
          color = T.Text2,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      // ── Leaders: scorecard figures, each opens the player ──
      if (summary.topBatter != null || summary.topBowler != null) {
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEEF0F4)))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
          summary.topBatter?.let {
            DistrictLeader(Modifier.weight(1f), "Top batter", it, "runs", shown) { onLeaderClick(it, "${it.value} runs") }
          }
          if (summary.topBatter != null && summary.topBowler != null) {
            Box(
              Modifier
                .padding(vertical = 14.dp)
                .width(1.dp)
                .fillMaxHeight()
                .background(Color(0xFFEEF0F4))
            )
            Spacer(Modifier.width(10.dp))
          }
          summary.topBowler?.let {
            DistrictLeader(Modifier.weight(1f), "Top bowler", it, "wkts", shown) { onLeaderClick(it, "${it.value} wkts") }
          }
        }
      } else {
        Spacer(Modifier.height(10.dp))
      }
    }
  }
}

// The district's place among its state's districts, drawn: one bar per district, tallest
// first, ours in blue. Bars rise left to right on entrance. A tap ticks and replays it.
@Composable
private fun DistrictStateLadder(rank: Int, total: Int, shown: Boolean) {
  val view = androidx.compose.ui.platform.LocalView.current
  val bars = total.coerceIn(2, 12)
  // Rank beyond the drawn bars (huge states) pins to the last bar.
  val ours = (rank - 1).coerceIn(0, bars - 1)
  val rise = remember { Animatable(0f) }
  var replay by remember { mutableStateOf(0) }
  LaunchedEffect(shown, replay) {
    if (!shown) return@LaunchedEffect
    rise.snapTo(0f)
    rise.animateTo(1f, tween(900, delayMillis = if (replay == 0) 150 else 0, easing = FastOutSlowInEasing))
  }
  val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
  Column(
    horizontalAlignment = Alignment.End,
    modifier = Modifier
      .clip(RoundedCornerShape(8.dp))
      .pressScale(interaction)
      .clickable(interactionSource = interaction, indication = null) {
        com.haraan.app.ui.matches.hapticTick(view)
        replay++
      }
      .padding(4.dp),
  ) {
    Canvas(Modifier.width((bars * 7 + (bars - 1) * 3).dp).height(34.dp)) {
      val gap = 3.dp.toPx()
      val w = (size.width - gap * (bars - 1)) / bars
      val r = androidx.compose.ui.geometry.CornerRadius(w / 2.2f, w / 2.2f)
      for (i in 0 until bars) {
        val step = if (bars == 1) 1f else (bars - 1 - i).toFloat() / (bars - 1)
        val fullH = size.height * (0.34f + 0.66f * step)
        // Each bar starts a little after the one before it.
        val p = ((rise.value * (bars + 3) - i) / 3f).coerceIn(0f, 1f)
        val h = fullH * p
        if (h <= 0.5f) continue
        drawRoundRect(
          color = if (i == ours) DistrictBlue else Color(0xFFE3E7EF),
          topLeft = Offset(i * (w + gap), size.height - h),
          size = androidx.compose.ui.geometry.Size(w, h),
          cornerRadius = r,
        )
      }
    }
    Spacer(Modifier.height(6.dp))
    Text(
      text = androidx.compose.ui.text.buildAnnotatedString {
        withStyle(androidx.compose.ui.text.SpanStyle(color = DistrictBlue, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)) {
          append("#$rank")
        }
        append(" of $total")
      },
      fontSize = 11.sp,
      fontWeight = FontWeight.SemiBold,
      color = T.Text3,
    )
  }
}

// "● 4 live now" — the one call to action in the card. Pulses while matches are live,
// sinks under the finger, ticks, and takes you to the Live tab. Quiet grey when none.
@Composable
private fun DistrictLivePill(live: Int, shown: Boolean, onClick: () -> Unit) {
  val view = androidx.compose.ui.platform.LocalView.current
  val count by animateIntAsState(if (shown) live else 0, tween(500), label = "dLive")
  val isLive = live > 0
  val pulse = rememberInfiniteTransition(label = "dLivePulse")
  val halo by pulse.animateFloat(
    initialValue = 0f, targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
    label = "dHalo",
  )
  val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .heightIn(min = 40.dp)
      .pressScale(interaction)
      .clip(RoundedCornerShape(14.dp))
      .background(if (isLive) DistrictLive.copy(alpha = 0.08f) else Color(0xFFF2F3F7))
      .clickable(interactionSource = interaction, indication = null, enabled = isLive) {
        com.haraan.app.ui.matches.hapticTick(view)
        onClick()
      }
      .padding(start = 12.dp, end = 14.dp),
  ) {
    Box(Modifier.size(14.dp), contentAlignment = Alignment.Center) {
      if (isLive) {
        Canvas(Modifier.fillMaxSize()) {
          drawCircle(DistrictLive.copy(alpha = 0.35f * (1f - halo)), radius = size.minDimension / 2f * (0.45f + 0.55f * halo))
        }
      }
      Box(
        Modifier
          .size(7.dp)
          .clip(CircleShape)
          .background(if (isLive) DistrictLive else T.Text3)
      )
    }
    Spacer(Modifier.width(6.dp))
    Text(
      text = if (isLive) "$count live now" else "No live matches",
      fontSize = 13.sp,
      fontWeight = FontWeight.Bold,
      color = if (isLive) DistrictLive else T.Text2,
    )
    if (isLive) {
      Spacer(Modifier.width(4.dp))
      Icon(
        imageVector = Icons.Default.ChevronRight,
        contentDescription = null,
        tint = DistrictLive,
        modifier = Modifier.size(16.dp),
      )
    }
  }
}

// One district leader: role, the figure in scorecard weight (counts up), and the name
// under an initial. The whole half is the touch target.
@Composable
private fun DistrictLeader(
  modifier: Modifier,
  role: String,
  who: com.haraan.app.data.DistrictTopPlayer,
  unit: String,
  shown: Boolean,
  onClick: () -> Unit,
) {
  val view = androidx.compose.ui.platform.LocalView.current
  val value by animateIntAsState(if (shown) who.value else 0, tween(900, delayMillis = 200, easing = FastOutSlowInEasing), label = "dLead$role")
  val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val name = who.name.ifBlank { who.playerId }
  Column(
    modifier = modifier
      .pressScale(interaction)
      .clip(RoundedCornerShape(8.dp))
      .background(if (pressed) Color(0xFFF4F6FA) else Color.Transparent)
      // No Player ID (demo/seed) = nothing to open, so the half stays inert.
      .clickable(interactionSource = interaction, indication = null, enabled = who.playerId.isNotBlank()) {
        com.haraan.app.ui.matches.hapticTick(view)
        onClick()
      }
      .padding(horizontal = 6.dp, vertical = 12.dp),
  ) {
    Text(
      text = role.uppercase(),
      fontSize = 10.sp,
      fontWeight = FontWeight.Bold,
      letterSpacing = 1.sp,
      color = T.Text3,
    )
    Spacer(Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.Bottom) {
      Text(
        text = "%,d".format(value),
        fontSize = 24.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.5).sp,
        color = T.Text1,
      )
      Spacer(Modifier.width(4.dp))
      Text(
        text = unit,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = T.Text3,
        modifier = Modifier.padding(bottom = 3.dp),
      )
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(
        Modifier
          .size(22.dp)
          .clip(CircleShape)
          .background(DistrictBlue.copy(alpha = 0.10f)),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = name.trim().take(1).uppercase().ifBlank { "?" },
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          color = DistrictBlue,
        )
      }
      Spacer(Modifier.width(7.dp))
      Text(
        text = name,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = T.Text1,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/**
 * Bat / ball, floating at the bottom right of the cricket boards: the XP ranking becomes
 * the month's top batters (bat) or top bowlers (ball). The lit one is the board on screen;
 * tapping it again goes back to XP.
 */
@Composable
private fun BatBallSwitch(selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
  val blue = Color(0xFF2563EB)
  Row(
    modifier
      .premiumCardShadow(radius = 12.dp, ambient = 18.dp, contact = 3.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(Color.White)
      .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
      .padding(5.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    listOf("batting", "bowling").forEach { kind ->
      val on = selected == kind
      Box(
        Modifier
          .size(46.dp)
          .clip(CircleShape)
          .background(if (on) blue else Color.Transparent)
          .clickable { onSelect(kind) }
          .semantics { contentDescription = if (kind == "batting") "Top batters" else "Top bowlers" },
        contentAlignment = Alignment.Center,
      ) {
        val ink = if (on) Color.White else Color(0xFF0F172A)
        if (kind == "batting") {
          Icon(Icons.Filled.SportsCricket, contentDescription = null, tint = ink, modifier = Modifier.size(24.dp))
        } else {
          // A drawn ball with its seam - not an emoji.
          androidx.compose.foundation.Canvas(Modifier.size(22.dp)) {
            val r = size.minDimension / 2f
            drawCircle(if (on) Color.White else Color(0xFFDC2626), radius = r)
            val seam = if (on) blue else Color.White
            val w = r * 0.13f
            drawArc(seam, startAngle = -60f, sweepAngle = 120f, useCenter = false,
              topLeft = androidx.compose.ui.geometry.Offset(center.x - r * 2.15f, center.y - r * 1.1f),
              size = androidx.compose.ui.geometry.Size(r * 2.2f, r * 2.2f),
              style = androidx.compose.ui.graphics.drawscope.Stroke(width = w))
            drawArc(seam, startAngle = 120f, sweepAngle = 120f, useCenter = false,
              topLeft = androidx.compose.ui.geometry.Offset(center.x - r * 0.05f, center.y - r * 1.1f),
              size = androidx.compose.ui.geometry.Size(r * 2.2f, r * 2.2f),
              style = androidx.compose.ui.graphics.drawscope.Stroke(width = w))
          }
        }
      }
    }
  }
}

@Composable
private fun CrexLeaderboardSection(
  isStateBoard: Boolean,
  location: String? = null,
  onPlayerClick: (LeaderboardPlayer) -> Unit = {},
  /** Which sport the board ranks. "All" is the cross-sport board, as before. */
  sport: String = "All",
  /** Bumped by the board's pull-to-refresh to re-fetch the ranking. */
  refreshKey: Int = 0,
  /** "xp" | "batting" | "bowling" (the last two cricket only). */
  board: String = "xp",
) {
  val categories = listOf("Batters", "Bowlers", "All-rounders")
  var selectedCategoryIndex by remember { mutableStateOf(0) }

  // Real ranked board (by RANKED XP) for this district/state. The API returns one
  // ranked list — not split by batter/bowler — so when we have it we show that and
  // hide the category switch; otherwise we fall back to the demo content below.
  val leaderboardRepo = remember { com.haraan.app.data.LeaderboardRepository() }
  // Re-rank on screen re-focus / app foreground (rank changes slowly, so no constant
  // poll — bumping this tick relaunches the producer, which keeps the last board on
  // screen until the fresh one arrives).
  var boardTick by remember { mutableStateOf(0) }
  AutoRefresh(intervalMs = 0L) { boardTick++ }
  // True when the board on screen is DemoLeaderboard's (debug builds only).
  var showingDemo by remember { mutableStateOf(false) }
  val realPlayers by produceState<List<LeaderboardPlayer>?>(null, location, isStateBoard, boardTick, sport, refreshKey, board) {
    val demo = com.haraan.app.data.DemoLeaderboard
    // District tab = every player in the viewer's STATE (location), each row naming their
    // district; State tab = every player in India, each row naming their state.
    val needsLocation = !isStateBoard
    value = if (needsLocation && location.isNullOrBlank() && !demo.enabled) {
      null
    } else {
      val real = if (needsLocation && location.isNullOrBlank()) emptyList()
        else leaderboardRepo.fetchBoard(
          if (isStateBoard) "india" else "state", location, sport = sport,
          board = board.takeIf { it == "batting" || it == "bowling" },
        )
      showingDemo = real.isEmpty() && demo.enabled && board == "xp"
      (if (showingDemo) demo.board(isStateBoard, location) else real)
        .map { row ->
          LeaderboardPlayer(
            name = row.name,
            // District tab: the player's district. State tab: the player's state.
            team = (if (isStateBoard) row.state else row.district).orEmpty(),
            // The big number is whatever the board is ranked BY — the server ranks the Bat
            // board on runs and the Ball board on wickets (economy separating bowlers level
            // on wickets), so showing XP here read as a board sorted by nothing visible.
            primaryStat = when (board) {
              "batting" -> "${row.runs} ${if (row.runs == 1) "Run" else "Runs"}"
              "bowling" -> "${row.wickets} ${if (row.wickets == 1) "Wkt" else "Wkts"}"
              else -> "${row.xp} XP"
            },
            // Under it, what that figure cost or earned. A bowler is read by his economy;
            // the runs he conceded say nothing without the overs beside them.
            secondaryStat = when (board) {
              "batting" -> "${row.balls} balls · ${row.xp} Bat XP"
              "bowling" -> row.economy?.let { "%.2f econ".format(it) } ?: "${row.xp} Ball XP"
              else -> if (row.matches > 0) "${row.matches} matches" else ""
            },
            rank = row.rank,
            // The board shows the AI player avatar, never the profile photo; initials until
            // the player has made one.
            photoUrl = com.haraan.app.data.ApiConfig.mediaUrl(row.playerAvatar) ?: "",
            playerId = row.playerId,
            avatarCutUrl = com.haraan.app.data.ApiConfig.mediaUrl(row.playerAvatarCut) ?: "",
          )
        }
        .ifEmpty { null }
    }
  }
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 2.dp, bottom = 12.dp)
  ) {
    // The leaderboard ranks by RANKED XP only — never by raw runs/wickets — so the
    // batter/bowler/all-rounder category switch is retired (kept here disabled).
    if (false) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(38.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(Color(0xFFE2E5EE))
        .padding(3.dp)
    ) {
      BoxWithConstraints(Modifier.fillMaxSize()) {
        val slot = maxWidth / categories.size
        val pos by animateDpAsState(
          targetValue = slot * selectedCategoryIndex,
          animationSpec = tween(260),
          label = "segSlide",
        )
        Box(
          Modifier
            .offset(x = pos)
            .width(slot)
            .fillMaxHeight()
            .shadow(2.dp, RoundedCornerShape(10.dp), ambientColor = Color(0x14000000), spotColor = Color(0x1A000000))
            .clip(RoundedCornerShape(10.dp))
            .background(T.Surface)
        )
        Row(Modifier.fillMaxSize()) {
          categories.forEachIndexed { index, category ->
            val isSelected = selectedCategoryIndex == index
            Box(
              modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .clickable { selectedCategoryIndex = index },
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = category,
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) T.Text1 else T.Text3,
              )
            }
          }
        }
      }
    }
    }


    // Real ranked board only — no demo players. Empty (still loading or no ranked
    // players in this scope yet) shows an honest empty state below.
    val players = realPlayers.orEmpty()

    val topThree = players.filter { it.rank <= 3 }.sortedBy { it.rank }
    val remainingPlayers = players.filter { it.rank > 3 }.sortedBy { it.rank }

    if (topThree.isNotEmpty()) {
      val place = when {
        isStateBoard -> "All states"
        !location.isNullOrBlank() -> "All districts · $location"
        else -> "All districts"
      }
      val title = when (board) {
        "batting" -> "Top batters · $place"
        "bowling" -> "Top bowlers · $place"
        else -> place
      }
      val subtitle = "${players.size} ranked ${if (players.size == 1) "player" else "players"}" +
        if (showingDemo) " · demo data" else ""
      LeaderboardPodium(title = title, subtitle = subtitle, topPlayers = topThree, onPlayerClick = onPlayerClick)
      Spacer(modifier = Modifier.height(10.dp))
    }

    if (remainingPlayers.isNotEmpty()) {
      LeaderboardListGroup(remainingPlayers, onPlayerClick)
    }

    if (players.isEmpty()) {
      // Naming the sport matters here: "no ranked players in this district" reads as a
      // dead district when it really means nobody has played ranked KABADDI here yet.
      CrexTabEmpty(
        run {
          val where = if (isStateBoard) "India" else location?.takeIf { it.isNotBlank() } ?: "your state"
          if (sport.equals("All", ignoreCase = true)) "No ranked players in $where yet"
          else "No ranked ${sportDisplayName(sport)} players in $where yet"
        }
      )
    }
  }
}

// ───────────── Crex-style player profile (opened from leaderboard tap) ──────────
private enum class PlayerRoleKind(val label: String) {
  BATTER("Batter"), BOWLER("Bowler"), ALLROUNDER("All-rounder")
}

private data class CrexCareerRow(
  val format: String,
  val matches: Int,
  val innings: Int,
  val runsOrWickets: Int,
  val best: String,        // HS for batting, BBI for bowling
  val avg: String,
  val rate: String,        // SR for batting, Econ for bowling
  val milestoneA: Int,     // 50s for batting, 4w for bowling
  val milestoneB: Int,     // 100s for batting, 5w for bowling
)

private data class CrexPlayerStats(
  val role: PlayerRoleKind,
  val region: String,
  val matches: Int,
  val headlineLabel: String,   // "Runs" / "Wickets"
  val headlineValue: Int,
  val avg: String,
  val rateLabel: String,       // "SR" / "Econ"
  val rateValue: String,
  val battingRows: List<CrexCareerRow>,
  val bowlingRows: List<CrexCareerRow>,
  val recentForm: List<String>,
  val about: List<Pair<String, String>>,
  val rankChips: List<RankChip>,
  val rankTrend: Int,
  val rankBoardLabel: String,
  val highlights: List<ProfileHighlight>,
  val recentMatches: List<ProfileMatch>,
  val photoUrl: String,
  val jersey: Int,
  val winRate: Int,
  val quickDeltas: List<String?>,
)

private data class ProfileHighlight(val icon: ImageVector, val tint: Color, val value: String, val label: String)

private data class RankChip(
  val label: String,        // "DISTRICT"
  val value: String,        // "#1" or "Top 7%"
  val icon: ImageVector,
  val board: Int?,          // tap target: 2 = District tab, 3 = State tab, null = not tappable
  val percent: Int? = null, // for the percentile bar
)

private data class ProfileMatch(
  val opponent: String,
  val meta: String,      // "District League · 12 Jun"
  val won: Boolean,
  val playerLine: String, // "54 (38)" or "3/24"
  val mom: Boolean,
)

private fun firstNumber(s: String): Int =
  Regex("\\d+").find(s)?.value?.toIntOrNull() ?: 0

private fun afterLabel(s: String, label: String): String? =
  Regex("$label\\s*([0-9.]+\\*?)").find(s)?.groupValues?.getOrNull(1)

@Composable
private fun CrexProfileTabs(selected: Int, onSelect: (Int) -> Unit) {
  val tabs = listOf("Overview", "Matches", "News")
  Row(Modifier.fillMaxWidth()) {
    tabs.forEachIndexed { i, label ->
      val sel = i == selected
      Column(
        modifier = Modifier
          .weight(1f)
          .clip(RoundedCornerShape(6.dp))
          .clickable { onSelect(i) }
          .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          label,
          color = if (sel) Color(0xFF2563EB) else T.Text3,
          fontSize = 13.5.sp,
          fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
        )
        Spacer(Modifier.height(6.dp))
        Box(
          Modifier
            .fillMaxWidth(0.55f)
            .height(2.5.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(if (sel) Color(0xFF2563EB) else Color.Transparent)
        )
      }
    }
  }
}

private data class MedalTheme(val grad: List<Color>, val rim: Color, val ink: Color)

private fun medalTheme(rank: Int): MedalTheme? = when (rank) {
  1 -> MedalTheme(
    grad = listOf(Color(0xFFFFF3C0), Color(0xFFF3CB57), Color(0xFFCF9A1C)),
    rim = Color(0xFFFFEBA6), ink = Color(0xFF5A3F00),
  )
  2 -> MedalTheme(
    grad = listOf(Color(0xFFF6F9FD), Color(0xFFD4DBE6), Color(0xFFA5AFC0)),
    rim = Color(0xFFFFFFFF), ink = Color(0xFF374052),
  )
  3 -> MedalTheme(
    grad = listOf(Color(0xFFF6CFA3), Color(0xFFD99457), Color(0xFFA75F2B)),
    rim = Color(0xFFF8D8B4), ink = Color(0xFF4A2A0E),
  )
  else -> null
}

@Composable
private fun CrexProfileHero(player: LeaderboardPlayer, stats: CrexPlayerStats, onOpenBoard: (Int) -> Unit = {}) {
  val initials = player.name.split(" ").mapNotNull { it.firstOrNull() }.take(2).joinToString("").uppercase()
  var showPhoto by remember { mutableStateOf(false) }
  Box(
    Modifier
      .fillMaxWidth()
      .shadow(16.dp, RoundedCornerShape(12.dp), ambientColor = Color(0x26000000), spotColor = Color(0x591E3A8A))
      .clip(RoundedCornerShape(12.dp))
      .background(Brush.linearGradient(listOf(Color(0xFF0B1220), Color(0xFF15265F), Color(0xFF1E40AF))))
  ) {
    // Soft radial glow biased toward the avatar for depth.
    Box(
      Modifier
        .matchParentSize()
        .background(
          Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.12f), Color.Transparent),
            center = Offset(230f, 140f),
            radius = 720f,
          )
        )
    )
    // Hairline top highlight — a "lit from above" sheen that reads as real material
    // depth, replacing the flat alpha-borders this card used to lean on.
    Box(
      Modifier
        .matchParentSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
            startY = 0f, endY = 130f,
          )
        )
    )
    // Giant faint jersey-number watermark for depth — kept as texture, not a number
    // you read, so the alpha stays very low.
    Text(
      "${stats.jersey}",
      color = Color.White.copy(alpha = 0.05f),
      fontSize = 158.sp,
      fontWeight = FontWeight.Black,
      letterSpacing = (-4).sp,
      modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp),
    )
   Column(Modifier.padding(20.dp)) {
    // Medal colours for podium ranks.
    val medal = when (player.rank) {
      1 -> Color(0xFFFFD24A)
      2 -> Color(0xFFCBD5E1)
      3 -> Color(0xFFE39A5B)
      else -> null
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(contentAlignment = Alignment.BottomEnd) {
        Box(
          Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(3.dp, medal ?: Color.White.copy(alpha = 0.4f), CircleShape)
            .clickable { showPhoto = true },
          contentAlignment = Alignment.Center,
        ) {
          // Initials show first; the real photo crossfades over them, and remains the
          // fallback if the image can't load.
          Text(initials, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
          AsyncImage(
            model = coil.request.ImageRequest.Builder(LocalContext.current)
              .data(stats.photoUrl).crossfade(true).build(),
            contentDescription = player.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize().clip(CircleShape),
          )
        }
        // Flag badge overlay — real vector flag, not an emoji (emoji flags render
        // inconsistently across OEM fonts).
        Image(
          painter = painterResource(id = com.haraan.app.R.drawable.ic_flag_india),
          contentDescription = "India",
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(Color(0xFF0F172A))
            .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape),
        )
      }
      Spacer(Modifier.width(16.dp))
      Column(Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(player.name, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
          Spacer(Modifier.width(6.dp))
          Icon(Icons.Default.Verified, "Verified", tint = Color(0xFF4DA3FF), modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Box(
            Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.16f))
              .padding(horizontal = 9.dp, vertical = 3.dp),
          ) { Text(stats.role.label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
              painter = painterResource(id = com.haraan.app.R.drawable.ic_flag_india),
              contentDescription = null,
              modifier = Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)),
            )
            Spacer(Modifier.width(5.dp))
            Text(stats.region, color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
          }
        }
      }
      // Rank medallion — a premium metallic medal for podium ranks, translucent otherwise.
      val medalSkin = medalTheme(player.rank)
      if (medalSkin != null) {
        Box(
          Modifier
            .shadow(10.dp, RoundedCornerShape(10.dp), ambientColor = Color(0x33000000), spotColor = medalSkin.grad.last().copy(alpha = 0.7f))
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.linearGradient(medalSkin.grad, start = Offset(0f, 0f), end = Offset(110f, 220f)))
            .border(1.2.dp, medalSkin.rim, RoundedCornerShape(10.dp)),
        ) {
          // Glossy sheen across the top half.
          Box(
            Modifier
              .matchParentSize()
              .background(
                Brush.verticalGradient(
                  colors = listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.0f)),
                  startY = 0f, endY = 70f,
                )
              )
          )
          Column(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Icon(Icons.Default.EmojiEvents, null, tint = medalSkin.ink, modifier = Modifier.size(19.dp))
            Spacer(Modifier.height(2.dp))
            Text("#${player.rank}", color = medalSkin.ink, fontSize = 21.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.8).sp,
              style = TextStyle(fontFeatureSettings = "tnum"))
            Text(stats.rankBoardLabel.uppercase(), color = medalSkin.ink.copy(alpha = 0.72f), fontSize = 7.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
            Spacer(Modifier.height(6.dp))
            Row(
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFFFFFFFF).copy(alpha = 0.65f))
                .padding(horizontal = 7.dp, vertical = 2.5.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              TrendTriangle(up = true, color = Color(0xFF1B7A3D), size = 7.dp)
              Spacer(Modifier.width(3.dp))
              Text("${stats.rankTrend} this mo", color = Color(0xFF145C2C), fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      } else {
        Column(
          Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(horizontal = 14.dp, vertical = 9.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Icon(Icons.Default.EmojiEvents, null, tint = Color.White, modifier = Modifier.size(18.dp))
          Spacer(Modifier.height(3.dp))
          Text("#${player.rank}", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp,
            style = TextStyle(fontFeatureSettings = "tnum"))
          Text(stats.rankBoardLabel, color = Color.White.copy(alpha = 0.7f), fontSize = 8.sp, fontWeight = FontWeight.SemiBold)
          Spacer(Modifier.height(4.dp))
          Row(verticalAlignment = Alignment.CenterVertically) {
            TrendTriangle(up = true, color = Color(0xFF8FE3A8), size = 7.dp)
            Spacer(Modifier.width(2.dp))
            Text("${stats.rankTrend} this mo", color = Color(0xFF8FE3A8), fontSize = 8.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      stats.rankChips.forEachIndexed { i, chip ->
        // Lead chip (current board rank) gets the gold treatment.
        val lead = i == 0
        val labelTint = if (lead) Color(0xFFFDE68A).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.55f)
        val valueTint = if (lead) Color(0xFFFDE68A) else Color.White
        Column(
          Modifier
            .clip(RoundedCornerShape(8.dp))
            // Borderless translucent fills read as soft glass; only the lead chip keeps a
            // faint gold hairline so the eye lands there first.
            .background(if (lead) Color(0xFFFACC15).copy(alpha = 0.16f) else Color.White.copy(alpha = 0.07f))
            .then(if (lead) Modifier.border(1.dp, Color(0xFFFACC15).copy(alpha = 0.35f), RoundedCornerShape(8.dp)) else Modifier)
            .then(if (chip.board != null) Modifier.clickable { onOpenBoard(chip.board) } else Modifier)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(chip.icon, null, tint = labelTint, modifier = Modifier.size(10.dp))
            Spacer(Modifier.width(4.dp))
            Text(chip.label, color = labelTint, fontSize = 8.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
          }
          Spacer(Modifier.height(3.dp))
          Text(chip.value, color = valueTint, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp,
            style = TextStyle(fontFeatureSettings = "tnum"))
          if (chip.percent != null) {
            Spacer(Modifier.height(4.dp))
            // Percentile bar: fill = how far ahead of the field (100 − percentile).
            Box(
              Modifier.width(54.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.18f)),
            ) {
              Box(
                Modifier
                  .fillMaxWidth((100 - chip.percent) / 100f)
                  .fillMaxHeight()
                  .clip(RoundedCornerShape(2.dp))
                  .background(Color(0xFF60E29A))
              )
            }
          }
        }
      }
    }
   }

    if (showPhoto) {
      Dialog(
        onDismissRequest = { showPhoto = false },
        properties = DialogProperties(usePlatformDefaultWidth = false),
      ) {
        Box(
          Modifier
            .fillMaxSize()
            .background(Color(0xF2000000))
            .clickable(
              indication = null,
              interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
            ) { showPhoto = false },
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
              Modifier
                .fillMaxWidth(0.86f)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF1B2436)),
              contentAlignment = Alignment.Center,
            ) {
              Text(initials, color = Color.White.copy(alpha = 0.5f), fontSize = 64.sp, fontWeight = FontWeight.ExtraBold)
              AsyncImage(
                model = coil.request.ImageRequest.Builder(LocalContext.current)
                  .data(stats.photoUrl).crossfade(true).build(),
                contentDescription = player.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.matchParentSize(),
              )
            }
            Spacer(Modifier.height(18.dp))
            Text(player.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Tap anywhere to close", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
          }
          // Close button
          Box(
            Modifier
              .align(Alignment.TopEnd)
              .statusBarsPadding()
              .padding(16.dp)
              .size(40.dp)
              .clip(CircleShape)
              .background(Color.White.copy(alpha = 0.14f))
              .clickable { showPhoto = false },
            contentAlignment = Alignment.Center,
          ) { Icon(Icons.Default.Close, "Close", tint = Color.White, modifier = Modifier.size(20.dp)) }
        }
      }
    }
  }
}

@Composable
private fun CrexProfileQuickStats(stats: CrexPlayerStats) {
  // Count-up: animate from 0 → target once on first composition.
  var play by remember { mutableStateOf(false) }
  LaunchedEffect(stats) { play = true }
  val progress by animateFloatAsState(
    targetValue = if (play) 1f else 0f,
    animationSpec = tween(durationMillis = 750),
    label = "countup",
  )

  val brand = Color(0xFF2563EB)
  val headlineIcon = if (stats.headlineLabel == "Wickets") Icons.Outlined.SportsCricket else Icons.Outlined.TrendingUp
  val cells = listOf(
    QuickStatCell(Icons.Outlined.SportsCricket, brand, stats.matches.toFloat(), { it.toInt().toString() }, "Matches"),
    QuickStatCell(headlineIcon, brand, stats.headlineValue.toFloat(), { it.toInt().toString() }, stats.headlineLabel),
    QuickStatCell(Icons.Outlined.BarChart, brand, stats.avg.toFloatOrNull() ?: 0f, { String.format("%.1f", it) }, "Average"),
    QuickStatCell(Icons.Outlined.Speed, brand, stats.rateValue.toFloatOrNull() ?: 0f, { String.format("%.1f", it) }, stats.rateLabel),
  )
  val rateIsNumeric = stats.rateValue.toFloatOrNull() != null

  Card(
    shape = RoundedCornerShape(10.dp),
    colors = CardDefaults.cardColors(containerColor = T.Surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = Modifier
      .fillMaxWidth()
      .shadow(6.dp, RoundedCornerShape(10.dp), ambientColor = Color(0x0D000000), spotColor = Color(0x16000000)),
  ) {
    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
      cells.forEachIndexed { i, c ->
        Column(
          Modifier.weight(1f),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Box(
            Modifier.size(30.dp).clip(CircleShape).background(c.tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
          ) { Icon(c.icon, null, tint = c.tint, modifier = Modifier.size(16.dp)) }
          Spacer(Modifier.height(7.dp))
          val display = if (i == 3 && !rateIsNumeric) stats.rateValue else c.display(c.target * progress)
          Text(display, color = T.Text1, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp,
            style = TextStyle(fontFeatureSettings = "tnum"))
          Spacer(Modifier.height(3.dp))
          // Reserved-height delta row keeps every label on the same baseline.
          Box(Modifier.height(12.dp), contentAlignment = Alignment.Center) {
            stats.quickDeltas.getOrNull(i)?.let { d ->
              val pos = d.startsWith("+")
              val deltaColor = if (pos) Color(0xFF12824A) else Color(0xFFD23F57)
              Row(verticalAlignment = Alignment.CenterVertically) {
                TrendTriangle(up = pos, color = deltaColor, size = 7.dp)
                Spacer(Modifier.width(3.dp))
                Text(
                  d.drop(1),
                  color = deltaColor,
                  fontSize = 9.sp, fontWeight = FontWeight.Bold,
                  style = TextStyle(fontFeatureSettings = "tnum"),
                )
              }
            }
          }
          Spacer(Modifier.height(2.dp))
          Text(c.label, color = T.Text3, fontSize = 10.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp)
        }
        if (i != cells.lastIndex) {
          Box(Modifier.width(1.dp).height(40.dp).background(T.Divider))
        }
      }
    }
  }
}

private data class QuickStatCell(
  val icon: ImageVector,
  val tint: Color,
  val target: Float,
  val display: (Float) -> String,
  val label: String,
)

@Composable
private fun CrexProfileForm(stats: CrexPlayerStats) {
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    stats.recentForm.forEach { v ->
      val good = (firstNumber(v) >= 30 && stats.role != PlayerRoleKind.BOWLER) ||
        (stats.role == PlayerRoleKind.BOWLER && firstNumber(v) >= 2)
      Box(
        Modifier
          .clip(RoundedCornerShape(6.dp))
          .background(if (good) Color(0xFFE7F7EE) else T.Surface)
          .border(1.dp, if (good) Color(0xFF9FE3BC) else T.Divider, RoundedCornerShape(6.dp))
          .padding(horizontal = 12.dp, vertical = 9.dp),
      ) {
        Text(v, color = if (good) Color(0xFF12824A) else T.Text2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun CrexAboutSection(rows: List<Pair<String, String>>) {
  Card(
    shape = RoundedCornerShape(8.dp),
    colors = CardDefaults.cardColors(containerColor = T.Surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column(Modifier.padding(vertical = 4.dp)) {
      rows.forEachIndexed { i, (label, value) ->
        Row(
          Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(label, color = T.Text3, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(108.dp))
          Text(value, color = Color(0xFF2563EB), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        }
        if (i != rows.lastIndex) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(T.Divider))
      }
    }
  }
}

@Composable
private fun CrexProfileSectionTitle(title: String, trailing: String? = null) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(title, color = T.Text1, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
    if (trailing != null) Text(trailing, color = T.Text3, fontSize = 12.sp, fontWeight = FontWeight.Medium)
  }
}

@Composable
private fun CrexCareerTable(rows: List<CrexCareerRow>, batting: Boolean) {
  val headers = if (batting)
    listOf("", "M", "Inn", "Runs", "HS", "Avg", "SR", "50", "100")
  else
    listOf("", "M", "Inn", "Wkt", "BBI", "Avg", "Econ", "4w", "5w")
  // weights: first column wider
  val weights = listOf(1.7f, 0.8f, 0.9f, 1.1f, 1.2f, 1f, 1f, 0.7f, 0.8f)

  Card(
    shape = RoundedCornerShape(8.dp),
    colors = CardDefaults.cardColors(containerColor = T.Surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column(Modifier.padding(vertical = 4.dp)) {
      // header row
      Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      ) {
        headers.forEachIndexed { i, h ->
          Text(
            h,
            modifier = Modifier.weight(weights[i]),
            color = T.Text3, fontSize = 10.5.sp, fontWeight = FontWeight.Bold,
            textAlign = if (i == 0) TextAlign.Start else TextAlign.Center,
          )
        }
      }
      Box(Modifier.fillMaxWidth().height(1.dp).background(T.Divider))

      val cellsByRow = rows.map { r ->
        listOf(
          r.format, r.matches.toString(), r.innings.toString(), r.runsOrWickets.toString(),
          r.best, r.avg, r.rate, r.milestoneA.toString(), r.milestoneB.toString(),
        )
      }
      // Career-best per column among single seasons (exclude the Overall summary row).
      val seasonIdx = rows.indices.filter { rows[it].format != "Overall" }
      val colBest = (1..8).associateWith { col ->
        seasonIdx.mapNotNull { cellsByRow[it][col].let { v -> Regex("[0-9.]+").find(v)?.value?.toFloatOrNull() } }
          .maxOrNull() ?: -1f
      }

      rows.forEachIndexed { idx, r ->
        val cells = cellsByRow[idx]
        val isOverall = r.format == "Overall"
        Row(
          Modifier
            .fillMaxWidth()
            .background(if (isOverall) Color(0xFFEFF3FF) else Color.Transparent)
            .padding(end = 12.dp, top = 11.dp, bottom = 11.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Left accent strip on the Overall row.
          Box(
            Modifier
              .width(3.dp)
              .height(16.dp)
              .clip(RoundedCornerShape(2.dp))
              .background(if (isOverall) Color(0xFF2563EB) else Color.Transparent)
          )
          Spacer(Modifier.width(9.dp))
          cells.forEachIndexed { i, c ->
            val v = Regex("[0-9.]+").find(c)?.value?.toFloatOrNull()
            val isBest = !isOverall && i in 1..8 && v != null && v >= 0f && v == colBest[i] && (colBest[i] ?: 0f) > 0f &&
              seasonIdx.size > 1
            Text(
              c,
              modifier = Modifier.weight(weights[i]),
              color = when {
                i == 0 -> T.Text2
                isBest -> Color(0xFF2563EB)
                isOverall -> T.Text1
                else -> T.Text2
              },
              fontSize = if (i == 0) 11.5.sp else 12.sp,
              fontWeight = if (isOverall || i == 0 || isBest) FontWeight.Bold else FontWeight.Medium,
              textAlign = if (i == 0) TextAlign.Start else TextAlign.Center,
            )
          }
        }
        if (idx != rows.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(T.Divider))
      }
    }
  }
}

@Composable
private fun StatRing(percent: Int, color: Color, modifier: Modifier = Modifier) {
  var play by remember { mutableStateOf(false) }
  LaunchedEffect(percent) { play = true }
  val sweep by animateFloatAsState(
    targetValue = if (play) percent / 100f else 0f,
    animationSpec = tween(850),
    label = "ring",
  )
  Box(modifier, contentAlignment = Alignment.Center) {
    Canvas(Modifier.matchParentSize()) {
      val sw = 4.dp.toPx()
      drawArc(color.copy(alpha = 0.16f), -90f, 360f, false, style = Stroke(width = sw, cap = StrokeCap.Round))
      drawArc(color, -90f, 360f * sweep, false, style = Stroke(width = sw, cap = StrokeCap.Round))
    }
    Text("$percent%", color = color, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
  }
}

// Crisp, baseline-stable trend arrow drawn as a triangle — replaces the unicode ▲/▼
// glyphs, which render off-baseline and at inconsistent sizes across fonts.
@Composable
private fun TrendTriangle(up: Boolean, color: Color, size: androidx.compose.ui.unit.Dp) {
  Canvas(Modifier.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val path = androidx.compose.ui.graphics.Path().apply {
      if (up) {
        moveTo(w / 2f, 0f); lineTo(w, h); lineTo(0f, h)
      } else {
        moveTo(0f, 0f); lineTo(w, 0f); lineTo(w / 2f, h)
      }
      close()
    }
    drawPath(path, color)
  }
}

@Composable
private fun CrexHighlights(items: List<ProfileHighlight>) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    items.chunked(2).forEach { rowItems ->
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        rowItems.forEach { h ->
          Row(
            modifier = Modifier
              .weight(1f)
              .shadow(5.dp, RoundedCornerShape(8.dp), ambientColor = Color(0x0D000000), spotColor = Color(0x14000000))
              .clip(RoundedCornerShape(8.dp))
              .background(T.Surface)
              .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val isWinRate = h.label == "Win rate"
            if (isWinRate) {
              StatRing(percent = firstNumber(h.value), color = h.tint, modifier = Modifier.size(40.dp))
              Spacer(Modifier.width(10.dp))
              Column {
                Text("Win rate", color = T.Text1, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp)
                Text("Across seasons", color = T.Text3, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
              }
            } else {
              Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(6.dp)).background(h.tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
              ) { Icon(h.icon, null, tint = h.tint, modifier = Modifier.size(20.dp)) }
              Spacer(Modifier.width(10.dp))
              Column {
                Text(h.value, color = T.Text1, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp,
                  style = TextStyle(fontFeatureSettings = "tnum"))
                Text(h.label, color = T.Text3, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
              }
            }
          }
        }
        if (rowItems.size == 1) Spacer(Modifier.weight(1f))
      }
    }
  }
}

@Composable
private fun CrexProfileSparkline(stats: CrexPlayerStats) {
  val values = stats.recentForm.map { firstNumber(it).toFloat() }
  if (values.size < 2) return
  val maxV = values.max().coerceAtLeast(1f)
  val minV = values.min()
  val up = values.last() >= values.first()
  val lineColor = if (up) Color(0xFF12824A) else Color(0xFFE8315A)

  // Draw-in reveal: the curve sweeps left→right once on entry.
  var play by remember { mutableStateOf(false) }
  LaunchedEffect(stats) { play = true }
  val reveal by animateFloatAsState(
    targetValue = if (play) 1f else 0f,
    animationSpec = tween(durationMillis = 720),
    label = "spark",
  )

  Card(
    shape = RoundedCornerShape(8.dp),
    colors = CardDefaults.cardColors(containerColor = T.Surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Row(
      Modifier.fillMaxWidth().padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Canvas(
        Modifier
          .weight(1f)
          .height(52.dp)
      ) {
        val n = values.size
        val stepX = if (n > 1) size.width / (n - 1) else size.width
        val range = (maxV - minV).coerceAtLeast(1f)
        val pad = 7f
        fun pt(i: Int): Offset {
          val x = stepX * i
          val norm = (values[i] - minV) / range
          val y = size.height - pad - norm * (size.height - pad * 2)
          return Offset(x, y)
        }

        // Catmull-Rom → cubic bézier for a smooth, organic curve instead of hard kinks.
        val line = androidx.compose.ui.graphics.Path().apply {
          moveTo(pt(0).x, pt(0).y)
          for (i in 0 until n - 1) {
            val p0 = pt((i - 1).coerceAtLeast(0))
            val p1 = pt(i)
            val p2 = pt(i + 1)
            val p3 = pt((i + 2).coerceAtMost(n - 1))
            val c1 = Offset(p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f)
            val c2 = Offset(p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f)
            cubicTo(c1.x, c1.y, c2.x, c2.y, p2.x, p2.y)
          }
        }
        // Area fill: the curve closed down to the baseline, washed with a fading gradient.
        val area = androidx.compose.ui.graphics.Path().apply {
          addPath(line)
          lineTo(pt(n - 1).x, size.height)
          lineTo(pt(0).x, size.height)
          close()
        }

        clipRect(right = size.width * reveal.coerceIn(0.0001f, 1f)) {
          drawPath(
            area,
            brush = Brush.verticalGradient(
              colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.0f)),
              startY = 0f, endY = size.height,
            ),
          )
          drawPath(
            line,
            color = lineColor,
            style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
          )
          for (i in 0 until n) {
            val p = pt(i)
            val last = i == n - 1
            drawCircle(if (last) lineColor else lineColor.copy(alpha = 0.5f), radius = if (last) 6f else 3.5f, center = p)
            if (last) drawCircle(Color.White, radius = 2.5f, center = p)
          }
        }
      }
      Spacer(Modifier.width(14.dp))
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        TrendTriangle(up = up, color = lineColor, size = 11.dp)
        Spacer(Modifier.height(3.dp))
        Text(if (up) "Rising" else "Dipping", color = T.Text3, fontSize = 10.sp, fontWeight = FontWeight.Medium)
      }
    }
  }
}

@Composable
private fun CrexMatchesTab(stats: CrexPlayerStats) {
  Column {
    CrexProfileSectionTitle("Recent matches", "${stats.recentMatches.size} games")
    Spacer(Modifier.height(10.dp))
    stats.recentMatches.forEachIndexed { i, m ->
      Row(
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(8.dp))
          .background(T.Surface)
          .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          Modifier.width(4.dp).height(38.dp).clip(RoundedCornerShape(2.dp))
            .background(if (m.won) Color(0xFF12824A) else Color(0xFFE8315A))
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text("vs ${m.opponent}", color = T.Text1, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (m.mom) {
              Spacer(Modifier.width(6.dp))
              Box(
                Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFFFFF3D6)).padding(horizontal = 6.dp, vertical = 1.dp),
              ) { Text("⭐ MoM", color = Color(0xFFB8860B), fontSize = 9.5.sp, fontWeight = FontWeight.Bold) }
            }
          }
          Text(m.meta, color = T.Text3, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
        }
        Column(horizontalAlignment = Alignment.End) {
          Text(m.playerLine, color = T.Text1, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
          Text(if (m.won) "Won" else "Lost", color = if (m.won) Color(0xFF12824A) else Color(0xFFE8315A),
            fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
        }
      }
      if (i != stats.recentMatches.lastIndex) Spacer(Modifier.height(8.dp))
    }
  }
}

@Composable
private fun CrexNewsTab() {
  Column(
    Modifier.fillMaxWidth().padding(vertical = 48.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      Modifier.size(64.dp).clip(CircleShape).background(T.Surface),
      contentAlignment = Alignment.Center,
    ) { Text("📰", fontSize = 28.sp) }
    Spacer(Modifier.height(14.dp))
    Text("No news yet", color = T.Text1, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(4.dp))
    Text("Match reports and milestones will appear here.", color = T.Text3, fontSize = 12.5.sp, textAlign = TextAlign.Center)
  }
}

@Composable
private fun ProfileShimmer() {
  val transition = rememberInfiniteTransition(label = "shimmer")
  val x by transition.animateFloat(
    initialValue = -300f,
    targetValue = 1100f,
    animationSpec = infiniteRepeatable(animation = tween(1100), repeatMode = RepeatMode.Restart),
    label = "shimmerX",
  )
  val brush = Brush.linearGradient(
    colors = listOf(Color(0xFFE6E8EE), Color(0xFFF3F4F8), Color(0xFFE6E8EE)),
    start = Offset(x, 0f),
    end = Offset(x + 300f, 0f),
  )

  @Composable
  fun bar(height: androidx.compose.ui.unit.Dp, widthFraction: Float = 1f, radius: Int = 12) {
    Box(
      Modifier
        .fillMaxWidth(widthFraction)
        .height(height)
        .clip(RoundedCornerShape(radius.dp))
        .background(brush)
    )
  }

  Column(Modifier.fillMaxSize().padding(16.dp)) {
    bar(120.dp, radius = 20)        // hero
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      repeat(4) { Box(Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(8.dp)).background(brush)) }
    }
    Spacer(Modifier.height(20.dp))
    bar(16.dp, 0.4f, 8)
    Spacer(Modifier.height(12.dp))
    repeat(5) {
      bar(46.dp, radius = 12)
      Spacer(Modifier.height(10.dp))
    }
  }
}

/** Finished results within this many km count as "Near you" on the Finished tab. */
private const val FINISHED_NEAR_KM = 25.0

@Composable
private fun CrexLeagueTitle(title: String, trailing: String? = null) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      // Bond to the sport-filter chips directly above; the old 10dp top plus the chip row's
      // own bottom padding left a dead gap here (flagged in review).
      .padding(top = 0.dp, bottom = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .size(8.dp)
        .clip(CircleShape)
        .background(Color(0xFF2563EB))
    )
    Spacer(modifier = Modifier.width(9.dp))
    Text(
      text = title,
      color = Color(0xFF0F172A),
      fontSize = 15.sp,
      fontWeight = FontWeight.ExtraBold,
      letterSpacing = (-0.4).sp,
      modifier = Modifier.weight(1f),
    )
    // This used to be a blue "See all" that went nowhere — every list here is already the
    // whole list. A plain count is the true thing to put in that corner.
    if (trailing != null) {
      Text(
        text = trailing,
        color = HaraanColors.TextMuted,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

/**
 * One row in the Scheduled tab: a match the creator hasn't started yet, laid out as a
 * fixture — the two sides face each other across the kick-off, which is the one thing
 * this list exists to answer. The whole card opens the match; Start is the only
 * action, and it lands with the heavier COMMIT haptic because it flips the match live.
 */
@Composable
private fun ScheduledMatchCard(
  match: com.haraan.app.data.ScheduledMatch,
  onStart: () -> Unit,
  onOpen: () -> Unit,
  /** Open (or make) the team chat with everyone accepted into this match. */
  onTeamChat: (() -> Unit)? = null,
) {
  // Re-read the clock every 30s so "In 12 min" counts down and a missed kick-off turns
  // into "Was due" on its own, without a refresh. Play-now matches have no clock.
  var now by remember { mutableStateOf(System.currentTimeMillis()) }
  LaunchedEffect(match.scheduledAtIso) {
    if (!match.scheduledAtIso.isNullOrBlank()) {
      while (true) {
        delay(30_000)
        now = System.currentTimeMillis()
      }
    }
  }
  val kickoff = remember(match.scheduledAtIso, now / 60_000) { kickoffFor(match.scheduledAtIso, now) }
  val place = listOf(match.venue, match.locality)
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .distinct()
    .joinToString(", ")
  val shape = RoundedCornerShape(10.dp)

  Column(
    modifier = Modifier
      // pressable first so the shadow and the fill sink together under the thumb.
      .pressable(onClick = onOpen)
      .fillMaxWidth()
      .shadow(8.dp, shape, ambientColor = Color(0x0A0F172A), spotColor = Color(0x241D4ED8))
      .clip(shape)
      .background(Color.White),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 13.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      SportBadge(match.sport)
      Spacer(Modifier.weight(1f))
      if (match.isPrivate) {
        Icon(Icons.Default.Lock, null, tint = HaraanColors.TextMuted, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(4.dp))
        Text("Private", color = HaraanColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp),
      verticalAlignment = Alignment.Top,
    ) {
      ScheduledSide(match.teamA.ifBlank { "Team A" }, match.teamAEmblem, HaraanColors.EventsBlue, match.squadA.size, Modifier.weight(1f))
      KickoffBlock(kickoff, Modifier.widthIn(min = 96.dp).padding(top = 9.dp))
      ScheduledSide(match.teamB.ifBlank { "Team B" }, match.teamBEmblem, Color(0xFFF59E0B), match.squadB.size, Modifier.weight(1f))
    }

    Box(
      Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp)
        .height(1.dp)
        .background(Color(0xFFF1F5F9)),
    )
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (place.isNotEmpty()) {
        Icon(Icons.Default.Place, null, tint = HaraanColors.TextMuted, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(
          place,
          color = HaraanColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium,
          maxLines = 1, overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
      } else {
        Spacer(Modifier.weight(1f))
      }
      if (onTeamChat != null) {
        // The team chat sits beside Start: "who's bringing the stumps" happens before kick-off.
        Box(
          Modifier
            .pressable(onClick = onTeamChat)
            .size(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(HaraanColors.EventsBlue.copy(alpha = 0.10f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(Icons.Default.Forum, "Team chat", tint = HaraanColors.EventsBlue, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(8.dp))
      }
      ScheduledStartButton(onStart)
    }
  }
}

/** One side of the fixture: crest, name, and how many players it actually has. */
@Composable
private fun ScheduledSide(name: String, emblem: String, accent: Color, squadSize: Int, modifier: Modifier) {
  Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    ScheduledCrest(emblem, accent, name, size = 46.dp)
    Spacer(Modifier.height(8.dp))
    Text(
      name,
      color = HaraanColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold,
      letterSpacing = (-0.2).sp, textAlign = TextAlign.Center,
      maxLines = 1, overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 4.dp),
    )
    Spacer(Modifier.height(2.dp))
    Text(
      when (squadSize) {
        0 -> "No squad yet"
        1 -> "1 player"
        else -> "$squadSize players"
      },
      color = HaraanColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium,
    )
  }
}

private enum class KickoffState { READY, SOON, LATER, DUE }

/** What the centre of a scheduled card says: a small status line over one big value. */
private data class Kickoff(val eyebrow: String, val value: String, val state: KickoffState)

private fun kickoffFor(iso: String?, now: Long): Kickoff {
  // Play-now match whose toss was skipped: no time to show, it's simply ready.
  if (iso.isNullOrBlank()) return Kickoff("Ready", "vs", KickoffState.READY)
  val at = listOf("yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX")
    .firstNotNullOfOrNull { pattern ->
      runCatching { java.text.SimpleDateFormat(pattern, java.util.Locale.US).parse(iso)?.time }.getOrNull()
    }
    ?: return Kickoff("Scheduled", "vs", KickoffState.LATER)
  val time = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(at))
  val minutes = (at - now) / 60_000
  return when {
    at < now -> {
      val day = kickoffDay(at, now)
      Kickoff(if (day == "Today") "Was due" else "Was due · $day", time, KickoffState.DUE)
    }
    minutes < 1 -> Kickoff("Starting now", time, KickoffState.SOON)
    minutes < 60 -> Kickoff("In $minutes min", time, KickoffState.SOON)
    else -> Kickoff(kickoffDay(at, now), time, KickoffState.LATER)
  }
}

/** Today / Tomorrow / Yesterday, the weekday inside a week, else "4 Oct". */
private fun kickoffDay(at: Long, now: Long): String {
  fun midnight(ms: Long) = java.util.Calendar.getInstance().apply {
    timeInMillis = ms
    set(java.util.Calendar.HOUR_OF_DAY, 0)
    set(java.util.Calendar.MINUTE, 0)
    set(java.util.Calendar.SECOND, 0)
    set(java.util.Calendar.MILLISECOND, 0)
  }.timeInMillis
  // Rounded, not truncated: a DST shift makes a calendar day 23 or 25 hours long.
  val days = Math.round((midnight(at) - midnight(now)) / 86_400_000.0)
  val date = java.util.Date(at)
  return when (days) {
    0L -> "Today"
    1L -> "Tomorrow"
    -1L -> "Yesterday"
    in 2L..6L -> java.text.SimpleDateFormat("EEEE", java.util.Locale.getDefault()).format(date)
    else -> java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(date)
  }
}

@Composable
private fun KickoffBlock(kickoff: Kickoff, modifier: Modifier) {
  val tint = when (kickoff.state) {
    KickoffState.READY -> HaraanColors.Success
    KickoffState.SOON -> HaraanColors.EventsBlue
    KickoffState.DUE -> Color(0xFFD97706)
    KickoffState.LATER -> HaraanColors.TextMuted
  }
  val isVs = kickoff.value == "vs"
  Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      // A dot only when the status asks for attention; "Tomorrow" is just a fact.
      if (kickoff.state != KickoffState.LATER) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(tint))
        Spacer(Modifier.width(5.dp))
      }
      Text(
        kickoff.eyebrow.uppercase(),
        color = tint, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.8.sp, maxLines = 1,
      )
    }
    Spacer(Modifier.height(5.dp))
    Text(
      kickoff.value,
      color = if (isVs) HaraanColors.TextMuted else HaraanColors.TextPrimary,
      fontSize = if (isVs) 16.sp else 19.sp,
      fontWeight = FontWeight.Black,
      letterSpacing = (-0.5).sp,
      maxLines = 1,
    )
  }
}

/** Start is an action, so it wears the app's one action colour, with a real lift. */
@Composable
private fun ScheduledStartButton(onStart: () -> Unit) {
  val blue = HaraanColors.EventsBlue
  val shape = RoundedCornerShape(8.dp)
  Row(
    modifier = Modifier
      .pressable(haptic = com.haraan.app.ui.Feel.COMMIT, onClick = onStart)
      .height(40.dp)
      .shadow(6.dp, shape, ambientColor = blue.copy(alpha = 0.20f), spotColor = blue.copy(alpha = 0.45f))
      .clip(shape)
      .background(blue)
      .padding(horizontal = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(4.dp))
    Text("Start", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
  }
}

/**
 * The Scheduled tab with nothing on it. Says what goes here and hands over the one
 * action that fills it, instead of a grey sentence telling you to go find Create.
 */
@Composable
private fun ScheduledEmpty(onCreate: () -> Unit) {
  val blue = HaraanColors.EventsBlue
  Column(
    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      Modifier.size(56.dp).clip(CircleShape).background(blue.copy(alpha = 0.08f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(Icons.Default.Event, null, tint = blue, modifier = Modifier.size(26.dp))
    }
    Spacer(Modifier.height(14.dp))
    Text("Nothing scheduled yet", color = HaraanColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    Spacer(Modifier.height(4.dp))
    Text(
      "Create a match and pick Schedule. It waits here until you start it.",
      color = HaraanColors.TextMuted, fontSize = 12.5.sp, textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(18.dp))
    Row(
      modifier = Modifier
        .pressable(onClick = onCreate)
        .height(42.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(blue)
        .padding(horizontal = 18.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(6.dp))
      Text("Create match", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
    }
  }
}

/** A team crest framed in a soft white ring — reads as a real badge, not a flat dot. */
@Composable
private fun ScheduledCrest(emblem: String, accent: Color, name: String, size: androidx.compose.ui.unit.Dp = 34.dp) {
  val res = emblem.takeIf { it.isNotBlank() }?.let { com.haraan.app.ui.matches.create.emblemDrawableFor(it) }
  Box(
    modifier = Modifier
      .size(size)
      .shadow(3.dp, CircleShape)
      .clip(CircleShape)
      .background(Color.White)
      .border(1.dp, Color(0x14000000), CircleShape)
      .padding(2.dp),
    contentAlignment = Alignment.Center,
  ) {
    if (res != null) {
      androidx.compose.foundation.Image(
        painter = painterResource(res),
        contentDescription = name,
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        modifier = Modifier.fillMaxSize().clip(CircleShape),
      )
    } else {
      Box(
        modifier = Modifier.fillMaxSize().clip(CircleShape).background(accent),
        contentAlignment = Alignment.Center,
      ) {
        Text(name.take(1).uppercase().ifBlank { "?" }, color = Color.White, fontSize = (size.value / 2.6f).sp, fontWeight = FontWeight.Black)
      }
    }
  }
}

/** A small pill chip (icon + label) for meta like "3 spots left" / "0.5 km". */
@Composable
private fun MetaPill(text: String, color: Color, bg: Color, icon: ImageVector? = null) {
  Row(
    Modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 8.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (icon != null) {
      Icon(icon, null, tint = color, modifier = Modifier.size(12.dp))
      Spacer(Modifier.width(4.dp))
    }
    Text(text, color = color, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
  }
}

/** Mine / Open-near-me segmented toggle for the Scheduled tab; badges pending requests. */
@Composable
private fun ScheduledSubToggle(selected: Int, requestCount: Int, onSelect: (Int) -> Unit) {
  val gap = 3.dp
  BoxWithConstraints(
    Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(8.dp))
      .background(Color(0xFFEDF1F6))
      .padding(3.dp),
  ) {
    // One white pill that SLIDES to the chosen side, rather than two chips that swap
    // paint — the motion is what makes it read as a physical switch.
    val segment = (maxWidth - gap) / 2
    val pillX by animateDpAsState(
      targetValue = if (selected == 0) 0.dp else segment + gap,
      animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
      label = "scheduledSubPill",
    )
    Box(
      Modifier
        .offset(x = pillX)
        .width(segment)
        .height(40.dp)
        .shadow(3.dp, RoundedCornerShape(6.dp))
        .clip(RoundedCornerShape(6.dp))
        .background(Color.White),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
      SubTabChip("Mine", selected == 0, requestCount, Modifier.weight(1f)) { onSelect(0) }
      SubTabChip("Open near me", selected == 1, 0, Modifier.weight(1f)) { onSelect(1) }
    }
  }
}

@Composable
private fun SubTabChip(label: String, selected: Boolean, badge: Int, modifier: Modifier, onClick: () -> Unit) {
  val labelColor by animateColorAsState(
    if (selected) LightAccentBlue else Color(0xFF64748B),
    animationSpec = tween(180),
    label = "subTabLabel",
  )
  Box(
    modifier
      // Re-tapping the side you're on does nothing, so it shouldn't buzz either.
      .pressable(haptic = if (selected) null else com.haraan.app.ui.Feel.SELECT, onClick = onClick)
      .height(40.dp),
    contentAlignment = Alignment.Center,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = labelColor)
      if (badge > 0) {
        Spacer(Modifier.width(6.dp))
        Box(
          Modifier.size(17.dp).clip(CircleShape).background(Color(0xFFEF4444)),
          contentAlignment = Alignment.Center,
        ) { Text("$badge", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black) }
      }
    }
  }
}

/** A pending request from another player to join the viewer's match — accept or decline. */
@Composable
private fun JoinRequestCard(
  request: com.haraan.app.data.IncomingJoinRequest,
  onAccept: () -> Unit,
  onDecline: () -> Unit,
) {
  val blue = HaraanColors.EventsBlue
  Column(
    Modifier
      .fillMaxWidth()
      .shadow(6.dp, RoundedCornerShape(10.dp), spotColor = Color(0x1A1D4ED8))
      .clip(RoundedCornerShape(10.dp))
      .background(Color.White)
      .padding(15.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      // Avatar in a soft blue ring — a real face/monogram, not an empty disc.
      Box(
        Modifier.size(46.dp).clip(CircleShape).background(blue.copy(alpha = 0.12f)).border(1.5.dp, blue.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        if (request.playerAvatar.isNotBlank()) {
          AsyncImage(
            model = com.haraan.app.data.ApiConfig.mediaUrl(request.playerAvatar),
            contentDescription = request.playerName,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clip(CircleShape),
          )
        } else {
          Text(request.playerName.take(1).uppercase().ifBlank { "?" }, color = blue, fontSize = 18.sp, fontWeight = FontWeight.Black)
        }
      }
      Spacer(Modifier.width(12.dp))
      Column(Modifier.weight(1f)) {
        Text(request.playerName, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = HaraanColors.TextPrimary, letterSpacing = (-0.3).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Filled.Groups, null, tint = HaraanColors.TextMuted, modifier = Modifier.size(13.dp))
          Spacer(Modifier.width(4.dp))
          Text(
            "wants to join · ${request.matchTitle}",
            fontSize = 12.sp, color = HaraanColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
    if (request.message.isNotBlank()) {
      Spacer(Modifier.height(11.dp))
      // Message in a tinted bubble so it reads as the player's words, not filler text.
      Text(
        "“${request.message}”",
        fontSize = 13.sp, color = HaraanColors.TextSecondary, fontWeight = FontWeight.Medium,
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(8.dp))
          .background(Color(0xFFF3F5F9))
          .padding(horizontal = 12.dp, vertical = 10.dp),
      )
    }
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Box(
        Modifier.weight(1f).pressable(onClick = onDecline).clip(RoundedCornerShape(8.dp)).background(Color(0xFFF3F5F9)).padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
      ) { Text("Decline", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = HaraanColors.TextSecondary) }
      Row(
        Modifier.weight(1f).pressable(onClick = onAccept).clip(RoundedCornerShape(8.dp)).background(HaraanColors.EventsBlue).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(5.dp))
        Text("Accept", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
      }
    }
  }
}

/** A nearby open match looking for players — request to join, or manage your request. */
@Composable
private fun OpenMatchCard(
  match: com.haraan.app.data.OpenMatch,
  onOpen: () -> Unit,
  onRequest: () -> Unit,
  onCancel: () -> Unit,
) {
  val blue = HaraanColors.EventsBlue
  val green = HaraanColors.Success
  Column(
    Modifier
      .fillMaxWidth()
      .shadow(6.dp, RoundedCornerShape(10.dp), spotColor = Color(0x141D4ED8))
      .clip(RoundedCornerShape(10.dp))
      .background(Color.White)
      .clickable(onClick = onOpen)
      .padding(15.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      ScheduledCrest(match.team1Emblem, blue, match.team1)
      Spacer(Modifier.width(9.dp))
      Text(match.team1.ifBlank { "Team A" }, color = HaraanColors.TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
      Text("vs", color = HaraanColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
      Text(match.team2.ifBlank { "Team B" }, color = HaraanColors.TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
      Spacer(Modifier.width(9.dp))
      ScheduledCrest(match.team2Emblem, Color(0xFFF59E0B), match.team2)
    }
    // When it kicks off. A match with no time is a "play now" one, and says so rather than
    // showing a blank line or a made-up date.
    val kickOff = remember(match.scheduledAtIso) {
      val iso = match.scheduledAtIso
      if (iso.isNullOrBlank()) "Starting soon"
      else runCatching {
        val parsed = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", java.util.Locale.US).parse(iso)
        java.text.SimpleDateFormat("EEE, d MMM · h:mm a", java.util.Locale.getDefault()).format(parsed!!)
      }.getOrDefault("Scheduled")
    }
    Spacer(Modifier.height(11.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(Icons.Default.Event, null, tint = blue, modifier = Modifier.size(15.dp))
      Spacer(Modifier.width(7.dp))
      Text(
        kickOff,
        color = HaraanColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
      )
    }
    // Where. Venue and area are separate fields and either can be blank, so they are
    // joined only when both are actually there.
    val place = listOf(match.venue, match.locality)
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .distinct()
      .joinToString(" · ")
    if (place.isNotEmpty()) {
      Spacer(Modifier.height(7.dp))
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Place, null, tint = HaraanColors.TextMuted, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(7.dp))
        Text(
          place,
          color = HaraanColors.TextSecondary, fontSize = 12.5.sp,
          maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
      }
    }
    Spacer(Modifier.height(13.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
      SportBadge(match.sport)
      Spacer(Modifier.width(8.dp))
      MetaPill(
        "${match.slotsNeeded} " + if (match.slotsNeeded == 1) "spot left" else "spots left",
        color = green, bg = green.copy(alpha = 0.12f), icon = Icons.Filled.Groups,
      )
      match.distanceKm?.let {
        Spacer(Modifier.width(8.dp))
        MetaPill("$it km", color = HaraanColors.TextSecondary, bg = Color(0xFFF1F3F7), icon = Icons.Filled.Place)
      }
    }
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Spacer(Modifier.weight(1f))
      when (match.myStatus) {
        "pending" -> Box(
          Modifier.pressable(onClick = onCancel).clip(RoundedCornerShape(8.dp)).border(1.dp, HaraanColors.BorderLight, RoundedCornerShape(8.dp)).padding(horizontal = 14.dp, vertical = 9.dp),
        ) { Text("Requested · Cancel", color = HaraanColors.TextSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold) }
        "accepted" -> Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Filled.Check, null, tint = green, modifier = Modifier.size(15.dp))
          Spacer(Modifier.width(4.dp))
          Text("You're in", color = green, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        "declined" -> Text("Not accepted", color = HaraanColors.TextMuted, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        else -> Row(
          Modifier.pressable(onClick = onRequest).clip(RoundedCornerShape(8.dp)).background(blue).padding(horizontal = 15.dp, vertical = 9.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Filled.PersonAddAlt1, null, tint = Color.White, modifier = Modifier.size(15.dp))
          Spacer(Modifier.width(5.dp))
          Text("Request to join", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

/**
 * The Live / Finished tabs with nothing on them, drawn — same piece as the website's
 * `site/partials/actionboard-empty.blade.php`. A grey sentence on a blank page read as a
 * broken screen. Every line here is a fact or a door: the next real fixture (opens
 * Scheduled), where results are, how to start a match. Nothing invented to fill space.
 */
@Composable
private fun BoardEmpty(
  title: String,
  finished: Boolean,
  nextLabel: String? = null,
  onNext: (() -> Unit)? = null,
  onCreate: () -> Unit,
  altLabel: String? = null,
  onAlt: (() -> Unit)? = null,
) {
  val blue = HaraanColors.EventsBlue
  Column(
    Modifier
      .fillMaxWidth()
      .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp)
      .shadow(10.dp, RoundedCornerShape(12.dp), ambientColor = Color(0x220F172A), spotColor = Color(0x330F172A))
      .clip(RoundedCornerShape(12.dp))
      .background(Color.White)
      .border(1.dp, Color(0xFFE6ECF4), RoundedCornerShape(12.dp))
      .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 18.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    BoardEmptyArt(finished = finished)
    Spacer(Modifier.height(14.dp))
    Text(
      title, color = HaraanColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
      letterSpacing = (-0.2).sp, textAlign = TextAlign.Center,
    )
    if (nextLabel != null && onNext != null) {
      Spacer(Modifier.height(12.dp))
      Row(
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(8.dp))
          .background(Color(0xFFF5F8FF))
          .border(1.dp, Color(0xFFDCE6F8), RoundedCornerShape(8.dp))
          .pressable(onClick = onNext)
          .padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("NEXT UP", color = blue, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
        Spacer(Modifier.width(8.dp))
        Text(
          nextLabel, color = HaraanColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold,
          maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Icon(Icons.Default.ChevronRight, null, tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
      }
    } else {
      Spacer(Modifier.height(4.dp))
      Text(
        if (finished) "Scorecards land here the moment a match near you ends."
        else "When a match near you starts, its score lands here ball by ball.",
        color = HaraanColors.TextMuted, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 12.dp),
      )
    }
    Spacer(Modifier.height(16.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      // The one action: blue, a white "+" seated in it; a press sinks it 2px and the
      // shadow under it closes.
      val press = remember { MutableInteractionSource() }
      val down by press.collectIsPressedAsState()
      val sink by animateDpAsState(if (down) 2.dp else 0.dp, tween(80), label = "createSink")
      Row(
        Modifier
          .offset(y = sink)
          .shadow(if (down) 1.dp else 6.dp, RoundedCornerShape(10.dp), spotColor = blue)
          .clip(RoundedCornerShape(10.dp))
          .background(blue)
          .clickable(interactionSource = press, indication = null, onClick = onCreate)
          .height(42.dp)
          .padding(start = 6.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
          Icon(Icons.Default.Add, null, tint = blue, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text("Create a match", color = Color.White, fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { 14.dp.toSp() }, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
      }
      if (altLabel != null && onAlt != null) {
        Text(
          altLabel, color = Color(0xFF1E40AF), fontWeight = FontWeight.Bold,
          // One line, sized in dp: on a narrow phone with a bigger system font "Recent
          // results" broke in two (or ran off the card) beside the button.
          fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { 13.5.dp.toSp() },
          maxLines = 1, softWrap = false,
          modifier = Modifier.clip(RoundedCornerShape(6.dp)).pressable(onClick = onAlt).padding(horizontal = 4.dp, vertical = 8.dp),
        )
      }
    }
  }
}

/**
 * The drawing, in a 280×150 design space scaled to the card. Live: a ground waiting —
 * scoreboard on dashes, floodlights off, stumps up, the ball settling by the crease.
 * Finished: the scorebook open on a blank page, pencil down. Quiet motion only (the
 * dashes wait, the ball rocks); the system's animator scale switches it off.
 */
@Composable
private fun BoardEmptyArt(finished: Boolean) {
  val t = rememberInfiniteTransition(label = "boardEmpty")
  val wait by t.animateFloat(1f, 0.35f, infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "wait")
  val rock by t.animateFloat(-5f, 12f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "rock")
  val bob by t.animateFloat(0f, -2f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")

  Canvas(
    Modifier
      .fillMaxWidth()
      .widthIn(max = 360.dp)
      .aspectRatio(280f / 150f)
      .clip(RoundedCornerShape(10.dp)),
  ) {
    val s = size.width / 280f
    fun o(x: Float, y: Float) = Offset(x * s, y * s)
    fun sz(w: Float, h: Float) = Size(w * s, h * s)
    fun line(c: Color, x1: Float, y1: Float, x2: Float, y2: Float, w: Float, a: Float = 1f) =
      drawLine(c, o(x1, y1), o(x2, y2), w * s, StrokeCap.Round, alpha = a)
    fun path(vararg pts: Float) = androidx.compose.ui.graphics.Path().apply {
      moveTo(pts[0] * s, pts[1] * s)
      var i = 2
      while (i < pts.size) { lineTo(pts[i] * s, pts[i + 1] * s); i += 2 }
      close()
    }

    drawRect(Color(0xFFEEF3FA))

    if (!finished) {
      // Floodlight masts, lamps off.
      val mast = Color(0xFFC5D0DF)
      line(mast, 30f, 104f, 30f, 30f, 3f); line(mast, 250f, 104f, 250f, 30f, 3f)
      for (x in listOf(18f, 238f)) {
        drawRoundRect(Color(0xFFDCE4EF), o(x, 18f), sz(24f, 15f), CornerRadius(3 * s))
        drawRoundRect(mast, o(x, 18f), sz(24f, 15f), CornerRadius(3 * s), style = Stroke(1.5f * s))
        line(mast, x + 6, 22.5f, x + 18, 22.5f, 1.5f); line(mast, x + 6, 28.5f, x + 18, 28.5f, 1.5f)
      }
      // Outfield.
      drawOval(Color(0xFFDDEBDF), o(8f, 84f), sz(264f, 68f))
      // Scoreboard.
      line(Color(0xFF94A3B8), 110f, 72f, 110f, 92f, 3f); line(Color(0xFF94A3B8), 170f, 72f, 170f, 92f, 3f)
      drawRoundRect(Color(0xFF0F172A), o(92f, 26f), sz(96f, 48f), CornerRadius(7 * s))
      drawRoundRect(Color(0xFF1E293B), o(98f, 32f), sz(34f, 9f), CornerRadius(4.5f * s))
      drawCircle(Color(0xFF475569), 2.4f * s, o(105f, 36.5f))
      drawRoundRect(Color(0xFF334155), o(111f, 34.5f), sz(16f, 4f), CornerRadius(2 * s))
      drawRoundRect(Color(0xFF334155), o(160f, 34.5f), sz(20f, 4f), CornerRadius(2 * s))
      val amber = Color(0xFFFBBF24)
      line(amber, 124f, 58f, 132f, 58f, 3.2f, wait); line(amber, 136f, 63f, 144f, 51f, 2.6f, wait); line(amber, 148f, 58f, 156f, 58f, 3.2f, wait)
      // Pitch, creases, stumps.
      drawPath(path(118f, 96f, 162f, 96f, 171f, 130f, 109f, 130f), Color(0xFFE9DCC0))
      line(Color.White, 115f, 102f, 165f, 102f, 1.6f, 0.9f); line(Color.White, 108f, 124f, 172f, 124f, 1.6f, 0.9f)
      val wood = Color(0xFF8B6B3E)
      for (x in listOf(136f, 140f, 144f)) line(wood, x, 92f, x, 100f, 1.8f)
      line(wood, 135f, 92f, 145f, 92f, 1.4f)
      for (x in listOf(134.5f, 140f, 145.5f)) line(wood, x, 117f, x, 127f, 2.2f)
      line(wood, 133.5f, 117f, 146.5f, 117f, 1.6f)
      // The ball, settling.
      drawOval(Color(0xFF0F172A), o(159f, 129.9f), sz(12f, 3.2f), alpha = 0.14f)
      rotate(rock, pivot = o(165f, 131f)) {
        drawCircle(Color(0xFFDC2626), 5.2f * s, o(165f, 126f))
        line(Color(0xFFFCA5A5), 162f, 122.8f, 163.8f, 129f, 0.9f)
        line(Color(0xFFFCA5A5), 165f, 121.3f, 166.8f, 127.6f, 0.9f)
      }
    } else {
      // The scorebook, open on a blank page.
      drawOval(Color(0xFF0F172A), o(48f, 125f), sz(184f, 14f), alpha = 0.08f)
      val left = androidx.compose.ui.graphics.Path().apply {
        moveTo(52 * s, 34 * s); cubicTo(82 * s, 28 * s, 112 * s, 30 * s, 140 * s, 42 * s)
        lineTo(140 * s, 130 * s); cubicTo(112 * s, 118 * s, 82 * s, 116 * s, 52 * s, 122 * s); close()
      }
      val right = androidx.compose.ui.graphics.Path().apply {
        moveTo(228 * s, 34 * s); cubicTo(198 * s, 28 * s, 168 * s, 30 * s, 140 * s, 42 * s)
        lineTo(140 * s, 130 * s); cubicTo(168 * s, 118 * s, 198 * s, 116 * s, 228 * s, 122 * s); close()
      }
      for (p in listOf(left, right)) {
        drawPath(p, Color.White)
        drawPath(p, Color(0xFFD5DEEC), style = Stroke(1.5f * s))
      }
      line(Color(0xFFC5D0DF), 140f, 42f, 140f, 130f, 1.5f)
      val rule = Color(0xFFE2E8F0)
      for (i in 0 until 5) {
        val d = i * 14f
        line(rule, 62f, 52f + d, 128f, 57f + d, 1.2f)
        line(rule, 152f, 57f + d, 218f, 52f + d, 1.2f)
      }
      drawRoundRect(Color(0xFFCBD5E1), o(80f, 44f), sz(30f, 4f), CornerRadius(2 * s))
      val ink = Color(0xFFCBD5E1)
      line(ink, 170f, 80f, 178f, 79f, 3f, wait); line(ink, 182f, 85f, 189f, 73f, 2.4f, wait); line(ink, 193f, 78f, 201f, 77f, 3f, wait)
      // Bookmark ribbon.
      drawPath(path(152f, 36f, 159f, 36f, 159f, 58f, 155.5f, 55f, 152f, 58f), Color(0xFF2563EB))
      // Pencil, resting.
      translate(top = bob * s) {
        rotate(-32f, pivot = o(200f, 112f)) {
          drawRoundRect(Color(0xFFFBBF24), o(166f, 108f), sz(54f, 8f), CornerRadius(1.5f * s))
          drawRoundRect(Color(0xFFF9A8D4), o(216f, 108f), sz(8f, 8f), CornerRadius(1.5f * s))
          drawRect(Color(0xFF94A3B8), o(212f, 108f), sz(4f, 8f))
          drawPath(path(166f, 108f, 157f, 112f, 166f, 116f), Color(0xFFF5D7A1))
          drawPath(path(159.5f, 110.9f, 157f, 112f, 159.5f, 113.1f), Color(0xFF334155))
        }
      }
    }
  }
}

/** Honest empty state for an ActionBoard tab/sport that has no real data yet. */
@Composable
private fun CrexTabEmpty(message: String) {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 40.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(message, color = Color(0xFF94A3B8), fontSize = 13.sp)
  }
}

@Composable
private fun CrexMatchResultCard(
  team1: String,
  team1Logo: String,
  score1: String,
  overs1: String,
  team2: String,
  team2Logo: String,
  score2: String,
  overs2: String,
  result: String,
  subResult: String,
  matchContext: String = "Final",
  venue: String = "Narendra Modi Stadium, Ahmedabad",
  onClick: () -> Unit = {}
) {
  val team1IsWinner = result.startsWith(team1, ignoreCase = true)
  val team2IsWinner = result.startsWith(team2, ignoreCase = true)
  val isDraw = result.equals("Draw", ignoreCase = true)

  Card(
    modifier = Modifier
      .fillMaxWidth()
      .shadow(
        elevation = 3.dp,
        shape = RoundedCornerShape(8.dp),
        ambientColor = Color(0x14000000),
        spotColor   = Color(0x1A000000),
      )
      .clickable { onClick() },
    shape = RoundedCornerShape(8.dp),
    colors = CardDefaults.cardColors(containerColor = Color.White),
    border = BorderStroke(1.dp, Color(0xFFCFDEFF)),
  ) {
    Row {
      // Left accent bar
      Box(
        modifier = Modifier
          .width(4.dp)
          .fillMaxHeight()
          .background(
            Brush.verticalGradient(
              colors = listOf(Color(0xFF2563EB), Color(0xFF60A5FA))
            ),
            RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp)
          )
      )
      MatchResultContent(
        modifier = Modifier.weight(1f),
        team1 = team1, team1Logo = team1Logo, score1 = score1, overs1 = overs1,
        team2 = team2, team2Logo = team2Logo, score2 = score2, overs2 = overs2,
        result = result, subResult = subResult, matchContext = matchContext, venue = venue,
      )
    } // end outer Row (accent bar + content)
  }
}

// The body of a result card, without its own card/accent bar — so it can render either
// inside a standalone CrexMatchResultCard or as a row inside a grouped MatchGroup.
@Composable
private fun MatchResultContent(
  modifier: Modifier = Modifier,
  team1: String, team1Logo: String, score1: String, overs1: String,
  team2: String, team2Logo: String, score2: String, overs2: String,
  result: String, subResult: String, matchContext: String, venue: String,
) {
  val team1IsWinner = result.startsWith(team1, ignoreCase = true)
  val team2IsWinner = result.startsWith(team2, ignoreCase = true)
  val isDraw = result.equals("Draw", ignoreCase = true)
  Column(modifier = modifier) {
    // Context strip — quiet status label + venue on white.
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = matchContext.uppercase(),
        color = Color(0xFF2563EB),
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
      )
      Box(Modifier.size(3.dp).clip(CircleShape).background(Color(0xFFCBD5E1)))
      Text(
        text = venue,
        color = Color(0xFF94A3B8),
        fontSize = 11.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
    }

    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(Color(0xFFF0F2F5)))

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        MatchScoreRow(
          team = team1, logoUrl = team1Logo, score = score1, overs = overs1,
          isWinner = team1IsWinner, isDraw = isDraw,
        )
        MatchScoreRow(
          team = team2, logoUrl = team2Logo, score = score2, overs = overs2,
          isWinner = team2IsWinner, isDraw = isDraw,
        )
      }

      Box(
        modifier = Modifier
          .padding(horizontal = 14.dp)
          .width(1.dp)
          .height(60.dp)
          .background(Color(0xFFF0F2F5))
      )

      Column(
        modifier = Modifier.width(90.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        val resultTxt = if (isDraw) Color(0xFF7C3AED) else Color(0xFF15803D)
        Text(
          text = result,
          color = resultTxt,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
          letterSpacing = (-0.1).sp,
        )
        Spacer(Modifier.height(3.dp))
        Text(
          text = subResult,
          color = Color(0xFF94A3B8),
          fontSize = 11.sp,
          textAlign = TextAlign.Center,
          lineHeight = 15.sp,
        )
      }
    }
  }
}

// The body of a LIVE match row — same shape as MatchResultContent, but with a live
// beacon in the context strip and the chase/status line where the result would be.
// Neither team is dimmed (both are still in it); the batting side reads bolder.
@Composable
internal fun MatchLiveContent(
  modifier: Modifier = Modifier,
  team1: String, team1Logo: String, score1: String, overs1: String,
  team2: String, team2Logo: String, score2: String, overs2: String,
  statusLine: String, statusSub: String,
  venue: String,
  battingTeam: Int,
  /** cricket | football | badminton — named on the card so the mixed feed is readable. */
  sport: String = "cricket",
  /** Drives the beacon, the status colour and the pulse. Never inferred from the label. */
  isLive: Boolean = false,
  /** The scorer stopped play (rain…): their reason. Swaps the live beacon for a still PAUSED. */
  pausedReason: String? = null,
  // Cricket-only: when set, a not-yet-batting side shows "Yet to bat" instead of 0.
  // Off for other sports where "0" is a real score (football goals, NBA points…).
  cricketInnings: Boolean = false,
  // Stamped district + optional locality (village/town) — the local-identity signal
  // shown with the venue on the meta line.
  district: String = "",
  locality: String = "",
  // The Haraan venue this match was BOOKED at — blank for every other match, which is
  // most of them. Never derived from the typed venue text; see the API's venueBadge.
  venueBadge: String = "",
  // True when the viewer created this match — tints the row and shows a "YOU" badge so
  // they can spot their own match in the feed.
  isMine: Boolean = false,
  // Admin-curated. Shown as a ⭐ leading the meta line rather than as its own feed
  // section, so the list stays one column while curation stays visible to everyone.
  isFeatured: Boolean = false,
  // Measured km from the viewer. Null whenever either side lacks a GPS fix — every
  // match created before coordinates were required. Never show a guessed distance.
  distanceKm: Double? = null,
  /** "Box cricket", "Turf pitch"… shown with the overs at the left of the meta line. */
  groundLabel: String = "",
  /** Full team names for the rows; blank falls back to [team1]/[team2]. */
  team1FullName: String = "",
  team2FullName: String = "",
  onClick: (() -> Unit)? = null,
) {
  val team1YetToBat = cricketInnings && battingTeam != 1 && hasNotBatted(score1, overs1)
  val team2YetToBat = cricketInnings && battingTeam != 2 && hasNotBatted(score2, overs2)
  // Tactile press feedback — the whole row dips on touch (spring physics).
  val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.98f else 1f,
    animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
    label = "matchRowPress"
  )
  Column(
    modifier = modifier
      .then(if (onClick != null) Modifier.graphicsLayer { scaleX = scale; scaleY = scale } else Modifier)
      // Cards created by the viewer stay white like the rest — only the "YOU" badge marks them.
      .then(
        if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null) { onClick() }
        else Modifier
      )
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      // Admin-featured star. Amber, so it reads as "picked" and never competes with
      // the red live beacon or the blue format label.
      if (isFeatured) {
        Icon(
          imageVector = Icons.Filled.Star,
          contentDescription = "Featured",
          tint = Color(0xFFF59E0B),
          modifier = Modifier.size(13.dp),
        )
      }
      // Live beacon: a red dot inside a soft red halo. GATED on isLive — this used to
      // render unconditionally, so a Scheduled match showed a red "LIVE" here while its
      // own status column said "Scheduled" two inches to the right.
      if (isLive && pausedReason != null) {
        // Still, not pulsing: nothing is happening on the field. Same amber as the match screen.
        Row(horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
          Box(Modifier.size(width = 2.dp, height = 8.dp).background(Color(0xFF92400E)))
          Box(Modifier.size(width = 2.dp, height = 8.dp).background(Color(0xFF92400E)))
        }
        Text("PAUSED", color = Color(0xFF92400E), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
      } else if (isLive) {
        Box(contentAlignment = Alignment.Center) {
          Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0x33E11D2A)))
          Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFE11D2A)))
        }
        Text("LIVE", color = Color(0xFFE11D2A), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
      }
      // What kind of match, at the left: "6 OVERS · BOX CRICKET". The status column no
      // longer repeats the overs, so it is printed once.
      val formatMeta = listOf(matchFormatLabel(statusSub, sport), groundLabel)
        .filter { it.isNotBlank() }.joinToString(" · ").uppercase()
      if (formatMeta.isNotBlank()) {
        if (isLive || isFeatured) {
          Box(Modifier.size(3.dp).clip(CircleShape).background(Color(0xFFCBD5E1)))
        }
        Text(
          formatMeta,
          color = Color(0xFF475569),
          fontSize = 10.5.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.4.sp,
          maxLines = 1,
        )
      }
      // Location — the local-identity signal: the most specific place we have (village/
      // locality, else a real venue) + the stamped district, with the bare "Custom Match"
      // placeholder dropped. Hidden when we have nothing.
      val place = locality.takeIf { it.isNotBlank() }
        ?: venue.takeIf { it.isNotBlank() && !it.equals("Custom Match", ignoreCase = true) }
      // The measured distance is the single most useful thing on this line for
      // deciding whether to walk over, so it must ALWAYS show — never be the bit
      // that gets ellipsised away when the place name runs long.
      val far = distanceKm?.let { if (it < 1.0) "under 1 km" else "${"%.1f".format(it)} km" }
      val placeText = listOfNotNull(place, district.takeIf { it.isNotBlank() }).joinToString(" · ")
      if (placeText.isNotBlank() || far != null) {
        // A separator only earns its place BETWEEN two things. Gate it on something
        // actually preceding it, or a scheduled match opens its strip with a stray
        // floating dot and a live one shows two in a row.
        // The place sits at the right end of the line, away from the format at the left.
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.End,
          modifier = Modifier.weight(1f),
        ) {
          if (venueBadge.isNotBlank()) {
            // A match played on a booked Haraan court says so, by NAME. This is the only
            // visible sign of the thing that already earns the match x1.25 XP and skips
            // captain confirmation, so it belongs where a viewer decides what to open.
            HaraanVenueChip(venueBadge, Modifier.weight(1f, fill = false))
          } else {
            Icon(
              imageVector = Icons.Outlined.LocationOn,
              contentDescription = null,
              tint = Color(0xFF94A3B8),
              modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(3.dp))
            // Place + district ellipsise (weight, fill=false) so they yield space…
            if (placeText.isNotBlank()) {
              Text(
                placeText,
                color = Color(0xFF94A3B8),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
            }
          }
          // …while the distance keeps its intrinsic width and is never clipped. A
          // touch darker + semibold so it reads as the primary signal on the line.
          if (far != null) {
            Text(
              (if (placeText.isNotBlank() && venueBadge.isBlank()) " · " else "  ") + far,
              color = Color(0xFF475569),
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
            )
          }
        }
      } else {
        Spacer(Modifier.weight(1f))
      }
      // "YOU" badge — the viewer's own match, pinned to the right of the context strip.
      if (isMine) {
        Spacer(Modifier.width(6.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF2563EB))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Person,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(11.dp),
          )
          Spacer(Modifier.width(2.dp))
          Text("YOU", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
        }
      }
    }

    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(Color(0xFFF0F2F5)))

    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        MatchScoreRow(
          team = team1, logoUrl = team1Logo, score = score1, overs = overs1,
          isWinner = battingTeam == 1, isDraw = battingTeam != 1,
          yetToBat = team1YetToBat,
          fullName = team1FullName,
        )
        MatchScoreRow(
          team = team2, logoUrl = team2Logo, score = score2, overs = overs2,
          isWinner = battingTeam == 2, isDraw = battingTeam != 2,
          yetToBat = team2YetToBat,
          fullName = team2FullName,
        )
      }

      Box(modifier = Modifier.padding(horizontal = 14.dp).width(1.dp).height(60.dp).background(Color(0xFFF0F2F5)))

      Column(
        modifier = Modifier.width(100.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        // What sport this is, said plainly. The feed mixes cricket, football and
        // badminton in one column, and the scores alone don't tell them apart — "20"
        // and "5 - 2" both just look like numbers until you know which game you're
        // reading. Same icon + word as the filter chips above, so the chip you tapped
        // and the card it produced look like the same object.
        SportBadge(sport)

        Spacer(Modifier.height(6.dp))

        // Was one green for every state, so a Scheduled match looked as "go" as a live
        // one. State now picks the colour, and red matches the beacon on the strip above.
        val paused = isLive && pausedReason != null
        val statusColor = when {
          paused -> Color(0xFF92400E)
          isLive -> Color(0xFFE11D2A)
          statusLine.equals("Scheduled", ignoreCase = true) -> Color(0xFF2563EB)
          else -> Color(0xFF475569)
        }
        // Declared unconditionally (a transition can't be created inside an `if`) and
        // only read while live: the word breathes so "LIVE" is legible as a state from
        // across the room, without a second animated beacon competing with the first.
        val livePulse = rememberInfiniteTransition(label = "liveStatusPulse")
        val liveAlpha by livePulse.animateFloat(
          initialValue = 1f,
          targetValue = 0.55f,
          animationSpec = infiniteRepeatable(tween(1000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
          label = "liveStatusAlpha",
        )
        Text(
          text = statusLine,
          color = statusColor,
          fontSize = 13.sp,
          fontWeight = FontWeight.ExtraBold,
          textAlign = TextAlign.Center,
          letterSpacing = (-0.1).sp,
          // Tight lines: a wrapped result ("Current Team won by 4 wickets") reads as one block.
          lineHeight = 15.sp,
          modifier = if (isLive && !paused) Modifier.graphicsLayer { alpha = liveAlpha } else Modifier,
        )

        // While paused, the scorer's reason goes under the status. The overs are no longer
        // here: they lead the meta line at the top of the card.
        if (paused) {
          Spacer(Modifier.height(3.dp))
          Text(
            text = pausedReason.orEmpty(),
            color = Color(0xFFA16207),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            lineHeight = 15.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

/**
 * The sport, named and iconed, on the match card.
 *
 * Deliberately the same lockup as [SportFilterRow]'s chips — blue sport glyph, short
 * word — so filtering by Cricket and then reading a Cricket card feel like the same
 * object rather than two unrelated designs. One neutral treatment for every sport
 * instead of a colour per sport: the card already spends red on LIVE, amber on
 * featured and blue on YOU, and a fourth hue turns the strip into confetti.
 */
@Composable
private fun SportBadge(sport: String) {
  Row(
    modifier = Modifier
      // The same faint lift the idle filter chips carry, so it reads as a physical tag
      // sitting on the card rather than text printed onto it.
      .shadow(
        elevation = 2.dp,
        shape = RoundedCornerShape(10.dp),
        clip = false,
        ambientColor = Color.Black.copy(alpha = 0.05f),
        spotColor = Color.Black.copy(alpha = 0.10f),
      )
      .clip(RoundedCornerShape(10.dp))
      .background(Color.White)
      .border(1.dp, HaraanColors.BorderLight, RoundedCornerShape(10.dp))
      .padding(horizontal = 8.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = sportVector(sport),
      contentDescription = null,
      tint = HaraanColors.EventsBlue,
      modifier = Modifier.size(12.dp),
    )
    Spacer(Modifier.width(4.dp))
    Text(
      text = sportDisplayName(sport).uppercase(),
      color = HaraanColors.TextPrimary,
      fontSize = 9.sp,
      fontWeight = FontWeight.ExtraBold,
      letterSpacing = 0.5.sp,
      maxLines = 1,
    )
  }
}

/**
 * Icon for a sport. An unrecognised sport gets the neutral scoreboard glyph rather
 * than falling through to the cricket bat — a badminton match wearing a bat is worse
 * than one wearing nothing in particular.
 */
private fun sportVector(sport: String) = when (sport.trim().lowercase()) {
  "cricket" -> Icons.Filled.SportsCricket
  "football" -> Icons.Filled.SportsFootball
  "basketball" -> Icons.Filled.SportsBasketball
  "volleyball" -> Icons.Filled.SportsVolleyball
  "kabaddi" -> Icons.Filled.SportsKabaddi
  // Tennis, table tennis and badminton share Material's one racket glyph — three sports
  // wearing the same honest icon beats inventing a distinction the icon set doesn't have.
  "tennis", "table_tennis" -> Icons.Filled.SportsTennis
  "badminton" -> Icons.Filled.SportsTennis
  else -> Icons.Filled.SportsScore
}

private fun sportDisplayName(sport: String): String = when (sport.trim().lowercase()) {
  "all" -> "All"
  "cricket" -> "Cricket"
  "football" -> "Football"
  "badminton" -> "Badminton"
  "volleyball" -> "Volleyball"
  "basketball" -> "Basketball"
  "kabaddi" -> "Kabaddi"
  "tennis" -> "Tennis"
  // The wire key has an underscore; nobody should ever read that on screen.
  "table_tennis" -> "Table Tennis"
  else -> sport.trim().replaceFirstChar { it.uppercase() }.ifBlank { "Match" }
}

/**
 * The line under the sport badge: what the badge does NOT already say.
 *
 * `competition` is a mixed bag — "20 Over Match" on cricket, literally "Football" on
 * football, sometimes a stale cricket string on a mis-tagged football match (see
 * FootballMatchScreen.footballFormatLabel). Echoing the sport under a badge naming the
 * same sport is the kind of duplication that makes a card look auto-generated, so drop
 * it; keep the overs, which are real information.
 */
private fun matchFormatLabel(competition: String, sport: String): String {
  val c = competition.trim()
  if (c.isBlank()) return ""
  if (c.equals(sportDisplayName(sport), ignoreCase = true)) return ""
  Regex("""^(\d+)\s*over""", RegexOption.IGNORE_CASE).find(c)?.let { hit ->
    return "${hit.groupValues[1]} overs"
  }
  return c
}

// Renders a list of real live-feed rows as one grouped surface. Shared by the
// "Live in your district" and "Featured matches" sections so both look identical.
/**
 * A match list with an ad after every N matches (N from /control → Marketing → Ad networks).
 * The rows are cut into blocks of N, each its own lazy item, with the ad between blocks — so a
 * list shorter than N shows no ad, and a list with no ad to show stays one block as before.
 */
private fun androidx.compose.foundation.lazy.LazyListScope.feedWithAds(
  rows: List<com.haraan.app.data.LiveMatchRow>,
  houseAds: List<com.haraan.app.data.AdItem>,
  keyPrefix: String,
  group: @Composable (List<com.haraan.app.data.LiveMatchRow>) -> Unit,
) {
  if (!com.haraan.app.ui.ads.actionBoardFeedHasAd(houseAds)) {
    item { group(rows) }
    return
  }
  val blocks = rows.chunked(com.haraan.app.ui.ads.actionBoardFeedEvery())
  blocks.forEachIndexed { i, block ->
    item(key = "$keyPrefix-block-$i") { group(block) }
    if (block.size == com.haraan.app.ui.ads.actionBoardFeedEvery()) {
      item(key = "$keyPrefix-ad-$i") {
        com.haraan.app.ui.ads.ActionBoardFeedAd(
          position = i,
          houseAds = houseAds,
          modifier = Modifier.padding(top = 10.dp),
        )
      }
      if (i < blocks.lastIndex) item(key = "$keyPrefix-gap-$i") { Spacer(Modifier.height(10.dp)) }
    }
  }
}

@Composable
private fun LiveFeedGroup(
  rows: List<com.haraan.app.data.LiveMatchRow>,
  onMatchClick: (String) -> Unit,
) {
  // Each match in its own floating card with space between them — the old single grouped
  // surface with inset hairlines read as one crammed, "mixed" block (flagged by the user).
  // Contacts the viewer opted to match, by player id → the name saved in their phone book.
  val contactNames by com.haraan.app.data.ContactFriends.names.collectAsState()
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    rows.forEach { m ->
      // Put the batting side on top (first-innings team leads the card). The top row is
      // then always the batting one, so battingTeam = 1 for the laid-out order.
      val battingSecond = m.battingTeam == 2
      // Compact codes (KP, PP) instead of long stored names, matching the hero card.
      val code1 = com.haraan.app.ui.matches.teamShortCode(m.team1)
      val code2 = com.haraan.app.ui.matches.teamShortCode(m.team2)
      val people = remember(m.friends, m.friendsCount, m.playerIds, contactNames) {
        peoplePlaying(m, contactNames)
      }
      MatchGroup {
      if (people != null) FriendsPlayingStrip(people)
      MatchLiveContent(
        modifier = Modifier.fillMaxWidth(),
        onClick = { onMatchClick(m.id) },
        team1 = if (battingSecond) code2 else code1,
        team1Logo = if (battingSecond) m.team2Logo.ifBlank { m.team2Emblem } else m.team1Logo.ifBlank { m.team1Emblem },
        score1 = if (battingSecond) m.score2 else m.score1,
        overs1 = if (battingSecond) m.overs2 else m.overs1,
        team2 = if (battingSecond) code1 else code2,
        team2Logo = if (battingSecond) m.team1Logo.ifBlank { m.team1Emblem } else m.team2Logo.ifBlank { m.team2Emblem },
        score2 = if (battingSecond) m.score1 else m.score2,
        overs2 = if (battingSecond) m.overs1 else m.overs2,
        statusLine = if (m.isLive && m.pausedReason != null) "PAUSED" else if (m.isLive) "LIVE" else m.status.ifBlank { "Scheduled" },
        statusSub = m.competition,
        sport = m.sport,
        isLive = m.isLive,
        pausedReason = m.pausedReason,
        venue = m.venue,
        district = m.district,
        locality = m.locality,
        venueBadge = m.venueBadgeName,
        battingTeam = 1,
        // Cricket-only wording. It was hardcoded true, so a volleyball match with no points
        // yet announced "Yet to bat" — cricket furniture on a court sport. Every other
        // sport shows the real 0, which is a true score there.
        cricketInnings = m.sport.equals("cricket", ignoreCase = true),
        isMine = m.isMine,
        isFeatured = m.isFeatured,
        distanceKm = m.distanceKm,
        groundLabel = m.groundLabel,
        team1FullName = if (battingSecond) m.team2Full.ifBlank { m.team2 } else m.team1Full.ifBlank { m.team1 },
        team2FullName = if (battingSecond) m.team1Full.ifBlank { m.team1 } else m.team2Full.ifBlank { m.team2 },
      )
      }
    }
  }
}

/** Who on a card the viewer knows: the faces shown, the line under them, and how many in all. */
private data class PeoplePlaying(
  val faces: List<Pair<String, String?>>,   // display name → photo url
  val line: String,
)

/**
 * Merges the server's friends (by follow) with the viewer's own contacts (matched on the
 * device). A person in both reads by the name the viewer SAVED for them — that is what they
 * call them. Null when nobody on the card is known, so the strip takes no space at all.
 */
private fun peoplePlaying(
  m: com.haraan.app.data.LiveMatchRow,
  contactNames: Map<String, String>,
): PeoplePlaying? {
  val names = LinkedHashMap<String, Pair<String, String?>>()
  val avatarById = m.friends.associate { it.playerId to it.avatar }
  // Contacts first: a name from your own phone book is the most recognisable one.
  m.playerIds.forEach { pid -> contactNames[pid]?.let { names[pid] = it to avatarById[pid] } }
  m.friends.forEach { f -> names.putIfAbsent(f.playerId, f.name to f.avatar) }
  if (names.isEmpty()) return null

  // Friends past the three the server named still count toward "+N".
  val extraFriends = (m.friendsCount - m.friends.size).coerceAtLeast(0)
  val total = names.size + extraFriends
  // First names keep the line to one row: "Ravi and Kiran", not two full names.
  val first = names.values.map { it.first.trim().substringBefore(' ') }
  val verb = when {
    !m.isLive && m.hasFinished -> "played"
    total == 1 -> "is playing"
    else -> "are playing"
  }
  val line = when {
    total == 1 -> "${first[0]} $verb"
    total == 2 && first.size >= 2 -> "${first[0]} and ${first[1]} $verb"
    total == 2 -> "${first[0]} and 1 friend $verb"
    first.size >= 2 -> "${first[0]}, ${first[1]} +${total - 2} $verb"
    else -> "${first[0]} +${total - 1} $verb"
  }
  return PeoplePlaying(names.values.take(3).toList(), line)
}

/**
 * The line across the top of an ActionBoard card when someone the viewer knows is in it:
 * up to three overlapping faces and "Ravi and Kiran are playing". Kept quiet — a hairline
 * under it, no fill — so the score below stays the loudest thing on the card.
 */
@Composable
private fun FriendsPlayingStrip(p: PeoplePlaying) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(Modifier.width((20 + 14 * (p.faces.size - 1)).dp).height(22.dp)) {
      p.faces.forEachIndexed { i, (name, photo) ->
        Box(
          modifier = Modifier
            .offset(x = (14 * i).dp)
            .size(22.dp)
            .clip(CircleShape)
            .background(Color.White)
            .padding(1.5.dp)
            .clip(CircleShape)
            .background(Color(0xFFE8F0FE)),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            name.trim().take(1).uppercase(),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF2563EB),
          )
          if (!photo.isNullOrBlank()) {
            AsyncImage(
              model = photo,
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
          }
        }
      }
    }
    Spacer(Modifier.width(8.dp))
    Text(
      p.line,
      fontSize = 12.5.sp,
      fontWeight = FontWeight.SemiBold,
      color = Color(0xFF1E293B),
      maxLines = 1,
      overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
    )
  }
  Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(Color(0xFFEEF1F5)))
}

/**
 * The one-time ask for contacts, said plainly before Android's own dialog: what it is for,
 * and what does NOT happen to the phone book. Not now is remembered; it never nags.
 */
@Composable
private fun ContactsOptInCard(onAllow: () -> Unit, onDismiss: () -> Unit) {
  MatchGroup {
    Column(Modifier.padding(16.dp)) {
      Text(
        "See when your contacts are playing",
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF0F172A),
      )
      Spacer(Modifier.height(4.dp))
      Text(
        "Match cards will name the people you know, on any phone you sign in on. Numbers are " +
          "scrambled on your phone before they are checked. Haraan keeps only which players " +
          "you know — never your phone numbers or contact names.",
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
        color = Color(0xFF64748B),
      )
      Spacer(Modifier.height(12.dp))
      Row(verticalAlignment = Alignment.CenterVertically) {
        Button(
          onClick = onAllow,
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
          shape = RoundedCornerShape(6.dp),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) {
          Text("Allow contacts", fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(14.dp))
        Text(
          "Not now",
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
          color = Color(0xFF2563EB),
          modifier = Modifier.clickable(onClick = onDismiss).padding(6.dp),
        )
      }
    }
  }
  Spacer(Modifier.height(12.dp))
}

// One floating card surface for a single match (or, in other callers, a small group).
// Live groups sit highest in the GameHub depth hierarchy. Internal because the profile
// draws a player's own history with the same box — one card, one definition.
@Composable
internal fun MatchGroup(content: @Composable () -> Unit) {
  Card(
    modifier = Modifier
      .fillMaxWidth()
      // Layered "floating glass" depth — wide soft ambient + tight contact. Live groups
      // sit highest in the GameHub depth hierarchy.
      .premiumCardShadow(radius = 8.dp, ambient = 16.dp, contact = 2.dp),
    shape = RoundedCornerShape(8.dp),
    colors = CardDefaults.cardColors(containerColor = Color.White),
    // Lit bevel — a sub-1px two-tone edge (lighter top, darker bottom) reads as a
    // physical lip catching light, instead of a flat uniform stroke.
    border = BorderStroke(
      1.dp,
      Brush.verticalGradient(listOf(Color(0xFFF3F6FA), Color(0xFFD9DFEA)))
    ),
  ) {
    Column { content() }
  }
}

// Shimmer skeleton shown while the real live feed loads — a premium stand-in for a
// spinner (Pillar 4). Mirrors a match group's shape so content swaps in seamlessly.
@Composable
private fun GameHubFeedSkeleton() {
  Card(
    modifier = Modifier
      .fillMaxWidth()
      .premiumCardShadow(radius = 8.dp, ambient = 16.dp, contact = 2.dp),
    shape = RoundedCornerShape(8.dp),
    colors = CardDefaults.cardColors(containerColor = Color.White),
    border = BorderStroke(1.dp, Color(0xFFE8EBF0)),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      repeat(2) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(Modifier.size(30.dp).clip(CircleShape).haraanShimmer())
          Spacer(Modifier.width(10.dp))
          Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(4.dp)).haraanShimmer())
          Spacer(Modifier.width(10.dp))
          Box(Modifier.width(48.dp).height(14.dp).clip(RoundedCornerShape(4.dp)).haraanShimmer())
        }
      }
    }
  }
}

@Composable
private fun MatchScoreRow(
  team: String,
  logoUrl: String,
  score: String,
  overs: String,
  isWinner: Boolean,
  isDraw: Boolean,
  yetToBat: Boolean = false,
  /** The full team name to print; the crest still uses [team]. Blank = print [team]. */
  fullName: String = "",
) {
  val dimmed = !isWinner && !isDraw
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    TeamLogo(
      team = team,
      logoUrl = logoUrl,
      modifier = Modifier
        .size(30.dp)
        .graphicsLayer { alpha = if (dimmed) 0.4f else 1f },
    )
    Spacer(Modifier.width(10.dp))
    // Full name, stopped with "…" short of the score so the two never touch.
    Text(
      text = fullName.ifBlank { team },
      color = if (dimmed) Color(0xFFB0BAC8) else Color(0xFF0F172A),
      fontSize = 16.sp,
      fontWeight = if (isWinner) FontWeight.ExtraBold else FontWeight.SemiBold,
      modifier = Modifier.weight(1f).padding(end = 10.dp),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (yetToBat) {
      // The second innings hasn't begun — a bare "0" reads like they batted and made
      // nothing, so show their state instead.
      Text(
        text = "Yet to bat",
        color = Color(0xFFB0BAC8),
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.End,
      )
    } else {
      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = score,
          color = if (dimmed) Color(0xFFB0BAC8) else Color(0xFF0F172A),
          fontSize = 18.sp,
          fontWeight = if (isWinner) FontWeight.ExtraBold else FontWeight.Normal,
          letterSpacing = (-0.5).sp,
          style = TextStyle(fontFeatureSettings = "tnum"),
        )
        if (overs.isNotEmpty()) {
          Text(
            text = overs,
            color = Color(0xFFB0BAC8),
            fontSize = 11.sp,
            fontWeight = FontWeight.Normal,
            textAlign = TextAlign.End,
            style = TextStyle(fontFeatureSettings = "tnum"),
          )
        }
      }
    }
  }
}

/**
 * "Played on a booked Haraan court" — the venue's real name, in the brand's own blue.
 *
 * A stadium glyph rather than the blue tick, on purpose: the tick means a verified PERSON, and
 * reusing it for a place makes both mean less. Deliberately a chip and not a coloured band
 * behind the row — this card already carries a live beacon, a distance, a YOU badge and a
 * sport chip, and a fifth full-width surface would read as an ad slot instead of a mark of
 * trust. It appears on very few matches, which is exactly what makes it worth anything.
 */
@Composable
private fun HaraanVenueChip(name: String, modifier: Modifier = Modifier) {
  Row(
    modifier = modifier
      .clip(RoundedCornerShape(4.dp))
      .background(Color(0xFF2563EB).copy(alpha = 0.10f))
      .border(1.dp, Color(0xFF2563EB).copy(alpha = 0.22f), RoundedCornerShape(4.dp))
      .padding(horizontal = 6.dp, vertical = 3.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = Icons.Filled.Stadium,
      contentDescription = "Haraan venue",
      tint = Color(0xFF2563EB),
      modifier = Modifier.size(11.dp),
    )
    Spacer(Modifier.width(5.dp))
    Text(
      name,
      color = Color(0xFF1D4ED8),
      fontSize = 10.5.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

// A side "hasn't batted" when it holds no runs and no balls faced — used to show
// "Yet to bat" instead of a misleading 0 for the team waiting on the second innings.
private fun hasNotBatted(score: String, overs: String): Boolean {
  val s = score.trim()
  val o = overs.trim()
  val noRuns = s.isEmpty() || s == "0" || s == "0-0" || s == "0/0"
  val noOvers = o.isEmpty() || o == "0" || o.startsWith("0.0")
  return noRuns && noOvers
}

@Composable
private fun TeamLogo(team: String, logoUrl: String, modifier: Modifier = Modifier) {
  // A team icon explicitly chosen at create time — a default emblem key (action1..4) —
  // wins over everything. Uploaded custom logos arrive as a URL and flow through the
  // effectiveUrl/AsyncImage path below.
  val emblemRes = com.haraan.app.ui.matches.create.emblemDrawableFor(logoUrl)
  if (emblemRes != null) {
    // Frame the action photo in a clean white-bordered circle so it reads clearly
    // against the card instead of bleeding into it.
    Box(
      modifier = modifier
        .size(30.dp)
        .clip(CircleShape)
        .background(Color.White)
        .border(1.dp, Color(0xFFE2E8F0), CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Image(
        painter = painterResource(id = emblemRes),
        contentDescription = team,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().clip(CircleShape),
      )
    }
    return
  }
  val (bgColor, textColor) = when (team.uppercase()) {
    "GT"  -> Color(0xFF1B3F9E) to Color.White
    "RCB" -> Color(0xFF8B0000) to Color(0xFFFFD700)
    "RR"  -> Color(0xFF862D86) to Color(0xFFFFC0CB)
    "MI"  -> Color(0xFF005DA0) to Color(0xFFFFD700)
    "CSK" -> Color(0xFFF5A623) to Color(0xFF003E7E)
    "SRH" -> Color(0xFFEF5C1B) to Color.White
    "KKR" -> Color(0xFF3B1F6B) to Color(0xFFFFD700)
    "DC"  -> Color(0xFF004C97) to Color(0xFFEF1C21)
    "PBKS"-> Color(0xFFCC0001) to Color(0xFFFDB913)
    "PAK" -> Color(0xFF115740) to Color.White
    "AUS" -> Color(0xFF00843D) to Color(0xFFFFCD00)
    "IND" -> Color(0xFF003580) to Color(0xFFFF9933)
    "ENG" -> Color(0xFF002868) to Color.White
    "NZ"  -> Color(0xFF000000) to Color.White
    "SA"  -> Color(0xFF007A4D) to Color(0xFFFFB612)
    "WI"  -> Color(0xFF7B0041) to Color(0xFFFFC72C)
    "SL"  -> Color(0xFF002D62) to Color(0xFFFF671F)
    "ESP" -> Color(0xFFAA151B) to Color(0xFFF1BF00)
    "DEN" -> Color(0xFFC60C30) to Color.White
    "SGP" -> Color(0xFFEF3340) to Color.White
    "MAS" -> Color(0xFFCC0001) to Color(0xFFFFD700)
    "USA" -> Color(0xFF002868) to Color(0xFFBF0A30)
    "ITA" -> Color(0xFF009246) to Color.White
    "ARS" -> Color(0xFFEF0107) to Color.White
    "CHE" -> Color(0xFF034694) to Color.White
    "MNC" -> Color(0xFF6CABDD) to Color(0xFF1C2C5B)
    "LIV" -> Color(0xFFC8102E) to Color(0xFFF6EB61)
    "LAL" -> Color(0xFF552583) to Color(0xFFFDB927)
    "BOS" -> Color(0xFF007A33) to Color(0xFFBA9653)
    // Unmapped teams get a stable identity colour (same system as player avatars)
    // instead of a uniform grey blob.
    else  -> playerColor(team) to Color.White
  }

  // A bundled club crest (decoded from assets) is the most reliable source — use it
  // first so MI/CSK/KKR/SRH etc. always show a real logo even when no URL is passed.
  // Then a national flag (reliable CDN), then any passed remote URL, then the monogram.
  val context = LocalContext.current
  val assetPath = bundledLogoAsset(team)
  val assetBitmap = remember(assetPath) {
    assetPath?.let { p ->
      try { context.assets.open(p).use { android.graphics.BitmapFactory.decodeStream(it)?.asImageBitmap() } }
      catch (_: Exception) { null }
    }
  }
  val effectiveUrl = if (logoUrl.isNotEmpty()) logoUrl else nationalFlagUrl(team).orEmpty()

  // Track load success so we can fall back to a clean monogram on error/loading
  // (Wikipedia crest URLs frequently fail to hotlink → without this we'd get a blank
  // colored circle, which is the #1 "placeholder" tell).
  var loaded by remember(effectiveUrl) { mutableStateOf(false) }
  val hasImage = assetBitmap != null || (effectiveUrl.isNotEmpty() && loaded)
  // A loaded photo sits on a white roundel (so a light-background logo doesn't blend); the
  // monogram fallback keeps its identity colour. A defined ring crisps the edge either way.
  Box(
    modifier = modifier
      .size(30.dp)
      .clip(CircleShape)
      .background(if (hasImage) Color.White else bgColor)
      .border(1.dp, Color(0x1A0F172A), CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    if (assetBitmap != null) {
      Image(
        bitmap = assetBitmap,
        contentDescription = team,
        modifier = Modifier.fillMaxSize().padding(3.dp),
        contentScale = ContentScale.Fit,
      )
    } else if (effectiveUrl.isNotEmpty()) {
      AsyncImage(
        model = coil.request.ImageRequest.Builder(LocalContext.current)
          .data(effectiveUrl)
          .crossfade(true)
          .setHeader("User-Agent", "Mozilla/5.0")
          .build(),
        contentDescription = team,
        onState = { loaded = it is AsyncImagePainter.State.Success },
        modifier = Modifier.fillMaxSize().padding(3.dp),
        contentScale = ContentScale.Fit,
      )
    }
    if (!hasImage) {
      Text(
        text = if (team.length <= 3) team else team.take(3),
        color = textColor,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.5).sp,
        textAlign = TextAlign.Center,
      )
    }
  }
}

// Bundled club crest asset for an IPL team code (assets/logos/<code>.png), or null.
// Mirrors the match-detail crest so the live-scores list shows the same real logos.
private fun bundledLogoAsset(team: String): String? {
  val m = team.trim().uppercase()
  val code = when {
    m.contains("CSK") || m.contains("CHE") -> "csk"
    m == "MI" || m.contains("MUM") -> "mi"
    m.contains("RCB") || m.contains("BLR") || m.contains("BENG") -> "rcb"
    m.contains("KKR") || m.contains("KOL") -> "kkr"
    m.contains("SRH") || m.contains("HYD") -> "srh"
    m == "DC" || m.contains("DEL") -> "dc"
    m == "GT" || m.contains("GUJ") -> "gt"
    m.contains("LSG") || m.contains("LUCK") -> "lsg"
    m.contains("PBKS") || m.contains("PUN") -> "pbks"
    else -> return null
  }
  return "logos/$code.png"
}

// National-team flag from a reliable CDN (same look as the match-detail crest). Used
// when there's no bundled club logo and no passed URL — e.g. PAK/AUS.
private fun nationalFlagUrl(team: String): String? {
  val m = team.trim().uppercase().removeSuffix("-W").removeSuffix(" W")
  val code = when (m) {
    "IND" -> "in"; "AUS" -> "au"; "ENG" -> "gb-eng"; "NZ" -> "nz"
    "PAK" -> "pk"; "SA", "RSA" -> "za"; "SL" -> "lk"; "BAN" -> "bd"
    "IRE" -> "ie"; "AFG" -> "af"; "ZIM" -> "zw"; "NED" -> "nl"; "SCO" -> "gb-sct"
    else -> return null
  }
  return "https://flagcdn.com/w160/$code.png"
}


@Composable
private fun CrexUpcomingMatchCard(
  team1: String,
  team1Logo: String,
  team2: String,
  team2Logo: String,
  venue: String,
  timeLeft: String,
  onClick: () -> Unit = {}
) {
  // Upcoming sits one depth-tier below live groups — softer, flatter shadow.
  val cardInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
  val cardPressed by cardInteraction.collectIsPressedAsState()
  val cardScale by animateFloatAsState(
    targetValue = if (cardPressed) 0.98f else 1f,
    animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
    label = "upcomingPress"
  )
  Card(
    modifier = Modifier
      .fillMaxWidth()
      .graphicsLayer { scaleX = cardScale; scaleY = cardScale }
      .premiumCardShadow(radius = 8.dp, ambient = 10.dp, contact = 1.dp)
      .clickable(interactionSource = cardInteraction, indication = null) { onClick() },
    shape = RoundedCornerShape(8.dp),
    colors = CardDefaults.cardColors(containerColor = Color.White),
    // Same lit-bevel edge as the live groups for a consistent material.
    border = BorderStroke(
      1.dp,
      Brush.verticalGradient(listOf(Color(0xFFF5F7FA), Color(0xFFE2E7EF)))
    ),
  ) {
    Column {
      // Context strip — quiet status label + venue on white (matches the result cards).
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "UPCOMING",
          color = Color(0xFFEA580C),
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.6.sp,
        )
        Box(Modifier.size(3.dp).clip(CircleShape).background(Color(0xFFCBD5E1)))
        Text(
          text = venue,
          color = Color(0xFF94A3B8),
          fontSize = 11.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
      }

      Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(Color(0xFFF0F2F5)))

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Teams column
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            TeamLogo(team = team1, logoUrl = team1Logo, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(10.dp))
            Text(team1, color = Color(0xFF0F172A), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            TeamLogo(team = team2, logoUrl = team2Logo, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(10.dp))
            Text(team2, color = Color(0xFF0F172A), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
          }
        }

        // Divider
        Box(
          modifier = Modifier
            .padding(horizontal = 14.dp)
            .width(1.dp)
            .height(60.dp)
            .background(Color(0xFFF0F2F5))
        )

        // Countdown
        Column(
          modifier = Modifier.width(90.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Text(
            text = "Starting in",
            color = Color(0xFF94A3B8),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
          )
          Spacer(Modifier.height(6.dp))
          // Gentle breathing pulse — the countdown feels "alive" without moving layout.
          val countdownPulse = rememberInfiniteTransition(label = "countdownPulse")
          val cdScale by countdownPulse.animateFloat(
            initialValue = 1f, targetValue = 1.03f,
            animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
            label = "cdScale"
          )
          Box(
            modifier = Modifier
              .graphicsLayer { scaleX = cdScale; scaleY = cdScale }
              .clip(RoundedCornerShape(6.dp))
              .background(Color(0xFFFFF3E9))
              .border(1.dp, Color(0xFFFFE0C8), RoundedCornerShape(6.dp))
              .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = timeLeft,
              color = Color(0xFFEA580C),
              fontSize = 13.sp,
              fontWeight = FontWeight.ExtraBold,
              textAlign = TextAlign.Center,
              letterSpacing = (-0.2).sp,
              style = TextStyle(fontFeatureSettings = "tnum"),
            )
          }
        }
      }
    }
  }
}

/**
 * Empty-state wording for the board. The filter value must not leak into the
 * sentence: with the "All" chip active the old string read "No live All matches yet".
 */
private fun emptyLiveLabel(sport: String): String =
  if (sport == "All") "No live matches right now"
  else "No live ${sportDisplayName(sport)} matches right now"

private fun emptyFinishedLabel(sport: String): String =
  if (sport == "All") "No finished matches yet"
  else "No finished ${sportDisplayName(sport)} matches yet"

/**
 * Sport filter for the board. Was three slots in the PRIMARY navigation, which made
 * "which sport" a place you go rather than a lens on one list — and pushed Chat and
 * Alerts out of reach behind header icons.
 *
 * "All" leads because the honest default is everything; a player who only cares about
 * one sport picks it once and the list obeys inside whichever tab they are on.
 */
@Composable
internal fun SportFilterRow(selected: String, onSelected: (String) -> Unit, showAll: Boolean = true) {
  // (label shown, key the server uses, icon). The KEY is what gets selected: table tennis
  // is "table_tennis" on the wire, so filtering on the pretty label would quietly match
  // nothing and the board would look empty for that sport.
  val sports = listOf(
    Triple("All", "All", null),
    Triple("Cricket", "cricket", Icons.Filled.SportsCricket),
    Triple("Football", "football", Icons.Filled.SportsFootball),
    Triple("Basketball", "basketball", Icons.Filled.SportsBasketball),
    Triple("Volleyball", "volleyball", Icons.Filled.SportsVolleyball),
    Triple("Kabaddi", "kabaddi", Icons.Filled.SportsKabaddi),
    Triple("Tennis", "tennis", Icons.Filled.SportsTennis),
    Triple("Table Tennis", "table_tennis", Icons.Filled.SportsTennis),
    Triple("Badminton", "badminton", Icons.Filled.SportsTennis),
  ).filter { showAll || it.second != "All" }
  // Fresh scroll per chip set: dropping "All" on the boards must not leave the row parked
  // past the selected sport.
  val scroll = androidx.compose.runtime.key(showAll) { rememberScrollState() }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .horizontalScroll(scroll)
      // Asymmetric: normal breathing above (under the Live/Finished tabs); a little room
      // below for the chips' soft shadow while the "Matches near you" title stays close.
      .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(9.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    sports.forEach { (label, key, icon) ->
      val isSel = key == selected
      // Animated fill + a soft lift so the chips feel like physical, tappable objects rather
      // than flat outlines: selected chips carry a blue-tinted glow, idle chips a faint
      // neutral shadow that separates them from the light page.
      val chipBg by animateColorAsState(
        targetValue = if (isSel) HaraanColors.EventsBlue else Color.White,
        animationSpec = tween(180),
        label = "chipBg",
      )
      Row(
        modifier = Modifier
          .shadow(
            elevation = if (isSel) 6.dp else 2.dp,
            shape = RoundedCornerShape(10.dp),
            clip = false,
            ambientColor = if (isSel) HaraanColors.EventsBlue.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.05f),
            spotColor = if (isSel) HaraanColors.EventsBlue.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.10f),
          )
          .clip(RoundedCornerShape(10.dp))
          .background(chipBg)
          .border(
            1.dp,
            if (isSel) Color.Transparent else HaraanColors.BorderLight,
            RoundedCornerShape(10.dp),
          )
          .pressable { onSelected(key) }
          .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (icon != null) {
          Icon(
            icon,
            contentDescription = null,
            // Brand-tinted sport icons give each chip a spot of life when idle; white on select.
            tint = if (isSel) Color.White else HaraanColors.EventsBlue,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(6.dp))
        }
        Text(
          label,
          color = if (isSel) Color.White else HaraanColors.TextPrimary,
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

@Composable
private fun CrexBottomBar(
  current: String,
  slim: Float = 0f,
  onHomeClick: () -> Unit,
  onMatchesClick: () -> Unit = {},
  onChatClick: () -> Unit = {},
  onAlertsClick: () -> Unit = {},
  onOthersClick: () -> Unit = {},
  avatarUrl: String? = null,
  avatarName: String? = null,
) {
  HaraanFloatingNav(
    selectedIndex = FloatingNavLabels.indexOf(current).coerceAtLeast(0),
    slim = slim,
    avatarUrl = avatarUrl,
    // The bell inbox's real unread count (NotificationUnreadSync keeps it fresh).
    hasUnreadAlerts = com.haraan.app.data.NotificationUnread.count.collectAsState().value > 0,
    onSelect = { index ->
      when (FloatingNavLabels.getOrNull(index)) {
        "Home" -> onHomeClick()
        "Matches" -> onMatchesClick()
        "Chat" -> onChatClick()
        "Alerts" -> onAlertsClick()
        "Player" -> onOthersClick()
      }
    },
  )
}





private data class LeaderboardRow(val rk: Int, val name: String, val district: String, val runs: Int, val wickets: Int, val avg: String)


private data class TournamentRow(val title: String, val status: String, val desc: String, val date: String, val statusColor: Color)


private data class TalentRow(val name: String, val role: String, val stars: Int, val avatarUrl: String)


private data class StatCardRow(val label: String, val value: String, val accentColor: Color)


// "Haraan special" band — a 1:1 port of the website's mobile feed band
// (`.mband` in site-mobile-overrides.css), so the app and the mobile site open
// their feed with the same object. Values track the web band; change both together.
//
// FLAT fill, deliberately: the colour is the exact Events-tab blue and it must
// never become a colour gradient — that drifts off-brand. All the depth comes
// from the four overlays below (hairline, masked line grid, diagonal sheen,
// glow), which is also why the whole thing is one Canvas rather than a stack of
// Boxes. It carries the lockup alone — no strapline, no CTA.
@Composable
private fun HaraanSpecialBand(modifier: Modifier = Modifier) {
  val fill = Color(0xFF2563EB)
  val shape = RoundedCornerShape(20.dp)
  val glowTint = Color(0xFFDBEAFE)

  Box(
    modifier = modifier
      .fillMaxWidth()
      .clip(shape)
      .background(fill)
      // A defined edge — premium surfaces have one; a borderless slab floats.
      .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
  ) {
    Canvas(modifier = Modifier.matchParentSize()) {
      val w = size.width
      val h = size.height

      // Line grid, 26dp cells — the same device as the venue-map texture card on
      // the event page, so the pattern belongs to the existing language.
      val cell = 26.dp.toPx()
      val grid = Color.White.copy(alpha = 0.16f)
      var x = 0f
      while (x <= w) {
        drawLine(grid, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
        x += cell
      }
      var y = 0f
      while (y <= h) {
        drawLine(grid, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        y += cell
      }
      // …masked away from the centre so it never fights the wordmark. The web
      // hides it with a radial mask-image; on an opaque surface painting the fill
      // back over the middle is the same result, and Compose has no mask.
      val maskRadius = kotlin.math.hypot(w / 2f, h / 2f)
      drawRect(
        brush = Brush.radialGradient(
          colorStops = arrayOf(0f to fill, 0.06f to fill, 0.58f to Color.Transparent),
          center = Offset(w / 2f, h / 2f),
          radius = maskRadius
        )
      )

      // Soft light source above the lockup so the fill isn't one dead plane. A
      // pale blue — white overlays lift #2563EB without shifting its hue.
      //
      // Weaker than the web's 0.30: on the page the band is one of several blue
      // surfaces, but here it sits 20dp under the Events pill in the SAME blue, and
      // at 0.30 the lifted centre read as a second, lighter colour beside it. Keep
      // it low enough that the fill and the pill stay one blue.
      val glowRadius = 170.dp.toPx()
      drawRect(
        brush = Brush.radialGradient(
          colorStops = arrayOf(
            0f to glowTint.copy(alpha = 0.10f),
            0.44f to glowTint.copy(alpha = 0.04f),
            0.72f to Color.Transparent
          ),
          center = Offset(w / 2f, -10.dp.toPx()),
          radius = glowRadius
        )
      )

      // One diagonal sheen off the top-left, the way a real surface catches
      // light. Kept faint — on ink it only has to suggest a plane.
      drawRect(
        brush = Brush.linearGradient(
          colorStops = arrayOf(
            0f to Color.White.copy(alpha = 0.07f),
            0.30f to Color.White.copy(alpha = 0.02f),
            0.56f to Color.Transparent
          ),
          start = Offset.Zero,
          end = Offset(w * 0.62f, h)
        )
      )

      // Hairline along the top edge — the same device as the mobile footer. Light
      // on the blue fill: a blue rule on a blue surface is invisible.
      drawRect(
        brush = Brush.horizontalGradient(
          colorStops = arrayOf(
            0f to Color.Transparent,
            0.24f to Color.White.copy(alpha = 0.30f),
            0.52f to Color.White.copy(alpha = 0.62f),
            0.78f to Color.White.copy(alpha = 0.30f),
            1f to Color.Transparent
          ),
          startX = 0f,
          endX = w
        ),
        size = Size(w, 2.dp.toPx())
      )
    }

    Row(
      modifier = Modifier
        .align(Alignment.Center)
        .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 21.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      // Ships white, so no colour filter — a tinted PNG loses its edge quality at
      // this size and the white asset already exists.
      Image(
        painter = painterResource(id = com.haraan.app.R.drawable.haraan_logo_white),
        contentDescription = "Haraan",
        contentScale = ContentScale.Fit,
        modifier = Modifier.height(21.dp)
      )
      Spacer(modifier = Modifier.width(11.dp))
      // Hairline rule between wordmark and tag: the lockup convention that makes a
      // qualifier read as part of the mark instead of a sticker beside it.
      Box(
        modifier = Modifier
          .width(1.dp)
          .height(15.dp)
          .background(
            Brush.verticalGradient(
              listOf(Color.Transparent, Color.White.copy(alpha = 0.28f), Color.Transparent)
            )
          )
      )
      Spacer(modifier = Modifier.width(11.dp))
      // Sized and weighted to sit as the wordmark's qualifier. Tracking is the
      // web's 0.16em resolved against 9.5sp — wide-spaced micro-caps read cheap.
      Text(
        text = "SPECIAL",
        color = Color.White.copy(alpha = 0.86f),
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.52.sp,
        lineHeight = 9.5.sp,
        modifier = Modifier.padding(top = 1.dp)
      )
    }
  }
}

// One ad creative — drives the native slot. Swap these fields (or rotate a list of
// them) to serve different campaigns through the same layout. An empty [imageUrl]
// (or a failed load) gracefully falls back to the compact banner.
data class AdCreative(
  val advertiser: String,      // brand name → hero lockup + action-bar title
  val tagline: String,         // short line → action-bar subtitle / compact sub
  val headline: String,        // bold promo line → compact variant
  val ctaLabel: String,
  val clickUrl: String,
  val logoRes: Int,
  val imageUrl: String = "",
  val promptText: String? = null,
)

private val sampleChatGptAd = AdCreative(
  advertiser = "ChatGPT",
  tagline = "Answers & Inspiration",
  headline = "Your AI assistant — free",
  ctaLabel = "Try Now",
  clickUrl = "https://chatgpt.com/",
  logoRes = com.haraan.app.R.drawable.ic_openai_logo,
  imageUrl = "https://images.unsplash.com/photo-1521017432531-fbd92d768814?w=900&q=80",
  promptText = "Help me develop a strategy to drive repeat customers on hot summer afternoons.",
)

// Open the advertiser's click-through URL (default action when the card is tapped).
private fun openAdClickUrl(context: android.content.Context, url: String) {
  try {
    context.startActivity(
      android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    )
  } catch (_: Exception) {
    Toast.makeText(context, "Couldn't open the ad.", Toast.LENGTH_SHORT).show()
  }
}

// Sponsored ad slot — a rich native-ad creative (hero image + brand overlay + dark
// action bar), styled like a premium Google native ad. Polished with depth, a
// legibility scrim, and motion (entrance, press-scale, Ken-Burns, shimmer load).
// Falls back to a compact banner when the hero image is missing or fails to load.
// [onImpression] fires once when the slot first renders; [onClick] overrides the
// default click-through (open URL).
// One ad component, three placements — pick the format that fits the slot.
enum class AdFormat { LARGE, MEDIUM, COMPACT }

@Composable
private fun AdSpaceBanner(
  creative: AdCreative,
  modifier: Modifier = Modifier,
  format: AdFormat = AdFormat.LARGE,
  foldProgress: Float = 0f,
  onImpression: (AdCreative) -> Unit = {},
  onClick: ((AdCreative) -> Unit)? = null,
) {
  val context = LocalContext.current

  // Impression — fire once per creative/format when the slot enters composition.
  LaunchedEffect(creative, format) { onImpression(creative) }
  val handleClick: () -> Unit = { (onClick ?: { c -> openAdClickUrl(context, c.clickUrl) }).invoke(creative) }

  // Dispatch to the right layout. No image (or a failed load below) always degrades
  // to the compact banner so the slot never looks broken.
  var imageFailed by remember(creative.imageUrl) { mutableStateOf(false) }
  if (format == AdFormat.COMPACT || creative.imageUrl.isBlank() || imageFailed) {
    AdCompactBanner(creative = creative, modifier = modifier, onClick = handleClick)
    return
  }
  if (format == AdFormat.MEDIUM) {
    AdMediumBanner(creative = creative, modifier = modifier, onClick = handleClick)
    return
  }

  // Press feedback for the whole card.
  val cardInteraction = remember { MutableInteractionSource() }
  val cardPressed by cardInteraction.collectIsPressedAsState()
  val cardScale by animateFloatAsState(if (cardPressed) 0.985f else 1f, label = "adCardScale")

  // One-time entrance — fade + rise as the slot appears.
  var appeared by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { appeared = true }
  val enterAlpha by animateFloatAsState(if (appeared) 1f else 0f, tween(420), label = "adEnterAlpha")
  val enterY by animateFloatAsState(if (appeared) 0f else 28f, tween(420), label = "adEnterY")

  // Slow Ken-Burns drift on the hero image — the high-end brand-ad touch.
  val kenBurns = rememberInfiniteTransition(label = "adKenBurns")
  val kbScale by kenBurns.animateFloat(
    initialValue = 1f, targetValue = 1.07f,
    animationSpec = infiniteRepeatable(tween(9000), RepeatMode.Reverse),
    label = "adKbScale"
  )

  // Scroll-linked "fold up": as the card heads toward the top edge it hinges
  // backward along its top, parallaxes slower than the list, shrinks and fades —
  // tucking itself away instead of sliding off flat. Reverses on scroll-down.
  val fold = foldProgress.coerceIn(0f, 1f)
  val foldEased = fold * fold * (3f - 2f * fold) // smoothstep

  Column(
    modifier = modifier
      .fillMaxWidth()
      .graphicsLayer {
        // Hinge at the top edge.
        transformOrigin = TransformOrigin(0.5f, 0f)
        cameraDistance = 14f * density
        rotationX = -24f * foldEased
        // Parallax: drift up slower than the list so it appears to tuck under.
        translationY = enterY - (size.height * 0.40f * foldEased)
        val foldScale = 1f - 0.10f * foldEased
        scaleX = cardScale * foldScale
        scaleY = cardScale * foldScale
        // Fade is finished by ~85% of the fold so the tail isn't a ghost.
        alpha = enterAlpha * (1f - (fold / 0.85f).coerceIn(0f, 1f))
      }
      .premiumCardShadow(radius = 18.dp)
      .clip(RoundedCornerShape(18.dp))
      .background(Color(0xFF0D0D0F))
      .border(1.dp, Color(0x14000000), RoundedCornerShape(18.dp))
      .clickable(interactionSource = cardInteraction, indication = null) { handleClick() }
  ) {
    // ── Hero image with overlays ──────────────────────────────────────────────
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(140.dp)
    ) {
      var imgLoaded by remember { mutableStateOf(false) }
      AsyncImage(
        model = coil.request.ImageRequest.Builder(context)
          .data(creative.imageUrl)
          .crossfade(true)
          .setHeader("User-Agent", "Mozilla/5.0")
          .build(),
        contentDescription = creative.advertiser,
        contentScale = ContentScale.Crop,
        onState = { st ->
          imgLoaded = st is AsyncImagePainter.State.Success
          if (st is AsyncImagePainter.State.Error) imageFailed = true
        },
        modifier = Modifier
          .fillMaxSize()
          .graphicsLayer { scaleX = kbScale; scaleY = kbScale }
      )
      // Shimmer placeholder until the hero loads — never pops in blank.
      if (!imgLoaded) {
        Box(modifier = Modifier.fillMaxSize().haraanShimmer())
      }

      // Targeted scrims: a top band behind the lockup + a bottom fade — keeps the
      // white overlays legible over any photo without greying out the whole image.
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(66.dp)
          .align(Alignment.TopCenter)
          .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent)))
      )
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(70.dp)
          .align(Alignment.BottomCenter)
          .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f))))
      )

      // Top-centre ChatGPT lockup.
      Row(
        modifier = Modifier
          .align(Alignment.TopCenter)
          .padding(top = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Icon(
          painter = painterResource(id = creative.logoRes),
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(22.dp)
        )
        Text(creative.advertiser, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
      }

      // Centre prompt bubble — "+" circle, the prompt (max 2 lines), and a send button.
      if (creative.promptText != null) {
      Row(
        modifier = Modifier
          .align(Alignment.Center)
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Box(
          modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Color.White),
          contentAlignment = Alignment.Center
        ) {
          Icon(Icons.Default.Add, null, tint = Color(0xFF1A1A1A), modifier = Modifier.size(18.dp))
        }
        Row(
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White)
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            text = creative.promptText,
            color = Color(0xFF1A1A1A),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 15.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
          )
          Box(
            modifier = Modifier
              .size(30.dp)
              .clip(CircleShape)
              .background(Color(0xFF111111)),
            contentAlignment = Alignment.Center
          ) {
            Icon(Icons.Default.ArrowUpward, null, tint = Color.White, modifier = Modifier.size(16.dp))
          }
        }
      }
      }
    }

    // ── Dark action bar ───────────────────────────────────────────────────────
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      // App icon tile.
      Box(
        modifier = Modifier
          .size(42.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(Color.White),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          painter = painterResource(id = creative.logoRes),
          contentDescription = null,
          tint = Color(0xFF0D0D0F),
          modifier = Modifier.size(32.dp)
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(Color(0xFFE8C463))
              .padding(horizontal = 5.dp, vertical = 1.dp)
          ) {
            Text("Ad", color = Color(0xFF5C4A12), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
          }
          Text(
            creative.advertiser,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
          )
        }
        if (creative.tagline.isNotBlank()) {
          Spacer(modifier = Modifier.height(1.dp))
          Text(
            creative.tagline,
            color = Color(0xFFA8AEB4),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
      Spacer(modifier = Modifier.width(10.dp))
      // CTA button — with its own press-scale feedback.
      val ctaInteraction = remember { MutableInteractionSource() }
      val ctaPressed by ctaInteraction.collectIsPressedAsState()
      val ctaScale by animateFloatAsState(if (ctaPressed) 0.94f else 1f, label = "adCtaScale")
      Box(
        modifier = Modifier
          .graphicsLayer { scaleX = ctaScale; scaleY = ctaScale }
          .clip(RoundedCornerShape(12.dp))
          .background(Color(0xFF2C2C2E))
          .clickable(interactionSource = ctaInteraction, indication = null) { handleClick() }
          .padding(horizontal = 14.dp, vertical = 11.dp)
      ) {
        Text(creative.ctaLabel, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
      }
    }
  }
}

// Compact fallback variant — used when a hero image is absent or fails to load.
// Same data, smaller footprint: logo tile, headline + tagline, and a CTA pill.
@Composable
private fun AdCompactBanner(
  creative: AdCreative,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(if (pressed) 0.985f else 1f, label = "adCompactScale")
  Row(
    modifier = modifier
      .fillMaxWidth()
      .graphicsLayer { scaleX = scale; scaleY = scale }
      .premiumCardShadow(radius = 18.dp)
      .clip(RoundedCornerShape(18.dp))
      .background(
        Brush.linearGradient(listOf(Color(0xFF0B0F0E), Color(0xFF0E5C49), Color(0xFF10A37F)))
      )
      .clickable(interactionSource = interaction, indication = null) { onClick() }
      .padding(14.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Box(
      modifier = Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(Color.White),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        painter = painterResource(id = creative.logoRes),
        contentDescription = null,
        tint = Color(0xFF10A37F),
        modifier = Modifier.size(30.dp)
      )
    }
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFFE8C463))
            .padding(horizontal = 5.dp, vertical = 1.dp)
        ) {
          Text("Ad", color = Color(0xFF5C4A12), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
        }
        Text(creative.advertiser, color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
      }
      Spacer(modifier = Modifier.height(2.dp))
      Text(creative.headline, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      if (creative.tagline.isNotBlank()) {
        Text(creative.tagline, color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
    Spacer(modifier = Modifier.width(10.dp))
    Box(
      modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White).padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
      Text(creative.ctaLabel, color = Color(0xFF0E7C62), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
    }
  }
}

// Medium variant — image-left, text-right. The middle ground between the full hero
// and the compact banner. Degrades to the compact banner if its image fails.
@Composable
private fun AdMediumBanner(
  creative: AdCreative,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val context = LocalContext.current
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(if (pressed) 0.985f else 1f, label = "adMediumScale")
  var imgFailed by remember(creative.imageUrl) { mutableStateOf(false) }
  if (creative.imageUrl.isBlank() || imgFailed) {
    AdCompactBanner(creative = creative, modifier = modifier, onClick = onClick)
    return
  }
  Row(
    modifier = modifier
      .fillMaxWidth()
      .height(104.dp)
      .graphicsLayer { scaleX = scale; scaleY = scale }
      .premiumCardShadow(radius = 18.dp)
      .clip(RoundedCornerShape(18.dp))
      .background(Color(0xFF0D0D0F))
      .border(1.dp, Color(0x14000000), RoundedCornerShape(18.dp))
      .clickable(interactionSource = interaction, indication = null) { onClick() },
    verticalAlignment = Alignment.CenterVertically
  ) {
    // Image (left).
    Box(modifier = Modifier.width(112.dp).fillMaxHeight()) {
      var loaded by remember { mutableStateOf(false) }
      AsyncImage(
        model = coil.request.ImageRequest.Builder(context)
          .data(creative.imageUrl)
          .crossfade(true)
          .setHeader("User-Agent", "Mozilla/5.0")
          .build(),
        contentDescription = creative.advertiser,
        contentScale = ContentScale.Crop,
        onState = { st ->
          loaded = st is AsyncImagePainter.State.Success
          if (st is AsyncImagePainter.State.Error) imgFailed = true
        },
        modifier = Modifier.fillMaxSize()
      )
      if (!loaded) Box(modifier = Modifier.fillMaxSize().haraanShimmer())
      // "Ad" badge over the image.
      Box(
        modifier = Modifier
          .align(Alignment.TopStart)
          .padding(6.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(Color(0xFFE8C463))
          .padding(horizontal = 5.dp, vertical = 1.dp)
      ) {
        Text("Ad", color = Color(0xFF5C4A12), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
      }
    }
    // Text (right).
    Column(
      modifier = Modifier
        .weight(1f)
        .padding(horizontal = 12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(
          painter = painterResource(id = creative.logoRes),
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(16.dp)
        )
        Text(creative.advertiser, color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
      }
      Spacer(modifier = Modifier.height(3.dp))
      Text(creative.headline, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      if (creative.tagline.isNotBlank()) {
        Text(creative.tagline, color = Color(0xFFA8AEB4), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
    // CTA pill.
    Box(
      modifier = Modifier
        .padding(end = 12.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(Color(0xFF2C2C2E))
        .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
      Text(creative.ctaLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
private fun InfiniteLoopBookPager(
  events: List<EventItem>,
  onEventClick: (EventItem) -> Unit
) {
  if (events.isEmpty()) return

  // Fake infinite loop setup
  val virtualPageCount = Int.MAX_VALUE
  val initialPage = virtualPageCount / 2 - (virtualPageCount / 2 % events.size)
  val pagerState = rememberPagerState(
    initialPage = initialPage,
    pageCount = { virtualPageCount }
  )

  // Auto-scroll loop
  LaunchedEffect(pagerState) {
    while (true) {
      kotlinx.coroutines.delay(3000)
      if (!pagerState.isScrollInProgress) {
        val nextPage = pagerState.currentPage + 1
        pagerState.animateScrollToPage(nextPage)
      }
    }
  }

  HorizontalPager(
    state = pagerState,
    modifier = Modifier
      .fillMaxWidth()
      .wrapContentHeight(),
    contentPadding = PaddingValues(start = 32.dp, end = 48.dp),
    pageSpacing = 0.dp
  ) { page ->
    val actualIndex = page % events.size
    val event = events[actualIndex]

    // Calculate exact relative scroll position (-1.0 to 1.0)
    val pageOffset = (
      (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
    )

    Box(
      modifier = Modifier
        .fillMaxWidth()
        .graphicsLayer {
          if (pageOffset < 0) {
            // Target: Upcoming cards on the right edge.
            // Pull them back to the left dynamically to build a tightly packed stack.
            translationX = pageOffset * size.width * 0.85f
            
            // Scale down sequentially based on distance from focal point
            val scale = 0.88f + (1.0f - 0.88f) * (1f - kotlin.math.abs(pageOffset)).coerceIn(0f, 1f)
            scaleX = scale
            scaleY = scale
          } else {
            // Target: Cards swiped away towards the left side.
            // Let them slide off natively without dragging them back.
            translationX = 0f
            scaleX = 1f
            scaleY = 1f
          }
        }
        // Delivers clean overlapping rendering logic (Front card stays on top)
        .zIndex(if (kotlin.math.abs(pageOffset) < 0.5f) 2f else 1f)
        .padding(top = 4.dp, bottom = 8.dp, start = 6.dp, end = 6.dp)
    ) {
      HaraanEventCard(
        title = event.title,
        date = event.date,
        venue = event.venue,
        price = event.price,
        category = event.category,
        imageUrl = event.imageUrl,
        rating = event.rating,
        onClick = { onEventClick(event) },
        modifier = Modifier.fillMaxWidth()
      )
    }
  }
}

@Composable
private fun ContinueExploringCard(
  title: String,
  subtitle: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  backgroundColor: Color,
  iconColor: Color,
  onClick: () -> Unit
) {
  Card(
    modifier = Modifier
      .width(180.dp)
      .height(72.dp)
      .clickable { onClick() },
    shape = RoundedCornerShape(HaraanRadius.Medium),
    colors = CardDefaults.cardColors(containerColor = HaraanColors.Surface),
    border = BorderStroke(1.dp, HaraanColors.BorderLight),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxSize()
        .padding(HaraanSpacing.Small),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Box(
        modifier = Modifier
          .size(40.dp)
          .background(backgroundColor, RoundedCornerShape(HaraanRadius.Small)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = icon,
          contentDescription = title,
          tint = iconColor,
          modifier = Modifier.size(20.dp)
        )
      }
      Column {
        Text(
          text = title,
          style = HaraanTypography.TitleMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
          color = HaraanColors.TextPrimary
        )
        Text(
          text = subtitle,
          style = HaraanTypography.BodyMedium.copy(fontSize = 11.sp),
          color = HaraanColors.TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}


@Composable
private fun LeaderboardHomeWidget(district: String?) {
  // Real top-ranked player in the user's district (rank #1 from the public board). No more
  // hardcoded "Hariharan • +248 XP" placeholder — falls back to an honest empty state.
  val top by androidx.compose.runtime.produceState<com.haraan.app.data.LeaderboardRow?>(
    initialValue = null, key1 = district
  ) {
    value = if (district.isNullOrBlank()) null
    else runCatching {
      com.haraan.app.data.LeaderboardRepository().fetchBoard("district", district, limit = 1)
    }.getOrNull()?.firstOrNull()
  }

  val place = district?.takeIf { it.isNotBlank() }

  Card(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
      .premiumCardShadow(radius = UnifiedCornerRadius), // 20dp — same as venue content cards
    shape = RoundedCornerShape(UnifiedCornerRadius),
    colors = CardDefaults.cardColors(containerColor = HaraanColors.Surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(HaraanSpacing.Medium),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        // The #1 player's avatar when we have one, else the award icon (line-icon, gold).
        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Color(0xFFFEF3C7)),
          contentAlignment = Alignment.Center
        ) {
          val avatar = com.haraan.app.data.ApiConfig.mediaUrl(top?.avatar)
          if (!avatar.isNullOrBlank()) {
            AsyncImage(
              model = avatar,
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
          } else {
            Icon(
              imageVector = Icons.Outlined.WorkspacePremium,
              contentDescription = null,
              tint = Color(0xFFD4A017),
              modifier = Modifier.size(26.dp)
            )
          }
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Top Player",
            style = HaraanTypography.TitleMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
            color = HaraanColors.TextPrimary
          )
          Spacer(modifier = Modifier.height(2.dp))
          if (top != null) {
            Text(
              text = "${top!!.name}  •  +${top!!.xp} XP",
              style = HaraanTypography.BodyMedium,
              color = HaraanColors.TextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              text = "#${top!!.rank}${place?.let { " in $it" } ?: ""}",
              style = HaraanTypography.LabelSmall.copy(color = HaraanColors.GameHubDeep, fontSize = 10.sp)
            )
          } else {
            Text(
              text = if (place != null) "No ranked players in $place yet" else "Play a ranked match to appear here",
              style = HaraanTypography.BodyMedium,
              color = HaraanColors.TextSecondary,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }

      Spacer(modifier = Modifier.width(12.dp))

      Surface(
        color = HaraanColors.GameHubDeep.copy(alpha = 0.08f),
        shape = RoundedCornerShape(HaraanRadius.Small)
      ) {
        Text(
          text = "View Standings",
          color = HaraanColors.GameHubDeep,
          style = HaraanTypography.LabelSmall.copy(fontSize = 11.sp),
          maxLines = 1,
          softWrap = false,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
      }
    }
  }
}

// "Top players near you" — the real ranked board for the viewer's own district,
// standing in the slot the sponsored ad strip used to hold on GameHub.
//
// Two rules this section must keep:
//  1. It never invents a player. The board is GET /api/leaderboards/{scope}; when
//     nothing comes back the section removes itself rather than render placeholders.
//  2. It never claims "near you" about data that isn't. A district with no ranked
//     players falls back to the all-India board AND retitles itself to say so.
@Composable
private fun TopPlayersNearYouSection(
  district: String?,
  onPlayerClick: (String) -> Unit,
) {
  // `null` while in flight: the section renders nothing until it knows, so the
  // feed never flashes an empty rail that then fills in.
  // second = true when these rows really are the viewer's district.
  val board by androidx.compose.runtime.produceState<Pair<List<com.haraan.app.data.LeaderboardRow>, Boolean>?>(
    initialValue = null, key1 = district
  ) {
    val repo = com.haraan.app.data.LeaderboardRepository()
    val local = if (district.isNullOrBlank()) emptyList()
    else runCatching { repo.fetchBoard("district", district, limit = 10) }.getOrDefault(emptyList())
    value = if (local.isNotEmpty()) local to true
    else runCatching { repo.fetchBoard("india", null, limit = 10) }.getOrDefault(emptyList()) to false
  }

  val rows = board?.first.orEmpty()
  val isNearby = board?.second == true
  if (rows.isEmpty()) return

  Column(modifier = Modifier.fillMaxWidth()) {
    GameHubSectionHeader(
      title = if (isNearby) "Top players near you" else "Top ranked players",
      subtitle = if (isNearby) "$district • ranked this month" else "Across India • ranked this month",
    )
    androidx.compose.foundation.lazy.LazyRow(
      contentPadding = PaddingValues(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 12.dp)
    ) {
      items(rows.size) { i ->
        val row = rows[i]
        TopPlayerCard(
          row = row,
          // Seed rows without a Player ID can't open a profile; the card stays
          // inert rather than pushing a screen that would fail to load.
          onClick = { row.playerId.takeIf { it.isNotBlank() }?.let(onPlayerClick) }
        )
      }
    }
  }
}

// One player in the "Top players near you" rail.
@Composable
private fun TopPlayerCard(
  row: com.haraan.app.data.LeaderboardRow,
  onClick: () -> Unit,
) {
  val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.96f else 1f,
    animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
    label = "topPlayerPress"
  )
  // Medals for the podium, one neutral blue chip for everyone else — the top three
  // read at a glance without inventing a hierarchy among ranks 4-10.
  val (chipBg, chipFg) = when (row.rank) {
    1 -> Color(0xFFFEF3C7) to Color(0xFF92400E)
    2 -> Color(0xFFF1F5F9) to Color(0xFF475569)
    3 -> Color(0xFFFDE8D7) to Color(0xFF9A3412)
    else -> Color(0xFFEFF6FF) to HaraanColors.GameHubDeep
  }

  Card(
    modifier = Modifier
      .width(148.dp)
      .graphicsLayer { scaleX = scale; scaleY = scale }
      .premiumCardShadow(radius = UnifiedCornerRadius)
      .clickable(interactionSource = interaction, indication = null) { onClick() },
    shape = RoundedCornerShape(UnifiedCornerRadius),
    colors = CardDefaults.cardColors(containerColor = HaraanColors.Surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Row(modifier = Modifier.fillMaxWidth()) {
        Surface(color = chipBg, shape = RoundedCornerShape(999.dp)) {
          Text(
            text = "#${row.rank}",
            color = chipFg,
            style = HaraanTypography.LabelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      Box(
        modifier = Modifier
          .size(56.dp)
          .clip(CircleShape)
          .background(Color(0xFFEFF6FF)),
        contentAlignment = Alignment.Center
      ) {
        val avatar = com.haraan.app.data.ApiConfig.mediaUrl(row.avatar)
        // A URL is not a picture: rows carry avatar paths whose file is missing, and
        // AsyncImage draws NOTHING on failure — an empty circle, seen on device.
        // Track the error and fall through to the initial.
        var avatarFailed by remember(avatar) { mutableStateOf(false) }
        if (!avatar.isNullOrBlank() && !avatarFailed) {
          AsyncImage(
            model = avatar,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onError = { avatarFailed = true },
            modifier = Modifier.fillMaxSize().clip(CircleShape)
          )
        } else {
          // Initial, not a stock silhouette — a real name is better identification
          // than a generic avatar, and it can't be mistaken for a photo we have.
          Text(
            text = row.name.trim().take(1).uppercase().ifBlank { "?" },
            color = HaraanColors.GameHubDeep,
            style = HaraanTypography.TitleMedium.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold)
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Text(
        text = row.name.ifBlank { "Unnamed player" },
        color = HaraanColors.TextPrimary,
        style = HaraanTypography.TitleMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center
      )
      Spacer(modifier = Modifier.height(3.dp))
      Text(
        text = "%,d XP".format(row.xp),
        color = HaraanColors.GameHubDeep,
        style = HaraanTypography.LabelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold)
      )
      Text(
        text = if (row.matches == 1) "1 match" else "${row.matches} matches",
        color = HaraanColors.TextSecondary,
        style = HaraanTypography.BodyMedium.copy(fontSize = 11.sp),
        maxLines = 1
      )
    }
  }
}

@Composable
private fun TrendingRowSection(
  events: List<EventItem>,
  onEventClick: (EventItem) -> Unit
) {
  LazyRow(
    contentPadding = PaddingValues(start = 36.dp, end = 24.dp),
    horizontalArrangement = Arrangement.spacedBy(32.dp),
    modifier = Modifier.fillMaxWidth(),
    // The rail's own edge effect is orientation-agnostic — it pulls the top/bottom
    // edges from any vertical component of a drag that lands on these cards, which
    // stretched the rank numbers while the feed underneath was scrolling. The rail
    // keeps its fling; it just no longer draws a stretch.
    overscrollEffect = null
  ) {
    itemsIndexed(events) { index, event ->
      Box(
        modifier = Modifier
          .width(140.dp)
          .height(160.dp)
          .clickable { onEventClick(event) },
        contentAlignment = Alignment.BottomStart
      ) {
        // --- THE POSTER CARD ---
        Card(
          modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(),
          shape = RoundedCornerShape(24.dp),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
          colors = CardDefaults.cardColors(containerColor = Color.Black)
        ) {
          Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
              model = event.imageUrl,
              contentDescription = event.title,
              modifier = Modifier.fillMaxSize(),
              contentScale = ContentScale.Crop
            )

            // Scrim overlay for subtitle readability
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(
                  Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                    startY = 80f
                  )
                )
            )

            Text(
              text = event.title,
              color = Color.White,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              lineHeight = 15.sp,
              maxLines = 2,
              modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 24.dp, end = 8.dp, bottom = 12.dp) // Keeps text safe from number overlap
            )
          }
        }

        // --- THE OUTLINED RANK NUMBER (drop shadow + dark stroke + blue gradient fill) ---
        val rankText = (index + 1).toString()
        val rankFontSize = 96.sp
        val rankOutline = Color(0xB3203A5C) // Soft semi-transparent navy — light, premium edge
        Box(
          modifier = Modifier
            .align(Alignment.BottomStart)
            .offset(x = (-24).dp, y = 14.dp) // Perfect center-gap bleed alignment
            .zIndex(5f) // Keeps it layered firmly over adjacent layout containers
        ) {
          // 1) Shadow caster — this glyph is fully covered by the layers above;
          //    only its soft blurred shadow shows, lifting the number off the page.
          Text(
            text = rankText,
            style = androidx.compose.ui.text.TextStyle(
              fontFamily = Poppins,
              fontSize = rankFontSize,
              fontWeight = FontWeight.Black,
              color = rankOutline,
              shadow = Shadow(
                color = Color(0x33000000),
                offset = Offset(0f, 6f),
                blurRadius = 22f
              )
            )
          )
          // 2) Dark outline — the crisp "blackboard line" around the number.
          Text(
            text = rankText,
            style = androidx.compose.ui.text.TextStyle(
              fontFamily = Poppins,
              fontSize = rankFontSize,
              fontWeight = FontWeight.Black,
              color = rankOutline,
              drawStyle = Stroke(
                width = 6f,
                join = StrokeJoin.Round,
                cap = StrokeCap.Round
              )
            )
          )
          // 3) Vivid blue → white gradient fill on top (stays colorful, no wash-out).
          Text(
            text = rankText,
            style = androidx.compose.ui.text.TextStyle(
              fontFamily = Poppins,
              fontSize = rankFontSize,
              fontWeight = FontWeight.Black,
              brush = Brush.verticalGradient(
                colors = listOf(
                  Color(0xFF1D4ED8), // Deep onwards blue at the top
                  Color(0xFF3B82F6), // Bright mid blue
                  Color(0xFFFFFFFF)  // Crisp white at the baseline
                )
              )
            )
          )
        }
      }
    }
  }
}

@Composable
fun PremiumSegmentedSwitch(
    selectedTab: String,
    onTabSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** On the campaign takeover: translucent track, white pill, accent label. */
    onDark: Boolean = false,
) {
    val tabs = listOf("Events" to "Events", "GameHub" to "Pulse", "Store" to "Store")
    
    // --- COLOR PALETTE ALIGNED WITH YOUR SCREENSHOT ---
    val containerBg = if (onDark) Color.White.copy(alpha = 0.14f) else Color(0xFFF1F5F9)
    val strokeColor = if (onDark) Color.White.copy(alpha = 0.18f) else Color(0xFFE2E8F0)
    // Contrast-checked against the pill fill in both variants.
    val activeText = if (onDark) LocalSectionTheme.current.accentText else LocalSectionTheme.current.onPrimary
    val inactiveText = if (onDark) Color.White.copy(alpha = 0.82f) else Color(0xFF64748B)

    // Flat brand blue — the exact fill of the "Haraan special" band directly below
    // it. This used to be a #3B82F6 → #2563EB vertical gradient, which put two
    // different blues within 20dp of each other and read as a mismatch. One value,
    // one blue: never reintroduce a gradient here without changing the band too.
    // Lane accent: #2563EB by default, the campaign accent while one is live. The band below
    // is swapped for the campaign banner then, so the two never show different blues.
    val activeGradient = SolidColor(if (onDark) Color.White else LocalSectionTheme.current.primary)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 2.dp)
            .height(50.dp) // Perfect ergonomic height matching your app header proportions
            .background(containerBg, RoundedCornerShape(25.dp))
            .border(1.dp, strokeColor, RoundedCornerShape(25.dp))
            .padding(3.dp) // Creates a crisp, precise inset margin for the active pill
    ) {
        val containerWidth = maxWidth
        val tabWidth = containerWidth / tabs.size
        val selectedIndex = tabs.indexOfFirst { it.first == selectedTab }.coerceAtLeast(0)
        // Events and Pulse each draw their OWN switch, so selecting a tab swaps the whole
        // screen and this switch leaves composition. Slide the pill first, then hand off.
        val (shownIndex, select) = rememberSlideThenSelect(selectedIndex, tabs.map { it.first }, onTabSelected)

        val indicatorOffset by animateDpAsState(
            targetValue = tabWidth * shownIndex,
            animationSpec = TabPillSlideSpec,
            label = "PillSliderOffset"
        )

        Box(modifier = Modifier.fillMaxSize()) {
            
            // --- ANIMATED SLIDING ACCENT PILL ---
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(tabWidth)
                    .fillMaxHeight()
                    // Soft drop shadow makes the active choice pop forward visually.
                    // MUST come before the fill: chained after `background()` its
                    // layer painted the ambient shadow OVER the pill, multiplying the
                    // blue down to #1D4EB9 — which is why this no longer matched the
                    // band. Shadow first, then clip, then fill.
                    .shadow(1.dp, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .background(activeGradient)
            )

            // --- INTERACTIVE LABELS LAYER ---
            Row(modifier = Modifier.fillMaxSize()) {
                tabs.forEachIndexed { index, (key, title) ->
                    val isSelected = index == shownIndex

                    // Seamlessly crossfade the text colors
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) activeText else inactiveText,
                        animationSpec = tween(durationMillis = 180),
                        label = "LabelColorTransition"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(22.dp))
                            // Strips away default platform ripples for a high-end customized feel
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { select(index) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            color = textColor,
                            fontSize = 15.sp,
                            // Fixed weight: flipping Bold/Medium mid-slide made the label jump.
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.1.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SportsMiniBadge(emoji: String, label: String, isDarkBackground: Boolean = true) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        Text(text = emoji, fontSize = 24.sp) // Render the emoji directly
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            color = if (isDarkBackground) Color.White.copy(alpha = 0.8f) else Color(0xFF64748B),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

// ─────────────────────────────────────────────
//  PHASE 2 — GAMEHUB SEARCH OVERLAY
//  Full-screen search: recents + trending while idle, then scoped
//  Grounds / Live Matches / Players results as you type. Venues are passed in;
//  live matches are fetched lazily; players are a curated seed for now.
// ─────────────────────────────────────────────
private data class PlayerHit(val name: String, val subtitle: String)

@Composable
private fun GameHubSearchOverlay(
  query: String,
  onQueryChange: (String) -> Unit,
  venues: List<VenueItem>,
  // Location-ordered (nearest first, radius applied) — what the idle rail shows.
  nearbyVenues: List<VenueItem>,
  recents: List<String>,
  onRecentsChange: (List<String>) -> Unit,
  onVenueClick: (VenueItem) -> Unit,
  onMatchClick: (String) -> Unit,
  onDismiss: () -> Unit,
  accent: Color,
) {
  val focus = remember { FocusRequester() }
  LaunchedEffect(Unit) { kotlinx.coroutines.delay(150); runCatching { focus.requestFocus() } }

  val matches by produceState(initialValue = emptyList<com.haraan.app.data.LiveMatchRow>()) {
    value = runCatching { com.haraan.app.data.MatchRepository().getLiveMatches() }.getOrDefault(emptyList())
  }

  val trending = listOf("Box cricket", "Turf near me", "Badminton court", "Football", "Cricket nets")

  val q = query.trim()
  // Real Haraan players from /api/players/find — this list used to be eight hard-coded
  // IPL stars, so a search for a teammate could only ever surface Virat Kohli.
  val searchContext = androidx.compose.ui.platform.LocalContext.current
  val players by produceState(initialValue = emptyList<PlayerHit>(), q) {
    if (q.length < 2) {
      value = emptyList()
      return@produceState
    }
    kotlinx.coroutines.delay(300) // let typing settle before asking the server
    val token = com.haraan.app.data.TokenStore.getSignedInToken(searchContext)
    value = if (token == null) emptyList() else runCatching {
      com.haraan.app.data.PlayerRepository().search(token, q).map { p ->
        PlayerHit(
          name = p.name,
          subtitle = listOfNotNull(p.username?.let { "@$it" }, p.district?.takeIf { it.isNotBlank() })
            .joinToString(" • ").ifBlank { p.playerId },
        )
      }
    }.getOrDefault(emptyList())
  }
  val groundHits = if (q.isBlank()) emptyList()
    else venues.filter { it.title.contains(q, true) || it.location.contains(q, true) || it.category.contains(q, true) }.take(6)
  val matchHits = if (q.isBlank()) emptyList()
    else matches.filter { it.team1.contains(q, true) || it.team2.contains(q, true) || it.venue.contains(q, true) || it.competition.contains(q, true) }.take(6)
  val playerHits = if (q.isBlank()) emptyList() else players.take(6)

  val addRecent = { term: String ->
    val t = term.trim()
    if (t.isNotEmpty()) onRecentsChange((listOf(t) + recents.filter { !it.equals(t, true) }).take(8))
  }
  val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
  var fieldFocused by remember { mutableStateOf(false) }
  val fieldBorder by animateColorAsState(
    if (fieldFocused) accent.copy(alpha = 0.55f) else HaraanColors.BorderLight,
    animationSpec = tween(180), label = "searchBorder"
  )
  // Content rises in once when the sheet opens, then stays put while typing.
  val enter = remember { Animatable(0f) }
  LaunchedEffect(Unit) { enter.animateTo(1f, tween(260, easing = FastOutSlowInEasing)) }
  val liveNow = matches.filter { it.isLive }.take(3)

  Surface(modifier = Modifier.fillMaxSize(), color = HaraanColors.Background) {
    Column(
      modifier = Modifier.fillMaxSize()
        // A faint wash of the section colour behind the search bar, fading into the page.
        .background(Brush.verticalGradient(0f to accent.copy(alpha = 0.09f), 0.22f to HaraanColors.Background))
        .statusBarsPadding()
    ) {
      // ── Search header ──
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Icon(
          imageVector = Icons.Default.ArrowBack,
          contentDescription = "Back",
          tint = HaraanColors.TextPrimary,
          modifier = Modifier.size(44.dp).clip(CircleShape).clickable { onDismiss() }.padding(10.dp)
        )
        Row(
          modifier = Modifier.weight(1f).height(50.dp)
            .shadow(if (fieldFocused) 6.dp else 0.dp, RoundedCornerShape(50), ambientColor = accent.copy(alpha = 0.18f), spotColor = accent.copy(alpha = 0.18f))
            .clip(RoundedCornerShape(50))
            .background(HaraanColors.Surface)
            .border(BorderStroke(1.dp, fieldBorder), RoundedCornerShape(50))
            .padding(start = 16.dp, end = 8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Default.Search, null, tint = if (fieldFocused) accent else HaraanColors.TextMuted, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(10.dp))
          androidx.compose.foundation.text.BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f).focusRequester(focus).onFocusChanged { fieldFocused = it.isFocused },
            singleLine = true,
            textStyle = HaraanTypography.BodyLarge.copy(color = HaraanColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { addRecent(q); keyboard?.hide() }),
            decorationBox = { inner ->
              Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                  Text("Grounds, matches, players", color = HaraanColors.TextMuted, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                inner()
              }
            }
          )
          if (query.isNotEmpty()) {
            Box(
              Modifier.size(32.dp).clip(CircleShape).clickable { onQueryChange("") },
              contentAlignment = Alignment.Center
            ) {
              Box(Modifier.size(20.dp).clip(CircleShape).background(HaraanColors.TextMuted.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Close, "Clear", tint = HaraanColors.TextSecondary, modifier = Modifier.size(13.dp))
              }
            }
          }
        }
      }
      val contentMod = Modifier.fillMaxSize().graphicsLayer {
        alpha = enter.value
        translationY = (1f - enter.value) * 24.dp.toPx()
      }

      if (q.isBlank()) {
        // ── Idle: recents, suggestions, then real things to open ──
        LazyColumn(
          modifier = contentMod,
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
        ) {
          if (recents.isNotEmpty()) {
            item {
              SearchSectionHeader("Recent", action = "Clear", accent = accent) { onRecentsChange(emptyList()) }
            }
            item {
              SearchGroup {
                recents.take(5).forEachIndexed { i, term ->
                  if (i > 0) SearchRowDivider(start = 48.dp)
                  RecentSearchRow(term, onClick = { onQueryChange(term) }, onRemove = { onRecentsChange(recents.filter { it != term }) })
                }
              }
            }
          }
          item { SearchSectionHeader("Try searching") }
          item {
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            androidx.compose.foundation.layout.FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              trending.forEach { term -> SearchChip(text = term, icon = searchTermIcon(term), accent = accent, onClick = { onQueryChange(term) }) }
            }
          }
          if (liveNow.isNotEmpty()) {
            item { SearchSectionHeader("Live now", count = liveNow.size) }
            item {
              // Bleed the rail to the screen edges so cards scroll in from off-screen.
              LazyRow(
                modifier = Modifier.layout { m, c ->
                  val bleed = 16.dp.roundToPx()
                  val p = m.measure(c.copy(maxWidth = c.maxWidth + bleed * 2))
                  layout(c.maxWidth, p.height) { p.place(-bleed, 0) }
                },
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                items(liveNow, key = { it.id }) { m -> SearchLiveCard(m) { onMatchClick(m.id) } }
              }
            }
          }
          if (nearbyVenues.isNotEmpty()) {
            item { SearchSectionHeader("Grounds near you") }
            item {
              LazyRow(
                modifier = Modifier.layout { m, c ->
                  val bleed = 16.dp.roundToPx()
                  val p = m.measure(c.copy(maxWidth = c.maxWidth + bleed * 2))
                  layout(c.maxWidth, p.height) { p.place(-bleed, 0) }
                },
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
              ) {
                items(nearbyVenues.take(8)) { v -> SearchGroundCard(v) { onVenueClick(v) } }
              }
            }
          }
        }
      } else if (groundHits.isEmpty() && matchHits.isEmpty() && playerHits.isEmpty()) {
        // ── Empty state ──
        Column(
          contentMod.padding(horizontal = 40.dp).imePadding(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center
        ) {
          Box(Modifier.size(64.dp).clip(CircleShape).background(HaraanColors.Surface).border(1.dp, HaraanColors.BorderLight, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Search, null, tint = HaraanColors.TextMuted, modifier = Modifier.size(28.dp))
          }
          Spacer(Modifier.height(16.dp))
          Text("Nothing for “$q”", color = HaraanColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
          Spacer(Modifier.height(4.dp))
          Text("Check the spelling, or search a ground, team or player name.", color = HaraanColors.TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 18.sp)
        }
      } else {
        // ── Scoped results ──
        LazyColumn(
          modifier = contentMod,
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
        ) {
          if (groundHits.isNotEmpty()) {
            item { SearchSectionHeader("Grounds", count = groundHits.size) }
            item {
              SearchGroup {
                groundHits.forEachIndexed { i, v ->
                  if (i > 0) SearchRowDivider(start = 76.dp)
                  VenueResultRow(v, q, accent) { addRecent(q); onVenueClick(v) }
                }
              }
            }
          }
          if (matchHits.isNotEmpty()) {
            item { SearchSectionHeader("Matches", count = matchHits.size) }
            item {
              SearchGroup {
                matchHits.forEachIndexed { i, m ->
                  if (i > 0) SearchRowDivider()
                  MatchResultRow(m, q, accent) { addRecent(q); onMatchClick(m.id) }
                }
              }
            }
          }
          if (playerHits.isNotEmpty()) {
            item { SearchSectionHeader("Players", count = playerHits.size) }
            item {
              SearchGroup {
                playerHits.forEachIndexed { i, p ->
                  if (i > 0) SearchRowDivider(start = 70.dp)
                  PlayerResultRow(p, q, accent) { addRecent(p.name) }
                }
              }
            }
          }
        }
      }
    }
  }
}

/** Bolds and tints the part of [text] the user typed, so it's clear why a row matched. */
private fun highlightMatch(text: String, q: String, accent: Color): androidx.compose.ui.text.AnnotatedString = buildAnnotatedString {
  val at = if (q.isBlank()) -1 else text.indexOf(q, ignoreCase = true)
  if (at < 0) { append(text); return@buildAnnotatedString }
  append(text.substring(0, at))
  pushStyle(androidx.compose.ui.text.SpanStyle(color = accent, fontWeight = FontWeight.ExtraBold))
  append(text.substring(at, at + q.length))
  pop()
  append(text.substring(at + q.length))
}

/** Live score card for the search rail — batting side on top, real score and overs, team icons. */
@Composable
private fun SearchLiveCard(m: com.haraan.app.data.LiveMatchRow, onClick: () -> Unit) {
  val battingSecond = m.battingTeam == 2
  data class Side(val name: String, val score: String, val overs: String, val icon: String)
  val one = Side(m.team1, m.score1, m.overs1, m.team1Logo.ifBlank { m.team1Emblem })
  val two = Side(m.team2, m.score2, m.overs2, m.team2Logo.ifBlank { m.team2Emblem })
  val top = if (battingSecond) two else one
  val bot = if (battingSecond) one else two
  val pulse = rememberInfiniteTransition(label = "liveCardPulse")
  val dot by pulse.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "liveCardDot")

  Column(
    Modifier.width(264.dp)
      .shadow(3.dp, RoundedCornerShape(18.dp), ambientColor = Color(0x140F172A), spotColor = Color(0x140F172A))
      .clip(RoundedCornerShape(18.dp))
      .background(HaraanColors.Surface)
      .border(1.dp, HaraanColors.BorderLight, RoundedCornerShape(18.dp))
      .clickable { onClick() }
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Row(
        Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFDECEC)).padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Box(Modifier.size(6.dp).graphicsLayer { alpha = dot }.clip(CircleShape).background(Color(0xFFE53935)))
        Text("LIVE", color = Color(0xFFC62828), fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
      }
      Spacer(Modifier.width(8.dp))
      Text(m.competition, color = HaraanColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    listOf(top to true, bot to false).forEach { (s, batting) ->
      val yetToBat = !batting && hasNotBatted(s.score, s.overs)
      Row(verticalAlignment = Alignment.CenterVertically) {
        TeamLogo(team = com.haraan.app.ui.matches.teamShortCode(s.name), logoUrl = s.icon, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(10.dp))
        Text(
          s.name, color = if (batting) HaraanColors.TextPrimary else HaraanColors.TextSecondary,
          fontSize = 14.sp, fontWeight = if (batting) FontWeight.ExtraBold else FontWeight.SemiBold,
          maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        if (yetToBat) {
          Text("Yet to bat", color = HaraanColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        } else {
          Text(s.score.ifBlank { "0" }, color = if (batting) HaraanColors.TextPrimary else HaraanColors.TextSecondary, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
          if (s.overs.isNotBlank()) {
            Spacer(Modifier.width(4.dp))
            Text("(${s.overs})", color = HaraanColors.TextMuted, fontSize = 11.sp)
          }
        }
      }
    }
    if (m.venue.isNotBlank()) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.LocationOn, null, tint = HaraanColors.TextMuted, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(4.dp))
        Text(m.venue, color = HaraanColors.TextMuted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
  }
}

/** Photo-first ground card for the search rail. Price only for bookable venues that have one. */
@Composable
private fun SearchGroundCard(v: VenueItem, onClick: () -> Unit) {
  Column(
    Modifier.width(196.dp)
      .shadow(3.dp, RoundedCornerShape(18.dp), ambientColor = Color(0x140F172A), spotColor = Color(0x140F172A))
      .clip(RoundedCornerShape(18.dp))
      .background(HaraanColors.Surface)
      .clickable { onClick() }
  ) {
    Box(Modifier.fillMaxWidth().height(124.dp).background(HaraanColors.BorderLight)) {
      AsyncImage(model = v.imageUrl, contentDescription = v.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
      val rating = v.rating.toFloatOrNull()
      if (rating != null && rating > 0f) {
        Row(
          Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.94f)).padding(horizontal = 7.dp, vertical = 3.dp),
          verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
          Icon(Icons.Default.Star, null, tint = Color(0xFFF59E0B), modifier = Modifier.size(12.dp))
          Text(v.rating, color = HaraanColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(v.title, color = HaraanColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(v.location, color = HaraanColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
      if (v.bookable && v.price > 0) {
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
          Text("₹${v.price}", color = HaraanColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
          Text(" /hr", color = HaraanColors.TextMuted, fontSize = 11.sp, modifier = Modifier.padding(bottom = 2.dp))
        }
      }
    }
  }
}

private fun searchTermIcon(term: String): androidx.compose.ui.graphics.vector.ImageVector {
  val t = term.lowercase()
  return when {
    "cricket" in t -> Icons.Default.SportsCricket
    "badminton" in t -> Icons.Default.SportsTennis
    "football" in t -> Icons.Default.SportsSoccer
    "near" in t -> Icons.Outlined.LocationOn
    "turf" in t -> Icons.Default.Grass
    else -> Icons.Default.Search
  }
}

@Composable
private fun SearchSectionHeader(text: String, count: Int? = null, action: String? = null, accent: Color = HaraanColors.TextSecondary, onAction: () -> Unit = {}) {
  Row(
    Modifier.fillMaxWidth().padding(start = 4.dp, top = 20.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(text.uppercase(), color = HaraanColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
    if (count != null) {
      Spacer(Modifier.width(6.dp))
      Text("$count", color = HaraanColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
    Spacer(Modifier.weight(1f))
    if (action != null) {
      Text(
        action, color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onAction() }.padding(horizontal = 6.dp, vertical = 2.dp)
      )
    }
  }
}

/** One white card holding several rows, split by hairlines — reads as a list, not a pile of boxes. */
@Composable
private fun SearchGroup(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
  Column(
    Modifier.fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .background(HaraanColors.Surface)
      .border(1.dp, HaraanColors.BorderLight, RoundedCornerShape(18.dp)),
    content = content
  )
}

@Composable
private fun SearchRowDivider(start: androidx.compose.ui.unit.Dp = 16.dp) {
  androidx.compose.material3.HorizontalDivider(
    modifier = Modifier.padding(start = start),
    color = HaraanColors.BorderLight.copy(alpha = 0.8f),
    thickness = 1.dp
  )
}

@Composable
private fun RecentSearchRow(term: String, onClick: () -> Unit, onRemove: () -> Unit) {
  Row(
    Modifier.fillMaxWidth().clickable { onClick() }.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(Icons.Default.History, null, tint = HaraanColors.TextMuted, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(14.dp))
    Text(term, color = HaraanColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    Icon(
      Icons.Default.Close, "Remove $term", tint = HaraanColors.TextMuted,
      modifier = Modifier.size(40.dp).clip(CircleShape).clickable { onRemove() }.padding(12.dp)
    )
  }
}

@Composable
private fun SearchChip(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, accent: Color, onClick: () -> Unit) {
  Row(
    modifier = Modifier.height(38.dp).clip(RoundedCornerShape(50)).background(HaraanColors.Surface)
      .border(1.dp, HaraanColors.BorderLight, RoundedCornerShape(50)).clickable { onClick() }
      .padding(start = 12.dp, end = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(7.dp)
  ) {
    Icon(icon, null, tint = accent, modifier = Modifier.size(16.dp))
    Text(text, color = HaraanColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
  }
}

@Composable
private fun VenueResultRow(venue: VenueItem, q: String, accent: Color, onClick: () -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    AsyncImage(model = venue.imageUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(HaraanColors.BorderLight))
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(highlightMatch(venue.title, q, accent), color = HaraanColors.TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      // distance can arrive as the literal string "null" from older payloads — never print it.
      val sub = listOf(venue.location, venue.distance).filter { it.isNotBlank() && !it.equals("null", true) }.joinToString(" · ")
      if (sub.isNotBlank()) Text(highlightMatch(sub, q, accent), color = HaraanColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val rating = venue.rating.toFloatOrNull()
    if (rating != null && rating > 0f) {
      Row(
        Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFFF7E6)).padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        Icon(Icons.Default.Star, null, tint = Color(0xFFF59E0B), modifier = Modifier.size(12.dp))
        Text(venue.rating, color = Color(0xFF92400E), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
      }
    } else {
      Icon(Icons.Default.ChevronRight, null, tint = HaraanColors.TextMuted, modifier = Modifier.size(20.dp))
    }
  }
}

@Composable
private fun MatchResultRow(m: com.haraan.app.data.LiveMatchRow, q: String, accent: Color, onClick: () -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(highlightMatch("${m.team1} vs ${m.team2}", q, accent), color = HaraanColors.TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      val sub = listOf(m.competition, m.venue).filter { it.isNotBlank() }.joinToString(" · ")
      if (sub.isNotBlank()) Text(highlightMatch(sub, q, accent), color = HaraanColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (m.isLive) {
      val pulse = rememberInfiniteTransition(label = "livePulse")
      val dot by pulse.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "liveDot")
      Row(
        Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFDECEC)).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)
      ) {
        Box(Modifier.size(6.dp).graphicsLayer { alpha = dot }.clip(CircleShape).background(Color(0xFFE53935)))
        Text("LIVE", color = Color(0xFFC62828), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
      }
    } else {
      Icon(Icons.Default.ChevronRight, null, tint = HaraanColors.TextMuted, modifier = Modifier.size(20.dp))
    }
  }
}

@Composable
private fun PlayerResultRow(p: PlayerHit, q: String, accent: Color, onClick: () -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(accent.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
      Text(p.name.take(1).uppercase(), color = accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(highlightMatch(p.name, q, accent), color = HaraanColors.TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(p.subtitle, color = HaraanColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}


// ── All venues ("See all" from Pulse) ───────────────────────────────────────────────────────────

private enum class VenueSort(val label: String) { Nearest("Nearest first"), PriceLow("Price: low to high"), Rating("Top rated") }

/** Venue hearts, kept on this phone. */
private object VenueFavourites {
  private const val PREFS = "venue_favourites"
  fun load(ctx: android.content.Context): Set<String> =
    ctx.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getStringSet("ids", emptySet()).orEmpty().toSet()
  fun save(ctx: android.content.Context, ids: Set<String>) {
    ctx.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit().putStringSet("ids", ids).apply()
  }
}

/**
 * The full venue list behind Pulse's "See all". Laid out like a venues tab: search on top, a row
 * of filter keys (sort, sport, favourites, offers), count tabs with a green underline, then one
 * full-width card per venue.
 */
@Composable
private fun AllVenuesScreen(
  venues: List<VenueItem>,
  place: String,
  sports: List<String>,
  selectedSport: String,
  onSportSelected: (String) -> Unit,
  onVenueClick: (VenueItem) -> Unit,
  onBack: () -> Unit,
) {
  val ctx = LocalContext.current
  var sort by remember { mutableStateOf(VenueSort.Nearest) }
  var favouritesOnly by remember { mutableStateOf(false) }
  var offersOnly by remember { mutableStateOf(false) }
  var sortMenu by remember { mutableStateOf(false) }
  var sportMenu by remember { mutableStateOf(false) }
  var query by remember { mutableStateOf("") }
  var tab by remember { mutableStateOf(0) } // 0 all, 1 bookable, 2 listed
  var favs by remember { mutableStateOf(VenueFavourites.load(ctx)) }

  // The list runs edge to edge under a white header: dark status-bar icons, or they vanish.
  val dialogView = androidx.compose.ui.platform.LocalView.current
  androidx.compose.runtime.SideEffect {
    (dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { w ->
      androidx.core.view.WindowCompat.getInsetsController(w, dialogView).isAppearanceLightStatusBars = true
    }
  }

  // Search + favourites + offers + sort first; the tabs then split what's left.
  val base = remember(venues, sort, favouritesOnly, offersOnly, query, favs) {
    val q = query.trim()
    venues
      .filter { q.isEmpty() || it.title.contains(q, true) || it.location.contains(q, true) }
      .filter { !favouritesOnly || it.id in favs }
      // No venue carries an offer yet — the key stays honest and shows none.
      .filter { !offersOnly }
      .let { list ->
        when (sort) {
          VenueSort.Nearest -> list
          VenueSort.PriceLow -> list.sortedWith(compareBy<VenueItem> { it.price <= 0 }.thenBy { it.price })
          VenueSort.Rating -> list.sortedByDescending { it.rating.toFloatOrNull() ?: 0f }
        }
      }
  }
  val bookableCount = base.count { it.bookable }
  val listedCount = base.size - bookableCount
  val shown = when (tab) {
    1 -> base.filter { it.bookable }
    2 -> base.filterNot { it.bookable }
    else -> base
  }

  fun sportLabel(key: String) = when (key) {
    "All" -> "Sport & Availability"
    "table_tennis" -> "Table tennis"
    else -> key.replaceFirstChar { it.uppercase() }
  }
  val green = PulseGreen

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFFF3F4F6))
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .shadow(2.dp, RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp))
        .background(Color.White, RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp))
        .statusBarsPadding()
    ) {
      // Back + title.
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 4.dp, end = 16.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onBack) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = HaraanColors.TextPrimary)
        }
        Column(modifier = Modifier.weight(1f)) {
          Text("Venues", color = HaraanColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp)
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.LocationOn, contentDescription = null, tint = PulseGreen, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(3.dp))
            Text(
              text = if (place.isNotBlank()) place else "Near you",
              color = HaraanColors.TextSecondary,
              fontSize = 12.5.sp,
            )
          }
        }
      }

      // Search.
      Row(
        modifier = Modifier
          .padding(start = 16.dp, end = 16.dp, top = 8.dp)
          .fillMaxWidth()
          .height(44.dp)
          .background(Color(0xFFF3F4F6), RoundedCornerShape(12.dp))
          .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Filled.Search, contentDescription = null, tint = HaraanColors.TextMuted, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
          if (query.isEmpty()) {
            Text("Search venue or area", color = HaraanColors.TextMuted, fontSize = 14.sp)
          }
          androidx.compose.foundation.text.BasicTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = HaraanColors.TextPrimary, fontSize = 14.sp),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(green),
            modifier = Modifier.fillMaxWidth(),
          )
        }
        if (query.isNotEmpty()) {
          Icon(
            Icons.Filled.Close,
            contentDescription = "Clear",
            tint = HaraanColors.TextMuted,
            modifier = Modifier.size(20.dp).clip(CircleShape).clickable { query = "" },
          )
        }
      }

      // Filter keys.
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(start = 16.dp, end = 16.dp, top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box {
          FilterKey(active = sort != VenueSort.Nearest, onClick = { sortMenu = true }, square = true) {
            Icon(
              Icons.Filled.SwapVert,
              contentDescription = "Sort",
              tint = if (sort != VenueSort.Nearest) Color.White else HaraanColors.TextPrimary,
              modifier = Modifier.size(18.dp),
            )
          }
          DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
            VenueSort.entries.forEach { s ->
              DropdownMenuItem(
                text = { Text(s.label, fontWeight = if (s == sort) FontWeight.Bold else FontWeight.Normal) },
                onClick = { sort = s; sortMenu = false },
              )
            }
          }
        }
        Box {
          FilterKey(active = selectedSport != "All", onClick = { sportMenu = true }) {
            Text(
              sportLabel(selectedSport),
              color = if (selectedSport != "All") Color.White else HaraanColors.TextPrimary,
              fontSize = 13.5.sp,
              fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.width(4.dp))
            Icon(
              Icons.Filled.KeyboardArrowDown,
              contentDescription = null,
              tint = if (selectedSport != "All") Color.White else HaraanColors.TextPrimary,
              modifier = Modifier.size(17.dp),
            )
          }
          DropdownMenu(expanded = sportMenu, onDismissRequest = { sportMenu = false }) {
            sports.forEach { key ->
              DropdownMenuItem(
                text = { Text(if (key == "All") "All sports" else sportLabel(key), fontWeight = if (key == selectedSport) FontWeight.Bold else FontWeight.Normal) },
                onClick = { onSportSelected(key); sportMenu = false },
              )
            }
          }
        }
        FilterKey(active = favouritesOnly, onClick = { favouritesOnly = !favouritesOnly }) {
          Icon(
            if (favouritesOnly) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = null,
            tint = if (favouritesOnly) Color.White else Color(0xFFEF4444),
            modifier = Modifier.size(15.dp),
          )
          Spacer(Modifier.width(5.dp))
          Text("Favourites", color = if (favouritesOnly) Color.White else HaraanColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
        }
        FilterKey(active = offersOnly, onClick = { offersOnly = !offersOnly }) {
          Text("Offers", color = if (offersOnly) Color.White else HaraanColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
        }
      }

      // Count tabs with a sliding green underline.
      val tabs = listOf("Venues (${base.size})", "Bookable ($bookableCount)", "Listed ($listedCount)")
      androidx.compose.material3.ScrollableTabRow(
        selectedTabIndex = tab,
        containerColor = Color.Transparent,
        edgePadding = 8.dp,
        divider = {},
        indicator = { positions ->
          if (tab < positions.size) {
            Box(
              Modifier
                .then(with(androidx.compose.material3.TabRowDefaults) { Modifier.tabIndicatorOffset(positions[tab]) })
                .height(3.dp)
                .padding(horizontal = 10.dp)
                .background(green, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
            )
          }
        },
        modifier = Modifier.padding(top = 2.dp),
      ) {
        tabs.forEachIndexed { i, label ->
          androidx.compose.material3.Tab(
            selected = tab == i,
            onClick = { tab = i },
            text = {
              Text(
                label,
                fontSize = 14.sp,
                fontWeight = if (tab == i) FontWeight.Bold else FontWeight.Medium,
                color = if (tab == i) green else HaraanColors.TextSecondary,
              )
            },
          )
        }
      }
    }

    if (shown.isEmpty()) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(top = 80.dp, start = 32.dp, end = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          when {
            offersOnly -> "No offers near you right now"
            favouritesOnly -> "No favourites yet"
            else -> "No venues match"
          },
          color = HaraanColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold,
        )
        Text(
          when {
            offersOnly -> "Venue offers will show up here."
            favouritesOnly -> "Tap the heart on a venue to keep it here."
            else -> "Try another sport or clear a filter."
          },
          color = HaraanColors.TextSecondary,
          fontSize = 14.sp,
          modifier = Modifier.padding(top = 4.dp),
        )
      }
    } else {
      androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        items(shown, key = { it.id }) { v ->
          AllVenueCard(
            venue = v,
            favourite = v.id in favs,
            onFavourite = {
              favs = if (v.id in favs) favs - v.id else favs + v.id
              VenueFavourites.save(ctx, favs)
            },
            onClick = { onVenueClick(v) },
          )
        }
      }
    }
  }
}

/** One key in the All venues filter row: white with a hairline, solid Pulse green when on. */
@Composable
private fun FilterKey(
  active: Boolean,
  onClick: () -> Unit,
  square: Boolean = false,
  content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
  val shape = RoundedCornerShape(10.dp)
  Row(
    modifier = Modifier
      .height(36.dp)
      .then(if (square) Modifier.width(42.dp) else Modifier)
      .clip(shape)
      .background(if (active) PulseGreen else Color.White)
      .border(1.dp, if (active) PulseGreen else Color(0xFFE1E3E8), shape)
      .clickable { onClick() }
      .padding(horizontal = if (square) 0.dp else 13.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
    content = content,
  )
}

/**
 * A full-width venue card: the photo inset with its own corners, "Bookable" tag top-left, heart
 * top-right, sports bottom-left, "TOP RATED" bottom-right; then name with a green rating chip,
 * the area with distance, and "Price Starting From · INR N Onwards" under a hairline.
 */
@Composable
private fun AllVenueCard(venue: VenueItem, favourite: Boolean, onFavourite: () -> Unit, onClick: () -> Unit) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(if (pressed) 0.985f else 1f, spring(dampingRatio = 0.72f, stiffness = 380f), label = "allVenuePress")
  val heartScale by animateFloatAsState(if (favourite) 1f else 0.92f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "heart")
  val cardShape = RoundedCornerShape(16.dp)
  val rating = venue.rating.toFloatOrNull()?.takeIf { it > 0f }
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .graphicsLayer { scaleX = scale; scaleY = scale }
      .shadow(2.dp, cardShape, ambientColor = Color.Black.copy(alpha = 0.05f), spotColor = Color.Black.copy(alpha = 0.08f))
      .clip(cardShape)
      .background(Color.White)
      .border(1.dp, Color(0xFFECEDF0), cardShape)
      .clickable(interactionSource = interaction, indication = null) { onClick() }
      .padding(6.dp)
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(184.dp)
        .clip(RoundedCornerShape(12.dp))
    ) {
      VenuePhotoCarousel(
        images = venue.images,
        contentDescription = venue.title,
        sport = venue.category,
        modifier = Modifier.fillMaxSize(),
      )
      // Soft top shade so the tag and heart read on bright photos.
      Box(
        Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth()
          .height(64.dp)
          .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent)))
      )
      if (venue.bookable) {
        Row(
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(10.dp)
            .background(Color.White, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(Modifier.size(6.dp).background(PulseGreen, CircleShape))
          Spacer(Modifier.width(5.dp))
          Text("Bookable", color = PulseGreenInk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
      }
      // Heart: outline when off, filled red when kept.
      Icon(
        imageVector = if (favourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
        contentDescription = if (favourite) "Remove from favourites" else "Add to favourites",
        tint = if (favourite) Color(0xFFEF4444) else Color.White,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(4.dp)
          .size(40.dp)
          .clip(CircleShape)
          .clickable { onFavourite() }
          .padding(9.dp)
          .graphicsLayer { scaleX = heartScale; scaleY = heartScale },
      )
      // Sports played, bottom-left: two glyphs split by a thin bar, then "+N More".
      val distinct = venue.sports.ifEmpty { listOf(venue.category) }
        .filter { it.isNotBlank() }
        .distinctBy { sportGlyphKey(it) }
      if (distinct.isNotEmpty()) {
        val extra = distinct.size - distinct.take(2).size
        Row(
          modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(start = 10.dp, bottom = 10.dp)
            .background(Color.Black.copy(alpha = 0.42f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          distinct.take(2).forEachIndexed { i, s ->
            if (i > 0) {
              Box(
                Modifier
                  .padding(horizontal = 7.dp)
                  .width(1.dp)
                  .height(13.dp)
                  .background(Color.White.copy(alpha = 0.6f))
              )
            }
            Icon(venueSportIcon(s), contentDescription = s, tint = Color.White, modifier = Modifier.size(15.dp))
          }
          if (extra > 0) {
            Text(
              "+$extra More",
              color = Color.White,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(start = 7.dp),
            )
          }
        }
      }
      if (rating != null && rating >= 4.5f) {
        Text(
          text = "TOP RATED",
          color = Color.White,
          fontSize = 10.5.sp,
          fontWeight = FontWeight.SemiBold,
          letterSpacing = 0.8.sp,
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(10.dp)
            .background(Color(0xFF3F3F46).copy(alpha = 0.78f), RoundedCornerShape(5.dp))
            .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
            .padding(horizontal = 9.dp, vertical = 3.dp),
        )
      }
    }

    Column(modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 11.dp, bottom = 4.dp)) {
      Row(verticalAlignment = Alignment.Top) {
        Text(
          text = venue.title,
          color = HaraanColors.TextPrimary,
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold,
          lineHeight = 21.sp,
          letterSpacing = (-0.1).sp,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        if (rating != null) {
          Spacer(Modifier.width(10.dp))
          Row(
            modifier = Modifier
              .background(PulseGreenTint, RoundedCornerShape(6.dp))
              .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Filled.Star, contentDescription = null, tint = PulseGreen, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(3.dp))
            Text(venue.rating, color = PulseGreen, fontSize = 13.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
      val area = venue.location.trim().takeUnless { it.equals("null", true) }.orEmpty()
      val dist = venue.distance.trim().takeUnless { it.isBlank() || it.equals("null", true) }
      val whereLine = when {
        area.isNotBlank() && dist != null -> "$area (~$dist)"
        area.isNotBlank() -> area
        dist != null -> "~$dist away"
        else -> ""
      }
      if (whereLine.isNotBlank()) {
        Text(
          text = whereLine,
          color = Color(0xFF6B7280),
          fontSize = 13.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(top = 3.dp),
        )
      }
      Box(
        Modifier
          .padding(top = 11.dp, bottom = 9.dp)
          .fillMaxWidth()
          .height(1.dp)
          .background(Color(0xFFEDEEF1))
      )
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (venue.bookable && venue.price > 0) {
          Text("Starting from", color = Color(0xFF6B7280), fontSize = 13.sp, modifier = Modifier.weight(1f))
          Text("₹${venue.price}", color = HaraanColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
          Text(" onwards", color = Color(0xFF6B7280), fontSize = 12.5.sp)
        } else if (venue.bookable) {
          Text("Starting from", color = Color(0xFF6B7280), fontSize = 13.sp, modifier = Modifier.weight(1f))
          Text("See slots", color = PulseGreen, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        } else {
          Text("Not bookable online", color = Color(0xFF6B7280), fontSize = 13.sp, modifier = Modifier.weight(1f))
          Text("View details", color = PulseGreen, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }
}

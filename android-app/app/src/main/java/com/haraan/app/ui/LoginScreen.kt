package com.haraan.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
// Aliased: this file already has a `Stroke` colour constant for hairline borders.
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.platform.LocalView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowInsetsControllerCompat
import com.haraan.app.ui.animations.pressScale
import coil.compose.AsyncImage
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import com.haraan.app.data.ApiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.haraan.app.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import com.haraan.app.ui.theme.HaraanColors
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity

// Login sheet expand/collapse: settles quickly with no bounce, like a system bottom sheet.
private val SheetSpring = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 380f)

@Composable
fun LoginRoute(
    onSkipClick: () -> Unit = {},
    onLoginSuccess: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    // "Add account" reuses this screen over a running session: the corner button cancels
    // rather than entering guest mode, and Google must offer EVERY account on the phone —
    // the quiet first pass only lists accounts already signed in here, i.e. the one the
    // user is trying to add a second account beside.
    skipLabel: String = "Skip",
    pickAnyGoogleAccount: Boolean = false,
    viewModel: LoginViewModel = viewModel()
) {
    // Every visit to this screen starts clean. The ViewModel is retained by the host and
    // survives the screen, so without this a previous sign-in's `stage = Success` is still
    // in it and the confirmation panel renders for a session that already ended — the
    // sign-out hang. See LoginViewModel.resetForNewSignIn().
    //
    // Deliberately `remember`, not `LaunchedEffect`: remember runs DURING composition, so
    // the reset lands before the first state read below. A LaunchedEffect would run after
    // the first frame and flash the stale panel on the way in. Keyed on the ViewModel so it
    // re-runs when the screen is genuinely re-entered, never on a plain recomposition.
    remember(viewModel) { viewModel.resetForNewSignIn() }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    // Firebase phone-auth needs an Activity for its app-check (reCAPTCHA / Play Integrity).
    val activity = context as? android.app.Activity

    // ── "Welcome back — Continue as …" ───────────────────────────────────────────────
    // Accounts this phone was signed in to, minus any already signed in now (the "Add
    // account" path opens this screen over a live session). One tap, no code.
    val authRepo = remember { com.haraan.app.data.HaraanAuthRepository() }
    fun loadRemembered(): List<com.haraan.app.data.RememberedAccount> {
        val signedIn = com.haraan.app.data.AccountStore.accounts(context).map { it.playerId }.toSet()
        return com.haraan.app.data.RememberedAccounts.all(context).filterNot { it.playerId in signedIn }
    }
    var remembered by remember { mutableStateOf(loadRemembered()) }
    var showContinue by remember { mutableStateOf(remembered.isNotEmpty()) }
    var quickBusy by remember { mutableStateOf<String?>(null) }
    var quickError by remember { mutableStateOf<String?>(null) }
    // Never offer a card that would only fail: ask the server which keys still work. Offline,
    // keep them all — a tap then says so.
    LaunchedEffect(Unit) {
        val list = remembered
        if (list.isEmpty()) return@LaunchedEffect
        val check = authRepo.checkQuickTokens(list.map { it.quickToken }) ?: return@LaunchedEffect
        if (!check.enabled) {
            com.haraan.app.data.RememberedAccounts.clear(context)
        } else {
            list.forEachIndexed { i, a ->
                if (check.valid.getOrNull(i) == false) com.haraan.app.data.RememberedAccounts.removeByToken(context, a.quickToken)
            }
        }
        remembered = loadRemembered()
        if (remembered.isEmpty()) showContinue = false
    }

    if (showContinue && remembered.isNotEmpty()) {
        ContinueAsScreen(
            accounts = remembered,
            busyPlayerId = quickBusy,
            error = quickError,
            skipLabel = skipLabel,
            onContinue = { account ->
                quickBusy = account.playerId
                quickError = null
                scope.launch {
                    when (val r = authRepo.quickLogin(account.quickToken)) {
                        is com.haraan.app.data.QuickLoginOutcome.SignedIn -> {
                            // The old key is burned server-side; keep the fresh one.
                            if (r.nextQuickToken != null) {
                                com.haraan.app.data.RememberedAccounts.upsert(
                                    context,
                                    account.copy(
                                        quickToken = r.nextQuickToken,
                                        sessionHash = com.haraan.app.data.RememberedAccounts.hashOf(r.token),
                                        lastUsedAt = System.currentTimeMillis(),
                                    ),
                                )
                            } else {
                                com.haraan.app.data.RememberedAccounts.remove(context, account.playerId)
                            }
                            quickBusy = null
                            onLoginSuccess(r.token)
                        }
                        is com.haraan.app.data.QuickLoginOutcome.Failed -> {
                            quickBusy = null
                            if (!r.keep) {
                                com.haraan.app.data.RememberedAccounts.remove(context, account.playerId)
                                remembered = loadRemembered()
                                if (remembered.isEmpty()) {
                                    showContinue = false
                                    android.widget.Toast.makeText(context, r.message, android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                            quickError = r.message
                        }
                    }
                }
            },
            onRemove = { account ->
                com.haraan.app.data.RememberedAccounts.remove(context, account.playerId)
                scope.launch { authRepo.forgetQuickToken(account.quickToken) }
                remembered = loadRemembered()
                quickError = null
                if (remembered.isEmpty()) showContinue = false
            },
            onUseAnother = { quickError = null; showContinue = false },
            onSkip = onSkipClick,
            modifier = modifier,
        )
        return
    }

    LoginScreen(
        uiState = uiState,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onNameChange = viewModel::onNameChange,
        onSignUpToggle = viewModel::setSignUp,
        onSubmitClick = { viewModel.signInWithPassword(onLoginSuccess) },
        onExitForm = viewModel::clearMessages,
        onPhoneChange = viewModel::onPhoneChange,
        onOtpChange = viewModel::onOtpChange,
        // "Continue with phone": drive Firebase phone-auth (needs an Activity), then the VM
        // hands the resulting Firebase token to the backend for an app JWT.
        onSendPhoneCode = {
            if (activity != null) viewModel.sendPhoneCode(activity, onLoginSuccess)
            else viewModel.onGoogleError("Phone sign-in isn't available here.")
        },
        onVerifyPhoneCode = { viewModel.verifyPhoneCode(onLoginSuccess) },
        onResetPhone = viewModel::resetPhone,
        // Reset lives on the website (same accounts, same mail) — no app-side twin
        // to keep in sync. Opens externally so the login screen keeps its state.
        onForgotPasswordClick = {
            runCatching {
                context.startActivity(
                    android.content.Intent(
                        android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse("${com.haraan.app.data.ApiConfig.BASE_URL}/forgot-password")
                    )
                )
            }
        },
        onSkipClick = onSkipClick,
        skipLabel = skipLabel,
        // "Continue with Google": drive Credential Manager here (needs an Activity context),
        // then hand the ID token to the VM. Only offered when a Web client ID is configured.
        googleEnabled = com.haraan.app.data.GoogleSignInHelper.isConfigured,
        onGoogleClick = {
            viewModel.setLoading(true)
            scope.launch {
                when (val r = com.haraan.app.data.GoogleSignInHelper.signIn(context, alwaysShowPicker = pickAnyGoogleAccount)) {
                    is com.haraan.app.data.GoogleSignInResult.Success ->
                        viewModel.signInWithGoogle(r.idToken, onLoginSuccess)
                    is com.haraan.app.data.GoogleSignInResult.Cancelled ->
                        viewModel.setLoading(false)
                    is com.haraan.app.data.GoogleSignInResult.Error ->
                        viewModel.onGoogleError(r.message)
                }
            }
        },
        modifier = modifier
    )
}

// Palette — content lives on a white card; the card floats over a full-bleed,
// slowly-zooming hero image with a soft scrim.
private val Ink = Color(0xFF0A0E14)
private val Accent = HaraanColors.EventsBlue
private val Text1 = HaraanColors.TextPrimary
private val Text2 = HaraanColors.TextSecondary
private val Text3 = HaraanColors.TextMuted
private val Stroke = HaraanColors.BorderLight
private val FieldBg = HaraanColors.Background
private val FrostFill = Color.White.copy(alpha = 0.16f)
private val FrostBorder = Color.White.copy(alpha = 0.30f)
private val Danger = HaraanColors.Danger
// Green is reserved for the committed/done state — blue stays the "act now" colour.
private val Success = HaraanColors.Success
private val SuccessTint = HaraanColors.SuccessTint

// ── Type scale ────────────────────────────────────────────────────────────────
// Three sizes, three weights. The premium read on this screen comes from using
// the same few values everywhere rather than from more decoration — the previous
// pass drifted to 11/13/13.5/14/15/16/26sp, which is what made it feel generic.
private val TitleSize = 24.sp   // the one headline
private val BodySize = 16.sp    // CTA labels, field text
private val CaptionSize = 13.sp // helper text, legal, secondary links

// ── Spacing grid ──────────────────────────────────────────────────────────────
// Everything on this screen snaps to 8 / 16 / 24. No in-between values.
private val GapS = 8.dp
private val GapM = 16.dp
private val GapL = 24.dp

// ── Fitting every phone ───────────────────────────────────────────────────────
// The screen is laid out in dp/sp, which is right, but three things differ between
// handsets and each one used to break it: how TALL the screen is in dp (640 on a small
// phone, 915 on a large one, and less again when "Display size" is turned up), the
// user's FONT SIZE setting (several Realme/Xiaomi builds ship above 1.0), and how much
// of the height the keyboard takes. So: short screens get a tighter rhythm, text growth
// is capped where it would break fixed controls, and the card scrolls rather than
// pushing its button under the keyboard.

/** How far the poster runs on under the card, so its rounded top corners show image, not Ink. */
private val CardOverlap = 32.dp

/** Below this the card uses the tighter spacing — 360x640-class phones and enlarged display sizes. */
private val CompactHeight = 700.dp

/** Text may grow with the system setting up to here; past it the OTP cells and CTAs stop fitting. */
private const val MaxLoginFontScale = 1.2f

@Composable
fun LoginScreen(
    uiState: LoginUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onNameChange: (String) -> Unit,
    onSignUpToggle: (Boolean) -> Unit,
    onSubmitClick: () -> Unit,
    onExitForm: () -> Unit = {},
    onForgotPasswordClick: () -> Unit = {},
    onSkipClick: () -> Unit = {},
    skipLabel: String = "Skip",
    googleEnabled: Boolean = false,
    onGoogleClick: () -> Unit = {},
    onPhoneChange: (String) -> Unit = {},
    onOtpChange: (String) -> Unit = {},
    onSendPhoneCode: () -> Unit = {},
    onVerifyPhoneCode: () -> Unit = {},
    onResetPhone: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val base = LocalDensity.current
    val capped = remember(base) { Density(base.density, minOf(base.fontScale, MaxLoginFontScale)) }
    CompositionLocalProvider(LocalDensity provides capped) {
        LoginScreenBody(
            uiState = uiState,
            onEmailChange = onEmailChange,
            onPasswordChange = onPasswordChange,
            onNameChange = onNameChange,
            onSignUpToggle = onSignUpToggle,
            onSubmitClick = onSubmitClick,
            onExitForm = onExitForm,
            onForgotPasswordClick = onForgotPasswordClick,
            onSkipClick = onSkipClick,
            skipLabel = skipLabel,
            googleEnabled = googleEnabled,
            onGoogleClick = onGoogleClick,
            onPhoneChange = onPhoneChange,
            onOtpChange = onOtpChange,
            onSendPhoneCode = onSendPhoneCode,
            onVerifyPhoneCode = onVerifyPhoneCode,
            onResetPhone = onResetPhone,
            modifier = modifier
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LoginScreenBody(
    uiState: LoginUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onNameChange: (String) -> Unit,
    onSignUpToggle: (Boolean) -> Unit,
    onSubmitClick: () -> Unit,
    onExitForm: () -> Unit,
    onForgotPasswordClick: () -> Unit,
    onSkipClick: () -> Unit,
    skipLabel: String,
    googleEnabled: Boolean,
    onGoogleClick: () -> Unit,
    onPhoneChange: (String) -> Unit,
    onOtpChange: (String) -> Unit,
    onSendPhoneCode: () -> Unit,
    onVerifyPhoneCode: () -> Unit,
    onResetPhone: () -> Unit,
    modifier: Modifier
) {
    var isDetailsInputVisible by remember { mutableStateOf(false) }
    // Parallel to email: the landing card expands into the phone-number / code flow.
    var isPhoneInputVisible by remember { mutableStateOf(false) }
    val view = LocalView.current

    // Expanding the card into the credentials form is a navigation step, so Back has to
    // undo it. Without this the whole login screen is the Activity's only destination and
    // Back fell straight through to the system — the app closed instead of going back to
    // the Google/email choice. Unwinds one step at a time (sign-up → sign-in → landing).
    // Disabled during Success so Back can't interrupt the hand-off to the app.
    BackHandler(enabled = (isDetailsInputVisible || isPhoneInputVisible) && uiState.stage != LoginStage.Success) {
        when {
            // Phone: code step → number step → landing.
            isPhoneInputVisible && uiState.phoneCodeSent -> onResetPhone()
            isPhoneInputVisible -> {
                isPhoneInputVisible = false
                onResetPhone()
                onExitForm()
            }
            uiState.isSignUp -> onSignUpToggle(false)
            else -> {
                isDetailsInputVisible = false
                onExitForm()
            }
        }
    }

    // Landing sheet expansion: 0 = short sheet over the poster, 1 = sheet fills the screen
    // up to the status bar. A tap on the sheet's blank area toggles it; a swipe up/down
    // drags it with the finger and settles to whichever end is nearer (or flung toward).
    val sheetExpand = remember { Animatable(0f) }
    val sheetScope = rememberCoroutineScope()
    val onLandingStage = uiState.stage == LoginStage.EnterCredentials &&
        !isDetailsInputVisible && !isPhoneInputVisible
    // The phone / email steps always run in the full-screen sheet: choosing one from the
    // short card slides the sheet up, and choosing one from the open sheet keeps it up.
    // Backing out of a step returns to the open sheet (one more Back drops it).
    val formStage = uiState.stage == LoginStage.EnterCredentials &&
        (isDetailsInputVisible || isPhoneInputVisible)
    val sheetActive = onLandingStage || formStage
    LaunchedEffect(formStage) {
        if (formStage && sheetExpand.targetValue < 1f) sheetExpand.animateTo(1f, SheetSpring)
    }
    // The success hand-off keeps the short card it was designed for.
    LaunchedEffect(uiState.stage) {
        if (uiState.stage == LoginStage.Success && sheetExpand.value != 0f) {
            sheetExpand.animateTo(0f, SheetSpring)
        }
    }
    BackHandler(enabled = onLandingStage && sheetExpand.targetValue > 0f) {
        sheetScope.launch { sheetExpand.animateTo(0f, SheetSpring) }
    }

    // The top of this screen is ALWAYS a darkened poster, so the status-bar icons must
    // be light. Without this the system keeps whatever appearance the rest of the app
    // uses (dark icons for light surfaces) and they sink into the scrim — which is what
    // made "no scrim" and "weak scrim" look equally bad. Restored on dispose so the
    // screens after login keep their own appearance.
    // HomeActivity declares no windowSoftInputMode (the one on <application> in the manifest
    // is ignored — it is an activity attribute), so the system PANNED the whole window when
    // the keyboard opened. This screen already lifts its form by the keyboard inset itself,
    // so the two stacked: the form floated far above the keyboard, the top of the sheet slid
    // off screen and took the status icons with it. Resize mode, for this screen only (other
    // screens in the activity may rely on the pan), restored on the way out.
    if (!view.isInEditMode) {
        DisposableEffect(Unit) {
            val window = (view.context as? android.app.Activity)?.window
            val previous = window?.attributes?.softInputMode
            @Suppress("DEPRECATION")
            window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            onDispose { if (previous != null) window.setSoftInputMode(previous) }
        }
    }
    if (!view.isInEditMode) {
        DisposableEffect(Unit) {
            val window = (view.context as? android.app.Activity)?.window
            val controller = window?.let { WindowInsetsControllerCompat(it, view) }
            val previous = controller?.isAppearanceLightStatusBars
            controller?.isAppearanceLightStatusBars = false
            onDispose { if (previous != null) controller.isAppearanceLightStatusBars = previous }
        }
    }

    // Card entrance — the poster settles first, then the card rises 24dp and fades
    // in on an ease-out curve. Deliberately a short, single motion: the previous
    // 450ms linear rise from 64dp read as a slide-up panel rather than an arrival.
    var cardVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { cardVisible = true }
    val cardAlpha by animateFloatAsState(
        targetValue = if (cardVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing), label = "cardAlpha"
    )
    val cardShift = with(LocalDensity.current) { GapL.toPx() }
    val cardShiftPx by animateFloatAsState(
        targetValue = if (cardVisible) 0f else cardShift,
        animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing), label = "cardShift"
    )

    // Poster images — fetched from the admin API; falls back to local drawables if offline.
    // AUTO-REFRESH: fetch on resume + re-poll every 15s while the login screen is visible, so
    // an admin change in /control appears here within seconds — no need to background/reopen.
    // (Was 6s; the server clears its poster cache on every save, so 15s loses no freshness
    // that matters and cuts this screen's load on the server by more than half.)
    // AutoRefresh binds to RESUMED, so it pauses in the background and costs nothing off-screen.
    val localPosters = listOf(R.drawable.poster1, R.drawable.poster2, R.drawable.poster3)
    var remotePosters by remember { mutableStateOf<List<String>>(emptyList()) }
    com.haraan.app.ui.components.AutoRefresh(intervalMs = 15_000L) {
        withContext(Dispatchers.IO) {
            runCatching {
                // Cache-bust so no proxy/HTTP cache can serve a stale list — freshness is the
                // whole point. Payload is a few hundred bytes, so a 6s poll is cheap.
                val url = "${ApiConfig.BASE_URL}/api/login-posters?t=${System.currentTimeMillis()}"
                val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 8000; readTimeout = 8000
                    setRequestProperty("Cache-Control", "no-cache")
                }
                val json = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(json)
                (0 until arr.length()).mapNotNull { i ->
                    arr.getJSONObject(i).optString("image").takeIf { it.isNotBlank() }
                }
            }
            // Only overwrite on a successful fetch: a network failure keeps the posters we
            // already have (no flicker to the local fallback), while an empty-but-successful
            // response correctly reflects the admin having removed every poster. Skip the
            // reassignment when unchanged so we don't recompose the pager needlessly.
            .onSuccess { fresh -> if (fresh != remotePosters) remotePosters = fresh }
        }
    }
    val hasRemote = remotePosters.isNotEmpty()
    val posterCount = if (hasRemote) remotePosters.size else localPosters.size
    // Top edge of the landing card, in this screen's pixels; 0 until first measured.
    var heroBottomPx by remember { mutableIntStateOf(0) }
    var boxTopInRoot by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { boxTopInRoot = it.positionInRoot().y }
            .background(Ink)
    ) {
        // Height class for this handset, read from the space the screen actually has.
        val compact = maxHeight < CompactHeight
        val sectionGap = if (compact) GapM else GapL
        val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

        // 1. Full-bleed poster pager (static image, auto-advancing carousel).
        val pageCount = Int.MAX_VALUE
        val pagerState = rememberPagerState(
            initialPage = (pageCount / 2) - ((pageCount / 2) % posterCount.coerceAtLeast(1)),
            pageCount = { pageCount }
        )
        LaunchedEffect(Unit) {
            while (true) {
                yield()
                delay(3500)
                pagerState.animateScrollToPage(pagerState.currentPage + 1)
            }
        }
        // The poster owns the space ABOVE the landing card, not the whole screen.
        // Cropping a 9:16 poster to a full 20:9 screen sliced ~100px off each side
        // (headlines touched the edge) and then hid the bottom third behind the card.
        // Sized to the hero instead, a 9:16 poster fills the width exactly on every
        // phone taller than 16:9 and only its bottom tucks under the card. Measured
        // from the landing card only, so the keyboard step growing the card doesn't
        // make the poster jump; the overlap fills in behind the card's round corners.
        val density = LocalDensity.current
        val heroModifier = if (heroBottomPx > 0) {
            Modifier.fillMaxWidth().height(with(density) { heroBottomPx.toDp() } + CardOverlap)
        } else {
            Modifier.fillMaxSize()
        }
        HorizontalPager(state = pagerState, modifier = heroModifier) { page ->
            val actualPage = page % posterCount.coerceAtLeast(1)
            // Static poster — no Ken-Burns zoom (fixed in place, by request). The
            // carousel still slides between posters; only the per-poster zoom is gone.
            val imgModifier = Modifier.fillMaxSize()
            // Anchor the crop to the TOP: whatever doesn't fit is the poster's bottom,
            // which sits behind the card anyway. Posters keep text and faces in the
            // top ~55% (see android-app/store/login-posters/build.py).
            if (hasRemote) {
                AsyncImage(
                    model = remotePosters[actualPage],
                    contentDescription = "Poster ${actualPage + 1}",
                    modifier = imgModifier,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    placeholder = painterResource(id = localPosters[actualPage % localPosters.size]),
                    error = painterResource(id = localPosters[actualPage % localPosters.size]),
                )
            } else {
                Image(
                    painter = painterResource(id = localPosters[actualPage]),
                    contentDescription = "Poster ${actualPage + 1}",
                    modifier = imgModifier,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter
                )
            }
        }

        // 2. Scrim — the top stop has to guarantee legibility for the status-bar icons
        //    and Skip against an ARBITRARY admin-uploaded poster, so it is sized for the
        //    worst case (a bright, near-white image), not for the posters shipped today.
        //    0.30f was too weak: on the light cricket poster the status icons vanished.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Ink.copy(alpha = 0.55f),
                        0.18f to Color.Transparent,
                        0.70f to Color.Transparent,
                        1.0f to Ink.copy(alpha = 0.55f),
                    )
                )
        )

        // 3. Skip — frosted glass pill, top-right.
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(16.dp)
                .clip(RoundedCornerShape(20.dp))
                // Dark glass, not white: the poster behind is admin-uploaded and can be near
                // white, where a white-tinted pill with white text all but disappeared.
                .background(Ink.copy(alpha = 0.42f))
                .border(1.dp, FrostBorder, RoundedCornerShape(20.dp))
                .clickable(onClick = onSkipClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(skipLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }

        // 4. Page dots on the image + the white content card, anchored to the bottom.
        //    Insets live on THIS column so the card sits just above the keyboard/nav
        //    bar with no internal gap (applying imePadding inside the card reserves
        //    keyboard-height padding inside it → a white void + clipped header).
        // Bound the phone/OTP step ONLY while the keyboard is up. With it down there is
        // no surplus to distribute, and filling then swallowed the hero entirely — the
        // landing must keep its short sheet over the image.
        val stepIsBounded = isPhoneInputVisible && imeVisible

        // Sheet geometry for the tap / swipe expansion. Collapsed height is the card's own
        // wrapped height on the landing; the full height is everything under the status bar
        // except the (faded) dots row, so the column never overflows the screen.
        var dotsHeightPx by remember { mutableIntStateOf(0) }
        var sheetBoxTopRoot by remember { mutableFloatStateOf(0f) }
        var sheetBoxHeightPx by remember { mutableIntStateOf(0) }
        var formContentBottomRoot by remember { mutableFloatStateOf(0f) }
        var formArtShownPx by remember { mutableIntStateOf(0) }
        // Owned here, not by the carousel, so the picture you're on survives the panel
        // being rebuilt (keyboard in/out, a step change) instead of snapping back to the first.
        val artPager = rememberPagerState(initialPage = 0, pageCount = { Int.MAX_VALUE })
        val artTarget = remember { mutableIntStateOf(0) }
        var sheetCollapsedPx by remember { mutableIntStateOf(0) }
        val statusBarPx = WindowInsets.statusBars.getTop(density)
        val sheetFullPx = (constraints.maxHeight - statusBarPx - dotsHeightPx).coerceAtLeast(0)
        val sheetRangePx = (sheetFullPx - sheetCollapsedPx).toFloat()
        val sheetCanMove = onLandingStage && !imeVisible && sheetCollapsedPx > 0 && sheetRangePx > 0f
        fun settleSheet(velocityY: Float) {
            val target = when {
                velocityY < -600f -> 1f
                velocityY > 600f -> 0f
                else -> if (sheetExpand.value >= 0.5f) 1f else 0f
            }
            sheetScope.launch { sheetExpand.animateTo(target, SheetSpring, initialVelocity = -velocityY / sheetRangePx) }
        }
        val sheetNestedScroll = remember(sheetCanMove, sheetRangePx) {
            object : NestedScrollConnection {
                // Finger moving up: grow the sheet before the inner content scrolls.
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (!sheetCanMove || source != NestedScrollSource.UserInput) return Offset.Zero
                    if (available.y < 0f && sheetExpand.value < 1f) {
                        val before = sheetExpand.value
                        val next = (before - available.y / sheetRangePx).coerceIn(0f, 1f)
                        sheetScope.launch { sheetExpand.snapTo(next) }
                        return Offset(0f, (before - next) * sheetRangePx)
                    }
                    return Offset.Zero
                }
                // Finger moving down with the content already at its top: shrink the sheet.
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (!sheetCanMove || source != NestedScrollSource.UserInput) return Offset.Zero
                    if (available.y > 0f && sheetExpand.value > 0f) {
                        val before = sheetExpand.value
                        val next = (before - available.y / sheetRangePx).coerceIn(0f, 1f)
                        sheetScope.launch { sheetExpand.snapTo(next) }
                        return Offset(0f, (before - next) * sheetRangePx)
                    }
                    return Offset.Zero
                }
                override suspend fun onPreFling(available: Velocity): Velocity {
                    val v = sheetExpand.value
                    if (!sheetCanMove || v == 0f || v == 1f) return Velocity.Zero
                    settleSheet(available.y)
                    return available
                }
            }
        }

        // Dim the poster as the sheet rises, so the strip left above the sheet reads as a
        // backdrop (like a system sheet) instead of a slice of poster text. Tapping that
        // backdrop drops the sheet back down; it also keeps Skip from being hit through it.
        if (sheetExpand.value > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Ink.copy(alpha = 0.92f * sheetExpand.value))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        // On a phone / email step the strip does nothing: dropping the sheet
                        // there would squash the form. Back is the way out of a step.
                        if (onLandingStage) sheetScope.launch { sheetExpand.animateTo(0f, SheetSpring) }
                    }
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                // The phone/OTP step needs a BOUNDED height. While the card wraps its
                // content there is no distributable space, so every attempt to move the
                // dead area just slid content toward the keyboard (see the note on the
                // card's insets). Filling here, plus weight() on the card, gives the step
                // a real height for its layout to work inside.
                // Wrapping, the card may still want more than the screen has (the sign-up
                // form over a keyboard on a short phone). Stopping it at the status bar
                // gives it a ceiling, and its content scrolls inside that.
                // Below the status bar in every step, the keyboard one included, so the
                // white sheet never runs up under the (light) status icons.
                .statusBarsPadding()
                .then(if (stepIsBounded) Modifier.fillMaxHeight() else Modifier),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Dots only in the collapsed hero — hidden once the keyboard appears so the
            // card has room and nothing clips.
            if (uiState.stage == LoginStage.EnterCredentials && !isDetailsInputVisible && !isPhoneInputVisible) {
                Row(
                    modifier = Modifier
                        .onSizeChanged { dotsHeightPx = it.height }
                        .padding(bottom = GapM)
                        // Fade out as the sheet rises over them.
                        .graphicsLayer { alpha = (1f - sheetExpand.value * 3f).coerceIn(0f, 1f) },
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    repeat(posterCount.coerceAtLeast(1)) { i ->
                        val sel = (pagerState.currentPage % posterCount.coerceAtLeast(1)) == i
                        Box(
                            modifier = Modifier
                                .height(3.dp)
                                .width(if (sel) 18.dp else 6.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (sel) Color.White else Color.White.copy(alpha = 0.4f))
                        )
                    }
                }
            }

            val isLanding = uiState.stage == LoginStage.EnterCredentials &&
                !isDetailsInputVisible && !isPhoneInputVisible && !imeVisible
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    // Before graphicsLayer, so the entrance slide isn't measured.
                    .onGloballyPositioned { c ->
                        // Only the resting sheet defines the hero; the expanding sheet must
                        // not shrink the poster underneath it.
                        if (isLanding && sheetExpand.value == 0f) {
                            val top = (c.positionInRoot().y - boxTopInRoot).toInt()
                            if (top > 0 && top != heroBottomPx) heroBottomPx = top
                            if (c.size.height != sheetCollapsedPx) sheetCollapsedPx = c.size.height
                        }
                    }
                    // Tap / swipe expansion (landing only). The height grows from the
                    // card's own size to the full screen, so the content inside just
                    // re-centres continuously — no jump at either end.
                    .then(
                        if (sheetActive && sheetExpand.value > 0f && sheetCollapsedPx > 0) {
                            val h = sheetCollapsedPx + (sheetFullPx - sheetCollapsedPx) * sheetExpand.value
                            Modifier.height(with(density) { h.toDp() })
                        } else Modifier
                    )
                    .nestedScroll(sheetNestedScroll)
                    .then(
                        if (sheetCanMove) Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            sheetScope.launch {
                                sheetExpand.animateTo(if (sheetExpand.targetValue > 0.5f) 0f else 1f, SheetSpring)
                            }
                        } else Modifier
                    )
                    // Bounded in the phone/OTP step (see the anchor above); wraps its
                    // content everywhere else so the landing keeps its short sheet over
                    // the hero.
                    .then(if (stepIsBounded) Modifier.weight(1f) else Modifier.wrapContentHeight())
                    .graphicsLayer {
                        alpha = cardAlpha
                        translationY = cardShiftPx
                    },
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 18.dp)
            ) {
              // Open-sheet crossfade: the resting card's content is gone by the halfway mark
              // and the full sign-in page fades in over the second half, so the two layouts
              // never show at once.
              val openSheet = onLandingStage && sheetExpand.value > 0f
              val tallSheet = sheetActive && sheetExpand.value > 0f
              Box(
                  modifier = Modifier
                      .fillMaxWidth()
                      .then(if (tallSheet) Modifier.fillMaxHeight() else Modifier)
                      .onGloballyPositioned {
                          sheetBoxTopRoot = it.positionInRoot().y
                          sheetBoxHeightPx = it.size.height
                      }
              ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (stepIsBounded || tallSheet) Modifier.fillMaxHeight() else Modifier)
                        .graphicsLayer {
                            alpha = if (onLandingStage) (1f - sheetExpand.value * 2.2f).coerceIn(0f, 1f) else 1f
                        }
                        // Insets live INSIDE the white card, so the region reserved for the
                        // keyboard / nav bar is white — never a strip of background image.
                        // Union (not sum) avoids double-counting the nav bar.
                        //
                        // THE EMPTY SPACE UNDER THE CODE STEP IS NOT AN INSET BUG. Three
                        // attempts on 2026-08-06, all measured on a Pixel_9, all reverted:
                        //   1. ime inset moved out to the anchor column so the card wraps
                        //      content -> card floats above the keyboard and the hero image
                        //      shows through the same surplus. Worse.
                        //   2. navigationBars.exclude(ime) -> gap unchanged, so it is not
                        //      nav-bar double-counting.
                        //   3. Splitting the surplus above/below the content -> the dead
                        //      white "shrank" 327px to 198px only because the content was
                        //      pushed DOWN under the keyboard; lifting all of it (226px)
                        //      hid the Verify button outright.
                        // The card is bottom-anchored AND wraps its content, so padding
                        // moves never remove space, they only slide content toward the
                        // keyboard. The real fix is to give this step a BOUNDED height and
                        // lay it out — header / content / action pinned to the bottom —
                        // rather than to keep tuning insets.
                        .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                        // Scrolls only when the content is taller than the room above the
                        // keyboard. Placed AFTER the insets so the viewport ends at the
                        // keyboard, and it keeps the bounded step's minimum height, so the
                        // centring below still works when the content is short.
                        .verticalScroll(rememberScrollState())
                        .padding(start = GapL, end = GapL, top = GapM, bottom = sectionGap),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    // Centred only where the height is bounded. Anywhere else this is a
                    // no-op, and Top keeps the landing sheet exactly as it was.
                    verticalArrangement = if (stepIsBounded) Arrangement.Center else Arrangement.Top
                ) {
                    // Authenticated: hold a short confirmation instead of cutting straight
                    // to the app. The VM delays its success callback by the same beat.
                    if (uiState.stage == LoginStage.Success) {
                        LoginSuccessPanel(state = uiState)
                        return@Column
                    }

                    // Full branding only in the collapsed hero — hidden once the keyboard
                    // is up so the card stays compact and nothing clips at the top.
                    val showBranding = uiState.stage == LoginStage.EnterCredentials &&
                        !isDetailsInputVisible && !isPhoneInputVisible

                    // A short screen with the keyboard up has room for the form and nothing
                    // else, so the handle and wordmark step aside there; the headline stays.
                    val tightForm = compact && imeVisible

                    // Grab handle.
                    if (!tightForm) Box(
                        modifier = Modifier
                            .padding(bottom = GapM)
                            .size(width = 36.dp, height = 4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Stroke)
                    )

                    // Phone / email steps on the full-screen sheet: the pictures sit on top
                    // and take ALL the room the form leaves, so the form always rests at the
                    // foot of the sheet — right above the keyboard when it is open, above the
                    // nav bar when it is not — and nothing is left blank. The room is
                    // measured live (the form's height is its last line's bottom minus the
                    // pictures' own current height, so the two don't feed back), and the
                    // keyboard inset is read every frame, so the panel shrinks with the
                    // keyboard as it slides up rather than jumping. Too little room on a
                    // short phone and the panel steps aside.
                    if (formStage && tallSheet) {
                        val bottomInsetPx = maxOf(
                            WindowInsets.ime.getBottom(density),
                            WindowInsets.navigationBars.getBottom(density)
                        )
                        val gapPx = with(density) { sectionGap.toPx() }
                        val spacingPx = with(density) { GapM.toPx() }
                        val formHeightPx = formContentBottomRoot - sheetBoxTopRoot - formArtShownPx
                        val artPx = sheetBoxHeightPx - formHeightPx - bottomInsetPx - gapPx
                        val show = formContentBottomRoot > 0f && sheetExpand.value > 0.95f &&
                            artPx - spacingPx > with(density) { 96.dp.toPx() }
                        Box(Modifier.fillMaxWidth().onSizeChanged { formArtShownPx = it.height }) {
                            if (show) {
                                LoginArtCarousel(
                                    pager = artPager,
                                    target = artTarget,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = GapM)
                                        .height(with(density) { (artPx - spacingPx).toDp() })
                                )
                            }
                        }
                    }

                    // Brand once, then get out of the way. The card previously stacked a
                    // tinted "H" tile, the wordmark, an all-caps tagline AND a subtitle
                    // before the first button — four elements all saying "this is Haraan".
                    // The wordmark alone carries identity; the poster carries personality.
                    // The decorative festival/sports line-art is gone for the same reason:
                    // it duplicated what the hero image already communicates, and sitting
                    // behind the wordmark it cost contrast for nothing.
                    if (!tightForm) {
                        Image(
                            painter = painterResource(id = R.drawable.haraan_wordmark),
                            contentDescription = com.haraan.app.ui.theme.Brand.name,
                            modifier = Modifier.height(
                                when {
                                    !showBranding -> if (compact) 28.dp else 32.dp
                                    compact -> 32.dp
                                    else -> 40.dp
                                }
                            ),
                            contentScale = ContentScale.Fit
                        )

                        Spacer(Modifier.height(GapS))
                    }

                    // One line of copy, sized as the screen's single headline. It states
                    // what this screen is for — the tagline said what the brand is for,
                    // which the user did not ask about at the moment of signing in.
                    Text(
                        text = when {
                            // Kept short on purpose: at 24sp "…to continue" ran the full
                            // width of a 411dp screen and would wrap to two lines on a
                            // 360dp phone, which turns the headline into a paragraph.
                            isPhoneInputVisible && uiState.phoneCodeSent -> "Enter the code"
                            isPhoneInputVisible -> "Sign in with phone"
                            !isDetailsInputVisible -> "Login or sign up"
                            uiState.isSignUp -> "Create your account"
                            else -> "Sign in to continue"
                        },
                        fontSize = when {
                            !showBranding -> BodySize
                            compact -> 20.sp
                            else -> TitleSize
                        },
                        fontWeight = FontWeight.Bold,
                        color = Text1,
                        textAlign = TextAlign.Center,
                        lineHeight = when {
                            !showBranding -> 22.sp
                            compact -> 26.sp
                            else -> 30.sp
                        }
                    )

                    Spacer(Modifier.height(sectionGap))

                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Accent,
                        unfocusedBorderColor = Stroke,
                        focusedContainerColor = FieldBg,
                        unfocusedContainerColor = FieldBg,
                        focusedLabelColor = Accent,
                        unfocusedLabelColor = Text3
                    )

                    // Landing offers the two ways in; tapping the email option expands
                    // this same card into the credentials form. There is no second step —
                    // the backend signs up an unknown email, exactly as the website does.
                    run {
                            if (isPhoneInputVisible) {
                                // ── Phone sign-in (Firebase SMS OTP) ──────────────────────
                                // Two steps in one card: number → 6-digit code. The step is
                                // driven by whether Firebase has handed back a verificationId.
                                if (!uiState.phoneCodeSent) {
                                    // A real number field, not a labelled box: the country code
                                    // is a fixed affordance and the digits group as you type.
                                    // The old version was a stock Material field whose helper
                                    // text ("Add +country code for non-India numbers") was doing
                                    // the job of a control that hadn't been built.
                                    PhoneNumberField(
                                        value = uiState.phone,
                                        onValueChange = onPhoneChange,
                                        isError = !uiState.errorMessage.isNullOrEmpty(),
                                        onDone = { if (uiState.isPhoneValid) onSendPhoneCode() }
                                    )

                                    if (!uiState.errorMessage.isNullOrEmpty()) {
                                        Spacer(Modifier.height(GapM))
                                        Text(uiState.errorMessage, color = Danger, fontSize = CaptionSize, fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                                    }

                                    Spacer(Modifier.height(sectionGap))
                                    val si = remember { MutableInteractionSource() }
                                    Button(
                                        onClick = {
                                            view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                            onSendPhoneCode()
                                        },
                                        interactionSource = si,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).pressScale(si),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Accent, disabledContainerColor = Stroke),
                                        enabled = uiState.isPhoneValid && !uiState.isLoading
                                    ) {
                                        Text(
                                            if (uiState.isLoading) "Sending…" else "Send code",
                                            fontSize = BodySize, fontWeight = FontWeight.Bold,
                                            color = if (uiState.isPhoneValid) Color.White else Text3
                                        )
                                    }
                                } else {
                                    // Name the channel. We KNOW whether the code went over
                                    // WhatsApp or SMS (the backend says so), and saying which
                                    // is the one thing here no generic login screen can say —
                                    // it also tells the user which app to go look in.
                                    Text(
                                        text = buildAnnotatedString {
                                            append(if (uiState.phoneWaToken != null) "Sent on WhatsApp to " else "Sent by SMS to ")
                                            withStyle(SpanStyle(color = Text1, fontWeight = FontWeight.SemiBold)) {
                                                append(prettyPhone(uiState.phoneE164 ?: uiState.phone))
                                            }
                                        },
                                        fontSize = CaptionSize, color = Text2, textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(sectionGap))
                                    // Six cells, not one labelled box. A single "Verification
                                    // code" field is the stock Material default and reads as
                                    // unfinished; every app people already use for OTP shows
                                    // the digits landing one at a time.
                                    OtpCells(
                                        value = uiState.otp,
                                        onValueChange = onOtpChange,
                                        isError = !uiState.errorMessage.isNullOrEmpty(),
                                        onDone = { if (uiState.isOtpValid) onVerifyPhoneCode() },
                                        isVerifying = uiState.isLoading
                                    )

                                    // Auto-submit the moment the 6-digit code is complete — the user
                                    // (or the keyboard's SMS autofill) never has to tap Verify.
                                    // verifyPhoneCode() no-ops while loading; tracking the last
                                    // submitted value stops a wrong code from resubmitting in a loop.
                                    var lastAutoOtp by remember { mutableStateOf("") }
                                    LaunchedEffect(uiState.otp, uiState.isLoading) {
                                        if (uiState.isOtpValid && !uiState.isLoading && uiState.otp != lastAutoOtp) {
                                            lastAutoOtp = uiState.otp
                                            onVerifyPhoneCode()
                                        }
                                    }

                                    if (!uiState.errorMessage.isNullOrEmpty()) {
                                        Spacer(Modifier.height(GapM))
                                        Text(uiState.errorMessage, color = Danger, fontSize = CaptionSize, fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                                    }

                                    Spacer(Modifier.height(sectionGap))
                                    val vi = remember { MutableInteractionSource() }
                                    Button(
                                        onClick = {
                                            view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                            onVerifyPhoneCode()
                                        },
                                        interactionSource = vi,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).pressScale(vi),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Accent, disabledContainerColor = Stroke),
                                        enabled = uiState.isOtpValid && !uiState.isLoading
                                    ) {
                                        Text(
                                            // "Verify" — the "& continue" was filler. The button
                                            // is already the only thing to press.
                                            if (uiState.isLoading) "Verifying…" else "Verify",
                                            fontSize = BodySize, fontWeight = FontWeight.Bold,
                                            color = if (uiState.isOtpValid) Color.White else Text3
                                        )
                                    }

                                    Spacer(Modifier.height(GapS))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(onClick = onResetPhone) {
                                            Text("Change number", color = Accent, fontSize = CaptionSize, fontWeight = FontWeight.SemiBold)
                                        }
                                        // Resend gated by a short cooldown so we don't spam SMS.
                                        if (uiState.phoneResendSeconds > 0) {
                                            Text(
                                                "Resend in ${uiState.phoneResendSeconds}s",
                                                color = Text3, fontSize = CaptionSize, fontWeight = FontWeight.Normal
                                            )
                                        } else {
                                            TextButton(onClick = onSendPhoneCode, enabled = !uiState.isLoading) {
                                                Text("Resend code", color = Accent, fontSize = CaptionSize, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            } else if (!isDetailsInputVisible) {
                                // Primary CTA — "Continue with Google" (when a Web client ID is
                                // configured). Email drops to a secondary text link below.
                                if (googleEnabled) {
                                    val gi = remember { MutableInteractionSource() }
                                    Button(
                                        onClick = {
                                            view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                            onGoogleClick()
                                        },
                                        interactionSource = gi,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).pressScale(gi),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Accent),
                                        enabled = !uiState.isLoading
                                    ) {
                                        // Real multi-colour Google mark on a white chip so it
                                        // stays legible on the blue button.
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color.White),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Image(
                                                painter = painterResource(id = R.drawable.ic_google_logo),
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(GapS))
                                        Text(
                                            "Continue with Google",
                                            fontSize = BodySize, fontWeight = FontWeight.Bold, color = Color.White,
                                            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (!uiState.errorMessage.isNullOrEmpty()) {
                                        Spacer(Modifier.height(GapM))
                                        Text(uiState.errorMessage, color = Danger, fontSize = CaptionSize, fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                                    }

                                    // Secondary ways in — phone then email, matching the
                                    // website's order (Google → Phone → email).
                                    Spacer(Modifier.height(GapM))
                                    SecondaryWaysIn(
                                        onPhone = {
                                            view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                            onExitForm()
                                            isPhoneInputVisible = true
                                        },
                                        onEmail = {
                                            view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                            isDetailsInputVisible = true
                                        }
                                    )
                                } else {
                                    // No Google client configured — email is the primary CTA.
                                    val ci = remember { MutableInteractionSource() }
                                    Button(
                                        onClick = {
                                            view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                            isDetailsInputVisible = true
                                        },
                                        interactionSource = ci,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).pressScale(ci),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Accent)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Email,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(GapS))
                                        Text(
                                            "Continue with email",
                                            fontSize = BodySize, fontWeight = FontWeight.Bold, color = Color.White,
                                            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (!uiState.errorMessage.isNullOrEmpty()) {
                                        Spacer(Modifier.height(GapM))
                                        Text(uiState.errorMessage, color = Danger, fontSize = CaptionSize, fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                                    }

                                    // Secondary — phone sign-in as a plain text link.
                                    Spacer(Modifier.height(GapM))
                                    Text(
                                        text = "Continue with phone",
                                        fontSize = CaptionSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Accent,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                                onExitForm()
                                                isPhoneInputVisible = true
                                            }
                                            .padding(horizontal = GapM, vertical = GapS)
                                    )
                                }
                            } else {
                                // Name is asked only when the user chose "Create account".
                                // On plain sign-in an unknown email still creates the account
                                // (as on the website) and the name defaults to the local part.
                                // Labels float above the value instead of being placeholders:
                                // a placeholder disappears the moment you type, leaving two
                                // identical-looking boxes with no way to re-check which is which.
                                if (uiState.isSignUp) {
                                    OutlinedTextField(
                                        value = uiState.name,
                                        onValueChange = onNameChange,
                                        label = { Text("Your name") },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(16.dp),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Text,
                                            imeAction = ImeAction.Next
                                        ),
                                        singleLine = true,
                                        colors = fieldColors
                                    )
                                    Spacer(Modifier.height(GapM))
                                }

                                // Inline validation only after the user has actually typed —
                                // a pristine empty field must never be shouted at.
                                val emailTouched = uiState.email.isNotEmpty()
                                val emailBad = emailTouched && !uiState.isEmailValid
                                OutlinedTextField(
                                    value = uiState.email,
                                    onValueChange = onEmailChange,
                                    label = { Text("Email address") },
                                    isError = emailBad,
                                    supportingText = if (emailBad) {
                                        { Text("Enter a valid email address", fontSize = CaptionSize) }
                                    } else null,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        imeAction = ImeAction.Next
                                    ),
                                    singleLine = true,
                                    colors = fieldColors
                                )

                                Spacer(Modifier.height(GapM))

                                var passwordVisible by remember { mutableStateOf(false) }
                                val passwordTouched = uiState.password.isNotEmpty()
                                val passwordBad = passwordTouched && !uiState.isPasswordValid
                                OutlinedTextField(
                                    value = uiState.password,
                                    onValueChange = onPasswordChange,
                                    label = { Text("Password") },
                                    isError = passwordBad,
                                    // Says why the button is inert, instead of leaving a dead
                                    // grey button and no explanation.
                                    supportingText = if (passwordBad) {
                                        { Text("At least 6 characters", fontSize = CaptionSize) }
                                    } else null,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { if (uiState.canSubmit) onSubmitClick() }),
                                    visualTransformation =
                                        if (passwordVisible) VisualTransformation.None
                                        else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                            Icon(
                                                imageVector =
                                                    if (passwordVisible) Icons.Outlined.VisibilityOff
                                                    else Icons.Outlined.Visibility,
                                                contentDescription =
                                                    if (passwordVisible) "Hide password" else "Show password",
                                                tint = Text3
                                            )
                                        }
                                    },
                                    singleLine = true,
                                    colors = fieldColors
                                )

                                if (!uiState.errorMessage.isNullOrEmpty()) {
                                    Spacer(Modifier.height(GapM))
                                    Text(uiState.errorMessage, color = Danger, fontSize = CaptionSize, fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth())
                                }

                                Spacer(Modifier.height(sectionGap))

                                val pi = remember { MutableInteractionSource() }
                                Button(
                                    onClick = {
                                        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                        onSubmitClick()
                                    },
                                    interactionSource = pi,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).pressScale(pi),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Accent, disabledContainerColor = Stroke),
                                    enabled = uiState.canSubmit
                                ) {
                                    Text(
                                        when {
                                            uiState.isLoading -> "Please wait…"
                                            uiState.isSignUp -> "Create account"
                                            else -> "Sign in"
                                        },
                                        fontSize = BodySize, fontWeight = FontWeight.Bold,
                                        color = if (uiState.canSubmit) Color.White else Text3
                                    )
                                }

                                // Two different intents, so two different weights: the mode
                                // switch is the accent-coloured one, recovery is quiet grey.
                                // Previously both were equal-weight and read as a pair.
                                Spacer(Modifier.height(GapS))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(onClick = { onSignUpToggle(!uiState.isSignUp) }) {
                                        Text(
                                            if (uiState.isSignUp) "I have an account" else "Create account",
                                            color = Accent, fontSize = CaptionSize, fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    // Reset is web-only — the app opens the site's flow.
                                    if (!uiState.isSignUp) {
                                        TextButton(onClick = onForgotPasswordClick) {
                                            Text(
                                                "Forgot password?",
                                                color = Text3, fontSize = CaptionSize, fontWeight = FontWeight.Normal
                                            )
                                        }
                                    }
                                }
                            }
                    }

                    Spacer(Modifier.height(GapM))

                    Text(
                        // Real tappable links (not just styled text) — each opens the live
                        // document so the legal copy is reachable before a user signs up.
                        text = buildAnnotatedString {
                            append("By continuing, you agree to our ")
                            withLink(androidx.compose.ui.text.LinkAnnotation.Url("${ApiConfig.BASE_URL}/legal/terms")) {
                                withStyle(SpanStyle(color = Accent, fontWeight = FontWeight.SemiBold)) {
                                    append("Terms & Conditions")
                                }
                            }
                            append(" and ")
                            withLink(androidx.compose.ui.text.LinkAnnotation.Url("${ApiConfig.BASE_URL}/legal/privacy")) {
                                withStyle(SpanStyle(color = Accent, fontWeight = FontWeight.SemiBold)) {
                                    append("Privacy Policy")
                                }
                            }
                        },
                        fontSize = CaptionSize,
                        color = Text3,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp,
                        // The last line of the form: where the room for the picture starts.
                        modifier = Modifier.onGloballyPositioned {
                            formContentBottomRoot = it.positionInRoot().y + it.size.height
                        }
                    )
                }
                if (openSheet) {
                    OpenSignInSheet(
                        reveal = ((sheetExpand.value - 0.45f) / 0.55f).coerceIn(0f, 1f),
                        googleEnabled = googleEnabled,
                        isLoading = uiState.isLoading,
                        errorMessage = uiState.errorMessage,
                        onGoogle = {
                            view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                            onGoogleClick()
                        },
                        onPhone = {
                            view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                            onExitForm()
                            isPhoneInputVisible = true
                        },
                        onEmail = {
                            view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                            isDetailsInputVisible = true
                        },
                        onClose = { sheetScope.launch { sheetExpand.animateTo(0f, SheetSpring) } },
                        onDrag = { dy ->
                            if (sheetRangePx > 0f) {
                                val next = (sheetExpand.value - dy / sheetRangePx).coerceIn(0f, 1f)
                                sheetScope.launch { sheetExpand.snapTo(next) }
                            }
                        },
                        onDragEnd = { v -> settleSheet(v) },
                    )
                }
              }
            }
        }
    }
}

/**
 * The login sheet pulled up to full screen. A real sign-in page rather than the resting
 * card stretched tall: what this is up top, the ways in at the bottom where the thumb
 * already is, the legal line under them. Every way in is a full-size button here — the
 * text links only exist on the resting card because it has no room for three buttons.
 *
 * [reveal] 0→1 fades and lifts the page in during the second half of the sheet's travel.
 * The page swallows stray taps (so the faded resting card underneath can't be hit) and
 * owns its own vertical drag, which moves the sheet with the finger.
 */
@Composable
private fun OpenSignInSheet(
    reveal: Float,
    googleEnabled: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    onGoogle: () -> Unit,
    onPhone: () -> Unit,
    onEmail: () -> Unit,
    onClose: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
) {
    val lift = with(LocalDensity.current) { GapL.toPx() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { } }
            .draggable(
                state = rememberDraggableState { onDrag(it) },
                orientation = androidx.compose.foundation.gestures.Orientation.Vertical,
                onDragStopped = { v -> onDragEnd(v) },
            )
            .graphicsLayer {
                alpha = reveal
                translationY = (1f - reveal) * lift
            }
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = GapL)
    ) {
        // Top bar: the handle where the resting card had it, and an explicit way back down
        // so closing never depends on knowing the swipe.
        Box(modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = GapM)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Stroke)
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.CenterEnd).offset(x = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Close",
                    tint = Text3,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(Modifier.height(GapL))
        Image(
            painter = painterResource(id = R.drawable.haraan_wordmark),
            contentDescription = com.haraan.app.ui.theme.Brand.name,
            modifier = Modifier.height(30.dp),
            contentScale = ContentScale.Fit,
            alignment = Alignment.CenterStart
        )
        Spacer(Modifier.height(GapL))
        Text(
            "Login or sign up",
            fontSize = 30.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.Bold,
            color = Text1
        )
        Spacer(Modifier.height(GapS))
        // What the account actually holds — the three things this app sells.
        Text(
            "One account for your court bookings, event tickets and match scores.",
            fontSize = BodySize,
            lineHeight = 22.sp,
            color = Text3
        )

        // The turf picture takes the room between the copy and the buttons. Its delivery
        // draws itself in once the sheet has fully opened, then the far stumps light.
        val flight = remember { Animatable(0f) }
        val glow = remember { Animatable(0f) }
        val opened = reveal >= 1f
        LaunchedEffect(opened) {
            if (opened && flight.value == 0f) {
                delay(120)
                // Near-linear: a bowled ball doesn't ease in and out.
                flight.animateTo(1f, tween(900, easing = CubicBezierEasing(0.3f, 0f, 0.7f, 1f)))
                glow.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
            }
        }
        LoginTurfPanel(
            progress = flight.value,
            lit = glow.value,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = GapL)
        )

        if (googleEnabled) {
            val gi = remember { MutableInteractionSource() }
            Button(
                onClick = onGoogle,
                interactionSource = gi,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).pressScale(gi),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent),
                enabled = !isLoading
            ) {
                Box(
                    modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_google_logo),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(Modifier.width(GapS))
                Text("Continue with Google", fontSize = BodySize, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            }
            Spacer(Modifier.height(12.dp))
        }
        OpenSheetWayIn(icon = Icons.Outlined.Phone, label = "Continue with phone", enabled = !isLoading, onClick = onPhone)
        Spacer(Modifier.height(12.dp))
        OpenSheetWayIn(icon = Icons.Outlined.Email, label = "Continue with email", enabled = !isLoading, onClick = onEmail)

        if (!errorMessage.isNullOrEmpty()) {
            Spacer(Modifier.height(GapM))
            Text(errorMessage, color = Danger, fontSize = CaptionSize, fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }

        Spacer(Modifier.height(GapL))
        Text(
            text = buildAnnotatedString {
                append("By continuing, you agree to our ")
                withLink(androidx.compose.ui.text.LinkAnnotation.Url("${ApiConfig.BASE_URL}/legal/terms")) {
                    withStyle(SpanStyle(color = Accent, fontWeight = FontWeight.SemiBold)) { append("Terms & Conditions") }
                }
                append(" and ")
                withLink(androidx.compose.ui.text.LinkAnnotation.Url("${ApiConfig.BASE_URL}/legal/privacy")) {
                    withStyle(SpanStyle(color = Accent, fontWeight = FontWeight.SemiBold)) { append("Privacy Policy") }
                }
            },
            fontSize = CaptionSize,
            color = Text3,
            textAlign = TextAlign.Center,
            lineHeight = 18.sp,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(GapM))
    }
}

/** A secondary way in on the open sheet: white, hairline border, same size as the Google button. */
@Composable
private fun OpenSheetWayIn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        interactionSource = src,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).pressScale(src),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Stroke),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = Text1)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = Text1, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(GapS))
        Text(label, fontSize = BodySize, fontWeight = FontWeight.SemiBold, color = Text1, maxLines = 1)
    }
}

/**
 * "Continue with phone | Continue with email" under the Google button.
 *
 * Side by side these two labels need about 315dp, and a 360dp phone has 312dp inside the
 * card — so on the most common screen width they wrapped mid-label, and any font size
 * above default made it worse. The labels are measured against the real width instead:
 * full padding if it fits, tighter padding if that fits, otherwise one above the other.
 */
@Composable
private fun SecondaryWaysIn(onPhone: () -> Unit, onEmail: () -> Unit) {
    val phoneLabel = "Continue with phone"
    val emailLabel = "Continue with email"
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current.copy(fontSize = CaptionSize, fontWeight = FontWeight.SemiBold)
    val density = LocalDensity.current
    val labelsWidth = remember(style, density) {
        with(density) {
            (measurer.measure(phoneLabel, style).size.width +
                measurer.measure(emailLabel, style).size.width).toDp()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // Two links, each padded on both sides, plus the 1dp divider between them.
        val sidePadding = when {
            labelsWidth + GapM * 4 + 1.dp <= maxWidth -> GapM
            labelsWidth + GapS * 4 + 1.dp <= maxWidth -> GapS
            else -> null
        }
        if (sidePadding != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WayInLink(phoneLabel, sidePadding, onPhone)
                Box(Modifier.size(width = 1.dp, height = 14.dp).background(Stroke))
                WayInLink(emailLabel, sidePadding, onEmail)
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                WayInLink(phoneLabel, GapM, onPhone)
                WayInLink(emailLabel, GapM, onEmail)
            }
        }
    }
}

@Composable
private fun WayInLink(label: String, sidePadding: Dp, onClick: () -> Unit) {
    Text(
        text = label,
        fontSize = CaptionSize,
        fontWeight = FontWeight.SemiBold,
        color = Accent,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = sidePadding, vertical = GapS)
    )
}

// The splash's entrance curve, reused so the two brand moments move the same way.
private val BeatEasing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/**
 * The confirmation beat shown between a successful sign-in and the app taking over.
 *
 * An entry pass, because that is the one object this app already means: Haraan sells
 * the tickets people show at a gate. The pass carries only things that are true right
 * now — the name on the account, the exact door they came in by ("WhatsApp · +91 …",
 * their email, Google), and the minute they walked in — so no generic login screen
 * could have drawn it.
 *
 * The motion is physical rather than decorative, in three beats:
 *   1. the pass rises and settles (spring, slight lean that straightens);
 *   2. a rubber stamp comes DOWN on it — it accelerates in, the pass jolts on impact,
 *      and that impact is the one confirm-weight haptic;
 *   3. the stub tears off along the perforation and falls away under gravity, with a
 *      light tick per tooth of the tear. The stub leaving IS the hand-off — it replaces
 *      the old progress meter, so the wait still has a visible end.
 *
 * Deliberately absent (the things that read as "AI built" on this app before): no glow,
 * no gradient, no confetti, no eyebrow label, no invented numbers. One ink colour —
 * green, because on this screen green means "committed" and blue means "act".
 *
 * Everything is time-boxed inside [SUCCESS_BEAT_MS]: nothing here can delay entry to
 * the app, and the tear finishes just as the ViewModel hands off.
 */
@Composable
private fun LoginSuccessPanel(state: LoginUiState) {
    val view = LocalView.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val density = LocalDensity.current

    val rise = remember { Animatable(0f) }   // the pass arrives
    val words = remember { Animatable(0f) }  // the printed lines settle
    val stamp = remember { Animatable(0f) }  // the stamp travels down to the paper
    val jolt = remember { Animatable(0f) }   // the pass gives under the stamp
    val tick = remember { Animatable(0f) }   // the stamp's tick inks in
    val tear = remember { Animatable(0f) }   // the stub comes away
    val leave = remember { Animatable(0f) }  // "Taking you in…"

    // Captured once: the pass is a record of the moment, it must not tick over mid-beat.
    val timeIn = remember {
        android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date())
    }
    val firstName = state.name.trim().substringBefore(' ')
    val via = when (state.signInChannel) {
        SignInChannel.WhatsApp -> "WhatsApp · " + prettyPhone(state.phoneE164 ?: state.phone)
        SignInChannel.Sms -> "SMS · " + prettyPhone(state.phoneE164 ?: state.phone)
        SignInChannel.Email -> state.email
        SignInChannel.Google -> "Google account"
        null -> ""
    }

    LaunchedEffect(Unit) {
        launch { rise.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 420f)) }
        launch {
            delay(170)
            words.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
        }
        launch {
            delay(380)
            // Accelerating IN — a stamp is pressed, it doesn't float down.
            stamp.animateTo(1f, tween(150, easing = androidx.compose.animation.core.FastOutLinearInEasing))
            view.performHapticFeedback(Feel.COMMIT)
            launch {
                jolt.snapTo(1f)
                jolt.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 900f))
            }
            tick.animateTo(1f, tween(260, easing = BeatEasing))
        }
        launch {
            delay(640)
            leave.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
        }
        launch {
            delay(860)
            // Gravity: slow off the line, then gone. Ends a few ms inside the beat.
            launch { tear.animateTo(1f, tween(380, easing = androidx.compose.animation.core.FastOutLinearInEasing)) }
            repeat(3) {
                view.performHapticFeedback(Feel.TICK)
                delay(60)
            }
        }
    }

    // Kept across frames — a fresh Path + PathMeasure per draw is how a 60fps beat
    // starts dropping frames on a mid-range phone.
    val tickPath = remember { Path() }
    val tickMeasure = remember { PathMeasure() }
    val tickSegment = remember { Path() }

    val passHeight = 104.dp
    val stubWidth = 76.dp
    val notch = 9.dp
    val bodyShape = remember(density) { TicketShape(notch, notchOnRight = true) }
    val stubShape = remember(density) { TicketShape(notch, notchOnRight = false) }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = GapL),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(passHeight)
                .graphicsLayer {
                    alpha = rise.value.coerceIn(0f, 1f)
                    translationY = (1f - rise.value) * 48.dp.toPx() + jolt.value * 3.dp.toPx()
                    rotationZ = (1f - rise.value) * -3f
                    // The stamp pushes the paper down a hair; it springs back.
                    scaleX = 1f - jolt.value * 0.012f
                    scaleY = 1f - jolt.value * 0.012f
                }
        ) {
            // ── The pass body: what stays with you ──
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .shadow(3.dp, bodyShape, ambientColor = Ink.copy(alpha = 0.10f), spotColor = Ink.copy(alpha = 0.14f))
                    .background(Color.White, bodyShape)
                    .border(1.dp, Stroke, bodyShape)
                    .drawBehind {
                        // Perforation on the body's side, so the line stays after the
                        // stub has gone — that's what a torn ticket looks like.
                        val x = size.width - 0.5.dp.toPx()
                        drawLine(
                            color = Stroke,
                            start = Offset(x, notch.toPx() + 4.dp.toPx()),
                            end = Offset(x, size.height - notch.toPx() - 4.dp.toPx()),
                            strokeWidth = 1.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                                floatArrayOf(3.dp.toPx(), 4.dp.toPx())
                            )
                        )
                    }
                    .padding(start = GapM, end = GapS, top = GapM, bottom = GapM)
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(end = 52.dp) // the stamp's footprint
                        .graphicsLayer {
                            alpha = words.value
                            translationY = (1f - words.value) * 8.dp.toPx()
                        }
                ) {
                    Text(
                        text = if (firstName.isNotBlank()) "You're in, $firstName" else "You're in",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Text1,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (via.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = via,
                            fontSize = CaptionSize,
                            color = Text2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // The stamp. Ink only — no fill, no glow — at a hand-pressed angle.
                Canvas(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(56.dp)
                        .graphicsLayer {
                            val p = stamp.value
                            alpha = if (p <= 0f) 0f else 0.35f + 0.65f * p
                            val s = 1.7f - 0.7f * p
                            scaleX = s
                            scaleY = s
                            rotationZ = -12f
                        }
                ) {
                    val centre = Offset(size.width / 2f, size.height / 2f)
                    val r = size.minDimension / 2f - 2.dp.toPx()
                    val ink = Success.copy(alpha = 0.9f)
                    drawCircle(ink, radius = r, center = centre, style = StrokeStyle(width = 2.5.dp.toPx()))
                    drawCircle(ink, radius = r - 4.dp.toPx(), center = centre, style = StrokeStyle(width = 1.dp.toPx()))

                    if (tick.value > 0f) {
                        val k = r * 0.62f
                        tickPath.reset()
                        tickPath.moveTo(centre.x - k * 0.48f, centre.y + k * 0.02f)
                        tickPath.lineTo(centre.x - k * 0.12f, centre.y + k * 0.38f)
                        tickPath.lineTo(centre.x + k * 0.5f, centre.y - k * 0.36f)
                        tickMeasure.setPath(tickPath, false)
                        tickSegment.reset()
                        tickMeasure.getSegment(0f, tickMeasure.length * tick.value, tickSegment, true)
                        drawPath(
                            path = tickSegment,
                            color = ink,
                            style = StrokeStyle(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }
            }

            // ── The stub: what the gate keeps ──
            Box(
                modifier = Modifier
                    .width(stubWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val t = tear.value
                        // Hinged at the top of the perforation, the way a stub actually
                        // gives: it swings out, drops, and fades only at the very end.
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                        rotationZ = 24f * t
                        translationX = 10.dp.toPx() * t
                        translationY = 70.dp.toPx() * t * t
                        alpha = 1f - (t * t)
                    }
                    .shadow(3.dp, stubShape, ambientColor = Ink.copy(alpha = 0.10f), spotColor = Ink.copy(alpha = 0.14f))
                    .background(SuccessTint, stubShape)
                    .border(1.dp, Success.copy(alpha = 0.22f), stubShape),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "IN",
                        fontSize = BodySize,
                        fontWeight = FontWeight.Bold,
                        color = Success,
                        letterSpacing = 1.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = timeIn,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Success.copy(alpha = 0.8f),
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(Modifier.height(GapM))
        Text(
            text = "Taking you in…",
            fontSize = CaptionSize,
            color = Text2,
            textAlign = TextAlign.Center,
            modifier = Modifier.graphicsLayer {
                alpha = leave.value
                translationY = (1f - leave.value) * 8.dp.toPx()
            }
        )
    }
}

/**
 * One half of a paper ticket: rounded corners, with a half-circle bitten out of the top
 * and bottom edge on the perforation side. Two halves with mirrored notches sit flush
 * and read as one ticket until the stub tears away.
 */
private class TicketShape(
    private val notch: androidx.compose.ui.unit.Dp,
    private val notchOnRight: Boolean,
) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density,
    ): androidx.compose.ui.graphics.Outline {
        val corner = with(density) { 14.dp.toPx() }
        val n = with(density) { notch.toPx() }
        val card = Path().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    0f, 0f, size.width, size.height,
                    androidx.compose.ui.geometry.CornerRadius(corner)
                )
            )
        }
        val x = if (notchOnRight) size.width else 0f
        val bites = Path().apply {
            addOval(androidx.compose.ui.geometry.Rect(Offset(x, 0f), n))
            addOval(androidx.compose.ui.geometry.Rect(Offset(x, size.height), n))
        }
        val result = Path()
        result.op(card, bites, androidx.compose.ui.graphics.PathOperation.Difference)
        return androidx.compose.ui.graphics.Outline.Generic(result)
    }
}

// ── Phone + OTP input ───────────────────────────────────────────────────────
// Both of these replaced stock Material fields. The stock versions were not ugly,
// they were *generic*: a floating-label box for a phone number and a second one
// for a 6-digit code is what a framework gives you before anyone has designed the
// screen, and that is exactly what reads as unfinished. What follows is what the
// apps these users already open every day do — a fixed country code, digits that
// group as you type, and a code that lands one cell at a time.

/** "98765 43210" — the grouping Indian numbers are read and spoken in. */
private fun groupIndianDigits(digits: String): String =
    if (digits.length <= 5) digits else digits.take(5) + " " + digits.drop(5)

/** For the "Sent on WhatsApp to …" line: "+91 97013 77681". */
private fun prettyPhone(raw: String): String {
    val d = raw.filter { it.isDigit() }
    return if (raw.startsWith("+91") && d.length == 12) "+91 " + groupIndianDigits(d.drop(2)) else raw
}

/**
 * Groups the local part as it is typed without touching the stored value, so the
 * ViewModel keeps raw digits and the cursor still lands where the user expects.
 * [OffsetMapping] is what keeps the caret maths honest — dropping it is how these
 * fields end up putting the cursor in the wrong place after an edit.
 */
private val IndianGroupingTransformation = VisualTransformation { text ->
    val digits = text.text
    if (digits.startsWith("+")) {
        TransformedText(text, OffsetMapping.Identity)
    } else {
        TransformedText(
            androidx.compose.ui.text.AnnotatedString(groupIndianDigits(digits)),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = if (offset <= 5) offset else offset + 1
                override fun transformedToOriginal(offset: Int) = if (offset <= 5) offset else offset - 1
            }
        )
    }
}

/**
 * Number entry with the country code as a real part of the control.
 *
 * The `+91` is a fixed segment behind a hairline, not prose telling the user to
 * type one — but it steps out of the way the moment the value starts with `+`, so
 * an international number still works exactly as it did.
 */
@Composable
private fun PhoneNumberField(
    value: String,
    onValueChange: (String) -> Unit,
    isError: Boolean,
    onDone: () -> Unit,
) {
    val international = value.startsWith("+")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFFF8FAFC))
            .border(
                width = if (isError) 1.5.dp else 1.dp,
                color = if (isError) Danger else Stroke,
                shape = RoundedCornerShape(16.dp)
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!international) {
            Text(
                text = "+91",
                color = Text1,
                fontSize = BodySize,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 18.dp, end = 12.dp)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(24.dp)
                    .background(Stroke)
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text("98765 43210", color = Text3, fontSize = BodySize)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = Text1,
                    fontSize = BodySize,
                    fontWeight = FontWeight.SemiBold,
                    // Wider than body text: a phone number is read in chunks, and the
                    // extra tracking is what makes the grouping legible at a glance.
                    letterSpacing = 0.8.sp
                ),
                cursorBrush = SolidColor(Accent),
                visualTransformation = IndianGroupingTransformation,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Six cells for a six-digit code.
 *
 * One transparent [BasicTextField] stretched across the row owns the text, and the
 * cells are drawn from its value. That is deliberate: it keeps the real keyboard,
 * paste, and the SMS/WhatsApp autofill the platform already gives us — hand-rolling
 * six separate fields is how you lose all three and gain a focus-management bug.
 */
@Composable
private fun OtpCells(
    value: String,
    onValueChange: (String) -> Unit,
    isError: Boolean,
    onDone: () -> Unit,
    isVerifying: Boolean = false,
    count: Int = 6,
) {
    val focus = remember { FocusRequester() }
    val view = LocalView.current
    // The code screen exists to be typed into; opening it focused saves a tap.
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    // A tick per digit. The screen was silent in the hand — digits appeared and
    // nothing else happened, which is most of what "no feel" actually means.
    LaunchedEffect(value.length) {
        if (value.isNotEmpty()) {
            view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    // Wrong code: shake the row and buzz once, so the failure is felt where it
    // happened rather than only announced in red text below.
    val shake = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(isError) {
        if (isError) {
            view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            // Decaying left-right, not a single lurch — a lurch reads as a layout bug.
            listOf(14f, -11f, 8f, -5f, 0f).forEach {
                shake.animateTo(it, tween(durationMillis = 48, easing = LinearEasing))
            }
        } else {
            shake.snapTo(0f)
        }
    }

    // While the code is in flight the row used to sit there, complete and inert, with
    // only the button label changing to "Verifying…". A light sweeps across the digits
    // instead, so the wait happens where the user is already looking. Declared
    // unconditionally — a transition can't be created inside an `if` — and only read
    // while verifying.
    val checking = rememberInfiniteTransition(label = "otpChecking")
    val wave by checking.animateFloat(
        initialValue = -1f,
        targetValue = count.toFloat() + 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "otpWave"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = shake.value }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(count) { i ->
                val char = value.getOrNull(i)
                val filled = char != null
                // 1 when the sweep is over this cell, 0 once it's a cell away.
                val lit = if (isVerifying && !isError) {
                    (1f - kotlin.math.abs(wave - i)).coerceIn(0f, 1f)
                } else 0f
                // The caret cell is the next empty one, and stays put once the code is
                // complete so the row never looks unfocused mid-verify.
                val isCaret = i == value.length.coerceAtMost(count - 1) && value.length < count

                // The digit lands with a small spring instead of appearing. This is the
                // per-keystroke feedback the row was missing — keep the overshoot low,
                // a bouncy cell reads as a toy.
                val pop by animateFloatAsState(
                    targetValue = if (filled) 1f else 0.94f,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 900f),
                    label = "otpCellPop"
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .graphicsLayer {
                            // The sweep lifts each cell a touch as it passes. Tiny on
                            // purpose: this is a "working on it" cue, not a bounce.
                            val s = pop + 0.045f * lit
                            scaleX = s
                            scaleY = s
                            translationY = -3.dp.toPx() * lit
                        }
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (filled) Color.White else Color(0xFFF8FAFC))
                        .border(
                            width = if (isError || isCaret || lit > 0.35f) 1.5.dp else 1.dp,
                            color = when {
                                isError -> Danger
                                isCaret -> Accent
                                filled -> androidx.compose.ui.graphics.lerp(
                                    Text3.copy(alpha = 0.55f), Accent, lit
                                )
                                else -> Stroke
                            },
                            shape = RoundedCornerShape(14.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (filled) {
                        Text(
                            text = char.toString(),
                            color = Text1,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else if (isCaret) {
                        // A resting caret in the active cell — the cue that typing goes
                        // here, without a blinking cursor to chase.
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(22.dp)
                                .background(Accent.copy(alpha = 0.55f))
                        )
                    }
                }
            }
        }

        // The real input: invisible, full-bleed over the cells, so a tap anywhere on
        // the row opens the keyboard and the platform autofill still targets it.
        BasicTextField(
            value = value,
            onValueChange = { onValueChange(it.filter(Char::isDigit).take(count)) },
            singleLine = true,
            textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
            cursorBrush = SolidColor(Color.Transparent),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.NumberPassword,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier
                .matchParentSize()
                .focusRequester(focus)
        )
    }
}


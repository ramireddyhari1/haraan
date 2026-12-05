package com.haraan.app.ui.ads

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView
import com.haraan.app.data.AdItem
import com.haraan.app.data.ContentRepository
import com.haraan.app.data.RemoteConfigStore
import com.haraan.app.data.TokenStore
import com.haraan.app.ui.Feel
import com.haraan.app.ui.openExternalUrl
import com.haraan.app.ui.pressable
import com.haraan.app.ui.rewards.findActivity
import kotlinx.coroutines.launch

/** When the full-screen ad last showed on this phone, so it keeps to the admin's "once every N hours". */
private object AdPosterPacing {
    private const val PREFS = "actionboard_ad_poster"
    private const val KEY = "last_shown"

    fun due(context: Context, everyHours: Int): Boolean {
        val last = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY, 0L)
        return System.currentTimeMillis() - last >= everyHours * 3_600_000L
    }

    fun mark(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY, System.currentTimeMillis()).apply()
    }
}

/** An ad that arrives this long after the board is free is dropped: no poster jumping in mid-scroll. */
private const val LATE_AFTER_MS = 8_000L

/** The timer fill on the button — a neutral grey over white, like a cinema app's poster. */
private val TimerFill = Color(0xFF8A9099)

/**
 * The full-screen ad that follows the membership poster on opening the ActionBoard, in the same
 * frame: the creative over a blurred copy of itself and one button that runs down as a timer
 * before the poster steps aside on its own. Unlike the membership poster it has no Dismiss; Back
 * still closes it.
 *
 * Filled by a Haraan sponsor booked in /control → Marketing → Ads (placement
 * "actionboard_poster", a portrait picture) when one is running, else a Google AdMob native ad
 * (/control → Marketing → Ad networks). Plans with "No ActionBoard banner ad" (Hero) get neither —
 * the server sends nothing to them. [canShow] turns true once the membership poster is done (or
 * wasn't due), so the two never stack.
 */
@Composable
fun ActionBoardAdPoster(canShow: Boolean) {
    val cfg = RemoteConfigStore.config.ads.actionboardPoster
    val context = LocalContext.current
    val everyHours = cfg?.everyHours ?: 6
    val seconds = cfg?.seconds ?: 6

    var sponsor by remember { mutableStateOf<AdItem?>(null) }
    var native by remember { mutableStateOf<NativeAd?>(null) }
    var shown by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    var freeAt by remember { mutableLongStateOf(0L) }

    // Keyed on the unit: the config can be refreshed after launch (sign-in, account switch,
    // Hero bought) and a viewer whose plan hides this ad gets null — drop anything loaded.
    LaunchedEffect(cfg?.unitId) {
        if (cfg == null) {
            sponsor = null
            native?.destroy()
            native = null
        }
        if (!AdPosterPacing.due(context, everyHours)) return@LaunchedEffect
        val house = runCatching {
            ContentRepository().getAds("actionboard_poster", TokenStore.getToken(context))
        }.getOrNull().orEmpty().firstOrNull { !it.image.isNullOrBlank() }
        if (house != null) {
            sponsor = house
            return@LaunchedEffect
        }
        val unit = cfg?.unitId ?: return@LaunchedEffect
        val activity = context.findActivity() ?: return@LaunchedEffect
        if (!GoogleAds.ready(activity)) return@LaunchedEffect
        val ad = loadNative(activity, nativeUnit(unit), NativeAdOptions.NATIVE_MEDIA_ASPECT_RATIO_PORTRAIT)
            ?: return@LaunchedEffect
        if (activity.isDestroyed) ad.destroy() else native = ad
    }
    val latestNative by androidx.compose.runtime.rememberUpdatedState(native)
    DisposableEffect(Unit) { onDispose { latestNative?.destroy() } }

    LaunchedEffect(canShow) { if (canShow && freeAt == 0L) freeAt = SystemClock.elapsedRealtime() }
    LaunchedEffect(canShow, sponsor, native, freeAt) {
        if (!canShow || shown || freeAt == 0L) return@LaunchedEffect
        if (sponsor == null && native == null) return@LaunchedEffect
        if (SystemClock.elapsedRealtime() - freeAt > LATE_AFTER_MS) return@LaunchedEffect
        shown = true
        AdPosterPacing.mark(context)
        open = true
    }
    if (!open) return

    val close = { open = false }
    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val house = sponsor
        val ad = native
        when {
            house != null -> SponsorPoster(house, seconds, onDismiss = close)
            ad != null -> GooglePoster(ad, seconds, onDismiss = close)
        }
    }
}

/**
 * The frame both kinds share — black stage, blurred [backdrop] — with the creative and
 * its button in [content], which gets the entrance (0→1) and the timer (0→1).
 */
@Composable
private fun PosterFrame(
    backdrop: @Composable (enter: Float) -> Unit,
    seconds: Int,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(enter: Float, timer: Float) -> Unit,
) {
    val enter = remember { Animatable(0f) }
    val timer = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        enter.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 300f))
        // Never stays up for good: there's no Dismiss, so the timer always runs.
        timer.animateTo(1f, tween(seconds.coerceAtLeast(3) * 1000, easing = LinearEasing))
        onDismiss()
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        backdrop(enter.value)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f * enter.value)))
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // No Dismiss here (the membership poster before it has one): the ad steps aside when the
            // button's timer runs out, or with Back. The gap keeps the card where the poster's sits.
            Spacer(Modifier.height(48.dp))
            content(enter.value, timer.value)
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun BlurredBackdrop(enter: Float, image: Any?) {
    if (image != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val mod = Modifier.fillMaxSize().blur(48.dp).graphicsLayer { alpha = 0.85f * enter }
        if (image is ImageBitmap) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = mod)
        } else {
            AsyncImage(model = image, contentDescription = null, contentScale = ContentScale.Crop, modifier = mod)
        }
    } else {
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = enter }
                .background(Brush.verticalGradient(listOf(Color(0xFF2A2A2E), Color.Black))),
        )
    }
}

private fun Modifier.posterEntrance(enter: Float) = graphicsLayer {
    val s = 0.9f + 0.1f * enter
    scaleX = s; scaleY = s
    alpha = enter
    translationY = (1f - enter) * 60.dp.toPx()
}

/** A Haraan sponsor's own poster from /control, with its button and counted views and taps. */
@Composable
private fun SponsorPoster(ad: AdItem, seconds: Int, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { ContentRepository() }
    LaunchedEffect(ad.id) { repo.trackAd(context, ad.id, ContentRepository.AD_IMPRESSION, ad.placement) }
    val act = {
        scope.launch { repo.trackAd(context, ad.id, ContentRepository.AD_CLICK, ad.placement) }
        onDismiss()
        ad.ctaUrl?.takeIf { it.isNotBlank() }?.let { openExternalUrl(context, it) }
        Unit
    }

    PosterFrame(backdrop = { BlurredBackdrop(it, ad.image) }, seconds = seconds, onDismiss = onDismiss) { enter, timer ->
        Spacer(Modifier.weight(1f))
        val shape = RoundedCornerShape(16.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .posterEntrance(enter)
                .shadow(28.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(shape)
                .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
                .pressable(haptic = Feel.SELECT) { act() },
        ) {
            AsyncImage(model = ad.image, contentDescription = ad.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Text(
                listOfNotNull("Sponsored", ad.sponsor?.takeIf { it.isNotBlank() }).joinToString(" · "),
                color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(12.dp).clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        val btn = RoundedCornerShape(14.dp)
        Box(
            Modifier.fillMaxWidth().height(56.dp).graphicsLayer { alpha = enter }
                .clip(btn).background(Color.White).pressable(haptic = Feel.SELECT) { act() },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(timer).background(TimerFill.copy(alpha = 0.55f)))
            Text(ad.ctaText?.takeIf { it.isNotBlank() } ?: "Learn more", color = Color(0xFF111111), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}


/**
 * A Google native ad laid out as the poster: the creative large on a dark card, the advertiser's
 * icon, headline and line beneath it, an "Ad" tag, and the call to action as the timer button.
 * Everything Google sends is registered with one NativeAdView, as AdMob's policy requires.
 */
@Composable
private fun GooglePoster(ad: NativeAd, seconds: Int, onDismiss: () -> Unit) {
    val backdrop = remember(ad) {
        runCatching {
            (ad.images.firstOrNull()?.drawable ?: ad.mediaContent?.mainImage)?.toBitmap(360, 540)?.asImageBitmap()
        }.getOrNull()
    }
    PosterFrame(backdrop = { BlurredBackdrop(it, backdrop) }, seconds = seconds, onDismiss = onDismiss) { enter, timer ->
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val cardH = min(maxWidth * 1.5f, maxHeight - 56.dp - 40.dp)
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(cardH + 24.dp + 56.dp).posterEntrance(enter),
                factory = { ctx -> NativePosterView(ctx).also { it.bind(ad) }.root },
                update = { (it.tag as NativePosterView).setTimer(timer) },
            )
        }
    }
}

private class NativePosterView(context: Context) {
    val root = NativeAdView(context).also { it.tag = this }
    private val res = context.resources
    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), res.displayMetrics).toInt()

    private val adBadge = TextView(context).apply {
        text = "Ad"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(0xFF111111.toInt())
        background = GradientDrawable().apply { cornerRadius = dp(5).toFloat(); setColor(0xFFF2C94C.toInt()) }
        setPadding(dp(6), dp(1), dp(6), dp(1))
    }
    private val advertiser = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setTextColor(0xB3FFFFFF.toInt())
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }
    private val media = MediaView(context).apply { setImageScaleType(ImageView.ScaleType.FIT_CENTER) }
    private val icon = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        clipToOutline = true
        background = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(0x22FFFFFF) }
    }
    private val headline = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(android.graphics.Color.WHITE)
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
    }
    private val body = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTextColor(0xB3FFFFFF.toInt())
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
    }
    private val fill = ClipDrawable(
        GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(0x8C8A9099.toInt()) },
        Gravity.START, ClipDrawable.HORIZONTAL,
    )
    private val cta = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(0xFF111111.toInt())
        background = LayerDrawable(arrayOf(GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(android.graphics.Color.WHITE) }, fill))
    }

    init {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipToOutline = true
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF1E1E22.toInt(), 0xFF0B0B0D.toInt()),
            ).apply { cornerRadius = dp(16).toFloat(); setStroke(dp(1), 0x1FFFFFFF) }
            elevation = dp(14).toFloat()
        }
        card.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(8))
            addView(adBadge)
            // Room on the right for the AdChoices mark Google draws in the corner.
            addView(advertiser, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8); marginEnd = dp(28) })
        })
        card.addView(media, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        card.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(18))
            addView(icon, LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(12) })
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(headline)
                addView(body)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        })

        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        column.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        column.addView(cta, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)).apply { topMargin = dp(24) })
        root.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        root.headlineView = headline
        root.bodyView = body
        root.iconView = icon
        root.mediaView = media
        root.callToActionView = cta
        root.advertiserView = advertiser
    }

    fun bind(ad: NativeAd) {
        headline.text = ad.headline
        body.text = ad.body
        body.visibility = if (ad.body.isNullOrBlank()) View.GONE else View.VISIBLE
        advertiser.text = ad.advertiser ?: ""
        ad.icon?.drawable?.let { icon.setImageDrawable(it); icon.visibility = View.VISIBLE } ?: run { icon.visibility = View.GONE }
        cta.text = ad.callToAction?.takeIf { it.isNotBlank() } ?: "Learn more"
        ad.mediaContent?.let { media.mediaContent = it }
        root.setNativeAd(ad)
    }

    fun setTimer(progress: Float) {
        fill.level = (progress.coerceIn(0f, 1f) * 10_000).toInt()
    }
}

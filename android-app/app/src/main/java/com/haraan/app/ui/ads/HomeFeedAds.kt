package com.haraan.app.ui.ads

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView
import com.haraan.app.data.AdItem
import com.haraan.app.data.ContentRepository
import com.haraan.app.data.RemoteConfigStore
import com.haraan.app.ui.openExternalUrl
import com.haraan.app.ui.rewards.findActivity
import com.haraan.app.ui.theme.HaraanColors
import kotlinx.coroutines.launch

/*
 * Ad posts in the ActionBoard Home feed. One is slipped in after every N real posts and is drawn
 * like a post — author row, square creative, caption, action row — so it reads as part of the
 * feed instead of a box bolted on. A Haraan sponsor booked into the `home_feed` placement fills
 * it first; only when there is none does the AdMob native unit from /control → Marketing → Ad
 * networks fill it. Neither available = nothing is drawn, and the feed closes up.
 */

/** Native ads for the Home feed live above the ActionBoard list ads in the shared cache. */
private const val HOME_FEED_CACHE_BASE = 1_000

/** Real posts between two ad posts, from /control. */
fun homeFeedAdEvery(): Int = RemoteConfigStore.config.ads.homeFeedEvery

/** Whether the Home feed has anything to put between its posts. */
fun homeFeedHasAd(houseAds: List<AdItem>): Boolean =
    houseAds.isNotEmpty() || RemoteConfigStore.config.ads.homeFeedUnitId != null

/**
 * One ad post in the Home feed. [position] is which ad this is in the feed (0, 1, 2…): house
 * sponsors take turns by it, and a Google ad is kept per position so scrolling back and forth
 * doesn't reload it.
 */
@Composable
fun HomeFeedAdPost(position: Int, houseAds: List<AdItem>, modifier: Modifier = Modifier) {
    if (houseAds.isNotEmpty()) {
        FeedAdDivider()
        SponsorAdPost(ad = houseAds[position % houseAds.size], modifier = modifier)
        FeedAdDivider()
        return
    }
    val unitId = RemoteConfigStore.config.ads.homeFeedUnitId ?: return
    val context = LocalContext.current
    val cacheKey = HOME_FEED_CACHE_BASE + position
    var ad by remember(unitId, position) { mutableStateOf(NativeAdCache.get(cacheKey)) }

    LaunchedEffect(unitId, position) {
        if (ad != null) return@LaunchedEffect
        val activity = context.findActivity() ?: return@LaunchedEffect
        if (!GoogleAds.readyWithRetry(activity)) return@LaunchedEffect
        // Square creative: the feed's own photos are 1:1, so a landscape strip would stand out.
        val loaded = loadNativeWithRetry(
            activity,
            nativeUnit(unitId),
            NativeAdOptions.NATIVE_MEDIA_ASPECT_RATIO_SQUARE,
        ) ?: return@LaunchedEffect
        if (activity.isDestroyed) {
            loaded.destroy()
            return@LaunchedEffect
        }
        NativeAdCache.put(cacheKey, loaded)
        ad = loaded
    }

    // Nothing at all, dividers included, until Google has an ad: a no-fill leaves no gap.
    val current = ad ?: return
    FeedAdDivider()
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { ctx -> NativeAdPost(ctx).root },
        update = { (it.tag as NativeAdPost).bind(current) },
    )
    FeedAdDivider()
}

/** The hairline that sets an ad post apart from the real posts above and below it. */
@Composable
private fun FeedAdDivider() {
    androidx.compose.material3.HorizontalDivider(color = HaraanColors.BorderLight, thickness = 1.dp)
}

/** A Haraan sponsor drawn as a feed post. Impression on show, click tracked before the link. */
@Composable
private fun SponsorAdPost(ad: AdItem, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { ContentRepository() }
    LaunchedEffect(ad.id) { repo.trackAd(context, ad.id, ContentRepository.AD_IMPRESSION, ad.placement, null) }

    val open: () -> Unit = {
        if (!ad.ctaUrl.isNullOrBlank()) {
            scope.launch { repo.trackAd(context, ad.id, ContentRepository.AD_CLICK, ad.placement, null) }
            openExternalUrl(context, ad.ctaUrl)
        }
    }

    Column(modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        // Author row — the sponsor stands where a player's name would.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = open)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(38.dp).clip(CircleShape).background(HaraanColors.Field),
                contentAlignment = Alignment.Center,
            ) {
                val logo = ad.logo ?: ad.image
                if (!logo.isNullOrBlank()) {
                    AsyncImage(
                        model = logo,
                        contentDescription = ad.sponsor ?: ad.title,
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                    )
                } else {
                    Text(
                        (ad.sponsor ?: ad.title).take(1).uppercase(),
                        color = HaraanColors.TextSecondary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    ad.sponsor ?: ad.title,
                    color = HaraanColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text("Sponsored", color = HaraanColors.TextMuted, fontSize = 12.sp)
            }
        }
        if (!ad.image.isNullOrBlank()) {
            AsyncImage(
                model = ad.image,
                contentDescription = ad.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(HaraanColors.Field)
                    .clickable(onClick = open),
            )
        }
        // Caption, then the sponsor's button where the like row sits on a real post.
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                ad.title,
                color = HaraanColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            ad.subtitle?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(2.dp))
                Text(it, color = HaraanColors.TextSecondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (!ad.ctaUrl.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(HaraanColors.EventsBlue)
                        .clickable(onClick = open)
                        .padding(vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        ad.ctaText?.takeIf { it.isNotBlank() } ?: "Learn more",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

/**
 * A Google native ad drawn as a feed post: edge-to-edge like the real ones, an author row with
 * the advertiser's icon and a "Sponsored" line, a square creative, the headline and body as the
 * caption, and the call-to-action button. Every asset is registered with the NativeAdView, as
 * AdMob's policy requires, and the headline carries the "Ad" tag Google asks for.
 */
private class NativeAdPost(context: android.content.Context) {
    /** The NativeAdView is final in the Ads SDK, so the post owns one instead of being one. */
    val root = NativeAdView(context).also { it.tag = this }
    private val resources = context.resources
    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
    private fun argb(c: Color) = android.graphics.Color.argb(
        (c.alpha * 255).toInt(), (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt(),
    )

    private val icon = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        clipToOutline = true
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(argb(HaraanColors.Field)) }
        outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
    }
    private val advertiser = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(argb(HaraanColors.TextPrimary))
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }
    private val sponsored = TextView(context).apply {
        text = "Sponsored"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setTextColor(argb(HaraanColors.TextMuted))
    }
    private val adBadge = TextView(context).apply {
        text = "Ad"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(android.graphics.Color.WHITE)
        background = GradientDrawable().apply { cornerRadius = dp(4).toFloat(); setColor(argb(HaraanColors.EventsBlue)) }
        setPadding(dp(5), dp(1), dp(5), dp(1))
    }
    private val media = MediaView(context).apply { setBackgroundColor(argb(HaraanColors.Field)) }
    private val headline = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(argb(HaraanColors.TextPrimary))
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
    }
    private val body = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTextColor(argb(HaraanColors.TextSecondary))
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
    }
    private val cta = Button(context).apply {
        isAllCaps = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(android.graphics.Color.WHITE)
        background = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(argb(HaraanColors.EventsBlue)) }
        stateListAnimator = null
        minHeight = dp(44)
    }

    init {
        val post = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(argb(HaraanColors.Surface))
            setPadding(0, 0, 0, dp(6))
        }
        // Author row.
        post.addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(10), dp(14), dp(10))
                addView(icon, LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(10) })
                addView(
                    LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(advertiser)
                        addView(sponsored)
                    },
                    // Leaves room on the right for the AdChoices icon Google draws over the corner.
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(28) },
                )
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        // Square creative, edge to edge like a real post's photo.
        post.addView(
            media,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, resources.displayMetrics.widthPixels),
        )
        // Caption: "Ad" tag then the headline, the body under it.
        post.addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(10), dp(16), 0)
                addView(adBadge, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
                addView(headline, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        post.addView(
            body,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(16); marginEnd = dp(16); topMargin = dp(2)
            },
        )
        post.addView(
            cta,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(16); marginEnd = dp(16); topMargin = dp(10)
            },
        )
        root.addView(post, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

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
        // The advertiser's name is the "author"; without one the headline stands in for it.
        advertiser.text = ad.advertiser?.takeIf { it.isNotBlank() } ?: ad.headline ?: "Sponsored"
        ad.icon?.drawable?.let { icon.setImageDrawable(it); icon.visibility = View.VISIBLE }
            ?: run { icon.visibility = View.INVISIBLE }
        cta.text = ad.callToAction ?: "Learn more"
        cta.visibility = if (ad.callToAction.isNullOrBlank()) View.GONE else View.VISIBLE
        val content = ad.mediaContent
        if (content != null) {
            media.mediaContent = content
            // Keep the creative's own shape between square and 1.91:1, never taller than wide.
            val ratio = content.aspectRatio.takeIf { it > 0f }?.coerceIn(1f, 1.91f) ?: 1f
            media.layoutParams = media.layoutParams.apply {
                height = (resources.displayMetrics.widthPixels / ratio).toInt()
            }
            media.visibility = View.VISIBLE
        } else {
            media.visibility = View.GONE
        }
        root.setNativeAd(ad)
    }
}

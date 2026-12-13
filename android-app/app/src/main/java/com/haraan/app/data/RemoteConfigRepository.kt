package com.haraan.app.data

import com.haraan.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/** App branding/theme pushed from /control → Branding & theme. */
data class AppTheme(
    val appName: String? = null,
    val tagline: String? = null,
    val primaryColor: String? = null,
    val accentColor: String? = null,
    val logo: String? = null,
    val supportWhatsapp: String? = null,
)

/** Where/whether to open a realtime (Reverb) connection. */
data class RealtimeConfig(
    val enabled: Boolean = false,
    val key: String? = null,
    val host: String? = null,
    val port: Int = 443,
    val scheme: String = "https",
    val channel: String = "content",
)

/**
 * Google AdMob spots in the ActionBoard, from /control → Marketing → Ad networks. A null spot
 * stays empty: switched off, no unit set, or the member's plan has no ads.
 */
data class NetworkAdsConfig(
    /** Native ad between matches in the ActionBoard lists, one after every [feedEvery] matches. */
    val feedUnitId: String? = null,
    val feedEvery: Int = 5,
    /** Sponsored post drawn like a normal post in the Home feed, one after every [homeFeedEvery] posts. */
    val homeFeedUnitId: String? = null,
    val homeFeedEvery: Int = 4,
    /** Banner on the match screen, where the match sponsor goes. */
    val matchUnitId: String? = null,
    /** Banner in the Pulse strip above the sport filters (only when no Haraan banner is set). */
    val pulseUnitId: String? = null,
    /** Banner at the top of the ActionBoard, under the plan banner (hidden for Hero by plan). */
    val actionboardUnitId: String? = null,
    /** Full-screen ad on opening the ActionBoard, after the membership poster (hidden for Hero by plan). */
    val actionboardPoster: AdPosterConfig? = null,
)

/** The ActionBoard full-screen ad: AdMob native unit, at most once every [everyHours] per phone, closes after [seconds] (0 = never). */
data class AdPosterConfig(val unitId: String, val everyHours: Int, val seconds: Int)

/**
 * The membership banner at the top of the Actionboard, from /control → Finance → Membership
 * settings. Null when switched off, when the viewer already pays, or when the plan has no price
 * on sale; the server words it and prices it, the app only draws it.
 */
data class MembershipPromoConfig(
    /** "join" for a free-plan viewer, "upgrade" for a paid member offered the next plan up. */
    val kind: String,
    val planCode: String,
    val planName: String,
    val title: String,
    val body: String,
    val cta: String,
    val pricePaise: Long,
    val interval: String,
    val snoozeDays: Int,
    /** The member's plan on an upgrade banner. */
    val currentPlanName: String? = null,
    /** Every plan offered, each at its monthly price (join: Pro and Hero; upgrade: just the target). */
    val plans: List<PromoPlan> = emptyList(),
    /** What the offered plan adds over the member's own (upgrade only). */
    val extras: List<com.haraan.app.data.membership.PlanFeature> = emptyList(),
    /** The admin's uploaded poster for the full-screen version; null → the app draws one. */
    val posterUrl: String? = null,
    /** Full-screen poster on opening the Actionboard: at most once per this many days. Null = off. */
    val interstitialEveryDays: Int? = null,
    /** Seconds before the full-screen poster closes itself; 0 = it waits for a tap. */
    val interstitialSeconds: Int = 0,
) {
    val isUpgrade: Boolean get() = kind == "upgrade"
}

data class PromoPlan(val code: String, val name: String, val pricePaise: Long, val interval: String)

/** /control → Platform → Operations → Maintenance mode. */
data class MaintenanceConfig(
    val enabled: Boolean = false,
    val title: String = "",
    val message: String = "",
)

/**
 * /control → Platform → ActionBoard tour: the first-run spotlight walkthrough. Null when the
 * server never sent one (offline, an older backend) — the app then runs its built-in copy.
 * [version] goes up when the admin asks for it to be shown again on every phone.
 */
data class ActionBoardTourConfig(
    val enabled: Boolean = true,
    val version: Int = 1,
    val button: String = "",
    /** Seconds each step stays up before the tour moves on by itself (it loops). */
    val stepSeconds: Int = 3,
    /** Steps in order; a step the admin switched off is not in the list. */
    val steps: List<TourStepConfig> = emptyList(),
)

data class TourStepConfig(val key: String, val title: String)

/** Resolved remote config: feature flags + theme + realtime endpoint. */
data class RemoteConfig(
    val features: Map<String, Boolean> = emptyMap(),
    val theme: AppTheme = AppTheme(),
    val realtime: RealtimeConfig = RealtimeConfig(),
    val ads: NetworkAdsConfig = NetworkAdsConfig(),
    val maintenance: MaintenanceConfig = MaintenanceConfig(),
    val membershipPromo: MembershipPromoConfig? = null,
    /** The viewer's plan hides ads (plan feature `ads.hidden`): ad-shaped strips are left out. */
    val adFree: Boolean = false,
    /** /control → Platform → Launch splash, as sent. Saved on the phone for the NEXT launch. */
    val splashJson: String? = null,
    /** /control → Platform → ActionBoard tour. Null until a config with it has arrived. */
    val actionboardTour: ActionBoardTourConfig? = null,
)

/**
 * Fetches GET /api/config — feature flags + branding resolved for the current
 * viewer. Sends the app version (X-App-Version) so version-gated flags work, and
 * the JWT when available so per-user rollouts/district targeting apply.
 * Anonymous-safe: returns null on any failure so callers keep their defaults.
 */
class RemoteConfigRepository(private val baseUrl: String = ApiConfig.BASE_URL) {
    suspend fun fetch(token: String?): RemoteConfig? = withContext(Dispatchers.IO) {
        try {
            val connection = (URL("$baseUrl/api/config").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 15000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("X-App-Version", BuildConfig.VERSION_NAME)
                if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
            }
            val code = connection.responseCode
            val stream = if (code >= 400) connection.errorStream else connection.inputStream
            val body = stream?.let { BufferedReader(InputStreamReader(it)).use { r -> r.readText() } } ?: ""
            connection.disconnect()
            if (code !in 200..299) return@withContext null

            val root = JSONObject(body)

            val featuresObj = root.optJSONObject("features") ?: JSONObject()
            val features = featuresObj.keys().asSequence()
                .associateWith { featuresObj.optBoolean(it, false) }

            val t = root.optJSONObject("theme") ?: JSONObject()
            fun str(k: String) = t.optString(k).takeIf { it.isNotBlank() && it != "null" }

            val rt = root.optJSONObject("realtime") ?: JSONObject()
            fun rtStr(k: String) = rt.optString(k).takeIf { it.isNotBlank() && it != "null" }

            val ads = root.optJSONObject("ads")
            val adsFeed = ads?.optJSONObject("feed")
            val adsHomeFeed = ads?.optJSONObject("home_feed")
            val adsMatch = ads?.optJSONObject("match")
            val adsPulse = ads?.optJSONObject("pulse")
            val adsActionboard = ads?.optJSONObject("actionboard")
            val adsPoster = ads?.optJSONObject("actionboard_poster")
            val mt = root.optJSONObject("operations")?.optJSONObject("maintenance")
            fun mtStr(k: String) = mt?.optString(k)?.takeIf { it.isNotBlank() && it != "null" } ?: ""

            fun unit(o: JSONObject?) = o?.optString("unit_id")?.takeIf { it.startsWith("ca-app-pub-") }

            RemoteConfig(
                features = features,
                theme = AppTheme(
                    appName = str("app_name"),
                    tagline = str("tagline"),
                    primaryColor = str("primary_color"),
                    accentColor = str("accent_color"),
                    logo = str("logo"),
                    supportWhatsapp = str("support_whatsapp"),
                ),
                realtime = RealtimeConfig(
                    enabled = rt.optBoolean("enabled", false),
                    key = rtStr("key"),
                    host = rtStr("host"),
                    port = rt.optInt("port", 443),
                    scheme = rt.optString("scheme", "https"),
                    channel = rt.optString("channel", "content"),
                ),
                ads = NetworkAdsConfig(
                    feedUnitId = unit(adsFeed),
                    feedEvery = (adsFeed?.optInt("every", 5) ?: 5).coerceAtLeast(2),
                    homeFeedUnitId = unit(adsHomeFeed),
                    homeFeedEvery = (adsHomeFeed?.optInt("every", 4) ?: 4).coerceAtLeast(2),
                    matchUnitId = unit(adsMatch),
                    pulseUnitId = unit(adsPulse),
                    actionboardUnitId = unit(adsActionboard),
                    actionboardPoster = unit(adsPoster)?.let { id ->
                        AdPosterConfig(
                            unitId = id,
                            everyHours = adsPoster!!.optInt("every_hours", 6).coerceIn(0, 168),
                            seconds = adsPoster.optInt("seconds", 6).coerceIn(3, 30),
                        )
                    },
                ),
                maintenance = MaintenanceConfig(
                    enabled = mt?.optBoolean("enabled", false) ?: false,
                    title = mtStr("title"),
                    message = mtStr("message"),
                ),
                splashJson = root.optJSONObject("splash")?.toString(),
                adFree = root.optBoolean("ad_free", false),
                actionboardTour = root.optJSONObject("actionboard_tour")?.let { t ->
                    val steps = t.optJSONArray("steps")
                    ActionBoardTourConfig(
                        enabled = t.optBoolean("enabled", true),
                        version = t.optInt("version", 1).coerceAtLeast(1),
                        button = t.optString("button").takeIf { it != "null" }.orEmpty().trim(),
                        stepSeconds = t.optInt("seconds", 3).coerceIn(2, 15),
                        steps = if (steps == null) emptyList() else (0 until steps.length()).mapNotNull { i ->
                            val o = steps.optJSONObject(i) ?: return@mapNotNull null
                            val key = o.optString("key").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                            TourStepConfig(key, o.optString("title").takeIf { it != "null" }.orEmpty().trim())
                        },
                    )
                },
                membershipPromo = root.optJSONObject("membership_promo")?.let { p ->
                    fun pStr(k: String) = p.optString(k).takeIf { it.isNotBlank() && it != "null" }
                    val code = pStr("plan_code")
                    val price = p.optLong("price_paise", 0L)
                    fun arr(k: String) = p.optJSONArray(k)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
                    if (code == null || price <= 0L) null else MembershipPromoConfig(
                        kind = pStr("kind") ?: "join",
                        posterUrl = pStr("poster_url")?.takeIf { it.startsWith("http") },
                        interstitialEveryDays = p.optJSONObject("interstitial")?.optInt("every_days", 1)?.coerceAtLeast(0),
                        interstitialSeconds = p.optJSONObject("interstitial")?.optInt("auto_close_seconds", 0)?.coerceIn(0, 60) ?: 0,
                        currentPlanName = pStr("current_plan_name"),
                        plans = arr("plans").mapNotNull { o ->
                            val c = o.optString("code").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                            PromoPlan(c, o.optString("name", c), o.optLong("price_paise", 0L), o.optString("interval", "month"))
                        }.filter { it.pricePaise > 0L },
                        extras = arr("extras").mapNotNull { o ->
                            val k = o.optString("key").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                            com.haraan.app.data.membership.PlanFeature(
                                key = k,
                                name = o.optString("name", k),
                                type = o.optString("type", "boolean"),
                                unit = o.optString("unit").takeIf { it.isNotBlank() && it != "null" },
                                imageUrl = o.optString("image_url").takeIf { it.startsWith("http") },
                                enabled = true,
                                limit = if (o.isNull("limit")) null else o.optInt("limit"),
                                unlimited = o.optBoolean("unlimited", false),
                            )
                        },
                        planCode = code,
                        planName = pStr("plan_name") ?: code,
                        title = pStr("title") ?: "",
                        body = pStr("body") ?: "",
                        cta = pStr("cta") ?: "See plans",
                        pricePaise = price,
                        interval = pStr("interval") ?: "month",
                        snoozeDays = p.optInt("snooze_days", 3).coerceAtLeast(1),
                    )
                },
            )
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) android.util.Log.w("HaraanAds", "config fetch failed", e)
            null
        }
    }
}

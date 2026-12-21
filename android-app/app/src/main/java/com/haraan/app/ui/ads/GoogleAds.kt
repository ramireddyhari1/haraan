package com.haraan.app.ui.ads

import android.app.Activity
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume

/**
 * The one way into the Google Mobile Ads SDK: the consent check (Google UMP), then a single
 * lazy initialise. Shared by the rewarded videos and the ActionBoard ad spots, so the SDK still
 * never starts at app launch — only when a screen actually has an ad to request — and never
 * for a member whose plan has no ads (the server sends them no ad unit at all).
 */
object GoogleAds {
    @Volatile private var initialised = false
    @Volatile private var consentRefreshed = false

    /**
     * Several ad spots compose at once (feed cards, banner strip, match banner). Without this
     * they each fired their own consent update and consent form at the same moment, and the
     * losers could come back "can't request ads" — which is why ads showed only sometimes.
     */
    private val lock = Mutex()

    /** True when an ad may be requested now: consent is settled and the SDK is up. */
    suspend fun ready(activity: Activity): Boolean = lock.withLock {
        if (!consent(activity)) return@withLock false
        initialise(activity)
        true
    }

    /**
     * Delays between tries for an ad spot that came back empty (no fill, network blip). AdMob
     * fills only about one request in five for this app, so a spot keeps asking every two
     * minutes for a while (~13 min in all) instead of giving up after the first minute and a half.
     */
    val RETRY_DELAYS_MS = longArrayOf(3_000, 10_000, 30_000, 60_000, 120_000, 120_000, 120_000, 120_000, 120_000)

    /** [ready] for an ad spot on screen: a failed consent check is tried again a few times. */
    suspend fun readyWithRetry(activity: Activity): Boolean {
        if (ready(activity)) return true
        for (wait in RETRY_DELAYS_MS) {
            kotlinx.coroutines.delay(wait)
            if (activity.isDestroyed) return false
            if (ready(activity)) return true
        }
        return false
    }

    /**
     * Ads are requested only when the player can be asked or already agreed. The consent status
     * is refreshed once per app run (Google's guidance), not on every ad spot that scrolls in —
     * but only once it actually succeeded: a failed update (no network at launch) is retried by
     * the next ad spot instead of switching ads off for the whole run.
     */
    private suspend fun consent(activity: Activity): Boolean {
        val info = UserMessagingPlatform.getConsentInformation(activity)
        if (consentRefreshed) return info.canRequestAds()
        val ok = suspendCancellableCoroutine { cont ->
            info.requestConsentInfoUpdate(
                activity,
                ConsentRequestParameters.Builder().build(),
                {
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                        if (cont.isActive) cont.resume(true)
                    }
                },
                { error ->
                    // Debug only: why a spot stayed empty is otherwise invisible.
                    if (com.haraan.app.BuildConfig.DEBUG) {
                        android.util.Log.w("HaraanAds", "consent update failed: ${error.errorCode} ${error.message}")
                    }
                    if (cont.isActive) cont.resume(false)
                },
            )
        }
        // Settled also when the update failed but Google will still take ad requests — e.g.
        // "Publisher misconfiguration: no form(s) configured for the input app ID", which is a
        // console setting, not a transient error. Without this every ad spot re-ran the update.
        if (ok || info.canRequestAds()) consentRefreshed = true
        if (com.haraan.app.BuildConfig.DEBUG) {
            android.util.Log.w("HaraanAds", "consent ok=$ok canRequestAds=${info.canRequestAds()} status=${info.consentStatus}")
        }
        return info.canRequestAds()
    }

    private suspend fun initialise(activity: Activity) {
        if (initialised) return
        suspendCancellableCoroutine { cont ->
            MobileAds.initialize(activity.applicationContext) {
                initialised = true
                if (cont.isActive) cont.resume(Unit)
            }
        }
    }
}

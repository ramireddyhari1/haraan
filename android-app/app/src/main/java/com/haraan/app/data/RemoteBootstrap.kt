package com.haraan.app.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Loads app-wide server state: remote config (feature flags + theme + realtime
 * endpoint) and the translation overlay for the active locale. Best-effort —
 * failures leave the in-memory stores at their defaults, so the app still works
 * offline or against an old backend. Individual reloads are also used by the
 * realtime client to refresh a single domain on a `content.updated` signal.
 */
object RemoteBootstrap {
    private val configRepo = RemoteConfigRepository()
    private val i18nRepo = LocalizationRepository()

    suspend fun load(context: Context) {
        // One attempt inline, so the caller can open the realtime socket as soon as possible;
        // only a failure falls back to the retry ladder, off to one side.
        if (!reloadConfig(context)) reloadConfigSoon(context)
        reloadTranslations(context)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pending: Job? = null

    /**
     * Re-fetch the config without waiting — after sign-in, sign-out, an account switch or a
     * plan change, since the plan promo and the ad spots in it depend on who is asking.
     * A newer call cancels an older one still in flight, so the last session always wins.
     */
    fun reloadConfigSoon(context: Context) {
        val app = context.applicationContext
        synchronized(this) {
            pending?.cancel()
            pending = scope.launch { reloadConfigWithRetry(app) }
        }
    }

    /** Waits between tries when /api/config could not be reached. */
    private val CONFIG_RETRY_MS = longArrayOf(3_000, 10_000, 30_000, 60_000)

    /**
     * [reloadConfig], tried again when the server could not be reached. One attempt was enough
     * to leave a whole app run with no ads and no plan banner after a single blip at launch:
     * everything the server decides per viewer stays at its defaults until a fetch answers.
     */
    suspend fun reloadConfigWithRetry(context: Context) {
        if (reloadConfig(context)) return
        for (wait in CONFIG_RETRY_MS) {
            kotlinx.coroutines.delay(wait)
            if (reloadConfig(context)) return
        }
    }

    /** True when a fresh config arrived. */
    suspend fun reloadConfig(context: Context): Boolean {
        // Only a real session is sent: the guest marker / an expired JWT would be answered as
        // anonymous at best (free plan -> "Get Hero" + ads) and 401 at worst.
        val fresh = configRepo.fetch(TokenStore.getSignedInToken(context)) ?: return false
        RemoteConfigStore.update(fresh)
        // The splash plays before this call can answer, so it reads what we save here next launch.
        fresh.splashJson?.let { json -> com.haraan.app.ui.saveSplashConfig(context, json) }
        return true
    }

    suspend fun reloadTranslations(context: Context) {
        val bundle = i18nRepo.fetchBundle(LanguageManager.getLanguage(context))
        if (bundle.isNotEmpty()) {
            TranslationStore.update(bundle)
        }
    }
}

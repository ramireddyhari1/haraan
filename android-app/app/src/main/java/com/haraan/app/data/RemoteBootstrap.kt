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
        reloadConfig(context)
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
            pending = scope.launch { reloadConfig(app) }
        }
    }

    suspend fun reloadConfig(context: Context) {
        // Only a real session is sent: the guest marker / an expired JWT would be answered as
        // anonymous at best (free plan -> "Get Hero" + ads) and 401 at worst.
        configRepo.fetch(TokenStore.getSignedInToken(context))?.let {
            RemoteConfigStore.update(it)
            // The splash plays before this call can answer, so it reads what we save here next launch.
            it.splashJson?.let { json -> com.haraan.app.ui.saveSplashConfig(context, json) }
        }
    }

    suspend fun reloadTranslations(context: Context) {
        val bundle = i18nRepo.fetchBundle(LanguageManager.getLanguage(context))
        if (bundle.isNotEmpty()) {
            TranslationStore.update(bundle)
        }
    }
}

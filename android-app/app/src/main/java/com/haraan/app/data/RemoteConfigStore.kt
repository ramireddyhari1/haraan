package com.haraan.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * App-wide snapshot of the latest remote config. Backed by Compose state so any
 * composable reading [config] (or [isEnabled]) recomposes when it's refreshed at
 * launch. Defaults are empty, so before the first fetch the app behaves exactly
 * as it did pre-remote-config.
 */
object RemoteConfigStore {
    var config by mutableStateOf(RemoteConfig())
        private set

    /** True once a config from the server has landed in this app run (defaults until then). */
    var loaded by mutableStateOf(false)
        private set

    /**
     * Drop what /api/config answered for the PREVIOUS viewer, keeping what is the same for
     * everyone (theme, flags, realtime, splash). Called the moment the session changes, because
     * the refetch is async and can fail: until it lands, showing nothing is right, while showing
     * the last viewer's answer puts "Get Hero" in front of a Hero member and ads in front of an
     * ad-free plan.
     */
    fun clearViewerScoped() {
        config = config.copy(ads = NetworkAdsConfig(), membershipPromo = null)
    }

    fun update(value: RemoteConfig) {
        config = value
        loaded = true
        com.haraan.app.maintenance.MaintenanceState.fromConfig(value.maintenance)
    }

    /** True only when the flag exists and is enabled for this viewer. */
    fun isEnabled(key: String): Boolean = config.features[key] == true

    val theme: AppTheme get() = config.theme
}

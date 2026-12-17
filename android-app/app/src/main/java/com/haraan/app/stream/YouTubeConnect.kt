package com.haraan.app.stream

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.haraan.app.BuildConfig

/**
 * "Connect YouTube": asks Google for permission to manage the player's YouTube live streams and
 * returns a one-time **server auth code** for Haraan's web OAuth client. Only the server can
 * turn that code into a lasting grant (it holds the client secret), so the grant never lives on
 * the phone. Same Cloud project and web client as "Continue with Google".
 */
object YouTubeConnect {
    private const val TAG = "YouTubeConnect"
    const val SCOPE = "https://www.googleapis.com/auth/youtube.force-ssl"

    sealed interface Outcome {
        data class Code(val authCode: String) : Outcome
        data object Cancelled : Outcome
        data class Failed(val message: String) : Outcome
    }

    val isConfigured: Boolean get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    internal fun request(): AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(SCOPE)))
        // forceCodeForRefreshToken: always mint a code that yields a refresh token, so a
        // reconnect after "remove access" works without the server keeping a stale grant.
        .requestOfflineAccess(BuildConfig.GOOGLE_WEB_CLIENT_ID, true)
        .build()

    internal fun outcome(result: AuthorizationResult): Outcome {
        val code = result.serverAuthCode
        return if (code.isNullOrBlank()) {
            Outcome.Failed("Google didn’t return a YouTube permission. Please try again.")
        } else {
            Outcome.Code(code)
        }
    }

    internal fun failure(e: Exception): Outcome {
        Log.w(TAG, "YouTube authorization failed", e)
        val status = (e as? ApiException)?.statusCode
        return when (status) {
            CommonStatusCodes.CANCELED -> Outcome.Cancelled
            CommonStatusCodes.NETWORK_ERROR -> Outcome.Failed("No connection. Check your internet and try again.")
            else -> Outcome.Failed("Google couldn’t connect YouTube on this phone. Please try again.")
        }
    }
}

/**
 * Returns a function that runs the Connect YouTube flow and calls [onOutcome] once: with a code
 * (send it to the server), Cancelled (the player backed out), or Failed (a reason to show).
 */
@Composable
fun rememberYouTubeConnect(onOutcome: (YouTubeConnect.Outcome) -> Unit): () -> Unit {
    val context = LocalContext.current
    val emit by rememberUpdatedState(onOutcome)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode != Activity.RESULT_OK) {
            emit(YouTubeConnect.Outcome.Cancelled)
            return@rememberLauncherForActivityResult
        }
        try {
            val result = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(res.data)
            emit(YouTubeConnect.outcome(result))
        } catch (e: Exception) {
            emit(YouTubeConnect.failure(e))
        }
    }
    return remember(context, launcher) {
        {
            if (!YouTubeConnect.isConfigured) {
                emit(YouTubeConnect.Outcome.Failed("YouTube isn’t set up in this build of Haraan."))
            } else {
                val activity = context.findActivity()
                val client = if (activity != null) Identity.getAuthorizationClient(activity) else Identity.getAuthorizationClient(context)
                client.authorize(YouTubeConnect.request())
                    .addOnSuccessListener { result ->
                        val pending = result.pendingIntent
                        if (result.hasResolution() && pending != null) {
                            launcher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                        } else {
                            emit(YouTubeConnect.outcome(result))
                        }
                    }
                    .addOnFailureListener { e -> emit(YouTubeConnect.failure(e)) }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

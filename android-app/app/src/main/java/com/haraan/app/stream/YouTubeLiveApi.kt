package com.haraan.app.stream

import com.haraan.app.data.ApiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * YouTube Live over HTTP. The video never goes through Haraan: these calls connect the player's
 * own YouTube channel and have the server create / end the broadcast on it. The phone then
 * pushes video straight to YouTube's RTMPS address.
 *
 * Channel: [state], [connect] (one-time Google auth code), [check] (is live on yet?), [disconnect].
 * Streaming: [start] → address + key, [heartbeat] every ~20 s, [stop].
 */
object YouTubeLiveApi {

    data class Channel(
        val available: Boolean,
        /** The player's plan includes YouTube Live (Hero at launch). */
        val allowed: Boolean,
        val connected: Boolean,
        val needsReconnect: Boolean,
        val title: String,
        val thumbnail: String,
        /** null = not checked yet; false = live isn't turned on for the channel. */
        val liveEnabled: Boolean?,
    )

    data class Stream(
        val stream: Long,
        val ingestUrl: String,
        val streamKey: String,
        val videoId: String,
        val watchUrl: String,
        val privacy: String,
        val heartbeatSeconds: Int,
    ) {
        /** RootEncoder takes the whole address: base + "/" + key. */
        val rtmpUrl: String get() = ingestUrl.trimEnd('/') + "/" + streamKey
    }

    data class Beat(val onAir: Boolean, val status: String, val reason: String, val message: String)

    /** A refusal in the server's own words, with its code (not_connected, live_not_enabled…). */
    data class Refused(val code: String, val message: String)

    sealed interface Result<out T> {
        data class Ok<T>(val value: T) : Result<T>
        data class No(val refused: Refused) : Result<Nothing>
    }

    suspend fun state(token: String): Result<Channel> = call("GET", "/api/youtube", null, token, ::channel)

    suspend fun connect(token: String, authCode: String): Result<Channel> =
        call("POST", "/api/youtube/connect", JSONObject().put("auth_code", authCode), token, ::channel)

    suspend fun check(token: String): Result<Channel> = call("POST", "/api/youtube/check", JSONObject(), token, ::channel)

    suspend fun disconnect(token: String): Result<Channel> = call("DELETE", "/api/youtube", null, token, ::channel)

    suspend fun start(token: String, matchId: String): Result<Stream> =
        call("POST", "/api/matches/$matchId/stream", JSONObject(), token) { o ->
            Stream(
                stream = o.optLong("stream"),
                ingestUrl = o.optString("ingestUrl"),
                streamKey = o.optString("streamKey"),
                videoId = o.optString("videoId"),
                watchUrl = o.optString("watchUrl"),
                privacy = o.optString("privacy", "public"),
                heartbeatSeconds = o.optInt("heartbeatSeconds", 20).coerceIn(5, 60),
            )
        }

    suspend fun heartbeat(token: String, matchId: String, stream: Long, connected: Boolean): Result<Beat> =
        call("POST", "/api/matches/$matchId/stream/$stream/heartbeat", JSONObject().put("connected", connected), token) { o ->
            Beat(
                onAir = o.optBoolean("onAir", false),
                status = o.optString("status"),
                reason = o.optString("reason"),
                message = o.optString("message"),
            )
        }

    suspend fun stop(token: String, matchId: String, stream: Long): Result<Unit> =
        call("DELETE", "/api/matches/$matchId/stream/$stream", null, token) { }

    private fun channel(o: JSONObject) = Channel(
        available = o.optBoolean("available", true),
        allowed = o.optBoolean("allowed", true),
        connected = o.optBoolean("connected", false),
        needsReconnect = o.optBoolean("needsReconnect", false),
        title = o.optString("channelTitle").takeUnless { it == "null" }.orEmpty(),
        thumbnail = o.optString("channelThumbnail").takeUnless { it == "null" }.orEmpty(),
        liveEnabled = if (o.isNull("liveEnabled")) null else o.optBoolean("liveEnabled"),
    )

    private suspend fun <T> call(
        method: String,
        path: String,
        body: JSONObject?,
        token: String,
        parse: (JSONObject) -> T,
    ): Result<T> = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(ApiConfig.BASE_URL.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                doOutput = body != null
                connectTimeout = 15_000
                // Creating a broadcast is three calls to YouTube on the server.
                readTimeout = 45_000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer $token")
            }
            if (body != null) conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            val json = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
            if (code in 200..299) {
                Result.Ok(parse(json))
            } else {
                Result.No(
                    Refused(
                        code = json.optString("code").ifBlank { "http_$code" },
                        message = json.optString("error").ifBlank { json.optString("message") }
                            .ifBlank { "Couldn’t reach Haraan. Try again." },
                    )
                )
            }
        } catch (_: Exception) {
            Result.No(Refused("network", "No connection. Check your internet and try again."))
        }
    }
}

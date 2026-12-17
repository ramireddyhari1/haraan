package com.haraan.app.stream

import android.content.Context
import android.util.Log
import android.view.SurfaceView
import com.haraan.app.data.TokenStore
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.sources.audio.MicrophoneSource
import com.pedro.encoder.input.sources.video.Camera2Source
import com.pedro.library.generic.GenericStream
import com.pedro.library.util.BitrateAdapter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The one YouTube live stream this phone can run: camera + mic → RTMPS → the scorer's channel.
 *
 * It lives at process level, not in the screen, so the stream keeps going when the screen is
 * left, the phone is locked or another app is opened ([LiveStreamService] holds the camera and
 * mic for that). The screen only attaches and detaches the preview.
 *
 * The server is told every [YouTubeLiveApi.Stream.heartbeatSeconds] whether video is reaching
 * YouTube; its answer is how this phone learns the stream was ended elsewhere (the match
 * finished, /control, another phone went live).
 */
object LiveStreamEngine {
    private const val TAG = "LiveStream"

    const val WIDTH = 1280
    const val HEIGHT = 720
    const val FPS = 30
    const val VIDEO_BITRATE = 2_500_000
    private const val AUDIO_BITRATE = 128_000
    private const val SAMPLE_RATE = 44_100
    /** RTMP reconnect attempts, 5 s apart: about two and a half minutes of bad signal. */
    private const val RETRIES = 30

    sealed interface State {
        /** Camera open, nothing sent anywhere yet. */
        data object Preview : State
        /** Asking Haraan to create the broadcast on the channel. */
        data object Starting : State
        /** Broadcast created, opening the connection to YouTube. */
        data object Connecting : State
        data class Live(val sinceMs: Long) : State
        data class Reconnecting(val sinceMs: Long) : State
        data class Ended(val message: String, val watchUrl: String) : State
        /** Never went live: [code] from the server (not_connected, live_not_enabled…) or local. */
        data class Failed(val code: String, val message: String) : State
        data object Idle : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()
    private val _bitrate = MutableStateFlow(0L)
    /** What is actually leaving the phone, bits per second. */
    val bitrate: StateFlow<Long> = _bitrate.asStateFlow()
    private val _muted = MutableStateFlow(false)
    val muted: StateFlow<Boolean> = _muted.asStateFlow()

    private var stream: GenericStream? = null
    private var appContext: Context? = null
    private var current: YouTubeLiveApi.Stream? = null
    private var matchId: String = ""
    var matchTitle: String = ""
        private set
    private var heartbeat: Job? = null
    private var endingByUs = false
    private var liveSince = 0L

    private val adapter = BitrateAdapter { bitrate -> stream?.setVideoBitrateOnFly(bitrate) }.apply {
        setMaxBitrate(VIDEO_BITRATE + AUDIO_BITRATE)
    }

    /** True while a broadcast exists for [id] on this phone (starting, live or reconnecting). */
    fun isStreaming(id: String? = null): Boolean {
        val busy = when (_state.value) {
            State.Starting, State.Connecting, is State.Live, is State.Reconnecting -> true
            else -> false
        }
        return busy && (id == null || id == matchId)
    }

    fun currentMatchId(): String = matchId

    private val checker = object : ConnectChecker {
        override fun onConnectionStarted(url: String) = Unit

        override fun onConnectionSuccess() {
            adapter.reset()
            if (liveSince == 0L) liveSince = System.currentTimeMillis()
            _state.value = State.Live(liveSince)
            // Say so at once rather than at the next beat, so viewers get the player sooner.
            beatNow()
        }

        override fun onConnectionFailed(reason: String) {
            Log.w(TAG, "RTMP failed: $reason")
            val s = stream ?: return
            if (endingByUs) return
            if (s.getStreamClient().reTry(5_000, reason, null)) {
                _state.value = State.Reconnecting(System.currentTimeMillis())
            } else {
                scope.launch { finish("YouTube stopped answering, so the stream ended. Check the signal and go live again.") }
            }
        }

        override fun onNewBitrate(bitrate: Long) {
            _bitrate.value = bitrate
            stream?.let { adapter.adaptBitrate(bitrate, it.getStreamClient().hasCongestion()) }
        }

        override fun onDisconnect() {
            _bitrate.value = 0
        }

        override fun onAuthError() {
            scope.launch { finish("YouTube refused the stream key. Go live again.") }
        }

        override fun onAuthSuccess() = Unit
    }

    /**
     * Open the camera and show it in [view]. Safe to call again after the screen comes back
     * while streaming: the camera never stopped, only the preview is re-attached.
     */
    fun attachPreview(context: Context, view: SurfaceView, matchId: String, title: String): Boolean {
        appContext = context.applicationContext
        val s = stream ?: create(context.applicationContext) ?: return false
        if (!isStreaming()) {
            this.matchId = matchId
            matchTitle = title
            if (_state.value !is State.Preview) _state.value = State.Preview
        }
        if (!s.isOnPreview) {
            runCatching { s.startPreview(view) }.onFailure {
                Log.w(TAG, "preview failed", it)
                _state.value = State.Failed("camera", "The camera couldn’t start. Close other camera apps and try again.")
                return false
            }
        }
        return true
    }

    /** The preview surface is gone (screen off, app in the background); the stream carries on. */
    fun pausePreview() {
        val s = stream ?: return
        if (s.isOnPreview) runCatching { s.stopPreview() }
    }

    /** The screen went away. The stream (if any) carries on; an idle camera is closed. */
    fun detachPreview() {
        val s = stream ?: return
        if (s.isOnPreview) runCatching { s.stopPreview() }
        if (!isStreaming()) release()
    }

    private fun create(context: Context): GenericStream? = try {
        GenericStream(context, checker, Camera2Source(context), MicrophoneSource()).apply {
            getGlInterface().autoHandleOrientation = true
            getStreamClient().setReTries(RETRIES)
            getStreamClient().setBitrateExponentialFactor(0.5f)
            val video = prepareVideo(WIDTH, HEIGHT, VIDEO_BITRATE, FPS, 2, 0)
            val audio = prepareAudio(SAMPLE_RATE, true, AUDIO_BITRATE, false, false)
            if (!video || !audio) {
                release()
                throw IllegalStateException("prepare video=$video audio=$audio")
            }
        }.also { stream = it }
    } catch (e: Exception) {
        Log.w(TAG, "stream setup failed", e)
        _state.value = State.Failed("encoder", "This phone couldn’t set up video for streaming.")
        null
    }

    /** Create the broadcast on the scorer's channel, then start sending video to it. */
    fun goLive(context: Context) {
        if (isStreaming()) return
        val s = stream ?: run {
            _state.value = State.Failed("camera", "Open the camera first.")
            return
        }
        val token = TokenStore.getSignedInToken(context) ?: run {
            _state.value = State.Failed("signed_out", "Sign in to go live.")
            return
        }
        val id = matchId
        _state.value = State.Starting
        endingByUs = false
        liveSince = 0L
        scope.launch {
            when (val res = YouTubeLiveApi.start(token, id)) {
                is YouTubeLiveApi.Result.No -> _state.value = State.Failed(res.refused.code, res.refused.message)
                is YouTubeLiveApi.Result.Ok -> {
                    val info = res.value
                    current = info
                    _state.value = State.Connecting
                    LiveStreamService.start(context, matchTitle)
                    try {
                        s.startStream(info.rtmpUrl)
                    } catch (e: Exception) {
                        Log.w(TAG, "startStream failed", e)
                        finish("The stream couldn’t start on this phone.")
                        return@launch
                    }
                    startHeartbeat(context.applicationContext, id, info)
                }
            }
        }
    }

    fun toggleMute() {
        val mic = stream?.audioSource as? MicrophoneSource ?: return
        if (mic.isMuted()) mic.unMute() else mic.mute()
        _muted.value = mic.isMuted()
    }

    fun switchCamera() {
        (stream?.videoSource as? Camera2Source)?.let { runCatching { it.switchCamera() } }
    }

    /** The streamer pressed End (screen or notification). */
    fun end() {
        scope.launch { finish("Your stream has ended. The video stays on your YouTube channel.", tellServer = true) }
    }

    /** Clear an Ended/Failed result once it has been shown. */
    fun acknowledge() {
        when (_state.value) {
            is State.Ended, is State.Failed -> _state.value = if (stream?.isOnPreview == true) State.Preview else State.Idle
            else -> Unit
        }
    }

    private fun startHeartbeat(context: Context, id: String, info: YouTubeLiveApi.Stream) {
        heartbeat?.cancel()
        heartbeat = scope.launch {
            while (isActive) {
                delay(info.heartbeatSeconds * 1_000L)
                beat(context, id, info)
            }
        }
    }

    private fun beatNow() {
        val ctx = appContext ?: return
        val info = current ?: return
        val id = matchId
        scope.launch { beat(ctx, id, info) }
    }

    private suspend fun beat(context: Context, id: String, info: YouTubeLiveApi.Stream) {
        val token = TokenStore.getSignedInToken(context) ?: return
        val connected = _state.value is State.Live
        val res = YouTubeLiveApi.heartbeat(token, id, info.stream, connected)
        if (res is YouTubeLiveApi.Result.Ok && !res.value.onAir && current?.stream == info.stream) {
            finish(res.value.message.ifBlank { "Your stream has ended." }, tellServer = false)
        }
        // A failed beat (no signal) is not an ending: the server allows a few minutes.
    }

    private suspend fun finish(message: String, tellServer: Boolean = true) {
        val info = current
        val ctx = appContext
        endingByUs = true
        heartbeat?.cancel()
        heartbeat = null
        stream?.let { s -> if (s.isStreaming) runCatching { s.stopStream() } }
        _bitrate.value = 0
        current = null
        liveSince = 0L
        ctx?.let { LiveStreamService.stop(it) }
        _state.value = State.Ended(message, info?.watchUrl.orEmpty())
        if (tellServer && info != null && ctx != null) {
            TokenStore.getSignedInToken(ctx)?.let { YouTubeLiveApi.stop(it, matchId, info.stream) }
        }
        // Nobody is looking at the camera any more: close it.
        if (stream?.isOnPreview != true) release()
    }

    private fun release() {
        val s = stream ?: return
        stream = null
        runCatching { if (s.isStreaming) s.stopStream() }
        runCatching { if (s.isOnPreview) s.stopPreview() }
        runCatching { s.release() }
        _muted.value = false
    }
}

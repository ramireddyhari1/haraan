package com.haraan.app.vision

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import kotlin.coroutines.coroutineContext

/**
 * One delivery found in a clip: the path to draw, the numbers, the 3D flight, and its own
 * frames (small upright JPEGs on the clip's clock) for the replay.
 */
class ClipDelivery(
    val calledMs: Double,
    val startMs: Double,
    val path: ArPath,
    val speedKmh: Double?,
    val flight: Flight3d?,
) {
    val frames = ArrayList<Pair<Double, ByteArray>>()
    /** What the chain called, kept so the AI's second look can fit it again. */
    internal var called: CalledDelivery? = null
    internal var tailUntilMs = calledMs + ClipDeliveryAnalyzer.REPLAY_TAIL_MS

    /** Where it pitched, metres from the batter's stumps, or null when not fitted. */
    val bounceM: Double? get() = flight?.bounceY

    /** True hitting, false missing, null not judged. */
    val hitting: Boolean? get() = path.hitting
}

/** What a clip gave: its deliveries, and what was found of the wickets for setting-up advice. */
class ClipAnalysis(
    val deliveries: List<ClipDelivery>,
    val fps: Double,
    val durationMs: Long,
    /** The batter's stumps were found and held: without them nothing can be measured. */
    val stumpsFound: Boolean,
    /** Where the batter's and the bowler's stumps' feet were seen, for setting-up checks. */
    val farBase: Point2? = null,
    val nearBase: Point2? = null,
)

/** Why a clip could not be read at all, in words for the person who picked it. */
class ClipProblem(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * A FILMED CLIP THROUGH THE SAME CHAIN AS THE LIVE CAMERA, every frame of it.
 *
 * Shared by the "Track a clip" screen any player can open and the debug net replay: colour
 * stump detection → the batter's end only → the wicket tracker and its steadied lock → the
 * delivery corridor → the ball tracker → each delivery called as the camera calls it, fitted
 * in 3D through the ground both sets of stumps give, and kept with its own frames.
 *
 * Built for clips straight off a phone, which the debug screen never had to handle: portrait
 * video stored sideways with a rotation tag, 4K frames (decoded a few at a time so a phone does
 * not run out of memory), and long clips (thinned to [MAX_ANALYSED_FRAMES] so the wait stays
 * reasonable — never below the clip's own rate for short clips, which is where the far half of
 * a delivery is seen).
 */
object ClipDeliveryAnalyzer {
    /** [found] deliveries so far, [preview] the frame just analysed (upright, may be null). */
    fun interface Progress {
        fun update(fraction: Float, found: Int, preview: Bitmap?)
    }

    suspend fun analyse(context: Context, uri: Uri, progress: Progress): ClipAnalysis {
        BallCheck.sync(context) // the trained detector, if switched on (debug builds)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) throw ClipProblem("Tracking a clip needs Android 9 or newer.")
        val retriever = MediaMetadataRetriever()
        val stream = runCatching { VideoFrameStream.open(context, uri) }
            .onFailure { android.util.Log.w(TAG, "streaming decoder unavailable, using the frame retriever", it) }
            .getOrNull()
        try {
            try {
                retriever.setDataSource(context, uri)
            } catch (t: Throwable) {
                if (stream == null) throw ClipProblem("This video can't be opened. Try a clip from your camera.", t)
            }
            return run(retriever, stream, progress)
        } finally {
            runCatching { retriever.release() }
            runCatching { stream?.close() }
        }
    }

    /** A file on disk, for the debug net replay. */
    suspend fun analyse(path: String, progress: Progress, fromFrame: Int = 0, toFrame: Int = Int.MAX_VALUE, every: Int = 0): ClipAnalysis {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) throw ClipProblem("Tracking a clip needs Android 9 or newer.")
        val retriever = MediaMetadataRetriever()
        val stream = runCatching { VideoFrameStream.open(path) }.getOrNull()
        try {
            try {
                retriever.setDataSource(path)
            } catch (t: Throwable) {
                if (stream == null) throw ClipProblem("Can't open $path: ${t.message}", t)
            }
            return run(retriever, stream, progress, fromFrame, toFrame, every)
        } finally {
            runCatching { retriever.release() }
            runCatching { stream?.close() }
        }
    }

    @android.annotation.SuppressLint("NewApi")
    private suspend fun run(
        retriever: MediaMetadataRetriever,
        stream: VideoFrameStream?,
        progress: Progress,
        fromFrame: Int = 0,
        toFrame: Int = Int.MAX_VALUE,
        every: Int = 0,
    ): ClipAnalysis {
        // Said plainly rather than crashing: everything below needs OpenCV's natives.
        if (!OpenCvBallTracker.ensureLoaded()) throw ClipProblem("This phone can't run the ball tracker.")
        val meta = { key: Int -> runCatching { retriever.extractMetadata(key) }.getOrNull() }
        val count = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull() ?: 0
        val durationMs = meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        if (count <= 1 || durationMs <= 0) throw ClipProblem("This video has no frames we can read.")
        val vw = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1080
        val vh = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1920
        val rotation = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: stream?.rotation ?: 0
        /*
         * A clip whose frames come in layers is read by the frames' own times: an iPhone's
         * 120 fps clip opens with half a second at 60, and counting its frames over its length
         * (115.6 a second) put every frame of the flight 8.65 ms apart instead of 8.33 — every
         * speed 3.8% low.
         *
         * Such a clip is analysed at 60 frames a second, its two bottom layers: half the
         * decoding, and within 1% of the speed every frame gives (IMG_6056: 100.0 against
         * 101.0 km/h, the same bounce and the same hit) — 4.8 s on a Motorola Edge 70 Pro
         * against 6.4 s.
         */
        val layered = stream?.takeIf {
            count * 1000.0 / durationMs > LAYERED_ABOVE_FPS && it.layered && it.frameRate > 0
        }
        val fps = layered?.frameRate ?: (count * 1000.0 / durationMs)
        val frames = if (layered != null) maxOf(count, (durationMs * fps / 1000.0).toInt()) else count
        val first = fromFrame.coerceIn(0, frames - 1)
        val last = minOf(toFrame, frames - 1)
        val stride = if (every > 0) every else maxOf(1, Math.ceil((last - first + 1).toDouble() / MAX_ANALYSED_FRAMES).toInt())
        // 4K frames are 16 MB each even as RGB_565; decode only as many at once as fit.
        val frameBytes = vw.toLong() * vh * 2
        val batch = (BATCH_BUDGET_BYTES / frameBytes).toInt().coerceIn(1, MAX_BATCH)
        val params = MediaMetadataRetriever.BitmapParams().apply { preferredConfig = Bitmap.Config.RGB_565 }
        val aspect = ClipFrames.UPRIGHT_W.toFloat() / ClipFrames.UPRIGHT_H

        val y = ByteArray(ClipFrames.SENSOR_W * ClipFrames.SENSOR_H)
        val u = ByteArray(ClipFrames.SENSOR_W / 2 * (ClipFrames.SENSOR_H / 2))
        val pixels = IntArray(ClipFrames.UPRIGHT_W * ClipFrames.UPRIGHT_H)
        val recentFrames = ArrayDeque<Pair<Double, ByteArray>>()
        val deliveries = ArrayList<ClipDelivery>()
        var analysed = 0
        val tStart = System.nanoTime()
        var tYuv = 0L
        var tJpeg = 0L
        var tWarm = 0L

        fun upright(raw: Bitmap): Bitmap {
            val up = ClipFrames.upright(raw, rotation, aspect)
            if (up !== raw) raw.recycle()
            return up
        }

        /*
         * EVERY FRAME [from]..[to], [step] apart, into [y] and [u] — the camera's sideways
         * analysis frame — with its small upright picture to be had from [Frame.thumb].
         *
         * Through the phone's video decoder when it opens the file — any codec, 4K, 10-bit HDR
         * — and through the frame retriever otherwise, or when the decoder fails before it has
         * given a single frame (some phones' decoders refuse what their own gallery plays).
         */
        var streaming = stream != null
        val job = coroutineContext[kotlinx.coroutines.Job]
        // The far stumps measured in full-size frames on the decoding thread, where the chain's
        // steady lock says they stand. See FastFrameSampler.measureFarStumps.
        val farSpans = java.util.concurrent.ConcurrentLinkedQueue<Double>()
        val farMeter = FastFrameSampler()
        val chain = DeliveryChain(farSpans = { farSpans }, log = { line -> runCatching { android.util.Log.i(TAG, line) }; debugTrace?.invoke(line) }, ballCheck = true)
        debugTrace?.let { trace -> chain.ballDebug = trace }
        val pictures = java.util.concurrent.Executors.newFixedThreadPool(PICTURE_THREADS)
        // The AI reads each track's stretch from the frames as this pass decodes them: see AiPassScan.
        val pass = if (aiSecondLook && aiInPass) BallCheck.installed?.let { AiPassScan(it, { ClipFlightAnalyzer.scanArea(chain.currentCorridor) }, threads = AI_PASS_THREADS, log = debugTrace, async = true) } else null
        var tCatchUp = 0L
        var passOk = false
        /*
         * Replay pictures for each stretch the AI reads, in case the AI finds a delivery there
         * the tracker never called ([aiCalls]): after the pass they are gone. Shared with the
         * deliveries' own lists, so a stretch the tracker did call costs nothing more.
         */
        class Held(val fromMs: Double, var untilMs: Double) {
            val frames = ArrayList<Pair<Double, ByteArray>>()
        }
        val held = ArrayList<Held>()
        fun measureFar(stream: VideoFrameStream, index: Int, image: android.media.Image) {
            val at = chain.farStumpsAt ?: return
            if (farSpans.size >= FAR_SPAN_SAMPLES || index % FAR_SPAN_EVERY != 0) return
            runCatching { farMeter.measureFarStumps(image, stream.rotation, at[0], at[1], at[2]) }
                .getOrNull()?.let { farSpans.add(it) }
        }
        // Native sampling straight off the decoder; the Kotlin sampler if it ever fails.
        val fast = FastFrameSampler()
        var fastOk = !forceSlowSampling
        fun thumbFromPixels(): Bitmap {
            val up = Bitmap.createBitmap(pixels, ClipFrames.UPRIGHT_W, ClipFrames.UPRIGHT_H, Bitmap.Config.ARGB_8888)
            return Bitmap.createScaledBitmap(up, REPLAY_W, REPLAY_H, true).also { if (it !== up) up.recycle() }
        }
        /*
         * DECODE ON ONE THREAD, ANALYSE ON ANOTHER.
         *
         * Decoding and shrinking a 4K frame and analysing it took turns, so the wait was the
         * sum of the two. A thread of its own now decodes ahead into a few buffers while this
         * one analyses the frame before; the wait becomes the slower of the two.
         */
        fun pipelined(
            stream: VideoFrameStream,
            from: Int,
            to: Int,
            step: Int,
            needThumb: (Int) -> Boolean,
            layers: VideoFrameStream.Layers?,
            block: (index: Int, thumb: Bitmap?, jpeg: ByteArray?) -> Unit,
        ) {
            class Slot(val y: ByteArray, val u: ByteArray) {
                var index = 0
                var picture: java.util.concurrent.Future<Pair<Bitmap, ByteArray>>? = null
            }
            val free = java.util.concurrent.ArrayBlockingQueue<Slot>(PIPELINE_DEPTH)
            repeat(PIPELINE_DEPTH) { free.add(Slot(ByteArray(y.size), ByteArray(u.size))) }
            val ready = java.util.concurrent.ArrayBlockingQueue<Any>(PIPELINE_DEPTH + 1)
            val done = Any()
            val stop = java.util.concurrent.atomic.AtomicBoolean(false)
            val worker = Thread({
                try {
                    stream.decode(from, to, step, layers) { index, _, image ->
                        if (stop.get()) throw kotlinx.coroutines.CancellationException()
                        val slot = free.take()
                        fast.sensorYuv(image, stream.rotation, slot.y, slot.u)
                        measureFar(stream, index, image)
                        slot.index = index
                        // The replay picture: shrunk here, finished and compressed off this
                        // thread, which is the one the whole wait hangs on.
                        slot.picture = if (needThumb(index)) {
                            val parts = fast.thumbnailParts(REPLAY_W, REPLAY_H)
                            pictures.submit<Pair<Bitmap, ByteArray>> { parts.toBitmap().let { it to jpegOf(it) } }
                        } else {
                            null
                        }
                        ready.put(slot)
                    }
                    ready.put(done)
                } catch (t: Throwable) {
                    if (!stop.get()) runCatching { ready.put(t) }
                }
            }, "clip-decode")
            worker.start()
            try {
                while (true) {
                    if (job?.isActive == false) throw kotlinx.coroutines.CancellationException()
                    when (val m = ready.take()) {
                        done -> return
                        is Throwable -> throw m
                        is Slot -> {
                            System.arraycopy(m.y, 0, y, 0, y.size)
                            System.arraycopy(m.u, 0, u, 0, u.size)
                            val picture = m.picture?.get()
                            m.picture = null
                            free.put(m)
                            block(m.index, picture?.first, picture?.second)
                        }
                    }
                }
            } finally {
                stop.set(true)
                // Let a blocked worker finish: give it room, then wait for it.
                while (worker.isAlive) {
                    ready.clear()
                    repeat(PIPELINE_DEPTH) { free.offer(Slot(ByteArray(0), ByteArray(0))) }
                    worker.join(50)
                }
            }
        }

        fun eachFrame(
            from: Int,
            to: Int,
            step: Int,
            needThumb: (index: Int) -> Boolean = { false },
            layers: VideoFrameStream.Layers? = null,
            block: (index: Int, thumb: () -> Bitmap?, jpeg: ByteArray?) -> Unit,
        ) {
            if (streaming && stream != null) {
                var delivered = 0
                try {
                    if (fastOk) {
                        pipelined(stream, from, to, step, needThumb, layers) { index, thumb, jpeg ->
                            delivered++
                            block(index, { thumb }, jpeg)
                        }
                    } else {
                        stream.decode(from, to, step, layers) { index, _, image ->
                            if (job?.isActive == false) throw kotlinx.coroutines.CancellationException()
                            delivered++
                            measureFar(stream, index, image)
                            stream.upright(image, pixels)
                            ClipFrames.toSensorYuv(pixels, y, u)
                            block(index, { thumbFromPixels() }, null)
                        }
                    }
                    return
                } catch (c: kotlinx.coroutines.CancellationException) {
                    throw c
                } catch (t: Throwable) {
                    if (delivered > 0) throw if (t is ClipProblem) t else ClipProblem("The video stopped decoding part way through.", t)
                    android.util.Log.w(TAG, "streaming decode failed, falling back to the frame retriever", t)
                    streaming = false
                }
            }
            var at = from
            while (at <= to) {
                if (job?.isActive == false) throw kotlinx.coroutines.CancellationException()
                val n = minOf(batch * step, to - at + 1)
                val decoded: List<Pair<Int, Bitmap>> = try {
                    if (step == 1) {
                        retriever.getFramesAtIndex(at, n, params).withIndex().map { (k, b) -> (at + k) to b }
                    } else {
                        (at until at + n).filter { (it - from) % step == 0 }
                            .mapNotNull { i -> retriever.getFrameAtIndex(i, params)?.let { i to it } }
                    }
                } catch (t: Throwable) {
                    throw ClipProblem("This phone can't read frames from this video.", t)
                }
                for ((index, raw) in decoded) {
                    val up = upright(raw)
                    up.getPixels(pixels, 0, ClipFrames.UPRIGHT_W, 0, 0, ClipFrames.UPRIGHT_W, ClipFrames.UPRIGHT_H)
                    up.recycle()
                    ClipFrames.toSensorYuv(pixels, y, u)
                    block(index, { thumbFromPixels() }, null)
                }
                at += n
            }
        }
        // The replay plays at normal speed: sixty pictures a second is all it can show.
        val thumbEvery = maxOf(1, Math.round(fps / REPLAY_FPS).toInt())

        // How far along the wait is, for the progress bar.
        val shareOf: (Int) -> Float = { index ->
            WARM_UP_SHARE + (1f - WARM_UP_SHARE) * (index - first).toFloat() / (last - first + 1).coerceAtLeast(1)
        }

        /** The full analysis of frames [from]..[to]: stumps, ball, deliveries, replay pictures. */
        fun analyseRange(from: Int, to: Int, layers: VideoFrameStream.Layers?) {
            eachFrame(
                from, to, stride,
                needThumb = { i -> (i - first) % thumbEvery == 0 || ((i - first) / stride + 1) % PREVIEW_EVERY == 0 },
                layers = layers,
            ) { index, thumbOf, madeJpeg ->
                    var t0: Long
                    val ts = (index * 1000.0 / fps).toLong()
                    val wantPreview = ((index - first) / stride + 1) % PREVIEW_EVERY == 0
                    val wantThumb = (index - first) % thumbEvery == 0
                    val up: Bitmap? = if (wantThumb || wantPreview) {
                        t0 = System.nanoTime()
                        thumbOf().also { tYuv += System.nanoTime() - t0 }
                    } else {
                        null
                    }
                    // A small copy of the analysed frames, kept a few seconds back, so each
                    // delivery can be replayed frame by frame without the video decoder.
                    if (wantThumb && up != null) {
                        t0 = System.nanoTime()
                        val thumb = madeJpeg ?: jpegOf(up)
                        tJpeg += System.nanoTime() - t0
                        recentFrames.addLast(ts.toDouble() to thumb)
                        while (recentFrames.isNotEmpty() && recentFrames.first().first < ts - RECENT_FRAMES_MS) recentFrames.removeFirst()
                        for (d in deliveries) if (ts > d.calledMs && ts <= d.tailUntilMs) d.frames += ts.toDouble() to thumb
                        held.lastOrNull()?.let { h -> if (ts > (h.frames.lastOrNull()?.first ?: Double.MIN_VALUE) && ts <= h.untilMs) h.frames += ts.toDouble() to thumb }
                    }

                    if (debugTrace != null && analysed % 10 == 0) debugTrace?.invoke("t=$ts corridor=${chain.currentCorridor?.joinToString(",") { "%.3f".format(it) }} ${chain.stumpsLine()}")
                    pass?.frame(y, ts)
                    val calledNow = chain.frame(y, u, ts)
                    pass?.let { p ->
                        val opened = p.opened
                        val t = chain.ballTrack()
                        if (t.isNotEmpty()) p.track(t.first().timestampMs, t.last().timestampMs, ts, t.size)
                        // Not confirmed, but coming down the picture: read it too, for the AI to call.
                        // (The confirmed track the tracker reports can be one long gone.)
                        if (aiCalls) chain.ballTentative()?.let { (f, l, n) -> p.track(f, l, ts, n) }
                        if (aiCalls) {
                            if (p.opened != opened) {
                                val from = p.stretchSpans().last()[0] - REPLAY_LEAD_MS
                                held += Held(from, 0.0).also { h -> h.frames += recentFrames.filter { it.first >= from } }
                            }
                            held.lastOrNull()?.let { h -> h.untilMs = maxOf(h.untilMs, p.readingUntil + REPLAY_TAIL_MS) }
                        }
                    }
                    for (called in calledNow) {
                        deliveryOf(called)?.let { d ->
                            d.frames += recentFrames.filter { it.first >= d.startMs - REPLAY_LEAD_MS }
                            OneBall.add(deliveries, d) { it.called?.track }
                        }
                    }
                    analysed++
                    val share = shareOf(index)
                    if (wantPreview && up != null) {
                        progress.update(share, deliveries.size, up)
                    } else {
                        up?.recycle()
                    }
            }
            // A flight still in the air when the clip ends is called as it stands.
            chain.finish()?.let(::deliveryOf)?.let { d ->
                d.frames += recentFrames.filter { it.first >= d.startMs - REPLAY_LEAD_MS }
                OneBall.add(deliveries, d) { it.called?.track }
            }
        }

        try {
            /*
             * WARM-UP, as a real setup has one: the stumps are watched first, 30 a second, then
             * the clip is analysed from its start with that lock in place. A clip cut mid
             * run-up otherwise starts cold, with the bowler running through the picture, and
             * the lock still flickering at the release.
             *
             * UNTIL THE LOCK IS READY, NOT FOR A SECOND. The ball is only looked for inside a
             * corridor, and a corridor needs a lock held for a second and a half; on a 2.5 s
             * clip (IMG_6053) a lock confirmed on the first frames was still not old enough
             * when the ball was bowled, and the tracker followed the bowler. Stumps do not
             * move, so a filmed clip can be watched for them as long as that takes — up to
             * [WARM_UP_MAX_FRAMES], stopping as soon as the corridor can be built.
             */
            val warmStride = maxOf(1, Math.round(fps / 30.0).toInt())
            val warmEnd = minOf(last, first + WARM_UP_MAX_FRAMES * warmStride)
            val warm0 = System.nanoTime()
            // Every fourth frame of a 120 fps clip is its bottom layer: that layer alone is
            // decoded, and every frame of it taken.
            val warmLayers = layered?.takeIf { warmStride >= 4 }?.let { VideoFrameStream.Layers(fps, Int.MAX_VALUE, 0) }
            try {
                eachFrame(first, warmEnd, if (warmLayers != null) 1 else warmStride, layers = warmLayers) { index, _, _ ->
                    chain.warm(y, u, (index * 1000.0 / fps).toLong())
                    progress.update(WARM_UP_SHARE * (index - first + 1).toFloat() / (warmEnd - first + 1).coerceAtLeast(1), 0, null)
                    if (chain.readyToTrack()) throw WarmedUp()
                }
            } catch (_: WarmedUp) {
                // The corridor can be built: the rest of the clip need not be watched first.
            }
            tWarm = System.nanoTime() - warm0
            analyseRange(first, last, layered?.let { VideoFrameStream.Layers(fps, first, debugMaxLayer ?: LAYERED_MAX_LAYER) })
            // The AI's reading runs beside the pass: let it catch up before its spots are used.
            pass?.let { p ->
                val c0 = System.nanoTime()
                passOk = p.finish()
                tCatchUp = System.nanoTime() - c0
            }
            // A layered clip's frame indices are not the retriever's: there only what the pass read.
            if (aiSecondLook && (layered == null || pass != null) && deliveries.isNotEmpty()) {
                BallCheck.installed?.let { check ->
                    val read = Read(pass, stride, (first * 1000.0 / fps).toLong(), (last * 1000.0 / fps).toLong(), canDecode = layered == null)
                    runCatching { secondLook(check, retriever, ::upright, frames, fps, params, batch, chain, deliveries, read) }
                        .onFailure { android.util.Log.w(TAG, "AI second look failed", it) }
                }
            }
            // Deliveries the tracker never called, found by the AI in the stretches it read.
            if (aiCalls && pass != null && passOk) {
                runCatching { aiFound(pass, held.map { it.fromMs to it.frames }, stride, fps, chain, deliveries) }
                    .onFailure { android.util.Log.w(TAG, "AI deliveries failed", it) }
            }
        } finally {
            pass?.abandon()
            chain.release()
            fast.release()
            farMeter.release()
            pictures.shutdownNow()
        }
        runCatching {
            val ms = { ns: Long -> ns / 1_000_000 }
            tell(
                "timing total ${ms(System.nanoTime() - tStart)}ms frames=$analysed streaming=$streaming " +
                    "decodeWait=${stream?.let { ms(it.waitNs) }} sample=${stream?.let { ms(it.sampleNs) }} " +
                    "stumps=${ms(chain.stumpsNs)} ball=${ms(chain.ballNs)} warm=${ms(tWarm)}" +
                    (pass?.let { " " + it.summary() + " catchUp=${ms(tCatchUp)}" } ?: ""),
            )
        }
        runCatching {
            for (d in deliveries) {
                tell("delivery start=%.0f called=%.0f speed=%s bounce=%s pts=${d.path.points.size}".format(d.startMs, d.calledMs, d.speedKmh?.let { "%.1f".format(it) }, d.bounceM?.let { "%.1f".format(it) }) +
                    // Where the batter's stumps were seen, and where the replay draws them (the 3D ground's).
                    " seen=${d.called?.lock?.anchor?.base?.let { "%.3f,%.3f".format(it.x, it.y) }}" +
                    " drawn=${d.path.stumps.getOrNull(1)?.let { "%.3f,%.3f top %.3f,%.3f".format(it.first.x, it.first.y, it.second.x, it.second.y) }}" +
                    " bowler seen=${nearBaseOf(chain)} drawn=${d.path.bowlerStumps.getOrNull(1)?.first?.let { "%.3f,%.3f".format(it.x, it.y) }}")
            }
        }
        progress.update(1f, deliveries.size, null)
        return ClipAnalysis(
            deliveries = deliveries.filter { it.frames.size > 1 },
            fps = fps,
            durationMs = durationMs,
            stumpsFound = chain.stumpsFound,
            farBase = chain.measuringLock?.anchor?.base,
            nearBase = chain.bowlersEnd?.base,
        )
    }

    /** Only a delivery the 3D fit accepts is shown: a track the fit refuses — something
     *  crossing behind the net, a fielder — is not a ball bowled. */
    private fun deliveryOf(called: CalledDelivery): ClipDelivery? {
        val f3 = called.flight ?: return null
        val path = called.path ?: return null
        return ClipDelivery(called.calledMs.toDouble(), called.track.first().timestampMs.toDouble(), path, f3.shownKmh, f3).also { it.called = called }
    }

    /**
     * THE AI'S SECOND LOOK at each delivery found (debug builds, while it is proven): its stretch
     * of the clip decoded again, every frame, the AI looking over the corridor ([FlightScan]) and
     * the physics solver keeping the one path a delivery could take ([FlightSolver]). That path,
     * fitted as the tracker's would be, replaces the tracker's when the fit accepts it: on 18
     * labelled night deliveries it held 97% of each ball, where the tracker split balls, lost
     * them in the dark and ran on to the bat.
     */
    @android.annotation.SuppressLint("NewApi")
    private fun secondLook(
        check: BallCheck,
        retriever: MediaMetadataRetriever,
        upright: (Bitmap) -> Bitmap,
        frames: Int,
        fps: Double,
        params: MediaMetadataRetriever.BitmapParams,
        batch: Int,
        chain: DeliveryChain,
        deliveries: MutableList<ClipDelivery>,
        read: Read,
    ) {
        val y = ByteArray(ClipFrames.SENSOR_W * ClipFrames.SENSOR_H)
        val u = ByteArray(ClipFrames.SENSOR_W / 2 * (ClipFrames.SENSOR_H / 2))
        val pixels = IntArray(ClipFrames.UPRIGHT_W * ClipFrames.UPRIGHT_H)
        val corridor = chain.currentCorridor
        // The AI's path for each delivery, where it gave one: a ball the tracker split in two
        // comes back as the same path twice.
        val paths = arrayOfNulls<List<BallSighting>>(deliveries.size)
        val drop = HashSet<Int>()
        for ((n, d) in deliveries.withIndex()) {
            val called = d.called ?: continue
            // The second piece of a ball the tracker split: inside a path the AI already gave.
            val began = called.track.first().timestampMs
            val same = (0 until n).firstOrNull { i ->
                i !in drop && paths[i]?.let { began >= it.first().timestampMs - SAME_BALL_MS && began <= it.last().timestampMs } == true
            }
            if (same != null) {
                drop += n
                tell("one ball: delivery at %.0f ms is inside the AI's flight of %.0f ms".format(d.calledMs, deliveries[same].calledMs))
                continue
            }
            val t0 = System.nanoTime()
            val from = ((began - ClipFlightAnalyzer.LEAD_MS) * fps / 1000.0).toInt().coerceIn(0, frames - 1)
            // Long enough for a whole flight even when the tracker lost the ball early.
            val until = maxOf(called.track.last().timestampMs + ClipFlightAnalyzer.TAIL_MS, began + WHOLE_FLIGHT_MS)
            val to = (until * fps / 1000.0).toInt().coerceIn(from, frames - 1)
            val fromMs = (from * 1000.0 / fps).toLong()
            val toMs = (to * 1000.0 / fps).toLong()
            val inPass = read.pass?.takeIf { it.covers(fromMs, toMs, read.firstMs, read.lastMs) }
            if (inPass == null && !read.canDecode) {
                tell("ai second look %.0f ms: not read in the pass, left as the tracker had it".format(d.calledMs))
                continue
            }
            val scan = FlightScan(check, ClipFlightAnalyzer.scanArea(corridor), threads = SECOND_LOOK_THREADS)
            var at = if (inPass != null) to + 1 else from
            while (at <= to) {
                val got = runCatching { retriever.getFramesAtIndex(at, minOf(batch, to - at + 1), params) }.getOrNull() ?: break
                for ((k, raw) in got.withIndex()) {
                    val up = upright(raw)
                    up.getPixels(pixels, 0, ClipFrames.UPRIGHT_W, 0, 0, ClipFrames.UPRIGHT_W, ClipFrames.UPRIGHT_H)
                    up.recycle()
                    ClipFrames.toSensorYuv(pixels, y, u)
                    scan.frame(y, ((at + k) * 1000.0 / fps).toLong())
                }
                if (got.isEmpty()) break
                at += got.size
            }
            val ai = if (inPass != null) {
                ClipFlightAnalyzer.solved(inPass.spotsIn(fromMs, toMs), called.lock, corridor, read.stride * 1000.0 / fps)
            } else {
                ClipFlightAnalyzer.solved(scan, called.lock, corridor, 1000.0 / fps)
            }
            val spotCount = if (inPass != null) inPass.spotsIn(fromMs, toMs).size else scan.spots.size
            val again = ai.takeIf { it.size >= FlightEnd.MIN_FLIGHT_POINTS }?.let { chain.refit(called, it) }
            val better = again?.let(::deliveryOf)
            val ms = (System.nanoTime() - t0) / 1_000_000
            runCatching {
                tell(
                    "ai second look %.0f ms: first seen ${better?.flight?.let { f -> "%.1f m".format(f.at(f.firstSeenMs).y) }} tracker ${called.track.size} pts %s km/h -> AI ${ai.size} pts %s km/h (${spotCount} spots, ${if (inPass != null) "read in the pass" else "${scan.cropsScored} crops, ${to - from + 1} frames decoded again"}, ${ms} ms)%s".format(
                        d.calledMs, d.speedKmh?.let { "%.1f".format(it) }, better?.speedKmh?.let { "%.1f".format(it) },
                        if (better == null) " NO DELIVERY: dropped" else "",
                    ),
                )
            }
            /*
             * THE AI'S VETO. Looking at every frame of the stretch, it found no delivery there
             * that the fit accepts: what the tracker called was not a ball bowled. The 12-03
             * night clip's two false calls (19.1 s, 52.5 s) were both of this kind; its five
             * real balls, labelled, gave the AI a whole path each (2026-12-11).
             */
            if (better == null) {
                drop += n
                continue
            }
            better.frames += d.frames
            better.tailUntilMs = d.tailUntilMs
            deliveries[n] = better
            paths[n] = ai
        }
        /*
         * ONE BALL, ONE DELIVERY. The tracker split the 12-03 night balls at 0.6 s and 13.3 s
         * in two (lost in the dark, picked up again); the AI's path for both pieces began on the
         * same frame. The one holding more of the flight is kept.
         */
        for (i in paths.indices) for (j in i + 1 until paths.size) {
            val a = paths[i] ?: continue
            val b = paths[j] ?: continue
            if (i in drop || j in drop) continue
            if (kotlin.math.abs(a.first().timestampMs - b.first().timestampMs) <= SAME_BALL_MS) {
                val loser = if (b.size > a.size) i else j
                drop += loser
                tell("one ball: deliveries at %.0f and %.0f ms are the same flight, kept %.0f".format(
                    deliveries[i].calledMs, deliveries[j].calledMs, deliveries[if (loser == i) j else i].calledMs,
                ))
            }
        }
        for (k in drop.sortedDescending()) deliveries.removeAt(k)
    }

    /**
     * THE AI CALLS A DELIVERY ITSELF (2026-12-19). The tracker asks the AI only about the balls
     * it called; one it lost before calling — the 12-03 night clip's 38.3 s ball, and on some
     * runs its 28.5 s ball, whose stretch the AI had read in full — was never asked about.
     *
     * Each stretch the AI read is solved again ([FlightSolver]) with the time of every delivery
     * already kept taken out; a path the solver calls a delivery and the 3D fit accepts
     * becomes one, with the replay pictures kept for that stretch ([held]: start of the
     * pictures, the pictures). The solver's own test is strict (it invented no delivery in
     * 8 stretches with none) and the fit's is the tracker's.
     */
    private fun aiFound(
        pass: AiPassScan,
        held: List<Pair<Double, List<Pair<Double, ByteArray>>>>,
        stride: Int,
        fps: Double,
        chain: DeliveryChain,
        deliveries: MutableList<ClipDelivery>,
    ) {
        val lock = chain.measuringLock ?: return
        val corridor = chain.currentCorridor
        val frameMs = stride * 1000.0 / fps
        fun taken(t: Double) = deliveries.any { d ->
            val end = d.called?.track?.lastOrNull()?.timestampMs?.toDouble() ?: d.calledMs
            t >= d.startMs - SAME_BALL_MS && t <= end + SAME_BALL_MS
        }
        val found = ArrayList<ClipDelivery>()
        for (span in pass.stretchSpans()) {
            var spots = pass.spotsIn(span[0], span[1]).filter { !taken(it.tMs) }
            repeat(MAX_AI_CALLS_PER_STRETCH) {
                if (spots.size < FlightEnd.MIN_FLIGHT_POINTS) return@repeat
                val path = ClipFlightAnalyzer.solved(spots, lock, corridor, frameMs)
                if (path.size < FlightEnd.MIN_FLIGHT_POINTS) return@repeat
                val start = path.first().timestampMs.toDouble()
                val end = path.last().timestampMs.toDouble()
                val fitted = chain.callTrack(path)?.let(::deliveryOf)
                // Where it was first seen, in the batter's stump heights up the picture from their foot.
                val up = stumpHeightsUp(path.first(), lock)
                val fromBowler = up != null && up >= AI_CALL_MIN_STUMP_HEIGHTS_UP
                val d = fitted?.takeIf { fromBowler }
                tell("ai call %.0f..%.0f ms: %d pts, first seen %s stump heights up: %s".format(start, end, path.size, up?.let { "%.1f".format(it) }, when {
                    fitted == null -> "the fit refused it"
                    d == null -> "not from the bowler's end, dropped"
                    else -> "%s km/h, kept".format(d.speedKmh?.let { k -> "%.1f".format(k) })
                }))
                if (d != null) {
                    val pictures = held.filter { it.first <= start }.maxByOrNull { h -> h.second.count { it.first in start..end } }?.second.orEmpty()
                    d.frames += pictures.filter { it.first >= start - REPLAY_LEAD_MS && it.first <= end + REPLAY_TAIL_MS }
                    found += d
                }
                // The rest of the stretch: another ball after this one.
                spots = spots.filter { it.tMs > end + SAME_BALL_MS }
            }
        }
        deliveries += found
        deliveries.sortBy { it.startMs }
    }

    /** How far up the picture [p] is from [lock]'s foot, in its stumps' own heights; null without their top. */
    private fun stumpHeightsUp(p: BallSighting, lock: WicketLock): Double? {
        val a = lock.anchor
        val h = a.top?.let { a.base.y - it.y }?.takeIf { it > 1e-4 } ?: return null
        return (a.base.y - p.y) / h
    }

    private fun nearBaseOf(chain: DeliveryChain) = chain.bowlersEnd?.base?.let { "%.3f,%.3f".format(it.x, it.y) }

    /** What the pass itself read for the AI ([AiPassScan]), and whether a stretch it missed can be decoded again. */
    private class Read(val pass: AiPassScan?, val stride: Int, val firstMs: Long, val lastMs: Long, val canDecode: Boolean)

    /** Debug: the AI calls deliveries the tracker never called ([aiFound]); the net replay can turn it off. */
    @Volatile
    var aiCalls = true

    /**
     * A ball the AI calls on its own must be first seen at least this many of the batter's
     * stump heights up the picture from their foot: from the bowler's end, as a delivery is.
     * On the 12-03 night clip (camera behind the bowler) its real deliveries began 4.6-7.4 up
     * (4.6: the 38.3 s ball, which only the AI found); the AI's own paths that the fit took but
     * were no delivery (0.4 s long, 103-158 km/h from a 55 km/h bowler: the ball off the bat,
     * thrown back) began 1.4-3.4 up. The 3D fit could not tell them apart: from behind the
     * bowler it put both 20 m out (2026-12-19). ONE CLIP: check on more before trusting it.
     */
    private const val AI_CALL_MIN_STUMP_HEIGHTS_UP = 4.0

    /** Balls the AI may call in one stretch: a stretch is about two seconds, one delivery long. */
    private const val MAX_AI_CALLS_PER_STRETCH = 2

    /** Debug: the AI reads during the pass; off, each delivery is decoded again for it (the old way, to compare). */
    @Volatile
    var aiInPass = true

    /** Two AI paths starting this close are one ball. */
    private const val SAME_BALL_MS = 100L

    /** The AI reads at least this long from a delivery's first sighting: a whole flight and its end. */
    private const val WHOLE_FLIGHT_MS = 1_800L

    /**
     * Detector threads for the AI's reading beside the pass: with the decoder, the tracker and
     * two picture threads, seven of the Motorola's eight cores.
     */
    private const val AI_PASS_THREADS = 3

    /** Threads for the AI's second look: the clip's own analysis is over, the CPU is free. */
    private const val SECOND_LOOK_THREADS = 4

    /** To the log, and to the debug replay's trace file (the phone's log drops lines). */
    private fun tell(line: String) {
        android.util.Log.i(TAG, line)
        debugTrace?.invoke(line)
    }

    /** Debug: the AI's second look at each delivery ([secondLook]); the net replay can turn it off. */
    @Volatile
    var aiSecondLook = true

    private fun jpegOf(up: Bitmap): ByteArray {
        val small = Bitmap.createScaledBitmap(up, REPLAY_W, REPLAY_H, true)
        val out = ByteArrayOutputStream(32 * 1024)
        small.compress(Bitmap.CompressFormat.JPEG, 78, out)
        if (small !== up) small.recycle()
        return out.toByteArray()
    }

    private const val TAG = "ClipDeliveryAnalyzer"

    /** Debug only: sample frames the slow Kotlin way, to compare against the native path. */
    @Volatile
    var forceSlowSampling = false

    /** Debug only: the highest temporal layer analysed in a layered clip, in place of [LAYERED_MAX_LAYER]. */
    @Volatile
    var debugMaxLayer: Int? = null

    /** Debug replays: every frame's ball candidates and tracks, and the corridor each second. */
    @Volatile var debugTrace: ((String) -> Unit)? = null

    const val REPLAY_LEAD_MS = 450.0
    const val REPLAY_TAIL_MS = 700.0
    const val REPLAY_W = 360
    const val REPLAY_H = 640
    private const val RECENT_FRAMES_MS = 4_000L
    /** At 30 a second: at most this long watching the stumps before the ball. */
    private const val WARM_UP_MAX_FRAMES = 150

    /** Ends the warm-up early. A cancellation, so the decoder's error handling passes it through. */
    private class WarmedUp : kotlinx.coroutines.CancellationException("warmed up")
    private const val WARM_UP_SHARE = 0.12f
    private const val MAX_BATCH = 16
    private const val BATCH_BUDGET_BYTES = 48L * 1024 * 1024
    private const val PREVIEW_EVERY = 6
    /** Replay pictures kept per second of clip: the replay plays at normal speed. */
    private const val REPLAY_FPS = 60.0
    /** Full-size measurements of the far stumps: at most this many, this many frames apart. */
    private const val FAR_SPAN_SAMPLES = 15
    private const val FAR_SPAN_EVERY = 8

    /** Clips above this rate are read by layer, when their frames come in layers. */
    private const val LAYERED_ABOVE_FPS = 50.0
    /** The top temporal layer analysed in a layered clip: 1 is 60 a second on a 120 fps iPhone clip. */
    private const val LAYERED_MAX_LAYER = 1

    /** Frames decoded ahead of the analysis: room for the replay pictures to finish meanwhile. */
    private const val PIPELINE_DEPTH = 8
    private const val PICTURE_THREADS = 2

    /** About half a minute at 120 fps; a longer clip is thinned towards 30 a second. */
    const val MAX_ANALYSED_FRAMES = 3_600
}

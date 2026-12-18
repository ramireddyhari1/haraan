package com.haraan.app.vision

import android.content.Context
import android.util.Log
import com.haraan.app.BuildConfig

/**
 * A second opinion on a ball candidate: the trained ball detector (scripts/ball-detector).
 *
 * The motion tracker finds things that move like a ball; this looks at one and says whether
 * it IS a ball. Detector v2 (2026-12-11): the same hand-checked balls as v1 (phone night
 * nets + iPhone day), now also seen at 30 fps spacing, smeared into night-style streaks, and
 * shown v1's own mistakes. Held-out deliveries at [BALL_PROB] 0.7: 97.9 % of balls (v1 91.4 %),
 * streaked 30 fps balls 97.9 % (v1 70.3 %), false alarms 4.0 % of empty crops (v1 4.4 %).
 * Scored crop by crop, not yet on whole live sessions.
 *
 * A tracker asks it only when told to ([OpenCvBallTracker.useBallCheck]): recorded videos
 * (Track-a-clip, vision replay, the post-ball clip re-read) and, since 2026-12-11, the live
 * camera too, which scores fewer candidates a frame ([OpenCvBallTracker.ballCheckPerFrame]).
 *
 * IN EVERY BUILD since 2026-12-19 ([BallDetectorAi]). A release build runs it unless
 * /control's [FLAG] feature flag is switched off — a kill switch, on when the flag is missing
 * or /api/config has not answered yet; a debug build follows its own switch on
 * haraan://vision-check. Off, [installed] is null and the tracker runs exactly as before the AI.
 */
interface BallCheck {
    /**
     * Score one crop. [crop] is [CROP]x[CROP]x3 uint8, row-major, channels interleaved:
     * grey t-1, t, t+1 of the upright frame at [FRAME_WIDTH] wide. Writes into [out]:
     * probability of a ball, then its offset from the crop centre in half-crops (-1..1).
     */
    fun score(crop: ByteArray, out: FloatArray)

    /**
     * Score [n] crops laid end to end in [crops] ([CROP]x[CROP]x3 each); [out] gets three floats
     * per crop. Where the detector can, in batches on [threads] threads: the AI's own look over
     * a delivery ([FlightScan]) scores thousands. One at a time otherwise.
     */
    fun scoreMany(crops: ByteArray, n: Int, out: FloatArray, threads: Int = 1) {
        val size = CROP * CROP * 3
        val one = ByteArray(size)
        val o = FloatArray(3)
        for (i in 0 until n) {
            crops.copyInto(one, 0, i * size, (i + 1) * size)
            score(one, o)
            o.copyInto(out, i * 3)
        }
    }

    fun close()

    companion object {
        /** Crop side in pixels of a [FRAME_WIDTH]-wide upright frame. */
        const val CROP = 96

        /** The upright frame width the detector was trained at (the phone's 720x1280 analysis frame). */
        const val FRAME_WIDTH = 720

        /** The frame spacing it was trained at: 60 fps clips, t-1 and t+1 one frame either side. */
        const val TRAINED_GAP_MS = 16.667

        private const val TAG = "BallCheck"
        private const val PREFS = "vision_debug"
        private const val KEY_ON = "ai_ball_check"

        /** /control's kill switch for the AI ball tracker in release builds. */
        const val FLAG = "ai_ball_tracking"

        /** The detector in use, or null when the AI tracker is off. */
        @Volatile
        var installed: BallCheck? = null
            private set

        /**
         * Release: on unless /control switched [FLAG] off. Debug: on unless switched off on
         * haraan://vision-check (testers compare with it off).
         */
        fun isOn(context: Context): Boolean =
            if (BuildConfig.DEBUG) {
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ON, true)
            } else {
                com.haraan.app.data.RemoteConfigStore.config.features[FLAG] != false
            }

        /** Turn the check on or off (debug builds), remembered across launches. */
        fun setOn(context: Context, on: Boolean) {
            if (!BuildConfig.DEBUG) return
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ON, on).apply()
            sync(context)
        }

        /** Load or drop the detector to match the remembered switch. Cheap when nothing changes. */
        @Synchronized
        fun sync(context: Context) {
            val want = isOn(context)
            // The whole-flight fit goes with it: the AI tracker is one switch.
            WholeFlightFit.enabled = want
            if (want == (installed != null)) return
            if (!want) {
                installed?.close()
                installed = null
                return
            }
            installed = runCatching { BallDetectorAi.load(context.applicationContext) }
                .onFailure { runCatching { Log.w(TAG, "ball detector unavailable", it) } }.getOrNull()
        }

        /** The on-device parity check ([BallDetectorAi.selfTest]), or why it cannot run. */
        fun selfTest(context: Context): String = runCatching { BallDetectorAi.selfTest(context.applicationContext) }
            .getOrElse { "FAIL ${it.cause?.message ?: it.message ?: it.javaClass.simpleName}" }
    }
}

/**
 * Feeds [check] from the live frames: keeps the last few frames, cuts each candidate's crop
 * from the frames either side of it, and scores it once the frame after it has arrived — one
 * frame late, because the detector looks at t+1 too.
 *
 * Pure Kotlin on raw luma so the crop maths is unit-tested; no OpenCV.
 */
internal class BallCheckRunner(val check: BallCheck, private val maxPerFrame: Int = MAX_PER_FRAME) {

    /** One candidate to be scored; [onScored] gets probability and refined upright normalised x, y. */
    class Item(val x: Float, val y: Float, val onScored: (prob: Float, x: Float, y: Float) -> Unit)

    private class Frame(
        val ts: Long,
        override val bytes: ByteArray,
        override val w: Int,
        override val h: Int,
        override val turn: Int,
    ) : FrameView

    private class Batch(val ts: Long, val items: List<Item>)

    private val frames = ArrayDeque<Frame>()
    private val pending = ArrayDeque<Batch>()
    private val crop = ByteArray(BallCheck.CROP * BallCheck.CROP * 3)
    private val out = FloatArray(3)

    var scored = 0
        private set
    var ballsSeen = 0
        private set
    private var totalNs = 0L

    val averageMs: Double get() = if (scored == 0) 0.0 else totalNs / 1e6 / scored

    /** Keep a copy of this frame's luma (rows packed); the oldest copy's array is reused. */
    fun addFrame(luma: ByteArray, width: Int, height: Int, rowStride: Int, turn: Int, ts: Long) {
        if (frames.isNotEmpty() && ts <= frames.last().ts) clear()
        val n = width * height
        if (rowStride < width || (height - 1) * rowStride + width > luma.size) return
        val reuse = if (frames.size >= MAX_FRAMES) frames.removeFirst().bytes.takeIf { it.size == n } else null
        val bytes = reuse ?: ByteArray(n)
        if (rowStride == width) {
            System.arraycopy(luma, 0, bytes, 0, n)
        } else {
            for (row in 0 until height) System.arraycopy(luma, row * rowStride, bytes, row * width, width)
        }
        frames.addLast(Frame(ts, bytes, width, height, turn))
        while (frames.size > 1 && ts - frames.first().ts > KEEP_MS) frames.removeFirst()
    }

    /** Queue frame [ts]'s candidates; the first [maxPerFrame] are scored. */
    fun submit(ts: Long, items: List<Item>) {
        if (items.isEmpty()) return
        pending.addLast(Batch(ts, items.take(maxPerFrame)))
        while (pending.size > MAX_PENDING) pending.removeFirst()
    }

    /** Score every queued batch whose following frame has now arrived. */
    fun scoreReady() {
        val newest = frames.lastOrNull()?.ts ?: return
        while (pending.isNotEmpty() && newest - pending.first().ts >= READY_MS) {
            val b = pending.removeFirst()
            val mid = frames.firstOrNull { it.ts == b.ts } ?: continue
            val before = frames.filter { it.ts < b.ts }.minByOrNull { kotlin.math.abs(b.ts - it.ts - BallCheck.TRAINED_GAP_MS) } ?: continue
            val after = frames.filter { it.ts > b.ts }.minByOrNull { kotlin.math.abs(it.ts - b.ts - BallCheck.TRAINED_GAP_MS) } ?: continue
            if (before.w != mid.w || after.w != mid.w || before.h != mid.h || after.h != mid.h ||
                before.turn != mid.turn || after.turn != mid.turn
            ) continue
            for (item in b.items) {
                val started = System.nanoTime()
                val centre = cut(before, mid, after, item.x, item.y, crop) ?: continue
                check.score(crop, out)
                totalNs += System.nanoTime() - started
                scored++
                if (out[0] >= BALL_PROB) ballsSeen++
                val half = BallCheck.CROP / 2f
                item.onScored(
                    out[0],
                    ((centre.first + out[1] * half) / centre.third.first).coerceIn(0f, 1f),
                    ((centre.second + out[2] * half) / centre.third.second).coerceIn(0f, 1f),
                )
            }
        }
    }

    fun clear() {
        frames.clear()
        pending.clear()
    }

    companion object {
        /** A candidate at or above this is called a ball. v2 at 0.7 beats v1 at 0.5 on both found balls and false alarms. */
        const val BALL_PROB = 0.7f
        const val MAX_PER_FRAME = 16
        private const val MAX_FRAMES = 8
        private const val MAX_PENDING = 6
        private const val KEEP_MS = 120L
        /** A batch is scored once a frame at least this much later exists. */
        private const val READY_MS = 12L

        /**
         * The crop around upright-normalised ([nx], [ny]) from three sensor frames, in the
         * detector's [BallCheck.FRAME_WIDTH]-wide upright picture, into [dst]. Returns the
         * crop centre actually used (slid inside the frame) and that picture's size, in its
         * pixels; null when the frame is too small to hold a crop.
         *
         * The same cut as make_dataset.py: x0 = clip(round(cx) - 48, 0, W - 96).
         */
        internal fun cut(
            a: FrameView, b: FrameView, c: FrameView, nx: Float, ny: Float, dst: ByteArray,
        ): Triple<Float, Float, Pair<Float, Float>>? {
            val sideways = b.turn == 90 || b.turn == 270
            val upW = if (sideways) b.h else b.w
            val upH = if (sideways) b.w else b.h
            val s = upW.toFloat() / BallCheck.FRAME_WIDTH
            val tw = BallCheck.FRAME_WIDTH
            val th = Math.round(upH / s)
            val k = BallCheck.CROP
            if (th < k) return null
            val x0 = (Math.round(nx * tw) - k / 2).coerceIn(0, tw - k)
            val y0 = (Math.round(ny * th) - k / 2).coerceIn(0, th - k)
            // The analysis frame itself (upright exactly the detector's width, turned 90°): each
            // crop pixel is one frame pixel, copied straight — what the loop below gives, without
            // its per-pixel arithmetic. The AI's own look cuts thousands of these a delivery.
            if (s == 1f && b.turn == 90) {
                val ab = a.bytes
                val bb = b.bytes
                val cb = c.bytes
                for (r in 0 until k) {
                    val uy = y0 + r
                    var o = r * k * 3
                    var at = (b.h - 1 - x0) * b.w + uy
                    for (col in 0 until k) {
                        dst[o] = ab[at]
                        dst[o + 1] = bb[at]
                        dst[o + 2] = cb[at]
                        o += 3
                        at -= b.w
                    }
                }
                return Triple(x0 + k / 2f, y0 + k / 2f, tw.toFloat() to th.toFloat())
            }
            val srcs = arrayOf(a, b, c)
            // A bigger frame (4K replay) is averaged down block by block, as the training
            // frames were shrunk; at the analysis size each pixel is taken as it is.
            val box = s > 1.25f
            for (r in 0 until k) {
                val ya = if (box) ((y0 + r) * s).toInt().coerceIn(0, upH - 1) else (((y0 + r) + 0.5f) * s - 0.5f).toInt().coerceIn(0, upH - 1)
                val yb = if (box) ((y0 + r + 1) * s).toInt().coerceIn(ya + 1, upH) else ya + 1
                for (col in 0 until k) {
                    val xa = if (box) ((x0 + col) * s).toInt().coerceIn(0, upW - 1) else (((x0 + col) + 0.5f) * s - 0.5f).toInt().coerceIn(0, upW - 1)
                    val xb = if (box) ((x0 + col + 1) * s).toInt().coerceIn(xa + 1, upW) else xa + 1
                    val o = (r * k + col) * 3
                    for (ch in 0 until 3) {
                        var sum = 0
                        for (uy in ya until yb) for (ux in xa until xb) {
                            val at = when (b.turn) {
                                90 -> (b.h - 1 - ux) * b.w + uy
                                180 -> (b.h - 1 - uy) * b.w + (b.w - 1 - ux)
                                270 -> ux * b.w + (b.w - 1 - uy)
                                else -> uy * b.w + ux
                            }
                            sum += srcs[ch].bytes[at].toInt() and 0xff
                        }
                        dst[o + ch] = (sum / ((yb - ya) * (xb - xa))).toByte()
                    }
                }
            }
            return Triple(x0 + k / 2f, y0 + k / 2f, tw.toFloat() to th.toFloat())
        }
    }

    /** What [cut] needs of a frame. */
    internal interface FrameView {
        val bytes: ByteArray
        val w: Int
        val h: Int
        val turn: Int
    }
}

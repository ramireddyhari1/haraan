package com.haraan.app.vision

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * FLOODLIGHT FLICKER, MEASURED AND TAKEN OUT — before two frames are compared.
 *
 * WHY. In India mains is 50 Hz, so floodlights, tube lights and most LEDs pulse 100 times a
 * second. A fast shutter (which the ball needs: see `camera/ShutterControl`) catches each frame
 * at a different point of that pulse, and because the sensor reads out line by line, at a
 * different point on each LINE: the picture brightens and dims in wide bands that move from
 * frame to frame. The ball tracker works on the difference between two frames, so to it the
 * whole picture is moving — above 12 % of the frame it is thrown away as camera shake, and below
 * that the bands' edges become candidates. In daylight none of this exists, which is why the
 * tracker worked by day and not at night.
 *
 * HOW. The bands run along the sensor's readout lines, so every line has one brightness gain.
 * For each line, the gain that brings this frame back to a reference frame is the MEDIAN of the
 * per-pixel ratios along it — the median, not the mean, because a player or the ball covering
 * part of a line must not set its gain (they cover well under half of any line). The gains are
 * smoothed across lines (real bands are wide and smooth; a single odd line is noise) and
 * returned only when they are big enough to matter; otherwise null and the frame is left alone,
 * so a daylight frame is never touched.
 *
 * Pure Kotlin on luma bytes so it is checked at a desk; [OpenCvBallTracker] applies it.
 */
object BandFlicker {

    /** Below this, the cheap mean check says there is no flicker: daylight frames stop here. */
    const val TRIGGER = 0.03

    /** A profile whose biggest gain is within this of 1 is not worth applying. */
    const val APPLY = 0.02

    /** Pixels darker than this in both frames carry noise, not light: left out of the ratio. */
    const val DARK = 8

    /** Every this-many pixels along a line is sampled for the median. */
    const val STRIDE = 3

    /** Gains are kept inside this range: anything beyond is a scene change, not flicker. */
    const val MIN_GAIN = 0.4
    const val MAX_GAIN = 2.5

    /**
     * The per-line gain that makes [cur] match [ref], or null when there is no flicker to take
     * out. Both are [w]×[h] 8-bit luma, row-major with [rowStride] bytes per row (camera
     * buffers pad rows). [linesAreColumns]: the sensor's readout lines are the picture's COLUMNS
     * (a portrait picture from a landscape sensor) — else rows, as in the sensor's own frame.
     * [sample]: every this-many pixels along a line is read (more for full-resolution frames).
     */
    fun gains(
        ref: ByteArray, cur: ByteArray, w: Int, h: Int, linesAreColumns: Boolean,
        rowStride: Int = w, sample: Int = STRIDE,
    ): DoubleArray? {
        val need = (h - 1) * rowStride + w
        if (w <= 0 || h <= 0 || rowStride < w || ref.size < need || cur.size < need) return null
        val lines = if (linesAreColumns) w else h
        val along = if (linesAreColumns) h else w
        fun at(line: Int, k: Int) = if (linesAreColumns) k * rowStride + line else line * rowStride + k

        // 1. Cheap check on line means: no swing, no flicker.
        val meanRatio = DoubleArray(lines)
        for (l in 0 until lines) {
            var sr = 0L
            var sc = 0L
            var k = 0
            while (k < along) {
                val i = at(l, k)
                sr += ref[i].toInt() and 0xff
                sc += cur[i].toInt() and 0xff
                k += sample
            }
            meanRatio[l] = (sr + 1.0) / (sc + 1.0)
        }
        val coarse = smooth(meanRatio, max(1, lines / 24))
        if (coarse.maxOf { abs(it - 1) } < TRIGGER) return null

        // 2. The robust profile: per line, the median ratio.
        val buf = DoubleArray(along / sample + 1)
        val median = DoubleArray(lines)
        for (l in 0 until lines) {
            var n = 0
            var k = 0
            while (k < along) {
                val i = at(l, k)
                val r = ref[i].toInt() and 0xff
                val c = cur[i].toInt() and 0xff
                if (r >= DARK || c >= DARK) buf[n++] = (r + 1.0) / (c + 1.0)
                k += sample
            }
            median[l] = if (n < 5) Double.NaN else select(buf, n, n / 2)
        }
        // Lines too dark to read borrow from their neighbours.
        fillGaps(median)
        if (median.all { it.isNaN() }) return null
        val g = smooth(median, max(1, lines / 48))
        for (i in g.indices) g[i] = g[i].coerceIn(MIN_GAIN, MAX_GAIN)
        return if (g.maxOf { abs(it - 1) } < APPLY) null else g
    }

    /** Grey levels two frames must differ by to count as "moving" in the self-check. */
    const val CHECK_DIFF = 12

    /** The correction is kept only if it leaves at most this share of the moving pixels. */
    const val MUST_REMOVE_SHARE = 0.5

    /**
     * Measure the bands and take them out of [cur] in place — but ONLY if that clearly helps.
     *
     * The median rule assumes nothing covers more than half of a line, and a bowler a metre from
     * the lens does (RealThrowTest: the thrower filled whole rows and the "correction" darkened
     * the background behind him, so the ball was confirmed three frames late). Flicker and a body
     * differ in what the correction does to the difference: taking out real bands removes most of
     * the moving pixels, while "correcting" a body moves the background beside it and adds more.
     * So the moving pixels are counted before and after, on a sample grid, and the correction is
     * kept only if it removes at least half of them. Returns whether [cur] was changed.
     */
    fun correct(
        ref: ByteArray, cur: ByteArray, w: Int, h: Int, linesAreColumns: Boolean,
        rowStride: Int = w, sample: Int = STRIDE,
    ): DoubleArray? {
        val g = gains(ref, cur, w, h, linesAreColumns, rowStride, sample) ?: return null
        var before = 0
        var after = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val i = y * rowStride + x
                val r = ref[i].toInt() and 0xff
                val c = cur[i].toInt() and 0xff
                val fixed = min(255, (c * (if (linesAreColumns) g[x] else g[y]) + 0.5).toInt())
                if (abs(r - c) > CHECK_DIFF) before++
                if (abs(r - fixed) > CHECK_DIFF) after++
                x += sample
            }
            y += sample
        }
        if (before == 0 || after > before * MUST_REMOVE_SHARE) return null
        apply(cur, w, h, linesAreColumns, g, rowStride)
        return g
    }

    /** Apply [gains] to [frame] in place (same layout as [gains] was measured on). */
    fun apply(frame: ByteArray, w: Int, h: Int, linesAreColumns: Boolean, gains: DoubleArray, rowStride: Int = w) {
        for (y in 0 until h) {
            val base = y * rowStride
            for (x in 0 until w) {
                val g = if (linesAreColumns) gains[x] else gains[y]
                val v = ((frame[base + x].toInt() and 0xff) * g + 0.5).toInt()
                frame[base + x] = min(255, v).toByte()
            }
        }
    }

    /**
     * The same bands taken out of a chroma plane ([w]×[h] samples, [rowStride] bytes per row,
     * [pixelStride] bytes between samples — 2 for the interleaved planes most phones give).
     * Light dims colour too, so the deviation from grey (128) is scaled, not the value.
     * Sensor layout: readout lines are rows, and each chroma row covers [lumaPerRow] luma rows.
     */
    fun applyChroma(plane: ByteArray, w: Int, h: Int, rowStride: Int, pixelStride: Int, gains: DoubleArray, lumaPerRow: Int = 2) {
        for (y in 0 until h) {
            val g = gains[min(gains.size - 1, y * lumaPerRow)]
            val base = y * rowStride
            for (x in 0 until w) {
                val i = base + x * pixelStride
                if (i >= plane.size) break
                val v = (128 + ((plane[i].toInt() and 0xff) - 128) * g + 0.5).toInt()
                plane[i] = v.coerceIn(0, 255).toByte()
            }
        }
    }

    /** Moving average of radius [r], NaN-free input. */
    internal fun smooth(v: DoubleArray, r: Int): DoubleArray {
        val out = DoubleArray(v.size)
        for (i in v.indices) {
            var s = 0.0
            var n = 0
            for (j in max(0, i - r)..min(v.size - 1, i + r)) { s += v[j]; n++ }
            out[i] = s / n
        }
        return out
    }

    internal fun fillGaps(v: DoubleArray) {
        var last = Double.NaN
        for (i in v.indices) if (v[i].isNaN()) v[i] = last else last = v[i]
        last = Double.NaN
        for (i in v.indices.reversed()) if (v[i].isNaN()) v[i] = last else last = v[i]
    }

    /** The k-th smallest of the first [n] of [a] (Hoare quickselect; reorders [a]). */
    internal fun select(a: DoubleArray, n: Int, k: Int): Double {
        var lo = 0
        var hi = n - 1
        while (lo < hi) {
            val p = a[(lo + hi) ushr 1]
            var i = lo
            var j = hi
            while (i <= j) {
                while (a[i] < p) i++
                while (a[j] > p) j--
                if (i <= j) { val t = a[i]; a[i] = a[j]; a[j] = t; i++; j-- }
            }
            if (k <= j) hi = j else if (k >= i) lo = i else return a[k]
        }
        return a[k]
    }
}

/**
 * Takes floodlight bands out of each camera frame AS IT ARRIVES, in the sensor's own layout
 * (readout lines = rows), so everything downstream — the stumps finder as much as the ball
 * tracker — sees a steady, band-free picture. The stumps finder needs it most: in a portrait
 * picture the bands are vertical stripes, which is exactly what it looks for.
 *
 * THE REFERENCE IS AN AVERAGE, NOT THE LAST FRAME. Matching each frame to the previous one only
 * freezes whatever bands the first frame had (tried 2026-11-28: the bands stopped moving but
 * stayed, and the stumps still did not lock). Lights pulse at 100 Hz and a phone films at 30, 60
 * or 120 fps, so each frame catches the pulse at a different point: a running average of a few
 * raw frames is flat, and a frame brought to it is flat too. The average is kept only at sample
 * points (every [SAMPLE]th pixel of every line) — all a median needs.
 *
 * Daylight frames stop at the cheap check and are not touched; a body near the lens is refused
 * by the same "must remove half the moving pixels" check as [BandFlicker.correct].
 */
class FrameDeflicker {
    private var avg: FloatArray? = null
    private var w = 0
    private var h = 0
    private var stride = 0
    private var cols = 0
    private var frames = 0

    /** Frames corrected so far, for the admin readout. */
    var corrected = 0
        private set

    /**
     * Whether the average is built and frames can be corrected. Until then a frame may still
     * carry bands, so nothing that measures from a single frame should read it: the bowler's
     * stumps found on the 5th raw frame under flicker were 4 px out, and were kept for the whole
     * clip — 98 km/h read as 86.
     */
    val ready: Boolean get() = avg != null && frames >= WARM_FRAMES

    /**
     * Correct [luma] (and, when given, the [chroma] plane) in place. Returns whether it changed.
     * [chromaW]/[chromaH] are the chroma plane's sample counts (half the luma's for YUV 4:2:0).
     */
    fun process(
        luma: ByteArray, width: Int, height: Int, rowStride: Int,
        chroma: ByteArray? = null, chromaW: Int = 0, chromaH: Int = 0, chromaRowStride: Int = 0, chromaPixelStride: Int = 1,
    ): Boolean {
        if (width <= 0 || height <= 0 || rowStride < width || luma.size < (height - 1) * rowStride + width) return false
        if (avg == null || w != width || h != height || stride != rowStride) {
            w = width; h = height; stride = rowStride
            cols = (width + SAMPLE - 1) / SAMPLE
            avg = FloatArray(cols * height)
            frames = 0
        }
        val a = avg!!
        val g = if (frames >= WARM_FRAMES) gains(a, luma) else null
        if (g != null) {
            BandFlicker.apply(luma, w, h, linesAreColumns = false, gains = g, rowStride = stride)
            if (chroma != null && chromaW > 0 && chromaH > 0) {
                BandFlicker.applyChroma(chroma, chromaW, chromaH, chromaRowStride, chromaPixelStride, g, lumaPerRow = maxOf(1, h / chromaH))
            }
            corrected++
        }
        // Learn from the frame as filmed, scaled back by the gains just used, so the average
        // stays the flat scene: the RAW frame carries the pulse, which averages out.
        val rate = if (frames < WARM_FRAMES) 1f / (frames + 1) else LEARN_RATE
        for (y in 0 until h) {
            val inv = if (g != null) (1.0 / g[y]).toFloat() else 1f
            val base = y * stride
            val row = y * cols
            var k = 0
            var x = 0
            while (x < w) {
                val v = (luma[base + x].toInt() and 0xff) * inv
                a[row + k] += (v - a[row + k]) * rate
                k++
                x += SAMPLE
            }
        }
        frames++
        return g != null
    }

    /** Per-row gains bringing [cur] to the average, or null (no bands, or a body not bands). */
    private fun gains(a: FloatArray, cur: ByteArray): DoubleArray? {
        // 1. Cheap check on row means.
        val meanRatio = DoubleArray(h)
        for (y in 0 until h) {
            var sa = 0.0
            var sc = 0L
            var k = 0
            var x = 0
            while (x < w) { sa += a[y * cols + k]; sc += cur[y * stride + x].toInt() and 0xff; k++; x += SAMPLE }
            meanRatio[y] = (sa + 1.0) / (sc + 1.0)
        }
        val coarse = BandFlicker.smooth(meanRatio, maxOf(1, h / 24))
        if (coarse.maxOf { kotlin.math.abs(it - 1) } < BandFlicker.TRIGGER) return null
        // 2. Per row, the median ratio.
        val buf = DoubleArray(cols)
        val median = DoubleArray(h)
        for (y in 0 until h) {
            var n = 0
            var k = 0
            var x = 0
            while (x < w) {
                val r = a[y * cols + k]
                val c = cur[y * stride + x].toInt() and 0xff
                if (r >= BandFlicker.DARK || c >= BandFlicker.DARK) buf[n++] = (r + 1.0) / (c + 1.0)
                k++; x += SAMPLE
            }
            median[y] = if (n < 5) Double.NaN else BandFlicker.select(buf, n, n / 2)
        }
        BandFlicker.fillGaps(median)
        if (median.all { it.isNaN() }) return null
        val g = BandFlicker.smooth(median, maxOf(1, h / 48))
        for (i in g.indices) g[i] = g[i].coerceIn(BandFlicker.MIN_GAIN, BandFlicker.MAX_GAIN)
        if (g.maxOf { kotlin.math.abs(it - 1) } < BandFlicker.APPLY) return null
        // 3. Must remove at least half of what differs from the average, or it is not bands.
        var before = 0
        var after = 0
        var y = 0
        while (y < h) {
            var k = 0
            var x = 0
            while (x < w) {
                val r = a[y * cols + k]
                val c = cur[y * stride + x].toInt() and 0xff
                if (kotlin.math.abs(r - c) > BandFlicker.CHECK_DIFF) before++
                if (kotlin.math.abs(r - c * g[y]) > BandFlicker.CHECK_DIFF) after++
                k += 2; x += SAMPLE * 2
            }
            y += 2
        }
        return if (before == 0 || after > before * BandFlicker.MUST_REMOVE_SHARE) null else g
    }

    /** Forget the average (a new camera, a new clip). */
    fun reset() {
        avg = null
    }

    private companion object {
        /** Full-resolution frames: every 6th pixel along a line is plenty for a median. */
        const val SAMPLE = 6
        /** Frames averaged before the first correction: enough for the pulse to average out. */
        const val WARM_FRAMES = 6
        /** How fast the average follows the scene once warm. */
        const val LEARN_RATE = 0.15f
    }
}

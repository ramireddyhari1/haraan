package com.haraan.app.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos

/**
 * The frame-level corrector must leave a FLAT picture, not one frozen to the first frame's
 * bands — the stumps finder looks at single frames, and frozen stripes still look like stumps.
 */
class FrameDeflickerTest {

    private val w = 160
    private val h = 90

    private fun scene(): ByteArray {
        val r = Random(9)
        return ByteArray(w * h) { i -> (70 + (i % w) / 3 + r.nextInt(30)).toByte() }
    }

    /** 100 Hz pulse read out row by row over 20 ms, frame at [ms]. */
    private fun pulsed(base: ByteArray, ms: Double, depth: Double): ByteArray = ByteArray(base.size) { i ->
        val y = i / w
        val t = ms / 1000.0 + y * 0.020 / h
        val g = 1 - depth * (0.5 + 0.5 * cos(2 * Math.PI * 100 * t))
        ((base[i].toInt() and 0xff) * g).toInt().coerceIn(0, 255).toByte()
    }

    /** Mean absolute deviation of each row's mean from the frame's mean, as a share: band depth left. */
    private fun bandiness(f: ByteArray, ref: ByteArray): Double {
        val ratios = DoubleArray(h) { y ->
            var a = 0.0; var b = 0.0
            for (x in 0 until w) { a += f[y * w + x].toInt() and 0xff; b += ref[y * w + x].toInt() and 0xff }
            a / b
        }
        val m = ratios.average()
        return ratios.maxOf { abs(it / m - 1) }
    }

    @Test
    fun correctedFramesComeOutFlatAt30And60Fps() {
        for (fps in listOf(30.0, 60.0)) {
            val base = scene()
            val fix = FrameDeflicker()
            var last = 0.0
            for (k in 0 until 30) {
                val f = pulsed(base, k * 1000.0 / fps, 0.5)
                fix.process(f, w, h, w)
                if (k >= 15) last = maxOf(last, bandiness(f, base))
            }
            assertTrue("$fps fps: bands left after correction %.3f".format(last), last < 0.06)
            assertTrue(fix.corrected > 0)
        }
    }

    @Test
    fun daylightIsNeverTouched() {
        val base = scene()
        val fix = FrameDeflicker()
        for (k in 0 until 20) {
            val f = base.copyOf()
            fix.process(f, w, h, w)
            assertTrue(f.contentEquals(base))
        }
        assertEquals(0, fix.corrected)
    }
}

package com.haraan.app.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos

class BandFlickerTest {

    private val w = 120
    private val h = 200

    /** A textured scene: grass-like noise over a gradient, so ratios are measured on real variety. */
    private fun scene(seed: Long): ByteArray {
        val r = Random(seed)
        return ByteArray(w * h) { i -> (60 + (i % w) / 2 + r.nextInt(40)).toByte() }
    }

    /** 100 Hz bands across the picture's columns (portrait picture, landscape sensor). */
    private fun banded(src: ByteArray, depth: Double, phase: Double): ByteArray = ByteArray(src.size) { i ->
        val x = i % w
        val g = 1 - depth * (0.5 + 0.5 * cos(2 * Math.PI * 2 * x / w + phase))
        ((src[i].toInt() and 0xff) * g).toInt().coerceIn(0, 255).toByte()
    }

    @Test
    fun daylightFramesAreLeftAlone() {
        val a = scene(1)
        assertNull(BandFlicker.gains(a, a.copyOf(), w, h, linesAreColumns = true))
    }

    @Test
    fun aMovingPlayerIsNotFlicker() {
        val ref = scene(1)
        val cur = ref.copyOf()
        // A dark figure over 30 % of the picture's height in a fifth of its columns.
        for (y in 60 until 120) for (x in 40 until 64) cur[y * w + x] = 20
        assertNull(BandFlicker.gains(ref, cur, w, h, linesAreColumns = true))
    }

    @Test
    fun bandsAreMeasuredAndTakenOut() {
        val base = scene(2)
        val ref = banded(base, 0.5, 0.0)
        val cur = banded(base, 0.5, Math.PI)
        val g = BandFlicker.gains(ref, cur, w, h, linesAreColumns = true)
        assertNotNull("bands half the picture deep must be found", g)
        BandFlicker.apply(cur, w, h, linesAreColumns = true, gains = g!!)
        // After correction the two frames agree to within a few grey levels almost everywhere.
        var far = 0
        for (i in ref.indices) if (abs((ref[i].toInt() and 0xff) - (cur[i].toInt() and 0xff)) > 12) far++
        assertTrue("pixels still differing by >12 grey: $far", far < ref.size / 50)
    }

    @Test
    fun aBodyCoveringMostOfTheLinesIsNotCorrected() {
        // A bowler a metre from the lens: dark over 70 % of the height across half the columns.
        val ref = scene(4)
        val cur = ref.copyOf()
        for (y in 30 until 170) for (x in 30 until 90) cur[y * w + x] = 15
        val before = cur.copyOf()
        val changed = BandFlicker.correct(ref, cur, w, h, linesAreColumns = true) != null
        assertTrue("a body must never be 'corrected' as flicker", !changed && cur.contentEquals(before))
    }

    @Test
    fun correctTakesOutRealBands() {
        val base = scene(5)
        val ref = banded(base, 0.5, 0.0)
        val cur = banded(base, 0.5, Math.PI)
        assertNotNull(BandFlicker.correct(ref, cur, w, h, linesAreColumns = true))
    }

    @Test
    fun bandsAlongRowsWhenTheSensorIsUpright() {
        val base = scene(3)
        // Same bands but along rows: measured with linesAreColumns = false.
        fun rows(src: ByteArray, phase: Double) = ByteArray(src.size) { i ->
            val y = i / w
            val g = 1 - 0.4 * (0.5 + 0.5 * cos(2 * Math.PI * 2 * y / h + phase))
            ((src[i].toInt() and 0xff) * g).toInt().coerceIn(0, 255).toByte()
        }
        val g = BandFlicker.gains(rows(base, 0.0), rows(base, Math.PI), w, h, linesAreColumns = false)
        assertNotNull(g)
        assertEquals(h, g!!.size)
    }
}

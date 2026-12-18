package com.haraan.app.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BallCheckRunnerTest {

    private class View(
        override val bytes: ByteArray,
        override val w: Int,
        override val h: Int,
        override val turn: Int,
    ) : BallCheckRunner.FrameView

    /** Sensor bytes for an upright picture: [up] (row-major, upW x upH) turned back by [turn]. */
    private fun sensor(up: ByteArray, upW: Int, upH: Int, turn: Int): Triple<ByteArray, Int, Int> {
        val sideways = turn == 90 || turn == 270
        val w = if (sideways) upH else upW
        val h = if (sideways) upW else upH
        val out = ByteArray(w * h)
        for (uy in 0 until upH) for (ux in 0 until upW) {
            val (row, col) = when (turn) {
                90 -> (h - 1 - ux) to uy
                180 -> (h - 1 - uy) to (w - 1 - ux)
                270 -> ux to (w - 1 - uy)
                else -> uy to ux
            }
            out[row * w + col] = up[uy * upW + ux]
        }
        return Triple(out, w, h)
    }

    @Test
    fun `crop lands on the same upright pixel at every turn, with frames in channel order`() {
        val upW = 720
        val upH = 1280
        for (turn in listOf(0, 90, 180, 270)) {
            val frames = (0 until 3).map { k ->
                val up = ByteArray(upW * upH)
                up[700 * upW + 300] = (10 + k).toByte() // the "ball" at upright (300, 700)
                val (b, w, h) = sensor(up, upW, upH, turn)
                View(b, w, h, turn)
            }
            val dst = ByteArray(96 * 96 * 3)
            val c = BallCheckRunner.cut(frames[0], frames[1], frames[2], 300f / upW, 700f / upH, dst)!!
            assertEquals(300f, c.first, 0f)
            assertEquals(700f, c.second, 0f)
            val o = (48 * 96 + 48) * 3 // crop (48, 48) = upright (300, 700)
            assertEquals("turn $turn", 10, dst[o].toInt())
            assertEquals(11, dst[o + 1].toInt())
            assertEquals(12, dst[o + 2].toInt())
            assertEquals(10 + 11 + 12, dst.sumOf { it.toInt() })
        }
    }

    @Test
    fun `the analysis frame's straight copy cuts what the general path cuts`() {
        val upW = 720
        val upH = 1280
        val rnd = java.util.Random(7)
        val ups = (0 until 3).map { ByteArray(upW * upH).also { rnd.nextBytes(it) } }
        // Turn 0 takes the general path; turn 90 the straight copy. Same upright picture, same crop.
        val plain = ups.map { View(it, upW, upH, 0) }
        val turned = ups.map { u -> sensor(u, upW, upH, 90).let { (b, w, h) -> View(b, w, h, 90) } }
        for ((nx, ny) in listOf(0.4f to 0.55f, 0f to 0f, 1f to 1f, 0.99f to 0.02f)) {
            val want = ByteArray(96 * 96 * 3)
            val got = ByteArray(96 * 96 * 3)
            val cw = BallCheckRunner.cut(plain[0], plain[1], plain[2], nx, ny, want)
            val cg = BallCheckRunner.cut(turned[0], turned[1], turned[2], nx, ny, got)
            assertEquals(cw, cg)
            assertTrue("at $nx,$ny", want.contentEquals(got))
        }
    }

    @Test
    fun `a 4K frame is averaged down to the detector's 720-wide picture`() {
        val upW = 2160
        val upH = 3840
        val up = ByteArray(upW * upH)
        // upright 720-frame pixel (300, 700) = the 3x3 block at (900..902, 2100..2102); 5 of 9 lit
        for (dy in 0 until 3) for (dx in 0 until 3) if ((dx + dy) % 2 == 0) up[(2100 + dy) * upW + 900 + dx] = 90
        val (b, w, h) = sensor(up, upW, upH, 90)
        val v = View(b, w, h, 90)
        val dst = ByteArray(96 * 96 * 3)
        BallCheckRunner.cut(v, v, v, 300f / 720, 700f / 1280, dst)!!
        assertEquals(5 * 90 / 9, dst[(48 * 96 + 48) * 3].toInt())
    }

    @Test
    fun `a crop near the edge slides inside the frame like the training set's`() {
        val up = ByteArray(720 * 1280)
        val (b, w, h) = sensor(up, 720, 1280, 90)
        val v = View(b, w, h, 90)
        val c = BallCheckRunner.cut(v, v, v, 0.01f, 0.999f, ByteArray(96 * 96 * 3))!!
        assertEquals(48f, c.first, 0f)
        assertEquals(1280f - 48f, c.second, 0f)
    }

    @Test
    fun `candidates are scored one frame late, with the frames either side`() {
        val seen = mutableListOf<Int>()
        val check = object : BallCheck {
            override fun score(crop: ByteArray, out: FloatArray) {
                // channel values = which frame each is
                seen += crop[(48 * 96 + 48) * 3].toInt() * 100 + crop[(48 * 96 + 48) * 3 + 1] * 10 + crop[(48 * 96 + 48) * 3 + 2]
                out[0] = 0.9f; out[1] = 0.5f; out[2] = 0f
            }
            override fun close() {}
        }
        val r = BallCheckRunner(check)
        val w = 1280
        val h = 720
        var got: Triple<Float, Float, Float>? = null
        for (i in 1..4) {
            val luma = ByteArray(w * h) { i.toByte() }
            val ts = i * 33L // 30 fps
            r.addFrame(luma, w, h, w, 90, ts)
            r.scoreReady()
            if (i == 2) r.submit(ts, listOf(BallCheckRunner.Item(0.5f, 0.5f) { p, x, y -> got = Triple(p, x, y) }))
            if (i == 2) assertTrue("not scored before the next frame", got == null)
        }
        assertEquals(listOf(123), seen)
        assertEquals(0.9f, got!!.first, 0f)
        assertEquals((360f + 24f) / 720f, got!!.second, 1e-4f) // half a crop's offset of 0.5 = 24 px right
        assertEquals(1, r.scored)
        assertEquals(1, r.ballsSeen)
    }
}

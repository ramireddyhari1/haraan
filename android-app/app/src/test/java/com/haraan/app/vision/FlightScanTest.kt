package com.haraan.app.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class FlightScanTest {

    /** A stand-in detector: "a ball" wherever the middle frame has its brightest pixel, placed there exactly. */
    private class BrightestCheck : BallCheck {
        override fun score(crop: ByteArray, out: FloatArray) {
            val k = BallCheck.CROP
            var best = -1
            var at = 0
            for (i in 0 until k * k) {
                val v = crop[i * 3 + 1].toInt() and 0xff
                if (v > best) { best = v; at = i }
            }
            out[0] = if (best > 200) 1f else 0f
            out[1] = ((at % k) + 0.5f - k / 2f) / (k / 2f)
            out[2] = ((at / k) + 0.5f - k / 2f) / (k / 2f)
        }
        override fun close() {}
    }

    /** A sideways (turned 90°) clip frame, grey, with a 5 px white ball at upright ([ux], [uy]). */
    private fun frameWithBall(ux: Int, uy: Int): ByteArray {
        val w = ClipFrames.SENSOR_W
        val y = ByteArray(w * ClipFrames.SENSOR_H) { 60 }
        for (dy in -2..2) for (dx in -2..2) {
            val x = ux + dx
            val yy = uy + dy
            // Brightest at its centre, as a lit ball is.
            y[(ClipFrames.SENSOR_H - 1 - x) * w + yy] = (if (dx == 0 && dy == 0) 255 else 230).toByte()
        }
        return y
    }

    @Test
    fun `tiles cover the side as the prototype's do`() {
        assertEquals((48..624 step 64).toList() + 672, FlightScan.steps(null, null, 720))
        val ys = FlightScan.steps(null, null, 1280)
        assertEquals(48, ys.first())
        assertEquals(1232, ys.last())
        // A corridor: tiles only over it, on the whole picture's 64 px grid, the last flush with its end.
        val part = FlightScan.steps(0.3f, 0.6f, 720)
        assertEquals(192 + 48, part.first())
        assertEquals(432 - 48, part.last())
        // A corridor drifting a few pixels keeps its tiles where they were.
        assertEquals(part.dropLast(1), FlightScan.steps(0.31f, 0.6f, 720).dropLast(1))
    }

    @Test
    fun `a moving ball is found where it is, upright, in every frame`() {
        val scan = FlightScan(BrightestCheck(), null)
        val path = (0 until 12).map { i -> 300 + i * 4 to 400 + i * 12 }
        for ((i, p) in path.withIndex()) scan.frame(frameWithBall(p.first, p.second), i * 17L)
        // Each frame but the first and last (they have no frame either side) gives one spot, on the ball.
        assertEquals(10, scan.spots.size)
        for (s in scan.spots) {
            val i = (s.tMs / 17).toInt()
            val (bx, by) = path[i]
            assertTrue("frame $i: spot at (${s.x}, ${s.y}), ball at ($bx, $by)", hypot(s.x - bx, s.y - by) <= 2f)
        }
        // Only where something moved was looked at.
        assertTrue("scored ${scan.cropsScored} crops", scan.cropsScored < scan.tilesSeen / 4)
    }
}

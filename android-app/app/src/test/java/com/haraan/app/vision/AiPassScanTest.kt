package com.haraan.app.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiPassScanTest {

    /** "A ball" wherever the middle frame is brightest, as in FlightScanTest. */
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

    private fun frame(ball: Pair<Int, Int>?): ByteArray {
        val w = ClipFrames.SENSOR_W
        val y = ByteArray(w * ClipFrames.SENSOR_H) { 60 }
        if (ball != null) for (dy in -2..2) for (dx in -2..2) {
            y[(ClipFrames.SENSOR_H - 1 - (ball.first + dx)) * w + ball.second + dy] = (if (dx == 0 && dy == 0) 255 else 230).toByte()
        }
        return y
    }

    private val frameMs = 17L
    /** The ball in flight over frames 40..69; nothing before or after. */
    private fun ballAt(i: Int) = if (i in 40 until 70) (300 + (i - 40) * 3) to (300 + (i - 40) * 10) else null

    @Test
    fun `reads back to before the track from the kept frames, and only around it`() {
        val pass = AiPassScan(BrightestCheck(), { null })
        for (i in 0 until 400) {
            val ts = i * frameMs
            pass.frame(frame(ballAt(i)), ts)
            // The tracker picks the ball up late: from frame 48, its track starting at frame 45.
            val track = if (i in 48 until 70) 45 * frameMs to ts else null
            pass.track(track?.first, track?.second, ts)
        }
        // The ball's own frames were read, from before the tracker's first sighting.
        val seen = pass.spots.map { Math.round(it.tMs / frameMs).toInt() }.toSet()
        assertTrue("spots from frame 41 on: $seen", (41 until 69).all { it in seen })
        // Not the whole clip: the lead before the track, the track, and a flight's length past it.
        val expected = ((45 * frameMs - AiPassScan.LEAD_MS) / frameMs until (45 * frameMs + AiPassScan.WHOLE_FLIGHT_MS) / frameMs + 1).count()
        assertTrue("read ${pass.framesRead}, about $expected", kotlin.math.abs(pass.framesRead - expected) <= 2)
        assertEquals(0, pass.lateStarts)
        assertTrue(pass.covers(45 * frameMs - AiPassScan.LEAD_MS, 45 * frameMs + 1500, 0, 399 * frameMs))
        assertFalse(pass.covers(200 * frameMs, 260 * frameMs, 0, 399 * frameMs))
    }

    @Test
    fun `read on its own thread, it finds what it finds in line`() {
        fun run(async: Boolean): AiPassScan {
            val pass = AiPassScan(BrightestCheck(), { null }, async = async)
            for (i in 0 until 400) {
                val ts = i * frameMs
                pass.frame(frame(ballAt(i)), ts)
                val track = if (i in 48 until 70) 45 * frameMs to ts else null
                pass.track(track?.first, track?.second, ts)
            }
            assertTrue(pass.finish())
            return pass
        }
        val inline = run(false)
        val threaded = run(true)
        assertEquals(inline.spots, threaded.spots)
        assertEquals(inline.framesRead, threaded.framesRead)
        assertTrue(threaded.covers(45 * frameMs - AiPassScan.LEAD_MS, 45 * frameMs + 1500, 0, 399 * frameMs))
    }

    @Test
    fun `a stale track after its stretch opens nothing`() {
        val pass = AiPassScan(BrightestCheck(), { null })
        for (i in 0 until 300) {
            val ts = i * frameMs
            pass.frame(frame(null), ts)
            // The tracker keeps reporting a track that ended at frame 22, long after its stretch.
            if (i >= 20) pass.track(20 * frameMs, 22 * frameMs, ts)
        }
        assertEquals(1, pass.opened)
    }

    @Test
    fun `a track starting further back than the kept frames is counted late`() {
        val pass = AiPassScan(BrightestCheck(), { null })
        for (i in 0 until 200) {
            val ts = i * frameMs
            pass.frame(frame(ballAt(i)), ts)
            // A track the tracker held since frame 10 is first seen here at frame 100.
            if (i == 100) pass.track(10 * frameMs, ts, ts)
        }
        assertEquals(1, pass.lateStarts)
        assertFalse(pass.covers(10 * frameMs - AiPassScan.LEAD_MS, 100 * frameMs, 0, 199 * frameMs))
    }

    @Test
    fun `a second track right after the first keeps reading without a gap`() {
        val pass = AiPassScan(BrightestCheck(), { null })
        for (i in 0 until 300) {
            val ts = i * frameMs
            pass.frame(frame(null), ts)
            when (i) {
                20 -> pass.track(20 * frameMs, ts, ts)
                // Opens again the frame after the first stretch ended.
                in 20 + (AiPassScan.WHOLE_FLIGHT_MS / frameMs).toInt() + 1 until 300 -> pass.track(ts, ts, ts)
            }
        }
        assertTrue(pass.covers(20 * frameMs, 250 * frameMs, 0, 299 * frameMs))
    }
}

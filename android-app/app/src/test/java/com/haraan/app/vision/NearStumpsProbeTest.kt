package com.haraan.app.vision

import com.haraan.app.camera.bowlersEndOf
import org.junit.Assume
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

/**
 * What the detector reads of the BOWLER'S stumps through a whole recording. The ground, and so every
 * speed and landing, is solved from this one width (2026-12-26). NEAR_RAWS: raw streams, comma apart.
 */
class NearStumpsProbeTest {
    @Test
    fun widths() {
        val raws = (System.getenv("NEAR_RAWS") ?: "").split(',').map { File(it) }.filter { it.isFile }
        Assume.assumeTrue("NEAR_RAWS not set", raws.isNotEmpty())
        OpenCvJvm.require()
        for (raw in raws) {
            val y = ByteArray(ClipFrames.SENSOR_W * ClipFrames.SENSOR_H)
            val u = ByteArray(ClipFrames.SENSOR_W / 2 * (ClipFrames.SENSOR_H / 2))
            val det = ColourStumpDetector()
            val filter = BowlersEndFilter()
            val frames = (raw.length() / (y.size + u.size)).toInt()
            RandomAccessFile(raw, "r").use { f ->
                for (k in 0 until frames step maxOf(3, frames / 160)) {
                    f.seek(k * (y.size + u.size).toLong()); f.readFully(y); f.readFully(u)
                    val seen = det.detectCandidates(y, ClipFrames.SENSOR_W, ClipFrames.SENSOR_H, ClipFrames.SENSOR_W, 90, u, ClipFrames.SENSOR_W / 2, 1)
                    val near = bowlersEndOf(seen, null)
                    val steady = near?.let { filter.add(it) } ?: filter.value()
                    val s = seen.filterIsInstance<WicketSighting.Stumps>().maxByOrNull { it.set.spanX }?.set
                    println("[near] ${raw.name} $k " + (near?.let { "%.4f at %.3f,%.3f rise %.3f".format(it.spanFw, it.base.x, it.base.y, it.riseFh ?: 0.0) } ?: "none") +
                        (if (near != null && s != null) " bars %.4f %.4f %.4f %s".format(s.left.centreX, s.middle.centreX, s.right.centreX, det.lastChannel) else "") + " steady " + (steady?.let { "%.4f".format(it.spanFw) } ?: "-"))
                }
            }
            det.release()
        }
    }

    /** From Setup's box, off in size and place, to the size the picture gives. */
    @Test
    fun fromBoxes() {
        val raw = File(System.getenv("NEAR_BOX_RAW") ?: "")
        Assume.assumeTrue("NEAR_BOX_RAW not set", raw.isFile)
        OpenCvJvm.require()
        val y = ByteArray(ClipFrames.SENSOR_W * ClipFrames.SENSOR_H)
        val u = ByteArray(ClipFrames.SENSOR_W / 2 * (ClipFrames.SENSOR_H / 2))
        val aspect = ClipFrames.SENSOR_H.toFloat() / ClipFrames.SENSOR_W
        val det = ColourStumpDetector()
        RandomAccessFile(raw, "r").use { f ->
            for (from in listOf(0, 240, 500, 900)) for (base in listOf(0.710, 0.742, 0.760)) for (dx in listOf(-0.015, 0.0, 0.015)) for (span in listOf(0.050, 0.0645, 0.083, 0.110)) {
                val size = NearStumpsSize().apply { placed(false) }
                var held = BowlersEnd(Point2(0.422 + dx, base), span, span * 3.67 * aspect)
                var first = -1; var looks = 0; var hits = 0; var ns = 0L
                val got = ArrayList<String>()
                for (k in from until from + 240 step 4) {
                    if (!size.settling) break
                    f.seek(k * (y.size + u.size).toLong()); f.readFully(y); f.readFully(u)
                    val t = System.nanoTime()
                    val seen = det.detectCandidates(y, ClipFrames.SENSOR_W, ClipFrames.SENSOR_H, ClipFrames.SENSOR_W, 90, u, ClipFrames.SENSOR_W / 2, 1, lookForStones = false, focus = size.focus(held, aspect), allowSearch = false)
                    ns += System.nanoTime() - t
                    looks++; if (seen.isNotEmpty()) hits++
                    size.look(held, seen)?.let { held = it; if (first < 0) first = k - from; got += "%.4f".format(it.spanFw) }
                }
                println("[box] from $from base %.3f dx %.3f span %.4f -> %s first %d, %d of %d looks, %.1f ms".format(base, dx, span, got, first, hits, looks, ns / 1e6 / looks))
            }
        }
        det.release()
    }
}

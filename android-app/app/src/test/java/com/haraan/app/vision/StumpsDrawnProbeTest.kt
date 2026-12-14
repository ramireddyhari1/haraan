package com.haraan.app.vision

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

/**
 * WHERE THE REPLAY DRAWS THE BATTER'S STUMPS against where the stumps were seen.
 *
 * The replay's stumps are the 3D ground's own, projected ([ArPath.stumps]); the lock is what the
 * camera saw. On the 12-03 night net clip the drawn stumps floated a stumps' height above the
 * real ones (2026-12-11). Runs the shipped [DeliveryChain] over a bench raw (PROBE_RAW, its .idx
 * beside it; PROBE_FROM/PROBE_TO frames) and prints both for every delivery called. Skipped
 * without PROBE_RAW.
 */
class StumpsDrawnProbeTest {
    @Test
    fun `drawn stumps against seen stumps`() {
        val raw = File(System.getenv("PROBE_RAW") ?: "")
        assumeTrue("PROBE_RAW not set", raw.isFile)
        OpenCvJvm.require()
        val from = System.getenv("PROBE_FROM")?.toInt() ?: 0
        val to = System.getenv("PROBE_TO")?.toInt() ?: Int.MAX_VALUE
        val idx = File(raw.path + ".idx").readLines().filter { it.isNotBlank() }.map { l ->
            val p = l.trim().split(Regex("\\s+"))
            p[0].toInt() to p[1].toDouble()
        }
        val sw = ClipFrames.SENSOR_W
        val sh = ClipFrames.SENSOR_H
        val y = ByteArray(sw * sh)
        val u = ByteArray(sw / 2 * (sh / 2))
        val f = RandomAccessFile(raw, "r")
        val log = System.getenv("PROBE_LOG") != null
        val chain = DeliveryChain(log = { if (log) println("  $it") })
        try {
            for ((k, fr) in idx.withIndex()) {
                if (fr.first < from || fr.first > to) continue
                f.seek(k.toLong() * (y.size + u.size))
                f.readFully(y)
                f.readFully(u)
                if (fr.first % 120 == 0) println("frame ${fr.first}: lock ${chain.currentLock?.anchor?.base} ${chain.currentLock?.state} corridor ${chain.currentCorridor != null} track ${chain.ballTrack().size}")
                for (c in chain.frame(y, u, fr.second.toLong())) {
                    val b = c.lock.anchor.base
                    val span = c.lock.anchor.span(ClipFrames.UPRIGHT_W.toFloat() / ClipFrames.UPRIGHT_H)
                    val mid = c.path?.stumps?.getOrNull(1)
                    val near = c.path?.bowlerStumps?.getOrNull(1)
                    println(
                        "called %.0f ms: seen foot (%.3f, %.3f) span %.4f | drawn foot %s top %s | drawn bowler's foot %s | near seen %s".format(
                            c.calledMs.toDouble(), b.x, b.y, span,
                            mid?.first?.let { "(%.3f, %.3f)".format(it.x, it.y) }, mid?.second?.let { "(%.3f, %.3f)".format(it.x, it.y) },
                            near?.first?.let { "(%.3f, %.3f)".format(it.x, it.y) }, chain.bowlersEnd?.base,
                        ),
                    )
                }
            }
        } finally {
            f.close()
            chain.release()
        }
    }
}

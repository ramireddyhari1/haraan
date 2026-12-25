package com.haraan.app.vision

import org.junit.Assume
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

/**
 * A WHOLE NET SESSION, FILMED ON AUTO. The scoreboard's clips are cut to the deliveries, so it
 * never saw what a phone left filming does between them: people walking, the bowler's arm, a
 * train going past. On the phone (2026-12-24) one minute with ten balls gave six false results,
 * and one of them took a real ball's place.
 *
 * SESSION_RAW: a raw stream (scripts/vision-bench/to_bench_raw.py) of the whole session at 30 fps.
 * SESSION_BALLS: when each ball was in the air, seconds: "10.8-12.5,17.9-19.6".
 */
class AutoSessionTest {
    @Test
    fun session() {
        val raw = File(System.getenv("SESSION_RAW") ?: "")
        Assume.assumeTrue("SESSION_RAW not set", raw.isFile)
        OpenCvJvm.require()
        WholeFlightFit.enabled = System.getenv("SESSION_WHOLE_FLIGHT") != null
        val balls = System.getenv("SESSION_BALLS").split(',').map { r -> r.split('-').map { (it.toDouble() * 1000).toLong() } }
        val times = File(raw.path + ".idx").readLines().filter { it.isNotBlank() }.map { it.trim().split(' ')[1].toDouble().toLong() }
        // Where each segment starts moves what the tracker sees: several, side by side.
        val runs = (System.getenv("SESSION_REARM_MS") ?: "0,300,900").split(',').map { it.toLong() }
        val lines = java.util.concurrent.ConcurrentSkipListMap<Long, List<String>>()
        runs.map { ms -> kotlin.concurrent.thread { lines[ms] = play(raw, times, balls, ms) } }.forEach { it.join() }
        for ((ms, out) in lines) for (l in out) println("[session] rearm $ms: $l")
    }

    /**
     * EVERY CLEAN VIDEO WE HAVE, each played as an Auto session. SESSION_LIST: a text file,
     * one `video <name> <raw> <every nth frame> <tennis|leather> <focal|->` line per video, then its
     * `place <frame> <far x y span top> <near x y span>` (stumps put by hand, from that frame on) and
     * `ball <from> <to>` lines, in the raw's own frame numbers.
     */
    @Test
    fun everyVideo() {
        val list = File(System.getenv("SESSION_LIST") ?: "")
        Assume.assumeTrue("SESSION_LIST not set", list.isFile)
        OpenCvJvm.require()
        WholeFlightFit.enabled = System.getenv("SESSION_WHOLE_FLIGHT") != null
        val videos = ArrayList<Video>()
        for (l in list.readLines().map { it.trim().split(Regex("\\s+")) }) when (l[0]) {
            "video" -> videos += Video(l[1], File(l[2]), l[3].toInt(), l[4] == "tennis", l[5].toDoubleOrNull())
            "place" -> videos.last().places += l[1].toInt() to l.drop(2).map { it.toDouble() }
            "ball" -> videos.last().balls += listOf(l[1].toInt(), l[2].toInt())
        }
        val pool = java.util.concurrent.Executors.newFixedThreadPool(4)
        val done = videos.map { v ->
            pool.submit(java.util.concurrent.Callable {
                val times = v.raw.resolveSibling(v.raw.name + ".idx").readLines().filter { it.isNotBlank() }.map { it.trim().split(' ')[1].toDouble().toLong() }
                val balls = v.balls.map { b -> listOf(times[b[0]], times[b[1]]) }
                play(v.raw, times, balls, 0, v)
            })
        }
        for ((v, d) in videos.zip(done)) for (l in d.get()) println("[every] ${v.name}: $l")
        pool.shutdown()
    }

    private class Video(val name: String, val raw: File, val every: Int, val tennis: Boolean, val focal: Double?) {
        val places = ArrayList<Pair<Int, List<Double>>>()
        val balls = ArrayList<List<Int>>()
    }

    private fun play(raw: File, times: List<Long>, balls: List<List<Long>>, rearmMs: Long, v: Video? = null): List<String> {
        val out = ArrayList<String>()
        val y = ByteArray(ClipFrames.SENSOR_W * ClipFrames.SENSOR_H)
        val u = ByteArray(ClipFrames.SENSOR_W / 2 * (ClipFrames.SENSOR_H / 2))
        val chain = DeliveryChain(resetAfterCall = false, ballType = if (v?.tennis ?: (System.getenv("SESSION_BALL") == "tennis")) BallDrag.TENNIS else BallDrag.LEATHER, ballDetail = if (v == null) 1.0 else 1.5, focalFw = v?.focal)
        val f = RandomAccessFile(raw, "r")
        fun read(k: Int) {
            f.seek(k * (y.size + u.size).toLong()); f.readFully(y); f.readFully(u)
        }
        val shown = ArrayList<CalledDelivery>()
        val passing = AutoCall.Passing()
        var held: CalledDelivery? = null
        var closeMs = 0L
        var armedMs = 0L
        var idleUntil = 0L
        try {
            for (k in times.indices) {
                v?.places?.firstOrNull { it.first == k }?.second?.let { p ->
                    chain.placeStumps(
                        WicketAnchor(Point2((p[0] - p[2] / 2), p[1]), Point2((p[0] + p[2] / 2), p[1]), Point2(p[0], p[3])),
                        BowlersEnd(Point2(p[4], p[5]), p[6], p[6] * 1.36),
                    )
                }
                if (v != null && k % v.every != 0) continue
                read(k)
                val ts = times[k]
                // SESSION_TRACE: the tracker's own trace around the balls, frame by frame.
                chain.ballDebug = if (v != null && System.getenv("SESSION_TRACE") != null && v.balls.any { k in it[0] - 20..it[1] + 20 }) { { l -> out.add("TRACE $k $l") } } else null
                if (ts < idleUntil) { chain.warm(y, u, ts); continue }
                for (c in chain.frame(y, u, ts)) {
                    if (held != null && c.track.first().timestampMs == held!!.track.first().timestampMs) continue
                    val h = held
                    val more = passing.isMoreOfIt(c.track)
                    val said = when {
                        more -> "dropped, more of what went past".also { if (h == null) chain.nextBall(refused = true) }
                        !AutoCall.isDelivery(c.track, c.flight, judged = true) -> "dropped".also { if (h == null) chain.nextBall(refused = true) }
                        h != null && !AutoCall.replaces(h.track, h.flight, c.track, c.flight) -> "kept the one before"
                        else -> "taken".also { held = c; closeMs = ts + 1_200 }
                    }
                    val ball = balls.any { b -> c.track.last().timestampMs >= b[0] && c.track.first().timestampMs <= b[1] }
                    out.add("%.2f %s: %s%s".format(ts / 1000.0, AutoCall.describe(c.track, c.flight), said, if (ball) "" else " (not a ball)") + (if (c.flight == null && c.track.size >= 10) " " + c.track.joinToString(" ") { p -> "%.2f:%.3f,%.3f".format(p.timestampMs / 1000.0, p.x, p.y) } else ""))
                }
                if (held != null && ts >= closeMs || ts - armedMs > 10_000 && !(v != null && ts - armedMs < 11_500 && chain.ballTrack().let { it.size >= 4 && ts - it.last().timestampMs < 300 })) { // the live screen waits for a ball in the air too
                    held?.let { shown += it }
                    held = null
                    chain.nextBall()
                    idleUntil = ts + rearmMs
                    armedMs = idleUntil
                }
            }
            held?.let { shown += it }
        } finally {
            f.close(); chain.release()
        }
        val hit = balls.count { b -> shown.any { it.track.last().timestampMs >= b[0] && it.track.first().timestampMs <= b[1] } }
        val wrong = shown.count { s -> balls.none { b -> s.track.last().timestampMs >= b[0] && s.track.first().timestampMs <= b[1] } }
        if (v != null) for (d in shown) out.add("SHOWN %d-%d %s |".format(times.indexOfFirst { it >= d.track.first().timestampMs }, times.indexOfFirst { it >= d.track.last().timestampMs }, AutoCall.describe(d.track, d.flight) + " rough %.4f area %s".format(WholeFlightFit.roughness(d.track, 0.5625), d.track.joinToString("/") { it.areaPx.toString() })) + d.track.joinToString(" ") { p -> "%d,%.3f,%.3f".format(times.indexOfFirst { it >= p.timestampMs }, p.x, p.y) })
        out.add("balls shown $hit/${balls.size}, false results $wrong" + balls.filter { b -> shown.none { it.track.last().timestampMs >= b[0] && it.track.first().timestampMs <= b[1] } }.joinToString("") { " MISSED %.1f".format(it[0] / 1000.0) })
        return out
    }
}

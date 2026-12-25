package com.haraan.app.vision

import org.junit.Assume
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

/**
 * The two balls of the turf test of 2026-12-25 (raw camera clips, night, tennis ball, stumps
 * placed by hand), through the shipped chain at three pitch lengths. Prints; asserts nothing.
 * TURF_DIR: turf1.raw / turf2.raw from scripts/vision-bench/to_bench_raw.py.
 */
class TurfClipsTest {
    private class Ball(val id: String, val focal: Double, val down: Double, val roll: Double, val far: WicketAnchor, val near: BowlersEnd)

    private fun set(x: Double, y: Double, span: Double, top: Double) =
        WicketAnchor(Point2(x - span / 2, y), Point2(x + span / 2, y), Point2(x, top))

    @Test
    fun run() {
        val dir = File(System.getenv("TURF_DIR") ?: "")
        Assume.assumeTrue(dir.isDirectory)
        OpenCvJvm.require()
        val balls = listOf(
            Ball("turf1", 1.207, 1.5, -1.4, set(0.5216, 0.5323, 0.0093, 0.5104), BowlersEnd(Point2(0.5185, 0.7385), 0.078, 0.106)),
            Ball("turf2", 2.413, 2.3, -1.1, set(0.5916, 0.5469, 0.0174, 0.5050), BowlersEnd(Point2(0.586, 0.914), 0.141, 0.193)),
        )
        for (b in balls) for (len in listOf(20.12, 18.5, 18.0, 17.0)) one(dir, b, len)
        PitchGround.pitchLengthM = PitchGeometry.STUMPS_TO_STUMPS_M
    }

    private fun one(dir: File, b: Ball, len: Double) {
        PitchGround.pitchLengthM = len
        val chain = DeliveryChain(
            log = { println("[${b.id} $len] $it") }, ballDetail = 1.5, ballType = BallDrag.TENNIS, focalFw = b.focal,
            tilt = DeviceTilt.Reading(Math.toRadians(b.down), Math.toRadians(b.roll)),
        )
        chain.placeStumps(b.far, b.near)
        val y = ByteArray(1280 * 720)
        val u = ByteArray(640 * 360)
        val called = ArrayList<CalledDelivery>()
        val idx = File(dir, "${b.id}.raw.idx").readLines().filter { it.isNotBlank() }.map { it.split(" ") }
        RandomAccessFile(File(dir, "${b.id}.raw"), "r").use { f ->
            for (l in idx) {
                f.readFully(y); f.readFully(u)
                called += chain.frame(y, u, l[1].toDouble().toLong())
            }
        }
        chain.finish()?.let { called += it }
        for (d in called) {
            println("[${b.id} $len] SHOWN release=%.1f ground=%.1f bounce=%.2f pts=${d.track.size}".format(d.flight?.speedKmh, d.flight?.groundKmh, d.flight?.bounceY))
            val g = PitchGround.best(d.lock, CameraIntrinsics(b.focal, "lens"), 720, 1280, DeviceTilt.Reading(Math.toRadians(b.down), Math.toRadians(b.roll)), b.near)!!.pitchCamera(720, 1280)
            val a = 9f / 16f
            val arrived = FlightMetrics.reachedStumps(d.track, d.lock, a)
            for ((name, t) in listOf("sizes" to d.track, "noSizes" to d.track.map { it.copy(diameterFw = null) })) for (pin in listOf(arrived, null).distinct()) {
                val r = QuadSpeed.fit(t, g, null, a, pin, ball = BallDrag.TENNIS)
                println("[${b.id} $len] $name pin=$pin " + when (r) {
                    is QuadSpeed.FitResult.Ok -> "release=%.1f ground=%.1f bounce=%.2f at=%.0f fall=%.2f doubt=%.2f".format(r.flight.speedKmh, r.flight.groundKmh, r.flight.bounceY, r.flight.bounceMs, r.flight.fall, r.flight.speedDoubt)
                    is QuadSpeed.FitResult.Refused -> r.reason
                })
            }
            if (len > 20) println("[${b.id}] widths " + d.track.filter { it.diameterFw != null }.joinToString(" ") { "%d:%.1fm".format(it.timestampMs, BallSizer.rangeM(it.diameterFw!!.toDouble(), b.focal, BallDrag.TENNIS.diameterM)) })
            if (len > 20) println("[${b.id}] track " + d.track.joinToString(" ") { "%d:%.0f,%.0f".format(it.timestampMs, it.x * 1080, it.y * 1920) })
        }
        if (called.isEmpty()) println("[${b.id} $len] NOTHING CALLED")
        chain.release()
    }
}

package com.haraan.app.vision

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.hypot

/**
 * [FlightSolver] on the AI's own ball spots from real night net deliveries (the 12-03 and 10-31
 * Motorola 4K60 sessions), scanned by scripts/flight-scan/scan.py and hand-labelled ball by ball:
 * it must find each delivery as the Python prototype did, and invent none where no ball was
 * bowled (a ball thrown back, one rolled past the camera, people between balls).
 */
class FlightSolverTest {

    private class Case(val frameMs: Double, val stumps: Point2, val truth: Map<Long, Pair<Float, Float>>, val spots: List<FlightSolver.Spot>)

    private fun load(name: String): Case {
        var frameMs = 16.667
        var stumps = Point2(0.0, 0.0)
        val truth = HashMap<Long, Pair<Float, Float>>()
        val spots = ArrayList<FlightSolver.Spot>()
        for (line in File("src/test/resources/flight-solver/$name.txt").readLines()) {
            val t = line.trim().split(" ")
            when (t[0]) {
                "frame_ms" -> frameMs = t[1].toDouble()
                "stumps" -> stumps = Point2(t[1].toDouble(), t[2].toDouble())
                "truth" -> truth[Math.round(t[1].toDouble())] = t[2].toFloat() to t[3].toFloat()
                "spot" -> spots += FlightSolver.Spot(t[1].toDouble(), t[2].toFloat(), t[3].toFloat(), t[4].toFloat())
            }
        }
        return Case(frameMs, stumps, truth, spots)
    }

    /** Share of labelled balls the path found within 15 px, and share of its labelled-frame points on the ball. */
    private fun score(c: Case, path: List<FlightSolver.Spot>): Pair<Double, Double> {
        val got = path.associateBy { Math.round(it.tMs) }
        fun near(t: Long, b: Pair<Float, Float>) = got[t]?.let { hypot(it.x - b.first, it.y - b.second) <= 15f } == true
        val found = c.truth.count { (t, b) -> near(t, b) }.toDouble() / c.truth.size
        val inside = got.keys.filter { it in c.truth }
        val right = if (inside.isEmpty()) 0.0 else inside.count { near(it, c.truth.getValue(it)) }.toDouble() / inside.size
        return found to right
    }

    @Test
    fun `each real night delivery is found whole, on the ball`() {
        for (name in listOf("m1203c_796", "m1203c_2297", "m1031_402", "m1203b_3804", "m1203a_1574")) {
            val c = load(name)
            val path = FlightSolver.solve(c.spots, c.stumps, c.frameMs)
            val (found, right) = score(c, path)
            println("$name: ${c.spots.size} AI spots -> ${path.size} points, found %.0f%%, right %.0f%%".format(found * 100, right * 100))
            assertTrue("$name: found only %.0f%% of the ball".format(found * 100), found >= 0.9)
            assertTrue("$name: only %.0f%% of the path on the ball".format(right * 100), right >= 0.9)
        }
    }

    @Test
    fun `no delivery is invented where none was bowled`() {
        for (name in listOf("neg_m1203a_400", "neg_m1203c_1100", "neg_m1203c_200")) {
            val c = load(name)
            val path = FlightSolver.solve(c.spots, c.stumps, c.frameMs)
            println("$name: ${c.spots.size} AI spots -> ${if (path.isEmpty()) "nothing" else "${path.size} points"}")
            assertTrue("$name: invented a delivery of ${path.size} points", path.isEmpty())
        }
    }
}

package com.haraan.app.vision

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/** The ground's tilt stands still while the phone does (turf, 2026-12-25). */
class DeviceTiltGroundTest {
    private var now = 1_000_000L

    @Before fun fresh() = DeviceTilt.clear()
    @After fun done() = DeviceTilt.clear()

    private fun hold(deg: Double, ms: Long, wander: Double = 0.0) {
        val end = now + ms
        while (now < end) {
            now += 20
            val a = Math.toRadians(deg + wander * sin(now / 700.0))
            DeviceTilt.onGravity(0f, (9.81 * cos(a)).toFloat(), (9.81 * sin(a)).toFloat(), now)
        }
    }

    private fun ground() = Math.toDegrees(DeviceTilt.forGround(now)!!.pitchRad)

    @Test
    fun aWanderingSensorDoesNotMoveIt() {
        hold(1.5, 3_000)
        val at = ground()
        assertEquals(1.5, at, 0.05)
        repeat(50) { hold(1.5, 200, wander = 0.2); assertEquals(at, ground(), 1e-9) }
    }

    @Test
    fun aTapOnTheScreenDoesNotMoveIt() {
        hold(1.5, 3_000)
        val at = ground()
        hold(1.9, 600)
        assertEquals(at, ground(), 1e-9)
        hold(1.5, 2_000)
        assertEquals(at, ground(), 1e-9)
    }

    @Test
    fun aPhoneReallyTurnedIsReadAgain() {
        hold(1.5, 3_000)
        hold(2.6, 3_000)
        assertEquals(2.6, ground(), 0.05)
        hold(6.0, 200)
        hold(6.0, 3_000)
        assertEquals(6.0, ground(), 0.05)
    }

    @Test
    fun placingTheStumpsReadsItAfresh() {
        hold(1.5, 3_000)
        hold(1.8, 2_000)
        assertTrue(ground() < 1.55)
        DeviceTilt.remeasureGround()
        hold(1.8, 2_000)
        assertEquals(1.8, ground(), 0.03)
    }
}

package com.haraan.app.camera

import com.haraan.app.camera.CameraLadder.Size
import com.haraan.app.camera.CameraLadder.Step
import com.haraan.app.data.videoQualityOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraLadderTest {
    private val asks = listOf("1080p60", "highest", "720p60", "1080p30", "pick:720p60", "pick:4k30", "nonsense") +
        CameraQualityPick.entries.map { it.key }

    @Test
    fun `everything asked for is tracked at 1080p60 or better`() {
        for (ask in asks) {
            val steps = CameraLadder.steps(ask) { true } + CameraLadder.steps(ask, listsFastest = true) { true }
            assertEquals(ask, CameraLadder.TOO_SLOW, steps.last())
            assertTrue(ask, Step(Size.FHD, 60) in steps)
            assertTrue(ask, steps.filter { it != CameraLadder.TOO_SLOW }.all { CameraLadder.tracks(it.fps) })
        }
    }

    @Test
    fun `the step under 60 is not a camera`() {
        assertFalse(CameraLadder.tracks(CameraLadder.TOO_SLOW.fps))
        assertTrue(CameraLadder.tracks(60))
        assertTrue("still being timed", CameraLadder.tracks(null))
        assertEquals(listOf(CameraLadder.TOO_SLOW), CameraLadder.steps("1080p60") { false })
    }

    @Test
    fun `a pick of 1080p starts at 1080p and 4K steps down to it`() {
        assertEquals(Step(Size.FHD, 60), CameraLadder.steps(CameraQualityPick.P1080_60.key) { true }.first())
        assertEquals(listOf(Size.UHD, Size.FHD, Size.FHD), CameraLadder.steps(CameraQualityPick.P4K_60.key) { true }.map { it.size })
    }

    @Test
    fun `a lower setting left in control reads as 1080p60`() {
        for (old in listOf("720p60", "1080p30", null)) assertEquals("1080p60", videoQualityOf(old))
        assertEquals("highest", videoQualityOf("highest"))
        assertTrue(CameraQualityPick.entries.none { "720" in it.label || "30" in it.label })
    }

    @Test
    fun `frames before pixels - the fastest rate at 1080p, 4K only when picked`() {
        for (ask in listOf("1080p60", "highest", CameraQualityPick.AUTO.key)) {
            assertEquals(ask, listOf(Step(Size.FHD, 120), Step(Size.FHD, 60), CameraLadder.TOO_SLOW), CameraLadder.steps(ask, listsFastest = true) { true })
            assertEquals(ask, listOf(Step(Size.FHD, 60), CameraLadder.TOO_SLOW), CameraLadder.steps(ask) { true })
        }
    }
}

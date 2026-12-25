package com.haraan.app.camera

import com.haraan.app.vision.BounceLength
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PitchMapTest {
    private fun ball(id: String, y: Double?, x: Double? = y?.let { 0.1 }) = PitchedBall(id, 0L, x, y, 100.0)

    @Test
    fun `each ball is counted in the length it landed on`() {
        val map = PitchMap(listOf(ball("a", 0.4), ball("b", 2.0), ball("c", 4.0), ball("d", 5.9), ball("e", 7.0), ball("f", 11.0)))
        assertEquals(listOf(1, 1, 2, 1, 1), PitchZone.entries.map { map.counts[it] })
        assertEquals(PitchZone.GOOD, map.most)
    }

    @Test
    fun `the painted strips are the lengths the rest of the app names`() {
        PitchZone.entries.forEach { z ->
            assertEquals(z.length, BounceLength.of(z.fromM))
            assertEquals(z.length, BounceLength.of(z.toM - 0.01))
        }
    }

    @Test
    fun `a full toss and an unmeasured ball are said, not placed`() {
        val map = PitchMap(listOf(ball("a", -0.3), ball("b", null), ball("c", 4.0)))
        assertEquals(1, map.landed.size)
        assertEquals(1, map.fullTosses)
        assertEquals(1, map.unplaced)
        assertEquals(1, map.counts.values.sum())
    }

    @Test
    fun `a ball measured again is moved, not counted twice`() {
        val once = PitchMap.with(emptyList(), ball("a", 5.0))
        assertEquals(listOf(3.5), PitchMap.with(once, ball("a", 3.5)).map { it.y })
        // The clip's reading lost the bounce: the live one stands.
        assertEquals(listOf(5.0), PitchMap.with(once, ball("a", null)).map { it.y })
        assertEquals(2, PitchMap.with(once, ball("b", 4.0)).size)
    }

    @Test
    fun `no favourite length when two are level`() {
        assertNull(PitchMap(listOf(ball("a", 0.4), ball("b", 4.0))).most)
        assertNull(PitchMap(emptyList()).most)
    }

    @Test
    fun `the caption counts every ball and owns up to the ones not on the pitch`() {
        val map = PitchMap(listOf(ball("a", -0.3), ball("b", null), ball("c", 4.0)))
        assertEquals(MapCaption("3", "Balls", "1 full toss, 1 not seen landing"), mapCaption(map, null))
        assertEquals(MapCaption("1", "Good length", "Average 100 km/h"), mapCaption(map, PitchZone.GOOD))
        assertEquals(MapCaption("100", "km/h", "Ball 3, 4.0 m from the stumps"), ballCaption(map, 0))
        assertEquals(MapCaption("0", "Balls", null), mapCaption(PitchMap(emptyList()), null))
    }
}

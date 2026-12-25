package com.haraan.app.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bowler's stumps: placed by the hand, sized by the picture (2026-12-26). */
class NearStumpsSizeTest {
    private val box = BowlersEnd(Point2(0.42, 0.74), 0.0645, 0.133)

    private fun seen(span: Double, x: Double = 0.425, y: Double = 0.75): List<WicketSighting> {
        fun bar(dx: Double) = StumpCandidate((x + dx).toFloat(), y.toFloat(), (y - 0.19).toFloat())
        return listOf(WicketSighting.Stumps(StumpSet(bar(-span / 2), bar(0.0), bar(span / 2), 0.9f, 0f)))
    }

    private fun run(size: NearStumpsSize, looks: List<List<WicketSighting>>): BowlersEnd =
        looks.fold(box) { held, s -> size.look(held, s) ?: held }

    @Test
    fun `the box's guess becomes the real width and the place stays put`() {
        val size = NearStumpsSize().apply { placed(sizedByHand = false) }
        val got = run(size, List(30) { seen(0.081 + (it % 3 - 1) * 0.001) })
        assertEquals(0.081, got.spanFw, 0.0005)
        assertEquals(0.19, got.riseFh!!, 0.001)
        assertEquals(box.base, got.base)
        assertFalse(size.settling)
    }

    @Test
    fun `whatever width it starts from the answer is the same`() {
        val ends = listOf(0.05, 0.0645, 0.0834, 0.11).map { start ->
            val size = NearStumpsSize().apply { placed(false) }
            (0 until 30).fold(box.copy(spanFw = start)) { held, _ -> size.look(held, seen(0.081)) ?: held }.spanFw
        }
        ends.forEach { assertEquals(0.081, it, 1e-6) }
    }

    @Test
    fun `a leg across the stumps does not count`() {
        val size = NearStumpsSize().apply { placed(false) }
        assertEquals(0.081, run(size, List(40) { if (it % 4 == 0) seen(0.12) else seen(0.081) }).spanFw, 1e-6)
    }

    @Test
    fun `a size set by hand is kept`() {
        val size = NearStumpsSize().apply { placed(sizedByHand = true) }
        assertNull(size.look(box, seen(0.081)))
        assertEquals(box, run(size, List(30) { seen(0.081) }))
    }

    @Test
    fun `stumps somewhere else are not these`() {
        val size = NearStumpsSize().apply { placed(false) }
        assertEquals(box, run(size, List(30) { seen(0.081, x = 0.60) }))
        assertTrue(size.settling)
    }

    @Test
    fun `rocks are given up on and the box is kept`() {
        val size = NearStumpsSize().apply { placed(false) }
        assertEquals(box, run(size, List(NearStumpsSize.MAX_LOOKS) { emptyList() }))
        assertFalse(size.settling)
        assertNull(size.look(box, seen(0.081)))
    }

    @Test
    fun `nothing at the box's size and other sizes are tried`() {
        val size = NearStumpsSize().apply { placed(false) }
        val spans = List(3) { size.focus(box, 0.5625f).anchor.span(0.5625f).also { size.look(box, emptyList()) } }
        assertEquals(3, spans.toSet().size)
        assertNotNull(spans.find { it < 0.05f })
    }
}

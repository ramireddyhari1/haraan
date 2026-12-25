package com.haraan.app.vision

import kotlin.math.abs

/**
 * THE BOWLER'S STUMPS, AT THEIR REAL SIZE. Setup's box says WHERE they are, not how big.
 *
 * Their width was settled at the tap on Done — whatever the detector had just then or, when it had
 * nothing, the drawn box's own fixed size — and never looked at again: once the batter's set is held
 * the detector looks only there. The same net clip was measured with 0.064 one time and 0.083 the
 * next (0.081 is right), the camera 1.55 m or 1.13 m up, the same ball 122 or 100 km/h (2026-12-26).
 *
 * So after Done the set gets looks of its own, a small patch round the box, until enough of them
 * agree. The PLACE is never touched: a mark put exactly on the stumps must stay there.
 * The batter's end has its own copy of this rule, in [WicketTracker.sizeGuessed].
 */
class NearStumpsSize {
    private val seen = ArrayList<BowlersEnd>()
    private var looks = 0
    private var misses = 0

    /** Still being read. False when it is known, when a person set it, or when there is nothing to read. */
    @Volatile
    var settling = false
        private set

    /** Setup's Done. [sizedByHand]: pinched to fit, so the size is the person's too. */
    @Synchronized
    fun placed(sizedByHand: Boolean) {
        seen.clear()
        looks = 0
        misses = 0
        settling = !sizedByHand
    }

    @Synchronized
    fun stop() {
        seen.clear()
        settling = false
    }

    /** Where to look for the set held at [held]; at other sizes in turn while nothing is found at the box's own. */
    @Synchronized
    fun focus(held: BowlersEnd, aspect: Float): WicketFocus {
        val y = held.base.y
        val k = TRY_SIZES[misses % TRY_SIZES.size]
        val half = held.spanFw * k / 2
        return WicketFocus(
            WicketAnchor(Point2(held.base.x - half, y), Point2(held.base.x + half, y), held.riseFh?.let { Point2(held.base.x, y - it * k) }),
            WicketKind.STUMPS, SPAN_TOLERANCE, SEARCH_HALF_SPANS, aspect,
        )
    }

    /** One look, [sightings] being what it found; the set at its real size when that is (better) known, else null. */
    @Synchronized
    fun look(held: BowlersEnd, sightings: List<WicketSighting>): BowlersEnd? {
        if (!settling) return null
        // Rocks, or nothing at all: the box is all there is, and looking for ever costs heat.
        if (++looks >= MAX_LOOKS) settling = false
        val s = sightings.mapNotNull { (it as? WicketSighting.Stumps)?.set }.maxByOrNull { it.score }
        if (s == null) {
            misses++
            return null
        }
        val one = BowlersEnd(s.baseMiddle, abs(s.spanX).toDouble(), s.middle.height.toDouble().takeIf { it > 0.0 })
        if (abs(one.base.x - held.base.x) > one.spanFw * NEAR_SPANS || abs(one.base.y - held.base.y) > one.spanFw * NEAR_SPANS) return null
        seen += one
        val mid = median(seen.map { it.spanFw })
        // A leg across the stumps, or two of the three: not like the rest.
        val agree = seen.filter { abs(it.spanFw - mid) <= mid * SAME_SPAN }
        if (agree.size < FIRST_SIGHTINGS) return null
        if (agree.size >= ENOUGH_SIGHTINGS) settling = false
        if (agree.size > FIRST_SIGHTINGS && settling) return null
        return held.copy(spanFw = median(agree.map { it.spanFw }), riseFh = agree.mapNotNull { it.riseFh }.takeIf { it.isNotEmpty() }?.let(::median) ?: held.riseFh)
    }

    private fun median(v: List<Double>) = v.sorted().let { s -> (s[(s.size - 1) / 2] + s[s.size / 2]) / 2.0 }

    companion object {
        /** The box is drawn for one distance; the real set may be half to twice as wide. */
        const val SPAN_TOLERANCE = 0.5
        private val TRY_SIZES = doubleArrayOf(1.0, 0.65, 1.5)
        const val SEARCH_HALF_SPANS = 1.2
        const val NEAR_SPANS = 0.9
        const val SAME_SPAN = 0.08

        /** The first reading is used at this many, and the last at [ENOUGH_SIGHTINGS]. */
        const val FIRST_SIGHTINGS = 5
        const val ENOUGH_SIGHTINGS = 21

        /** Looks before giving up on there being real stumps in the box. */
        const val MAX_LOOKS = 300
    }
}

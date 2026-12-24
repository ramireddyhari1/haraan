package com.haraan.app.vision

/**
 * ONE BALL IS ONE DELIVERY. A flight called from part of its path and again from the whole of it
 * (net08 at 30 fps), or a few stray points while the phone was being picked up a second after the
 * ball (net08 at 60 fps), came out as two deliveries. Nobody bowls again within [NEXT_BALL_MS],
 * so of two that overlap or follow closer than that, the better-seen one is the ball.
 */
object OneBall {
    /** No bowler delivers a second ball this soon after the first has arrived. */
    const val NEXT_BALL_MS = 3_000L

    fun same(aStartMs: Long, aEndMs: Long, bStartMs: Long, bEndMs: Long): Boolean =
        bStartMs - aEndMs < NEXT_BALL_MS && aStartMs - bEndMs < NEXT_BALL_MS

    /**
     * Adds [next] to [kept] unless it is a ball already there: then the one with more sightings
     * stays (the newer of two equals, called with more seen). [track] gives a delivery's
     * sightings; one without any is never taken for another's.
     */
    fun <T> add(kept: MutableList<T>, next: T, track: (T) -> List<BallSighting>?) {
        val n = track(next).orEmpty()
        if (n.isEmpty()) { kept += next; return }
        val same = kept.filter { k ->
            val t = track(k).orEmpty()
            t.isNotEmpty() && same(t.first().timestampMs, t.last().timestampMs, n.first().timestampMs, n.last().timestampMs)
        }
        if (same.any { track(it)!!.size > n.size }) return
        kept.removeAll(same)
        kept += next
    }
}

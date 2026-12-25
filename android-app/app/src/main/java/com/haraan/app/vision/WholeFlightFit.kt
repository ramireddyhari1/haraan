package com.haraan.app.vision

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/**
 * THE DELIVERY CHOSEN FROM THE WHOLE FLIGHT, not frame by frame.
 *
 * The ball tracker decides as it goes: the first track to confirm holds the ball until it
 * dies, a missed frame or a size jump restarts it, and the candidates it passed over are
 * gone. That is where most of its failures came from — the bowler's hand confirming first,
 * a real flight broken in two by one dark frame, its start lost to a restart.
 *
 * This looks back once the delivery is called. Every frame's candidates from the last few
 * seconds are kept ([Buffer]); paths are seeded from every three candidates in nearby
 * frames that move steadily, each grown forwards and backwards by a local quadratic in time
 * (a ball's picture path is smooth — gravity bends it, the bounce kinks it, nothing else),
 * taking the nearest candidate inside a gate and bridging missed frames. The longest path
 * that heads for the batter's stumps is the delivery. The tracker's own track is one of the
 * seeds, so a path is only swapped in when it explains more of the flight.
 *
 * No 3D here: the chosen points go to the same [FlightMetrics] / [QuadSpeed] fit as before.
 * Pure Kotlin; milliseconds per call. Off unless [enabled] (bench: `BENCH_WHOLE_FLIGHT=1`).
 */
object WholeFlightFit {

    /** Switch: set with the AI tracker's ([BallCheck.sync]); debug builds (and unit tests) start with it on. */
    @Volatile
    var enabled: Boolean = com.haraan.app.BuildConfig.DEBUG

    /** One candidate, upright and normalised as the tracker gives it. */
    class Cand(val x: Double, val y: Double, val areaPx: Int)

    class FrameCands(val ms: Long, val cands: List<Cand>)

    /** The last [KEEP_MS] of every frame's candidates. Not thread-safe: the analysis thread only. */
    class Buffer {
        private val frames = ArrayDeque<FrameCands>()

        fun add(ms: Long, points: List<Point2>, areas: IntArray) {
            if (frames.isNotEmpty() && frames.last().ms >= ms) return
            frames.addLast(FrameCands(ms, points.mapIndexed { i, p -> Cand(p.x, p.y, areas.getOrElse(i) { 0 }) }))
            while (frames.isNotEmpty() && frames.first().ms < ms - KEEP_MS) frames.removeFirst()
        }

        fun window(fromMs: Long, toMs: Long): List<FrameCands> = frames.filter { it.ms in fromMs..toMs }

        fun clear() = frames.clear()
    }

    /** What [pick] found, for the log. */
    class Pick(val track: List<BallSighting>, val seeds: Int, val paths: Int, val replaced: Boolean)

    /**
     * The delivery in [frames], or [called] itself when nothing explains more of it.
     *
     * @param called the track the tracker called — kept when no better path is found.
     * @param wicket the batter's stumps the ball has to head for.
     */
    fun pick(
        frames: List<FrameCands>,
        called: List<BallSighting>,
        wicket: WicketLock,
        aspect: Float,
        /** What a path has to be, over and above heading for the stumps: see [find]. */
        accept: (List<BallSighting>) -> Boolean = { true },
        /** A path made ready to be judged: [find] cuts off what is not the ball's. */
        shape: (List<BallSighting>) -> List<BallSighting> = { it },
    ): Pick {
        if (frames.size < 3) return Pick(called, 0, 0, false)
        val a = if (aspect > 0f) aspect.toDouble() else 1.0
        val n = frames.size
        val ms = LongArray(n) { frames[it].ms }
        val px = Array(n) { i -> DoubleArray(frames[i].cands.size) { frames[i].cands[it].x } }
        val py = Array(n) { i -> DoubleArray(frames[i].cands.size) { frames[i].cands[it].y / a } }
        val spacing = medianSpacing(ms)
        val maxGap = max(MAX_GAP_MS.toDouble(), spacing * MAX_GAP_FRAMES).toLong()

        val paths = ArrayList<List<Node>>()
        val covered = HashSet<Long>()
        var seeds = 0

        // The nearest candidate of frame [i] to where [path] says the ball is, inside the gate.
        fun bestImpl(path: List<Node>, i: Int, forward: Boolean): Node? {
            if (px[i].isEmpty()) return null
            val pts = if (forward) path.takeLast(LOCAL_POINTS) else path.take(LOCAL_POINTS)
            val t0 = ms[(if (forward) pts.last() else pts.first()).f]
            val ts = DoubleArray(pts.size) { (ms[pts[it].f] - t0) / 1000.0 }
            val xs = DoubleArray(pts.size) { px[pts[it].f][pts[it].c] }
            val ys = DoubleArray(pts.size) { py[pts[it].f][pts[it].c] }
            val t = (ms[i] - t0) / 1000.0
            val ex = predict(ts, xs, t)
            val ey = predict(ts, ys, t)
            // The gate grows with how far the ball moves per frame and with the frames missed.
            val k = if (forward) pts.size - 1 else 0
            val k2 = if (forward) pts.size - 2 else 1
            val stepLen = if (pts.size >= 2) hypot(xs[k] - xs[k2], ys[k] - ys[k2]) / max(1e-3, abs(ts[k] - ts[k2])) * spacing / 1000.0 else 0.0
            val missed = max(1.0, abs(t) * 1000.0 / spacing)
            val gate = max(GATE_MIN_FW, GATE_STEP_K * stepLen) * sqrt(missed)
            var bestC = -1
            var bestD = gate
            for (c in px[i].indices) {
                val d = hypot(px[i][c] - ex, py[i][c] - ey)
                if (d <= bestD) { bestD = d; bestC = c }
            }
            return if (bestC >= 0) Node(i, bestC) else null
        }

        // The batter's stumps: past them the "ball" is pads, feet and the keeper's gloves.
        val baseX = wicket.base.x
        val baseY = wicket.base.y / a
        val reach = max(wicket.span * FlightEnd.AT_WICKET_SPANS, FlightEnd.MIN_AT_WICKET_FW)
        fun atWicket(nd: Node) = hypot(px[nd.f][nd.c] - baseX, py[nd.f][nd.c] - baseY) <= reach

        fun grow(seed: List<Node>): List<Node> {
            val path = ArrayList(seed)
            // Forwards, until the ball is at the batter's stumps.
            var i = path.last().f + 1
            while (i < n && ms[i] - ms[path.last().f] <= maxGap && !atWicket(path.last())) {
                bestImpl(path, i, forward = true)?.let { path.add(it) }
                i++
            }
            // Backwards.
            val back = ArrayList<Node>()
            i = path.first().f - 1
            while (i >= 0 && ms[(back.lastOrNull() ?: path.first()).f] - ms[i] <= maxGap) {
                val ref = back.asReversed() + path
                bestImpl(ref, i, forward = false)?.let { back.add(it) }
                i--
            }
            return back.asReversed() + path
        }


        // The tracker's own track as a seed, matched to the candidates it came from.
        val calledNodes = called.mapNotNull { s ->
            val i = frames.indexOfFirst { it.ms == s.timestampMs }.takeIf { it >= 0 } ?: return@mapNotNull null
            px[i].indices.minByOrNull { c -> hypot(px[i][c] - s.x, py[i][c] - s.y / a) }
                ?.takeIf { c -> hypot(px[i][c] - s.x, py[i][c] - s.y / a) <= SAME_POINT_FW }
                ?.let { c -> Node(i, c) }
        }
        if (calledNodes.size >= 3) {
            val p = grow(calledNodes.take(3)).let { mergeSeed(it, calledNodes) }
            paths += p
            p.forEach { covered += it.key }
            seeds++
        }

        // Every steady triple of candidates in nearby frames.
        loop@ for (i in 0 until n) for (ca in px[i].indices) {
            if (Node(i, ca).key in covered) continue
            for (j in i + 1 until n) {
                if (ms[j] - ms[i] > maxGap) break
                for (cb in px[j].indices) {
                    val dij = (ms[j] - ms[i]) / 1000.0
                    val vx = (px[j][cb] - px[i][ca]) / dij
                    val vy = (py[j][cb] - py[i][ca]) / dij
                    val speed = hypot(vx, vy)
                    if (speed < MIN_SPEED_FW_S || speed > MAX_SPEED_FW_S) continue
                    for (k in j + 1 until n) {
                        if (ms[k] - ms[j] > maxGap) break
                        val dt = (ms[k] - ms[j]) / 1000.0
                        val ex = px[j][cb] + vx * dt
                        val ey = py[j][cb] + vy * dt
                        val gate = max(GATE_MIN_FW, GATE_STEP_K * speed * dt) * SEED_GATE_K
                        val cc = px[k].indices.minByOrNull { hypot(px[k][it] - ex, py[k][it] - ey) } ?: continue
                        if (hypot(px[k][cc] - ex, py[k][cc] - ey) > gate) continue
                        if (seeds >= MAX_SEEDS) break@loop
                        seeds++
                        val p = grow(listOf(Node(i, ca), Node(j, cb), Node(k, cc)))
                        paths += p
                        p.forEach { covered += it.key }
                        break
                    }
                    if (Node(i, ca).key in covered) break
                }
                if (Node(i, ca).key in covered) break
            }
        }

        // A point this path added is kept only if it sits on the curve its neighbours draw
        // without it: a blob beside the ball inside a missed frame's wider gate is dropped.
        val calledKeys = calledNodes.map { it.key }.toHashSet()
        fun pruned(p: List<Node>): List<Node> = p.filterIndexed { idx, nd ->
            if (nd.key in calledKeys) return@filterIndexed true
            val around = (maxOf(0, idx - PRUNE_NEIGHBOURS)..minOf(p.size - 1, idx + PRUNE_NEIGHBOURS)).filter { it != idx }.map { p[it] }
            if (around.size < 3) return@filterIndexed true
            val t0 = ms[nd.f]
            val ts = DoubleArray(around.size) { (ms[around[it].f] - t0) / 1000.0 }
            val ex = predict(ts, DoubleArray(around.size) { px[around[it].f][around[it].c] }, 0.0)
            val ey = predict(ts, DoubleArray(around.size) { py[around[it].f][around[it].c] }, 0.0)
            hypot(px[nd.f][nd.c] - ex, py[nd.f][nd.c] - ey) <= PRUNE_FW
        }

        fun toSightings(raw: List<Node>): List<BallSighting> = pruned(raw).map { nd ->
            val c = frames[nd.f].cands[nd.c]
            called.firstOrNull { it.timestampMs == ms[nd.f] && hypot(it.x - c.x, (it.y - c.y) / a) <= SAME_POINT_FW }
                ?: BallSighting(ms[nd.f], c.x.toFloat(), c.y.toFloat(), ADDED_CONFIDENCE, c.areaPx)
        }

        val calledTrack = called
        val calledOk = deliveryLike(calledTrack, wicket, aspect)
        val best = paths.asSequence()
            .map { shape(toSightings(it)) }
            .filter { deliveryLike(it, wicket, aspect) && accept(it) }
            .maxWithOrNull(compareBy<List<BallSighting>> { it.size }.thenBy { -roughness(it, a) })
        val replace = best != null && (!calledOk || best.size > calledTrack.size) && best != calledTrack
        val chosen = if (replace) best!! else calledTrack
        val off = offThePitch(chosen, frames, wicket, aspect)
        return Pick(if (off.isEmpty()) chosen else chosen + off, seeds, paths.size, replace || off.isNotEmpty())
    }

    /**
     * THE BALL SEEN COMING UP OFF THE PITCH, after [track] lost it at the bounce.
     *
     * A path is grown along a smooth curve and a bounce is a corner, so the track ended at the
     * pitch however clearly the ball was seen climbing after it. The fit then had to guess when
     * it pitched, and slid the bounce later and the ball slower (turf ball 2, 2026-12-25: 92
     * km/h for 103). The climb is what tells it, so it is looked for on its own: candidates
     * soon after, on the line the ball was already taking across the picture, going steadily UP
     * it, no faster than it came down. Nothing less than [OFF_MIN_POINTS] of them counts, and
     * nothing at the batter's stumps, where what moves next is pads and bat.
     */
    internal fun offThePitch(track: List<BallSighting>, frames: List<FrameCands>, wicket: WicketLock, aspect: Float): List<BallSighting> {
        val a = if (aspect > 0f) aspect.toDouble() else 1.0
        if (track.size < OFF_FROM_POINTS) return emptyList()
        val tail = track.takeLast(OFF_FROM_POINTS)
        val last = track.last()
        val span = (last.timestampMs - tail.first().timestampMs) / 1000.0
        if (span <= 0) return emptyList()
        val vx = (last.x - tail.first().x) / span
        val down = (last.y - tail.first().y) / a / span
        // It has to be coming down the picture: behind the bowler, a ball on its way to the pitch.
        if (down < OFF_MIN_FALL_FW_S) return emptyList()
        val reach = max(wicket.span * FlightEnd.AT_WICKET_SPANS, FlightEnd.MIN_AT_WICKET_FW)
        if (hypot(last.x - wicket.base.x, (last.y - wicket.base.y) / a) <= reach) return emptyList()
        val next = frames.filter { it.ms > last.timestampMs && it.ms <= last.timestampMs + OFF_LOOK_MS }
        var best: List<Pair<Long, Cand>> = emptyList()
        for ((i, f) in next.withIndex()) {
            if (f.ms - last.timestampMs > MAX_GAP_MS) break
            for (c in f.cands) {
                val since = (f.ms - last.timestampMs) / 1000.0
                if (abs(c.x - (last.x + vx * since)) > OFF_ACROSS_FW) continue
                // Lost for a moment round the bounce: no lower than it could have fallen, no higher than it could have climbed.
                if (abs(c.y - last.y) / a > down * since + GATE_MIN_FW) continue
                val chain = arrayListOf(f.ms to c)
                var gap = 0
                for (g in next.drop(i + 1)) {
                    val (pm, p) = chain.last()
                    val dt = (g.ms - pm) / 1000.0
                    val t = (g.ms - last.timestampMs) / 1000.0
                    val climb = if (chain.size >= 2) {
                        val (m0, c0) = chain[max(0, chain.size - LOCAL_POINTS)]
                        (c0.y - p.y) / a / ((pm - m0) / 1000.0)
                    } else null
                    val n = g.cands.filter { q ->
                        val up = (p.y - q.y) / a
                        abs(q.x - (last.x + vx * t)) <= OFF_ACROSS_FW && up > 0 && up <= down * dt * OFF_MAX_CLIMB + OFF_JITTER_FW &&
                            (climb == null || abs(up - climb * dt) <= OFF_JITTER_FW * 2)
                    }.minByOrNull { q -> abs((p.y - q.y) / a - (climb ?: (down * PRE_CLIMB)) * dt) }
                    if (n != null) { chain += g.ms to n; gap = 0 } else if (++gap >= OFF_MAX_MISSED) break
                }
                if (chain.size > best.size) best = chain
            }
        }
        if (best.size < OFF_MIN_POINTS || (best.first().second.y - best.last().second.y) < OFF_MIN_RISE_FH) return emptyList()
        return best.map { (ms, c) -> BallSighting(ms, c.x.toFloat(), c.y.toFloat(), ADDED_CONFIDENCE, c.areaPx) }
    }

    /**
     * A BALL NOBODY CALLED, looked for in everything seen lately.
     *
     * The tracker follows one thing at a time, and a bowler's arm comes before every ball: it
     * confirmed on the arm, held on, and the ball went past in full view, a clear blob in almost
     * every frame (night nets 2026-12-03: one ball of six from a quick bowler). [pick] could have
     * joined it up, but was only asked once something had been called.
     *
     * With no track to vouch for it the path has to look like a ball by itself ([ballLike]).
     * Null when nothing does.
     */
    fun find(frames: List<FrameCands>, wicket: WicketLock, aspect: Float, nowMs: Long, known: (List<BallSighting>) -> Boolean): List<BallSighting>? =
        pick(
            frames, emptyList(), wicket, aspect,
            accept = { ballLike(it, wicket, aspect) && nowMs - it.last().timestampMs >= FIND_QUIET_MS && !known(it) },
            // Grown on past the batter it runs into his bat and pads: judged by its way down alone, then.
            shape = { t -> if (t.size < FIND_MIN_POINTS || ballLike(t, wicket, aspect)) t else wayDown(t) },
        ).track.takeIf { it.isNotEmpty() }

    /**
     * [t] without the bowler's arm in front of it. The hand and the ball it lets go meet in the
     * picture, so the arm coming over was joined on as the ball's first points and took a third off
     * the speed (fast bowler, 2026-12-26). Where it ends the path jumps, and from there it falls evenly.
     */
    internal fun withoutArm(t: List<BallSighting>, aspect: Float): List<BallSighting> {
        val a = if (aspect > 0f) aspect.toDouble() else 1.0
        /** Whether the point before [i] is nowhere near where the four after it say the ball then was. */
        fun jumps(i: Int): Boolean {
            val ms = (t[i + 3].timestampMs - t[i].timestampMs).coerceAtLeast(1L).toDouble()
            val back = (t[i].timestampMs - t[i - 1].timestampMs) / ms
            val dx = (t[i + 3].x - t[i].x) * back
            val dy = (t[i + 3].y - t[i].y) / a * back
            val ax = (t[i].x - t[i - 1].x).toDouble()
            val ay = (t[i].y - t[i - 1].y) / a
            // Nearer the camera the same ball covers more of the picture, but along the same line.
            val along = ((ax * dx + ay * dy) / (dx * dx + dy * dy).coerceAtLeast(1e-9)).coerceIn(ARM_LINE_LEAST, ARM_LINE_MOST)
            val off = hypot(ax - along * dx, ay - along * dy)
            return off >= ARM_JUMP_FW && off >= hypot(dx, dy) * ARM_JUMP
        }
        val from = (1..minOf(t.size / 2, t.size - ARM_THEN_POINTS)).lastOrNull { i ->
            (i + 1 until i + ARM_THEN_POINTS).all { t[it].y >= t[it - 1].y - FIND_JITTER_FH } && jumps(i) &&
                AutoCall.jerk(t.subList(i, i + ARM_THEN_POINTS)) <= AutoCall.UNEVEN
        } ?: return t
        return t.subList(from, t.size).toList()
    }

    /** From the highest point of [t] to the lowest one after it. */
    private fun wayDown(t: List<BallSighting>): List<BallSighting> {
        val low = t.indices.maxByOrNull { t[it].y } ?: return t
        val top = (0..low).minByOrNull { t[it].y } ?: 0
        return t.subList(top, low + 1).toList()
    }

    /** Thrown from above the stumps, falling all the way, on a smooth line, seen most of the time and not growing. */
    internal fun ballLike(t: List<BallSighting>, wicket: WicketLock, aspect: Float): Boolean {
        val a = if (aspect > 0f) aspect.toDouble() else 1.0
        if (t.size < FIND_MIN_POINTS) return false
        val ms = t.last().timestampMs - t.first().timestampMs
        if (ms < FIND_MIN_MS || ms / (t.size - 1).toDouble() > FIND_MAX_STEP_MS) return false
        val top = t.indices.minByOrNull { t[it].y }!!
        val fall = (t.last().y - t[top].y) / a
        val across = abs(t.last().x - t[top].x)
        if (fall < FIND_MIN_FALL_FW || fall < across * FIND_MIN_SLOPE || top > t.size / 2) return false
        if (t.first().y >= wicket.base.y - FIND_ABOVE_STUMPS_FH) return false
        if ((top + 1 until t.size).count { t[it].y < t[it - 1].y - FIND_JITTER_FH } > t.size / 6) return false
        // Going away it gets smaller; a ball thrown back, or a head coming nearer, does not. Under
        // floodlights a ball can bloom and not shrink: then it has to move very evenly indeed.
        if ((AutoCall.shrink(t) ?: AutoCall.SHRINKS) < AutoCall.SHRINKS && AutoCall.jerk(t) > FIND_BLOOM_JERK) return false
        return roughness(t, a) <= FIND_MAX_ROUGH_FW
    }

    /** A delivery: enough points, short enough, heading for the batter's stumps. */
    private fun deliveryLike(t: List<BallSighting>, wicket: WicketLock, aspect: Float): Boolean {
        if (t.size < FlightEnd.MIN_FLIGHT_POINTS) return false
        if (t.last().timestampMs - t.first().timestampMs > FlightEnd.MAX_FLIGHT_MS) return false
        return FlightEnd.travelsToward(t, wicket, aspect)
    }

    /** Mean distance of each inner point from the midpoint of its neighbours — lower is smoother. */
    internal fun roughness(t: List<BallSighting>, a: Double): Double {
        if (t.size < 3) return 0.0
        var s = 0.0
        for (i in 1 until t.size - 1) {
            s += hypot(t[i].x - (t[i - 1].x + t[i + 1].x) / 2.0, (t[i].y - (t[i - 1].y + t[i + 1].y) / 2.0) / a)
        }
        return s / (t.size - 2)
    }

    /** The grown path, with any of the tracker's own points it skipped put back where they agree. */
    private fun mergeSeed(path: List<Node>, seed: List<Node>): List<Node> {
        val byFrame = path.associateBy { it.f }.toMutableMap()
        for (s in seed) if (s.f !in byFrame) byFrame[s.f] = s
        return byFrame.values.sortedBy { it.f }
    }

    private data class Node(val f: Int, val c: Int) {
        val key: Long get() = (f.toLong() shl 20) or c.toLong()
    }

    /** Least-squares quadratic (linear under four points) through (ts, vs), evaluated at [t]. */
    internal fun predict(ts: DoubleArray, vs: DoubleArray, t: Double): Double {
        val m = ts.size
        if (m == 1) return vs[0]
        if (m < 4) {
            val mt = ts.average()
            val mv = vs.average()
            var sxy = 0.0
            var sxx = 0.0
            for (i in 0 until m) { sxy += (ts[i] - mt) * (vs[i] - mv); sxx += (ts[i] - mt) * (ts[i] - mt) }
            return if (sxx <= 0.0) mv else mv + sxy / sxx * (t - mt)
        }
        // Normal equations for v = c0 + c1 t + c2 t^2.
        var s0 = 0.0; var s1 = 0.0; var s2 = 0.0; var s3 = 0.0; var s4 = 0.0
        var r0 = 0.0; var r1 = 0.0; var r2 = 0.0
        for (i in 0 until m) {
            val x = ts[i]; val x2 = x * x
            s0 += 1.0; s1 += x; s2 += x2; s3 += x2 * x; s4 += x2 * x2
            r0 += vs[i]; r1 += vs[i] * x; r2 += vs[i] * x2
        }
        fun det3(a: Double, b: Double, c: Double, d: Double, e: Double, f: Double, g: Double, h: Double, i: Double) =
            a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g)
        val det = det3(s0, s1, s2, s1, s2, s3, s2, s3, s4)
        if (abs(det) < 1e-18) return predict(ts.copyOf(3), vs.copyOf(3), t)
        val c0 = det3(r0, s1, s2, r1, s2, s3, r2, s3, s4) / det
        val c1 = det3(s0, r0, s2, s1, r1, s3, s2, r2, s4) / det
        val c2 = det3(s0, s1, r0, s1, s2, r1, s2, s3, r2) / det
        return c0 + c1 * t + c2 * t * t
    }

    private fun medianSpacing(ms: LongArray): Double {
        if (ms.size < 2) return 33.0
        val d = (1 until ms.size).map { (ms[it] - ms[it - 1]).toDouble() }.filter { it > 0 }.sorted()
        return d.getOrElse(d.size / 2) { 33.0 }
    }

    /** Candidates kept this long; a flight plus its quiet beat and the lead-in fit easily. */
    const val KEEP_MS = 4_000L
    /** Looked back this far before the called track's first point for its true start. */
    const val LEAD_MS = 600L
    /** A path bridges up to this much of the flight unseen, or this many frames at low rates. */
    private const val MAX_GAP_MS = 100L
    private const val MAX_GAP_FRAMES = 3.5
    /** Points of the path the next position is predicted from. */
    private const val LOCAL_POINTS = 6
    /** Gate: at least this (frame widths, ~7 px), or this share of a frame's step. */
    private const val GATE_MIN_FW = 0.010
    private const val GATE_STEP_K = 0.45
    private const val SEED_GATE_K = 1.0
    /** A seed's picture speed, frame widths a second: a ball moves, but not across the frame in a blink. */
    private const val MIN_SPEED_FW_S = 0.05
    private const val MAX_SPEED_FW_S = 6.0
    private const val MAX_SEEDS = 600
    /** A ball nobody called: see [find]. */
    const val FIND_WINDOW_MS = 1_900L
    private const val FIND_QUIET_MS = 200L
    private const val FIND_MIN_POINTS = 8
    private const val FIND_MIN_MS = 170L
    /** Seen at least this often on average: two frames in three at 30 a second. */
    private const val FIND_MAX_STEP_MS = 50.0
    private const val FIND_MIN_FALL_FW = 0.07
    private const val FIND_MIN_SLOPE = 0.35
    private const val FIND_ABOVE_STUMPS_FH = 0.05
    private const val FIND_JITTER_FH = 0.002
    private const val FIND_BLOOM_JERK = 0.2
    private const val ARM_THEN_POINTS = 8
    private const val ARM_JUMP = 0.8
    private const val ARM_JUMP_FW = 0.03
    private const val ARM_LINE_LEAST = 1.0
    private const val ARM_LINE_MOST = 2.5
    private const val FIND_MAX_ROUGH_FW = 0.0035
    /** The ball off the pitch: see [offThePitch]. */
    private const val OFF_FROM_POINTS = 8
    private const val OFF_MIN_POINTS = 5
    private const val OFF_LOOK_MS = 300L
    private const val OFF_MAX_MISSED = 3
    /** How far off the line it was taking across the picture, frame widths: a turn off the pitch, not a batter. */
    private const val OFF_ACROSS_FW = 0.02
    private const val OFF_JITTER_FW = 0.004
    private const val OFF_MAX_CLIMB = 1.2
    private const val PRE_CLIMB = 0.6
    private const val OFF_MIN_FALL_FW_S = 0.1
    private const val OFF_MIN_RISE_FH = 0.012
    /** A tracker point and a candidate this close are the same thing. */
    private const val SAME_POINT_FW = 0.002
    private const val ADDED_CONFIDENCE = 0.5f
    /** An added point further than this (frame widths, ~5 px) from its neighbours' curve is dropped. */
    private const val PRUNE_FW = 0.007
    private const val PRUNE_NEIGHBOURS = 3
}

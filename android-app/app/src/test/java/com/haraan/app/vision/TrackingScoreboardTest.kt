package com.haraan.app.vision

import com.haraan.app.vision.replay.FrameLabel
import com.haraan.app.vision.replay.LabelScoring
import com.haraan.app.vision.replay.LabelSet
import org.junit.Assume
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * THE TRACKING SCOREBOARD: the shipped per-frame chain ([DeliveryChain]) run over real clips
 * and scored against ground truth a person checked frame by frame
 * (`src/test/resources/vision-bench/truth.txt`).
 *
 * Every tuning change to the ball tracker, the stumps or the 3D fit should move a number on
 * this board — and a change that cannot be seen here was not shown to help. Each clip runs at
 * its own rate and thinned to 60 and 30 a second, because what a phone can analyse live is
 * not what a clip gives afterwards.
 *
 * The clips are far too big for the repository. Convert them with
 * `scripts/vision-bench/to_bench_raw.py` into one folder and point VISION_BENCH_DIR at it;
 * without it the test is skipped. Gradle caches test results: run with `--rerun`.
 *
 * Writes `build/reports/vision-bench/scoreboard.md` and prints it.
 */
class TrackingScoreboardTest {

    private class TruthDelivery(
        val releaseFrame: Int?,
        val stumpsFrame: Int?,
        val stumpsTol: Int,
        val bounceFrame: Int?,
        val bounceTol: Int,
    )

    private class Clip(
        val id: String,
        val raw: String,
        val from: Int,
        val to: Int,
        val fps: Double?,
        val deliveries: List<TruthDelivery>,
        val cutFrame: Int?,
        val balls: Map<Int, Pair<Float, Float>>,
        /** A wait between balls: both sets standing, the bowler's clear. */
        val quiet: IntRange? = null,
        /** The ball bowled (truth `ball=`), for the fit's drag; null = a steady-pace fit as before. */
        val ball: BallDrag? = null,
        /** Release to the batter's stumps, metres, where it is not a full pitch (`releaseM=`, `releaseTolM=`). */
        val releaseM: Double = RELEASE_TO_STUMPS_M,
        val releaseTolM: Double = RELEASE_TO_STUMPS_TOL_M,
        /** Stumps to stumps where the net is not a full pitch (`pitchM=`): see [PitchGround.pitchLengthM]. */
        val pitchM: Double = PitchGeometry.STUMPS_TO_STUMPS_M,
        /** The filming phone's lens (`focal=`, frame widths) and gravity tilt (`tilt=down°,roll°`), when known. */
        val focal: Double? = null,
        val tilt: DeviceTilt.Reading? = null,
    )

    private class Row(
        val clip: String,
        val rate: String,
        val found: Boolean,
        val shown: Boolean,
        val points: Int,
        val recall: Double?,
        val medianPx: Double?,
        val truthKmh: Double?,
        val truthTolPct: Double?,
        val groundKmh: Double?,
        val bounceErrFrames: Int?,
        val hitting: Boolean?,
        val falseCalls: Int,
        val falseShown: Int,
        /** Swing / turn the 3D fit kept ("–" = drawn straight). Every bench clip is pace: expect "–". */
        val bend: String = "–",
        /** DETECTOR recall: labelled frames where any candidate (before tracking) was on the ball. */
        val detRecall: Double? = null,
        /** Candidates the detector proposed per analysed in-flight frame that were NOT the ball. */
        val falseCandsPerFrame: Double? = null,
        /** Track precision: of the delivery track's points on labelled frames, the share on the ball. */
        val trackPrecision: Double? = null,
        /** Longest run of labelled frames in a row with no correct track point (missed-detection gap). */
        val longestMiss: Int? = null,
        val p90Px: Double? = null,
        /** Separate called tracks overlapping this delivery's flight: 1 = identity held, more = fragmented. */
        val tracksInFlight: Int = 0,
        /** Ball-tracker time per analysed frame on this machine (JVM, not the phone). */
        val ballMsPerFrame: Double? = null,
    ) {
        val speedErrPct: Double? get() = if (truthKmh != null && groundKmh != null) (groundKmh - truthKmh) / truthKmh * 100 else null
    }

    /** One analysed frame for the debug viewer: truth, detector candidates, live track head, final track point. */
    private class FrameRec(
        val frame: Int,
        val ms: Double,
        val truth: Pair<Float, Float>?,
        val candidates: List<Point2>,
        val live: Pair<Double, Double>?,
        val track: Pair<Float, Float>?,
    )

    private class FrameLog(
        val clip: String,
        val rate: String,
        val labelled: Set<Int>,
        val frames: List<FrameRec>,
        val truth: TruthDelivery,
        val match: CalledDelivery?,
        val ballMsPerFrame: Double?,
        val falseTracks: MutableList<CalledDelivery> = ArrayList(),
    )

    private val frameLog = ArrayList<FrameLog>()

    @Test
    fun scoreboard() {
        val dir = File(System.getenv("VISION_BENCH_DIR") ?: "")
        Assume.assumeTrue("VISION_BENCH_DIR not set to the converted clips", dir.isDirectory)
        OpenCvJvm.require()
        // BENCH_OLD_NIGHT: the tracker without its night handling, for before/after.
        OpenCvBallTracker.nightHandling = System.getenv("BENCH_OLD_NIGHT") == null
        // BENCH_DARK_BOOST: the tracker's dark boost on (off in the app; see OpenCvBallTracker.darkBoost).
        OpenCvBallTracker.darkBoost = System.getenv("BENCH_DARK_BOOST") != null
        // BENCH_WHOLE_FLIGHT: the delivery chosen from the whole flight's candidates (WholeFlightFit).
        WholeFlightFit.enabled = System.getenv("BENCH_WHOLE_FLIGHT") != null
        val clips = readTruth().filter { File(dir, it.raw).isFile }
        Assume.assumeTrue("no bench clip found in $dir", clips.isNotEmpty())
        val only = System.getenv("BENCH_ONLY")?.split(',')?.toSet()

        val rows = ArrayList<Row>()
        for (clip in clips) {
            if (only != null && clip.id !in only) continue
            val frames = indexOf(File(dir, clip.raw + ".idx"), clip)
            val nativeFps = 1000.0 / ((frames.last().second - frames.first().second) / (frames.size - 1).coerceAtLeast(1))
            // BENCH_RATES=30 (comma list) to run only some rates; BENCH_NOLIVE to skip the live section.
            val rates = System.getenv("BENCH_RATES")?.split(',')?.map { it.trim().toInt() } ?: listOf(120, 60, 30)
            for (rate in rates) {
                val step = maxOf(1, (nativeFps / rate).roundToInt())
                if (rate != 120 && step == 1) continue
                rows += run(File(dir, clip.raw), clip, frames, step, "${(nativeFps / step).roundToInt()} fps")
            }
        }
        /*
         * THE LIVE SCREEN, AS IT RUNS. Same clips at thirty a second, but the way the camera
         * screen does it: stumps only until the ball is armed (the scorer's BALL), the ball
         * tracker started cold at that moment, finer detail, and no fresh tracker after a call.
         * Against the 30 fps rows above, that is the gap between live and replay.
         */
        val live = ArrayList<Row>()
        for (clip in clips) {
            if (only != null && clip.id !in only) continue
            if (clip.deliveries.none { it.releaseFrame != null }) continue
            val frames = indexOf(File(dir, clip.raw + ".idx"), clip)
            val nativeFps = 1000.0 / ((frames.last().second - frames.first().second) / (frames.size - 1).coerceAtLeast(1))
            val step = maxOf(1, (nativeFps / 30).roundToInt())
            for (mode in if (System.getenv("BENCH_NOLIVE") != null) emptyList() else LIVE_MODES.filter { System.getenv("BENCH_PLACED") == null || it.placed }) {
                live += run(File(dir, clip.raw), clip, frames, step, "${(nativeFps / step).roundToInt()} fps ${mode.label}", mode)
            }
        }
        val cold = ArrayList<ColdRow>()
        // A quick look at some rates (BENCH_RATES) skips the slow cold-start and batter sections.
        val quick = System.getenv("BENCH_RATES") != null
        for (clip in clips) {
            if (quick || (only != null && clip.id !in only)) continue
            val frames = indexOf(File(dir, clip.raw + ".idx"), clip)
            cold += ColdRow(clip.id, coldStart(File(dir, clip.raw), frames, predictFar = false), coldStart(File(dir, clip.raw), frames, predictFar = true))
        }
        val hidden = ArrayList<HiddenRow>()
        for (clip in clips) {
            if (only != null && clip.id !in only) continue
            if (quick || clip.deliveries.none { it.releaseFrame != null } || clip.quiet == null) continue
            val frames = indexOf(File(dir, clip.raw + ".idx"), clip)
            for (seconds in listOf(0, 8, 15, 30)) hidden += batterInFront(File(dir, clip.raw), clip, frames, seconds)
        }
        report(rows + live, cold, hidden)
    }

    /** How the live screen arms and runs the ball tracker; see the live section in [scoreboard]. */
    private class LiveMode(
        val label: String,
        /** The ball armed this long before release (the scorer's BALL). */
        val armLeadMs: Long,
        val detail: Double,
        val resetAfterCall: Boolean,
        /** Setup's Done pressed at that moment: the stumps placed by hand, nothing looked at before. */
        val placed: Boolean = false,
    )

    private class HiddenRow(val clip: String, val seconds: Int, val stateAfter: String, val steadyKept: Boolean, val shown: Boolean, val kmh: Double?)

    /*
     * A BATTER STANDING IN FRONT OF THE STUMPS. Set up on the clip's quiet stretch (replayed),
     * then the batter's stumps covered by a body-dark box for [seconds], then the delivery
     * itself. Live-like: thirty frames a second while waiting.
     */
    private fun batterInFront(raw: File, clip: Clip, frames: List<Frame>, seconds: Int): HiddenRow {
        val y = ByteArray(ClipFrames.SENSOR_W * ClipFrames.SENSOR_H)
        val u = ByteArray(ClipFrames.SENSOR_W / 2 * (ClipFrames.SENSOR_H / 2))
        val f = RandomAccessFile(raw, "r")
        fun read(fr: Frame) {
            f.seek(fr.line * (y.size + u.size).toLong())
            f.readFully(y)
            f.readFully(u)
        }
        val chain = DeliveryChain()
        // A wait between balls, marked in the truth file: both sets standing, the bowler's clear.
        val still = frames.filter { it.first in clip.quiet!! }
        val stride = maxOf(1, (still.size / ((still.last().second - still.first().second) / 1000.0) / 30.0).roundToInt())
        var ts = 0L
        val called = ArrayList<CalledDelivery>()
        var box: IntArray? = null
        fun cover() {
            val b = box ?: return
            // Upright (col, row) -> sensor (row = 719 - col, col = row): see to_bench_raw.py.
            for (row in b[1]..b[3]) for (col in b[0]..b[2]) {
                val sr = ClipFrames.SENSOR_H - 1 - col
                y[sr * ClipFrames.SENSOR_W + row] = 55
                u[(sr / 2) * (ClipFrames.SENSOR_W / 2) + row / 2] = 128.toByte()
            }
        }
        try {
            // Set up on a clear view: three seconds.
            var k = 0
            while (ts < 3_000) {
                read(still[k % still.size]); k += stride
                called += chain.frame(y, u, ts); ts += 33
            }
            val lock = chain.measuringLock
            if (lock != null) {
                val a = lock.anchor
                val span = a.span(chain.aspect).toDouble()
                val tall = span * 3.7 * chain.aspect
                fun px(v: Double, n: Int) = (v * n).toInt().coerceIn(0, n - 1)
                box = intArrayOf(
                    px(a.base.x - span * 1.3, ClipFrames.UPRIGHT_W), px(a.base.y - tall * 1.4, ClipFrames.UPRIGHT_H),
                    px(a.base.x + span * 1.3, ClipFrames.UPRIGHT_W), px(a.base.y + 0.01, ClipFrames.UPRIGHT_H),
                )
            }
            // The batter in front.
            val until = ts + seconds * 1000L
            while (ts < until) {
                read(still[k % still.size]); k += stride
                cover()
                called += chain.frame(y, u, ts); ts += 33
            }
            val stateAfter = "${chain.currentLock?.state ?: "none"}"
            val steadyKept = chain.measuringLock != null
            called.clear()
            // The delivery, at the clip's own rate; the batter has stepped to his stance.
            val start = ts
            for (fr in frames) {
                read(fr)
                called += chain.frame(y, u, start + (fr.second - frames.first().second).toLong())
            }
            chain.finish()?.let { called += it }
            val truth = clip.deliveries.first { it.releaseFrame != null }
            val release = start + (frames.first { it.first == truth.releaseFrame }.second - frames.first().second)
            val d = called.filter { it.track.last().timestampMs >= release }.maxByOrNull { (if (it.path != null) 1000 else 0) + it.track.size }
            return HiddenRow(clip.id, seconds, stateAfter, steadyKept, d?.path != null, d?.flight?.groundKmh)
        } finally {
            chain.release()
            f.close()
        }
    }

    /** When, from a cold start, the batter's stumps were confirmed and the corridor could be built. */
    private class ColdStart(val confirmedMs: Double?, val readyMs: Double?, val base: Point2?)

    private class ColdRow(val clip: String, val without: ColdStart, val with: ColdStart)

    /*
     * THE LIVE CAMERA FROM COLD. The live screen cannot run on a desk, but its stumps step is
     * the one shared here: thirty frames a second, every one checked while nothing is held.
     * From the clip's first frame, how long until the batter's stumps are confirmed, and
     * until the ball's corridor can be built — with and without [FarWicketSearch].
     */
    private fun coldStart(raw: File, frames: List<Frame>, predictFar: Boolean): ColdStart {
        val y = ByteArray(ClipFrames.SENSOR_W * ClipFrames.SENSOR_H)
        val u = ByteArray(ClipFrames.SENSOR_W / 2 * (ClipFrames.SENSOR_H / 2))
        val f = RandomAccessFile(raw, "r")
        val chain = DeliveryChain(predictFar = predictFar)
        val step = maxOf(1, (frames.size / ((frames.last().second - frames.first().second) / 1000.0) / 30.0).roundToInt())
        var confirmed: Double? = null
        var ready: Double? = null
        try {
            for (k in frames.indices step step) {
                f.seek(frames[k].line * (y.size + u.size).toLong())
                f.readFully(y)
                f.readFully(u)
                chain.warm(y, u, frames[k].second.toLong())
                val since = frames[k].second - frames.first().second
                if (confirmed == null && chain.currentLock?.state == WicketTrackState.CONFIRMED) confirmed = since
                if (ready == null && chain.readyToTrack()) ready = since
                if (ready != null) break
            }
        } finally {
            chain.release()
            f.close()
        }
        return ColdStart(confirmed, ready, chain.currentLock?.base)
    }

    /** Where both sets of stumps stand, from the whole clip: what a careful hand would place. */
    private fun settledStumps(raw: File, frames: List<Frame>): Pair<WicketAnchor, BowlersEnd?>? {
        val y = ByteArray(ClipFrames.SENSOR_W * ClipFrames.SENSOR_H)
        val u = ByteArray(ClipFrames.SENSOR_W / 2 * (ClipFrames.SENSOR_H / 2))
        val chain = DeliveryChain()
        return try {
            RandomAccessFile(raw, "r").use { f ->
                for (k in frames.indices step 4) {
                    f.seek(frames[k].line * (y.size + u.size).toLong())
                    f.readFully(y)
                    f.readFully(u)
                    chain.warm(y, u, frames[k].second.toLong())
                }
            }
            chain.measuringLock?.anchor?.let { it to chain.bowlersEnd }
        } finally {
            chain.release()
        }
    }

    /** One clip through the chain, every [step]-th frame, scored against its truth. */
    private fun run(raw: File, clip: Clip, frames: List<Frame>, step: Int, rate: String, live: LiveMode? = null): List<Row> {
        val sw = ClipFrames.SENSOR_W
        val sh = ClipFrames.SENSOR_H
        val y = ByteArray(sw * sh)
        val u = ByteArray(sw / 2 * (sh / 2))
        val frameBytes = (y.size + u.size).toLong()
        val f = RandomAccessFile(raw, "r")
        PitchGround.pitchLengthM = clip.pitchM
        val chain = DeliveryChain(
            log = if (System.getenv("BENCH_LOG") != null) { line -> println("[${clip.id} $rate] $line") } else { _ -> },
            ballDetail = live?.detail ?: 1.0,
            resetAfterCall = live?.resetAfterCall ?: true,
            ballType = clip.ball,
            focalFw = clip.focal,
            tilt = clip.tilt,
        )
        // BENCH_NEAR_DX / BENCH_NEAR_SPAN: the bowler's stumps moved (frame widths) / rescaled before the 3D fit.
        System.getenv("BENCH_NEAR_DX")?.toDouble()?.let { chain.nearShiftFw = it }
        System.getenv("BENCH_NEAR_SPAN")?.toDouble()?.let { chain.nearSpanScale = it }
        System.getenv("BENCH_FAR_SPAN")?.toDouble()?.let { chain.farSpanScale = it }
        System.getenv("BENCH_DROP_TAIL_MS")?.toLong()?.let { chain.dropTailMs = it }
        // BENCH_DEBUG: every candidate and track the ball tracker holds, frame by frame.
        if (System.getenv("BENCH_DEBUG") != null) chain.ballDebug = { line -> println("[${clip.id} $rate] ball $line") }
        // Live: the ball is armed this long before the first release; before it, stumps only.
        val armMs = live?.let { mode ->
            clip.deliveries.firstNotNullOfOrNull { it.releaseFrame }?.let { r -> frames.first { it.first == r }.second - mode.armLeadMs }
        }
        var armed = armMs == null
        fun read(at: Int, ms: Double) {
            f.seek(at * frameBytes)
            f.readFully(y)
            f.readFully(u)
            NIGHT?.apply(y, u, ms, at)
        }
        val called = ArrayList<CalledDelivery>()
        val analysed = HashSet<Int>()
        // Per analysed frame: what the detector proposed, before tracking (detector recall, JSON).
        val candidatesAt = HashMap<Int, List<Point2>>()
        val liveTrackAt = HashMap<Int, Pair<Double, Double>>()
        try {
            // Warm-up as the clip screen does: thirty a second, stumps only, until the corridor can be built.
            val warmStep = maxOf(1, (frames.size / ((frames.last().second - frames.first().second) / 1000.0) / 30.0).roundToInt())
            System.getenv("BENCH_PREWARM_S")?.toDouble()?.let { s ->
                val before = File(raw.path + ".idx").readLines().mapIndexedNotNull { line, l ->
                    val p = l.trim().split(Regex("\\s+"))
                    if (p.size < 2) null else Frame(p[0].toInt(), p[1].toDouble(), line)
                }.filter { it.first < frames.first().first && it.second >= frames.first().second - s * 1000 }
                for (k in before.indices step warmStep) {
                    read(before[k].line, before[k].second)
                    chain.warm(y, u, before[k].second.toLong())
                }
            }
            if (live?.placed != true) for (k in 0 until minOf(frames.size, WARM_UP_MAX_FRAMES * warmStep) step warmStep) {
                read(frames[k].line, frames[k].second)
                // BENCH_DUMP=<frame>: that warm-up frame as the stumps finder gets it (after any correction), PGM.
                val dumpAt = System.getenv("BENCH_DUMP")?.toIntOrNull()
                if (dumpAt == frames[k].first) File(System.getenv("BENCH_DUMP_DIR") ?: ".", "${clip.id}-f$dumpAt-raw.pgm").writeBytes("P5 ${ClipFrames.SENSOR_W} ${ClipFrames.SENSOR_H} 255\n".toByteArray() + y)
                chain.warm(y, u, frames[k].second.toLong())
                if (System.getenv("BENCH_FRAMES") != null) println("[${clip.id} warm] f${frames[k].first} defl=${chain.deflickeredFrames} near=${chain.bowlersEnd?.let { "%.4f".format(it.base.x) }} lock=${chain.currentLock?.state}")
                if (dumpAt == frames[k].first) File(System.getenv("BENCH_DUMP_DIR") ?: ".", "${clip.id}-f$dumpAt-fixed.pgm").writeBytes("P5 ${ClipFrames.SENSOR_W} ${ClipFrames.SENSOR_H} 255\n".toByteArray() + y)
                if (chain.readyToTrack()) break
            }
            for (k in frames.indices step step) {
                read(frames[k].line, frames[k].second)
                if (!armed) {
                    if (live?.placed == true) {
                        if (frames[k].second < armMs!!) continue
                        val (far, near) = settledStumps(raw, frames) ?: return emptyList()
                        chain.placeStumps(far, near)
                    } else if (frames[k].second < armMs!!) {
                        chain.warm(y, u, frames[k].second.toLong())
                        continue
                    }
                    chain.rearm()
                    armed = true
                }
                analysed += frames[k].first
                // Without a reset the flight held is called again every frame: keep one per flight.
                val ts = frames[k].second.toLong()
                for (d in chain.frame(y, u, ts)) {
                    val start = d.track.first().timestampMs
                    val same = called.indexOfFirst { it.track.first().timestampMs == start }
                    if (same < 0) called += d else if (d.track.size >= called[same].track.size) called[same] = d
                }
                candidatesAt[frames[k].first] = chain.ballCandidatesAt(ts)
                chain.ballTrack().lastOrNull()?.takeIf { it.timestampMs == ts }?.let { liveTrackAt[frames[k].first] = it.x.toDouble() to it.y.toDouble() }
                if (System.getenv("BENCH_FRAMES") != null) {
                    val l = chain.currentLock
                    val c = chain.currentCorridor
                    val t = chain.ballTrack().lastOrNull()
                    val truth = clip.balls[frames[k].first]
                    println(
                        "[${clip.id} $rate] f${frames[k].first} defl=${chain.deflickeredFrames} near=${chain.bowlersEnd?.let { "%.4f".format(it.base.x) }} lock=${l?.state}/${l?.isMeasurable} held=${l?.heldFrames} jit=${l?.let { "%.4f/%.4f sub=${it.subPixel} m=${it.method}".format(it.jitter, WicketTracker.measurableJitter(it.span)) }} steady=${chain.measuringLock?.let { "%s/%s %.4f/%.4f span=%.4f".format(it.state, it.isMeasurable, it.jitter, WicketTracker.measurableJitter(it.span), it.span) }} base=${l?.anchor?.base?.let { "%.3f,%.3f".format(it.x, it.y) }} " +
                            "corr=${c?.joinToString(",") { "%.2f".format(it) }} track=${chain.ballTrack().size} last=${t?.let { "%.3f,%.3f@%d".format(it.x, it.y, it.timestampMs) }} " +
                            "truth=${truth?.let { "%.3f,%.3f".format(it.first, it.second) }}",
                    )
                }
            }
            chain.finish()?.let { called += it }
            // Those shown, kept one to a ball as the clip screen keeps them.
            val shown = ArrayList<CalledDelivery>()
            called.filter { it.path != null }.forEach { d -> OneBall.add(shown, d) { it.track } }
            called.retainAll { it.path == null || it in shown }
        } finally {
            chain.release()
            f.close()
        }

        val msOf = frames.associate { it.first to it.second }
        fun frameOf(ms: Long): Int = frames.minByOrNull { abs(it.second - ms) }!!.first
        val used = HashSet<CalledDelivery>()
        val rows = ArrayList<Row>()
        for (truth in clip.deliveries) {
            // The window the ball is in the air: release (or the clip) to a little past the stumps.
            val startMs = truth.releaseFrame?.let { msOf[it]!! - 100 } ?: frames.first().second
            val endMs = truth.stumpsFrame?.let { msOf[it]!! + 300 } ?: (clip.cutFrame?.let { msOf[it] } ?: frames.last().second)
            val match = called.filter { d ->
                d !in used && d.track.first().timestampMs <= endMs && d.track.last().timestampMs >= startMs
            }.maxByOrNull { (if (it.flight != null) 1000 else 0) + it.track.size }
            match?.let { used += it }
            // What Auto would say to this real ball (AutoCall): "drop" here is a ball lost.
            match?.let { println("[auto] ${clip.id} ${if (AutoCall.isDelivery(it.track, it.flight, judged = true)) "keep" else "DROP"} ${AutoCall.describe(it.track, it.flight)} · ${AutoCall.describeGround(it.lock, chain.bowlersEnd, CameraIntrinsics(1.4, "bench", assumed = true), ClipFrames.UPRIGHT_W, chain.aspect)}") }

            // Ball positions: only labelled frames this rate actually analysed count.
            val labels = clip.balls.filterKeys { it in analysed }.map { (frame, p) ->
                FrameLabel.Ball(frame, msOf[frame]!!.toLong(), p.first, p.second)
            }
            val detections = match?.track?.associate { frameOf(it.timestampMs) to (it.x to it.y) }.orEmpty()
            val score = labels.takeIf { it.isNotEmpty() }?.let {
                LabelScoring.score(LabelSet(clip.id, ClipFrames.UPRIGHT_W, ClipFrames.UPRIGHT_H, it), detections, LABEL_TOLERANCE_FW)
            }

            val truthKmh = if (truth.releaseFrame != null && truth.stumpsFrame != null) {
                val sec = (msOf[truth.stumpsFrame]!! - msOf[truth.releaseFrame]!!) / 1000.0
                clip.releaseM / sec * 3.6
            } else {
                null
            }
            val tolPct = if (truth.releaseFrame != null && truth.stumpsFrame != null) {
                val frameCount = (truth.stumpsFrame - truth.releaseFrame).toDouble()
                (clip.releaseTolM / clip.releaseM + (truth.stumpsTol + RELEASE_TOL_FRAMES) / frameCount) * 100
            } else {
                null
            }
            val flight = match?.flight
            // The extra measures (detector vs tracker, precision, gaps, fragmentation).
            fun distFw(a: Pair<Double, Double>, b: Pair<Float, Float>): Double {
                val dx = a.first - b.first
                val dy = (a.second - b.second) * ClipFrames.UPRIGHT_H / ClipFrames.UPRIGHT_W
                return kotlin.math.sqrt(dx * dx + dy * dy)
            }
            val labelled = clip.balls.filterKeys { it in analysed }.toSortedMap()
            val tol = LABEL_TOLERANCE_FW.toDouble()
            val detHits = labelled.count { (f, p) -> candidatesAt[f].orEmpty().any { c -> distFw(c.x to c.y, p) <= tol } }
            val inFlight = analysed.filter { f -> val ms = msOf[f]!!; ms >= startMs && ms <= endMs }
            val falseCands = inFlight.sumOf { f ->
                val p = clip.balls[f]
                candidatesAt[f].orEmpty().count { c -> p == null || distFw(c.x to c.y, p) > tol }
            }
            val trackOnLabels = labelled.mapNotNull { (f, p) -> detections[f]?.let { d -> distFw(d.first.toDouble() to d.second.toDouble(), p) } }
            var run = 0
            var longest = 0
            for ((f, p) in labelled) {
                val ok = detections[f]?.let { d -> distFw(d.first.toDouble() to d.second.toDouble(), p) <= tol } == true
                run = if (ok) 0 else run + 1
                longest = maxOf(longest, run)
            }
            val errsPx = trackOnLabels.sorted().map { it * ClipFrames.UPRIGHT_W }
            frameLog += FrameLog(clip.id, rate, labelled.keys, analysed.sorted().map { f ->
                FrameRec(f, msOf[f]!!, clip.balls[f], candidatesAt[f].orEmpty(), liveTrackAt[f], detections[f])
            }, truth, match, if (analysed.isEmpty()) null else chain.ballNs / 1e6 / analysed.size)
            rows += Row(
                clip = clip.id,
                rate = rate,
                found = match != null,
                shown = match?.path != null,
                points = match?.track?.size ?: 0,
                recall = score?.recall,
                medianPx = score?.medianErrorFw?.let { it * ClipFrames.UPRIGHT_W },
                truthKmh = truthKmh,
                truthTolPct = tolPct,
                groundKmh = flight?.groundKmh,
                bounceErrFrames = if (truth.bounceFrame != null && flight != null) frameOf(flight.bounceMs.toLong()) - truth.bounceFrame else null,
                hitting = match?.path?.hitting,
                falseCalls = 0,
                falseShown = 0,
                bend = flight?.let { bendOf(it) } ?: "–",
                detRecall = if (labelled.isEmpty()) null else detHits.toDouble() / labelled.size,
                falseCandsPerFrame = if (inFlight.isEmpty()) null else falseCands.toDouble() / inFlight.size,
                trackPrecision = if (trackOnLabels.isEmpty()) null else trackOnLabels.count { it <= tol }.toDouble() / trackOnLabels.size,
                longestMiss = if (labelled.isEmpty()) null else longest,
                p90Px = errsPx.getOrNull(((errsPx.size - 1) * 0.9).roundToInt()),
                tracksInFlight = called.count { d -> d.track.first().timestampMs <= endMs && d.track.last().timestampMs >= startMs },
                ballMsPerFrame = if (analysed.isEmpty()) null else chain.ballNs / 1e6 / analysed.size,
            )
        }
        // Everything called that matched no delivery is a false call; only shown ones reach a player.
        val extra = called.filter { it !in used }
        if (rows.isNotEmpty()) {
            val last = rows.removeAt(rows.size - 1)
            rows += Row(
                last.clip, last.rate, last.found, last.shown, last.points, last.recall, last.medianPx, last.truthKmh,
                last.truthTolPct, last.groundKmh, last.bounceErrFrames, last.hitting,
                falseCalls = extra.size, falseShown = extra.count { it.path != null }, bend = last.bend,
                detRecall = last.detRecall, falseCandsPerFrame = last.falseCandsPerFrame, trackPrecision = last.trackPrecision,
                longestMiss = last.longestMiss, p90Px = last.p90Px, tracksInFlight = last.tracksInFlight, ballMsPerFrame = last.ballMsPerFrame,
            )
            // Calls that matched no delivery go in the frame log too, so the viewer can show them.
            frameLog.lastOrNull { it.clip == clip.id && it.rate == rate }?.falseTracks?.addAll(extra)
        }
        return rows
    }

    private fun bendOf(f: Flight3d): String {
        val parts = listOfNotNull(
            f.inAx.takeIf { it != 0.0 }?.let { "swing %+.2f m".format(f.swingM) },
            // How unsure the speed is; past QuadSpeed.MAX_SPEED_DOUBT it is not shown.
            f.speedDoubt?.let { "speed ±%.0f%%%s".format(it * 100, if (f.speedUnsure) " HIDDEN" else "") },
            f.turnDeg.takeIf { f.turnFitted }?.let { "turn %+.1f°".format(it) },
        )
        return if (parts.isEmpty()) "–" else parts.joinToString(", ")
    }

    private fun report(rows: List<Row>, cold: List<ColdRow> = emptyList(), hidden: List<HiddenRow> = emptyList()) {
        val sb = StringBuilder()
        sb.appendLine("# Tracking scoreboard")
        sb.appendLine()
        if (System.getenv("BENCH_OLD_NIGHT") != null) sb.appendLine("**Tracker night handling OFF** (`BENCH_OLD_NIGHT`): the old behaviour.").appendLine()
        System.getenv("BENCH_NIGHT")?.let { sb.appendLine("**NIGHT SIMULATED** (`BENCH_NIGHT=$it`): daylight clips with floodlight flicker, lower light and sensor noise added.").appendLine() }
        sb.appendLine("Truth: `src/test/resources/vision-bench/truth.txt`, checked by eye. Speed truth is the average release-to-stumps speed (18.5 m), compared with the fit's average (`groundKmh`).")
        sb.appendLine()
        sb.appendLine("| clip | rate | found | shown | pts | ball recall | median err px | truth km/h | fit km/h | err % | bounce err fr | hitting | false calls (shown) | bend |")
        sb.appendLine("|---|---|---|---|---|---|---|---|---|---|---|---|---|---|")
        fun d(v: Double?, p: Int = 1) = v?.let { "%.${p}f".format(it) } ?: "–"
        for (r in rows) {
            val truth = r.truthKmh?.let { "%.1f ±%.0f%%".format(it, r.truthTolPct) } ?: "–"
            val err = r.speedErrPct?.let { "%+.1f".format(it) + if (abs(it) > (r.truthTolPct ?: 0.0)) " ✗" else "" } ?: "–"
            sb.appendLine(
                "| ${r.clip} | ${r.rate} | ${if (r.found) "yes" else "**no**"} | ${if (r.shown) "yes" else "**no**"} | ${r.points} | " +
                    "${r.recall?.let { "%.0f%%".format(it * 100) } ?: "–"} | ${d(r.medianPx)} | $truth | ${d(r.groundKmh)} | $err | " +
                    "${r.bounceErrFrames?.let { "%+d".format(it) } ?: "–"} | ${r.hitting ?: "–"} | ${r.falseCalls} (${r.falseShown}) | ${r.bend} |",
            )
        }
        sb.appendLine()
        sb.appendLine("## By rate")
        sb.appendLine()
        sb.appendLine("| rate | deliveries shown | ball recall (mean) | median err px | median abs speed err % | false calls shown |")
        sb.appendLine("|---|---|---|---|---|---|")
        for ((rate, rs) in rows.groupBy { r -> if ("live" in r.rate) "30 live" else r.rate.split(' ').first().toInt().let { f -> if (f > 90) "120" else if (f > 45) "60" else "30" } }) {
            val recalls = rs.mapNotNull { it.recall }
            val px = rs.mapNotNull { it.medianPx }.sorted()
            val speed = rs.mapNotNull { it.speedErrPct?.let(::abs) }.sorted()
            sb.appendLine(
                "| ~$rate fps | ${rs.count { it.shown }}/${rs.size} | ${if (recalls.isEmpty()) "–" else "%.0f%%".format(recalls.average() * 100)} | " +
                    "${px.getOrNull(px.size / 2)?.let { "%.1f".format(it) } ?: "–"} | ${speed.getOrNull(speed.size / 2)?.let { "%.1f".format(it) } ?: "–"} | ${rs.sumOf { it.falseShown }} |",
            )
        }
        if (cold.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("## Live camera from cold (30 fps, stumps only)")
            sb.appendLine()
            sb.appendLine("Seconds from the clip's first frame. \"–\" = not within the clip. Corridor = the ball can be searched for.")
            sb.appendLine()
            sb.appendLine("| clip | confirmed, no prediction | corridor, no prediction | confirmed, predicted | corridor, predicted | held at |")
            sb.appendLine("|---|---|---|---|---|---|")
            fun t(v: Double?) = v?.let { "%.2f".format(it / 1000) } ?: "–"
            for (c in cold) {
                sb.appendLine("| ${c.clip} | ${t(c.without.confirmedMs)} | ${t(c.without.readyMs)} | ${t(c.with.confirmedMs)} | ${t(c.with.readyMs)} | ${c.with.base?.let { "%.3f,%.3f".format(it.x, it.y) } ?: "–"} |")
            }
        }
        if (hidden.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("## Batter in front of the stumps")
            sb.appendLine()
            sb.appendLine("Set up on a clear view, stumps covered for N seconds, then the delivery.")
            sb.appendLine()
            sb.appendLine("| clip | covered s | lock after | stumps kept for measuring | delivery shown | fit km/h |")
            sb.appendLine("|---|---|---|---|---|---|")
            for (h in hidden) {
                sb.appendLine("| ${h.clip} | ${h.seconds} | ${h.stateAfter} | ${if (h.steadyKept) "yes" else "**no**"} | ${if (h.shown) "yes" else "**no**"} | ${h.kmh?.let { "%.1f".format(it) } ?: "–"} |")
            }
        }
        sb.appendLine()
        sb.appendLine("## Detector vs tracker")
        sb.appendLine()
        sb.appendLine("Detector recall = a candidate on the ball before tracking (what a better tracker could at best keep). " +
            "Track recall/precision = the delivery's final track on labelled frames. Tolerance %.1f px at 720 wide.".format(LABEL_TOLERANCE_FW * ClipFrames.UPRIGHT_W))
        sb.appendLine()
        sb.appendLine("| clip | rate | detector recall | false cands / frame | track recall | track precision | longest miss (frames) | median / p90 px | tracks in flight | ball ms/frame (JVM) |")
        sb.appendLine("|---|---|---|---|---|---|---|---|---|---|")
        fun pc(v: Double?) = v?.let { "%.0f%%".format(it * 100) } ?: "–"
        for (r in rows) {
            sb.appendLine(
                "| ${r.clip} | ${r.rate} | ${pc(r.detRecall)} | ${d(r.falseCandsPerFrame, 2)} | ${pc(r.recall)} | ${pc(r.trackPrecision)} | " +
                    "${r.longestMiss ?: "–"} | ${d(r.medianPx)} / ${d(r.p90Px)} | ${r.tracksInFlight} | ${d(r.ballMsPerFrame, 2)} |",
            )
        }
        val out = File("build/reports/vision-bench").apply { mkdirs() }
        File(out, "scoreboard.md").writeText(sb.toString())
        writeFrameLog(File(out, "frames.json"))
        println(sb)
    }

    /**
     * Every analysed frame of every run, for `scripts/vision-bench/viewer.html`: truth, the
     * detector's candidates, the live track head and the final delivery track, plus each call.
     * Hand-written JSON: org.json is an empty stub in JVM unit tests.
     */
    private fun writeFrameLog(file: File) {
        fun n(v: Double?) = v?.let { if (it.isFinite()) "%.5f".format(java.util.Locale.ROOT, it) else "null" } ?: "null"
        fun xy(p: Pair<Number, Number>?) = p?.let { "[${n(it.first.toDouble())},${n(it.second.toDouble())}]" } ?: "null"
        fun str(v: String) = "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        fun call(d: CalledDelivery, frameOf: (Long) -> Int): String {
            val f = d.flight
            return "{\"points\":[" + d.track.joinToString(",") { "[${frameOf(it.timestampMs)},${n(it.x.toDouble())},${n(it.y.toDouble())}]" } + "]," +
                "\"shown\":${d.path != null},\"hitting\":${d.path?.hitting},\"groundKmh\":${n(f?.groundKmh)}," +
                "\"bounceFrame\":${f?.let { frameOf(it.bounceMs.toLong()) }}}"
        }
        val sb = StringBuilder("[")
        frameLog.forEachIndexed { i, log ->
            if (i > 0) sb.append(",\n")
            fun frameOf(ms: Long): Int = log.frames.minByOrNull { abs(it.ms - ms) }?.frame ?: -1
            sb.append("{\"clip\":${str(log.clip)},\"rate\":${str(log.rate)},")
            sb.append("\"truth\":{\"release\":${log.truth.releaseFrame},\"stumps\":${log.truth.stumpsFrame},\"bounce\":${log.truth.bounceFrame}},")
            sb.append("\"labelled\":${log.labelled.size},\"ballMsPerFrame\":${n(log.ballMsPerFrame)},")
            sb.append("\"match\":${log.match?.let { call(it, ::frameOf) }},")
            sb.append("\"falseCalls\":[" + log.falseTracks.joinToString(",") { call(it, ::frameOf) } + "],")
            sb.append("\"frames\":[")
            log.frames.forEachIndexed { k, r ->
                if (k > 0) sb.append(',')
                sb.append("{\"f\":${r.frame},\"ms\":${n(r.ms)},\"truth\":${xy(r.truth)},\"cands\":[")
                sb.append(r.candidates.joinToString(",") { "[${n(it.x)},${n(it.y)}]" })
                sb.append("],\"live\":${xy(r.live)},\"track\":${xy(r.track)}}")
            }
            sb.append("]}")
        }
        sb.append("]\n")
        file.writeText(sb.toString())
        println("frame log: ${file.absolutePath}")
    }

    /** A frame of the clip: its index in the video, its time, and its place in the raw file. */
    private data class Frame(val first: Int, val second: Double, val line: Int)

    /**
     * The clip's frames as (frame index, ms), in file order. The index file holds the frame
     * and, for clips converted with their own times, the presentation time; otherwise the
     * time is the frame over the clip's stated rate. Limited to the clip's from..to.
     */
    private fun indexOf(idx: File, clip: Clip): List<Frame> {
        val all = idx.readLines().filter { it.isNotBlank() }.map { line ->
            val parts = line.trim().split(Regex("\\s+"))
            val frame = parts[0].toInt()
            frame to (parts.getOrNull(1)?.toDouble() ?: (frame * 1000.0 / (clip.fps ?: error("${clip.id}: no times and no fps"))))
        }
        // Positions in the raw file are by line, so keep every line's place and filter after.
        val list = all.withIndex().filter { (_, p) -> p.first in clip.from..clip.to }.map { (k, p) -> Frame(p.first, p.second, k) }
        check(list.isNotEmpty()) { "${clip.id}: no frames in ${clip.from}..${clip.to}" }
        return list
    }

    private fun readTruth(): List<Clip> {
        val text = javaClass.classLoader!!.getResource("vision-bench/truth.txt")!!.readText()
        val clips = ArrayList<Clip>()
        var head: Map<String, String>? = null
        var id = ""
        val deliveries = ArrayList<TruthDelivery>()
        val balls = HashMap<Int, Pair<Float, Float>>()
        var cut: Int? = null
        var quiet: IntRange? = null
        fun flush() {
            val h = head ?: return
            clips += Clip(
                id, h.getValue("raw"), h["from"]?.toInt() ?: 0, h["to"]?.toInt() ?: Int.MAX_VALUE, h["fps"]?.toDouble(),
                deliveries.toList(), cut, balls.toMap(), quiet,
                BallDrag.fromServer(h["ball"]),
                h["releaseM"]?.toDouble() ?: RELEASE_TO_STUMPS_M,
                h["releaseTolM"]?.toDouble() ?: RELEASE_TO_STUMPS_TOL_M,
                h["pitchM"]?.toDouble() ?: PitchGeometry.STUMPS_TO_STUMPS_M,
                h["focal"]?.toDouble(),
                h["tilt"]?.split(',')?.let { (p, r) -> DeviceTilt.Reading(Math.toRadians(p.toDouble()), Math.toRadians(r.toDouble())) },
            )
            deliveries.clear(); balls.clear(); cut = null; quiet = null
        }
        fun keys(words: List<String>) = words.filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
        for (line in text.lines()) {
            val words = line.trim().split(Regex("\\s+"))
            when (words.first()) {
                "clip" -> { flush(); id = words[1]; head = keys(words.drop(2).takeWhile { !it.startsWith("source=") }) }
                "delivery" -> {
                    val k = keys(words)
                    deliveries += TruthDelivery(
                        k["release"]?.toInt(), k["stumps"]?.toInt(), k["stumpsTol"]?.toInt() ?: 0,
                        k["bounce"]?.toInt(), k["bounceTol"]?.toInt() ?: 0,
                    )
                }
                "ball" -> balls[words[1].toInt()] = words[2].toFloat() to words[3].toFloat()
                "cut" -> cut = words[1].toInt()
                "quiet" -> quiet = words[1].toInt()..words[2].toInt()
            }
        }
        flush()
        return clips
    }

    /**
     * NIGHT, SIMULATED (`BENCH_NIGHT=level=0.6,flicker=0.5,noise=5,readout=20`). No night clip is
     * labelled yet, so the daylight clips are turned into what a phone sees under floodlights:
     *  - level: the picture's brightness kept by gain (1 = as filmed),
     *  - flicker: depth of the 100 Hz pulse of lights on 50 Hz mains (0..1), caught by a fast
     *    shutter row by row as the sensor reads out top to bottom over `readout` ms — rolling
     *    bands, which in a portrait picture run as vertical stripes,
     *  - noise: grey levels (sigma) of sensor noise from the raised gain.
     * Motion blur from a longer shutter is NOT simulated. A stand-in until real night clips are
     * labelled, never a replacement for them.
     */
    private class Night(val level: Double, val flicker: Double, val noise: Double, val readoutMs: Double) {
        private val rowGain = DoubleArray(ClipFrames.SENSOR_H)
        fun apply(y: ByteArray, u: ByteArray, ms: Double, seed: Int) {
            val w = ClipFrames.SENSOR_W
            val h = ClipFrames.SENSOR_H
            for (r in 0 until h) {
                val t = ms / 1000.0 + r * readoutMs / 1000.0 / h
                rowGain[r] = level * (1 - flicker * (0.5 + 0.5 * kotlin.math.cos(2 * Math.PI * 100 * t)))
            }
            val rnd = java.util.Random(seed * 7919L + 17)
            for (r in 0 until h) {
                val g = rowGain[r]
                val base = r * w
                for (c in 0 until w) {
                    val v = (y[base + c].toInt() and 0xff) * g + (if (noise > 0) rnd.nextGaussian() * noise else 0.0)
                    y[base + c] = v.roundToInt().coerceIn(0, 255).toByte()
                }
            }
            // The half-size chroma plane: the same bands, scaling colour around grey.
            val uw = w / 2
            for (r in 0 until h / 2) {
                val g = rowGain[(r * 2).coerceAtMost(h - 1)]
                for (c in 0 until uw) {
                    val k = r * uw + c
                    val v = 128 + ((u[k].toInt() and 0xff) - 128) * g
                    u[k] = v.roundToInt().coerceIn(0, 255).toByte()
                }
            }
        }

        companion object {
            fun fromEnv(): Night? {
                val spec = System.getenv("BENCH_NIGHT") ?: return null
                val k = spec.split(',').filter { '=' in it }.associate { it.substringBefore('=').trim() to it.substringAfter('=').trim().toDouble() }
                return Night(k["level"] ?: 0.6, k["flicker"] ?: 0.5, k["noise"] ?: 5.0, k["readout"] ?: 20.0)
            }
        }
    }

    private companion object {
        val NIGHT = Night.fromEnv()
        val LIVE_MODES = listOf(
            LiveMode("live: armed 2 s before", 2_000, 1.5, false),
            LiveMode("live: armed 0.5 s before", 500, 1.5, false),
            LiveMode("live: armed 2 s, detail 1", 2_000, 1.0, false),
            LiveMode("live: armed 2 s, reset after call", 2_000, 1.5, true),
            // The testers' first ball after READY (2026-12-24): stumps placed, bowled at once.
            LiveMode("live: placed, ball at once", 100, 1.5, false, placed = true),
            LiveMode("live: placed 1 s before", 1_000, 1.5, false, placed = true),
        )
        const val WARM_UP_MAX_FRAMES = 150
        /** Release to the batter's stumps: the pitch less the bowler's stride past the crease. */
        const val RELEASE_TO_STUMPS_M = 18.5
        const val RELEASE_TO_STUMPS_TOL_M = 0.5
        /** The release frame is judged to within a frame. */
        const val RELEASE_TOL_FRAMES = 1
        /**
         * A sighting within this of the labelled centre is the ball. Tighter than the
         * label tool's default: these labels are verified centres on 4K frames, and a 4K
         * ball is 10-20 px across at 720 wide.
         */
        const val LABEL_TOLERANCE_FW = 0.012f
    }
}

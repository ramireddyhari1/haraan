package com.haraan.app.vision

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Which way the phone is pointing, from gravity — the one thing the stumps could not tell.
 *
 * WHY. From the wicket alone, the camera's tilt and its height are tangled: a phone held
 * high and looking steeply down sees the stumps' feet exactly where a lower phone looking
 * less steeply does. [PitchGround] used to cut the knot by ASSUMING a height (1.4 m), and
 * every metre of the 3D flight scaled with that guess — on a real backyard throw the bounce
 * moved half a metre between 0.8 m and 1.6 m. Gravity unties it: the accelerometer gives the
 * tilt and roll outright, and with those known the stumps' span fixes the height.
 *
 * Every phone has the sensor, so this costs nothing on a budget handset.
 *
 * CONVENTION. The upright analysis frame is the device's natural portrait: picture-right is
 * the device's +x, picture-down its -y, and the lens looks along -z. The sensor reports the
 * reaction to gravity, i.e. a vector pointing UP. So, in [PitchGround]'s terms:
 *
 *   sin(tilt down) = gz / |g|,   roll = atan2(gx, gy).
 *
 * Fed from the camera screen's sensor listener; read wherever the ground is solved. Only a
 * STEADY reading is ever handed out: a phone being carried to its stand reads nothing useful.
 */
object DeviceTilt {

    /** The phone's attitude: [pitchRad] down from level (positive = looking down), [rollRad]. */
    data class Reading(val pitchRad: Double, val rollRad: Double)

    private val lock = Any()
    private var sx = 0.0
    private var sy = 0.0
    private var sz = 0.0
    private var wobble = Double.MAX_VALUE
    private var lastMs = 0L
    private var samples = 0

    /** One gravity (or accelerometer) sample, device axes, m/s². */
    fun onGravity(gx: Float, gy: Float, gz: Float, nowMs: Long) = synchronized(lock) {
        if (samples == 0 || nowMs - lastMs > STALE_MS) {
            sx = gx.toDouble(); sy = gy.toDouble(); sz = gz.toDouble()
            wobble = Double.MAX_VALUE
            samples = 0
        }
        val dev = sqrt((gx - sx) * (gx - sx) + (gy - sy) * (gy - sy) + (gz - sz) * (gz - sz))
        sx += (gx - sx) * SMOOTH
        sy += (gy - sy) * SMOOTH
        sz += (gz - sz) * SMOOTH
        wobble = if (wobble == Double.MAX_VALUE) dev else wobble + (dev - wobble) * SMOOTH
        lastMs = nowMs
        samples++
        settleGround(nowMs)
    }

    /** Forget everything — the screen closed, the next reading starts fresh. */
    fun clear() = synchronized(lock) { samples = 0; wobble = Double.MAX_VALUE; lastSteady = null; ground = null; restartSettling() }

    /** The attitude, or null unless the phone has been still and upright long enough to trust. */
    fun steady(nowMs: Long = System.currentTimeMillis()): Reading? = synchronized(lock) {
        if (samples < MIN_SAMPLES || nowMs - lastMs > STALE_MS || wobble > MAX_WOBBLE) return null
        reading(sx, sy, sz)?.also {
            lastSteady = it
            lastSteadyMs = nowMs
        }
    }

    /**
     * THE LAST STEADY ATTITUDE, HELD THROUGH A MOMENT'S SHAKE.
     *
     * [steady] goes null the instant the wobble crosses its limit — a tap on the screen, a
     * gust on the stand — and the ground then fell back from gravity to the assumed camera
     * height and back again, so every band on the pitch jumped a metre and returned. The last
     * steady reading is kept while the phone still points within [HOLD_DEG] of
     * where it did; a phone that has really been turned is let go at once.
     */
    fun held(nowMs: Long = System.currentTimeMillis()): Reading? {
        steady(nowMs)?.let { return it }
        return synchronized(lock) {
            if (samples < MIN_SAMPLES || nowMs - lastMs > STALE_MS) return@synchronized null
            val now = reading(sx, sy, sz) ?: return@synchronized null
            /*
             * NO CLOCK ON IT (field test 2026-12-03). The hold used to run out after 8 s, and a
             * phone on a light stand with people walking past never read "steady" again — the
             * ground fell back to the stumps' look, the creases jumped half a metre and floated
             * over the tin, then came back. Held for as long as the phone points the same way.
             */
            val h = lastSteady
            if (h != null) {
                val off = Math.toDegrees(maxOf(abs(now.pitchRad - h.pitchRad), abs(now.rollRad - h.rollRad)))
                if (off <= HOLD_DEG) return@synchronized h
            }
            // In a hand: the smoothed gravity is still the tilt to a degree or so, far closer
            // than what the stumps' few pixels give. Only real shaking is refused.
            if (wobble <= LOOSE_WOBBLE) now else null
        }
    }

    /*
     * THE GROUND'S OWN TILT, FIXED WHILE THE PHONE STANDS STILL.
     *
     * [held] follows the sensor, and the sensor is never quite still: on a tripod it wandered by
     * a tenth or two of a degree, and by three when Record was tapped. The ground is solved from
     * it, and the bowler's end is close to the lens, so the drawn pitch grew and shrank by up to
     * 12 % with nobody touching the stand (turf, 2026-12-25). So the ground uses ONE reading,
     * averaged over a second of stillness, until the phone has really been turned.
     */
    private var ground: Reading? = null
    private var settleFromMs = 0L
    private var sumPitch = 0.0
    private var sumRoll = 0.0
    private var settled = 0

    private fun restartSettling() {
        settleFromMs = 0L; sumPitch = 0.0; sumRoll = 0.0; settled = 0
    }

    private fun settleGround(nowMs: Long) {
        val now = if (samples >= MIN_SAMPLES && wobble <= MAX_WOBBLE) reading(sx, sy, sz) else null
        val g = ground
        if (now == null || (g != null && offDeg(now, g) <= GROUND_TURNED_DEG)) return restartSettling()
        // Still moving: an average across the move is nowhere the phone ever pointed.
        if (settled > 0 && offDeg(now, Reading(sumPitch / settled, sumRoll / settled)) > GROUND_TURNED_DEG / 2) restartSettling()
        if (settled == 0) settleFromMs = nowMs
        sumPitch += now.pitchRad
        sumRoll += now.rollRad
        settled++
        if (nowMs - settleFromMs >= GROUND_SETTLE_MS) {
            ground = Reading(sumPitch / settled, sumRoll / settled)
            restartSettling()
        }
    }

    /** The stumps were just placed: read the tilt afresh, the finger off the screen. */
    fun remeasureGround() = synchronized(lock) { ground = null; restartSettling() }

    /** The attitude to solve the ground with; see [ground]. A phone in a hand reads as [held]. */
    fun forGround(nowMs: Long = System.currentTimeMillis()): Reading? {
        val h = held(nowMs)
        return synchronized(lock) {
            val g = ground
            if (g != null && nowMs - lastMs <= STALE_MS && (h == null || offDeg(h, g) <= HOLD_DEG)) g else h
        }
    }

    private fun offDeg(a: Reading, b: Reading) =
        Math.toDegrees(maxOf(abs(a.pitchRad - b.pitchRad), abs(a.rollRad - b.rollRad)))

    /** The smoothed attitude right now, steady or not, and the shake (m/s²): debug readout only. */
    fun debugNow(): Pair<Reading?, Double>? = synchronized(lock) {
        if (samples == 0) null else reading(sx, sy, sz) to wobble
    }

    private var lastSteady: Reading? = null
    private var lastSteadyMs = 0L

    /** The attitude a gravity vector means, or null when the phone is not near upright. */
    fun reading(gx: Double, gy: Double, gz: Double): Reading? {
        val g = sqrt(gx * gx + gy * gy + gz * gz)
        if (abs(g - EARTH_G) > 2.0) return null
        val inPlane = hypot(gx, gy)
        // Lying flat or pointing at the sky: no pitch is being filmed.
        if (inPlane < 0.5 * g) return null
        return Reading(pitchRad = atan2(gz, inPlane), rollRad = atan2(gx, gy))
    }

    private const val EARTH_G = 9.81
    private const val SMOOTH = 0.1
    /** m/s² of shake, averaged. A phone on a stand reads ~0.01; in a hand, 0.1 and up. */
    private const val MAX_WOBBLE = 0.06
    private const val MIN_SAMPLES = 15
    private const val STALE_MS = 1_500L
    /** m/s² of shake under which the smoothed reading is still used when not steady: a hand, not a walk. */
    private const val LOOSE_WOBBLE = 0.6
    private const val HOLD_DEG = 1.5
    /** Turned further than this, and staying there, the ground's tilt is read again. */
    private const val GROUND_TURNED_DEG = 0.4
    private const val GROUND_SETTLE_MS = 1_000L
}

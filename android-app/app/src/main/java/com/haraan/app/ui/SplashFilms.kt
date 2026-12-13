package com.haraan.app.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.haraan.app.camera.drawCricketBall
import com.haraan.app.ui.components.MARK_H
import com.haraan.app.ui.theme.HaraanColors
import com.haraan.app.ui.components.MARK_W
import com.haraan.app.ui.components.MARK_X0
import com.haraan.app.ui.components.MARK_Y0
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin

/**
 * The Events and Pulse launch films — siblings of the ActionBoard ball film in
 * `BrandSplash.kt`, on the same clock and in the same grammar: lights down, one hero
 * lit, then a rush at the lens that dissolves into the app.
 *
 *  - Events · "the print": a ticket is security-printed in front of you, navy and blue ink on white. On white stock,
 *    a guilloche rosette is engraved on a turning lathe — fine line bands traced lap
 *    by lap, the way banknotes and real tickets are printed — with a microtext ring
 *    (HARAAN · LIVE EVENTS · ADMIT ONE) running round it. The blue H seal is stamped into
 *    the centre, a dater's wheels roll to today's date underneath, and the seal rushes
 *    the lens. Replaced (12-14) a gold-foil ticket that flipped in on a stage with
 *    glitter and a glint: it read as fake / AI-made.
 *  - Pulse · "turf": the floodlight towers bank on one by one over a night pitch; the
 *    camera cranes in over the mowing stripes, the halfway line and centre circle chalk
 *    themselves in, the H is painted on the centre spot and sends out green pulse rings,
 *    then the camera dives into the centre circle.
 *
 * Same rule as the ball: light and line do the work, one hero only. No stickers, no clip
 * art, no foil shine, no sparkles.
 */

private val Flood = Color(0xFFEAF2FF)

/** Floodlight / stage-light switch-on: two quick blinks, then holds. [p] is 0..1 over the warm-up. */
private fun flicker(p: Float): Float = when {
  p <= 0f -> 0f
  p < 0.18f -> 0.8f
  p < 0.30f -> 0.15f
  p < 0.42f -> 1f
  p < 0.50f -> 0.35f
  else -> 1f
}

private fun DrawScope.vignette(night: Color, dim: Float, rush: Float) {
  val w = size.width; val h = size.height
  drawRect(
    Brush.radialGradient(
      listOf(Color.Transparent, Color.Transparent, night.copy(alpha = 0.78f)),
      center = Offset(w / 2f, h * 0.45f), radius = hypot(w, h) * 0.62f
    ),
    alpha = dim * (1f - rush)
  )
}

// ═════════════════════════════════════════════════════════════════════════════
//  EVENTS · the print
// ═════════════════════════════════════════════════════════════════════════════

/** The rosette's centre, as a fraction of the screen height. */
internal const val TICKET_Y = 0.40f

// Printed on white stock: navy ink and Events blue, like a real ticket.
private val Stock = Color.White
internal val PrintInk = Color(0xFF0B1B3F)
private val Engrave = HaraanColors.EventsBlue
private val Seal = HaraanColors.EventsBlue

/** The seal's radius, as a fraction of the rosette radius. */
private const val SEAL = 0.27f

/**
 * One engraved band: a closed wave ring traced lap after lap. The wave count is
 * `n + 1/laps`, so every lap lands a little out of phase with the last and the laps
 * weave into the banknote mesh; after `laps` turns it closes exactly.
 */
private class Band(
  val path: Path, val length: Float, val color: Color, val width: Float,
  val start: Float, val end: Float,
) {
  val measure = PathMeasure().also { it.setPath(path, false) }
  val part = Path()
}

private class Engraving(val radius: Float, val density: Float, val bands: List<Band>, val micro: android.graphics.Path)

private var engraving: Engraving? = null

private fun waveRing(
  r0: Float, a: Float, n: Int, laps: Int, b: Float = 0f, m: Int = 0, perWave: Int = 10,
): Path {
  val q = n + 1f / laps
  val q2 = m + 1f / laps
  val steps = laps * n * perWave
  val turns = 2f * PI.toFloat() * laps
  return Path().apply {
    for (i in 0..steps) {
      val th = turns * i / steps
      val r = r0 + a * sin(q * th) + b * sin(q2 * th)
      val x = r * cos(th); val y = r * sin(th)
      if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
  }
}

private fun engravingFor(radius: Float, d: Float): Engraving {
  engraving?.let { if (it.radius == radius && it.density == d) return it }
  val R = radius
  val hair = max(1f, 0.55f * d)
  fun band(p: Path, c: Color, w: Float, s: Float, e: Float): Band {
    val len = PathMeasure().apply { setPath(p, false) }.length
    return Band(p, len, c, w, s, e)
  }
  val bands = listOf(
    // Outer border: a tight braid.
    band(waveRing(0.935f * R, 0.040f * R, 40, 9, perWave = 8), PrintInk.copy(alpha = 0.45f), hair, 240f, 820f),
    // The rosette: big petals with a slow second wave through them.
    band(waveRing(0.60f * R, 0.15f * R, 10, 18, perWave = 14), Engrave.copy(alpha = 0.55f), hair, 300f, 940f),
    // Inner lace.
    band(waveRing(0.425f * R, 0.06f * R, 16, 7, perWave = 12), PrintInk.copy(alpha = 0.32f), hair, 400f, 990f),
    // The seal's engraved collar.
    band(waveRing((SEAL + 0.045f) * R, 0.022f * R, 44, 6, perWave = 8), Engrave.copy(alpha = 0.75f), hair, 500f, 1010f),
  )
  val micro = android.graphics.Path().apply {
    addCircle(0f, 0f, 0.835f * R, android.graphics.Path.Direction.CW)
  }
  return Engraving(radius, d, bands, micro).also { engraving = it }
}

/** Today, for the dater: dd · MM · yy. */
private val dater: String by lazy {
  val c = java.util.Calendar.getInstance()
  "%02d·%02d·%02d".format(c.get(java.util.Calendar.DAY_OF_MONTH), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.YEAR) % 100)
}

internal fun DrawScope.drawTicketFilm(
  t: Float,
  pieces: List<Path>,
  face: android.graphics.Typeface?,
  paint: android.graphics.Paint,
) {
  val d = density
  val w = size.width; val h = size.height
  val rest = Offset(w / 2f, h * TICKET_Y)
  val R = minOf(w * 0.40f, 150f * d)
  val eng = engravingFor(R, d)

  // ── 1 · lights down to printer's ink ───────────────────────────────────────
  drawRect(SplashBase)
  val dim = easeInOutCubic(seg(t, 0f, T_DIM))
  drawRect(Stock, alpha = dim)

  val rush = seg(t, T_RUSH, T_COVERED)
  val out = 1f - rush

  // The plate area takes a faint tint as the press warms — no lamp, no glow.
  val tint = easeInOutCubic(seg(t, T_DIM - 60f, T_DIM + 420f)) * out
  if (tint > 0f) {
    drawCircle(
      Brush.radialGradient(listOf(Engrave.copy(alpha = 0.06f * tint), Color.Transparent), center = rest, radius = R * 1.5f),
      radius = R * 1.5f, center = rest
    )
  }

  // ── 2 · the lathe: the rosette is engraved, lap by lap ─────────────────────
  val turn = easeOutCubic(seg(t, T_BALL_IN, T_LAND))
  val spin = -16f * (1f - turn)
  // The seal is stamped at T_STAMP; the whole plate gives under the press.
  val stampP = seg(t, T_STAMP - 110f, T_STAMP)
  val press = sin(seg(t, T_STAMP, T_STAMP + 220f) * PI.toFloat())

  var centre = rest
  var sc = 1f - 0.012f * press
  if (rush > 0f) {
    val er = easeInCubic(rush)
    val cover = hypot(w, h) / 2f * 1.12f / (SEAL * R)
    sc = exp(ln(cover) * er)
    centre = Offset(rest.x, rest.y + (h / 2f - rest.y) * er)
  }
  val lineFade = 1f - easeOutCubic(seg(t, T_RUSH, T_RUSH + 200f))

  withTransform({
    translate(centre.x, centre.y)
    scale(sc, sc, Offset.Zero)
  }) {
    rotate(spin, Offset.Zero) {
      if (lineFade > 0f) {
        for (b in eng.bands) {
          val p = easeInOutCubic(seg(t, b.start, b.end))
          if (p <= 0f) continue
          val stroke = Stroke(width = b.width / sc, cap = StrokeCap.Round)
          if (p >= 1f) {
            drawPath(b.path, b.color, alpha = lineFade, style = stroke)
          } else {
            b.part.reset()
            b.measure.getSegment(0f, b.length * p, b.part, true)
            drawPath(b.part, b.color, alpha = lineFade, style = stroke)
          }
        }

        // Microtext ring between two hairlines, printed round as the lathe turns.
        val ringP = easeInOutCubic(seg(t, 560f, 1040f))
        if (ringP > 0f) {
          val hair = Stroke(width = max(1f, 0.6f * d) / sc)
          for (rr in floatArrayOf(0.795f, 0.885f)) {
            drawArc(
              PrintInk.copy(alpha = 0.55f * lineFade), -90f, 360f * ringP, false,
              topLeft = Offset(-rr * R, -rr * R), size = Size(rr * 2f * R, rr * 2f * R), style = hair
            )
          }
          // Reveal round the ring with a wedge; a full turn needs no clip (and an arc of
          // exactly 360° collapses to nothing).
          val wedge = Path().apply {
            if (ringP >= 1f) addOval(Rect(Offset.Zero, R * 1.2f))
            else {
              moveTo(0f, 0f)
              arcTo(Rect(Offset.Zero, R * 1.2f), -90f, 360f * ringP, false)
              close()
            }
          }
          clipPath(wedge) {
            drawContext.canvas.nativeCanvas.apply {
              paint.typeface = face
              paint.textAlign = android.graphics.Paint.Align.LEFT
              paint.textSize = R * 0.050f
              paint.letterSpacing = 0.16f
              paint.color = PrintInk.copy(alpha = 0.75f * lineFade).toArgb()
              val unit = "HARAAN  ·  LIVE EVENTS  ·  ADMIT ONE  ·  "
              val circ = (2f * PI.toFloat() * 0.835f * R)
              val reps = max(1, (circ / paint.measureText(unit)).toInt())
              val text = unit.repeat(reps)
              // Spread the repeats evenly round the whole ring.
              val spare = circ - paint.measureText(text)
              paint.letterSpacing = 0.16f + spare / text.length / paint.textSize
              save()
              rotate(-90f)
              drawTextOnPath(text, eng.micro, 0f, paint.textSize * 0.36f, paint)
              restore()
            }
          }
        }
      }
    }

    // ── 3 · the seal is stamped into the centre ──────────────────────────────
    if (stampP > 0f) {
      val sealR = SEAL * R
      val drop = 1f + 0.16f * (1f - easeOutCubic(stampP))   // comes down onto the plate
      scale(drop, drop, Offset.Zero) {
        // The impression: a soft dark ring where the die bites the paper.
        drawCircle(
          Brush.radialGradient(
            listOf(PrintInk.copy(alpha = 0.16f * stampP * lineFade), Color.Transparent),
            center = Offset.Zero, radius = sealR * 1.22f
          ),
          radius = sealR * 1.22f, center = Offset.Zero
        )
        drawCircle(Seal, sealR, Offset.Zero, alpha = stampP)
        // Engraved rule inside the seal's edge.
        drawCircle(
          Color.White.copy(alpha = 0.55f * stampP * lineFade), sealR * 0.88f, Offset.Zero,
          style = Stroke(width = max(1f, 0.6f * d) / (sc * drop))
        )
        val k = sealR * 1.02f / MARK_H
        withTransform({
          scale(k, k, Offset.Zero)
          translate(-(MARK_X0 + MARK_W / 2f), -(MARK_Y0 + MARK_H / 2f))
        }) {
          for (piece in pieces) drawPath(piece, Color.White, alpha = stampP * lineFade)
        }
      }
    }
  }

  // ── the dater: wheels roll to today's date under the plate ─────────────────
  val daterIn = seg(t, T_STAMP - 40f, T_STAMP + 120f) * lineFade
  if (daterIn > 0f) {
    val y = rest.y + R + 22f * d
    val fs = 12.5f * d
    val cell = fs * 0.78f
    val text = dater
    val total = cell * text.length
    val x0 = w / 2f - total / 2f
    drawContext.canvas.nativeCanvas.apply {
      paint.typeface = face
      paint.textAlign = android.graphics.Paint.Align.CENTER
      paint.textSize = fs
      paint.letterSpacing = 0f
      save()
      clipRect(x0 - cell, y - fs * 1.05f, x0 + total + cell, y + fs * 0.30f)
      var digit = 0
      for ((i, ch) in text.withIndex()) {
        val cx = x0 + cell * (i + 0.5f)
        if (!ch.isDigit()) {
          paint.color = PrintInk.copy(alpha = 0.45f * daterIn).toArgb()
          drawText(ch.toString(), cx, y, paint)
          continue
        }
        // Each wheel spins through a couple of turns and clicks onto its figure.
        val target = ch - '0'
        val p = easeOutCubic(seg(t, T_STAMP + digit * 45f, T_STAMP + 380f + digit * 45f))
        val roll = target + (1f - p) * (20f + digit * 3f)      // in digits, counting down to target
        val whole = kotlin.math.floor(roll).toInt()
        val frac = roll - whole
        for ((k, off) in listOf(0 to 0f, 1 to -1f)) {
          val v = ((whole + k) % 10 + 10) % 10
          val dy = (frac + off) * fs * 1.25f
          paint.color = PrintInk.copy(alpha = 0.85f * daterIn).toArgb()
          drawText(v.toString(), cx, y + dy, paint)
        }
        digit++
      }
      restore()
    }
  }

  // Leave the shared paint as the ball film expects it.
  paint.textAlign = android.graphics.Paint.Align.CENTER
  paint.letterSpacing = 0f

}

/** When the seal comes down. */
private const val T_STAMP = 1060f

// ═════════════════════════════════════════════════════════════════════════════
//  PULSE · the turf under lights
// ═════════════════════════════════════════════════════════════════════════════

private val TurfNight = Color(0xFF030A06)
private val TurfTop = Color(0xFF0A1A12)
private val GrassA = Color(0xFF13603A)
private val GrassB = Color(0xFF0F5231)
private val GrassOut = Color(0xFF0B3F25)
private val Chalk = Color(0xFFF3F7F1)
private val PulseRing = Color(0xFF34D27A)

// Pitch, in world units: X across, Z away from the camera. Centre spot at (0, CZ).
private const val PX = 1.67f
private const val PZ0 = -0.5f
private const val PZ1 = 4.5f
private const val CZ = 2f
private const val CIRCLE_R = 0.45f
/** Where the turf meets the night, as a fraction of the screen height. */
private const val HORIZON = 0.20f

internal fun DrawScope.drawTurfFilm(
  t: Float,
  pieces: List<Path>,
  face: android.graphics.Typeface?,
  paint: android.graphics.Paint,
  trio: Boolean = false,
) {
  val d = density
  val w = size.width; val h = size.height

  // ── 1 · lights down ─────────────────────────────────────────────────────────
  drawRect(SplashBase)
  val dim = easeInOutCubic(seg(t, 0f, T_DIM))
  drawRect(Brush.verticalGradient(listOf(TurfTop, TurfNight)), alpha = dim)

  val rushP = seg(t, T_RUSH, T_COVERED)
  val out = 1f - rushP

  // Four towers bank on in turn: far left, far right, then the two behind us.
  val towers = FloatArray(4) { i -> flicker(seg(t, T_DIM - 40f + i * 120f, T_DIM + 260f + i * 120f)) }
  val lit = (towers[0] * 0.3f + towers[1] * 0.3f + towers[2] * 0.2f + towers[3] * 0.2f)

  // ── the camera: cranes in over the turf, then dives into the centre ─────────
  val app = easeOutQuart(seg(t, T_BALL_IN, T_LAND + 120f))
  // In the all-three film the ball rushes the lens, not the camera.
  val rush = if (trio) 0f else easeInCubic(rushP)
  val camZ = -2.5f * (1f - app) + 1.80f * rush
  val camX = -0.45f * (1f - app)
  val hz = (HORIZON - 0.5f * rush) * h   // the camera tips down into the dive
  val A = 0.64f * h
  val F = 1.55f * w
  val nearZ = 0.06f

  fun ze(z: Float) = z - camZ
  fun pr(x: Float, z: Float) = Offset(w / 2f + (x - camX) * F / ze(z), hz + A / ze(z))

  // Grass: the ground around the pitch, then the mown stripes, all brought up by the towers.
  drawRect(GrassOut, topLeft = Offset(0f, hz), size = Size(w, h - hz), alpha = lit)
  val stripe = 0.3125f
  var z0 = PZ0
  var k = 0
  while (z0 < PZ1) {
    val z1 = minOf(z0 + stripe, PZ1)
    val a = max(z0, camZ + nearZ)
    if (z1 > a) {
      val p1 = pr(-PX, a); val p2 = pr(PX, a); val p3 = pr(PX, z1); val p4 = pr(-PX, z1)
      val quad = Path().apply { moveTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(p3.x, p3.y); lineTo(p4.x, p4.y); close() }
      drawPath(quad, if (k % 2 == 0) GrassA else GrassB, alpha = lit)
    }
    z0 = z1; k++
  }

  // Light pools from each tower on the grass.
  val pools = listOf(
    Triple(-1.5f, 3.6f, 0), Triple(1.5f, 3.6f, 1), Triple(-1.6f, 0.9f, 2), Triple(1.6f, 0.9f, 3)
  )
  for ((x, z, i) in pools) {
    if (ze(z) < nearZ * 4f) continue
    val c = pr(x, z)
    val rr = 1.5f * F / ze(z)
    drawCircle(
      Brush.radialGradient(listOf(Flood.copy(alpha = 0.13f * towers[i]), Color.Transparent), center = c, radius = rr),
      radius = rr, center = c
    )
  }

  // ── chalk ────────────────────────────────────────────────────────────────
  fun chalkLine(x1: Float, z1: Float, x2: Float, z2: Float, color: Color, a: Float, wWorld: Float = 0.012f) {
    if (a <= 0f) return
    val n = 8
    for (i in 0 until n) {
      var xa = x1 + (x2 - x1) * i / n; var za = z1 + (z2 - z1) * i / n
      var xb = x1 + (x2 - x1) * (i + 1) / n; var zb = z1 + (z2 - z1) * (i + 1) / n
      val lim = camZ + nearZ
      if (za < lim && zb < lim) continue
      if (za < lim) { val f = (lim - za) / (zb - za); xa += (xb - xa) * f; za = lim }
      if (zb < lim) { val f = (lim - zb) / (za - zb); xb += (xa - xb) * f; zb = lim }
      val wpx = max(1f, wWorld * F / ze((za + zb) / 2f))
      drawLine(color.copy(alpha = a), pr(xa, za), pr(xb, zb), wpx, StrokeCap.Round)
    }
  }
  fun ring(cz: Float, radius: Float, sweep: Float, color: Color, a: Float, wWorld: Float = 0.012f) {
    if (a <= 0f || sweep <= 0f) return
    val n = 72
    val steps = (n * sweep).toInt().coerceAtLeast(1)
    for (i in 0 until steps) {
      val a0 = -PI.toFloat() / 2f - 2f * PI.toFloat() * i / n
      val a1 = -PI.toFloat() / 2f - 2f * PI.toFloat() * (i + 1) / n
      chalkLineSeg(radius * cos(a0), cz + radius * sin(a0), radius * cos(a1), cz + radius * sin(a1), color, a, wWorld, camZ + nearZ, ::pr, F, ::ze)
    }
  }

  val lines = lit * 0.82f
  // Touchlines, goal lines, the boxes at both ends.
  chalkLine(-PX, PZ0, -PX, PZ1, Chalk, lines)
  chalkLine(PX, PZ0, PX, PZ1, Chalk, lines)
  chalkLine(-PX, PZ1, PX, PZ1, Chalk, lines)
  chalkLine(-PX, PZ0, PX, PZ0, Chalk, lines)
  for ((goal, dir) in listOf(PZ1 to -1f, PZ0 to 1f)) {
    val bz = goal + dir * 0.79f
    chalkLine(-0.98f, goal, -0.98f, bz, Chalk, lines); chalkLine(0.98f, goal, 0.98f, bz, Chalk, lines)
    chalkLine(-0.98f, bz, 0.98f, bz, Chalk, lines)
    val gz = goal + dir * 0.26f
    chalkLine(-0.45f, goal, -0.45f, gz, Chalk, lines); chalkLine(0.45f, goal, 0.45f, gz, Chalk, lines)
    chalkLine(-0.45f, gz, 0.45f, gz, Chalk, lines)
  }
  // The halfway line runs out from the centre, then the circle sweeps round.
  val half = easeOutCubic(seg(t, 560f, 900f))
  chalkLine(-PX * half, CZ, PX * half, CZ, Chalk, lit * 0.9f)
  if (trio) {
    fieldPrint(t, lit, out, pr(0f, CZ), F / ze(CZ), squashAt(CZ, ::pr, F, ::ze), face, paint)
    // The ground answers each landing of the ball with a pulse.
    for (hit in floatArrayOf(TRIO_BOUNCE, T_LAND)) {
      val p = seg(t, hit, hit + 820f)
      if (p <= 0f || p >= 1f) continue
      val q = 1f - p
      ring(CZ, 0.06f + 1.5f * easeOutCubic(p), 1f, PulseRing, 0.8f * q * q * out, 0.016f)
    }
  } else ring(CZ, CIRCLE_R, easeInOutCubic(seg(t, 700f, 1080f)), Chalk, lit * 0.9f)

  // ── 3 · the pulse: green rings out of the centre spot ───────────────────────
  if (!trio) for (i in 0..2) {
    val p = seg(t, T_LAND + i * 240f, T_LAND + i * 240f + 900f)
    if (p <= 0f || p >= 1f) continue
    val q = 1f - p
    ring(CZ, 0.08f + 1.7f * easeOutCubic(p), 1f, PulseRing, 0.85f * q * q * out, 0.018f)
  }

  // The H, painted on the centre spot, lying in the turf's perspective.
  val paintIn = if (trio) 0f else easeOutCubic(seg(t, T_LAND - 140f, T_LAND + 220f))
  if (paintIn > 0f && ze(CZ) > nearZ) {
    val c = pr(0f, CZ)
    val markW = 0.44f                           // world units across
    val kx = (markW * F / ze(CZ)) / MARK_W
    val depth = markW * MARK_H / MARK_W         // world units along Z
    val squash = (pr(0f, CZ - depth / 2f).y - pr(0f, CZ + depth / 2f).y) / (depth * F / ze(CZ))
    val pop = 1f + 0.12f * (1f - paintIn)
    val glow = seg(t, T_LAND, T_LAND + 200f) * (1f - seg(t, T_LAND + 300f, T_LAND + 900f))
    withTransform({
      translate(c.x, c.y)
      scale(kx * pop, kx * squash * pop, Offset.Zero)
      translate(-(MARK_X0 + MARK_W / 2f), -(MARK_Y0 + MARK_H / 2f))
    }) {
      if (glow > 0f) for (piece in pieces) drawPath(piece, PulseRing.copy(alpha = 0.55f * glow), style = Stroke(width = 3.5f))
      for (piece in pieces) drawPath(piece, Chalk.copy(alpha = 0.92f * paintIn))
    }
    // HARAAN PULSE painted under it, in the same perspective.
    val wordZ = CZ - CIRCLE_R - 0.15f
    if (ze(wordZ) > nearZ) {
      val wc = pr(0f, wordZ)
      val size = 0.052f * F / ze(wordZ)
      drawContext.canvas.nativeCanvas.apply {
        save()
        scale(1f, squash, wc.x, wc.y)
        paint.textAlign = android.graphics.Paint.Align.CENTER
        paint.typeface = face
        paint.letterSpacing = 0.22f
        paint.textSize = size
        paint.color = Chalk.copy(alpha = 0.80f * paintIn).toArgb()
        drawText("HARAAN  PULSE", wc.x, wc.y + size * 0.35f, paint)
        restore()
      }
    }
  }

  // The far end falls away into the night.
  drawRect(
    Brush.verticalGradient(listOf(TurfNight, TurfNight.copy(alpha = 0.55f), Color.Transparent), startY = hz, endY = hz + h * 0.16f),
    alpha = 1f - rush
  )

  // The two far towers: lamp banks glowing at the top corners, beams down onto the pitch.
  for ((i, side) in listOf(0 to -1f, 1 to 1f)) {
    val a = towers[i] * out
    if (a <= 0f) continue
    val lamp = Offset(w / 2f + side * w * 0.40f, hz - h * 0.075f)
    drawCircle(
      Brush.radialGradient(
        listOf(Flood.copy(alpha = 0.55f * a), Flood.copy(alpha = 0.10f * a), Color.Transparent),
        center = lamp, radius = w * 0.42f
      ),
      radius = w * 0.42f, center = lamp
    )
    val target = pr(side * 0.6f, CZ)
    val beam = Path().apply {
      moveTo(lamp.x - 14f * d, lamp.y); lineTo(lamp.x + 14f * d, lamp.y)
      lineTo(target.x + w * 0.38f, target.y); lineTo(target.x - w * 0.38f, target.y); close()
    }
    drawPath(
      beam,
      Brush.linearGradient(
        listOf(Flood.copy(alpha = 0.11f * a), Color.Transparent),
        start = lamp, end = target
      )
    )
    // The bank of lamps: 2 rows of 4.
    for (row in 0..1) for (col in 0..3) {
      val p = Offset(lamp.x + (col - 1.5f) * 5.5f * d, lamp.y + (row - 0.5f) * 5f * d)
      drawCircle(Color.White.copy(alpha = 0.95f * a), 1.5f * d, p)
    }
  }

  // Dust in the light.
  if (lit > 0.5f) {
    for (i in 0 until 16) {
      val seed = i * 97.31f
      val x = w * (0.10f + 0.80f * ((sin(seed) + 1f) / 2f))
      val yBase = h * (0.06f + 0.45f * ((sin(seed * 1.7f) + 1f) / 2f))
      val y = yBase - (t / 1000f) * 14f * d * (0.5f + (i % 3) * 0.3f)
      val a = 0.10f + 0.14f * ((sin(t / 300f + seed) + 1f) / 2f)
      drawCircle(Flood.copy(alpha = a * lit * out), (0.8f + (i % 3) * 0.5f) * d, Offset(x, y))
    }
  }

  if (trio) trioBall(t, rushP, pr(0f, CZ), F / ze(CZ), pieces, face, paint)

  vignette(TurfNight, dim, if (trio) rushP else rush)
}

/** How much the ground squashes a flat shape at depth [z]: screen height per screen width. */
private fun squashAt(z: Float, pr: (Float, Float) -> Offset, f: Float, ze: (Float) -> Float): Float {
  val dz = 0.05f
  return (pr(0f, z - dz).y - pr(0f, z + dz).y) / (2f * dz * f / ze(z))
}

/** One clipped, perspective-width chalk segment (shared by the rings). */
private fun DrawScope.chalkLineSeg(
  x1: Float, z1: Float, x2: Float, z2: Float, color: Color, a: Float, wWorld: Float,
  lim: Float, pr: (Float, Float) -> Offset, f: Float, ze: (Float) -> Float,
) {
  var xa = x1; var za = z1; var xb = x2; var zb = z2
  if (za < lim && zb < lim) return
  if (za < lim) { val k = (lim - za) / (zb - za); xa += (xb - xa) * k; za = lim }
  if (zb < lim) { val k = (lim - zb) / (za - zb); xb += (xa - xb) * k; zb = lim }
  val wpx = max(1f, wWorld * f / ze((za + zb) / 2f))
  // Butt caps: round caps overlap between neighbouring segments and bead the ring.
  drawLine(color.copy(alpha = a), pr(xa, za), pr(xb, zb), wpx, StrokeCap.Butt)
}

// ═════════════════════════════════════════════════════════════════════════════
//  ALL THREE · one night, one ground
// ═════════════════════════════════════════════════════════════════════════════

/*
 * The three lanes in one shot. Pulse gives the world: the night pitch, the towers banking
 * on, the camera craning in. Events is cut into it: the centre circle is engraved in chalk
 * as the ticket's guilloche rosette, with a microtext ring naming the three lanes.
 * ActionBoard is the hero: the replay ball drops onto the centre spot, bounces once, and
 * settles in the middle of the rosette with its H facing us. Each landing sends a Pulse
 * ring out through the print. Then the ball rushes the lens, like the ball film.
 */

/** The ball's first bounce on the centre spot; it settles at [T_LAND]. */
internal const val TRIO_BOUNCE = 860f

/** Rosette radius on the grass, in pitch units (the plain centre circle is 0.45). */
private const val PRINT_R = 0.58f

private val ChalkBlue = Color(0xFFA9C4FF)

private var fieldBands: List<Band>? = null

/** The rosette, built at radius 100 and scaled onto the grass. */
private fun fieldPrintBands(): List<Band> = fieldBands ?: run {
  val R = 100f
  fun band(p: Path, c: Color, s: Float, e: Float): Band =
    Band(p, PathMeasure().apply { setPath(p, false) }.length, c, 0f, s, e)
  listOf(
    band(waveRing(0.935f * R, 0.040f * R, 40, 9, perWave = 8), Chalk.copy(alpha = 0.55f), 480f, 980f),
    band(waveRing(0.60f * R, 0.15f * R, 10, 18, perWave = 14), ChalkBlue.copy(alpha = 0.62f), 560f, 1080f),
    band(waveRing(0.40f * R, 0.06f * R, 16, 7, perWave = 12), Chalk.copy(alpha = 0.45f), 640f, 1120f),
  ).also { fieldBands = it }
}

private fun DrawScope.fieldPrint(
  t: Float, lit: Float, out: Float, c: Offset, pxPerUnit: Float, squash: Float,
  face: android.graphics.Typeface?, paint: android.graphics.Paint,
) {
  if (lit <= 0f) return
  val k = PRINT_R * pxPerUnit / 100f
  val spin = -18f * (1f - easeOutCubic(seg(t, 480f, 1150f)))
  val fade = lit * out
  val hair = max(1f, 0.7f * density) / k
  withTransform({
    translate(c.x, c.y)
    scale(k, k * squash, Offset.Zero)
    rotate(spin, Offset.Zero)
  }) {
    for (b in fieldPrintBands()) {
      val p = easeInOutCubic(seg(t, b.start, b.end))
      if (p <= 0f) continue
      val stroke = Stroke(width = hair, cap = StrokeCap.Round)
      if (p >= 1f) drawPath(b.path, b.color, alpha = fade, style = stroke)
      else {
        b.part.reset()
        b.measure.getSegment(0f, b.length * p, b.part, true)
        drawPath(b.part, b.color, alpha = fade, style = stroke)
      }
    }
    // Microtext between two chalk rules: the three lanes, printed round.
    val ringP = easeInOutCubic(seg(t, 620f, 1120f))
    if (ringP > 0f) {
      for (rr in floatArrayOf(79.5f, 88.5f)) {
        drawArc(
          Chalk.copy(alpha = 0.6f * fade), -90f, 360f * ringP, false,
          topLeft = Offset(-rr, -rr), size = Size(rr * 2f, rr * 2f), style = Stroke(width = hair)
        )
      }
      val wedge = Path().apply {
        if (ringP >= 1f) addOval(Rect(Offset.Zero, 120f))
        else { moveTo(0f, 0f); arcTo(Rect(Offset.Zero, 120f), -90f, 360f * ringP, false); close() }
      }
      clipPath(wedge) {
        drawContext.canvas.nativeCanvas.apply {
          paint.typeface = face
          paint.textAlign = android.graphics.Paint.Align.LEFT
          paint.textSize = 5.4f
          paint.letterSpacing = 0.16f
          paint.color = Chalk.copy(alpha = 0.85f * fade).toArgb()
          val unit = "EVENTS  ·  PULSE  ·  ACTIONBOARD  ·  HARAAN  ·  "
          val circ = 2f * PI.toFloat() * 83.5f
          val reps = max(1, (circ / paint.measureText(unit)).toInt())
          val text = unit.repeat(reps)
          paint.letterSpacing = 0.16f + (circ - paint.measureText(text)) / text.length / paint.textSize
          val ringPath = android.graphics.Path().apply { addCircle(0f, 0f, 83.5f, android.graphics.Path.Direction.CW) }
          save(); rotate(-90f)
          drawTextOnPath(text, ringPath, 0f, paint.textSize * 0.36f, paint)
          restore()
        }
      }
    }
  }
  paint.textAlign = android.graphics.Paint.Align.CENTER
  paint.letterSpacing = 0f
}

/**
 * The replay ball: dropped from above onto the centre spot [spot], one bounce, settles at
 * [T_LAND] with the H facing us, then rushes the lens. [pxPerUnit] scales pitch units at
 * the spot's depth to pixels.
 */
private fun DrawScope.trioBall(
  t: Float, rushP: Float, spot: Offset, pxPerUnit: Float,
  pieces: List<Path>, face: android.graphics.Typeface?, paint: android.graphics.Paint,
) {
  val start = 520f
  if (t < start) return
  val w = size.width; val h = size.height
  val d = density
  val restR = minOf(0.115f * pxPerUnit, 46f * d)
  // Height of the ball's bottom above the grass, in ball radii.
  val lift = when {
    t < TRIO_BOUNCE -> { val p = seg(t, start, TRIO_BOUNCE); (1f - p * p) * 14f }      // falling
    t < T_LAND -> { val p = seg(t, TRIO_BOUNCE, T_LAND); 4f * p * (1f - p) * 1.6f }   // one bounce
    else -> 0f
  }
  // It comes in a touch from the far end, so the fall has some travel.
  val drift = (1f - easeOutCubic(seg(t, start, TRIO_BOUNCE))) * 0.9f
  var r = restR * (1f - 0.35f * drift)
  var pos = Offset(spot.x, spot.y - r - lift * restR - drift * restR * 1.2f)
  // Spins down to face-on; a little squash on each landing.
  var spin = (1f - easeOutCubic(seg(t, start, T_LAND))) * (2.5f * 2f * PI.toFloat())
  if (t >= T_LAND) spin = sin((t - T_LAND) / 380f) * 0.07f

  // Contact shadow: tight when it's down, wide and faint when it's up.
  val shadowA = (1f - (lift / 14f).coerceIn(0f, 1f)) * (1f - seg(t, T_RUSH, T_RUSH + 160f))
  if (shadowA > 0f) {
    val grow = 1f + lift * 0.10f
    for (k in 0..2) {
      val g = grow * (1f + k * 0.3f)
      drawOval(
        Color.Black.copy(alpha = 0.40f * shadowA / (k + 1.3f) / grow),
        topLeft = Offset(spot.x - restR * 0.85f * g, spot.y - restR * 0.10f * g),
        size = Size(restR * 1.7f * g, restR * 0.20f * g)
      )
    }
  }

  if (rushP > 0f) {
    val e = easeInCubic(rushP)
    val rest = Offset(spot.x, spot.y - restR)
    val cover = hypot(w, h) / 2f * 1.15f
    r = restR * exp(ln(cover / restR) * e)
    pos = Offset(rest.x, rest.y + (h / 2f - rest.y) * e)
    spin = -e * 1.4f
  }

  drawCricketBall(pos, r, spin, pieces, "HARAAN", face, paint)

  // Floodlight catching the top of the ball.
  drawArc(
    Brush.verticalGradient(listOf(Flood.copy(alpha = 0.5f * (1f - rushP)), Color.Transparent), startY = pos.y - r, endY = pos.y - r * 0.2f),
    startAngle = 200f, sweepAngle = 140f, useCenter = false,
    topLeft = pos - Offset(r, r), size = Size(r * 2f, r * 2f),
    style = Stroke(width = r * 0.035f)
  )
  paint.textAlign = android.graphics.Paint.Align.CENTER
}

internal fun DrawScope.drawTrioFilm(
  t: Float,
  pieces: List<Path>,
  face: android.graphics.Typeface?,
  paint: android.graphics.Paint,
) = drawTurfFilm(t, pieces, face, paint, trio = true)

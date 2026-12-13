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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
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
  val rush = easeInCubic(rushP)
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
  ring(CZ, CIRCLE_R, easeInOutCubic(seg(t, 700f, 1080f)), Chalk, lit * 0.9f)

  // ── 3 · the pulse: green rings out of the centre spot ───────────────────────
  for (i in 0..2) {
    val p = seg(t, T_LAND + i * 240f, T_LAND + i * 240f + 900f)
    if (p <= 0f || p >= 1f) continue
    val q = 1f - p
    ring(CZ, 0.08f + 1.7f * easeOutCubic(p), 1f, PulseRing, 0.85f * q * q * out, 0.018f)
  }

  // The H, painted on the centre spot, lying in the turf's perspective.
  val paintIn = easeOutCubic(seg(t, T_LAND - 140f, T_LAND + 220f))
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

  vignette(TurfNight, dim, rush)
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
//  ALL THREE · one line of light
// ═════════════════════════════════════════════════════════════════════════════

/*
 * The whole app drawn with one line, like a one-line hand drawing. On deep navy, a single
 * line of light draws a cricket ball, its seam stitched as it goes (ActionBoard). Then the
 * same line flows, point by point, into a die-cut ticket (Events), then into a pitch with
 * its halfway line, centre circle and boxes (Pulse), and finally into the sweep of the H,
 * where it swells to the mark's weight and the H is whole. One line all the way: no
 * illustration, no sparkle, only light.
 */

internal const val LINE_TOTAL = 2950f
internal const val LINE_COVERED = 2700f
internal const val LINE_TEXT = 2250f
internal const val LINE_Y = 0.42f

private const val LINE_N = 420

private val LineNight = Color(0xFF050817)
private val LineTop = Color(0xFF0B1532)
private val LightCore = Color(0xFFF5F8FF)
private val LightHalo = Color(0xFF5B8CFF)

// When each shape is reached: draw the ball, then three flows.
private const val L_DRAW0 = 260f
private const val L_DRAW1 = 780f
private val LineFlows = floatArrayOf(880f, 1240f, 1340f, 1700f, 1800f, 2140f)
private const val L_SWELL1 = 2360f

private class LineShapes(val w: Float, val h: Float, val shapes: List<FloatArray>, val hScale: Float, val hOrigin: Offset)

private var lineShapes: LineShapes? = null

/** Resamples [path] into [LINE_N] points evenly along its length (x0, y0, x1, y1, …). */
private fun sample(path: Path): FloatArray {
  val m = PathMeasure().apply { setPath(path, false) }
  val len = m.length
  val out = FloatArray(LINE_N * 2)
  for (i in 0 until LINE_N) {
    val p = m.getPosition(len * i / (LINE_N - 1))
    out[i * 2] = p.x; out[i * 2 + 1] = p.y
  }
  return out
}

private fun lineShapesFor(w: Float, h: Float, d: Float): LineShapes {
  lineShapes?.let { if (it.w == w && it.h == h) return it }
  val S = minOf(w * 0.64f, 260f * d)
  val c = Offset(w / 2f, h * LINE_Y)
  val pi = PI.toFloat()

  // 1 · The ball: once round, then across along the seam, stitched as a fine zig-zag.
  val r = 0.40f * S
  val ball = Path().apply {
    val a0 = -2.35f
    moveTo(c.x + r * cos(a0), c.y + r * sin(a0))
    for (k in 1..96) { val a = a0 + 2f * pi * k / 96; lineTo(c.x + r * cos(a), c.y + r * sin(a)) }
    // The seam: an arc across the ball (part of a bigger circle), from the start point round.
    val sc = Offset(c.x - r * 1.55f, c.y + r * 1.55f)
    val sr = r * 2.05f
    val s0 = kotlin.math.atan2((c.y + r * sin(a0)) - sc.y, (c.x + r * cos(a0)) - sc.x)
    // End where the seam meets the ball's edge again, so the stitching stays on the ball.
    var s1 = s0 + 0.3f
    while (s1 < s0 + 2.5f && hypot(sc.x + sr * cos(s1) - c.x, sc.y + sr * sin(s1) - c.y) < r) s1 += 0.005f
    s1 -= 0.04f
    val teeth = 30
    for (k in 1..teeth * 2) {
      val a = s0 + (s1 - s0) * k / (teeth * 2)
      val off = if (k % 2 == 0) 0.022f * S else -0.022f * S
      lineTo(sc.x + (sr + off) * cos(a), sc.y + (sr + off) * sin(a))
    }
  }

  // 2 · The ticket: a die-cut outline, notched where the stub tears off.
  val tw = 0.98f * S; val th = 0.50f * S
  val l = c.x - tw / 2f; val t = c.y - th / 2f; val rr = 0.05f * S
  val nx = l + tw * 0.70f; val nr = 0.06f * S
  val ticket = Path().apply {
    moveTo(l + rr, t)
    lineTo(nx - nr, t); arcTo(Rect(Offset(nx, t), nr), 180f, -180f, false)
    lineTo(l + tw - rr, t); arcTo(Rect(l + tw - 2 * rr, t, l + tw, t + 2 * rr), -90f, 90f, false)
    lineTo(l + tw, t + th - rr); arcTo(Rect(l + tw - 2 * rr, t + th - 2 * rr, l + tw, t + th), 0f, 90f, false)
    lineTo(nx + nr, t + th); arcTo(Rect(Offset(nx, t + th), nr), 0f, -180f, false)
    lineTo(l + rr, t + th); arcTo(Rect(l, t + th - 2 * rr, l + 2 * rr, t + th), 90f, 90f, false)
    lineTo(l, t + rr); arcTo(Rect(l, t, l + 2 * rr, t + 2 * rr), 180f, 90f, false)
  }

  // 3 · The pitch from above: halfway line, centre circle, round the boundary, both boxes.
  val pw = 0.62f * S; val ph = 0.96f * S
  val pl = c.x - pw / 2f; val pt = c.y - ph / 2f; val pr = c.x + pw / 2f; val pb = c.y + ph / 2f
  val cr = 0.13f * S; val bw = 0.17f * S; val bh = 0.13f * S
  val pitch = Path().apply {
    moveTo(pl, c.y); lineTo(c.x - cr, c.y)
    arcTo(Rect(c, cr), 180f, 359.9f, false)
    lineTo(pr, c.y)
    lineTo(pr, pt)
    lineTo(c.x + bw, pt); lineTo(c.x + bw, pt + bh); lineTo(c.x - bw, pt + bh); lineTo(c.x - bw, pt)
    lineTo(pl, pt); lineTo(pl, pb)
    lineTo(c.x - bw, pb); lineTo(c.x - bw, pb - bh); lineTo(c.x + bw, pb - bh); lineTo(c.x + bw, pb)
    lineTo(pr, pb); lineTo(pr, c.y)
  }

  // 4 · The H's sweep, down its centre: right stem top, round the bend, out the left stem.
  val k = 0.78f * S / MARK_H
  val o = Offset(c.x - (MARK_X0 + MARK_W / 2f) * k, c.y - (MARK_Y0 + MARK_H / 2f) * k)
  fun m(x: Float, y: Float) = Offset(o.x + x * k, o.y + y * k)
  val sweep = Path().apply {
    val a = m(68.22f, 32.5f); moveTo(a.x, a.y)
    val b = m(68.22f, 43.0f); lineTo(b.x, b.y)
    val c1 = m(68.22f, 50.5f); val c2 = m(62.5f, 53.85f); val e = m(56.2f, 53.85f)
    cubicTo(c1.x, c1.y, c2.x, c2.y, e.x, e.y)
    val f = m(51.6f, 53.85f); lineTo(f.x, f.y)
    val c3 = m(44.0f, 53.85f); val c4 = m(39.73f, 58.5f); val g = m(39.73f, 64.5f)
    cubicTo(c3.x, c3.y, c4.x, c4.y, g.x, g.y)
    val z = m(39.73f, 75.5f); lineTo(z.x, z.y)
  }

  return LineShapes(w, h, listOf(sample(ball), sample(ticket), sample(pitch), sample(sweep)), k, o)
    .also { lineShapes = it }
}

internal fun DrawScope.drawLineFilm(
  t: Float,
  pieces: List<Path>,
  face: android.graphics.Typeface?,
  paint: android.graphics.Paint,
) {
  val d = density
  val w = size.width; val h = size.height
  val ls = lineShapesFor(w, h, d)

  drawRect(SplashBase)
  val dim = easeInOutCubic(seg(t, 0f, T_DIM))
  drawRect(Brush.verticalGradient(listOf(LineTop, LineNight, LineNight)), alpha = dim)

  // Which shapes the line sits between, and how far along each point is.
  var from = 0; var to = 0; var flowP = 0f
  for (j in 0 until 3) {
    val f0 = LineFlows[j * 2]; val f1 = LineFlows[j * 2 + 1]
    if (t >= f0) { from = j; to = j + 1; flowP = seg(t, f0, f1) }
  }
  val a = ls.shapes[from]; val b = ls.shapes[to]
  val drawn = easeInOutCubic(seg(t, L_DRAW0, L_DRAW1))
  val count = if (t < L_DRAW1) (drawn * (LINE_N - 1)).toInt() + 1 else LINE_N
  if (t < L_DRAW0) return

  val swell = easeInOutCubic(seg(t, LineFlows[5] - 40f, L_SWELL1))
  val line = Path()
  for (i in 0 until count) {
    // The flow travels along the line: the start moves first, the end catches up.
    val lag = i.toFloat() / (LINE_N - 1)
    val q = easeInOutCubic(((flowP * 1.4f) - 0.4f * lag).coerceIn(0f, 1f))
    val x = a[i * 2] + (b[i * 2] - a[i * 2]) * q
    val y = a[i * 2 + 1] + (b[i * 2 + 1] - a[i * 2 + 1]) * q
    if (i == 0) line.moveTo(x, y) else line.lineTo(x, y)
  }

  // The H's own weight: the sweep swells from a hairline to the mark's stroke.
  val coreW = 2.2f * d + (8.9f * ls.hScale - 2.2f * d) * swell
  val lineA = 1f - easeInOutCubic(seg(t, L_SWELL1 - 120f, L_SWELL1 + 60f))
  if (lineA > 0f) {
    drawPath(line, LightHalo.copy(alpha = 0.10f * lineA), style = Stroke(width = coreW + 16f * d, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    drawPath(line, LightHalo.copy(alpha = 0.32f * lineA), style = Stroke(width = coreW + 6f * d, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    drawPath(line, LightCore.copy(alpha = 0.96f * lineA), style = Stroke(width = coreW, cap = StrokeCap.Butt, join = androidx.compose.ui.graphics.StrokeJoin.Round))
  }

  // The tip of the line while it is still drawing the ball.
  if (t < L_DRAW1 + 80f) {
    val i = count - 1
    val tip = Offset(a[i * 2], a[i * 2 + 1])
    val tipA = 1f - seg(t, L_DRAW1, L_DRAW1 + 80f)
    drawCircle(
      Brush.radialGradient(listOf(LightCore.copy(alpha = 0.9f * tipA), LightHalo.copy(alpha = 0.25f * tipA), Color.Transparent), center = tip, radius = 12f * d),
      radius = 12f * d, center = tip
    )
  }

  // The H is whole: the two stems the sweep doesn't cover grow out of it, and the mark
  // takes over from the line.
  val markA = easeInOutCubic(seg(t, L_SWELL1 - 160f, L_SWELL1 + 40f))
  if (markA > 0f) {
    val k = ls.hScale
    withTransform({
      translate(ls.hOrigin.x, ls.hOrigin.y)
      scale(k, k, Offset.Zero)
    }) {
      drawPath(pieces[0], LightCore, alpha = markA)
      val grow = easeOutCubic(seg(t, L_SWELL1 - 180f, L_SWELL1 + 120f))
      // Left stem grows up from the bend; right stem grows down from it.
      clipRect(MARK_X0 - 1f, 57.3f - (57.3f - MARK_Y0) * grow, 45f, 60f) { drawPath(pieces[1], LightCore) }
      clipRect(63f, 49.5f, MARK_X0 + MARK_W + 1f, 49.5f + (75.6f - 49.5f) * grow) { drawPath(pieces[2], LightCore) }
    }
  }

  // Each lane's name, quietly, under the shape it belongs to.
  val names = listOf("ACTIONBOARD", "EVENTS", "PULSE")
  val nameY = h * LINE_Y + minOf(w * 0.64f, 260f * d) * 0.62f
  drawContext.canvas.nativeCanvas.apply {
    paint.typeface = face
    paint.textAlign = android.graphics.Paint.Align.CENTER
    paint.letterSpacing = 0.42f
    paint.textSize = 10.5f * d
    for ((j, name) in names.withIndex()) {
      val on = if (j == 0) seg(t, L_DRAW0 + 260f, L_DRAW1) else seg(t, LineFlows[j * 2 - 1] - 120f, LineFlows[j * 2 - 1] + 80f)
      val off = seg(t, LineFlows[j * 2], LineFlows[j * 2] + 160f)
      val al = on * (1f - off)
      if (al <= 0f) continue
      paint.color = LightCore.copy(alpha = 0.62f * al).toArgb()
      drawText(name, w / 2f, nameY + (1f - on) * 6f * d, paint)
    }
  }
  paint.letterSpacing = 0f

  vignette(LineNight, dim, 0f)
}

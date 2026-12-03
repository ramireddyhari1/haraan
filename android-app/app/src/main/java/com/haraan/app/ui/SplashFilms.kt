package com.haraan.app.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.haraan.app.ui.components.MARK_H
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
 * lit, a glint, then a rush at the lens that dissolves into the app.
 *
 *  - Events · "stage": a gold-foil ticket flips in out of the dark under a warm key light
 *    while two stage beams sweep up from the floor; it lands face-on, the stub tears, gold
 *    glitter falls through the light, and the ticket rushes the lens.
 *  - Pulse · "turf": the floodlight towers bank on one by one over a night pitch; the
 *    camera cranes in over the mowing stripes, the halfway line and centre circle chalk
 *    themselves in, the H is painted on the centre spot and sends out green pulse rings,
 *    then the camera dives into the centre circle.
 *
 * Same rule as the ball: light does the work, one hero only. No stickers, no clip art.
 */

private val FoilHi = Color(0xFFFBE7A6)
private val FoilMid = Color(0xFFE2B85A)
private val FoilLo = Color(0xFFB98A2E)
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

private fun DrawScope.drawMark(pieces: List<Path>, brush: (Float, Float) -> Brush, alpha: Float) {
  for (piece in pieces) drawPath(piece, brush(MARK_Y0, MARK_Y0 + MARK_H), alpha = alpha)
}

private fun foil(top: Float, bottom: Float) =
  Brush.verticalGradient(listOf(FoilHi, FoilMid, FoilLo), startY = top, endY = bottom)

// ═════════════════════════════════════════════════════════════════════════════
//  EVENTS · the stage
// ═════════════════════════════════════════════════════════════════════════════

/** The ticket's resting centre, as a fraction of the screen height. */
internal const val TICKET_Y = 0.42f

private val StageNight = Color(0xFF07060C)
private val StageTop = Color(0xFF1C1028)
private val Haze = Color(0xFF3B2152)
private val Amber = Color(0xFFFFB547)
private val Rose = Color(0xFFFF6E92)
private val KeyLight = Color(0xFFFFF2DC)
private val CardTop = Color(0xFF1D2338)
private val CardBottom = Color(0xFF0A0E1B)
private val StubInk = Color(0xFF1E1607)

internal fun DrawScope.drawTicketFilm(
  t: Float,
  pieces: List<Path>,
  face: android.graphics.Typeface?,
  paint: android.graphics.Paint,
) {
  val d = density
  val w = size.width; val h = size.height
  val rest = Offset(w / 2f, h * TICKET_Y)
  val tw = minOf(w * 0.80f, 312f * d)
  val th = tw * 0.42f

  // ── 1 · house lights down ───────────────────────────────────────────────────
  drawRect(SplashBase)
  val dim = easeInOutCubic(seg(t, 0f, T_DIM))
  drawRect(Brush.verticalGradient(listOf(StageTop, StageNight, StageNight)), alpha = dim)

  val rush = seg(t, T_RUSH, T_COVERED)
  val out = 1f - rush

  // Haze hanging in the room — catches the beams.
  for (i in 0..2) {
    val c = Offset(
      w * (0.18f + 0.32f * i) + sin(t / 900f + i * 1.7f) * 22f * d,
      h * (0.50f + 0.14f * sin(i * 2.1f))
    )
    val r = w * 0.62f
    drawCircle(
      Brush.radialGradient(listOf(Haze.copy(alpha = 0.32f * dim), Color.Transparent), center = c, radius = r),
      radius = r, center = c
    )
  }

  // Two stage beams up from the floor, switched on one after the other, sweeping slowly.
  val beamA = flicker(seg(t, T_DIM + 60f, T_DIM + 340f)) * out
  val beamB = flicker(seg(t, T_DIM + 170f, T_DIM + 450f)) * out
  val sway = t / 640f
  stageBeam(Offset(w * 0.08f, h + 10f * d), 0.40f + sin(sway) * 0.17f, h * 1.3f, Amber, beamA)
  stageBeam(Offset(w * 0.92f, h + 10f * d), -0.40f - sin(sway + 0.9f) * 0.17f, h * 1.3f, Rose, beamB)

  // Warm key light from above, onto the ticket.
  val key = flicker(seg(t, T_DIM - 40f, T_DIM + 260f)) * out
  if (key > 0f) {
    val top = Offset(w / 2f, -h * 0.06f)
    drawCircle(
      Brush.radialGradient(
        listOf(KeyLight.copy(alpha = 0.42f * key), KeyLight.copy(alpha = 0.08f * key), Color.Transparent),
        center = top, radius = w * 0.75f
      ),
      radius = w * 0.75f, center = top
    )
    val beamEnd = rest.y + th * 1.9f
    val cone = Path().apply {
      moveTo(w * 0.40f, 0f); lineTo(w * 0.60f, 0f)
      lineTo(w * 0.96f, beamEnd); lineTo(w * 0.04f, beamEnd); close()
    }
    drawPath(
      cone,
      Brush.verticalGradient(
        listOf(KeyLight.copy(alpha = 0.13f * key), KeyLight.copy(alpha = 0.04f * key), Color.Transparent),
        startY = 0f, endY = beamEnd
      )
    )
    // Pool of light on the stage floor.
    val poolY = rest.y + th * 1.0f
    drawOval(
      Brush.radialGradient(
        listOf(KeyLight.copy(alpha = 0.10f * key), Color.Transparent),
        center = Offset(rest.x, poolY), radius = tw * 0.55f
      ),
      topLeft = Offset(rest.x - tw * 0.55f, poolY - th * 0.14f),
      size = Size(tw * 1.1f, th * 0.28f)
    )
  }

  // ── 2 · the ticket comes in from the dark ──────────────────────────────────
  if (t >= T_BALL_IN) {
    val p = seg(t, T_BALL_IN, T_LAND)
    val e = easeOutQuart(p)
    val far = 0.06f
    var sc = far * exp(ln(1f / far) * e)
    val farAt = Offset(w * 0.30f, h * 0.15f)
    var pos = Offset(
      farAt.x + (rest.x - farAt.x) * e,
      farAt.y + (rest.y - farAt.y) * e + sin(p * PI.toFloat()) * 22f * d
    )
    var flip = (1f - e) * (2f * 2f * PI.toFloat())   // two turns, ends face-on
    var tilt = (1f - e) * -28f                       // degrees of roll, settles level
    var shift = 0f

    if (t >= T_LAND) {
      val hold = seg(t, T_LAND, T_RUSH)
      sc = 1f + 0.014f * sin(hold * PI.toFloat())
      flip = sin((t - T_LAND) / 420f) * 0.10f
      tilt = sin((t - T_LAND) / 520f) * 1.1f
    }

    // The stub tears along the perforation — you're in.
    val tear = easeOutCubic(seg(t, T_LAND + 380f, T_LAND + 640f))

    // ── 4 · the rush: the ticket body comes at the lens ─────────────────────
    if (rush > 0f) {
      val stubW = tw * 0.27f
      val er = easeInCubic(rush)
      val cover = max(w / (tw - stubW), h / th) * 1.35f
      sc = exp(ln(cover) * er)
      pos = Offset(rest.x + (w / 2f - rest.x) * er, rest.y + (h / 2f - rest.y) * er)
      shift = stubW / 2f * er
      flip *= 1f - er
      tilt *= 1f - er
    }

    drawTicket(pos, sc, flip, tilt, shift, tear, tw, th, key, t, pieces, face, paint)
  }

  // Gold glitter falling through the light after the landing.
  val gl = seg(t, T_LAND - 220f, T_LAND + 180f) * out
  if (gl > 0f) {
    val since = (t - (T_LAND - 220f)) / 1000f
    for (i in 0 until 26) {
      val seed = i * 53.71f
      val speed = (46f + (i % 5) * 14f) * d
      val x = w * ((sin(seed) + 1f) / 2f) + sin(t / 420f + seed) * 10f * d
      val y = -h * 0.08f + h * 0.38f * ((sin(seed * 2.3f) + 1f) / 2f) + since * speed
      val rot = t / 170f * (1f + (i % 3)) + seed
      val shimmer = abs(cos(rot))
      rotate(rot * 57.3f, Offset(x, y)) {
        drawRect(
          (if (i % 4 == 0) FoilHi else FoilMid).copy(alpha = gl * (0.20f + 0.65f * shimmer)),
          topLeft = Offset(x - 1.7f * d, y - 0.7f * d),
          size = Size(3.4f * d, 1.4f * d)
        )
      }
    }
  }

  vignette(StageNight, dim, rush)
}

private fun DrawScope.stageBeam(origin: Offset, angle: Float, len: Float, color: Color, a: Float) {
  if (a <= 0f) return
  fun tip(ang: Float) = Offset(origin.x + len * sin(ang), origin.y - len * cos(ang))
  for ((spread, alpha) in listOf(0.20f to 0.20f, 0.07f to 0.22f)) {
    val cone = Path().apply {
      moveTo(origin.x, origin.y)
      val l = tip(angle - spread / 2f); val r = tip(angle + spread / 2f)
      lineTo(l.x, l.y); lineTo(r.x, r.y); close()
    }
    drawPath(
      cone,
      Brush.radialGradient(
        listOf(color.copy(alpha = alpha * a), color.copy(alpha = alpha * 0.35f * a), Color.Transparent),
        center = origin, radius = len
      )
    )
  }
  // The lamp itself, flaring at the stage edge.
  drawCircle(
    Brush.radialGradient(listOf(color.copy(alpha = 0.55f * a), Color.Transparent), center = origin, radius = len * 0.12f),
    radius = len * 0.12f, center = origin
  )
}

private fun DrawScope.drawTicket(
  pos: Offset, sc: Float, flip: Float, tiltDeg: Float, shift: Float, tear: Float,
  tw: Float, th: Float, key: Float, t: Float,
  pieces: List<Path>, face: android.graphics.Typeface?, paint: android.graphics.Paint,
) {
  val d = density
  val l = -tw / 2f; val top = -th / 2f; val r = tw / 2f; val b = th / 2f
  val stubW = tw * 0.27f
  val perfX = r - stubW
  val notchR = th * 0.085f
  val cr = th * 0.075f

  val body = Path().apply { addRoundRect(RoundRect(l, top, r, b, CornerRadius(cr))) }
  val notches = Path().apply {
    addOval(Rect(Offset(perfX, top), notchR)); addOval(Rect(Offset(perfX, b), notchR))
  }
  val card = Path.combine(PathOperation.Difference, body, notches)
  val main = Path.combine(PathOperation.Intersect, card, Path().apply { addRect(Rect(l - 1f, top - 1f, perfX, b + 1f)) })
  val stub = Path.combine(PathOperation.Intersect, card, Path().apply { addRect(Rect(perfX, top - 1f, r + 1f, b + 1f)) })

  val c = cos(flip)
  val sx = if (abs(c) < 0.015f) 0.015f * (if (c < 0f) -1f else 1f) else c
  val turned = 1f - abs(c)

  withTransform({
    translate(pos.x, pos.y)
    rotate(tiltDeg, Offset.Zero)
    scale(sx * sc, sc, Offset.Zero)
    translate(shift, 0f)
  }) {
    if (c >= 0f) {
      // ── front: the body ──
      drawPath(main, Brush.linearGradient(listOf(CardTop, CardBottom), start = Offset(l, top), end = Offset(perfX, b)))
      // Fine foil frame inside the body.
      val inset = th * 0.06f
      drawRoundRect(
        FoilMid.copy(alpha = 0.55f),
        topLeft = Offset(l + inset, top + inset),
        size = Size(perfX - notchR - th * 0.03f - (l + inset), th - inset * 2f),
        cornerRadius = CornerRadius(cr * 0.6f),
        style = Stroke(width = max(1f, 0.9f * d))
      )
      // The foil H.
      val markH = th * 0.42f
      val k = markH / MARK_H
      val markC = Offset(l + (perfX - l) * 0.20f, 0f)
      withTransform({
        translate(markC.x, markC.y)
        scale(k, k, Offset.Zero)
        translate(-(MARK_X0 + MARK_W / 2f), -(MARK_Y0 + MARK_H / 2f))
      }) {
        for (piece in pieces) translate(0.9f, 0.9f) { drawPath(piece, Color.Black.copy(alpha = 0.45f)) }
        drawMark(pieces, { a, z -> foil(a, z) }, 1f)
      }
      // Type: ADMIT ONE / HARAAN / LIVE EVENTS.
      val tx = l + (perfX - l) * 0.385f
      drawContext.canvas.nativeCanvas.apply {
        paint.textAlign = android.graphics.Paint.Align.LEFT
        paint.typeface = face
        paint.letterSpacing = 0.28f
        paint.textSize = th * 0.072f
        paint.color = FoilMid.copy(alpha = 0.75f).toArgb()
        drawText("ADMIT ONE", tx, -th * 0.15f, paint)
        paint.letterSpacing = 0.06f
        paint.textSize = th * 0.165f
        paint.color = FoilHi.toArgb()
        drawText("HARAAN", tx, th * 0.09f, paint)
        paint.letterSpacing = 0.30f
        paint.textSize = th * 0.064f
        paint.color = FoilMid.copy(alpha = 0.75f).toArgb()
        drawText("LIVE  EVENTS", tx, th * 0.25f, paint)
      }

      // ── front: the stub, in gold foil, tearing away ──
      val sxOff = tear * 9f * d
      val syOff = tear * 4f * d
      withTransform({
        translate(sxOff, syOff)
        rotate(tear * 7f, Offset(perfX, b))
      }) {
        drawPath(stub, Brush.linearGradient(listOf(FoilHi, FoilMid, FoilLo), start = Offset(perfX, top), end = Offset(r, b)))
        val scx = perfX + stubW / 2f
        drawContext.canvas.nativeCanvas.apply {
          save()
          rotate(-90f, scx, 0f)
          paint.textAlign = android.graphics.Paint.Align.CENTER
          paint.typeface = face
          paint.letterSpacing = 0.22f
          paint.textSize = th * 0.105f
          paint.color = StubInk.toArgb()
          drawText("ADMIT ONE", scx, -th * 0.015f, paint)
          paint.letterSpacing = 0.18f
          paint.textSize = th * 0.06f
          paint.color = StubInk.copy(alpha = 0.7f).toArgb()
          drawText("GATE H  ·  NO. 0001", scx, th * 0.10f, paint)
          restore()
        }
      }
      // Perforation: punched holes along the tear line.
      var y = top + notchR + 3.5f * d
      while (y < b - notchR - 2f * d) {
        drawCircle(StageNight.copy(alpha = 0.9f), 1.25f * d, Offset(perfX, y))
        y += 5.5f * d
      }
    } else {
      // ── back: dark card, fine foil hatching, a quiet H ──
      drawPath(card, Brush.linearGradient(listOf(CardBottom, CardTop), start = Offset(l, top), end = Offset(r, b)))
      clipPath(card) {
        var x = l - th
        while (x < r) {
          drawLine(FoilMid.copy(alpha = 0.07f), Offset(x, b), Offset(x + th, top), max(1f, 0.7f * d))
          x += 8f * d
        }
      }
      val k = th * 0.40f / MARK_H
      withTransform({
        scale(k, k, Offset.Zero)
        translate(-(MARK_X0 + MARK_W / 2f), -(MARK_Y0 + MARK_H / 2f))
      }) { drawMark(pieces, { a, z -> foil(a, z) }, 0.35f) }
    }

    // Edge-on, the card goes dark — sells the flip.
    if (turned > 0.01f) drawPath(card, Color.Black.copy(alpha = 0.55f * turned))

    // Key light catching the top edge.
    if (key > 0f) {
      drawPath(
        card,
        Brush.verticalGradient(listOf(KeyLight.copy(alpha = 0.55f * key), Color.Transparent), startY = top, endY = top + th * 0.25f),
        style = Stroke(width = max(1f, 1.2f * d) / max(1f, sc))
      )
    }

    // ── 3 · the glint: one sweep across the foil after the landing ──
    val glint = seg(t, T_LAND + 60f, T_LAND + 560f)
    if (glint > 0f && glint < 1f) {
      clipPath(card) {
        val x = l - tw * 0.4f + tw * 1.8f * easeInOutCubic(glint)
        drawRect(
          Brush.linearGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = 0.32f), Color.Transparent),
            start = Offset(x - th * 0.5f, top), end = Offset(x + th * 0.5f, b)
          ),
          topLeft = Offset(l, top), size = Size(tw, th)
        )
      }
    }
  }
  // Leave the shared paint as the ball film expects it.
  paint.textAlign = android.graphics.Paint.Align.CENTER
}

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

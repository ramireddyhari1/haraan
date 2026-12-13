package com.haraan.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.haraan.app.R
import com.haraan.app.camera.drawCricketBall
import com.haraan.app.ui.components.PIECE_LEFT
import com.haraan.app.ui.components.PIECE_RIGHT
import com.haraan.app.ui.components.PIECE_STROKE
import com.haraan.app.ui.theme.HaraanColors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin

/**
 * Stage 2 of the launch — one cricket ball, shot like a film.
 *
 *  1. Lights down: the screen dims to a night stadium and a floodlight flickers on.
 *  2. The delivery: the ball comes at the camera from deep in the frame — fast, spinning,
 *     with a short motion trail — and slows into a close-up under the light, the seam
 *     rolling until the gold H stamp turns to face us.
 *  3. A glint runs across the leather; one quiet line fades in under it.
 *  4. The ball rushes the lens, fills the screen, and dissolves into the app.
 *
 * The ball is THE replay-stinger ball (`camera/ReplayStinger.kt` `drawCricketBall`) —
 * one ball for the whole brand. Everything else is light, not objects.
 *
 * Rejected on the way here (keep these lessons): code-drawn object illustrations and
 * flat stickers (fake / AI-looking), the H assembling alone (plain), a burst of 3D
 * objects (busy). The user's call: "cinematic — one cricket ball is enough".
 *
 * Seamlessness rules (both easy to break):
 *  - It starts on [SplashBase], which must equal `@color/splash_background` (the system
 *    splash window colour), and only then dims — so the handoff has no flash.
 *  - The whole thing is time-boxed. It renders OVER the app, which is already composing
 *    behind it, so a slow network can never hold the user on this screen. With system
 *    animations off the clock completes instantly and the splash lifts at once.
 */

/** The seam colour. Must stay equal to `@color/splash_background`. */
internal val SplashBase = HaraanColors.Background

/** Night stadium. */
private val Night = Color(0xFF05070D)
private val NightBlue = Color(0xFF0B1630)
private val Leather = Color(0xFF8E1218)
private val Flood = Color(0xFFEAF2FF)

// Timeline, in ms on one linear clock.
internal const val T_TOTAL = 2250f
internal const val T_DIM = 280f          // lights down
internal const val T_BALL_IN = 240f      // the ball starts its approach
internal const val T_LAND = 1080f        // close-up, stamp facing us
internal const val T_RUSH = 1760f        // ball rushes the lens
internal const val T_COVERED = 2040f     // screen is all ball
internal const val T_TEXT = 1180f

internal fun seg(t: Float, start: Float, end: Float): Float =
  ((t - start) / (end - start)).coerceIn(0f, 1f)

internal fun easeOutCubic(p: Float): Float { val q = 1f - p; return 1f - q * q * q }
internal fun easeOutQuart(p: Float): Float { val q = 1f - p; return 1f - q * q * q * q }
internal fun easeInCubic(p: Float): Float = p * p * p
internal fun easeInOutCubic(p: Float): Float =
  if (p < 0.5f) 4f * p * p * p else { val q = -2f * p + 2f; 1f - q * q * q / 2f }

/**
 * The three launch films, one per lane. Same grammar (lights down → one hero lit →
 * glint → rush the lens), different world: the ActionBoard ball under a floodlight,
 * the Events ticket being engraved, the Pulse turf under its towers.
 */
enum class SplashFilm(
  val key: String, val line: String, val lineY: Float, val lineDp: Int, val lineColor: Color,
  /** Clock: the whole film, when the screen is covered (the dissolve starts), and the line's window. */
  val total: Float = T_TOTAL, val covered: Float = T_COVERED,
  val textIn: Float = T_TEXT, val textOut: Float = T_RUSH,
) {
  Ball("ball", "PLAY  ·  WATCH  ·  GO OUT", BALL_Y, 150, Color.White.copy(alpha = 0.78f)),
  Ticket("ticket", "GET IN  ·  GO OUT  ·  LIVE IT", TICKET_Y, 200, PrintInk.copy(alpha = 0.72f)),
  Turf("turf", "FIND  ·  BOOK  ·  PLAY", 0.80f, 0, Color.White.copy(alpha = 0.78f)),
  /** All three lanes drawn with one line of light: ball, ticket, pitch, then the H. */
  Trio(
    "trio", "PLAY  ·  BOOK  ·  GET IN", LINE_Y, 150, Color.White.copy(alpha = 0.78f),
    total = LINE_TOTAL, covered = LINE_COVERED, textIn = LINE_TEXT, textOut = LINE_TOTAL + 1000f,
  );

  companion object {
    fun of(key: String?): SplashFilm? = entries.firstOrNull { it.key == key }
    /** What takes turns before /control has ever been fetched. */
    val rotation = listOf(Ball, Ticket, Turf)
  }
}

/** One launch's film and the line under it. */
data class SplashChoice(val film: SplashFilm, val line: String)

private const val SPLASH_PREFS = "brand_splash"

/** Saves /control → Platform → Launch splash (the `splash` object of /api/config) for the next launch. */
fun saveSplashConfig(context: android.content.Context, json: String) {
  context.getSharedPreferences(SPLASH_PREFS, android.content.Context.MODE_PRIVATE)
    .edit().putString("config", json).apply()
}

/**
 * Which film plays this launch, or null when /control has switched the splash off.
 * A forced film (`adb shell am start ... --es splash ticket`) wins. Otherwise the saved
 * /control setting: one film always, or the chosen films taking turns, one per cold start.
 * Before the app has ever fetched the setting: all three take turns, default lines.
 */
fun pickSplashFilm(context: android.content.Context, forced: String?): SplashChoice? {
  val prefs = context.getSharedPreferences(SPLASH_PREFS, android.content.Context.MODE_PRIVATE)
  val cfg = runCatching { org.json.JSONObject(prefs.getString("config", null) ?: "{}") }.getOrNull()
  fun lineFor(film: SplashFilm): String =
    cfg?.optJSONObject("lines")?.optString(film.key)?.trim()?.takeIf { it.isNotEmpty() } ?: film.line

  SplashFilm.of(forced)?.let { return SplashChoice(it, lineFor(it)) }

  val mode = cfg?.optString("mode")?.takeIf { it.isNotBlank() } ?: "rotate"
  if (mode == "off") return null
  SplashFilm.of(mode)?.let { return SplashChoice(it, lineFor(it)) }

  val chosen = cfg?.optJSONArray("films")?.let { a -> (0 until a.length()).mapNotNull { SplashFilm.of(a.optString(it)) } }
    ?.distinct()?.takeIf { it.isNotEmpty() } ?: SplashFilm.rotation
  val i = prefs.getInt("next", 0).mod(chosen.size)
  prefs.edit().putInt("next", (i + 1) % chosen.size).apply()
  val film = chosen[i]
  return SplashChoice(film, lineFor(film))
}

@Composable
fun BrandSplash(film: SplashFilm = SplashFilm.Ball, line: String = film.line, onFinished: () -> Unit) {
  val clock = remember { Animatable(0f) }
  val pieces = remember { listOf(parse(PIECE_STROKE), parse(PIECE_LEFT), parse(PIECE_RIGHT)) }
  val context = LocalContext.current
  val stampFace = remember {
    runCatching { androidx.core.content.res.ResourcesCompat.getFont(context, R.font.archivo_black) }.getOrNull()
  }
  val stampPaint = remember {
    android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textAlign = android.graphics.Paint.Align.CENTER }
  }

  LaunchedEffect(Unit) {
    // Hold the clock until frames are actually flowing. The app composes behind this
    // and on a slow phone the main thread can be busy for seconds: started straight
    // away, the clock ran out unseen and the splash lifted on an empty screen (seen on
    // the Pixel_9 emulator). Two consecutive smooth frames (< 40ms apart) = go; capped
    // so a phone that never settles still gets the splash promptly.
    var last = withFrameNanos { it }
    val giveUp = last + 800_000_000L
    var smooth = 0
    while (smooth < 2) {
      val now = withFrameNanos { it }
      smooth = if (now - last < 40_000_000L) smooth + 1 else 0
      last = now
      if (now > giveUp) break
    }
    clock.animateTo(film.total, tween(durationMillis = film.total.toInt(), easing = LinearEasing))
    onFinished()
  }

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      // Dissolve into the app once the ball has covered the screen.
      .graphicsLayer { alpha = 1f - easeInOutCubic(seg(clock.value, film.covered, film.total)) }
  ) {
    val screenH = maxHeight
    Canvas(modifier = Modifier.fillMaxSize()) {
      when (film) {
        SplashFilm.Ball -> drawFilm(clock.value, pieces, stampFace, stampPaint)
        SplashFilm.Ticket -> drawTicketFilm(clock.value, pieces, stampFace, stampPaint)
        SplashFilm.Turf -> drawTurfFilm(clock.value, pieces, stampFace, stampPaint)
        SplashFilm.Trio -> drawLineFilm(clock.value, pieces, stampFace, stampPaint)
      }
    }

    Text(
      text = line,
      color = film.lineColor,
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      letterSpacing = 0.42.em,
      textAlign = TextAlign.Center,
      modifier = Modifier
        .fillMaxWidth()
        .offset(y = screenH * film.lineY + film.lineDp.dp)
        .graphicsLayer { line(clock.value, film) }
    )
  }
}

/** The ball's resting centre, as a fraction of the screen height. */
internal const val BALL_Y = 0.44f

/** The quiet line: fades up after the landing, leaves before the rush. */
private fun GraphicsLayerScope.line(t: Float, film: SplashFilm) {
  val inP = easeOutCubic(seg(t, film.textIn, film.textIn + 380f))
  val outP = seg(t, film.textOut - 60f, film.textOut + 140f)
  alpha = inP * (1f - outP)
  translationY = (1f - inP) * 8.dp.toPx()
}

internal fun parse(d: String): Path = PathParser().parsePathString(d).toPath()

internal fun DrawScope.drawFilm(
  t: Float,
  pieces: List<Path>,
  stampFace: android.graphics.Typeface?,
  stampPaint: android.graphics.Paint,
) {
  val d = density
  val w = size.width; val h = size.height
  val rest = Offset(w / 2f, h * BALL_Y)
  val restR = minOf(w * 0.30f, 118f * d)

  // ── 1 · lights down ─────────────────────────────────────────────────────────
  drawRect(SplashBase)
  val dim = easeInOutCubic(seg(t, 0f, T_DIM))
  drawRect(
    Brush.verticalGradient(listOf(NightBlue, Night, Night)),
    alpha = dim
  )

  // Floodlight from above: flickers on (two quick blinks), then holds.
  val fl = seg(t, T_DIM - 40f, T_DIM + 260f)
  val flicker = when {
    fl <= 0f -> 0f
    fl < 0.18f -> 0.8f
    fl < 0.30f -> 0.15f
    fl < 0.42f -> 1f
    fl < 0.50f -> 0.35f
    else -> 1f
  } * (1f - seg(t, T_RUSH, T_COVERED))
  if (flicker > 0f) {
    // The lamp glow at the top edge.
    drawCircle(
      Brush.radialGradient(
        listOf(Flood.copy(alpha = 0.55f * flicker), Flood.copy(alpha = 0.10f * flicker), Color.Transparent),
        center = Offset(w / 2f, -h * 0.06f), radius = w * 0.75f
      ),
      radius = w * 0.75f, center = Offset(w / 2f, -h * 0.06f)
    )
    // The beam: a soft cone down onto the ball.
    val beam = Path().apply {
      moveTo(w * 0.40f, 0f); lineTo(w * 0.60f, 0f)
      lineTo(w * 0.94f, rest.y + restR * 1.6f); lineTo(w * 0.06f, rest.y + restR * 1.6f); close()
    }
    drawPath(
      beam,
      Brush.verticalGradient(
        listOf(Flood.copy(alpha = 0.16f * flicker), Flood.copy(alpha = 0.05f * flicker), Color.Transparent),
        startY = 0f, endY = rest.y + restR * 1.6f
      )
    )
    // Pool of light on the ground under the ball.
    val poolY = rest.y + restR * 1.32f
    drawOval(
      Brush.radialGradient(
        listOf(Flood.copy(alpha = 0.20f * flicker), Color.Transparent),
        center = Offset(rest.x, poolY), radius = restR * 1.6f
      ),
      topLeft = Offset(rest.x - restR * 1.6f, poolY - restR * 0.32f),
      size = Size(restR * 3.2f, restR * 0.64f)
    )
  }

  // Dust in the beam — a handful of slow motes, only while the light is on.
  if (flicker > 0.5f) {
    for (i in 0 until 14) {
      val seed = i * 97.31f
      val x = w * (0.32f + 0.36f * ((sin(seed) + 1f) / 2f))
      val yBase = h * (0.06f + 0.5f * ((sin(seed * 1.7f) + 1f) / 2f))
      val y = yBase - (t / 1000f) * 14f * d * (0.5f + (i % 3) * 0.3f)
      val a = 0.10f + 0.14f * ((sin(t / 300f + seed) + 1f) / 2f)
      drawCircle(Flood.copy(alpha = a * flicker), (0.8f + (i % 3) * 0.5f) * d, Offset(x, y))
    }
  }

  // ── 2 · the delivery ────────────────────────────────────────────────────────
  if (t < T_BALL_IN) return
  val farR = restR * 0.06f
  val farAt = Offset(w * 0.62f, h * 0.18f)

  /** Ball centre / radius / spin at clock time [tt] during the approach. */
  fun approach(tt: Float): Triple<Offset, Float, Float> {
    val p = seg(tt, T_BALL_IN, T_LAND)
    val e = easeOutQuart(p)
    // Size grows geometrically (coming at the lens), braking at the end.
    val r = (farR * exp(ln(restR / farR) * e))
    // Path: drops from high in the frame, a slight dip as it "pitches", into the light.
    val pos = Offset(
      farAt.x + (rest.x - farAt.x) * e,
      farAt.y + (rest.y - farAt.y) * e + sin(p * PI.toFloat()) * 26f * d
    )
    // Spin: ~3 turns, slowing to face-on.
    val spin = (1f - e) * (3f * 2f * PI.toFloat())
    return Triple(pos, r, spin)
  }

  var (pos, r, spin) = approach(t)

  // Motion trail while it's quick: fading leather-coloured ghosts behind.
  val speedy = 1f - seg(t, T_BALL_IN + 380f, T_LAND - 120f)
  if (speedy > 0f && t < T_LAND) {
    for (k in 4 downTo 1) {
      val (gp, gr, _) = approach(t - k * 16f)
      drawCircle(Leather.copy(alpha = 0.16f * speedy * (1f - k / 5f)), gr, gp)
    }
  }

  // After landing: a slow breath and a tiny rock, like it's held in the light.
  if (t >= T_LAND) {
    val hold = seg(t, T_LAND, T_RUSH)
    r = restR * (1f + 0.015f * sin(hold * PI.toFloat()))
    spin = sin((t - T_LAND) / 380f) * 0.07f
  }

  // ── 4 · the rush: it comes at the lens and covers everything ───────────────
  val rush = seg(t, T_RUSH, T_COVERED)
  if (rush > 0f) {
    val cover = hypot(w, h) / 2f * 1.15f
    val e = easeInCubic(rush)
    r = (restR * exp(ln(cover / restR) * e))
    pos = Offset(rest.x, rest.y + (h / 2f - rest.y) * e)
    spin = -e * 1.4f
  }

  // Contact shadow on the ground (gone once it leaves the ground for the lens).
  val groundA = seg(t, T_LAND - 280f, T_LAND) * (1f - seg(t, T_RUSH, T_RUSH + 160f))
  if (groundA > 0f) {
    val sy = rest.y + restR * 1.06f
    for (k in 0..2) {
      val grow = 1f + k * 0.3f
      drawOval(
        Color.Black.copy(alpha = 0.34f * groundA / (k + 1.3f)),
        topLeft = Offset(rest.x - restR * 0.78f * grow, sy - restR * 0.06f * grow),
        size = Size(restR * 1.56f * grow, restR * 0.12f * grow)
      )
    }
  }

  drawCricketBall(pos, r, spin, pieces, "HARAAN", stampFace, stampPaint)

  // Rim light from the flood, top edge of the ball.
  if (flicker > 0f) {
    drawArc(
      Brush.verticalGradient(listOf(Flood.copy(alpha = 0.55f * flicker), Color.Transparent), startY = pos.y - r, endY = pos.y - r * 0.2f),
      startAngle = 200f, sweepAngle = 140f, useCenter = false,
      topLeft = pos - Offset(r, r), size = Size(r * 2f, r * 2f),
      style = androidx.compose.ui.graphics.drawscope.Stroke(width = r * 0.035f)
    )
  }

  // ── 3 · the glint: one diagonal sweep of light across the leather ──────────
  val glint = seg(t, T_LAND + 60f, T_LAND + 520f)
  if (glint > 0f && glint < 1f) {
    val ball = Path().apply { addOval(Rect(pos, r)) }
    clipPath(ball) {
      val x = pos.x - r * 1.8f + r * 3.6f * easeInOutCubic(glint)
      drawRect(
        Brush.linearGradient(
          listOf(Color.Transparent, Color.White.copy(alpha = 0.30f), Color.Transparent),
          start = Offset(x - r * 0.35f, pos.y - r), end = Offset(x + r * 0.35f, pos.y + r)
        ),
        topLeft = pos - Offset(r, r), size = Size(r * 2f, r * 2f)
      )
    }
  }

  // Vignette — keeps the eye in the light.
  drawRect(
    Brush.radialGradient(
      listOf(Color.Transparent, Color.Transparent, Night.copy(alpha = 0.75f)),
      center = Offset(w / 2f, h * 0.45f), radius = hypot(w, h) * 0.62f
    ),
    alpha = dim * (1f - rush)
  )
}

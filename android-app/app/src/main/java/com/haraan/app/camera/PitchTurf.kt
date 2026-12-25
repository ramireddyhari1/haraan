package com.haraan.app.camera

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import com.haraan.app.vision.PitchGeometry
import com.haraan.app.vision.Point3
import com.haraan.app.vision.ReplayCamera
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * A CRICKET PITCH IN DAYLIGHT, for the pitch map: rolled clay with its roller streaks, cracks
 * and worn ends, on mown grass. Painted once from above, in centimetres, and laid down through
 * the camera's own perspective, so the wear lies on the ground instead of floating over it.
 *
 * The first map tinted the replay's night ground in five colours and read as computer-made
 * (user, 2026-12-26). A broadcast's map is the real pitch with little drawn on it.
 */
internal class PitchTurf private constructor(private val clay: Bitmap, grass: Bitmap) {
    private val grassPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        shader = BitmapShader(grass, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
            setLocalMatrix(Matrix().apply { setScale(GRASS_TILE_CM / grass.width, GRASS_TILE_CM / grass.height) })
        }
    }
    private val clayPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val clayAt = android.graphics.RectF(-HALF_CM, FAR_CM, HALF_CM, NEAR_CM)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { color = 0xE6FFFFFF.toInt() }
    private val words = Paint(Paint.ANTI_ALIAS_FLAG)

    /** The ground from [camera]. [lit]: the length picked out on it. */
    fun draw(canvas: Canvas, camera: ReplayCamera, w: Double, h: Double, lit: PitchZone?, face: Typeface?, name: Bitmap?) {
        val ground = groundMatrix(camera, w, h) ?: return
        canvas.save()
        canvas.concat(ground)

        canvas.drawRect(-6000f, -9000f, 6000f, 2600f, grassPaint)
        name?.let { paintName(canvas, it) }
        // Mown up and down: every other cut leans away from the eye and looks lighter.
        fill.color = 0x12FFFFFF
        var x = -5850f
        while (x < 6000f) {
            canvas.drawRect(x, -9000f, x + 300f, 2600f, fill)
            x += 600f
        }
        canvas.drawBitmap(clay, null, clayAt, clayPaint)

        // In line with the stumps.
        fill.color = 0x2E1D4ED8
        canvas.drawRect(-LINE_CM, 0f, LINE_CM, 1300f, fill)
        lit?.let {
            // Lit, not coloured: blue over clay only goes grey.
            fill.color = 0x4DFFFBEA
            canvas.drawRect(-HALF_CM, (it.fromM * 100).toFloat(), HALF_CM, (it.toM * 100).toFloat(), fill)
        }

        // Creases, limewashed: not quite solid, like the real ones by the tenth over.
        fill.color = 0xEBFFFFFF.toInt()
        val popping = (PitchGeometry.POPPING_CREASE_AHEAD_M * 100).toFloat()
        val far = (PitchGeometry.STUMPS_TO_STUMPS_M * 100).toFloat()
        for ((end, toward) in listOf(0f to 1f, far to -1f)) {
            fun across(y: Float, half: Float) = canvas.drawRect(-half, y - 2.5f, half, y + 2.5f, fill)
            across(end, 132f)
            across(end + toward * popping, 183f)
            for (side in listOf(-132f, 132f)) {
                val a = end + toward * popping
                val b = end - toward * 122f
                canvas.drawRect(side - 2.5f, minOf(a, b), side + 2.5f, maxOf(a, b), fill)
            }
        }

        // Where one length ends and the next begins.
        fill.color = 0x8CFFFFFF.toInt()
        for (z in PitchZone.entries) {
            val y = (z.toM * 100).toFloat()
            canvas.drawRect(-HALF_CM, y - 1.2f, HALF_CM + 14f, y + 1.2f, fill)
        }

        // Metres from the stumps, on the grass.
        words.typeface = face
        words.textSize = 100f
        words.color = 0xB8FFFFFF.toInt()
        for (m in listOf(2, 4, 6, 8)) {
            val text = Path()
            val s = "${m}m"
            words.getTextPath(s, 0, s.length, 0f, 0f, text)
            // Tall on the ground, so it reads the right height from this low.
            text.transform(
                Matrix().apply {
                    setScale(0.34f, 0.52f)
                    postTranslate(-HALF_CM - 16f - words.measureText(s) * 0.34f, m * 100f + 19f)
                },
            )
            canvas.drawPath(text, words)
        }
        canvas.restore()
    }

    /**
     * HARAAN, painted once on the outfield behind the batter's stumps, the way a ground paints
     * its name. Once is enough: H marks down both sides as well were too many (user, 2026-12-26).
     * Stretched away from the eye, so from behind the bowler it stands at its true shape, with
     * the grass coming through the paint.
     */
    private fun paintName(canvas: Canvas, name: Bitmap) {
        canvas.drawBitmap(name, null, NAME_AT, paint)
        grassPaint.alpha = 62
        canvas.drawRect(NAME_AT, grassPaint)
        grassPaint.alpha = 255
    }

    companion object {
        private const val STRETCH = 1.8f
        /** The logo file's own shape, 1680 by 445, stretched. */
        private val NAME_AT = 760f.let { wide -> android.graphics.RectF(-32f - wide / 2, -300f - wide * 445f / 1680f * STRETCH, -32f + wide / 2, -300f) }
        /** Built once and kept. A tenth of a second or two: off the main thread. */
        val shared: PitchTurf by lazy { PitchTurf(paintClay(), paintGrass()) }

        /** Ground centimetres to the screen, or null if the camera cannot see the strip. */
        fun groundMatrix(camera: ReplayCamera, w: Double, h: Double): Matrix? {
            val from = floatArrayOf(-150f, 0f, 150f, 0f, 150f, 1000f, -150f, 1000f)
            val to = FloatArray(8)
            for (i in 0 until 4) {
                val p = camera.project(Point3(from[i * 2] / 100.0, from[i * 2 + 1] / 100.0, 0.0), w, h) ?: return null
                to[i * 2] = p.x.toFloat()
                to[i * 2 + 1] = p.y.toFloat()
            }
            return Matrix().takeIf { it.setPolyToPoly(from, 0, to, 0, 4) }
        }

        private const val HALF_CM = 152.5f
        private const val FAR_CM = -190f
        private const val NEAR_CM = 2210f
        private const val LINE_CM = 11.4f
        private const val GRASS_TILE_CM = 420f

        /** Smooth noise, 0..1, on a grid of random heights. */
        private class Noise(seed: Long) {
            private val v = java.util.Random(seed).let { r -> FloatArray(4096) { r.nextFloat() } }
            private fun g(x: Int, y: Int) = v[((x * 73 + y * 179) and 4095)]
            fun at(x: Float, y: Float): Float {
                val xi = kotlin.math.floor(x).toInt()
                val yi = kotlin.math.floor(y).toInt()
                val fx = (x - xi).let { it * it * (3 - 2 * it) }
                val fy = (y - yi).let { it * it * (3 - 2 * it) }
                val a = g(xi, yi) + (g(xi + 1, yi) - g(xi, yi)) * fx
                val b = g(xi, yi + 1) + (g(xi + 1, yi + 1) - g(xi, yi + 1)) * fx
                return a + (b - a) * fy
            }
        }

        private fun paintClay(): Bitmap {
            val cm = 1.2f
            val wide = (2 * HALF_CM / cm).toInt()
            val long = ((NEAR_CM - FAR_CM) / cm).toInt()
            val r = java.util.Random(11)
            val patch = Noise(1)
            val streak = Noise(2)
            val fine = Noise(3)
            val px = IntArray(wide * long)
            for (j in 0 until long) {
                val y = FAR_CM + j * cm
                for (i in 0 until wide) {
                    val x = -HALF_CM + i * cm
                    // Dry and wet patches, the roller's long streaks, and grit.
                    var light = (patch.at(x / 70f, y / 110f) - 0.5f) * 20f +
                        (streak.at(x / 7f, y / 420f) - 0.5f) * 13f +
                        (fine.at(x / 4f, y / 6f) - 0.5f) * 13f +
                        (r.nextFloat() - 0.5f) * 13f
                    // Grass left on: thicker down the sides, thinner where balls land.
                    val edge = ((abs(x) - 95f) / 58f).coerceIn(0f, 1f)
                    val grass = ((patch.at(x / 34f + 50, y / 150f) - 0.5f) * 0.42f + edge * 0.36f + (fine.at(x / 2f, y / 3f) - 0.5f) * 0.5f)
                        .coerceIn(0f, 0.42f)
                    // Trodden bare in front of each crease.
                    for (at in listOf(150f, 1860f)) {
                        val d = (x * x) / (105f * 105f) + (y - at) * (y - at) / (150f * 150f)
                        if (d < 1f) light -= (1 - d) * 15f * (0.5f + patch.at(x / 16f, y / 16f))
                    }
                    val red = (203 + light) * (1 - grass) + (126 + light) * grass
                    val green = (182 + light) * (1 - grass) + (142 + light) * grass
                    val blue = (141 + light * 0.9f) * (1 - grass) + (80 + light) * grass
                    px[j * wide + i] = (0xFF shl 24) or (red.toInt().coerceIn(0, 255) shl 16) or
                        (green.toInt().coerceIn(0, 255) shl 8) or blue.toInt().coerceIn(0, 255)
                }
            }
            val bitmap = Bitmap.createBitmap(wide, long, Bitmap.Config.ARGB_8888)
            bitmap.setPixels(px, 0, wide, 0, 0, wide, long)
            val canvas = Canvas(bitmap)
            val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
            // Hairline cracks: short, wandering, mostly along the pitch.
            repeat(46) {
                var cx = r.nextFloat() * wide
                var cy = r.nextFloat() * long
                var way = (if (r.nextInt(3) == 0) 0.0 else Math.PI / 2) + r.nextGaussian() * 0.35
                pen.strokeWidth = 0.7f + r.nextFloat() * 0.8f
                pen.color = (34 + r.nextInt(48)) shl 24 or 0x4A3A22
                val path = Path().apply { moveTo(cx, cy) }
                repeat(5 + r.nextInt(12)) {
                    way += r.nextGaussian() * 0.4
                    cx += (cos(way) * 7).toFloat()
                    cy += (sin(way) * 7).toFloat()
                    path.lineTo(cx, cy)
                }
                canvas.drawPath(path, pen)
            }
            // The bowlers' footholds, scuffed either side at both ends.
            val scuff = Paint(Paint.ANTI_ALIAS_FLAG)
            repeat(90) {
                val end = if (it % 2 == 0) 175f else 1840f
                val sx = ((if (r.nextBoolean()) 68 else -68) + r.nextGaussian().toFloat() * 17f + HALF_CM) / cm
                val sy = (end + r.nextGaussian().toFloat() * 34f - FAR_CM) / cm
                val size = 4f + r.nextFloat() * 9f
                val dark = r.nextInt(3) > 0
                scuff.shader = RadialGradient(
                    sx, sy, size,
                    if (dark) 0x3A5B4526 else 0x33F2E3BE, 0, Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(sx, sy, size, scuff)
            }
            // The cut edge is grass over clay, not a ruled line.
            val eat = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT) }
            repeat(long * 2) {
                eat.color = (90 + r.nextInt(165)) shl 24
                val left = r.nextBoolean()
                val depth = r.nextFloat() * r.nextFloat() * 2.6f
                canvas.drawCircle(if (left) depth - 2f else wide - depth + 2f, r.nextFloat() * long, 0.7f + r.nextFloat() * 1.1f, eat)
            }
            bitmap.setHasMipMap(true)
            return bitmap
        }

        /** One patch of outfield, blades drawn over each other, that repeats without a seam. */
        private fun paintGrass(): Bitmap {
            val side = 360
            val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(0xFF5E8A3A.toInt())
            val r = java.util.Random(5)
            val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
            repeat(15_000) {
                val x = r.nextFloat() * side
                val y = r.nextFloat() * side
                val dx = r.nextGaussian().toFloat() * 1.6f
                val dy = -2f - r.nextFloat() * 4f
                val t = r.nextFloat()
                pen.strokeWidth = 0.8f + r.nextFloat() * 0.8f
                pen.color = android.graphics.Color.argb(120, (70 + 58 * t).toInt(), (108 + 56 * t).toInt(), (40 + 34 * t).toInt())
                for (ox in listOf(0f, side.toFloat())) for (oy in listOf(0f, side.toFloat())) {
                    canvas.drawLine(x - ox, y + oy, x + dx - ox, y + dy + oy, pen)
                }
            }
            bitmap.setHasMipMap(true)
            return bitmap
        }
    }
}

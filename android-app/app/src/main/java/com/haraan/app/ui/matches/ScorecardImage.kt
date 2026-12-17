package com.haraan.app.ui.matches

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * "Download scorecard" from the match page's ⋮ menu: the full scorecard drawn as one plain
 * PNG — every innings' batting, extras, bowling and fall of wickets, the way a printed
 * scoresheet reads. Saved to Pictures/Haraan (Android 10+); older phones get the share
 * sheet instead, because writing to shared storage there needs a storage permission.
 *
 * Returns a line for a toast.
 */
suspend fun downloadScorecard(context: Context, state: MatchUiState): String {
    val bitmap = withContext(Dispatchers.Default) { drawScorecard(state) }
    val name = "Haraan scorecard ${state.team1} vs ${state.team2} ${System.currentTimeMillis() / 1000}.png"
        .replace(Regex("""[\\/:*?"<>|]"""), "")
    return withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Haraan")
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext "Couldn't save the scorecard"
            context.contentResolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            "Scorecard saved to Pictures/Haraan"
        } else {
            val dir = java.io.File(context.cacheDir, "shared").apply { mkdirs() }
            val file = java.io.File(dir, "scorecard.png")
            java.io.FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            withContext(Dispatchers.Main) {
                context.startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND).setType("image/png")
                            .putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                        "Save scorecard"
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            "Scorecard ready"
        }
    }
}

private const val W = 1080
private const val PAD = 56f

private val Ink = 0xFF0F172A.toInt()
private val Muted = 0xFF64748B.toInt()
private val Rule = 0xFFE2E8F0.toInt()
private val Band = 0xFFF1F5F9.toInt()
private val Accent = 0xFF1D4ED8.toInt()

private fun paint(size: Float, color: Int = Ink, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    textSize = size
    this.color = color
    typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
}

/** Draws twice: once to measure the height, once for real. */
private fun drawScorecard(state: MatchUiState): Bitmap {
    val height = layout(state, null)
    val bmp = Bitmap.createBitmap(W, height.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(0xFFFFFFFF.toInt())
    layout(state, canvas)
    return bmp
}

private fun layout(state: MatchUiState, c: Canvas?): Float {
    var y = PAD + 8f
    val right = W - PAD
    fun text(s: String, x: Float, p: Paint, alignRight: Boolean = false) {
        if (c == null) return
        val px = if (alignRight) x - p.measureText(s) else x
        c.drawText(s, px, y, p)
    }
    fun rule(color: Int = Rule) { c?.drawRect(PAD, y, right, y + 2f, Paint().apply { this.color = color }) }
    fun fit(s: String, p: Paint, max: Float): String {
        if (p.measureText(s) <= max) return s
        var t = s
        while (t.isNotEmpty() && p.measureText("$t…") > max) t = t.dropLast(1)
        return "$t…"
    }

    val title = paint(46f, bold = true)
    val sub = paint(28f, Muted)
    y += 40f
    text(fit("${state.team1FullName.ifBlank { state.team1 }} vs ${state.team2FullName.ifBlank { state.team2 }}", title, right - PAD), PAD, title)
    y += 46f
    val meta = listOf(state.competition, state.venue, state.startLabel).filter { it.isNotBlank() }.joinToString("  ·  ")
    if (meta.isNotBlank()) { text(fit(meta, sub, right - PAD), PAD, sub); y += 40f }
    val result = state.resultLabel.ifBlank { state.toss }
    if (result.isNotBlank()) { text(fit(result, paint(30f, Accent, bold = true), right - PAD), PAD, paint(30f, Accent, bold = true)); y += 40f }
    y += 16f

    // Column x-positions (right edges) for the number columns.
    val batCols = floatArrayOf(right - 400f, right - 310f, right - 220f, right - 130f, right)
    val bowlCols = floatArrayOf(right - 400f, right - 310f, right - 220f, right - 130f, right)
    val head = paint(24f, Muted, bold = true)
    val name = paint(30f, bold = true)
    val small = paint(24f, Muted)
    val num = paint(30f)
    val numBold = paint(30f, bold = true)

    for (inn in state.inningsCards) {
        // Innings band
        c?.drawRect(PAD - 16f, y, right + 16f, y + 72f, Paint().apply { color = Band })
        y += 48f
        text(fit(inn.battingName, paint(32f, bold = true), right - PAD - 320f), PAD, paint(32f, bold = true))
        text("${inn.scoreLine} (${inn.overs} ov)", right, paint(32f, bold = true), alignRight = true)
        y += 24f + 44f

        text("BATTER", PAD, head)
        listOf("R", "B", "4s", "6s", "SR").forEachIndexed { i, h -> text(h, batCols[i], head, alignRight = true) }
        y += 18f; rule(); y += 44f
        for (b in inn.batters) {
            text(fit(b.name, name, batCols[0] - PAD - 90f), PAD, name)
            text(b.runs.toString(), batCols[0], numBold, alignRight = true)
            text(b.balls.toString(), batCols[1], num, alignRight = true)
            text(b.fours.toString(), batCols[2], num, alignRight = true)
            text(b.sixes.toString(), batCols[3], num, alignRight = true)
            text(b.strikeRate, batCols[4], num, alignRight = true)
            y += 34f
            text(fit(if (b.out) b.dismissal.ifBlank { "out" } else "not out", small, batCols[0] - PAD - 90f), PAD, small)
            y += 22f; rule(); y += 44f
        }
        val e = inn.extras
        text("Extras", PAD, name)
        text("${e.total}  (wd ${e.wides}, nb ${e.noBalls}, b ${e.byes}, lb ${e.legByes})", right, num, alignRight = true)
        y += 22f; rule(); y += 44f
        text("Total", PAD, name)
        text("${inn.scoreLine}  (${inn.overs} ov, RR ${inn.runRate})", right, numBold, alignRight = true)
        y += 56f

        if (inn.bowlers.isNotEmpty()) {
            text("BOWLER", PAD, head)
            listOf("O", "M", "R", "W", "ECON").forEachIndexed { i, h -> text(h, bowlCols[i], head, alignRight = true) }
            y += 18f; rule(); y += 44f
            for (b in inn.bowlers) {
                text(fit(b.name, name, bowlCols[0] - PAD - 90f), PAD, name)
                text(b.overs, bowlCols[0], num, alignRight = true)
                text(b.maidens.toString(), bowlCols[1], num, alignRight = true)
                text(b.runs.toString(), bowlCols[2], num, alignRight = true)
                text(b.wickets.toString(), bowlCols[3], numBold, alignRight = true)
                text(b.econ, bowlCols[4], num, alignRight = true)
                y += 22f; rule(); y += 44f
            }
        }

        if (inn.fallOfWickets.isNotEmpty()) {
            y += 4f
            text("FALL OF WICKETS", PAD, head)
            y += 40f
            // Wrap "1-12 (Ravi, 2.3)" entries onto as many lines as they need.
            val entries = inn.fallOfWickets.map { "${it.score}-${it.wicketNo} (${it.batter}, ${it.over})" }
            var line = ""
            for (entry in entries) {
                val next = if (line.isEmpty()) entry else "$line,  $entry"
                if (small.measureText(next) > right - PAD && line.isNotEmpty()) {
                    text(line, PAD, small); y += 34f; line = entry
                } else line = next
            }
            if (line.isNotEmpty()) { text(line, PAD, small); y += 34f }
        }
        y += 36f
    }

    if (state.inningsCards.isEmpty()) { text("No balls scored yet.", PAD, sub); y += 48f }

    y += 8f
    text("haraan.app", right, paint(24f, Muted, bold = true), alignRight = true)
    return y + PAD
}

package com.haraan.app.ui.matches.tabs

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Link
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.haraan.app.R
import com.haraan.app.ui.matches.MatchUiState
import com.haraan.app.ui.matches.MvpPlayer
import com.haraan.app.ui.membership.MemberTierChip
import com.haraan.app.ui.membership.memberTierOf
import kotlinx.coroutines.launch

/**
 * The share glyph: a thin curved arrow pointing forward, the one people now read as "share"
 * (the three-node one reads as dated). Stroke only, so it sits light on a photo.
 */
internal val ForwardShareIcon: ImageVector by lazy {
    ImageVector.Builder("ForwardShare", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = androidx.compose.ui.graphics.vector.PathParser()
                .parsePathString("M14,4.5 L20,10.5 L14,16.5 M20,10.5 H11.5 C7.4,10.5 4,13.6 4,19.5").toNodes(),
            fill = null,
            stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
        )
    }.build()
}

/** What is being shared: the award's title and the player who won it. */
internal data class AwardShare(val award: String, val player: MvpPlayer)

internal fun matchShareUrl(matchId: String): String =
    "https://haraan.app/gamehub/actionboard/match/$matchId"

/**
 * The award as a picture, and where to send it.
 *
 * A text message with a link is what gets ignored in a group chat; a card with the player's
 * face, their figures and the result is what gets forwarded. So the sheet shows exactly the
 * image that will be sent, and every target sends that image — the link rides along as the
 * caption so the chat can still tap through to the full scorecard.
 */
@Composable
internal fun AwardShareSheet(
    state: MatchUiState,
    matchId: String,
    share: AwardShare,
    onDismiss: () -> Unit,
) {
    val p = share.player
    val url = if (matchId.isNotBlank()) matchShareUrl(matchId) else ""
    val caption = buildString {
        append("${share.award}: ${p.name}")
        val t1 = state.team1FullName.ifBlank { state.team1 }
        val t2 = state.team2FullName.ifBlank { state.team2 }
        append(" — $t1 vs $t2")
        if (!state.isLive && state.resultLabel.isNotBlank()) append(". ${state.resultLabel}")
        if (url.isNotBlank()) append("\nFull scorecard on Haraan: $url")
    }
    ShareCardSheet(
        chooserTitle = "Share ${share.award}",
        caption = caption,
        url = url,
        fileStem = "Haraan_${share.award.replace(' ', '_')}_${p.name.replace(' ', '_')}",
        onDismiss = onDismiss,
    ) { AwardShareCard(state, share, url) }
}

/**
 * The sheet every match share uses: the card exactly as it will be sent, then the phone's
 * own apps and the plain actions. [card] is drawn once and captured from that same drawing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShareCardSheet(
    chooserTitle: String,
    caption: String,
    url: String,
    fileStem: String,
    onDismiss: () -> Unit,
    cardWidth: androidx.compose.ui.unit.Dp = 260.dp,
    card: @Composable () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val layer = rememberGraphicsLayer()
    var busy by remember { mutableStateOf(false) }

    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            runCatching { block() }.onFailure {
                Toast.makeText(ctx, "Couldn't share — try Share instead.", Toast.LENGTH_SHORT).show()
            }
            busy = false
        }
    }

    fun sendTo(pkg: String?, appName: String) = run {
        val uri = renderToCache(ctx, layer)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (pkg == null) {
            ctx.startActivity(Intent.createChooser(send, chooserTitle))
        } else {
            try {
                ctx.startActivity(send.setPackage(pkg))
            } catch (_: android.content.ActivityNotFoundException) {
                Toast.makeText(ctx, "$appName isn't installed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // The apps this phone actually has, with their own icons — never a stand-in glyph.
    val apps = remember { installedShareApps(ctx) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Color.White) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Exactly what is drawn here is what is sent.
            Box(
                Modifier
                    .width(cardWidth)
                    .drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    }
            ) { card() }

            Spacer(Modifier.height(22.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEDEEF0)))
            Spacer(Modifier.height(14.dp))

            // One row, like the system sheet: installed apps first, then the plain actions.
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
            ) {
                apps.forEach { app ->
                    ShareTarget(app.label, onClick = { sendTo(app.pkg, app.label) }) {
                        Image(
                            bitmap = app.icon, contentDescription = null,
                            modifier = Modifier.size(48.dp),
                        )
                    }
                }
                ShareTarget("Save image", onClick = {
                    run {
                        saveToGallery(ctx, layer, fileStem)
                        Toast.makeText(ctx, "Saved to Pictures/Haraan", Toast.LENGTH_SHORT).show()
                    }
                }) { LineAction(Icons.Outlined.Download) }
                if (url.isNotBlank()) {
                    ShareTarget("Copy link", onClick = {
                        clipboard.setText(AnnotatedString(url))
                        Toast.makeText(ctx, "Link copied", Toast.LENGTH_SHORT).show()
                    }) { LineAction(Icons.Outlined.Link) }
                }
                ShareTarget("More", onClick = { sendTo(null, "") }) { LineAction(ForwardShareIcon) }
            }
        }
    }
}

private class ShareApp(val pkg: String, val label: String, val icon: ImageBitmap)

/** Known chat/social apps, in the order people here use them, kept only when installed. */
private fun installedShareApps(ctx: Context): List<ShareApp> {
    val pm = ctx.packageManager
    return listOf(
        "com.whatsapp", "com.whatsapp.w4b", "com.instagram.android",
        "com.facebook.katana", "org.telegram.messenger", "com.twitter.android",
    ).mapNotNull { pkg ->
        runCatching {
            val info = pm.getApplicationInfo(pkg, 0)
            ShareApp(
                pkg = pkg,
                label = pm.getApplicationLabel(info).toString(),
                icon = pm.getApplicationIcon(info).toBitmap(144, 144).asImageBitmap(),
            )
        }.getOrNull()
    }
}

@Composable
private fun ShareTarget(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(76.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { icon() }
        Spacer(Modifier.height(7.dp))
        Text(
            label, color = Color(0xFF3A3F47), fontSize = 11.5.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A plain action: a line icon on a hairline circle, the way the system sheet draws its own. */
@Composable
private fun LineAction(icon: ImageVector) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .border(1.dp, Color(0xFFDADDE2), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color(0xFF14161A), modifier = Modifier.size(21.dp))
    }
}

/**
 * The picture itself: the award, the player's photo, name and team, their figures, and the
 * match result underneath — so the image alone tells the story. Every word is a fact from
 * this match; there is no made-up score on it.
 */
@Composable
private fun AwardShareCard(state: MatchUiState, share: AwardShare, url: String) {
    val p = share.player
    val accent = if (p.team == 2) state.team2Color else state.team1Color
    val ink = Color(0xFF14161A)
    val muted = Color(0xFF6B7280)
    val tier = memberTierOf(p.name, p.playerId)
    val num = TextStyle(fontFeatureSettings = "tnum")

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White)
            .border(1.dp, Color(0xFFE5E7EB), RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(share.award, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))

        Box(
            Modifier
                .size(width = 180.dp, height = 180.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(accent.copy(alpha = 0.22f)),
        ) {
            if (p.photoUrl.isNotBlank()) {
                AsyncImage(
                    model = p.photoUrl, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize().blur(18.dp).alpha(0.55f),
                )
                AsyncImage(
                    model = p.photoUrl, contentDescription = p.name, contentScale = ContentScale.Fit,
                    modifier = Modifier.matchParentSize(),
                )
            } else {
                Text(
                    shareInitials(p.name),
                    color = accent, fontSize = 56.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                p.name, color = ink, fontSize = 18.sp, fontWeight = FontWeight.Black,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
            )
            if (tier.isMember) {
                Spacer(Modifier.width(6.dp))
                MemberTierChip(tier, compact = true)
            }
        }
        Text(
            p.teamName.ifBlank { if (p.team == 2) state.team2FullName else state.team1FullName }.uppercase(),
            color = muted, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        // Figures in scorecard notation; the lane that earned the award leads.
        val lanes = listOfNotNull(
            p.batLine.takeIf { it.isNotBlank() },
            p.bowlLine.takeIf { it.isNotBlank() },
        ).let { if (p.bowlPoints > p.batPoints) it.reversed() else it }
        if (lanes.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                lanes.joinToString("  |  "), color = ink, fontSize = 17.sp, fontWeight = FontWeight.Black,
                style = num, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }

        // The match, so the card is never a face without a context. Winner in bold.
        Spacer(Modifier.height(14.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFF3F4F6))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text("Match summary", color = muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            listOf(1, 2).forEach { side ->
                val name = if (side == 2) state.team2FullName.ifBlank { state.team2 } else state.team1FullName.ifBlank { state.team1 }
                val inns = state.inningsCards.filter { it.battingTeam == side }
                val won = state.winnerTeam == side
                val color = if (won || state.winnerTeam == 0) ink else muted
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        name.uppercase(), color = color, fontSize = 11.sp,
                        fontWeight = if (won) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    if (inns.isNotEmpty()) {
                        Text(
                            inns.joinToString(" & ") { it.scoreLine }, color = color, fontSize = 13.sp,
                            fontWeight = if (won) FontWeight.ExtraBold else FontWeight.SemiBold, style = num,
                        )
                        val overs = inns.last().overs
                        if (overs.isNotBlank()) Text(" ($overs)", color = muted, fontSize = 9.5.sp, style = num)
                    }
                }
            }
            val result = if (state.isLive) "In progress" else state.resultLabel
            if (result.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE5E7EB)))
                Spacer(Modifier.height(6.dp))
                Text(
                    result, color = Color(0xFF0F766E), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Scored on ", color = muted, fontSize = 9.5.sp)
            Image(
                painter = painterResource(id = R.drawable.haraan_logo),
                contentDescription = "Haraan",
                modifier = Modifier.height(13.dp),
            )
        }
    }
}

private fun shareInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}

private suspend fun captureBitmap(layer: GraphicsLayer): Bitmap =
    layer.toImageBitmap().asAndroidBitmap()

private suspend fun renderToCache(context: Context, layer: GraphicsLayer): android.net.Uri {
    val bitmap = captureBitmap(layer)
    val dir = java.io.File(context.cacheDir, "shared").apply { mkdirs() }
    val file = java.io.File(dir, "match_award.png")
    java.io.FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

/** Saves the card into Pictures/Haraan. Android 10+ needs no permission for its own images. */
private suspend fun saveToGallery(context: Context, layer: GraphicsLayer, name: String) {
    val bitmap = captureBitmap(layer)
    val safe = name.replace(Regex("[^A-Za-z0-9_\\-]"), "") + "_" + System.currentTimeMillis() + ".png"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, safe)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Haraan")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("insert failed")
        context.contentResolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    } else {
        // Older phones: share sheet is the dependable route (no storage permission is held).
        val dir = java.io.File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Haraan").apply { mkdirs() }
        java.io.FileOutputStream(java.io.File(dir, safe)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

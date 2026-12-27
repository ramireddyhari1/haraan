package com.haraan.app.ui.profile

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.haraan.app.data.ApiConfig
import com.haraan.app.ui.theme.HaraanColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

private val Blue = HaraanColors.EventsBlue
private val Text1 = HaraanColors.TextPrimary
private val Text2 = HaraanColors.TextSecondary
private val Text3 = HaraanColors.TextMuted
private val Stroke = HaraanColors.BorderLight
private val Fill = HaraanColors.Background
private val ErrorRed = Color(0xFFC62828)

/**
 * Where the face photo → AI avatar step stands. [unavailable] means the AI could not run
 * (switched off, failed, offline): the player is let through and makes the avatar later from
 * their profile, rather than being stuck on setup by something that isn't their fault.
 */
data class FaceAvatarUi(
    val photo: Uri? = null,
    val avatarUrl: String? = null,
    val making: Boolean = false,
    val error: String? = null,
    val unavailable: Boolean = false,
    /** The photo passed the check and the avatar is being made on the server. */
    val queued: Boolean = false,
    /** The server's line about when it arrives; blank from an older server. */
    val queuedNote: String = "",
)

/**
 * The front-face photo step. One circle that shows, in turn: an empty slot → the photo
 * being made into an avatar (spinner) → the finished avatar. Two plain buttons under it —
 * take a selfie or choose a photo. Says up front that the avatar is made once.
 */
@Composable
fun FaceAvatarPicker(
    ui: FaceAvatarUi,
    onPicked: (Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var pendingSelfie by rememberSaveable { mutableStateOf<String?>(null) }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPicked(uri)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val path = pendingSelfie
        if (ok && path != null) onPicked(Uri.parse(path))
    }
    val takeSelfie: () -> Unit = {
        val uri = newSelfieUri(context)
        pendingSelfie = uri.toString()
        camera.launch(uri)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) takeSelfie()
    }
    val onSelfie: () -> Unit = {
        // The app declares CAMERA (for match cameras), so the system camera intent needs it granted.
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            takeSelfie()
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }
    val onGallery: () -> Unit = {
        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    val done = ui.avatarUrl != null

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(132.dp)
                .clip(CircleShape)
                .background(Fill)
                .border(if (done) 2.dp else 1.dp, if (done) Blue else Stroke, CircleShape)
                .clickable(enabled = !ui.making && !done, onClick = onGallery),
            contentAlignment = Alignment.Center,
        ) {
            when {
                done -> AsyncImage(
                    model = ApiConfig.mediaUrl(ui.avatarUrl),
                    contentDescription = "Your avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                )
                ui.photo != null -> {
                    AsyncImage(
                        model = ui.photo,
                        contentDescription = "Your photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                    )
                    if (ui.making) {
                        Box(
                            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                        }
                    }
                }
                else -> Icon(Icons.Default.PhotoCamera, null, tint = Text3, modifier = Modifier.size(34.dp))
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            when {
                done -> "Your Haraan avatar"
                ui.queued -> "Photo uploaded"
                ui.making -> "Checking your photo…"
                else -> "Front face photo"
            },
            color = Text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            when {
                done -> "Made once. Your profile photo can be changed any time."
                ui.queued -> ui.queuedNote.ifBlank { "Your avatar will arrive soon — we'll send you a notification." }
                ui.making -> "Just a few seconds."
                else -> "Like a passport photo: face the camera, no sunglasses or cap. Haraan turns it into your player avatar — this is done once."
            },
            color = Text2, fontSize = 12.5.sp, textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        if (ui.error != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                ui.error,
                color = if (ui.unavailable) Text2 else ErrorRed,
                fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }

        if (!done && !ui.making && !ui.queued) {
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PickButton(Icons.Default.PhotoCamera, "Take a selfie", primary = true, onClick = onSelfie)
                PickButton(Icons.Outlined.PhotoLibrary, "Choose photo", primary = false, onClick = onGallery)
            }
        }
    }
}

@Composable
private fun PickButton(icon: ImageVector, label: String, primary: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .clip(shape)
            .then(if (primary) Modifier.background(Blue) else Modifier.border(1.dp, Stroke, shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (primary) Color.White else Text1, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(7.dp))
        Text(label, color = if (primary) Color.White else Text1, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun newSelfieUri(context: Context): Uri {
    val dir = File(context.cacheDir, "selfies").apply { mkdirs() }
    val file = File(dir, "face-${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

/**
 * The picked photo as an upright JPEG no larger than 1280px a side — a phone camera's 12 MP
 * original is several MB the AI doesn't need. Null if it can't be read.
 */
suspend fun readFaceJpeg(context: Context, uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
    runCatching {
        val bitmap: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > 1280) {
                    val scale = 1280f / longest
                    decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1280) sample *= 2
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching null
        }
        ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            out.toByteArray()
        }
    }.getOrNull()
}

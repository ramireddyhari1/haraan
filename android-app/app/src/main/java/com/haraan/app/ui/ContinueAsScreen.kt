package com.haraan.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.R
import com.haraan.app.data.ApiConfig
import com.haraan.app.data.RememberedAccount
import com.haraan.app.ui.components.HaraanImage
import com.haraan.app.ui.theme.HaraanColors

private val Text1 = HaraanColors.TextPrimary
private val Text2 = HaraanColors.TextSecondary
private val Text3 = HaraanColors.TextMuted
private val Stroke = HaraanColors.BorderLight
private val Blue = HaraanColors.EventsBlue

/**
 * "Welcome back" — the accounts this phone was signed in to, one tap each, no code or
 * password (Zomato / iPhone style). Sits in front of the normal sign-in screen;
 * "Use another account" reveals it.
 */
@Composable
fun ContinueAsScreen(
  accounts: List<RememberedAccount>,
  busyPlayerId: String?,
  error: String?,
  skipLabel: String,
  onContinue: (RememberedAccount) -> Unit,
  onRemove: (RememberedAccount) -> Unit,
  onUseAnother: () -> Unit,
  onSkip: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var confirmRemove by remember { mutableStateOf<RememberedAccount?>(null) }
  val busy = busyPlayerId != null

  Box(modifier.fillMaxSize().background(HaraanColors.Surface)) {
    Column(
      Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp),
    ) {
      Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        Text(
          skipLabel,
          color = if (busy) Text3 else Text2,
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier
            .pressable(enabled = !busy, onClick = onSkip)
            .clip(RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        )
      }

      Spacer(Modifier.height(40.dp))
      Image(
        painter = painterResource(id = R.drawable.haraan_wordmark),
        contentDescription = com.haraan.app.ui.theme.Brand.name,
        modifier = Modifier.height(36.dp),
        contentScale = ContentScale.Fit,
      )
      Spacer(Modifier.height(32.dp))
      Text("Welcome back", color = Text1, fontSize = 26.sp, fontWeight = FontWeight.Bold)
      Spacer(Modifier.height(6.dp))
      Text(
        if (accounts.size == 1) "Tap your account to sign in. No code needed."
        else "Pick an account to sign in. No code needed.",
        color = Text2,
        fontSize = 15.sp,
      )
      Spacer(Modifier.height(24.dp))

      accounts.forEach { account ->
        AccountCard(
          account = account,
          loading = busyPlayerId == account.playerId,
          enabled = !busy,
          onClick = { onContinue(account) },
          onRemove = { confirmRemove = account },
        )
        Spacer(Modifier.height(12.dp))
      }

      if (error != null) {
        Text(error, color = HaraanColors.Danger, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
      }

      Spacer(Modifier.height(12.dp))
      Box(
        Modifier
          .pressable(enabled = !busy, onClick = onUseAnother)
          .fillMaxWidth()
          .height(52.dp)
          .clip(RoundedCornerShape(14.dp))
          .border(1.dp, Stroke, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Text("Use another account", color = if (busy) Text3 else Text1, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
      }
      Spacer(Modifier.height(16.dp))
      Text(
        "Only this phone can sign in this way. Signing out everywhere, or changing your password, turns it off.",
        color = Text3,
        fontSize = 12.sp,
        modifier = Modifier.padding(bottom = 24.dp),
      )
    }
  }

  confirmRemove?.let { target ->
    AlertDialog(
      onDismissRequest = { confirmRemove = null },
      title = { Text("Remove ${target.handleOrId} from this phone?", color = Text1, fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "It won't show here any more. You can still sign in with your phone number, email or Google.",
          color = Text2,
          fontSize = 14.sp,
        )
      },
      confirmButton = {
        TextButton(onClick = { confirmRemove = null; onRemove(target) }) {
          Text("Remove", color = HaraanColors.Danger, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmRemove = null }) { Text("Cancel", color = Text2) }
      },
    )
  }
}

@Composable
private fun AccountCard(
  account: RememberedAccount,
  loading: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
  onRemove: () -> Unit,
) {
  Row(
    Modifier
      .pressable(enabled = enabled, haptic = Feel.SELECT, onClick = onClick)
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .border(1.dp, if (loading) Blue else Stroke, RoundedCornerShape(16.dp))
      .padding(start = 14.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(Modifier.size(52.dp).clip(CircleShape).background(Stroke)) {
      val url = ApiConfig.mediaUrl(account.avatar)
      if (url != null) {
        HaraanImage(url, account.name, modifier = Modifier.size(52.dp))
      } else {
        Box(Modifier.size(52.dp), Alignment.Center) {
          Text(account.name.take(1).uppercase(), color = Text2, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
      Text(
        "Continue as ${account.name.substringBefore(' ').ifBlank { account.name }}",
        color = Text1,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        if (account.username != null) "${account.name} · ${account.handleOrId}" else account.name,
        color = Text3,
        fontSize = 13.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (loading) {
      CircularProgressIndicator(color = Blue, strokeWidth = 2.dp, modifier = Modifier.padding(horizontal = 12.dp).size(20.dp))
    } else {
      Icon(Icons.Filled.KeyboardArrowRight, null, tint = Text3, modifier = Modifier.size(22.dp))
      Box(
        Modifier
          .pressable(enabled = enabled, onClick = onRemove)
          .size(36.dp)
          .clip(CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(Icons.Filled.Close, "Remove ${account.handleOrId} from this phone", tint = Text3, modifier = Modifier.size(18.dp))
      }
    }
  }
}

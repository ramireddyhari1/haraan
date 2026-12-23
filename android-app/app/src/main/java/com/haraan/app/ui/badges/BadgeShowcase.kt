package com.haraan.app.ui.badges

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.BadgeBook
import com.haraan.app.data.FormBadge
import com.haraan.app.data.ShowcaseBadge

private val Night = Color(0xFF0B1020)
private val NightEdge = Color(0xFF23304D)
private val Muted = Color(0xFFB7C2D6)

/**
 * The top of a profile: the badges this player shows off (their three pins, else their
 * rarest) on a dark stage, with any live form badge (On Fire…) above them. Your own profile
 * gets "Edit pins".
 */
@Composable
fun BadgeShowcaseCard(
    showcase: List<ShowcaseBadge>,
    form: List<FormBadge>,
    onEdit: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (showcase.isEmpty() && form.isEmpty()) return
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.fillMaxWidth().clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF1B2550), Night)))
            .border(1.dp, NightEdge, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Showcase", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            if (onEdit != null && showcase.isNotEmpty()) {
                TextButton(onClick = onEdit) { Text("Edit pins", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold, fontSize = 13.sp) }
            }
        }
        if (form.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                form.forEach { FormChip(it) }
            }
        }
        if (showcase.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
                showcase.forEach { b ->
                    Column(Modifier.width(104.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val (figure, word) = medalFace(b.label.substringBefore(" ×"), b.count)
                        com.haraan.app.ui.matches.tabs.MedalCoin(figure, word, normalTier(b.tier), career = false, size = 92.dp)
                        Spacer(Modifier.height(6.dp))
                        Text(b.label.substringBefore(" ×"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center, maxLines = 2, lineHeight = 16.sp)
                        Text(tierLabel(b.tier).uppercase(), color = tierGlow(b.tier), fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                    }
                }
            }
        }
    }
}

/**
 * What a badge's medal shows: the number it stands for and one word under it.
 * "500 runs" → 500 RUNS, "Half Century" → 50 FIFTY, "MVP x5" → 5 MVP. A badge with no
 * number of its own shows how many times it was earned.
 */
internal fun medalFace(label: String, count: Int): Pair<String, String> {
    val l = label.trim()
    fun fmt(n: Int) = java.text.NumberFormat.getIntegerInstance(java.util.Locale("en", "IN")).format(n)
    Regex("^([\\d,]*\\d)[\\s-]+(.+)$").find(l)?.let { m ->
        return fmt(m.groupValues[1].replace(",", "").toInt()) to m.groupValues[2].replace('-', ' ').uppercase().take(12)
    }
    when (l.lowercase()) {
        "half century", "half-century" -> return "50" to "FIFTY"
        "hat-trick" -> return "3" to "HAT-TRICK"
        "three-for" -> return "3" to "WICKETS"
        "five-for" -> return "5" to "WICKETS"
        "first century", "century" -> return "100" to "CENTURY"
        "man of the match" -> return (if (count > 0) fmt(count) else "1") to "POTM"
        "first match" -> return "1" to "MATCH"
        "first win" -> return "1" to "WIN"
    }
    Regex("^(.+?)\\s*x(\\d+)$", RegexOption.IGNORE_CASE).find(l)?.let { m ->
        return m.groupValues[2] to m.groupValues[1].uppercase().take(12)
    }
    Regex("^(.+?)\\s+(\\d+)$").find(l)?.let { m ->
        return fmt(m.groupValues[2].toInt()) to m.groupValues[1].substringAfterLast(' ').uppercase().take(12)
    }
    return (if (count > 0) fmt(count) else "1") to l.substringBefore(' ').uppercase().take(12)
}

/** A tier's colour on the dark stage. */
fun tierGlow(tier: String): Color = when (normalTier(tier)) {
    "silver" -> Color(0xFFDDE4EE)
    "gold" -> Color(0xFFFFD34D)
    "platinum" -> Color(0xFF8FDBFF)
    "legend" -> Color(0xFFE2B6FF)
    else -> Color(0xFFF0AE78)
}

@Composable
private fun FormChip(f: FormBadge) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Color(0x33F97316))
            .border(1.dp, Color(0x99FDBA74), RoundedCornerShape(50))
            .padding(start = 4.dp, end = 12.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BadgeMedal(f.tier, f.icon, size = 30.dp, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Column {
            Text(f.label, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
            Text(f.detail, color = Color(0xFFFED7AA), fontSize = 10.5.sp)
        }
    }
}

/**
 * Pick up to three earned badges to pin, in the order tapped. "Show my rarest" clears the
 * pins so the server shows the rarest ones instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PinBadgesSheet(
    book: BadgeBook,
    current: List<String>,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
) {
    val earned = remember(book) { book.ladders.flatMap { l -> l.rungs.filter { it.unlocked } } }
    val picked = remember { mutableStateListOf<String>().apply { addAll(current.filter { k -> earned.any { it.key == k } }) } }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Night,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            Text("Pin your best badges", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(4.dp))
            Text("Pick up to 3. They sit at the top of your profile for everyone to see.", color = Muted, fontSize = 13.5.sp)
            Spacer(Modifier.height(14.dp))
            if (earned.isEmpty()) {
                Text("Earn a badge in a match and you can pin it here.", color = Muted, fontSize = 14.sp)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.heightIn(max = 440.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(earned, key = { it.key }) { r ->
                        val order = picked.indexOf(r.key)
                        val on = order >= 0
                        Column(
                            Modifier.clip(RoundedCornerShape(14.dp))
                                .background(if (on) Color(0x332563EB) else Color.Transparent)
                                .border(1.5.dp, if (on) Color(0xFF60A5FA) else Color.Transparent, RoundedCornerShape(14.dp))
                                .clickable(role = Role.Checkbox) {
                                    if (on) picked.remove(r.key) else if (picked.size < 3) picked.add(r.key)
                                }
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box {
                                BadgeMedal(r.tier, r.icon, size = 76.dp, contentDescription = r.label)
                                if (on) {
                                    Box(
                                        Modifier.align(Alignment.TopStart).size(22.dp).clip(CircleShape).background(Color(0xFF2563EB)),
                                        contentAlignment = Alignment.Center,
                                    ) { Text("${order + 1}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold) }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(r.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center, maxLines = 2, lineHeight = 14.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onSave(emptyList()) }, enabled = !saving) {
                    Text("Show my rarest", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = { onSave(picked.toList()) },
                    enabled = !saving && picked.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    modifier = Modifier.height(48.dp),
                ) { Text(if (saving) "Saving…" else "Pin ${picked.size}", fontWeight = FontWeight.ExtraBold) }
            }
        }
    }
}

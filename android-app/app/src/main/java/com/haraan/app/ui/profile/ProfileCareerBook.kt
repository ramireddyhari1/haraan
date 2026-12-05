package com.haraan.app.ui.profile

import androidx.compose.animation.animateColorAsState
import kotlinx.coroutines.launch
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.animation.animateContentSize
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haraan.app.data.CareerBook
import com.haraan.app.data.CareerFigure
import com.haraan.app.data.CareerGroup
import com.haraan.app.data.CareerVisual
import com.haraan.app.data.SportRecord
import com.haraan.app.ui.pressable
import com.haraan.app.ui.theme.HaraanColors
import com.haraan.app.ui.theme.premiumCardShadow
import kotlin.math.roundToInt

// ─────────────────────────────────────────────────────────────────────────────
//  THE CAREER BOOK
//
//  What the Stats tab used to be: the word "Career" over two bare numbers, Runs
//  and Wickets. Two numbers cannot tell a player anything about themselves — not
//  whether they average 12 or 42, not what their best spell was, not whether the
//  runs came in one innings or thirty.
//
//  This is the record instead: batting, bowling and fielding, each led by the
//  figure that discipline is judged on, every number replayed from the ball log.
//  A player who also plays another sport gets that sport's record on the same
//  shape, behind a switch — the profile stops being a cricket profile with other
//  sports bolted on.
//
//  The craft rules it holds to, because a stats page is READ as a table and FELT
//  as a product:
//    · every digit is tabular, so columns line up down the card and a number does
//      not shuffle its own width while it counts up;
//    · figures count up and bars grow, once, on first sight — the page assembles
//      itself rather than arriving printed;
//    · cards rise in staggered, so the eye is given an order to read them in;
//    · one accent colour, spent only on the figure that leads each discipline.
// ─────────────────────────────────────────────────────────────────────────────

private val Surface = HaraanColors.Surface
private val Blue = HaraanColors.EventsBlue
private val Text1 = HaraanColors.TextPrimary
private val Text2 = HaraanColors.TextSecondary
private val Text3 = HaraanColors.TextMuted

/** The well a segmented control sits in — one step darker than the page. */
private val Track = Color(0xFFEEF2F7)

/** Hairlines inside a card sit lighter than the card's own edge, or they cage it. */
private val Hairline = Color(0xFFEDF1F6)

/**
 * Lining figures, fixed width. Without this a count-up reflows its own column as the
 * digits change and the three-column grid stops aligning down the card — the most
 * visible difference between a stats page and a spreadsheet.
 */
private val TabularStyle = TextStyle(fontFeatureSettings = "tnum")

@Composable
fun CareerBookSection(
    book: CareerBook,
    /** The viewer is this player — only they are offered the plan that unlocks the AI read. */
    showUpgrade: Boolean = false,
    /** "right-hand bat" / "right arm medium" — set beside the cricket headings, as a scorebook does. */
    battingStyle: String? = null,
    bowlingStyle: String? = null,
    /** Opens a match's scorecard (Highest, Best, Debut). Null leaves those figures plain. */
    onOpenMatch: ((String) -> Unit)? = null,
) {
    // Survives the tab switch and a rotation: a player checking their bowling does
    // not expect to be put back on cricket batting for looking at Posts.
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val index = selected.coerceIn(0, book.sports.lastIndex)

    val view = androidx.compose.ui.platform.LocalView.current
    // The finger's pull while swiping between sports; springs home on release. At
    // either end it moves a fraction as far and bumps, so the edge is felt, not guessed.
    val pull = remember { Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val many = book.sports.size > 1

    Column(Modifier.fillMaxWidth()) {
        // One sport is not a choice, so it gets no switch — the record simply IS the
        // player's cricket. The control appears the day they play something else.
        if (many) {
            SportSwitch(book.sports, index) { selected = it }
            Spacer(Modifier.height(18.dp))
        }
        androidx.compose.animation.AnimatedContent(
            targetState = index,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (androidx.compose.animation.slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { it / 4 * dir } +
                    androidx.compose.animation.fadeIn(tween(220)))
                    .togetherWith(
                        androidx.compose.animation.slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 4 * dir } +
                            androidx.compose.animation.fadeOut(tween(160)),
                    )
                    .using(androidx.compose.animation.SizeTransform(clip = false))
            },
            label = "careerSport",
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = pull.value }
                .then(
                    if (!many) Modifier else Modifier.pointerInput(book.sports.size) {
                        var dx = 0f
                        val flip = 64.dp.toPx()
                        detectHorizontalDragGestures(
                            onDragStart = { dx = 0f },
                            onHorizontalDrag = { change, amount ->
                                change.consume()
                                dx += amount
                                val atEdge = (dx > 0 && selected == 0) || (dx < 0 && selected >= book.sports.lastIndex)
                                scope.launch { pull.snapTo(dx * if (atEdge) 0.18f else 0.45f) }
                            },
                            onDragEnd = {
                                val target = when {
                                    dx <= -flip && selected < book.sports.lastIndex -> selected + 1
                                    dx >= flip && selected > 0 -> selected - 1
                                    else -> null
                                }
                                if (target != null) {
                                    view.performHapticFeedback(com.haraan.app.ui.Feel.SELECT)
                                    selected = target
                                } else if (kotlin.math.abs(dx) >= flip) {
                                    // Pulled past the last sport: a refusal, not a tick.
                                    view.performHapticFeedback(com.haraan.app.ui.Feel.REMOVE)
                                }
                                scope.launch {
                                    pull.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 420f))
                                }
                            },
                            onDragCancel = { scope.launch { pull.animateTo(0f) } },
                        )
                    },
                ),
        ) { shownIndex ->
            val record = book.sports[shownIndex.coerceIn(0, book.sports.lastIndex)]
            // Which slice of cricket: "all", or a format key. Remembered per sport.
            var fmt by rememberSaveable(record.key) { androidx.compose.runtime.mutableStateOf("all") }
            val formats = record.formats
            // Which discipline: by title, so it survives switching format (a T10 slice
            // with no bowling simply says so rather than jumping back to batting).
            val titles = (record.groups.map { it.title } + formats.flatMap { f -> f.groups.map { it.title } }).distinct()
            var pickTitle by rememberSaveable(record.key) { androidx.compose.runtime.mutableStateOf(titles.firstOrNull() ?: "") }
            val discipline = pickTitle.takeIf { it in titles } ?: titles.firstOrNull().orEmpty()
            Column(Modifier.fillMaxWidth()) {
                if (titles.size > 1) {
                    DisciplineSwitch(titles, titles.indexOf(discipline)) { pickTitle = titles[it] }
                    Spacer(Modifier.height(18.dp))
                }
                if (discipline.isNotEmpty()) {
                    val style = when {
                        record.key != "cricket" -> null
                        discipline == "Batting" -> battingStyle
                        discipline == "Bowling" -> bowlingStyle
                        else -> null
                    }
                    CareerHeading(if (record.key == "cricket") "$discipline career" else discipline, style)
                    Spacer(Modifier.height(12.dp))
                }
                if (formats.size >= 2) {
                    FormatChips(formats, record.matches, fmt) { fmt = it }
                    Spacer(Modifier.height(14.dp))
                } else if (formats.size == 1) {
                    // One format is not a choice — say what it is instead of offering a filter.
                    FormatLine("All ${formats[0].label}", formats[0].detail)
                    Spacer(Modifier.height(12.dp))
                }
                androidx.compose.animation.AnimatedContent(
                    targetState = formats.firstOrNull { it.key == fmt }?.key ?: "all",
                    transitionSpec = {
                        (androidx.compose.animation.fadeIn(tween(220)) +
                            androidx.compose.animation.slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 24 })
                            .togetherWith(androidx.compose.animation.fadeOut(tween(140)))
                            .using(androidx.compose.animation.SizeTransform(clip = false))
                    },
                    label = "careerFormat",
                ) { shownKey ->
                    val slice = formats.firstOrNull { it.key == shownKey }
                    val sliceKey = record.key + ":" + shownKey
                    val groups = slice?.groups ?: record.groups
                    val note = if (slice != null) slice.note else record.note
                    Column(Modifier.fillMaxWidth()) {
                        if (slice != null && formats.size >= 2) {
                            FormatLine(slice.label, slice.detail)
                            Spacer(Modifier.height(12.dp))
                        }
                        if (groups.isEmpty() && note != null) {
                            // Said plainly rather than filled with zeros, and said by the server: only
                            // it knows whether the line is missing because the player has not played,
                            // because nobody scored the match, or because the sport scores per side.
                            CareerNote(note)
                        }
                        // One discipline at a time, the way a scorebook is read.
                        val group = groups.firstOrNull { it.title == discipline }
                        if (group != null) {
                            StatGrid(group, key = sliceKey + ":" + discipline, onOpenMatch = onOpenMatch)
                        } else if (groups.isNotEmpty()) {
                            CareerNote("No ${discipline.lowercase()} figures${slice?.let { " in " + it.label } ?: ""} yet.")
                        }
                        (slice?.debut ?: record.debut)?.let { debut ->
                            Spacer(Modifier.height(16.dp))
                            DebutLine(debut, onOpenMatch)
                        }
                        // The wheel and the written read describe the WHOLE career, so they
                        // belong to "All" only — under T20 they would claim to be about T20.
                        if (slice == null) {
                            record.wagon?.let { wagon ->
                                Spacer(Modifier.height(14.dp))
                                Staggered(index = groups.size, key = sliceKey) { WagonWheelCard(wagon) }
                            }
                            record.analysis?.let { analysis ->
                                Spacer(Modifier.height(14.dp))
                                Staggered(index = groups.size + 1, key = sliceKey) { CareerAnalysisCard(analysis) }
                            }
                            if (record.analysis == null && record.analysisLocked && showUpgrade && groups.isNotEmpty()) {
                                Spacer(Modifier.height(14.dp))
                                Staggered(index = groups.size + 1, key = sliceKey) { LockedCareerReadCard() }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Cricket's formats as filter pills: All, then each format played with its match
 * count. Same pill language as the ActionBoard's sport filter — solid blue when on —
 * because it IS the same kind of control. Sinks and ticks under the finger.
 */
@Composable
private fun FormatChips(formats: List<com.haraan.app.data.FormatRecord>, allMatches: Int, selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FormatChip("All", allMatches, selected == "all") { onSelect("all") }
        formats.forEach { f -> FormatChip(f.label, f.matches, selected == f.key) { onSelect(f.key) } }
    }
}

@Composable
private fun FormatChip(label: String, matches: Int, on: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) Blue else Surface, tween(200), label = "fmtBg")
    val fg by animateColorAsState(if (on) Color.White else Text1, tween(200), label = "fmtFg")
    Row(
        Modifier
            .height(38.dp)
            .pressable(haptic = com.haraan.app.ui.Feel.SELECT, onClick = onClick)
            .then(if (on) Modifier.premiumCardShadow(radius = 19.dp, ambient = 8.dp, contact = 1.dp) else Modifier)
            .clip(RoundedCornerShape(19.dp))
            .background(bg)
            .then(if (on) Modifier else Modifier.border(1.dp, Color(0xFFE3E8EF), RoundedCornerShape(19.dp)))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = fg, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.width(6.dp))
        Text(
            "$matches",
            color = if (on) Color.White.copy(alpha = 0.72f) else Text3,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            style = TabularStyle,
        )
    }
}

/** "T20 · 11 to 20 overs a side" — what the slice on screen is. */
@Composable
private fun FormatLine(label: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Text1, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        if (detail.isNotBlank()) {
            Text("  ·  $detail", color = Text3, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/** The server's reason a record is empty, set as an aside rather than as fine print. */
@Composable
private fun CareerNote(note: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Track.copy(alpha = 0.7f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(6.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(Text3),
        )
        Spacer(Modifier.width(10.dp))
        Text(note, color = Text2, fontSize = 13.sp, lineHeight = 19.sp)
    }
}

/**
 * The sport switch: a segmented control in a well, not a row of loose chips. The
 * selected sport lifts onto its own white surface — the affordance every native
 * segmented control uses, and the reason this reads as one switch rather than as
 * two buttons that happen to sit next to each other.
 */
@Composable
private fun SportSwitch(sports: List<SportRecord>, selected: Int, onSelect: (Int) -> Unit) {
    val scroll = rememberScrollState()
    val crowded = sports.size > 3
    if (crowded) {
        // Four+ sports scroll; each segment lifts on its own there (a sliding thumb
        // under a scrolling row would have to chase it).
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Track)
                .padding(4.dp)
                .horizontalScroll(scroll),
        ) {
            sports.forEachIndexed { i, sport -> SportSegment(sport, i == selected, Modifier, lifted = true) { onSelect(i) } }
        }
        return
    }
    // Two or three sports: ONE white thumb that slides to the choice and overshoots a
    // hair, the way a physical switch is thrown, instead of two cells cross-fading.
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Track)
            .padding(4.dp),
    ) {
        val seg = maxWidth / sports.size
        val x by androidx.compose.animation.core.animateDpAsState(
            targetValue = seg * selected,
            animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = 520f),
            label = "segThumb",
        )
        Box(
            Modifier
                .layout { m, c ->
                    val p = m.measure(c)
                    layout(p.width, p.height) { p.place(x.roundToPx(), 0) }
                }
                .width(seg)
                .height(40.dp)
                .premiumCardShadow(radius = 11.dp, ambient = 7.dp, contact = 1.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(Surface),
        )
        Row(Modifier.fillMaxWidth()) {
            sports.forEachIndexed { i, sport ->
                SportSegment(sport, i == selected, Modifier.weight(1f).height(40.dp), lifted = false) { onSelect(i) }
            }
        }
    }
}

@Composable
private fun SportSegment(sport: SportRecord, on: Boolean, modifier: Modifier, lifted: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(
        targetValue = if (on && lifted) Surface else Color.Transparent,
        animationSpec = tween(220),
        label = "segBg",
    )
    val fg by animateColorAsState(
        targetValue = if (on) Blue else Text2,
        animationSpec = tween(220),
        label = "segFg",
    )
    Row(
        modifier
            .pressable(onClick = onClick)
            .then(if (on && lifted) Modifier.premiumCardShadow(radius = 11.dp, ambient = 7.dp, contact = 1.dp) else Modifier)
            .clip(RoundedCornerShape(11.dp))
            .background(bg)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(sport.label, color = fg, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        // The match count rides on the segment, so switching sports is never a
        // guess about which one has anything in it.
        Spacer(Modifier.width(7.dp))
        Text(
            "${sport.matches}",
            color = if (on) Blue.copy(alpha = 0.62f) else Text3,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            style = TabularStyle,
        )
    }
}

/**
 * Batting / Bowling / Fielding as one segmented control: a well, and the chosen
 * discipline lifted onto white. Text only, no icons.
 */
@Composable
private fun DisciplineSwitch(titles: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Track)
            .padding(3.dp),
    ) {
        titles.forEachIndexed { i, title ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .pressable(haptic = com.haraan.app.ui.Feel.SELECT) { onSelect(i) }
                    .then(if (on) Modifier.premiumCardShadow(radius = 9.dp, ambient = 5.dp, contact = 1.dp) else Modifier)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (on) Surface else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    title,
                    color = if (on) Text1 else Text2,
                    fontSize = 13.5.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

/** "Batting career (right-hand bat)" — the heading, with how they play it in plain words. */
@Composable
private fun CareerHeading(title: String, style: String?) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(title, color = Text1, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        style?.takeIf { it.isNotBlank() }?.let {
            Text("  (${it.lowercase()})", color = Text2, fontSize = 14.sp, modifier = Modifier.padding(bottom = 1.dp))
        }
    }
}

/**
 * One card, four to a row, cells parted by hairlines — a scorebook page, not a row of
 * boxes. The first two rows always show; the rest sit behind "Show more". A figure that
 * came from one match (Highest, Best) is blue and opens that match.
 */
@Composable
private fun StatGrid(group: CareerGroup, key: String, onOpenMatch: ((String) -> Unit)?) {
    val perRow = 4
    val firstRows = 2
    var expanded by rememberSaveable(key) { androidx.compose.runtime.mutableStateOf(false) }
    val rows = group.stats.chunked(perRow)
    val shownRows = if (expanded || rows.size <= firstRows) rows else rows.take(firstRows)
    val line = Color(0xFFE9EDF2)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Surface)
            .border(1.dp, line, RoundedCornerShape(14.dp))
            .animateContentSize(tween(220)),
    ) {
        shownRows.forEachIndexed { r, cells ->
            if (r > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(line))
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                (0 until perRow).forEach { c ->
                    if (c > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(line))
                    val cell = cells.getOrNull(c)
                    if (cell == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val link = cell.matchId?.takeIf { onOpenMatch != null }
                        Column(
                            Modifier
                                .weight(1f)
                                .then(if (link != null) Modifier.pressable(haptic = com.haraan.app.ui.Feel.SELECT) { onOpenMatch?.invoke(link) } else Modifier)
                                .padding(vertical = 16.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                cell.value,
                                color = when {
                                    link != null -> Blue
                                    cell.value == "-" -> Text3
                                    else -> Text1
                                },
                                fontSize = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TabularStyle,
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                cell.label,
                                color = if (link != null) Blue else Text2,
                                fontSize = 12.sp,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
        if (rows.size > firstRows) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(line))
            Row(
                Modifier
                    .fillMaxWidth()
                    .pressable(haptic = com.haraan.app.ui.Feel.SELECT) { expanded = !expanded }
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (expanded) "Show less" else "Show more", color = Text2, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(4.dp))
                androidx.compose.material3.Icon(
                    if (expanded) androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp
                    else androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = Text2,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** "Debut  Kadapa Kings vs Rayachoti Riders · Kadapa Premier League, 26 Oct 2026" — opens it. */
@Composable
private fun DebutLine(debut: com.haraan.app.data.CareerDebut, onOpenMatch: ((String) -> Unit)?) {
    val date = debut.date?.let {
        runCatching {
            java.time.LocalDate.parse(it).format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.ENGLISH))
        }.getOrNull()
    }
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onOpenMatch != null) Modifier.pressable { onOpenMatch(debut.matchId) } else Modifier)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text("Debut", color = Text1, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(64.dp))
        Column(Modifier.weight(1f)) {
            Text(debut.title, color = if (onOpenMatch != null) Blue else Text1, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            listOfNotNull(debut.where, date).joinToString(", ").takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(2.dp))
                Text(it, color = Text2, fontSize = 12.5.sp)
            }
        }
    }
}

// ────────────────────────────────────────────────────────────── Fittings ─────

@Composable
private fun Staggered(index: Int, key: Any, content: @Composable () -> Unit) {
    val enter = remember(key, index) { Animatable(0f) }
    LaunchedEffect(key, index) {
        kotlinx.coroutines.delay(index * 60L)
        enter.animateTo(1f, tween(durationMillis = 380, easing = FastOutSlowInEasing))
    }
    Box(
        Modifier
            .alpha(enter.value)
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                // Rises into place. Offsetting inside layout rather than with a
                // modifier keeps the card's own shadow travelling with it.
                val lift = ((1f - enter.value) * 14.dp.toPx()).roundToInt()
                layout(placeable.width, placeable.height) { placeable.place(0, lift) }
            },
    ) {
        content()
    }
}

/** The AI read's place, held for a player whose plan doesn't include it. One quiet link, no teaser text. */
@Composable
private fun LockedCareerReadCard() {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Surface)
            .border(1.dp, Hairline, RoundedCornerShape(20.dp))
            .clickable { com.haraan.app.data.membership.MembershipNav.open() }
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("The read on your game", color = Text1, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("Haraan AI reads your figures on Pro and Hero.", color = Text2, fontSize = 13.sp)
        }
        Text("See plans", color = Blue, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

package com.callbackreminder.app

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/*
 * 3 Dec (pending-list P2, locked with the clickable mockup) The parts shared by the New My task and New follow-up
 * windows, so both look exactly the same: the sheet with Cancel / Save pinned above the keyboard, section headings
 * with ✓, the one "Picked" look, the Details row, the blue WHEN box with its inner SET TIME box, the brown small
 * chips (How long, Remind me before) and the marks row (⭐ Pin, 🔴 Urgent, 🔒 Private, 📷 Photo needed).
 */

/** Light blue with a navy line: everything picked and final (person, time, deadline, list, attachments). */
internal val PickedBg: Color @Composable get() = if (LocalDarkTheme.current) Color(0xFF1E2742) else Color(0xFFEEF3FB)
internal val PickedInk: Color @Composable get() = if (LocalDarkTheme.current) Color(0xFFB7C8FF) else Color(0xFF1F3A93)
/** The WHEN box: the same blue tint as the follow-up's call card. */
internal val WhenBg = Color(0xFF3D5AFE).copy(alpha = 0.10f)
internal val WhenLine = Color(0xFF3D5AFE).copy(alpha = 0.22f)
internal val InnerBg: Color @Composable get() = if (LocalDarkTheme.current) Color(0xFF1C2140) else Color(0xFFF4F6FF)
internal val InnerLine = Color(0xFF9BA8F2)
/** How long and Remind me before, when picked (the time-chip family). */
internal val PickBrown = Color(0xFFC2660A)
/** The height of every 2-line time chip (In, Best free slots, Recent, Latest), the same in each row. */
internal val TimeChipH = 34.dp

/**
 * 5 Dec (Q4) A 2-line time chip's height: [TimeChipH], taller only when the phone's text or display size is big, so
 * the text always stays inside. Its row needs `height(IntrinsicSize.Min)` so every chip in it grows together.
 */
internal fun Modifier.chipHeight(): Modifier = fillMaxHeight().heightIn(min = TimeChipH)

/** A section folds and unfolds by gliding from its old height to its new one (no overshoot, no bounce). */
internal fun Modifier.fold(): Modifier = animateContentSize(tween(260, easing = FastOutSlowInEasing))

/**
 * The window itself: title (and [topEnd], e.g. 📁 list), the [content] scrolling, and slim Cancel / Save pinned at the
 * bottom that sit right above the keyboard. Save stays grey until [saveEnabled]. Closing with changes asks first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TaskSheet(
    title: String,
    changed: () -> Boolean,
    onClose: () -> Unit,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    topEnd: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val ref = remember { arrayOfNulls<SheetState>(1) }
    val isChanged by rememberUpdatedState(changed)
    val cancel = rememberDiscardGuard(changed = changed, onClose = onClose, onKeep = { ref[0]?.let { s -> scope.launch { s.show() } } })
    val state = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { v -> if (v == SheetValue.Hidden && isChanged()) { cancel(); false } else true },
    )
    ref[0] = state
    val voice = remember { mutableStateOf<VoiceRec?>(null) }
    // 5 Dec (Q5) A slim handle: less empty space above the title.
    ModalBottomSheet(onDismissRequest = cancel, sheetState = state, dragHandle = {
        Box(Modifier.padding(top = 8.dp, bottom = 6.dp).width(32.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(cs.onSurfaceVariant.copy(alpha = 0.4f)))
    }) {
        KeepAppScale {
            Column(Modifier.imePadding()) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(title, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                        topEnd?.invoke(this)
                    }
                    CompositionLocalProvider(LocalSheetVoice provides voice) { content() }
                    Spacer(Modifier.height(12.dp))
                }
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
                // 🎤 Voice recording (5 Dec): its one-line bar takes the place of Cancel / Save at the same height, so the
                // window never grows or jumps; Cancel / Save come back once the note is sent or deleted.
                val rec = voice.value?.takeIf { it.active }
                if (rec != null) VoiceRecBar(rec, Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp + navBarMissing()), oneLine = true)
                else Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp + navBarMissing()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(onClick = cancel, modifier = Modifier.weight(1f).height(42.dp), shape = RoundedCornerShape(11.dp)) {
                        Text("Cancel", fontWeight = FontWeight.Bold)
                    }
                    Button(onClick = onSave, enabled = saveEnabled, modifier = Modifier.weight(1f).height(42.dp), shape = RoundedCornerShape(11.dp)) {
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** The window's 🎤 recorder, so its bar can sit above Cancel / Save. */
internal val LocalSheetVoice = staticCompositionLocalOf<MutableState<VoiceRec?>?> { null }

/** A section heading ("DETAILS", "PERSON", "WHEN"), with a navy ✓ once it is set and an optional grey [hint]. */
@Composable
internal fun SectionHead(label: String, done: Boolean = false, hint: String? = null) {
    Row(Modifier.padding(top = 10.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (done) Text("  ✓", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = PickedInk)
        else if (hint != null) Text("  $hint", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.outline)
    }
}

/** The small heading inside the WHEN box ("HOW LONG · pick one first", "IN", "RECENT"). */
@Composable
internal fun BoxHead(label: String, warn: Boolean = false, top: androidx.compose.ui.unit.Dp = 7.dp) {
    Text(
        label, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp, maxLines = 1,
        color = if (warn) PickBrown else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = top, bottom = 3.dp),
    )
}

/**
 * The "Picked" look: light blue, a navy line on the left, ✓, navy bold text. Tap it to change ([onOpen]); ✕ clears
 * ([onClear], none = locked, e.g. 🔒 already sent).
 */
@Composable
internal fun PickedBar(
    onOpen: (() -> Unit)?,
    onClear: (() -> Unit)?,
    modifier: Modifier = Modifier.fillMaxWidth(),
    lockedNote: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val ink = PickedInk
    Row(
        modifier
            .clip(RoundedCornerShape(9.dp))
            .background(PickedBg)
            .drawBehind { drawRect(ink, size = size.copy(width = 4.dp.toPx())) }
            .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
            .padding(start = 11.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("✓", color = ink, fontWeight = FontWeight.Black, fontSize = 13.sp)
        Spacer(Modifier.width(7.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, content = content)
        when {
            onClear != null -> Text("✕", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClear).padding(horizontal = 7.dp, vertical = 2.dp))
            lockedNote != null -> Text("🔒", fontSize = 13.sp, modifier = Modifier.padding(horizontal = 6.dp))
        }
    }
}

/** Navy bold text for inside a [PickedBar], with an optional grey second line. */
@Composable
internal fun PickedText(text: String, sub: String? = null) {
    Column {
        Text(text, color = PickedInk, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** One slim choice in the Details row: indigo when [on] (Write while its box is open). */
@Composable
private fun DetailChip(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier.height(34.dp).clip(RoundedCornerShape(10.dp))
            .background(if (on) cs.primary else cs.surface)
            .border(1.5.dp, if (on) cs.primary else cs.outlineVariant, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (on) cs.onPrimary else cs.onSurface, maxLines = 1)
    }
}

/** A photo or voice note added in the window (not saved yet), or one already on the task ([at] > 0). */
internal data class WindowMedia(val kind: String, val data: ByteArray?, val durMs: Long = 0L, val at: Long = 0L, val sentTo: String = "")

/**
 * DETAILS: ✏️ Write · 📷 Photo · 🎤 Voice, one tap each. Write opens the details box under the row (with its own 🎤)
 * and stays blue while open; tapping it again hides an empty box. Added photos and voice notes show as Picked chips:
 * ✕ takes one away, 🔒 marks one already sent to a team member.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailsSection(
    note: String,
    onNote: (String) -> Unit,
    writeOpen: Boolean,
    onWriteOpen: (Boolean) -> Unit,
    media: List<WindowMedia>,
    onMedia: (List<WindowMedia>) -> Unit,
    focus: FocusRequester,
) {
    val latest = remember { arrayOf(media) }
    latest[0] = media
    var recording by remember { mutableStateOf(false) }
    val pick = rememberTeamPhotoPicker(multi = true) { latest[0] = latest[0] + WindowMedia(Team.PHOTO, it); onMedia(latest[0]) }
    Column(Modifier.fold()) {
        SectionHead("DETAILS", done = note.isNotBlank() || media.isNotEmpty())
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            DetailChip("✏️ Write", writeOpen, Modifier.weight(1f)) {
                if (writeOpen && note.isBlank()) onWriteOpen(false) else onWriteOpen(true)
            }
            DetailChip("📷 Photo", false, Modifier.weight(1f), pick)
            // 5 Dec (Q1): the whole 🎤 Voice chip records like the Timeline's 🎤: tap = hands free (tap again to send),
            // hold = talk, release sends, slide left cancels, slide up locks. The bar shows above Cancel / Save.
            val rec = rememberVoiceRec(onState = { recording = it }, onRecorded = { b, d -> latest[0] = latest[0] + WindowMedia(Team.VOICE, b, d); onMedia(latest[0]) })
            LocalSheetVoice.current?.let { holder -> SideEffect { holder.value = rec } }
            val density = androidx.compose.ui.platform.LocalDensity.current
            val red = Color(0xFFFF5A5A)
            Row(
                Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (recording) red.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface)
                    .border(1.5.dp, if (recording) red else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                    .voiceRecInput(rec, with(density) { 110.dp.toPx() }, with(density) { 70.dp.toPx() }),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(if (recording) red else Color(0xFF3DD6B5)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Mic, contentDescription = null,
                        tint = if (recording) Color.White else Color(0xFF053D2E), modifier = Modifier.size(15.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    when { !recording -> "Voice"; rec.locked -> "Send ➤"; else -> "Recording" },
                    fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (recording) red else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (writeOpen) {
            androidx.compose.material3.OutlinedTextField(
                value = note,
                onValueChange = onNote,
                trailingIcon = voiceMic(note, onText = onNote),
                placeholder = { Text("More details") },
                maxLines = 5,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).focusRequester(focus),
                shape = RoundedCornerShape(10.dp),
            )
        }
        if (media.isNotEmpty()) FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            media.forEachIndexed { i, m ->
                PickedBar(
                    onOpen = null,
                    onClear = if (m.sentTo.isBlank()) ({ onMedia(media.filterIndexed { j, _ -> j != i }) }) else null,
                    modifier = Modifier,
                    lockedNote = m.sentTo.takeIf { it.isNotBlank() },
                ) {
                    PickedText(if (m.kind == Team.VOICE) "🎤 ${TeamMedia.duration(m.durMs)}" else "📷 Photo", m.sentTo.takeIf { it.isNotBlank() }?.let { "Sent to $it" })
                }
            }
        }
    }
}

/** The big blue WHEN box that holds every time row. */
@Composable
internal fun WhenBox(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(WhenBg)
            .border(1.dp, WhenLine, RoundedCornerShape(14.dp)).padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 8.dp).fold(),
        content = content,
    )
}

/**
 * SET TIME · pick one: the smaller tinted box inside WHEN with In / Best free slots / Recent. Greyed (and not
 * tappable) until [enabled] (a My task's length is picked first).
 */
@Composable
internal fun SetTimeBox(enabled: Boolean, heading: String, onLocked: () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 7.dp).clip(RoundedCornerShape(12.dp)).background(InnerBg)
            .border(1.5.dp, InnerLine, RoundedCornerShape(12.dp))
            .then(if (enabled) Modifier else Modifier.alpha(0.38f))
            .padding(start = 7.dp, end = 7.dp, top = 3.dp, bottom = 7.dp),
    ) {
        Text(heading, maxLines = 2, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp, color = PickedInk, modifier = Modifier.padding(top = 2.dp))
        Box {
            Column(content = content)
            // Greyed: a tap anywhere says what to do first instead of picking.
            if (!enabled) Box(Modifier.matchParentSize().clickable(onClick = onLocked))
        }
    }
}

/** Small brown-when-picked chips (How long, Remind me before), wrapping to a second line. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BrownChips(options: List<Pair<String, Boolean>>, onClick: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, (label, on) ->
            Text(
                label, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                color = if (on) Color.White else cs.onSurface,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) PickBrown else cs.surface)
                    .border(1.5.dp, if (on) PickBrown else cs.outlineVariant, RoundedCornerShape(14.dp))
                    .clickable { onClick(i) }.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

/** One mark in the bottom row: white with a grey border when off, its own colour with ✓ when on. */
@Composable
internal fun RowScope.MarkChip(label: String, on: Boolean, bg: Color, line: Color, ink: Color, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(18.dp))
            .background(if (on) bg else cs.surface)
            .border(1.5.dp, if (on) line else cs.outlineVariant, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (on) "$label ✓" else label, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, color = if (on) ink else cs.onSurface)
    }
}

internal object Marks {
    val pin = Triple(Color(0xFFFFF4CC), Color(0xFFE0A800), Color(0xFF6B5000))
    val urgent = Triple(Color(0xFFFFE5E7), Color(0xFFE5484D), Color(0xFF9B1C24))
    val lock = Triple(Color(0xFFE3E7F5), Color(0xFF1F3A93), Color(0xFF1F3A93))
    val photo = Triple(Color(0xFFE3EEFF), Color(0xFF3D7BD9), Color(0xFF1F4E9A))
}

/** One 2-line time chip at [TimeChipH] (day or "in" over the time), for the Latest row. */
@Composable
internal fun RowScope.TwoLineChip(top: String, main: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val amber = Tones.amber
    Column(
        modifier.weight(1f).chipHeight().clip(RoundedCornerShape(9.dp))
            .background(if (on) SameOrange else amber.bg)
            .border(1.5.dp, SameOrange.copy(alpha = 0.6f), RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(top, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = amber.fg.copy(alpha = 0.8f), maxLines = 1, lineHeight = 10.sp)
        Text(main, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Color(0xFF3A2000) else amber.fg, maxLines = 1, lineHeight = 13.sp)
    }
}

/**
 * PERSON: the four chips (2 rows of 2); once picked they fold into the Picked bar (Google photo for a team member).
 * Tap the bar to pick again, ✕ to clear. [alwaysOpen] (follow-up) shows the chips at once; a My task shows
 * "＋ Add person" first. [locked]: the person can't change (a team task waiting for your check). [below] shows under
 * the bar (notes like "the task goes to his phone").
 */
@Composable
internal fun PersonSection(
    name: String,
    number: String,
    alwaysOpen: Boolean,
    locked: Boolean = false,
    onPicked: (String, String) -> Unit,
    onClear: () -> Unit,
    below: @Composable ColumnScope.() -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    var choosing by remember { mutableStateOf(false) }
    val has = number.isNotBlank()
    Column(Modifier.fold()) {
        SectionHead("PERSON", done = has, hint = if (!alwaysOpen && !has) "optional" else null)
        when {
            has && !choosing -> {
                val member = TeamRepo.memberByNumber(number)
                PickedBar(onOpen = if (locked) null else ({ choosing = true }), onClear = if (locked) null else onClear) {
                    Avatar(name.ifBlank { number }, size = 30.dp, photo = member?.photo.orEmpty())
                    Spacer(Modifier.width(9.dp))
                    PickedText(name.ifBlank { PhoneNo.show(number) }, member?.let { "${it.roleLabel} · Team" } ?: PhoneNo.show(number).takeIf { name.isNotBlank() })
                }
                below()
            }
            alwaysOpen || choosing -> PersonPicker(prompt = null) { n, num -> choosing = false; onPicked(n, num) }
            else -> Text(
                "＋ Add person", color = cs.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(18.dp))
                    .dashedBorder(cs.primary.copy(alpha = 0.55f))
                    .clickable { choosing = true }.padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

/** A dashed rounded outline (＋ Add person, 📅 Pick). */
internal fun Modifier.dashedBorder(color: Color, radius: androidx.compose.ui.unit.Dp = 18.dp) = drawBehind {
    drawRoundRect(
        color = color,
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius.toPx()),
        style = androidx.compose.ui.graphics.drawscope.Stroke(
            width = 1.5.dp.toPx(),
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
        ),
    )
}

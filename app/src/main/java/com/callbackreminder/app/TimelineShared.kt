package com.callbackreminder.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The day a Timeline row belongs to (one small chip above the first row of each day, like WhatsApp). */
class DayChip(val at: Long) {
    val label: String get() = TimelineDates.chip(at)
}

object TimelineDates {
    private val zone get() = ZoneId.systemDefault()
    private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
    private val dayYearFmt = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.getDefault())

    fun day(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

    /** "Today", "Yesterday", else "Wed 28 Oct" (with the year when it is not this year). */
    fun chip(at: Long): String {
        val d = day(at)
        val today = LocalDate.now(zone)
        return when {
            d == today -> "Today"
            d == today.minusDays(1) -> "Yesterday"
            d.year == today.year -> d.format(dayFmt)
            else -> d.format(dayYearFmt)
        }
    }

    /**
     * A line written as "Time moved · Today, 4:00 pm" says "Today" for the day it was written, not for the day it is
     * read: the words are turned into real dates, using the day the line was written ([at]).
     */
    fun unfreeze(text: String, at: Long): String {
        if (at <= 0L || (!text.contains("Today, ") && !text.contains("Tomorrow, ") && !text.contains("Yesterday, "))) return text
        val written = day(at)
        fun name(d: LocalDate) = d.format(dayFmt) + ", "
        return text.replace("Today, ", name(written))
            .replace("Tomorrow, ", name(written.plusDays(1)))
            .replace("Yesterday, ", name(written.minusDays(1)))
    }

    /** 5 Dec: "Sun 6 Dec, 9:00 am → Sun 6 Dec, 5:30 pm" says the date once: "Sun 6 Dec, 9:00 am → 5:30 pm". */
    private val sameDay = Regex("""(?<=^|[·→(] )([^·→(),]+), (\d{1,2}:\d{2}\s?[AaPp]\.?[Mm]\.?) → \1, """)
    fun oneDate(text: String): String = sameDay.replace(text) { m -> "${m.groupValues[1]}, ${m.groupValues[2]} → " }
}

/** [items] in time order with a [DayChip] before the first one of each day. */
fun <T : Any> withDayChips(items: List<T>, at: (T) -> Long): List<Any> {
    val out = ArrayList<Any>(items.size + 4)
    var last: LocalDate? = null
    for (it in items) {
        val d = TimelineDates.day(at(it))
        if (d != last) { out += DayChip(at(it)); last = d }
        out += it
    }
    return out
}

/**
 * 5 Dec: one action line of a Timeline, left-aligned like a log: the time it was done first, in black, then what
 * happened in grey ("5:44 pm  Time moved · Sun 6 Dec, 9:00 am → 5:30 pm"). Day chips stay centred as dividers;
 * notes, photos and voice notes stay as bubbles. Used by every Timeline (task, team task, Helping).
 */
@Composable
fun TimelineLogRow(at: Long, text: String, bad: Boolean = false, note: String = "") {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 1.dp)) {
        // 5 Dec: the words start right after the time (no fixed column, so no empty gap after a short time).
        Text(Fmt.timeOnly(at), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, maxLines = 1, softWrap = false)
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(TimelineDates.oneDate(text), fontSize = 12.5.sp, color = if (bad) cs.error else cs.onSurfaceVariant)
            if (note.isNotBlank()) Text("“$note”", fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, fontSize = 13.sp, color = cs.onSurfaceVariant)
        }
    }
}

@Composable
fun DayChipView(label: String, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
        Text(
            label, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, color = cs.onSurface,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(cs.surfaceVariant).padding(horizontal = 10.dp, vertical = 2.dp),
        )
    }
}

/** The date of the rows now on screen, floating on top while you scroll (the chips themselves scroll with the chat). */
@Composable
fun FloatingDayChip(state: LazyListState, rows: List<Any>, modifier: Modifier = Modifier) {
    val label by remember(rows) {
        derivedStateOf {
            val first = state.firstVisibleItemIndex.coerceIn(0, (rows.size - 1).coerceAtLeast(0))
            (first downTo 0).firstNotNullOfOrNull { (rows.getOrNull(it) as? DayChip)?.label }.orEmpty()
        }
    }
    AnimatedVisibility(
        visible = state.isScrollInProgress && label.isNotEmpty(),
        enter = fadeIn(), exit = fadeOut(), modifier = modifier,
    ) { DayChipView(label) }
}

/** One button of the bar that replaces the Timeline's top while messages are selected. */
class SelAction(val icon: String, val label: String, val run: () -> Unit)

@Composable
fun TimelineSelectionBar(count: Int, actions: List<SelAction>, onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(cs.surfaceVariant).padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Clear selection") }
        Text("$count", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 6.dp).weight(1f))
        actions.forEach { a ->
            Column(
                Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = a.run).padding(horizontal = 9.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(a.icon, fontSize = 17.sp)
                Text(a.label, fontSize = 10.sp, color = cs.onSurfaceVariant)
            }
        }
    }
}

fun copyText(c: Context, text: String) {
    c.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Message", text))
    Toast.makeText(c, "Copied", Toast.LENGTH_SHORT).show()
}

/** Share to WhatsApp or any app: the text, or the photo / voice note as a file. */
fun shareMsg(c: Context, m: TeamMsg) {
    val send = Intent(Intent.ACTION_SEND)
    val data = m.data
    when {
        m.kind == Team.PHOTO && data != null -> send.setType("image/jpeg")
            .putExtra(Intent.EXTRA_STREAM, TeamMedia.shareUri(c, data, "jpg")).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        m.kind == Team.VOICE && data != null -> send.setType("audio/aac")
            .putExtra(Intent.EXTRA_STREAM, TeamMedia.shareUri(c, data, "aac")).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        else -> send.setType("text/plain")
    }
    if (m.text.isNotBlank()) send.putExtra(Intent.EXTRA_TEXT, m.text.substringAfterLast('\n'))
    runCatching { c.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

// ------------------------------------------------------------------ 5 Dec one chat look everywhere (mockup timeline-clickable)

/**
 * For each row, is it the first of a run from one sender? (null sender = a log line or a day chip, never a run.)
 * The first bubble of a run gets the tail and 6 dp above it, the next ones 2 dp, like WhatsApp.
 */
fun <T> runFirsts(rows: List<T>, sender: (T) -> String?): BooleanArray {
    val out = BooleanArray(rows.size)
    var prev: String? = null
    rows.forEachIndexed { i, r -> val s = sender(r); out[i] = s != null && s != prev; prev = s }
    return out
}

/** The space above a Timeline row: 6 dp before the first bubble of a run, 2 dp inside a run, nothing before a line or chip. */
fun chatGap(isBubble: Boolean, first: Boolean): Dp = if (!isBubble) 0.dp else if (first) 6.dp else 2.dp

/**
 * One chat bubble, the same in every Timeline (team task, My task, follow-up, Helping): yours on the right, theirs on
 * the left, at most 80% of the width, 12 dp corners, and a small tail on the first bubble of a run.
 */
@Composable
fun ChatBubbleRow(
    mine: Boolean, tail: Boolean, bg: Color, modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit,
) {
    val side = if (mine) Alignment.CenterEnd else Alignment.CenterStart
    val r = 12.dp
    val cut = if (tail) 3.dp else r
    val shape = if (mine) RoundedCornerShape(topStart = r, topEnd = cut, bottomEnd = r, bottomStart = r)
    else RoundedCornerShape(topStart = cut, topEnd = r, bottomEnd = r, bottomStart = r)
    Box(modifier.fillMaxWidth(), contentAlignment = side) {
        Box(Modifier.fillMaxWidth(0.8f), contentAlignment = side) {
            Column(
                Modifier
                    .drawBehind {
                        if (!tail) return@drawBehind
                        val w = 8.dp.toPx(); val h = 10.dp.toPx(); val o = 1.dp.toPx()
                        val p = Path().apply {
                            if (mine) { moveTo(size.width - o, 0f); lineTo(size.width - o + w, 0f); lineTo(size.width - o, h) }
                            else { moveTo(o - w, 0f); lineTo(o, 0f); lineTo(o, h) }
                            close()
                        }
                        drawPath(p, bg)
                    }
                    .clip(shape).background(bg).padding(horizontal = 8.dp, vertical = 4.dp),
                content = content,
            )
        }
        overlay()
    }
}

/** A bubble's time (and, on yours, its ticks): small, one line. */
@Composable
fun BubbleMeta(at: Long, color: Color, modifier: Modifier = Modifier, ticks: @Composable RowScope.() -> Unit = {}) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(Fmt.timeOnly(at), fontSize = 11.sp, lineHeight = 13.sp, color = color, maxLines = 1, softWrap = false)
        ticks()
    }
}

/**
 * A message's text with its time at the end of the last line when it fits there (WhatsApp), else on its own line
 * below on the right. Right-to-left last lines (Urdu) always put the time below, so it never sits on the words.
 */
@Composable
fun BubbleText(text: AnnotatedString, color: Color, meta: @Composable () -> Unit) {
    val lay = remember { arrayOfNulls<TextLayoutResult>(1) }
    Layout(content = {
        Text(text, color = color, fontSize = 15.sp, lineHeight = 19.5.sp, onTextLayout = { lay[0] = it })
        meta()
    }) { ms, c ->
        val tp = ms[0].measure(c.copy(minWidth = 0))
        val mp = ms[1].measure(Constraints())
        val gap = 8.dp.roundToPx()
        val l = lay[0]
        val last = (l?.lineCount ?: 1) - 1
        val rtl = l != null && l.getParagraphDirection(l.getLineStart(last)) == ResolvedTextDirection.Rtl
        val lastW = l?.let { kotlin.math.ceil(it.getLineRight(last) - it.getLineLeft(last)).toInt() } ?: tp.width
        val inline = !rtl && lastW + gap + mp.width <= c.maxWidth
        val w = (if (inline) maxOf(tp.width, lastW + gap + mp.width) else maxOf(tp.width, mp.width)).coerceAtMost(c.maxWidth)
        val h = if (inline) maxOf(tp.height, mp.height) else tp.height + mp.height
        layout(w, h) {
            tp.place(0, 0)
            mp.place(w - mp.width, h - mp.height)
        }
    }
}

/** A voice note inside a bubble: one width for sent and received (244 dp, less on a narrow screen). */
fun Modifier.bubbleVoice(): Modifier = widthIn(max = 244.dp).fillMaxWidth()

/** A photo inside a bubble: 230 × 160 dp (narrower on a narrow screen), 10 dp corners. */
fun Modifier.bubblePhoto(): Modifier = widthIn(max = 230.dp).fillMaxWidth().height(160.dp).clip(RoundedCornerShape(10.dp))

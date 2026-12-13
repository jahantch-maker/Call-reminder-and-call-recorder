package com.callbackreminder.app

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * 5 Dec (pending-list R, locked with the clickable mockup) The new Home: the RB mark and the full day, search, one
 * notice at a time, the Today ring, the Review card (Needs you rows, Overdue and No date bars, one review button)
 * and This week. Today and This week open "Your days" (Today · Tomorrow · Upcoming).
 */

/**
 * 5 Dec (spacing like the mockup) Text on the new screens takes 1.2 × its size as line height, like the mockup's
 * browser. Without it a small text kept the theme's 24 sp line, which added the extra gaps and made the count pills
 * stand up.
 */
private val Tight = TextStyle(lineHeight = 1.2.em)

@Composable
internal fun TightText(content: @Composable () -> Unit) = ProvideTextStyle(LocalTextStyle.current.merge(Tight), content)

/** The three kinds of task on Home: m My tasks, f Follow-ups, a Assigned to me (a My task a manager gave you). */
internal object HomeKinds {
    fun of(ctx: Context, w: WorkItem, tasks: List<TeamTask>): Char = when (w.kind) {
        WorkItem.Kind.CALL, WorkItem.Kind.TEXT -> 'f'
        WorkItem.Kind.MY_TASK -> if (TeamRepo.activeNow && TeamUi.taskOfMyTask(ctx, w.id, tasks) != null) 'a' else 'm'
        WorkItem.Kind.DOSSIER -> 'd'
    }
}

/** The RB mark (web/logo.svg) in its own blue and the whole day ("Saturday 5 Dec"; "Sat 5 Dec" when that doesn't fit). */
@Composable
internal fun HomeHeader(today: LocalDate) {
    TightText { Row(Modifier.fillMaxWidth().padding(top = 8.dp, start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(
            painterResource(R.drawable.ic_rb_logo), contentDescription = "RB",
            colorFilter = ColorFilter.tint(Color(0xFF005E9A)), modifier = Modifier.size(40.dp).padding(end = 2.dp),
        )
        Spacer(Modifier.width(6.dp))
        var short by remember(today) { mutableStateOf(false) }
        Text(
            today.format(DateTimeFormatter.ofPattern(if (short) "EEE d MMM" else "EEEE d MMM", Locale.getDefault())),
            fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (it.hasVisualOverflow && !short) short = true },
            modifier = Modifier.weight(1f),
        )
        TopActions()
    } }
}

/** One notice on Home ([NoticeSlot]). [hide] null: it can't be put off (data problem, Finish setup). */
internal class HomeNotice(
    val key: String,
    val title: String,
    val sub: String,
    val tone: Int,
    val action: String,
    val onAction: () -> Unit,
    val progress: Float? = null,
    val hide: Boolean = true,
) {
    companion object { const val RED = 0; const val AMBER = 1; const val BLUE = 2 }
}

/** "Later" on a notice: it comes back tomorrow. */
internal object NoticeLater {
    private fun p(c: Context) = c.getSharedPreferences("home_notice", Context.MODE_PRIVATE)
    fun hidden(c: Context, key: String) = p(c).getString(key, null) == LocalDate.now().toString()
    fun later(c: Context, key: String) = p(c).edit().putString(key, LocalDate.now().toString()).apply()
}

/** One notice as a slide of the Home top card ([HomeTopCard]): title, what it is about, its action and Later. */
@Composable
internal fun NoticeBody(n: HomeNotice, modifier: Modifier, onLater: () -> Unit) {
    val dark = LocalDarkTheme.current
    val (bg, line) = when (n.tone) {
        HomeNotice.RED -> if (dark) Color(0xFF3A1E22) to Color(0xFF5A2A30) else Color(0xFFFFF1F1) to Color(0xFFF7D4D5)
        HomeNotice.AMBER -> if (dark) Color(0xFF35290F) to Color(0xFF53401A) else Color(0xFFFFF6E6) to Color(0xFFF3DDB3)
        else -> if (dark) Color(0xFF1C2638) to Color(0xFF2C3A55) else Color(0xFFEEF3FB) to Color(0xFFD6E1F5)
    }
    val cs = MaterialTheme.colorScheme
    val blue = cs.primary
    TightText { Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(bg).border(1.dp, line, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(n.title, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
            if (n.sub.isNotBlank()) Text(n.sub, fontSize = 12.5.sp, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
            n.progress?.let { p ->
                Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(cs.onSurface.copy(alpha = 0.06f))) {
                    Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).fillMaxHeight().background(Color(0xFFE5484D)))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${n.action} ›", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = blue, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = n.onAction).padding(horizontal = 4.dp, vertical = 6.dp))
            if (n.hide) Text("Later", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = cs.onSurfaceVariant, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onLater).padding(horizontal = 4.dp, vertical = 6.dp))
        }
    } }
}

/** A white Home card. */
@Composable
private fun HomeCard(onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick) else Modifier),
    ) { TightText { Column(Modifier.padding(12.dp), content = content) } }
}

@Composable
private fun SeeAll() = Text("See all ›", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)

@Composable
private fun KindKey(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
    }
}

/** Done today of what is due today, per kind. */
internal data class TodayCounts(val m: Pair<Int, Int>, val f: Pair<Int, Int>, val a: Pair<Int, Int>, val d: Pair<Int, Int>, val dosMissed: Int) {
    val done get() = m.first + f.first + a.first + d.first
    val total get() = m.second + f.second + a.second + d.second
}

/** Today: one ring in four colours (My tasks, Follow-ups, Assigned to me, Dossier), a legend and See all ›. */
@Composable
internal fun TodayCard(c: TodayCounts, onOpen: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val parts = listOf(typeColor('m') to c.m.first, typeColor('f') to c.f.first, typeColor('a') to c.a.first, typeColor('d') to c.d.first)
    val track = cs.outlineVariant.copy(alpha = 0.45f)
    HomeCard(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(66.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(66.dp)) {
                    val w = 8.dp.toPx()
                    val sz = Size(size.width - w, size.height - w)
                    val tl = Offset(w / 2, w / 2)
                    drawArc(track, 0f, 360f, false, tl, sz, style = Stroke(w))
                    var start = -90f
                    if (c.total > 0) parts.forEach { (col, v) ->
                        val sweep = 360f * v / c.total
                        if (sweep > 0f) drawArc(col, start, sweep, false, tl, sz, style = Stroke(w, cap = StrokeCap.Butt))
                        start += sweep
                    }
                }
                Text("${c.done}/${c.total}", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Today · done ${c.done} of ${c.total}", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    SeeAll()
                }
                if (c.dosMissed > 0) Text("Dossier: ${c.dosMissed} missed", fontSize = 11.5.sp, color = cs.onSurfaceVariant)
                // The legend: two columns, each line on one line.
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        KindKey(typeColor('m'), "My tasks ${c.m.first}/${c.m.second}")
                        KindKey(typeColor('a'), "Assigned to me ${c.a.first}/${c.a.second}")
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        KindKey(typeColor('f'), "Follow-ups ${c.f.first}/${c.f.second}")
                        KindKey(typeColor('d'), "Dossier ${c.d.first}/${c.d.second}")
                    }
                }
            }
        }
    }
}

/** A Needs you row's colours: bar, tint, ink (light; dark mode derives them from the bar). */
private fun needColors(sec: ReviewSection): Color = when (sec) {
    ReviewSection.STUCK -> Color(0xFFE5484D)
    ReviewSection.MORE_TIME -> Color(0xFFD98A0B)
    ReviewSection.MY_DEADLINE -> Color(0xFFE07A1F)
    ReviewSection.NEW_GIVEN -> Color(0xFF5046E5)
    ReviewSection.SENT_BACK -> Color(0xFFD6457A)
    ReviewSection.REPLIED -> Color(0xFF0E9F87)
    else -> Color(0xFF3B6FD9)
}

/**
 * The Review card: 📋 Review · clear all in one sitting · See all ›, NEEDS YOU rows (only those with something),
 * YOUR TASKS: Overdue and No date with their split bars, and one button: ▶ Start review session, ▶ Continue review
 * session (paused), or ✓ All reviewed today.
 */
@Composable
internal fun ReviewCard(
    resumeKey: Int,
    onOpen: (tab: Int, group: String?) -> Unit,
    onStart: () -> Unit,
    onResume: () -> Unit,
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val dark = LocalDarkTheme.current
    val s by ReviewSession.state.collectAsState()
    val calls by ReminderStore.items.collectAsState()
    val texts = SmsStore.shown(ctx, SmsStore.items.collectAsState().value)
    val sched by ToScheduleStore.items.collectAsState()
    val mine by MyTaskStore.items.collectAsState()
    val teamTasks by TeamRepo.tasks.collectAsState()
    LaunchedEffect(resumeKey) { ReviewSession.init(ctx) }
    val ewV by TeamUi.ewVersion.collectAsState()
    val data = remember(calls, texts, sched, mine, teamTasks, resumeKey, ewV) { ReviewData.build(ctx) }
    val total = remember(data) { ReviewData.queue(ctx, ReviewSession.MODE_ALL).size }
    val needs = ReviewSection.NEEDS_YOU.map { it to data[it].orEmpty() }.filter { it.second.isNotEmpty() }
    // 5 Dec (his choice 1a) 💬 Mentioned you: someone @mentioned you on a Timeline and you haven't opened it since.
    val helpThreads by HelpRepo.threads.collectAsState()
    val helpSeen by HelpRepo.seen.collectAsState()
    val mentions = remember(helpThreads, helpSeen) { TeamRepo.uid?.let { HelpRepo.mentionsForMe(it) }.orEmpty() }
    // 10 Dec (DG-P4) Dossier reasons from the people who report to you, waiting for ✓ Accept or ✗ Reject.
    val dosReasons by DossierReasons.toMe.collectAsState()
    var reasonsOpen by remember { mutableStateOf(false) }
    if (reasonsOpen) DossierReasonsScreen { reasonsOpen = false }
    fun split(secs: List<ReviewSection>) = secs.flatMap { data[it].orEmpty() }.distinctBy { it.key }.map { ReviewData.typeOf(ctx, it, teamTasks) }
    val overdue = remember(data) { split(ReviewData.tabSections(2)) }
    val noDate = remember(data) { split(ReviewData.tabSections(3)) }
    HomeCard {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onOpen(0, null) }.padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("📋 Review", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text("clear all in one sitting", fontSize = 11.5.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f))
            SeeAll()
        }
        SubHead("NEEDS YOU · ${needs.sumOf { it.second.size } + mentions.size + dosReasons.size}")
        if (needs.isEmpty() && mentions.isEmpty() && dosReasons.isEmpty()) Text("✓ Nothing needs you right now", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Tones.done.fg,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp))
        needs.forEach { (sec, list) ->
            val bar = needColors(sec)
            val bg = if (dark) bar.copy(alpha = 0.16f) else lerp(bar, Color.White, 0.9f)
            val fg = if (dark) lerp(bar, Color.White, 0.45f) else lerp(bar, Color.Black, 0.45f)
            val label = "${sec.emoji} ${sec.title}" + if (sec == ReviewSection.STUCK) list.first().chips.firstOrNull()?.let { " · $it needs help" }.orEmpty() else ""
            // 13 Dec (PHONE23) New tasks open My tasks › Assigned to me at the New group.
            NeedRow(label, list.size, bar, bg, fg) {
                if (sec == ReviewSection.NEW_GIVEN) { MyTasksUi.showNew.value = true; TeamUi.request.value = TeamUi.MY_TASKS } else onOpen(1, sec.key)
            }
        }
        if (dosReasons.isNotEmpty()) {
            val bar = if (dark) Color(0xFFFFB066) else Color(0xFFC2660A)
            NeedRow("📋 Dossier reasons to check", dosReasons.size, bar, if (dark) bar.copy(alpha = 0.16f) else lerp(bar, Color.White, 0.9f),
                if (dark) lerp(bar, Color.White, 0.45f) else lerp(bar, Color.Black, 0.45f)) { reasonsOpen = true }
        }
        if (mentions.isNotEmpty()) {
            val bar = if (dark) Color(0xFFB39DFF) else MentionPurple
            NeedRow("💬 Mentioned you", mentions.size, bar, if (dark) bar.copy(alpha = 0.16f) else lerp(bar, Color.White, 0.9f),
                if (dark) lerp(bar, Color.White, 0.45f) else lerp(bar, Color.Black, 0.45f)) {
                // One opens its talk; more open the 🤝 Helping list. Opening a talk clears it from here.
                mentions.singleOrNull()?.let { HelpUi.openThread.value = it.id }
                    ?: run { HelpUi.showList.value = true; TeamUi.request.value = TeamUi.MY_TASKS }
            }
        }
        SubHead("YOUR TASKS")
        Row(Modifier.padding(start = 2.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KindKey(typeColor('m'), "My tasks"); KindKey(typeColor('f'), "Follow-ups"); KindKey(typeColor('a'), "Assigned to me")
        }
        SplitRow("🔴 Overdue", if (dark) Color(0xFFFF8A80) else Color(0xFFE5484D), overdue) { onOpen(2, null) }
        SplitRow("⚪ No date", cs.onSurfaceVariant, noDate) { onOpen(3, null) }
        val paused = s.active
        when {
            paused -> Text(
                "▶ Continue review session · ${s.total - s.handled} left", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFC2660A))
                    .clickable { if (s.status == ReviewSession.Status.PAUSED) ReviewSession.resume(ctx); onResume() }.padding(9.dp),
            )
            total == 0 -> Text(
                "✓ All reviewed today", color = Tones.done.fg, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                maxLines = 1, modifier = Modifier.padding(top = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Tones.done.bg).padding(9.dp),
            )
            else -> Text(
                "▶ Start review session · $total", color = cs.onPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cs.primary)
                    .clickable(onClick = onStart).padding(9.dp),
            )
        }
    }
}

private val MentionPurple = Color(0xFF7B4FD6)

/** One Needs you row: a coloured left edge, the label, its count pill and ›. 5 Dec (his ask) at least 34 dp tall, 6 dp apart. */
@Composable
private fun NeedRow(label: String, count: Int, bar: Color, bg: Color, fg: Color, onClick: () -> Unit) {
    Row(
        Modifier.padding(bottom = 6.dp).fillMaxWidth().heightIn(min = 34.dp).height(IntrinsicSize.Min).clip(RoundedCornerShape(10.dp)).background(bg)
            .clickable(onClick = onClick).padding(end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(bar))
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(vertical = 5.dp))
        Spacer(Modifier.width(6.dp))
        // A wide pill (like the mockup), never taller than it is wide.
        Text("$count", fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(bar).widthIn(min = 22.dp).padding(horizontal = 7.dp))
        Text("  ›", fontSize = 15.sp, color = fg.copy(alpha = 0.6f))
    }
}

@Composable
private fun SubHead(text: String) = Text(
    text, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = 1, modifier = Modifier.padding(start = 2.dp, top = 8.dp, bottom = 5.dp),
)

/** Overdue / No date: name, a bar split My tasks · Follow-ups · Assigned to me, the count and ›. */
@Composable
private fun SplitRow(label: String, color: Color, kinds: List<Char>, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        // 5 Dec (his ask) a bit taller than the Needs you rows: at least 46 dp, 7 dp apart.
        Modifier.padding(bottom = 7.dp).fillMaxWidth().heightIn(min = 46.dp).height(IntrinsicSize.Min).clip(RoundedCornerShape(12.dp)).background(cs.surfaceVariant.copy(alpha = 0.5f))
            .clickable(onClick = onClick).padding(end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(color))
        Spacer(Modifier.width(10.dp))
        Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.widthIn(min = 84.dp))
        Spacer(Modifier.width(8.dp))
        Row(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(cs.outlineVariant.copy(alpha = 0.45f))) {
            listOf('m', 'f', 'a').forEach { k ->
                val n = kinds.count { it == k }
                if (n > 0) Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(typeColor(k)))
            }
        }
        Text("${kinds.size}", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = color, textAlign = TextAlign.End, maxLines = 1,
            modifier = Modifier.widthIn(min = 30.dp).padding(vertical = 8.dp))
        Text("  ›", color = cs.outline)
    }
}

/** This week: 7 days from today, a stacked bar of open tasks per kind, the off day greyed; a tap opens that day. */
@Composable
internal fun WeekStrip(counts: List<Triple<LocalDate, Boolean, List<Char>>>, onDay: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val most = counts.maxOfOrNull { it.third.size }?.coerceAtLeast(1) ?: 1
    val unit = (60f / most).coerceAtMost(7f)
    HomeCard {
        Row(Modifier.fillMaxWidth().height(92.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            counts.forEachIndexed { i, (day, off, kinds) ->
                val busy = i > 0 && kinds.size >= 8
                Column(
                    Modifier.weight(1f).alpha(if (off) 0.35f else 1f).clip(RoundedCornerShape(6.dp))
                        .then(if (off) Modifier else Modifier.clickable { onDay(i) }),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.Bottom),
                ) {
                    Text(if (off) "–" else "${kinds.size}", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                        color = if (busy) Color(0xFFE5484D) else cs.onSurface)
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp)).background(cs.outlineVariant.copy(alpha = 0.45f)).heightIn(min = 4.dp)) {
                        if (!off) listOf('a', 'f', 'm').forEach { k ->
                            val n = kinds.count { it == k }
                            if (n > 0) Box(Modifier.fillMaxWidth().height((n * unit).dp).background(typeColor(k)))
                        }
                    }
                    Text(day.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        color = if (i == 0) cs.primary else cs.onSurfaceVariant)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Your days

/** Which day "Your days" opens on (0 today, 1 tomorrow, 2+ a later day in Upcoming), asked by Home. */
internal object DaysUi {
    val day = kotlinx.coroutines.flow.MutableStateFlow<Int?>(null)
}

/**
 * Your days: Today · Tomorrow · Upcoming, sliding with the finger. Each list is the real cards in time order; a task
 * whose time passed today stays on Today (as overdue) until tomorrow. Upcoming has a heading per date. A day tapped
 * on Home lands on its tab, scrolled to it, with its tasks highlighted.
 */
@Composable
fun DaysScreen(resumeKey: Int, onBack: () -> Unit, onOpenItem: (WorkItem) -> Unit) {
    val ctx = LocalContext.current
    val calls by ReminderStore.items.collectAsState()
    val texts = SmsStore.shown(ctx, SmsStore.items.collectAsState().value)
    val myTasks by MyTaskStore.items.collectAsState()
    val dossier by DossierStore.tasks.collectAsState()
    val records by DossierStore.records.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(resumeKey) { now = System.currentTimeMillis() }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    fun startOf(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
    val open = remember(calls, texts, myTasks, dossier, records, now) {
        Work.open(now, calls, texts, myTasks, dossier, records).filter { !it.inReview && it.at >= startOf(today) }.sortedBy { it.at }
    }
    fun dayOf(w: WorkItem) = Instant.ofEpochMilli(w.at).atZone(zone).toLocalDate()
    val todayList = open.filter { dayOf(it) == today }
    // 13 Dec (PHONE17) DONE TODAY: what the Home ring counts as done (My tasks, follow-ups, dossier ticked today),
    // so the ring and this tab always match.
    val doneToday = remember(calls, texts, myTasks, dossier, records, now) {
        val start = startOf(today)
        val dDay = Dossier.openDay(now)
        myTasks.filter { it.done && it.doneAt >= start }.map { m ->
            WorkItem(WorkItem.Kind.MY_TASK, m.id, m.doneAt, m.createdAt, m.title, "", "", m.name, m.number, false)
        } + entries(calls, texts).filter { !it.open && !it.moved && it.finishedAt >= start }.map { e ->
            if (e.call != null) WorkItem(WorkItem.Kind.CALL, e.call.id, e.finishedAt, e.createdAt, e.person, "", "", e.name, e.number, false)
            else WorkItem(WorkItem.Kind.TEXT, e.text!!.id, e.finishedAt, e.createdAt, e.person, "", "", e.name, e.number, false)
        } + dossier.filter { it.isOn(dDay) && records[DossierStore.key(it.id, dDay)]?.done == true }.map { d ->
            WorkItem(WorkItem.Kind.DOSSIER, d.id, records[DossierStore.key(d.id, dDay)]?.doneAt ?: 0L, d.createdAt, d.title, "", "", "", "", false)
        }.sortedByDescending { it.at }
    }
    val tomorrowList = open.filter { dayOf(it) == today.plusDays(1) }
    val later = open.filter { dayOf(it) > today.plusDays(1) }.groupBy { dayOf(it) }.toSortedMap()
    val snack = remember { SnackbarHostState() }
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    val lists = List(3) { rememberKeptList() }
    var hlDay by remember { mutableStateOf<LocalDate?>(null) }
    val asked by DaysUi.day.collectAsState()
    LaunchedEffect(asked) {
        val i = asked ?: return@LaunchedEffect
        val d = today.plusDays(i.toLong())
        hlDay = d
        val page = i.coerceAtMost(2)
        // 13 Dec (PHONE22) Cleared only at the end, so the scroll to the day is not cancelled.
        try {
            pager.scrollToPage(page)
            if (page == 2) { kotlinx.coroutines.delay(150L); lists[2].revealKey("d-$d") }
        } finally { DaysUi.day.value = null }
    }
    val cs = MaterialTheme.colorScheme
    Scaffold(containerColor = cs.background, snackbarHost = { SwipeSnackbarHost(snack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())) {
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                Text("Your days", fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.ExtraBold)
            }
            UnderlineTabs(
                listOf(UTab("t", "Today", todayList.size), UTab("m", "Tomorrow", tomorrowList.size), UTab("u", "Upcoming", later.values.sumOf { it.size })),
                pager.currentPage, { scope.launch { pager.animateScrollToPage(it) } },
                pos = { pager.currentPage + pager.currentPageOffsetFraction },
            )
            SwipePager(pager, Modifier.fillMaxWidth().weight(1f)) { page ->
                LazyColumn(
                    state = lists[page], modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    fun empty() = item(key = "empty") {
                        Text("Nothing planned", color = cs.onSurfaceVariant, fontSize = 13.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 30.dp))
                    }
                    when (page) {
                        0, 1 -> {
                            val d = today.plusDays(page.toLong())
                            val l = if (page == 0) todayList else tomorrowList
                            val done = if (page == 0) doneToday else emptyList()
                            if (l.isEmpty() && done.isEmpty()) empty()
                            if (l.isNotEmpty()) item(key = "list") {
                                WorkBlock(l, now, showPerson = true, onOpen = onOpenItem, snack = snack,
                                    highlight = if (hlDay == d) l.map { it.key }.toSet() else emptySet())
                            }
                            if (done.isNotEmpty()) {
                                item(key = "done-h") {
                                    Text("DONE TODAY · ${done.size}", fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1, color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, top = 6.dp))
                                }
                                item(key = "done") { WorkBlock(done, now, showPerson = true, onOpen = onOpenItem, snack = snack) }
                            }
                        }
                        else -> {
                            if (later.isEmpty()) empty()
                            later.forEach { (d, l) ->
                                item(key = "d-$d") {
                                    val hl = hlDay == d
                                    Text(
                                        d.format(DateTimeFormatter.ofPattern("EEEE d MMM", Locale.getDefault())) + " · ${l.size}",
                                        fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                                        color = if (hl) cs.primary else cs.onSurface,
                                        modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp))
                                            .background(if (hl) cs.primary.copy(alpha = 0.12f) else Color.Transparent)
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                                item(key = "l-$d") {
                                    WorkBlock(l, now, showPerson = true, onOpen = onOpenItem, snack = snack,
                                        highlight = if (hlDay == d) l.map { it.key }.toSet() else emptySet())
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.callbackreminder.app

import android.content.Context
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * 6 Dec (pending-list MT, locked with the clickable mockup) The Home top card: one card that swipes by finger and by
 * itself, with 📢 announcements (design G "Photo tile"), 🏆 last week's top 3 (Emerald) and the notices. The office
 * sets which cards show, their order and the seconds on the website (Settings › Phone app settings › Home top card).
 */

/** One 📢 announcement from the website (teams/{t}/announce). [to] empty = the whole team. */
internal class Announcement(
    val id: String, val title: String, val body: String, val photo: ByteArray?, val to: List<String>, val till: Long,
    val notify: Boolean, val at: Long, val byUid: String, val byName: String, val seen: Map<String, Long>, val removedAt: Long,
)

internal class TopPerson(val uid: String, val name: String, val photo: String, val rank: Int)

/** The website's Home top card settings (config/home); the defaults match web/announce.js HOME_DEF. */
internal data class HomeCfg(val an: Boolean = true, val tp: Boolean = true, val nt: Boolean = true, val order: List<String> = listOf("an", "tp", "nt"), val secs: Int = 3)

internal class TopWeek(val from: Long, val to: Long, val list: List<TopPerson>)

internal object HomeTop {
    val cfg = MutableStateFlow(HomeCfg())
    /** config/top3: this week's list from [showAt], the week before's until then. */
    val top = MutableStateFlow<Pair<Long, Pair<TopWeek, TopWeek>>?>(null)
    val anns = MutableStateFlow<List<Announcement>>(emptyList())
    private val seenNow = mutableSetOf<String>()

    fun listen(c: Context, team: DocumentReference, me: String): List<ListenerRegistration> {
        val ctx = c.applicationContext
        return listOf(
            team.collection("config").document("home").addSnapshotListener { s, _ ->
                s ?: return@addSnapshotListener
                val order = (s.get("order") as? List<*>).orEmpty().mapNotNull { it as? String }.filter { it in setOf("an", "tp", "nt") }
                cfg.value = HomeCfg(
                    an = s.getBoolean("an") ?: true, tp = s.getBoolean("tp") ?: true, nt = s.getBoolean("nt") ?: true,
                    order = (order + listOf("an", "tp", "nt")).distinct(), secs = ((s.getLong("secs") ?: 3L).toInt()).coerceIn(2, 60),
                )
            },
            team.collection("config").document("top3").addSnapshotListener { s, _ ->
                s ?: return@addSnapshotListener
                fun people(k: String) = (s.get(k) as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.let { m ->
                    TopPerson(m["uid"] as? String ?: "", m["name"] as? String ?: "", m["photo"] as? String ?: "", (m["rank"] as? Number)?.toInt() ?: 0)
                } }.sortedBy { it.rank }
                val from = s.getLong("from") ?: 0L
                val to = s.getLong("to") ?: 0L
                val week = 7 * 24 * 3600_000L
                top.value = if (from == 0L) null else (s.getLong("showAt") ?: 0L) to (TopWeek(from, to, people("list")) to TopWeek(from - week, from, people("prev")))
            },
            team.collection("announce").whereGreaterThan("till", System.currentTimeMillis() - 24 * 3600_000L).addSnapshotListener { s, e ->
                if (e != null || s == null) return@addSnapshotListener
                anns.value = s.documents.map { d ->
                    Announcement(
                        d.id, d.getString("title").orEmpty(), d.getString("body").orEmpty(), (d.get("photo") as? Blob)?.toBytes(),
                        (d.get("to") as? List<*>).orEmpty().mapNotNull { it as? String }, d.getLong("till") ?: 0L, d.getBoolean("notify") ?: false,
                        d.getLong("at") ?: 0L, d.getString("byUid").orEmpty(), d.getString("byName").orEmpty(),
                        (d.get("seen") as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { it to ((v as? Number)?.toLong() ?: 0L) } }.toMap(),
                        d.getLong("removedAt") ?: 0L,
                    )
                }.sortedByDescending { it.at }
                // "Notify now": one notification per announcement (it waits out quiet hours like the other team news).
                if (!s.metadata.isFromCache) CrashLog.guard(ctx, "Announce notify") {
                    val told = TeamLinks.set(ctx, "annTold")
                    mine(me).filter { it.notify && it.byUid != me && it.at > System.currentTimeMillis() - 3 * 24 * 3600_000L && told.add(it.id) }.forEach { a ->
                        TeamSync.notify(ctx, "ann:${a.id}", "📢 ${a.title}".take(80), a.body.ifBlank { "From ${a.byName}" }, mine = null,
                            kind = NotifKind.MESSAGES, web = WebRules.N_NEW_TASK)
                    }
                    TeamLinks.putSet(ctx, "annTold", told)
                }
            },
        )
    }

    /** Live announcements sent to [me] (or to everyone), newest first. */
    fun mine(me: String?, now: Long = System.currentTimeMillis()): List<Announcement> =
        anns.value.filter { it.removedAt == 0L && it.till > now && (it.to.isEmpty() || me in it.to) }

    /** The quiet "seen" for the website's "8 of 10 seen" (once, when its slide shows). */
    fun markSeen(a: Announcement, me: String) {
        if (a.seen.containsKey(me) || !seenNow.add(a.id)) return
        val t = TeamRepo.teamId ?: return
        runCatching { com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("teams").document(t).collection("announce").document(a.id).update("seen.$me", System.currentTimeMillis()) }
    }
}

private val Nastaliq = FontFamily(Font(R.font.noto_nastaliq_urdu))
private val Emerald = Brush.linearGradient(listOf(Color(0xFF0B7A63), Color(0xFF14A38B)))
private val Purple = Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFF7C3AED)))
private val Medal = listOf(Color(0xFFF5C542), Color(0xFFD9DEE8), Color(0xFFE0975B))
private val Ease = CubicBezierEasing(0.22f, 0.8f, 0.24f, 1f)

private fun isUrdu(s: String) = s.any { it in '؀'..'ۿ' || it in 'ݐ'..'ݿ' || it in 'ﭐ'..'﷿' || it in 'ﹰ'..'﻿' }

/** Urdu in Noto Nastaliq with room above and below each line (its tall letters never run into the next line). */
@Composable
private fun AnText(text: String, size: TextUnit, color: Color, weight: FontWeight = FontWeight.Normal, maxLines: Int = Int.MAX_VALUE, modifier: Modifier = Modifier) {
    val ur = isUrdu(text)
    Text(
        text, color = color, fontWeight = weight, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier,
        fontFamily = if (ur) Nastaliq else null, fontSize = if (ur) size * 0.9f else size, lineHeight = if (ur) size * 2.1f else size * 1.3f,
    )
}

private fun slide(a: Announcement?, c: @Composable () -> Unit): Pair<Announcement?, @Composable () -> Unit> = a to c

private fun day(ms: Long, p: String = "EEE d MMM") = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(p, Locale.getDefault()))

/**
 * The Home top card. [notices] are the app's own (data problem, Finish setup, Update ready, tips). The office's
 * Notices switch hides only the ones that can wait: a data problem or Finish setup always shows.
 */
@Composable
internal fun HomeTopCard(notices: List<HomeNotice>) {
    val ctx = LocalContext.current
    val cfg by HomeTop.cfg.collectAsState()
    val top by HomeTop.top.collectAsState()
    val all by HomeTop.anns.collectAsState()
    val me by TeamRepo.me.collectAsState()
    val inTeam = me?.active == true
    var tick by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<Announcement?>(null) }
    val now = remember(all, top, tick) { System.currentTimeMillis() }
    // Each slide with its announcement (null for the others), for the quiet "seen".
    val slides: List<Pair<Announcement?, @Composable () -> Unit>> = remember(cfg, top, all, notices, tick, inTeam, me?.uid) {
        val anns = if (inTeam && cfg.an) HomeTop.mine(me?.uid, now) else emptyList()
        val week = top?.let { (showAt, w) -> if (now >= showAt) w.first else w.second }?.takeIf { inTeam && cfg.tp && it.list.isNotEmpty() }
        val nts = notices.filter { (!it.hide || !NoticeLater.hidden(ctx, it.key)) && (cfg.nt || !it.hide || !inTeam) }
        cfg.order.flatMap { k ->
            when (k) {
                "an" -> anns.map { a -> slide(a) { AnnSlide(a, me?.uid) { open = a } } }
                "tp" -> listOfNotNull(week?.let { w -> slide(null) { TopSlide(w) } })
                else -> nts.map { n -> slide(null) { NoticeBody(n, Modifier.fillMaxSize()) { NoticeLater.later(ctx, n.key); tick++ } } }
            }
        }
    }
    // A new count of cards starts the loop again (its page numbers depend on it).
    if (slides.isNotEmpty()) key(slides.size) { TopCarousel(slides.map { it.second }, cfg.secs) { i ->
        slides.getOrNull(i)?.first?.let { a -> me?.uid?.let { HomeTop.markSeen(a, it) } }
    } }
    open?.let { a -> AnnSheet(a) { open = null } }
}

/**
 * The swiping card: edge to edge so the next card slides in from off the screen (24 dp apart), turns by itself every
 * [secs] (never while a finger is on it), loops round smoothly, and the purple worm dot follows the finger.
 */
@Composable
private fun TopCarousel(slides: List<@Composable () -> Unit>, secs: Int, onShow: (Int) -> Unit) {
    val n = slides.size
    val start = if (n > 1) (Int.MAX_VALUE / 2).let { it - it % n } else 0
    val pager = rememberPagerState(initialPage = start) { if (n > 1) Int.MAX_VALUE else 1 }
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(pager.settledPage, n) { onShow(pager.settledPage % n) }
    if (n > 1) LaunchedEffect(dragged, secs, n, pager.settledPage) {
        if (dragged) return@LaunchedEffect
        delay(secs * 1000L)
        pager.animateScrollToPage(pager.currentPage + 1, animationSpec = tween(550, easing = Ease))
    }
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Column(Modifier.fillMaxWidth()) {
        HorizontalPager(
            pager, pageSpacing = 24.dp, contentPadding = PaddingValues(horizontal = 12.dp), userScrollEnabled = n > 1,
            modifier = Modifier.fillMaxWidth().height((112 * scale).dp).layout { m, c ->
                // Out past the list's 12 dp side padding, to the screen's edges.
                val extra = 24.dp.roundToPx()
                val p = m.measure(c.copy(minWidth = c.maxWidth + extra, maxWidth = c.maxWidth + extra))
                layout(c.maxWidth, p.height) { p.place(-extra / 2, 0) }
            },
        ) { i -> Box(Modifier.fillMaxSize().shadow(1.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp))) { slides[i % n]() } }
        if (n > 1) Dots(n, pager.currentPage + pager.currentPageOffsetFraction)
    }
}

/** Same-size grey dots; the purple one stretches to the next and catches up (the "worm"). */
@Composable
private fun ColumnScope.Dots(n: Int, at: Float) {
    val purple = Color(0xFF4F46E5)
    val grey = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.padding(top = 5.dp).size(width = (n * 15 - 8).dp, height = 7.dp).align(Alignment.CenterHorizontally)) {
        val dot = 7.dp.toPx()
        val step = 15.dp.toPx()
        val r = CornerRadius(dot / 2)
        for (k in 0 until n) drawRoundRect(grey, Offset(k * step, 0f), Size(dot, dot), r)
        val f = ((at % n) + n) % n
        val i = f.toInt()
        val p = f - i
        val to = if (i == n - 1) 0f else (i + 1) * step
        val from = i * step
        val head = from + (to - from) * (p * 2).coerceAtMost(1f)
        val tail = from + (to - from) * (p * 2 - 1).coerceAtLeast(0f)
        drawRoundRect(purple, Offset(minOf(head, tail), 0f), Size(kotlin.math.abs(head - tail) + dot, dot), r)
    }
}

/** 📢 design G "Photo tile": purple with stripes, the photo as a tilted framed tile, a yellow NEW sticker. */
@Composable
private fun AnnSlide(a: Announcement, me: String?, onOpen: () -> Unit) {
    val img = remember(a.photo) { a.photo?.let { TeamMedia.bitmap(it)?.asImageBitmap() } }
    val first = me?.let { a.seen[it] }
    val new = first == null || System.currentTimeMillis() - first < 24 * 3600_000L
    Box(Modifier.fillMaxSize().background(Purple).clickable(onClick = onOpen)) {
        Canvas(Modifier.matchParentSize()) {
            // The stripes: 14 px light, 14 px clear, at 135°.
            val w = 14.dp.toPx()
            var x = -size.height
            while (x < size.width + size.height) {
                drawLine(Color.White.copy(alpha = 0.07f), Offset(x, 0f), Offset(x + size.height, size.height), strokeWidth = w)
                x += w * 2.8f
            }
        }
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(84.dp).rotate(-3f).shadow(6.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp))
                    .background(Color.White).border(3.dp, Color.White, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (img != null) Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().padding(3.dp).clip(RoundedCornerShape(11.dp)))
                else Text("📢", fontSize = 36.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("📢 ANNOUNCEMENT", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp, maxLines = 1)
                AnText(a.title, 15.5.sp, Color.White, FontWeight.ExtraBold, maxLines = 2, modifier = Modifier.padding(end = if (new) 22.dp else 0.dp))
                Text(buildAnnotatedString {
                    append("till ${day(a.till)} · ")
                    withStyle(SpanStyle(color = Color(0xFFFFE27A), fontWeight = FontWeight.ExtraBold)) { append("Read ›") }
                }, color = Color.White.copy(alpha = 0.92f), fontSize = 11.5.sp, maxLines = 1)
            }
        }
        if (new) Text(
            "NEW", color = Color(0xFF3B2A00), fontSize = 11.sp, fontWeight = FontWeight.Black,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp).rotate(4f).shadow(3.dp, RoundedCornerShape(8.dp))
                .background(Color(0xFFFFD43B), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/** 🏆 last week's top 3 in Emerald: Google photo (or the first letter), a big numbered medal, the name. */
@Composable
private fun TopSlide(w: TopWeek) {
    Column(Modifier.fillMaxSize().background(Emerald).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🏆 TOP PERFORMERS", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp, maxLines = 1)
            Spacer(Modifier.weight(1f))
            Text("Last week · ${day(w.from, "d MMM")} – ${day(w.to - 1, "d MMM")}", color = Color.White.copy(alpha = 0.85f), fontSize = 10.5.sp, maxLines = 1)
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
            w.list.take(3).forEach { p ->
                val ring = Medal[(p.rank - 1).coerceIn(0, 2)]
                val name = TeamRepo.member(p.uid)?.first ?: Names.first(p.name) ?: p.name
                Column(Modifier.width(100.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box {
                        Box(Modifier.size(52.dp).border(3.dp, ring, CircleShape).padding(3.dp)) {
                            Avatar(name, 46.dp, TeamRepo.member(p.uid)?.photo?.ifBlank { null } ?: p.photo)
                        }
                        Text(
                            "${p.rank}", color = Color(0xFF2A1B00), fontSize = 15.sp, fontWeight = FontWeight.Black, maxLines = 1,
                            modifier = Modifier.align(Alignment.BottomEnd).offset(x = 10.dp, y = 7.dp).size(26.dp).shadow(2.dp, CircleShape)
                                .background(ring, CircleShape).border(2.dp, Color.White, CircleShape).wrapContentSize(),
                        )
                    }
                    Text(name, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

/** "Read ›": the whole announcement in a sheet; the photo opens full screen to zoom. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnnSheet(a: Announcement, onClose: () -> Unit) {
    val img = remember(a.photo) { a.photo?.let { TeamMedia.bitmap(it)?.asImageBitmap() } }
    var zoom by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            if (img != null && a.photo != null) Box(Modifier.fillMaxWidth().height(190.dp).clickable { zoom = true }) {
                Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Text("Tap to zoom", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).background(Color(0xAA000000), RoundedCornerShape(10.dp)).padding(horizontal = 9.dp, vertical = 3.dp))
            }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("📢 ANNOUNCEMENT", color = Color(0xFF4F46E5), fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.7.sp)
                AnText(a.title, 18.sp, cs.onSurface, FontWeight.ExtraBold)
                Text("From ${Names.first(a.byName) ?: a.byName} · ${day(a.at)} · till ${day(a.till)}", color = cs.onSurfaceVariant, fontSize = 11.5.sp)
                if (a.body.isNotBlank()) AnText(a.body, 14.sp, cs.onSurface, modifier = Modifier.padding(top = 6.dp))
            }
            Button(onClick = onClose, shape = RoundedCornerShape(22.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 18.dp).height(44.dp)) {
                Text("Close", fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
        }
    }
    if (zoom) a.photo?.let { PhotoViewer(listOf(it), onDismiss = { zoom = false }) }
}

/** Settings › Home top card (read only on the phone: the office sets it on the website, for the whole team). */
internal fun homeCardSummary(c: HomeCfg): String {
    val on = c.order.filter { mapOf("an" to c.an, "tp" to c.tp, "nt" to c.nt)[it] == true }
    return if (on.isEmpty()) "Off" else on.joinToString(" · ") { CARD_NAMES.getValue(it) } + " · ${c.secs} s"
}

private val CARD_NAMES = mapOf("an" to "Announcements", "tp" to "Top performers", "nt" to "Notices")

@Composable
internal fun HomeCardInfo(onClose: () -> Unit) {
    val c by HomeTop.cfg.collectAsState()
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text("OK") } },
        title = { Text("Home top card") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                c.order.forEachIndexed { i, k ->
                    val on = mapOf("an" to c.an, "tp" to c.tp, "nt" to c.nt)[k] == true
                    Text("${i + 1}. ${CARD_NAMES.getValue(k)} · ${if (on) "On" else "Off"}", fontWeight = FontWeight.SemiBold)
                }
                Text("Turns to the next card every ${c.secs} seconds. Swipe it with your finger any time.")
                Text("🔒 ${WebRules.setBy()}, for the whole team.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
        },
    )
}

package com.callbackreminder.app

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** ⚠ Stuck and 📷 proof bubbles: the shared red / green tones, right by day and by night. */
private val StuckBg: Color @Composable get() = Tones.red.bg
private val StuckFg: Color @Composable get() = Tones.red.fg
private val ProofBg: Color @Composable get() = Tones.green.bg
private val ProofFg: Color @Composable get() = Tones.green.fg

/** One line of the Timeline: an automatic history line or a message, in time order. */
private sealed class TimelineItem(val at: Long) {
    class Line(at: Long, val text: String) : TimelineItem(at)
    class Msg(val m: TeamMsg) : TimelineItem(m.at)
}

/**
 * A team task's Timeline as a conversation: grey history lines, typed messages, voice notes and photos (yours on
 * the right with WhatsApp ticks, theirs on the left), with ❓ Ask, ⚠ Stuck and 📅 Extend deadline for the person
 * doing it. Everyone on the task sees it; managers above read it.
 */
@Composable
fun TeamTimelineScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val taskId by TeamUi.timelineOf.collectAsState()
    val tasks by TeamRepo.tasks.collectAsState()
    val me = TeamRepo.uid
    // 13 Dec (PHONE21) Leaving the Timeline: the list below lights up this task's card for 1 s.
    DisposableEffect(taskId) {
        val id = taskId
        onDispose { if (id != null) TeamUi.backTo.value = id to System.currentTimeMillis() }
    }
    // 6 Dec Help on the task's own Timeline: a task you were @mentioned on is not in your list; it is read straight from the cloud.
    val listed = tasks.firstOrNull { it.id == taskId }
    var helped by remember(taskId) { mutableStateOf<TeamTask?>(null) }
    DisposableEffect(taskId, listed == null) {
        val reg = if (listed == null) taskId?.let { id -> TeamRepo.watchTask(id) { helped = it } } else null
        onDispose { reg?.remove() }
    }
    val t = listed ?: helped?.takeIf { me != null && (me in it.helpers || me in it.watchers) }
    val helpThreads by HelpRepo.threads.collectAsState()
    // You help on it: ✓ Solved on top, and you write here until you press it (or the task is done).
    val myHelp = helpThreads.firstOrNull { th -> th.key == "t:$taskId" && th.ownerUid != me && th.helper(me)?.solvedAt == 0L && !th.ownerDone }
    var msgs by remember(taskId) { mutableStateOf<List<TeamMsg>?>(null) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var selected by remember(taskId) { mutableStateOf<Set<String>>(emptySet()) }
    var replyTo by remember(taskId) { mutableStateOf<TeamMsg?>(null) }
    var infoOf by remember(taskId) { mutableStateOf<TeamMsg?>(null) }
    var taskFrom by remember(taskId) { mutableStateOf<String?>(null) }
    // v0.53 @mention: ask a team member to help on this task; the helper reads its history and replies in a Help thread.
    val launcher = rememberHelpLauncher(taskId?.let { HelpRef("t:$it", t?.title.orEmpty()) }) {
        t?.events.orEmpty().map { it.at to it.text }
    }
    val helperOnly = listed == null && t != null
    DisposableEffect(taskId, helperOnly) {
        val reg = taskId?.let { id -> TeamRepo.watchMsgs(id, all = helperOnly) { msgs = it } }
        onDispose { reg?.remove(); TeamMedia.stopPlaying() }
    }
    // 10 Dec (PHONE5) One Timeline for the whole chain: the other parts' history lines and messages show here too.
    val chain = rememberChainTasks(t, tasks)
    val chainMsgs = remember(taskId) { androidx.compose.runtime.mutableStateMapOf<String, List<TeamMsg>>() }
    val chainKey = chain.joinToString { it.id + (if (me in it.viewers) "v" else "a") }
    DisposableEffect(chainKey) {
        val regs = chain.map { x -> TeamRepo.watchMsgs(x.id, all = me !in x.viewers) { chainMsgs[x.id] = it } }
        onDispose { regs.forEach { it?.remove() } }
    }
    LaunchedEffect(myHelp?.lastMsgAt) { myHelp?.let { HelpRepo.markSeen(ctx, it) } }
    LaunchedEffect(t?.lastMsgAt, t?.nBy) {
        t?.let {
            TeamSync.markRead(ctx, it.id, maxOf(it.lastMsgAt, 1L))
            if (it.toUid == me) TeamSync.markOpened(ctx, it.id)
        }
    }
    // What you now see goes blue for the sender.
    LaunchedEffect(msgs) { val id = taskId; val list = msgs; if (id != null && list != null && TeamRepo.foreground) TeamRepo.markMsgsSeen(id, list) }

    Box(Modifier.fillMaxSize().background(cs.background)) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        // ← a small TIMELINE label; the task itself is the big heading. A long press selects messages: this bar
        // then takes the place of the label.
        val picked = msgs.orEmpty().filter { it.id in selected }
        if (picked.isNotEmpty()) TimelineSelectionBar(
            count = picked.size,
            actions = buildList {
                val one = picked.singleOrNull()
                val live = picked.filter { !it.isDeleted }
                if (one != null && !one.isDeleted && t != null && (me == t.fromUid || me == t.toUid)) add(SelAction("↩", "Reply") { replyTo = one; selected = emptySet() })
                if (live.any { it.text.isNotBlank() }) add(SelAction("⧉", "Copy") {
                    copyText(ctx, live.filter { it.text.isNotBlank() }.joinToString("\n") { it.text })
                    selected = emptySet()
                })
                if (one != null && !one.isDeleted) add(SelAction("⇪", "Share") { shareMsg(ctx, one); selected = emptySet() })
                if (picked.all { Team.canUndo(it, me) }) add(SelAction("↶", "Undo") {
                    picked.forEach { m -> t?.let { TeamRepo.deleteMsg(it, m) } }
                    selected = emptySet()
                })
                if (one != null && one.fromUid == me && !one.isDeleted) add(SelAction("ⓘ", "Info") { infoOf = one; selected = emptySet() })
                if (one != null && !one.isDeleted && one.text.isNotBlank()) add(SelAction("＋", "Task") { taskFrom = one.text; selected = emptySet() })
            },
            onClose = { selected = emptySet() },
        ) else Row(Modifier.fillMaxWidth().padding(top = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = cs.onBackground) }
            Text("TIMELINE", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
            myHelp?.let { th -> TextButton(onClick = { HelpRepo.solve(th) }) { Text("✓ Solved", fontWeight = FontWeight.Bold) } }
        }
        if (t == null) {
            Text("This task isn't in your team list any more.", modifier = Modifier.padding(16.dp), color = cs.onBackground)
            return@Column
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(t.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, maxLines = 3, overflow = TextOverflow.Ellipsis,
                color = cs.onBackground)
            TeamChipsRow(
                buildList {
                    // PHONE4 The whole chain from the top, the same for everyone; "You" only for you.
                    add(RowChip((if (t.toUid == me) "↘ " else "👤 ") + TeamUi.fullChain(t, me, chain), ChipTone.BLUE))
                    if (t.open) add(
                        if (t.due > 0L) RowChip("📅 Deadline ${TeamUi.shortWhen(t.due)}" + if (t.deadlineLocked) " 🔒" else "", ChipTone.ORANGE)
                        else RowChip((if (t.toUid == me) "📅 Pick your deadline" else "⏳ His deadline?") + if (t.deadline > 0L) " · Latest ${TeamUi.shortWhen(t.deadline)}" else "", ChipTone.ORANGE)
                    )
                    if (t.extCount > 0 && t.open) add(RowChip("Extended ${t.extCount}×", ChipTone.MUTED))
                    if (t.photoProof && t.open) add(RowChip("📷 Photo proof", ChipTone.MUTED))
                    if (t.meeting) add(RowChip("🤝 Meeting", ChipTone.PURPLE))
                    OnTime.chip(t)?.let { add(it) }
                }
            )
            HelpStrip(launcher)
            // v0.44: the other person's 🟢 Active now / Last active, like WhatsApp's line under the name.
            val members by TeamRepo.members.collectAsState()
            members.firstOrNull { it.uid == (if (t.toUid == me) t.fromUid else t.toUid) }?.let { m ->
                Text("${m.first} · ${TeamUi.lastSeenLabel(m)}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            // TP10 Pinned above the talk: the giver answers his outside reason before ticking it Received.
            OutsideReasonBox(t, Modifier.padding(top = 4.dp))
        }
        val fromOf = remember(chain, chainMsgs.toMap()) { chain.flatMap { x -> chainMsgs[x.id].orEmpty().map { it.id to x } }.toMap() }
        val rows = remember(t.events, msgs, chain, fromOf) {
            // One "First seen by …" line per person (it used to come back on every visit), real dates in old lines.
            val seen = HashSet<String>()
            val lines = (t.events + chain.flatMap { it.events }).sortedBy { it.at }.filter { e -> !(e.text.startsWith("Seen by ") || e.text.startsWith("First seen by ")) || seen.add(e.text.removePrefix("First ").replaceFirstChar { c -> c.uppercase() }) }
                .map { TimelineItem.Line(it.at, TimelineDates.unfreeze(TeamRepo.withoutWrongOutside(it.text.let { x -> if (x.startsWith("Seen by ")) "First s" + x.substring(1) else x }), it.at)) }
            withDayChips((lines + (msgs.orEmpty() + chain.flatMap { chainMsgs[it.id].orEmpty() }).map { TimelineItem.Msg(it) }).sortedBy { it.at }) { it.at }
        }
        val items = rows
        val firsts = remember(items) { runFirsts(items) { (it as? TimelineItem.Msg)?.m?.fromUid } }
        // PHONE34 Every part's photos (a passed task's first photos sit on the part above), oldest first, so the
        // tapped one opens and you can swipe through them all.
        val photos = remember(msgs, chainMsgs.toMap()) {
            (msgs.orEmpty() + chain.flatMap { chainMsgs[it.id].orEmpty() }).filter { it.kind == Team.PHOTO && it.data != null }.sortedBy { it.at }
        }
        var viewing by remember { mutableStateOf<Int?>(null) }
        val list = rememberLazyListState()
        LaunchedEffect(items.size) { if (items.isNotEmpty()) list.animateScrollToItem(items.size - 1) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            // 5 Dec WhatsApp spacing: 2 dp inside a run of one person's bubbles, 6 dp before a new run (see chatGap).
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            itemsIndexed(items, key = { _, it ->
                when (it) {
                    is DayChip -> "d${TimelineDates.day(it.at)}"
                    is TimelineItem.Msg -> "m" + it.m.id
                    else -> "l${(it as TimelineItem.Line).at}${it.text.hashCode()}"
                }
            }) { i, item ->
                when (item) {
                    is DayChip -> DayChipView(item.label)
                    is TimelineItem.Line -> TimelineLogRow(item.at, item.text)
                    // A message on another part of the chain: shown with its sender's name, not selectable here.
                    is TimelineItem.Msg -> TeamBubble(fromOf[item.m.id] ?: t, item.m, mine = item.m.fromUid == me, first = firsts[i],
                        modifier = Modifier.padding(top = chatGap(true, firsts[i])),
                        selected = item.m.id in selected, selecting = selected.isNotEmpty(), many = chain.isNotEmpty(),
                        onToggle = { if (item.m.id !in fromOf) selected = if (item.m.id in selected) selected - item.m.id else selected + item.m.id },
                        onPhoto = { viewing = photos.indexOfFirst { p -> p.id == item.m.id }.coerceAtLeast(0) })
                }
            }
            if (msgs == null) item { Text("Loading…", color = cs.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
            item {
                Text("Photos and voice notes are kept ${Team.MEDIA_DAYS} days after the task closes. Text stays.",
                    fontSize = 11.sp, color = cs.outline, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            }
        }
        FloatingDayChip(list, items, Modifier.align(Alignment.TopCenter))
        }
        // 📅 A deadline request waits: the giver approves or keeps the date; he can take it back.
        if (t.asking) TeamExtendRequest(t, me, onAnswered = { msg, before ->
            scope.offerUndoFor(snack, msg, 10L) { TeamRepo.undoDeadline(before) }
        })
        val canTalk = me == t.fromUid || me == t.toUid || myHelp != null || (me != null && me in t.watchers)
        if (canTalk) TeamComposer(t, isDoer = me == t.toUid, replyTo = replyTo, onReplyDone = { replyTo = null }, help = launcher,
            onSent = { id -> id?.let { mid -> scope.offerUndoFor(snack, "Sent", 5L) { TeamRepo.deleteMsgId(t, mid) } } },
            onExtended = { msg, before ->
                scope.offerUndoFor(snack, msg, 10L) { TeamRepo.undoDeadline(before) }
            })
        else Text("Only ${t.fromFirst} and ${t.toFirst} write here. You can read it.", fontSize = 12.sp, color = cs.onSurfaceVariant,
            modifier = Modifier.padding(16.dp))
        infoOf?.let { m -> TeamMsgInfo(t, m) { infoOf = null } }
        taskFrom?.let { txt -> FollowUpDialog(onDismiss = { taskFrom = null }, initialTask = txt) }
        viewing?.let { start ->
            PhotoViewer(photos.mapNotNull { it.data }, start, onDismiss = { viewing = null }) { i -> photos.getOrNull(i)?.takeIf { it.id !in fromOf }?.let { TeamRepo.markPlayed(t.id, it) } }
        }
    }
    SwipeSnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom = 120.dp))
    }
}

@androidx.compose.foundation.layout.ExperimentalLayoutApi
@Composable
private fun TeamChipsFlow(chips: List<RowChip>) {
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        chips.forEach { c -> TeamSmallChip(c) }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun TeamChipsRow(chips: List<RowChip>) = TeamChipsFlow(chips)

@Composable
internal fun TeamSmallChip(c: RowChip) = SmallChip(c)

/** The people a message goes to: the giver and the person doing it, but not its sender. */
private fun recipients(t: TeamTask, m: TeamMsg): List<String> = listOf(t.fromUid, t.toUid).filter { it.isNotEmpty() && it != m.fromUid }.distinct()

/**
 * WhatsApp's ticks on one of your messages: 🕓 not sent yet, ✓ sent, ✓✓ on their phone, blue ✓✓ seen. A photo goes
 * blue once opened full screen; a voice note's ticks go blue when seen and its 🎙 when played (see [playedByAll]).
 */
private fun tickState(t: TeamTask, m: TeamMsg): Pair<Int, Boolean> {
    // N4 A file still waiting in this phone's outbox shows 🕓 too.
    if (m.pending || (m.fname.isNotEmpty() && m.url.isBlank())) return 0 to false
    val to = recipients(t, m)
    if (to.isEmpty()) return 2 to true
    val seen = if (m.kind == Team.PHOTO) to.all { t.playedBy(m, it) } else to.all { t.saw(m, it) || t.playedBy(m, it) }
    val delivered = to.all { (t.msgDel[it] ?: 0L) >= m.at || t.saw(m, it) }
    return (if (delivered || seen) 2 else 1) to seen
}

/** Everyone it went to has played this voice note (its 🎙 goes blue). */
private fun playedByAll(t: TeamTask, m: TeamMsg): Boolean = recipients(t, m).all { t.playedBy(m, it) }

/**
 * One message: yours on the right with time and ticks, theirs on the left (an old ❓ Ask shows as a normal one); ⚠ Stuck red, 📷 proof
 * green; voice with ▶ (🎙 goes blue once played), photos open full screen. Long-press yours for Info per person.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun TeamBubble(
    t: TeamTask, m: TeamMsg, mine: Boolean, first: Boolean, modifier: Modifier = Modifier,
    selected: Boolean, selecting: Boolean, onToggle: () -> Unit, onPhoto: () -> Unit, many: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    // 5 Dec Only two people talk here, so no names: just a label for Stuck, photo proof and the first notes with the task.
    val (bg, label) = when (m.tag) {
        Team.STUCK -> StuckBg to "⚠ ${m.fromFirst} is stuck"
        Team.PROOF -> ProofBg to "📷 Photo proof"
        Team.BRIEF -> (if (mine) cs.primaryContainer else cs.surface) to (if (first) "With the task" else null)
        // 6 Dec once someone helps, 3 or more people talk here: theirs carry the name on the first of a run.
        else -> (if (mine) cs.primaryContainer else cs.surface) to (if (!mine && first && (many || t.helpers.isNotEmpty())) m.fromFirst else null)
    }
    val fg = when (m.tag) { Team.STUCK -> StuckFg; Team.PROOF -> ProofFg; else -> if (mine) cs.onPrimaryContainer else cs.onSurface }
    val metaColor = fg.copy(alpha = 0.7f)
    val (ticks, blue) = if (mine) tickState(t, m) else 0 to false
    val tickMarks: @Composable RowScope.() -> Unit = {
        if (mine) { if (ticks == 0) Text("🕓", fontSize = 10.sp) else TickMarks(ticks == 2, if (blue) Ticks.BLUE else Ticks.GREY) }
    }
    val meta: @Composable () -> Unit = { BubbleMeta(m.at, metaColor, ticks = tickMarks) }
    // The whole row answers a long press (and, once something is selected, a tap): not only the bubble.
    ChatBubbleRow(
        mine, tail = first, bg = bg,
        modifier = modifier.background(if (selected) cs.primary.copy(alpha = 0.18f) else Color.Transparent)
            .combinedClickable(onClick = { if (selecting) onToggle() }, onLongClick = onToggle),
        // Once something is selected every tap on the row picks or drops it, whatever is under the finger.
        overlay = { if (selecting) Box(Modifier.matchParentSize().clickable(onClick = onToggle)) },
    ) {
        label?.let {
            Text(it, fontSize = 11.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.ExtraBold, color = when (m.tag) {
                Team.STUCK, Team.PROOF -> fg; else -> cs.primary
            }, modifier = Modifier.padding(bottom = 2.dp))
        }
        if (m.isDeleted) {
            BubbleText(AnnotatedString("🚫 This message was deleted"), fg.copy(alpha = 0.7f)) { BubbleMeta(m.at, metaColor) }
            return@ChatBubbleRow
        }
        // N4 Shared from WhatsApp.
        if (m.via == "whatsapp") Text("↪ from WhatsApp", fontSize = 11.sp, lineHeight = 14.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, color = metaColor)
        val voiceEnd: @Composable RowScope.() -> Unit = {
            // The bubble's time and ticks share the voice note's time line; your 🎙 goes blue once played.
            Text(Fmt.timeOnly(m.at), fontSize = 11.sp, lineHeight = 13.sp, color = metaColor)
            if (mine) {
                Icon(Icons.Rounded.Mic, contentDescription = if (playedByAll(t, m)) "Played" else "Not played yet",
                    tint = if (playedByAll(t, m)) Ticks.BLUE else Ticks.GREY, modifier = Modifier.padding(start = 3.dp).size(13.dp))
                Spacer(Modifier.width(3.dp))
                tickMarks()
            }
        }
        val stored = m.fname.isNotEmpty() && m.data == null && !m.text.endsWith("(removed after 90 days)")
        val voice = m.kind == Team.VOICE && (m.data != null || stored)
        when {
            stored -> if (m.kind == Team.VOICE) StoredVoice(t, m, fg, voiceEnd) else StoredFile(m, fg, if (selecting) onToggle else null)
            m.kind == Team.VOICE && m.data != null -> VoicePlayer(
                m.id, m.data, m.durMs, m.wave, fg, modifier = Modifier.bubbleVoice(),
                onPlay = { TeamRepo.markPlayed(t.id, m) }, end = voiceEnd,
            )
            m.kind == Team.PHOTO && m.data != null -> {
                val bmp = remember(m.id) { TeamMedia.bitmap(m.data)?.asImageBitmap() }
                if (bmp != null) Image(
                    bmp, contentDescription = "Photo", contentScale = ContentScale.Crop,
                    modifier = Modifier.bubblePhoto().clickable(onClick = if (selecting) onToggle else onPhoto)
                )
            }
            m.kind != Team.TEXT -> Text("(removed after ${Team.MEDIA_DAYS} days)", fontSize = 12.sp, lineHeight = 16.sp, color = metaColor)
        }
        if (m.text.isNotBlank()) {
            // "↩ Name: quoted text" on the first line is a reply: shown as a small quote above the message.
            val quoted = m.text.startsWith("↩ ") && m.text.contains('\n')
            if (quoted) {
                Text(
                    m.text.substringBefore('\n').removePrefix("↩ "), fontSize = 12.sp, lineHeight = 16.sp, color = fg.copy(alpha = 0.75f), maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(vertical = 2.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(fg.copy(alpha = 0.10f)).padding(6.dp),
                )
            }
            val body = mentionStyled(if (quoted) m.text.substringAfter('\n') else m.text, rememberMentionTags(), mentionBlue())
            // A voice note's time is already on its own line; a text's time sits at the end of its last line.
            if (voice) Text(body, color = fg, fontSize = 15.sp, lineHeight = 19.5.sp) else BubbleText(body, fg, meta)
        } else if (!voice) BubbleMeta(m.at, metaColor, Modifier.align(Alignment.End).padding(top = 3.dp), ticks = tickMarks)
    }
}

/** N4 A document or video kept in Storage: icon, name, size (and length); tap opens it in the phone's own app. */
@Composable
private fun StoredFile(m: TeamMsg, fg: Color, onTap: (() -> Unit)?) {
    val ctx = LocalContext.current
    Row(
        Modifier.widthIn(min = 200.dp).clip(RoundedCornerShape(10.dp)).background(fg.copy(alpha = 0.08f))
            .clickable { onTap?.invoke() ?: TeamFiles.open(ctx, m) }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(if (m.kind == Team.VIDEO) "🎬" else "📄", fontSize = 26.sp)
        Column(Modifier.weight(1f, fill = false)) {
            Text(m.fname.ifBlank { "File" }, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(TeamFiles.sizeLabel(m.size), m.durMs.takeIf { it > 0L }?.let { TeamMedia.duration(it) },
                    if (m.url.isBlank()) "uploading…" else if (m.kind == Team.VIDEO) "tap to play" else "tap to open").joinToString(" · "),
                color = fg.copy(alpha = 0.7f), fontSize = 12.sp,
            )
        }
    }
}

/**
 * N4 A voice note from WhatsApp or the phone, kept in Storage. 5 Dec: it looks like every other voice note (▶, wave,
 * speed, time); ▶ loads it, then it plays.
 */
@Composable
private fun StoredVoice(t: TeamTask, m: TeamMsg, fg: Color, end: @Composable RowScope.() -> Unit) {
    val ctx = LocalContext.current
    var bytes by remember(m.id) { mutableStateOf<ByteArray?>(null) }
    var loading by remember(m.id) { mutableStateOf(false) }
    VoicePlayer(
        m.id, bytes, m.durMs, m.wave, fg, modifier = Modifier.bubbleVoice(), onPlay = { TeamRepo.markPlayed(t.id, m) },
        onLoad = if (m.url.isBlank() || loading) null else ({
            loading = true
            TeamFiles.bytes(ctx, m.url) { b ->
                bytes = b
                loading = false
                if (b != null) { TeamMedia.play(ctx, m.id, b); TeamRepo.markPlayed(t.id, m) }
            }
        }),
        status = when { m.url.isBlank() -> "uploading…"; loading -> "loading…"; else -> null },
        end = end,
    )
}

/** WhatsApp's Message info: when it was sent and, per person, delivered / seen / played. */
@Composable
private fun TeamMsgInfo(t: TeamTask, m: TeamMsg, onDismiss: () -> Unit) {
    run {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Message info", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Sent · ${Fmt.dueLabel(m.at)}", fontSize = 14.sp)
                    recipients(t, m).forEach { uid ->
                        val name = TeamRepo.member(uid)?.first ?: if (uid == t.fromUid) t.fromFirst else t.toFirst
                        val seenAt = m.seenBy[uid] ?: if (t.saw(m, uid)) -1L else 0L
                        val playedAt = m.playedBy[uid] ?: if (t.playedBy(m, uid)) -1L else 0L
                        val got = (t.msgDel[uid] ?: 0L) >= m.at || seenAt != 0L
                        Column {
                            Text("👤 $name", fontWeight = FontWeight.Bold)
                            Text(
                                listOfNotNull(
                                    if (got) "✓✓ Delivered" else "✓ Not on his phone yet",
                                    seenAt.takeIf { it != 0L }?.let { "Seen" + if (it > 0L) " " + Fmt.dueLabel(it) else "" },
                                    playedAt.takeIf { it != 0L }?.let { (if (m.kind == Team.VOICE) "Played" else "Opened") + if (it > 0L) " " + Fmt.dueLabel(it) else "" },
                                ).joinToString(" · "),
                                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { onDismiss() }) { Text("OK") } },
        )
    }
}

/**
 * 📅 The open deadline request, above the message box: the giver gets ✓ Approve · Keep date (Undo for 10 s); he
 * sees it waiting with Cancel request.
 */
@Composable
private fun TeamExtendRequest(t: TeamTask, me: String?, onAnswered: (String, TeamTask) -> Unit) {
    val purple = Tones.purple
    val ctx = LocalContext.current
    // 27 Dec The time he asked for has already passed: Approve asks for a new deadline instead of saving a past one.
    var pickNew by remember(t.id) { mutableStateOf(false) }
    if (pickNew) TimePickerDialog(
        title = "Approve with a new deadline",
        selected = null,
        note = "${TeamUi.shortWhen(t.moreDue)} has already passed. Pick a new deadline.",
        onPick = { ms ->
            pickNew = false
            if (ms <= System.currentTimeMillis()) {
                Toast.makeText(ctx, "Pick a time that has not passed yet", Toast.LENGTH_SHORT).show()
                return@TimePickerDialog
            }
            val before = t
            TeamRepo.answerMoreTime(t, true, ms)
            onAnswered("Approved · ${TeamUi.shortWhen(ms)}", before)
        },
        onDismiss = { pickNew = false },
    )
    Surface(color = purple.bg, contentColor = purple.fg, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                (if (t.fromUid == me) "📅 ${t.toFirst} asks to extend · " else "📅 You asked · ") +
                    "${TeamUi.shortWhen(t.due)} → ${TeamUi.shortWhen(t.moreDue)}" + if (t.moreReason.isNotBlank()) " · “${t.moreReason}”" else "",
                fontWeight = FontWeight.Bold, fontSize = 13.sp, color = purple.fg,
            )
            if (t.fromUid == me) { if (TeamAccess.ok("approveExt")) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BarSlot(Icons.Rounded.Check, "Approve", Tones.done.pair, {
                    if (t.moreDue <= System.currentTimeMillis()) { pickNew = true; return@BarSlot }
                    val before = t
                    TeamRepo.answerMoreTime(t, true)
                    onAnswered("Approved · ${TeamUi.shortWhen(t.moreDue)}", before)
                }, true, Modifier.weight(1f))
                BarSlot(Icons.Rounded.Close, "Keep date", chipColors(ChipTone.ORANGE), {
                    val before = t
                    TeamRepo.answerMoreTime(t, false)
                    onAnswered("Kept ${TeamUi.shortWhen(t.due)}", before)
                }, true, Modifier.weight(1f))
            } } else Text(
                "Cancel request", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                modifier = Modifier.clickable { TeamRepo.cancelMore(t) }.padding(vertical = 4.dp)
            )
        }
    }
}

/**
 * The message bar, two rows. Top: ⚠ Stuck · 📅 Extend deadline for the person doing it (❓ Ask removed 27 Nov: a message,
 * or @ for someone else, does the same). Bottom: type and ➤, or hold 🎤 for a voice note (up to 2 min). Tap ⚠, then
 * type or hold 🎤: a reason is needed, and the task is paused until the giver answers.
 */
@Composable
private fun TeamComposer(
    t: TeamTask, isDoer: Boolean, replyTo: TeamMsg?, onReplyDone: () -> Unit, onSent: (String?) -> Unit,
    onExtended: (String, TeamTask) -> Unit, help: HelpLauncher? = null,
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var text by remember(t.id) { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue()) }
    var tag by remember(t.id) { mutableStateOf("") }
    // 10 Dec (PHONE6) Opened from "Can't send it back up": start with ⚠ Stuck, or with @ to pick who to mention.
    LaunchedEffect(t.id) {
        when (TeamUi.startTag.value) {
            Team.STUCK -> if (isDoer) tag = Team.STUCK
            "@" -> text = androidx.compose.ui.text.input.TextFieldValue("@", androidx.compose.ui.text.TextRange(1))
        }
        TeamUi.startTag.value = ""
    }
    var recording by remember { mutableStateOf(false) }
    var extendPick by remember { mutableStateOf(false) }
    var extendTo by remember { mutableStateOf<Long?>(null) }
    // PH1 Each photo goes with its own caption straight from the editor's Send ➤ (no second window).
    val pickPhoto = rememberTeamAttach(t) { bytes, caption ->
        if (TeamRepo.send(t, Team.PHOTO, caption, tag, bytes)) onSent(TeamRepo.lastSentId)
        tag = ""
    }
    val other = if (isDoer) t.fromFirst else t.toFirst

    // A reply starts with its quote ("↩ Name: text"), which the bubble shows as a small quote above the message.
    fun quote(): String = replyTo?.let { r ->
        val said = when { r.text.isNotBlank() -> r.text.substringAfterLast('\n'); r.kind == Team.VOICE -> "🎤 Voice note"; else -> "📷 Photo" }
        "↩ ${r.fromFirst}: ${said.take(80)}\n"
    }.orEmpty()

    fun sendText() {
        if (text.text.isBlank()) return
        // v0.54 Tagged people are asked to help and get the message; it also goes on this Timeline as usual.
        help?.sendTagged(ctx, text.text.trim())
        if (TeamRepo.send(t, Team.TEXT, quote() + text.text, tag)) { text = androidx.compose.ui.text.input.TextFieldValue(); tag = ""; onReplyDone(); onSent(TeamRepo.lastSentId) }
        else Toast.makeText(ctx, "Couldn't send: check Settings › Team", Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxWidth().background(cs.surface)) {
        MentionPanel(help, text) { text = it }
        replyTo?.let { r ->
            Row(Modifier.fillMaxWidth().background(cs.surfaceVariant).padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "↩ Replying to ${r.fromFirst}: " + r.text.ifBlank { if (r.kind == Team.VOICE) "🎤 Voice note" else "📷 Photo" }.substringAfterLast('\n'),
                    fontSize = 13.sp, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onReplyDone, modifier = Modifier.size(28.dp)) { Icon(Icons.Rounded.Close, contentDescription = "Cancel reply", modifier = Modifier.size(16.dp)) }
            }
        }
        if (tag.isNotEmpty() || recording) {
            Row(
                Modifier.fillMaxWidth().background(if (tag == Team.STUCK) StuckBg else cs.surfaceVariant)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                var secs by remember { mutableLongStateOf(0L) }
                LaunchedEffect(recording) { while (recording) { secs = TeamMedia.elapsedMs() / 1000; delay(250) } }
                Text(
                    when {
                        recording -> "🔴 ${TeamMedia.duration(secs * 1000)} · max 2:00"
                        else -> "⚠ Stuck · say why (type it or tap 🎤) · the task pauses until ${t.fromFirst} answers"
                    },
                    color = if (tag == Team.STUCK) StuckFg else cs.onSurface,
                    fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f)
                )
                if (!recording) TextButton(onClick = { tag = "" }) { Text("✕ cancel", color = cs.onSurface) }
            }
        }
        // Top row (the person doing it): ⚠ Stuck · 📅 Extend deadline.
        if (isDoer && t.open) Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            TeamTagButton("⚠ Stuck", StuckFg, tag == Team.STUCK) { tag = if (tag == Team.STUCK) "" else Team.STUCK }
            TeamTagButton("📅 Extend deadline", Tones.purple.fg, false, enabled = t.due > 0L && !t.asking) { extendPick = true }
        }
        // The same message bar as the task Timeline and the Help chat (WhatsApp style, one slim row).
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            ChatPill(text, { text = it }, "Message $other…", Modifier.weight(1f)) {
                voiceMic(text.text, small = true) { text = TextFieldValue(it, TextRange(it.length)) }?.invoke()
                HelpAtButton(help) { text = insertAtSign(text) }
            }
            Spacer(Modifier.width(6.dp))
            ChatAttachButton(Icons.Rounded.PhotoCamera, "Add a photo", pickPhoto)
            Spacer(Modifier.width(6.dp))
            if (text.text.isNotBlank()) {
                ChatSendButton(onClick = { sendText() })
            } else {
                TeamHoldToRecord(
                    onState = { recording = it },
                    onRecorded = { bytes, dur ->
                        if (TeamRepo.send(t, Team.VOICE, "", tag, bytes, dur)) onSent(TeamRepo.lastSentId)
                        tag = ""
                    },
                    size = 44.dp,
                )
            }
        }
    }
    // 📅 Extend deadline: the same time grid (no IN row), then why.
    if (extendPick) {
        TimePickerDialog(
            title = "Extend deadline",
            selected = null,
            onPick = { ms -> extendPick = false; extendTo = ms },
            onDismiss = { extendPick = false },
        )
    }
    extendTo?.let { ms ->
        val free = t.extCount < t.freeExt
        TeamReasonDialog(
            title = "📅 Extend deadline",
            body = "${TeamUi.shortWhen(t.due)} → ${TeamUi.shortWhen(ms)}" + if (free) "\nMoves at once (${t.freeExt - t.extCount} free left)." else "\n${t.fromFirst} approves or keeps the date.",
            quick = listOf("Waiting for material", "Vendor late", "More work than planned", "Site not ready"),
            button = if (free) "Extend" else "Ask ${t.fromFirst}",
            onDismiss = { extendTo = null },
        ) { reason, extras ->
            extendTo = null
            if (ms <= t.due) {
                Toast.makeText(ctx, "Pick a time after ${TeamUi.shortWhen(t.due)}", Toast.LENGTH_SHORT).show()
                return@TeamReasonDialog
            }
            val before = t
            val moved = TeamRepo.extend(t, ms, reason)
            sendExtras(t, extras)
            onExtended(if (moved) "Deadline · ${TeamUi.shortWhen(ms)}" else "Asked ${t.fromFirst} · ${TeamUi.shortWhen(ms)}", before)
        }
    }
}

@Composable
private fun TeamTagButton(label: String, color: Color, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val c = if (enabled) color else MaterialTheme.colorScheme.outline
    Surface(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(20.dp),
        color = if (on) c.copy(alpha = 0.25f) else Color.Transparent, border = BorderStroke(1.dp, c),
    ) {
        Text(label, color = c, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
    }
}


/**
 * Camera or gallery, then the markup editor; each photo comes back shrunk to about 150 KB with its marks on it.
 * With [multi] the gallery lets several photos be picked at once. Returns what opens the choice.
 */
@Composable
internal fun rememberTeamPhotoPicker(multi: Boolean = false, send: Boolean = false, onPhoto: (ByteArray) -> Unit): () -> Unit {
    var choose by remember { mutableStateOf(false) }
    val (openCamera, openGallery) = rememberTeamPhotoSources(multi, send, onPhoto = onPhoto)
    if (choose) {
        AlertDialog(
            onDismissRequest = { choose = false },
            title = { Text("Add a photo") },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { choose = false; openCamera() }, modifier = Modifier.weight(1f).height(72.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
                            Text("Camera")
                        }
                    }
                    OutlinedButton(onClick = { choose = false; openGallery() }, modifier = Modifier.weight(1f).height(72.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.Image, contentDescription = null)
                            Text("Gallery")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choose = false }) { Text("Cancel") } },
        )
    }
    return { choose = true }
}

/**
 * Camera and Gallery as two separate openers; both go through the markup editor (PHONE2 windows show them as two buttons).
 * 7 Dec PH1 (WhatsApp style): with [multi] the Gallery picks up to 10 at once and the editor's ＋ adds more (Camera or
 * Gallery) while it is open; [send] makes its button "Send ➤ N"; with [onCaptioned] each photo gets its own caption there.
 */
@Composable
internal fun rememberTeamPhotoSources(
    multi: Boolean = false, send: Boolean = false, onCaptioned: ((ByteArray, String) -> Unit)? = null, onPhoto: (ByteArray) -> Unit,
): Pair<() -> Unit, () -> Unit> {
    val ctx = LocalContext.current
    var busy by remember { mutableStateOf<List<Uri>?>(null) }
    var toEdit by remember { mutableStateOf<List<ByteArray>?>(null) }
    var more by remember { mutableStateOf(false) }
    // PHONE37 The camera always saves to the same file, so its photo is found even when Android closed the app while
    // the camera was open (the remembered address was lost and the photo silently never came). A photo the camera
    // wrote counts even if it answered "not ok"; a "taken" with no photo says so.
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (TeamMedia.cameraTaken(ctx)) busy = listOf(TeamMedia.cameraUri(ctx))
        else if (ok) Toast.makeText(ctx, "The camera didn't give the photo back. Please take it again", Toast.LENGTH_LONG).show()
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) busy = listOf(uri)
    }
    val galleryMany = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        if (uris.isNotEmpty()) busy = uris
    }
    busy?.let { uris ->
        LaunchedEffect(uris) {
            val all = withContext(Dispatchers.IO) { uris.mapNotNull { TeamMedia.shrink(ctx, it) } }
            busy = null
            // Added with ＋ while the editor is open: they join its strip.
            if (all.isNotEmpty()) toEdit = toEdit?.let { it + all } ?: all
            else Toast.makeText(ctx, "Couldn't read that photo", Toast.LENGTH_SHORT).show()
        }
    }
    val camera0: () -> Unit = {
        runCatching {
            camera.launch(TeamMedia.cameraUri(ctx, fresh = true))
        }.onFailure { Toast.makeText(ctx, "No camera app found", Toast.LENGTH_SHORT).show() }
    }
    val gallery0: () -> Unit = {
        val only = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        if (multi) galleryMany.launch(only) else gallery.launch(only)
    }
    toEdit?.let { list ->
        PhotoMarkupEditor(list, onCancel = { toEdit = null }, onDone = { done ->
            toEdit = null
            done.forEach { (b, c) -> if (onCaptioned != null) onCaptioned(b, c) else onPhoto(b) }
        }, send = send, captions = onCaptioned != null, onAdd = if (multi) ({ more = true }) else null)
    }
    if (more) AlertDialog(
        onDismissRequest = { more = false },
        title = { Text("Add photos") },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { more = false; camera0() }, modifier = Modifier.weight(1f).height(72.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
                        Text("Camera", maxLines = 1)
                    }
                }
                OutlinedButton(onClick = { more = false; gallery0() }, modifier = Modifier.weight(1f).height(72.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.Image, contentDescription = null)
                        Text("Gallery", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { more = false }) { Text("Cancel") } },
    )
    return camera0 to gallery0
}

/** The photo with a caption box before it goes (Send, or Send Done for photo proof). */
@Composable
internal fun TeamPhotoCaptionDialog(
    bytes: ByteArray, title: String, button: String, body: String? = null, onRetake: (() -> Unit)? = null,
    onDismiss: () -> Unit, onSend: (String) -> Unit,
) {
    var caption by remember { mutableStateOf("") }
    val bmp = remember(bytes) { TeamMedia.bitmap(bytes)?.asImageBitmap() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                body?.let { Text(it) }
                if (bmp != null) Image(bmp, contentDescription = "Photo", contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)))
                Text("Preview from this phone · goes up when data is on", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                onRetake?.let { TextButton(onClick = it) { Text("📷 Retake / Gallery") } }
                OutlinedTextField(caption, { caption = it }, label = { Text("Caption") }, trailingIcon = voiceMic(caption) { caption = it },
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), maxLines = 3)
            }
        },
        confirmButton = { Button(onClick = { onSend(caption) }) { Text(button) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * ✅ Done with photo: for a task given with 📷 Photo proof needed. The photo goes on the Timeline, then Done.
 */
@Composable
internal fun TeamDoneWithPhoto(t: TeamTask, myTaskId: Long?, onDismiss: () -> Unit) {
    var photo by remember { mutableStateOf<ByteArray?>(null) }
    val pick = rememberTeamPhotoPicker { photo = it }
    LaunchedEffect(Unit) { pick() }
    val bytes = photo
    if (bytes == null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("📷 Photo proof needed") },
            text = { Text("${t.fromFirst} asked for a photo with “${t.title}”. Take one or pick it from the gallery.") },
            confirmButton = { Button(onClick = pick) { Text("Add photo") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        )
    } else {
        TeamPhotoCaptionDialog(
            bytes, title = "📷 Photo proof needed", button = "✓ Send Done",
            body = "${t.fromFirst} asked for a photo with ${t.title}.", onRetake = { photo = null; pick() },
            onDismiss = onDismiss,
        ) { caption ->
            TeamRepo.send(t, Team.PHOTO, caption, Team.PROOF, bytes)
            val sent = TeamRepo.tasks.value.firstOrNull { it.id == t.id } ?: t
            TeamRepo.markDone(sent)
            myTaskId?.let { MyTaskStore.setDone(it, true, force = true) }
            onDismiss()
        }
    }
}

/** A photo or voice note added in New follow-up, sent as the task's brief on the Timeline once it is given. */
data class TeamAttach(val kind: String, val data: ByteArray, val durMs: Long = 0L, val caption: String = "")

/** PHONE2: each voice note and photo (with its caption) goes on the task's Timeline, in the order they were added. */
internal fun sendExtras(t: TeamTask, extras: List<TeamAttach>) =
    extras.forEach { a -> TeamRepo.send(t, a.kind, a.caption, data = a.data, durMs = a.durMs) }

/**
 * PHONE2 (mockup v10-return A): 📷 Camera · 🖼 Gallery · the green 🎤 (hold, or tap for hands free) under the reason.
 * As many voice notes and photos as needed; each photo has a caption, each item a ✕. Used by Return, Send back, Extend deadline.
 */
@Composable
internal fun TeamExtrasBlock(extras: List<TeamAttach>, onChange: (List<TeamAttach>) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var recording by remember { mutableStateOf(false) }
    val latest = remember { arrayOf(extras) }
    latest[0] = extras
    val add: (TeamAttach) -> Unit = { a -> latest[0] = latest[0] + a; onChange(latest[0]) }
    val (camera, gallery) = rememberTeamPhotoSources(multi = true, onCaptioned = { b, c -> add(TeamAttach(Team.PHOTO, b, caption = c)) }) { add(TeamAttach(Team.PHOTO, it)) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (extras.isNotEmpty()) Surface(shape = RoundedCornerShape(14.dp), color = cs.surfaceVariant) {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                extras.forEachIndexed { i, a ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (a.kind == Team.VOICE) {
                            VoicePlayer("extra-${System.identityHashCode(a.data)}", a.data, a.durMs, "", cs.onSurface, Modifier.weight(1f), button = 32.dp)
                        } else {
                            val bmp = remember(a.data) { TeamMedia.bitmap(a.data)?.asImageBitmap() }
                            if (bmp != null) Image(bmp, contentDescription = "Photo", contentScale = ContentScale.Crop,
                                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)))
                            OutlinedTextField(a.caption, { c -> onChange(extras.mapIndexed { j, x -> if (j == i) x.copy(caption = c) else x }) },
                                placeholder = { Text("Caption (optional)") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), maxLines = 2)
                        }
                        IconButton(onClick = { onChange(extras.filterIndexed { j, _ -> j != i }) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = if (a.kind == Team.VOICE) "Remove voice note" else "Remove photo", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.FilledTonalButton(onClick = camera, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Camera", maxLines = 1)
            }
            androidx.compose.material3.FilledTonalButton(onClick = gallery, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Gallery", maxLines = 1)
            }
            TeamHoldToRecord(onState = { recording = it }, onRecorded = { b, d -> add(TeamAttach(Team.VOICE, b, d)) }, size = 44.dp)
        }
        Text(
            if (recording) "🔴 Recording… max 2:00" else "Hold 🎤 to record, or tap it for hands free (same as the Timeline). Add as many voice notes and photos as you need.",
            fontSize = 12.sp, color = if (recording) Color(0xFFFF5A5A) else cs.onSurfaceVariant,
        )
    }
}

/** ATTACH in FOR <NAME>: 📷 photo, hold 🎤 for a voice note; what is added shows as small chips with ✕. */
@Composable
internal fun TeamAttachRow(attach: List<TeamAttach>, onAttach: (List<TeamAttach>) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var recording by remember { mutableStateOf(false) }
    val latest = remember { arrayOf(attach) }
    latest[0] = attach
    val pick = rememberTeamPhotoPicker(multi = true) { latest[0] = latest[0] + TeamAttach(Team.PHOTO, it); onAttach(latest[0]) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ChipHeading("ATTACH", modifier = Modifier.align(Alignment.CenterVertically))
        TextButton(onClick = pick, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("📷 Photo") }
        TeamHoldToRecord(onState = { recording = it }, onRecorded = { b, d -> latest[0] = latest[0] + TeamAttach(Team.VOICE, b, d); onAttach(latest[0]) }, size = 34.dp)
        Text(if (recording) "Recording…" else "tap 🎤", fontSize = 12.sp,
            color = if (recording) Color(0xFFFF5A5A) else cs.onSurfaceVariant)
    }
    if (attach.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        attach.forEachIndexed { i, a ->
            Surface(shape = RoundedCornerShape(10.dp), color = Color.Transparent, border = BorderStroke(1.dp, cs.outline)) {
                Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (a.kind == Team.VOICE) "🎤 ${TeamMedia.duration(a.durMs)}" else "📷 Photo", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = { onAttach(attach.filterIndexed { j, _ -> j != i }) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

/**
 * 📷 photo proof for a team Dossier block: shown over any screen when such a block is ticked. The photo goes to
 * the Owner, then the tick goes through (its time is the tick time).
 */
@Composable
fun TeamDossierProofHost() {
    val ctx = LocalContext.current
    val ask by TeamDossier.asking.collectAsState()
    val (id, date) = ask ?: return
    val t = DossierStore.get(id)
    if (t == null) {
        LaunchedEffect(ask) { TeamDossier.asking.value = null }
        return
    }
    var photo by remember(ask) { mutableStateOf<ByteArray?>(null) }
    val pick = rememberTeamPhotoPicker { photo = it }
    val close = { TeamDossier.asking.value = null }
    val bytes = photo
    if (bytes == null) {
        AlertDialog(
            onDismissRequest = close,
            title = { Text("📷 ${t.title} · photo proof") },
            text = { Text("${TeamDossier.ownerFirst()} asked for a photo to tick ${t.title}. Take one or pick it from the gallery.") },
            confirmButton = { Button(onClick = pick) { Text("Add photo") } },
            dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
        )
    } else {
        TeamPhotoCaptionDialog(
            bytes, title = "📷 ${t.title} · photo proof", button = "✓ Tick",
            body = "${TeamDossier.ownerFirst()} asked for a photo to tick ${t.title}.", onRetake = { photo = null; pick() },
            onDismiss = close,
        ) { caption ->
            if (TeamDossier.sendProof(ctx, id, date, TeamDossier.PHOTO, bytes, caption)) {
                if (!DossierStore.tick(id, date)) Toast.makeText(ctx, "This day is locked in History", Toast.LENGTH_SHORT).show()
                TaskAlarms.cancelDossierNotification(ctx, id)
            } else Toast.makeText(ctx, "Couldn't send the photo", Toast.LENGTH_SHORT).show()
            close()
        }
    }
}

/**
 * 10 Dec (PHONE5) The other parts of [t]'s chain (the task it was passed on from, and the one it was passed on to,
 * all the way up and down): from this phone's list, else read from the cloud. Tasks split before the chain was kept
 * on the task are matched by who passed it on and the same wording.
 */
@Composable
private fun rememberChainTasks(t: TeamTask?, listed: List<TeamTask>): List<TeamTask> {
    val fetched = remember(t?.id) { androidx.compose.runtime.mutableStateMapOf<String, TeamTask>() }
    if (t == null) return emptyList()
    fun find(id: String) = listed.firstOrNull { it.id == id } ?: fetched[id]
    fun oldUp(x: TeamTask) = if (x.parentId.isNotEmpty()) null else
        listed.firstOrNull { p -> p.id != x.id && p.toUid == x.fromUid && p.passedTo.isNotBlank() && p.title.trim() == x.title.trim() && p.createdAt <= x.createdAt }
    fun oldDown(x: TeamTask) = if (x.childId.isNotEmpty() || x.passedTo.isBlank()) null else
        listed.firstOrNull { c -> c.id != x.id && c.fromUid == x.toUid && c.parentId.isEmpty() && c.title.trim() == x.title.trim() && c.createdAt >= x.createdAt }
    val out = ArrayList<TeamTask>()
    val seen = hashSetOf(t.id)
    val remote = sortedSetOf<String>()
    val queue = ArrayDeque(listOf(t))
    while (queue.isNotEmpty() && seen.size < 12) {
        val x = queue.removeFirst()
        listOf(x.parentId, x.childId).filter { it.isNotEmpty() && it !in seen }.forEach { id ->
            seen += id
            if (listed.none { it.id == id }) remote += id
            find(id)?.let { out += it; queue += it }
        }
        listOfNotNull(oldUp(x), oldDown(x)).filter { seen.add(it.id) }.forEach { out += it; queue += it }
    }
    DisposableEffect(remote.joinToString()) {
        val regs = remote.map { id -> TeamRepo.watchTask(id) { it?.let { y -> fetched[id] = y } } }
        onDispose { regs.forEach { it?.remove() } }
    }
    return out.sortedBy { it.createdAt }
}

package com.callbackreminder.app

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One note on your own task: typed text, a voice note or a photo. On an own My task (not 🔒 Private) or a follow-up it also shows on the website (OwnNotes); otherwise it stays on this phone. */
data class TaskNote(val at: Long, val kind: String, val text: String = "", val file: String = "", val durMs: Long = 0L, val wave: String = "")

/** Private notes per task ("l:<link>" for a follow-up, "m:<id>" for a My task), with their voice and photo files. */
object TaskNotes {
    const val TEXT = "text"
    const val VOICE = "voice"
    const val PHOTO = "photo"

    private fun p(c: Context) = c.getSharedPreferences("task_notes", Context.MODE_PRIVATE)
    private fun dir(c: Context) = File(c.filesDir, "task_notes").apply { mkdirs() }

    fun list(c: Context, key: String): List<TaskNote> = runCatching {
        val a = JSONArray(p(c).getString(key, "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            TaskNote(o.optLong("at"), o.optString("k"), o.optString("t"), o.optString("f"), o.optLong("d"), o.optString("w"))
        }
    }.getOrDefault(emptyList())

    fun add(c: Context, key: String, n: TaskNote, bytes: ByteArray? = null) {
        val note = if (bytes != null) {
            val f = File(dir(c), "${System.currentTimeMillis()}.${if (n.kind == PHOTO) "jpg" else "aac"}")
            f.writeBytes(bytes)
            n.copy(file = f.name)
        } else n
        OwnNotes.add(c, key, note, bytes)
        val a = JSONArray()
        (list(c, key) + note).forEach {
            a.put(JSONObject().put("at", it.at).put("k", it.kind).put("t", it.text).put("f", it.file).put("d", it.durMs).put("w", it.wave))
        }
        p(c).edit().putString(key, a.toString()).apply()
    }

    fun bytes(c: Context, n: TaskNote): ByteArray? = runCatching { File(dir(c), n.file).readBytes() }.getOrNull()

    /** Takes one note away completely (its voice or photo file too). */
    fun remove(c: Context, key: String, at: Long) {
        val all = list(c, key)
        all.filter { it.at == at && it.file.isNotEmpty() }.forEach { runCatching { File(dir(c), it.file).delete() } }
        val a = JSONArray()
        all.filter { it.at != at }.forEach {
            a.put(JSONObject().put("at", it.at).put("k", it.kind).put("t", it.text).put("f", it.file).put("d", it.durMs).put("w", it.wave))
        }
        p(c).edit().putString(key, a.toString()).apply()
        OwnNotes.remove(c, key, at)
    }
}

/** A line of a task's history: what happened, when, and an optional quote. */
data class TimelineLine(val at: Long, val text: String, val note: String = "", val bad: Boolean = false)

/**
 * The Timeline of a task that stays with you, drawn like the team Timeline: the task as the big heading with its
 * chips, then a conversation oldest first under day chips (Today, Yesterday, the date): grey history lines in the
 * middle, your private notes (text, voice, photo) on the right with their time. A long press selects notes
 * (Copy, Share, Undo). Notes on an own My task (not 🔒 Private) or a follow-up also show on the website; others stay on this phone. A task given to or from the team opens the team
 * Timeline instead (see the callers).
 */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TaskTimelineWindow(
    noteKey: String,
    title: String,
    chips: List<RowChip>,
    lines: List<TimelineLine>,
    onDismiss: () -> Unit,
    help: HelpRef? = null,
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    // v0.53 @mention: type @ (or tap the @ button) to ask a team member to help; null for 🔒 Private tasks.
    val launcher = rememberHelpLauncher(help) { lines.map { it.at to it.text } }
    var tick by remember { mutableIntStateOf(0) }
    val notes = remember(noteKey, tick) { TaskNotes.list(ctx, noteKey) }
    val onWeb = remember(noteKey) { OwnNotes.shared(ctx, noteKey) }
    var draft by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue()) }
    var recording by remember { mutableStateOf(false) }
    // PHONE34 The photo viewer: every photo of this Timeline (notes and help answers), opened at the tapped one.
    var viewing by remember { mutableStateOf<Pair<List<ByteArray>, Int>?>(null) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val snack = remember { androidx.compose.material3.SnackbarHostState() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // 6 Dec Help on the task's own Timeline: the helpers' answers (text, 📷, 🎤) show here, between your notes.
    val helpThreads by HelpRepo.threads.collectAsState()
    val helpId = help?.let { h -> TeamRepo.uid?.let { HelpRepo.idFor(it, h.key) } }?.takeIf { hid -> helpThreads.any { it.id == hid } }
    var helpMsgs by remember(helpId) { mutableStateOf<List<HelpMsg>>(emptyList()) }
    // PHONE33 The talk's ticks on your notes and messages; opening it marks the helpers' answers read (their blue ✓✓).
    val helpThread = helpThreads.firstOrNull { it.id == helpId }
    LaunchedEffect(helpThread?.lastMsgAt) { helpThread?.let { HelpRepo.markSeen(ctx, it) } }
    DisposableEffect(helpId) {
        val reg = helpId?.let { HelpRepo.listenMsgs(it) { l -> helpMsgs = l } }
        onDispose { reg?.remove() }
    }
    LaunchedEffect(lines, helpId) { if (helpId != null) help?.let { h -> HelpRepo.refreshHistory(h.key, lines.map { it.at to it.text }) } }
    fun added(n: TaskNote) {
        help?.let { HelpRepo.touch(it.key, when (n.kind) { TaskNotes.VOICE -> "🎤 Voice note"; TaskNotes.PHOTO -> "📷 Photo"; else -> n.text }) }
        tick++
        scope.offerUndo(snack, "Added") { TaskNotes.remove(ctx, noteKey, n.at); tick++ }
    }
    val lastAt = remember { longArrayOf(0L) }
    val pickPhoto = rememberTeamPhotoPicker(multi = true, send = true) { b ->
        // Several photos can arrive in the same millisecond; each note needs its own time.
        lastAt[0] = maxOf(System.currentTimeMillis(), lastAt[0] + 1)
        val n = TaskNote(lastAt[0], TaskNotes.PHOTO)
        TaskNotes.add(ctx, noteKey, n, b)
        added(n)
    }
    ScaledDialog(
        onDismissRequest = { TeamMedia.stopPlaying(); onDismiss() },
        // The window is fitted between the phone's bars by the system itself, so the bottom bar can never sit under the buttons.
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // The area behind the bars is the app's own colour, with no dimming, like the team Timeline screen.
        val bg = cs.background.toArgb()
        (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { w ->
            SideEffect {
                w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(bg))
                w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            }
        }
        Surface(color = cs.background, modifier = Modifier.fillMaxSize()) {
            // Measured on the real screen: the bottom bar can't end up under the phone's buttons, on any phone.
            Column(Modifier.fillMaxSize().fitBetweenBars()) {
                val picked = notes.filter { it.at in selected }
                if (picked.isNotEmpty()) TimelineSelectionBar(
                    count = picked.size,
                    actions = buildList {
                        if (picked.any { it.kind == TaskNotes.TEXT }) add(SelAction("⧉", "Copy") {
                            copyText(ctx, picked.filter { it.kind == TaskNotes.TEXT }.joinToString("\n") { it.text })
                            selected = emptySet()
                        })
                        picked.singleOrNull()?.let { n ->
                            add(SelAction("⇪", "Share") {
                                val b = TaskNotes.bytes(ctx, n)
                                shareMsg(ctx, TeamMsg(id = "n${n.at}", at = n.at, fromUid = "", fromName = "", kind = when (n.kind) {
                                    TaskNotes.VOICE -> Team.VOICE; TaskNotes.PHOTO -> Team.PHOTO; else -> Team.TEXT
                                }, tag = "", text = n.text, data = b, durMs = n.durMs))
                                selected = emptySet()
                            })
                        }
                        // Notes have no trace: Undo takes them away completely (off the website too).
                        add(SelAction("↶", "Undo") { picked.forEach { TaskNotes.remove(ctx, noteKey, it.at) }; selected = emptySet(); tick++ })
                    },
                    onClose = { selected = emptySet() },
                ) else Row(Modifier.fillMaxWidth().padding(top = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { TeamMedia.stopPlaying(); onDismiss() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text("TIMELINE", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant)
                }
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, maxLines = 3,
                        overflow = TextOverflow.Ellipsis)
                    if (chips.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        chips.forEach { SmallChip(it) }
                    }
                    HelpStrip(launcher)
                }
                // History and notes together, oldest first, with a day chip before each day.
                val rows = remember(lines, notes, helpMsgs) {
                    fun at(x: Any) = when (x) { is TimelineLine -> x.at; is HelpMsg -> x.at; else -> (x as TaskNote).at }
                    withDayChips((lines.map { it as Any } + notes.map { it as Any } + helpMsgs.map { it as Any }).sortedBy { at(it) }) { at(it) }
                }
                val me = TeamRepo.uid
                val firsts = remember(rows) {
                    runFirsts(rows) { x -> when { x is TaskNote -> "me"; x is HelpMsg && !x.line -> if (x.fromUid == me) "me" else x.fromUid; else -> null } }
                }
                fun photosOf(tapped: Any): Pair<List<ByteArray>, Int> {
                    val all = rows.mapNotNull { x ->
                        when {
                            x is TaskNote && x.kind == TaskNotes.PHOTO -> TaskNotes.bytes(ctx, x)?.let { x to it }
                            x is HelpMsg && !x.line && x.kind == TaskNotes.PHOTO -> x.data?.let { x to it }
                            else -> null
                        }
                    }
                    return all.map { it.second } to all.indexOfFirst { it.first === tapped }.coerceAtLeast(0)
                }
                val list = androidx.compose.foundation.lazy.rememberLazyListState()
                LaunchedEffect(rows.size) { if (rows.isNotEmpty()) list.animateScrollToItem(rows.size - 1) }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        state = list, modifier = Modifier.fillMaxSize(),
                        // 5 Dec WhatsApp spacing (see chatGap): 2 dp between notes in a row, 6 dp before the first.
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        if (rows.isEmpty()) item {
                            Text("Nothing yet. From now on, every ring, snooze, call and move is listed here.",
                                color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
                        }
                        itemsIndexed(rows, key = { _, it ->
                            when (it) {
                                is DayChip -> "d${TimelineDates.day(it.at)}"
                                is TaskNote -> "n${it.at}"
                                is HelpMsg -> "h${it.id}"
                                else -> "l${(it as TimelineLine).at}${it.text.hashCode()}"
                            }
                        }) { i, x ->
                            when (x) {
                                is DayChip -> DayChipView(x.label)
                                is TimelineLine -> TimelineLogRow(x.at, TimelineDates.unfreeze(TeamRepo.withoutWrongOutside(x.text), x.at), x.bad, x.note)
                                is HelpMsg -> if (x.line) TimelineLogRow(x.at, x.text)
                                    else HelpMsgBubble(x, mine = x.fromUid == me, first = firsts[i], Modifier.padding(top = chatGap(true, firsts[i])), thread = helpThread) { viewing = photosOf(x) }
                                is TaskNote -> NoteRow(x, firsts[i], x.at in selected, selected.isNotEmpty(), me?.let { helpThread?.ticks(x.at, it) },
                                    onToggle = { selected = if (x.at in selected) selected - x.at else selected + x.at },
                                    onPhoto = { viewing = photosOf(x) })
                            }
                        }
                    }
                    FloatingDayChip(list, rows, Modifier.align(Alignment.TopCenter))
                }
                SwipeSnackbarHost(snack, Modifier.padding(horizontal = 12.dp))
                // The same message bar as the team Timeline and the Help chat (WhatsApp style, one slim row).
                Column(Modifier.fillMaxWidth().background(cs.surface)) {
                    MentionPanel(launcher, draft) { draft = it }
                    if (recording) Text("🔴 Recording…", fontSize = 12.sp, color = cs.error, modifier = Modifier.padding(start = 16.dp, top = 4.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        ChatPill(draft, { draft = it }, if (onWeb) "🌐 Write a note…" else "🔒 Write a note…", Modifier.weight(1f)) {
                            voiceMic(draft.text, small = true) { draft = androidx.compose.ui.text.input.TextFieldValue(it, androidx.compose.ui.text.TextRange(it.length)) }?.invoke()
                            HelpAtButton(launcher) { draft = insertAtSign(draft) }
                        }
                        Spacer(Modifier.width(6.dp))
                        ChatAttachButton(Icons.Rounded.PhotoCamera, "Add a photo", pickPhoto)
                        Spacer(Modifier.width(6.dp))
                        if (draft.text.isNotBlank()) ChatSendButton(onClick = {
                            // Tagged people are asked to help and get the message; it shows in this Timeline as the help
                            // message. 11 Dec (PHONE14) Not also saved as a note, which showed it twice.
                            val body = draft.text.trim()
                            draft = androidx.compose.ui.text.input.TextFieldValue()
                            if (launcher?.sendTagged(ctx, body) == true) tick++
                            else {
                                val n = TaskNote(System.currentTimeMillis(), TaskNotes.TEXT, body)
                                TaskNotes.add(ctx, noteKey, n)
                                added(n)
                            }
                        }) else TeamHoldToRecord(onState = { recording = it }, onRecorded = { b, d ->
                            val n = TaskNote(System.currentTimeMillis(), TaskNotes.VOICE, durMs = d, wave = TeamMedia.waveFor(d))
                            TaskNotes.add(ctx, noteKey, n, b)
                            added(n)
                        }, size = 44.dp)
                    }
                }
            }
        }
    }
    viewing?.let { (l, start) -> PhotoViewer(l, start, onDismiss = { viewing = null }) }
}

/**
 * One private note on the right like a sent message (5 Dec: the one bubble look, no ticks as only you see it): the long
 * press (anywhere on the row) selects it.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun NoteRow(n: TaskNote, first: Boolean, selected: Boolean, selecting: Boolean, ticks: Pair<Int, Boolean>?, onToggle: () -> Unit, onPhoto: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val fg = cs.onPrimaryContainer
    val meta = fg.copy(alpha = 0.7f)
    ChatBubbleRow(
        mine = true, tail = first, bg = cs.primaryContainer,
        modifier = Modifier.padding(top = chatGap(true, first))
            .background(if (selected) cs.primary.copy(alpha = 0.18f) else androidx.compose.ui.graphics.Color.Transparent)
            .combinedClickable(onClick = { if (selecting) onToggle() }, onLongClick = onToggle),
        overlay = { if (selecting) Box(Modifier.matchParentSize().clickable(onClick = onToggle)) },
    ) {
        when (n.kind) {
            TaskNotes.VOICE -> {
                val bytes = remember(n.file) { TaskNotes.bytes(ctx, n) }
                VoicePlayer("note-${n.at}", bytes, n.durMs, n.wave, fg, modifier = Modifier.bubbleVoice()) {
                    BubbleMeta(n.at, meta) { HelpTicks(ticks) }
                }
            }
            TaskNotes.PHOTO -> {
                val bmp = remember(n.file) { TaskNotes.bytes(ctx, n)?.let { TeamMedia.bitmap(it) }?.asImageBitmap() }
                if (bmp != null) Image(bmp, contentDescription = "Photo", contentScale = ContentScale.Crop,
                    modifier = Modifier.bubblePhoto().clickable(onClick = if (selecting) onToggle else onPhoto))
                else Text("📷 Photo", modifier = Modifier.padding(4.dp))
                BubbleMeta(n.at, meta, Modifier.align(Alignment.End).padding(top = 3.dp)) { HelpTicks(ticks) }
            }
            else -> BubbleText(mentionStyled(n.text, rememberMentionTags(), mentionBlue()), fg) { BubbleMeta(n.at, meta) { HelpTicks(ticks) } }
        }
    }
}

/** The Timeline of a follow-up (its call and its texts together), or the team Timeline when it is a team task. */
@Composable
fun FollowUpTimeline(call: Reminder?, text: SmsReminder?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val link = call?.linkId?.takeIf { it != 0L } ?: text?.linkId?.takeIf { it != 0L } ?: 0L
    val tasks by TeamRepo.tasks.collectAsState()
    val team = remember(link, tasks) { if (TeamRepo.activeNow) TeamUi.taskOfLink(ctx, link, tasks) ?: TeamNext.teamOfFollowUp(ctx, link, tasks) else null }
    if (team != null) {
        LaunchedEffect(team.id) { TeamUi.openTimeline(team.id); onDismiss() }
        return
    }
    val c = call ?: link.takeIf { it != 0L }?.let { l -> ReminderStore.items.value.lastOrNull { it.linkId == l } }
    val t = text ?: link.takeIf { it != 0L }?.let { FollowUps.text(it) }
    val lines = (c?.historyLines().orEmpty().map { TimelineLine(it.at, it.label, it.note, it.what.contains("didn't pick up")) } +
        t?.log.orEmpty().map { e ->
            TimelineLine(e.at, if (e.status == SmsLogEntry.Status.CALL_EVENT) e.detail else "💬 " + e.status.label,
                if (e.status == SmsLogEntry.Status.CALL_EVENT) "" else e.detail,
                e.status == SmsLogEntry.Status.FAILED || e.status == SmsLogEntry.Status.RETRYING)
        }).distinctBy { it.at to it.text }
    val person = c?.title ?: t?.title.orEmpty()
    val chips = listOfNotNull(
        c?.takeIf { !it.done }?.let { RowChip("📞 " + Fmt.dueLabel(it.dueAt), ChipTone.MUTED) },
        person.takeIf { it.isNotBlank() }?.let { RowChip("👤 " + (Names.first(it) ?: it), ChipTone.BLUE) },
        (c?.code?.takeIf { it.isNotEmpty() } ?: t?.code?.takeIf { it.isNotEmpty() })?.let { RowChip("#$it", ChipTone.BLUE) },
    )
    val title = c?.note?.takeIf { it.isNotBlank() } ?: t?.message?.takeIf { it.isNotBlank() } ?: c?.headline() ?: person
    val key = if (link != 0L) "l:$link" else c?.let { "c:${it.id}" } ?: "t:${t?.id}"
    TaskTimelineWindow(key, title, chips, lines, onDismiss, help = if (link != 0L || c != null) HelpRef(key, title) else null)
}

/** A My task's Timeline, or the team Timeline when it came from the team. */
@Composable
fun MyTaskTimeline(t: MyTask, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val tasks by TeamRepo.tasks.collectAsState()
    val team = remember(t.id, tasks) { if (TeamRepo.activeNow) TeamUi.taskOfMyTask(ctx, t.id, tasks) else null }
    if (team != null) {
        LaunchedEffect(team.id) { TeamUi.openTimeline(team.id); onDismiss() }
        return
    }
    // Tasks from before v0.31 have no lines yet: at least when they were made.
    val lines = t.events.ifEmpty { listOf(TaskEvent(t.createdAt, "Created")) }.map { TimelineLine(it.at, it.text) }
    val chips = listOfNotNull(
        RowChip(if (t.done) "Done " + Fmt.dueLabel(t.doneAt) else if (t.timed) "☑ " + Fmt.dueLabel(t.dueAt) else "⏱ No date", ChipTone.MUTED),
        t.personTitle.takeIf { t.hasPerson }?.let { RowChip("👤 " + (Names.first(it) ?: it), ChipTone.BLUE) },
    )
    val hidden = TeamRepo.activeNow && TeamLinks.isPrivate(ctx, t.id)
    TaskTimelineWindow("m:${t.id}", t.title, chips, lines, onDismiss, help = if (hidden) null else HelpRef("m:${t.id}", t.title))
}

/** A follow-up waiting in To schedule: its history so far (kept from its call and texts), or the team Timeline. */
@Composable
fun ScheduledTimeline(s: ToScheduleItem, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val tasks by TeamRepo.tasks.collectAsState()
    val team = remember(s.linkId, tasks) { if (TeamRepo.activeNow) TeamUi.taskOfLink(ctx, s.linkId, tasks) ?: TeamNext.teamOfFollowUp(ctx, s.linkId, tasks) else null }
    if (team != null) {
        LaunchedEffect(team.id) { TeamUi.openTimeline(team.id); onDismiss() }
        return
    }
    val lines = (listOf(TimelineLine(s.createdAt, "Saved, no date")) +
        s.callEvents.map { TimelineLine(it.at, it.label, it.note) } +
        s.textLog.map { TimelineLine(it.at, "💬 " + it.status.label, it.detail) })
    val chips = listOfNotNull(
        RowChip("⏱ No date", ChipTone.MUTED),
        s.title.takeIf { s.number.isNotBlank() || s.name.isNotBlank() }?.let { RowChip("👤 " + (Names.first(it) ?: it), ChipTone.BLUE) },
    )
    val sKey = if (s.linkId != 0L) "l:${s.linkId}" else "s:${s.id}"
    TaskTimelineWindow(sKey, s.headline, chips, lines, onDismiss, help = HelpRef(sKey, s.headline))
}

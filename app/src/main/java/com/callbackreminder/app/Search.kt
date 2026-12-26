package com.callbackreminder.app

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- Home + (Google Keep style)

/** One choice in the ＋ menu. */
class DialOption(val label: String, val icon: ImageVector, val tint: Color, val onClick: () -> Unit)

/**
 * The ＋: tap it and it turns into ×, the screen dims and the labelled choices pop up one after
 * another, nearest your thumb first. Tap one, × or anywhere outside to close. [options] are listed
 * from the bottom up.
 */
@Composable
fun BoxScope.SpeedDial(open: Boolean, onOpenChange: (Boolean) -> Unit, options: List<DialOption>) {
    val scrim by animateFloatAsState(if (open) 0.45f else 0f, tween(180), label = "scrim")
    val turn by animateFloatAsState(if (open) 135f else 0f, tween(220), label = "turn")
    BackHandler(enabled = open) { onOpenChange(false) }
    if (scrim > 0f) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrim))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onOpenChange(false) }
        )
    }
    Column(
        Modifier.align(Alignment.BottomEnd).padding(16.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        options.withIndex().reversed().forEach { (i, o) ->
            AnimatedVisibility(
                visible = open,
                enter = fadeIn(tween(140, delayMillis = i * 45)) + scaleIn(tween(160, delayMillis = i * 45), initialScale = 0.6f),
                exit = fadeOut(tween(90)) + scaleOut(tween(90), targetScale = 0.8f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 4.dp).clickable(
                        interactionSource = remember { MutableInteractionSource() }, indication = null
                    ) { onOpenChange(false); o.onClick() }
                ) {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 3.dp) {
                        Text(
                            o.label,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 3.dp) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            Icon(o.icon, contentDescription = null, tint = o.tint)
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { onOpenChange(!open) },
            containerColor = if (open) MaterialTheme.colorScheme.inverseSurface else MaterialTheme.colorScheme.primary,
            contentColor = if (open) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onPrimary,
            elevation = FloatingActionButtonDefaults.elevation(),
        ) {
            // Only the sign turns, so the button keeps its shape.
            Icon(Icons.Rounded.Add, contentDescription = if (open) "Close" else "New", modifier = Modifier.rotate(turn))
        }
    }
}

/**
 * 27 Dec The one ＋ on every bottom-bar tab (Home, My tasks, Follow-ups, Calendar, People): the same choices in the same
 * order everywhere, from the bottom up. New demand, New plot file and New point for next meeting show only to those the
 * website allows (web Phone app settings › ＋ button). [listId] = the My tasks list a new My task goes in.
 */
@Composable
fun BoxScope.PlusMenu(
    listId: Long,
    onOpenDossierTab: () -> Unit,
    onOpenStoreShop: () -> Unit,
    onOpenNewPlotFile: () -> Unit,
    onOpenMeetingPoint: () -> Unit,
) {
    val me by TeamRepo.me.collectAsState()
    val team by TeamRepo.team.collectAsState()
    val sop by PlotFiles.sop.collectAsState()
    LaunchedEffect(me?.uid) { if (me?.active == true) PlotFiles.loadSop() }
    var open by remember { mutableStateOf(false) }
    var newTask by remember { mutableStateOf(false) }
    var newCall by remember { mutableStateOf(false) }
    SpeedDial(
        open = open,
        onOpenChange = { open = it },
        options = buildList {
            add(DialOption("My task", Icons.Rounded.TaskAlt, Tones.purple.fg) { newTask = true })
            add(DialOption("Follow-up task", Icons.Rounded.Call, MaterialTheme.colorScheme.primary) { newCall = true })
            if (StoreDemand.canOpen(me)) add(DialOption("New demand", Icons.Rounded.ShoppingCart, Tones.green.fg, onOpenStoreShop))
            if (PlotFiles.canOpen(me, team, sop)) add(DialOption("New plot file", Icons.Rounded.HomeWork, Tones.amber.fg, onOpenNewPlotFile))
            if (MeetingPoints.canAdd(me)) add(DialOption("New point for next meeting", Icons.Rounded.Groups, Tones.blue.fg, onOpenMeetingPoint))
        },
    )
    if (newCall) FollowUpDialog(onDismiss = { newCall = false })
    if (newTask) {
        MyTaskDialog(
            existing = null,
            onDismiss = { newTask = false },
            onSwitchKind = { newTask = false; onOpenDossierTab() }.takeUnless { TeamDossier.webOnly() },
            listId = listId,
        )
    }
}

/** Keeps a tab's snackbars above the ＋ (it lies on top of the tabs, so Scaffold can't see it). */
@Composable
fun PlusSpace() = Spacer(Modifier.size(56.dp))

// ---------------------------------------------------------------- Search

/** The bar at the top of Home. Tapping it opens Search; the 🎤 fills it by voice first. */
@Composable
fun HomeSearchBar(onOpen: (String) -> Unit) {
    Surface(
        onClick = { onOpen("") },
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(
                "Search tasks, people, settings",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(vertical = 14.dp)
            )
            voiceMic("") { onOpen(it) }?.invoke()
        }
    }
}

object SearchUi {
    /** What the search box starts with (from Home's 🎤). */
    val initial = mutableStateOf("")
}

/** What Search looks in. Each can be switched off from Search's own ⚙. */
enum class SearchSource(val key: String, val label: String, val about: String) {
    TASK_TEXT("task", "Task text", "Call tasks, text messages, My tasks and Dossier names"),
    NAMES("names", "Names", "People's names on tasks and recordings"),
    NUMBERS("numbers", "Numbers", "Phone numbers"),
    NOTES("notes", "Notes", "Notes on My tasks, Dossier and recordings"),
    WHY_NOT("why", "Why not done", "Reasons saved in a task's history"),
    RECORDINGS("recordings", "Recordings", "Show recordings in results"),
    SETTINGS("settings", "Settings", "Show settings pages in results"),
}

object SearchPrefs {
    private fun p(c: Context) = c.getSharedPreferences("search", Context.MODE_PRIVATE)
    fun on(c: Context, s: SearchSource) = p(c).getBoolean(s.key, true)
    fun set(c: Context, s: SearchSource, on: Boolean) = p(c).edit().putBoolean(s.key, on).apply()
}

/** A settings page Search can find: its words, and the key MainActivity opens it by. */
class SettingEntry(val title: String, val words: String, val key: String)

val SETTINGS_INDEX = listOf(
    SettingEntry("Weekly off day", "off day friday sunday holiday weekend leave", "off_days"),
    SettingEntry("Calendar", "calendar working hours office time free slots google calendar meetings", "calendar"),
    SettingEntry("Setup", "permissions allow phone call log contacts battery overlay", "setup"),
    SettingEntry("After-call popup", "popup outgoing incoming missed whatsapp caller card after call", "popup"),
    SettingEntry("Time picker", "time picker grid quick times snooze recent first last gap", "quick_times"),
    SettingEntry("Call recording", "record recording recorder banking switch off", "recording"),
    SettingEntry("Reminder style & ringtone", "reminder style ringtone sound full screen banner ping tone", "reminder"),
    SettingEntry("Text messages", "sms text burst template tracking number reply", "texts"),
    SettingEntry("Review reminder", "review reminder 1 pm 6 pm to review my day", "review"),
    SettingEntry("Dossier reminder", "dossier lock 3 am separate reminder my day", "dossier"),
    SettingEntry("Morning summary", "morning summary 8 am day my day", "morning"),
    SettingEntry("Notifications", "notifications notification silent sound off alerts quiet hours night duty hours morning", "notifications"),
    SettingEntry("Daily list", "daily list sms people send follow-up list", "daily_list"),
    SettingEntry("Backup", "backup restore share folder", "backup"),
    SettingEntry("Voice typing", "voice typing mic microphone urdu english speak language", "voice"),
    SettingEntry("Appearance", "appearance theme light dark display size text size font look", "appearance"),
    SettingEntry("WhatsApp", "whatsapp business message template app", "whatsapp"),
    SettingEntry("My day", "my day summary review dossier", "my_day"),
    SettingEntry("Team", "team account sign in sign out google gmail seat designation", "team"),
    SettingEntry("Task rules", "task rules deadline extend urgent no date sms not seen reminders", "task_rules"),
    SettingEntry("What's new", "what's new whats new update version changes", "whats_new"),
)

/** Settings pages this phone shows (Text messages only when the office allows texts; Task rules only in a team). */
fun settingShown(c: android.content.Context, key: String): Boolean = when (key) {
    "texts" -> WebRules.smsOn(c)
    "task_rules" -> TeamRepo.me.value?.active == true
    else -> true
}

private class Hit(
    val title: String, val sub: String, val done: Boolean, val icon: ImageVector,
    /** v0.44: ↩ Reopen on a done task (null = it can't be reopened from here). */
    val reopen: (() -> Unit)? = null,
    /** v0.44: what RECENT remembers when it is opened, like "call:12" (null = not kept). */
    val rk: String? = null,
    val open: () -> Unit,
)

/**
 * Universal search: one box for calls, follow-ups waiting in To schedule, texts, My tasks, Dossier, people, recordings and settings.
 * Results come under a heading each (top 3, "See all"), pending first and done greyed below.
 * Its ⚙ chooses what it looks in.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenCalls: () -> Unit,
    onOpenTexts: () -> Unit,
    onOpenMyTasks: () -> Unit,
    onOpenToSchedule: () -> Unit,
    onOpenPerson: (String) -> Unit,
    onOpenRecordings: () -> Unit,
    onOpenSetting: (String) -> Unit,
) {
    val ctx = LocalContext.current
    var query by rememberSaveable { mutableStateOf(SearchUi.initial.value) }
    LaunchedEffect(Unit) { SearchUi.initial.value = "" }
    var showSettings by remember { mutableStateOf(false) }
    var refresh by remember { mutableStateOf(0) }
    var expanded by remember { mutableStateOf(setOf<String>()) }
    // ↩ Reopen of a task whose time has passed: its title and what to do with the new time.
    var reopenAsk by remember { mutableStateOf<Pair<String, (Long) -> Unit>?>(null) }
    var reopenPick by remember { mutableStateOf<Pair<String, (Long) -> Unit>?>(null) }
    var recent by remember { mutableStateOf(SearchRecent.load(ctx)) }
    fun keepRecent(h: Hit) {
        val k = h.rk ?: return
        SearchRecent.add(ctx, k, h.title, h.sub)
    }
    fun openRecent(k: String) {
        val (kind, id) = k.substringBefore(':') to k.substringAfter(':')
        when (kind) {
            "call" -> id.toLongOrNull()?.let { CallsUi.showRequest.value = it; onOpenCalls() }
            "text" -> id.toLongOrNull()?.let { SmsUi.showRequest.value = it; onOpenTexts() }
            "sched" -> id.toLongOrNull()?.let { ToScheduleUi.show.value = it; onOpenToSchedule() }
            "task" -> id.toLongOrNull()?.let { MyTasksUi.showTask.value = it; onOpenMyTasks() }
            "dossier" -> id.toLongOrNull()?.let { MyTasksUi.showDossier.value = it; onOpenMyTasks() }
            "person" -> onOpenPerson(id)
        }
        SearchRecent.load(ctx).firstOrNull { it.key == k }?.let { SearchRecent.add(ctx, it.key, it.title, it.sub) }
    }
    fun reopened(title: String) = android.widget.Toast.makeText(ctx, "Reopened · $title", android.widget.Toast.LENGTH_SHORT).show()
    val calls by ReminderStore.items.collectAsState()
    val texts by SmsStore.items.collectAsState()
    val waiting by ToScheduleStore.items.collectAsState()
    val myTasks by MyTaskStore.items.collectAsState()
    val dossier by DossierStore.tasks.collectAsState()
    val records by DossierStore.records.collectAsState()
    val recordings by RecordingStore.items.collectAsState()
    // Finished over 90 days ago: read only when you search.
    val archive = remember { Triple(ReminderStore.archived(), SmsStore.archived(), MyTaskStore.archived()) }
    // 13 Dec (PHONE20) RECENT shows each task as it is NOW (done = struck through), not the line saved when it was
    // opened. A task that no longer exists drops off. People keep their saved line.
    fun live(r: SearchRecent.Entry): Hit? {
        val id = r.key.substringAfter(':').toLongOrNull()
        val icon = SearchRecent.icon(r.key)
        val open = { openRecent(r.key) }
        return when (r.key.substringBefore(':')) {
            "call" -> calls.firstOrNull { it.id == id }?.let { c ->
                Hit(c.headline(), listOf(c.title, if (c.done) "done ${Fmt.dueLabel(c.doneAt)}" else Fmt.dueLabel(c.dueAt)).joinToString(" · "),
                    c.done && !c.review, icon, open = open)
            }
            "text" -> texts.firstOrNull { it.id == id }?.let { t ->
                Hit(t.message, listOf(t.title, if (t.done) "done" else Fmt.dueLabel(t.alarmAt)).joinToString(" · "), t.done, icon, open = open)
            }
            "sched" -> waiting.firstOrNull { it.id == id }?.let { t -> Hit(t.headline, "no date", false, icon, open = open) }
            "task" -> myTasks.firstOrNull { it.id == id }?.let { m ->
                Hit(m.title, listOfNotNull(if (m.timed) Fmt.dueLabel(m.dueAt) else "no date", m.personTitle.takeIf { m.hasPerson },
                    OnTime.doneText(ctx, m)).joinToString(" · "), m.done, icon, open = open)
            }
            "dossier" -> dossier.firstOrNull { it.id == id }?.let { d -> Hit(d.title, "${d.frequency} · ${d.timeLabel}", false, icon, open = open) }
            else -> Hit(r.title, r.sub, false, icon, open = open)
        }
    }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        delay(200L)
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }

    val on = remember(refresh) { SearchSource.values().associateWith { SearchPrefs.on(ctx, it) } }
    val q = query.trim().lowercase()
    val digits = q.filter { it.isDigit() }
    fun has(text: String) = q.isNotEmpty() && text.lowercase().contains(q)
    fun hasNumber(number: String) = digits.length >= 3 && number.filter { it.isDigit() }.contains(digits)
    fun name(n: String) = on.getValue(SearchSource.NAMES) && has(n)
    fun num(n: String) = on.getValue(SearchSource.NUMBERS) && hasNumber(n)
    fun task(t: String) = on.getValue(SearchSource.TASK_TEXT) && has(t)
    fun note(t: String) = on.getValue(SearchSource.NOTES) && has(t)
    fun why(t: String) = on.getValue(SearchSource.WHY_NOT) && has(t)

    val sections: List<Pair<String, List<Hit>>> = if (q.isEmpty()) emptyList() else listOf(
        "Settings" to if (!on.getValue(SearchSource.SETTINGS)) emptyList() else SETTINGS_INDEX
            .filter { settingShown(ctx, it.key) && (has(it.title) || has(it.words)) }
            .map { s -> Hit(s.title, "Settings › ${s.title}", false, Icons.Rounded.Settings) { onOpenSetting(s.key) } },
        "Calls" to calls.filter { r ->
            task(r.note) || name(r.name) || name(r.title) || num(r.number) || r.delays.any { why(it.reason) }
        }.map { r ->
            val done = r.done && !r.review
            Hit(r.headline(), listOf(r.title, if (r.done) "done ${Fmt.dueLabel(r.doneAt)}" else Fmt.dueLabel(r.dueAt)).joinToString(" · "), done, Icons.Rounded.Call, rk = "call:${r.id}",
                reopen = if (!done) null else ({
                    // A done task you gave: Reopen opens the Not done yet window instead (PHONE19).
                    if (Reopen.givenClosed(ctx, r.id) != null) Reopen.call(ctx, r.id, null)
                    else if (Reopen.needsTime(r.dueAt)) {
                        reopenAsk = r.headline() to { ms: Long -> if (Reopen.call(ctx, r.id, ms)) reopened(r.headline()) }
                    } else {
                        if (Reopen.call(ctx, r.id, null)) reopened(r.headline())
                    }
                })) {
                CallsUi.showRequest.value = r.id
                onOpenCalls()
            }
        },
        "No date" to waiting.filter { t -> task(t.note) || task(t.message) || name(t.name) || name(t.title) || num(t.number) }
            .sortedByDescending { it.createdAt }
            .map { t ->
                Hit(t.headline, listOfNotNull(t.title.takeIf { t.number.isNotBlank() || t.name.isNotBlank() }, "no date").joinToString(" · "), false, Icons.Rounded.Schedule, rk = "sched:${t.id}") {
                    ToScheduleUi.show.value = t.id
                    onOpenToSchedule()
                }
            },
        "Texts" to texts.filter { WebRules.smsOn(ctx) }.filter { t -> task(t.message) || task(t.code) || name(t.name) || name(t.title) || num(t.number) }.map { t ->
            Hit(t.message, listOf(t.title, if (t.done) "done" else Fmt.dueLabel(t.alarmAt)).joinToString(" · "), t.done, Icons.Rounded.Sms, rk = "text:${t.id}",
                reopen = if (!t.done) null else ({ Reopen.text(t.id); reopened(t.message) })) {
                SmsUi.showRequest.value = t.id
                onOpenTexts()
            }
        },
        "My tasks" to myTasks.filter { m -> task(m.title) || note(m.note) || name(m.name) || name(m.personTitle) || num(m.number) }.map { m ->
            Hit(
                m.title,
                listOfNotNull(MyTaskStore.realListName(m.listId), if (m.timed) Fmt.dueLabel(m.dueAt) else "no date", m.personTitle.takeIf { m.hasPerson },
                    OnTime.doneText(ctx, m))
                    .joinToString(" · "),
                m.done,
                Icons.Rounded.TaskAlt,
                rk = "task:${m.id}",
                reopen = if (!m.done || !Reopen.allowed(ctx, m.id)) null else ({
                    if (m.timed && Reopen.needsTime(m.dueAt)) {
                        reopenAsk = m.title to { ms: Long -> Reopen.myTask(ctx, m.id, ms); reopened(m.title) }
                    } else {
                        Reopen.myTask(ctx, m.id, null); reopened(m.title)
                    }
                }),
            ) {
                MyTasksUi.showTask.value = m.id
                onOpenMyTasks()
            }
        },
        "Dossier" to dossier.filter { d ->
            task(d.title) || note(d.note) || records.values.any { it.taskId == d.id && why(it.reason) }
        }.map { d ->
            Hit(d.title, "${d.frequency} · ${d.timeLabel}", false, Icons.Rounded.Checklist, rk = "dossier:${d.id}") {
                MyTasksUi.showDossier.value = d.id
                onOpenMyTasks()
            }
        },
        "People" to Work.people(System.currentTimeMillis(), calls, texts, myTasks, all = true)
            .filter { p -> name(p.name) || num(p.number) }
            .map { p -> Hit(p.title, Work.line(p, System.currentTimeMillis()), p.pending == 0, Icons.Rounded.Person, rk = "person:${p.key}") { onOpenPerson(p.key) } },
        "Archive · done over ${Db.ARCHIVE_DAYS} days ago" to (
            archive.first.filter { r -> task(r.note) || name(r.name) || name(r.title) || num(r.number) || r.delays.any { why(it.reason) } }
                .map { r -> Hit(r.headline(), listOf(r.title, "done ${Fmt.dueLabel(r.doneAt)}").joinToString(" · "), true, Icons.Rounded.Call) {} } +
                archive.second.filter { t -> task(t.message) || task(t.code) || name(t.name) || name(t.title) || num(t.number) }
                    .map { t -> Hit(t.message, listOf(t.title, "done ${Fmt.dueLabel(t.doneAt)}").joinToString(" · "), true, Icons.Rounded.Sms) {} } +
                archive.third.filter { m -> task(m.title) || note(m.note) || name(m.name) || name(m.personTitle) || num(m.number) }
                    .map { m -> Hit(m.title, listOfNotNull("done ${Fmt.dueLabel(m.doneAt)}", m.personTitle.takeIf { m.hasPerson }).joinToString(" · "), true, Icons.Rounded.TaskAlt) {} }
            ),
        "Recordings" to if (!on.getValue(SearchSource.RECORDINGS)) emptyList() else recordings.filter { r ->
            name(r.name) || name(r.title) || num(r.number) || note(r.note)
        }.sortedByDescending { it.startedAt }.map { r ->
            Hit(r.title.ifBlank { r.displayName }, listOf(Fmt.dueLabel(r.startedAt), r.note.takeIf { it.isNotBlank() }).filterNotNull().joinToString(" · "), false, Icons.Rounded.Mic) {
                ListFilters.recQuery.value = r.number.ifBlank { r.name }
                onOpenRecordings()
            }
        },
    ).map { (h, list) -> h to (list.filter { !it.done } + list.filter { it.done }) }.filter { it.second.isNotEmpty() }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("Search everything") },
                trailingIcon = if (query.isNotEmpty()) {
                    { IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, contentDescription = "Clear") } }
                } else voiceMic(query) { query = it },
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.weight(1f).focusRequester(focus)
            )
            IconButton(onClick = { showSettings = true }) { Icon(Icons.Rounded.Settings, contentDescription = "What search looks in") }
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val recentHits = recent.mapNotNull { r -> live(r)?.let { r to it } }
            if (q.isEmpty() && recentHits.isNotEmpty()) {
                // v0.44 RECENT: the last 5 tasks or people opened from search; ✕ takes one off.
                item(key = "recent") {
                    Column {
                        ChipHeading("RECENT", modifier = Modifier.padding(top = 8.dp, start = 4.dp, bottom = 4.dp))
                        TaskGroup {
                            recentHits.forEachIndexed { i, (r, h) ->
                                if (i > 0) HorizontalDivider(Modifier.padding(start = 56.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f)) {
                                        HitRow(h)
                                    }
                                    IconButton(onClick = { SearchRecent.remove(ctx, r.key); recent = SearchRecent.load(ctx) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove")
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (q.isEmpty()) {
                item(key = "hint") {
                    Text(
                        "Type a word, name or number. Search looks in tasks, people, notes, recordings and settings.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
            } else if (sections.isEmpty()) {
                item(key = "none") {
                    Text("Nothing found for “${query.trim()}”.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
                }
            }
            sections.forEach { (heading, hits) ->
                item(key = "s-$heading") {
                    val all = heading in expanded
                    Column {
                        Row(Modifier.padding(top = 8.dp, start = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(heading.uppercase(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                            Text("${hits.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TaskGroup {
                            (if (all) hits else hits.take(3)).forEachIndexed { i, h ->
                                if (i > 0) HorizontalDivider(Modifier.padding(start = 56.dp))
                                HitRow(h) { keepRecent(h) }
                            }
                            if (hits.size > 3) {
                                HorizontalDivider()
                                TextButton(
                                    onClick = { expanded = if (all) expanded - heading else expanded + heading },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(if (all) "Show less" else "See all (${hits.size})") }
                            }
                        }
                    }
                }
            }
        }
    }

    reopenAsk?.let { (title, go) ->
        SnoozeSheet(
            heading = "↩ Reopen · new time",
            about = title,
            onPick = { ms -> reopenAsk = null; go(ms) },
            onPickTime = { reopenAsk = null; reopenPick = title to go },
            onDismiss = { reopenAsk = null },
            plusRow = true,
        )
    }
    reopenPick?.let { (_, go) ->
        DateTimePickerFlow(
            initialMs = System.currentTimeMillis() + 3_600_000L,
            onPicked = { ms -> reopenPick = null; go(ms) },
            onDismiss = { reopenPick = null },
        )
    }

    if (showSettings) {
        ModalBottomSheet(onDismissRequest = { showSettings = false }) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 28.dp + navBarMissing())) {
                Text("Search looks in", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.size(8.dp))
                SearchSource.values().forEach { s ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.label, fontWeight = FontWeight.SemiBold)
                            Text(s.about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = on.getValue(s), onCheckedChange = { SearchPrefs.set(ctx, s, it); refresh++ })
                    }
                }
            }
        }
    }
}

@Composable
private fun HitRow(h: Hit, onOpened: () -> Unit = {}) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable { onOpened(); h.open() }.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(32.dp).background(if (h.done) cs.surfaceVariant else cs.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(h.icon, contentDescription = null, tint = if (h.done) cs.outline else cs.onPrimaryContainer, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                h.title,
                fontWeight = FontWeight.SemiBold,
                color = if (h.done) cs.outline else cs.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (h.sub.isNotBlank()) {
                Text(h.sub, style = MaterialTheme.typography.bodySmall, color = if (h.done) cs.outline else cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (h.done && h.reopen != null) {
            TextButton(onClick = h.reopen) { Text("↩ Reopen", fontWeight = FontWeight.SemiBold) }
        }
    }
}


/** v0.44 RECENT on the empty search: the last 5 tasks or people you opened from search, newest first. */
private object SearchRecent {
    class Entry(val key: String, val title: String, val sub: String)

    private const val MAX = 5
    private fun p(c: Context) = c.getSharedPreferences("search_recent", Context.MODE_PRIVATE)

    fun load(c: Context): List<Entry> = runCatching {
        val a = org.json.JSONArray(p(c).getString("list", "[]") ?: "[]")
        (0 until a.length()).map { i -> a.getJSONObject(i).let { o -> Entry(o.getString("k"), o.optString("t"), o.optString("s")) } }
    }.getOrDefault(emptyList())

    private fun save(c: Context, list: List<Entry>) {
        val a = org.json.JSONArray()
        list.take(MAX).forEach { e -> a.put(org.json.JSONObject().put("k", e.key).put("t", e.title).put("s", e.sub)) }
        p(c).edit().putString("list", a.toString()).apply()
    }

    fun add(c: Context, key: String, title: String, sub: String) =
        save(c, listOf(Entry(key, title, sub)) + load(c).filter { it.key != key })

    fun remove(c: Context, key: String) = save(c, load(c).filter { it.key != key })

    fun icon(key: String): ImageVector = when (key.substringBefore(':')) {
        "call" -> Icons.Rounded.Call
        "text" -> Icons.Rounded.Sms
        "sched" -> Icons.Rounded.Schedule
        "dossier" -> Icons.Rounded.Checklist
        "person" -> Icons.Rounded.Person
        else -> Icons.Rounded.TaskAlt
    }
}

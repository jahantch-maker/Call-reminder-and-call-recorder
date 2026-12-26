package com.callbackreminder.app

import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.runtime.key
import androidx.compose.runtime.SideEffect
import androidx.compose.animation.core.MutableTransitionState

/** Which list My tasks shows; a notification can ask for one. */
object MyTasksUi {
    const val ONE_TIME = 0
    const val DOSSIER = 1
    val tabRequest = MutableStateFlow<Int?>(null)

    /** 27 Dec The list a My task from the ＋ goes in while My tasks is shown (the list picked here, else Unsorted). */
    val newList = MutableStateFlow(MyTaskStore.UNSORTED)

    /** Search tapped a task: open its list and outline it for a moment. */
    val showTask = MutableStateFlow<Long?>(null)

    /** The outlined task's row is on screen (the list stops scrolling down to find it). */
    val seen = MutableStateFlow(0L)

    /** Counts up once the list has scrolled to the outlined task: its row then brings all of itself into view. */
    val bring = MutableStateFlow(0)
    val showDossier = MutableStateFlow<Long?>(null)

    /** 29 Nov (N14) Home's Needs you line: only these tasks, live, with a chip "📅 Need your deadline · 5 ✕". */
    val needKind = MutableStateFlow<Int?>(null)
    const val NEED_DEADLINE = 0
    const val NEED_SENT_BACK = 1

    /** 13 Dec (PHONE23) Home's "📥 New task given to you": From team, scrolled to New, new ones outlined. */
    val showNew = MutableStateFlow(false)

    /** N17 You left the tab (Home or another tab): next visit lands on All, with no Needs you filter. */
    val leftTab = MutableStateFlow(false)
}

private val Teal = Color(0xFF0FA68E)
/** "Tasks review not done today": ticked without the evening review. */
internal val ReviewOrange = Color(0xFFF08A24)
private val Amber: Color @Composable get() = if (LocalDarkTheme.current) Color(0xFFFFC266) else Color(0xFFB36B00)
private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())

/** Refreshes "overdue" and "was due" labels while a screen is open. */
@Composable
internal fun rememberNow(resumeKey: Int): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = System.currentTimeMillis()
        }
    }
    LaunchedEffect(resumeKey) { now = System.currentTimeMillis() }
    return now
}

/** The My tasks tab: your Tasks in lists (like Google Tasks), and the Dossier you tick every day. */
@Composable
fun MyTasksScreen(resumeKey: Int, onOpenToSchedule: () -> Unit = {}) {
    val ctx = LocalContext.current
    val tasks by MyTaskStore.items.collectAsState()
    val toSchedule by ToScheduleStore.items.collectAsState()
    val lists by MyTaskStore.lists.collectAsState()
    val dossier by DossierStore.tasks.collectAsState()
    val records by DossierStore.records.collectAsState()
    var sub by rememberSaveable { mutableIntStateOf(MyTasksUi.ONE_TIME) }
    // All opens first; -2 is From team (team tasks given to you).
    var listSel by rememberSaveable { mutableLongStateOf(ALL_LISTS) }
    LaunchedEffect(listSel) { MyTasksUi.newList.value = listSel.takeIf { it >= 0 } ?: MyTaskStore.UNSORTED }
    var fromSel by rememberSaveable { mutableStateOf<String?>(null) }
    var starredOnly by rememberSaveable { mutableStateOf(false) }
    var dossierStarred by rememberSaveable { mutableStateOf(false) }
    var completedOpen by rememberSaveable { mutableStateOf(false) }
    val now = rememberNow(resumeKey)
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val left by MyTasksUi.leftTab.collectAsState()
    // 13 Dec (PHONE21) Lists keep their spot under a Timeline; coming back from another tab starts them at the top.
    var fresh by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(left) {
        if (!left) return@LaunchedEffect
        MyTasksUi.leftTab.value = false
        fresh++
        // 6 Dec (ND3) Everything resets, so a task can't hide behind a filter: All, ☆ off, Tasks (not Dossier).
        sub = MyTasksUi.ONE_TIME
        listSel = ALL_LISTS
        fromSel = null
        starredOnly = false
    }
    val needKind by MyTasksUi.needKind.collectAsState()
    var needFlash by remember { mutableStateOf(false) }
    LaunchedEffect(needKind) {
        if (needKind == null) return@LaunchedEffect
        sub = MyTasksUi.ONE_TIME
        listSel = ALL_LISTS
        starredOnly = false
        completedOpen = false
        needFlash = true
        delay(2_000L)
        needFlash = false
    }
    val showNewReq by MyTasksUi.showNew.collectAsState()
    var newFlash by remember { mutableStateOf(false) }
    val tabRequest by MyTasksUi.tabRequest.collectAsState()
    LaunchedEffect(tabRequest) {
        val t = tabRequest ?: return@LaunchedEffect
        MyTasksUi.tabRequest.value = null
        sub = t
    }
    var highlightId by remember { mutableStateOf<Long?>(null) }
    val showTask by MyTasksUi.showTask.collectAsState()
    LaunchedEffect(showTask) {
        val id = showTask ?: return@LaunchedEffect
        MyTasksUi.showTask.value = null
        val t = MyTaskStore.get(id) ?: return@LaunchedEffect
        sub = MyTasksUi.ONE_TIME
        listSel = if (t.listId == MyTaskStore.UNSORTED) ALL_LISTS else t.listId
        starredOnly = false
        if (t.done) completedOpen = true
        highlightId = id
    }
    val dossierNews by TeamDossier.news.collectAsState()
    LaunchedEffect(Unit) { TeamDossier.loadNews(ctx) }
    val showDossierReq by MyTasksUi.showDossier.collectAsState()
    LaunchedEffect(showDossierReq) {
        val id = showDossierReq ?: return@LaunchedEffect
        MyTasksUi.showDossier.value = null
        sub = MyTasksUi.DOSSIER
        dossierStarred = false
        highlightId = -id
    }
    val inTeam = TeamRepo.activeNow
    if (listSel == MyTaskStore.UNSORTED || (listSel < ALL_LISTS && !inTeam) || (listSel >= 0 && lists.none { it.id == listSel })) listSel = ALL_LISTS
    // v0.53 🤝 Helping: tasks you were asked to help with, and the ones you asked help for.
    val helpThreads by HelpRepo.threads.collectAsState()
    val helpSeen by HelpRepo.seen.collectAsState()
    val meUid = TeamRepo.uid.orEmpty()
    val helpingNew = remember(helpThreads, helpSeen) { HelpRepo.waitingForMe(meUid).size + HelpRepo.newForOwner(meUid).size }
    val helpJump by HelpUi.showList.collectAsState()
    LaunchedEffect(helpJump) {
        if (helpJump) { HelpUi.showList.value = false; sub = MyTasksUi.ONE_TIME; listSel = HELPING_LIST; completedOpen = false }
    }
    var helpDoneOpen by remember { mutableStateOf(false) }
    val current = lists.firstOrNull { it.id == listSel }

    var newKind by remember { mutableStateOf<Int?>(null) }
    var editTask by remember { mutableStateOf<MyTask?>(null) }
    var moveFor by remember { mutableStateOf<MyTask?>(null) }
    var editDossier by remember { mutableStateOf<DossierTask?>(null) }
    var whyFor by remember { mutableStateOf<Pair<DossierTask, LocalDate>?>(null) }
    var historyFor by remember { mutableStateOf<DossierTask?>(null) }
    // 10 Dec (DG-P3) Dossier tabs: Today (opens here) · All · Daily · Weekly · Monthly.
    var dosTab by rememberSaveable { mutableStateOf(0) }
    var listMenu by remember { mutableStateOf(false) }
    var newList by remember { mutableStateOf(false) }
    var renameList by remember { mutableStateOf(false) }
    var reorderLists by remember { mutableStateOf(false) }
    var deleteList by remember { mutableStateOf(false) }

    val day = Dossier.openDay(now)
    val shownDossier = dossier.filter { !dossierStarred || it.starred }
    // DG3 Today: today's tasks and the missed weekly / monthly ones still in their Extra days to finish, at their own time.
    val extra by DossierLate.extra.collectAsState()
    val lateOf = remember(dossier, records, day, extra) { dossier.mapNotNull { t -> DossierLate.lateOn(t, day)?.let { t.id to it } }.toMap() }
    val todays = shownDossier.filter { it.isOn(day) || it.id in lateOf }.sortedBy { it.minute }
    val allTodays = dossier.filter { it.isOn(day) || it.id in lateOf }
    val doneToday = allTodays.count { records[DossierStore.key(it.id, lateOf[it.id]?.date ?: day)]?.done == true }
    fun dosOf(key: String): List<DossierTask> = when (key) {
        DOS_KEYS[0] -> todays
        DOS_KEYS[2] -> shownDossier.filter { DossierLate.kind(it) == DossierLate.Kind.DAILY }
        DOS_KEYS[3] -> shownDossier.filter { DossierLate.kind(it) == DossierLate.Kind.WEEKLY }
        DOS_KEYS[4] -> shownDossier.filter { DossierLate.kind(it) == DossierLate.Kind.MONTHLY }
        else -> shownDossier
    }.sortedWith(compareByDescending<DossierTask> { it.isOn(day) || it.id in lateOf }.thenBy { it.minute })

    val pending = tasks.filter { !it.done }
    val overdue = pending.filter { it.timed && it.dueAt <= now }
    // 📥 From team: the tasks given to you, newest given first; FROM picks one giver.
    val teamTasks by TeamRepo.tasks.collectAsState()
    val teamV by TeamSync.version.collectAsState()
    val teamOf = remember(tasks, teamTasks, teamV, inTeam) {
        if (!inTeam) emptyMap()
        else tasks.mapNotNull { t -> TeamUi.taskOfMyTask(ctx, t.id, teamTasks)?.let { t.id to it } }.toMap()
    }
    val assignedNew = remember(teamOf, teamV) { teamOf.values.count { teamListOf(it) == ASSIGNED_LIST && it.open && TeamSync.isNew(ctx, it.id) } }
    val givers = remember(teamOf) { teamOf.values.filter { teamListOf(it) == ASSIGNED_LIST }.map { it.fromFirst }.distinct().sorted() }
    if (fromSel != null && fromSel !in givers) fromSel = null
    val inView = when (listSel) {
        ALL_LISTS -> tasks
        ASSIGNED_LIST -> tasks.filter { t -> teamOf[t.id]?.let { teamListOf(it) == ASSIGNED_LIST && (fromSel == null || it.fromFirst == fromSel) } == true }
        HELPING_LIST -> emptyList()
        PLOT_LIST, MATERIAL_LIST, MEETING_LIST -> tasks.filter { t -> teamOf[t.id]?.let { teamListOf(it) } == listSel }
        else -> tasks.filter { it.listId == listSel }
    }
    // Open tasks in each of these tabs; a tab with none goes away.
    val openIn = remember(teamOf) { teamOf.values.filter { it.open }.groupingBy { teamListOf(it) }.eachCount() }
    if (listSel in listOf(PLOT_LIST, MATERIAL_LIST, MEETING_LIST) && openIn[listSel] == null) listSel = ALL_LISTS
    val newOnTop = listSel == ASSIGNED_LIST
    val liveNew = remember(teamOf, teamV) { teamOf.filterValues { it.open && TeamSync.isNew(ctx, it.id) }.keys }
    // v0.51 A new task stays in "New" while you are here, even after tapping it clears its banner, so the card never
    // jumps away under your finger. The list sorts again when you leave and come back.
    var stickyNew by remember(listSel) { mutableStateOf(setOf<Long>()) }
    LaunchedEffect(liveNew, listSel) { if (!liveNew.all { it in stickyNew }) stickyNew = stickyNew + liveNew }
    val newIds = liveNew + stickyNew.filter { id -> teamOf[id]?.open == true }
    LaunchedEffect(showNewReq) {
        if (!showNewReq) return@LaunchedEffect
        sub = MyTasksUi.ONE_TIME
        // The tab of the newest new task: From team, Plot files, Material or Meetings.
        listSel = liveNew.maxOrNull()?.let { teamOf[it] }?.let { teamListOf(it) } ?: ASSIGNED_LIST
        fromSel = null
        starredOnly = false
        // The top new task: the list scrolls to the New group (PHONE22 way), then all new ones are outlined.
        highlightId = liveNew.maxOrNull()
        newFlash = true
        try { delay(3_000L) } finally { newFlash = false; MyTasksUi.showNew.value = false }
    }
    // N14 Live: a task leaves the moment it no longer fits (deadline set) and a new one joins.
    fun fitsNeed(t: MyTask): Boolean = teamOf[t.id]?.let { tt ->
        when (needKind) {
            MyTasksUi.NEED_DEADLINE -> TeamUi.needsMyDeadline(tt)
            MyTasksUi.NEED_SENT_BACK -> tt.status == Team.REOPENED
            else -> true
        }
    } ?: (needKind == null)
    val viewPending = inView.filter { !it.done && (!starredOnly || it.starred) && fitsNeed(it) }
    val viewDone = if (needKind != null) emptyList() else inView.filter { it.done && (!starredOnly || it.starred) }.sortedByDescending { it.doneAt }
    // The last one cleared: "✓ All done" for 2 seconds, then the normal view by itself.
    var allDone by remember { mutableStateOf(false) }
    LaunchedEffect(needKind, viewPending.isEmpty()) {
        if (needKind == null || viewPending.isNotEmpty()) return@LaunchedEffect
        allDone = true
        delay(2_000L)
        allDone = false
        MyTasksUi.needKind.value = null
    }

    // Ticking done plays first (circle fills, ✓ pops, buzz, strike), then the row slides away and only
    // then is it marked done; marking it at once moved it out of the list before anything could be seen.
    var ticking by remember { mutableStateOf(setOf<Long>()) }
    var leaving by remember { mutableStateOf(setOf<Long>()) }
    // Tapping a card opens it in place (details, New time and the links); tapping again closes it.
    var openTask by rememberSaveable { mutableStateOf<Long?>(null) }
    var newTimeFor by remember { mutableStateOf<MyTask?>(null) }
    var newPickFor by remember { mutableStateOf<MyTask?>(null) }
    fun tick(t: MyTask) {
        val before = t
        if (t.done) {
            // N10 Once the giver tapped Received ✓ it stays done.
            if (!Reopen.allowed(ctx, t.id)) { scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar("Received ✓ by the giver · it can't be reopened") }; return }
            Arrivals.arrive("mt-${t.id}")
            Reopen.myTask(ctx, t.id, null)
            scope.offerUndo(snack, "Reopened · ${t.title}") { Arrivals.arrive("mt-${t.id}"); MyTaskStore.restore(before) }
            // Its time has passed: ask for a new one first, so it doesn't come back overdue.
            if (t.timed && Reopen.needsTime(t.dueAt)) newTimeFor = MyTaskStore.get(t.id)
            return
        }
        if (t.id in ticking) return
        ticking = ticking + t.id
        scope.launch {
            delay(450L)
            leaving = leaving + t.id
            delay(280L)
            MyTaskStore.setDone(t.id, true)
            ticking = ticking - t.id
            leaving = leaving - t.id
            // Undo brings it back with the same slide, not in one jump.
            scope.offerUndo(snack, "Done · ${t.title}") { Arrivals.arrive("mt-${t.id}"); MyTaskStore.restore(before) }
        }
    }
    fun deleteTask(t: MyTask) {
        if (openTask == t.id) openTask = null
        MyTaskStore.delete(t.id)
        scope.offerUndo(snack, "Deleted · ${t.title}") { Arrivals.arrive("mt-${t.id}"); MyTaskStore.restore(t) }
    }
    fun dossierTick(t: DossierTask, day: LocalDate) {
        if (!TapGuard.ok("dos:${t.id}:$day")) return
        val rec = records[DossierStore.key(t.id, day)]
        val wasDone = rec?.done == true
        val ok = if (wasDone) DossierStore.untick(t.id, day) else DossierStore.tick(t.id, day)
        if (!ok) {
            TeamDossier.lockedToast(ctx)
            return
        }
        if (!wasDone && rec?.reason.orEmpty().isNotBlank() && TeamDossier.isTeam(ctx, t.id)) DossierReasons.send(ctx, t, day, "")
        val msg = when {
            wasDone -> "Not done · ${t.title}"
            t.afterReview -> "Ticked · today's report saved"
            else -> "Done · ${t.title}"
        }
        scope.offerUndo(snack, msg) {
            if (wasDone) DossierStore.tick(t.id, day) else {
                DossierStore.untick(t.id, day)
                rec?.reason?.takeIf { it.isNotBlank() }?.let {
                    DossierStore.setReason(t.id, day, it)
                    if (TeamDossier.isTeam(ctx, t.id)) DossierReasons.send(ctx, t, day, it)
                }
            }
        }
    }
    fun deleteDossier(t: DossierTask) {
        if (TeamDossier.webOnly() || TeamDossier.isTeam(ctx, t.id)) return
        val recs = records.filterValues { it.taskId == t.id }
        DossierStore.delete(t.id)
        scope.offerUndo(snack, "Deleted · ${t.title}") { DossierStore.restore(t, recs) }
    }

    @Composable
    fun row(t: MyTask, showList: Boolean, handle: Modifier? = null) {
        key(t.id) {
            // Comes in with a slide when it returns (Undo, Not done); leaves with one when ticked.
            val state = remember { MutableTransitionState("mt-${t.id}" !in Arrivals.keys.value) }
            LaunchedEffect(Unit) { Arrivals.seen("mt-${t.id}") }
            SideEffect { state.targetState = t.id !in leaving }
            androidx.compose.animation.AnimatedVisibility(
                visibleState = state,
                enter = androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(280)) +
                    androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(280)) +
                    androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(280)) { it / 3 },
                exit = androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(280)) { it / 3 } +
                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(240)) +
                    androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(280)),
            ) {
                MyTaskCard(
                    t = t,
                    finishing = t.id in ticking,
                    now = now,
                    listName = if (showList) MyTaskStore.realListName(t.listId) else null,
                    highlighted = t.id == highlightId || (needFlash && needKind != null) || (newFlash && t.id in newIds),
                    handle = handle,
                    expanded = openTask == t.id,
                    onToggle = { openTask = if (openTask == t.id) null else t.id },
                    onTick = { tick(t) },
                    onStar = { MyTaskStore.setStar(t.id, !t.starred) },
                    onEdit = { editTask = t },
                    onNewTime = { newTimeFor = t },
                    onRemoveTime = {
                        val before = t
                        MyTaskStore.edit(t.id, t.title, t.note, 0L, t.name, t.number, remindBefore = emptyList())
                        scope.offerUndo(snack, "Time removed · now No date") { MyTaskStore.restore(before) }
                    },
                    onMoveToFollowUps = { moveFor = t },
                    onDelete = { deleteTask(t) },
                )
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SwipeSnackbarHost(snack) },
        floatingActionButton = {
            PlusSpace()
        }
    ) { padding ->
        PullRefresh(Modifier.fillMaxSize()) {
        // N18 The lists slide like Google Tasks: one page per list, the header above them.
        val oneTime = sub == MyTasksUi.ONE_TIME
        val tabs = listTabs(lists, inTeam, assignedNew, inTeam, helpingNew, openIn[PLOT_LIST] ?: 0, openIn[MATERIAL_LIST] ?: 0, openIn[MEETING_LIST] ?: 0)
        val selKey = if (oneTime) listSel.toString() else DOS_KEYS[dosTab.coerceIn(0, DOS_KEYS.size - 1)]
        val keys = when {
            !oneTime -> DOS_KEYS
            needKind != null -> listOf(selKey)
            else -> tabs.map { it.key }
        }
        val pages = rememberPageLists(fresh)
        val pager = rememberTabPager(keys, selKey) { k ->
            if (k in DOS_KEYS) dosTab = DOS_KEYS.indexOf(k) else { listSel = k.toLong(); completedOpen = false }
        }
        val listState = pages.of(selKey)
        // Which list item holds each task, filled as the list is built (for the exact jump to an outlined task).
        val groupOf = remember { HashMap<Long, String>() }
        // An outlined task further down: scroll until its row shows, then it brings itself fully into view (asked
        // again after the scroll, which starts from the top and would undo an earlier one). Outlined 3 s after that.
        LaunchedEffect(highlightId) {
            val id = highlightId ?: return@LaunchedEffect
            if (id > 0L) {
                // The exact item that holds it (Overdue, a day, No time yet, New, a list, Completed), then the row.
                listState.showItem({ groupOf[id] }) { MyTasksUi.bring.value++ }
            } else {
                listState.revealKey("d${-id}", "n${-id}")
            }
            delay(3_000L)
            if (highlightId == id) highlightId = null
        }
        val bg = MaterialTheme.colorScheme.background
        TabPagerLayout(pager, keys, pages, swipe = keys.size > 1, header = {
            Column(
                Modifier.fillMaxWidth().background(bg).padding(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PageTitleRow(
                    "My tasks",
                    when {
                        overdue.isNotEmpty() -> "${overdue.size} overdue"
                        pending.isEmpty() && allTodays.isEmpty() -> "Nothing waiting"
                        else -> "${pending.size} to do"
                    },
                    red = overdue.isNotEmpty(),
                )
                // New or changed by the owner on the website: stays until he taps OK (locked 25 Nov).
                if (dossierNews.isNotEmpty()) DossierNewsCard(dossierNews) { TeamDossier.ack(ctx) }
                // N16 ☆ sits next to Tasks · Dossier, like Follow-ups (Dossier keeps its own Starred chip).
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KindTabs(
                        selected = sub,
                        oneTimeLabel = "Tasks · ${pending.size}",
                        dossierLabel = "Dossier · $doneToday/${allTodays.size}",
                        onSelect = { sub = it },
                        modifier = Modifier.weight(1f),
                    )
                    if (oneTime) StarToggle(starredOnly) { starredOnly = it } else Spacer(Modifier.size(48.dp))
                }
                if (!oneTime) {
                    // DG-P3 Today in green like the team in Follow-ups, a thin line, then the rest in blue.
                    val dosTabs = listOf(
                        UTab(DOS_KEYS[0], "Today", todays.size, team = true), UTab(DOS_KEYS[1], "All", dosOf(DOS_KEYS[1]).size),
                        UTab(DOS_KEYS[2], "Daily", dosOf(DOS_KEYS[2]).size), UTab(DOS_KEYS[3], "Weekly", dosOf(DOS_KEYS[3]).size),
                        UTab(DOS_KEYS[4], "Monthly", dosOf(DOS_KEYS[4]).size),
                    )
                    UnderlineTabs(
                        dosTabs, pager.currentPage.coerceIn(0, DOS_KEYS.size - 1),
                        { i -> scope.launch { pager.animateScrollToPage(i) } },
                        { pager.currentPage + pager.currentPageOffsetFraction },
                    )
                }
                if (oneTime) {
                    // One row: the lists and ⋮ (sort and the list's own menu).
                    val swiping = keys.size > 1
                    val picked = tabs.indexOfFirst { it.key == (if (swiping) keys.getOrNull(pager.currentPage) else selKey) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            ListTabs(
                                tabs = tabs,
                                selected = picked,
                                onSelect = { i ->
                                    if (swiping) scope.launch { pager.animateScrollToPage(i) }
                                    else { listSel = tabs[i].key.toLong(); completedOpen = false }
                                },
                                pos = { if (swiping) pager.currentPage + pager.currentPageOffsetFraction else picked.toFloat() },
                                onNewList = { newList = true },
                            )
                        }
                        Box {
                            IconButton(onClick = { listMenu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "List menu") }
                            DropdownMenu(expanded = listMenu, onDismissRequest = { listMenu = false }) {
                                if (current == null) {
                                    MenuLabel("SORT")
                                    DropdownMenuItem(text = { Text("By date") }, trailingIcon = { Icon(Icons.Rounded.Check, null) }, onClick = { listMenu = false })
                                    MenuLabel("LIST")
                                    DropdownMenuItem(text = { Text("Reorder lists") }, onClick = { listMenu = false; reorderLists = true })
                                } else {
                                    MenuLabel("SORT")
                                    DropdownMenuItem(
                                        text = { Text("My order (drag)") },
                                        trailingIcon = if (!current.byDate) ({ Icon(Icons.Rounded.Check, null) }) else null,
                                        onClick = { listMenu = false; MyTaskStore.setListByDate(current.id, false) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("By date") },
                                        trailingIcon = if (current.byDate) ({ Icon(Icons.Rounded.Check, null) }) else null,
                                        onClick = { listMenu = false; MyTaskStore.setListByDate(current.id, true) }
                                    )
                                    MenuLabel("LIST")
                                    if (current.id != MyTaskStore.UNSORTED) {
                                        DropdownMenuItem(text = { Text("Rename list") }, onClick = { listMenu = false; renameList = true })
                                    }
                                    DropdownMenuItem(text = { Text("Reorder lists") }, onClick = { listMenu = false; reorderLists = true })
                                    if (current.id != MyTaskStore.UNSORTED) {
                                        DropdownMenuItem(
                                            text = { Text("Delete list", color = MaterialTheme.colorScheme.error) },
                                            onClick = { listMenu = false; deleteList = true }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }) { key, state, top ->
        // This page's list (the same filters as before, for its own tab).
        val sel = if (key in DOS_KEYS) listSel else key.toLong()
        val mine = key == selKey
        val current = lists.firstOrNull { it.id == sel }
        val inView = when (sel) {
            ALL_LISTS -> tasks
            ASSIGNED_LIST -> tasks.filter { t -> teamOf[t.id]?.let { teamListOf(it) == ASSIGNED_LIST && (fromSel == null || it.fromFirst == fromSel) } == true }
            HELPING_LIST -> emptyList()
            PLOT_LIST, MATERIAL_LIST, MEETING_LIST -> tasks.filter { t -> teamOf[t.id]?.let { teamListOf(it) } == sel }
            else -> tasks.filter { it.listId == sel }
        }
        val newOnTop = sel == ASSIGNED_LIST
        val viewPending = inView.filter { !it.done && (!starredOnly || it.starred) && fitsNeed(it) }
        val viewDone = if (needKind != null) emptyList() else inView.filter { it.done && (!starredOnly || it.starred) }.sortedByDescending { it.doneAt }
        fun mark(id: Long, item: String) { if (mine) groupOf[id] = item }
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = padding.calculateBottomPadding() + 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (mine) groupOf.clear()
            // Room for the header, which scrolls away with this list.
            item(key = "top") { Spacer(Modifier.height(top)) }
            if (key !in DOS_KEYS) {
                if (needKind != null) item(key = "need-chip") {
                    val n = viewPending.size
                    SmallChip(when {
                        allDone -> RowChip("✓ All done", ChipTone.GREEN)
                        needKind == MyTasksUi.NEED_SENT_BACK -> RowChip("↩ Sent back · $n  ✕", ChipTone.RED, onClick = { MyTasksUi.needKind.value = null })
                        else -> RowChip("📅 Need your deadline · $n  ✕", ChipTone.ORANGE, onClick = { MyTasksUi.needKind.value = null })
                    })
                }
                if (sel == ASSIGNED_LIST && givers.size > 1) {
                    item(key = "from") {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ChipHeading("FROM")
                            FilterChip(selected = fromSel == null, onClick = { fromSel = null }, label = { Text("All") })
                            givers.forEach { g -> FilterChip(selected = fromSel == g, onClick = { fromSel = if (fromSel == g) null else g }, label = { Text(g) }) }
                        }
                    }
                }
                if (sel == HELPING_LIST) helpingItems(meUid, helpThreads, helpSeen, helpDoneOpen) { helpDoneOpen = !helpDoneOpen }
                val freshOnTop = if (newOnTop) viewPending.filter { it.id in newIds }.sortedByDescending { it.id } else emptyList()
                if (freshOnTop.isNotEmpty()) {
                    freshOnTop.forEach { mark(it.id, "g-new") }
                    item(key = "g-new") {
                        Column {
                            DayHeader("New", "${freshOnTop.size}", MaterialTheme.colorScheme.primary)
                            TaskGroup {
                                freshOnTop.forEachIndexed { i, t ->
                                    if (i > 0) HorizontalDivider(Modifier.padding(start = 52.dp))
                                    row(t, showList = false)
                                }
                            }
                        }
                    }
                }
                if (viewPending.isEmpty() && sel != HELPING_LIST) {
                    item(key = "empty-one") {
                        when {
                            starredOnly -> HintText("No starred tasks here.")
                            sel == ASSIGNED_LIST -> HintText("Nothing given to you right now.")
                            viewDone.isNotEmpty() -> EmptyPicture(Icons.Rounded.DoneAll, "All done here", "Well done! Nothing left on this list.")
                            else -> EmptyPicture(
                                Icons.Rounded.TaskAlt,
                                "No tasks yet",
                                "Your own to-dos, apart from follow-ups. A time is optional: tasks without one wait in To review.",
                                button = "＋ New task",
                                onButton = { newKind = sub }
                            )
                        }
                    }
                }
                if (current == null || current.byDate) {
                    // By date: Overdue / Today / Tomorrow / dates, like Follow-ups (All lists and By date lists).
                    allGroups(viewPending.filter { it !in freshOnTop }, now).forEach { (title, group) ->
                        group.forEach { mark(it.id, "g-$title") }
                        item(key = "g-$title") {
                            Column {
                                DayHeader(
                                    title,
                                    "${group.size}",
                                    when (title) {
                                        "Overdue", PINNED -> MaterialTheme.colorScheme.error
                                        "Today" -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                TaskGroup {
                                    group.forEachIndexed { i, t ->
                                        if (i > 0) HorizontalDivider(Modifier.padding(start = 52.dp))
                                        row(t, showList = current == null)
                                    }
                                }
                            }
                        }
                    }
                } else if (viewPending.isNotEmpty()) {
                    viewPending.forEach { mark(it.id, "list-${current.id}") }
                    item(key = "list-${current.id}") {
                        TaskGroup {
                            ReorderableTasks(
                                tasks = sortedForList(viewPending, false),
                                enabled = !starredOnly,
                                onDrop = { ids ->
                                    // Keep the hidden (starred-off) tasks after the moved ones.
                                    MyTaskStore.reorder(ids)
                                },
                            ) { t, handle -> row(t, showList = false, handle = handle) }
                        }
                    }
                }
                if (viewDone.isNotEmpty()) {
                    item(key = "completed") { CompletedHeader(viewDone.size, completedOpen) { completedOpen = !completedOpen } }
                    if (completedOpen) {
                        viewDone.forEach { mark(it.id, "completed-list") }
                        item(key = "completed-list") {
                            TaskGroup {
                                viewDone.forEachIndexed { i, t ->
                                    if (i > 0) HorizontalDivider(Modifier.padding(start = 52.dp))
                                    row(t, showList = current == null)
                                }
                            }
                        }
                    }
                }
            } else {
                item(key = "progress") { DossierProgress(day, now, doneToday, allTodays.size) }
                // N16 the same size as every other chip.
                item(key = "dossier-star") { SmallChip(RowChip("★ Starred", if (dossierStarred) ChipTone.BLUE else ChipTone.MUTED, onClick = { dossierStarred = !dossierStarred })) }
                if (shownDossier.isEmpty()) {
                    item(key = "empty-dossier") {
                        if (dossierStarred) HintText("No starred dossier tasks.")
                        else EmptyPicture(
                            Icons.Rounded.EventRepeat,
                            "No dossier tasks",
                            if (TeamDossier.webOnly()) (if (TeamDossier.ownerIsMe()) "You set your dossier on the website (Team › Dossier)." else "Your dossier is set by ${TeamDossier.ownerFirst()} on the website.") + " New tasks show here with a notification."
                            else "The tasks you do on set days, like checking the cash book every morning. Tick each one when it's done, or say why not.",
                            button = "＋ New dossier task".takeUnless { TeamDossier.webOnly() },
                            onButton = { newKind = sub }
                        )
                    }
                }
                val shown = dosOf(key)
                if (shown.isEmpty() && shownDossier.isNotEmpty()) item(key = "empty-tab") {
                    HintText(if (key == DOS_KEYS[0]) "Nothing in your dossier today." else "No dossier tasks here.")
                }
                // 13 Dec (PHONE28) Ticks only in Today; the other tabs show the plan (schedule, next date, Timeline).
                val inToday = key == DOS_KEYS[0]
                if (!inToday && shown.isNotEmpty()) item(key = "tick-hint") { HintText("Tick your tasks in the Today tab") }
                items(shown, key = { "d${it.id}" }) { t ->
                    // A missed copy in its Extra days: the same task on its own day, with a red late chip.
                    val late = lateOf[t.id]?.takeIf { inToday }
                    val rowDay = late?.date ?: day
                    val isToday = inToday && (t.isOn(day) || late != null)
                    Box(Modifier.animateItem()) {
                    DossierRow(
                        t = t,
                        day = rowDay,
                        rec = if (isToday) records[DossierStore.key(t.id, rowDay)] else null,
                        now = now,
                        showScore = true,
                        today = isToday,
                        lateChip = late?.chip,
                        showTick = inToday,
                        onTick = { if (isToday) dossierTick(t, rowDay) },
                        onWhy = { if (isToday) whyFor = t to rowDay },
                        onOpen = { historyFor = t },
                        onEdit = { editDossier = t }.takeUnless { TeamDossier.webOnly() || TeamDossier.isTeam(ctx, t.id) },
                        onDelete = { deleteDossier(t) }.takeUnless { TeamDossier.webOnly() || TeamDossier.isTeam(ctx, t.id) },
                        onStar = { DossierStore.setStar(t.id, !t.starred) },
                        highlighted = -t.id == highlightId,
                    )
                    }
                }
            }
        }
        }
        SlimTitleBar(listState, "My tasks", padding.calculateTopPadding(), Modifier.align(Alignment.TopCenter))
        }
    }

    newKind?.let { kind ->
        // Locked 25 Nov: in a team, dossiers are set on the website only (by the owner); the phone sees and ticks them.
        if (kind == MyTasksUi.DOSSIER && TeamDossier.webOnly()) {
            AlertDialog(
                onDismissRequest = { newKind = null },
                title = { Text("Your Dossier") },
                text = { Text("${TeamDossier.ownerFirst()} sets everyone's Dossier on the website. New tasks show here with a notification.") },
                confirmButton = { TextButton(onClick = { newKind = MyTasksUi.ONE_TIME }) { Text("New one-time task") } },
                dismissButton = { TextButton(onClick = { newKind = null }) { Text("OK") } },
            )
        } else if (kind == MyTasksUi.DOSSIER) {
            DossierTaskDialog(
                existing = null,
                onDismiss = { newKind = null },
                onSwitchKind = { newKind = MyTasksUi.ONE_TIME },
            )
        } else {
            MyTaskDialog(
                existing = null,
                onDismiss = { newKind = null },
                onSwitchKind = { newKind = MyTasksUi.DOSSIER }.takeUnless { TeamDossier.webOnly() },
                listId = listSel.takeIf { it >= 0 } ?: MyTaskStore.UNSORTED,
            )
        }
    }
    editTask?.let { t ->
        MyTaskDialog(
            existing = t,
            onDismiss = { editTask = null },
            onSwitchKind = null,
            onDelete = { deleteTask(it) },
            onSaved = { before, after ->
                if (before != null && before.listId != after.listId) {
                    scope.offerUndo(snack, "Moved to ${MyTaskStore.listName(after.listId)}") { MyTaskStore.restore(before) }
                }
            },
            onMoveToFollowUps = { moveFor = it },
        )
    }
    // Move to Follow-ups: New follow-up filled in from the task; on Save the task leaves My tasks.
    moveFor?.let { t -> FollowUpDialog(onDismiss = { moveFor = null }, fromMyTask = t) }
    editDossier?.let { t -> DossierTaskDialog(existing = t, onDismiss = { editDossier = null }, onSwitchKind = null) }

    newTimeFor?.let { t ->
        SnoozeSheet(
            heading = "New time",
            about = t.title,
            sameBase = t.dueAt.takeIf { t.timed },
            onPick = { ms ->
                newTimeFor = null
                openTask = null
                MyTaskStore.setDue(t.id, ms)
                scope.offerUndo(snack, "Moved to ${Fmt.dueLabel(ms)}") { MyTaskStore.restore(t) }
            },
            onPickTime = { newTimeFor = null; newPickFor = t },
            onDismiss = { newTimeFor = null },
            plusRow = true
        )
    }
    newPickFor?.let { t ->
        DateTimePickerFlow(
            initialMs = maxOf(t.dueAt, System.currentTimeMillis() + 60_000L),
            onPicked = { ms ->
                newPickFor = null
                openTask = null
                MyTaskStore.setDue(t.id, ms)
                scope.offerUndo(snack, "Moved to ${Fmt.dueLabel(ms)}") { MyTaskStore.restore(t) }
            },
            onDismiss = { newPickFor = null }
        )
    }
    whyFor?.let { (t, d) ->
        WhyNotSheet(t = t, day = d, rec = records[DossierStore.key(t.id, d)], onDismiss = { whyFor = null })
    }
    historyFor?.let { t ->
        DossierHistoryDialog(
            t = dossier.firstOrNull { it.id == t.id } ?: t,
            onDismiss = { historyFor = null },
            onEdit = { historyFor = null; editDossier = t }.takeUnless { TeamDossier.webOnly() || TeamDossier.isTeam(ctx, t.id) },
        )
    }

    if (newList) {
        ListNameDialog(title = "New list", initial = "", onDismiss = { newList = false }) { n ->
            listSel = MyTaskStore.addList(n).id
            newList = false
        }
    }
    if (renameList && current != null) {
        ListNameDialog(title = "Rename list", initial = current.name, onDismiss = { renameList = false }) { n ->
            MyTaskStore.renameList(current.id, n)
            renameList = false
        }
    }
    if (reorderLists) ReorderListsDialog(lists) { reorderLists = false }
    if (deleteList && current != null) {
        DeleteListDialog(
            list = current,
            count = tasks.count { it.listId == current.id },
            onDismiss = { deleteList = false },
        ) { deleteTasks ->
            deleteList = false
            val name = current.name
            val before = MyTaskStore.deleteList(current.id, deleteTasks)
            listSel = ALL_LISTS
            if (before != null) {
                scope.offerUndo(snack, "Deleted list · $name") {
                    MyTaskStore.restoreLists(before.first, before.second)
                }
            }
        }
    }
}

@Composable
private fun MenuLabel(text: String) =
    ChipHeading(text.uppercase(), modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))

/** 13 Dec (PHONE28) A second tap on the same tick circle within 1 s is ignored (a double tap ticked, unticked, ticked). */
internal object TapGuard {
    private val last = HashMap<String, Long>()
    fun ok(key: String): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - (last[key] ?: 0L) < 1_000L) return false
        last[key] = now
        return true
    }
}

private fun tickOrUntick(ctx: android.content.Context, t: DossierTask, day: LocalDate, rec: DossierRecord?) {
    if (!TapGuard.ok("dos:${t.id}:$day")) return
    val ok = if (rec?.done == true) DossierStore.untick(t.id, day) else DossierStore.tick(t.id, day)
    if (!ok) TeamDossier.lockedToast(ctx)
}

@Composable
private fun HintText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 24.dp)
    )
}

/** One-time / Dossier switch, used on the tab and in the New task window. */
@Composable
private fun KindTabs(selected: Int, oneTimeLabel: String, dossierLabel: String, modifier: Modifier = Modifier.fillMaxWidth(), onSelect: (Int) -> Unit) {
    val kinds = listOf(MyTasksUi.ONE_TIME, MyTasksUi.DOSSIER)
    BoxTabs(listOf(oneTimeLabel, dossierLabel), kinds.indexOf(selected).coerceAtLeast(0), { onSelect(kinds[it]) }, modifier)
}

/** 10 Dec (DG-P3) The Dossier tabs' page keys: Today · All · Daily · Weekly · Monthly. */
private val DOS_KEYS = listOf("d:today", "d:all", "d:daily", "d:weekly", "d:monthly")

/** The round tick box. Ticking fills it with a soft pop, draws the check in and gives a light buzz. */
@Composable
internal fun TickCircle(done: Boolean, missed: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val fill by androidx.compose.animation.animateColorAsState(
        when {
            done -> Teal
            missed -> MaterialTheme.colorScheme.errorContainer
            else -> Color.Transparent
        },
        androidx.compose.animation.core.tween(220), label = "tickFill"
    )
    val pop = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1f) }
    var first by androidx.compose.runtime.remember { mutableStateOf(true) }
    LaunchedEffect(done) {
        if (first) { first = false; return@LaunchedEffect }
        if (done) {
            pop.snapTo(0.8f)
            pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.35f, stiffness = 600f))
        }
    }
    Surface(
        onClick = {
            if (!done) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            onClick()
        },
        enabled = enabled,
        shape = CircleShape,
        color = fill,
        border = if (done || missed) null else BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.size(28.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
    ) {
        Box(contentAlignment = Alignment.Center) {
            androidx.compose.animation.AnimatedVisibility(
                visible = done,
                enter = androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(200)) + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)),
            ) {
                Icon(Icons.Rounded.Check, contentDescription = "Done", tint = Color.White, modifier = Modifier.size(18.dp))
            }
            if (missed) Icon(Icons.Rounded.Close, contentDescription = "Missed", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
        }
    }
}

/** The window shared by New task and Edit, laid out as a card with ✕ and a Save button. */
@Composable
private fun TaskWindow(
    title: String,
    onDismiss: () -> Unit,
    saveLabel: String,
    canSave: Boolean,
    onSave: () -> Unit,
    content: @Composable () -> Unit,
) {
    // Kept clear of the phone's Home/Back buttons; Save stays at the bottom while the form scrolls.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false)
    ) {
        Box(
            Modifier.fillMaxSize().statusBarsPadding().safeBottomPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                    }
                    Column(
                        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        content()
                    }
                    Button(
                        onClick = onSave,
                        enabled = canSave,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) { Text(saveLabel, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Dossier

/** "Today · Tue 14 Oct · 3 of 6 done", the bar, and when the day locks. */
@Composable
private fun DossierProgress(day: LocalDate, now: Long, done: Int, total: Int) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    (if (day == LocalDate.now()) "Today" else "Yesterday") + " · " + day.format(dayFmt),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text("$done of $total done", fontWeight = FontWeight.Bold, color = Teal)
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { if (total == 0) 0f else done.toFloat() / total },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = Teal,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            val lockTonight = Dossier.lockAt(day) - now < 24 * 3_600_000L && day == LocalDate.now()
            Text(
                if (lockTonight) "Tick until 3:00 AM tonight. Then today locks into History."
                else "Tick until 3:00 AM. Then this day locks into History.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * One dossier task: tick box, title, how often it repeats (and when it was ticked), this month's
 * score, and "＋ Why not done?" under every unticked task, whether or not its time has passed.
 */
/**
 * v0.44: Dossier at the end of a review session (Settings › Review › 📋 Dossier on). Only today's blocks whose time
 * has passed and that aren't ticked yet, so nothing is ticked in advance; the same rows and buttons as the Dossier page.
 */
@Composable
fun SessionDossierBlocks() {
    val ctx = LocalContext.current
    val dossier by DossierStore.tasks.collectAsState()
    val records by DossierStore.records.collectAsState()
    val now = System.currentTimeMillis()
    val day = Dossier.openDay(now)
    // Ticked ones stay in place (✓) until the page closes, so the list doesn't jump under your finger.
    val shown = remember(dossier) {
        dossier.filter { it.isOn(day) && it.dueAt(day) <= now && records[DossierStore.key(it.id, day)]?.done != true }.sortedBy { it.minute }
    }
    var whyFor by remember { mutableStateOf<DossierTask?>(null) }
    if (shown.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ChipHeading("📋 DOSSIER · ${shown.count { records[DossierStore.key(it.id, day)]?.done != true }} LEFT")
        shown.forEach { t ->
            DossierRow(
                t = t,
                day = day,
                rec = records[DossierStore.key(t.id, day)],
                now = now,
                showScore = false,
                onTick = { tickOrUntick(ctx, t, day, records[DossierStore.key(t.id, day)]) },
                onWhy = { whyFor = t },
                onOpen = { whyFor = t.takeIf { records[DossierStore.key(it.id, day)]?.done != true } },
                onEdit = null,
                onDelete = null,
            )
        }
    }
    whyFor?.let { t ->
        WhyNotSheet(t = t, day = day, rec = records[DossierStore.key(t.id, day)], onDismiss = { whyFor = null })
    }
}

@Composable
private fun DossierRow(
    t: DossierTask,
    day: LocalDate,
    rec: DossierRecord?,
    now: Long,
    showScore: Boolean,
    today: Boolean = true,
    onTick: () -> Unit,
    onWhy: () -> Unit,
    onOpen: () -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onStar: (() -> Unit)? = null,
    highlighted: Boolean = false,
    /** 10 Dec (DG3) "1 day late" / "2 days late" / "Last day": a missed copy in its Extra days to finish. */
    lateChip: String? = null,
    showTick: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    val done = rec?.done == true
    val wasDue = today && !done && t.dueAt(day) <= now
    // Team edition: a block the Owner set (tick only), maybe with 📷 photo proof.
    val ctx = LocalContext.current
    TeamSync.version.collectAsState().value
    val teamBlock = TeamDossier.isTeam(ctx, t.id)
    val proof = teamBlock && TeamDossier.needsProof(ctx, t.id)
    // THE card: the time as a chip (red once it was due), how often, and its marks; tap opens History · Edit · Delete.
    val chips = buildList {
        add(RowChip(t.frequency, ChipTone.MUTED))
        if (lateChip != null && !done) add(RowChip(lateChip, ChipTone.RED))
        // 13 Dec (PHONE29) A monthly / every-N-weeks task whose day was an off day or a holiday.
        if (today) t.movedFrom(day)?.let { add(RowChip("moved from ${it.format(dayFmt)}", ChipTone.MUTED)) }
        // The note shows only when the card is open; this chip says there is one.
        if (t.note.isNotBlank()) add(RowChip("📝 note", ChipTone.MUTED))
        when {
            done -> add(RowChip("✓ ${Fmt.timeOnly(rec!!.doneAt)}", ChipTone.GREEN))
            !today -> nextDay(t, day)?.let { add(RowChip("next ${it.format(dayFmt)}", ChipTone.MUTED)) }
        }
        if (proof) add(RowChip(if (done && TeamDossier.sent(ctx, t.id, day, TeamDossier.PHOTO)) "📷 sent" else "📷 proof", ChipTone.MUTED))
        if (TeamDossier.isNewToday(ctx, t.id)) add(RowChip("NEW", ChipTone.BLUE))
        if (showScore) {
            val (d, total) = DossierStore.monthScore(t, now)
            if (total > 0) add(RowChip("$d of $total this month", if (d * 100 / total >= 80) ChipTone.GREEN else ChipTone.ORANGE))
        }
        if (today && !done) {
            val reason = rec?.reason.orEmpty()
            add(RowChip(if (reason.isBlank()) "＋ Why not done?" else "“$reason”", ChipTone.ORANGE, onClick = onWhy))
        }
    }
    TaskCard(
        title = t.title,
        done = done,
        onTick = onTick,
        tickEnabled = today,
        showTick = showTick,
        time = t.timeLabel + " – " + Dossier.timeLabel(t.endMinute % (24 * 60)),
        late = wasDue,
        chips = chips,
        starred = t.starred,
        onStar = onStar,
        expanded = open,
        onClick = { open = !open },
        pos = RowPos.SINGLE,
        highlighted = highlighted,
    ) {
        if (t.note.isNotBlank()) Text(t.note, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
        // Just the links: the tick is its Done, and its times are fixed.
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            listOfNotNull(
                RowLink("Timeline", onClick = onOpen),
                onEdit?.let { RowLink("Edit", onClick = it) },
                onDelete?.let { RowLink("Delete", danger = true, onClick = it) },
            ).forEach { l ->
                Text(
                    l.label,
                    color = if (l.danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    modifier = Modifier.clickable(onClick = l.onClick).padding(vertical = 6.dp)
                )
            }
        }
    }
}

/** "🆕 New dossier task from Jahanzaib": what changed, with one OK button. */
@Composable
private fun DossierNewsCard(items: List<TeamDossier.News>, onOk: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val from = TeamDossier.ownerFirst()
    val head = if (items.size == 1) when (items[0].kind) {
        "removed" -> "Dossier task removed by $from"
        "changed" -> "Dossier task changed by $from"
        else -> "🆕 New dossier task from $from"
    } else "🆕 ${items.size} dossier changes from $from"
    Surface(shape = RoundedCornerShape(20.dp), color = cs.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(head, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer)
            items.take(4).forEach {
                Text(
                    (if (it.kind == "removed") "✕ " else if (it.kind == "changed") "✎ " else "＋ ") + it.title + " · " + it.what,
                    fontSize = 13.sp, color = cs.onPrimaryContainer, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
            if (items.size > 4) Text("+ ${items.size - 4} more, see Dossier", fontSize = 12.sp, color = cs.onPrimaryContainer)
            Button(onClick = onOk, modifier = Modifier.padding(top = 4.dp)) { Text("OK, got it") }
        }
    }
}

private fun nextDay(t: DossierTask, after: LocalDate): LocalDate? {
    var d = after.plusDays(1)
    repeat(62) {
        if (t.isOn(d)) return d
        d = d.plusDays(1)
    }
    return null
}

/** "Why not done?": a reason (kept in History, editable until 3:00 AM), or tick it after all. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WhyNotSheet(t: DossierTask, day: LocalDate, rec: DossierRecord?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var reason by remember { mutableStateOf(rec?.reason.orEmpty()) }
    val sheetScope = rememberCoroutineScope()
    val sheetRef = remember { arrayOfNulls<SheetState>(1) }
    val cancel = rememberDiscardGuard(
        changed = { reason != rec?.reason.orEmpty() },
        onClose = onDismiss,
        onKeep = { sheetRef[0]?.let { s -> sheetScope.launch { s.show() } } },
    )
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = {
            if (it == SheetValue.Hidden && reason != rec?.reason.orEmpty()) { cancel(); false } else true
        }
    )
    sheetRef[0] = sheetState
    val due = t.dueAt(day) <= System.currentTimeMillis()

    ModalBottomSheet(onDismissRequest = cancel, sheetState = sheetState) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 28.dp + navBarMissing()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text(t.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "${t.frequency} · ${if (due) "was due" else "due"} ${t.timeLabel}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                trailingIcon = voiceMic(reason) { reason = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Why not done?") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp)
            )
            if (TeamDossier.isTeam(ctx, t.id)) {
                // Team block: a voice note instead of typing, sent to the Owner with the reason.
                var recording by remember { mutableStateOf(false) }
                TeamSync.version.collectAsState().value
                val hasVoice = TeamDossier.sent(ctx, t.id, day, TeamDossier.VOICE)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChipHeading("OR VOICE")
                    TeamHoldToRecord(onState = { recording = it }, onRecorded = { b, d ->
                        if (TeamDossier.sendProof(ctx, t.id, day, TeamDossier.VOICE, b, durMs = d)) {
                            if (reason.isBlank()) reason = "🎤 Voice note"
                            Toast.makeText(ctx, "Voice note sent to ${TeamDossier.ownerFirst()}", Toast.LENGTH_SHORT).show()
                        }
                    }, size = 40.dp)
                    Text(
                        when { recording -> "Recording…"; hasVoice -> "🎤 Voice note sent · tap 🎤 to replace"; else -> "tap 🎤 to record" },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (recording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                (if (TeamDossier.isTeam(ctx, t.id)) "It goes to ${TeamRepo.me.value?.managers?.firstOrNull()?.let { TeamRepo.member(it)?.first } ?: TeamDossier.ownerFirst()}, who accepts it (not counted) or rejects it (Not done). " else "") +
                    "Saved in this task's History. You can change it until the task locks. If you tick the task later, the reason is removed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        if (!DossierStore.tick(t.id, day)) TeamDossier.lockedToast(ctx)
                        else if (rec?.reason.orEmpty().isNotBlank() && TeamDossier.isTeam(ctx, t.id)) DossierReasons.send(ctx, t, day, "")
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Teal, contentColor = Color.White)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("It's done")
                }
                Button(
                    onClick = {
                        if (!DossierStore.setReason(t.id, day, reason)) {
                            TeamDossier.lockedToast(ctx)
                        } else if (TeamDossier.isTeam(ctx, t.id)) {
                            // DG-P4 The reason goes to the person he reports to, who accepts or rejects it.
                            DossierReasons.send(ctx, t, day, reason)
                        }
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Save reason") }
            }
        }
    }
}

/** New dossier task, or Edit: the title, the days it repeats on, the time (required) and "remind me before". */
@Composable
internal fun DossierTaskDialog(
    existing: DossierTask?, onDismiss: () -> Unit, onSwitchKind: (() -> Unit)?, team: TeamBlockEdit? = null,
) {
    val ctx = LocalContext.current
    if (team == null && existing != null && TeamDossier.isTeam(ctx, existing.id)) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(existing.title) },
            text = { Text("✏ Added by ${TeamDossier.byFirst(ctx, existing.id)}. You can tick it or say why not. Blocks never change; only ${TeamDossier.ownerFirst()} can delete one.") },
            confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
        )
        return
    }
    var proof by remember { mutableStateOf(team?.block?.proof ?: false) }
    var afterReview by remember { mutableStateOf(team?.block?.afterReview ?: existing?.afterReview ?: false) }
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    var monthly by remember { mutableStateOf((existing?.monthDay ?: 0) > 0) }
    var days by remember { mutableIntStateOf(existing?.days ?: 0b0111111) }
    var monthDay by remember { mutableIntStateOf(existing?.monthDay?.takeIf { it > 0 } ?: LocalDate.now().dayOfMonth) }
    var minute by remember { mutableStateOf(existing?.minute) }
    var remind by remember { mutableStateOf((existing?.remindBefore ?: 0) > 0) }
    var remindMin by remember { mutableIntStateOf(existing?.remindBefore?.takeIf { it > 0 } ?: 15) }
    var starred by remember { mutableStateOf(existing?.starred ?: false) }
    var endMinute by remember { mutableStateOf(existing?.endMinute) }
    var everyWeeks by remember { mutableIntStateOf(existing?.everyWeeks ?: 1) }
    var onOffDay by remember { mutableStateOf(existing?.onOffDay ?: false) }
    var showClock by remember { mutableStateOf(false) }
    var showEndClock by remember { mutableStateOf(false) }
    val start = remember { listOf(title, note, monthly, days, monthDay, minute, remind, remindMin, starred, endMinute, everyWeeks, onOffDay, proof, afterReview) }
    val cancel = rememberDiscardGuard(
        changed = { listOf(title, note, monthly, days, monthDay, minute, remind, remindMin, starred, endMinute, everyWeeks, onOffDay, proof, afterReview) != start },
        onClose = onDismiss,
    )

    // A team block can't sit on top of another one: fixed blocks never move.
    fun probe(m: Int, e: Int) = TeamBlock(id = "", title = "", minute = m, endMinute = e,
        days = if (monthly) Dossier.ALL_DAYS else days, monthDay = if (monthly) monthDay else 0)
    val clash = team?.let { tb ->
        val m = minute ?: return@let null
        val e = endMinute ?: return@let null
        tb.others.firstOrNull { it.id != tb.block?.id && probe(m, e).clashes(it) }
    }
    // Free slots of the same length in working hours, for one tap.
    val m0 = minute
    val e0 = endMinute
    val free: List<Pair<Int, Int>> = if (team == null || clash == null || m0 == null || e0 == null) emptyList() else {
        val len = (e0 - m0).coerceAtLeast(15)
        (11 * 60..(21 * 60 - len) step 30).filter { st -> team.others.none { it.id != team.block?.id && probe(st, st + len).clashes(it) } }
            .take(3).map { it to it + len }
    }

    TaskWindow(
        title = if (team != null) "Dossier block · ${team.name}" else if (existing == null) "New task" else "Edit dossier task",
        onDismiss = cancel,
        saveLabel = if (team != null) "Save" else "Save dossier task",
        canSave = title.isNotBlank() && minute != null && endMinute != null && (monthly || days != 0) && clash == null,
        onSave = {
            minute?.let { m ->
                val d = if (monthly) Dossier.ALL_DAYS else days
                val md = if (monthly) monthDay else 0
                val rb = if (remind) remindMin else 0
                val end = endMinute ?: minOf(m + 30, 24 * 60)
                val weeks = if (monthly) 1 else everyWeeks
                if (team != null) {
                    team.onSave(
                        TeamBlock(
                            id = team.block?.id ?: TeamBlock.newId(), title = title.trim(), note = note.trim(), minute = m, endMinute = end,
                            days = d, monthDay = md, everyWeeks = weeks, onOffDay = onOffDay, remindBefore = rb, proof = proof,
                            afterReview = afterReview,
                        )
                    )
                    onDismiss()
                    return@let
                }
                if (existing == null) DossierStore.add(title, note, m, d, md, rb, starred, end, weeks, onOffDay, afterReview)
                else DossierStore.edit(existing.id, title, note, m, d, md, rb, starred, end, weeks, onOffDay, afterReview)
                onDismiss()
            }
        }
    ) {
        if (onSwitchKind != null) {
            KindTabs(MyTasksUi.DOSSIER, "One-time", "Dossier (repeat)") { if (it == MyTasksUi.ONE_TIME) onSwitchKind() }
        }
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Dossier task") },
            trailingIcon = voiceMic(title) { title = it },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            trailingIcon = voiceMic(note) { note = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Note (optional)") },
            maxLines = 2,
            shape = RoundedCornerShape(14.dp)
        )

        if (team == null) StarSwitchRow(starred) { starred = it }

        Text("Repeats", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            FilterChip(selected = !monthly && days == Dossier.ALL_DAYS, onClick = { monthly = false; days = Dossier.ALL_DAYS }, label = { Text("Daily") })
            FilterChip(selected = !monthly && days == 0b0111111, onClick = { monthly = false; days = 0b0111111 }, label = { Text("Mon-Sat") })
            FilterChip(
                selected = !monthly && Integer.bitCount(days) == 1,
                onClick = { monthly = false; days = Dossier.dayOfWeekBit(LocalDate.now().dayOfWeek) },
                label = { Text("Weekly") }
            )
            FilterChip(selected = monthly, onClick = { monthly = true }, label = { Text("Monthly") })
        }
        if (!monthly) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DayOfWeek.values().forEach { d ->
                    val on = days and Dossier.dayOfWeekBit(d) != 0
                    Surface(
                        onClick = { days = days xor Dossier.dayOfWeekBit(d) },
                        modifier = Modifier.weight(1f).height(38.dp),
                        shape = RoundedCornerShape(19.dp),
                        color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    ) {
                        Box(contentAlignment = Alignment.Center) { Text(d.name.take(1), fontWeight = FontWeight.Bold) }
                    }
                }
            }
            Text(
                if (days == 0) "Pick at least one day." else "${Dossier.frequency(days, 0)}. Days you leave out are your off days.",
                style = MaterialTheme.typography.bodySmall,
                color = if (days == 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text("Every", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                (1..4).forEach { n ->
                    FilterChip(
                        selected = everyWeeks == n,
                        onClick = { everyWeeks = n },
                        label = { Text(if (n == 1) "Every week" else "$n weeks") }
                    )
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = { monthDay = if (monthDay <= 1) 31 else monthDay - 1 }) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Earlier day")
                }
                Text(
                    "On the ${Dossier.ordinal(monthDay)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalIconButton(onClick = { monthDay = if (monthDay >= 31) 1 else monthDay + 1 }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Later day")
                }
            }
            if (monthDay > 28) {
                Text(
                    "In shorter months it comes on the last day.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // A fixed time block: Start and End book this time in the Calendar every day it comes up.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(true, false).forEach { isStart ->
                OutlinedButton(
                    onClick = { if (isStart) showClock = true else showEndClock = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(if (isStart) "Start" else "End", style = MaterialTheme.typography.labelMedium)
                        val m = if (isStart) minute else endMinute
                        if (m == null) {
                            Text("Pick (required)", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                        } else {
                            Text(Dossier.timeLabel(m % (24 * 60)), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        Text(
            "The Done notification comes at Start. The Calendar keeps Start to End booked.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Also on my off day", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    if (onOffDay) "Comes up on your off day too, when it's one of its days" else "Pauses on your weekly off day",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = onOffDay, onCheckedChange = { onOffDay = it })
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Remind me before", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    if (remind) "An extra notification, ${remindLabel(remindMin)} before" else "Off",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = remind, onCheckedChange = { remind = it })
        }
        if (remind) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Dossier.REMIND_CHOICES.forEach { m ->
                    FilterChip(selected = remindMin == m, onClick = { remindMin = m }, label = { Text(remindLabel(m)) })
                }
            }
        }
        if (clash != null) {
            Surface(shape = RoundedCornerShape(12.dp), color = Tones.late.bg, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "⚠ Clashes with ${clash.title} (${clash.rangeLabel}, ${clash.byFirst.ifBlank { TeamDossier.ownerFirst() }}). " +
                        "Fixed blocks never move. Pick another time.",
                    color = Tones.late.fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(10.dp)
                )
            }
            if (free.isNotEmpty()) {
                ChipHeading("FREE TIMES")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    free.forEach { (a, b) ->
                        SmallChip(RowChip(Dossier.timeLabel(a) + " - " + Dossier.timeLabel(b), ChipTone.BLUE, onClick = { minute = a; endMinute = b }))
                    }
                }
            }
        }
        // 📋 The day's last block: ticked at the end of the evening review, with today's numbers.
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("📋", fontSize = 20.sp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Tick after evening review", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Shows with today's numbers when the evening review ends",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = afterReview, onCheckedChange = { afterReview = it })
            }
        }
        if (team != null) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("📷", fontSize = 20.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Photo proof on tick", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            "His tick opens the camera first. No photo, no tick.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = proof, onCheckedChange = { proof = it })
                }
            }
            Text(
                "Once saved it can't be moved or changed (Undo for 10 seconds).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            team.onDelete?.let { del ->
                TextButton(onClick = { del(); onDismiss() }) { Text("Delete this block", color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    if (showClock) {
        val m = minute ?: (9 * 60)
        ClockDialog(
            initial = LocalTime.of(m / 60, m % 60),
            is24h = DateFormat.is24HourFormat(ctx),
            onPicked = { t ->
                val newStart = t.hour * 60 + t.minute
                // Keep the block's length when the start moves; a new task gets 30 minutes.
                val len = minute?.let { old -> endMinute?.let { it - old } }?.takeIf { it > 0 } ?: 30
                minute = newStart
                endMinute = minOf(newStart + len, 24 * 60)
                showClock = false
            },
            onDismiss = { showClock = false }
        )
    }
    if (showEndClock) {
        val m = endMinute ?: minOf((minute ?: (9 * 60)) + 30, 24 * 60)
        ClockDialog(
            initial = LocalTime.of((m / 60) % 24, m % 60),
            is24h = DateFormat.is24HourFormat(ctx),
            onPicked = { t ->
                val e = t.hour * 60 + t.minute
                // Midnight as the end means the end of the day.
                endMinute = if (e == 0) 24 * 60 else e
                showEndClock = false
            },
            onDismiss = { showEndClock = false }
        )
    }
    val s = minute
    val e = endMinute
    if (s != null && e != null && e <= s && !showClock && !showEndClock) {
        LaunchedEffect(s, e) { endMinute = minOf(s + 30, 24 * 60) }
    }
}

/** The Owner editing a member's Dossier block: whose it is, the block (null = new), and what Save / Delete do. */
class TeamBlockEdit(
    val name: String, val block: TeamBlock?, val onSave: (TeamBlock) -> Unit, val onDelete: (() -> Unit)?,
    /** His blocks already there: a new one can't sit on top of them. */
    val others: List<TeamBlock> = emptyList(),
)

private fun remindLabel(m: Int) = if (m >= 60) "${m / 60} hour" else "$m min"

/** "Review done 5 of 6 days this week", the same in your History and on his day. */
@Composable
internal fun WeekScore(reviewed: Int, days: Int) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(14.dp), color = cs.surface, modifier = Modifier.fillMaxWidth()) {
        Text(
            if (days == 0) "No review days yet this week" else "Review done $reviewed of $days days this week",
            fontWeight = FontWeight.Bold, fontSize = 15.sp,
            color = if (days > 0 && reviewed == days) Teal else cs.onSurface,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

/** A dossier task's History: this month's score and calendar, then every day, ✓ Done or ✕ Missed with the reason. */
@Composable
private fun DossierHistoryDialog(t: DossierTask, onDismiss: () -> Unit, onEdit: (() -> Unit)?) {
    val records by DossierStore.records.collectAsState()
    val now = System.currentTimeMillis()
    val history = remember(records, t) { DossierStore.history(t, now) }
    val open = Dossier.openDay(now)
    val (done, total) = remember(records, t) { DossierStore.monthScore(t, now) }
    val missed = total - done
    val ctx = LocalContext.current
    // 📋 Tick after evening review: each day's report, and this week's score on top.
    val reports = remember(records, t) { if (t.afterReview) DayClose.all(ctx) else emptyMap() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().fitBetweenBars(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "head") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                        Column(Modifier.weight(1f)) {
                            Text(t.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2)
                            Text(
                                "${t.frequency} · ${t.rangeLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        onEdit?.let { TextButton(onClick = it) { Text("Edit") } }
                    }
                }
                if (t.afterReview) item(key = "week") {
                    val (rev, days) = DayClose.weekScore(reports, t::isOn, now)
                    WeekScore(rev, days)
                }
                item(key = "month") {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                open.format(DateTimeFormatter.ofPattern("MMMM", Locale.getDefault())) + " so far",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                                Stat("$done", "done", Teal)
                                Stat("$missed", "missed", MaterialTheme.colorScheme.error)
                                Stat(if (total == 0) "–" else "${done * 100 / total}%", "on record", MaterialTheme.colorScheme.onSurface)
                            }
                            Spacer(Modifier.height(12.dp))
                            MonthGrid(t, open, now)
                        }
                    }
                }
                item(key = "hist-title") {
                    Text("Timeline", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                }
                if (history.isEmpty()) {
                    item(key = "none") { HintText("Its first day is ${t.start.format(dayFmt)}.") }
                }
                items(history, key = { it.date.toString() }) { h ->
                    HistoryLine(h, open, if (t.afterReview && h.status == DossierDay.Status.DONE) reports[h.date.toString()] ?: DayReport(h.date.toString()) else null)
                }
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, color: Color) {
    Column {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = color)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** This month as a calendar: ✓ done, ✕ missed, ? still open, – an off day. */
@Composable
private fun MonthGrid(t: DossierTask, open: LocalDate, now: Long) {
    val first = open.withDayOfMonth(1)
    val offset = first.dayOfWeek.value - 1
    val cells: List<LocalDate?> = List(offset) { null } + (1..open.dayOfMonth).map { first.withDayOfMonth(it) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(
                    it,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (0 until 7).forEach { i ->
                    val d = week.getOrNull(i)
                    Box(Modifier.weight(1f).height(30.dp), contentAlignment = Alignment.Center) {
                        if (d != null) {
                            val rec = DossierStore.record(t.id, d)
                            val (mark, bg, fg) = when {
                                !t.isOn(d) -> Triple("–", Color.Transparent, MaterialTheme.colorScheme.outline)
                                rec?.done == true -> Triple("✓", Teal, Color.White)
                                t.lateFirst(d) && Dossier.isLocked(d, now) -> Triple("–", Color.Transparent, MaterialTheme.colorScheme.outline)
                                Dossier.isLocked(d, now) -> Triple("✕", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.error)
                                else -> Triple("?", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                            Surface(shape = RoundedCornerShape(8.dp), color = bg, modifier = Modifier.fillMaxSize()) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(mark, color = fg, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryLine(h: DossierDay, open: LocalDate, report: DayReport? = null) {
    val (title, sub, color) = when (h.status) {
        DossierDay.Status.DONE -> Triple("✓ Done · ${h.date.format(dayFmt)}", "Ticked ${Fmt.timeOnly(h.doneAt)}", Teal)
        DossierDay.Status.MISSED -> Triple(
            "✕ Missed · ${h.date.format(dayFmt)}",
            if (h.reason.isBlank()) "Locked 3:00 AM · no reason given" else "Locked 3:00 AM",
            MaterialTheme.colorScheme.error
        )
        DossierDay.Status.OPEN -> Triple(
            (if (h.date == open) "Today" else h.date.format(dayFmt)) + " · not ticked yet",
            "Open until 3:00 AM",
            MaterialTheme.colorScheme.primary
        )
    }
    Row(Modifier.fillMaxWidth()) {
        Surface(shape = CircleShape, color = color, modifier = Modifier.padding(top = 6.dp).size(10.dp)) {}
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (h.reason.isNotBlank()) {
                Text("“${h.reason}”", style = MaterialTheme.typography.bodyMedium, color = Amber, modifier = Modifier.padding(top = 2.dp))
            }
            report?.let { r ->
                // Orange: ticked without the evening review.
                Text(r.line, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    color = if (r.reviewed) Teal else ReviewOrange, modifier = Modifier.padding(top = 2.dp))
            }
            HorizontalDivider(Modifier.padding(top = 10.dp))
        }
    }
}

// ---------------------------------------------------------------- To review › Dossier

/**
 * To review › Dossier: today's dossier, ticked and unticked, to tick or say why not. Opened from
 * the review reminder (or the separate dossier reminder). Chips jump to calls and texts waiting.
 */
@Composable
fun DossierReviewScreen(
    resumeKey: Int,
    onBack: () -> Unit,
    onOpenCalls: () -> Unit,
    onOpenOverdueCalls: () -> Unit,
    onOpenTexts: () -> Unit,
) {
    val ctx = LocalContext.current
    val dossier by DossierStore.tasks.collectAsState()
    val records by DossierStore.records.collectAsState()
    val calls by ReminderStore.items.collectAsState()
    val texts = SmsStore.shown(LocalContext.current, SmsStore.items.collectAsState().value)
    val now = rememberNow(resumeKey)
    var whyFor by remember { mutableStateOf<DossierTask?>(null) }
    val myTasks by MyTaskStore.items.collectAsState()
    val needsTime = myTasks.filter { !it.done && !it.timed }.sortedBy { it.createdAt }
    var timeFor by remember { mutableStateOf<MyTask?>(null) }
    var pickFor by remember { mutableStateOf<MyTask?>(null) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val day = Dossier.openDay(now)
    val todays = dossier.filter { it.isOn(day) }.sortedBy { it.minute }
    val left = todays.count { records[DossierStore.key(it.id, day)]?.done != true }
    val callsToReview = calls.count { it.done && it.review }
    val callsOverdue = calls.count { !it.done && it.dueAt <= now }
    val textsToReview = texts.count { !it.done && it.review != null }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SwipeSnackbarHost(snack) }) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                    Text("To review", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                }
            }
            item(key = "chips") {
                BoxTabs(
                    labels = listOf("Calls ${callsToReview + callsOverdue}", "Texts $textsToReview", "Dossier $left left"),
                    selected = 2,
                    onSelect = { i ->
                        when (i) {
                            0 -> if (callsToReview > 0 || callsOverdue == 0) onOpenCalls() else onOpenOverdueCalls()
                            1 -> onOpenTexts()
                        }
                    },
                )
            }
            if (needsTime.isNotEmpty()) {
                item(key = "needs-time") {
                    Column {
                        DayHeader("⏱ Needs a time", "${needsTime.size}", MaterialTheme.colorScheme.onSurfaceVariant)
                        TaskGroup {
                            needsTime.forEachIndexed { i, t ->
                                if (i > 0) HorizontalDivider(Modifier.padding(start = 52.dp))
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TickCircle(done = false) {
                                        MyTaskStore.setDone(t.id, true)
                                        scope.offerUndo(snack, "Done · ${t.title}") { MyTaskStore.restore(t) }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(t.title, fontWeight = FontWeight.Bold)
                                        Text(
                                            MyTaskStore.listName(t.listId),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    FilledTonalButton(onClick = { timeFor = t }) {
                                        Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Set time")
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item(key = "hint") {
                Text(
                    "Today's dossier. Tick what's done, or say why not. Locks at 3:00 AM.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (todays.isEmpty()) {
                item(key = "empty") { HintText("No dossier tasks today.") }
            }
            items(todays, key = { it.id }) { t ->
                DossierRow(
                    t = t,
                    day = day,
                    rec = records[DossierStore.key(t.id, day)],
                    now = now,
                    showScore = false,
                    onTick = { tickOrUntick(ctx, t, day, records[DossierStore.key(t.id, day)]) },
                    onWhy = { whyFor = t },
                    onOpen = { whyFor = t.takeIf { records[DossierStore.key(it.id, day)]?.done != true } },
                    onEdit = null,
                    onDelete = null,
                )
            }
            item(key = "lock") {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "At 3:00 AM the day is saved to History. Unticked tasks become Missed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    whyFor?.let { t ->
        WhyNotSheet(t = t, day = day, rec = records[DossierStore.key(t.id, day)], onDismiss = { whyFor = null })
    }
    timeFor?.let { t ->
        SnoozeSheet(
            heading = "Set time",
            about = t.title,
            onPick = { ms ->
                timeFor = null
                MyTaskStore.setDue(t.id, ms)
                scope.offerUndo(snack, "Set for ${Fmt.dueLabel(ms)}") { MyTaskStore.restore(t) }
            },
            onPickTime = { timeFor = null; pickFor = t },
            onDismiss = { timeFor = null }
        )
    }
    pickFor?.let { t ->
        DateTimePickerFlow(
            initialMs = QuickTime.OnDay(1, 10).toOption().whenMs,
            onPicked = { ms ->
                pickFor = null
                MyTaskStore.setDue(t.id, ms)
                scope.offerUndo(snack, "Set for ${Fmt.dueLabel(ms)}") { MyTaskStore.restore(t) }
            },
            onDismiss = { pickFor = null }
        )
    }
}

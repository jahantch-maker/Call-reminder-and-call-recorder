package com.callbackreminder.app

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.rounded.MoreVert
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhoneCallback
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate
import java.time.ZoneId
import androidx.compose.material3.FilterChip
import androidx.compose.material.icons.rounded.ArrowDropDown
import kotlinx.coroutines.launch

/** What the Follow-ups tab shows: everything together, or (from Filter) only calls or only texts. */
object FollowUpsUi {
    const val ALL = 0
    const val CALLS = 1
    const val TEXTS = 2

    const val SORT_DUE = 0
    const val SORT_CREATED = 1
    const val SORT_PERSON = 2

    /** Another screen asked for a view (e.g. Home's Calls tile). */
    val view = MutableStateFlow<Int?>(null)

    /** Home's Needs you line: only the WAITING ON YOU cards of this kind ([STUCK], [EXTEND]), with ✕ Show all. */
    val needKind = MutableStateFlow<Int?>(null)
    const val STUCK = 0
    const val EXTEND = 1
    /** N14 tasks you gave still waiting for his deadline. */
    const val NO_DATE = 2

    /** N17 You left the tab: next visit lands on All, with no Needs you filter. */
    val leftTab = MutableStateFlow(false)

    /** N17 One tab per person in the name row: a team member, else the number, else the name; [NO_PERSON] last. */
    const val NO_PERSON = "none"
    fun personKey(number: String, name: String): String =
        Work.personKey(number).ifEmpty { if (name.isBlank()) NO_PERSON else "n:" + name.trim().lowercase() }

    /** "Show in Follow-ups ›": this follow-up (its row key) is scrolled to and outlined for a moment. */
    val showEntry = MutableStateFlow<String?>(null)
}

/**
 * The Follow-ups tab: every follow-up once, a call and its texts together, as the same card as My tasks. Open | Done
 * in the box at the top with ★, then the name row (All · names, swipe to change) and "↕ Due time ▾".
 */
@Composable
fun FollowUpsScreen(resumeKey: Int, onOpenTextSettings: () -> Unit, onOpenToSchedule: () -> Unit) {
    val ctx = LocalContext.current
    var done by rememberSaveable { mutableStateOf(false) }
    var personKey by rememberSaveable { mutableStateOf<String?>(null) }
    var sort by rememberSaveable { mutableIntStateOf(FollowUpsUi.SORT_DUE) }
    var starredOnly by rememberSaveable { mutableStateOf(false) }
    // N17 Leaving the tab (Home or any tab) and coming back lands on All; a Timeline opened and closed keeps it.
    // 6 Dec (ND3) Everything resets, so nothing hides behind a filter: All people, ☆ off, open ones (not Done).
    val left by FollowUpsUi.leftTab.collectAsState()
    // 13 Dec (PHONE21) Lists keep their spot under a Timeline; coming back from another tab starts them at the top.
    var fresh by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(left) {
        if (!left) return@LaunchedEffect
        FollowUpsUi.leftTab.value = false
        fresh++
        personKey = null
        starredOnly = false
        done = false
    }
    var reveal by remember { mutableStateOf<String?>(null) }
    var editLink by remember { mutableStateOf<Long?>(null) }
    val asked by FollowUpsUi.view.collectAsState()
    // Show (Calls only / Texts only) is gone: a request for one just opens the list.
    LaunchedEffect(asked) {
        asked ?: return@LaunchedEffect
        FollowUpsUi.view.value = null
    }
    /** Shows this follow-up: the filters that could hide it are cleared, Open or Done as it is, then scrolled to. */
    fun show(e: FuEntry?) {
        e ?: return
        personKey = null
        starredOnly = false
        done = !e.open
        reveal = e.key
    }
    fun everything() = entries(ReminderStore.items.value, SmsStore.items.value)
    // A request for a call or a text (a notification, search, Home) shows it here.
    val callShow by CallsUi.showRequest.collectAsState()
    val callTab by CallsUi.tabRequest.collectAsState()
    val textShow by SmsUi.showRequest.collectAsState()
    val textTab by SmsUi.tabRequest.collectAsState()
    val textEdit by SmsUi.editRequest.collectAsState()
    val entryShow by FollowUpsUi.showEntry.collectAsState()
    LaunchedEffect(callShow) {
        val id = callShow ?: return@LaunchedEffect
        CallsUi.showRequest.value = null
        show(everything().firstOrNull { it.call?.id == id })
    }
    LaunchedEffect(textShow) {
        val id = textShow ?: return@LaunchedEffect
        SmsUi.showRequest.value = null
        show(everything().firstOrNull { it.text?.id == id })
    }
    LaunchedEffect(callTab) {
        val t = callTab ?: return@LaunchedEffect
        CallsUi.tabRequest.value = null
        done = t == CallsUi.DONE
    }
    LaunchedEffect(textTab) {
        val t = textTab ?: return@LaunchedEffect
        SmsUi.tabRequest.value = null
        done = t == 2
    }
    LaunchedEffect(textEdit) {
        val id = textEdit ?: return@LaunchedEffect
        SmsUi.editRequest.value = null
        val t = SmsStore.get(id) ?: return@LaunchedEffect
        done = false
        editLink = FollowUps.ensureLink(ctx, null, t)
    }
    LaunchedEffect(entryShow) {
        val key = entryShow ?: return@LaunchedEffect
        FollowUpsUi.showEntry.value = null
        show(everything().firstOrNull { it.key == key })
    }

    FollowUpsAll(
        resumeKey = resumeKey,
        showDone = done,
        sort = sort,
        starredOnly = starredOnly,
        personKey = personKey,
        onPerson = { personKey = it },
        onDoneTab = { done = it },
        onSort = { sort = it },
        onStarred = { starredOnly = it },
        onOpenToSchedule = onOpenToSchedule,
        reveal = reveal,
        onRevealed = { reveal = null },
        editLink = editLink,
        onEditLink = { editLink = it },
        fresh = fresh,
    )
}

/** Open | Done in the box with ★, then the name row (N17), then "↕ Due time ▾". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FollowUpsBar(
    done: Boolean,
    openCount: Int,
    doneCount: Int,
    sort: Int,
    starredOnly: Boolean,
    people: List<UTab>,
    personIndex: Int,
    pos: () -> Float,
    onDoneTab: (Boolean) -> Unit,
    onSort: (Int) -> Unit,
    onStarred: (Boolean) -> Unit,
    onPerson: (Int) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val sorts = listOf(FollowUpsUi.SORT_DUE to "Due time", FollowUpsUi.SORT_CREATED to "Created", FollowUpsUi.SORT_PERSON to "Person")
    // N18 The header's own 10 dp gaps space these rows, the same as My tasks.
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BoxTabs(listOf("Open · $openCount", "Done · $doneCount"), if (done) 1 else 0, { onDoneTab(it == 1) }, Modifier.weight(1f))
        StarToggle(starredOnly, onStarred)
    }
    UnderlineTabs(people, personIndex, onPerson, pos)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box {
            SmallChip(RowChip("↕ ${sorts.firstOrNull { it.first == sort }?.second ?: "Due time"} ▾", ChipTone.MUTED, onClick = { menu = true }))
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                MenuHeading("SORT")
                sorts.forEach { (v, label) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        leadingIcon = if (sort == v) ({ Icon(Icons.Rounded.Check, contentDescription = null) }) else null,
                        onClick = { menu = false; onSort(v) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuHeading(text: String) =
    ChipHeading(text.uppercase(), modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))


/** One follow-up in the list: a call, its texts, or both. */
internal class FuEntry(val call: Reminder?, val text: SmsReminder?) {
    val key: String = when {
        call?.linkId?.let { it != 0L } == true -> "link-${call.linkId}"
        text?.linkId?.let { it != 0L } == true -> "link-${text.linkId}"
        call != null -> "call-${call.id}"
        else -> "text-${text!!.id}"
    }
    val callPending: Boolean get() = call != null && !call.done
    val textActive: Boolean get() = text != null && text.active
    val callReview: Boolean get() = call != null && call.done && call.review
    val textReview: Boolean get() = text != null && !text.done && text.review != null
    val inReview: Boolean get() = callReview || textReview
    val open: Boolean get() = callPending || textActive || callReview || textReview
    val hidden: Boolean
        get() = !callPending && !textActive &&
            (!callReview || call!!.reviewLaterUntil > System.currentTimeMillis()) &&
            (!textReview || text!!.reviewLaterUntil > System.currentTimeMillis()) && open

    val name: String get() = PersonNames.of(number, call?.name ?: text!!.name)
    val number: String get() = call?.number ?: text!!.number
    val person: String get() = call?.title ?: text!!.title
    val createdAt: Long get() = minOf(call?.createdAt ?: Long.MAX_VALUE, text?.createdAt ?: Long.MAX_VALUE)
    val finishedAt: Long get() = maxOf(call?.doneAt ?: 0L, text?.doneAt ?: 0L)
    val moved: Boolean get() = FollowUps.wasMoved(call, text)

    /** When it sorts: the call's due time, else the next text. */
    val at: Long
        get() = when {
            callPending -> call!!.dueAt
            textActive -> text!!.alarmAt
            textReview -> text!!.reviewAt
            else -> call?.doneAt ?: text?.doneAt ?: 0L
        }

    val title: String
        get() = when {
            call != null && call.note.isNotBlank() -> call.note
            text != null -> text.message
            else -> call!!.headline()
        }
}

internal fun entries(calls: List<Reminder>, texts: List<SmsReminder>): List<FuEntry> {
    val out = mutableListOf<FuEntry>()
    val links = (calls.map { it.linkId } + texts.map { it.linkId }).filter { it != 0L }.toSet()
    links.forEach { link ->
        val c = calls.filter { it.linkId == link }.let { l -> l.firstOrNull { !it.done || it.review } ?: l.maxByOrNull { it.id } }
        val t = texts.filter { it.linkId == link }.let { l -> l.firstOrNull { !it.done } ?: l.maxByOrNull { it.id } }
        out += FuEntry(c, t)
    }
    calls.filter { it.linkId == 0L }.forEach { out += FuEntry(it, null) }
    texts.filter { it.linkId == 0L }.forEach { out += FuEntry(null, it) }
    return out
}

@Composable
private fun FollowUpsAll(
    resumeKey: Int,
    showDone: Boolean,
    sort: Int,
    starredOnly: Boolean,
    personKey: String?,
    onPerson: (String?) -> Unit,
    onDoneTab: (Boolean) -> Unit,
    onSort: (Int) -> Unit,
    onStarred: (Boolean) -> Unit,
    onOpenToSchedule: () -> Unit,
    reveal: String? = null,
    onRevealed: () -> Unit = {},
    editLink: Long?,
    onEditLink: (Long?) -> Unit,
    fresh: Int = 0,
) {
    val ctx = LocalContext.current
    val calls by ReminderStore.items.collectAsState()
    val texts = SmsStore.shown(LocalContext.current, SmsStore.items.collectAsState().value)
    val toSchedule by ToScheduleStore.items.collectAsState()
    val myTasks by MyTaskStore.items.collectAsState()
    val stars by FuStars.keys.collectAsState()
    LaunchedEffect(Unit) { FuStars.load(ctx) }
    var showNew by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    val fu = rememberFuController(snack)
    val schedScope = androidx.compose.runtime.rememberCoroutineScope()
    val sched = remember(snack) { SchedActions(schedScope, snack) }
    // A text notification's "Not done, text again" opens its follow-up in the editor.
    LaunchedEffect(editLink) {
        val link = editLink ?: return@LaunchedEffect
        onEditLink(null)
        fu.editLink = link
    }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = System.currentTimeMillis()
        }
    }
    LaunchedEffect(resumeKey) { now = System.currentTimeMillis() }

    fun starred(e: FuEntry): Boolean = e.call?.starred ?: (e.key in stars)
    val every = entries(calls, texts)
    // N17 The name row: the people with follow-ups in THIS tab (Open counts on Open, Done on Done), most first,
    // ties A-Z, "No person" last; 6 Dec team members first (green counts), then a thin line, then everyone else; the picked one stays picked when the order changes.
    val keyOf = remember(every) { every.associate { it.key to FollowUpsUi.personKey(it.number, it.person) } }
    val inTab = every.filter { (!starredOnly || starred(it)) && if (showDone) !it.open else it.open && !it.hidden }
    // 12 Dec (PHONE18) Follow-ups with no date count too, so a person whose only follow-up has no date still gets a tab.
    val schedIn = if (showDone) emptyList() else toSchedule.filter { !starredOnly || it.starred }
    val people = remember(inTab, schedIn, personKey) {
        val groups = inTab.groupBy { keyOf[it.key] ?: FollowUpsUi.NO_PERSON }.toMutableMap()
        val sched = schedIn.groupBy { FollowUpsUi.personKey(it.number, it.name) }
        sched.keys.forEach { k -> if (k !in groups) groups[k] = emptyList() }
        if (personKey != null && personKey !in groups) groups[personKey] = emptyList()
        val named = groups.filterKeys { it != FollowUpsUi.NO_PERSON }.map { (k, l) ->
            val any = l.firstOrNull() ?: every.firstOrNull { keyOf[it.key] == k }
            val s0 = sched[k]?.firstOrNull()
            val number = any?.number ?: s0?.number.orEmpty()
            val member = number.takeIf { it.isNotBlank() }?.let { TeamRepo.memberByNumber(it) }
            val label = member?.first ?: any?.let { e -> Names.first(e.person) ?: e.person.ifBlank { e.number } }
                ?: s0?.let { Names.first(it.name) ?: it.name.ifBlank { it.number } } ?: "?"
            UTab(k, label, l.size + (sched[k]?.size ?: 0), team = member != null)
        }.sortedWith(compareBy({ !it.team }, { -it.badge }, { it.label.lowercase() }))
        val noPerson = (groups[FollowUpsUi.NO_PERSON]?.size ?: -1).let { n -> if (n < 0 && sched[FollowUpsUi.NO_PERSON] == null) null else n.coerceAtLeast(0) + (sched[FollowUpsUi.NO_PERSON]?.size ?: 0) }
        listOf(UTab("all", "All", inTab.size + schedIn.size)) + named + listOfNotNull(noPerson?.let { UTab(FollowUpsUi.NO_PERSON, "No person", it) })
    }
    val personIndex = people.indexOfFirst { it.key == (personKey ?: "all") }.coerceAtLeast(0)
    val shown = every.filter {
        (!starredOnly || starred(it)) && (personKey == null || keyOf[it.key] == personKey)
    }
    val all = shown.filter { it.open && !it.hidden }
    // WAITING ON YOU: tasks you gave where he is stuck, asks to extend or asked a question, pinned on top until answered.
    val teamTasks by TeamRepo.tasks.collectAsState()
    val needKind by FollowUpsUi.needKind.collectAsState()
    val kinds = remember(teamTasks, calls, texts) {
        if (!TeamRepo.activeNow) emptyMap() else every.mapNotNull { e ->
            val t = TeamUi.taskOfLink(ctx, e.call?.linkId?.takeIf { it != 0L } ?: e.text?.linkId ?: 0L, teamTasks)
                ?.takeIf { it.fromUid == TeamRepo.uid } ?: return@mapNotNull null
            when {
                t.open && t.stuck -> FollowUpsUi.STUCK
                t.asking -> FollowUpsUi.EXTEND
                else -> null
            }?.let { e.key to it }
        }.toMap()
    }
    // N14 "📅 n deadline pending": the tasks you gave still waiting for his deadline (live, like Stuck and Extend).
    val noDate = remember(teamTasks, calls, texts, now) {
        if (!TeamRepo.activeNow) emptySet() else every.mapNotNull { e ->
            TeamUi.taskOfLink(ctx, e.call?.linkId?.takeIf { it != 0L } ?: e.text?.linkId ?: 0L, teamTasks)
                ?.takeIf { it.fromUid == TeamRepo.uid && TeamUi.deadlinePending(ctx, it, now) }?.let { e.key }
        }.toSet()
    }
    val pinned = if (needKind == FollowUpsUi.NO_DATE) all.filter { it.key in noDate }.sortedBy { it.at }
        else all.filter { it.key in kinds && (needKind == null || kinds[it.key] == needKind) }.sortedWith(compareBy({ kinds[it.key] }, { it.at }))
    // A Needs you line opened this: Open tab, everyone, every follow-up; all outlined for a moment.
    var needFlash by remember { mutableStateOf(false) }
    LaunchedEffect(needKind) {
        if (needKind == null) return@LaunchedEffect
        onDoneTab(false); onPerson(null); onStarred(false)
        needFlash = true
        delay(2_000L)
        needFlash = false
    }
    // The last one cleared: "✓ All done" for 2 seconds, then the normal view by itself.
    var allDone by remember { mutableStateOf(false) }
    LaunchedEffect(needKind, pinned.isEmpty()) {
        if (needKind == null || pinned.isNotEmpty()) return@LaunchedEffect
        allDone = true
        delay(2_000L)
        allDone = false
        FollowUpsUi.needKind.value = null
    }
    val rest = if (needKind != null) emptyList() else all.filter { it.key !in kinds }
    val review = rest.filter { it.inReview }.sortedByDescending { it.at }
    val open = rest.filter { !it.inReview }.sortedBy { it.at }
    val overdue = open.filter { it.callPending && it.at <= now }
    val ahead = open.filter { !(it.callPending && it.at <= now) }
    val finished = shown.filter { !it.open }.sortedByDescending { it.finishedAt }
    // 12 Dec (PHONE18) Follow-ups with no date: the last group, on All and on each person's page.
    val noTimeHere = if (showDone) emptyList() else
        schedIn.filter { personKey == null || FollowUpsUi.personKey(it.number, it.name) == personKey }.sortedBy { it.createdAt }
    val today = LocalDate.now(ZoneId.systemDefault())
    val cs = MaterialTheme.colorScheme

    Scaffold(
        containerColor = cs.background,
        snackbarHost = { SwipeSnackbarHost(snack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showNew = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Follow-up") },
                containerColor = cs.primary,
                contentColor = cs.onPrimary,
            )
        }
    ) { padding ->
        PullRefresh(Modifier.fillMaxSize()) {
        // N18 The people slide like Google Tasks: one page per person, the header above them.
        val selKey = personKey ?: "all"
        val keys = if (needKind == null) people.map { it.key } else listOf(selKey)
        val pages = rememberPageLists(fresh)
        val pager = rememberTabPager(keys, selKey) { k -> onPerson(k.takeIf { it != "all" }) }
        val pagerScope = androidx.compose.runtime.rememberCoroutineScope()
        val listState = pages.of(selKey)
        var outlined by remember { mutableStateOf<String?>(null) }
        // Cleared only at the end: clearing it first restarted this effect and cancelled the scroll.
        LaunchedEffect(reveal) {
            val key = reveal ?: return@LaunchedEffect
            outlined = key
            listState.revealKey(key)
            kotlinx.coroutines.delay(3_000L)
            if (outlined == key) outlined = null
            onRevealed()
        }
        TabPagerLayout(pager, keys, pages, swipe = keys.size > 1, header = {
            Column(
                Modifier.fillMaxWidth().background(cs.background).padding(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PageTitleRow(
                    "Follow-ups",
                    when {
                        overdue.isNotEmpty() && review.isNotEmpty() -> "${overdue.size} overdue · ${review.size} to review"
                        overdue.isNotEmpty() -> "${overdue.size} overdue"
                        review.isNotEmpty() -> "${review.size} to review"
                        open.isEmpty() && noTimeHere.isEmpty() -> "All caught up"
                        else -> "${open.size + noTimeHere.size} open"
                    },
                    red = overdue.isNotEmpty() || review.isNotEmpty(),
                )
                val swiping = keys.size > 1
                FollowUpsBar(
                    done = showDone,
                    openCount = all.size,
                    doneCount = finished.size,
                    sort = sort,
                    starredOnly = starredOnly,
                    people = people,
                    personIndex = if (swiping) pager.currentPage else personIndex,
                    pos = { if (swiping) pager.currentPage + pager.currentPageOffsetFraction else personIndex.toFloat() },
                    onDoneTab = onDoneTab,
                    onSort = onSort,
                    onStarred = onStarred,
                    onPerson = { i ->
                        if (swiping) pagerScope.launch { pager.animateScrollToPage(i) }
                        else onPerson(people[i].key.takeIf { k -> k != "all" })
                    },
                )
            }
        }) { pageKey, state, top ->
        // This page's follow-ups (the same filters as before, for its own person).
        val pk = pageKey.takeIf { it != "all" }
        val shown = every.filter { (!starredOnly || starred(it)) && (pk == null || keyOf[it.key] == pk) }
        val all = shown.filter { it.open && !it.hidden }
        val pinned = if (needKind == FollowUpsUi.NO_DATE) all.filter { it.key in noDate }.sortedBy { it.at }
            else all.filter { it.key in kinds && (needKind == null || kinds[it.key] == needKind) }.sortedWith(compareBy({ kinds[it.key] }, { it.at }))
        val rest = if (needKind != null) emptyList() else all.filter { it.key !in kinds }
        val review = rest.filter { it.inReview }.sortedByDescending { it.at }
        val open = rest.filter { !it.inReview }.sortedBy { it.at }
        val overdue = open.filter { it.callPending && it.at <= now }
        val ahead = open.filter { !(it.callPending && it.at <= now) }
        val finished = shown.filter { !it.open }.sortedByDescending { it.finishedAt }
        // 12 Dec (PHONE18) No date follow-ups on All and on every person's page, as the LAST group (like My tasks).
        val noTimeHere = if (showDone || needKind != null) emptyList() else
            schedIn.filter { pk == null || FollowUpsUi.personKey(it.number, it.name) == pk }.sortedBy { it.createdAt }
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = padding.calculateBottomPadding() + 96.dp
            ),
        ) {
            // Room for the header, which scrolls away with this list; then the same 10 dp gap as My tasks.
            item(key = "top") { Spacer(Modifier.height(top + 10.dp)) }

            fun block(key: String, title: String, count: String, color: Color, list: List<FuEntry>) {
                if (list.isEmpty()) return
                item(key = "group-$key") { Box(Modifier.animateItem()) { DayHeader(title, count, color) } }
                itemsIndexed(list, key = { _, e -> e.key }) { i, e ->
                    Box(Modifier.animateItem()) { fu.Card(e, rowPos(i, list.size), now, starred(e), highlighted = outlined == e.key || (needFlash && key == "waiting")) }
                }
            }

            if (showDone) {
                if (finished.isEmpty()) {
                    item(key = "empty-done") {
                        EmptyPicture(Icons.Rounded.DoneAll, "No finished follow-ups yet", "Finished follow-ups show here, newest first.")
                    }
                }
                byDay(finished) { it.finishedAt }.forEach { (day, list) ->
                    block("done-$day", RowFmt.dayTitle(day), "${list.size} done", cs.onSurfaceVariant, list)
                }
            } else {
                if (needKind != null) {
                    item(key = "need-kind") {
                        val label = when (needKind) { FollowUpsUi.STUCK -> "⚠ Stuck"; FollowUpsUi.EXTEND -> "📅 Deadline requests"; else -> "📅 Deadline pending" }
                        Box(Modifier.padding(bottom = 6.dp)) {
                            SmallChip(if (allDone) RowChip("✓ All done", ChipTone.GREEN)
                                else RowChip("$label · ${pinned.size}  ✕", ChipTone.BLUE, onClick = { FollowUpsUi.needKind.value = null }))
                        }
                    }
                }
                // 12 Dec (PHONE18) Order everywhere: Needs you (WAITING ON YOU) → Plot files CC → Overdue → days → No date.
                block("waiting", "WAITING ON YOU", "${pinned.size}", cs.error, pinned)
                // Plot files: steps you are CC on (start / done / late), read-only.
                val ccRows = if (needKind != null || pk != null || starredOnly) emptyList() else teamTasks.mapNotNull { t ->
                    TeamRepo.uid?.let { me -> PlotUi.ccStatus(t, me, now) }?.let { t to it }
                }.sortedBy { it.first.due }
                if (ccRows.isNotEmpty()) {
                    item(key = "group-plotcc") { Box(Modifier.animateItem()) { DayHeader("PLOT FILES · CC", "${ccRows.size}", cs.primary) } }
                    itemsIndexed(ccRows, key = { _, r -> "cc-${r.first.id}" }) { i, r ->
                        Box(Modifier.animateItem()) { PlotCcCard(r.first, r.second, now, rowPos(i, ccRows.size)) }
                    }
                }
                if (all.isEmpty() && noTimeHere.isEmpty()) {
                    item(key = "empty") {
                        EmptyPicture(
                            Icons.Rounded.PhoneCallback,
                            if (starredOnly || pk != null) "Nothing here" else "Nothing to follow up",
                            "Remind yourself to call someone, text them, or both.",
                            button = "＋ Follow-up",
                            onButton = { showNew = true }
                        )
                    }
                }
                when (sort) {
                    FollowUpsUi.SORT_CREATED -> {
                        block("review", "Waiting for you", "${review.size}", cs.error, review)
                        block("created", "Newest first", "${open.size}", cs.primary, open.sortedByDescending { it.createdAt })
                    }
                    FollowUpsUi.SORT_PERSON -> {
                        block("review", "Waiting for you", "${review.size}", cs.error, review)
                        // One group per person (their number), not per typed name.
                        open.groupBy { Work.personKey(it.number).ifEmpty { "n:" + it.person.lowercase() } }.values
                            .sortedBy { it.first().person.lowercase() }.forEach { list ->
                                block("person-${Work.personKey(list.first().number).ifEmpty { list.first().person }}", list.first().person, "${list.size}", cs.primary, list.sortedBy { it.at })
                            }
                    }
                    else -> {
                        block("review", "Waiting for you", "${review.size}", cs.error, review)
                        block("overdue", "Overdue", "${overdue.size}", cs.error, overdue)
                        byDay(ahead) { it.at }.forEach { (day, list) ->
                            block("day-$day", RowFmt.dayTitle(day), if (day == today) "${list.size} left" else "${list.size}",
                                if (day == today) cs.primary else cs.onSurfaceVariant, list)
                        }
                    }
                }
                if (noTimeHere.isNotEmpty()) {
                    item(key = "group-notime") { Box(Modifier.animateItem()) { DayHeader("No date", "${noTimeHere.size}", Tones.amber.fg) } }
                    itemsIndexed(noTimeHere, key = { _, t -> "fu-${t.id}" }) { i, t ->
                        Box(Modifier.animateItem()) { sched.Card(t, rowPos(i, noTimeHere.size)) }
                    }
                }
            }
        }
        }
        SlimTitleBar(listState, "Follow-ups", padding.calculateTopPadding(), Modifier.align(Alignment.TopCenter))
        }
    }

    if (showNew) FollowUpDialog(onDismiss = { showNew = false })
    fu.Sheets()
    sched.Sheets()
}

/** The time picker in a sheet for a follow-up waiting with no time: one tap sets it. */
@Composable
fun SetTimeSheet(heading: String, about: String, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    var custom by remember { mutableStateOf(false) }
    SnoozeSheet(
        heading = heading,
        about = about,
        onPick = onPick,
        onPickTime = { custom = true },
        onDismiss = onDismiss,
    )
    if (custom) {
        DateTimePickerFlow(
            initialMs = QuickTime.OnDay(1, 10).toOption().whenMs,
            onPicked = { custom = false; onPick(it) },
            onDismiss = { custom = false }
        )
    }
}

/** "Follow-ups" with a status line and the Recordings / Settings icons. */
@Composable
fun FollowUpsHeader(status: String, red: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("Follow-ups", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
            DateStatusLine(status, red)
        }
        TopActions()
    }
}

/**
 * A follow-up as the My tasks card: tick = Done, the task in bold, the time box with 📞 💬 inside (red when late),
 * the person, then 📞 WA and ★. Tapping opens it in place: the details, 🕘 New time and the links.
 */
@Composable
internal fun FollowUpCard(
    e: FuEntry,
    pos: RowPos,
    now: Long,
    ticking: Boolean,
    starred: Boolean,
    expanded: Boolean,
    highlighted: Boolean,
    onToggle: () -> Unit,
    onTick: () -> Unit,
    onStar: () -> Unit,
    onCall: () -> Unit,
    onTexts: (SmsReminder) -> Unit,
    onNewTime: () -> Unit,
    onReviewLater: () -> Unit,
    onEdit: () -> Unit,
    onRemoveTime: () -> Unit,
    onMove: () -> Unit,
    onTimeline: () -> Unit,
    onDelete: () -> Unit,
) {
    val ctx = LocalContext.current
    val call = e.call
    val text = e.text
    val overdue = e.callPending && call!!.dueAt <= now
    val finished = !e.open
    val hasNumber = e.number.isNotBlank()
    // A task you gave a team member (or passed down): its status chip, and Received, thanks / Not done yet.
    val teamTasks by TeamRepo.tasks.collectAsState()
    val teamV by TeamSync.version.collectAsState()
    val teamLink = call?.linkId?.takeIf { it != 0L } ?: text?.linkId ?: 0L
    val teamTask = remember(teamLink, teamTasks, teamV) { if (TeamRepo.activeNow) TeamUi.taskOfLink(ctx, teamLink, teamTasks) else null }
    // N11 Handed to someone outside the team: a plain follow-up now, keeping the old task's Timeline.
    val handed = remember(teamLink, teamTasks, teamV) { if (teamTask == null) TeamLinks.handedOfLink(ctx, teamLink)?.let { id -> teamTasks.firstOrNull { it.id == id } } else null }
    val giver = teamTask != null && teamTask.fromUid == TeamRepo.uid
    // Passed down to you (his side): the task is the giver's, so only its Timeline.
    val passed = teamTask != null && teamTask.toUid == TeamRepo.uid
    val teamBanner = remember(teamTask, teamV) { teamTask?.let { TeamUi.banner(ctx, it, TeamRepo.uid) } }
    // Deleting a task you gave asks "Delete for you and Basharat?" (in FuController, the same for every delete).
    val delete: () -> Unit = onDelete

    val chips = buildList {
        if (finished) {
            when {
                e.moved -> add(RowChip("Moved to My tasks", ChipTone.BLUE, Icons.Rounded.CheckBox))
                text?.review == SmsReminder.Review.REPLIED || text?.log?.any { it.status == SmsLogEntry.Status.REPLIED_DONE } == true ->
                    add(RowChip("replied", ChipTone.GREEN, Icons.Rounded.Check))
            }
        } else if (text != null) {
            when {
                text.review == SmsReminder.Review.REPLIED -> add(RowChip("replied", ChipTone.GREEN, Icons.Rounded.Check))
                text.review == SmsReminder.Review.NOT_SENT -> add(RowChip("Text not sent", ChipTone.RED))
                text.review != null && !text.done -> add(RowChip(if (text.tracked) "No reply" else "Texts sent", if (text.tracked) ChipTone.ORANGE else ChipTone.MUTED))
            }
        }
        teamTask?.let { addAll(if (it.toUid == TeamRepo.uid) TeamUi.receiverChips(it) else TeamUi.giverChips(it)) }
        // One chip per meaning: a team task already says "✅ Done, check it".
        if (e.callReview && teamTask == null) add(RowChip(if (call!!.note.isBlank()) "No task written" else "✅ Done, check it", ChipTone.GREEN))
        // Snoozed: moved on by hand plus held on in review, one count.
        if (!finished) {
            val delays = call?.delays?.size ?: 0
            val held = call?.let { Held.countCall(ctx, it.id) } ?: text?.let { Held.countText(ctx, it.id) } ?: 0
            val snoozed = delays + held
            if (delays > 0 || held >= Held.SHOW_FROM) add(RowChip("💤 Snoozed ${snoozed}×", ChipTone.ORANGE, Icons.Rounded.History, onTimeline))
        }
    }

    val time = when {
        finished -> Fmt.dueLabel(e.finishedAt)
        else -> Fmt.dueLabel(e.at)
    }
    val icons = when {
        call != null && text != null -> TimeIcons.BOTH
        call != null -> TimeIcons.CALL
        else -> TimeIcons.TEXT
    }
    val timelineCount = (call?.historyLines()?.size ?: 0) + (text?.log?.size ?: 0)
    val timelineLabel = if (timelineCount > 0) "Timeline ($timelineCount)" else "Timeline"

    val details = buildList {
        val parts = mutableListOf<String>()
        // A waiting call's time is already the 📞 chip; the line stays only for a finished call (when it was done).
        if (call != null && call.done) parts += "📞 Call " + Fmt.dueLabel(call.doneAt) + " (done)"
        if (text != null) {
            val times = when {
                !e.textActive -> if (text.done) "finished" else "all sent"
                text.groupCount > 1 -> text.baseTimes.filter { it >= text.nextTextAt - text.groupGapMin * 60_000L * text.groupCount }
                    .ifEmpty { listOf(text.nextTextAt) }.joinToString(", ") { Fmt.timeOnly(it) } + " · burst ${text.groupCount}"
                text.slots.isNotEmpty() -> (text.burstIndex until text.burstCount).joinToString(", ") { Fmt.timeOnly(text.textAt(it)) }
                text.isBurst && text.burstIndex > 0 -> "${text.burstIndex} of ${text.burstCount} sent"
                text.isBurst -> text.burstLabel ?: Fmt.timeOnly(text.alarmAt)
                else -> Fmt.dueLabel(text.alarmAt)
            }
            parts += "💬 Texts $times"
        }
        add(parts.joinToString(" · "))
        val more = listOfNotNull(
            (call?.code?.takeIf { it.isNotEmpty() } ?: text?.takeIf { it.tracked }?.code?.takeIf { it.isNotEmpty() })?.let { "# Task no. $it" },
            call?.repeatLabel?.takeIf { e.callPending },
            "Skip my call if ${Names.first(e.person) ?: "they"} replies".takeIf { !finished && call != null && call.autopilot && text != null },
        )
        if (more.isNotEmpty()) add(more.joinToString(" · "))
    }

    TaskCard(
        title = e.title,
        done = finished || ticking,
        onTick = onTick,
        tickEnabled = !(finished && e.moved),
        time = time,
        late = overdue,
        timeIcons = icons,
        person = Names.first(e.person) ?: e.person,
        chips = chips,
        starred = starred,
        onStar = onStar,
        onCall = if (hasNumber && call != null) onCall else null,
        onWhatsApp = if (hasNumber) ({
            if (call != null) WhatsApp.forCall(ctx, call) else if (text != null) WhatsApp.forText(ctx, text)
        }) else null,
        expanded = expanded,
        onClick = onToggle,
        pos = pos,
        highlighted = highlighted || TeamUi.rememberBackFlash((teamTask ?: handed)?.id),
        corner = teamTask?.takeIf { giver }?.let { tt -> { TeamTicks(tt) } },
        banner = teamBanner,
        urgent = teamTask?.let { it.urgent && it.open } == true,
    ) {
        teamTask?.let { TeamBriefStrip(it) }
        // A team task's Timeline is its conversation.
        val tlTask = teamTask ?: handed
        val timeline: () -> Unit = tlTask?.let { tt -> { TeamUi.openTimeline(tt.id) } } ?: onTimeline
        val tlLabel = tlTask?.let { TeamUi.timelineLabel(it) } ?: timelineLabel
        // His Done waits for your check: ✓ Received, thanks · ↩ Not done yet, the same on every card.
        val check = teamTask?.takeIf { giver && it.doneCheck && !finished }
        var notYet by remember(check?.id) { mutableStateOf(false) }
        if (notYet && check != null) TeamNotDoneSheet(check) { notYet = false }
        var nextPart by remember(check?.id) { mutableStateOf(false) }
        if (nextPart && check != null) TeamNextPartSheet(check) { nextPart = false }
        teamTask?.takeIf { giver }?.let { OutsideReasonBox(it, Modifier.padding(top = 6.dp)) }
        CardPanel(
            details = details + listOfNotNull(check?.takeIf { it.doneAt > 0L }?.let { t ->
                "${t.toFirst}: Done ${Fmt.dueLabel(t.doneAt)}" + if (t.passedTo.isNotBlank()) " · by ${t.passedTo}" else ""
            }),
            onNewTime = if (finished) null else onNewTime,
            onNotDone = check?.let { { notYet = true } },
            onNextPart = check?.let { { nextPart = true } },
            // The same order on every card: Timeline · Edit · (Remove time · Move to … · Texts) · Delete.
            links = buildList {
                add(RowLink(tlLabel, onClick = timeline))
                if (passed) return@buildList
                if (finished) {
                    add(RowLink("Delete", danger = true, onClick = delete))
                    return@buildList
                }
                add(RowLink("Edit", onClick = onEdit))
                if (e.inReview) add(RowLink("Review later", onClick = onReviewLater))
                if (!e.inReview && (teamTask == null || giver)) add(RowLink("Remove time", onClick = onRemoveTime))
                if (teamTask == null) add(RowLink("Move to My tasks", onClick = onMove))
                if (text != null && WebRules.smsOn(ctx)) add(RowLink("Texts", onClick = { onTexts(text) }))
                add(RowLink("Delete", danger = true, onClick = delete))
            }
        )
    }
}


/** 💬 on a row: what was sent, what is coming (with its burst), replies, and Send next now / Change times / Stop. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TextsSheet(
    t: SmsReminder,
    onDismiss: () -> Unit,
    onSendNow: (SmsReminder) -> Unit,
    onChange: (SmsReminder) -> Unit,
    onStop: (SmsReminder) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 28.dp + navBarMissing()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Sms, contentDescription = null, tint = cs.secondary)
                Spacer(Modifier.width(8.dp))
                Text("Texts to ${t.title}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Text(
                listOfNotNull(
                    t.message.take(60),
                    t.code.takeIf { it.isNotEmpty() }?.let { "# $it" },
                    if (t.tracked) "Tracking on" else "Tracking off",
                    t.repeatLabel,
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            val sent = t.log.filter {
                !it.fromCall && it.status in setOf(SmsLogEntry.Status.SENT, SmsLogEntry.Status.DELIVERED, SmsLogEntry.Status.FAILED, SmsLogEntry.Status.SKIPPED)
            }.takeLast(6).reversed()
            SheetHeading("SENT")
            if (sent.isEmpty()) SheetLine("Nothing sent yet") else sent.forEach { l ->
                SheetLine("✓ ${Fmt.dueLabel(l.at)} · ${l.status.label}" + if (l.detail.isNotBlank()) " · ${l.detail}" else "")
            }

            SheetHeading("COMING")
            if (!t.active) {
                SheetLine(if (t.done) "Finished" else "All texts sent")
            } else {
                val burst = t.eachBurst
                val base = t.baseTimes.filter { it >= t.textAt(t.burstIndex) - (burst?.let { it.count * it.gapMin * 60_000L } ?: 0L) }
                base.ifEmpty { listOf(t.nextTextAt) }.forEach { at ->
                    SheetLine("🕘 ${Fmt.dueLabel(at)}" + (burst?.let { " · Burst: ${it.label}" } ?: ""))
                }
            }

            SheetHeading("REPLIES")
            val replied = t.log.lastOrNull { it.status == SmsLogEntry.Status.REPLIED_DONE }
            SheetLine(replied?.let { "Replied “${t.doneReply}” · ${Fmt.dueLabel(it.at)}" } ?: "No reply yet")

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = { onSendNow(t) },
                    enabled = t.active,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = cs.secondary, contentColor = cs.onSecondary)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Send now", maxLines = 1)
                }
                OutlinedButton(onClick = { onChange(t) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text("🕘 New time", maxLines = 1)
                }
                OutlinedButton(onClick = { onStop(t) }, enabled = !t.done, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stop", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SheetHeading(text: String) = ChipHeading(text.uppercase(), modifier = Modifier.padding(top = 10.dp))

@Composable
private fun SheetLine(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

// ---------------------------------------------------------------- The one-time card

/** Shown once after this update: what moved where. */
@Composable
fun WhatMovedDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("What moved where") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("🔔  Calls and Texts are now one tab: Follow-ups. All your old items are there, task numbers kept. Use Open · Done and the Filter at the top.")
                Text("📞💬  One follow-up can remind you to call and send texts, at different times.")
                Text("⚡  Autopilot (off by default): a “Done” reply cancels your call.")
                Text("🕘  New time moves the texts too, and updates the due time in the message.")
                Text("🎙 ⚙  Recordings and Settings stay at the top right.")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } }
    )
}

/** The switch at the top of New time for a follow-up whose texts are still going: "Texts move too". */
@Composable
fun TextsMoveSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("Texts move too", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "Same clock times on the new day, with the new due time in the message",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = on, onCheckedChange = onChange)
    }
}

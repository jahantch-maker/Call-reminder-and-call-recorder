package com.callbackreminder.app

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhoneCallback
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.PendingActions
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ShoppingCart

/**
 * The Home tab (5 Dec redesign): RB mark and the day, search, one notice, the Today ring (opens Your days), the
 * Review card (Needs you, Overdue, No date, one review button) and This week.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    resumeKey: Int,
    onOpenCalls: () -> Unit,
    onOpenTexts: (tab: Int, showId: Long?) -> Unit,
    onOpenSetup: () -> Unit,
    onOpenRecordingSettings: () -> Unit,
    onOpenToSchedule: () -> Unit,
    onOpenOverdue: () -> Unit = {},
    onOpenMyTasks: (sub: Int) -> Unit,
    onOpenDossierReview: () -> Unit,
    onOpenReview: () -> Unit = {},
    onOpenSession: () -> Unit = {},
    onOpenPeople: () -> Unit,
    onOpenPerson: (key: String) -> Unit,
    onOpenItem: (WorkItem) -> Unit,
    onOpenSearch: (String) -> Unit = {},
    onOpenUpdate: () -> Unit = {},
    onOpenDays: (Int) -> Unit = {},
    onOpenBackup: () -> Unit = {},
    onOpenStoreShop: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val newerVersion by AppUpdate.newer.collectAsState()
    LaunchedEffect(Unit) { AppUpdate.autoCheck(ctx) }
    val unreadable by Db.failed.collectAsState()
    val calls by ReminderStore.items.collectAsState()
    val texts = SmsStore.shown(LocalContext.current, SmsStore.items.collectAsState().value)
    val toSchedule by ToScheduleStore.items.collectAsState()
    val myTasks by MyTaskStore.items.collectAsState()
    val dossier by DossierStore.tasks.collectAsState()
    val records by DossierStore.records.collectAsState()
    val status = remember(resumeKey) { SetupStatus.read(ctx) }
    var dialOpen by remember { mutableStateOf(false) }
    var newCall by remember { mutableStateOf(false) }
    var newTask by remember { mutableStateOf(false) }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = System.currentTimeMillis()
        }
    }
    LaunchedEffect(resumeKey) { now = System.currentTimeMillis() }

    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val endOfToday = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    val dossierDay = Dossier.openDay(now)
    val dossierToday = dossier.filter { it.isOn(dossierDay) }
    val dossierDone = dossierToday.count { records[DossierStore.key(it.id, dossierDay)]?.done == true }

    val open = Work.open(now, calls, texts, myTasks, dossier, records)
    val startOfToday = today.atStartOfDay(zone).toInstant().toEpochMilli()
    // The rings: what was done today out of what is due today. 13 Dec (PHONE17) Overdue from earlier days is not
    // counted here (it lives in Review › Overdue); anything finished today counts as done. Your days › Today lists
    // exactly these: today's open tasks, then DONE TODAY.
    val fuEntries = entries(calls, texts)
    val fuDone = fuEntries.count { !it.open && !it.moved && it.finishedAt >= startOfToday }
    val fuLeft = fuEntries.count { it.open && !it.hidden && !it.inReview && it.at in startOfToday until endOfToday }

    val teamTasks by TeamRepo.tasks.collectAsState()
    val assigned = remember(myTasks, teamTasks) {
        if (!TeamRepo.activeNow) emptySet() else myTasks.filter { TeamUi.taskOfMyTask(ctx, it.id, teamTasks) != null }.map { it.id }.toSet()
    }
    fun myCount(a: Boolean): Pair<Int, Int> {
        val l = myTasks.filter { (it.id in assigned) == a }
        val done = l.count { it.done && it.doneAt >= startOfToday }
        return done to done + l.count { !it.done && it.timed && it.dueAt in startOfToday until endOfToday }
    }
    val dosMissed = dossierToday.count { records[DossierStore.key(it.id, dossierDay)]?.done != true && it.dueAt(dossierDay) < now }
    val todayCounts = TodayCounts(myCount(false), fuDone to fuDone + fuLeft, myCount(true), dossierDone to dossierToday.size, dosMissed)
    // This week: open tasks with a time, per day and kind.
    val week = remember(open, assigned, now) {
        (0 until 7).map { i ->
            val d = today.plusDays(i.toLong())
            val kinds = open.filter { !it.inReview && it.kind != WorkItem.Kind.DOSSIER && Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() == d }
                .map { if (it.kind == WorkItem.Kind.MY_TASK) (if (it.id in assigned) 'a' else 'm') else 'f' }
            Triple(d, OffDays.isOff(d), kinds)
        }
    }
    // One notice at a time: data problem, Finish setup, Update ready, then what's new.
    SetupBannerUi.tick.intValue
    val notices = buildList {
        if (unreadable.isNotEmpty()) add(HomeNotice("data", "⚠ Some data couldn't be read", "nothing was deleted", HomeNotice.RED, "Restore from backup", onOpenBackup, hide = false))
        if (!status.requiredOk) add(HomeNotice("setup", "⚙️ Finish setup", "${4 - status.missingRequired} of 4 done", HomeNotice.RED, "Set up now", onOpenSetup,
            progress = (4 - status.missingRequired) / 4f, hide = false))
        newerVersion?.let { v -> add(HomeNotice("update-${v.name}", "⬆️ Update ready", v.name, HomeNotice.AMBER, "Update now", onOpenUpdate)) }
        if (status.requiredOk && (!status.callPhone || !status.notificationAccess) && AppSettings.get(ctx, SetupBannerUi.SHOW_CALL_DIRECT))
            add(HomeNotice("tip-call", "📞 New: call directly + WhatsApp calls", "Calls start in one tap. After a WhatsApp call, you get the call-back popup.", HomeNotice.BLUE, "Open setup", onOpenSetup))
        if (status.requiredOk && !status.recordingReady && AppSettings.get(ctx, AppSettings.REC_PHONE))
            add(HomeNotice("tip-rec", "🎙️ New: call recording", "Record your calls and play them later in Recordings.", HomeNotice.BLUE, "Set up", onOpenRecordingSettings))
    }
    val snack = remember { SnackbarHostState() }

    PullRefresh(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SwipeSnackbarHost(snack) },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "header") { HomeHeader(today) }
            item(key = "search") { HomeSearchBar(onOpen = onOpenSearch) }
            // 6 Dec The swiping top card: 📢 announcements, 🏆 last week's top 3 and the notices (website sets order and seconds).
            item(key = "topcard") { HomeTopCard(notices) }
            item(key = "today") { TodayCard(todayCounts) { onOpenDays(0) } }
            item(key = "review") {
                ReviewCard(
                    resumeKey = resumeKey,
                    onOpen = { t, g -> ReviewUi.tab.value = t; ReviewUi.group.value = g; onOpenReview() },
                    onStart = { if (ReviewSession.start(ctx, ReviewSession.MODE_ALL)) onOpenSession() else onOpenReview() },
                    onResume = onOpenSession,
                )
            }
            item(key = "week-h") { ChipHeading("THIS WEEK", modifier = Modifier.padding(start = 4.dp)) }
            item(key = "week") { WeekStrip(week) { onOpenDays(it) } }
        }
    }

    // Google Keep style ＋: from the bottom up My task, Follow-up, New demand (when the website allows him store demands).
    val teamMe by TeamRepo.me.collectAsState()
    SpeedDial(
        open = dialOpen,
        onOpenChange = { dialOpen = it },
        options = listOf(
            DialOption("My task", Icons.Rounded.TaskAlt, Tones.purple.fg) { newTask = true },
            DialOption("Follow-up", Icons.Rounded.Call, MaterialTheme.colorScheme.primary) { newCall = true },
        ) + if (StoreDemand.canOpen(teamMe)) listOf(DialOption("New demand", Icons.Rounded.ShoppingCart, Tones.green.fg, onOpenStoreShop)) else emptyList(),
    )
    }

    if (newCall) {
        FollowUpDialog(onDismiss = { newCall = false })
    }

    if (newTask) {
        MyTaskDialog(
            existing = null,
            onDismiss = { newTask = false },
            onSwitchKind = { newTask = false; onOpenMyTasks(MyTasksUi.DOSSIER) }.takeUnless { TeamDossier.webOnly() },
        )
    }
}

@Composable
private fun KindIcon(icon: ImageVector, container: Color, content: Color, size: Int) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size / 3).dp))
            .background(container),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size((size * 0.56f).dp))
    }
}

@Composable
private fun CreateOption(
    icon: ImageVector,
    title: String,
    subtitle: String,
    container: Color,
    content: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        KindIcon(icon, container, content, size = 44)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Redraws the setup cards after a ✕. */
internal object SetupBannerUi {
    const val SHOW_CALL_DIRECT = "setup_banner_call_direct"
    val tick = androidx.compose.runtime.mutableIntStateOf(0)
}

/** Counts everything due today or late across the app and fires the once-a-day "Day cleared" burst at zero. */
@Composable
fun DayClearedWatcher() {
    val calls by ReminderStore.items.collectAsState()
    val texts = SmsStore.shown(LocalContext.current, SmsStore.items.collectAsState().value)
    val myTasks by MyTaskStore.items.collectAsState()
    val dossier by DossierStore.tasks.collectAsState()
    val records by DossierStore.records.collectAsState()
    val left = remember(calls, texts, myTasks, dossier, records) {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val end = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        Work.open(now, calls, texts, myTasks, dossier, records).count { !it.inReview && it.at < end }
    }
    WatchDayCleared(left)
}

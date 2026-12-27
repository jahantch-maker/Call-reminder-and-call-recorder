package com.callbackreminder.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhoneCallback
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.IconButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop

class MainActivity : ComponentActivity() {

    companion object {
        /** The app is on screen (between onStart and onStop). */
        @Volatile var visible = false
        /** Which screen a notification wants open, e.g. [OPEN_MESSAGES]. */
        const val EXTRA_OPEN = "open_screen"
        const val OPEN_MESSAGES = "messages"
        /** "Review now" on the review reminder: open whatever is waiting. */
        const val OPEN_REVIEW = "review"
        /** The review session (paused notification, resume popup, back from the after-call popup). */
        const val OPEN_SESSION = "session"
        /** With [OPEN_SESSION]: resume a paused session. */
        const val EXTRA_RESUME = "resume"
        /** With [OPEN_REVIEW]: start a review session of everything right away. */
        const val EXTRA_START = "start_review"
        /** A text message reminder to open in Edit (from the "Not done" button after no reply). */
        const val EXTRA_EDIT_SMS = "edit_sms"

        /** The text message a notification is about: Messages opens on it. */
        const val EXTRA_SHOW_SMS = "show_sms"

        /** A My tasks notification: the One-time list. */
        const val OPEN_MY_TASKS = "my_tasks"
        /** A dossier notification: the Dossier list. */
        const val OPEN_DOSSIER = "dossier"
        /** The separate dossier reminder: To review › Dossier. */
        const val OPEN_DOSSIER_REVIEW = "dossier_review"
        /** The morning summary: the "Your day" page. */
        const val OPEN_MY_DAY = "my_day"
        /** The caller card's "Show all Sana's tasks": the person page, with [EXTRA_PERSON] as the key. */
        const val OPEN_PERSON = "person"
        const val EXTRA_PERSON = "person_key"
        /** The "Daily lists ready" notification: the WhatsApp send page. */
        const val OPEN_DAILY_WA = "daily_wa"
        /** Home screen widgets: the Follow-ups tab, To schedule and the Calendar tab. */
        const val OPEN_FOLLOW_UPS = "follow_ups"
        const val OPEN_TO_SCHEDULE = "to_schedule"
        const val OPEN_CALENDAR = "calendar"
        /** With [OPEN_FOLLOW_UPS]: a text follow-up to show (outlined for a moment). */
        const val EXTRA_SHOW_TEXT = "show_text"
        /** With [OPEN_MY_TASKS]: the task to show (outlined for a moment). */
        const val EXTRA_TASK = "task_id"
        /** A team notification: the Team inbox. */
        const val OPEN_TEAM = "team"
        /** With [OPEN_TEAM]: the team task whose Timeline to open. */
        const val EXTRA_TEAM_TASK = "team_task"
        /** With [EXTRA_TEAM_TASK]: [TeamSync.Open] (Timeline, the task's card, or Needs you › Replied). */
        const val EXTRA_TEAM_WHERE = "team_where"
    }

    // Bumped each time a notification asks for the Messages screen.
    private val openMessagesTick = mutableIntStateOf(0)

    // A notification asked for a bottom-bar tab (bumped each time, with the tab to show).
    private val openTabTick = mutableIntStateOf(0)
    private var openTab = Tab.HOME
    // A page to open over the tab (e.g. To review › Dossier), read once.
    private var openScreen: Int? = null
    private var openScreens: List<Int> = emptyList()

    // Bumped every time the app comes back to the front, so permission status refreshes
    // right after the user returns from a system settings page.
    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ReminderStore.init(this)
        ReviewSession.init(this)
        RecordingStore.init(this)
        SmsStore.init(this)
        ToScheduleStore.init(this)
        MyTaskStore.init(this)
        DossierStore.init(this)
        // Do Not Disturb left on by a voice note that never finished goes back to how it was.
        CrashLog.guard(this, "Voice notes") { if (!TeamMedia.recording) RingerSilence.end(this) }
        CrashLog.guard(this, "Team") { TeamRepo.start(this) }
        // Setting alarms must never stop the app from opening.
        // v0.51 a follow-up with two open calls (an older bug) becomes one again.
        CrashLog.guard(this, "Joining double calls") { ReminderStore.mergeDuplicates() }
        CrashLog.guard(this, "Setting reminders at start") {
            ReviewReminder.schedule(this)
            TaskAlarms.rescheduleAll(this)
            Backup.rearmIfRestored(this)
        }
        handleOpen(intent)
        CrashLog.guard(this, "Sign-in screen") { SignInGate.init(this) }
        setContent {
            CallbackTheme {
              androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                // 27 Dec A contractor never sees the office app. Signed in without Google = a contractor, also before his row is read.
                val signedIn by TeamRepo.user.collectAsState()
                val teamMe by TeamRepo.me.collectAsState()
                if (teamMe?.contractor == true || (signedIn?.isAnonymous == true && TeamRepo.teamId != null)) ContractorApp(openTabTick.intValue) { openScreens.also { openScreens = emptyList() } }
                else AppRoot(
                    resumeKey = resumeTick.intValue,
                    openMessagesKey = openMessagesTick.intValue,
                    openTabKey = openTabTick.intValue,
                    openTab = { openTab },
                    openScreen = { openScreen.also { openScreen = null } },
                    openScreens = { openScreens.also { openScreens = emptyList() } },
                )
                DayClearedWatcher()
                DayClearedOverlay()
                // v0.48 the one-tap "why" after a slip, and the one-time team meeting notice.
                ReasonAskHost()
                MeetingShareNotice()
                // v0.51 "✓ Saved · View · Edit" after a new task or follow-up.
                SavedChipHost()
                // v0.59 A newer version is out: the whole app waits behind "Update required" until it is installed.
                val mustUpdate by AppUpdate.required.collectAsState()
                mustUpdate?.let { UpdateRequiredScreen(it) }
                // 27 Nov (S12) The first-open sign-in screen (new installs), and Sign in only after a team phone signs out.
                val gate by SignInGate.version.collectAsState()
                val ctxGate = androidx.compose.ui.platform.LocalContext.current
                if (mustUpdate == null && androidx.compose.runtime.remember(signedIn, teamMe, gate) { SignInGate.needed(ctxGate) }) SignInGateScreen()
              }
            }
        }
        CrashLog.offer(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOpen(intent)
    }

    private fun showTab(tab: Int, screen: Int? = null) {
        openTab = tab
        openScreen = screen
        openScreens = emptyList()
        openTabTick.intValue = openTabTick.intValue + 1
    }

    /** Home, with these pages opened over it in order (Review › Review session). */
    private fun openStack(screens: List<Int>) {
        openTab = Tab.HOME
        openScreen = null
        openScreens = screens
        openTabTick.intValue = openTabTick.intValue + 1
    }

    /**
     * A team notification was tapped: a Done to check opens its card in Needs you › Replied, a new task or a date
     * opens the card where it lives (his My tasks, your Follow-ups), talk opens the Timeline.
     */
    private fun openTeamTask(task: String, where: String?) {
        val links = TeamLinks.map(this, "given")
        val link = links[task]?.toLongOrNull()
        when (where) {
            TeamSync.Open.CHECK.name -> {
                val call = link?.let { l -> ReminderStore.items.value.firstOrNull { it.linkId == l && it.done && it.review } }
                if (call != null) {
                    ReviewUi.tab.value = 1
                    ReviewUi.show.value = "cr:${call.id}"
                    showTab(Tab.HOME, Screen.REVIEW)
                    return
                }
                // Not in Replied (no call-back with it): its Follow-ups card has the same check buttons.
                if (link != null) {
                    FollowUpsUi.view.value = FollowUpsUi.ALL
                    FollowUpsUi.showEntry.value = "link-$link"
                    showTab(Tab.FOLLOW_UPS)
                    return
                }
            }
            TeamSync.Open.CARD.name -> {
                val mine = TeamLinks.map(this, "recv")[task]?.toLongOrNull()?.takeIf { MyTaskStore.get(it) != null }
                if (mine != null) {
                    MyTasksUi.tabRequest.value = MyTasksUi.ONE_TIME
                    MyTasksUi.showTask.value = mine
                    showTab(Tab.MY_TASKS)
                    return
                }
                if (link != null) {
                    FollowUpsUi.view.value = FollowUpsUi.ALL
                    FollowUpsUi.showEntry.value = "link-$link"
                    showTab(Tab.FOLLOW_UPS)
                    return
                }
            }
        }
        TeamUi.timelineOf.value = task
        openStack(listOf(Screen.TEAM_TIMELINE))
    }

    private fun handleOpen(intent: Intent?) {
        val asked = intent?.getStringExtra(EXTRA_OPEN)
        when (asked) {
            OPEN_MY_TASKS, OPEN_DOSSIER -> {
                MyTasksUi.tabRequest.value = if (asked == OPEN_DOSSIER) MyTasksUi.DOSSIER else MyTasksUi.ONE_TIME
                val task = intent?.getLongExtra(EXTRA_TASK, -1L) ?: -1L
                if (task >= 0) {
                    if (asked == OPEN_DOSSIER) MyTasksUi.showDossier.value = task else MyTasksUi.showTask.value = task
                }
                intent?.removeExtra(EXTRA_TASK)
                intent?.removeExtra(EXTRA_OPEN)
                showTab(Tab.MY_TASKS)
                return
            }
            OPEN_DOSSIER_REVIEW -> {
                intent?.removeExtra(EXTRA_OPEN)
                showTab(Tab.HOME, Screen.DOSSIER_REVIEW)
                return
            }
            OPEN_PERSON -> {
                val key = intent?.getStringExtra(EXTRA_PERSON)
                intent?.removeExtra(EXTRA_OPEN)
                if (!key.isNullOrEmpty()) {
                    PeopleUi.current.value = key
                    showTab(Tab.HOME, Screen.PERSON)
                }
                return
            }
            OPEN_DAILY_WA -> {
                intent?.removeExtra(EXTRA_OPEN)
                showTab(Tab.HOME, Screen.DAILY_WA)
                return
            }
            OPEN_FOLLOW_UPS -> {
                intent?.removeExtra(EXTRA_OPEN)
                FollowUpsUi.view.value = FollowUpsUi.ALL
                val call = intent?.getLongExtra(EXTRA_TASK, -1L) ?: -1L
                intent?.removeExtra(EXTRA_TASK)
                if (call >= 0) CallsUi.showRequest.value = call
                val text = intent?.getLongExtra(EXTRA_SHOW_TEXT, -1L) ?: -1L
                intent?.removeExtra(EXTRA_SHOW_TEXT)
                if (text >= 0) SmsUi.showRequest.value = text
                showTab(Tab.FOLLOW_UPS)
                return
            }
            OPEN_TO_SCHEDULE -> {
                intent?.removeExtra(EXTRA_OPEN)
                showTab(Tab.HOME, Screen.TO_SCHEDULE)
                return
            }
            OPEN_CALENDAR -> {
                intent?.removeExtra(EXTRA_OPEN)
                showTab(Tab.CALENDAR)
                return
            }
            OPEN_TEAM -> {
                val task = intent?.getStringExtra(EXTRA_TEAM_TASK)
                intent?.removeExtra(EXTRA_OPEN)
                intent?.removeExtra(EXTRA_TEAM_TASK)
                val where = intent?.getStringExtra(EXTRA_TEAM_WHERE)
                intent?.removeExtra(EXTRA_TEAM_WHERE)
                if (task != null && task.startsWith("help:")) {
                    HelpUi.openThread.value = task.removePrefix("help:")
                    showTab(Tab.MY_TASKS)
                } else if (task != null) openTeamTask(task, where) else showTab(Tab.FOLLOW_UPS)
                return
            }
            OPEN_MY_DAY -> {
                intent?.removeExtra(EXTRA_OPEN)
                MorningSummary.cancelNotification(this)
                showTab(Tab.HOME, Screen.MY_DAY)
                return
            }
        }
        if (intent?.getStringExtra(EXTRA_OPEN) == OPEN_REVIEW) {
            val startNow = intent.getBooleanExtra(EXTRA_START, false)
            intent.removeExtra(EXTRA_OPEN)
            intent.removeExtra(EXTRA_START)
            ReviewReminder.cancelNotification(this)
            ReviewUi.fromOutside.value = true
            if (startNow && ReviewSession.start(this, ReviewSession.MODE_ALL)) {
                openStack(listOf(Screen.REVIEW, Screen.REVIEW_SESSION))
            } else {
                showTab(Tab.HOME, Screen.REVIEW)
            }
            return
        }
        if (intent?.getStringExtra(EXTRA_OPEN) == OPEN_SESSION) {
            val resume = intent.getBooleanExtra(EXTRA_RESUME, false)
            intent.removeExtra(EXTRA_OPEN)
            intent.removeExtra(EXTRA_RESUME)
            ReviewSession.init(this)
            if (resume) ReviewSession.resume(this)
            openStack(listOf(Screen.REVIEW, Screen.REVIEW_SESSION))
            return
        }
        if (intent?.getStringExtra(EXTRA_OPEN) == OPEN_MESSAGES) {
            val showId = intent.getLongExtra(EXTRA_SHOW_SMS, -1L)
            if (showId >= 0) SmsUi.showRequest.value = showId
            val editId = intent.getLongExtra(EXTRA_EDIT_SMS, -1L)
            if (editId >= 0) {
                SmsStore.noteNotDone(editId)
                SmsUi.editRequest.value = editId
                SmsNotifier.cancel(this, editId)
            }
            openMessagesTick.intValue = openMessagesTick.intValue + 1
        }
    }

    override fun onStart() {
        super.onStart()
        visible = true
        Notify.tidy(this)
        // Opening the app always puts a ringing reminder to rest (it stays as a quiet notification).
        RingController.silenceAll(this)
    }

    override fun onStop() {
        visible = false
        TeamRepo.onForeground(this, false)
        CloudData.tick(this)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        TeamRepo.onForeground(this, true)
        CloudData.start(this)   // again on each open, in case the first try had no internet
        resumeTick.intValue = resumeTick.intValue + 1
        AppUpdate.checkOnOpen(this)
    }
}

/** The page a [SettingEntry.key] opens (Settings' search bar and the Home search). */
private fun settingScreen(key: String): Int? = when (key) {
    "off_days" -> Screen.OFF_DAYS
    "calendar" -> Screen.CALENDAR_SETTINGS
    "setup" -> Screen.SETUP
    "popup" -> Screen.POPUP_SETTINGS
    "quick_times" -> Screen.QUICK_TIMES
    "recording" -> Screen.RECORDING_SETTINGS
    "reminder" -> Screen.REMINDER_SETTINGS
    "texts" -> Screen.TEXT_SETTINGS
    "review" -> Screen.REVIEW_SETTINGS
    "dossier" -> Screen.DOSSIER_SETTINGS
    "morning" -> Screen.MORNING_SETTINGS
    "notifications" -> Screen.NOTIFICATION_SETTINGS
    "daily_list" -> Screen.DAILY_LIST_SETTINGS
    "backup" -> Screen.BACKUP_SETTINGS
    "voice" -> Screen.VOICE_SETTINGS
    "appearance" -> Screen.APPEARANCE
    "whatsapp" -> Screen.WHATSAPP_SETTINGS
    "my_day" -> Screen.MY_DAY_SETTINGS
    "team" -> Screen.TEAM_SETTINGS
    "task_rules" -> Screen.TASK_RULES
    "whats_new" -> Screen.WHATS_NEW
    else -> null
}

/**
 * The app's screens. HOME is the bottom-bar page (Home, My tasks, Calls, Texts). Recordings, Settings
 * (the icons at the top right) and setting pages slide in over it from the right like a phone's own
 * settings app.
 */
internal object Screen {
    const val HOME = 0
    const val QUICK_TIMES = 3
    const val SETUP = 4
    const val POPUP_SETTINGS = 5
    const val RECORDING_SETTINGS = 6
    const val REMINDER_SETTINGS = 7
    const val TEXT_SETTINGS = 9
    const val REVIEW_SETTINGS = 10
    const val TO_SCHEDULE = 11
    const val RECORDINGS = 12
    const val SETTINGS = 13
    const val DOSSIER_SETTINGS = 14
    const val DOSSIER_REVIEW = 15
    const val PEOPLE = 16
    const val PERSON = 17
    const val MY_DAY = 18
    const val MORNING_SETTINGS = 19
    const val NOTIFICATION_SETTINGS = 20
    const val DAILY_LIST_SETTINGS = 21
    const val BACKUP_SETTINGS = 22
    const val VOICE_SETTINGS = 23
    const val OFF_DAYS = 24
    const val SEARCH = 25
    const val REVIEW = 26
    const val REVIEW_SESSION = 27
    const val WHATSAPP_SETTINGS = 28
    const val DAILY_WA = 29
    const val CALENDAR_SETTINGS = 30
    const val APPEARANCE = 31
    const val MY_DAY_SETTINGS = 32
    const val OVERDUE = 33
    /** To schedule with only follow-ups / only My tasks (the waiting links on those tabs). */
    const val TO_SCHEDULE_FU = 34
    const val TO_SCHEDULE_MINE = 35
    const val TEAM_SETTINGS = 36
    const val TEAM_DAY = 38
    const val TEAM_TIMELINE = 39
    const val WHATS_NEW = 40
    const val NEW_PLOT_FILE = 41
    const val TASK_RULES = 42
    const val MEETING_POINT = 43
    /** 5 Dec Your days: Today · Tomorrow · Upcoming (from Home's Today card and This week). */
    const val DAYS = 44
    /** 27 Dec Store demands: the shop and his own demands. */
    const val STORE_SHOP = 45
    const val MY_DEMANDS = 46
}

/** The tab (and the list inside it) that shows a task from Home, People, a person page or Your day. */
private fun tabFor(item: WorkItem): Int = when (item.kind) {
    WorkItem.Kind.CALL -> {
        CallsUi.showRequest.value = item.id
        callsTab()
    }
    WorkItem.Kind.TEXT -> {
        SmsUi.showRequest.value = item.id
        textsTab()
    }
    WorkItem.Kind.MY_TASK -> {
        MyTasksUi.tabRequest.value = MyTasksUi.ONE_TIME
        Tab.MY_TASKS
    }
    WorkItem.Kind.DOSSIER -> {
        MyTasksUi.tabRequest.value = MyTasksUi.DOSSIER
        Tab.MY_TASKS
    }
}

/** The bottom bar's tabs. */
private object Tab {
    const val HOME = 0
    const val MY_TASKS = 1
    const val FOLLOW_UPS = 2
    const val CALENDAR = 3
    const val PEOPLE = 4
    const val COUNT = 5
}

/** The Follow-ups tab, showing everything (a call request then picks Open or Done and scrolls to it). */
private fun callsTab(): Int {
    FollowUpsUi.view.value = FollowUpsUi.ALL
    return Tab.FOLLOW_UPS
}

/** The Follow-ups tab, showing everything (a text request then picks Open or Done and scrolls to it). */
private fun textsTab(): Int {
    FollowUpsUi.view.value = FollowUpsUi.ALL
    return Tab.FOLLOW_UPS
}

@Composable
private fun AppRoot(
    resumeKey: Int,
    openMessagesKey: Int,
    openTabKey: Int,
    openTab: () -> Int,
    openScreen: () -> Int?,
    openScreens: () -> List<Int> = { emptyList() },
) {
    // Screens opened so far, newest last. Going back pops the last one.
    var stack by rememberSaveable { mutableStateOf(listOf(Screen.HOME)) }
    var tab by rememberSaveable { mutableIntStateOf(Tab.HOME) }
    // N14 / N17 Leaving My tasks or Follow-ups (Home or any tab): the next visit lands on All, with no Needs you filter.
    // A page opened on top (a Timeline) keeps the tab, so it keeps them.
    var lastTab by remember { mutableIntStateOf(tab) }
    LaunchedEffect(tab) {
        if (lastTab == Tab.MY_TASKS && tab != Tab.MY_TASKS) { MyTasksUi.leftTab.value = true; MyTasksUi.needKind.value = null }
        if (lastTab == Tab.FOLLOW_UPS && tab != Tab.FOLLOW_UPS) { FollowUpsUi.leftTab.value = true; FollowUpsUi.needKind.value = null }
        lastTab = tab
    }
    // Keeps each open screen's scroll spot while a page on top of it is showing, so Back lands where you were.
    val screenStates = rememberSaveableStateHolder()

    fun setStack(next: List<Int>) {
        // A screen that is closed starts fresh (at the top) the next time it opens.
        (stack - next.toSet()).forEach { screenStates.removeState(it) }
        stack = next
    }

    fun open(screen: Int) {
        val i = stack.indexOf(screen)
        // Already open further back (e.g. Settings → Recordings → Settings): go back to it instead of stacking a copy.
        setStack(if (i >= 0) stack.take(i + 1) else stack + screen)
    }

    fun back() {
        if (stack.size > 1) setStack(stack.dropLast(1))
    }

    fun showTab(t: Int) {
        setStack(listOf(Screen.HOME))
        tab = t
    }

    // Back closes a settings page first, then returns to the Home tab, then leaves the app.
    BackHandler(enabled = stack.size > 1 || tab != Tab.HOME) {
        if (stack.size > 1) back() else tab = Tab.HOME
    }

    // A text-message notification was tapped: show the Texts tab.
    LaunchedEffect(openMessagesKey) {
        if (openMessagesKey > 0) showTab(textsTab())
    }

    // A task tapped on Home, People or a person page opens right there; "Show in … ›" goes to its tab.
    val openTask by TaskOpenUi.request.collectAsState()
    // The same card as in the lists, already open (like the Calendar); a To schedule one opens its editor.
    openTask?.let { t ->
        val close = { TaskOpenUi.request.value = null }
        val now = System.currentTimeMillis()
        when (t) {
            is OpenTask.Call -> FollowUpCardSheet(true, t.id, now, close) {
                close(); CallsUi.showRequest.value = t.id; showTab(Tab.FOLLOW_UPS)
            }
            is OpenTask.Text -> FollowUpCardSheet(false, t.id, now, close) {
                close(); SmsUi.showRequest.value = t.id; showTab(Tab.FOLLOW_UPS)
            }
            is OpenTask.Mine -> CalMyTaskSheet(t.id, now, close) {
                close(); MyTasksUi.showTask.value = t.id; showTab(Tab.MY_TASKS)
            }
            is OpenTask.Sched -> TaskEditorDialog(
                task = t,
                onDismiss = close,
                onShowInList = { mine -> close(); showTab(if (mine) Tab.MY_TASKS else Tab.FOLLOW_UPS) },
            )
        }
    }

    // A team page asked for from anywhere (Needs you, the Team picker, a chart row).
    val teamRequest by TeamUi.request.collectAsState()
    LaunchedEffect(teamRequest) {
        when (teamRequest) {
            TeamUi.SETTINGS -> open(Screen.TEAM_SETTINGS)
            TeamUi.FOLLOW_UPS -> showTab(Tab.FOLLOW_UPS)
            TeamUi.MY_TASKS -> showTab(Tab.MY_TASKS)
            TeamUi.DAY -> open(Screen.TEAM_DAY)
            TeamUi.TIMELINE -> open(Screen.TEAM_TIMELINE)
        }
        if (teamRequest != null) TeamUi.request.value = null
    }
    // 📷 a team Dossier block ticked anywhere asks for its photo here.
    TeamDossierProofHost()
    ReopenGivenHost()
    // Deleting a task you gave, from any screen: "Delete for you and Basharat?"
    TeamDeleteHost()
    // 🤝 A help thread asked for from a notification, Needs you or the Helping list.
    HelpHost()

    // "Review now" on the review reminder.
    LaunchedEffect(openTabKey) {
        if (openTabKey > 0) {
            showTab(openTab())
            openScreen()?.let { open(it) }
            openScreens().forEach { open(it) }
        }
    }

    AnimatedContent(
        targetState = stack,
        contentKey = { it.last() },
        transitionSpec = {
            val forward = targetState.size >= initialState.size
            // 1.75x faster than the first version (320 ms). No fade: fading a whole screen
            // forces an extra offscreen pass every frame, which caused stutter on some phones.
            val spec = tween<IntOffset>(durationMillis = 180, easing = FastOutSlowInEasing)
            if (forward) {
                (slideInHorizontally(spec) { it } togetherWith slideOutHorizontally(spec) { -it / 4 })
                    .apply { targetContentZIndex = 1f }
            } else {
                (slideInHorizontally(spec) { -it / 4 } togetherWith slideOutHorizontally(spec) { it })
                    .apply { targetContentZIndex = -1f }
            }
        },
        label = "screens"
    ) { s ->
        // Each screen gets a solid background so the one underneath doesn't show through mid-slide. A Surface, not a
        // plain Box, so plain text and icons get the day / night colour (a Box left them black, e.g. a Timeline
        // opened from a notification).
        androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            screenStates.SaveableStateProvider(s.last()) {
            when (s.last()) {
                Screen.QUICK_TIMES -> TimePickerSettingsScreen(onBack = { back() })
                Screen.SETUP -> SetupSettingsScreen(resumeKey = resumeKey, onBack = { back() })
                Screen.POPUP_SETTINGS -> PopupSettingsScreen(onBack = { back() })
                Screen.RECORDING_SETTINGS -> RecordingSettingsScreen(
                    resumeKey = resumeKey,
                    onBack = { back() },
                    onOpenRecordings = { open(Screen.RECORDINGS) }
                )
                Screen.RECORDINGS -> RecordingsScreen(
                    resumeKey = resumeKey,
                    onBack = { back() },
                    onOpenSettings = { open(Screen.RECORDING_SETTINGS) }
                )
                Screen.SETTINGS -> SettingsScreen(
                    resumeKey = resumeKey,
                    onBack = { back() },
                    onOpenSetup = { open(Screen.SETUP) },
                    onOpenPopup = { open(Screen.POPUP_SETTINGS) },
                    onOpenQuickTimes = { open(Screen.QUICK_TIMES) },
                    onOpenRecording = { open(Screen.RECORDING_SETTINGS) },
                    onOpenReminder = { open(Screen.REMINDER_SETTINGS) },
                    onOpenTextMessages = { open(Screen.TEXT_SETTINGS) },
                    onOpenReview = { open(Screen.REVIEW_SETTINGS) },
                    onOpenDossier = { open(Screen.DOSSIER_SETTINGS) },
                    onOpenMorningSummary = { open(Screen.MORNING_SETTINGS) },
                    onOpenNotifications = { open(Screen.NOTIFICATION_SETTINGS) },
                    onOpenDailyList = { open(Screen.DAILY_LIST_SETTINGS) },
                    onOpenBackup = { open(Screen.BACKUP_SETTINGS) },
                    onOpenVoiceTyping = { open(Screen.VOICE_SETTINGS) },
                    onOpenOffDays = { open(Screen.OFF_DAYS) },
                    onOpenWhatsApp = { open(Screen.WHATSAPP_SETTINGS) },
                    onOpenCalendar = { open(Screen.CALENDAR_SETTINGS) },
                    onOpenAppearance = { open(Screen.APPEARANCE) },
                    onOpenMyDay = { open(Screen.MY_DAY_SETTINGS) },
                    onOpenTeam = { open(Screen.TEAM_SETTINGS) },
                    onOpenWhatsNew = { open(Screen.WHATS_NEW) },
                    onOpenTaskRules = { open(Screen.TASK_RULES) },
                    onOpenSetting = { key -> settingScreen(key)?.let { open(it) } },
                )
                Screen.TASK_RULES -> TaskRulesScreen(onBack = { back() })
                Screen.MY_DAY_SETTINGS -> MyDaySettingsScreen(
                    resumeKey = resumeKey,
                    onBack = { back() },
                    onOpenMorningSummary = { open(Screen.MORNING_SETTINGS) },
                    onOpenReview = { open(Screen.REVIEW_SETTINGS) },
                    onOpenDossier = { open(Screen.DOSSIER_SETTINGS) },
                )
                Screen.NOTIFICATION_SETTINGS -> NotificationSettingsScreen(onBack = { back() })
                Screen.DAILY_LIST_SETTINGS -> DailyListSettingsScreen(onBack = { back() }, onOpenPeople = { open(Screen.PEOPLE) })
                Screen.BACKUP_SETTINGS -> BackupSettingsScreen(onBack = { back() })
                Screen.VOICE_SETTINGS -> VoiceTypingSettingsScreen(onBack = { back() })
                Screen.OFF_DAYS -> WeeklyOffDayScreen(onBack = { back() })
                Screen.WHATSAPP_SETTINGS -> WhatsAppSettingsScreen(onBack = { back() })
                Screen.CALENDAR_SETTINGS -> CalendarSettingsScreen(onBack = { back() })
                Screen.APPEARANCE -> AppearanceSettingsScreen(onBack = { back() })
                Screen.TEAM_SETTINGS -> TeamSettingsScreen(onBack = { back() })
                Screen.WHATS_NEW -> WhatsNewScreen(onBack = { back() })
                Screen.NEW_PLOT_FILE -> NewPlotFileScreen(onBack = { back() })
                Screen.MEETING_POINT -> MeetingPointScreen(onBack = { back() })
                Screen.STORE_SHOP -> StoreShopScreen(
                    onBack = { back() }, onMyDemands = { open(Screen.MY_DEMANDS) },
                    onSent = { setStack(stack.filter { it != Screen.STORE_SHOP && it != Screen.MY_DEMANDS } + Screen.MY_DEMANDS) },
                )
                Screen.MY_DEMANDS -> MyDemandsScreen(onBack = { back() }, onNew = { open(Screen.STORE_SHOP) })
                Screen.TEAM_DAY -> TeamDayScreen(onBack = { back() })
                Screen.TEAM_TIMELINE -> TeamTimelineScreen(onBack = { back() })
                Screen.DAILY_WA -> DailyWhatsAppScreen(resumeKey = resumeKey, onBack = { back() })
                Screen.SEARCH -> SearchScreen(
                    onBack = { back() },
                    onOpenCalls = { showTab(callsTab()) },
                    onOpenTexts = { showTab(textsTab()) },
                    onOpenMyTasks = { showTab(Tab.MY_TASKS) },
                    onOpenToSchedule = { open(Screen.TO_SCHEDULE) },
                    onOpenPerson = {
                        PeopleUi.current.value = it
                        open(Screen.PERSON)
                    },
                    onOpenRecordings = { open(Screen.RECORDINGS) },
                    onOpenSetting = { key -> settingScreen(key)?.let { open(it) } },
                )
                Screen.MORNING_SETTINGS -> MorningSummarySettingsScreen(onBack = { back() })
                Screen.PEOPLE -> PeopleScreen(
                    resumeKey = resumeKey,
                    onBack = { back() },
                    onOpenPerson = {
                        PeopleUi.current.value = it
                        open(Screen.PERSON)
                    },
                )
                Screen.PERSON -> PersonScreen(
                    resumeKey = resumeKey,
                    onBack = { back() },
                    onOpenItem = { if (!TaskOpenUi.open(it)) showTab(tabFor(it)) },
                )
                Screen.MY_DAY -> MyDayScreen(
                    resumeKey = resumeKey,
                    onBack = { back() },
                    onStart = { showTab(Tab.HOME) },
                    onOpenItem = { if (!TaskOpenUi.open(it)) showTab(tabFor(it)) },
                )
                Screen.DOSSIER_SETTINGS -> DossierSettingsScreen(onBack = { back() })
                Screen.DOSSIER_REVIEW -> DossierReviewScreen(
                    resumeKey = resumeKey,
                    onBack = { back() },
                    onOpenCalls = {
                        CallsUi.tabRequest.value = CallsUi.TO_REVIEW
                        showTab(callsTab())
                    },
                    onOpenOverdueCalls = {
                        CallsUi.tabRequest.value = CallsUi.OVERDUE
                        showTab(callsTab())
                    },
                    onOpenTexts = {
                        SmsUi.tabRequest.value = 1
                        showTab(textsTab())
                    },
                )
                Screen.REMINDER_SETTINGS -> ReminderSettingsScreen(onBack = { back() })
                Screen.TEXT_SETTINGS -> TextMessageSettingsScreen(resumeKey = resumeKey, onBack = { back() })
                Screen.REVIEW_SETTINGS -> ReviewSettingsScreen(onBack = { back() })
                Screen.TO_SCHEDULE -> ToScheduleScreen(onBack = { back() })
                Screen.TO_SCHEDULE_FU -> ToScheduleScreen(onBack = { back() }, only = 0)
                Screen.TO_SCHEDULE_MINE -> ToScheduleScreen(onBack = { back() }, only = 1)
                Screen.OVERDUE -> OverdueScreen(resumeKey = resumeKey, onBack = { back() })
                Screen.REVIEW -> {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    ReviewPage(
                        resumeKey = resumeKey,
                        onBack = { back(); leaveIfFromOutside(ctx) },
                        onOpenSettings = { open(Screen.REVIEW_SETTINGS) },
                        onOpenSession = { open(Screen.REVIEW_SESSION) },
                    )
                }
                Screen.REVIEW_SESSION -> ReviewSessionScreen(resumeKey = resumeKey, onBack = { back() })
                Screen.DAYS -> DaysScreen(resumeKey = resumeKey, onBack = { back() }, onOpenItem = { if (!TaskOpenUi.open(it)) showTab(tabFor(it)) })
                else -> MainTabs(
                    tab = tab,
                    onTab = { tab = it },
                    resumeKey = resumeKey,
                    open = { open(it) },
                )
            }
            }
        }
    }
}

/**
 * The bottom-bar page. Swiping left or right slides to the next or previous tab; tapping the bar jumps
 * straight to a tab.
 */
@Composable
private fun MainTabs(tab: Int, onTab: (Int) -> Unit, resumeKey: Int, open: (Int) -> Unit) {
    val calls by ReminderStore.items.collectAsState()
    val texts = SmsStore.shown(androidx.compose.ui.platform.LocalContext.current, SmsStore.items.collectAsState().value)
    val toSchedule by ToScheduleStore.items.collectAsState()
    val pager = rememberPagerState(initialPage = tab.coerceIn(0, Tab.COUNT - 1)) { Tab.COUNT }
    // 6 Dec People tab hidden until the office turns it on (web Phone app settings › Appearance › Bottom bar), owners too.
    val teamMe by TeamRepo.me.collectAsState()
    val peopleOn = teamMe?.appPerms?.get("people") == true
    LaunchedEffect(peopleOn, tab) { if ((!peopleOn && tab == Tab.PEOPLE) || tab >= Tab.COUNT) onTab(Tab.HOME) }
    val currentTab by rememberUpdatedState(tab)
    // The bar or a notification picked a tab: jump straight there, without sliding past the pages between.
    LaunchedEffect(tab) {
        if (pager.currentPage != tab && !pager.isScrollInProgress) pager.scrollToPage(tab)
    }
    // A swipe came to rest on a page: that page is now the tab.
    LaunchedEffect(pager) {
        // The first value is the page restored when coming back from a page on top; the bar's tab wins over it.
        snapshotFlow { pager.settledPage }.drop(1).collect { if (it != currentTab) onTab(it) }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = System.currentTimeMillis()
        }
    }
    LaunchedEffect(resumeKey) { now = System.currentTimeMillis() }
    val callsBadge = calls.count { !it.done && it.dueAt <= now }
    val textsBadge = texts.count { !it.done && it.review != null }
    val myTasks by MyTaskStore.items.collectAsState()
    val dossierTasks by DossierStore.tasks.collectAsState()
    val dossierRecords by DossierStore.records.collectAsState()
    val myTasksBadge = myTasks.count { !it.done && it.timed && it.dueAt <= now } +
        remember(dossierTasks, dossierRecords, now) { DossierStore.leftNow(now) }

    // Once, after this update: where Calls and Texts went.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var showIntro by remember { mutableStateOf(!FollowUps.introSeen(ctx)) }
    if (showIntro) {
        WhatMovedDialog(onDismiss = {
            FollowUps.setIntroSeen(ctx)
            showIntro = false
        })
    }

    // Recordings and Settings at the top right of every tab.
    val topActions: @Composable () -> Unit = {
        IconButton(onClick = { open(Screen.RECORDINGS) }) {
            Icon(Icons.Rounded.Mic, contentDescription = "Recordings")
        }
        IconButton(onClick = { open(Screen.SETTINGS) }) {
            Icon(Icons.Rounded.Settings, contentDescription = "Settings")
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            val shown = pager.currentPage
            val tabs = listOf(
                TabSpec(Tab.HOME, Icons.Rounded.Home, "Home", toSchedule.size + myTasks.count { !it.done && !it.timed }),
                TabSpec(Tab.MY_TASKS, Icons.Rounded.TaskAlt, "My tasks", myTasksBadge),
                TabSpec(Tab.FOLLOW_UPS, Icons.Rounded.PhoneCallback, "Follow-ups", callsBadge + textsBadge),
                TabSpec(Tab.CALENDAR, Icons.Rounded.CalendarMonth, "Calendar", 0),
                TabSpec(Tab.PEOPLE, Icons.Rounded.People, "People", 0),
            ).filter { it.tab != Tab.PEOPLE || peopleOn }
            // The Calendar is full screen: there the bar shrinks to a tiny row of icons.
            AnimatedContent(
                targetState = shown == Tab.CALENDAR,
                transitionSpec = {
                    androidx.compose.animation.fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith
                        androidx.compose.animation.fadeOut(tween(180)) using
                        androidx.compose.animation.SizeTransform(clip = false) { _, _ -> tween(260, easing = FastOutSlowInEasing) }
                },
                label = "bar"
            ) { tiny ->
                if (tiny) {
                    TinyTabBar(shown, tabs, onTab)
                } else {
                    FloatingTabBar(shown, tabs, onTab)
                }
            }
        }
    ) { padding ->
        // The bar already handles the bottom inset, so each tab's own Scaffold must not add it again.
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
            key = { it },
            // Swiping sideways is for Done / Snooze on rows; pages change from the bottom bar only.
            userScrollEnabled = false,
        ) { page ->
            androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
              CompositionLocalProvider(LocalTopActions provides topActions) {
                when (page) {
                    Tab.MY_TASKS -> MyTasksScreen(resumeKey = resumeKey, onOpenToSchedule = { open(Screen.TO_SCHEDULE_MINE) })
                    Tab.FOLLOW_UPS -> FollowUpsScreen(
                        resumeKey = resumeKey,
                        onOpenTextSettings = { open(Screen.TEXT_SETTINGS) },
                        onOpenToSchedule = { open(Screen.TO_SCHEDULE_FU) },
                    )
                    Tab.PEOPLE -> PeopleScreen(
                        resumeKey = resumeKey,
                        onBack = null,
                        onOpenPerson = {
                            PeopleUi.current.value = it
                            open(Screen.PERSON)
                        },
                    )
                    Tab.CALENDAR -> CalendarScreen(
                        resumeKey = resumeKey,
                        onOpenSearch = {
                            SearchUi.initial.value = ""
                            open(Screen.SEARCH)
                        },
                        onOpenSettings = { open(Screen.CALENDAR_SETTINGS) },
                    )
                    else -> HomeScreen(
                        resumeKey = resumeKey,
                        onOpenCalls = { onTab(callsTab()) },
                        onOpenTexts = { t, showId ->
                            if (showId != null) SmsUi.showRequest.value = showId else SmsUi.tabRequest.value = t
                            onTab(textsTab())
                        },
                        onOpenSetup = { open(Screen.SETUP) },
                        onOpenRecordingSettings = { open(Screen.RECORDING_SETTINGS) },
                        onOpenUpdate = { AppUpdate.jumpToCard = true; open(Screen.SETTINGS) },
                        onOpenToSchedule = { open(Screen.TO_SCHEDULE) },
                        onOpenOverdue = { open(Screen.OVERDUE) },
                        onOpenDossierReview = { open(Screen.DOSSIER_REVIEW) },
                        onOpenReview = {
                            ReviewUi.fromOutside.value = false
                            open(Screen.REVIEW)
                        },
                        onOpenSession = {
                            ReviewUi.fromOutside.value = false
                            open(Screen.REVIEW)
                            open(Screen.REVIEW_SESSION)
                        },
                        onOpenPeople = { open(Screen.PEOPLE) },
                        onOpenPerson = {
                            PeopleUi.current.value = it
                            open(Screen.PERSON)
                        },
                        onOpenItem = { if (!TaskOpenUi.open(it)) onTab(tabFor(it)) },
                        onOpenSearch = {
                            SearchUi.initial.value = it
                            open(Screen.SEARCH)
                        },
                        onOpenDays = { DaysUi.day.value = it; open(Screen.DAYS) },
                        onOpenBackup = { open(Screen.BACKUP_SETTINGS) },
                    )
                }
              }
            }
        }
        // 27 Dec The same ＋ on every tab, on top of the pages (so it doesn't slide with them).
        Box(Modifier.fillMaxSize().padding(padding)) {
            val newList by MyTasksUi.newList.collectAsState()
            PlusMenu(
                listId = if (tab == Tab.MY_TASKS) newList else MyTaskStore.UNSORTED,
                onOpenDossierTab = { MyTasksUi.tabRequest.value = MyTasksUi.DOSSIER; onTab(Tab.MY_TASKS) },
                onOpenStoreShop = { open(Screen.STORE_SHOP) },
                onOpenNewPlotFile = { open(Screen.NEW_PLOT_FILE) },
                onOpenMeetingPoint = { open(Screen.MEETING_POINT) },
            )
        }
    }
}

@Composable
private fun RowScope.TabItem(
    current: Int,
    tab: Int,
    icon: ImageVector,
    label: String,
    badge: Int,
    onTab: (Int) -> Unit,
    tag: String? = null,
) {
    NavigationBarItem(
        selected = current == tab,
        onClick = { onTab(tab) },
        icon = {
            BadgedBox(
                badge = {
                    when {
                        tag != null -> Badge(containerColor = MaterialTheme.colorScheme.tertiary) { Text(tag) }
                        badge > 0 -> Badge { Text(if (badge > 99) "99+" else "$badge") }
                    }
                }
            ) {
                Icon(icon, contentDescription = label)
            }
        },
        label = { Text(label, maxLines = 1) }
    )
}

private class TabSpec(val tab: Int, val icon: ImageVector, val label: String, val badge: Int, val tag: String? = null)

/** The bar inside the Calendar: icons only, about 40 dp high, so the day gets the screen. */
@Composable
private fun TinyTabBar(current: Int, tabs: List<TabSpec>, onTab: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(
        color = cs.surface.copy(alpha = 0.94f),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
        shadowElevation = 6.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, cs.outlineVariant),
        modifier = Modifier
            .windowInsetsPadding(androidx.compose.material3.NavigationBarDefaults.windowInsets)
            .padding(start = 10.dp, end = 10.dp, bottom = 2.dp),
    ) {
        androidx.compose.foundation.layout.Row(
            Modifier.height(40.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            tabs.forEach { t ->
                val on = t.tab == current
                val pill by androidx.compose.animation.animateColorAsState(
                    if (on) cs.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                    tween(220),
                    label = "pill"
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable { onTab(t.tab) },
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    Box(
                        Modifier
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                            .background(pill)
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                    ) {
                        BadgedBox(badge = { if (t.badge > 0) Badge { Text(if (t.badge > 99) "99+" else "${t.badge}") } }) {
                            Icon(
                                t.icon,
                                contentDescription = t.label,
                                tint = if (on) cs.primary else cs.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The bottom bar in the new look: it floats above the page with rounded corners and a soft shadow. It is no
 * taller than the old bar (64 dp), so lists keep their space. The tab you're on gets a filled pill in the
 * accent colour; every label stays visible.
 */
@Composable
private fun FloatingTabBar(current: Int, tabs: List<TabSpec>, onTab: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(
        color = cs.surface.copy(alpha = 0.94f),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
        shadowElevation = 8.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, cs.outlineVariant),
        modifier = Modifier
            .windowInsetsPadding(androidx.compose.material3.NavigationBarDefaults.windowInsets)
            .padding(start = 10.dp, end = 10.dp, bottom = 2.dp),
    ) {
        androidx.compose.foundation.layout.Row(
            Modifier.height(64.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            tabs.forEach { t ->
                val on = t.tab == current
                val pill by androidx.compose.animation.animateColorAsState(
                    if (on) cs.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                    tween(220),
                    label = "tabPill"
                )
                val tint by androidx.compose.animation.animateColorAsState(
                    if (on) cs.primary else cs.onSurfaceVariant,
                    tween(220),
                    label = "tabTint"
                )
                val grow by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0.92f, tween(220), label = "tabGrow")
                androidx.compose.foundation.layout.Column(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) { onTab(t.tab) },
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                ) {
                    Box(
                        Modifier
                            .graphicsLayer { scaleX = grow; scaleY = grow }
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(15.dp))
                            .background(pill)
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        contentAlignment = androidx.compose.ui.Alignment.Center
                    ) {
                        BadgedBox(
                            badge = {
                                when {
                                    t.tag != null -> Badge(containerColor = cs.tertiary) { Text(t.tag) }
                                    t.badge > 0 -> Badge { Text(if (t.badge > 99) "99+" else "${t.badge}") }
                                }
                            }
                        ) {
                            Icon(t.icon, contentDescription = t.label, tint = tint, modifier = Modifier.size(22.dp))
                        }
                    }
                    Text(
                        t.label,
                        maxLines = 1,
                        fontSize = 11.sp,
                        fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.ExtraBold else androidx.compose.ui.text.font.FontWeight.SemiBold,
                        color = tint,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }
}

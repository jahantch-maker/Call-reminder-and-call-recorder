package com.callbackreminder.app

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.unit.em
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.Instant
import java.time.ZoneId
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.draw.scale

/**
 * A tall edit window whose Cancel and Save stay fixed at the bottom, above the phone's Home/Back buttons,
 * while the form scrolls. (Android 15 lets windows draw under those buttons, so the window keeps clear of
 * them itself.)
 */
@Composable
fun FormDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmLabel: String = "Save",
    confirmEnabled: Boolean = true,
    onConfirm: () -> Unit,
    dismissLabel: String = "Cancel",
    titleAction: (@Composable () -> Unit)? = null,
    summary: (@Composable () -> Unit)? = null,
    /** Small buttons at the left of the Cancel / Save bar (History, WhatsApp), so the window stays the same size. */
    bottomStart: (@Composable () -> Unit)? = null,
    /** Smaller title and gaps (the packed add window). */
    compact: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val side = if (compact) 14.dp else 24.dp
    ScaledDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .safeBottomPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        Modifier.padding(start = side + 2.dp, end = 8.dp, top = if (compact) 6.dp else 16.dp, bottom = if (compact) 0.dp else 6.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            title,
                            style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.weight(1f).padding(vertical = if (compact) 4.dp else 8.dp)
                        )
                        titleAction?.invoke()
                    }
                    Column(
                        Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = side),
                        verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 10.dp),
                        content = content
                    )
                    if (summary != null) {
                        Box(Modifier.padding(horizontal = side, vertical = if (compact) 4.dp else 8.dp)) { summary() }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = if (compact) 8.dp else 16.dp, vertical = if (compact) 2.dp else 8.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (bottomStart != null) {
                            bottomStart()
                            Spacer(Modifier.weight(1f))
                        }
                        TextButton(onClick = onDismiss) { Text(dismissLabel) }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = onConfirm, enabled = confirmEnabled) { Text(confirmLabel, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

private val NoTimeOrange = Color(0xFFF0B850)

/** The big Google Tasks style "⊘ Remove time (set it later)" button. */
@Composable
fun RemoveTimeButton(label: String = "Remove time (set it later)", onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.5.dp, NoTimeOrange),
    ) {
        Icon(Icons.Rounded.Block, contentDescription = null, tint = NoTimeOrange, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = NoTimeOrange, fontWeight = FontWeight.Bold)
    }
}

/** What the text part of a follow-up is set to while it is being edited. */
@Stable
class TextPlanState(
    times: List<Long>,
    message: String,
    tracked: Boolean,
    burst: BurstTemplate?,
    repeat: Repeat?,
    fallbackBurst: BurstTemplate?,
) {
    var times by mutableStateOf(times)
    var message by mutableStateOf(message)
    var messageTouched by mutableStateOf(message.isNotBlank())
    var tracked by mutableStateOf(tracked)
    var burstOn by mutableStateOf(burst != null)
    var burst by mutableStateOf(burst ?: fallbackBurst)
    var repeat by mutableStateOf(repeat)
    /** Remove time was tapped (or it waits in To schedule): nothing is timed until a new time is picked. */
    var parked by mutableStateOf(false)

    fun messageFor(task: String): String = if (messageTouched) message else task

    fun plan(task: String) = FollowUps.TextPlan(
        times, messageFor(task).trim(), tracked, burst?.takeIf { burstOn && it.count > 1 }, repeat
    )

    fun snapshot(): List<Any?> = listOf(times, message, tracked, burstOn, burst, repeat)

    /** What is missing before these texts can be saved, or null. */
    fun problem(task: String, needTimes: Boolean): String? = when {
        needTimes && times.isEmpty() -> "Add a time for the texts"
        messageFor(task).isBlank() -> "Write the text message"
        burstOn && burst == null -> "Add a burst template in Settings › Text messages"
        else -> null
    }
}

@Composable
fun rememberTextPlanState(from: SmsReminder? = null, item: ToScheduleItem? = null, times: List<Long> = emptyList()): TextPlanState {
    val ctx = LocalContext.current
    return remember {
        val templates = BurstTemplates.load(ctx)
        when {
            from != null -> TextPlanState(from.baseTimes, from.message, from.tracked, from.eachBurst, from.repeat, templates.firstOrNull())
            item != null && item.textOn -> TextPlanState(item.textTimes, item.message, item.tracked, item.burst, item.repeat, templates.firstOrNull())
            else -> TextPlanState(times, "", true, null, null, templates.firstOrNull())
        }
    }
}

/**
 * The texts part of a follow-up, the same everywhere texts are set: TEXT TIMES with ＋ Add time, Repeat,
 * the message, Tracking number and Burst (sent at each text time).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextPlanSection(
    state: TextPlanState,
    task: String,
    due: Long?,
    latest: Long? = null,
    /** Repeat, Tracking number, Burst and [extra] (Autopilot) fold under "Customise ▾". */
    folded: Boolean = false,
    /** The packed add window: text times, ＋ Add time, +15m to +2h and Recent in slim rows. */
    compact: Boolean = false,
    firstName: String? = null,
    extra: (@Composable () -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val templates = remember { BurstTemplates.load(ctx) }
    var repeatPick by remember { mutableStateOf(false) }
    var templateMenu by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf<Pair<String, String>?>(null) }
    val message = state.messageFor(task)
    val repeatBlock: @Composable () -> Unit = {
        // Repeat: daily / weekly for the whole set of texts, picked like a text's date & time.
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = cs.surfaceVariant,
            modifier = Modifier.fillMaxWidth().clickable { repeatPick = true }
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Repeat, contentDescription = null, tint = cs.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Repeat", fontWeight = FontWeight.SemiBold)
                    val first = state.times.minOrNull() ?: due ?: System.currentTimeMillis()
                    Text(
                        state.repeat?.label(Repeat.at(first)) ?: "Off · tap to repeat daily / weekly",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (state.repeat != null) {
                    IconButton(onClick = { state.repeat = null }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Stop repeating", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

    }
    val trackBlock: @Composable () -> Unit = {
        SwitchWithHelp(
            label = "Tracking number",
            checked = state.tracked,
            onCheckedChange = { state.tracked = it },
            onHelp = { help = "Tracking number" to TRACKING_HELP }
        )
    }
    val burstBlock: @Composable () -> Unit = {
        SwitchWithHelp(
            label = "Burst",
            checked = state.burstOn,
            onCheckedChange = { state.burstOn = it },
            onHelp = { help = "Burst" to "$BURST_HELP The burst is sent at each text time." }
        )
        if (state.burstOn) {
            val b = state.burst
            if (b == null || templates.isEmpty()) {
                Text(
                    "No burst templates yet. Add them in Settings › Text messages.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.error
                )
            } else {
                Box {
                    OutlinedButton(
                        onClick = { templateMenu = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(b.label, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Choose template")
                    }
                    DropdownMenu(expanded = templateMenu, onDismissRequest = { templateMenu = false }) {
                        templates.forEach { t ->
                            DropdownMenuItem(text = { Text(t.label) }, onClick = { state.burst = t; templateMenu = false })
                        }
                    }
                }
                Text(
                    "Sent at each text time" + if (state.times.size > 1) " (${state.times.size} times × ${b.count} texts)" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)) {
        val addTime: (Long) -> Unit = { ms ->
            // Whole minutes, no copies.
            val m = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).withSecond(0).withNano(0).toInstant().toEpochMilli()
            if (m !in state.times) state.times = state.times + m
            state.parked = false
        }
        if (compact) {
            ShortTimeRow(
                selected = null,
                showSelected = false,
                pickLabel = "＋ Add time",
                dialogTitle = "Add text time",
                plusRow = true,
                latest = latest,
                latestNote = latest?.let { "Times after the call (${Fmt.dueLabel(it)}) are greyed" },
                compact = true,
                leading = {
                    state.times.sorted().forEach { t ->
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .border(1.5.dp, cs.onSurface.copy(alpha = 0.8f), RoundedCornerShape(9.dp))
                                .clickable { state.times = state.times - t }
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("🕒 " + Fmt.dueLabel(t) + "  ✕", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }
                },
                onPick = addTime,
            )
        } else {
        ChipHeading("TEXT TIMES")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            state.times.sorted().forEach { t ->
                InputChip(
                    selected = false,
                    onClick = { state.times = state.times - t },
                    label = { Text("🕒 " + Fmt.dueLabel(t)) },
                    trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp)) },
                )
            }
        }
        ShortTimeRow(
            selected = null,
            showSelected = false,
            pickLabel = "＋ Add time",
            dialogTitle = "Add text time",
            latest = latest,
            latestNote = latest?.let { "Times after the call (${Fmt.dueLabel(it)}) are greyed" },
            onPick = addTime,
        )
        }
        if (due == null && state.times.isNotEmpty()) {
            Text(
                "Texts wait until the follow-up has a time, then move with it.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        }

        OutlinedTextField(
            value = message,
            onValueChange = { state.message = it; state.messageTouched = true },
            trailingIcon = voiceMic(message) { state.message = it; state.messageTouched = true },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Message") },
            supportingText = if (compact) null else ({ due?.let { Text("The app adds “(Due: ${Fmt.fullDate(it)})” and updates it on every New time.") } }),
            maxLines = 4,
            shape = RoundedCornerShape(14.dp)
        )
        if (!folded) {
            repeatBlock()
            trackBlock()
            burstBlock()
        } else {
            var open by remember { mutableStateOf(false) }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { open = !open }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (open) "Customise ▴" else "Customise ▾", color = cs.primary, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                if (!open) {
                    Text(
                        listOf(
                            if (state.repeat != null) "Repeats" else "Repeat off",
                            if (state.tracked) "Tracking on" else "Tracking off",
                            if (state.burstOn) "Burst on" else "Burst off",
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = open,
                enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeatBlock()
                    trackBlock()
                    burstBlock()
                    extra?.invoke()
                }
            }
        }
    }

    if (repeatPick) {
        val first = state.times.minOrNull() ?: due?.let { FollowUps.firstTextTime(it, System.currentTimeMillis()) }
            ?: (System.currentTimeMillis() + 3_600_000L)
        DateTimeDialog(
            initialMs = first,
            initialRepeat = state.repeat,
            allowRepeat = true,
            onDone = { ms, r ->
                state.repeat = r
                // The picked time becomes the first text time.
                val old = state.times.minOrNull()
                state.times = ((if (old != null) state.times - old else state.times) + ms).distinct()
                repeatPick = false
            },
            onDismiss = { repeatPick = false }
        )
    }
    help?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { help = null },
            title = { Text(title) },
            text = { Text(body) },
            confirmButton = { TextButton(onClick = { help = null }) { Text("OK") } }
        )
    }
}

/** A switch row in a soft card, for the follow-up window and the after-call popup. */
@Composable
internal fun SwitchCard(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    onTitleClick: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (checked) cs.primaryContainer.copy(alpha = 0.6f) else cs.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            icon()
            Spacer(Modifier.width(12.dp))
            Column(
                Modifier.weight(1f).then(if (onTitleClick != null) Modifier.clickable(onClick = onTitleClick) else Modifier)
            ) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
        }
    }
}

/** A tappable card with an arrow, like "Move to My tasks · The next step is yours". */
@Composable
internal fun ArrowCard(icon: @Composable () -> Unit, title: String, subtitle: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = cs.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            icon()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = cs.onSurfaceVariant)
        }
    }
}

/**
 * 3 Dec (pending-list P2) New follow-up, or Edit (with [linkId], or [item] for one waiting in To schedule): the same
 * window as New My task (TaskWindow.kt). Task, DETAILS (Write, Photo, Voice), PERSON (always open), WHEN (every
 * follow-up gives you a call reminder once it has a time: no switch), "Text <first name>" when the office allows
 * texts, and the marks ⭐ Pin · 🔴 Urgent · 📷 Photo needed (team member only). For a team member, 👤 He picks /
 * 🕒 I pick come first. Only the task is needed to save; with no time it waits in To schedule. [fromMyTask] is a My
 * task being moved here: it leaves My tasks on Save. [onMoveToMyTasks] and [extras] are kept for the callers.
 */
@Composable
internal fun FollowUpDialog(
    onDismiss: () -> Unit,
    linkId: Long = 0L,
    item: ToScheduleItem? = null,
    initialName: String = "",
    initialNumber: String = "",
    initialTask: String = "",
    initialDue: Long? = -1L,
    taskRequired: Boolean = true,
    startWithText: Boolean = false,
    fromMyTask: MyTask? = null,
    @Suppress("UNUSED_PARAMETER") onMoveToMyTasks: (() -> Unit)? = null,
    /** Opened in place: no longer shown in the window (Timeline, WA and Delete live on the card, locked P2-Q9). */
    @Suppress("UNUSED_PARAMETER") extras: TaskExtras? = null,
    /** "✓ Done, ➜ next part": the same team task moves on to the person picked here (or becomes a follow-up if he is outside the app). */
    nextPartOf: TeamTask? = null,
    nextPartLeft: String = "",
    onNextPartDone: () -> Unit = {},
    /** 11 Dec (PHONE12) Photos / voice notes shared from WhatsApp: each new batch joins Details. */
    incoming: List<WindowMedia> = emptyList(),
) {
    val ctx = LocalContext.current
    val savedOutside = LocalSavedOutside.current
    val editCall = remember { FollowUps.call(linkId) }
    val editText = remember { FollowUps.text(linkId) }
    val editing = linkId != 0L
    val now = remember { System.currentTimeMillis() }
    val pendingCall = editCall?.takeIf { !it.done }
    val pendingText = editText?.takeIf { !it.done }

    var name by remember { mutableStateOf(item?.name ?: editCall?.name ?: editText?.name ?: fromMyTask?.name ?: initialName) }
    var number by remember { mutableStateOf(item?.number ?: editCall?.number ?: editText?.number ?: fromMyTask?.number ?: initialNumber) }
    var task by remember {
        mutableStateOf(
            item?.note ?: editCall?.note?.takeIf { it.isNotBlank() } ?: editText?.message ?: fromMyTask?.title ?: initialTask
        )
    }
    var due by remember {
        mutableStateOf<Long?>(
            when {
                item != null -> null
                editing -> pendingCall?.dueAt ?: editText?.taskDue?.takeIf { it > 0L } ?: pendingText?.dueAt
                fromMyTask != null -> fromMyTask.dueAt.takeIf { it > 0L }
                initialDue == null -> null
                initialDue > 0L -> initialDue
                // No time until you pick one, every time: a save with no time goes to To schedule.
                else -> null
            }
        )
    }
    var whenOpen by remember { mutableStateOf(due == null) }
    // Where the texts move from when a time is set again after Remove time.
    var anchor by remember { mutableLongStateOf(item?.oldDue ?: 0L) }
    var textOn by remember { mutableStateOf(item?.textOn ?: ((editing && pendingText != null) || startWithText)) }
    val text = rememberTextPlanState(
        from = pendingText,
        item = item,
        times = if (startWithText) listOfNotNull(due?.let { FollowUps.firstTextTime(it, now) }) else emptyList(),
    )
    remember { if (item != null) text.parked = true }
    var autopilot by remember { mutableStateOf(item?.autopilot ?: editCall?.autopilot ?: false) }
    var starred by remember { mutableStateOf(item?.starred ?: editCall?.starred ?: fromMyTask?.starred ?: false) }
    var urgent by remember { mutableStateOf(item?.urgent ?: editCall?.urgent ?: fromMyTask?.urgent ?: false) }
    var showAutoHelp by remember { mutableStateOf(false) }
    var sameAsk by remember { mutableStateOf<FollowUps.Same?>(null) }
    var note by remember { mutableStateOf("") }
    var writeOpen by remember { mutableStateOf(false) }
    val noteFocus = remember { androidx.compose.ui.focus.FocusRequester() }

    val hasPerson = number.isNotBlank()
    // A team member below you: the task goes to his app (He picks | I pick, no Text card).
    val teamUsers by TeamRepo.members.collectAsState()
    val teamMember = remember(number, teamUsers) { if (editing) null else TeamRepo.memberByNumber(number) }
    var myTime by remember { mutableStateOf(false) }
    var deadline by remember { mutableLongStateOf(0L) }
    var photoProof by remember { mutableStateOf(false) }
    var pickLatest by remember { mutableStateOf(false) }
    // A task your manager gave you, moved here (or passed on already): its title is locked, your photos / voice go
    // on its Timeline, and FOR <HIM> · PROMISE is your date for him.
    val teamTasks by TeamRepo.tasks.collectAsState()
    val passTask = remember(teamTasks) {
        if (!TeamRepo.activeNow) null
        else fromMyTask?.let { TeamUi.taskOfMyTask(ctx, it.id, teamTasks) }
            ?: TeamUi.taskOfLink(ctx, linkId, teamTasks)?.takeIf { it.toUid == TeamRepo.uid }
    }
    var promise by remember { mutableLongStateOf(passTask?.due ?: 0L) }
    // 10 Dec (PHONE6) A task never goes back up its chain: not to the person who gave it, nor anyone above him
    // (matched by phone number, so the Team list and the phone book are the same).
    val upTo = remember(number, passTask, teamUsers) {
        passTask?.let { pt -> TeamRepo.memberByNumber(number)?.takeIf { m -> m.uid in pt.up + pt.fromUid && m.uid != TeamRepo.uid } }
    }
    var upBlocked by remember { mutableStateOf(false) }
    // A task you gave: picking another team member here gives it to him instead.
    val givenTask = remember(teamTasks) {
        if (editing && TeamRepo.activeNow) TeamUi.taskOfLink(ctx, linkId, teamTasks)?.takeIf { it.fromUid == TeamRepo.uid && it.open } else null
    }
    val reassignTo = remember(number, givenTask, teamUsers) {
        givenTask?.let { g -> TeamRepo.memberByNumber(number)?.takeIf { it.uid != g.toUid } }
    }
    // N11 Any task you gave behind this follow-up (open or waiting for your check): Save sends your new wording to it.
    val givenAny = remember(teamTasks) {
        if (editing && TeamRepo.activeNow) TeamUi.taskOfLink(ctx, linkId, teamTasks)?.takeIf { it.fromUid == TeamRepo.uid && (it.open || it.doneCheck) } else null
    }
    // "Done, check it": the person is locked; ➜ Next part hands it over.
    val personLocked = givenAny?.doneCheck == true
    // An open task you gave, now with someone outside the team: Save cancels it for the team member.
    val outsider = remember(number, givenTask, teamUsers) {
        givenTask?.takeIf { g -> number.isNotBlank() && TeamRepo.memberByNumber(number) == null && !SmsStore.sameNumber(number, g.toPhone) }
    }
    // 3 Dec (P2-Q24) No "Remind me to call" switch: every follow-up with a person gives you a call reminder.
    val callEff = hasPerson
    val textEff = textOn && hasPerson && teamMember == null && WebRules.smsOn(ctx)

    // Photos and voice: on a task you gave, the ones already sent are 🔒 (they reached his phone); new ones can be added.
    val sentTo = (givenAny ?: passTask)?.let { if (givenAny != null) it.toFirst else it.fromFirst }
    val timelineTask = givenAny ?: passTask
    val oldMedia = remember {
        if (editing && timelineTask == null) TaskNotes.list(ctx, "l:$linkId").filter { it.kind == TaskNotes.PHOTO || it.kind == TaskNotes.VOICE }
            .map { WindowMedia(it.kind, null, it.durMs, it.at) } else emptyList()
    }
    var media by remember { mutableStateOf(oldMedia) }
    LaunchedEffect(incoming) { if (incoming.isNotEmpty()) media = media + incoming.filter { it !in media } }
    var sentMedia by remember { mutableStateOf<List<WindowMedia>>(emptyList()) }
    if (timelineTask != null) androidx.compose.runtime.DisposableEffect(timelineTask.id) {
        val reg = TeamRepo.watchMsgs(timelineTask.id) { msgs ->
            sentMedia = msgs.filter { it.fromUid == TeamRepo.uid && (it.kind == Team.PHOTO || it.kind == Team.VOICE) }
                .map { WindowMedia(it.kind, null, it.durMs, it.at, sentTo = sentTo.orEmpty().ifBlank { "the team" }) }
        }
        onDispose { reg?.remove() }
    }

    // 3 Dec (P2-Q25) Remind me before his deadline (a task you give, or gave).
    val beforeOn = WebRules.fuBefore(ctx) && (teamMember != null || givenAny != null)
    var dlBefore by remember { mutableStateOf(givenAny?.let { TeamSync.deadlineBefore(ctx, it.id) }.orEmpty()) }
    // 3 Dec (P2-Q26) His free slots under 🕒 I pick, from his own phone's calendar.
    var hisFree by remember { mutableStateOf<List<Long>>(emptyList()) }
    LaunchedEffect(teamMember?.uid, myTime) {
        hisFree = if (teamMember != null && myTime && WebRules.fuFree(ctx)) TeamRepo.freeOf(teamMember.uid).take(4) else emptyList()
    }

    fun snapshot() = listOf(name, number, task, due, textOn, autopilot, starred, urgent, note, media.size, myTime, deadline, photoProof, dlBefore) + text.snapshot()
    val start = remember { snapshot() }

    fun setDue(ms: Long?) {
        val old = due
        if (ms != null && textOn) {
            val from = old ?: anchor
            text.times = when {
                old == null && from > 0L && text.times.isNotEmpty() -> FollowUps.movedTimes(text.times, from, ms)
                text.times.isEmpty() -> listOfNotNull(FollowUps.firstTextTime(ms, System.currentTimeMillis()))
                else -> text.times
            }
        }
        if (old != null) anchor = old
        due = ms
        if (ms != null) { text.parked = false; whenOpen = false }
    }

    // The task's due time: the call time, or with no person, the first text time.
    val saveDue: Long? = when {
        text.parked -> null
        callEff -> due
        textEff -> text.times.minOrNull()
        else -> due
    }
    val anyTime = !text.parked && (due != null || (textEff && text.times.isNotEmpty()))
    val problem = when {
        nextPartOf != null && teamMember != null && teamMember.uid == nextPartOf.toUid -> "${teamMember.first} did this part: pick someone else"
        teamMember != null && task.isBlank() -> ""
        teamMember != null && myTime && due == null -> "Pick your time, or tap He picks"
        taskRequired && !editing && item == null && task.isBlank() -> ""
        !hasPerson && anyTime -> "Pick a person or remove the time"
        textEff -> text.problem(task, needTimes = callEff && due != null)
        else -> null
    }
    val heading = when {
        nextPartOf != null -> "➜ Next part"
        editing && startWithText -> "Add texts to this follow-up"
        editing || item != null -> "Edit task"
        else -> "New follow-up"
    }
    val first = Names.first(name)

    /** Saves the window; with [same], onto that open follow-up instead of a new copy (the copy it was opened from goes). */
    fun save(same: FollowUps.Same?) {
        // v0.51 what this save makes new shows on "✓ Saved · View · Edit" (not when editing one).
        val mark = SavedChip.mark()
        val fresh = media.filter { it.at == 0L && it.data != null }
        val words = note.trim()
        if (nextPartOf != null) {
            if (teamMember != null) {
                TeamNext.toMember(ctx, nextPartOf, teamMember, nextPartLeft)
                onNextPartDone()
                Toast.makeText(ctx, "Next part is with ${teamMember.first}", Toast.LENGTH_SHORT).show()
                onDismiss()
                return
            }
            TeamNext.received(ctx, nextPartOf, nextPartLeft, name.ifBlank { number })
            onNextPartDone()
        }
        timelineTask?.let { tt ->
            if (words.isNotBlank()) TeamRepo.send(tt, Team.TEXT, words)
            fresh.forEach { a -> TeamRepo.send(tt, a.kind, "", data = a.data, durMs = a.durMs) }
        }
        passTask?.let { pt -> if (pt.hisDate && promise > 0L && promise != pt.due) TeamRepo.setHisDate(pt, promise) }
        givenAny?.let { TeamSync.setDeadlineBefore(ctx, it.id, if (beforeOn) dlBefore else emptyList()) }
        if (outsider != null) {
            TeamLinks.handOut(ctx, outsider, name.ifBlank { number })
            Toast.makeText(ctx, "Cancelled for ${outsider.toFirst} · now with ${Names.first(name) ?: number}", Toast.LENGTH_SHORT).show()
        } else givenAny?.let { TeamRepo.rename(it, task) }
        if (givenTask != null && reassignTo != null) {
            TeamRepo.reassign(givenTask, reassignTo)
            Toast.makeText(ctx, "Given to ${reassignTo.first} instead of ${givenTask.toFirst}", Toast.LENGTH_SHORT).show()
        }
        if (teamMember != null) {
            // Your written details go to him with the task, after it, like the photos and voice notes.
            val brief = fresh.map { TeamAttach(it.kind, it.data!!, it.durMs) } + listOfNotNull(words.takeIf { it.isNotBlank() }?.let { TeamAttach(Team.TEXT, ByteArray(0), caption = it) })
            val link = TeamSync.giveFromDialog(ctx, teamMember, task, if (myTime) 0L else deadline, urgent, if (myTime) due else null, callOn = true,
                photoProof = photoProof, brief = brief, starred = starred, before = if (beforeOn) dlBefore else emptyList(),
                parent = passTask.takeIf { fromMyTask != null })
            if (link == null) {
                Toast.makeText(ctx, "Couldn't send it to ${teamMember.first}: check Settings › Team", Toast.LENGTH_LONG).show()
                return
            }
            item?.let { ToScheduleStore.remove(it.id) }
            fromMyTask?.let {
                TeamSync.onMovedToFollowUps(ctx, it.id, link, teamMember.name, inTeam = true)
                MyTaskStore.delete(it.id)
            }
            if (editing || !SavedChip.showSince(mark, savedOutside, "Sent to ${teamMember.first}"))
                Toast.makeText(ctx, "Sent to ${teamMember.first}'s app", Toast.LENGTH_SHORT).show()
            onDismiss()
            return
        }
        val plan = if (textEff) text.plan(task) else null
        val pilot = autopilot && callEff && textEff
        val timed = when {
            editing -> FollowUps.update(ctx, linkId, name, number, task, saveDue, callEff, pilot, plan, starred, urgent)
            same?.sched != null -> FollowUps.create(ctx, name, number, task, saveDue, callEff, pilot, plan, starred, from = same.sched, urgent = urgent)
            same != null -> FollowUps.update(ctx, same.linkId, name, number, task, saveDue, callEff, pilot, plan, starred, urgent)
            else -> FollowUps.create(ctx, name, number, task, saveDue, callEff, pilot, plan, starred, from = item, urgent = urgent)
        }
        if (same != null) item?.let { ToScheduleStore.remove(it.id) }
        // Your own notes, photos and voice on this follow-up's Timeline (and on the website, see OwnNotes).
        if (timelineTask == null) {
            val link = when {
                editing -> linkId
                same != null -> same.linkId
                else -> TeamSync.linkForNew(ctx, number, task)
            }
            if (link != 0L) {
                val k = "l:$link"
                val at = System.currentTimeMillis()
                oldMedia.filter { o -> media.none { it.at == o.at } }.forEach { TaskNotes.remove(ctx, k, it.at) }
                if (words.isNotBlank()) TaskNotes.add(ctx, k, TaskNote(at, TaskNotes.TEXT, words))
                fresh.forEachIndexed { i, m ->
                    TaskNotes.add(ctx, k, TaskNote(at + 1 + i, m.kind, durMs = m.durMs, wave = if (m.kind == TaskNotes.VOICE) TeamMedia.waveFor(m.durMs) else ""), m.data)
                }
            }
        }
        // ✓ Done, ➜ next part to someone outside the app: this follow-up keeps the team task's Timeline.
        if (nextPartOf != null) TeamNext.markFollowUp(ctx, nextPartOf, TeamSync.linkForNew(ctx, number, task))
        fromMyTask?.let {
            // A task from your manager passed on to someone outside the app: the link follows it.
            if (TeamLinks.teamTaskOfMyTask(ctx, it.id) != null) TeamSync.onMovedToFollowUps(ctx, it.id, TeamSync.linkForNew(ctx, number, task), name, inTeam = TeamRepo.memberByNumber(number) != null)
            MyTaskStore.delete(it.id)
        }
        val chip = !editing && SavedChip.showSince(mark, savedOutside, if (fromMyTask != null) "Moved to Follow-ups" else "Saved")
        if (!timed) {
            val needs = !hasPerson
            if (needs || !chip) Toast.makeText(ctx, if (needs) "Saved · No date · add a person" else "Saved · No date", Toast.LENGTH_SHORT).show()
        } else if (fromMyTask != null && !chip) {
            Toast.makeText(ctx, "Moved to Follow-ups", Toast.LENGTH_SHORT).show()
        }
        onDismiss()
    }

    TaskSheet(
        title = heading,
        changed = { start != snapshot() },
        onClose = onDismiss,
        saveEnabled = problem == null,
        onSave = {
            // A new one that copies an open follow-up for the same person asks first (Update it / Save as new).
            val same = if (upTo != null || editing || teamMember != null) null else FollowUps.findSame(number, task, skipSched = item?.id ?: 0L)
            when {
                upTo != null -> upBlocked = true
                same != null -> sameAsk = same
                else -> save(null)
            }
        },
    ) {
        OutlinedTextField(
            value = task,
            onValueChange = { if (passTask == null) task = it },
            readOnly = passTask != null,
            trailingIcon = if (passTask == null) voiceMic(task) { task = it } else null,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(if (taskRequired && !editing && item == null) "Task *" else "Task (optional)") },
            placeholder = { Text("What needs doing?") },
            maxLines = 4,
            textStyle = MaterialTheme.typography.titleMedium,
            shape = RoundedCornerShape(12.dp)
        )
        DetailsSection(note, { note = it }, writeOpen, { writeOpen = it }, sentMedia + media, { all -> media = all.filter { it.sentTo.isBlank() } }, noteFocus)
        LaunchedEffect(writeOpen) { if (writeOpen && note.isBlank()) { kotlinx.coroutines.delay(80L); runCatching { noteFocus.requestFocus() } } }

        PersonSection(
            name = name, number = number, alwaysOpen = true, locked = personLocked,
            onPicked = { n, num -> name = n; number = num; myTime = false; deadline = 0L; photoProof = false },
            onClear = { name = ""; number = ""; deadline = 0L; photoProof = false },
        ) {
            val line = when {
                personLocked -> "To hand over, use ➜ Next part"
                outsider != null -> "👥 Save gives it to ${Names.first(name) ?: number} (outside the team): it is cancelled in ${outsider.toFirst}'s app"
                reassignTo != null && givenTask != null -> "👥 Save gives it to ${reassignTo.first}: it leaves ${givenTask.toFirst}'s app"
                teamMember != null -> "👥 ${teamMember.first} is on the app: the task goes to his phone"
                else -> null
            }
            if (line != null) Text(line, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 5.dp))
        }
        if (passTask != null) Box(Modifier.padding(top = 8.dp)) { TeamPromiseBox(passTask, promise) { promise = it } }

        // WHEN: one blue box.
        val whenDone = if (teamMember != null) (if (myTime) due != null else deadline > 0L) else due != null
        SectionHead("WHEN", done = whenDone)
        WhenBox {
            val headsUp: @Composable () -> Unit = {
                if (beforeOn && (if (teamMember != null) whenDone else true)) {
                    BoxHead("REMIND ME BEFORE HIS DEADLINE")
                    // 5 Dec (Q6): the same editable set as My tasks; too-long ones (past his deadline or my time) hidden.
                    val target = when {
                        teamMember != null -> if (myTime) due ?: 0L else deadline
                        else -> givenAny?.let { it.due.takeIf { d -> d > 0L } ?: it.deadline } ?: 0L
                    }
                    RemindBeforeChips(target.takeIf { it > 0L } ?: Long.MAX_VALUE, dlBefore) { dlBefore = it }
                }
            }
            when {
                !hasPerson -> Text("📞 Call reminder · pick a person first", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                teamMember != null && whenDone && !whenOpen -> {
                    PickedBar(onOpen = { whenOpen = true }, onClear = { deadline = 0L; setDue(null); whenOpen = true }) {
                        PickedText(if (myTime) "🕒 You set: ${Fmt.dueLabel(due!!)}" else "👤 ${teamMember.first} picks · by ${Fmt.dueLabel(deadline)}")
                    }
                    if (myTime) Text("📌 This becomes ${teamMember.first}'s date. He can only ask for more time.", fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
                    headsUp()
                }
                teamMember != null -> {
                    TeamWhenBox(myTime = myTime, onChange = { mine -> myTime = mine; if (mine) deadline = 0L else setDue(null); whenOpen = true })
                    if (!myTime) {
                        BoxHead("${teamMember.first.uppercase()} MUST FINISH BY (LATEST)")
                        Text("He picks his own deadline up to this date", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
                        val opts = remember {
                            val z = ZoneId.systemDefault()
                            generateSequence(java.time.LocalDate.now(z)) { it.plusDays(1) }.take(10)
                                .mapNotNull { d -> TeamRules.dutyEnd(ctx, d) }.filter { it > System.currentTimeMillis() + 3_600_000L }.take(3).toList()
                        }
                        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            opts.forEach { ms -> TwoLineChip(slotDay(ms), Fmt.timeOnly(ms), deadline == ms) { deadline = ms; whenOpen = false } }
                            repeat(3 - opts.size) { Spacer(Modifier.weight(1f)) }
                            PickChip(Modifier.weight(1f), compact = true) { pickLatest = true }
                        }
                        Text("No Latest: he picks any date", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                    } else {
                        SetTimeBox(enabled = true, heading = "SET TIME · pick one" + (due?.let { " · now 🕒 ${Fmt.dueLabel(it)}" } ?: "")) {
                            if (hisFree.isNotEmpty()) {
                                BoxHead("${teamMember.first.uppercase()}'S FREE SLOTS")
                                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    hisFree.forEach { ms ->
                                        val on = due == ms
                                        Column(
                                            Modifier.weight(1f).chipHeight().clip(RoundedCornerShape(12.dp))
                                                .background(if (on) FitGreen else FitGreenBg).border(1.5.dp, FitGreen, RoundedCornerShape(12.dp))
                                                .clickable { setDue(ms) },
                                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                                        ) {
                                            Text(slotDay(ms), fontSize = 9.5.sp, lineHeight = 1.15.em, color = if (on) Color.White else FitGreenInk.copy(alpha = 0.75f), maxLines = 1)
                                            Text(Fmt.timeOnly(ms), fontSize = 12.sp, lineHeight = 1.15.em, fontWeight = FontWeight.Bold, color = if (on) Color.White else FitGreenInk, maxLines = 1)
                                        }
                                    }
                                    repeat(4 - hisFree.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                            ShortTimeRow(selected = due, onPick = { setDue(it) }, dialogTitle = "Pick the time", pickLabel = "📅 Pick", plusRow = true, compact = true, showSelected = false)
                        }
                    }
                }
                due != null && !whenOpen -> {
                    PickedBar(onOpen = { whenOpen = true }, onClear = { setDue(null); text.parked = true; whenOpen = true }) {
                        PickedText("📞 Call ${Fmt.dueLabel(due!!)}")
                    }
                    if (givenAny != null) headsUp()
                }
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Call, contentDescription = null, tint = if (LocalDarkTheme.current) CallBlue else Color(0xFF3D5AFE), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Call reminder", fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
                            Text("Rings you at this time", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    SetTimeBox(enabled = true, heading = "SET TIME · pick one" + (due?.let { " · now 🕒 ${Fmt.dueLabel(it)}" } ?: "")) {
                        ShortTimeRow(selected = due, onPick = { setDue(it) }, dialogTitle = "Pick call time", pickLabel = "📅 Pick", plusRow = true, compact = true, showSelected = false)
                    }
                    if (givenAny != null) headsUp()
                }
            }
        }
        if (!whenDone && hasPerson && teamMember == null) Text("🕘 No date: it waits in the No date list", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))

        // Text him (green): only when the office allows texts, and never for a team member (the app delivers it).
        if (hasPerson && teamMember == null && WebRules.smsOn(ctx)) Box(Modifier.padding(top = 8.dp)) { TextGreenTheme {
            FeatureCard(
                tint = TextCardBg,
                icon = { Icon(Icons.Rounded.Sms, contentDescription = null, tint = if (LocalDarkTheme.current) TextGreen else Color(0xFF0E9F87)) },
                title = first?.let { "Text $it" } ?: "Send texts",
                subtitle = "Reminder texts from your SIM",
                checked = textEff,
                enabled = true,
                compact = true,
                onChange = { on ->
                    textOn = on
                    if (on && text.times.isEmpty()) {
                        val nowMs = System.currentTimeMillis()
                        val t = if (due != null) FollowUps.firstTextTime(due!!, nowMs) else FollowUps.firstTextTimeNoCall(nowMs)
                        t?.let { text.times = listOf(it) }
                    }
                },
            ) {
                TextPlanSection(
                    text, task, if (text.parked) null else due ?: text.times.minOrNull(),
                    latest = due,
                    folded = true,
                    compact = true,
                    firstName = first,
                    extra = {
                        SwitchWithHelp(
                            label = "Autopilot",
                            checked = autopilot,
                            onCheckedChange = { if (text.tracked) autopilot = it },
                            onHelp = { showAutoHelp = true }
                        )
                        Text(
                            if (autopilot) "${Names.possessive(name, "Their").replaceFirstChar { it.uppercase() }} task number reply cancels my call reminder"
                            else "Off: my call still rings after ${Names.possessive(name, "the")} reply",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                )
            }
        } }

        SectionHead("MARK")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MarkChip("⭐ Pin", starred, Marks.pin.first, Marks.pin.second, Marks.pin.third) { starred = !starred }
            MarkChip("🔴 Urgent", urgent, Marks.urgent.first, Marks.urgent.second, Marks.urgent.third) { urgent = !urgent }
            // 📷 Photo needed: only when a team member is picked (hidden otherwise).
            if (teamMember != null) MarkChip("📷 Photo needed", photoProof, Marks.photo.first, Marks.photo.second, Marks.photo.third) { photoProof = !photoProof }
        }
        if (!problem.isNullOrBlank()) {
            Text(problem, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        }
    }

    if (pickLatest) {
        DateTimePickerFlow(
            initialMs = deadline.takeIf { it > 0L } ?: TeamUi.endOfDayOf(System.currentTimeMillis() + 2 * 24 * 3_600_000L).minus(6 * 3_600_000L - 1),
            onPicked = { deadline = it; pickLatest = false; whenOpen = false },
            onDismiss = { pickLatest = false },
        )
    }
    if (upBlocked && passTask != null) UpChainDialog(passTask, onClose = { upBlocked = false }) { tag ->
        upBlocked = false
        TeamUi.startTag.value = tag
        TeamUi.openTimeline(passTask.id)
        onDismiss()
    }
    sameAsk?.let { same ->
        SameTaskDialog(
            same,
            onCancel = { sameAsk = null },
            onSaveNew = { sameAsk = null; save(null) },
            onUpdate = { sameAsk = null; save(same) },
        )
    }
    if (showAutoHelp) {
        AlertDialog(
            onDismissRequest = { showAutoHelp = false },
            title = { Text("Autopilot") },
            text = {
                Text(
                    "On: when ${Names.first(name) ?: "the person"} texts back the task number, your call reminder is cancelled and the " +
                        "task waits in To review.\n\nOff: the reply still moves the texts to To review, but your call " +
                        "reminder rings anyway so you can confirm by phone.\n\nNeeds Tracking number on, and " +
                        "Settings › Text messages › Stop on a task number reply."
                )
            },
            confirmButton = { TextButton(onClick = { showAutoHelp = false }) { Text("OK") } }
        )
    }
}

/**
 * "Already in To schedule / Follow-ups": a new follow-up has the same person and task as an open one.
 * Update it puts the new time and settings on that one; Save as new keeps both.
 */
@Composable
fun SameTaskDialog(same: FollowUps.Same, onCancel: () -> Unit, onSaveNew: () -> Unit, onUpdate: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val waiting = same.sched != null
    val who = Names.first(same.name) ?: same.name.ifBlank { "This person" }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (waiting) "Already in No date" else "Already in Follow-ups") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (waiting) "$who already has this task with no date:" else "$who already has this task with a time:")
                Surface(shape = RoundedCornerShape(14.dp), color = cs.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(same.task, fontWeight = FontWeight.Bold, color = cs.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            // The same chips as the cards.
                            TaskChip(if (waiting) "📞 No date" else "📞 ${Fmt.dueLabel(same.due)}", if (waiting) CHIP_ORANGE else CHIP_PLAIN)
                            TaskChip("👤 $who", CHIP_PLAIN)
                        }
                        if (same.savedAt > 0L) Text("Saved ${Fmt.dueLabel(same.savedAt)}", fontSize = 12.sp, color = cs.onSurfaceVariant)
                    }
                }
                Text("Update it puts your new time and settings on that one. No second copy.")
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCancel) { Text("Cancel") }
                TextButton(onClick = onSaveNew) { Text("Save as new") }
                androidx.compose.material3.Button(onClick = onUpdate) { Text("Update it", fontWeight = FontWeight.Bold) }
            }
        },
    )
}

private val CallCardBg = Color(0xFF3D5AFE).copy(alpha = 0.16f)
private val TextCardBg = Color(0xFF14B88A).copy(alpha = 0.16f)

/** A new follow-up's call time to start with: the second quick time, else in an hour. */
fun defaultCallTime(ctx: android.content.Context, now: Long): Long =
    QuickTimes.options(ctx).getOrNull(1)?.whenMs ?: (now + 3_600_000L)

/** A switch card that shows its own settings below the switch while it is on (the call and text cards). */
@Composable
internal fun FeatureCard(
    tint: Color,
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
    /** One-line header (no subtitle while on), smaller gaps: the packed add window. */
    compact: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (checked) tint else cs.surfaceVariant,
        modifier = Modifier.fillMaxWidth().animateContentSize()
    ) {
        Column {
            Row(
                Modifier.padding(horizontal = if (compact) 10.dp else 12.dp, vertical = if (compact) 2.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                icon()
                Spacer(Modifier.width(if (compact) 10.dp else 12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Bold)
                    if (!compact || !checked || !enabled) {
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
                Switch(
                    checked = checked,
                    onCheckedChange = onChange,
                    enabled = enabled,
                    modifier = if (compact) Modifier.scale(0.8f) else Modifier
                )
            }
            if (checked) {
                if (!compact) HorizontalDivider(color = cs.onSurface.copy(alpha = 0.08f))
                Column(
                    Modifier.padding(start = 10.dp, end = 10.dp, top = if (compact) 0.dp else 10.dp, bottom = if (compact) 8.dp else 12.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
                    content = content
                )
            }
        }
    }
}

/** A soft tinted card holding the call or the text part of the editor. */
@Composable
internal fun PartCard(tint: Color, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = tint, modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

/** The plain summary above Save: "📞 Call reminder Today, 4:00 pm" / "💬 5 texts from Today, 9:00 am (15 min apart)". */
@Composable
internal fun FollowUpSummary(callOn: Boolean, due: Long?, textOn: Boolean, plan: FollowUps.TextPlan?, compact: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val lines = buildList {
        if (callOn && due != null) add("📞 " to ("Call reminder" to Fmt.dueLabel(due)))
        if (textOn && plan != null && plan.times.isNotEmpty()) {
            val n = plan.expanded().size
            val gap = plan.burst?.takeIf { it.count > 1 }?.let { " (${it.gapMin} min apart)" }.orEmpty()
            val rep = if (plan.repeat != null) " · repeats" else ""
            add("💬 " to ("$n ${if (n == 1) "text" else "texts"}" to "from ${Fmt.dueLabel(plan.sorted.first())}$gap$rep"))
        }
    }
    val textStyle = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium
    Surface(shape = RoundedCornerShape(14.dp), color = if (compact) Color.Transparent else cs.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = if (compact) 0.dp else 12.dp, vertical = if (compact) 0.dp else 8.dp)) {
            if (lines.isEmpty()) {
                Text("🕘 No date: it waits in the No date list", style = textStyle)
            }
            lines.forEach { (emoji, rest) ->
                Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        append(emoji)
                        pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold))
                        append(rest.first)
                        pop()
                        append(" ")
                        append(rest.second)
                    },
                    style = textStyle
                )
            }
        }
    }
}

/**
 * 10 Dec (PHONE6) "Can't send it back up": the task came from [t]'s giver; Stuck or @mention on its Timeline instead.
 * [onGo] gets the tag to start the Timeline's message bar with: Stuck, or "@" to pick who to mention.
 */
@Composable
private fun UpChainDialog(t: TeamTask, onClose: () -> Unit, onGo: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Can’t send it back up") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("This task came to you from ${t.fromFirst}. A task goes down the chain, never back up.\n\nIf you can’t do it, tell him on the task’s Timeline:")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onGo(Team.STUCK) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Tones.red.bg, contentColor = Tones.red.fg)) { Text("⚠ Stuck", maxLines = 1) }
                    Button(onClick = { onGo("@") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Tones.blue.bg, contentColor = Tones.blue.fg)) { Text("@ Mention", maxLines = 1) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("OK") } },
    )
}

package com.callbackreminder.app

import androidx.compose.foundation.relocation.bringIntoViewRequester
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId
import java.time.Instant

internal val NoTimeBg: Color @Composable get() = Tones.amber.bg
internal val NoTimeFg: Color @Composable get() = Tones.amber.fg

/**
 * The list tabs under "Tasks": All, Plot files, Material, Meetings (each only while it has tasks), 📥 From team (in a team; a blue dot counts the new ones),
 * 🤝 Helping, your lists, ＋ New list. Tasks in no list show only in All. [selected] -1 is All, -2 From team.
 */
@Composable
internal fun ListTabs(tabs: List<UTab>, selected: Int, onSelect: (Int) -> Unit, pos: () -> Float, onNewList: () -> Unit) {
    UnderlineTabs(tabs, selected, onSelect, pos) {
        // Built like a tab (not a TextButton, whose taller touch size pushed this row 4 dp lower than Follow-ups).
        Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onNewList).padding(start = 9.dp, end = 9.dp, top = 4.dp)) {
            Text("＋ New list", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, fontSize = TAB_TEXT, maxLines = 1)
            Spacer(Modifier.height(11.dp))
        }
    }
}

/** The list tabs in their order (the same order swiping follows). */
internal fun listTabs(
    lists: List<TaskList>, assigned: Boolean, assignedNew: Int, helping: Boolean, helpingNew: Int, plotCount: Int, matCount: Int, meetCount: Int,
): List<UTab> = buildList {
    add(UTab(ALL_LISTS.toString(), "All"))
    if (plotCount > 0) add(UTab(PLOT_LIST.toString(), "Plot files", plotCount))
    if (matCount > 0) add(UTab(MATERIAL_LIST.toString(), "Material", matCount))
    if (meetCount > 0) add(UTab(MEETING_LIST.toString(), "Meetings", meetCount))
    if (assigned) add(UTab(ASSIGNED_LIST.toString(), "From team", assignedNew))
    if (helping) add(UTab(HELPING_LIST.toString(), "🤝 Helping", helpingNew))
    lists.filter { it.id != MyTaskStore.UNSORTED }.forEach { l -> add(UTab(l.id.toString(), l.name)) }
}

const val ALL_LISTS = -1L
const val ASSIGNED_LIST = -2L
const val HELPING_LIST = -3L
const val PLOT_LIST = -4L
const val MATERIAL_LIST = -5L
const val MEETING_LIST = -6L

/** 27 Dec The My tasks tab a team task belongs to: Plot files, Material and Meetings have their own; the rest was given by a person. */
internal fun teamListOf(t: TeamTask): Long = when {
    t.plot -> PLOT_LIST
    t.mat != null -> MATERIAL_LIST
    t.meeting -> MEETING_LIST
    else -> ASSIGNED_LIST
}

/** N16 One text size for every tab row and filter chip row (My tasks lists, Follow-ups people). */
internal val TAB_TEXT = 13.sp

/** One underlined tab with an optional count [badge] (N18: the same dark badge on every tab row). */
/** [team]: a team member (6 Dec: green count, and a thin line after the last one). */
data class UTab(val key: String, val label: String, val badge: Int = 0, val team: Boolean = false)

/**
 * 29 Nov (N16, N17, N18) The one underlined tab row (My tasks lists, Follow-ups people): small text like the chip rows,
 * the picked tab always scrolled into view, [trailing] after the last tab. The same height on every screen, and the
 * line under the picked tab slides with the page while you swipe ([pos]: the page, with its part-way fraction).
 */
@Composable
internal fun UnderlineTabs(
    tabs: List<UTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    pos: (() -> Float)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    // 6 Dec a thin line between the team and everyone else: it is a row item of its own, so tab i sits at row item at(i).
    val split = tabs.indices.firstOrNull { it > 0 && tabs[it - 1].team && !tabs[it].team } ?: -1
    fun at(i: Int) = if (split in 1..i) i + 1 else i
    LaunchedEffect(selected, tabs.size) { if (selected in tabs.indices) state.animateScrollToItem(maxOf(0, at(selected) - 1)) }
    val line = MaterialTheme.colorScheme.primary
    // 5 Dec (like the mockup) the line sits close under the words, and a thin divider runs under the whole row.
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth()) {
            androidx.compose.foundation.lazy.LazyRow(
                state = state,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                val cut = if (split > 0) split else tabs.size
                items(cut, key = { tabs[it].key }) { i -> ListTab(tabs[i], i == selected) { onSelect(i) } }
                if (split > 0) {
                    item(key = "split") {
                        Box(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 13.dp).size(1.dp, 16.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    }
                    items(tabs.size - cut, key = { tabs[cut + it].key }) { j -> val i = cut + j; ListTab(tabs[i], i == selected) { onSelect(i) } }
                }
                if (trailing != null) item(key = "trailing") { trailing() }
            }
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 3.dp)
                    .offset {
                        val p = (pos?.invoke() ?: selected.toFloat()).coerceIn(0f, maxOf(0, tabs.size - 1).toFloat())
                        val seen = state.layoutInfo.visibleItemsInfo
                        fun mid(i: Int) = seen.firstOrNull { it.index == at(i) }?.let { it.offset + it.size / 2f }
                        val lo = kotlin.math.floor(p).toInt()
                        val a = mid(lo)
                        val b = mid(lo + 1)
                        val x = when {
                            a != null && b != null -> a + (b - a) * (p - lo)
                            a != null -> a
                            else -> -10_000f
                        }
                        IntOffset((x - 14.dp.toPx()).roundToInt(), 0)
                    }
                    .size(28.dp, 3.dp)
                    .background(line, RoundedCornerShape(2.dp))
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }
}

@Composable
private fun ListTab(t: UTab, on: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(start = 9.dp, end = 9.dp, top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                t.label,
                color = if (on) cs.primary else cs.onSurfaceVariant,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                fontSize = TAB_TEXT,
                maxLines = 1
            )
            if (t.badge > 0) {
                Spacer(Modifier.width(4.dp))
                val tone = if (t.team) Tones.green else Tones.blue
                Surface(color = tone.fg, shape = RoundedCornerShape(50)) {
                    Text("${t.badge}", color = tone.bg, fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(horizontal = 6.dp))
                }
            }
        }
        // Room for the sliding line (drawn by the row, 5 dp under the words).
        Spacer(Modifier.height(11.dp))
    }
}

/** A small rounded chip on a task row. */
@Composable
internal fun TaskChip(text: String, tone: Int, icon: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    val red = chipColors(ChipTone.RED)
    val orange = chipColors(ChipTone.ORANGE)
    // The same chip as every other: red late, orange no time, outlined for the person and a plain time.
    val (bg, fg, border) = when (tone) {
        CHIP_RED -> Triple(red.first, red.second, BorderStroke(1.dp, red.first))
        CHIP_ORANGE -> Triple(orange.first, orange.second, BorderStroke(1.dp, orange.first))
        else -> Triple(Color.Transparent, cs.onSurface, BorderStroke(1.dp, cs.outlineVariant))
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        contentColor = fg,
        border = border,
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            icon?.invoke()
            // On a narrow screen a long time goes on two lines ("Yesterday,\n7:22 PM") rather than being cut.
            FitText(text, 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, lineHeight = CHIP_LINE)
        }
    }
}

const val CHIP_PLAIN = 0
const val CHIP_RED = 1
const val CHIP_ORANGE = 2

/**
 * One task as THE card: tick, bold task, note, the list's name (All tab), the time box (red when overdue) or an
 * orange "No time yet", the person box, 📞 and WA when it has a person, and ★. No ⋮: tapping opens it in place
 * with 🕘 New time and Edit / Remove time / Move to Follow-ups / Delete. [handle] shows ⠿ for "My order".
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun MyTaskCard(
    t: MyTask,
    now: Long,
    listName: String?,
    highlighted: Boolean = false,
    handle: Modifier? = null,
    /** Just ticked: shown done (filled circle, struck through) while it plays out, before it leaves. */
    finishing: Boolean = false,
    /** Set when the card draws its own block (To schedule, Overdue); left null inside a [TaskGroup]. */
    pos: RowPos? = null,
    expanded: Boolean,
    onToggle: () -> Unit,
    onTick: () -> Unit,
    onStar: () -> Unit,
    onEdit: () -> Unit,
    onNewTime: () -> Unit,
    onRemoveTime: (() -> Unit)? = null,
    onMoveToFollowUps: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val overdue = !t.done && t.timed && t.dueAt <= now
    // A task from your manager (↘ chip, his deadline, Pick your date) and the 🔒 Private mark.
    val teamTasks by TeamRepo.tasks.collectAsState()
    val teamV by TeamSync.version.collectAsState()
    val inTeam = TeamRepo.activeNow
    val teamTask = remember(t.id, teamTasks, teamV) { if (inTeam) TeamUi.taskOfMyTask(ctx, t.id, teamTasks) else null }
    val isPriv = remember(t.id, teamV) { inTeam && TeamLinks.isPrivate(ctx, t.id) }
    val teamBanner = remember(teamTask, teamV) { teamTask?.let { TeamUi.banner(ctx, it, TeamRepo.uid) } }
    // 13 Dec (PHONE21) Back from this task's Timeline: the card lights up for 1 s, so the eye finds it.
    val backFlash = TeamUi.rememberBackFlash(teamTask?.id)
    var history by remember { mutableStateOf(false) }
    // Outlined after "Show in My tasks ›" or search: say it is on screen and bring all of it into view.
    val bring = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val bringTick by MyTasksUi.bring.collectAsState()
    if (highlighted) {
        LaunchedEffect(t.id, bringTick) {
            MyTasksUi.seen.value = t.id
            kotlinx.coroutines.delay(60L)
            runCatching { bring.bringIntoView() }
        }
    }
    if (teamTask?.mat != null) {
        Box(Modifier.bringIntoViewRequester(bring)) {
            MatTaskCard(teamTask, now, t.done || finishing, t.doneAt, highlighted || backFlash, pos, expanded, onToggle, onTick, t.starred, onStar)
        }
        return
    }
    // Plot files: a plot step has its own card (sand tint, checklist, Done · Return · Waiting · Call · WhatsApp).
    if (teamTask?.plot == true) {
        Box(Modifier.bringIntoViewRequester(bring)) {
            PlotTaskCard(t, teamTask, now, listName, highlighted || backFlash, finishing, pos, expanded, onToggle, onTick, onStar)
        }
        return
    }
    Box(Modifier.bringIntoViewRequester(bring)) {
        TaskCard(
            title = t.title,
            done = t.done || finishing,
            onTick = onTick,
            time = when {
                t.done -> "Done " + Fmt.dueLabel(t.doneAt)
                t.timed -> Fmt.dueLabel(t.dueAt)
                else -> null
            },
            late = overdue,
            person = if (t.hasPerson) Names.first(t.personTitle) ?: t.personTitle else null,
            chips = listOfNotNull(Held.label(Held.countMine(ctx, t.id))?.takeIf { !t.done }?.let { RowChip(it, ChipTone.ORANGE) }) +
                (teamTask?.let { TeamUi.receiverChips(it) } ?: emptyList()) +
                // His deadline is set but not his own reminder: it waits in To schedule until he sets one.
                listOfNotNull(RowChip("⏰ Set reminder", ChipTone.ORANGE, onClick = onNewTime)
                    .takeIf { teamTask != null && teamTask.open && teamTask.due > 0L && !t.timed && !t.done }) +
                listOfNotNull(RowChip("🔒", ChipTone.MUTED).takeIf { isPriv && !t.done }) +
                // v0.47 the on-time mark on his own tasks (a given task has it in its team chips above).
                listOfNotNull(OnTime.chip(OnTime.label(t)).takeIf { inTeam && teamTask == null && !isPriv }),
            note = t.note.takeIf { !t.done },
            sub = listName,
            starred = t.starred,
            onStar = if (t.done) null else onStar,
            noTimeChip = teamTask == null,
            banner = teamBanner,
            urgent = (t.urgent && !t.done) || teamTask?.let { it.urgent && it.open } == true,
            onCall = if (t.hasPerson && !t.done) ({ dial(ctx, t.number) }) else null,
            onWhatsApp = if (t.hasPerson && !t.done) ({
                WhatsApp.open(ctx, t.number, WhatsApp.message(ctx, "", t.title, if (t.timed) t.dueAt else 0L, t.name))
            }) else null,
            expanded = expanded,
            onClick = onToggle,
            highlighted = highlighted || backFlash,
            handle = handle,
            pos = pos,
        ) {
            if (teamTask != null) {
                TeamReceiverPanel(
                    teamTask, myTaskId = t.id,
                    onDone = onTick,
                    onReminder = if (t.done) null else onNewTime,
                    onMove = onMoveToFollowUps,
                )
                return@TaskCard
            }
            CardPanel(
                // N16 the person is already on the card (no name · number line); the list only when it is a real one.
                details = listOfNotNull(
                    t.note.takeIf { it.isNotBlank() }?.let { "Note: $it" },
                    MyTaskStore.realListName(t.listId)?.takeIf { listName == null }?.let { "List $it" },
                ),
                onNewTime = if (t.done) null else onNewTime,
                buttonLabel = if (t.timed) "New time" else "Set time",
                // The same order on every card: Timeline · Edit · (Remove time · Move to … · Private) · Delete.
                links = buildList {
                    // ✓ Done, ➜ next part with you: the task's own team Timeline, with every part before.
                    add(RowLink("Timeline", onClick = { TeamNext.teamOfMine(ctx, t.id)?.let { TeamUi.openTimeline(it) } ?: run { history = true } }))
                    add(RowLink("Edit", onClick = onEdit))
                    if (!t.done && t.timed && onRemoveTime != null) add(RowLink("Remove time", onClick = onRemoveTime))
                    if (!t.done && onMoveToFollowUps != null) add(RowLink("Move to Follow-ups", onClick = onMoveToFollowUps))
                    if (inTeam && teamTask == null && !t.done) add(RowLink(if (isPriv) "🔒 Private: on" else "🔒 Private", onClick = {
                        TeamLinks.setPrivate(ctx, t.id, !isPriv)
                    }))
                    if (onDelete != null) add(RowLink("Delete", danger = true, onClick = onDelete))
                }
            )
        }
    }
    if (history) MyTaskHistoryDialog(MyTaskStore.get(t.id) ?: t) { history = false }
}

/** Opens your Messages app on a new text to [number]. */
internal fun textApp(ctx: android.content.Context, number: String) {
    try {
        ctx.startActivity(
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number.trim())))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (e: Exception) {
        Toast.makeText(ctx, "No messages app found", Toast.LENGTH_SHORT).show()
    }
}

/** A white rounded block that holds task rows with thin lines between them. */
@Composable
internal fun TaskGroup(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) { Column { content() } }
}

/**
 * The tasks of one list in "My order": drag ⠿ up or down to move a task. [onDrop] gets the new
 * order, top to bottom.
 */
@Composable
internal fun ReorderableTasks(
    tasks: List<MyTask>,
    enabled: Boolean,
    onDrop: (List<Long>) -> Unit,
    row: @Composable (MyTask, Modifier?) -> Unit,
) {
    var order by remember(tasks) { mutableStateOf(tasks) }
    var dragId by remember { mutableStateOf<Long?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableStateMapOf<Long, Int>() }
    Column {
        order.forEachIndexed { index, t ->
            key(t.id) {
                val dragging = dragId == t.id
                val handle = if (!enabled) null else Modifier.pointerInput(t.id) {
                    detectDragGestures(
                        onDragStart = { dragId = t.id; offset = 0f },
                        onDrag = { change, amount ->
                            change.consume()
                            offset += amount.y
                            val i = order.indexOfFirst { it.id == t.id }
                            if (offset > 0 && i in 0 until order.lastIndex) {
                                val next = heights[order[i + 1].id] ?: 0
                                if (next > 0 && offset > next / 2f) {
                                    order = order.toMutableList().apply { add(i + 1, removeAt(i)) }
                                    offset -= next
                                }
                            } else if (offset < 0 && i > 0) {
                                val prev = heights[order[i - 1].id] ?: 0
                                if (prev > 0 && -offset > prev / 2f) {
                                    order = order.toMutableList().apply { add(i - 1, removeAt(i)) }
                                    offset += prev
                                }
                            }
                        },
                        onDragEnd = {
                            dragId = null
                            offset = 0f
                            onDrop(order.map { it.id })
                        },
                        onDragCancel = {
                            dragId = null
                            offset = 0f
                        },
                    )
                }
                Box(
                    Modifier
                        .onSizeChanged { heights[t.id] = it.height }
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (dragging) offset else 0f
                            shadowElevation = if (dragging) 8f else 0f
                        }
                ) {
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        Column {
                            if (index > 0) HorizontalDivider(Modifier.padding(start = 52.dp))
                            row(t, handle)
                        }
                    }
                }
            }
        }
    }
}

/** A name for a new list, or a new name for one. */
@Composable
internal fun ListNameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    val cancel = rememberDiscardGuard(changed = { name != initial }, onClose = onDismiss)
    LaunchedEffect(Unit) {
        delay(150L)
        runCatching { focus.requestFocus() }
    }
    AlertDialog(
        onDismissRequest = cancel,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(30) },
                singleLine = true,
                placeholder = { Text("e.g. Office, Vendors, Home") },
                trailingIcon = voiceMic(name) { name = it.take(30) },
                modifier = Modifier.fillMaxWidth().focusRequester(focus)
            )
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name.trim()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } }
    )
}

/** Delete a list: move its tasks to Unsorted, or delete them too. */
@Composable
internal fun DeleteListDialog(list: TaskList, count: Int, onDismiss: () -> Unit, onDelete: (deleteTasks: Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete “${list.name}”?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (count == 0) "This list has no tasks."
                    else "This list has $count ${if (count == 1) "task" else "tasks"}. What should happen to them?"
                )
                Button(onClick = { onDelete(false) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (count == 0) "Delete list" else "Keep them (no list, in All)")
                }
                if (count > 0) {
                    OutlinedButton(
                        onClick = { onDelete(true) },
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) { Text("Delete the tasks too") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Reorder lists: ↑ ↓ for each of your lists. */
@Composable
internal fun ReorderListsDialog(lists: List<TaskList>, onDismiss: () -> Unit) {
    var order by remember { mutableStateOf(lists.filter { it.id != MyTaskStore.UNSORTED }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reorder lists") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                order.forEachIndexed { i, l ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(l.name, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        IconButton(enabled = i > 0, onClick = {
                            order = order.toMutableList().apply { add(i - 1, removeAt(i)) }
                        }) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up") }
                        IconButton(enabled = i < order.lastIndex, onClick = {
                            order = order.toMutableList().apply { add(i + 1, removeAt(i)) }
                        }) { Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down") }
                    }
                }
                if (order.isEmpty()) Text("Make a list with ＋ New list first.")
            }
        },
        confirmButton = {
            TextButton(onClick = { MyTaskStore.reorderLists(order.map { it.id }); onDismiss() }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** "Completed (N)" folded at the bottom of a list; tap to open it. */
@Composable
internal fun CompletedHeader(count: Int, open: Boolean, onToggle: () -> Unit) {
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Completed ($count)", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, contentDescription = null)
        }
    }
}

/**
 * 3 Dec (pending-list P2) New My task / Edit task: the same window as New follow-up (TaskWindow.kt). Task, DETAILS
 * (Write, Photo, Voice), PERSON (optional), WHEN (How long first, then SET TIME, then Remind me before; a picked time
 * folds into one bar), and the marks ⭐ Pin · 🔴 Urgent · 🔒 Private. Cancel / Save sit above the keyboard. The edit
 * window has no Delete, Timeline or WA: those live on the card opened in place. [onSwitchKind] (new tasks only) offers a
 * Dossier task instead. [extras] and [onDelete] are kept for the callers, not shown here any more (locked P2-Q9).
 */
@Composable
internal fun MyTaskDialog(
    existing: MyTask?,
    onDismiss: () -> Unit,
    onSwitchKind: (() -> Unit)?,
    personName: String = "",
    personNumber: String = "",
    listId: Long = MyTaskStore.UNSORTED,
    @Suppress("UNUSED_PARAMETER") onDelete: ((MyTask) -> Unit)? = null,
    onSaved: ((before: MyTask?, after: MyTask) -> Unit)? = null,
    onMoveToFollowUps: ((MyTask) -> Unit)? = null,
    /** A new task's time and length to start with (the Calendar's "＋ Add" in a free gap). */
    initialDue: Long = 0L,
    initialLength: Int = 0,
    /** A new task's text to start with (the widget's 🎤). */
    initialTitle: String = "",
    /** A new task's note to start with ("What's left?" of a next part). */
    initialNote: String = "",
    @Suppress("UNUSED_PARAMETER") extras: TaskExtras? = null,
    /** 11 Dec (PHONE12) Photos / voice notes shared from WhatsApp: each new batch joins Details. */
    incoming: List<WindowMedia> = emptyList(),
) {
    val ctx = LocalContext.current
    val savedOutside = LocalSavedOutside.current
    val lists by MyTaskStore.lists.collectAsState()
    val teamTasks by TeamRepo.tasks.collectAsState()
    val teamTask = remember(teamTasks) { existing?.let { TeamUi.taskOfMyTask(ctx, it.id, teamTasks) } }
    val inTeam = TeamRepo.activeNow
    val key = existing?.let { "m:${it.id}" }
    val oldMedia = remember {
        key?.let { k -> TaskNotes.list(ctx, k).filter { it.kind == TaskNotes.PHOTO || it.kind == TaskNotes.VOICE }.map { WindowMedia(it.kind, null, it.durMs, it.at) } }.orEmpty()
    }
    var title by remember { mutableStateOf(existing?.title ?: initialTitle) }
    var note by remember { mutableStateOf(existing?.note ?: initialNote) }
    var writeOpen by remember { mutableStateOf(note.isNotBlank()) }
    var media by remember { mutableStateOf(oldMedia) }
    LaunchedEffect(incoming) { if (incoming.isNotEmpty()) media = media + incoming.filter { it !in media } }
    var due by remember { mutableLongStateOf(existing?.dueAt ?: initialDue) }
    var length by remember { mutableIntStateOf(existing?.durationMin ?: initialLength) }
    var whenOpen by remember { mutableStateOf(due <= 0L) }
    var pickAnother by remember { mutableStateOf(false) }
    // "Keep both" on the clash warning: remembered for that time and length only.
    var keptClash by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    var recent by remember { mutableStateOf(RecentPicks.load(ctx)) }
    val openedAt = remember { System.currentTimeMillis() }
    var list by remember { mutableLongStateOf(existing?.listId ?: listId.takeIf { it >= 0 } ?: MyTaskStore.UNSORTED) }
    var starred by remember { mutableStateOf(existing?.starred ?: false) }
    var urgent by remember { mutableStateOf(existing?.urgent ?: false) }
    val wasPrivate = remember { existing != null && TeamLinks.isPrivate(ctx, existing.id) }
    var priv by remember { mutableStateOf(wasPrivate) }
    var name by remember { mutableStateOf(existing?.name ?: personName) }
    var number by remember { mutableStateOf(existing?.number ?: personNumber) }
    var listMenu by remember { mutableStateOf(false) }
    var newList by remember { mutableStateOf(false) }
    var customLength by remember { mutableStateOf(false) }
    var before by remember { mutableStateOf(existing?.remindBefore ?: emptyList()) }

    fun snap() = listOf(title, note, due, list, starred, urgent, priv, name, number, before, length, media.size)
    val start = remember { snap() }
    val focus = remember { FocusRequester() }
    val noteFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        if (existing == null) {
            delay(250L)
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
    }
    LaunchedEffect(writeOpen) { if (writeOpen && note.isBlank()) { delay(80L); runCatching { noteFocus.requestFocus() } } }

    // A time needs a length, so the Calendar books the real time (older tasks may have a time with none yet).
    val needLength = due > 0L && length <= 0

    fun pickTime(ms: Long) {
        RecentPicks.record(ctx, ms)
        recent = RecentPicks.load(ctx)
        due = ms
        whenOpen = false
    }

    fun save() {
        if (needLength || title.isBlank()) return
        val t = if (existing == null) {
            // v0.51 the window shrinks into "✓ Saved · View · Edit".
            MyTaskStore.add(title, note, due, name, number, listId = list, starred = starred, remindBefore = before, durationMin = length, urgent = urgent)
                .also { SavedChip.showMine(it, savedOutside) }
        } else {
            MyTaskStore.edit(existing.id, title, note, due, name, number, listId = list, starred = starred, remindBefore = before, durationMin = length, urgent = urgent)
            MyTaskStore.get(existing.id) ?: return
        }
        // 🔒 Private first, so its notes, photos and voice never reach the website.
        if (inTeam && teamTask == null && priv != wasPrivate) TeamLinks.setPrivate(ctx, t.id, priv)
        val now = System.currentTimeMillis()
        if (teamTask != null) {
            // A task from your manager: new photos and voice go on its team Timeline.
            media.filter { it.at == 0L && it.data != null }.forEach { m -> TeamRepo.send(teamTask, m.kind, "", data = m.data, durMs = m.durMs) }
        } else {
            val k = "m:${t.id}"
            oldMedia.filter { o -> media.none { it.at == o.at } }.forEach { TaskNotes.remove(ctx, k, it.at) }
            media.filter { it.at == 0L && it.data != null }.forEachIndexed { i, m ->
                TaskNotes.add(ctx, k, TaskNote(now + i, m.kind, durMs = m.durMs, wave = if (m.kind == TaskNotes.VOICE) TeamMedia.waveFor(m.durMs) else ""), m.data)
            }
        }
        onSaved?.invoke(existing, t)
        onDismiss()
    }

    TaskSheet(
        title = if (existing == null) "New My task" else "Edit task",
        changed = { snap() != start },
        onClose = onDismiss,
        saveEnabled = title.isNotBlank() && !needLength,
        onSave = { save() },
        topEnd = {
            Box {
                val named = lists.firstOrNull { it.id == list }?.takeIf { it.id != MyTaskStore.UNSORTED }
                Text(
                    (if (named != null) "✓ " else "") + "📁 " + (named?.name ?: "No list") + " ▾",
                    fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (named != null) PickedInk else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.widthIn(max = 170.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (named != null) PickedBg else MaterialTheme.colorScheme.primaryContainer)
                        .clickable { listMenu = true }.padding(horizontal = 10.dp, vertical = 6.dp),
                )
                DropdownMenu(expanded = listMenu, onDismissRequest = { listMenu = false }) {
                    lists.forEach { l ->
                        DropdownMenuItem(
                            text = { Text(l.name, color = if (l.id == list) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) },
                            trailingIcon = if (l.id == list) ({ Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) }) else null,
                            onClick = { list = l.id; listMenu = false }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("＋ New list", color = MaterialTheme.colorScheme.primary) },
                        onClick = { listMenu = false; newList = true }
                    )
                }
            }
        },
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Task *") },
            placeholder = { Text("What needs doing?") },
            trailingIcon = voiceMic(title) { title = it },
            textStyle = MaterialTheme.typography.titleMedium,
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            shape = RoundedCornerShape(12.dp)
        )
        DetailsSection(note, { note = it }, writeOpen, { writeOpen = it }, media, { media = it }, noteFocus)
        PersonSection(
            name = name, number = number, alwaysOpen = false,
            onPicked = { n, num -> name = n; number = num },
            onClear = { name = ""; number = "" },
        )

        // WHEN: one blue box. HOW LONG first (it books the calendar), then SET TIME, then Remind me before.
        SectionHead("WHEN", done = due > 0L)
        WhenBox {
            if (due > 0L && !whenOpen) {
                PickedBar(onOpen = { whenOpen = true }, onClear = { due = 0L; before = emptyList(); whenOpen = true }) {
                    PickedText("🕒 " + Fmt.dueLabel(due) + if (length > 0) " · " + lengthChip(length) else "")
                }
            } else {
                val choices = remember { MyTaskStore.lengthChoices(ctx) }
                BoxHead(if (length <= 0) "HOW LONG · pick one first" else "HOW LONG", warn = length <= 0, top = 0.dp)
                val isCustom = length > 0 && length !in choices
                BrownChips(choices.map { lengthChip(it) to (it == length) } + ((if (isCustom) "✎ " + lengthChip(length) else "✎") to isCustom)) { i ->
                    if (i < choices.size) length = choices[i] else customLength = true
                }
                SetTimeBox(
                    enabled = length > 0,
                    heading = "SET TIME · pick one" + if (due > 0L) " · now 🕒 ${Fmt.dueLabel(due)}" else if (length <= 0) " · pick How long first" else "",
                    onLocked = { Toast.makeText(ctx, "Pick how long first", Toast.LENGTH_SHORT).show() },
                ) {
                    BoxHead("IN", top = 2.dp)
                    PlusRow(compact = true) { pickTime(it) }
                    Spacer(Modifier.height(4.dp))
                    FreeSlotsRow(length, existing?.id ?: -1L, due.takeIf { it > 0L }, onPick = { pickTime(it) }, compact = true)
                    BoxHead("RECENT")
                    RecentChips(
                        recent, openedAt, due.takeIf { it > 0L }, compact = true,
                        base = existing?.dueAt?.takeIf { it > 0L },
                        busy = PickBusy(length, existing?.id ?: -1L), enabled = length > 0,
                        onMore = { pickAnother = true },
                    ) { pickTime(it) }
                }
                if (needLength) Text("Pick how long to save it with a time", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NeedOrange,
                    modifier = Modifier.padding(top = 4.dp))
            }
            if (due > 0L) {
                // Extra heads-ups before the due time (5 Dec Q6: one editable set, too-long ones hidden).
                BoxHead("REMIND ME BEFORE")
                RemindBeforeChips(due, before) { before = it }
            }
        }
        val clashes = remember(due, length, existing?.id) {
            if (due > 0L && length > 0) CalendarData.clashes(ctx, due, length, existing?.id ?: -1L) else emptyList()
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = clashes.isNotEmpty() && keptClash != (due to length),
            enter = androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(260)) +
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(260)),
            exit = androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(200)) +
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)),
        ) {
            Box(Modifier.padding(top = 6.dp)) {
                ClashWarning(
                    clashes = clashes,
                    onNextFree = { CalendarData.nextFree(ctx, due, length, existing?.id ?: -1L)?.let { due = it } },
                    onPickAnother = { pickAnother = true },
                    onKeepBoth = { keptClash = due to length },
                )
            }
        }

        SectionHead("MARK")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MarkChip("⭐ Pin", starred, Marks.pin.first, Marks.pin.second, Marks.pin.third) { starred = !starred }
            MarkChip("🔴 Urgent", urgent, Marks.urgent.first, Marks.urgent.second, Marks.urgent.third) { urgent = !urgent }
            // 🔒 Private: only in a team, and not on a task from your manager.
            if (inTeam && teamTask == null) MarkChip("🔒 Private", priv, Marks.lock.first, Marks.lock.second, Marks.lock.third) { priv = !priv }
        }
        if (onSwitchKind != null && existing == null) {
            TextButton(onClick = onSwitchKind, contentPadding = PaddingValues(horizontal = 0.dp)) { Text("Repeats on set days? Make it a Dossier task") }
        }
        if (existing != null && onMoveToFollowUps != null) {
            Box(Modifier.padding(top = 8.dp)) {
                ArrowCard(
                    icon = { Icon(Icons.Rounded.Notifications, contentDescription = null, tint = Color(0xFFF0B850)) },
                    title = "Move to Follow-ups",
                    subtitle = "Opens New follow-up filled in",
                    onClick = { onDismiss(); onMoveToFollowUps(existing) },
                )
            }
        }
    }

    if (pickAnother) {
        CompositionLocalProvider(LocalPickBusy provides PickBusy(length, existing?.id ?: -1L) { length = it }) {
            TimePickerDialog(
                title = if (due > 0L) "Pick another time" else "Pick time",
                selected = due.takeIf { it > 0L },
                onPick = { ms -> pickTime(ms); pickAnother = false },
                onDismiss = { pickAnother = false },
            )
        }
    }
    if (customLength) {
        LengthDialog(initial = if (length > 0) length else MyTaskStore.DEFAULT_LENGTH, onDismiss = { customLength = false }) { length = it; customLength = false }
    }
    if (newList) {
        ListNameDialog(title = "New list", initial = "", onDismiss = { newList = false }) { n ->
            list = MyTaskStore.addList(n).id
            newList = false
        }
    }
}

/** Overdue, Today, This week, Later and No time yet, for the All tab. */
internal fun allGroups(all: List<MyTask>, now: Long): List<Pair<String, List<MyTask>>> {
    // 3 Dec (P2-Q2) 🔴 Urgent, then ⭐ pinned ones on top; then day blocks like Follow-ups: Overdue, Today, Tomorrow,
    // then each date. 12 Dec (PHONE18, his order for every list): Overdue, then the dated groups, then No date LAST.
    val pinned = pinFirst(all.filter { !it.done && (it.urgent || it.starred) })
    val tasks = all - pinned.toSet()
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val timed = tasks.filter { it.timed }.sortedBy { it.dueAt }
    val overdue = timed.filter { it.dueAt <= now }
    val days = timed.filter { it.dueAt > now }
        .groupBy { Instant.ofEpochMilli(it.dueAt).atZone(zone).toLocalDate() }
        .toSortedMap()
        .map { (day, list) -> (if (day == today) "Today" else RowFmt.dayTitle(day)) to list }
    return (listOf(PINNED to pinned, "Overdue" to overdue) + days + listOf("No date" to tasks.filter { !it.timed }.sortedBy { it.createdAt }))
        .filter { it.second.isNotEmpty() }
}

/** The heading of the 🔴 Urgent / ⭐ group at the top of My tasks. */
internal const val PINNED = "🔴 Urgent · ⭐ Pinned"

/** 🔴 Urgent first, then ⭐, then by time (no time last). */
internal fun pinFirst(tasks: List<MyTask>): List<MyTask> =
    tasks.sortedWith(compareBy<MyTask>({ !it.urgent }, { !it.starred }, { if (it.timed) it.dueAt else Long.MAX_VALUE }))

/** A list's open tasks in its sort: My order, or By date (untimed ones last). */
internal fun sortedForList(tasks: List<MyTask>, byDate: Boolean): List<MyTask> =
    if (byDate) tasks.filter { it.timed }.sortedBy { it.dueAt } + tasks.filter { !it.timed }.sortedBy { it.createdAt }
    else tasks.sortedWith(compareBy<MyTask>({ !(it.urgent && !it.done) }, { !(it.starred && !it.done) }, { it.position }).thenByDescending { it.createdAt })

/** Like "15m", "1h", "1½h" or "2h 15m" for the How long? chips. */
internal fun lengthChip(m: Int): String = when {
    m < 60 -> "${m}m"
    m % 60 == 0 -> "${m / 60}h"
    m % 60 == 30 && m < 180 -> "${m / 60}½h"
    else -> "${m / 60}h ${m % 60}m"
}

/** The red warning under the time when your own items already book it, with the three ways out. */
@Composable
internal fun ClashWarning(clashes: List<CalBlock>, onNextFree: () -> Unit, onPickAnother: () -> Unit, onKeepBoth: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cs.errorContainer,
        contentColor = cs.onErrorContainer,
        modifier = Modifier.fillMaxWidth().padding(end = 8.dp)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("⚠ Clashes with", fontWeight = FontWeight.Bold)
            clashes.take(3).forEach { b ->
                Text(
                    "• ${b.title} · ${Fmt.timeOnly(b.start)} - ${Fmt.timeOnly(b.end)}" + when (b.kind) {
                        CalBlock.Kind.DOSSIER -> " (Dossier)"
                        CalBlock.Kind.GOOGLE -> " (Google)"
                        else -> ""
                    },
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (clashes.size > 3) Text("and ${clashes.size - 3} more", fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Button(onClick = onNextFree, shape = RoundedCornerShape(10.dp)) { Text("Move to next free") }
                OutlinedButton(onClick = onPickAnother, shape = RoundedCornerShape(10.dp)) { Text("Pick another") }
                TextButton(onClick = onKeepBoth) { Text("Keep both") }
            }
        }
    }
}

/** ✎ on How long?: hours and minutes. */
@Composable
internal fun LengthDialog(initial: Int, onDismiss: () -> Unit, onPicked: (Int) -> Unit) {
    var hours by remember { mutableStateOf((initial / 60).toString()) }
    var mins by remember { mutableStateOf((initial % 60).toString()) }
    val total = (hours.toIntOrNull() ?: 0) * 60 + (mins.toIntOrNull() ?: 0)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("How long?") },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = hours,
                    onValueChange = { v -> hours = v.filter { it.isDigit() }.take(2) },
                    label = { Text("Hours") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = mins,
                    onValueChange = { v -> mins = v.filter { it.isDigit() }.take(3) },
                    label = { Text("Minutes") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
        },
        confirmButton = { TextButton(enabled = total in 5..(24 * 60), onClick = { onPicked(total) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** A small label in front of a row of chips in the packed My task window ("WHEN", "HOW LONG"). */
@Composable
private fun RowLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = modifier.padding(end = 2.dp)
    )
}

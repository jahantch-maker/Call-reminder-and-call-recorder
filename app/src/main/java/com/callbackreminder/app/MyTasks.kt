package com.callbackreminder.app

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * A task of your own (My tasks › Tasks), with an optional person to call or text about it. It sits in
 * one list ([listId] 0 is Unsorted). [dueAt] 0 means no time yet: it waits in To review as "Needs a time".
 */
data class MyTask(
    val id: Long,
    val title: String,
    val note: String,
    val dueAt: Long,
    val name: String = "",
    val number: String = "",
    val createdAt: Long,
    val done: Boolean = false,
    val doneAt: Long = 0L,
    val listId: Long = MyTaskStore.UNSORTED,
    val starred: Boolean = false,
    /** Place in the list's "My order" (smaller first). */
    val position: Long = createdAt,
    /** Extra heads-ups before the due time, in minutes (e.g. 60 and 1440 for 1 hour and 1 day before). */
    val remindBefore: List<Int> = emptyList(),
    /** How long it takes, in minutes (the Calendar books this much time from [dueAt]); 0 = not chosen yet. */
    val durationMin: Int = MyTaskStore.DEFAULT_LENGTH,
    /** What happened to it, oldest first (kept since v0.31; older tasks start empty). */
    val events: List<TaskEvent> = emptyList(),
    /** v0.47 the first time it was given (its promise for the on-time mark) and how often it was pushed later since. */
    val firstDueAt: Long = 0L,
    val moves: Int = 0,
    /** v0.48 the "why" picked for each slip (a move, a Done after the date), oldest first. */
    val reasons: List<LateReason> = emptyList(),
    /** 3 Dec 🔴 Urgent: a red card, first in every list (a team task's urgent comes from its giver). */
    val urgent: Boolean = false,
) {
    val hasPerson: Boolean get() = number.isNotBlank()
    /** The length was chosen (new tasks have none until they get a time). */
    val hasLength: Boolean get() = durationMin > 0

    /** The length the Calendar books: the chosen one, else the old 30 min. */
    val length: Int get() = if (durationMin > 0) durationMin else MyTaskStore.DEFAULT_LENGTH
    val endAt: Long get() = dueAt + length * 60_000L
    val timed: Boolean get() = dueAt > 0L
    val personTitle: String get() = PersonNames.of(number, name).ifBlank { number }
}

/** One line in a My task's History: created, time moved, done, not done. */
data class TaskEvent(val at: Long, val text: String)

/**
 * A repeat task you tick every day it comes up (My tasks › Dossier). It repeats on the chosen
 * weekdays, or once a month on [monthDay]. The time is required.
 */
data class DossierTask(
    val id: Long,
    val title: String,
    val note: String = "",
    /** Due time, as minutes after midnight. */
    val minute: Int,
    /** Weekdays it repeats on: bit 0 = Monday … bit 6 = Sunday. Not used when [monthDay] is set. */
    val days: Int = Dossier.ALL_DAYS,
    val starred: Boolean = false,
    /** 1..31 for "Monthly on the 14th" (the last day in shorter months), or 0 for weekdays. */
    val monthDay: Int = 0,
    /** Minutes before the due time for an extra heads-up notification, or 0 for none. */
    val remindBefore: Int = 0,
    /** The first day it counts. Days before it are never Missed. */
    val startDate: String,
    val createdAt: Long,
    /** When the time block ends, as minutes after midnight ([minute] is its start). */
    val endMinute: Int = minOf(minute + 30, 24 * 60),
    /** Weekday repeats: 1 = every week, 2 = every other week, and so on (counted from [startDate]). */
    val everyWeeks: Int = 1,
    /** Also comes up on the weekly off day (when that day is one of its repeat days). */
    val onOffDay: Boolean = false,
    /** 📋 Ticked at the end of the evening review: today's numbers are saved with the tick ([DayClose]). */
    val afterReview: Boolean = false,
    /** 30 Nov (website calendar): a day in the week "every N weeks" counts from (blank = [startDate]). */
    val weekOf: String = "",
    /** Single days taken off on the website ("Delete only this day"), as yyyy-MM-dd. */
    val skip: Set<String> = emptySet(),
    /** The last day it comes up ("Delete this day and all after it"), yyyy-MM-dd; blank = no end. */
    val until: String = "",
) {
    val start: LocalDate get() = runCatching { LocalDate.parse(startDate) }.getOrElse { LocalDate.now() }

    /** Length of the time block in minutes (at least 5; an end before the start runs to midnight). */
    val lengthMin: Int get() = (if (endMinute > minute) endMinute - minute else 24 * 60 - minute).coerceAtLeast(5)

    fun isOn(date: LocalDate): Boolean {
        // Weekly off day and (30 Nov) company holidays: the task doesn't come up, so it is never Missed (unless it's set to).
        if (offFor(date)) return false
        return planned(date) || movedFrom(date) != null
    }

    private fun offFor(date: LocalDate) = !onOffDay && (OffDays.isOff(date) || DossierStore.isHoliday(date))

    /**
     * 13 Dec (PHONE29) Monthly and every 2/3/4 weeks: a day on the off day or a holiday moves to the next working day
     * ("moved from Fri 1 Jan"); daily and weekly still skip it. The day it moved from, or null. Same as web RB.dosOn.
     */
    fun movedFrom(date: LocalDate): LocalDate? {
        if (monthDay <= 0 && everyWeeks <= 1) return null
        var d = date.minusDays(1)
        repeat(14) {
            if (!offFor(d)) return null
            if (planned(d)) return d
            d = d.minusDays(1)
        }
        return null
    }

    /** The plan alone, before off days and holidays. */
    private fun planned(date: LocalDate): Boolean {
        if (date.isBefore(start)) return false
        val iso = date.toString()
        if (until.isNotBlank() && iso > until) return false
        if (iso in skip) return false
        return if (monthDay > 0) {
            date.dayOfMonth == minOf(monthDay, YearMonth.from(date).lengthOfMonth())
        } else {
            if (days and (1 shl (date.dayOfWeek.value - 1)) == 0) return false
            if (everyWeeks <= 1) return true
            // Weeks run Saturday to Friday, as on the website's calendar.
            val sat = { d: LocalDate -> d.minusDays(((d.dayOfWeek.value + 1) % 7).toLong()) }
            val from = runCatching { LocalDate.parse(weekOf) }.getOrNull() ?: start
            val weeks = java.time.temporal.ChronoUnit.WEEKS.between(sat(from), sat(date))
            Math.floorMod(weeks, everyWeeks.toLong()) == 0L
        }
    }

    /**
     * 29 Nov Added after its time on its first day: it shows that day and can be ticked until 3:00 AM,
     * but left unticked it is never Missed (not counted at all).
     */
    fun lateFirst(date: LocalDate): Boolean = date == start && createdAt > dueAt(date)

    /** Like "9:00 AM - 10:30 AM". */
    val rangeLabel: String get() = Dossier.timeLabel(minute) + " - " + Dossier.timeLabel(endMinute % (24 * 60))

    fun dueAt(date: LocalDate): Long =
        date.atTime(minute / 60, minute % 60).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    val timeLabel: String get() = Dossier.timeLabel(minute)

    /** Like "Daily, Mon-Sat", "Weekly, every Tuesday" or "Monthly on the 14th". */
    val frequency: String get() = Dossier.frequency(days, monthDay).let {
        if (monthDay == 0 && everyWeeks > 1) "$it, every $everyWeeks weeks" else it
    }
}

/** One task on one day: ticked (with the time), or a reason why not. */
data class DossierRecord(
    val taskId: Long,
    val date: String,
    val doneAt: Long = 0L,
    val reason: String = "",
) {
    val done: Boolean get() = doneAt > 0L
}

/** One day in a dossier task's History. */
data class DossierDay(val date: LocalDate, val status: Status, val doneAt: Long, val reason: String) {
    enum class Status { DONE, MISSED, OPEN }
}

/** The dossier's day rules: a day can be ticked until 3:00 AM the next morning, then it locks. */
object Dossier {
    const val ALL_DAYS = 0b1111111
    const val LOCK_HOUR = 3
    val REMIND_CHOICES = listOf(5, 15, 30, 60)

    private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    private val dayNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    private val shortNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    fun timeLabel(minute: Int): String = LocalTime.of(minute / 60, minute % 60).format(timeFmt)

    /** The day you are ticking now. Between midnight and 3:00 AM that is still yesterday. */
    fun openDay(now: Long = System.currentTimeMillis()): LocalDate =
        Instant.ofEpochMilli(now - LOCK_HOUR * 3_600_000L).atZone(ZoneId.systemDefault()).toLocalDate()

    /** When [date] locks into History: 3:00 AM the next morning. */
    fun lockAt(date: LocalDate): Long =
        date.plusDays(1).atTime(LOCK_HOUR, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun isLocked(date: LocalDate, now: Long = System.currentTimeMillis()) = now >= lockAt(date)

    fun ordinal(n: Int): String {
        val suffix = if (n % 100 in 11..13) "th" else when (n % 10) {
            1 -> "st"
            2 -> "nd"
            3 -> "rd"
            else -> "th"
        }
        return "$n$suffix"
    }

    fun frequency(days: Int, monthDay: Int): String {
        if (monthDay > 0) return "Monthly on the ${ordinal(monthDay)}"
        val on = (0..6).filter { days and (1 shl it) != 0 }
        return when {
            on.size == 7 -> "Daily"
            on == (0..5).toList() -> "Daily, Mon-Sat"
            on == (0..4).toList() -> "Daily, Mon-Fri"
            on.size == 1 -> "Weekly, every ${dayNames[on[0]]}"
            on.isEmpty() -> "No days picked"
            else -> on.joinToString(", ") { shortNames[it] }
        }
    }

    fun dayOfWeekBit(d: DayOfWeek) = 1 shl (d.value - 1)
}

/** One-time My tasks, kept on the phone like the other lists. */
object MyTaskStore {
    private lateinit var appCtx: Context
    private val _items = MutableStateFlow<List<MyTask>>(emptyList())
    val items: StateFlow<List<MyTask>> = _items.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (::appCtx.isInitialized) return
        appCtx = context.applicationContext
        _items.value = load()
        PersonNames.refresh()
        _lists.value = loadLists()
    }

    private fun prefs() = appCtx.getSharedPreferences("my_tasks", Context.MODE_PRIVATE)

    private val rows = Rows<MyTask>("my_tasks", { it.id }, ::toJson, ::fromJson, archivable = { t -> t.doneAt.takeIf { t.done } })

    private fun load(): List<MyTask> = rows.load(appCtx, prefs())

    /** Finished items older than [Db.ARCHIVE_DAYS] days, kept for search. */
    fun archived(): List<MyTask> = rows.archived(appCtx)

    private fun fromJson(o: JSONObject): MyTask = run {
        MyTask(
            id = o.getLong("id"),
            title = o.optString("title"),
            note = o.optString("note"),
            dueAt = o.optLong("dueAt"),
            name = o.optString("name"),
            number = o.optString("number"),
            createdAt = o.optLong("createdAt"),
            done = o.optBoolean("done"),
            doneAt = o.optLong("doneAt"),
            listId = o.optLong("listId", UNSORTED),
            starred = o.optBoolean("starred"),
            urgent = o.optBoolean("urgent"),
            position = o.optLong("position", o.optLong("createdAt")),
            remindBefore = o.optJSONArray("remindBefore")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: emptyList(),
            durationMin = o.optInt("durationMin", DEFAULT_LENGTH),
            events = o.optJSONArray("events")?.let { a ->
                (0 until a.length()).map { a.getJSONObject(it).let { e -> TaskEvent(e.optLong("a"), e.optString("t")) } }
            } ?: emptyList(),
            firstDueAt = o.optLong("firstDueAt"),
            moves = o.optInt("moves"),
            reasons = o.optJSONArray("reasons")?.let { a ->
                (0 until a.length()).map { a.getJSONObject(it).let { e ->
                    LateReason(e.optLong("a"), e.optString("r"), e.optString("k"), e.optBoolean("o"), e.optString("n"))
                } }
            } ?: emptyList(),
        )
    }

    private fun save(list: List<MyTask>) {
        val before = _items.value.associateBy { it.id }
        val after = promises(_items.value, list)
        saveRows(after)
        // v0.48 a push to a later time asks why (team on, not 🔒 Private).
        if (TeamRepo.activeNow) after.forEach { t ->
            val o = before[t.id] ?: return@forEach
            if (!t.done && t.moves > o.moves) ReasonAsk.askMyTask(appCtx, t, ReasonAsk.MOVE)
        }
    }

    /** v0.48 the "why" for a slip, kept on the task (and shared with the owner when it isn't 🔒 Private). */
    @Synchronized
    fun addReason(id: Long, r: LateReason) {
        val old = get(id) ?: return
        val line = "Why: ${r.reason}" + (if (r.note.isNotBlank()) " · ${r.note}" else "") + if (r.outside) " (outside)" else ""
        saveRows(_items.value.map { if (it.id == id) old.copy(reasons = old.reasons + r, events = old.events + TaskEvent(r.at, line)) else it })
    }

    /**
     * The on-time mark's memory: a task keeps the first time it was given, and every push to a later time counts as a
     * move (pulling it earlier takes one back, so an Undo leaves no trace). A time put back after Remove time counts
     * against the first one.
     */
    private fun promises(before: List<MyTask>, after: List<MyTask>): List<MyTask> {
        val old = before.associateBy { it.id }
        return after.map { t ->
            val o = old[t.id]
            when {
                o == null -> if (t.firstDueAt == 0L && t.dueAt > 0L) t.copy(firstDueAt = t.dueAt) else t
                t.dueAt == o.dueAt || t.dueAt <= 0L || t.done -> t.copy(firstDueAt = maxOf(t.firstDueAt, o.firstDueAt), moves = maxOf(t.moves, o.moves))
                else -> {
                    val first = o.firstDueAt.takeIf { it > 0L } ?: o.dueAt.takeIf { it > 0L } ?: t.dueAt
                    val from = o.dueAt.takeIf { it > 0L } ?: first
                    val moves = when {
                        t.dueAt > from -> o.moves + 1
                        t.dueAt < from && o.dueAt > 0L -> maxOf(0, o.moves - 1)
                        else -> o.moves
                    }
                    t.copy(firstDueAt = first, moves = moves)
                }
            }
        }
    }

    private fun saveRows(list: List<MyTask>) {
        rows.save(appCtx, list)
        _items.value = list
        PersonNames.refresh()
        OwnShare.changed(appCtx)
    }

    private fun toJson(t: MyTask): JSONObject {
        return JSONObject()
            .put("id", t.id)
            .put("title", t.title)
            .put("note", t.note)
            .put("dueAt", t.dueAt)
            .put("name", t.name)
            .put("number", t.number)
            .put("createdAt", t.createdAt)
            .put("done", t.done)
            .put("doneAt", t.doneAt)
            .put("listId", t.listId)
            .put("starred", t.starred)
            .put("urgent", t.urgent)
            .put("position", t.position)
            .put("remindBefore", JSONArray().apply { t.remindBefore.forEach { put(it) } })
            .put("durationMin", t.durationMin)
            .put("events", JSONArray().apply { t.events.forEach { put(JSONObject().put("a", it.at).put("t", it.text)) } })
            .put("firstDueAt", t.firstDueAt)
            .put("moves", t.moves)
            .put("reasons", JSONArray().apply {
                t.reasons.forEach { put(JSONObject().put("a", it.at).put("r", it.reason).put("k", it.kind).put("o", it.outside).put("n", it.note)) }
            })
    }

    // ---- Lists ----

    const val UNSORTED = 0L

    /** A new task's length when you don't pick one (the Calendar's "How long?"). */
    const val DEFAULT_LENGTH = 30

    /** The HOW LONG chips when you haven't set your own (Settings › Time picker). */
    val DEFAULT_LENGTH_CHOICES = listOf(15, 30, 60, 90, 120, 180)
    const val MAX_LENGTH_CHOICES = 8
    private const val LENGTH_CHOICES_KEY = "length_chips"

    /** Your HOW LONG chips, shortest first. */
    fun lengthChoices(c: Context): List<Int> =
        AppSettings.getString(c, LENGTH_CHOICES_KEY).split(",").mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 5..(24 * 60) }.distinct().sorted().take(MAX_LENGTH_CHOICES)
            .ifEmpty { DEFAULT_LENGTH_CHOICES }

    fun setLengthChoices(c: Context, minutes: List<Int>) =
        AppSettings.setString(
            c, LENGTH_CHOICES_KEY,
            minutes.filter { it in 5..(24 * 60) }.distinct().sorted().take(MAX_LENGTH_CHOICES).joinToString(",")
        )

    /** A length as saved: 0 (not chosen) stays 0, anything else 5 min to 24 h. */
    private fun cleanLength(m: Int): Int = if (m <= 0) 0 else m.coerceIn(5, 24 * 60)

    private val _lists = MutableStateFlow(listOf(TaskList(UNSORTED, "No list")))
    /** Unsorted first, then your lists in your order. */
    val lists: StateFlow<List<TaskList>> = _lists.asStateFlow()

    private fun loadLists(): List<TaskList> {
        val raw = prefs().getString("lists", null)
        val saved = try {
            if (raw == null) emptyList() else JSONArray(raw).let { arr ->
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    TaskList(o.getLong("id"), o.optString("name"), o.optBoolean("byDate"))
                }
            }
        } catch (e: Exception) {
            // Unreadable: never saved over (see saveLists).
            listsBroken = true
            emptyList()
        }
        val unsorted = saved.firstOrNull { it.id == UNSORTED } ?: TaskList(UNSORTED, "No list")
        return listOf(unsorted.copy(name = "No list")) + saved.filter { it.id != UNSORTED }
    }

    private var listsBroken = false

    private fun saveLists(list: List<TaskList>) {
        if (listsBroken) return
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("byDate", it.byDate)) }
        prefs().edit().putString("lists", arr.toString()).apply()
        _lists.value = list
    }

    fun list(id: Long): TaskList? = _lists.value.firstOrNull { it.id == id }
    fun listName(id: Long): String = list(id)?.name ?: "No list"

    /** N16 The list's name only for a real list ("No list" is never shown on a card). */
    fun realListName(id: Long): String? = if (id == UNSORTED) null else list(id)?.name

    @Synchronized
    fun addList(name: String): TaskList {
        val id = prefs().getLong("nextListId", 1L)
        prefs().edit().putLong("nextListId", id + 1).apply()
        val l = TaskList(id, name.trim())
        saveLists(_lists.value + l)
        return l
    }

    @Synchronized
    fun renameList(id: Long, name: String) {
        if (id == UNSORTED) return
        saveLists(_lists.value.map { if (it.id == id) it.copy(name = name.trim()) else it })
    }

    @Synchronized
    fun setListByDate(id: Long, byDate: Boolean) {
        saveLists(_lists.value.map { if (it.id == id) it.copy(byDate = byDate) else it })
    }

    /** Your lists in a new order (Unsorted always stays first). */
    @Synchronized
    fun reorderLists(ids: List<Long>) {
        val byId = _lists.value.associateBy { it.id }
        val mine = ids.filter { it != UNSORTED }.mapNotNull { byId[it] }
        val rest = _lists.value.filter { it.id != UNSORTED && it.id !in ids }
        saveLists(listOf(byId.getValue(UNSORTED)) + mine + rest)
    }

    /**
     * Deletes a list: its tasks move to Unsorted, or are deleted with it. Unsorted can't be deleted.
     * Returns what was there, for Undo.
     */
    @Synchronized
    fun deleteList(id: Long, deleteTasks: Boolean): Pair<List<TaskList>, List<MyTask>>? {
        if (id == UNSORTED) return null
        val beforeLists = _lists.value
        val beforeTasks = _items.value
        saveLists(beforeLists.filter { it.id != id })
        if (deleteTasks) {
            beforeTasks.filter { it.listId == id }.forEach {
                TaskAlarms.cancelTask(appCtx, it.id)
                TaskAlarms.cancelTaskNotification(appCtx, it.id)
            }
            save(beforeTasks.filter { it.listId != id })
        } else {
            save(beforeTasks.map { if (it.listId == id) it.copy(listId = UNSORTED) else it })
        }
        return beforeLists to beforeTasks
    }

    /** Undo for [deleteList]. */
    @Synchronized
    fun restoreLists(lists: List<TaskList>, tasks: List<MyTask>) {
        saveLists(lists)
        save(tasks)
        tasks.filter { !it.done }.forEach { TaskAlarms.scheduleTask(appCtx, it) }
    }

    fun get(id: Long): MyTask? = _items.value.firstOrNull { it.id == id }

    @Synchronized
    fun add(
        title: String, note: String, dueAt: Long, name: String, number: String,
        listId: Long = UNSORTED, starred: Boolean = false, remindBefore: List<Int> = emptyList(),
        durationMin: Int = 0, urgent: Boolean = false,
    ): MyTask {
        val id = prefs().getLong("nextId", 1L)
        prefs().edit().putLong("nextId", id + 1).apply()
        val now = System.currentTimeMillis()
        // New tasks go on top of "My order", like Google Tasks.
        val top = (_items.value.filter { it.listId == listId }.minOfOrNull { it.position } ?: now) - 1
        val t = MyTask(
            id = id,
            title = title.trim(),
            note = note.trim(),
            dueAt = dueAt,
            name = name.trim(),
            number = number.trim(),
            createdAt = now,
            listId = if (list(listId) != null) listId else UNSORTED,
            starred = starred,
            urgent = urgent,
            position = minOf(top, now),
            remindBefore = remindBefore.distinct().sorted(),
            durationMin = cleanLength(durationMin),
            events = listOf(TaskEvent(now, if (dueAt > 0L) "Created · due ${Fmt.fullDate(dueAt)}" else "Created · no date")),
        )
        save(_items.value + t)
        if (t.hasPerson) RecentPeople.record(appCtx, t.name, t.number)
        TaskAlarms.scheduleTask(appCtx, t)
        return t
    }

    @Synchronized
    fun edit(
        id: Long, title: String, note: String, dueAt: Long, name: String, number: String,
        listId: Long? = null, starred: Boolean? = null, remindBefore: List<Int>? = null,
        durationMin: Int? = null, urgent: Boolean? = null,
    ) {
        val old = get(id) ?: return
        val t = old.copy(
            title = title.trim(), note = note.trim(), dueAt = dueAt, name = name.trim(), number = number.trim(),
            listId = listId ?: old.listId, starred = starred ?: old.starred, urgent = urgent ?: old.urgent,
            remindBefore = remindBefore?.distinct()?.sorted() ?: old.remindBefore,
            durationMin = durationMin?.let { cleanLength(it) } ?: old.durationMin,
            events = old.events + listOfNotNull(timeEvent(old.dueAt, dueAt)),
        )
        save(_items.value.map { if (it.id == id) t else it })
        if (t.hasPerson) RecentPeople.record(appCtx, t.name, t.number)
        TaskAlarms.cancelTaskNotification(appCtx, id)
        if (!t.done) TaskAlarms.scheduleTask(appCtx, t)
    }

    /** N11 The giver changed a team task's wording: only the title changes. */
    @Synchronized
    fun setTitle(id: Long, title: String) {
        val old = get(id) ?: return
        if (old.title == title) return
        save(_items.value.map { if (it.id == id) it.copy(title = title) else it })
        TaskAlarms.cancelTaskNotification(appCtx, id)
        if (!old.done) TaskAlarms.scheduleTask(appCtx, old.copy(title = title))
    }

    @Synchronized
    fun setDone(id: Long, done: Boolean, force: Boolean = false) {
        val old = get(id) ?: return
        if (old.done == done) return
        // A task that asks for photo proof is only done with the photo (✅ Done with photo), never by a tick.
        if (done && !force && TeamUi.proofRequired(appCtx, id)) {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(appCtx, "📷 Photo proof needed: open the task and tap Done", android.widget.Toast.LENGTH_LONG).show()
            }
            return
        }
        // Plot files: Done waits for every checklist line (unless the SOP allows it).
        if (done && !force) PlotUi.blockedFor(appCtx, id)?.let { why ->
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(appCtx, why, android.widget.Toast.LENGTH_SHORT).show()
            }
            return
        }
        val now = System.currentTimeMillis()
        val t = old.copy(done = done, doneAt = if (done) now else 0L, events = old.events + TaskEvent(now, if (done) "Done" else "Not done, opened again"))
        save(_items.value.map { if (it.id == id) t else it })
        TaskAlarms.cancelTaskNotification(appCtx, id)
        if (done) TaskAlarms.cancelTask(appCtx, id) else TaskAlarms.scheduleTask(appCtx, t)
        // v0.48 Done after its first time: one tap on why it was late.
        val promise = OnTime.promise(t)
        if (done && promise > 0L && now - promise > 60_000L && TeamRepo.activeNow) ReasonAsk.askMyTask(appCtx, t, ReasonAsk.LATE)
        if (!done) ReasonAsk.dropLate("my:$id")
    }

    @Synchronized
    fun delete(id: Long) {
        save(_items.value.filter { it.id != id })
        ReasonAsk.dropLate("my:$id")
        TaskAlarms.cancelTask(appCtx, id)
        TaskAlarms.cancelTaskNotification(appCtx, id)
    }

    @Synchronized
    fun setUrgent(id: Long, urgent: Boolean) {
        save(_items.value.map { if (it.id == id) it.copy(urgent = urgent) else it })
    }

    fun setStar(id: Long, starred: Boolean) {
        save(_items.value.map { if (it.id == id) it.copy(starred = starred) else it })
    }

    @Synchronized
    fun moveToList(id: Long, listId: Long) {
        save(_items.value.map { if (it.id == id) it.copy(listId = listId) else it })
    }

    /** Sets (or clears, with 0) the time, e.g. "Set time" in To review. */
    @Synchronized
    fun setDue(id: Long, dueAt: Long, reason: String = "") {
        val old = get(id) ?: return
        val why = reason.trim().takeIf { it.isNotEmpty() }?.let { TaskEvent(System.currentTimeMillis(), "Why not done: $it") }
        val t = old.copy(dueAt = dueAt, events = old.events + listOfNotNull(timeEvent(old.dueAt, dueAt), why))
        save(_items.value.map { if (it.id == id) t else it })
        TaskAlarms.cancelTaskNotification(appCtx, id)
        if (!t.done) TaskAlarms.scheduleTask(appCtx, t)
    }

    /** A History line for a time change (null when the time stayed the same). */
    private fun timeEvent(old: Long, new: Long): TaskEvent? {
        if (old == new) return null
        val now = System.currentTimeMillis()
        return when {
            new <= 0L -> TaskEvent(now, "Time removed (No date)")
            old <= 0L -> TaskEvent(now, "Time set · ${Fmt.fullDate(new)}")
            else -> TaskEvent(now, "Time moved · ${Fmt.fullDate(old)} → ${Fmt.fullDate(new)}")
        }
    }

    /** A new length (the Calendar's resize handle). */
    @Synchronized
    fun setLength(id: Long, minutes: Int) {
        save(_items.value.map { if (it.id == id) it.copy(durationMin = minutes.coerceIn(5, 24 * 60)) else it })
    }

    /** "My order" after a drag: [ids] top to bottom. */
    @Synchronized
    fun reorder(ids: List<Long>) {
        val pos = ids.withIndex().associate { (i, id) -> id to i.toLong() }
        save(_items.value.map { t -> pos[t.id]?.let { t.copy(position = it) } ?: t })
    }

    /** Undo: puts the task back exactly as it was. */
    @Synchronized
    fun restore(t: MyTask) {
        val list = _items.value
        save(if (list.any { it.id == t.id }) list.map { if (it.id == t.id) t else it } else list + t)
        TaskAlarms.cancelTaskNotification(appCtx, t.id)
        if (t.done) TaskAlarms.cancelTask(appCtx, t.id) else TaskAlarms.scheduleTask(appCtx, t)
        if (!t.done) ReasonAsk.dropLate("my:${t.id}")
    }
}

/** A My tasks list, like Google Tasks' lists. [byDate] off sorts by your own order. */
data class TaskList(val id: Long, val name: String, val byDate: Boolean = false)

/** Dossier tasks and each day's ticks and reasons. */
object DossierStore {
    private lateinit var appCtx: Context
    private val _tasks = MutableStateFlow<List<DossierTask>>(emptyList())
    val tasks: StateFlow<List<DossierTask>> = _tasks.asStateFlow()

    /** Keyed by "taskId|yyyy-MM-dd". */
    private val _records = MutableStateFlow<Map<String, DossierRecord>>(emptyMap())
    val records: StateFlow<Map<String, DossierRecord>> = _records.asStateFlow()

    /** How long ticks and reasons are kept (for History and the monthly score). */
    private const val KEEP_DAYS = 400L

    @Synchronized
    fun init(context: Context) {
        if (::appCtx.isInitialized) return
        appCtx = context.applicationContext
        DossierLate.load(appCtx)
        _tasks.value = loadTasks()
        _records.value = loadRecords()
        // 29 Nov Tasks added after their time used to start the next day: they start on the day they were added again.
        val open = Dossier.openDay()
        val moved = _tasks.value.map { t ->
            val added = Dossier.openDay(t.createdAt)
            if (t.createdAt > 0 && t.start.isAfter(open) && t.start == added.plusDays(1) && t.createdAt > t.dueAt(added)) t.copy(startDate = added.toString()) else t
        }
        if (moved != _tasks.value) saveTasks(moved)
    }

    private fun prefs() = appCtx.getSharedPreferences("dossier", Context.MODE_PRIVATE)

    fun key(taskId: Long, date: LocalDate) = "$taskId|$date"

    private fun loadTasks(): List<DossierTask> {
        val raw = prefs().getString("tasks", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                DossierTask(
                    id = o.getLong("id"),
                    title = o.optString("title"),
                    note = o.optString("note"),
                    minute = o.optInt("minute", 9 * 60),
                    days = o.optInt("days", Dossier.ALL_DAYS),
                    starred = o.optBoolean("starred"),
                    monthDay = o.optInt("monthDay", 0),
                    remindBefore = o.optInt("remindBefore", 0),
                    startDate = o.optString("startDate").ifBlank { LocalDate.now().toString() },
                    createdAt = o.optLong("createdAt"),
                    endMinute = o.optInt("endMinute", -1).takeIf { it >= 0 }
                        ?: minOf(o.optInt("minute", 9 * 60) + 30, 24 * 60),
                    everyWeeks = o.optInt("everyWeeks", 1).coerceAtLeast(1),
                    onOffDay = o.optBoolean("onOffDay"),
                    afterReview = o.optBoolean("afterReview"),
                    weekOf = o.optString("weekOf"),
                    skip = o.optString("skip").split(',').filter { it.isNotBlank() }.toSet(),
                    until = o.optString("until"),
                )
            }
        } catch (e: Exception) {
            // Unreadable: never saved over (see saveTasks).
            tasksBroken = true
            Db.markFailed("dossier")
            emptyList()
        }
    }

    private var tasksBroken = false
    private var recordsBroken = false

    private fun saveTasks(list: List<DossierTask>) {
        if (tasksBroken) return
        val arr = JSONArray()
        list.forEach { t ->
            arr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("title", t.title)
                    .put("note", t.note)
                    .put("minute", t.minute)
                    .put("days", t.days)
                    .put("starred", t.starred)
                    .put("monthDay", t.monthDay)
                    .put("remindBefore", t.remindBefore)
                    .put("startDate", t.startDate)
                    .put("createdAt", t.createdAt)
                    .put("endMinute", t.endMinute)
                    .put("everyWeeks", t.everyWeeks)
                    .put("onOffDay", t.onOffDay)
                    .put("afterReview", t.afterReview)
                    .put("weekOf", t.weekOf)
                    .put("skip", t.skip.joinToString(","))
                    .put("until", t.until)
            )
        }
        prefs().edit().putString("tasks", arr.toString()).apply()
        _tasks.value = list
    }

    private fun loadRecords(): Map<String, DossierRecord> {
        val raw = prefs().getString("records", null) ?: return emptyMap()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                DossierRecord(
                    taskId = o.getLong("t"),
                    date = o.getString("d"),
                    doneAt = o.optLong("done"),
                    reason = o.optString("why"),
                )
            }.associateBy { "${it.taskId}|${it.date}" }
        } catch (e: Exception) {
            recordsBroken = true
            Db.markFailed("dossier_records")
            emptyMap()
        }
    }

    private fun saveRecords(map: Map<String, DossierRecord>) {
        if (recordsBroken) return
        val oldest = LocalDate.now().minusDays(KEEP_DAYS).toString()
        val kept = map.filterValues { (it.done || it.reason.isNotBlank()) && it.date >= oldest }
        val arr = JSONArray()
        kept.values.forEach { r ->
            arr.put(JSONObject().put("t", r.taskId).put("d", r.date).put("done", r.doneAt).put("why", r.reason))
        }
        prefs().edit().putString("records", arr.toString()).apply()
        _records.value = kept
    }

    fun get(id: Long): DossierTask? = _tasks.value.firstOrNull { it.id == id }

    fun record(taskId: Long, date: LocalDate): DossierRecord? = _records.value[key(taskId, date)]

    /**
     * 29 Nov The first day a new task counts is always the open day, also when its time has passed:
     * then it can still be ticked until 3:00 AM but is never Missed that day ([DossierTask.lateFirst]).
     */
    @Suppress("UNUSED_PARAMETER")
    private fun firstDay(minute: Int, now: Long): LocalDate = Dossier.openDay(now)

    @Synchronized
    fun add(
        title: String, note: String, minute: Int, days: Int, monthDay: Int, remindBefore: Int, starred: Boolean = false,
        endMinute: Int = minOf(minute + 30, 24 * 60), everyWeeks: Int = 1, onOffDay: Boolean = false,
        afterReview: Boolean = false,
    ): DossierTask {
        val id = prefs().getLong("nextId", 1L)
        prefs().edit().putLong("nextId", id + 1).apply()
        val now = System.currentTimeMillis()
        val t = DossierTask(
            id = id,
            title = title.trim(),
            note = note.trim(),
            minute = minute,
            days = days,
            monthDay = monthDay,
            remindBefore = remindBefore,
            starred = starred,
            startDate = firstDay(minute, now).toString(),
            createdAt = now,
            endMinute = endMinute,
            everyWeeks = everyWeeks.coerceAtLeast(1),
            onOffDay = onOffDay,
            afterReview = afterReview,
        )
        saveTasks(_tasks.value + t)
        TaskAlarms.scheduleDossier(appCtx, t)
        return t
    }

    @Synchronized
    fun edit(
        id: Long, title: String, note: String, minute: Int, days: Int, monthDay: Int, remindBefore: Int,
        starred: Boolean? = null, endMinute: Int? = null, everyWeeks: Int? = null, onOffDay: Boolean? = null,
        afterReview: Boolean? = null,
    ) {
        val old = get(id) ?: return
        val t = old.copy(
            starred = starred ?: old.starred,
            title = title.trim(),
            note = note.trim(),
            minute = minute,
            days = days,
            monthDay = monthDay,
            remindBefore = remindBefore,
            endMinute = endMinute ?: old.endMinute,
            everyWeeks = (everyWeeks ?: old.everyWeeks).coerceAtLeast(1),
            onOffDay = onOffDay ?: old.onOffDay,
            afterReview = afterReview ?: old.afterReview,
        )
        saveTasks(_tasks.value.map { if (it.id == id) t else it })
        TaskAlarms.scheduleDossier(appCtx, t)
    }

    /** 30 Nov The website calendar's extras: week "every N weeks" counts from, skipped days, last day. */
    @Synchronized
    fun setExtras(id: Long, weekOf: String, skip: Set<String>, until: String) {
        val old = get(id) ?: return
        if (old.weekOf == weekOf && old.skip == skip && old.until == until) return
        val t = old.copy(weekOf = weekOf, skip = skip, until = until)
        saveTasks(_tasks.value.map { if (it.id == id) t else it })
        TaskAlarms.scheduleDossier(appCtx, t)
    }

    /** A company holiday (website Settings › Holidays): dossier tasks pause, like on the off day. */
    fun isHoliday(d: LocalDate): Boolean = ::appCtx.isInitialized && Seats.isHoliday(appCtx, d)

    @Synchronized
    fun delete(id: Long) {
        saveTasks(_tasks.value.filter { it.id != id })
        saveRecords(_records.value.filterValues { it.taskId != id })
        TaskAlarms.cancelDossier(appCtx, id)
        TaskAlarms.cancelDossierNotification(appCtx, id)
    }

    /** Ticks [taskId] for [date]. Ticking removes a "why not" reason. False once the day has locked. */
    @Synchronized
    fun tick(taskId: Long, date: LocalDate, now: Long = System.currentTimeMillis()): Boolean {
        // 10 Dec (DG) A missed weekly / monthly copy can still be ticked in its Extra days to finish (Late done).
        if (Dossier.isLocked(date, now) && !DossierLate.canStill(taskId, date, now)) return false
        // A team block with 📷 Photo proof waits for its photo (the photo window opens).
        if (TeamDossier.holdTick(appCtx, taskId, date)) return false
        val r = DossierRecord(taskId, date.toString(), doneAt = now, reason = "")
        saveRecords(_records.value + (key(taskId, date) to r))
        TaskAlarms.cancelDossierNotification(appCtx, taskId)
        // 📋 Ticked after the evening review (or by hand): today's report goes with it.
        if (get(taskId)?.afterReview == true) DayClose.onTick(appCtx, date)
        return true
    }

    @Synchronized
    fun setStar(id: Long, starred: Boolean) {
        saveTasks(_tasks.value.map { if (it.id == id) it.copy(starred = starred) else it })
    }

    /** Undo for a delete: the task and its History come back. */
    @Synchronized
    fun restore(t: DossierTask, recs: Map<String, DossierRecord>) {
        if (_tasks.value.none { it.id == t.id }) saveTasks(_tasks.value + t)
        saveRecords(_records.value + recs.filterValues { it.taskId == t.id })
        TaskAlarms.scheduleDossier(appCtx, t)
    }

    /** Takes a tick back (tapped by mistake). Only before the day locks. */
    @Synchronized
    fun untick(taskId: Long, date: LocalDate): Boolean {
        if (Dossier.isLocked(date) && !DossierLate.canStill(taskId, date)) return false
        saveRecords(_records.value - key(taskId, date))
        return true
    }

    /** Saves (or clears, when blank) why the task was not done that day. Only before the day locks. */
    @Synchronized
    fun setReason(taskId: Long, date: LocalDate, reason: String): Boolean {
        if (Dossier.isLocked(date) && !DossierLate.canStill(taskId, date)) return false
        val old = record(taskId, date)
        val r = DossierRecord(taskId, date.toString(), doneAt = 0L, reason = reason.trim())
        if (old?.done == true) return false
        saveRecords(_records.value + (key(taskId, date) to r))
        return true
    }

    /** One-time move when the off day became Friday: "Mon-Sat" tasks run every day, Friday pauses them. */
    @Synchronized
    fun sundayToEveryDay() {
        val list = _tasks.value
        if (list.none { it.monthDay == 0 && it.days == 0b0111111 }) return
        saveTasks(list.map { if (it.monthDay == 0 && it.days == 0b0111111) it.copy(days = Dossier.ALL_DAYS) else it })
    }

    /** Today's dossier (the day being ticked), in time order. */
    fun todays(now: Long = System.currentTimeMillis()): List<DossierTask> {
        val day = Dossier.openDay(now)
        return _tasks.value.filter { it.isOn(day) }.sortedBy { it.minute }
    }

    /** Unticked tasks of the open day whose time has passed: what the review reminder counts. */
    fun leftNow(now: Long = System.currentTimeMillis()): Int {
        val day = Dossier.openDay(now)
        return todays(now).count { record(it.id, day)?.done != true && it.dueAt(day) <= now }
    }

    /** The task's days from the newest, back to [limit] days or its first day. */
    fun history(t: DossierTask, now: Long = System.currentTimeMillis(), limit: Int = 120): List<DossierDay> {
        val open = Dossier.openDay(now)
        val out = mutableListOf<DossierDay>()
        var d = open
        var n = 0
        while (!d.isBefore(t.start) && n < limit) {
            if (t.isOn(d) && !(t.lateFirst(d) && record(t.id, d)?.done != true && Dossier.isLocked(d, now))) {
                val r = record(t.id, d)
                val status = when {
                    r?.done == true -> DossierDay.Status.DONE
                    // 10 Dec (DG) Still in its Extra days to finish: open, not Missed yet.
                    Dossier.isLocked(d, now) && !DossierLate.stillOpen(t, d, now) -> DossierDay.Status.MISSED
                    else -> DossierDay.Status.OPEN
                }
                out += DossierDay(d, status, r?.doneAt ?: 0L, r?.reason.orEmpty())
            }
            d = d.minusDays(1)
            n++
        }
        return out
    }

    /**
     * This month's score: (done, counted). Counted days are the locked ones plus today when it is
     * already ticked, so an open day never pulls the score down.
     */
    fun monthScore(t: DossierTask, now: Long = System.currentTimeMillis()): Pair<Int, Int> {
        val open = Dossier.openDay(now)
        val first = open.withDayOfMonth(1)
        var done = 0
        var total = 0
        var d = maxOf(first, t.start)
        while (!d.isAfter(open)) {
            if (t.isOn(d)) {
                val ticked = record(t.id, d)?.done == true
                if (ticked || (Dossier.isLocked(d, now) && !t.lateFirst(d) && !DossierLate.stillOpen(t, d, now))) {
                    total++
                    if (ticked) done++
                }
            }
            d = d.plusDays(1)
        }
        return done to total
    }
}

/** Settings › Dossier. */
object DossierSettings {
    private fun p(c: Context) = c.getSharedPreferences("dossier_settings", Context.MODE_PRIVATE)

    /** Off: dossier is part of the To review reminder. On: its own reminder at [times]. */
    fun separate(c: Context) = p(c).getBoolean("separate", false)
    fun setSeparate(c: Context, on: Boolean) {
        p(c).edit().putBoolean("separate", on).apply()
        TaskAlarms.scheduleNudge(c)
    }

    /** The separate reminder's times, minutes after midnight (9:00 PM to start with). */
    fun times(c: Context): List<Int> =
        p(c).getString("times", null)?.split(",")?.mapNotNull { it.trim().toIntOrNull() }?.sorted()
            ?: listOf(21 * 60)

    fun setTimes(c: Context, list: List<Int>) {
        p(c).edit().putString("times", list.distinct().sorted().joinToString(",")).apply()
        TaskAlarms.scheduleNudge(c)
    }

    fun skipWhenAllDone(c: Context) = p(c).getBoolean("skip_all_done", true)
    fun setSkipWhenAllDone(c: Context, on: Boolean) = p(c).edit().putBoolean("skip_all_done", on).apply()

    fun summary(c: Context): String =
        if (separate(c)) "Own reminder at " + times(c).joinToString(", ") { Dossier.timeLabel(it) }
        else "Reminded at the To review times"
}

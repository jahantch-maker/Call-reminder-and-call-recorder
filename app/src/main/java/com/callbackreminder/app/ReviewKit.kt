package com.callbackreminder.app

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.ZoneId

/** The Review page's sections, in their default order. */
enum class ReviewSection(
    val key: String,
    val emoji: String,
    val title: String,
    val about: String,
    val defaultShow: Boolean,
    val defaultSession: Boolean,
) {
    REPLIED("replied", "✅", "Replied / done, check it", "They texted back the task number, or you chose Done, review it", true, true),
    OVERDUE("overdue", "🔴", "Overdue", "Calls, and texts with no reply", true, true),
    SCHED_FU("sched_fu", "🕘", "No date · Follow-ups", "No date or no person yet", true, true),
    SCHED_MY("sched_my", "🕘", "No date · My tasks", "My tasks with no date", true, true),
    MY_LATE("my_late", "☑", "Overdue My tasks", "Past their time", true, true),
    DUE_TODAY("due_today", "🔔", "Still due today", "Calls later today", true, false),
    TEAM("team", "⏳", "Waiting on your team", "You wait on your staff: not seen yet, extended again and again", true, true),
    // 5 Dec (Home redesign, Needs you rows) each kind of "needs you" is its own part, in this order on Home and Review.
    STUCK("stuck", "🔴", "Stuck", "A task you gave: he pressed Stuck", true, true),
    MORE_TIME("more", "⏳", "Asked for more time", "A task you gave: he asks for a later deadline", true, true),
    MY_DEADLINE("deadline", "📅", "Tasks need your deadline", "Tasks given to you that wait for your date", true, true),
    // 13 Dec (PHONE23) a task given to you with a date, not opened yet.
    NEW_GIVEN("new_given", "📥", "New task given to you", "Tasks given to you with a date, not opened yet", true, true),
    SENT_BACK("back", "↩", "Sent back to you", "Tasks given to you, sent back: not done yet", true, true);

    /** Needs you: the parts that wait on you (Home's Needs you rows). */
    val isNeeds: Boolean get() = this in NEEDS_YOU

    companion object {
        val NEEDS_YOU = listOf(STUCK, MORE_TIME, MY_DEADLINE, NEW_GIVEN, SENT_BACK, REPLIED, TEAM)
    }

    /** Calls are made in the call session; the rest get a card each. */
    val isCalls: Boolean get() = this == OVERDUE || this == DUE_TODAY
}

/**
 * Settings › Review: three switches, one per item of the Needs you card, for what "Start review" goes through.
 * The order is fixed: Replied, check it → Overdue → To schedule. Every section always shows on the Review page.
 * "Still due today" is no longer part of Review (it is in Next up on Home).
 */
object ReviewPrefs {
    private fun p(c: Context) = c.getSharedPreferences("review_reminder", Context.MODE_PRIVATE)

    /** The three switches, in their fixed order. */
    enum class Group(val key: String, val emoji: String, val title: String, val about: String) {
        NEEDS("needs", "✋", "Needs you", "Stuck, more time, deadlines, new tasks, sent back, waiting on your team"),
        REPLIED("replied", "✅", "Replied, check it", "They replied Done, or you chose Done, review it"),
        OVERDUE("overdue", "🔴", "Overdue", "Follow-ups and My tasks past their time"),
        SCHEDULE("sched", "🕘", "No date", "Follow-ups and My tasks with no date"),
        /** v0.44: today's Dossier blocks whose time has passed and aren't ticked, after everything else. */
        DOSSIER("dossier", "📋", "Dossier", "Today's blocks whose time has passed, not ticked yet · last"),
    }

    fun groupOf(s: ReviewSection): Group? = when (s) {
        ReviewSection.REPLIED -> Group.REPLIED
        ReviewSection.OVERDUE, ReviewSection.MY_LATE -> Group.OVERDUE
        ReviewSection.SCHED_FU, ReviewSection.SCHED_MY -> Group.SCHEDULE
        ReviewSection.STUCK, ReviewSection.MORE_TIME, ReviewSection.MY_DEADLINE, ReviewSection.NEW_GIVEN, ReviewSection.SENT_BACK, ReviewSection.TEAM -> Group.NEEDS
        ReviewSection.DUE_TODAY -> null
    }

    private val ORDER = ReviewSection.NEEDS_YOU + listOf(
        ReviewSection.OVERDUE, ReviewSection.MY_LATE, ReviewSection.SCHED_FU, ReviewSection.SCHED_MY,
    )

    fun order(@Suppress("UNUSED_PARAMETER") c: Context): List<ReviewSection> = ORDER

    fun show(@Suppress("UNUSED_PARAMETER") c: Context, s: ReviewSection) = groupOf(s) != null

    fun inSession(c: Context, g: Group): Boolean {
        val key = "grp_${g.key}"
        if (p(c).contains(key)) return p(c).getBoolean(key, true)
        if (g == Group.DOSSIER) return true
        // Before v0.33 each section had its own Session switch: keep what was chosen for the first of the group.
        val first = ORDER.first { groupOf(it) == g }
        return p(c).getBoolean("sec_session_${first.key}", true)
    }

    fun setInSession(c: Context, g: Group, on: Boolean) = p(c).edit().putBoolean("grp_${g.key}", on).apply()

    fun session(c: Context, s: ReviewSection) = groupOf(s)?.let { inSession(c, it) } ?: false

    /** Minutes paused before "Resume your call session?" pops up. */
    fun resumeMinutes(c: Context) = p(c).getInt("resume_min", 15)
    fun setResumeMinutes(c: Context, m: Int) = p(c).edit().putInt("resume_min", m).apply()
    val RESUME_CHOICES = listOf(5, 10, 15, 30, 60)

    fun shown(c: Context): List<ReviewSection> = order(c).filter { show(c, it) }

    /** v0.32: "Replied, check it" is switched on once (it used to be off by default). */
    fun migrate(c: Context) {
        if (p(c).getBoolean("replied_on_v32", false)) return
        val s = ReviewSection.REPLIED
        p(c).edit()
            .putBoolean("sec_show_${s.key}", true)
            .putBoolean("sec_session_${s.key}", true)
            .putBoolean("replied_on_v32", true)
            .apply()
    }
}

/** One thing waiting on the Review page. [key] names it in a session queue, like "c:12". */
data class ReviewItem(
    val key: String,
    val section: ReviewSection,
    val kind: Kind,
    val id: Long,
    val title: String,
    val person: String,
    val number: String,
    /** Due time (0 = none). */
    val at: Long,
    val chips: List<String> = emptyList(),
    /** The task number (#yyMMddNN) of a follow-up, "" when it has none. */
    val code: String = "",
    /** A My task's length, for its free slots. */
    val lengthMin: Int = MyTaskStore.DEFAULT_LENGTH,
) {
    enum class Kind { CALL, TEXT, CALL_REVIEW, TEXT_REVIEW, SCHED_FU, SCHED_MY, MY_TASK }

    val isCall: Boolean get() = kind == Kind.CALL || kind == Kind.TEXT
    val isReplied: Boolean get() = kind == Kind.CALL_REVIEW || kind == Kind.TEXT_REVIEW
    val isMine: Boolean get() = kind == Kind.MY_TASK || kind == Kind.SCHED_MY
}

object ReviewData {
    private const val MIN = 60_000L

    fun lateLabel(at: Long, now: Long): String {
        val m = ((now - at) / MIN).coerceAtLeast(1)
        return when {
            m < 60 -> "$m min late"
            m < 24 * 60 -> "${m / 60} h late"
            else -> (m / (24 * 60)).let { "$it ${if (it == 1L) "day" else "days"} late" }
        }
    }

    /** The first working day after [now]'s day (the weekly off day skipped). */
    private fun nextWorkDay(now: Long): LocalDate {
        var d = CalendarData.dateOf(now).plusDays(1)
        repeat(7) { if (!OffDays.isOff(d)) return d; d = d.plusDays(1) }
        return CalendarData.dateOf(now).plusDays(1)
    }

    /** Your work start on the next working day: never a suggestion outside working hours. */
    fun nextWorkStart(ctx: Context, now: Long = System.currentTimeMillis()): Long =
        CalendarData.at(nextWorkDay(now), WorkHours.start(ctx))

    /**
     * The same clock time on the next working day, or null when there is no time or the time is outside your
     * working hours (those are left for you to set).
     */
    fun sameTimeNextDay(ctx: Context, at: Long, now: Long = System.currentTimeMillis()): Long? {
        if (at <= 0L) return null
        val t = java.time.Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalTime()
        val minute = t.hour * 60 + t.minute
        if (WorkHours.isSet(ctx) && (minute < WorkHours.start(ctx) || minute >= WorkHours.end(ctx))) return null
        return CalendarData.at(nextWorkDay(now), minute)
    }

    /** Up to [count] free starts for a My task of [lengthMin], from now over the next two weeks (working hours only). */
    fun freeSlots(ctx: Context, lengthMin: Int, excludeTaskId: Long, count: Int = 6, now: Long = System.currentTimeMillis()): List<Long> {
        val out = ArrayList<Long>()
        var d = CalendarData.dateOf(now)
        repeat(14) {
            if (out.size >= count) return out
            out += CalendarData.bestSlots(ctx, d, lengthMin, excludeTaskId, count - out.size).filter { it > now }
            d = d.plusDays(1)
        }
        return out.take(count)
    }

    /** When a replied task put to "Review later" comes back: your next review reminder, else tomorrow's work start. */
    fun nextReviewAt(ctx: Context, now: Long = System.currentTimeMillis()): Long =
        ReviewReminder.nextAt(ctx, now) ?: nextWorkStart(ctx, now)

    /** Every section with what's waiting in it right now (all sections, shown or not). */
    fun build(ctx: Context, now: Long = System.currentTimeMillis()): Map<ReviewSection, List<ReviewItem>> {
        ReminderStore.init(ctx)
        SmsStore.init(ctx)
        ToScheduleStore.init(ctx)
        MyTaskStore.init(ctx)
        val zone = ZoneId.systemDefault()
        val endOfDay = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val calls = ReminderStore.items.value
        val texts = SmsStore.items.value
        val openLinks = calls.filter { !it.done && it.linkId != 0L }.map { it.linkId }.toSet()

        val replied = calls.filter { it.done && it.review && it.reviewLaterUntil <= now }.map {
            ReviewItem("cr:${it.id}", ReviewSection.REPLIED, ReviewItem.Kind.CALL_REVIEW, it.id,
                it.note.ifBlank { "Call back" }, it.title, it.number, it.doneAt, listOf("✅ Done, check it"), code = it.code)
        } + texts.filter { !it.done && it.review == SmsReminder.Review.REPLIED && it.reviewLaterUntil <= now }.map {
            ReviewItem("tr:${it.id}", ReviewSection.REPLIED, ReviewItem.Kind.TEXT_REVIEW, it.id,
                it.message, it.title, it.number, it.reviewAt, listOf("✅ Done ${it.code} · ${Fmt.timeOnly(it.reviewAt)}"), code = it.code)
        }

        // Replies with more than a "done" in them: read first, the task stays open.
        val notes = ReplyNotes.items(ctx)
        val noteKeys = notes.map { it.key }.toSet()

        val overdueCalls = calls.filter { !it.done && it.dueAt <= now && "c:${it.id}" !in noteKeys }.map {
            ReviewItem("c:${it.id}", ReviewSection.OVERDUE, ReviewItem.Kind.CALL, it.id,
                it.note.ifBlank { "Call back" }, it.title, it.number, it.dueAt,
                listOfNotNull(lateLabel(it.dueAt, now), it.delays.size.takeIf { n -> n > 0 }?.let { n -> "💤 Snoozed ${n + Held.countCall(ctx, it.id)}×" }), code = it.code)
        }
        // A text follow-up with no call of its own: overdue once its texts went with no reply, or its due passed.
        val overdueTexts = texts.filter { t ->
            !t.done && t.review != SmsReminder.Review.REPLIED && (t.linkId == 0L || t.linkId !in openLinks) &&
                (t.review == SmsReminder.Review.NO_REPLY || t.review == SmsReminder.Review.NOT_SENT || (t.taskDue in 1..now))
        }.filter { "t:${it.id}" !in noteKeys }.map { t ->
            val at = t.taskDue.takeIf { it > 0L } ?: t.reviewAt
            ReviewItem("t:${t.id}", ReviewSection.OVERDUE, ReviewItem.Kind.TEXT, t.id, t.message, t.title, t.number, at,
                listOf(lateLabel(at, now), if (t.review == SmsReminder.Review.NOT_SENT) "Text not sent" else "💬 No reply"), code = t.code)
        }
        // v0.51 Only tasks that are really late come in: a task snoozed many times waits until its time passes
        // (it then shows "💤 Snoozed N×" on its card).

        val schedFu = ToScheduleStore.items.value.sortedBy { it.createdAt }.map {
            ReviewItem("s:${it.id}", ReviewSection.SCHED_FU, ReviewItem.Kind.SCHED_FU, it.id,
                it.headline, if (it.number.isNotBlank() || it.name.isNotBlank()) it.title else "", it.number, 0L,
                buildList { if (it.number.isBlank()) add("👤 No person"); if (!it.callOn && !it.textOn) add("🔕 No alert") })
        }
        val my = MyTaskStore.items.value.filter { !it.done }
        val schedMy = my.filter { !it.timed }.sortedBy { it.createdAt }.map {
            ReviewItem("ms:${it.id}", ReviewSection.SCHED_MY, ReviewItem.Kind.SCHED_MY, it.id,
                it.title, if (it.hasPerson) it.personTitle else "", it.number, 0L, listOf("☑ My task"), lengthMin = it.durationMin)
        }
        val myLate = my.filter { it.timed && it.dueAt <= now }.sortedBy { it.dueAt }.map {
            ReviewItem("ml:${it.id}", ReviewSection.MY_LATE, ReviewItem.Kind.MY_TASK, it.id,
                it.title, if (it.hasPerson) it.personTitle else "", it.number, it.dueAt,
                listOfNotNull(lateLabel(it.dueAt, now), Held.countMine(ctx, it.id).takeIf { n -> n > 0 }?.let { n -> "💤 Snoozed ${n}×" }, "☑ My task"),
                lengthMin = it.durationMin)
        }
        val dueToday = calls.filter { !it.done && it.dueAt in (now + 1)..endOfDay }.sortedBy { it.dueAt }.map {
            ReviewItem("c:${it.id}", ReviewSection.DUE_TODAY, ReviewItem.Kind.CALL, it.id,
                it.note.ifBlank { "Call back" }, it.title, it.number, it.dueAt, listOf("Later today"), code = it.code)
        }

        return mapOf(
            ReviewSection.REPLIED to (replied + notes).sortedBy { it.at },
            ReviewSection.OVERDUE to (overdueCalls + overdueTexts).sortedBy { it.at },
            ReviewSection.SCHED_FU to schedFu,
            ReviewSection.SCHED_MY to schedMy,
            ReviewSection.MY_LATE to myLate,
            ReviewSection.DUE_TODAY to dueToday,
        ) + teamItems(ctx, calls, now) + myNeeds(ctx, my, now)
    }

    /** 5 Dec Needs you › tasks given to you: waiting for your deadline, and sent back to you. */
    private fun myNeeds(ctx: Context, my: List<MyTask>, now: Long): Map<ReviewSection, List<ReviewItem>> {
        val none = mapOf(ReviewSection.MY_DEADLINE to emptyList<ReviewItem>(), ReviewSection.NEW_GIVEN to emptyList(), ReviewSection.SENT_BACK to emptyList())
        if (!TeamRepo.activeNow) return none
        val me = TeamRepo.uid ?: return none
        val tasks = TeamRepo.tasks.value
        val linked = my.mapNotNull { m -> TeamUi.taskOfMyTask(ctx, m.id, tasks)?.takeIf { it.toUid == me }?.let { m to it } }
        fun item(m: MyTask, sec: ReviewSection, chip: String) = ReviewItem(
            if (m.timed) "ml:${m.id}" else "ms:${m.id}", sec, if (m.timed) ReviewItem.Kind.MY_TASK else ReviewItem.Kind.SCHED_MY, m.id,
            m.title, if (m.hasPerson) m.personTitle else "", m.number, if (m.timed) m.dueAt else 0L,
            listOfNotNull(chip, if (m.timed && m.dueAt <= now) lateLabel(m.dueAt, now) else null), lengthMin = m.durationMin)
        return mapOf(
            ReviewSection.MY_DEADLINE to linked.filter { TeamUi.needsMyDeadline(it.second) }.sortedBy { it.second.createdAt }
                .map { (m, t) -> item(m, ReviewSection.MY_DEADLINE, "📅 from ${t.fromFirst}") },
            ReviewSection.NEW_GIVEN to linked.filter { (_, t) -> t.open && t.due != 0L && t.status != Team.REOPENED && TeamSync.isNew(ctx, t.id) }
                .sortedByDescending { it.second.createdAt }.map { (m, t) -> item(m, ReviewSection.NEW_GIVEN, "📥 from ${t.fromFirst}") },
            ReviewSection.SENT_BACK to linked.filter { it.second.status == Team.REOPENED }
                .map { (m, t) -> item(m, ReviewSection.SENT_BACK, "↩ from ${t.fromFirst}") },
        )
    }

    /**
     * Needs you › Team: your follow-ups for tasks you gave where he is stuck (red), asks to extend (purple) or asked
     * (orange), then the grey early warnings (not seen, extended again and again). Same "c:" key as the call.
     */
    private fun teamItems(ctx: Context, calls: List<Reminder>, now: Long): Map<ReviewSection, List<ReviewItem>> {
        val secs = listOf(ReviewSection.STUCK, ReviewSection.MORE_TIME, ReviewSection.TEAM)
        if (!TeamRepo.activeNow) return secs.associateWith { emptyList() }
        val me = TeamRepo.uid ?: return secs.associateWith { emptyList() }
        val tasks = TeamRepo.tasks.value
        val ranked = calls.filter { !it.done && it.linkId != 0L }.mapNotNull { r ->
            val t = TeamUi.taskOfLink(ctx, r.linkId, tasks)?.takeIf { it.fromUid == me && it.open } ?: return@mapNotNull null
            val rank = when {
                t.stuck -> 0
                t.asking -> 1
                TeamUi.earlyWarning(ctx, t, now) != null -> 2
                else -> return@mapNotNull null
            }
            Triple(rank, t.stuckAt.takeIf { rank == 0 } ?: r.dueAt, r to t)
        }
        return secs.withIndex().associate { (i, sec) ->
            sec to ranked.filter { it.first == i }.sortedBy { it.second }.map { (_, _, rt) ->
                val (r, t) = rt
                ReviewItem("c:${r.id}", sec, ReviewItem.Kind.CALL, r.id, r.note.ifBlank { "Call back" }, r.title, r.number, r.dueAt,
                    chips = listOf(t.toFirst), code = r.code)
            }
        }
    }

    /** 5 Dec Review tabs: All, Needs you, Overdue (follow-ups + My tasks), No date (both; every one, not only old ones). */
    val TABS: List<Pair<String, List<ReviewSection>>> = listOf(
        "All" to emptyList(),
        "Needs you" to ReviewSection.NEEDS_YOU,
        "Overdue" to listOf(ReviewSection.OVERDUE, ReviewSection.MY_LATE),
        "No date" to listOf(ReviewSection.SCHED_FU, ReviewSection.SCHED_MY),
    )

    /** The sections of a tab ([TABS] index); All = every section of the other tabs. */
    fun tabSections(tab: Int): List<ReviewSection> =
        if (tab == 0) TABS.drop(1).flatMap { it.second } else TABS.getOrNull(tab)?.second.orEmpty()

    /** Home's colours: m = My tasks, f = Follow-ups, a = Assigned to me (a My task a manager gave you). */
    fun typeOf(ctx: Context, item: ReviewItem, tasks: List<TeamTask> = TeamRepo.tasks.value): Char = when {
        !item.isMine -> 'f'
        TeamRepo.activeNow && TeamUi.taskOfMyTask(ctx, item.id, tasks) != null -> 'a'
        else -> 'm'
    }

    /** Count of everything in the shown sections (for Home and the 1 PM / 6 PM popup). */
    fun shownCounts(ctx: Context, now: Long = System.currentTimeMillis()): List<Pair<ReviewSection, Int>> {
        val all = build(ctx, now)
        return ReviewPrefs.shown(ctx).map { it to (all[it]?.size ?: 0) }
    }

    /** The items a session goes through: "all" sections with Session on, calls only, or one section. */
    fun queue(ctx: Context, mode: String, now: Long = System.currentTimeMillis()): List<ReviewItem> {
        val all = build(ctx, now)
        // ▶ on a person's row: "person:<tab>:<person>", only that person's items of that tab.
        if (mode.startsWith("person:")) {
            val tab = mode.removePrefix("person:").substringBefore(':').toIntOrNull() ?: 0
            val who = mode.substringAfter(':').substringAfter(':')
            return tabSections(tab).flatMap { all[it].orEmpty() }.distinctBy { it.key }.filter { ReviewSession.personOf(it) == who }
        }
        // ▶ Start on a My tasks / Follow-ups / Assigned to me heading: "type:<tab>:<m|f|a>".
        if (mode.startsWith("type:")) {
            val tab = mode.removePrefix("type:").substringBefore(':').toIntOrNull() ?: 0
            val ty = mode.substringAfterLast(':').firstOrNull()
            return tabSections(tab).flatMap { all[it].orEmpty() }.distinctBy { it.key }.filter { typeOf(ctx, it) == ty }
        }
        val sections = when (mode) {
            ReviewSession.MODE_ALL -> ReviewPrefs.order(ctx).filter { ReviewPrefs.session(ctx, it) }
            ReviewSession.MODE_CALLS -> ReviewPrefs.order(ctx).filter { it.isCalls && ReviewPrefs.session(ctx, it) }
                .ifEmpty { listOf(ReviewSection.OVERDUE) }
            else -> if (mode.startsWith("tab:")) tabSections(mode.removePrefix("tab:").toIntOrNull() ?: 0)
                else listOfNotNull(ReviewSection.values().firstOrNull { it.key == mode })
        }
        return sections.flatMap { all[it].orEmpty() }.distinctBy { it.key }
    }

    /** A replied task put to "Review later" (hidden from [build] until then), while it still waits for your check. */
    fun findLater(ctx: Context, key: String): ReviewItem? {
        val id = key.substringAfter(':').toLongOrNull() ?: return null
        return when {
            key.startsWith("cr:") -> ReminderStore.get(id)?.takeIf { it.done && it.review }?.let {
                ReviewItem(key, ReviewSection.REPLIED, ReviewItem.Kind.CALL_REVIEW, it.id, it.note.ifBlank { "Call back" }, it.title,
                    it.number, it.reviewLaterUntil, listOf("✅ Done, check it"), code = it.code)
            }
            key.startsWith("tr:") -> SmsStore.get(id)?.takeIf { !it.done && it.review == SmsReminder.Review.REPLIED }?.let {
                ReviewItem(key, ReviewSection.REPLIED, ReviewItem.Kind.TEXT_REVIEW, it.id, it.message, it.title, it.number,
                    it.reviewLaterUntil, listOf("✅ Done ${it.code}"), code = it.code)
            }
            else -> null
        }
    }

    /** One item by its queue key, as it is now (null when it has gone, e.g. done elsewhere). */
    fun find(ctx: Context, key: String, now: Long = System.currentTimeMillis()): ReviewItem? =
        build(ctx, now).values.flatten().firstOrNull { it.key == key }
}

/**
 * The review session: one item after another (calls with the Next card, the rest with a card each). It is kept
 * in prefs, so it survives the app closing and a phone restart. While paused, a quiet ongoing notification and the
 * Home card offer "Continue review"; there is no timed resume popup. The next 1 PM / 6 PM review starts with the
 * items left over, and what is left at midnight is carried to the next day's first review.
 */
object ReviewSession {
    const val MODE_ALL = "all"
    /** A review of everything: Start review on All (or from the reminder). Only these close the day. */
    val WHOLE_DAY = setOf(MODE_ALL, "tab:0")
    const val MODE_CALLS = "calls"

    const val ACTION_REMIND = "com.callbackreminder.app.SESSION_REMIND"
    const val ACTION_END = "com.callbackreminder.app.SESSION_END"
    private const val REQ_REMIND = 1_501_000
    private const val NOTIF_ID = 1_501_001

    enum class Status { IDLE, RUNNING, PAUSED, ENDED }

    data class State(
        val status: Status = Status.IDLE,
        val mode: String = MODE_ALL,
        val queue: List<String> = emptyList(),
        val pos: Int = 0,
        val tried: Set<String> = emptySet(),
        val done: Int = 0,
        val newTime: Int = 0,
        val skipped: List<String> = emptyList(),
        val noAnswer: List<String> = emptyList(),
        /** Replied tasks put to "Review later" (back at the next review time). */
        val later: List<String> = emptyList(),
        val awaiting: String = "",
        val awaitingAt: Long = 0L,
        val startedAt: Long = 0L,
        val pausedAt: Long = 0L,
        val remindAt: Long = 0L,
        val day: String = "",
        /** Which of the 4 parts each queued item belongs to (see [PARTS]), so the bars still count it once it's done. */
        val parts: Map<String, Int> = emptyMap(),
        /** 👤 By person: one bar per person ("name" with "number" after a tab); empty = the 4 parts. */
        val groups: List<String> = emptyList(),
        /** v0.51 ◀ Prev: how many tasks back from the live one you are looking (0 = the live one). */
        val back: Int = 0,
        /** The follow-up (link) behind each queued follow-up, so a task replaced meanwhile opens its new follow-up. */
        val links: Map<String, Long> = emptyMap(),
        /** v0.51 the person of each queued task (Parts order keeps one person's tasks together). */
        val who: Map<String, String> = emptyMap(),
    ) {
        val byPerson: Boolean get() = groups.isNotEmpty()
        val current: String? get() = queue.getOrNull(pos)
        /** The queue place shown: the live task, or one behind it after ◀ Prev. */
        val view: Int get() = (pos - back).coerceAtLeast(0)
        val viewing: String? get() = queue.getOrNull(view)
        val total: Int get() = queue.size
        val handled: Int get() = pos.coerceAtMost(queue.size)
        val active: Boolean get() = status == Status.RUNNING || status == Status.PAUSED
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var loaded = false

    private fun p(c: Context) = c.applicationContext.getSharedPreferences("review_session", Context.MODE_PRIVATE)
    private fun today() = LocalDate.now().toString()

    @Synchronized
    fun init(ctx: Context): State {
        if (!loaded) {
            loaded = true
            val s = p(ctx)
            fun list(k: String) = s.getString(k, "").orEmpty().split(',').filter { it.isNotBlank() }
            _state.value = State(
                status = runCatching { Status.valueOf(s.getString("status", "IDLE")!!) }.getOrDefault(Status.IDLE),
                mode = s.getString("mode", MODE_ALL)!!,
                queue = list("queue"),
                pos = s.getInt("pos", 0),
                tried = list("tried").toSet(),
                done = s.getInt("done", 0),
                newTime = s.getInt("newTime", 0),
                skipped = list("skipped"),
                noAnswer = list("noAnswer"),
                later = list("later"),
                awaiting = s.getString("awaiting", "")!!,
                awaitingAt = s.getLong("awaitingAt", 0L),
                startedAt = s.getLong("startedAt", 0L),
                pausedAt = s.getLong("pausedAt", 0L),
                remindAt = s.getLong("remindAt", 0L),
                day = s.getString("day", "")!!,
                parts = list("parts").mapNotNull { e ->
                    val k = e.substringBeforeLast('=', "")
                    e.substringAfterLast('=').toIntOrNull()?.let { n -> k to n }
                }.filter { it.first.isNotBlank() }.toMap(),
                groups = s.getString("groups", "").orEmpty().split('\n').filter { it.isNotBlank() },
                back = s.getInt("back", 0),
                links = list("links").mapNotNull { e ->
                    val k = e.substringBeforeLast('=', "")
                    e.substringAfterLast('=').toLongOrNull()?.let { n -> k to n }
                }.filter { it.first.isNotBlank() }.toMap(),
                who = list("who").mapNotNull { e -> e.substringBeforeLast('=', "").takeIf { it.isNotBlank() }?.let { it to e.substringAfterLast('=') } }.toMap(),
            )
        }
        // A new day: what was left goes first into the next review (never dropped), then a fresh start.
        if (_state.value.active && _state.value.day != today()) {
            setCarry(ctx, (carry(ctx) + leftovers(_state.value)).distinct())
            set(ctx, State())
            cancelReminder(ctx)
        }
        return _state.value
    }

    private fun set(ctx: Context, s: State) {
        _state.value = s
        p(ctx).edit()
            .putString("status", s.status.name)
            .putString("mode", s.mode)
            .putString("queue", s.queue.joinToString(","))
            .putInt("pos", s.pos)
            .putString("tried", s.tried.joinToString(","))
            .putInt("done", s.done)
            .putInt("newTime", s.newTime)
            .putString("skipped", s.skipped.joinToString(","))
            .putString("noAnswer", s.noAnswer.joinToString(","))
            .putString("later", s.later.joinToString(","))
            .putString("awaiting", s.awaiting)
            .putLong("awaitingAt", s.awaitingAt)
            .putLong("startedAt", s.startedAt)
            .putLong("pausedAt", s.pausedAt)
            .putLong("remindAt", s.remindAt)
            .putString("day", s.day)
            .putString("parts", s.parts.entries.joinToString(",") { "${it.key}=${it.value}" })
            .putString("groups", s.groups.joinToString("\n"))
            .putInt("back", s.back)
            .putString("links", s.links.entries.joinToString(",") { "${it.key}=${it.value}" })
            .putString("who", s.who.entries.joinToString(",") { "${it.key}=${it.value}" })
            .commit()
    }

    /** What a session had not reached yet. */
    private fun leftovers(s: State): List<String> = if (s.active) s.queue.drop(s.pos) else emptyList()

    /** Items left over from yesterday's unfinished session. */
    private fun carry(ctx: Context): List<String> = p(ctx).getString("carry", "").orEmpty().split(',').filter { it.isNotBlank() }
    private fun setCarry(ctx: Context, keys: List<String>) = p(ctx).edit().putString("carry", keys.joinToString(",")).commit()

    /**
     * Starts a session. Items left over from a paused or unfinished session (today's, or carried from yesterday)
     * come first, oldest first, then everything else that is waiting now.
     */
    /** 👤 By person: the person an item belongs to ("" = no person). */
    fun personOf(it: ReviewItem): String = if (it.number.isBlank()) "" else Work.personKey(it.number)

    /**
     * 👤 By person: all of one person together (most tasks first), the ones with no person last. Returns each
     * item's group and the groups ("name" with "number" after a tab).
     */
    fun arrangeByPerson(found: List<ReviewItem>): Pair<Map<String, Int>, List<String>> {
        val byKey = found.groupBy { personOf(it) }
        val order = byKey.keys.sortedWith(compareBy<String>({ it.isEmpty() }, { -(byKey[it]?.size ?: 0) }))
        val groups = order.map { k ->
            val l = byKey[k].orEmpty()
            val name = if (k.isEmpty()) "No person" else TeamRepo.memberByKey(k)?.name ?: l.firstOrNull { it.person.isNotBlank() }?.person ?: l.first().number
            name + "\t" + (if (k.isEmpty()) "" else TeamRepo.memberByKey(k)?.phone ?: l.first().number)
        }
        return found.associate { it.key to order.indexOf(personOf(it)) } to groups
    }

    fun start(ctx: Context, mode: String): Boolean {
        val found = ReviewData.queue(ctx, mode)
        var parts = found.associate { it.key to partOf(it.section) }
        var groups = emptyList<String>()
        // ▶ on one person's row reviews only that person, always person by person.
        if (byPerson(ctx) || mode.startsWith("person:")) {
            val (p, g) = arrangeByPerson(found)
            parts = p
            groups = g
        }
        val items = found.map { it.key }
        val fresh = items.toSet()
        val left = (carry(ctx) + leftovers(init(ctx))).distinct().filter { it in fresh }
        // Part by part (left-overs first inside each part), so each part's bar fills in one go.
        val who = found.associate { it.key to personOf(it).replace(",", "").replace("=", "") }
        val sorted = (left + items.filter { it !in left }).sortedBy { parts[it] ?: 0 }
        val queue = if (groups.isEmpty()) together(sorted, parts, who) else sorted
        if (queue.isEmpty()) return false
        cancelReminder(ctx)
        ReviewReminder.cancelSnooze(ctx)
        setCarry(ctx, emptyList())
        set(ctx, State(status = Status.RUNNING, mode = mode, queue = queue, startedAt = System.currentTimeMillis(), day = today(), parts = parts,
            groups = groups, who = who))
        return true
    }

    /**
     * v0.51 Parts order: inside each part one person's tasks come together, placed where that person's first (most
     * overdue) task was. Tasks with no person keep their date order.
     */
    private fun together(keys: List<String>, parts: Map<String, Int>, who: Map<String, String>): List<String> {
        val out = ArrayList<String>(keys.size)
        val placed = HashSet<String>()
        for (k in keys) {
            if (k in placed) continue
            val p = who[k].orEmpty()
            val part = parts[k] ?: 0
            val group = if (p.isEmpty()) listOf(k) else keys.filter { it !in placed && who[it] == p && (parts[it] ?: 0) == part }
            out += group
            placed += group
        }
        return out
    }

    /** "1 of 3": where a task is among the same person's tasks in its part (null when the person has just one). */
    fun personPlace(s: State, key: String): Pair<Int, Int>? {
        if (s.byPerson) return null
        val p = s.who[key].orEmpty().ifEmpty { return null }
        val part = s.parts[key] ?: 0
        val same = s.queue.filter { s.who[it] == p && (s.parts[it] ?: 0) == part }
        if (same.size < 2) return null
        return same.indexOf(key) + 1 to same.size
    }

    /** Review order: the 4 parts (false) or 👤 By person (true). Kept until changed. */
    fun byPerson(ctx: Context): Boolean = p(ctx).getBoolean("by_person", false)
    fun setByPerson(ctx: Context, on: Boolean) {
        p(ctx).edit().putBoolean("by_person", on).apply()
        reorder(ctx, on)
    }

    /** The order changed while a session is paused: what is left is sorted the new way (nothing done is lost). */
    private fun reorder(ctx: Context, byPerson: Boolean) {
        val s = init(ctx)
        if (!s.active || s.byPerson == byPerson || s.mode.startsWith("person:")) return
        val left = s.queue.drop(s.pos).mapNotNull { ReviewData.find(ctx, it) }
        if (left.isEmpty()) return
        val (parts, groups) = if (byPerson) arrangeByPerson(left) else left.associate { it.key to partOf(it.section) } to emptyList()
        val who = s.who + left.associate { it.key to personOf(it).replace(",", "").replace("=", "") }
        val sorted = left.map { it.key }.sortedBy { parts[it] ?: 0 }
        val queue = if (byPerson) sorted else together(sorted, parts, who)
        set(ctx, s.copy(queue = queue, pos = 0, back = 0, parts = parts, groups = groups, who = who))
    }

    /** 👤 By person: this person's name and number. */
    fun groupName(s: State, i: Int): String = s.groups.getOrNull(i)?.substringBefore('\t').orEmpty()
    fun groupNumber(s: State, i: Int): String = s.groups.getOrNull(i)?.substringAfter('\t', "").orEmpty()

    /** 👤 By person: what is still open for the current person, in order. */
    fun groupLeft(ctx: Context): List<ReviewItem> = groupKeys(init(ctx)).mapNotNull { ReviewData.find(ctx, it) }

    private fun groupKeys(s: State): List<String> {
        val g = currentPart(s)
        return s.queue.drop(s.pos).takeWhile { (s.parts[it] ?: 0) == g }
    }

    /** 👤 By person: a row was tapped out of order; it becomes the current one, so Done / New time act on it. */
    fun focus(ctx: Context, key: String) {
        val s = init(ctx)
        val i = s.queue.indexOf(key)
        if (i <= s.pos) return
        val q = s.queue.toMutableList()
        q.removeAt(i)
        q.add(s.pos, key)
        set(ctx, s.copy(queue = q))
    }

    /** 👤 By person: ⏭ Skip the rest of this person. */
    fun skipGroup(ctx: Context) {
        val s = init(ctx)
        val left = groupKeys(s).ifEmpty { listOfNotNull(s.current) }
        val next = s.copy(pos = s.pos + left.size, skipped = s.skipped + left, awaiting = "", awaitingAt = 0L)
        set(ctx, next)
        if (next.pos >= next.queue.size) finish(ctx)
    }

    /** The 4 parts of a session, in order: emoji and name. */
    val PARTS = listOf("✋" to "Needs you", "🔴" to "Late follow-ups", "☑" to "Late My tasks", "🕘" to "No date")

    fun partOf(section: ReviewSection): Int = when (section) {
        ReviewSection.REPLIED, ReviewSection.TEAM, ReviewSection.STUCK, ReviewSection.MORE_TIME, ReviewSection.MY_DEADLINE, ReviewSection.NEW_GIVEN, ReviewSection.SENT_BACK -> 0
        ReviewSection.OVERDUE, ReviewSection.DUE_TODAY -> 1
        ReviewSection.MY_LATE -> 2
        ReviewSection.SCHED_FU, ReviewSection.SCHED_MY -> 3
    }

    /** Per part: how many are behind you and how many there are, for the bars at the top. */
    fun partCounts(s: State): List<Pair<Int, Int>> = (if (s.byPerson) s.groups.indices else PARTS.indices).map { i ->
        val keys = s.queue.withIndex().filter { (s.parts[it.value] ?: 0) == i }
        keys.count { it.index < s.pos } to keys.size
    }

    fun currentPart(s: State): Int = s.current?.let { s.parts[it] } ?: 0

    /** Moves past items that were finished elsewhere meanwhile. Ends when nothing is left. */
    fun current(ctx: Context): ReviewItem? {
        var s = init(ctx)
        // ◀ Prev: a task already behind you, as it is now (done ones too, shown struck through).
        while (s.back > 0) {
            val key = s.viewing ?: break
            past(ctx, s, key)?.let { return it }
            s = s.copy(back = s.back - 1)
            set(ctx, s)
        }
        while (true) {
            val key = s.current ?: break
            val item = ReviewData.find(ctx, key)
            if (item != null) {
                val link = linkOf(item)
                if (link != 0L && s.links[key] != link) set(ctx, s.copy(links = s.links + (key to link)))
                return item
            }
            s = s.copy(pos = s.pos + 1)
            set(ctx, s)
        }
        if (s.status == Status.RUNNING) finish(ctx)
        return null
    }

    /** The follow-up an item belongs to (0 = none). */
    private fun linkOf(item: ReviewItem): Long = when (item.kind) {
        ReviewItem.Kind.CALL, ReviewItem.Kind.CALL_REVIEW -> ReminderStore.get(item.id)?.linkId ?: 0L
        ReviewItem.Kind.TEXT, ReviewItem.Kind.TEXT_REVIEW -> SmsStore.get(item.id)?.linkId ?: 0L
        ReviewItem.Kind.SCHED_FU -> ToScheduleStore.get(item.id)?.linkId ?: 0L
        else -> 0L
    }

    private fun callItem(r: Reminder, review: Boolean = false) = if (review)
        ReviewItem("cr:${r.id}", ReviewSection.REPLIED, ReviewItem.Kind.CALL_REVIEW, r.id, r.note.ifBlank { "Call back" }, r.title, r.number, r.doneAt, code = r.code)
    else ReviewItem("c:${r.id}", ReviewSection.OVERDUE, ReviewItem.Kind.CALL, r.id, r.note.ifBlank { "Call back" }, r.title, r.number, r.dueAt, code = r.code)

    private fun textItem(t: SmsReminder, review: Boolean = false) = ReviewItem(
        (if (review) "tr:" else "t:") + t.id, if (review) ReviewSection.REPLIED else ReviewSection.OVERDUE,
        if (review) ReviewItem.Kind.TEXT_REVIEW else ReviewItem.Kind.TEXT, t.id, t.message, t.title, t.number,
        t.taskDue.takeIf { it > 0L } ?: t.dueAt, code = t.code,
    )

    /**
     * A task behind you in this session, as it is now: still waiting (as in Review), handled (done, moved), or the
     * new follow-up that replaced it. Null when it is gone.
     */
    private fun past(ctx: Context, s: State, key: String): ReviewItem? {
        ReviewData.find(ctx, key)?.let { return it }
        val id = key.substringAfter(':').toLongOrNull() ?: return null
        val link = s.links[key] ?: 0L
        fun byLink(): ReviewItem? = FollowUps.call(link)?.let { callItem(it) } ?: FollowUps.text(link)?.let { textItem(it) }
        return when (key.substringBefore(':')) {
            "c" -> ReminderStore.get(id)?.let { callItem(it) } ?: byLink()
            "cr" -> ReminderStore.get(id)?.let { callItem(it, review = true) }
            "t" -> SmsStore.get(id)?.let { textItem(it) } ?: byLink()
            "tr" -> SmsStore.get(id)?.let { textItem(it, review = true) }
            "ml", "ms" -> MyTaskStore.get(id)?.let { t ->
                ReviewItem(key, if (t.timed) ReviewSection.MY_LATE else ReviewSection.SCHED_MY,
                    if (t.timed) ReviewItem.Kind.MY_TASK else ReviewItem.Kind.SCHED_MY, t.id, t.title,
                    if (t.hasPerson) t.personTitle else "", t.number, if (t.timed) t.dueAt else 0L, listOf("☑ My task"), lengthMin = t.durationMin)
            }
            "s" -> byLink()
            else -> null
        }
    }

    /** A task behind you that is finished: shown struck through with ↩ Reopen. */
    fun isDone(item: ReviewItem): Boolean = when (item.kind) {
        ReviewItem.Kind.CALL -> ReminderStore.get(item.id)?.done == true
        ReviewItem.Kind.CALL_REVIEW -> ReminderStore.get(item.id)?.let { it.done && !it.review } == true
        ReviewItem.Kind.TEXT, ReviewItem.Kind.TEXT_REVIEW -> SmsStore.get(item.id)?.done == true
        ReviewItem.Kind.MY_TASK, ReviewItem.Kind.SCHED_MY -> MyTaskStore.get(item.id)?.done == true
        ReviewItem.Kind.SCHED_FU -> false
    }

    /** ◀ Prev: one task back (past ones that are gone are passed over). */
    fun prev(ctx: Context) {
        var s = init(ctx)
        var b = s.back
        while (s.pos - b > 0) {
            b++
            if (past(ctx, s, s.queue[s.pos - b]) != null) {
                s = s.copy(back = b, awaiting = "", awaitingAt = 0L)
                set(ctx, s)
                return
            }
        }
    }

    /** Next ▶: one task forward, up to the live one (greyed there). */
    fun next(ctx: Context) {
        val s = init(ctx)
        if (s.back > 0) set(ctx, s.copy(back = s.back - 1, awaiting = "", awaitingAt = 0L))
    }

    fun canPrev(s: State): Boolean = s.view > 0

    fun upNext(ctx: Context, n: Int = 4): List<ReviewItem> {
        val s = init(ctx)
        return s.queue.drop(s.view + 1).asSequence().mapNotNull { ReviewData.find(ctx, it) }.take(n).toList()
    }

    private fun advance(ctx: Context, s: State) {
        // A task behind you handled again: it stays where it was in the queue, and you step forward one.
        if (s.back > 0) {
            set(ctx, s.copy(back = s.back - 1, awaiting = "", awaitingAt = 0L))
            return
        }
        val next = s.copy(pos = s.pos + 1, awaiting = "", awaitingAt = 0L)
        set(ctx, next)
        if (next.pos >= next.queue.size) finish(ctx)
    }

    fun markDone(ctx: Context) = init(ctx).let { advance(ctx, unskip(it).copy(done = it.done + 1)) }
    fun markNewTime(ctx: Context) = init(ctx).let { advance(ctx, unskip(it).copy(newTime = it.newTime + 1)) }

    /** A task behind you, skipped before, handled now: no longer counted as skipped. */
    private fun unskip(s: State): State {
        val k = s.viewing ?: return s
        return if (s.back > 0) s.copy(skipped = s.skipped - k, noAnswer = s.noAnswer - k, later = s.later - k) else s
    }
    fun skip(ctx: Context) = init(ctx).let { s ->
        if (s.back > 0) next(ctx) else advance(ctx, s.copy(skipped = s.skipped + listOfNotNull(s.current)))
    }

    /** Skip on a replied task: hidden from Review and sessions until the next review time, then back in Replied. */
    fun reviewLater(ctx: Context, item: ReviewItem) {
        val until = ReviewData.nextReviewAt(ctx)
        when (item.kind) {
            ReviewItem.Kind.CALL_REVIEW -> ReminderStore.reviewLater(item.id, until)
            ReviewItem.Kind.TEXT_REVIEW -> SmsStore.reviewLater(item.id, until)
            else -> {}
        }
        init(ctx).let { s -> advance(ctx, s.copy(later = s.later + item.key)) }
    }

    /** Call now: remember which item the call is about, so its outcome is read when you come back. */
    fun calling(ctx: Context, key: String) {
        val s = init(ctx)
        set(ctx, s.copy(awaiting = key, awaitingAt = System.currentTimeMillis()))
    }

    /**
     * Back from a call: Done or a new time move on; still due means no answer, so it goes to the end of the
     * queue for one more try, and after that it stays overdue.
     */
    fun settle(ctx: Context) {
        val s = init(ctx)
        val key = s.awaiting.ifEmpty { return }
        val now = System.currentTimeMillis()
        val id = key.substringAfter(':').toLongOrNull() ?: -1L
        val outcome = when {
            key.startsWith("c:") -> ReminderStore.get(id).let { r ->
                when {
                    r == null || r.done -> 1
                    r.dueAt > now + 30_000L -> 2
                    else -> 0
                }
            }
            key.startsWith("t:") -> SmsStore.get(id).let { t ->
                when {
                    // Changed to a call with a new time (Call later).
                    t == null -> 2
                    t.done || t.review == SmsReminder.Review.REPLIED -> 1
                    t.review == null && t.dueAt > now -> 2
                    else -> 0
                }
            }
            else -> 1
        }
        when (outcome) {
            1 -> advance(ctx, s.copy(done = s.done + 1))
            2 -> advance(ctx, s.copy(newTime = s.newTime + 1))
            else -> if (key !in s.tried && s.back == 0) {
                // No answer: once more at the end.
                val q = s.queue.toMutableList().apply { removeAt(s.pos); add(key) }
                set(ctx, s.copy(queue = q, tried = s.tried + key, awaiting = "", awaitingAt = 0L))
                if (s.pos >= q.size) finish(ctx)
            } else {
                advance(ctx, s.copy(noAnswer = s.noAnswer + key))
            }
        }
    }

    fun finish(ctx: Context) {
        cancelReminder(ctx)
        val s = init(ctx)
        set(ctx, s.copy(status = Status.ENDED, awaiting = ""))
        // The evening review (of everything, not one tab or person): today's numbers for the 📋 block.
        if (s.status != Status.ENDED && s.mode in WHOLE_DAY) runCatching {
            DayClose.onReviewFinished(ctx, s.done, s.newTime, (s.skipped + s.noAnswer + s.later).distinct().size)
        }
    }

    /** Closes the summary (or End from Home / the popup): back to no session. */
    fun clear(ctx: Context) {
        cancelReminder(ctx)
        set(ctx, State())
    }

    fun pause(ctx: Context) {
        val s = init(ctx)
        if (s.status != Status.RUNNING) return
        // No timed "resume?" popup (you are pulled away many times a day): the quiet notification and the Home
        // card wait, and the next review reminder picks the rest up.
        set(ctx, s.copy(status = Status.PAUSED, pausedAt = System.currentTimeMillis(), remindAt = 0L))
        showPausedNotification(ctx)
    }

    fun resume(ctx: Context) {
        val s = init(ctx)
        if (s.status != Status.PAUSED) return
        cancelReminder(ctx)
        // What became due while paused joins at the end, so your place doesn't jump.
        val added = ReviewData.queue(ctx, s.mode).filter { it.key !in s.queue }
        set(ctx, s.copy(
            status = Status.RUNNING, queue = s.queue + added.map { it.key }, pausedAt = 0L, remindAt = 0L,
            parts = s.parts + added.associate { it.key to partOf(it.section) },
            who = s.who + added.associate { it.key to personOf(it).replace(",", "").replace("=", "") },
        ))
    }

    fun remindLater(ctx: Context, minutes: Int = 15) {
        val s = init(ctx)
        if (s.status != Status.PAUSED) return
        val at = System.currentTimeMillis() + minutes * 60_000L
        set(ctx, s.copy(remindAt = at))
        armReminder(ctx, at)
        showPausedNotification(ctx)
    }

    /** After a restart: the paused notification comes back. */
    fun rearm(ctx: Context) {
        val s = init(ctx)
        if (s.status != Status.PAUSED) return
        showPausedNotification(ctx)
    }

    /** Undo on the session card: back to how the session was before that tap. */
    fun restore(ctx: Context, before: State) {
        if (init(ctx).day != before.day) return
        set(ctx, before)
    }

    /** The after-call popup closed: a call made from the session can now be read. */
    fun popupClosed(ctx: Context) = p(ctx).edit().putLong("popupClosedAt", System.currentTimeMillis()).commit()
    fun popupClosedAt(ctx: Context) = p(ctx).getLong("popupClosedAt", 0L)

    fun nextName(ctx: Context): String? {
        val s = init(ctx)
        val key = s.current ?: return null
        val item = ReviewData.find(ctx, key) ?: return null
        return listOf(item.title, item.person).filter { it.isNotBlank() }.joinToString(" · ")
    }

    // ---- Resume reminder ----

    private fun remindIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, REQ_REMIND,
        Intent(ctx, ReviewSessionReceiver::class.java).setAction(ACTION_REMIND).setData(Uri.parse("callback://session-remind")),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun armReminder(ctx: Context, at: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.setClockSafely(AlarmManager.AlarmClockInfo(at, openIntent(ctx, REQ_REMIND + 5)), remindIntent(ctx))
    }

    private fun cancelReminder(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).cancel(remindIntent(ctx))
        NotificationManagerCompat.from(ctx).cancel(NOTIF_ID)
    }

    fun openIntent(ctx: Context, req: Int, resume: Boolean = false): PendingIntent = PendingIntent.getActivity(
        ctx, req,
        Intent(ctx, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_SESSION)
            .putExtra(MainActivity.EXTRA_RESUME, resume)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    @SuppressLint("MissingPermission")
    private fun showPausedNotification(ctx: Context) {
        if (!Notifier.canNotify(ctx)) return
        Notifier.createChannels(ctx)
        Notify.createChannel(ctx)
        val s = init(ctx)
        val end = PendingIntent.getBroadcast(
            ctx, REQ_REMIND + 2,
            Intent(ctx, ReviewSessionReceiver::class.java).setAction(ACTION_END),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val b = NotificationCompat.Builder(ctx, Notify.CH_QUIET)
            .setSmallIcon(R.drawable.ic_stat_rb)
            .setContentTitle("Continue review · ${s.total - s.handled} left")
            .setContentText(nextName(ctx)?.let { "Next: $it" } ?: "Tap to resume")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent(ctx, REQ_REMIND + 3))
            .addAction(0, "Continue", openIntent(ctx, REQ_REMIND + 4, resume = true))
            .addAction(0, "End", end)
        NotificationManagerCompat.from(ctx).notify(NOTIF_ID, b.build())
    }

    /** The resume time came: the popup (or a loud notification when popups can't open). */
    @SuppressLint("MissingPermission")
    fun remind(ctx: Context) {
        val s = init(ctx)
        if (s.status != Status.PAUSED) return
        showPausedNotification(ctx)
        val popup = Intent(ctx, ReviewAlertActivity::class.java)
            .putExtra(ReviewAlertActivity.EXTRA_RESUME, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (Settings.canDrawOverlays(ctx)) {
            try {
                ctx.startActivity(popup)
                return
            } catch (e: Exception) {
                // The notification below instead.
            }
        }
        if (!Notifier.canNotify(ctx)) return
        val b = NotificationCompat.Builder(ctx, Notifier.bannerChannel(ctx))
            .setSmallIcon(R.drawable.ic_stat_rb)
            .setContentTitle("Resume your review session?")
            .setContentText("Paused · ${s.handled} of ${s.total} done")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent(ctx, REQ_REMIND + 6, resume = true))
        NotificationManagerCompat.from(ctx).notify(NOTIF_ID + 1, b.build())
    }
}

/**
 * How often a task was pushed on in review (a new time on a late one, Tomorrow same time or Leave for now at the
 * end). From 3 the task shows an orange "💤 Snoozed N×" tag, so the ones you keep avoiding stand out.
 */
object Held {
    const val SHOW_FROM = 3
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("review_held", Context.MODE_PRIVATE)

    /** One name per task, whichever list it is in (a replied call and its late call are the same task). */
    fun key(item: ReviewItem): String = when (item.kind) {
        ReviewItem.Kind.CALL, ReviewItem.Kind.CALL_REVIEW -> "c:${item.id}"
        ReviewItem.Kind.TEXT, ReviewItem.Kind.TEXT_REVIEW -> "t:${item.id}"
        ReviewItem.Kind.MY_TASK, ReviewItem.Kind.SCHED_MY -> "m:${item.id}"
        ReviewItem.Kind.SCHED_FU -> "s:${item.id}"
    }

    fun count(c: Context, item: ReviewItem): Int = p(c).getInt(key(item), 0)
    fun countCall(c: Context, id: Long): Int = p(c).getInt("c:$id", 0)
    fun countText(c: Context, id: Long): Int = p(c).getInt("t:$id", 0)
    fun countMine(c: Context, id: Long): Int = p(c).getInt("m:$id", 0)

    /** The tag text, or null below [SHOW_FROM]. */
    fun label(n: Int): String? = if (n >= SHOW_FROM) "💤 Snoozed ${n}×" else null

    /** One more push; the returned Undo takes it back. */
    fun push(c: Context, item: ReviewItem): () -> Unit {
        val k = key(item)
        val before = p(c).getInt(k, 0)
        p(c).edit().putInt(k, before + 1).apply()
        return { p(c).edit().putInt(k, before).apply() }
    }
}

/** The resume reminder alarm and End on the paused notification. */
class ReviewSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ReminderStore.init(context)
        SmsStore.init(context)
        when (intent.action) {
            ReviewSession.ACTION_REMIND -> ReviewSession.remind(context)
            ReviewSession.ACTION_END -> ReviewSession.clear(context)
        }
    }
}

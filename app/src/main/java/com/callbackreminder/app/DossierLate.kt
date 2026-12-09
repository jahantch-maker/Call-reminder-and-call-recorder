package com.callbackreminder.app

import android.content.Context
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.time.LocalDate

/**
 * 10 Dec (DG1-DG5) "Extra days to finish" a missed weekly, every-N-weeks or monthly dossier task. The office sets how
 * many working days on the website (Settings › Team Performance); daily tasks get none. In its extra days the SAME
 * task shows in Today at its own time with a red "1 day late" / "2 days late" / "Last day" chip and still rings; a tick
 * then counts as Late done. Off days and holidays don't use up a day (DG1); it stops the day before the next copy (DG2).
 */
object DossierLate {
    /** Working days per repeat type: weekly, every 2 weeks, every 3-4 weeks, monthly (0-10). */
    data class Extra(val w: Int = 4, val w2: Int = 4, val w34: Int = 4, val m: Int = 5)

    enum class Kind { DAILY, WEEKLY, MONTHLY }

    val extra = MutableStateFlow(Extra())
    private fun p(c: Context) = c.getSharedPreferences("dossier_late", Context.MODE_PRIVATE)

    /** The office's last values, kept on the phone so it works offline (S-OFFLINE). */
    fun load(c: Context) {
        val j = runCatching { JSONObject(p(c).getString("extra", "{}") ?: "{}") }.getOrNull() ?: return
        extra.value = Extra(j.optInt("w", 4), j.optInt("w2", 4), j.optInt("w34", 4), j.optInt("m", 5))
    }

    /** config/meeting › perf.extra, written by the website. */
    fun listen(c: Context, team: DocumentReference): ListenerRegistration {
        val ctx = c.applicationContext
        return team.collection("config").document("meeting").addSnapshotListener { s, _ ->
            val m = ((s?.get("perf") as? Map<*, *>)?.get("extra") as? Map<*, *>) ?: return@addSnapshotListener
            fun n(k: String, d: Int) = ((m[k] as? Number)?.toInt() ?: d).coerceIn(0, 10)
            val e = Extra(n("w", 4), n("w2", 4), n("w34", 4), n("m", 5))
            if (e == extra.value) return@addSnapshotListener
            extra.value = e
            p(ctx).edit().putString("extra", JSONObject(mapOf("w" to e.w, "w2" to e.w2, "w34" to e.w34, "m" to e.m)).toString()).apply()
            DossierStore.tasks.value.forEach { TaskAlarms.scheduleDossier(ctx, it) }
        }
    }

    fun kind(t: DossierTask): Kind = when {
        t.monthDay > 0 -> Kind.MONTHLY
        t.everyWeeks <= 1 && Integer.bitCount(t.days and Dossier.ALL_DAYS) >= 6 -> Kind.DAILY
        else -> Kind.WEEKLY
    }

    fun extraDays(t: DossierTask): Int {
        val e = extra.value
        return when (kind(t)) {
            Kind.DAILY -> 0
            Kind.MONTHLY -> e.m
            Kind.WEEKLY -> when { t.everyWeeks <= 1 -> e.w; t.everyWeeks == 2 -> e.w2; else -> e.w34 }
        }
    }

    private fun working(d: LocalDate) = !OffDays.isOff(d) && !DossierStore.isHoliday(d)

    /** A missed copy still open on [today]: its own [date], working [days] late, and whether today is its [last] day. */
    data class Late(val date: LocalDate, val days: Int, val last: Boolean) {
        val chip: String get() = if (last) "Last day" else if (days == 1) "1 day late" else "$days days late"
    }

    /** [t]'s missed copy that still shows on [today] (also when it was ticked today, struck through), or null. */
    fun lateOn(t: DossierTask, today: LocalDate): Late? {
        val n = extraDays(t)
        if (n <= 0 || t.isOn(today) || !working(today)) return null
        var d = today.minusDays(1)
        var k = 1
        repeat(40) {
            if (t.isOn(d)) {
                if (t.lateFirst(d) && DossierStore.record(t.id, d)?.done != true) return null
                val rec = DossierStore.record(t.id, d)
                if (rec?.done == true && dayOf(rec.doneAt) != today) return null
                if (DossierReasons.state(t.id, d) == DossierReasons.ACCEPTED) return null
                var next = today.plusDays(1)
                while (!working(next) && next.isBefore(today.plusDays(15))) next = next.plusDays(1)
                return Late(d, k, k >= n || t.isOn(next))
            }
            if (working(d)) k++
            if (k > n) return null
            d = d.minusDays(1)
        }
        return null
    }

    /** Ticking, un-ticking or a reason for [date] is still allowed after its day locked: it is in its extra days. */
    fun canStill(taskId: Long, date: LocalDate, now: Long = System.currentTimeMillis()): Boolean {
        val t = DossierStore.get(taskId) ?: return false
        return lateOn(t, Dossier.openDay(now))?.date == date
    }

    /** Working days from [date] to the day it was done (0 = its own day). */
    fun daysLate(t: DossierTask, date: LocalDate, doneAt: Long): Int {
        if (doneAt <= 0L) return 0
        val done = Dossier.openDay(doneAt)
        var d = date.plusDays(1)
        var k = 0
        while (!d.isAfter(done) && k < 60) { if (working(d)) k++; d = d.plusDays(1) }
        return k
    }

    /** A missed copy still has extra days left (not Missed yet on the website). */
    fun stillOpen(t: DossierTask, date: LocalDate, now: Long): Boolean = lateOn(t, Dossier.openDay(now))?.date == date

    private fun dayOf(ms: Long): LocalDate = Dossier.openDay(ms)
}

/**
 * 10 Dec (DG-P4) A dossier task's WHY-not-done reason goes to the person he reports to (no one: the owner), who
 * Accepts or Rejects it from Home › Needs you › 📋 Dossier reasons to check. Accepted = excused (counts nowhere);
 * Rejected or undecided = Not done. One document per block and day: teams/{t}/dosReasons/{uid_block_date}.
 */
object DossierReasons {
    const val ACCEPTED = "a"
    const val REJECTED = "r"

    data class Reason(
        val id: String, val uid: String, val name: String, val phone: String, val to: String, val block: String, val title: String,
        val date: String, val minute: Int, val endMinute: Int, val freq: String, val reason: String, val voice: Boolean, val at: Long,
        val state: String,
    ) {
        val first: String get() = Names.first(name) ?: name
    }

    /** Mine, by "block|date": their decision (for the website's score and for Extra days). */
    private val mine = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Waiting for my answer (I am the person they report to). */
    val toMe = MutableStateFlow<List<Reason>>(emptyList())

    private fun of(s: com.google.firebase.firestore.DocumentSnapshot) = Reason(
        s.id, s.getString("uid").orEmpty(), s.getString("name").orEmpty(), s.getString("phone").orEmpty(), s.getString("to").orEmpty(),
        s.getString("block").orEmpty(), s.getString("title").orEmpty(), s.getString("date").orEmpty(),
        (s.getLong("minute") ?: 0L).toInt(), (s.getLong("endMinute") ?: 0L).toInt(), s.getString("freq").orEmpty(),
        s.getString("reason").orEmpty(), s.getBoolean("voice") ?: false, s.getLong("at") ?: 0L, s.getString("state").orEmpty(),
    )

    fun listen(team: DocumentReference, me: String): List<ListenerRegistration> = listOf(
        team.collection("dosReasons").whereEqualTo("uid", me).addSnapshotListener { s, _ ->
            s ?: return@addSnapshotListener
            mine.value = s.documents.associate { "${it.getString("block")}|${it.getString("date")}" to it.getString("state").orEmpty() }
        },
        team.collection("dosReasons").whereEqualTo("to", me).addSnapshotListener { s, _ ->
            s ?: return@addSnapshotListener
            toMe.value = s.documents.map(::of).filter { it.state.isEmpty() && it.reason.isNotBlank() && it.uid != me }.sortedBy { it.date + it.minute }
        },
    )

    /** "a", "r" or "" (waiting / none) for a block's day on this phone. */
    fun state(localId: Long, date: LocalDate): String {
        val c = if (TeamRepo.activeNow) TeamRepo.ctx() else null
        val block = c?.let { TeamDossier.blockOf(it, localId) } ?: return ""
        return mine.value["$block|$date"].orEmpty()
    }

    /** His reason for a team block's day goes to his manager (blank: taken back). */
    fun send(c: Context, t: DossierTask, date: LocalDate, reason: String) {
        val block = TeamDossier.blockOf(c, t.id) ?: return
        val me = TeamRepo.me.value ?: return
        val team = TeamRepo.teamRef() ?: return
        val to = me.managers.firstOrNull() ?: TeamRepo.team.value?.ownerUid ?: return
        team.collection("dosReasons").document("${me.uid}_${block}_$date").set(
            mapOf(
                "uid" to me.uid, "name" to me.name, "phone" to me.phone, "to" to to, "block" to block, "title" to t.title,
                "date" to date.toString(), "minute" to t.minute, "endMinute" to t.endMinute, "freq" to t.frequency,
                "reason" to reason.trim(), "voice" to TeamDossier.sent(c, t.id, date, TeamDossier.VOICE),
                // No "state": an answer already given stays (only the person it went to writes it).
                "at" to System.currentTimeMillis(),
            ),
            SetOptions.merge(),
        )
    }

    fun decide(r: Reason, accept: Boolean) {
        val team = TeamRepo.teamRef() ?: return
        toMe.value = toMe.value.filter { it.id != r.id }
        team.collection("dosReasons").document(r.id)
            .update(mapOf("state" to if (accept) ACCEPTED else REJECTED, "by" to (TeamRepo.uid ?: ""), "decidedAt" to FieldValue.serverTimestamp()))
    }

    /** "Mon 7 Dec" for a yyyy-MM-dd day. */
    fun dayLabel(date: String): String = runCatching {
        LocalDate.parse(date).format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM"))
    }.getOrDefault(date)
}

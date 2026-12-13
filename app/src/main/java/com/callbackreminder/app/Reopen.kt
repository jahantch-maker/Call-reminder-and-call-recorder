package com.callbackreminder.app

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

/**
 * v0.44 ↩ Reopen: a task ticked done by mistake comes back, also long after its Undo bar has gone. When its old time
 * has already passed the caller asks for a new time first ([needsTime]), so it doesn't come back overdue at once.
 * A team task gets a "↩ Reopened" line on its Timeline, so the other person sees it is open again.
 */
object Reopen {
    fun needsTime(at: Long) = at > 0L && at <= System.currentTimeMillis()

    /**
     * 13 Dec (PHONE19) The team task you gave behind this call, once he marked it Done or you pressed Received ✓.
     * Reopening it means "not really done": it opens the Not done yet window, which sends the task back to him.
     */
    fun givenClosed(c: Context, callId: Long): TeamTask? {
        val r = ReminderStore.get(callId) ?: return null
        if (r.linkId == 0L || !TeamRepo.activeNow) return null
        val me = TeamRepo.uid ?: return null
        val tid = TeamLinks.map(c, "given").entries.firstOrNull { it.value == r.linkId.toString() }?.key ?: return null
        return TeamRepo.tasks.value.firstOrNull {
            it.id == tid && it.fromUid == me && it.toUid != me && !it.plot && (it.status == Team.DONE || it.status == Team.CHECKED)
        }
    }

    /** The given task waiting for its Not done yet window (shown over any screen by [ReopenGivenHost]). */
    val notDoneAsk = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /**
     * A follow-up's call: back to the to-call list, at [newAt] when given. False when it is a task you gave that is
     * done: the Not done yet window opens instead, and nothing changes until it is sent.
     */
    fun call(c: Context, id: Long, newAt: Long?): Boolean {
        givenClosed(c, id)?.let { notDoneAsk.value = it.id; return false }
        val r = ReminderStore.get(id) ?: return false
        if (newAt != null) ReminderStore.reschedule(id, newAt, "Reopened, new time") else ReminderStore.reopen(id)
        if (r.linkId != 0L) tellTeam(c, TeamLinks.map(c, "given").entries.firstOrNull { it.value == r.linkId.toString() }?.key)
        return true
    }

    /** A done text goes back to To review (it has no time of its own to ask for). */
    fun text(id: Long) = SmsStore.reopen(id)

    /** A My task: open again, at [newAt] when given. A task he got from the team opens again for the giver too (N10). */
    fun myTask(c: Context, id: Long, newAt: Long?) {
        if (!allowed(c, id)) return
        MyTaskStore.setDone(id, false)
        if (newAt != null) MyTaskStore.setDue(id, newAt)
        recvTask(c, id)?.let { TeamSync.reopenLater(c, it.id) }
    }

    /** The team task behind his My task, if any. */
    private fun recvTask(c: Context, id: Long): TeamTask? {
        val key = TeamLinks.map(c, "recv").entries.firstOrNull { it.value == id.toString() }?.key ?: return null
        return TeamRepo.tasks.value.firstOrNull { it.id == key }
    }

    /** N10 Not offered once the giver tapped Received ✓ (or the task is no longer his). */
    fun allowed(c: Context, myTaskId: Long): Boolean = recvTask(c, myTaskId)?.let { it.open || cloudDone(it) } ?: true

    /** Done in the cloud and not checked yet (a task he gave himself, e.g. in a meeting, closes at Done: it may reopen too). */
    fun cloudDone(t: TeamTask): Boolean = !t.plot && (t.status == Team.DONE || (t.status == Team.CHECKED && t.fromUid == t.toUid))

    private fun tellTeam(c: Context, teamTaskId: String?) {
        teamTaskId ?: return
        runCatching {
            if (!TeamRepo.activeNow) return
            TeamRepo.tasks.value.firstOrNull { it.id == teamTaskId }?.let { TeamRepo.note(it, "↩ Reopened") }
        }.onFailure { CrashLog.record(c, it, "Reopen · team line") }
    }
}

/** 13 Dec (PHONE19) Reopen on a done task you gave: the Not done yet window, over any screen. */
@androidx.compose.runtime.Composable
fun ReopenGivenHost() {
    val ask by Reopen.notDoneAsk.collectAsState()
    val tasks by TeamRepo.tasks.collectAsState()
    val id = ask ?: return
    val t = tasks.firstOrNull { it.id == id }
    if (t == null) {
        androidx.compose.runtime.LaunchedEffect(id) { Reopen.notDoneAsk.value = null }
        return
    }
    TeamNotDoneSheet(t, onDismiss = { Reopen.notDoneAsk.value = null })
}

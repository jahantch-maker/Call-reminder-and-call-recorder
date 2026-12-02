package com.callbackreminder.app

import android.content.Context
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * v0.48 Own My tasks for the team meeting. While the team is on, each person's own tasks (never 🔒 Private, never
 * the ones given by the team, which are already shared) go to teams/{team}/own/{uid}/tasks, where only he and the
 * owner can read them. Only what changed is written; a task made Private or deleted leaves the cloud.
 */
object OwnShare {
    /** Finished tasks older than this stay on the phone only. */
    private const val KEEP_DONE_DAYS = 120L

    private var job: Job? = null

    private fun p(c: Context) = c.getSharedPreferences("own_share", Context.MODE_PRIVATE)

    /** Something changed in My tasks (or the team just came on): write the differences a moment later. */
    fun changed(c: Context) {
        if (!TeamRepo.activeNow) return
        val app = c.applicationContext
        job?.cancel()
        job = TeamRepo.scope.launch {
            delay(3_000L)
            CrashLog.guard(app, "Own share") { push(app) }
        }
    }

    private fun push(c: Context) {
        val team = TeamRepo.teamId ?: return
        val uid = TeamRepo.uid ?: return
        if (!TeamRepo.activeNow) return
        val now = System.currentTimeMillis()
        val keepFrom = now - KEEP_DONE_DAYS * 86_400_000L
        val shared = MyTaskStore.items.value.filter { t ->
            !TeamLinks.isPrivate(c, t.id) && TeamLinks.teamTaskOfMyTask(c, t.id) == null && (!t.done || t.doneAt >= keepFrom)
        }
        val prefs = p(c)
        val key = "sent_$team/$uid"
        val sent = runCatching { org.json.JSONObject(prefs.getString(key, "{}") ?: "{}") }.getOrElse { org.json.JSONObject() }
        val col = FirebaseFirestore.getInstance().collection("teams").document(team).collection("own").document(uid).collection("tasks")
        val next = org.json.JSONObject()
        var batch = FirebaseFirestore.getInstance().batch()
        var n = 0
        fun flush() {
            if (n > 0) batch.commit()
            batch = FirebaseFirestore.getInstance().batch()
            n = 0
        }
        shared.forEach { t ->
            val doc = docOf(t)
            val sig = doc.toString().hashCode().toString()
            next.put(t.id.toString(), sig)
            if (sent.optString(t.id.toString()) == sig) return@forEach
            batch.set(col.document(t.id.toString()), doc + ("updatedAt" to now))
            if (++n >= 400) flush()
        }
        // Gone from the shared set: deleted, made 🔒 Private, or old.
        sent.keys().forEach { id ->
            if (!next.has(id)) {
                batch.delete(col.document(id))
                // v0.65.6 its notes leave the cloud too (they stay on the phone).
                col.document(id).collection("notes").get().addOnSuccessListener { s -> s.documents.forEach { it.reference.delete() } }
                if (++n >= 400) flush()
            }
        }
        flush()
        prefs.edit().putString(key, next.toString()).apply()
    }

    private fun docOf(t: MyTask): Map<String, Any> = mapOf(
        "title" to t.title,
        "person" to t.personTitle,
        "createdAt" to t.createdAt,
        "dueAt" to t.dueAt,
        // v0.59 the block's length, for the website's Team Performance calendar.
        "durationMin" to t.length,
        "firstDueAt" to (t.firstDueAt.takeIf { it > 0L } ?: t.dueAt),
        "moves" to t.moves,
        "done" to t.done,
        "doneAt" to t.doneAt,
        "reasons" to t.reasons.map { mapOf("at" to it.at, "r" to it.reason, "k" to it.kind, "o" to it.outside, "n" to it.note) },
        "events" to t.events.takeLast(40).map { mapOf("at" to it.at, "text" to it.text) },
    )
}

/**
 * v0.65.6 Notes on an own My task (typed, 📷 photo, 🎤 voice) go up with the task, for the website's Timeline:
 * teams/{team}/own/{uid}/tasks/{id}/notes/{at}. Never for a 🔒 Private task or a team task.
 * 2 Dec: notes on a follow-up ("l:<link>") go up too, to teams/{team}/own/{uid}/fus/{link}/notes/{at}.
 * Only notes added from these versions on; taking a note away (Undo) takes it off the website too.
 */
object OwnNotes {
    private fun col(c: Context, key: String): CollectionReference? {
        if (!TeamRepo.activeNow) return null
        val team = TeamRepo.teamId ?: return null
        val uid = TeamRepo.uid ?: return null
        val own = FirebaseFirestore.getInstance().collection("teams").document(team).collection("own").document(uid)
        // shortcut: a deleted follow-up's notes stay in the cloud (the website no longer lists it); clean up if storage grows.
        if (key.startsWith("l:")) return key.drop(2).toLongOrNull()?.let { own.collection("fus").document(it.toString()).collection("notes") }
        if (!key.startsWith("m:")) return null
        val id = key.drop(2).toLongOrNull() ?: return null
        if (TeamLinks.isPrivate(c, id) || TeamLinks.teamTaskOfMyTask(c, id) != null) return null
        return own.collection("tasks").document(id.toString()).collection("notes")
    }

    /** True when a new note on this task will also show on the website. */
    fun shared(c: Context, key: String) = col(c, key) != null

    fun add(c: Context, key: String, n: TaskNote, bytes: ByteArray?) {
        val col = col(c, key) ?: return
        val doc = mutableMapOf<String, Any>(
            "at" to n.at, "kind" to n.kind, "text" to n.text, "durMs" to n.durMs, "wave" to n.wave,
            "fromName" to (TeamRepo.me.value?.name ?: ""),
        )
        if (bytes != null) doc["data"] = Blob.fromBytes(bytes)
        col.document(n.at.toString()).set(doc)
    }

    fun remove(c: Context, key: String, at: Long) {
        col(c, key)?.document(at.toString())?.delete()
    }
}

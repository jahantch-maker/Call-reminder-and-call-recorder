package com.callbackreminder.app

import android.content.Context
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 22 Dec (PHONE41) All of the app's data lives online too, like Google Tasks: every task row (calls, texts, My tasks,
 * To schedule, the archive, 🔒 Private too), every setting and list, and the Timeline's photos and voice notes, under
 * teams/{t}/data/{uid} (only he can read it, not the owner). The phone's own database stays the one the app works on, so
 * everything works offline; Firestore keeps the changes and sends them when the internet comes back.
 *
 * - First time on a phone that already has data: everything goes up once, quietly ([seed]).
 * - Signing in on a new phone: everything comes back by itself, no Restore ([bringBack]).
 * - One phone at a time: the newest phone takes over and the older one signs out by itself (its data is already online).
 * Call recordings stay on the phone. The nightly cloud backup stays, for emergencies.
 */
object CloudData {
    private const val TAG = "CloudData"
    /** This phone's own state: never backed up, never restored (it must not travel to another phone). */
    const val STATE = "cloud_data"
    private const val FILES = "task_notes"

    private fun st(c: Context) = c.getSharedPreferences(STATE, Context.MODE_PRIVATE)
    private fun seeded(c: Context) = st(c).getBoolean("seeded", false)

    /** Android's id for this app on this phone (a restore never copies it). */
    fun device(c: Context): String =
        Settings.Secure.getString(c.contentResolver, Settings.Secure.ANDROID_ID).orEmpty().ifEmpty { "phone" }

    /** His online space (works in the background too: the team id and sign-in are kept on the phone). */
    private fun home(): com.google.firebase.firestore.DocumentReference? {
        val t = TeamRepo.teamId ?: return null
        val u = TeamRepo.uid ?: return null
        return FirebaseFirestore.getInstance().collection("teams").document(t).collection("data").document(u)
    }

    private fun fileRef(name: String) =
        FirebaseStorage.getInstance().reference.child("teams/${TeamRepo.teamId}/mine/${TeamRepo.uid}/$FILES/$name")

    private lateinit var appCtx: Context
    private var started = false
    private var watch: ListenerRegistration? = null

    /** From app start: sync starts whenever he is an active team member on this phone (also right after signing in). */
    fun init(c: Context) {
        TeamRepo.scope.launch { TeamRepo.me.collect { if (it?.active == true) start(c) } }
    }

    /** Starts the sync once per run of the app. */
    fun start(c: Context) {
        appCtx = c.applicationContext
        if (TeamRepo.me.value?.active != true) return
        val home = home() ?: return
        if (started) return
        started = true
        TeamRepo.scope.launch {
            runCatching {
                val cloud = home.get().await()
                if (!seeded(appCtx)) {
                    if (cloud.getLong("seededAt") != null && bringBack(appCtx, home)) return@launch
                    seed(appCtx, home)
                } else if (cloud.getLong("seededAt") == null) {
                    // The app closed before the first copy finished: its writes still go up from Firestore's queue.
                    home.set(mapOf("seededAt" to System.currentTimeMillis()), SetOptions.merge())
                }
                // Only seed / bring back make this the phone in use: a plain restart never takes it back from a newer phone.
                watchOtherPhone(home)
                tick(appCtx)
            }.onFailure { started = false; Log.w(TAG, "start", it) }
        }
    }

    // ---------------------------------------------------------------- up

    /** Db.write mirrors each change here (only once this phone is online-synced, so a new phone never sends half a copy). */
    fun onRows(c: Context, table: String, changed: List<Pair<Long, String>>, gone: Collection<Long>) {
        if (!seeded(c) || table.startsWith("recordings")) return
        val home = home() ?: return
        val rows = home.collection("rows")
        val ops = changed.map { (id, json) -> { b: com.google.firebase.firestore.WriteBatch -> b.set(rows.document("$table~$id"), mapOf("t" to table, "i" to id, "j" to json)); Unit } } +
            gone.map { id -> { b: com.google.firebase.firestore.WriteBatch -> b.delete(rows.document("$table~$id")); Unit } }
        // Firestore takes at most 500 writes at once; offline they wait in its queue and go when online.
        ops.chunked(400).forEach { part -> FirebaseFirestore.getInstance().batch().also { b -> part.forEach { it(b) } }.commit() }
        tickSoon(c)
    }

    private var tickJob: Job? = null

    /** Settings, lists, Dossier and Timeline notes live in the phone's settings files: sent a few seconds after a change. */
    fun tickSoon(c: Context) {
        if (!seeded(c)) return
        tickJob?.cancel()
        tickJob = TeamRepo.scope.launch { delay(3000L); tick(c) }
    }

    /** Sends every settings file that changed since the last time, and every Timeline photo / voice note not sent yet. */
    fun tick(c: Context) {
        if (!seeded(c)) return
        val home = home() ?: return
        val s = st(c)
        val sent = s.getStringSet("prefsHash", emptySet())!!.associate { it.substringBefore('=') to it.substringAfter('=') }.toMutableMap()
        val prefs = Backup.prefsJson(c)
        prefs.keys().forEach { name ->
            if (name == STATE || name == "recordings") return@forEach   // call recordings stay on the phone (P2)
            val v = prefs.getJSONObject(name).toString()
            val h = v.hashCode().toString()
            if (sent[name] == h) return@forEach
            // shortcut: one document per settings file (1 MB cap); split it into parts if a file ever grows past ~900 KB.
            if (v.length > 900_000) { Log.w(TAG, "$name too big to send"); return@forEach }
            home.collection("prefs").document(name).set(mapOf("v" to v))
            sent[name] = h
        }
        s.edit().putStringSet("prefsHash", sent.map { "${it.key}=${it.value}" }.toSet()).apply()
        sendFiles(c)
    }

    private fun sendFiles(c: Context) {
        val dir = File(c.filesDir, FILES)
        val done = st(c).getStringSet("files", emptySet())!!
        dir.listFiles().orEmpty().filter { it.isFile && it.name !in done }.forEach { f ->
            fileRef(f.name).putFile(Uri.fromFile(f)).addOnSuccessListener {
                synchronized(this) { st(c).edit().putStringSet("files", st(c).getStringSet("files", emptySet())!! + f.name).apply() }
            }
        }
    }

    /** First time on this phone: everything already here goes up once, in the background. */
    private suspend fun seed(c: Context, home: com.google.firebase.firestore.DocumentReference) {
        val col = home.collection("rows")
        // Under Db's lock: the copy and the switch-on happen together, so a change made meanwhile goes up after it, never before.
        val commits = synchronized(Db) {
            val rows = Db.export(c).optJSONArray("rows") ?: JSONArray()
            st(c).edit().putBoolean("seeded", true).remove("prefsHash").commit()
            (0 until rows.length()).map { rows.getJSONObject(it) }.filter { !it.getString("t").startsWith("recordings") }.chunked(400).map { part ->
                FirebaseFirestore.getInstance().batch().also { b ->
                    part.forEach { r -> b.set(col.document("${r.getString("t")}~${r.getLong("i")}"), mapOf("t" to r.getString("t"), "i" to r.getLong("i"), "j" to r.getString("j"))) }
                }.commit()
            }
        }
        // Refused (e.g. online rules not published yet): switch off again, so the whole copy goes up on the next try.
        runCatching { commits.forEach { it.await() } }.onFailure { st(c).edit().putBoolean("seeded", false).commit(); throw it }
        tick(c)
        home.set(mapOf("seededAt" to System.currentTimeMillis(), "device" to device(c), "deviceAt" to System.currentTimeMillis()), SetOptions.merge()).await()
    }

    // ---------------------------------------------------------------- down

    /**
     * New phone (or one cleared): his tasks, settings and Timeline files come back from online, then the app restarts.
     * Returns false when there was nothing to bring back.
     */
    private suspend fun bringBack(c: Context, home: com.google.firebase.firestore.DocumentReference): Boolean {
        val rows = home.collection("rows").get().await().documents
        val prefs = home.collection("prefs").get().await().documents
        if (rows.isEmpty() && prefs.isEmpty()) return false
        val all = JSONObject()
        prefs.forEach { d -> d.getString("v")?.let { all.put(d.id, JSONObject(it)) } }
        val arr = JSONArray()
        rows.forEach { d -> arr.put(JSONObject().put("t", d.getString("t")).put("i", d.getLong("i")).put("j", d.getString("j"))) }
        val file = File(c.cacheDir, "cloud-data.json").apply { writeText(JSONObject().put("prefs", all).put("db", JSONObject().put("rows", arr).put("meta", JSONObject())).toString()) }
        // shortcut: changes an old phone made offline and sends after this moment reach the cloud but not this phone;
        // fine while one phone is used at a time (PHONE41 P4).
        val err = Backup.restore(c, Uri.fromFile(file))
        file.delete()
        if (err != null) { Log.w(TAG, "bring back: $err"); return false }
        // Timeline photos and voice notes: the ones online come down into the phone again.
        val dir = File(c.filesDir, FILES).apply { mkdirs() }
        val names = runCatching { fileRef("x").parent!!.listAll().await().items }.getOrDefault(emptyList())
        names.forEach { ref -> runCatching { ref.getFile(File(dir, ref.name)).await() } }
        st(c).edit().putBoolean("seeded", true).putStringSet("files", names.map { it.name }.toSet()).remove("prefsHash").apply()
        home.set(mapOf("device" to device(c), "deviceAt" to System.currentTimeMillis()), SetOptions.merge()).await()
        Backup.clearWiped(c)
        Backup.restartApp(c)
        return true
    }

    // ---------------------------------------------------------------- one phone at a time

    private fun watchOtherPhone(home: com.google.firebase.firestore.DocumentReference) {
        watch?.remove()
        watch = home.addSnapshotListener { snap, _ ->
            val doc = snap ?: return@addSnapshotListener
            val other = doc.getString("device") ?: return@addSnapshotListener
            if (other == device(appCtx) || doc.metadata.hasPendingWrites()) return@addSnapshotListener
            watch?.remove()
            watch = null
            TeamRepo.scope.launch {
                // Everything still waiting goes up first; then this phone is cleared (it is all on the new phone).
                runCatching { FirebaseFirestore.getInstance().waitForPendingWrites().await() }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    Toast.makeText(appCtx, "Signed in on another phone: signed out here. Your tasks are safe online.", Toast.LENGTH_LONG).show()
                }
                started = false
                TeamRepo.signOutHere {
                    Backup.wipeAll(appCtx)
                    Backup.restartApp(appCtx)
                }
            }
        }
    }

    /** Whether his data is already online (then a new phone gets it by itself and needs no backup question). */
    suspend fun hasLive(): Boolean = runCatching { home()?.get()?.await()?.getLong("seededAt") != null }.getOrDefault(false)

    /** Sign-out or a takeover: forget this phone's sync state (the settings file is cleared with the rest). */
    fun stop() {
        watch?.remove()
        watch = null
        started = false
    }
}

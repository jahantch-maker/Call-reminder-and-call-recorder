package com.callbackreminder.app

import android.content.Context
import android.net.Uri
import android.provider.Settings
import android.util.Base64
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * v0.49 Emergency cloud backup for Rafiq Builders members. At the nightly backup, when the phone is charging and online,
 * the whole app data (tasks including 🔒 Private, Dossier, settings, SMS schedules, voice notes) goes up under his own
 * space in Firebase; the last 7 nights stay. Call recordings are never included. Only he can read it (the rules give the
 * owner no access). A new phone offers "Restore last night's backup?" after sign-in. The phone's own backup is unchanged.
 */
object CloudBackup {
    private const val KEEP = 7
    private const val CHUNK = 600_000 // characters of base64 per Firestore document (limit 1 MB)

    private fun nights(t: String, u: String) =
        FirebaseFirestore.getInstance().collection("teams").document(t).collection("backups").document(u).collection("nights")

    /** Whether this phone is in a Rafiq Builders seat (the only people who back up to the cloud). */
    private fun eligible(): Boolean {
        val me = TeamRepo.me.value ?: return false
        return me.active && TeamRepo.teamId != null && TeamRepo.uid != null
    }

    private const val KEY_LAST = "cloud_backup_last"
    private const val KEY_ERROR = "cloud_backup_error"
    private const val NO_CHARGE_AFTER = 48 * 3_600_000L

    /** When the last night reached the cloud (0 = never on this phone). */
    fun lastAt(ctx: Context): Long = AppSettings.getString(ctx, KEY_LAST).toLongOrNull() ?: 0L
    /** Why the last try failed ("" when it worked). */
    fun lastError(ctx: Context): String = AppSettings.getString(ctx, KEY_ERROR)

    /**
     * Asks for tonight's upload: runs when the phone is charging and online. Called by the nightly backup.
     * 27 Nov: after 2 days without an upload (a phone that never charges at night) it goes up once online, charging or not.
     */
    fun request(ctx: Context) {
        if (!eligible()) return
        val charging = System.currentTimeMillis() - lastAt(ctx) < NO_CHARGE_AFTER
        val req = OneTimeWorkRequestBuilder<CloudBackupWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresCharging(charging).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("cloud_backup", ExistingWorkPolicy.REPLACE, req)
    }

    /** Uploads tonight's backup, then removes nights older than the last 7. Returns null when it worked. */
    suspend fun upload(ctx: Context, dayName: String? = null): String? = try {
        val t = TeamRepo.teamId ?: return "Not in a team"
        val u = TeamRepo.uid ?: return "Not signed in"
        val raw = Backup.export(ctx).toString().toByteArray(Charsets.UTF_8)
        val zipped = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(raw) } }.toByteArray()
        val text = Base64.encodeToString(zipped, Base64.NO_WRAP)
        // 22 Dec (PHONE40) Each phone names its own nights, so two phones never write over each other's night.
        val day = dayName ?: "${LocalDate.now()}~${dev(ctx)}"
        val parts = text.chunked(CHUNK)
        val col = nights(t, u)
        parts.forEachIndexed { i, part -> col.document("$day-${i.toString().padStart(3, '0')}").set(mapOf("day" to day, "i" to i, "data" to part)).await() }
        // The index of the night goes last: a half-written night is never offered for restore.
        col.document(day).set(mapOf("day" to day, "parts" to parts.size, "at" to System.currentTimeMillis(), "bytes" to raw.size, "dev" to dev(ctx))).await()
        if (dayName != null) {
            // The sign-out save must be confirmed by the server before anything is erased from the phone.
            val back = col.document(day).get(Source.SERVER).await()
            if ((back.getLong("parts") ?: 0L).toInt() != parts.size) throw IllegalStateException("Couldn't confirm the save")
        }
        // This phone's last 7 nights stay, and the newest night of every other phone (an old phone's last good backup is
        // never pushed out by a new, nearly empty one). The sign-out save stays until it is used.
        val docs = col.get().await().documents
        val index = docs.filter { it.getLong("parts") != null }
        val mine = dev(ctx)
        val keep = index.filter { it.getString("dev") == mine }.mapNotNull { it.getString("day") }.sortedDescending().take(KEEP).toSet() +
            index.filter { it.getString("dev") != mine }.groupBy { it.getString("dev") }.values.mapNotNull { l -> l.mapNotNull { it.getString("day") }.maxOrNull() } + OUT
        docs.filter { it.getString("day") !in keep }.forEach { it.reference.delete().await() }
        val now = System.currentTimeMillis()
        AppSettings.setString(ctx, KEY_LAST, now.toString())
        AppSettings.setString(ctx, KEY_ERROR, "")
        // For the website's Team page: "Last backup" per person, and how much of the free storage backups use.
        FirebaseFirestore.getInstance().collection("teams").document(t).collection("members").document(u)
            .update(mapOf("backupAt" to now, "backupBytes" to text.length.toLong()))
        null
    } catch (e: Exception) {
        (e.message?.takeIf { it.isNotBlank() } ?: "Cloud backup failed").also { AppSettings.setString(ctx, KEY_ERROR, it) }
    }

    /** This phone's own id for its nights (Android's id for this app on this phone; a restore never copies it). */
    private fun dev(ctx: Context): String =
        Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID).orEmpty().take(8).ifEmpty { "phone" }

    /**
     * The night to bring back on this phone: the sign-out save if there is one, else the newest complete night made by
     * another phone (this phone's own nights hold nothing new). Its day and when it was made, or null when there is none.
     */
    suspend fun latest(ctx: Context): Pair<String, Long>? = try {
        val t = TeamRepo.teamId
        val u = TeamRepo.uid
        if (t == null || u == null) null
        else {
            val docs = nights(t, u).whereGreaterThan("parts", 0).get().await().documents
            val mine = dev(ctx)
            (docs.firstOrNull { it.getString("day") == OUT } ?: docs.filter { it.getString("dev") != mine }.maxByOrNull { it.getLong("at") ?: 0L })
                ?.let { d -> d.getString("day")?.let { it to (d.getLong("at") ?: 0L) } }
        }
    } catch (e: Exception) {
        null
    }

    /** Every complete night in the cloud, newest first: its day name and when it was made. Empty when there is none. */
    suspend fun available(): List<Pair<String, Long>> = try {
        val t = TeamRepo.teamId
        val u = TeamRepo.uid
        if (t == null || u == null) emptyList()
        else nights(t, u).whereGreaterThan("parts", 0).get().await().documents
            .mapNotNull { d -> d.getString("day")?.let { it to (d.getLong("at") ?: 0L) } }.sortedByDescending { it.second }
    } catch (e: Exception) {
        emptyList()
    }

    /** The day name of the save made at sign-out. */
    const val SIGN_OUT_DAY = "signout"

    private const val OUT = "signout"

    /** The save made when he signs out: null when it is safely online, else why not (then nothing is erased). */
    suspend fun saveForSignOut(ctx: Context): String? = try {
        kotlinx.coroutines.withTimeout(90_000L) { upload(ctx, OUT) }
    } catch (e: Exception) {
        "No internet, so nothing was saved. Try again when you are online."
    }

    /** Removes the sign-out save once it has been used (or turned down). */
    suspend fun deleteSignOut() {
        runCatching {
            val t = TeamRepo.teamId ?: return
            val u = TeamRepo.uid ?: return
            kotlinx.coroutines.withTimeoutOrNull(8000L) {
                nights(t, u).get().await().documents.filter { it.getString("day") == OUT }.forEach { it.reference.delete().await() }
            }
        }
    }

    /** Downloads that night and puts everything back; the app then restarts. Returns null when it worked. */
    suspend fun restore(ctx: Context, day: String): String? = try {
        restoreOrThrow(ctx, day)
    } catch (e: Exception) {
        e.message?.takeIf { it.isNotBlank() } ?: "Couldn't restore"
    }

    private suspend fun restoreOrThrow(ctx: Context, day: String): String? {
        val t = TeamRepo.teamId ?: return "Not in a team"
        val u = TeamRepo.uid ?: return "Not signed in"
        val col = nights(t, u)
        val index = col.document(day).get().await()
        val n = (index.getLong("parts") ?: 0L).toInt()
        if (n <= 0) return "That backup is not complete"
        val sb = StringBuilder()
        for (i in 0 until n) {
            val d = col.document("$day-${i.toString().padStart(3, '0')}").get().await()
            sb.append(d.getString("data") ?: return "Part ${i + 1} of the backup is missing")
        }
        val zipped = Base64.decode(sb.toString(), Base64.NO_WRAP)
        val json = GZIPInputStream(ByteArrayInputStream(zipped)).use { it.readBytes() }
        val file = File(ctx.cacheDir, "cloud-restore.json").apply { writeBytes(json) }
        val err = Backup.restore(ctx, Uri.fromFile(file))
        file.delete()
        if (err == null) {
            if (day == OUT) deleteSignOut()
            Backup.clearWiped(ctx)
            Backup.restartApp(ctx)
        }
        return err
    }
}

/** The nightly upload: waits until the phone is charging and online. */
class CloudBackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val err = runCatching { CloudBackup.upload(applicationContext) }.getOrElse { it.message }
        return if (err == null) Result.success() else Result.retry()
    }
}

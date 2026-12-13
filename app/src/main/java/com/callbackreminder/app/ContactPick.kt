package com.callbackreminder.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.provider.ContactsContract
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 📇 Contacts with no "Open with" popup (29 Nov N13, again 5 Dec Q2: on a Samsung S25 the Android popup still
 * showed, with no Always / Just once). Order: the app you chose before → Samsung Contacts by name → the only
 * contacts app → our own "Open contacts with" list (phone contacts apps only, never TeraBox and the like), and the
 * pick is remembered. Long-press 📇 Contacts to choose again. Each app is opened by its package name, so Android
 * never asks. If nothing works: the normal Android popup, as before.
 */
object ContactPick {
    private const val SAMSUNG = "com.samsung.android.app.contacts"
    private val KNOWN = listOf(SAMSUNG, "com.google.android.contacts", "com.android.contacts")
    private fun base() = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
    private fun prefs(c: Context) = c.getSharedPreferences("contact_pick", Context.MODE_PRIVATE)

    /**
     * Phone contacts apps that can pick a number: (package, name). 13 Dec (PHONE26) only real contacts apps: they must
     * also open contacts (a Contacts launcher or the contacts list). MIUI's File Manager answers PICK too and was listed.
     */
    fun apps(c: Context): List<Pair<String, String>> = runCatching {
        val pm = c.packageManager
        val sys = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
        val real = (pm.queryIntentActivities(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CONTACTS), 0) +
            pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI), 0))
            .map { it.activityInfo.packageName }.toSet()
        pm.queryIntentActivities(base(), 0)
            .filter { it.activityInfo.packageName in KNOWN || ((it.activityInfo.applicationInfo.flags and sys) != 0 && it.activityInfo.packageName in real) }
            .distinctBy { it.activityInfo.packageName }
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .sortedBy { (p, _) -> KNOWN.indexOf(p).let { i -> if (i < 0) 99 else i } }
    }.getOrDefault(emptyList())

    private fun tryOpen(launcher: ActivityResultLauncher<Intent>, pkg: String): Boolean = try {
        launcher.launch(base().setPackage(pkg)); true
    } catch (_: ActivityNotFoundException) { false } catch (_: SecurityException) { false } catch (_: IllegalStateException) { false }

    fun keep(c: Context, pkg: String) = prefs(c).edit().putString("app", pkg).apply()

    /** 13 Dec (PHONE26) The remembered app gave back no contact: forget it, so next time asks again. */
    fun noContact(c: Context) = prefs(c).edit().remove("app").apply()

    /** Opens contacts; returns the apps to choose from when there are several and none is known yet. */
    fun launch(c: Context, launcher: ActivityResultLauncher<Intent>, choose: ((List<Pair<String, String>>) -> Unit)? = null) {
        // A remembered app that is no longer a real contacts app (PHONE26) is forgotten.
        prefs(c).getString("app", null)?.let { if (it in apps(c).map { a -> a.first } && tryOpen(launcher, it)) return else noContact(c) }
        val apps = apps(c)
        val names = apps.map { it.first }
        if ((SAMSUNG in names || names.isEmpty()) && tryOpen(launcher, SAMSUNG)) return
        if (apps.size == 1 && tryOpen(launcher, apps[0].first)) return
        if (apps.size > 1 && choose != null) { choose(apps); return }
        if (apps.isEmpty() && KNOWN.drop(1).any { tryOpen(launcher, it) }) return
        apps.firstOrNull()?.let { if (tryOpen(launcher, it.first)) return }
        try { launcher.launch(base()) } catch (_: ActivityNotFoundException) {}
    }
}

/**
 * The 📇 Contacts button's two actions: [open] (tap) and [rechoose] (long-press), with our own "Open contacts with"
 * list when needed.
 */
internal class ContactPickState(val open: () -> Unit, val rechoose: () -> Unit)

@Composable
internal fun rememberContactPick(launcher: ActivityResultLauncher<Intent>): ContactPickState {
    val ctx = LocalContext.current
    var list by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    list?.let { apps ->
        AlertDialog(
            onDismissRequest = { list = null },
            title = { Text("Open contacts with") },
            text = {
                Column {
                    if (apps.isEmpty()) Text("No contacts app found", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    apps.forEach { (pkg, name) ->
                        Text(
                            name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.fillMaxWidth().clickable {
                                list = null
                                ContactPick.keep(ctx, pkg)
                                ContactPick.launch(ctx, launcher)
                            }.padding(vertical = 12.dp),
                        )
                    }
                    Text("Remembered. Long-press 📇 Contacts to change it.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = { list = null }) { Text("Cancel") } },
        )
    }
    return remember(launcher) {
        ContactPickState(
            open = { ContactPick.launch(ctx, launcher) { list = it } },
            rechoose = { list = ContactPick.apps(ctx) },
        )
    }
}

package com.callbackreminder.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * v0.49.1 "Sign out on this phone". Someone in the team: everything is saved online first, then cleared from this phone;
 * signing in again (here or on a new phone) offers to bring it all back. Nobody in a team yet: plain sign-out.
 */
@Composable
fun TeamSignOut(inTeam: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var ask by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    TextButton(
        onClick = { if (inTeam) { problem = null; ask = true } else TeamRepo.signOut() },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Sign out on this phone") }

    if (ask) {
        AlertDialog(
            onDismissRequest = { if (!busy) ask = false },
            title = { Text("Sign out?") },
            text = {
                Column {
                    Text("Your tasks (also Private ones), Dossier and settings are saved online first, then cleared from this phone. Sign in again, here or on a new phone, and everything comes back by itself. Call recordings stay on this phone.")
                    problem?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxWidth()) }
                    if (busy) Text("Saving online… keep the app open.")
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    busy = true
                    problem = null
                    scope.launch {
                        val err = CloudBackup.saveForSignOut(ctx)
                        if (err != null) {
                            problem = err
                            busy = false
                        } else {
                            TeamRepo.signOut {
                                Backup.wipeAll(ctx)
                                Backup.restartApp(ctx)
                            }
                        }
                    }
                }) { Text(if (busy) "Please wait" else "Save and sign out") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { ask = false }) { Text("Cancel") } },
        )
    }
}

/**
 * After signing in on a new phone or one cleared at sign-out: the app asks once "Bring back your tasks from <date>?".
 * 22 Dec (PHONE40) It always asks, even when team tasks already arrived (it used to skip silently unless the app was empty).
 */
@Composable
fun TeamRestoreOffer() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var night by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        // A phone that never saved a cloud backup of its own (new, or cleared) and was never asked.
        val fresh = Backup.wiped(ctx) || (!Backup.restoredOnce(ctx) && !Backup.declined(ctx) && (Backup.isEmpty(ctx) || CloudBackup.lastAt(ctx) == 0L))
        // 22 Dec (PHONE41) Data already online comes back by itself (CloudData): no backup question then.
        if (fresh && !CloudData.hasLive()) night = CloudBackup.latest(ctx)
    }

    val n = night ?: return
    AlertDialog(
        onDismissRequest = {},
        title = { Text(if (busy) "Bringing your tasks back…" else "Bring back your tasks?") },
        text = {
            Column {
                Text(if (busy) "Your saved tasks, Dossier and settings are coming back. The app will restart. Please keep it open."
                    else "A backup of your tasks, Dossier and settings from ${Fmt.dueLabel(n.second)} is saved online. Bring it back to this phone? Tasks from the team come back either way.")
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                problem = null
                scope.launch {
                    val err = CloudBackup.restore(ctx, n.first)
                    if (err != null) { problem = err; busy = false }
                }
            }) { Text(if (problem != null) "Try again" else "Bring back") }
        },
        dismissButton = {
            if (!busy) TextButton(onClick = { Backup.declineOffer(ctx); night = null }) { Text("Not now") }
        },
    )
}

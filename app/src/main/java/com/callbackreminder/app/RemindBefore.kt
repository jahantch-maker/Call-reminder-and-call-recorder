package com.callbackreminder.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * 5 Dec (pending-list Q6) "Remind me before": one set of chips for both task windows (My task and follow-up), up
 * to 5, any minutes, hours or days. Edited with ✎ in the window (not in Settings, not on web). Starts as
 * 10 min · 30 min · 1 hour · 3 hours · 1 day.
 */
internal object RemindSet {
    const val MAX = 5
    private val DEFAULT = listOf(10, 30, 60, 180, 1440)
    private fun prefs(c: Context) = c.getSharedPreferences("task_window", Context.MODE_PRIVATE)
    fun get(c: Context): List<Int> =
        prefs(c).getString("remind_set", null)?.split(',')?.mapNotNull { it.toIntOrNull() }?.filter { it > 0 }?.takeIf { it.isNotEmpty() } ?: DEFAULT
    fun put(c: Context, set: List<Int>) = prefs(c).edit().putString("remind_set", set.distinct().sorted().take(MAX).joinToString(",")).apply()
}

/**
 * The Remind me before chips for a task at [target] (its time, or his deadline). Chips longer than the time left
 * are hidden, and a picked one that becomes too long is taken off by itself. Ends with ✎ to edit the set.
 */
@Composable
internal fun RemindBeforeChips(target: Long, picked: List<Int>, onChange: (List<Int>) -> Unit) {
    val ctx = LocalContext.current
    var set by remember { mutableStateOf(RemindSet.get(ctx)) }
    var editing by remember { mutableStateOf(false) }
    // The clock moves on while the window is open: check again every half minute.
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    fun fits(m: Int) = target - m * 60_000L > now
    LaunchedEffect(target, now, picked) {
        val keep = picked.filter { fits(it) }
        if (keep.size != picked.size) onChange(keep)
    }
    // An older task can hold a time that is not in the set (e.g. 2 hours): it still shows, picked.
    val shown = (set + picked).distinct().sorted().filter { fits(it) }
    BrownChips(shown.map { TaskAlarms.beforeLabel(it) to (it in picked) } + ("✎" to false)) { i ->
        if (i == shown.size) editing = true
        else {
            val m = shown[i]
            onChange(if (m in picked) picked - m else (picked + m).sorted())
        }
    }
    if (shown.isEmpty()) Text("Too close to the time for a reminder", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp))
    if (editing) RemindSetDialog(set, onDismiss = { editing = false }) { s -> RemindSet.put(ctx, s); set = RemindSet.get(ctx); editing = false }
}

/** ✎ Edit the Remind me before chips: ✕ takes one off, a number + Minutes / Hours / Days adds one (5 at most). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RemindSetDialog(initial: List<Int>, onDismiss: () -> Unit, onSave: (List<Int>) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var set by remember { mutableStateOf(initial) }
    var num by remember { mutableStateOf("") }
    var unit by remember { mutableIntStateOf(1) } // 0 min, 1 hours, 2 days
    val mult = listOf(1, 60, 1440)
    val add = (num.toIntOrNull() ?: 0) * mult[unit]
    val canAdd = set.size < RemindSet.MAX && add in 1..(30 * 1440) && add !in set
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remind me before") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Your chips (up to ${RemindSet.MAX}). Used in My tasks and follow-ups.", fontSize = 13.sp, color = cs.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    set.forEach { m ->
                        Text(
                            TaskAlarms.beforeLabel(m) + "  ✕", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1,
                            modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(PickBrown)
                                .clickable { set = set - m }.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
                if (set.size < RemindSet.MAX) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = num, onValueChange = { v -> num = v.filter { it.isDigit() }.take(3) },
                            label = { Text("How many") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(110.dp),
                        )
                        TextButton(enabled = canAdd, onClick = { set = (set + add).sorted(); num = "" }) { Text("＋ Add") }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Minutes", "Hours", "Days").forEachIndexed { i, l ->
                            val on = unit == i
                            Text(
                                l, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                                color = if (on) cs.onPrimary else cs.onSurface,
                                modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) cs.primary else cs.surface)
                                    .border(1.5.dp, if (on) cs.primary else cs.outlineVariant, RoundedCornerShape(14.dp))
                                    .clickable { unit = i }.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                } else Text("5 is the most: ✕ one to add another", fontSize = 12.sp, color = cs.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(enabled = set.isNotEmpty(), onClick = { onSave(set) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

package com.callbackreminder.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * 29 Nov (M8, M13) Points for the next meeting. Anyone the website allows ("New point for next meeting button on his phone",
 * Settings › Phone app settings; until set, everyone) notes a point here. It waits in the next meeting's step "Today's points"
 * with his name (teams/{t}/points, src "phone"). The meeting makes it a task, adds it to the notes or moves it on.
 */
object MeetingPoints {
    data class Point(val id: String, val text: String, val at: Long)

    private fun coll() = TeamRepo.teamId?.let { FirebaseFirestore.getInstance().collection("teams").document(it).collection("points") }

    fun canAdd(me: TeamMember?): Boolean = me != null && me.active && me.can("meetPoint", true)

    /** Saves one point; null = saved, else what went wrong. */
    suspend fun save(me: TeamMember, text: String): String? {
        val c = coll() ?: return "Not in a team yet"
        val data = mapOf("text" to text.trim(), "src" to "phone", "by" to me.uid, "byName" to me.name, "at" to System.currentTimeMillis(),
            "status" to "open", "moves" to 0, "parks" to emptyList<Any>())
        return runCatching { c.add(data).await(); null }.getOrElse { it.message ?: "Could not save. Check the internet and try again." }
    }

    /** His own points still waiting for a meeting, newest first. */
    fun listen(uid: String, onChange: (List<Point>) -> Unit): ListenerRegistration? =
        coll()?.whereEqualTo("by", uid)?.addSnapshotListener { s, _ ->
            onChange(s?.documents.orEmpty().filter { it.getString("status") == "open" }
                .map { Point(it.id, it.getString("text").orEmpty(), it.getLong("at") ?: 0L) }.sortedByDescending { it.at })
        }
}

/** Settings › MEETINGS › New point for next meeting: a lilac row right under New plot file (M8 phone row). */
@Composable
fun MeetingPointSettingsGroup(onOpen: () -> Unit) {
    val me by TeamRepo.me.collectAsState()
    if (!MeetingPoints.canAdd(me)) return
    val dark = LocalDarkTheme.current
    val lilac = CardColours.PALETTE.first { it.name == "Lavender" }
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ChipHeading("MEETINGS", modifier = Modifier.padding(start = 4.dp))
        Card(
            onClick = onOpen,
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = lilac.fill(dark)),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.border(1.dp, lilac.edge(dark).copy(alpha = 0.6f), RoundedCornerShape(18.dp)),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(lilac.edge(dark).copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                    Text("🤝", fontSize = 17.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("New point for next meeting", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = lilac.ink(dark))
                    Text("Something to discuss in the meeting", fontSize = 12.5.sp, color = lilac.ink(dark).copy(alpha = 0.8f), maxLines = 1)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = cs.onSurfaceVariant)
            }
        }
    }
}

/** One text box and Save; his saved points show below until a meeting handles them. */
@Composable
fun MeetingPointScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val dark = LocalDarkTheme.current
    val lilac = CardColours.PALETTE.first { it.name == "Lavender" }
    val scope = rememberCoroutineScope()
    val me by TeamRepo.me.collectAsState()
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var waiting by remember { mutableStateOf<List<MeetingPoints.Point>>(emptyList()) }
    DisposableEffect(me?.uid) {
        val reg = me?.uid?.let { uid -> MeetingPoints.listen(uid) { waiting = it } }
        onDispose { reg?.remove() }
    }
    val ready = text.isNotBlank() && me != null && !busy

    fun save() {
        val m = me ?: return
        busy = true
        problem = null
        scope.launch {
            val r = MeetingPoints.save(m, text)
            busy = false
            if (r == null) {
                text = ""
                android.widget.Toast.makeText(ctx, "Point saved for the next meeting", android.widget.Toast.LENGTH_SHORT).show()
            } else problem = r
        }
    }

    Scaffold(
        containerColor = cs.background,
        bottomBar = {
            Column(Modifier.background(cs.background).safeBottomPadding()) {
                HorizontalDivider(color = cs.surfaceVariant)
                Button(
                    onClick = { save() }, enabled = ready,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp).height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                ) { Text(if (busy) "Saving…" else "Save", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                Text(
                    problem ?: "Needs internet",
                    color = if (problem != null) cs.error else cs.onSurfaceVariant, fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // The same header as every Settings page.
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                Text("New point for next meeting", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            OutlinedTextField(
                value = text, onValueChange = { text = it.take(500) },
                label = { Text("What should we discuss?") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            Text("It shows in the next meeting with your name. You can type or use voice typing.", fontSize = 13.sp, color = cs.onSurfaceVariant)
            if (waiting.isNotEmpty()) {
                ChipHeading("YOUR POINTS WAITING", modifier = Modifier.padding(start = 4.dp, top = 6.dp))
                waiting.forEach { p ->
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(10.dp)).background(lilac.fill(dark)),
                    ) {
                        Box(Modifier.width(4.dp).fillMaxHeight().background(lilac.edge(dark)))
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                            Text(p.text, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, color = lilac.ink(dark))
                            Text("Added " + TeamUi.shortWhen(p.at), fontSize = 12.sp, color = lilac.ink(dark).copy(alpha = 0.75f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}


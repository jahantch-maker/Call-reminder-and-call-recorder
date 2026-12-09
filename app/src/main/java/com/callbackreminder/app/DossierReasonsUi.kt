package com.callbackreminder.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * 10 Dec (DG-P4) Home › Needs you › 📋 Dossier reasons to check: each missed dossier task with the reason (and voice
 * note) its person sent; ✓ Accept = not counted, ✗ Reject = Not done (−5). Closes by itself when none are left.
 */
@Composable
fun DossierReasonsScreen(onClose: () -> Unit) {
    val list by DossierReasons.toMe.collectAsState()
    LaunchedEffect(list.isEmpty()) { if (list.isEmpty()) onClose() }
    val cs = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        KeepAppScale {
            Column(Modifier.fillMaxSize().background(cs.background).statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                    Text("📋 Dossier reasons to check", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2)
                }
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(list, key = { it.id }) { r -> ReasonCard(r) }
                }
            }
        }
    }
}

@Composable
private fun ReasonCard(r: DossierReasons.Reason) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var voice by remember(r.id) { mutableStateOf<Pair<ByteArray, Long>?>(null) }
    LaunchedEffect(r.id, r.voice) {
        if (r.voice) TeamDossier.fetchProof(r.uid, r.block, r.date, TeamDossier.VOICE) { b, _, ms -> if (b != null) voice = b to ms }
    }
    Surface(shape = RoundedCornerShape(16.dp), color = cs.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(r.title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            TeamChipsRow(listOf(
                RowChip(r.freq, ChipTone.MUTED),
                RowChip("Missed · ${DossierReasons.dayLabel(r.date)} · ${Dossier.timeLabel(r.minute)}", ChipTone.RED),
                RowChip("👤 ${r.first}", ChipTone.BLUE),
            ))
            Box(Modifier.fillMaxWidth().background(Tones.amber.bg, RoundedCornerShape(12.dp)).padding(horizontal = 11.dp, vertical = 8.dp)) {
                Column {
                    Text("Reason from ${r.first}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Tones.amber.fg)
                    Text("“${r.reason}”", fontSize = 14.sp, color = cs.onSurface)
                }
            }
            voice?.let { (b, ms) -> VoicePlayer("dr:${r.id}", b, ms, TeamMedia.waveFor(ms), cs.onSurface) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { DossierReasons.decide(r, true) }, modifier = Modifier.weight(1f).heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Tones.green.bg, contentColor = Tones.green.fg)) { Text("✓ Accept", fontWeight = FontWeight.Bold, maxLines = 1) }
                Button(onClick = { DossierReasons.decide(r, false) }, modifier = Modifier.weight(1f).heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Tones.red.bg, contentColor = Tones.red.fg)) { Text("✗ Reject", fontWeight = FontWeight.Bold, maxLines = 1) }
                if (r.phone.isNotBlank()) Button(onClick = { dial(ctx, r.phone) }, modifier = Modifier.weight(1f).heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Tones.blue.bg, contentColor = Tones.blue.fg)) { Text("📞 Call", fontWeight = FontWeight.Bold, maxLines = 1) }
            }
            Text("Accept = not counted in the score. Reject = Not done (−5).", fontSize = 12.sp, color = cs.onSurfaceVariant)
        }
    }
}

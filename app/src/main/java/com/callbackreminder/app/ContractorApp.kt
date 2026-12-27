package com.callbackreminder.app

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** 27 Dec A contractor's whole app: My demands with his cards on top, the shop, and a card's Timeline. Nothing of the office. */
@Composable
fun ContractorApp(openTabKey: Int, openScreens: () -> List<Int>) {
    var page by rememberSaveable { mutableIntStateOf(Screen.MY_DEMANDS) }
    val home = { page = Screen.MY_DEMANDS }
    val ask by TeamUi.request.collectAsState()
    LaunchedEffect(ask) {
        if (ask == TeamUi.TIMELINE) page = Screen.TEAM_TIMELINE
        if (ask != null) TeamUi.request.value = null
    }
    LaunchedEffect(openTabKey) { if (openTabKey > 0) page = if (Screen.TEAM_TIMELINE in openScreens()) Screen.TEAM_TIMELINE else Screen.MY_DEMANDS }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    // "Your sand is ready" must reach him.
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) allow.launch(Manifest.permission.POST_NOTIFICATIONS) }
    BackHandler(enabled = page != Screen.MY_DEMANDS, onBack = home)
    Surface(color = MaterialTheme.colorScheme.background) {
        when (page) {
            Screen.STORE_SHOP -> StoreShopScreen(onBack = home, onMyDemands = home, onSent = home)
            Screen.TEAM_TIMELINE -> TeamTimelineScreen(onBack = home)
            else -> MyDemandsScreen(onBack = null, onNew = { page = Screen.STORE_SHOP })
        }
    }
}

/** On the sign-in screen: his WhatsApp number, then he waits until the office presses Allow on the website. */
@Composable
internal fun ContractorSignIn(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val answer by TeamRepo.conAnswer.collectAsState()
    var typed by rememberSaveable { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { if (TeamRepo.contractorAsking) TeamRepo.contractorWait(ctx) }
    if (answer == "wait" || answer == "ok") {
        Surface(shape = RoundedCornerShape(14.dp), color = Tones.amber.bg, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(if (answer == "ok") "Opening…" else "Call the office to allow you", color = Tones.amber.fg, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("Your number is sent. When the office presses Allow, the app opens by itself. You do this only once on this phone.", color = Tones.amber.fg, fontSize = 14.sp, lineHeight = 19.sp)
            }
        }
        TextButton(onClick = { TeamRepo.contractorStop() }) { Text("Use another number") }
        return
    }
    val send = {
        val wa = PhoneNo.save("PK", PhoneNo.clean("PK", typed))
        if (wa.isNullOrEmpty()) msg = "Write the full number, like 0300 1234567."
        else { msg = null; scope.launch { msg = TeamRepo.contractorIn(ctx, wa) } }
    }
    Text("Your WhatsApp number", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(typed, { typed = it.take(18) }, placeholder = { Text("0300 1234567") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
    (msg ?: answer)?.let { Text(it, color = cs.error, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) }
    Spacer(Modifier.height(12.dp))
    Button(onClick = { send() }, enabled = typed.isNotBlank(), modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5))) { Text("Continue", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
    TextButton(onClick = { TeamRepo.contractorStop(); onClose() }) { Text("I am in the office team") }
}

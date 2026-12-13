package com.callbackreminder.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext

/**
 * The 🎤 in note and message boxes (Settings › Voice typing; 27 Nov N5: on to start with, Urdu first). It uses the
 * phone's own voice engine (Google), so English and Urdu both work; the words show in the box as he speaks (7 Dec PH2).
 */
object VoiceTyping {
    enum class Lang(val label: String, val tag: String) {
        URDU("Urdu", "ur-PK"),
        ENGLISH("English", "en-US"),
    }

    private var on: MutableState<Boolean>? = null

    private fun p(c: Context) = c.getSharedPreferences("voice_typing", Context.MODE_PRIVATE)

    /** 27 Nov (N5) Every phone switches it on once with this update; after that his own choice stays. */
    private const val ON_ONCE = "on_once"

    fun state(c: Context): MutableState<Boolean> = on ?: run {
        val pr = p(c)
        if (!pr.getBoolean(ON_ONCE, false)) pr.edit().putBoolean("on", true).putBoolean(ON_ONCE, true).apply()
        mutableStateOf(pr.getBoolean("on", true))
    }.also { on = it }

    fun setEnabled(c: Context, value: Boolean) {
        p(c).edit().putBoolean("on", value).apply()
        state(c).value = value
    }

    fun lang(c: Context): Lang =
        p(c).getString("lang", null)?.let { s -> Lang.values().firstOrNull { it.name == s } } ?: Lang.URDU

    fun setLang(c: Context, l: Lang) = p(c).edit().putString("lang", l.name).apply()

    fun summary(c: Context): String = if (state(c).value) "On · ${lang(c).label}" else "Off"

    fun intent(c: Context): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak now")
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang(c).tag)
}

/**
 * A trailing mic for a text box when voice typing is on (null when it's off). What you say is added
 * to the end of [current].
 */
@Composable
fun voiceMic(current: String, small: Boolean = false, onText: (String) -> Unit): (@Composable () -> Unit)? {
    val ctx = LocalContext.current
    val on by VoiceTyping.state(ctx)
    if (!on) return null
    return { VoiceMicButton(current, small, onText) }
}

/**
 * [small]: 40 dp, the same size as the other buttons inside a message box (@), so the gaps are equal.
 * 7 Dec PH2: no Google popup. The words go into the box live while he speaks (the same Google voice engine, in the
 * app), so nothing is lost when he taps elsewhere. It keeps listening across short pauses; tap the red 🎤 to stop, or
 * it stops by itself after a few seconds of silence. Phones without that engine (or when it fails) get the old popup.
 */
@Composable
private fun VoiceMicButton(current: String, small: Boolean, onText: (String) -> Unit) {
    val ctx = LocalContext.current
    val now by rememberUpdatedState(current)
    val done by rememberUpdatedState(onText)
    var listening by remember { mutableStateOf(false) }
    val rec = remember { arrayOfNulls<SpeechRecognizer>(1) }
    val base = remember { arrayOf("") }       // the box's text before the words being heard now
    val stopped = remember { booleanArrayOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val heard = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        if (!heard.isNullOrEmpty()) done(if (now.isBlank()) heard else now.trimEnd() + " " + heard)
    }
    fun popup() = try {
        launcher.launch(VoiceTyping.intent(ctx))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "Voice typing isn't available on this phone", Toast.LENGTH_SHORT).show()
    }
    fun release() { rec[0]?.destroy(); rec[0] = null; listening = false }
    DisposableEffect(Unit) { onDispose { rec[0]?.destroy(); rec[0] = null } }
    val last = remember { arrayOf("") }       // the text we last put in the box
    val heardNow = remember { arrayOf("") }   // the words of the sentence being heard now
    /** The box's text with these words added (shown at once), or the text as it was when nothing was heard. */
    fun put(heard: String?): String {
        // 13 Dec (PHONE27) He typed or deleted by hand while it listens: new words go after his text, not over it.
        if (now != last[0]) {
            base[0] = if (heardNow[0].isNotEmpty() && now.trimEnd().endsWith(heardNow[0])) now.trimEnd().removeSuffix(heardNow[0]).trimEnd() else now
            last[0] = now
        }
        val h = heard?.trim().orEmpty()
        if (h.isEmpty()) return base[0]
        heardNow[0] = h
        val all = if (base[0].isBlank()) h else base[0].trimEnd() + " " + h
        last[0] = all
        done(all)
        return all
    }
    fun listen(r: SpeechRecognizer, from: String) {
        base[0] = from
        last[0] = from
        heardNow[0] = ""
        r.startListening(VoiceTyping.intent(ctx).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
    }
    fun start() {
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) { popup(); return }
        val r = runCatching { SpeechRecognizer.createSpeechRecognizer(ctx) }.getOrNull() ?: run { popup(); return }
        stopped[0] = false
        r.setRecognitionListener(object : RecognitionListener {
            override fun onPartialResults(b: Bundle?) { if (rec[0] === r) put(b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()) }
            override fun onResults(b: Bundle?) {
                if (rec[0] !== r) return
                val all = put(b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull())
                // A short pause ends one sentence: listen on for the next, until he taps 🎤.
                if (stopped[0] || rec[0] !== r) release() else listen(r, all)
            }
            override fun onError(error: Int) {
                if (rec[0] !== r) return
                release()
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_CLIENT -> Unit   // silence, or stopped
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Toast.makeText(ctx, "Allow the microphone for RB360 to use voice typing", Toast.LENGTH_LONG).show()
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> Toast.makeText(ctx, "Voice typing is busy. Try again.", Toast.LENGTH_SHORT).show()
                    else -> popup()   // no internet, language not on this phone…: the phone's own voice typing
                }
            }
            override fun onReadyForSpeech(p: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(v: Float) = Unit
            override fun onBufferReceived(b: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(t: Int, b: Bundle?) = Unit
        })
        rec[0] = r
        listening = true
        listen(r, now)
    }
    // 13 Dec (PHONE27) The box was emptied or sent while it listens: the mic stops at once and late words are dropped
    // (they used to bring the sent text back).
    LaunchedEffect(current) {
        if (rec[0] != null && current.isBlank() && current != last[0]) { stopped[0] = true; release() }
    }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) start() else Toast.makeText(ctx, "Allow the microphone for RB360 to use voice typing", Toast.LENGTH_LONG).show()
    }
    IconButton(onClick = {
        when {
            listening -> { stopped[0] = true; rec[0]?.stopListening() }   // the last words still arrive
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> start()
            else -> askMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }, modifier = if (small) Modifier.size(40.dp) else Modifier) {
        if (listening) Box(Modifier.size(30.dp).background(Color(0xFFE5484D), CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Mic, contentDescription = "Stop voice typing", tint = Color.White, modifier = Modifier.size(18.dp))
        } else Icon(Icons.Rounded.Mic, contentDescription = "Voice typing", tint = MaterialTheme.colorScheme.primary)
    }
}

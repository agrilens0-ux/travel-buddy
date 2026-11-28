package com.travelmate.app.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable

/** Reads text aloud in a language. Returns a function that gives back an error message, or null when it spoke. */
@Composable
fun rememberSpeaker(): (String, String) -> String? {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val tts = androidx.compose.runtime.remember { arrayOfNulls<android.speech.tts.TextToSpeech>(1) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        tts[0] = android.speech.tts.TextToSpeech(ctx) { }
        onDispose { tts[0]?.shutdown(); tts[0] = null }
    }
    return speak@{ text, code ->
        val engine = tts[0] ?: return@speak "Speech is not ready yet. Try again in a moment."
        val r = engine.setLanguage(java.util.Locale(code))
        if (r == android.speech.tts.TextToSpeech.LANG_MISSING_DATA || r == android.speech.tts.TextToSpeech.LANG_NOT_SUPPORTED)
            "No voice for this language on the phone. Install one in Settings > Text-to-speech."
        else {
            engine.setSpeechRate(if (ChatUi.slow) 0.7f else 1.0f)          // "speak slowly" helps people who are not used to your accent
            engine.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "tm"); null
        }
    }
}

/** Whether the phone has a voice for [code]: null while checking, then true or false. Lets a screen warn before you are stuck. */
@Composable
fun rememberTtsReady(code: String): androidx.compose.runtime.State<Boolean?> {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val state = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Boolean?>(null) }
    androidx.compose.runtime.DisposableEffect(code) {
        state.value = null
        val holder = arrayOfNulls<android.speech.tts.TextToSpeech>(1)
        holder[0] = android.speech.tts.TextToSpeech(ctx) { status ->
            state.value = if (status != android.speech.tts.TextToSpeech.SUCCESS) false
            else (holder[0]?.isLanguageAvailable(java.util.Locale(code)) ?: android.speech.tts.TextToSpeech.LANG_NOT_SUPPORTED) >= android.speech.tts.TextToSpeech.LANG_AVAILABLE
        }
        onDispose { holder[0]?.shutdown(); holder[0] = null }
    }
    return state
}

/**
 * Speak instead of typing. Opens the phone's own speech dialog (with its normal microphone indicator),
 * so listening is always visible, and returns what was heard. Returns a function to call on a mic tap.
 */
@Composable
fun rememberVoiceInput(prompt: String = "Speak now", onResult: (String) -> Unit, onError: (String) -> Unit = {}): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let(onResult)
        }
    }
    return {
        try {
            launcher.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            )
        } catch (e: ActivityNotFoundException) {
            onError("This phone has no speech recognition app. Install or update the Google app.")
        }
    }
}

package com.example.parkinglotnavigation.util

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/** 导航语音播报，基于系统 TTS，无需额外依赖 */
class VoiceGuidance(context: Context) {

    private var engine: TextToSpeech? = null
    private var ready = false
    private var failed = false
    private var pendingText: String? = null

    init {
        val appContext = context.applicationContext
        engine = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = engine?.setLanguage(Locale.CHINA)
                ready = result != TextToSpeech.LANG_MISSING_DATA &&
                    result != TextToSpeech.LANG_NOT_SUPPORTED
                val text = pendingText
                pendingText = null
                if (ready && text != null) speak(text)
            } else {
                failed = true
            }
        }
    }

    fun speak(text: String) {
        if (failed) return
        val tts = engine
        if (tts == null) {
            failed = true
            return
        }
        if (!ready) {
            pendingText = text
            return
        }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nav-${System.currentTimeMillis()}")
    }

    fun shutdown() {
        engine?.stop()
        engine?.shutdown()
        engine = null
        ready = false
    }
}

@Composable
fun rememberVoiceGuidance(): VoiceGuidance {
    val context = LocalContext.current
    val guidance = remember { VoiceGuidance(context) }
    DisposableEffect(guidance) {
        onDispose { guidance.shutdown() }
    }
    return guidance
}

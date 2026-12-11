package com.example.player

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

class TtsSpeaker(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null

    /**
     * The engine is bound on the first word he asks to hear, not when the app starts. Binding it
     * at launch added a service start to every cold start for something most sessions never use.
     */
    private fun ensureEngine() {
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                tts?.setSpeechRate(0.85f)
                ready = true
                pending?.let { word ->
                    pending = null
                    tts?.speak(word, TextToSpeech.QUEUE_FLUSH, null, "jy_word_${System.currentTimeMillis()}")
                }
            }
        }
    }

    fun speakWord(text: String, rate: Float = 0.85f) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        ensureEngine()
        if (!ready) {
            // The engine takes a moment to bind; speak this word as soon as it is up.
            pending = clean
            return
        }
        tts?.setSpeechRate(rate.coerceIn(0.5f, 1.4f))
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "jy_word_${System.currentTimeMillis()}")
    }

    fun shutdown() {
        ready = false
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}

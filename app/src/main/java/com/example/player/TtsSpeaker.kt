package com.example.player

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

class TtsSpeaker(context: Context) {

    private var tts: TextToSpeech? = null
    private var ready = false

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                tts?.setSpeechRate(0.85f)
                ready = true
            }
        }
    }

    fun speakWord(text: String, rate: Float = 0.85f) {
        val clean = text.trim()
        if (clean.isEmpty() || !ready) return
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

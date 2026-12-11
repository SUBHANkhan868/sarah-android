package com.subhan.sarah.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Thin wrapper around Android's SpeechRecognizer. All calls MUST happen on the main thread.
 * One recognizer instance is created per listening session and destroyed afterwards.
 */
class SpeechInput(context: Context) {

    interface Listener {
        fun onRms(level: Float) {}
        fun onPartial(text: String) {}
        fun onFinal(text: String)
        fun onError(code: Int)
    }

    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null

    val isAvailable: Boolean get() = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun start(languageTag: String, listener: Listener) {
        stop()
        val r = SpeechRecognizer.createSpeechRecognizer(appContext)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onRmsChanged(rmsdB: Float) {
                if (recognizer !== r) return
                // rmsdB is roughly -2..10 -> normalise to 0..1
                listener.onRms(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (recognizer !== r) return
                val t = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!t.isNullOrBlank()) listener.onPartial(t)
            }

            override fun onResults(results: Bundle?) {
                if (recognizer !== r) return
                val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                release(r)
                if (t.isBlank()) listener.onError(SpeechRecognizer.ERROR_NO_MATCH) else listener.onFinal(t)
            }

            override fun onError(error: Int) {
                if (recognizer !== r) return
                release(r)
                listener.onError(error)
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
        }
        r.startListening(intent)
    }

    /** Ask the recognizer to finish and deliver what it has heard so far. */
    fun finish() {
        recognizer?.stopListening()
    }

    /** Abort and destroy without delivering results. */
    fun stop() {
        val r = recognizer ?: return
        recognizer = null
        try {
            r.cancel()
            r.destroy()
        } catch (_: Exception) {
        }
    }

    private fun release(r: SpeechRecognizer) {
        if (recognizer === r) recognizer = null
        try {
            r.destroy()
        } catch (_: Exception) {
        }
    }
}

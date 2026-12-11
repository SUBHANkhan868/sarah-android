package com.subhan.sarah.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.subhan.sarah.data.SettingsStore
import com.subhan.sarah.net.ElevenLabsClient
import com.subhan.sarah.net.ElevenLabsException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Speaks text with ElevenLabs when configured, and automatically falls back to Android's native
 * Text-to-Speech when ElevenLabs is skipped, offline, rejected or out of quota — so voice never breaks.
 */
class TtsManager(
    context: Context,
    private val settings: SettingsStore,
    private val eleven: ElevenLabsClient
) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false
    private var player: MediaPlayer? = null

    private val _backend = MutableStateFlow("")
    /** Human readable note about which engine produced the last utterance (for diagnostics). */
    val backend: StateFlow<String> = _backend

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts
                if (engine != null) {
                    val r = engine.setLanguage(Locale.getDefault())
                    if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(Locale.US)
                    }
                    engine.setSpeechRate(1.0f)
                    ttsReady = true
                }
            }
        }
    }

    suspend fun speak(rawText: String) {
        val text = TextUtil.forSpeech(rawText)
        if (text.isBlank()) return
        val s = settings.current()
        if (s.elevenKey.isNotBlank() && s.elevenVoiceId.isNotBlank()) {
            try {
                val file = eleven.synthesize(s.elevenKey, s.elevenVoiceId, s.elevenModel, text.take(2500))
                _backend.value = "ElevenLabs"
                playFile(file)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: ElevenLabsException) {
                _backend.value = "Android TTS (ElevenLabs: ${e.message})"
            } catch (e: Exception) {
                _backend.value = "Android TTS (ElevenLabs playback failed)"
            }
        } else {
            _backend.value = "Android TTS"
        }
        speakNative(text)
    }

    /** Used by the "Test Voice" button – no silent fallback so the user sees real errors. */
    suspend fun testElevenLabs(key: String, voiceId: String, model: String, sample: String) {
        val file = eleven.synthesize(key, voiceId, model, sample)
        playFile(file)
    }

    private suspend fun playFile(file: File) = suspendCancellableCoroutine<Unit> { cont ->
        val mp = MediaPlayer()
        player = mp
        fun cleanup() {
            try {
                mp.release()
            } catch (_: Exception) {
            }
            if (player === mp) player = null
            file.delete()
        }
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            mp.setDataSource(file.absolutePath)
            mp.setOnPreparedListener { it.start() }
            mp.setOnCompletionListener {
                cleanup()
                if (cont.isActive) cont.resume(Unit)
            }
            mp.setOnErrorListener { _, what, extra ->
                cleanup()
                if (cont.isActive) cont.resumeWithException(IllegalStateException("Playback error $what/$extra"))
                true
            }
            cont.invokeOnCancellation { cleanup() }
            mp.prepareAsync()
        } catch (e: Exception) {
            cleanup()
            if (cont.isActive) cont.resumeWithException(e)
        }
    }

    private suspend fun speakNative(text: String) {
        var waited = 0
        while (!ttsReady && waited < 3000) {
            delay(100)
            waited += 100
        }
        val engine = tts ?: return
        if (!ttsReady) return
        val limit = TextToSpeech.getMaxSpeechInputLength() - 10
        suspendCancellableCoroutine<Unit> { cont ->
            val id = UUID.randomUUID().toString()
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    if (utteranceId == id && cont.isActive) cont.resume(Unit)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == id && cont.isActive) cont.resume(Unit)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    if (utteranceId == id && cont.isActive) cont.resume(Unit)
                }
            })
            cont.invokeOnCancellation { engine.stop() }
            engine.speak(text.take(limit), TextToSpeech.QUEUE_FLUSH, null, id)
        }
    }

    fun shutdown() {
        try {
            player?.release()
        } catch (_: Exception) {
        }
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}

object TextUtil {
    private val url = Regex("https?://\\S+")
    private val markup = Regex("[*_`#>~|]+")
    private val emoji = Regex("[\\p{So}\\p{Cn}\\uD800-\\uDFFF]")

    /** Strips markdown, URLs and emoji so voices don't read symbols out loud. */
    fun forSpeech(text: String): String =
        text.replace(url, " link ")
            .replace(markup, "")
            .replace(emoji, "")
            .replace(Regex("\\s+"), " ")
            .trim()
}

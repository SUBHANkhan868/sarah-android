package com.subhan.sarah.core

import android.content.Context
import android.speech.SpeechRecognizer
import com.subhan.sarah.data.SarahRepository
import com.subhan.sarah.data.SettingsStore
import com.subhan.sarah.voice.SpeechInput
import com.subhan.sarah.voice.TtsManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

enum class SarahState { Idle, Listening, Thinking, Speaking }

/**
 * The single conversation pipeline. Typed text, spoken text, the wake word, the floating orb and
 * notification announcements all go through here, so they share the same history and memory.
 * Must be used from the main thread.
 */
class SarahEngine(
    context: Context,
    private val repo: SarahRepository,
    private val settings: SettingsStore,
    private val brain: SarahBrain,
    private val tts: TtsManager,
    private val speech: SpeechInput
) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(SarahState.Idle)
    val state: StateFlow<SarahState> = _state.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _partial = MutableStateFlow("")
    val partialText: StateFlow<String> = _partial.asStateFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    private var processJob: Job? = null
    private var errorStreak = 0

    // ---- Public API ----------------------------------------------------------------------

    /** Typed message – exactly the same pipeline as a spoken one. */
    fun sendText(text: String) {
        handleUserInput(text)
    }

    fun startListening() {
        if (!Perms.mic(app)) {
            emitError("Microphone permission is required for voice. Grant it in Settings > Permissions.")
            return
        }
        if (!speech.isAvailable) {
            emitError("No speech recognition service found. Install or enable the Google app / Speech Services.")
            return
        }
        if (_state.value == SarahState.Thinking || _state.value == SarahState.Speaking) processJob?.cancel()
        _state.value = SarahState.Listening
        _partial.value = ""
        scope.launch {
            val lang = settings.current().speechLang
            if (_state.value == SarahState.Listening) speech.start(lang, listener)
        }
    }

    /** User tapped the mic while listening: finish and process what was heard. */
    fun stopListening() {
        speech.finish()
    }

    fun cancelListening() {
        speech.stop()
        _amplitude.value = 0f
        _partial.value = ""
        if (_state.value == SarahState.Listening) _state.value = SarahState.Idle
    }

    /** Orb tap (in-app or floating): context-sensitive action. */
    fun orbTap() {
        when (_state.value) {
            SarahState.Idle -> startListening()
            SarahState.Listening -> stopListening()
            SarahState.Thinking -> {
                processJob?.cancel()
                _state.value = SarahState.Idle
            }
            SarahState.Speaking -> {
                processJob?.cancel()
                _state.value = SarahState.Idle
                relistenIfHandsFree(300)
            }
        }
    }

    /** Called by the wake-word service. [remainder] is whatever was said after "Hey Sarah". */
    fun onWakeTriggered(remainder: String) {
        if (remainder.isNotBlank()) handleUserInput(remainder) else startListening()
    }

    /** Called by the notification listener for new WhatsApp / chat messages. */
    fun onIncomingMessage(msg: IncomingMessage) {
        scope.launch {
            val s = settings.current()
            if (!s.notifAnnounce) return@launch
            val recentUser = repo.recentMessages(6).filter { it.role == "user" }.joinToString(" ") { it.text }
            val urdu = LanguageUtil.isRomanUrdu(recentUser)
            val text = if (urdu) {
                "Subhan, ${msg.sender} ka ${msg.appLabel} par message aaya hai: \"${msg.text}\". Kya main jawab dun?"
            } else {
                "Subhan, new ${msg.appLabel} message from ${msg.sender}: \"${msg.text}\". Would you like me to reply?"
            }
            repo.addMessage("assistant", text)
            if (_state.value == SarahState.Idle) {
                processJob = launch {
                    speakText(text)
                    if (s.handsFree) startListening()
                }
            }
        }
    }

    // ---- Internals -----------------------------------------------------------------------

    private val listener = object : SpeechInput.Listener {
        override fun onRms(level: Float) {
            _amplitude.value = level
        }

        override fun onPartial(text: String) {
            _partial.value = text
        }

        override fun onFinal(text: String) {
            _amplitude.value = 0f
            _partial.value = ""
            errorStreak = 0
            handleUserInput(text)
        }

        override fun onError(code: Int) {
            _amplitude.value = 0f
            _partial.value = ""
            _state.value = SarahState.Idle
            handleListenError(code)
        }
    }

    private fun handleListenError(code: Int) {
        when (code) {
            SpeechRecognizer.ERROR_CLIENT -> Unit
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> relistenIfHandsFree(600)
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> relistenIfHandsFree(1200)
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                emitError("Microphone permission is missing. Grant it in Settings > Permissions.")
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                emitError("Speech recognition needs internet (or an offline language pack).")
                errorStreak++
                if (errorStreak < 4) relistenIfHandsFree(2500)
            }
            else -> {
                errorStreak++
                if (errorStreak < 5) relistenIfHandsFree(1500) else emitError("Speech recognition keeps failing (code $code).")
            }
        }
    }

    private fun relistenIfHandsFree(delayMs: Long) {
        scope.launch {
            delay(delayMs)
            if (_state.value == SarahState.Idle && settings.current().handsFree) startListening()
        }
    }

    private fun handleUserInput(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        speech.stop()
        _amplitude.value = 0f
        _partial.value = ""
        processJob?.cancel()
        processJob = scope.launch {
            repo.addMessage("user", text)
            _state.value = SarahState.Thinking
            val reply = brain.respond()
            if (reply.isError) {
                repo.addMessage("system", reply.text)
                _state.value = SarahState.Idle
            } else {
                repo.addMessage("assistant", reply.text)
                if (settings.current().speakReplies) speakText(reply.text) else _state.value = SarahState.Idle
            }
            if (settings.current().handsFree) {
                delay(400)
                if (_state.value == SarahState.Idle) startListening()
            }
        }
    }

    private suspend fun speakText(text: String) {
        _state.value = SarahState.Speaking
        try {
            tts.speak(text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emitError("Voice output failed: ${e.message}")
        }
        _state.value = SarahState.Idle
    }

    private fun emitError(message: String) {
        _errors.tryEmit(message)
    }

    // Declared last so every property above is initialised before the observer can run.
    init {
        // Hands-free continuous mode: start/stop the listen loop when the setting flips.
        scope.launch {
            settings.flow.map { it.handsFree }.distinctUntilChanged().collect { on ->
                if (on) {
                    if (_state.value == SarahState.Idle) startListening()
                } else if (_state.value == SarahState.Listening) {
                    cancelListening()
                }
            }
        }
    }
}

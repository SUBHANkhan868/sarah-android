package com.subhan.sarah.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.subhan.sarah.SarahApp
import com.subhan.sarah.core.RootHelper
import com.subhan.sarah.core.SarahState
import com.subhan.sarah.data.AppSettings
import com.subhan.sarah.data.ChatMessage
import com.subhan.sarah.data.MemoryFact
import com.subhan.sarah.net.ElevenLabsException
import com.subhan.sarah.net.GeminiException
import com.subhan.sarah.services.ServiceController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class RootStatus { Unknown, Checking, Available, Unavailable }

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SarahApp
    private val engine = app.engine
    private val repo = app.repository
    private val settingsStore = app.settings

    /** null until DataStore has loaded for the first time. */
    val settings: StateFlow<AppSettings?> =
        settingsStore.flow.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val messages: StateFlow<List<ChatMessage>> =
        repo.observeMessages().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val memory: StateFlow<List<MemoryFact>> =
        repo.observeMemory().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val state: StateFlow<SarahState> = engine.state
    val amplitude: StateFlow<Float> = engine.amplitude
    val partialText: StateFlow<String> = engine.partialText
    val errors: SharedFlow<String> = engine.errors

    private val _rootStatus = MutableStateFlow(RootStatus.Unknown)
    val rootStatus: StateFlow<RootStatus> = _rootStatus.asStateFlow()

    // ---- Chat / voice -------------------------------------------------------------------

    fun sendText(text: String) = engine.sendText(text)
    fun orbTap() = engine.orbTap()
    fun toggleMic() = engine.orbTap()

    // ---- Settings -----------------------------------------------------------------------

    fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsStore.update(transform)
            ServiceController.sync(app, settingsStore.current())
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            settingsStore.update { it.copy(onboardingDone = true) }
            if (repo.recentMessages(1).isEmpty()) {
                repo.addMessage(
                    "assistant",
                    "Assalam o Alaikum Subhan! I'm Sarah, your personal assistant. You can type to me or tap the mic and talk - English ya Roman Urdu, jaisay aap chahein."
                )
            }
        }
    }

    // ---- Gemini ---------------------------------------------------------------------------

    suspend fun testGemini(key: String, model: String): Result<String> =
        try {
            Result.success(app.gemini.testConnection(key, model))
        } catch (e: CancellationException) {
            throw e
        } catch (e: GeminiException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(GeminiException(e.message ?: "Unexpected error"))
        }

    suspend fun fetchModels(key: String): Result<List<String>> =
        try {
            Result.success(app.gemini.listModels(key))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    // ---- ElevenLabs -------------------------------------------------------------------------

    suspend fun testVoice(key: String, voiceId: String, model: String): Result<String> =
        try {
            app.tts.testElevenLabs(
                key, voiceId, model,
                "Hello Subhan, this is Sarah. Assalam o alaikum, main aap ki awaaz mein baat kar rahi hoon."
            )
            Result.success("Voice works. If you heard Sarah, ElevenLabs is configured correctly.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: ElevenLabsException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }

    // ---- Root ---------------------------------------------------------------------------

    fun checkRoot() {
        viewModelScope.launch {
            _rootStatus.value = RootStatus.Checking
            if (!RootHelper.hasSuBinary()) {
                _rootStatus.value = RootStatus.Unavailable
                return@launch
            }
            _rootStatus.value = if (RootHelper.requestRoot()) RootStatus.Available else RootStatus.Unavailable
        }
    }

    /** Enabling asks for su; if granted the toggle sticks, otherwise it stays off. */
    fun setRootMode(enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled) {
                settingsStore.update { it.copy(rootMode = false) }
                return@launch
            }
            _rootStatus.value = RootStatus.Checking
            val ok = RootHelper.hasSuBinary() && RootHelper.requestRoot()
            _rootStatus.value = if (ok) RootStatus.Available else RootStatus.Unavailable
            settingsStore.update { it.copy(rootMode = ok) }
        }
    }

    // ---- Memory / history -------------------------------------------------------------------

    fun deleteMemory(id: Long) = viewModelScope.launch { repo.deleteMemory(id) }
    fun clearMemory() = viewModelScope.launch { repo.clearMemory() }
    fun clearChat() = viewModelScope.launch { repo.clearChat() }
}

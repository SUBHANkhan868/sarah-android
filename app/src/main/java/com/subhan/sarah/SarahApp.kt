package com.subhan.sarah

import android.app.Application
import com.subhan.sarah.core.ActionExecutor
import com.subhan.sarah.core.SarahBrain
import com.subhan.sarah.core.SarahEngine
import com.subhan.sarah.data.SarahDatabase
import com.subhan.sarah.data.SarahRepository
import com.subhan.sarah.data.SettingsStore
import com.subhan.sarah.net.ElevenLabsClient
import com.subhan.sarah.net.GeminiClient
import com.subhan.sarah.services.Foreground
import com.subhan.sarah.services.ServiceController
import com.subhan.sarah.voice.SpeechInput
import com.subhan.sarah.voice.TtsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Application-level service locator: one engine, one DB, one settings store for the whole process. */
class SarahApp : Application() {

    companion object {
        lateinit var instance: SarahApp
            private set
    }

    val settings by lazy { SettingsStore(this) }
    val database by lazy { SarahDatabase.build(this) }
    val repository by lazy { SarahRepository(database) }
    val gemini by lazy { GeminiClient() }
    val elevenLabs by lazy { ElevenLabsClient(cacheDir) }
    val tts by lazy { TtsManager(this, settings, elevenLabs) }
    val speech by lazy { SpeechInput(this) }
    val executor by lazy { ActionExecutor(this, settings) }
    val brain by lazy { SarahBrain(this, repository, settings, gemini, executor) }
    val engine by lazy { SarahEngine(this, repository, settings, brain, tts, speech) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        instance = this
        Foreground.ensureChannel(this)
        engine // force creation so hands-free observers are active

        // Keep foreground services (wake word, floating orb) in sync with settings.
        appScope.launch {
            settings.flow.distinctUntilChanged().collect { ServiceController.sync(this@SarahApp, it) }
        }
    }
}

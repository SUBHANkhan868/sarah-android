package com.subhan.sarah.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "sarah_settings")

data class AppSettings(
    val geminiKey: String = "",
    val geminiModel: String = "gemini-2.5-flash",
    val elevenKey: String = "",
    val elevenVoiceId: String = "EXAVITQu4vr4xnSDxMaL",
    val elevenModel: String = "eleven_multilingual_v2",
    val darkMode: Boolean = true,
    val handsFree: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val wakeWord: String = "Hey Sarah",
    val notifAnnounce: Boolean = true,
    val rootMode: Boolean = false,
    val onboardingDone: Boolean = false,
    val speakReplies: Boolean = true,
    val floatingOrb: Boolean = false,
    val speechLang: String = "en-IN"
)

class SettingsStore(context: Context) {
    private val ds = context.applicationContext.dataStore

    private object K {
        val geminiKey = stringPreferencesKey("gemini_key")
        val geminiModel = stringPreferencesKey("gemini_model")
        val elevenKey = stringPreferencesKey("eleven_key")
        val elevenVoiceId = stringPreferencesKey("eleven_voice_id")
        val elevenModel = stringPreferencesKey("eleven_model")
        val darkMode = booleanPreferencesKey("dark_mode")
        val handsFree = booleanPreferencesKey("hands_free")
        val wakeWordEnabled = booleanPreferencesKey("wake_word_enabled")
        val wakeWord = stringPreferencesKey("wake_word")
        val notifAnnounce = booleanPreferencesKey("notif_announce")
        val rootMode = booleanPreferencesKey("root_mode")
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val speakReplies = booleanPreferencesKey("speak_replies")
        val floatingOrb = booleanPreferencesKey("floating_orb")
        val speechLang = stringPreferencesKey("speech_lang")
    }

    val flow: Flow<AppSettings> = ds.data.map { it.toSettings() }

    suspend fun current(): AppSettings = flow.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        ds.edit { prefs ->
            val n = transform(prefs.toSettings())
            prefs[K.geminiKey] = n.geminiKey
            prefs[K.geminiModel] = n.geminiModel
            prefs[K.elevenKey] = n.elevenKey
            prefs[K.elevenVoiceId] = n.elevenVoiceId
            prefs[K.elevenModel] = n.elevenModel
            prefs[K.darkMode] = n.darkMode
            prefs[K.handsFree] = n.handsFree
            prefs[K.wakeWordEnabled] = n.wakeWordEnabled
            prefs[K.wakeWord] = n.wakeWord
            prefs[K.notifAnnounce] = n.notifAnnounce
            prefs[K.rootMode] = n.rootMode
            prefs[K.onboardingDone] = n.onboardingDone
            prefs[K.speakReplies] = n.speakReplies
            prefs[K.floatingOrb] = n.floatingOrb
            prefs[K.speechLang] = n.speechLang
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            geminiKey = this[K.geminiKey] ?: d.geminiKey,
            geminiModel = this[K.geminiModel] ?: d.geminiModel,
            elevenKey = this[K.elevenKey] ?: d.elevenKey,
            elevenVoiceId = this[K.elevenVoiceId] ?: d.elevenVoiceId,
            elevenModel = this[K.elevenModel] ?: d.elevenModel,
            darkMode = this[K.darkMode] ?: d.darkMode,
            handsFree = this[K.handsFree] ?: d.handsFree,
            wakeWordEnabled = this[K.wakeWordEnabled] ?: d.wakeWordEnabled,
            wakeWord = this[K.wakeWord] ?: d.wakeWord,
            notifAnnounce = this[K.notifAnnounce] ?: d.notifAnnounce,
            rootMode = this[K.rootMode] ?: d.rootMode,
            onboardingDone = this[K.onboardingDone] ?: d.onboardingDone,
            speakReplies = this[K.speakReplies] ?: d.speakReplies,
            floatingOrb = this[K.floatingOrb] ?: d.floatingOrb,
            speechLang = this[K.speechLang] ?: d.speechLang
        )
    }
}

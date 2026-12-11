package com.subhan.sarah.core

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import com.subhan.sarah.data.SettingsStore
import com.subhan.sarah.services.SarahAccessibilityService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.net.URLEncoder

data class SarahAction(val type: String, val arg: String = "", val arg2: String = "")

data class ActionResult(val ok: Boolean, val message: String, val observation: String? = null)

/**
 * Executes device actions requested by Gemini. Strategy for every action:
 *   1. Android Intents / system APIs
 *   2. Accessibility Service (if enabled)
 *   3. Root shell (only if the user turned on Root Mode)
 */
class ActionExecutor(context: Context, private val settings: SettingsStore) {

    private val app = context.applicationContext
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val aliases = mapOf(
        "whatsapp" to "com.whatsapp",
        "whatsapp business" to "com.whatsapp.w4b",
        "youtube" to "com.google.android.youtube",
        "youtube music" to "com.google.android.apps.youtube.music",
        "chrome" to "com.android.chrome",
        "gmail" to "com.google.android.gm",
        "maps" to "com.google.android.apps.maps",
        "google maps" to "com.google.android.apps.maps",
        "instagram" to "com.instagram.android",
        "facebook" to "com.facebook.katana",
        "messenger" to "com.facebook.orca",
        "telegram" to "org.telegram.messenger",
        "spotify" to "com.spotify.music",
        "play store" to "com.android.vending",
        "snapchat" to "com.snapchat.android",
        "tiktok" to "com.zhiliaoapp.musically",
        "twitter" to "com.twitter.android",
        "x" to "com.twitter.android"
    )

    private suspend fun rootOn() = settings.current().rootMode

    suspend fun execute(a: SarahAction): ActionResult =
        try {
            run(a)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ActionResult(false, "${a.type} failed: ${e.message ?: "unknown error"}")
        }

    private suspend fun run(a: SarahAction): ActionResult = when (a.type.lowercase().trim()) {
        "open_app" -> openApp(a.arg)
        "go_home" -> navigate(SarahAccessibilityService.instance?.let { { it.home() } }, "KEYCODE_HOME", "Went to the Home screen") {
            start(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
            true
        }
        "go_back" -> navigate(SarahAccessibilityService.instance?.let { { it.back() } }, "KEYCODE_BACK", "Went back")
        "recents" -> navigate(SarahAccessibilityService.instance?.let { { it.recents() } }, "KEYCODE_APP_SWITCH", "Opened recent apps")
        "open_notifications" -> {
            val svc = SarahAccessibilityService.instance
            if (svc != null && svc.notificationShade()) ActionResult(true, "Opened the notification shade")
            else needAccessibility()
        }
        "scroll_down" -> scroll(true)
        "scroll_up" -> scroll(false)
        "tap_text" -> tapText(a.arg)
        "type_text" -> {
            val svc = SarahAccessibilityService.instance ?: return needAccessibility()
            if (svc.typeText(a.arg)) ActionResult(true, "Typed the text") else ActionResult(false, "No text field is focused on screen")
        }
        "read_screen" -> readScreen()
        "youtube_play" -> youtubePlay(a.arg)
        "set_volume" -> setVolume(a.arg)
        "volume_up" -> adjustVolume(AudioManager.ADJUST_RAISE, "Volume up")
        "volume_down" -> adjustVolume(AudioManager.ADJUST_LOWER, "Volume down")
        "mute" -> adjustVolume(AudioManager.ADJUST_MUTE, "Muted")
        "set_brightness" -> setBrightness(a.arg)
        "lock_screen" -> lockScreen()
        "wake_screen" -> wakeScreen()
        "open_url" -> openUrl(a.arg)
        "web_search" -> openUrl("https://www.google.com/search?q=" + URLEncoder.encode(a.arg, "UTF-8"))
        "send_notification_reply" -> sendReply(a.arg)
        "root_keyevent" -> rootKeyEvent(a.arg)
        "root_tap" -> rootTap(a.arg)
        "" -> ActionResult(true, "no-op")
        else -> ActionResult(false, "Unknown action '${a.type}'")
    }

    // ---- Apps / navigation -----------------------------------------------------------------

    private fun start(intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val ctx: Context = SarahAccessibilityService.instance ?: app
        ctx.startActivity(intent)
    }

    private fun needAccessibility() =
        ActionResult(false, "Please enable Sarah's Accessibility Service in Settings > Permissions for this action")

    private fun resolveLaunchIntent(query: String): Intent? {
        val pm = app.packageManager
        val q = query.trim().lowercase()
        if (q.isBlank()) return null
        aliases[q]?.let { pkg -> pm.getLaunchIntentForPackage(pkg)?.let { return it } }
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val labeled = apps.map { it to it.loadLabel(pm).toString().lowercase() }
        val best = labeled.firstOrNull { it.second == q }
            ?: labeled.firstOrNull { it.second.startsWith(q) }
            ?: labeled.firstOrNull { it.second.contains(q) }
            ?: labeled.firstOrNull { it.second.length > 3 && q.contains(it.second) }
        val pkg = best?.first?.activityInfo?.packageName ?: return null
        return pm.getLaunchIntentForPackage(pkg)
    }

    private suspend fun openApp(name: String): ActionResult {
        val intent = resolveLaunchIntent(name) ?: return ActionResult(false, "I couldn't find an app called '$name'")
        val pkg = intent.component?.packageName ?: intent.`package`.orEmpty()
        if (rootOn() && pkg.isNotEmpty()) {
            val r = RootHelper.exec("monkey -p $pkg -c android.intent.category.LAUNCHER 1")
            if (r.success) return ActionResult(true, "Opened $name")
        }
        start(intent)
        return ActionResult(true, "Opened $name")
    }

    private suspend fun navigate(
        accessibilityAction: (() -> Boolean)?,
        keyCode: String,
        successMessage: String,
        fallback: (() -> Boolean)? = null
    ): ActionResult {
        if (accessibilityAction != null && accessibilityAction()) return ActionResult(true, successMessage)
        if (rootOn() && RootHelper.keyEvent(keyCode).success) return ActionResult(true, successMessage)
        if (fallback != null && fallback()) return ActionResult(true, successMessage)
        return needAccessibility()
    }

    private suspend fun scroll(forward: Boolean): ActionResult {
        val svc = SarahAccessibilityService.instance
        if (svc != null && svc.scroll(forward)) return ActionResult(true, if (forward) "Scrolled down" else "Scrolled up")
        if (rootOn()) {
            val m = app.resources.displayMetrics
            val x = m.widthPixels / 2
            val top = (m.heightPixels * 0.3).toInt()
            val bottom = (m.heightPixels * 0.7).toInt()
            val r = if (forward) RootHelper.swipe(x, bottom, x, top) else RootHelper.swipe(x, top, x, bottom)
            if (r.success) return ActionResult(true, if (forward) "Scrolled down" else "Scrolled up")
        }
        return needAccessibility()
    }

    private fun tapText(text: String): ActionResult {
        val svc = SarahAccessibilityService.instance ?: return needAccessibility()
        return if (svc.clickText(text)) ActionResult(true, "Tapped '$text'") else ActionResult(false, "I couldn't find '$text' on the screen")
    }

    private fun readScreen(): ActionResult {
        val svc = SarahAccessibilityService.instance ?: return needAccessibility()
        val text = svc.readScreen()
        return if (text.isBlank()) ActionResult(false, "The screen has no readable text")
        else ActionResult(true, "Read the screen", observation = "Current screen content:\n$text")
    }

    // ---- YouTube ---------------------------------------------------------------------------

    private suspend fun youtubePlay(query: String): ActionResult {
        if (query.isBlank()) return ActionResult(false, "What should I play on YouTube?")
        val ytIntent = Intent(Intent.ACTION_SEARCH)
            .setPackage("com.google.android.youtube")
            .putExtra("query", query)
        try {
            start(ytIntent)
        } catch (e: Exception) {
            start(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + URLEncoder.encode(query, "UTF-8"))))
        }
        val svc = SarahAccessibilityService.instance
        if (svc != null) {
            delay(3500)
            repeat(5) {
                if (svc.clickFirstVideoResult()) return ActionResult(true, "Playing '$query' on YouTube")
                delay(1200)
            }
            val m = app.resources.displayMetrics
            if (svc.tap(m.widthPixels / 2f, m.heightPixels * 0.32f)) {
                return ActionResult(true, "Opened YouTube results for '$query' and tapped the first video")
            }
        } else if (rootOn()) {
            delay(3800)
            val m = app.resources.displayMetrics
            val r = RootHelper.tap(m.widthPixels / 2, (m.heightPixels * 0.32).toInt())
            if (r.success) return ActionResult(true, "Opened YouTube results for '$query' and tapped the first video")
        }
        return ActionResult(true, "Opened YouTube results for '$query'. Enable Accessibility so I can start the video automatically.")
    }

    // ---- Audio / display ------------------------------------------------------------------

    private fun setVolume(arg: String): ActionResult {
        val pct = arg.filter { it.isDigit() }.toIntOrNull() ?: return ActionResult(false, "I need a volume between 0 and 100")
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (max * pct.coerceIn(0, 100) / 100f).toInt(), AudioManager.FLAG_SHOW_UI)
        return ActionResult(true, "Volume set to ${pct.coerceIn(0, 100)}%")
    }

    private fun adjustVolume(direction: Int, message: String): ActionResult {
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        return ActionResult(true, message)
    }

    private suspend fun setBrightness(arg: String): ActionResult {
        val pct = arg.filter { it.isDigit() }.toIntOrNull()?.coerceIn(0, 100)
            ?: return ActionResult(false, "I need a brightness between 0 and 100")
        val value = (pct * 255 / 100).coerceAtLeast(1)
        if (Settings.System.canWrite(app)) {
            Settings.System.putInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
            return ActionResult(true, "Brightness set to $pct%")
        }
        if (rootOn() && RootHelper.setBrightness(value).success) return ActionResult(true, "Brightness set to $pct%")
        return ActionResult(false, "Allow 'Modify system settings' for Sarah (Settings > Permissions) to change brightness")
    }

    // ---- Screen lock / wake -------------------------------------------------------------

    private suspend fun lockScreen(): ActionResult {
        val svc = SarahAccessibilityService.instance
        if (svc != null && svc.lockScreen()) return ActionResult(true, "Screen locked")
        if (rootOn() && RootHelper.sleepScreen().success) return ActionResult(true, "Screen locked")
        return ActionResult(false, "Locking needs the Accessibility Service (Android 9+) or Root Mode")
    }

    @Suppress("DEPRECATION")
    private suspend fun wakeScreen(): ActionResult {
        val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wl = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "sarah:wake")
        wl.acquire(5_000)
        if (rootOn()) {
            RootHelper.wakeScreen()
            delay(500)
            val m = app.resources.displayMetrics
            // Swipe up to reveal the PIN / pattern pad. Sarah never enters credentials.
            RootHelper.swipe(m.widthPixels / 2, (m.heightPixels * 0.85).toInt(), m.widthPixels / 2, (m.heightPixels * 0.25).toInt())
        }
        return ActionResult(true, "The screen is on. For your security Android doesn't let me enter your PIN, pattern or fingerprint - please unlock it yourself and I'll continue.")
    }

    // ---- Web -----------------------------------------------------------------------------

    private fun openUrl(url: String): ActionResult {
        val u = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        start(Intent(Intent.ACTION_VIEW, Uri.parse(u)))
        return ActionResult(true, "Opened $u")
    }

    // ---- Notifications ---------------------------------------------------------------------

    private suspend fun sendReply(text: String): ActionResult {
        if (text.isBlank()) return ActionResult(false, "The reply text is empty")
        val r = NotificationHub.sendReply(app, text)
        return r.fold(
            onSuccess = { ActionResult(true, it) },
            onFailure = { ActionResult(false, it.message ?: "Could not send the reply") }
        )
    }

    // ---- Root-only actions --------------------------------------------------------------

    private suspend fun rootKeyEvent(arg: String): ActionResult {
        if (!rootOn()) return ActionResult(false, "Root Mode is off. Enable it in Settings to use root key events")
        val code = arg.trim().uppercase()
        if (!Regex("^(KEYCODE_[A-Z0-9_]+|\\d{1,3})$").matches(code)) return ActionResult(false, "Invalid key code '$arg'")
        val r = RootHelper.keyEvent(code)
        return if (r.success) ActionResult(true, "Sent key event $code") else ActionResult(false, "Root command failed: ${r.output}")
    }

    private suspend fun rootTap(arg: String): ActionResult {
        if (!rootOn()) return ActionResult(false, "Root Mode is off. Enable it in Settings to use root taps")
        val parts = arg.split(",", " ").filter { it.isNotBlank() }
        val x = parts.getOrNull(0)?.trim()?.toIntOrNull()
        val y = parts.getOrNull(1)?.trim()?.toIntOrNull()
        if (x == null || y == null) return ActionResult(false, "Tap needs 'x,y' coordinates")
        val r = RootHelper.tap(x, y)
        return if (r.success) ActionResult(true, "Tapped ($x, $y)") else ActionResult(false, "Root command failed: ${r.output}")
    }
}

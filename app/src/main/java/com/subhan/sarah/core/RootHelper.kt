package com.subhan.sarah.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Optional root (su) support. Everything here is only used when the user has explicitly enabled
 * "Root Mode"; standard Accessibility automation keeps working when it is off.
 */
object RootHelper {

    data class ShellResult(val success: Boolean, val output: String, val exitCode: Int)

    private val suPaths = listOf(
        "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su",
        "/system/sbin/su", "/vendor/bin/su", "/product/bin/su", "/data/adb/magisk/su",
        "/system/app/Superuser.apk", "/data/local/xbin/su", "/data/local/bin/su"
    )

    /** Fast heuristic: does a su binary exist on this device? (doesn't trigger a grant prompt) */
    fun hasSuBinary(): Boolean = suPaths.any { runCatching { File(it).exists() }.getOrDefault(false) }

    /** Runs `su -c id` – this triggers the Magisk/KernelSU grant prompt. True if uid=0 was granted. */
    suspend fun requestRoot(): Boolean {
        val r = exec("id", 15_000)
        return r.success && r.output.contains("uid=0")
    }

    /** Executes [command] as root and returns its combined stdout/stderr. */
    suspend fun exec(command: String, timeoutMs: Long = 8_000): ShellResult = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly()
                return@withContext ShellResult(false, "Command timed out", -1)
            }
            val out = process.inputStream.bufferedReader().use { it.readText() }.trim()
            ShellResult(process.exitValue() == 0, out, process.exitValue())
        } catch (e: Exception) {
            ShellResult(false, e.message ?: "su not available", -1)
        }
    }

    suspend fun keyEvent(code: String) = exec("input keyevent $code")
    suspend fun tap(x: Int, y: Int) = exec("input tap $x $y")
    suspend fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, ms: Int = 300) = exec("input swipe $x1 $y1 $x2 $y2 $ms")
    suspend fun wakeScreen() = exec("input keyevent KEYCODE_WAKEUP")
    suspend fun sleepScreen() = exec("input keyevent KEYCODE_SLEEP")
    suspend fun setBrightness(value0to255: Int) = exec(
        "settings put system screen_brightness_mode 0 && settings put system screen_brightness ${value0to255.coerceIn(0, 255)}"
    )
}

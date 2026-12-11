package com.subhan.sarah.services

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Sarah's hands: reads the screen, taps, scrolls, types, navigates Home/Back/Recents,
 * and can start YouTube videos. Exposed to the rest of the app via [instance].
 */
class SarahAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: SarahAccessibilityService? = null
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Sarah acts only on explicit commands; no passive processing of events.
    }

    override fun onInterrupt() {}

    // ---- Global navigation ---------------------------------------------------------------

    fun home() = performGlobalAction(GLOBAL_ACTION_HOME)
    fun back() = performGlobalAction(GLOBAL_ACTION_BACK)
    fun recents() = performGlobalAction(GLOBAL_ACTION_RECENTS)
    fun notificationShade() = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    fun quickSettings() = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
    fun lockScreen(): Boolean =
        Build.VERSION.SDK_INT >= 28 && performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)

    // ---- Screen reading -----------------------------------------------------------------

    /** Returns the visible text / content descriptions of the active window (max ~4000 chars). */
    fun readScreen(): String {
        val root = rootInActiveWindow ?: return ""
        val sb = StringBuilder()
        val pkg = root.packageName?.toString().orEmpty()
        if (pkg.isNotEmpty()) sb.append("[app: ").append(pkg).append("]\n")
        collectText(root, sb, 0)
        return sb.toString().take(4000)
    }

    private fun collectText(node: AccessibilityNodeInfo?, sb: StringBuilder, depth: Int) {
        if (node == null || depth > 40 || sb.length > 4000) return
        if (!node.isVisibleToUser) return
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        if (text.isNotEmpty()) sb.append(text).append('\n')
        else if (desc.isNotEmpty()) sb.append(desc).append('\n')
        for (i in 0 until node.childCount) collectText(node.getChild(i), sb, depth + 1)
    }

    // ---- Finding / clicking -------------------------------------------------------------

    private fun findNode(node: AccessibilityNodeInfo?, depth: Int = 0, predicate: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (node == null || depth > 40) return null
        if (predicate(node)) return node
        for (i in 0 until node.childCount) {
            val found = findNode(node.getChild(i), depth + 1, predicate)
            if (found != null) return found
        }
        return null
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 7) {
            if (cur.isClickable && cur.isEnabled) {
                return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            cur = cur.parent
            depth++
        }
        return false
    }

    /** Clicks the first on-screen element whose text or content description matches [text]. */
    fun clickText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        for (n in root.findAccessibilityNodeInfosByText(text)) {
            if (clickNodeOrParent(n)) return true
        }
        val byDesc = findNode(root) { it.contentDescription?.toString()?.contains(text, ignoreCase = true) == true }
        return byDesc?.let { clickNodeOrParent(it) } ?: false
    }

    /** Clicks the first YouTube search result (results expose "... - play video" descriptions). */
    fun clickFirstVideoResult(): Boolean {
        val root = rootInActiveWindow ?: return false
        val node = findNode(root) {
            val d = it.contentDescription?.toString().orEmpty()
            d.contains("play video", ignoreCase = true) || (d.contains(" - ") && d.contains("views", ignoreCase = true) && it.isClickable)
        }
        return node?.let { clickNodeOrParent(it) } ?: false
    }

    // ---- Typing ----------------------------------------------------------------------------

    /** Types [text] into the focused (or first editable) field. */
    fun typeText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findNode(root) { it.isEditable }
            ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    /** Types [text] and presses the on-screen "Send" button (used for WhatsApp reply fallback). */
    suspend fun typeAndSend(text: String): Boolean {
        var typed = false
        repeat(5) {
            if (!typed) {
                typed = typeText(text)
                if (!typed) delay(600)
            }
        }
        if (!typed) return false
        delay(500)
        val root = rootInActiveWindow ?: return false
        val send = findNode(root) {
            it.contentDescription?.toString().equals("Send", ignoreCase = true) ||
                it.viewIdResourceName?.endsWith(":id/send") == true
        } ?: return false
        return clickNodeOrParent(send)
    }

    // ---- Gestures / scrolling -----------------------------------------------------------

    suspend fun gesture(path: Path, durationMs: Long): Boolean = suspendCancellableCoroutine { cont ->
        val desc = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        val dispatched = dispatchGesture(desc, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (cont.isActive) cont.resume(true)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                if (cont.isActive) cont.resume(false)
            }
        }, null)
        if (!dispatched && cont.isActive) cont.resume(false)
    }

    suspend fun tap(x: Float, y: Float): Boolean {
        val p = Path().apply { moveTo(x, y) }
        return gesture(p, 60)
    }

    suspend fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 350): Boolean {
        val p = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        return gesture(p, durationMs)
    }

    /** Scrolls the first scrollable container; falls back to a swipe gesture. */
    suspend fun scroll(forward: Boolean): Boolean {
        val root = rootInActiveWindow
        val scrollable = root?.let { findNode(it) { n -> n.isScrollable } }
        if (scrollable != null) {
            val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            if (scrollable.performAction(action)) return true
        }
        val m = resources.displayMetrics
        val x = m.widthPixels / 2f
        val top = m.heightPixels * 0.30f
        val bottom = m.heightPixels * 0.70f
        return if (forward) swipe(x, bottom, x, top) else swipe(x, top, x, bottom)
    }
}

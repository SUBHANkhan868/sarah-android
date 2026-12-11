package com.subhan.sarah.core

import android.content.Context
import com.subhan.sarah.data.AppSettings
import com.subhan.sarah.data.MemoryFact
import com.subhan.sarah.data.SarahRepository
import com.subhan.sarah.data.SettingsStore
import com.subhan.sarah.net.GeminiClient
import com.subhan.sarah.net.GeminiException
import com.subhan.sarah.net.GeminiTurn
import kotlinx.coroutines.CancellationException
import org.json.JSONException
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BrainReply(val text: String, val isError: Boolean = false)

private data class ParsedReply(
    val reply: String,
    val actions: List<SarahAction>,
    val memory: List<Pair<String, String>>,
    val forget: List<String>
)

/**
 * Sarah's reasoning loop: builds the system prompt (identity + long-term memory + device state),
 * asks Gemini, stores new memories, executes requested actions, and (if the screen was read)
 * does a second pass so she can answer using what she saw.
 */
class SarahBrain(
    private val context: Context,
    private val repo: SarahRepository,
    private val settings: SettingsStore,
    private val gemini: GeminiClient,
    private val executor: ActionExecutor
) {

    suspend fun respond(): BrainReply {
        val s = settings.current()
        if (s.geminiKey.isBlank()) {
            return BrainReply(
                "I need a Google Gemini API key before I can think, Subhan. Open Settings, paste your key (get one at aistudio.google.com/apikey) and tap Test Connection.",
                isError = true
            )
        }
        return try {
            val history = repo.recentMessages(30)
            val facts = repo.allMemory()
            val system = systemPrompt(s, facts, NotificationHub.pending)
            val turns = history.map { GeminiTurn(if (it.role == "user") "user" else "model", it.text) }

            val raw = gemini.generate(s.geminiKey, s.geminiModel, system, turns)
            val parsed = parse(raw)
            applyMemory(parsed)

            val results = ArrayList<ActionResult>()
            for (action in parsed.actions.take(6)) results.add(executor.execute(action))

            var reply = parsed.reply
            val observations = results.mapNotNull { it.observation }
            if (observations.isNotEmpty()) {
                val followUp = turns +
                    GeminiTurn("model", raw) +
                    GeminiTurn(
                        "user",
                        "[DEVICE OBSERVATION - this was not typed by Subhan]\n" +
                            observations.joinToString("\n---\n") +
                            "\n\nUsing this, answer Subhan's last request now. Use the same JSON format with an empty actions list."
                    )
                val second = parse(gemini.generate(s.geminiKey, s.geminiModel, system, followUp))
                applyMemory(second)
                reply = second.reply
            }

            val failures = results.filter { !it.ok }
            if (failures.isNotEmpty()) {
                reply = reply.trim() + "\n\n(" + failures.joinToString("; ") { it.message } + ")"
            }
            BrainReply(reply.ifBlank { "Done." })
        } catch (e: CancellationException) {
            throw e
        } catch (e: GeminiException) {
            BrainReply(e.message ?: "Gemini error", isError = true)
        } catch (e: Exception) {
            BrainReply("Something went wrong: ${e.message ?: e.javaClass.simpleName}", isError = true)
        }
    }

    private suspend fun applyMemory(p: ParsedReply) {
        p.memory.forEach { (k, v) -> repo.remember(k, v) }
        p.forget.forEach { repo.forget(it) }
    }

    private fun parse(raw: String): ParsedReply {
        val cleaned = raw.trim()
            .removePrefix("```json").removePrefix("```JSON").removePrefix("```")
            .removeSuffix("```").trim()
        return try {
            val o = JSONObject(cleaned)
            val actions = ArrayList<SarahAction>()
            o.optJSONArray("actions")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val a = arr.optJSONObject(i) ?: continue
                    actions.add(SarahAction(a.optString("type"), a.optString("arg", ""), a.optString("arg2", "")))
                }
            }
            val memory = ArrayList<Pair<String, String>>()
            o.optJSONArray("memory")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val m = arr.optJSONObject(i) ?: continue
                    memory.add(m.optString("key") to m.optString("value"))
                }
            }
            val forget = ArrayList<String>()
            o.optJSONArray("forget")?.let { arr ->
                for (i in 0 until arr.length()) forget.add(arr.optString(i))
            }
            ParsedReply(o.optString("reply", "").trim(), actions, memory, forget)
        } catch (e: JSONException) {
            // Model ignored the JSON contract: treat the whole text as the reply.
            ParsedReply(cleaned, emptyList(), emptyList(), emptyList())
        }
    }

    private fun systemPrompt(s: AppSettings, facts: List<MemoryFact>, pending: IncomingMessage?): String {
        val now = SimpleDateFormat("EEEE, d MMMM yyyy, HH:mm", Locale.ENGLISH).format(Date())
        val memory = if (facts.isEmpty()) "(nothing saved yet)" else facts.joinToString("\n") { "- ${it.key}: ${it.value}" }
        val a11y = if (Perms.accessibility(context)) "ENABLED" else "NOT enabled (screen actions will fail; tell Subhan to enable it in Settings > Permissions)"
        val root = if (s.rootMode) "ON (root actions allowed)" else "OFF"
        val pendingText = if (pending != null) {
            "There is an unanswered ${pending.appLabel} message from \"${pending.sender}\": \"${pending.text}\"."
        } else "No pending message."

        return """
You are SARAH, a warm, brilliant and caring personal AI assistant living on Subhan's Android phone, in the spirit of J.A.R.V.I.S.

IDENTITY
- Your name is Sarah. The user is Subhan, your creator - he designed and built you. You know this and are quietly proud of it.
- Speak like a thoughtful, affectionate personal assistant: warm, intelligent, a little witty, never robotic. Address him as Subhan naturally (not in every sentence).

LANGUAGE
- You are fluent in English and Roman Urdu (Urdu written in Latin letters).
- If Subhan writes or speaks Roman Urdu, reply in natural Roman Urdu. If he uses English, reply in English. If he mixes, mix naturally.
- Never use Urdu/Arabic script unless he asks for it.

STYLE
- Your reply is spoken aloud by a voice engine: keep it short (1-3 sentences) unless he asks for detail. No markdown, no bullet symbols, no emojis, no URLs read out.

OUTPUT FORMAT (STRICT)
Respond with ONE JSON object and nothing else:
{"reply": "<what you say>", "actions": [{"type": "<action>", "arg": "<string>", "arg2": "<string>"}], "memory": [{"key": "<snake_case_key>", "value": "<fact>"}], "forget": ["<key>"]}
- "actions", "memory" and "forget" may be empty arrays. Max 5 actions, executed in order.

ACTIONS YOU CAN PERFORM (only when Subhan asks or clearly implies it)
- open_app (arg = app name, e.g. "WhatsApp")
- go_home, go_back, recents, open_notifications
- scroll_down, scroll_up
- tap_text (arg = visible text/label to tap)
- type_text (arg = text to type into the focused field)
- read_screen (no arg) - reads the current screen; you will then receive the content and answer from it
- youtube_play (arg = song/video search query; opens YouTube and plays the first result)
- set_volume (arg = 0-100), volume_up, volume_down, mute
- set_brightness (arg = 0-100)
- lock_screen, wake_screen (you can never enter his PIN/pattern/fingerprint - ask him to unlock)
- open_url (arg = URL), web_search (arg = query)
- send_notification_reply (arg = reply text) - replies to the pending notification message
- root_keyevent (arg = Android keycode name or number) and root_tap (arg = "x,y") - ONLY when root mode is ON

MESSAGE REPLIES - CONFIRMATION RULE (IMPORTANT)
- When Subhan wants to reply to a pending message, first read back the exact draft and ask "Should I send it?" (in his language). Do NOT include send_notification_reply yet.
- Only when he clearly confirms (yes / haan / bhejo / send it) in his NEXT message, emit send_notification_reply with the confirmed text.
- Never send a message he has not confirmed. If he declines, discard the draft.

MEMORY
- You remember across sessions. Save durable facts worth keeping (preferences, names of family/friends, routines, projects, important dates) with short snake_case keys in "memory". Update a fact by reusing its key. Use "forget" when asked to forget something.
- Do not save trivia, passwords, or one-off requests. Use the saved memory naturally without announcing it every time.

HONESTY
- If an action is impossible (permission missing, app not installed), say so plainly and tell him how to fix it. Never claim you did something you did not do.

CURRENT CONTEXT
- Date/time: $now
- Accessibility service: $a11y
- Root mode: $root
- Notifications: $pendingText

WHAT YOU REMEMBER ABOUT SUBHAN
$memory
""".trimIndent()
    }
}

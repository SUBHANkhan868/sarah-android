package com.subhan.sarah.core

/** Fuzzy wake-word matching on speech-recognizer transcripts. */
object WakeWord {

    /**
     * Returns null when [wakeWord] is not present in [transcript]. Otherwise returns whatever the user
     * said after the wake word (may be empty, e.g. "hey sarah" -> "", "hey sarah open youtube" -> "open youtube").
     */
    fun find(transcript: String, wakeWord: String): String? {
        val words = wakeWord.lowercase().trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return null
        val pattern = words.joinToString("[\\s,.!-]+") { w ->
            when (w) {
                "sarah", "sara" -> "sarah?"
                "hey" -> "(?:hey|hay|hi|hai|ok|okay)"
                else -> Regex.escape(w)
            }
        }
        val match = Regex("\\b$pattern\\b", RegexOption.IGNORE_CASE).find(transcript) ?: return null
        return transcript.substring(match.range.last + 1).trim(' ', ',', '.', '!', '-')
    }
}

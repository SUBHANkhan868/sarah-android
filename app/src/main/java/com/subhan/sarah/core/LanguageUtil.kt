package com.subhan.sarah.core

/** Lightweight heuristic to detect Roman Urdu (Urdu written in Latin letters). */
object LanguageUtil {

    private val romanUrduWords = setOf(
        "hai", "hain", "hun", "ho", "tha", "thi", "kya", "kyun", "kyu", "nahi", "nahin", "mujhe", "mera", "meri",
        "mere", "aap", "ap", "tum", "tumhe", "tumhara", "karo", "kar", "kro", "karna", "batao", "bata", "acha",
        "achha", "theek", "thik", "shukriya", "salam", "assalam", "kaise", "kaisi", "kaisa", "abhi", "wala",
        "wali", "bhi", "aur", "se", "ko", "ka", "ki", "ke", "mein", "yaar", "yar", "chalo", "kholo", "chalao",
        "lagao", "sunao", "bhejo", "likho", "jao", "dikhao", "bolo", "kahan", "kab", "kaun", "kuch", "bohat",
        "bahut", "zara", "please", "jawab", "dena", "haan", "han", "nai", "ji", "janab", "sarah"
    ).minus(setOf("please", "sarah", "ho"))

    fun isRomanUrdu(text: String): Boolean {
        val tokens = text.lowercase().split(Regex("[^a-z]+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return false
        val hits = tokens.count { it in romanUrduWords }
        return hits >= 2 || (tokens.size <= 3 && hits >= 1)
    }
}

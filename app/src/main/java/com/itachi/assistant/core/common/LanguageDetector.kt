package com.itachi.assistant.core.common

import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deterministic, offline language detector supporting English, Hindi (Devanagari),
 * and Hinglish (Romanized Hindi mixed with English).
 */
@Singleton
class LanguageDetector @Inject constructor() {

    private val hinglishMarkers: Set<String> = setOf(
        "kya", "hai", "hain", "hoon", "hun", "ho", "tha", "thi", "the",
        "mera", "meri", "mere", "tum", "tera", "teri", "aap", "aapka", "aapki",
        "mujhe", "mujhko", "hamara", "hum", "kaise", "kaisa", "kaisi", "kahan",
        "kab", "kaun", "kyu", "kyun", "nahi", "nahin", "haan", "han", "accha",
        "acha", "theek", "thik", "batao", "batado", "bata", "kholo", "khol",
        "karo", "kar", "karna", "kardo", "baje", "waqt", "samay", "aaj", "kal",
        "abhi", "bahut", "thoda", "chalo", "sun", "suno", "sunno", "bolo", "bol",
        "band", "chalu", "baare", "bare", "mein", "me", "se", "ka", "ki", "ke",
        "ko", "aur", "ya", "bhi", "sab", "yeh", "ye", "woh", "wo", "par", "pe",
        "lagao", "bajao", "bhejo", "dikhao", "namaste", "shukriya", "dhanyavad",
        "madad", "mausam", "khabar", "din", "raat", "subah", "shaam", "kitna",
        "kitni", "kitne", "kripaya", "yaar", "bhai", "dost"
    )

    private val devanagariRegex = Regex("[\\u0900-\\u097F]")
    private val wordSplitRegex = Regex("[^a-zA-Z0-9\\u0900-\\u097F']+")

    fun detect(text: String, preferred: AssistantLanguage = AssistantLanguage.AUTO): AssistantLanguage {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) {
            return if (preferred == AssistantLanguage.AUTO) AssistantLanguage.ENGLISH else preferred
        }

        // Devanagari script unambiguously indicates Hindi.
        val devanagariCount = devanagariRegex.findAll(cleaned).count()
        if (devanagariCount >= 2) {
            return AssistantLanguage.HINDI
        }

        val tokens = cleaned
            .lowercase(Locale.ROOT)
            .split(wordSplitRegex)
            .filter { it.isNotBlank() }

        if (tokens.isEmpty()) {
            return if (preferred == AssistantLanguage.AUTO) AssistantLanguage.ENGLISH else preferred
        }

        val markerHits = tokens.count { it in hinglishMarkers }
        val ratio = markerHits.toFloat() / tokens.size.toFloat()

        // Mixed English + Romanized Hindi markers => Hinglish.
        return when {
            markerHits >= 2 -> AssistantLanguage.HINGLISH
            markerHits == 1 && (tokens.size <= 3 || ratio >= 0.25f) -> AssistantLanguage.HINGLISH
            preferred != AssistantLanguage.AUTO -> preferred
            else -> AssistantLanguage.ENGLISH
        }
    }
}

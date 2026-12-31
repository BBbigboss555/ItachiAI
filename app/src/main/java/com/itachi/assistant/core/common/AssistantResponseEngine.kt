package com.itachi.assistant.core.common

import android.content.Context
import android.os.BatteryManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Extension port for future Phase 3 (AI Brain: OpenAI/Gemini + Web Search + Memory)
 * and Phase 4 (JARVIS Phone Control). Keep Phase 1/2 clean and decoupled from LLM APIs.
 */
interface AssistantResponseEngine {
    suspend fun generateResponse(
        userText: String,
        detectedLanguage: AssistantLanguage
    ): String
}

/**
 * Real, honest local Phase 1 conversational engine supporting English, Hindi, and Hinglish.
 * Never fakes device control or weather API calls — clearly flags Phase 3/4 features.
 */
@Singleton
class Phase1LocalResponseEngine @Inject constructor(
    @ApplicationContext private val context: Context
) : AssistantResponseEngine {

    override suspend fun generateResponse(
        userText: String,
        detectedLanguage: AssistantLanguage
    ): String {
        val lower = userText.lowercase(Locale.ROOT)
        val timeText = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
        val dateText = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date())
        val batteryPct = readBatteryPercent()

        return when {
            // Wake-only greetings
            lower.matches(Regex(".*\\b(hello|hi|hey|namaste|suno|yo)\\b.*")) &&
                lower.split(Regex("\\s+")).size <= 4 -> when (detectedLanguage) {
                AssistantLanguage.HINDI -> "हाँ, मैं सुन रहा हूँ। बताइए, मैं आपकी कैसे मदद कर सकता हूँ?"
                AssistantLanguage.HINGLISH -> "Haan, main sun raha hoon. Batao, kya help chahiye?"
                else -> "Yes, I'm listening. How can I assist you?"
            }

            // Identity
            containsAny(lower, "who are you", "tum kaun", "kaun ho", "your name", "tera naam", "itachi") &&
                containsAny(lower, "who", "kaun", "naam", "name", "about yourself", "intro") -> when (detectedLanguage) {
                AssistantLanguage.HINDI ->
                    "मैं इटाची एआई हूँ, आपका व्यक्तिगत वॉइस असिस्टेंट। अभी फेज़ 1 और फेज़ 2 सक्रिय हैं।"
                AssistantLanguage.HINGLISH ->
                    "Main ITACHI AI hoon, tumhara personal voice assistant. Abhi Phase 1 voice aur Phase 2 background modules active hain."
                else ->
                    "I am ITACHI AI, your personal Android voice assistant. Currently running Phase 1 voice and Phase 2 background systems."
            }

            // Time queries
            containsAny(lower, "time", "samay", "waqt", "baje", "कितने बजे", "समय") -> when (detectedLanguage) {
                AssistantLanguage.HINDI -> "अभी $timeText बजे हैं।"
                AssistantLanguage.HINGLISH -> "Abhi time $timeText ho raha hai."
                else -> "It is currently $timeText."
            }

            // Date queries
            containsAny(lower, "date", "today", "tareekh", "tarikh", "aaj ka din", "तारीख", "आज") -> when (detectedLanguage) {
                AssistantLanguage.HINDI -> "आज $dateText है।"
                AssistantLanguage.HINGLISH -> "Aaj $dateText hai."
                else -> "Today is $dateText."
            }

            // Battery status (real Android BatteryManager reading)
            containsAny(lower, "battery", "charge", "बैटरी", "चार्ज") -> when (detectedLanguage) {
                AssistantLanguage.HINDI ->
                    if (batteryPct in 0..100) "आपकी बैटरी अभी $batteryPct प्रतिशत है।"
                    else "मैं अभी बैटरी प्रतिशत नहीं पढ़ पा रहा हूँ।"
                AssistantLanguage.HINGLISH ->
                    if (batteryPct in 0..100) "Phone ki battery abhi $batteryPct percent hai."
                    else "Abhi battery level read nahi ho pa raha hai."
                else ->
                    if (batteryPct in 0..100) "Your device battery is currently at $batteryPct percent."
                    else "I could not read the current battery level."
            }

            // Gratitude
            containsAny(lower, "thank", "shukriya", "dhanyavad", "धन्यवाद", "शुक्रिया") -> when (detectedLanguage) {
                AssistantLanguage.HINDI -> "आपका स्वागत है। कुछ और पूछना है?"
                AssistantLanguage.HINGLISH -> "Koi baat nahi, anytime. Kuch aur help chahiye?"
                else -> "You're welcome. Anything else you need?"
            }

            // Explicit Phase 4 phone control requests (honest boundary — do not fake action!)
            containsAny(
                lower,
                "open ", "kholo", "khol ", "call ", "alarm", "sms", "message",
                "whatsapp", "youtube", "spotify", "camera", "flashlight", "wifi",
                "bluetooth", "brightness", "volume", "maps", "खोलो", "अलार्म", "कैमरा"
            ) -> when (detectedLanguage) {
                AssistantLanguage.HINDI ->
                    "मैंने सुना: \"$userText\"। ऐप और फ़ोन कंट्रोल फेज़ 4 (JARVIS कंट्रोल) में जोड़ा जाएगा। अभी केवल वॉइस और बैकग्राउंड मॉड्यूल सक्रिय हैं।"
                AssistantLanguage.HINGLISH ->
                    "Maine suna: \"$userText\". Phone aur app control Phase 4 mein integrate hoga. Abhi Phase 1 voice aur Phase 2 background active hain."
                else ->
                    "I heard: \"$userText\". App launching and device control will be connected in Phase 4. Right now Phase 1 voice and Phase 2 background are active."
            }

            // Explicit Phase 3 AI knowledge / weather / search requests
            containsAny(
                lower,
                "weather", "mausam", "news", "khabar", "nvidia", "batao",
                "explain", "search", "google", "मौसम", "खबर", "बताओ"
            ) -> when (detectedLanguage) {
                AssistantLanguage.HINDI ->
                    "मैंने आपका प्रश्न सुना: \"$userText\"। लाइव वेब सर्च और एआई ब्रेन (Phase 3) अभी नहीं जुड़े हैं।"
                AssistantLanguage.HINGLISH ->
                    "Suna maine: \"$userText\". Live AI brain aur weather/web search Phase 3 mein connect honge."
                else ->
                    "I heard: \"$userText\". Live AI reasoning and web search will be connected in Phase 3."
            }

            // Default conversational echo confirmation
            else -> when (detectedLanguage) {
                AssistantLanguage.HINDI ->
                    "आपने कहा: \"$userText\"। मैं सुन रहा हूँ और बातचीत के लिए तैयार हूँ।"
                AssistantLanguage.HINGLISH ->
                    "Aapne kaha: \"$userText\". Main continuous mode mein sun raha hoon."
                else ->
                    "You said: \"$userText\". I'm listening in continuous mode."
            }
        }
    }

    private fun readBatteryPercent(): Int {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return -1
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    private fun containsAny(text: String, vararg needles: String): Boolean {
        return needles.any { text.contains(it) }
    }
}

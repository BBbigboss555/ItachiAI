package com.itachi.assistant

import com.itachi.assistant.core.common.AssistantLanguage
import com.itachi.assistant.core.common.LanguageDetector
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class LanguageDetectorTest {

    private lateinit var detector: LanguageDetector

    @Before
    fun setup() {
        detector = LanguageDetector()
    }

    @Test
    fun detectsEnglishSentence() {
        val result = detector.detect("Set an alarm for 6 AM tomorrow morning")
        assertEquals(AssistantLanguage.ENGLISH, result)
    }

    @Test
    fun detectsHindiDevanagari() {
        val result = detector.detect("आज मौसम कैसा है")
        assertEquals(AssistantLanguage.HINDI, result)
    }

    @Test
    fun detectsHinglishCameraCommand() {
        val result = detector.detect("Hey Itachi, mere phone ka camera kholo")
        assertEquals(AssistantLanguage.HINGLISH, result)
    }

    @Test
    fun detectsHinglishQuestion() {
        val result = detector.detect("Aaj weather kaisa hai?")
        assertEquals(AssistantLanguage.HINGLISH, result)
    }

    @Test
    fun detectsHinglishExplanationRequest() {
        val result = detector.detect("Itachi mujhe NVIDIA GTX ke baare mein batao")
        assertEquals(AssistantLanguage.HINGLISH, result)
    }

    @Test
    fun fallsBackToPreferredWhenBlank() {
        val result = detector.detect("   ", preferred = AssistantLanguage.HINDI)
        assertEquals(AssistantLanguage.HINDI, result)
    }
}

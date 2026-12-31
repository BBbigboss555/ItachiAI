package com.itachi.assistant

import com.itachi.assistant.core.audio.MicArbiter
import com.itachi.assistant.core.audio.MicOwner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MicArbiterTest {

    private lateinit var arbiter: MicArbiter

    @Before
    fun setup() {
        arbiter = MicArbiter()
    }

    @Test
    fun speechRecognitionPreemptsWakeWordCleanly() {
        assertTrue(arbiter.tryAcquire(MicOwner.WAKE_WORD))
        assertEquals(MicOwner.WAKE_WORD, arbiter.currentOwner())

        assertTrue(arbiter.tryAcquire(MicOwner.SPEECH_RECOGNITION))
        assertEquals(MicOwner.SPEECH_RECOGNITION, arbiter.currentOwner())
    }

    @Test
    fun wakeWordCannotStealActiveSpeechRecognition() {
        assertTrue(arbiter.tryAcquire(MicOwner.SPEECH_RECOGNITION))
        assertFalse(arbiter.tryAcquire(MicOwner.WAKE_WORD))
        assertEquals(MicOwner.SPEECH_RECOGNITION, arbiter.currentOwner())
    }

    @Test
    fun privacyPauseBlocksAllMicAcquisitions() {
        arbiter.setPrivacyPaused(true)
        assertFalse(arbiter.tryAcquire(MicOwner.WAKE_WORD))
        assertFalse(arbiter.tryAcquire(MicOwner.SPEECH_RECOGNITION))

        arbiter.setPrivacyPaused(false)
        assertTrue(arbiter.tryAcquire(MicOwner.WAKE_WORD))
    }

    @Test
    fun releaseOnlyClearsMatchingOwner() {
        assertTrue(arbiter.tryAcquire(MicOwner.SPEECH_RECOGNITION))
        arbiter.release(MicOwner.WAKE_WORD)
        assertEquals(MicOwner.SPEECH_RECOGNITION, arbiter.currentOwner())

        arbiter.release(MicOwner.SPEECH_RECOGNITION)
        assertEquals(MicOwner.NONE, arbiter.currentOwner())
    }
}

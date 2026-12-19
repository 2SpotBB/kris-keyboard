package com.kris.keyboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SilenceDetectorTest {
    private val d = SilenceDetector(threshold = 1000, silenceMs = 3000)

    @Test fun noStopBeforeSpeech() {
        (0..100L).forEach { assertFalse(d.onChunk(10, it * 100)) }
        assertFalse(d.heardSpeech)
    }
    @Test fun stopsAfterThreeSecondsOfSilenceFollowingSpeech() {
        assertFalse(d.onChunk(5000, 0))
        assertFalse(d.onChunk(10, 2900))
        assertTrue(d.onChunk(10, 3000))
        assertTrue(d.heardSpeech)
    }
    @Test fun speechResetsSilenceTimer() {
        d.onChunk(5000, 0); d.onChunk(10, 2000); d.onChunk(5000, 2500)
        assertFalse(d.onChunk(10, 5000)); assertTrue(d.onChunk(10, 5500))
    }
    @Test fun quietSpeechCountsAtDefaultThreshold() {
        val def = SilenceDetector(); def.onChunk(500, 0); assertTrue(def.heardSpeech)
    }

    @Test fun rmsOfConstantSignal() = assertEquals(1000, rms(ShortArray(10) { 1000 }, 10))
}

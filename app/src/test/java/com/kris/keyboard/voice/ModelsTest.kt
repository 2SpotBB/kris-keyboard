package com.kris.keyboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsTest {
    private val all = listOf(
        "gemini-3.5-flash", "gemini-3.5-flash-lite", "gemini-3.5-transcribe", "gemini-3.5-transcribe-live",
        "gemini-3.5-flash-preview-tts", "gemini-3.5-flash-image", "gemini-3.7-flash", "gemini-3.1-pro-preview",
    )

    @Test fun transcribeModelsAreRecognised() {
        assertTrue(Models.isTranscribe("gemini-3.5-transcribe"))
        assertTrue(Models.isTranscribe("gemini-3.5-transcribe-preview"))
        assertFalse(Models.isTranscribe("gemini-3.5-flash-lite"))
    }

    @Test fun dictationListPutsTranscribeFirstAndDropsUnusable() {
        assertEquals(
            listOf("gemini-3.5-transcribe", "gemini-3.1-pro-preview", "gemini-3.5-flash", "gemini-3.5-flash-lite", "gemini-3.7-flash"),
            Models.forDictation(all),
        )
    }

    @Test fun fixListHasNoTranscribeModels() {
        assertEquals(
            listOf("gemini-3.1-pro-preview", "gemini-3.5-flash", "gemini-3.5-flash-lite", "gemini-3.7-flash"),
            Models.forFix(all),
        )
    }

    @Test fun knownPricesMatchLongestName() {
        assertEquals(ModelPrice(0.30, 0.30, 2.50), Models.price("gemini-3.5-flash-lite"))
        assertEquals(ModelPrice(1.50, null, 9.00), Models.price("gemini-3.5-flash"))
        assertEquals(ModelPrice(2.0, 2.0, 12.0), Models.price("gemini-3.5-transcribe-preview"))
        assertNull(Models.price("gemini-3.7-flash"))
    }
}

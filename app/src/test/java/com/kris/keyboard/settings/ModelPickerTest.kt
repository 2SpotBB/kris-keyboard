package com.kris.keyboard.settings

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kris.keyboard.usage.Pricing
import com.kris.keyboard.voice.ModelList
import com.kris.keyboard.voice.Models
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ModelPickerTest {
    @get:Rule val rule = createComposeRule()

    @Test fun choosingFromTheListPicksTheModel() {
        var picked: String? = null
        rule.setContent {
            ModelPicker("Model", "gemini-3.5-transcribe", Models::forDictation,
                load = { ModelList.Ok(listOf("gemini-3.5-flash-lite", "gemini-3.5-transcribe", "gemini-3.5-flash-preview-tts")) },
                onModel = { picked = it })
        }
        rule.onNodeWithText("Choose").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("gemini-3.5-flash-preview-tts").assertDoesNotExist()
        rule.onNodeWithText("gemini-3.5-flash-lite").performClick()
        rule.waitForIdle()
        assertEquals("gemini-3.5-flash-lite", picked)
    }

    @Test fun badKeySaysSo() {
        rule.setContent { ModelPicker("Model", "x", Models::forFix, load = { ModelList.BadKey }, onModel = {}) }
        rule.onNodeWithText("Choose").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Gemini rejected the API key", substring = true).assertExists()
    }

    @Test fun pickingAModelWithAKnownPriceUpdatesUsagePrices() {
        val p = Pricing.DEFAULT
        assertEquals(p.copy(dictIn = 0.30, dictOut = 2.50), withDictationPrice(p, "gemini-3.5-flash-lite"))
        assertEquals(p, withDictationPrice(p, "gemini-3.5-flash"))      // audio price unknown: leave as is
        assertEquals(p.copy(fixIn = 1.50, fixOut = 9.00), withFixPrice(p, "gemini-3.5-flash"))
        assertEquals(p, withFixPrice(p, "gemini-9-unknown"))
    }
}

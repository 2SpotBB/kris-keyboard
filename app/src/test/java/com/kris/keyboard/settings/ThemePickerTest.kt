package com.kris.keyboard.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kris.keyboard.ui.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThemePickerTest {
    @get:Rule val rule = createComposeRule()

    @Test fun neonShowsItsSlidersOnlyWhenChosen() {
        var theme by mutableStateOf(ThemeMode.DARK)
        rule.setContent { ThemePicker(theme, 4, 6, onTheme = { theme = it }, onSpeed = {}, onGlow = {}) }
        rule.onNodeWithText("Lighting speed: 4").assertDoesNotExist()
        rule.onNodeWithText("Neon RGB").performClick(); rule.waitForIdle()
        assertEquals(ThemeMode.NEON, theme)
        rule.onNodeWithText("Lighting speed: 4").assertExists()
        rule.onNodeWithText("Glow: 6").assertExists()
    }

    @Test fun appleThemesAreOffered() {
        var theme by mutableStateOf(ThemeMode.DARK)
        rule.setContent { ThemePicker(theme, 4, 6, onTheme = { theme = it }, onSpeed = {}, onGlow = {}) }
        rule.onNodeWithText("Apple light").performClick(); rule.waitForIdle()
        assertEquals(ThemeMode.APPLE_LIGHT, theme)
        rule.onNodeWithText("Apple dark").performClick(); rule.waitForIdle()
        assertEquals(ThemeMode.APPLE_DARK, theme)
    }

    @Test fun neon3dHasTheLightingSliders() {
        var theme by mutableStateOf(ThemeMode.DARK)
        rule.setContent { ThemePicker(theme, 4, 6, onTheme = { theme = it }, onSpeed = {}, onGlow = {}) }
        rule.onNodeWithText("Neon 3D").performClick(); rule.waitForIdle()
        assertEquals(ThemeMode.NEON_3D, theme)
        rule.onNodeWithText("Lighting speed: 4").assertExists()
    }
}

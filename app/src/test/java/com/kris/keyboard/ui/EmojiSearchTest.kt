package com.kris.keyboard.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EmojiSearchTest {
    @get:Rule val rule = createComposeRule()

    @Test fun showsQueryAndResultsAndTypesAPick() {
        val typed = mutableListOf<String>()
        var back = 0
        rule.setContent {
            EmojiSearchBar("heart", listOf("❤️", "💔"), KeyboardColors.Dark, onEmoji = { typed += it }, onBack = { back++ })
        }
        rule.onNodeWithText("heart").assertExists()
        rule.onNodeWithText("💔").performClick()
        rule.onNodeWithTag("emoji:back").performClick(); rule.waitForIdle()
        assertEquals(listOf("💔"), typed); assertEquals(1, back)
    }

    @Test fun emptyQueryAndNoResults() {
        rule.setContent { EmojiSearchBar("", emptyList(), KeyboardColors.Dark, onEmoji = {}, onBack = {}) }
        rule.onNodeWithText("Search emoji · ค้นหา").assertExists()
        rule.onNodeWithText("Type a word in English or Thai").assertExists()
    }

    @Test fun nothingFound() {
        rule.setContent { EmojiSearchBar("zzz", emptyList(), KeyboardColors.Dark, onEmoji = {}, onBack = {}) }
        rule.onNodeWithText("No emoji found").assertExists()
    }
}

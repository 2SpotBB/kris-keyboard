package com.kris.keyboard.ui

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.kris.keyboard.emoji.EmojiData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EmojiPanelTest {
    @get:Rule val rule = createComposeRule()
    private val typed = mutableListOf<String>()
    private val tones = mutableListOf<Pair<String, String>>()
    private var deletes = 0
    private val data = EmojiData.parse(
        (listOf(
            "0\t😀\t\tgrinning|smile\tยิ้ม",
            "1\t👋\t👋🏻,👋🏼,👋🏽,👋🏾,👋🏿\twaving hand\tโบกมือ",
        ) + (1..60).map { "4\t🍎$it\t\tfood\tอาหาร" } + listOf("9\t🇹🇭\t\tflag Thailand\tธงไทย")).asSequence(),
    ) { true }

    private var abc = 0
    private fun show(d: EmojiData? = data, toneOf: (String) -> String? = { null }) =
        rule.setContent {
            EmojiPanel(
                data = d, toneOf = toneOf, colors = KeyboardColors.Dark, height = 300.dp,
                onEmoji = { typed += it }, onTone = { b, t -> tones += b to t }, onDelete = { deletes++ }, onAbc = { abc++ },
            )
        }

    @Test fun tapTypesTheEmoji() {
        show(); rule.onNodeWithText("😀").performClick(); rule.waitForIdle()
        assertEquals(listOf("😀"), typed)
    }

    @Test fun gridStartsWithCategoriesAndHasNoRecentTab() {
        show(); rule.onNodeWithText("Smileys & people").assertExists()
        rule.onNodeWithText("Recent").assertDoesNotExist(); rule.onNodeWithTag("tab:RECENT").assertDoesNotExist()
    }

    @Test fun abcSitsBottomLeftAndGoesBackToLetters() {
        show()
        val abcBox = rule.onNodeWithTag("emoji:abc").getBoundsInRoot()
        val firstTab = rule.onNodeWithTag("tab:SMILEYS_PEOPLE").getBoundsInRoot()
        assertTrue(abcBox.left < firstTab.left)
        assertEquals(abcBox.top.value, firstTab.top.value, 8f)
        rule.onNodeWithTag("emoji:abc").performClick(); rule.waitForIdle()
        assertEquals(1, abc)
    }

    @Test fun tabScrollsToItsCategory() {
        show()
        rule.onNodeWithText("Flags").assertDoesNotExist()
        rule.onNodeWithTag("tab:FLAGS").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Flags").assertExists()
        rule.onNodeWithText("🇹🇭").assertExists()
    }

    @Test fun holdShowsTonesAndPickingOneIsRememberedAndTyped() {
        show()
        rule.onNodeWithText("👋").performTouchInput { longClick() }; rule.waitForIdle()
        assertEquals(6, rule.onAllNodesWithTag("tone").fetchSemanticsNodes().size)
        rule.onNodeWithText("👋🏽").performClick(); rule.waitForIdle()
        assertEquals(listOf("👋" to "👋🏽"), tones)
        assertEquals(emptyList<String>(), typed)   // the tone pick types it; no double emoji
        rule.onAllNodesWithTag("tone").assertCountEquals0()
    }

    @Test fun rememberedToneShowsAndTapTypesIt() {
        show(toneOf = { if (it == "👋") "👋🏾" else null })
        rule.onNodeWithText("👋🏾").performClick(); rule.waitForIdle()
        assertEquals(listOf("👋🏾"), typed)
    }

    @Test fun gridRedrawsWhenARememberedToneChanges() {
        val tonesState = androidx.compose.runtime.mutableStateMapOf("👋" to "👋🏽")
        show(toneOf = { tonesState[it] })
        rule.onNodeWithText("👋🏽").assertExists()
        tonesState["👋"] = "👋🏿"; rule.waitForIdle()
        rule.onNodeWithText("👋🏿").performClick(); rule.waitForIdle()
        assertEquals(listOf("👋🏿"), typed)
    }

    @Test fun deleteTab() {
        show(); rule.onNodeWithTag("emoji:delete").performClick(); rule.waitForIdle()
        assertEquals(1, deletes)
    }

    @Test fun loadingWhenDataNotReady() {
        show(d = null); rule.onNodeWithText("Loading…").assertExists()
    }

    @Test fun topRowHasSearchAndRecentEmoji() {
        var search = 0
        rule.setContent { EmojiTopBar(KeyboardColors.Dark, listOf("🔥", "🙏"), onSearch = { search++ }, onEmoji = { typed += it }) }
        rule.onNodeWithTag("emoji:search").performClick()
        rule.onNodeWithText("🙏").performClick(); rule.waitForIdle()
        assertEquals(1, search); assertEquals(listOf("🙏"), typed)
    }

    @Test fun topRowExplainsWhenThereAreNoRecents() {
        rule.setContent { EmojiTopBar(KeyboardColors.Dark, emptyList(), onSearch = {}, onEmoji = {}) }
        rule.onNodeWithText("Recent emoji appear here").assertExists()
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountEquals0() =
    assertEquals(0, fetchSemanticsNodes().size)

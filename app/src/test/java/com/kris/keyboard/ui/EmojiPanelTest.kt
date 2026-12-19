package com.kris.keyboard.ui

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

    private fun show(d: EmojiData? = data, recents: List<String> = listOf("🔥"), toneOf: (String) -> String? = { null }) =
        rule.setContent {
            EmojiPanel(
                data = d, recents = recents, toneOf = toneOf, colors = KeyboardColors.Dark, height = 300.dp,
                onEmoji = { typed += it }, onTone = { b, t -> tones += b to t }, onDelete = { deletes++ },
            )
        }

    @Test fun tapTypesTheEmoji() {
        show(); rule.onNodeWithText("😀").performClick(); rule.waitForIdle()
        assertEquals(listOf("😀"), typed)
    }

    @Test fun recentsComeFirst() {
        show(); rule.onNodeWithText("Recent").assertExists(); rule.onNodeWithText("🔥").assertExists()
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

    @Test fun topBarButtons() {
        var search = 0; var abc = 0
        rule.setContent { EmojiTopBar(KeyboardColors.Dark, onSearch = { search++ }, onAbc = { abc++ }) }
        rule.onNodeWithText("Search emoji · ค้นหา").performClick()
        rule.onNodeWithText("ABC").performClick(); rule.waitForIdle()
        assertEquals(1, search); assertEquals(1, abc)
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountEquals0() =
    assertEquals(0, fetchSemanticsNodes().size)

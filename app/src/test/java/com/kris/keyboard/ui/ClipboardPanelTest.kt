package com.kris.keyboard.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.width
import org.junit.Assert.assertTrue
import com.kris.keyboard.clipboard.Clip
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ClipboardPanelTest {
    @get:Rule val rule = createComposeRule()
    private val calls = mutableListOf<String>()

    private fun show(items: List<Clip>) = rule.setContent {
        ClipboardPanel(
            items = items, colors = KeyboardColors.Dark, height = 260.dp,
            onPaste = { calls += "paste $it" }, onPin = { t, p -> calls += "pin $t $p" },
            onRemove = { calls += "remove $it" }, onAbc = { calls += "abc" },
        )
    }

    @Test fun emptyShowsHint() {
        show(emptyList()); rule.onNodeWithText("Copied text appears here").assertExists()
    }

    @Test fun tapPastesPinTogglesRemoveDeletes() {
        show(listOf(Clip("1 Example Rd.", pinned = true, at = 2), Clip("https://example.com", pinned = false, at = 1)))
        rule.onAllNodesWithTag("clip:item").assertCountEquals(2)
        rule.onNodeWithText("https://example.com").performClick()
        rule.onAllNodesWithTag("clip:pin")[0].performClick()
        rule.onAllNodesWithTag("clip:pin")[1].performClick()
        rule.onAllNodesWithTag("clip:remove")[1].performClick()
        rule.onNodeWithTag("clip:abc").performClick()
        assertEquals(listOf("paste https://example.com", "pin 1 Example Rd. false", "pin https://example.com true",
            "remove https://example.com", "abc"), calls)
    }

    @Test fun topBarClearAndClose() {
        rule.setContent { ClipboardTopBar(KeyboardColors.Dark, onClear = { calls += "clear" }, onClose = { calls += "close" }) }
        rule.onNodeWithTag("clip:clear").performClick(); rule.onNodeWithTag("clip:close").performClick()
        assertEquals(listOf("clear", "close"), calls)
    }

    @Test fun pasteChipInStrip() {
        rule.setContent {
            SuggestionStrip(
                chip = null, notice = null, showMic = true, colors = KeyboardColors.Dark,
                onMic = {}, onUndo = {}, onRetry = {}, onSettings = {},
                showClipboard = true, onClipboard = { calls += "open" },
                pasteChip = "hello world", onPasteChip = { calls += "pasteChip" },
            )
        }
        rule.onNodeWithTag("chip:paste").performClick(); rule.onNodeWithTag("clipboard").performClick()
        assertEquals(listOf("pasteChip", "open"), calls)
    }

    @Test fun quickButtonsTypeTheirText() {
        rule.setContent {
            SuggestionStrip(
                chip = null, notice = null, showMic = true, colors = KeyboardColors.Dark,
                onMic = {}, onUndo = {}, onRetry = {}, onSettings = {},
                showClipboard = true, quickAddress = "12 Example", quickPayment = "123-4",
                onQuick = { calls += it },
            )
        }
        rule.onNodeWithTag("quick:address").performClick(); rule.onNodeWithTag("quick:pay").performClick()
        assertEquals(listOf("12 Example", "123-4"), calls)
    }

    @Test fun emptyQuickButtonsAreHidden() {
        rule.setContent {
            SuggestionStrip(
                chip = null, notice = null, showMic = true, colors = KeyboardColors.Dark,
                onMic = {}, onUndo = {}, onRetry = {}, onSettings = {},
                showClipboard = true, quickAddress = "", quickPayment = null,
            )
        }
        rule.onNodeWithTag("quick:address").assertDoesNotExist(); rule.onNodeWithTag("quick:pay").assertDoesNotExist()
    }

    @Config(sdk = [35], qualifiers = "w392dp-h800dp")
    @Test fun compactStripLeavesRoomForWords() {
        rule.setContent {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.width(392.dp)) {
                SuggestionStrip(
                    chip = null, notice = null, showMic = true, colors = KeyboardColors.Dark,
                    onMic = {}, onUndo = {}, onRetry = {}, onSettings = { calls += "settings" },
                    words = listOf("meeting", "the", "tomorrow"), showFix = true, onFix = { calls += "fix" },
                    showClipboard = true, quickAddress = "a", quickPayment = "1",
                )
            }
        }
        val d = rule.density.density
        val first = rule.onNodeWithTag("settings").fetchSemanticsNode().boundsInRoot
        val pay = rule.onNodeWithTag("quick:pay").fetchSemanticsNode().boundsInRoot
        val fix = rule.onNodeWithTag("chip:fix").fetchSemanticsNode().boundsInRoot
        assertTrue("four icons take ${(pay.right - first.left) / d} dp", (pay.right - first.left) / d <= 124f)
        assertTrue("fix button is ${fix.width / d} dp wide", fix.width / d <= 34f)
        rule.onNodeWithText("แก้", substring = true).assertDoesNotExist()
        val words = rule.onAllNodesWithTag("suggestion").fetchSemanticsNodes()
        val room = (words.last().boundsInRoot.right - words.first().boundsInRoot.left) / d
        assertTrue("words get $room dp", room >= 185f)
        assertTrue("still tall enough to tap", first.height / d >= 44f)
        rule.onNodeWithTag("chip:fix").performClick(); rule.onNodeWithTag("settings").performClick()
        assertEquals(listOf("fix", "settings"), calls)
    }

    @Config(sdk = [35], qualifiers = "w392dp-h800dp")
    @Test fun longWordsGetMoreOfTheBarThanShortOnes() {
        rule.setContent {
            SuggestionStrip(
                chip = null, notice = null, showMic = true, colors = KeyboardColors.Dark,
                onMic = {}, onUndo = {}, onRetry = {}, onSettings = {},
                words = listOf("Therefore", "The", "Thermometer"), showFix = true, showClipboard = true, quickAddress = "a", quickPayment = "1",
            )
        }
        val w = rule.onAllNodesWithTag("suggestion").fetchSemanticsNodes().map { it.boundsInRoot.width }
        assertTrue("widths $w", w[0] < w[1] && w[1] < w[2])   // shown as: The | Therefore | Thermometer
    }

    @Test fun suggestionWeights() {
        assertEquals(5f, suggestionWeight("The"), 0f)
        assertEquals(9f, suggestionWeight("Therefore"), 0f)
        assertEquals(5f, suggestionWeight("ที่นี่"), 0f)          // marks don't take width
        assertEquals(14f, suggestionWeight("someone@example.com"), 0f)
    }
}

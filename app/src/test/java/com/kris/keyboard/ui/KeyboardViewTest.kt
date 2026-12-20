package com.kris.keyboard.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.dp
import com.kris.keyboard.ime.FieldKind
import com.kris.keyboard.ime.KeyboardState
import com.kris.keyboard.ime.Lang
import com.kris.keyboard.ime.ShiftState
import com.kris.keyboard.layout.KeyAction
import com.kris.keyboard.layout.LayoutId
import com.kris.keyboard.layout.Layouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KeyboardViewTest {
    @get:Rule val rule = createComposeRule()
    private val actions = mutableListOf<KeyAction>()

    private fun show(shift: ShiftState = ShiftState.OFF, layout: LayoutId = LayoutId.TH) {
        rule.setContent {
            KeyboardView(
                layout = Layouts.get(layout),
                state = KeyboardState(layout, Lang.TH, shift, FieldKind.TEXT),
                colors = KeyboardColors.Dark,
                keyHeight = 46.dp,
                strip = {},
                onKey = { actions += it },
                onHaptic = {},
            )
        }
    }

    @Test fun tapLetterSendsTextAction() {
        show(); rule.onNodeWithTag("key:ก").performClick(); rule.waitForIdle()
        assertEquals(listOf<KeyAction>(KeyAction.Text("ก")), actions)
    }

    @Test fun noBlankCellOnTheThaiKeyboard() {
        show()
        rule.onAllNodesWithTag("blank").assertCountEquals(0)
        rule.onNodeWithText("KKB v1").assertDoesNotExist()
    }

    @Test fun holdingAThaiMarkKeyTypesItsDigit() {
        show(); rule.onNodeWithTag("key:\u00A0ุ").performTouchInput { longClick(durationMillis = 800) }; rule.waitForIdle()
        rule.onNodeWithTag("key:ๆ").performTouchInput { longClick(durationMillis = 800) }; rule.waitForIdle()
        rule.onNodeWithTag("key:\u00A0ุ").performClick(); rule.waitForIdle()
        assertEquals(listOf<KeyAction>(KeyAction.Text("4"), KeyAction.Text("1"), KeyAction.Text("ุ")), actions)
    }

    @Test fun longPressShowsDigitAndCommitsIt() {
        show(); rule.onNodeWithTag("key:ค").performTouchInput { longClick(durationMillis = 800) }; rule.waitForIdle()
        assertEquals(listOf<KeyAction>(KeyAction.Text("6")), actions)
    }

    @Test fun deleteRepeatsWhileHeld() {
        show()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("key:Delete").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithTag("key:Delete").performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertTrue("got ${actions.size}", actions.count { it == KeyAction.Delete } >= 10)
    }

    @Test fun tapThatDriftsOffKeyStillTypesLetter() {
        show()
        rule.onNodeWithTag("key:ค").performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(0f, -height * 0.8f)); up() }
        rule.waitForIdle()
        assertEquals(listOf<KeyAction>(KeyAction.Text("ค")), actions)
    }

    @Test fun deleteRepeatStopsWhenKeyboardGoesAway() {
        var shown by androidx.compose.runtime.mutableStateOf(true)
        rule.setContent {
            if (shown) KeyboardView(
                Layouts.get(LayoutId.TH), KeyboardState(LayoutId.TH, Lang.TH, ShiftState.OFF, FieldKind.TEXT),
                KeyboardColors.Dark, 46.dp, {}, { actions += it }, {},
            )
        }
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("key:Delete").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(600)
        shown = false
        rule.mainClock.advanceTimeBy(100)
        val atRemoval = actions.size
        rule.mainClock.advanceTimeBy(2000)
        assertEquals(atRemoval, actions.size)
    }

    @Test fun deleteRepeatStopsWhenLayoutChangesUnderFinger() {
        var id by androidx.compose.runtime.mutableStateOf(LayoutId.EN)
        rule.setContent {
            KeyboardView(
                Layouts.get(id), KeyboardState(id, Lang.EN, ShiftState.OFF, FieldKind.TEXT),
                KeyboardColors.Dark, 46.dp, {}, { actions += it }, {},
            )
        }
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("key:Delete").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(600)
        id = LayoutId.TH
        rule.mainClock.advanceTimeBy(100)
        val atSwitch = actions.count { it == KeyAction.Delete }
        rule.mainClock.advanceTimeBy(2000)
        assertEquals(atSwitch, actions.count { it == KeyAction.Delete })
    }

    @Test fun overlappingTapsKeepPressOrder() {
        show()
        val a = rule.onNodeWithTag("key:ก").fetchSemanticsNode().boundsInRoot.center
        val b = rule.onNodeWithTag("key:ข").fetchSemanticsNode().boundsInRoot.center
        rule.onRoot().performTouchInput { down(0, a); down(1, b); up(1); up(0) }
        rule.waitForIdle()
        assertEquals(listOf<KeyAction>(KeyAction.Text("ก"), KeyAction.Text("ข")), actions)
    }

    @Test fun shiftKeyShowsOnState() {
        show(shift = ShiftState.ONCE, layout = LayoutId.TH_SHIFT)
        rule.onNodeWithTag("key:Shift").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "on"))
    }

    @Test fun numpadStripStaysShortAndKeysAreOnScreen() {
        show(layout = LayoutId.NUMPAD)
        rule.onNodeWithTag("key:5").assertIsDisplayed()
        val b = rule.onNodeWithTag("key:฿").getBoundsInRoot()
        assertTrue("strip key is ${b.bottom - b.top} tall", b.bottom - b.top <= 48.dp)
    }

    @Test fun tappingTheThaiSmileyOpensEmoji() {
        show(layout = LayoutId.TH)
        rule.onNodeWithTag("key:" + Layouts.EMOJI).performClick(); rule.waitForIdle()
        assertEquals(listOf<KeyAction>(KeyAction.Emoji), actions)
    }

    @Test fun neighbouringKeysLeaveNoDeadGapBetweenThem() {
        show(layout = LayoutId.EN)
        val q = rule.onNodeWithTag("key:q").getBoundsInRoot()
        val w = rule.onNodeWithTag("key:w").getBoundsInRoot()
        val a = rule.onNodeWithTag("key:a").getBoundsInRoot()
        assertEquals(q.right, w.left)        // no gap sideways
        assertEquals(q.bottom, a.top)        // no gap between rows
    }

    @Test fun theSpaceBesideTheHomeRowTypesItsEdgeKey() {
        show(layout = LayoutId.EN)
        val q = rule.onNodeWithTag("key:q").getBoundsInRoot()
        val a = rule.onNodeWithTag("key:a").getBoundsInRoot()
        assertEquals(q.left, a.left)         // the home row starts at the board edge like q-p
        rule.onNodeWithTag("key:a").performTouchInput { click(androidx.compose.ui.geometry.Offset(2f, centerY)) }
        rule.waitForIdle()
        assertEquals(listOf<KeyAction>(KeyAction.Text("a")), actions)
    }

    @Test fun digitHintsAreLargeEnoughToRead() = assertEquals(12f, KeyLook.HINT_SIZE.value, 0f)

    @Test fun tappingTheEnglishSmileyOpensEmoji() {
        show(layout = LayoutId.EN)
        rule.onNodeWithTag("key:" + Layouts.EMOJI).performClick(); rule.waitForIdle()
        assertEquals(listOf<KeyAction>(KeyAction.Emoji), actions)
    }

    // --- 0.7.0 slides ---
    @Test fun spaceTapIsStillSpace() {
        show(); rule.onNodeWithTag("key:ไทย").performClick(); rule.waitForIdle()
        assertEquals(listOf<KeyAction>(KeyAction.Space), actions)
    }

    @Test fun spaceSlideMovesCursorAndTypesNoSpace() {
        show()
        val step = with(rule.density) { 9.dp.toPx() }
        val start = with(rule.density) { 12.dp.toPx() }
        rule.onNodeWithTag("key:ไทย").performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(-(start + step * 3.5f), 0f))
            moveBy(androidx.compose.ui.geometry.Offset(step * 1f, 0f))
            up()
        }
        rule.waitForIdle()
        assertTrue("got $actions", KeyAction.Space !in actions)
        assertEquals(-2, actions.filterIsInstance<KeyAction.MoveCursor>().sumOf { it.by })
    }

    @Test fun deleteSlideSelectsWordsThenDeletes() {
        show()
        val step = with(rule.density) { 28.dp.toPx() }
        val start = with(rule.density) { 16.dp.toPx() }
        rule.onNodeWithTag("key:Delete").performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(-(start + step * 1.5f), 0f))
            up()
        }
        rule.waitForIdle()
        assertEquals(KeyAction.SelectWordsBack(2), actions.filterIsInstance<KeyAction.SelectWordsBack>().last())
        assertEquals(KeyAction.DeleteSelectedWords, actions.last())
        assertEquals(1, actions.count { it == KeyAction.Delete })
    }

    @Test fun deleteSlideBackToStartSelectsNothing() {
        show()
        val start = with(rule.density) { 16.dp.toPx() }
        rule.onNodeWithTag("key:Delete").performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(-(start + 5f), 0f))
            moveBy(androidx.compose.ui.geometry.Offset(start, 0f))
            up()
        }
        rule.waitForIdle()
        assertEquals(KeyAction.SelectWordsBack(0), actions.filterIsInstance<KeyAction.SelectWordsBack>().last())
        assertEquals(KeyAction.DeleteSelectedWords, actions.last())
    }

    @Test fun tapInTheGapAfterLTypesL() {
        show(layout = LayoutId.EN)
        val l = rule.onNodeWithTag("key:l").fetchSemanticsNode().boundsInRoot
        val q = rule.onNodeWithTag("key:?").fetchSemanticsNode().boundsInRoot
        assertTrue("? should be narrower than l's area", q.width < l.width * 0.7f)
        rule.onNodeWithTag("key:l").performTouchInput { click(androidx.compose.ui.geometry.Offset(width - 3f, centerY)) }
        rule.waitForIdle()
        assertEquals(KeyAction.Text("l"), actions.last())
    }

    @Test fun fullStopTapAndHoldForComma() {
        show(layout = LayoutId.EN)
        rule.onNodeWithTag("key:.").performClick(); rule.waitForIdle()
        rule.onNodeWithTag("key:.").performTouchInput { longClick(durationMillis = 800) }; rule.waitForIdle()
        rule.onNodeWithTag("key:@").performClick(); rule.waitForIdle()
        assertEquals(listOf<KeyAction>(KeyAction.Text("."), KeyAction.Text(","), KeyAction.Text("@")), actions)
    }

    @Test fun emojiKeyShowsBloodyBunny() {
        show(layout = LayoutId.EN)
        rule.onNodeWithTag("emoji:bb", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("key:emoji").performClick(); rule.waitForIdle()
        assertEquals(listOf<KeyAction>(KeyAction.Emoji), actions)
    }

    @Test fun fullStopKeyShowsItsCommaOnBothKeyboards() {
        show(layout = LayoutId.EN)
        rule.onNodeWithTag("hint:,", useUnmergedTree = true).assertExists()
    }

    @Test fun thaiFullStopKeyShowsItsComma() {
        show(layout = LayoutId.TH)
        rule.onNodeWithTag("hint:,", useUnmergedTree = true).assertExists()
    }
}

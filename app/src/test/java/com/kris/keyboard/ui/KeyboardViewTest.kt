package com.kris.keyboard.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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

    @Test fun blankKeysIgnoreTaps() {
        show(); rule.onAllNodesWithTag("blank")[0].performClick(); rule.waitForIdle()
        assertTrue(actions.isEmpty())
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

    @Test fun shiftKeyShowsOnState() {
        show(shift = ShiftState.ONCE, layout = LayoutId.TH_SHIFT)
        rule.onNodeWithTag("key:Shift").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "on"))
    }
}

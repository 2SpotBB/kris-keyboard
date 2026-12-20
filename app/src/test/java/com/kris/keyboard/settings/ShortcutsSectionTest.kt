package com.kris.keyboard.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.kris.keyboard.shortcuts.Shortcut
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ShortcutsSectionTest {
    @get:Rule val rule = createComposeRule()
    private val calls = mutableListOf<String>()

    private fun show() = rule.setContent {
        MaterialTheme {
            ShortcutsSection(
                items = listOf(Shortcut("@@", "someone@example.com")),
                onSave = { t, x -> calls += "save $t=$x"; true },
                onRemove = { calls += "remove $it" },
            )
        }
    }

    @Test fun listsShortcuts() {
        show(); rule.onNodeWithText("@@").assertExists(); rule.onNodeWithText("someone@example.com").assertExists()
    }

    @Test fun addsAShortcut() {
        show()
        rule.onNodeWithTag("shortcut:trigger").performTextInput("ty")
        rule.onNodeWithTag("shortcut:text").performTextInput("ขอบคุณครับ")
        rule.onNodeWithTag("shortcut:save").performClick()
        assertEquals(listOf("save ty=ขอบคุณครับ"), calls)
    }

    @Test fun removesAShortcut() {
        show(); rule.onNodeWithTag("shortcut:remove:@@").performClick()
        assertEquals(listOf("remove @@"), calls)
    }

    @Test fun tapRowToEdit() {
        show(); rule.onNodeWithTag("shortcut:row:@@").performClick()
        rule.onNodeWithTag("shortcut:save").performClick()
        assertEquals(listOf("save @@=someone@example.com"), calls)
    }
}

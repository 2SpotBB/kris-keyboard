package com.kris.keyboard.ui

import androidx.compose.ui.text.font.FontWeight
import com.kris.keyboard.suggest.diff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FixHighlightTest {
    @Test fun changedLettersAreBoldWithAStrongTint() {
        val o = "ขออนุญาติ"; val f = "ขออนุญาต"
        val text = fixHighlight(f, diff(o, f), KeyboardColors.Dark)
        assertEquals(f, text.text)
        val styles = text.spanStyles
        assertTrue(styles.isNotEmpty())
        styles.forEach { s ->
            assertEquals(FontWeight.Bold, s.item.fontWeight)
            assertTrue("tint alpha ${s.item.background.alpha}", s.item.background.alpha >= 0.4f)
        }
    }
}

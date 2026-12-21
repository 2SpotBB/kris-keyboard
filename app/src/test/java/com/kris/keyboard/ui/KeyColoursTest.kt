package com.kris.keyboard.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.kris.keyboard.layout.KeyAction
import com.kris.keyboard.layout.KeySpec
import com.kris.keyboard.layout.KeyStyle
import com.kris.keyboard.layout.LayoutId
import com.kris.keyboard.layout.Layouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyColoursTest {
    private val base = KeyboardColors.Dark
    private fun key(id: LayoutId, label: String) = Layouts.get(id).rows.flatten().first { it.label == label || it.label == "\u00A0$label" }
    private val enter = Layouts.get(LayoutId.EN).rows.last().last()
    private val shift = Layouts.get(LayoutId.EN).rows[3].first()
    private val space = Layouts.get(LayoutId.EN).rows.last().first { it.action == KeyAction.Space }
    /** The space bar is drawn as a letter key in every theme. */
    private val plainSpace = if (space.style == KeyStyle.Letter) base.letterKey else base.functionKey

    @Test fun defaultsChangeNothing() {
        val c = base.withKeyColours(KeyTint.DEFAULT, KeyTint.DEFAULT, VowelShade.SAME)
        assertEquals(base.enterKey, c.keyFill(enter, shiftOn = false).first)
        assertEquals(base.functionKey, c.keyFill(shift, shiftOn = false).first)
        assertEquals(plainSpace, c.keyFill(space, shiftOn = false).first)
        assertEquals(base.letterKey, c.keyFill(key(LayoutId.TH, "า"), shiftOn = false).first)
    }

    @Test fun orangeEnterAndShift() {
        val c = base.withKeyColours(KeyTint.ORANGE, KeyTint.DEFAULT, VowelShade.SAME)
        assertEquals(KeyTint.ORANGE.color, c.keyFill(enter, false).first)
        assertEquals(KeyTint.ORANGE.color, c.keyFill(shift, false).first)
        assertEquals(plainSpace, c.keyFill(space, false).first)
        assertEquals(base.letterKey, c.keyFill(key(LayoutId.EN, "a"), false).first)
    }

    @Test fun shiftStillShowsWhenItIsOn() {
        val c = base.withKeyColours(KeyTint.ORANGE, KeyTint.DEFAULT, VowelShade.SAME)
        val on = c.keyFill(shift, shiftOn = true)
        assertTrue(on.first != KeyTint.ORANGE.color)
        assertEquals(base.shiftOnKey to base.shiftOnIcon, on)
    }

    @Test fun labelsStayReadableOnEveryTint() {
        KeyTint.entries.filter { it.color != null }.forEach { t ->
            val (bg, fg) = base.withKeyColours(t, t, VowelShade.SAME).keyFill(enter, false)
            val contrast = (maxOf(bg.luminance(), fg.luminance()) + 0.05f) / (minOf(bg.luminance(), fg.luminance()) + 0.05f)
            assertTrue("$t contrast $contrast", contrast >= 3f)
        }
    }

    @Test fun spaceBarTint() {
        val c = base.withKeyColours(KeyTint.DEFAULT, KeyTint.BLUE, VowelShade.SAME)
        assertEquals(KeyTint.BLUE.color, c.keyFill(space, false).first)
        assertEquals(base.enterKey, c.keyFill(enter, false).first)
    }

    @Test fun thaiVowelsAndToneMarksGetTheShade() {
        val lighter = base.withKeyColours(KeyTint.DEFAULT, KeyTint.DEFAULT, VowelShade.LIGHTER)
        val darker = base.withKeyColours(KeyTint.DEFAULT, KeyTint.DEFAULT, VowelShade.DARKER)
        listOf("ไ", "ำ", "ะ", "เ", "า", "แ", "ใ", "ุ", "ึ", "ั", "ี", "้", "่", "ิ", "ื").forEach { v ->
            val k = key(LayoutId.TH, v)
            assertTrue(v, lighter.keyFill(k, false).first.luminance() > base.letterKey.luminance())
            assertTrue(v, darker.keyFill(k, false).first.luminance() < base.letterKey.luminance())
        }
        listOf("โ", "ู", "๊", "็", "๋", "์").forEach { v ->
            assertTrue(v, lighter.keyFill(key(LayoutId.TH_SHIFT, v), false).first != base.letterKey)
        }
    }

    @Test fun consonantsDigitsAndEnglishKeepTheLetterColour() {
        val c = base.withKeyColours(KeyTint.DEFAULT, KeyTint.DEFAULT, VowelShade.LIGHTER)
        listOf(LayoutId.TH to "ก", LayoutId.TH to "ๆ", LayoutId.TH to "อ", LayoutId.TH to "ว", LayoutId.TH to "ย",
            LayoutId.EN to "a", LayoutId.EN to "e", LayoutId.EN to "1", LayoutId.TH_SHIFT to "ฤ", LayoutId.TH_SHIFT to "ฯ").forEach { (id, l) ->
            assertEquals(l, base.letterKey, c.keyFill(key(id, l), false).first)
        }
    }

    @Test fun lightThemeShadeStillDiffers() {
        val c = KeyboardColors.AppleLight.withKeyColours(KeyTint.DEFAULT, KeyTint.DEFAULT, VowelShade.LIGHTER)
        // White keys can't get lighter: the shade must still be visible, so it goes the other way.
        assertTrue(c.keyFill(key(LayoutId.TH, "า"), false).first != KeyboardColors.AppleLight.letterKey)
    }
}

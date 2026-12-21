package com.kris.keyboard.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.kris.keyboard.layout.KeyAction
import com.kris.keyboard.layout.KeySpec
import com.kris.keyboard.layout.LayoutId
import com.kris.keyboard.layout.Layouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class KeyLabelRulesTest {
    @Test fun thaiMarksAreCentredAndEnlarged() {
        listOf("\u00A0ุ", "\u00A0ู", "\u00A0ั", "\u00A0ี", "\u00A0้", "\u00A0่", "\u00A0์", "\u00A0็").forEach {
            assertTrue(it, KeyLabels.inkCentred(it)); assertEquals(it, 1.28f, KeyLabels.scale(it), 0f)
        }
    }
    @Test fun floatingSymbolsAreCentred() = listOf("\"", "'", "*", "^", "~").forEach { assertTrue(it, KeyLabels.inkCentred(it)) }
    @Test fun lettersDigitsAndBaselinePunctuationKeepTheBaseline() =
        listOf("a", "Q", "7", "ก", "ไ", ".", ",", "_", "?", "!123", "ำ", "\u00A0ำ").forEach {
            assertEquals(it, false, KeyLabels.inkCentred(it)); assertEquals(it, 1f, KeyLabels.scale(it), 0f)
        }
    @Test fun atSignIsALittleSmallerSoItFitsItsKey() = assertEquals(0.85f, KeyLabels.scale("@"), 0f)
    @Test fun everyThaiMarkKeyIsCovered() {
        listOf(LayoutId.TH, LayoutId.TH_SHIFT).forEach { id ->
            Layouts.get(id).rows.flatten().filter { it.label.startsWith("\u00A0") && it.label != "\u00A0ำ" }
                .forEach { assertTrue(it.label, KeyLabels.inkCentred(it.label)) }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w200dp-h200dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KeyLabelCentreTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** Centre and size of the bright (label) pixels inside the 60 dp key drawn at the top left. */
    private var shown = androidx.compose.runtime.mutableStateOf<KeySpec?>(null)

    private fun ink(spec: KeySpec): FloatArray {
        if (shown.value == null) {
            shown.value = spec
            rule.setContent {
                // On the board colour, so the key's rounded corners don't show the bright window behind.
                Box(Modifier.size(60.dp).background(KeyboardColors.Dark.board)) {
                    val k = shown.value!!
                    KeyButton(k, KeyFace(k.label), KeyboardColors.Dark, Modifier.size(60.dp), onKey = {}, onHaptic = {}, rollover = Rollover())
                }
            }
        } else shown.value = spec
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        val loc = IntArray(2)
        val key = 180 // 60 dp at xxhdpi
        var top = Int.MAX_VALUE; var bottom = -1; var left = Int.MAX_VALUE; var right = -1
        // The key is the first thing in the content area; find where the content starts.
        val content = rule.activity.findViewById<android.view.View>(android.R.id.content)
        content.getLocationInWindow(loc)
        for (y in 0 until key) for (x in 0 until key) {
            val p = b.getPixel(loc[0] + x, loc[1] + y)
            if (android.graphics.Color.red(p) > 170 && android.graphics.Color.green(p) > 170) {
                if (y < top) top = y; if (y > bottom) bottom = y; if (x < left) left = x; if (x > right) right = x
            }
        }
        assertTrue("no label drawn", bottom >= 0)
        return floatArrayOf((left + right) / 2f / 3f, (top + bottom) / 2f / 3f, (right - left + 1) / 3f, (bottom - top + 1) / 3f)
    }

    private fun mark(c: String) = KeySpec("\u00A0$c", KeyAction.Text(c))

    @Test fun saraUSitsInTheMiddleOfItsKey() {
        val (cx, cy) = ink(mark("ุ"))
        assertEquals(30f, cx, 1.5f); assertEquals(30f, cy, 1.5f)
    }

    @Test fun toneMarkSitsInTheMiddleOfItsKey() {
        val (cx, cy) = ink(mark("่"))
        assertEquals(30f, cx, 1.5f); assertEquals(30f, cy, 1.5f)
    }

    @Test fun saraIIsCentredAndBigEnoughToRead() {
        val i = ink(mark("ี"))
        assertEquals(30f, i[0], 1.5f); assertEquals(30f, i[1], 1.5f)
        assertTrue("width ${i[2]} dp", i[2] >= 8f)
    }

    @Test fun wideMarksAreNoBiggerThanTheLetters() {
        // Kris: ิ ี ึ ั looked bigger than the other keys' letters. A consonant's ink is about 12–14 dp wide.
        listOf("ี", "ึ", "ั", "ิ", "ื").forEach { c ->
            val i = ink(mark(c))
            assertTrue("$c is ${i[2]} dp wide", i[2] <= 13.5f)
        }
    }

    @Test fun smallestMarksAreStillBigEnoughToRead() {
        listOf("่", "ุ", "์", "๋").forEach { c ->
            val i = ink(mark(c))
            assertTrue("$c is ${i[2]} x ${i[3]} dp", maxOf(i[2], i[3]) >= 6f)   // 20% smaller than before, like every mark
        }
    }

    @Test fun quoteMarkIsCentred() {
        val (_, cy) = ink(KeySpec("\"", KeyAction.Text("\"")))
        assertEquals(30f, cy, 1.5f)
    }
}

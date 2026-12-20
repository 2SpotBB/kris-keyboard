package com.kris.keyboard.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutsTest {

    private fun allKeys(id: LayoutId) = Layouts.get(id).rows.flatten()

    @Test
    fun thaiShiftTopRowIsDigitsInOrder() {
        assertEquals(
            listOf("๑", "๒", "๓", "๔", "๕", "๖", "๗", "๘", "๙", "๐"),
            Layouts.get(LayoutId.TH_SHIFT).rows[0].map { it.label },
        )
    }

    @Test
    fun thaiShiftRow2StartsWithQuoteAndHasSaraUuFifth() {
        val row = Layouts.get(LayoutId.TH_SHIFT).rows[1]
        assertEquals(KeyAction.Text("\""), row[0].action)       // ◌ํ removed at Kris's request
        assertEquals(KeyAction.Text("\u0E39"), row[4].action)
    }

    @Test
    fun noBahtOnThaiLayers() {
        listOf(LayoutId.TH, LayoutId.TH_SHIFT).forEach { id ->
            allKeys(id).forEach { key ->
                assertFalse(key.label.contains("฿"))
                assertFalse((key.action as? KeyAction.Text)?.text?.contains("฿") ?: false)
            }
        }
    }

    @Test
    fun combiningMarksCommitBareMark() {
        val marked = LayoutId.entries.flatMap { allKeys(it) }.filter { it.label.startsWith("\u00A0") }
        assertFalse(marked.isEmpty())
        marked.forEach { assertEquals(KeyAction.Text(it.label.drop(1)), it.action) }
    }

    @Test
    fun englishRowsAreTenColumnsWide() {
        listOf(LayoutId.EN, LayoutId.EN_SHIFT).forEach { id ->
            val layout = Layouts.get(id)
            layout.rows.dropLast(1).forEachIndexed { i, row ->
                val inset = if (i == layout.insetRow) layout.rowInset * 2 else 0f
                assertEquals(10f, row.sumOf { (it.width + it.padEnd).toDouble() }.toFloat() + inset, 0.001f)
            }
        }
    }

    @Test
    fun englishHasANumberRowAboveTheLetters() {
        listOf(LayoutId.EN, LayoutId.EN_SHIFT).forEach { id ->
            val l = Layouts.get(id)
            assertEquals(5, l.rows.size)
            assertEquals("1234567890".map { KeyAction.Text(it.toString()) }, l.rows[0].map { it.action })
            assertEquals(listOf("!", "@", "#", "$", "%", "^", "&", "*", "(", ")"), l.rows[0].map { it.longPress.single() })
            assertEquals(null, l.rows[1].first().hint)          // no digit hints on q…p any more
            assertEquals(0f, l.rowInset, 0f)                    // a…l ? now fills its row
        }
    }

    @Test
    fun englishHomeRowEndsWithAQuestionMark() {
        listOf(LayoutId.EN, LayoutId.EN_SHIFT).forEach { id ->
            val row = Layouts.get(id).rows[2]
            assertEquals(KeyAction.Text("?"), row.last().action)
            assertEquals(10, row.size)
            assertEquals(0f, Layouts.get(id).rowInset, 0f)      // 10 keys fill the row, like q-p
        }
    }

    @Test
    fun questionMarkIsNarrowerWithRoomBeforeIt() {
        listOf(LayoutId.EN, LayoutId.EN_SHIFT).forEach { id ->
            val row = Layouts.get(id).rows[2]
            assertEquals(0.75f, row.last().width, 0f)
            assertEquals(0.25f, row[8].padEnd, 0f)                // the gap after l belongs to l
            assertEquals(10f, row.sumOf { (it.width + it.padEnd).toDouble() }.toFloat(), 0.001f)
        }
    }

    @Test
    fun englishBottomRowHasAtSignAndATapForEmoji() {
        val bottom = Layouts.get(LayoutId.EN).rows.last()
        assertEquals(
            listOf(KeyAction.ToSymbols, KeyAction.Emoji, KeyAction.SwitchLanguage, KeyAction.Space,
                KeyAction.Text("@"), KeyAction.Text("."), KeyAction.Enter),
            bottom.map { it.action },
        )
        assertEquals("!123", bottom.first().label)
    }

    @Test
    fun thaiShiftDropsTheUnusedSymbols() {
        val texts = Layouts.get(LayoutId.TH_SHIFT).rows.dropLast(1).flatten().mapNotNull { (it.action as? KeyAction.Text)?.text }
        listOf("\u0E4D", "+", "-", ",", "\u0E3A", "ฅ").forEach { assertFalse("$it still there", it in texts) }
        assertEquals(listOf(10, 10, 11, 11, 7), Layouts.get(LayoutId.TH_SHIFT).rows.map { it.size })
        assertEquals("๑๒๓๔๕๖๗๘๙๐".map { KeyAction.Text(it.toString()) }, Layouts.get(LayoutId.TH_SHIFT).rows[0].map { it.action })
    }

    @Test
    fun thaiTopRowHasMaiYamokLeftOfPhoSamphao() {
        val row = Layouts.get(LayoutId.TH).rows[0]
        assertEquals(KeyAction.Text("ๆ"), row[0].action)
        assertEquals(KeyAction.Text("ภ"), row[1].action)
    }

    @Test
    fun thaiTopRowFillsTheRowAndHoldsDigitsOneToZero() {
        val row = Layouts.get(LayoutId.TH).rows[0]
        assertEquals("ๆภถุึคตจขช".map { KeyAction.Text(it.toString()) }, row.map { it.action })
        assertTrue(row.all { it.width == 1f && it.style == KeyStyle.Letter })   // no blank cell: ten equal keys
        assertEquals("1234567890".map { it.toString() }, row.map { it.hint })
        assertEquals("1234567890".map { listOf(it.toString()) }, row.map { it.longPress })
    }

    @Test
    fun thaiDropsKhoKhuatAndMovesMaiYamok() {
        val main = Layouts.get(LayoutId.TH).rows
        assertEquals(KeyAction.Text("ไ"), main[1].first().action)
        assertEquals(1, main.flatten().count { it.action == KeyAction.Text("ๆ") })
        assertFalse(main.flatten().any { it.action == KeyAction.Text("ฃ") })
        assertEquals(KeyAction.Text("ง"), main[2].last().action)
    }

    @Test
    fun everyBottomRowHasAtSignAndFullStopWithCommaOnHold() {
        listOf(LayoutId.EN, LayoutId.EN_SHIFT, LayoutId.TH, LayoutId.TH_SHIFT, LayoutId.SYMBOLS).forEach { id ->
            val bottom = Layouts.get(id).rows.last()
            assertEquals(id.toString(), KeyAction.Emoji, bottom[1].action)
            assertEquals(id.toString(), listOf(KeyAction.Text("@"), KeyAction.Text("."), KeyAction.Enter), bottom.takeLast(3).map { it.action })
            val stop = bottom[bottom.size - 2]
            assertEquals(listOf(","), stop.longPress)
            assertEquals(",", stop.hint)
        }
        listOf(LayoutId.EN, LayoutId.EN_SHIFT, LayoutId.TH, LayoutId.TH_SHIFT).forEach { id ->
            assertEquals("!123", Layouts.get(id).rows.last().first().label)
        }
    }
}

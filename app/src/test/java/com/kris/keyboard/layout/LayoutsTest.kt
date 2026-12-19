package com.kris.keyboard.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LayoutsTest {

    private fun allKeys(id: LayoutId) = Layouts.get(id).rows.flatten()

    @Test
    fun thaiTopRowStartsWithThreeBlanksLabelledKkb() {
        val row = Layouts.get(LayoutId.TH).rows[0]
        (0..2).forEach {
            assertEquals(KeyStyle.Blank, row[it].style)
            assertEquals(KeyAction.None, row[it].action)
            assertEquals(1f, row[it].width)
        }
        assertEquals(listOf("", "KKB v1", ""), row.take(3).map { it.label })
        assertEquals("ภ", row[3].label)
        assertEquals("4", row[3].hint)
    }

    @Test
    fun thaiShiftTopRowIsDigitsInOrder() {
        assertEquals(
            listOf("+", "๑", "๒", "๓", "๔", "๕", "๖", "๗", "๘", "๙", "๐", "-"),
            Layouts.get(LayoutId.TH_SHIFT).rows[0].map { it.label },
        )
    }

    @Test
    fun thaiShiftRow2HasNikhahitFirstAndSaraUuSixth() {
        val row = Layouts.get(LayoutId.TH_SHIFT).rows[1]
        assertEquals(KeyAction.Text("\u0E4D"), row[0].action)
        assertEquals(KeyAction.Text("\u0E39"), row[5].action)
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
    fun thaiRowsAreTwelveColumnsWide() {
        listOf(LayoutId.TH, LayoutId.TH_SHIFT).forEach { id ->
            Layouts.get(id).rows.dropLast(1).forEach { row ->
                assertEquals(12f, row.sumOf { it.width.toDouble() }.toFloat(), 0.001f)
            }
        }
    }

    @Test
    fun englishRowsAreTenColumnsWide() {
        listOf(LayoutId.EN, LayoutId.EN_SHIFT).forEach { id ->
            val layout = Layouts.get(id)
            layout.rows.dropLast(1).forEachIndexed { i, row ->
                val inset = if (i == layout.insetRow) layout.rowInset * 2 else 0f
                assertEquals(10f, row.sumOf { it.width.toDouble() }.toFloat() + inset, 0.001f)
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
            assertEquals(2, l.insetRow)                         // a…l row is the inset one
        }
    }
}

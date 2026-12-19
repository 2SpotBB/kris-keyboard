package com.kris.keyboard.suggest

import com.kris.keyboard.ime.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThaiFixesTest {
    @Test fun toneBeforeVowelIsReordered() =
        assertEquals(Edit(1, "\u0E34\u0E48"), ThaiFixes.instant("ก\u0E48", "\u0E34"))   // ก่ + ิ → กิ่
    @Test fun doubledToneDropped() = assertEquals(Edit(0, ""), ThaiFixes.instant("ก\u0E48", "\u0E48"))
    @Test fun normalTypingUntouched() {
        assertNull(ThaiFixes.instant("ก", "\u0E34")); assertNull(ThaiFixes.instant("กิ", "\u0E48"))
    }

    private val th = Dictionary(sequenceOf("ปลา" to 9, "ไป" to 8, "อนุญาต" to 7, "สังเกต" to 6, "โอกาส" to 5))
    // Ranks follow list order; "ten" sits far below "the", as in the real list.
    private val en = Dictionary(sequenceOf("the" to 9, "hello" to 4) + (1..60).map { "filler$it" to 1 } + sequenceOf("ten" to 1))
    private val user = UserWords(null)
    private val misspell = mapOf("อนุญาติ" to "อนุญาต", "สังเกตุ" to "สังเกต", "โอกาศ" to "โอกาส")
    private val c = Corrector(th, en, misspell, user)

    @Test fun misspellingListFixes() {
        assertEquals("อนุญาต", c.correct("อนุญาติ", Lang.TH))
        assertEquals("สังเกต", c.correct("สังเกตุ", Lang.TH))
        assertEquals("โอกาส", c.correct("โอกาศ", Lang.TH))
    }
    @Test fun neighbourKeyFixUnique() = assertEquals("ปลา", c.correct("ปลส", Lang.TH))
    @Test fun ambiguousNeighbourLeftAlone() {
        val c2 = Corrector(Dictionary(sequenceOf("ปลา" to 9, "ปลว" to 8)), en, emptyMap(), user)
        assertNull(c2.correct("ปลส", Lang.TH))
    }
    @Test fun knownWordUntouched() = assertNull(c.correct("ไป", Lang.TH))
    @Test fun userWordUsedTwiceUntouched() {
        user.learn("ปลส", null); user.learn("ปลส", null); assertNull(c.correct("ปลส", Lang.TH))
    }
    @Test fun englishTransposition() = assertEquals("the", c.correct("teh", Lang.EN))
    @Test fun englishNeighbourFix() = assertEquals("hello", c.correct("hellp", Lang.EN))
    @Test fun englishCaseKept() = assertEquals("Hello", c.correct("Hellp", Lang.EN))

    @Test fun numberRowIsNotATypoNeighbour() {
        assertTrue(Neighbours.of("q").none { it[0].isDigit() })
        assertTrue("w" in Neighbours.of("q"))
    }

    @Test fun shiftPairsFollowKedmaneeNotTheTrimmedShiftPage() {
        assertTrue("ฆ" in Neighbours.of("ห"))      // same key, shift
        assertTrue("ณ" in Neighbours.of("ร"))
        assertTrue("ฎ" in Neighbours.of("ำ"))
    }

    @Test fun neighboursFollowWhereKeysAreOnScreen() {
        assertTrue("ภ" in Neighbours.of("ๆ"))     // ๆ now sits just left of ภ
        assertTrue("ถ" in Neighbours.of("ภ"))
        assertTrue("ส" in Neighbours.of("ห").let { Neighbours.of("ว") })    // same row, two apart via ว
        assertTrue(Neighbours.of("ฃ").isEmpty())   // no longer on the keyboard
    }
}

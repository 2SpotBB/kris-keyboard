package com.kris.keyboard.suggest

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

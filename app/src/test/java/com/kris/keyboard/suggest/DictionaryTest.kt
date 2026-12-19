package com.kris.keyboard.suggest

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DictionaryTest {
    private val d = Dictionary(sequenceOf("the" to 700, "there" to 500, "then" to 600, "they" to 650, "apple" to 300))

    @Test fun completesByWeight() = assertEquals(listOf("the", "they", "then"), d.complete("th", 3))
    @Test fun exactWordFirstWhenPresent() = assertEquals("there", Dictionary(sequenceOf("therefore" to 900, "there" to 10)).complete("there", 2)[0])
    @Test fun unknownPrefixEmpty() = assertTrue(d.complete("zz", 3).isEmpty())
    @Test fun rankFollowsFileOrder() {
        assertEquals(0, d.rank("the")); assertEquals(4, d.rank("apple")); assertEquals(Int.MAX_VALUE, d.rank("nope"))
    }
    @Test fun loadsTsv() {
        val dict = DictionaryLoader.load("a\t5\nb\t3\n".byteInputStream())
        assertTrue(dict.contains("a")); assertEquals(3, dict.weight("b"))
    }
    @Test fun fiftyThousandWordsCompleteFast() {
        val dict = DictionaryLoader.load(File("src/main/assets/dict/en.tsv").inputStream())
        dict.complete("pre", 3)
        val t = System.nanoTime()
        repeat(100) { dict.complete("con", 3) }
        val perCallMs = (System.nanoTime() - t) / 1e6 / 100
        assertTrue("took $perCallMs ms", perCallMs < 5)
    }
}

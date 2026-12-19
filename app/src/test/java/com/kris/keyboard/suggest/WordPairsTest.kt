package com.kris.keyboard.suggest

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordPairsTest {
    private companion object {
        val th = DictionaryLoader.load(File("src/main/assets/dict/th.tsv").inputStream())
        val loadMs: Long
        val pairs: WordPairs
        init {
            val t = System.nanoTime()
            pairs = WordPairs.load(File("src/main/assets/dict/th_pairs.bin").inputStream(), th)
            loadMs = (System.nanoTime() - t) / 1_000_000
        }
    }

    @Test fun countsComeFromTheCorpus() {
        assertEquals(128, pairs.count("นั่ง", "ทำ"))
        assertEquals(0, pairs.count("ส่ง", "ทำ"))           // seen only twice: below the cut-off
        assertEquals(0, pairs.count("ไม่มีคำนี้", "ทำ"))
    }

    @Test fun nextWordsAreMostCommonFirst() {
        val next = pairs.next("นั่ง", 3)
        assertEquals(3, next.size)
        val counts = next.map { pairs.count("นั่ง", it) }
        assertEquals(counts.sortedDescending(), counts)
    }

    @Test fun loadsQuickly() = assertTrue("took $loadMs ms", loadMs < 400)
}

package com.kris.keyboard.suggest

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UserWordsTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun file() = File(tmp.root, "user_words.tsv")

    @Test fun learnsAndCounts() {
        val u = UserWords(null); u.learn("KPMG", null); u.learn("KPMG", null)
        assertEquals(2, u.count("KPMG")); assertEquals(0, u.count("x"))
    }
    @Test fun nextWordFromPairs() {
        val u = UserWords(null)
        u.learn("ประชุม", "ไป"); u.learn("ประชุม", "ไป"); u.learn("ทำงาน", "ไป")
        assertEquals(listOf("ประชุม", "ทำงาน"), u.next("ไป", 3))
    }
    @Test fun persistsAcrossInstances() {
        UserWords(file()).apply { learn("Kay", null); learn("ชม", "Kay"); save() }
        val again = UserWords(file())
        assertEquals(1, again.count("Kay")); assertEquals(listOf("ชม"), again.next("Kay", 3))
    }
    @Test fun capsAt20000() {
        val u = UserWords(null, cap = 100)
        repeat(150) { u.learn("w$it", null) }
        assertTrue(u.size <= 100)
    }
    @Test fun clearWipesFile() {
        val u = UserWords(file()); u.learn("a", null); u.save(); u.clear()
        assertEquals(0, u.count("a")); assertFalse(file().exists() && file().length() > 0)
    }
}

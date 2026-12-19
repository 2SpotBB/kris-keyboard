package com.kris.keyboard.emoji

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EmojiPrefsTest {
    private fun file() = File.createTempFile("emoji", ".json").also { it.delete() }

    @Test fun mostRecentFirstWithoutDuplicates() {
        val p = EmojiPrefs(file())
        p.used("😂"); p.used("🙏"); p.used("😂")
        assertEquals(listOf("😂", "🙏"), p.recents())
    }

    @Test fun keepsAtMost32() {
        val p = EmojiPrefs(file())
        repeat(40) { p.used("e$it") }
        assertEquals(32, p.recents().size)
        assertEquals("e39", p.recents().first())
        assertEquals("e8", p.recents().last())
    }

    @Test fun tonesAreRemembered() {
        val p = EmojiPrefs(file())
        assertNull(p.tone("👋"))
        p.setTone("👋", "👋🏽")
        assertEquals("👋🏽", p.tone("👋"))
        p.setTone("👋", "👋")
        assertNull(p.tone("👋"))
    }

    @Test fun survivesRestart() {
        val f = file()
        EmojiPrefs(f).apply { used("🐰"); setTone("👍", "👍🏻") }
        val again = EmojiPrefs(f)
        assertEquals(listOf("🐰"), again.recents())
        assertEquals("👍🏻", again.tone("👍"))
    }

    @Test fun brokenFileStartsEmpty() {
        val f = file().apply { writeText("{oops") }
        assertEquals(emptyList<String>(), EmojiPrefs(f).recents())
    }
}

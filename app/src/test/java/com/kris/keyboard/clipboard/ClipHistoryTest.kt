package com.kris.keyboard.clipboard

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClipHistoryTest {
    private val file = File(Files.createTempDirectory("kkb").toFile(), "clipboard.json")
    private var t = 1_000L
    private fun history() = ClipHistory(file) { t++ }

    @Test fun newestFirst() {
        val h = history(); h.add("one"); h.add("two")
        assertEquals(listOf("two", "one"), h.items.value.map { it.text })
    }

    @Test fun duplicateMovesToTopAndKeepsPin() {
        val h = history(); h.add("a"); h.add("b"); h.pin("a", true); h.add("c"); h.add("a")
        assertEquals(listOf("a", "c", "b"), h.items.value.map { it.text })
        assertEquals(true, h.items.value.first().pinned)
    }

    @Test fun pinnedStayOnTop() {
        val h = history(); h.add("a"); h.add("b"); h.pin("a", true); h.add("c")
        assertEquals(listOf("a", "c", "b"), h.items.value.map { it.text })
    }

    @Test fun keepsTwentyUnpinnedPlusPins() {
        val h = history(); h.add("pinned"); h.pin("pinned", true)
        repeat(25) { h.add("clip $it") }
        assertEquals(21, h.items.value.size)
        assertEquals("pinned", h.items.value.first().text)
        assertNull(h.items.value.firstOrNull { it.text == "clip 4" })
        assertEquals("clip 5", h.items.value.last().text)
    }

    @Test fun clearKeepsPins() {
        val h = history(); h.add("a"); h.add("b"); h.pin("b", true); h.clearUnpinned()
        assertEquals(listOf("b"), h.items.value.map { it.text })
    }

    @Test fun removeOne() {
        val h = history(); h.add("a"); h.add("b"); h.remove("a")
        assertEquals(listOf("b"), h.items.value.map { it.text })
    }

    @Test fun survivesRestart() {
        val h = history(); h.add("a"); h.add("b"); h.pin("a", true)
        val again = history()
        assertEquals(listOf("a", "b"), again.items.value.map { it.text })
        assertEquals(true, again.items.value.first().pinned)
    }
}

class ClipFilterTest {
    @Test fun keepsPlainText() = assertEquals("hello", ClipFilter.accept("  hello \n", sensitive = false, inPasswordField = false))
    @Test fun skipsSensitive() = assertNull(ClipFilter.accept("hunter2", sensitive = true, inPasswordField = false))
    @Test fun skipsWhileInPasswordField() = assertNull(ClipFilter.accept("hunter2", sensitive = false, inPasswordField = true))
    @Test fun skipsBlankAndNull() {
        assertNull(ClipFilter.accept("   ", false, false)); assertNull(ClipFilter.accept(null, false, false))
    }
    @Test fun skipsHugeClips() = assertNull(ClipFilter.accept("x".repeat(ClipFilter.MAX_CHARS + 1), false, false))
    @Test fun preview() {
        assertEquals("hello world", ClipFilter.preview("hello\n  world"))
        assertEquals("abcdefghijklmnopqr…", ClipFilter.preview("abcdefghijklmnopqrstuvwxyz"))
    }
}

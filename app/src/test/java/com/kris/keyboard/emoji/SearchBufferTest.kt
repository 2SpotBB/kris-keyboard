package com.kris.keyboard.emoji

import com.kris.keyboard.ime.FakeTextOutput
import com.kris.keyboard.ime.FieldKind
import com.kris.keyboard.ime.KeyboardController
import com.kris.keyboard.layout.KeyAction
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchBufferTest {
    @Test fun keysTypeIntoTheSearchNotTheApp() {
        val app = FakeTextOutput("hello ")
        val buf = SearchBuffer()
        val c = KeyboardController(buf, { 0L }); c.onStartInput(FieldKind.EMAIL, false)
        "hea".forEach { c.onKey(KeyAction.Text(it.toString())) }
        assertEquals("hea", buf.query.value)
        c.onKey(KeyAction.Delete)
        assertEquals("he", buf.query.value)
        c.onKey(KeyAction.Space); c.onKey(KeyAction.Enter)
        assertEquals("he ", buf.query.value)
        assertEquals("hello ", app.toString())
    }

    @Test fun thaiDeletesOneMarkAtATime() {
        val buf = SearchBuffer()
        buf.commit("หัวใจ"); buf.deleteChars(1)
        assertEquals("หัวใ", buf.query.value)
        buf.clear()
        assertEquals("", buf.query.value)
    }
}

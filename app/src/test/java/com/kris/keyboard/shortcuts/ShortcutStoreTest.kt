package com.kris.keyboard.shortcuts

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutStoreTest {
    private val dir: File = Files.createTempDirectory("kkb").toFile()
    private val file = File(dir, "shortcuts.json")

    @Test fun newStoreStartsEmpty() {
        // Nothing personal ships in the app: shortcuts are whatever the owner adds on the phone.
        assertEquals(emptyList<Shortcut>(), ShortcutStore(file).items.value)
        assertEquals(emptyList<Shortcut>(), ShortcutStore(null).items.value)
    }

    @Test fun findIgnoresCase() {
        val s = ShortcutStore(file)
        s.put("addr", "1 Example Road")
        assertTrue(s.find("ADDR") != null); assertEquals(s.find("addr"), s.find("ADDR"))
    }

    @Test fun putReplacesSameTriggerAndSurvivesReload() {
        val s = ShortcutStore(file)
        s.put("TY", "Thank you!")
        s.put("ty", "ขอบคุณครับ")
        assertEquals(1, s.items.value.count { it.trigger.equals("ty", true) })
        assertEquals("ขอบคุณครับ", ShortcutStore(file).find("ty")?.text)
    }

    @Test fun removedShortcutsStayRemoved() {
        val s = ShortcutStore(file)
        s.put("@@", "me@example.com"); s.put("addr", "1 Example Road")
        s.remove("@@"); s.remove("addr")
        assertEquals(emptyList<Shortcut>(), ShortcutStore(file).items.value)
    }

    @Test fun badShortcutsAreRefused() {
        val s = ShortcutStore(file)
        assertEquals(false, s.put("two words", "x"))
        assertEquals(false, s.put("ok", "  "))
        assertEquals(false, s.put("", "x"))
        assertNull(s.find("two"))
    }

    @Test fun memoryOnlyStoreWorks() {
        val s = ShortcutStore(null)
        s.put("bb", "Bloody Bunny"); assertEquals("Bloody Bunny", s.find("bb")?.text)
    }
}

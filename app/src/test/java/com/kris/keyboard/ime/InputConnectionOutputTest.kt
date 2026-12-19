package com.kris.keyboard.ime

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.ExtractedText
import android.view.inputmethod.ExtractedTextRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Minimal InputConnection over a StringBuilder with the cursor at the end. */
private class FakeConnection : InputConnectionWrapper(null, false) {
    val text = StringBuilder()
    var action = -1
    val commits = mutableListOf<String>()
    override fun commitText(t: CharSequence, pos: Int): Boolean { commits += t.toString(); text.append(t); return true }
    override fun deleteSurroundingText(before: Int, after: Int): Boolean {
        text.delete((text.length - before).coerceAtLeast(0), text.length); return true
    }
    override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence = text.substring((text.length - n).coerceAtLeast(0))
    override fun getSelectedText(flags: Int): CharSequence? = null
    override fun performEditorAction(a: Int): Boolean { action = a; return true }
    override fun beginBatchEdit() = true
    override fun endBatchEdit() = true
    override fun getExtractedText(r: ExtractedTextRequest?, f: Int): ExtractedText? = null
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class InputConnectionOutputTest {
    private val ic = FakeConnection()
    private val info = EditorInfo()
    private val out = InputConnectionOutput({ ic }, { info })

    @Test fun commitWritesText() {
        out.commit("สวัสดี"); assertEquals("สวัสดี", ic.text.toString())
    }

    @Test fun nullConnectionIsIgnored() {
        val o = InputConnectionOutput({ null as InputConnection? }, { null })
        o.commit("a"); o.deleteChars(1); o.sendEnter()
        assertFalse(o.deleteSelection()); assertFalse(o.hasSelection())
        assertEquals("", o.textBeforeCursor(5))
    }

    @Test fun enterPerformsSearchAction() {
        info.imeOptions = EditorInfo.IME_ACTION_SEARCH
        out.sendEnter(); assertEquals(EditorInfo.IME_ACTION_SEARCH, ic.action)
    }

    @Test fun enterInMultiLineCommitsNewline() {
        info.imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_ENTER_ACTION
        out.sendEnter(); assertEquals("\n", ic.text.toString())
    }

    @Test fun selectionFromCursorUpdatesIsUsedWhenAppHidesSelectedText() {
        val o = InputConnectionOutput({ ic }, { info }, { true })
        assertEquals(true, o.hasSelection()); assertEquals(true, o.deleteSelection())
        assertEquals(listOf(""), ic.commits)
    }

    @Test fun deleteCharsRemovesBeforeCursor() {
        out.commit("ป่"); out.deleteChars(1); assertEquals("ป", ic.text.toString())
    }
}

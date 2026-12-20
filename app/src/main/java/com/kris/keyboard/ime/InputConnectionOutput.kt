package com.kris.keyboard.ime

import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection

/** [TextOutput] over the current field; every call is a no-op when there is no connection. */
class InputConnectionOutput(
    private val ic: () -> InputConnection?,
    private val editorInfo: () -> EditorInfo?,
    private val selection: () -> Boolean? = { null },
    /** Where the cursor (or the selection's end) is, from cursor updates; -1 when unknown. */
    private val cursorEnd: () -> Int = { -1 },
) : TextOutput {

    override fun moveCursor(by: Int) {
        val c = ic() ?: return
        val code = if (by < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        repeat(kotlin.math.abs(by)) {
            c.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            c.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }
    }

    override fun selectBack(chars: Int): Boolean {
        val c = ic() ?: return false
        val end = cursorEnd()
        if (end < 0) return false
        return c.setSelection((end - chars).coerceAtLeast(0), end)
    }

    override fun sendBackspace() {
        val c = ic() ?: return
        c.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
        c.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
    }

    override fun commit(text: String) {
        ic()?.commitText(text, 1)
    }

    override fun deleteChars(count: Int) {
        if (count > 0) ic()?.deleteSurroundingText(count, 0)
    }

    override fun deleteSelection(): Boolean {
        val c = ic() ?: return false
        if (!hasSelection()) return false
        return c.commitText("", 1)
    }

    override fun sendEnter() {
        val c = ic() ?: return
        val options = editorInfo()?.imeOptions ?: 0
        val action = options and EditorInfo.IME_MASK_ACTION
        val noEnterAction = options and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        if (!noEnterAction && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            c.performEditorAction(action)
        } else {
            c.commitText("\n", 1)
        }
    }

    override fun textBeforeCursor(max: Int): String = ic()?.getTextBeforeCursor(max, 0)?.toString() ?: ""

    /** Prefers the selection the service tracks from cursor updates; asks the app only when unknown. */
    override fun hasSelection(): Boolean {
        val c = ic() ?: return false
        return selection() ?: !c.getSelectedText(0).isNullOrEmpty()
    }
}

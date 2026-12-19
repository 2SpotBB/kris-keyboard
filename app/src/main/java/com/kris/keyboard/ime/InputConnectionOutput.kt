package com.kris.keyboard.ime

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection

/** [TextOutput] over the current field; every call is a no-op when there is no connection. */
class InputConnectionOutput(
    private val ic: () -> InputConnection?,
    private val editorInfo: () -> EditorInfo?,
) : TextOutput {

    override fun commit(text: String) {
        ic()?.commitText(text, 1)
    }

    override fun deleteChars(count: Int) {
        if (count > 0) ic()?.deleteSurroundingText(count, 0)
    }

    override fun deleteSelection(): Boolean {
        val c = ic() ?: return false
        if (c.getSelectedText(0).isNullOrEmpty()) return false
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

    override fun hasSelection(): Boolean = !ic()?.getSelectedText(0).isNullOrEmpty()
}

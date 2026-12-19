package com.kris.keyboard.ime

/** Everything the keyboard does to the text field goes through here. */
interface TextOutput {
    fun commit(text: String)
    fun deleteChars(count: Int)
    /** Deletes the current selection; returns false when nothing was selected. */
    fun deleteSelection(): Boolean
    fun sendEnter()
    fun textBeforeCursor(max: Int): String
    fun hasSelection(): Boolean
}

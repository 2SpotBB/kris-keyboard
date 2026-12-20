package com.kris.keyboard.ime

/** Everything the keyboard does to the text field goes through here. */
interface TextOutput {
    fun commit(text: String)
    fun deleteChars(count: Int)
    /** Deletes the current selection; returns false when nothing was selected. */
    fun deleteSelection(): Boolean
    fun sendEnter()
    /** Sends a Delete key event, for apps that do not share their text. */
    fun sendBackspace()
    fun textBeforeCursor(max: Int): String
    fun hasSelection(): Boolean
    /** Moves the cursor [by] characters (negative = left), like arrow keys. */
    fun moveCursor(by: Int) {}
    /** Selects the [chars] characters before the cursor's anchor end; 0 clears. False when the field can't. */
    fun selectBack(chars: Int): Boolean = false
}

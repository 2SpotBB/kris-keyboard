package com.kris.keyboard.ime

/** Text field stand-in: [text] with an optional selection [selStart, selEnd). */
open class FakeTextOutput(initial: String = "") : TextOutput {
    val text = StringBuilder(initial)
    var selStart = initial.length
    var selEnd = initial.length
    var enters = 0
    var backspaces = 0

    override fun commit(text: String) {
        this.text.replace(selStart, selEnd, text)
        selStart += text.length; selEnd = selStart
    }
    override fun deleteChars(count: Int) {
        val from = (selStart - count).coerceAtLeast(0)
        text.delete(from, selStart); selStart = from; selEnd = from
    }
    override fun deleteSelection(): Boolean {
        if (selStart == selEnd) return false
        text.delete(selStart, selEnd); selEnd = selStart
        return true
    }
    override fun sendEnter() { enters++ }
    override fun sendBackspace() { backspaces++ }
    open fun before(max: Int): String = text.substring((selStart - max).coerceAtLeast(0), selStart)
    override fun textBeforeCursor(max: Int): String = before(max)
    override fun hasSelection() = selStart != selEnd
    var cursorMoves = 0
    override fun moveCursor(by: Int) {
        cursorMoves += by
        val p = ((if (by < 0) selStart else selEnd) + by).coerceIn(0, text.length)
        selStart = p; selEnd = p
    }
    override fun selectBack(chars: Int): Boolean {
        selStart = (selEnd - chars).coerceAtLeast(0)
        return true
    }
    override fun toString() = text.toString()
}

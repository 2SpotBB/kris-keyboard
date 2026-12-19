package com.kris.keyboard.emoji

import com.kris.keyboard.ime.TextOutput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Where keys go while searching emoji: a private string, never the app's text field. */
class SearchBuffer : TextOutput {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    override fun commit(text: String) { _query.value += text }
    override fun deleteChars(count: Int) { _query.value = _query.value.dropLast(count) }
    override fun deleteSelection() = false
    override fun sendEnter() = Unit
    override fun sendBackspace() { deleteChars(1) }
    override fun textBeforeCursor(max: Int) = _query.value.takeLast(max)
    override fun hasSelection() = false
    fun clear() { _query.value = "" }
}

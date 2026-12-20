package com.kris.keyboard.emoji

import com.kris.keyboard.ime.FieldKind
import com.kris.keyboard.ime.KeyboardController
import com.kris.keyboard.ime.Lang
import com.kris.keyboard.layout.KeyAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Emoji panel and search state, kept out of the service so it can be tested.
 * [type] puts an emoji into the app's text field; nothing is remembered while [learning] is false (incognito).
 */
class EmojiSession(
    private val prefs: EmojiPrefs,
    private val learning: () -> Boolean = { true },
    private val type: (String) -> Unit,
) {
    enum class Mode { OFF, PANEL, SEARCH }

    private val _mode = MutableStateFlow(Mode.OFF)
    val mode: StateFlow<Mode> = _mode
    private val _tones = MutableStateFlow(prefs.allTones())
    /** Remembered tone per base emoji; observable so the grid redraws when one changes. */
    val tones: StateFlow<Map<String, String>> = _tones
    private val _shownRecents = MutableStateFlow<List<String>>(emptyList())
    /** Recents as shown in the grid; frozen while the panel is open so it doesn't jump under a finger. */
    val shownRecents: StateFlow<List<String>> = _shownRecents

    private val buffer = SearchBuffer()
    val query: StateFlow<String> = buffer.query
    /** The letter keys used while searching; they type into the search, never into the app. */
    val searchKeys = KeyboardController(buffer, { System.currentTimeMillis() })

    fun open() {
        _shownRecents.value = prefs.recents()
        _tones.value = prefs.allTones()
        _mode.value = Mode.PANEL
    }

    fun close() {
        _mode.value = Mode.OFF
        buffer.clear()
    }

    fun openSearch(lang: Lang) {
        buffer.clear()
        searchKeys.onStartInput(FieldKind.EMAIL, startOfField = false)  // no auto-capitals in a search
        if (searchKeys.state.value.lang != lang) searchKeys.onKey(KeyAction.SwitchLanguage)
        _mode.value = Mode.SEARCH
    }

    fun backToPanel() {
        _shownRecents.value = prefs.recents()
        _mode.value = Mode.PANEL
    }

    fun onSearchKey(action: KeyAction) {
        when (action) {
            KeyAction.Emoji, KeyAction.Mic, KeyAction.Enter -> Unit
            else -> searchKeys.onKey(action)
        }
    }

    /** Search results, each shown in its remembered tone. */
    fun results(data: EmojiData?): List<String> =
        data?.search(query.value).orEmpty().map { _tones.value[it] ?: it }

    fun type(emoji: String) {
        type.invoke(emoji)
        if (learning()) prefs.used(emoji)
    }

    fun pickTone(base: String, toned: String) {
        if (learning()) {
            prefs.setTone(base, toned)
            _tones.value = prefs.allTones()
        }
        type(toned)
    }
}

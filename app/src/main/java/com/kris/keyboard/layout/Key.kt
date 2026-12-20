package com.kris.keyboard.layout

sealed interface KeyAction {
    data class Text(val text: String) : KeyAction
    data object Shift : KeyAction
    data object Delete : KeyAction
    data object Enter : KeyAction
    data object Space : KeyAction
    data object SwitchLanguage : KeyAction
    data object ToSymbols : KeyAction
    data object ToLetters : KeyAction
    data object MoreSymbols : KeyAction
    data object Emoji : KeyAction
    data object Mic : KeyAction
    /** Space-bar slide: move the cursor [by] characters. */
    data class MoveCursor(val by: Int) : KeyAction
    /** Delete slide: select the last [count] words (0 clears). */
    data class SelectWordsBack(val count: Int) : KeyAction
    /** Delete slide released: delete the words selected by [SelectWordsBack]. */
    data object DeleteSelectedWords : KeyAction
    data object None : KeyAction
}

enum class KeyStyle { Letter, Function, Enter, Pill, Blank }

data class KeySpec(
    val label: String,
    val action: KeyAction,
    val width: Float = 1f,
    val hint: String? = null,
    val longPress: List<String> = emptyList(),
    val style: KeyStyle = KeyStyle.Letter,
    /** Sent instead of the key's action when the key is held (used when there's no long-press popup). */
    val holdAction: KeyAction? = null,
    /** Empty space after the key, in key widths; it is drawn as a gap but taps there still go to this key. */
    val padEnd: Float = 0f,
)

enum class LayoutId { EN, EN_SHIFT, TH, TH_SHIFT, NUMPAD, SYMBOLS }

/** [rowInset] is empty space, in key widths, on each side of row [insetRow] (the English home row). */
data class KeyboardLayout(
    val id: LayoutId,
    val rows: List<List<KeySpec>>,
    val rowInset: Float = 0f,
    val insetRow: Int = 1,
)

package com.kris.keyboard.ime

import com.kris.keyboard.layout.KeyAction
import com.kris.keyboard.layout.LayoutId
import com.kris.keyboard.suggest.Finished
import com.kris.keyboard.suggest.Suggestions
import com.kris.keyboard.suggest.ThaiFixes
import com.kris.keyboard.suggest.TypingAssist
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class Lang { EN, TH }
enum class ShiftState { OFF, ONCE, LOCKED }

data class KeyboardState(
    val layout: LayoutId,
    val lang: Lang,
    val shift: ShiftState,
    val field: FieldKind,
)

class KeyboardController(
    private val out: TextOutput,
    private val now: () -> Long,
    initialLang: Lang = Lang.TH,
    var assist: TypingAssist? = null,
) {
    private val _state = MutableStateFlow(KeyboardState(LayoutId.TH, initialLang, ShiftState.OFF, FieldKind.TEXT))
    val state: StateFlow<KeyboardState> = _state

    private var lastShiftAt = Long.MIN_VALUE / 2
    private var lastSpaceAt = Long.MIN_VALUE / 2
    private var spaceFollowedLetter = false

    /** The last autocorrection, so Delete straight after it can put back what Kris typed. */
    private data class Correction(val original: String, val corrected: String, val separator: String, val shortcut: Boolean = false, val slips: List<String> = emptyList())
    private var lastCorrection: Correction? = null
    private val rejected = HashSet<String>()

    private val assistOn: Boolean get() = assist != null && _state.value.field == FieldKind.TEXT

    /** False in a field that asked for no learning (incognito): suggestions still work, nothing typed is remembered. */
    var learning = true
        private set

    private fun learnWord(word: String, previous: String?) { if (learning) assist?.learn(word, previous) }

    /** Looks up a text shortcut for a typed token; null when there is none. */
    var shortcuts: ((String) -> String?)? = null
    private val shortcutsOn: Boolean get() = _state.value.field in SHORTCUT_FIELDS

    private fun shortcutToken(): String? {
        if (!shortcutsOn || out.hasSelection()) return null
        val token = out.textBeforeCursor(SHORTCUT_WINDOW).takeLastWhile { !it.isWhitespace() }
        return token.takeIf { it.isNotEmpty() && it.length <= SHORTCUT_WINDOW - 1 && it !in rejected }
    }

    /** The expansion for the token at the cursor, to offer in the strip. */
    fun shortcutHere(): String? = shortcutToken()?.let { t -> shortcuts?.invoke(t) }

    /** Replaces the token at the cursor with its expansion and a space; Delete straight after undoes it. */
    fun pickShortcut(): Boolean {
        val token = shortcutToken() ?: return false
        val text = shortcuts?.invoke(token) ?: return false
        out.deleteChars(token.length)
        out.commit(text)
        out.commit(" ")
        lastCorrection = Correction(token, text, " ", shortcut = true)
        lastSpaceAt = Long.MIN_VALUE / 2
        spaceFollowedLetter = false
        if (_state.value.shift == ShiftState.ONCE) setShift(ShiftState.OFF)
        maybeAutoCap()
        return true
    }

    /** Suggestions for the text before the cursor; empty where suggestions are off. */
    fun suggestions(): Suggestions =
        if (!assistOn) Suggestions.NONE else assist?.suggest(out.textBeforeCursor(120), _state.value.lang) ?: Suggestions.NONE

    /** Types [text] (an emoji) as is: no autocorrect, ends a one-shot Shift. */
    fun insert(text: String) {
        lastCorrection = null
        lastSpaceAt = Long.MIN_VALUE / 2
        out.commit(text)
        if (_state.value.shift == ShiftState.ONCE) setShift(ShiftState.OFF)
    }

    /** Replaces the word being typed with [word]; English gets a trailing space. */
    fun pickSuggestion(word: String) {
        val before = out.textBeforeCursor(120)
        val offered = if (assistOn && _state.value.lang == Lang.TH) assist?.suggest(before, Lang.TH) else null
        val piece = if (offered != null && word == offered.correction) offered.replaces else assist?.piece(before, _state.value.lang).orEmpty()
        val prev = previousWord(before.dropLast(piece.length))
        out.deleteChars(piece.length)
        out.commit(word)
        if (_state.value.lang == Lang.EN) out.commit(" ")
        if (assistOn) learnWord(word, prev)
        lastCorrection = null
        if (_state.value.shift == ShiftState.ONCE) setShift(ShiftState.OFF)
        maybeAutoCap()
    }

    /** Autocorrects and learns the finished word just before a separator is typed. */
    private fun finishWord(separator: String) {
        lastCorrection = null
        val a = assist
        if (!assistOn || a == null) return
        val before = out.textBeforeCursor(120)
        val f = a.finished(before, _state.value.lang) ?: return
        var prev = previousWord(before.dropLast(f.target.length))
        val fix = f.replacement?.takeIf { a.autocorrect && f.target !in rejected && it != f.target && f.slips.none { s -> s in settled } }
        if (fix != null) {
            out.deleteChars(f.target.length)
            out.commit(fix)
            lastCorrection = Correction(f.target, fix, separator, slips = f.slips)
        }
        val learn = if (fix != null) f.learn.map { if (it == f.target) fix else it } else f.learn
        for (w in learn) { learnWord(w, prev); prev = w }
    }

    /** Finds a Thai typo already typed past. Slow part of [applySettled]; safe off the main thread. */
    fun findSettled(): Pair<String, Finished>? {
        val a = assist ?: return null
        if (!assistOn || !a.autocorrect || _state.value.lang != Lang.TH || out.hasSelection()) return null
        val before = out.textBeforeCursor(120)
        return a.settled(before)?.let { before to it }
    }

    /** Applies what [findSettled] found, unless the text has changed since. */
    fun applySettled(found: Pair<String, Finished>): Boolean {
        val (before, f) = found
        val fix = f.replacement ?: return false
        if (out.textBeforeCursor(120) != before || f.target in rejected || f.slips.any { it in settled }) return false
        settled += f.slips          // typed again after being fixed: he means it, so it is fixed only once
        out.deleteChars(f.target.length)
        out.commit(fix)
        return true
    }
    private val settled = HashSet<String>()

    private fun previousWord(text: String): String? =
        text.trimEnd().split(' ', '\n').lastOrNull()?.takeIf { it.isNotEmpty() }

    /** A field opened; [lang] (when given) is the language to start in, otherwise the current one stays. */
    fun onStartInput(field: FieldKind, startOfField: Boolean, lang: Lang? = null, learning: Boolean = true) {
        this.learning = learning
        val s = _state.value.let { if (lang != null) it.copy(lang = lang) else it }
        val numeric = field == FieldKind.NUMBER || field == FieldKind.PHONE || field == FieldKind.PIN
        lastSpaceAt = Long.MIN_VALUE / 2
        lastCorrection = null
        rejected.clear()
        settled.clear()
        val shift = if (!numeric && startOfField && autoCapAllowed(s.lang, field)) ShiftState.ONCE else ShiftState.OFF
        set(s.copy(field = field, shift = shift, layout = if (numeric) LayoutId.NUMPAD else letters(s.lang, shift)))
    }

    fun onKey(action: KeyAction) {
        val s = _state.value
        when (action) {
            is KeyAction.Text -> {
                if (action.text in WORD_ENDS) finishWord(action.text) else lastCorrection = null
                val fix = if (assistOn && s.lang == Lang.TH && assist?.autocorrect == true) ThaiFixes.instant(out.textBeforeCursor(2), action.text) else null
                if (fix != null) {
                    out.deleteChars(fix.deleteBefore)
                    out.commit(fix.insert)
                } else {
                    out.commit(action.text)
                }
                spaceFollowedLetter = false
                if (s.shift == ShiftState.ONCE) setShift(ShiftState.OFF)
                if (action.text in SENTENCE_END) maybeAutoCap()
            }
            KeyAction.Space -> onSpace(s)
            KeyAction.Delete -> {
                val undo = lastCorrection
                lastCorrection = null
                if (undo != null && !out.hasSelection() &&
                    out.textBeforeCursor(undo.corrected.length + undo.separator.length) == undo.corrected + undo.separator
                ) {
                    out.deleteChars(undo.corrected.length + undo.separator.length)
                    out.commit(undo.original)
                    rejected += undo.original
                    if (!undo.shortcut) {
                        if (learning) assist?.unlearn(undo.corrected)
                        if (learning) undo.slips.filter { it.length >= 3 }.ifEmpty { listOf(undo.original) }.forEach { assist?.trust(it) }
                    }
                    return
                }
                if (!(out.hasSelection() && out.deleteSelection())) {
                    val before = out.textBeforeCursor(32)
                    if (before.isEmpty()) out.sendBackspace() else out.deleteChars(TextEdits.charsToDelete(before))
                }
                lastSpaceAt = Long.MIN_VALUE / 2
            }
            KeyAction.Enter -> { finishWord("\n"); lastCorrection = null; out.sendEnter(); maybeAutoCap(afterNewline = true) }
            KeyAction.Shift -> onShift(s)
            KeyAction.SwitchLanguage -> {
                val lang = if (s.lang == Lang.TH) Lang.EN else Lang.TH
                val shift = if (out.textBeforeCursor(1).isEmpty() && autoCapAllowed(lang, s.field)) ShiftState.ONCE else ShiftState.OFF
                set(s.copy(lang = lang, shift = shift, layout = letters(lang, shift)))
            }
            KeyAction.ToSymbols -> set(s.copy(layout = LayoutId.NUMPAD, shift = ShiftState.OFF))
            KeyAction.MoreSymbols ->
                set(s.copy(layout = if (s.layout == LayoutId.SYMBOLS) LayoutId.NUMPAD else LayoutId.SYMBOLS))
            KeyAction.ToLetters -> set(s.copy(layout = letters(s.lang, ShiftState.OFF), shift = ShiftState.OFF))
            is KeyAction.MoveCursor -> { lastCorrection = null; out.moveCursor(action.by) }
            is KeyAction.SelectWordsBack -> selectWords(action.count)
            KeyAction.DeleteSelectedWords -> deleteSlideWords()
            KeyAction.Emoji, KeyAction.Mic, KeyAction.None -> Unit
        }
    }

    // --- Delete slide: select words back while sliding, delete them on release ---
    private var slideBefore: String? = null
    private var slideChars = 0

    private fun selectWords(count: Int) {
        val before = slideBefore ?: if (out.hasSelection()) return else out.textBeforeCursor(SLIDE_WINDOW).also { slideBefore = it }
        slideChars = TextEdits.wordsBack(before, count) { token -> assist?.split(token) ?: listOf(token) }
        out.selectBack(slideChars)
    }

    private fun deleteSlideWords() {
        val chars = slideChars
        if (slideBefore == null) return
        slideBefore = null
        slideChars = 0
        lastCorrection = null
        // Collapse the preview selection at its end first, so the delete is exact whatever the app reports.
        out.selectBack(0)
        out.deleteChars(chars)
        maybeAutoCap()
    }

    private fun onSpace(s: KeyboardState) {
        // A shortcut wins over autocorrect: the trigger is never "fixed" first.
        if (pickShortcut()) return
        finishWord(" ")
        val t = now()
        val englishText = s.lang == Lang.EN && s.field == FieldKind.TEXT
        if (englishText && spaceFollowedLetter && t - lastSpaceAt <= DOUBLE_SPACE_MS &&
            out.textBeforeCursor(1) == " "
        ) {
            out.deleteChars(1)
            out.commit(". ")
            lastSpaceAt = Long.MIN_VALUE / 2
            spaceFollowedLetter = false
            maybeAutoCap()
            return
        }
        val before = out.textBeforeCursor(1)
        spaceFollowedLetter = before.isNotEmpty() && before[0].isLetterOrDigit()
        out.commit(" ")
        lastSpaceAt = t
        maybeAutoCap()
    }

    private fun onShift(s: KeyboardState) {
        val t = now()
        val next = when (s.shift) {
            ShiftState.OFF -> ShiftState.ONCE
            ShiftState.ONCE -> if (t - lastShiftAt <= DOUBLE_TAP_MS) ShiftState.LOCKED else ShiftState.OFF
            ShiftState.LOCKED -> ShiftState.OFF
        }
        lastShiftAt = t
        setShift(next)
    }

    private fun maybeAutoCap(afterNewline: Boolean = false) {
        val s = _state.value
        if (!autoCapAllowed(s.lang, s.field) || s.shift != ShiftState.OFF) return
        val before = out.textBeforeCursor(2)
        val atSentenceStart = afterNewline || before.isEmpty() || before.endsWith("\n") ||
            (before.length == 2 && before[1] == ' ' && before[0] in ".!?")
        if (atSentenceStart) setShift(ShiftState.ONCE)
    }

    private fun setShift(shift: ShiftState) {
        val s = _state.value
        val layout = if (s.layout in LETTER_LAYOUTS) letters(s.lang, shift) else s.layout
        set(s.copy(shift = shift, layout = layout))
    }

    private fun set(s: KeyboardState) { _state.value = s }

    private fun autoCapAllowed(lang: Lang, field: FieldKind) = lang == Lang.EN && field == FieldKind.TEXT

    private fun letters(lang: Lang, shift: ShiftState) = when (lang) {
        Lang.EN -> if (shift == ShiftState.OFF) LayoutId.EN else LayoutId.EN_SHIFT
        Lang.TH -> if (shift == ShiftState.OFF) LayoutId.TH else LayoutId.TH_SHIFT
    }

    private companion object {
        const val DOUBLE_TAP_MS = 300L
        const val DOUBLE_SPACE_MS = 400L
        const val SLIDE_WINDOW = 1000
        const val SHORTCUT_WINDOW = 24
        val SHORTCUT_FIELDS = setOf(FieldKind.TEXT, FieldKind.EMAIL, FieldKind.URL)
        val SENTENCE_END = setOf("\n")
        val WORD_ENDS = setOf(".", ",", "!", "?", ";", ":")
        val LETTER_LAYOUTS = setOf(LayoutId.EN, LayoutId.EN_SHIFT, LayoutId.TH, LayoutId.TH_SHIFT)
    }
}

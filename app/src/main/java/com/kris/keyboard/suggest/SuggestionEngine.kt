package com.kris.keyboard.suggest

import com.kris.keyboard.ime.Lang
import kotlin.math.ln

/** Ranked words for the strip (most likely first) and, when the typed word looks wrong, its [correction], which stands for [replaces] (longer than [piece] when earlier words are wrong too). */
data class Suggestions(val words: List<String>, val correction: String? = null, val piece: String = "", val replaces: String = piece) {
    companion object { val NONE = Suggestions(emptyList()) }
}

/** A finished word: [target] is the text to replace with [replacement] (if any); [learn] lists words to learn; [slips] the typed pieces that were changed. */
data class Finished(val target: String, val replacement: String?, val learn: List<String>, val slips: List<String> = emptyList())

class SuggestionEngine(
    private val th: Dictionary,
    private val en: Dictionary,
    private val user: UserWords,
    private val segmenter: ThaiSegmenter,
    thModel: LanguageModel = LanguageModel.of(th),
    enModel: LanguageModel = LanguageModel.of(en),
    private val misspell: Map<String, String> = emptyMap(),
    private val misspellEn: Map<String, String> = emptyMap(),
    never: Set<String> = emptySet(),
) {
    private val thai = Decoder(thModel, user, thai = true, never)
    private val english = Decoder(enModel, user, thai = false, never)

    fun suggest(before: String, lang: Lang, limit: Int = 3): Suggestions {
        if (lang == Lang.EN) return english(before, limit)
        val piece = segmenter.currentPiece(before)
        if (piece.isEmpty()) return nextWords(before, limit)
        val prev = segmenter.lastWord(before.dropLast(piece.length).trimEnd())
        val words = merge(th.complete(piece, limit) { thai.likely(prev, it) }, user.withPrefix(piece, limit), limit) { thai.likely(prev, it) }
        val f = if (th.contains(piece) && thai.plain(segmenter.run(before), null).parts.all { it.known }) null else finished(before, Lang.TH, sure = false)
        val fixed = f?.replacement ?: return Suggestions(words, null, piece)
        val tail = tailFix(f.target, fixed, piece)
        if (tail != null) return Suggestions(withCorrection(words, tail, limit), tail, piece)
        // An earlier word is wrong too: offer the whole corrected stretch, unless it is too long to read in the strip.
        if (f.target.length > STRIP_FIX || !f.target.endsWith(piece)) return Suggestions(words, null, piece)
        return Suggestions(withCorrection(words, fixed, limit), fixed, piece, f.target)
    }

    /** What [piece], the end of [target], became when [target] was replaced; null if it didn't change on its own. */
    private fun tailFix(target: String, fixed: String, piece: String): String? {
        val head = target.dropLast(piece.length)
        return if (target.endsWith(piece) && fixed.startsWith(head)) fixed.drop(head.length).takeIf { it.isNotEmpty() && it != piece } else null
    }

    /** Breaks a token into words, peeling Thai words off its end; other text stays one word. */
    fun split(token: String): List<String> {
        val parts = ArrayDeque<String>()
        var rest = token
        while (rest.isNotEmpty()) {
            val p = segmenter.currentPiece(rest)
            if (p.isEmpty() || p.length == rest.length) { parts.addFirst(rest); break }
            parts.addFirst(p)
            rest = rest.dropLast(p.length)
        }
        return parts.toList()
    }

    /** The word being typed: cheap, for replacing it with a picked suggestion. */
    fun piece(before: String, lang: Lang): String =
        if (lang == Lang.EN) englishToken(before) else segmenter.currentPiece(before)

    /** What to do with the word just finished by a space, punctuation or Enter. [sure] false gives the best guess instead. */
    fun finished(before: String, lang: Lang, sure: Boolean = true): Finished? =
        if (lang == Lang.EN) finishedEnglish(before, sure) else finishedThai(before, sure)

    private fun finishedThai(before: String, sure: Boolean, gain: Double = TH_GAIN): Finished? {
        val run = segmenter.run(before).ifEmpty { return null }
        misspell[run]?.let { return Finished(run, it, listOf(it)) }
        if (user.count(run) >= UserWords.TRUSTED) return Finished(run, null, listOf(run))
        val prev = segmenter.lastWord(before.dropLast(run.length).trimEnd())
        val best = thai.run(run, prev)
        val fixes = best.parts.count { it.cost > 0 }
        val plain = thai.plain(run, prev)
        // One long word split into short ones by a slip (ประชา|ขน for ประชาชน) needs less proof than swapping word for word.
        val rejoined = best.parts.any { p -> p.cost > 0 && p.end - p.start >= 6 && plain.parts.count { it.start >= p.start && it.end <= p.end } >= 2 }
        val need = when { plain.parts.none { it.known } && best.parts.all { it.known } -> minOf(gain, TH_NOTHING); !plain.parts.all { it.known } -> gain; rejoined -> minOf(gain, TH_REJOIN); else -> maxOf(gain, TH_REAL) }
        if (fixes == 0 || (sure && best.score - plain.score < need)) return Finished(run, null, learnable(plain.parts))
        // Letters before the window may belong to the first word: leave the start of a cut-off run alone.
        val safeFrom = if (run.length >= ThaiSegmenter.WINDOW) 16 else 0
        val text = StringBuilder()
        val out = ArrayList<Decoder.Part>()
        val slips = ArrayList<String>()
        var from = -1
        best.parts.forEachIndexed { i, p ->
            val typed = run.substring(p.start, p.end)
            val keep = p.cost > 0 && (p.start < safeFrom || (sure && !clear(typed, p, best.parts, i)))
            val word = if (keep) typed else misspell[p.word] ?: p.word
            if (word != typed) { slips += typed; if (from < 0) from = p.start }
            if (from >= 0) text.append(word)
            out += if (keep) Decoder.Part(p.start, p.end, typed, 0.0, false) else Decoder.Part(p.start, p.end, word, p.cost, p.known)
        }
        if (from < 0) return Finished(run, null, learnable(plain.parts))
        return Finished(run.substring(from), text.toString(), learnable(out), slips)
    }

    /**
     * A fix for a Thai word already typed past: at least [SETTLED] letters of known words follow it, so what was
     * meant is clear. Lets a message sent without a final space still be corrected. Null when there is nothing to do.
     */
    fun settled(before: String): Finished? {
        val run = segmenter.run(before)
        if (run.length < SETTLED + 2 || th.contains(run)) return null
        val f = finishedThai(before, sure = true, gain = TH_SETTLED) ?: return null
        val fixed = f.replacement ?: return null
        // Only when the end of the run is exactly what was typed.
        val same = f.target.commonSuffixWith(fixed).length
        if (same < SETTLED) return null
        val tail = f.target.takeLast(same)
        return if (thai.plain(tail, null).parts.all { it.known }) f else null
    }

    /** True when one reading of this stretch stands well clear of the others, given the words around it. */
    private fun clear(typed: String, p: Decoder.Part, parts: List<Decoder.Part>, i: Int): Boolean {
        val r = thai.readings(typed, Decoder.THAI_MAX, parts.getOrNull(i - 1)?.takeIf { it.known }?.word, parts.getOrNull(i + 1)?.takeIf { it.known }?.word)
        val mine = r.firstOrNull { it.word == p.word } ?: return false
        val other = r.firstOrNull { it.word != p.word } ?: return true
        // A word on its own has nothing around it to confirm the guess.
        return mine.score - other.score >= if (parts.size == 1) TH_CLEAR_ALONE else TH_CLEAR
    }

    private fun learnable(parts: List<Decoder.Part>) = parts.filter { it.known }.map { it.word }

    private fun finishedEnglish(before: String, sure: Boolean): Finished? {
        val token = englishToken(before).ifEmpty { return null }
        val fix = englishFix(token, before.dropLast(token.length), sure)
        return Finished(token, fix, listOf(token))
    }

    private fun englishFix(token: String, ahead: String, sure: Boolean): String? {
        if (token.count(Char::isUpperCase) >= 2 && token.any(Char::isUpperCase)) return null   // acronyms: PIMS, KPMG
        val lower = token.lowercase()
        if (user.count(token) >= UserWords.TRUSTED && !en.contains(lower)) return null
        misspellEn[lower]?.let { return caseLike(token, it) }
        if (lower.length < 3) return null
        val prev = englishToken(ahead.trimEnd()).lowercase().ifEmpty { null }?.takeIf { ahead.endsWith(it + " ", ignoreCase = true) }
        val known = en.contains(lower)
        val r = english.readings(lower, englishLimit(lower.length), prev, null)
        val self = r.firstOrNull { it.word == lower }?.score ?: english.unknown(lower)
        val best = r.firstOrNull { it.word != lower } ?: return null
        if (!sure) return if (known) null else caseLike(token, best.word)
        // A capital in the middle of a sentence is usually a name.
        val name = token[0].isUpperCase() && prev != null
        val need = (if (known) EN_REAL else EN_GAIN) + if (name) 4.0 else 0.0
        if (best.score - self < need) return null
        val second = r.firstOrNull { it.word != lower && it.word != best.word }
        if (second != null && best.score - second.score < EN_CLEAR) return null
        return caseLike(token, best.word)
    }

    private fun englishLimit(length: Int) = when { length <= 3 -> 0.75; length <= 5 -> 1.0; length <= 8 -> 1.3; else -> 1.8 }

    private fun caseLike(typed: String, fix: String) = if (typed[0].isUpperCase()) fix.replaceFirstChar(Char::uppercaseChar) else fix

    private fun englishToken(before: String): String {
        var i = before.length
        while (i > 0 && (before[i - 1].isLetter() || before[i - 1] == '\'') && before[i - 1] !in '\u0E00'..'\u0E7F') i--
        return before.substring(i)
    }

    private fun english(before: String, limit: Int): Suggestions {
        val token = englishToken(before)
        if (token.isEmpty()) return nextWords(before, limit)
        val lower = token.lowercase()
        val prev = englishToken(before.dropLast(token.length).trimEnd()).lowercase().ifEmpty { null }
        val words = merge(en.complete(lower, limit) { english.likely(prev, it) }, user.withPrefix(token, limit), limit) { english.likely(prev, it.lowercase()) }
            .map { if (token[0].isUpperCase() && it[0].isLowerCase()) it.replaceFirstChar(Char::uppercaseChar) else it }
        val ahead = before.dropLast(token.length)
        // While the letters could still grow into a word, completions are more use than a guess.
        val correction = if (en.hasPrefix(lower) || user.withPrefix(token, 1).isNotEmpty()) null
            else englishFix(token, ahead, sure = true) ?: englishFix(token, ahead, sure = false)
        return Suggestions(withCorrection(words, correction, limit), correction, token)
    }

    private fun nextWords(before: String, limit: Int): Suggestions {
        val prev = before.trimEnd().split(' ', '\n').lastOrNull()?.takeIf { it.isNotEmpty() } ?: return Suggestions.NONE
        val thaiPrev = segmenter.lastWord(prev)
        val corpus = if (thaiPrev != null) thai.next(thaiPrev, limit) else english.next(prev.lowercase(), limit)
        return Suggestions((user.next(thaiPrev ?: prev, limit) + corpus).distinct().take(limit))
    }

    /** Forgets words learned from typos the keyboard would now fix (older versions saved every miss as a word). */
    fun cleanUserWords() {
        for (w in user.all()) {
            val isThai = w.any { it in '\u0E00'..'\u0E7F' }
            if (if (isThai) th.contains(w) else en.contains(w.lowercase())) continue
            val n = user.count(w)
            user.forget(w)
            val fix = finished(w, if (isThai) Lang.TH else Lang.EN)?.replacement
            if (fix == null) repeat(n) { user.learn(w, null) }
        }
    }

    private fun merge(dict: List<String>, mine: List<String>, limit: Int, score: (String) -> Double): List<String> =
        (dict + mine).distinct().sortedByDescending(score).take(limit)

    private fun withCorrection(words: List<String>, correction: String?, limit: Int) =
        if (correction == null) words else (listOf(correction) + words).distinct().take(limit)

    companion object {
        private const val SETTLED = 4
        /** Longest stretch offered as one correction in the strip. */
        private const val STRIP_FIX = 14
        /** How much likelier (natural log) the corrected text must be than what was typed. */
        const val TH_GAIN = 3.0
        /** The same when everything typed is already real words. */
        private const val TH_REAL = 5.0
        private const val TH_REJOIN = 1.5
        /** The same when no part of what was typed is a word but all of the corrected text is. */
        private const val TH_NOTHING = 2.0
        /** The same for a fix made while still typing. */
        private const val TH_SETTLED = 6.0
        const val EN_GAIN = 1.0
        /** The same when the typed word is itself a real word. */
        const val EN_REAL = 4.0
        /** How far the chosen word must lead the next best one. */
        const val TH_CLEAR = 0.8
        const val TH_CLEAR_ALONE = 1.6
        const val EN_CLEAR = 1.0
    }
}

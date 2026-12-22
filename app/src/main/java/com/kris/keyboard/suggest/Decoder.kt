package com.kris.keyboard.suggest

/**
 * Works out what was meant from what was typed: the most likely words, weighing how well they fit together against
 * how likely the key slips are. One search covers a whole unspaced Thai run, so several typos, and typos that
 * happen to look like rare words, are judged by the words around them.
 */
class Decoder(private val lm: LanguageModel, private val user: UserWords, private val thai: Boolean,
    /** Rude or sensitive words: kept when typed, but nothing is ever turned into one. */
    private val never: Set<String> = emptySet(),
) {
    /** One word of the answer: it stands for typed[start until end]; [cost] is 0 when typed as is, [known] false for letters left alone. */
    class Part(val start: Int, val end: Int, val word: String, val cost: Double, val known: Boolean)
    class Answer(val parts: List<Part>, val score: Double)
    private class Edge(val end: Int, val id: Int, val word: String, val cost: Double)
    private class State(val back: State?, val start: Int, val end: Int, val id: Int, val word: String, val cost: Double, val known: Boolean, val score: Double)

    private val maxLen = 18

    /** The key mistakes that turn [a] typed into [b] wanted. */
    private fun sub(a: Char, b: Char): Double = when {
        a == b -> 0.0
        a in TONES && b in TONES -> TONE
        near(a, b) -> NEAR
        else -> FAR
    }
    private fun near(a: Char, b: Char) = b in neighbours(a)
    private fun neighbours(c: Char): CharArray = NEIGHBOURS.getOrPut(c) {
        Neighbours.of(c.toString()).filter { it.length == 1 }.map { it[0] }.toCharArray()
    }
    private fun missing(prev: Char?, c: Char) = if (prev == c) 0.45 else if (EditCost.isThaiMark(c)) MISSING_MARK else MISSING
    private fun extra(t: String, i: Int): Double {
        val c = t[i]
        fun close(o: Char?) = o != null && (o == c || near(c, o))
        return if (close(t.getOrNull(i - 1)) || close(t.getOrNull(i + 1))) EXTRA_NEAR else EXTRA
    }

    /** Every word that typed[from until end] could stand for, within [maxCost]. */
    private fun edges(t: String, from: Int, maxCost: Double, only: Int, out: ArrayList<Edge>) {
        val n = minOf(t.length - from, maxLen)
        val ex = DoubleArray(n) { extra(t, from + it) }
        val rows = Array(maxLen + 4) { DoubleArray(n + 1) }
        rows[0][0] = 0.0
        for (j in 1..n) rows[0][j] = rows[0][j - 1] + ex[j - 1]
        val path = CharArray(maxLen + 4)
        fun walk(node: Int, d: Int) {
            if (d >= rows.size) return
            var k = lm.child[node]
            val up = rows[d - 1]; val row = rows[d]
            while (k >= 0) {
                val c = lm.letter[k]
                path[d] = c
                val miss = missing(if (d > 1) path[d - 1] else null, c)
                row[0] = up[0] + miss
                var best = row[0]
                for (j in 1..n) {
                    val typed = t[from + j - 1]
                    var v = up[j - 1] + sub(typed, c)
                    if (up[j] + miss < v) v = up[j] + miss
                    if (row[j - 1] + ex[j - 1] < v) v = row[j - 1] + ex[j - 1]
                    if (d > 1 && j > 1) {
                        val t1 = t[from + j - 2]; val w1 = path[d - 1]
                        if (t1 != typed) {
                            if (typed == w1 && t1 == c) v = minOf(v, rows[d - 2][j - 2] + SWAP)
                            else if (thai && ((typed == w1 && near(t1, c)) || (t1 == c && near(typed, w1)))) v = minOf(v, rows[d - 2][j - 2] + SWAP + NEAR)
                        }
                    }
                    row[j] = v
                    if (v < best) best = v
                }
                val id = lm.wordAt[k]
                if (id >= 0) for (j in (if (only > 0) only else 1)..n) if (row[j] <= maxCost && (row[j] == 0.0 || (j + d >= 4 && d >= 2 && lm.word(id) !in never))) {
                    out += Edge(from + j, id, lm.word(id), row[j])
                }
                if (best <= maxCost || (d > 1 && (up.minOrNull() ?: 9.0) + SWAP <= maxCost) || (d == 1 && SWAP + NEAR <= maxCost)) walk(k, d + 1)
                k = lm.sibling[k]
            }
        }
        walk(0, 1)
    }

    private fun userBonus(w: String): Double = minOf(3.0, 0.8 * kotlin.math.ln(1.0 + user.count(w)))
    private fun follow(prev: Int, prevWord: String?, id: Int, w: String): Double {
        val p = lm.logp(prev, id) + userBonus(w)
        val mine = if (prevWord == null) 0 else user.pairCount(prevWord, w)
        return if (mine > 0) maxOf(p, -3.5) + 0.5 * kotlin.math.ln(1.0 + mine) else p
    }

    /** The best reading of a whole Thai run; [before] is the word before it. */
    fun run(typed: String, before: String?): Answer = decode(typed, before, THAI_MAX)

    /** The run split into known words with nothing changed. */
    fun plain(typed: String, before: String?): Answer = decode(typed, before, 0.0)

    private fun decode(t: String, before: String?, maxCost: Double): Answer {
        val n = t.length
        val at = Array<ArrayList<State>>(n + 1) { ArrayList() }
        val b0 = before?.let(lm::id) ?: -1
        at[0] += State(null, 0, 0, b0, before ?: "", 0.0, true, 0.0)
        val buf = ArrayList<Edge>()
        for (i in 0 until n) {
            val states = at[i]
            if (states.isEmpty()) continue
            buf.clear()
            edges(t, i, maxCost, 0, buf)
            // Keep, for each stretch, the readings worth trying with context.
            val byEnd = buf.groupBy { it.end }
            for ((end, es) in byEnd) {
                val top = if (es.size <= EDGES) es else es.sortedByDescending { lm.logp(it.id) - SLIP * it.cost }.take(EDGES)
                for (e in top) {
                    val slip = if (e.cost > 0) SLIP * e.cost + SLIP_BASE else 0.0
                    var best: State? = null
                    for (s in states) {
                        val v = s.score + follow(s.id, s.word.ifEmpty { null }, e.id, e.word) - slip
                        if (best == null || v > best.score) best = State(s, i, end, e.id, e.word, e.cost, true, v)
                    }
                    push(at[end], best!!)
                }
            }
            // Letters nobody knows: a name, slang, or a typo too far gone. Left exactly as typed.
            val s = states[0]
            val open = !s.known
            val v = s.score - (if (open) 0.0 else UNKNOWN) - UNKNOWN_LETTER - (if (!startsWord(t[i]) && !open) 2.0 else 0.0)
            push(at[i + 1], State(s, i, i + 1, -1, t.substring(i, i + 1), 0.0, false, v))
            // Words Kris has taught the keyboard that the dictionary doesn't have.
            for (len in 2..minOf(maxLen, n - i)) {
                val w = t.substring(i, i + len)
                if (user.count(w) >= UserWords.TRUSTED && lm.id(w) < 0) push(at[i + len], State(s, i, i + len, -1, w, 0.0, true, s.score - 8.0 + userBonus(w)))
            }
        }
        val out = ArrayList<Part>()
        var s: State? = at[n].firstOrNull()
        while (s?.back != null) { out += Part(s.start, s.end, s.word, s.cost, s.known); s = s.back }
        out.reverse()
        return Answer(out, at[n].firstOrNull()?.score ?: 0.0)
    }

    private fun startsWord(c: Char) = !thai || EditCost.canStartThaiWord(c)

    private fun push(list: ArrayList<State>, s: State) {
        val same = list.indexOfFirst { it.word == s.word && it.known == s.known }
        if (same >= 0) { if (list[same].score >= s.score) return; list.removeAt(same) }
        var i = list.size
        while (i > 0 && list[i - 1].score < s.score) i--
        list.add(i, s)
        if (list.size > BEAM) list.removeAt(list.size - 1)
    }

    /** One reading of a single stretch between two words, for judging how sure the answer is. */
    class Reading(val word: String, val cost: Double, val score: Double)

    /** All readings of one word, best first, between [prev] and [next]. Its own spelling is included when it is a word. */
    fun readings(t: String, maxCost: Double, prev: String?, next: String?): List<Reading> {
        if (t.isEmpty() || t.length > maxLen) return emptyList()
        val buf = ArrayList<Edge>()
        edges(t, 0, maxCost, t.length, buf)
        val p = prev?.let(lm::id) ?: -1; val nx = next?.let(lm::id) ?: -1
        return buf.map { e ->
            var v = follow(p, prev, e.id, e.word) - if (e.cost > 0) SLIP * e.cost + SLIP_BASE else 0.0
            if (nx >= 0) v += follow(e.id, e.word, nx, next!!) - lm.logp(nx)
            if (!thai && e.word[0] != t[0] && e.cost > 0) v -= FIRST_LETTER
            Reading(e.word, e.cost, v)
        }.sortedByDescending { it.score }
    }

    /** Score of [t] as a word the keyboard has never heard of. */
    fun unknown(t: String): Double = -UNKNOWN - UNKNOWN_LETTER * t.length

    /** How likely [word] is after [prev], for ranking completions. */
    fun likely(prev: String?, word: String): Double {
        val id = lm.id(word)
        return if (id < 0) -14.0 + userBonus(word) else follow(prev?.let(lm::id) ?: -1, prev, id, word)
    }
    fun knows(word: String) = lm.id(word) >= 0
    fun next(word: String, limit: Int) = lm.next(word, limit)

    companion object {
        private val NEIGHBOURS = java.util.concurrent.ConcurrentHashMap<Char, CharArray>()
        private const val TONES = "\u0E48\u0E49\u0E4A\u0E4B"
        /** One tone mark for another: tiny marks on touching keys. */
        const val TONE = 0.35
        const val NEAR = 0.5; const val FAR = 1.0; const val MISSING = 0.75; const val MISSING_MARK = 0.45
        const val EXTRA_NEAR = 0.6; const val EXTRA = 1.0; const val SWAP = 0.5
        const val SLIP = 7.0
        const val SLIP_BASE = 2.5
        const val UNKNOWN = 9.0
        const val UNKNOWN_LETTER = 3.4
        const val FIRST_LETTER = 1.0
        const val THAI_MAX = 1.0
        private const val EDGES = 10
        private const val BEAM = 8
    }
}

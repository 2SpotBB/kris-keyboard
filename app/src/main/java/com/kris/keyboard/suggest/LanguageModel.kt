package com.kris.keyboard.suggest

import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.exp
import kotlin.math.ln

/**
 * How likely each word is, alone and after another word. Files come from tools/build_lm.py. Words are kept in a
 * trie so every word near a stretch of typed text can be found in one walk.
 */
class LanguageModel(words: List<Pair<String, Float>>, pairKeys: LongArray = LongArray(0), pairCosts: IntArray = IntArray(0)) {
    private val names = ArrayList<String>(words.size)
    private val logs = FloatArray(words.size)
    private val ids = HashMap<String, Int>(words.size * 2)
    private val keys = pairKeys
    private val costs = pairCosts

    // Trie as parallel arrays: letter, first child, next sibling, and the word ending here (-1 for none).
    internal val letter: CharArray
    internal val child: IntArray
    internal val sibling: IntArray
    internal val wordAt: IntArray

    init {
        for ((w, lp) in words) {
            if (w.isEmpty() || w in ids) continue
            ids[w] = names.size; logs[names.size] = lp; names += w
        }
        val order = (0 until names.size).sortedBy { names[it] }
        val total = 1 + names.sumOf { it.length }
        val ch = CharArray(total); val ci = IntArray(total) { -1 }; val si = IntArray(total) { -1 }; val wa = IntArray(total) { -1 }
        var used = 1
        val path = IntArray(80); val lastChild = IntArray(total) { -1 }
        var prev = ""
        for (id in order) {
            val w = names[id]
            if (w.length >= 79) continue
            var d = 0
            while (d < prev.length && d < w.length && prev[d] == w[d]) d++
            for (k in d until w.length) {
                val n = used++; val parent = path[k]
                ch[n] = w[k]
                if (lastChild[parent] < 0) ci[parent] = n else si[lastChild[parent]] = n
                lastChild[parent] = n; path[k + 1] = n
            }
            wa[path[w.length]] = id
            prev = w
        }
        letter = ch.copyOf(used); child = ci.copyOf(used); sibling = si.copyOf(used); wordAt = wa.copyOf(used)
    }

    val size get() = names.size
    fun id(word: String): Int = ids[word] ?: -1
    fun word(id: Int): String = names[id]
    /** ln of how often this word is used. */
    fun logp(id: Int): Float = logs[id]

    /** ln p([b] | [a]): half from how often the two stand together, the rest from how common [b] is. */
    fun logp(a: Int, b: Int): Double {
        val alone = logs[b].toDouble()
        if (a < 0) return alone
        val i = keys.binarySearch(key(a, b))
        if (i < 0) return alone + LN_BACKOFF
        return ln((1 - BACKOFF) * exp(-costs[i] / 1000.0) + BACKOFF * exp(alone))
    }

    fun follows(a: Int, b: Int): Boolean = a >= 0 && b >= 0 && keys.binarySearch(key(a, b)) >= 0

    /** Words that most often follow [word], most likely first. */
    fun next(word: String, limit: Int): List<String> {
        val a = id(word)
        if (a < 0 || limit <= 0) return emptyList()
        var i = keys.binarySearch(key(a, 0)).let { if (it < 0) -it - 1 else it }
        val found = ArrayList<Int>()
        while (i < keys.size && (keys[i] ushr 32).toInt() == a) found += i++
        return found.sortedBy { costs[it] }.take(limit).map { names[keys[it].toInt()] }
    }

    /** The word list for completions and lookups, most common first. */
    fun dictionary() = Dictionary(names.indices.asSequence().map { names[it] to (3000 + logs[it] * 100).toInt() })

    companion object {
        private const val BACKOFF = 0.3
        private val LN_BACKOFF = ln(BACKOFF)
        private fun key(a: Int, b: Int) = (a.toLong() shl 32) or (b.toLong() and 0xFFFFFFFFL)

        fun load(words: InputStream, pairs: InputStream?): LanguageModel {
            val list = words.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.mapNotNull { l -> l.indexOf('\t').takeIf { it > 0 }?.let { l.substring(0, it) to -l.substring(it + 1).toInt() / 100f } }.toList()
            }
            if (pairs == null) return LanguageModel(list)
            return DataInputStream(pairs.buffered(1 shl 16)).use { d ->
                val n = d.readInt()
                val k = LongArray(n); val c = IntArray(n)
                for (i in 0 until n) { k[i] = key(d.readInt(), d.readInt()); c[i] = d.readUnsignedShort() }
                LanguageModel(list, k, c)
            }
        }

        /** A model from a ranked word list alone (tests, or when the model files are missing). */
        fun of(dict: Dictionary): LanguageModel =
            LanguageModel((0 until dict.size).map { r -> dict.wordAt(r) to (-2.3 - ln(r + 3.0)).toFloat() })
    }
}

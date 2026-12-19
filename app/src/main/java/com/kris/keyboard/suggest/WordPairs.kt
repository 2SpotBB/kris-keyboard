package com.kris.keyboard.suggest

import java.io.DataInputStream
import java.io.InputStream

/** How often one Thai word follows another in the Thai National Corpus (pairs seen 10+ times). */
class WordPairs(private val keys: LongArray, private val counts: IntArray, private val dict: Dictionary) {

    fun count(first: String, second: String): Int {
        val a = dict.rank(first); val b = dict.rank(second)
        if (a == Int.MAX_VALUE || b == Int.MAX_VALUE) return 0
        val i = keys.binarySearch(key(a, b))
        return if (i >= 0) counts[i] else 0
    }

    /** Words that most often follow [first], most common first. */
    fun next(first: String, limit: Int): List<String> {
        val a = dict.rank(first)
        if (a == Int.MAX_VALUE || limit <= 0) return emptyList()
        var i = keys.binarySearch(key(a, 0)).let { if (it < 0) -it - 1 else it }
        val found = ArrayList<Int>()
        while (i < keys.size && (keys[i] ushr 32).toInt() == a) found += i++
        return found.sortedByDescending { counts[it] }.take(limit).map { dict.wordAt((keys[it] and 0xFFFFFFFFL).toInt()) }
    }

    private fun key(a: Int, b: Int) = (a.toLong() shl 32) or (b.toLong() and 0xFFFFFFFFL)

    companion object {
        /** Reads th_pairs.bin (see tools/build_pairs.py); word ids are positions in [dict]'s list. */
        fun load(stream: InputStream, dict: Dictionary): WordPairs = DataInputStream(stream.buffered(1 shl 16)).use { d ->
            val n = d.readInt()
            val keys = LongArray(n)
            val counts = IntArray(n)
            for (i in 0 until n) {
                val a = d.readInt(); val b = d.readInt()
                keys[i] = (a.toLong() shl 32) or (b.toLong() and 0xFFFFFFFFL)
                counts[i] = d.readUnsignedShort()
            }
            WordPairs(keys, counts, dict)
        }
    }
}

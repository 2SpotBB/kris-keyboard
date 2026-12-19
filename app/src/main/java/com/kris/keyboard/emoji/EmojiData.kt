package com.kris.keyboard.emoji

import android.content.Context
import android.graphics.Paint

/** Category tabs, in the order they appear along the bottom of the panel (after Recent). */
enum class EmojiCategory(val label: String) {
    SMILEYS_PEOPLE("Smileys & people"),
    ANIMALS("Animals & nature"),
    FOOD("Food & drink"),
    TRAVEL("Travel & places"),
    ACTIVITIES("Activities"),
    OBJECTS("Objects"),
    SYMBOLS("Symbols"),
    FLAGS("Flags");

    companion object {
        /** Unicode emoji groups: 0 smileys, 1 people, 2 components (skipped), 3 animals … 9 flags. */
        fun ofGroup(g: Int): EmojiCategory? = when (g) {
            0, 1 -> SMILEYS_PEOPLE
            3 -> ANIMALS
            4 -> FOOD
            5 -> TRAVEL
            6 -> ACTIVITIES
            7 -> OBJECTS
            8 -> SYMBOLS
            9 -> FLAGS
            else -> null
        }
    }
}

data class Emoji(
    val char: String,
    val category: EmojiCategory,
    val tones: List<String>,
    val en: List<String>,
    val th: List<String>,
)

/** All bundled emoji the phone can draw, grouped by category, with English/Thai keyword search. */
class EmojiData(val all: List<Emoji>) {
    private val groups = all.groupBy { it.category }
    private val keys: List<List<String>> = all.map { e -> (e.en + e.th).map(String::lowercase) }
    private val words: List<List<String>> = keys.map { ks -> ks.flatMap { it.split(' ', ':', '-', ',') }.filter(String::isNotEmpty) }
    private val enLabels = all.map { it.en.firstOrNull().orEmpty().lowercase() }
    private val thLabels = all.map { it.th.firstOrNull().orEmpty() }
    private val enLabelWords = enLabels.map { l -> l.split(' ', ':', '-', ',').filter(String::isNotEmpty) }

    fun byCategory(c: EmojiCategory): List<Emoji> = groups[c].orEmpty()

    /**
     * Emoji named by [query] first (a word of the English name, or the start of either name),
     * then any keyword starting with it, then keywords containing it.
     */
    fun search(query: String, limit: Int = 40): List<String> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val named = ArrayList<String>()
        val starts = ArrayList<String>()
        val contains = ArrayList<String>()
        for (i in all.indices) {
            when {
                q in enLabelWords[i] || enLabels[i].startsWith(q) || thLabels[i].startsWith(q) -> named += all[i].char
                keys[i].any { it.startsWith(q) } || words[i].any { it.startsWith(q) } -> starts += all[i].char
                keys[i].any { q in it } -> contains += all[i].char
            }
            if (named.size >= limit) break
        }
        return (named + starts + contains).take(limit)
    }

    companion object {
        /** Lines of `group<TAB>emoji<TAB>tones<TAB>en words<TAB>th words`; [canDraw] hides emoji the font lacks. */
        fun parse(lines: Sequence<String>, canDraw: (String) -> Boolean): EmojiData = EmojiData(
            lines.mapNotNull { line ->
                val f = line.split('\t')
                if (f.size < 5) return@mapNotNull null
                val cat = f[0].toIntOrNull()?.let(EmojiCategory::ofGroup) ?: return@mapNotNull null
                if (!canDraw(f[1])) return@mapNotNull null
                Emoji(
                    char = f[1],
                    category = cat,
                    tones = if (f[2].isEmpty()) emptyList() else f[2].split(',').filter(canDraw).takeIf { it.size == 5 }.orEmpty(),
                    en = f[3].split('|').filter(String::isNotEmpty),
                    th = f[4].split('|').filter(String::isNotEmpty),
                )
            }.toList(),
        )

        /** Loads the bundled list; call off the main thread. */
        fun load(context: Context): EmojiData {
            val paint = Paint()
            return context.assets.open("emoji/emoji.tsv").bufferedReader().useLines { lines ->
                parse(lines) { paint.hasGlyph(it) }
            }
        }
    }
}

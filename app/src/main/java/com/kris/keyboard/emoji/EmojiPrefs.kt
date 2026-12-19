package com.kris.keyboard.emoji

import android.content.Context
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Recently used emoji and remembered skin tones, kept on the phone only. */
class EmojiPrefs(private val file: File?) {
    private val recent = ArrayDeque<String>()
    private val tones = HashMap<String, String>()

    init { load() }

    @Synchronized fun recents(): List<String> = recent.toList()

    @Synchronized fun used(emoji: String) {
        recent.remove(emoji)
        recent.addFirst(emoji)
        while (recent.size > MAX_RECENTS) recent.removeLast()
        save()
    }

    @Synchronized fun tone(base: String): String? = tones[base]

    @Synchronized fun allTones(): Map<String, String> = HashMap(tones)

    /** Remembers [toned] for [base]; picking the plain emoji forgets the tone. */
    @Synchronized fun setTone(base: String, toned: String) {
        if (toned == base) tones.remove(base) else tones[base] = toned
        save()
    }

    private fun load() {
        val f = file?.takeIf { it.exists() } ?: return
        runCatching {
            val j = JSONObject(f.readText())
            j.optJSONArray("recent")?.let { a -> for (i in 0 until a.length()) recent.addLast(a.getString(i)) }
            j.optJSONObject("tones")?.let { t -> t.keys().forEach { k -> tones[k] = t.getString(k) } }
        }.onFailure { recent.clear(); tones.clear() }
    }

    private fun save() {
        val f = file ?: return
        val text = JSONObject().put("recent", JSONArray(recent.toList())).put("tones", JSONObject(tones as Map<*, *>)).toString()
        runCatching {
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    companion object {
        const val MAX_RECENTS = 32
        @Volatile private var shared: EmojiPrefs? = null
        fun get(context: Context): EmojiPrefs = shared ?: synchronized(this) {
            shared ?: EmojiPrefs(File(context.applicationContext.filesDir, "emoji.json")).also { shared = it }
        }
    }
}

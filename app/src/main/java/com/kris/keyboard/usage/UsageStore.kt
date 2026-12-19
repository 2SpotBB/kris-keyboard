package com.kris.keyboard.usage

import android.content.Context
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import org.json.JSONObject

/** Tokens one Gemini call used; [audioMs] is the clip length for dictation. */
data class Usage(val input: Int, val output: Int, val audioMs: Long = 0)

/** Reads Gemini's usageMetadata; thinking tokens are billed as output. */
fun usageOf(reply: JSONObject): Usage? {
    val m = reply.optJSONObject("usageMetadata") ?: return null
    return Usage(
        m.optInt("promptTokenCount"),
        m.optInt("candidatesTokenCount") + m.optInt("thoughtsTokenCount"),
    )
}

data class MonthUsage(
    val clips: Int = 0, val audioMs: Long = 0, val dictIn: Long = 0, val dictOut: Long = 0,
    val fixes: Int = 0, val fixIn: Long = 0, val fixOut: Long = 0,
) {
    val tokens get() = dictIn + dictOut + fixIn + fixOut
    operator fun plus(o: MonthUsage) = MonthUsage(
        clips + o.clips, audioMs + o.audioMs, dictIn + o.dictIn, dictOut + o.dictOut,
        fixes + o.fixes, fixIn + o.fixIn, fixOut + o.fixOut,
    )
    fun toJson(): JSONObject = JSONObject().put("clips", clips).put("audioMs", audioMs).put("dictIn", dictIn)
        .put("dictOut", dictOut).put("fixes", fixes).put("fixIn", fixIn).put("fixOut", fixOut)

    companion object {
        fun of(j: JSONObject) = MonthUsage(
            j.optInt("clips"), j.optLong("audioMs"), j.optLong("dictIn"), j.optLong("dictOut"),
            j.optInt("fixes"), j.optLong("fixIn"), j.optLong("fixOut"),
        )
    }
}

/** US dollars per million tokens, and the baht rate used to show costs. */
data class Pricing(
    val dictIn: Double, val dictOut: Double, val fixIn: Double, val fixOut: Double, val thbPerUsd: Double,
) {
    fun dictationBaht(m: MonthUsage) = (m.dictIn * dictIn + m.dictOut * dictOut) / 1e6 * thbPerUsd
    fun fixBaht(m: MonthUsage) = (m.fixIn * fixIn + m.fixOut * fixOut) / 1e6 * thbPerUsd
    fun totalBaht(m: MonthUsage) = dictationBaht(m) + fixBaht(m)
    fun toJson(): JSONObject = JSONObject().put("dictIn", dictIn).put("dictOut", dictOut)
        .put("fixIn", fixIn).put("fixOut", fixOut).put("thbPerUsd", thbPerUsd)

    companion object {
        /** gemini-3.5-transcribe $2 / $12, gemini-3.5-flash-lite $0.30 / $2.50 (Dec 2026); 33.7 THB per USD. */
        val DEFAULT = Pricing(2.0, 12.0, 0.30, 2.50, 33.7)
        fun of(j: JSONObject) = Pricing(
            j.optDouble("dictIn", DEFAULT.dictIn), j.optDouble("dictOut", DEFAULT.dictOut),
            j.optDouble("fixIn", DEFAULT.fixIn), j.optDouble("fixOut", DEFAULT.fixOut),
            j.optDouble("thbPerUsd", DEFAULT.thbPerUsd),
        )
    }
}

/** Counts this keyboard's Gemini usage per month, kept on the phone only. */
class UsageStore(private val file: File?) {
    private val months = sortedMapOf<String, MonthUsage>()
    var pricing: Pricing = Pricing.DEFAULT
        @Synchronized get
        private set

    init { load() }

    @Synchronized fun recordDictation(u: Usage, day: LocalDate = LocalDate.now()) =
        add(day, MonthUsage(clips = 1, audioMs = u.audioMs, dictIn = u.input.toLong(), dictOut = u.output.toLong()))

    @Synchronized fun recordFix(u: Usage, day: LocalDate = LocalDate.now()) =
        add(day, MonthUsage(fixes = 1, fixIn = u.input.toLong(), fixOut = u.output.toLong()))

    @Synchronized fun month(day: LocalDate = LocalDate.now()): MonthUsage = months[key(YearMonth.from(day))] ?: MonthUsage()

    @Synchronized fun allTime(): MonthUsage = months.values.fold(MonthUsage(), MonthUsage::plus)

    /** The last [n] months ending with [day]'s month, oldest first, as "yyyy-MM" to usage. */
    @Synchronized fun lastMonths(n: Int, day: LocalDate = LocalDate.now()): List<Pair<String, MonthUsage>> {
        val end = YearMonth.from(day)
        return (n - 1 downTo 0).map { end.minusMonths(it.toLong()) }.map { key(it) to (months[key(it)] ?: MonthUsage()) }
    }

    @Synchronized fun setPricing(p: Pricing) { pricing = p; save() }

    @Synchronized fun reset() { months.clear(); save() }

    private fun add(day: LocalDate, delta: MonthUsage) {
        val k = key(YearMonth.from(day))
        months[k] = (months[k] ?: MonthUsage()) + delta
        save()
    }

    private fun key(m: YearMonth) = "%04d-%02d".format(m.year, m.monthValue)

    private fun load() {
        val f = file ?: return
        if (!f.exists()) return
        runCatching {
            val j = JSONObject(f.readText())
            j.optJSONObject("pricing")?.let { pricing = Pricing.of(it) }
            j.optJSONObject("months")?.let { m -> m.keys().forEach { k -> months[k] = MonthUsage.of(m.getJSONObject(k)) } }
        }
    }

    private fun save() {
        val f = file ?: return
        val m = JSONObject().also { j -> months.forEach { (k, v) -> j.put(k, v.toJson()) } }
        val text = JSONObject().put("pricing", pricing.toJson()).put("months", m).toString()
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    companion object {
        @Volatile private var shared: UsageStore? = null
        /** One store for the keyboard and Settings (same app process). */
        fun get(context: Context): UsageStore = shared ?: synchronized(this) {
            shared ?: UsageStore(File(context.applicationContext.filesDir, "usage.json")).also { shared = it }
        }
    }
}

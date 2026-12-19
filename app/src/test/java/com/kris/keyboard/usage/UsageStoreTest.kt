package com.kris.keyboard.usage

import java.io.File
import java.time.LocalDate
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsageStoreTest {
    private val dec = LocalDate.of(2026, 12, 19)
    private val nov = LocalDate.of(2026, 11, 3)
    private fun file() = File.createTempFile("usage", ".json").also { it.delete() }

    @Test fun addsUpPerMonth() {
        val s = UsageStore(file())
        s.recordDictation(Usage(100, 20, 3_000), dec)
        s.recordDictation(Usage(50, 10, 1_000), dec)
        s.recordFix(Usage(40, 5), dec)
        s.recordFix(Usage(1, 1), nov)
        val m = s.month(dec)
        assertEquals(2, m.clips); assertEquals(4_000L, m.audioMs)
        assertEquals(150L, m.dictIn); assertEquals(30L, m.dictOut)
        assertEquals(1, m.fixes); assertEquals(40L, m.fixIn); assertEquals(5L, m.fixOut)
        assertEquals(1, s.month(nov).fixes)
        assertEquals(2, s.allTime().fixes)
    }

    @Test fun costInBahtUsesPricesAndRate() {
        val m = MonthUsage(dictIn = 1_000_000, dictOut = 1_000_000, fixIn = 1_000_000, fixOut = 1_000_000)
        val p = Pricing(dictIn = 2.0, dictOut = 12.0, fixIn = 0.30, fixOut = 2.50, thbPerUsd = 33.7)
        assertEquals(14.0 * 33.7, p.dictationBaht(m), 1e-9)
        assertEquals(2.8 * 33.7, p.fixBaht(m), 1e-9)
        assertEquals(16.8 * 33.7, p.totalBaht(m), 1e-9)
    }

    @Test fun lastMonthsAreOldestFirstAndIncludeEmptyOnes() {
        val s = UsageStore(file())
        s.recordFix(Usage(10, 1), nov)
        val six = s.lastMonths(6, dec)
        assertEquals(listOf("2026-07", "2026-08", "2026-09", "2026-10", "2026-11", "2026-12"), six.map { it.first })
        assertEquals(1, six[4].second.fixes)
        assertEquals(0, six[5].second.fixes)
    }

    @Test fun survivesRestartAndPricesPersist() {
        val f = file()
        UsageStore(f).apply {
            recordDictation(Usage(7, 3, 500), dec)
            setPricing(Pricing.DEFAULT.copy(thbPerUsd = 35.0))
        }
        val again = UsageStore(f)
        assertEquals(7L, again.month(dec).dictIn)
        assertEquals(35.0, again.pricing.thbPerUsd, 0.0)
    }

    @Test fun resetClearsCountsButKeepsPrices() {
        val s = UsageStore(file())
        s.recordFix(Usage(10, 1), dec); s.setPricing(Pricing.DEFAULT.copy(fixIn = 9.0))
        s.reset()
        assertEquals(0, s.allTime().fixes)
        assertEquals(9.0, s.pricing.fixIn, 0.0)
    }

    @Test fun brokenFileStartsEmpty() {
        val f = file().apply { writeText("not json") }
        assertEquals(0, UsageStore(f).allTime().clips)
    }

    @Test fun readsUsageMetadataIncludingThinking() {
        val j = JSONObject("""{"usageMetadata":{"promptTokenCount":120,"candidatesTokenCount":30,"thoughtsTokenCount":5}}""")
        assertEquals(Usage(120, 35), usageOf(j))
        assertNull(usageOf(JSONObject("{}")))
    }

    @Test fun defaultsMatchPublishedPrices() {
        assertEquals(Pricing(2.0, 12.0, 0.30, 2.50, 33.7), Pricing.DEFAULT)
    }
}

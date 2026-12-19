package com.kris.keyboard.settings

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.kris.keyboard.usage.Usage
import com.kris.keyboard.usage.UsageStore
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UsageSectionTest {
    @get:Rule val rule = createComposeRule()
    private val today = LocalDate.of(2026, 12, 19)

    @Test fun formats() {
        assertEquals("฿0.42", formatBaht(0.4249))
        assertEquals("฿1,234.50", formatBaht(1234.5))
        assertEquals("41,300", formatTokens(41_300))
        assertEquals("45 s", formatAudio(45_000))
        assertEquals("18 min", formatAudio(18 * 60_000L + 20_000))
    }

    @Test fun showsThisMonthAndResetsAfterConfirm() {
        val store = UsageStore(File.createTempFile("usage", ".json").also { it.delete() })
        // 1M audio-in tokens at $2 and 33.7 THB/USD = ฿67.40
        store.recordDictation(Usage(1_000_000, 0, 60_000), today)
        rule.setContent { UsageCard(store, refresh = 0, today = today, onOpenStudio = {}) }
        rule.onNodeWithText("December 2026", substring = true).assertExists()
        rule.onNodeWithText("1 clip · 1 min", substring = true).assertExists()
        rule.onAllNodesWithText("฿67.40", substring = true).assertCountEquals(3)
        rule.onNodeWithText("Reset counts").performClick()
        rule.onNodeWithText("Reset").performClick()
        rule.waitForIdle()
        assertEquals(0, store.allTime().clips)
    }

    @Test fun editingRateChangesCost() {
        val store = UsageStore(File.createTempFile("usage", ".json").also { it.delete() })
        store.recordDictation(Usage(1_000_000, 0, 1_000), today)
        rule.setContent { UsageCard(store, refresh = 0, today = today, onOpenStudio = {}) }
        rule.onNodeWithText("Edit prices").performClick()
        rule.onNodeWithText("33.7").performTextReplacement("40")
        rule.waitForIdle()
        assertEquals(40.0, store.pricing.thbPerUsd, 0.0)
        rule.onAllNodesWithText("฿80.00", substring = true).assertCountEquals(3)
    }
}


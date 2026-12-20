package com.kris.keyboard.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.kris.keyboard.voice.VoiceChip
import com.kris.keyboard.voice.VoiceState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VoiceUiTest {
    @get:Rule val rule = createComposeRule()
    private val calls = mutableListOf<String>()

    private fun strip(
        showMic: Boolean = true, chip: VoiceChip? = null, notice: String? = null, tookMs: Long? = null,
        words: List<String> = emptyList(), showFix: Boolean = false,
    ) = rule.setContent {
        SuggestionStrip(
            chip = chip, notice = notice, showMic = showMic, colors = KeyboardColors.Dark, tookMs = tookMs,
            onMic = { calls += "mic" }, onUndo = { calls += "undo" }, onRetry = { calls += "retry" },
            onSettings = { calls += "settings" },
            words = words, onPick = { calls += "pick:$it" }, showFix = showFix, onFix = { calls += "fix" },
        )
    }

    private fun panel(state: VoiceState) = rule.setContent {
        VoicePanel(
            state = state, colors = KeyboardColors.Dark, height = 260.dp,
            onStop = { calls += "stop" }, onCancel = { calls += "cancel" }, onKeyboard = { calls += "keyboard" },
        )
    }

    @Test fun micButtonHiddenInPasswordField() {
        strip(showMic = false); rule.onAllNodesWithTag("mic").assertCountEquals(0)
    }

    @Test fun settingsButtonOpensSettings() {
        strip(); rule.onNodeWithTag("settings").performClick(); assertEquals(listOf("settings"), calls)
    }

    @Test fun suggestionTapCallsPick() {
        strip(words = listOf("meeting", "meet", "meetup")); rule.onNodeWithText("meet").performClick()
        assertEquals(listOf("pick:meet"), calls)
    }

    @Test fun bestSuggestionIsInTheMiddle() {
        strip(words = listOf("meeting", "meet", "meetup"))
        val order = rule.onAllNodesWithTag("suggestion").fetchSemanticsNodes()
            .map { it.config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].first() }
        assertEquals(listOf("meet", "meeting", "meetup"), order)
    }

    @Test fun fixChipShownOnlyWhenAllowed() {
        strip(showFix = false); rule.onAllNodesWithTag("chip:fix").assertCountEquals(0)
    }

    @Test fun fixChipCallsFix() {
        strip(showFix = true); rule.onNodeWithTag("chip:fix").performClick(); assertEquals(listOf("fix"), calls)
    }

    @Test fun fixCardButtons() {
        rule.setContent {
            FixCard(
                state = com.kris.keyboard.suggest.FixState.Ready("ขออนุญาติ", "ขออนุญาต", com.kris.keyboard.suggest.diff("ขออนุญาติ", "ขออนุญาต")),
                colors = KeyboardColors.Dark, onApply = { calls += "apply" }, onDismiss = { calls += "dismiss" },
            )
        }
        rule.onNodeWithText("Gemini แก้ให้ 1 จุด").assertExists()
        rule.onNodeWithText("ใช้ข้อความนี้").performClick(); rule.onNodeWithText("ยกเลิก").performClick()
        assertEquals(listOf("apply", "dismiss"), calls)
    }

    @Test fun translationCardHeader() {
        rule.setContent {
            FixCard(
                state = com.kris.keyboard.suggest.FixState.Ready("ขอบคุณ", "Thank you",
                    com.kris.keyboard.suggest.diff("ขอบคุณ", "Thank you"), com.kris.keyboard.suggest.FixMode.TO_ENGLISH),
                colors = KeyboardColors.Dark, onApply = {}, onDismiss = {},
            )
        }
        rule.onNodeWithText("แปลเป็นภาษาอังกฤษ").assertExists()
        rule.onNodeWithText("Thank you").assertExists()
    }

    @Test fun actionRowOffersSpellingAndTranslate() {
        rule.setContent {
            FixActions(
                translate = com.kris.keyboard.suggest.FixMode.TO_ENGLISH, colors = KeyboardColors.Dark,
                onPick = { calls += it.name }, onClose = { calls += "close" },
            )
        }
        rule.onNodeWithText("แปล → EN").assertExists()
        rule.onNodeWithTag("fix:spelling").performClick()
        rule.onNodeWithTag("fix:translate").performClick()
        rule.onNodeWithTag("fix:close").performClick()
        assertEquals(listOf("SPELLING", "TO_ENGLISH", "close"), calls)
    }

    @Test fun tapMicCallsStart() {
        strip(); rule.onNodeWithTag("mic").performClick(); assertEquals(listOf("mic"), calls)
    }

    @Test fun undoChipCallsUndo() {
        strip(chip = VoiceChip.UNDO); rule.onNodeWithTag("chip:undo").performClick(); assertEquals(listOf("undo"), calls)
    }

    @Test fun undoChipShowsTranscriptionTime() {
        strip(chip = VoiceChip.UNDO, tookMs = 2_340); rule.onNodeWithText("Undo · 2.3 s").assertExists()
    }

    @Test fun retryChipCallsRetry() {
        strip(chip = VoiceChip.RETRY); rule.onNodeWithTag("chip:retry").performClick(); assertEquals(listOf("retry"), calls)
    }

    @Test fun noticeIsShown() {
        strip(notice = "Add your Gemini key in Settings"); rule.onNodeWithText("Add your Gemini key in Settings").assertExists()
    }

    @Test fun recordingShowsPanelWithStopAndCancel() {
        panel(VoiceState.Recording(3000, 7_000))
        rule.onNodeWithTag("voice:stop").assertExists(); rule.onNodeWithTag("voice:cancel").assertExists()
        rule.onNodeWithText("0:07 / 2:00").assertExists()
    }

    @Test fun stopButtonCallsStop() {
        panel(VoiceState.Recording(3000, 1_000)); rule.onNodeWithTag("voice:stop").performClick()
        assertEquals(listOf("stop"), calls)
    }

    @Test fun transcribingShowsMessage() {
        panel(VoiceState.Transcribing); rule.onNodeWithText("Transcribing…").assertExists()
    }

    @Test fun pauseHintFollowsTheAutoStopSetting() {
        rule.setContent { VoicePanel(com.kris.keyboard.voice.VoiceState.Recording(0, 1000), KeyboardColors.Dark, 300.dp, {}, {}, {}, autoStopMs = 1500) }
        rule.onNodeWithText("Tap stop, or pause for 1.5 seconds.").assertExists()
    }

    @Test fun liveTextShowsHeardWords() {
        rule.setContent {
            VoicePanel(com.kris.keyboard.voice.VoiceState.Recording(0, 1000), KeyboardColors.Dark, 300.dp, {}, {}, {},
                live = com.kris.keyboard.voice.LiveText("ประชุมพรุ่งนี้", " บ่ายสอง"))
        }
        rule.onNodeWithTag("voice:live").assertExists()
        rule.onNodeWithText("ประชุมพรุ่งนี้ บ่ายสอง").assertExists()
    }

    @Test fun liveFinishingSaysSo() {
        rule.setContent {
            VoicePanel(com.kris.keyboard.voice.VoiceState.Transcribing, KeyboardColors.Dark, 300.dp, {}, {}, {},
                live = com.kris.keyboard.voice.LiveText("ok", ""))
        }
        rule.onNodeWithText("Finishing…").assertExists()
    }

    @Test fun wholeSecondsReadNaturally() = assertEquals("2 seconds", pauseText(2000))
}

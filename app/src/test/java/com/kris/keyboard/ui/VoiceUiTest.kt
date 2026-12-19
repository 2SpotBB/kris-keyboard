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

    private fun strip(showMic: Boolean = true, chip: VoiceChip? = null, notice: String? = null, tookMs: Long? = null) = rule.setContent {
        SuggestionStrip(
            chip = chip, notice = notice, showMic = showMic, colors = KeyboardColors.Dark, tookMs = tookMs,
            onMic = { calls += "mic" }, onUndo = { calls += "undo" }, onRetry = { calls += "retry" },
            onSettings = { calls += "settings" },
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
}

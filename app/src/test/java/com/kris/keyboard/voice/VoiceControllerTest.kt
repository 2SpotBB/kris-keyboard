package com.kris.keyboard.voice

import com.kris.keyboard.ime.FakeTextOutput
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeRecorder : Recorder {
    var pcm = ShortArray(16_000)          // 1 s
    var peak = 3000
    var started = 0
    var cancelled = 0
    var onAutoStop: (() -> Unit)? = null
    override val peakLevel get() = peak
    override fun start(onLevel: (Int) -> Unit, onAutoStop: () -> Unit): Boolean {
        started++; this.onAutoStop = onAutoStop; onLevel(3000); return true
    }
    override fun stop() = pcm
    override fun cancel() { cancelled++ }
    var heldListener: ((ShortArray, Int) -> Unit)? = null
    override fun setPcmListener(listener: ((ShortArray, Int) -> Unit)?) { heldListener = listener }
}

private class FakeLiveSession(var result: String?) : LiveSession {
    val chunks = mutableListOf<Int>()
    var cancelled = false
    var finished = false
    override fun send(pcm: ShortArray, n: Int) { chunks += n }
    override suspend fun finish(timeoutMs: Long): String? { finished = true; return result }
    override fun cancel() { cancelled = true }
}

private class MemClips : ClipStore {
    var clip: ByteArray? = null
    override fun save(wav: ByteArray) { clip = wav }
    override fun load() = clip
    override fun clear() { clip = null }
}

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceControllerTest {
    private val scope = TestScope()
    private val out = FakeTextOutput()
    private val rec = FakeRecorder()
    private val clips = MemClips()
    private val results = ArrayDeque<TranscribeResult>()
    private val sent = mutableListOf<ByteArray>()
    var throwOnTranscribe = false
    var delayMs = 0L
    private val vc = VoiceController(
        scope, out, rec,
        transcribe = { sent += it; if (delayMs > 0) kotlinx.coroutines.delay(delayMs); if (throwOnTranscribe) error("boom"); results.removeFirst() },
        clips = clips, now = { scope.testScheduler.currentTime },
    )

    private fun dictate(result: TranscribeResult) {
        results += result; vc.start(); vc.stop(); scope.runCurrent()
    }

    @Test fun stopTranscribesAndInsertsText() {
        results += TranscribeResult.Text("ประชุมพรุ่งนี้")
        vc.start(); assertTrue(vc.state.value is VoiceState.Recording)
        vc.stop(); scope.runCurrent()
        assertEquals("ประชุมพรุ่งนี้", out.toString())
        assertEquals(VoiceState.Idle, vc.state.value); assertEquals(VoiceChip.UNDO, vc.chip.value)
        assertNull(clips.clip)
    }

    @Test fun transcriptionTimeIsReported() {
        delayMs = 2_300; results += TranscribeResult.Text("hi")
        vc.start(); vc.stop(); scope.advanceTimeBy(2_301)
        assertEquals(2_300L, vc.lastTranscribeMs.value)
    }

    @Test fun thaiAfterThaiHasNoSpace() = assertEquals("ครับ", Spacing.withLeadingSpace("ประชุม", "ครับ"))
    @Test fun englishAfterThaiGetsSpace() = assertEquals(" Zoom", Spacing.withLeadingSpace("ประชุม", "Zoom"))
    @Test fun noSpaceAfterWhitespace() = assertEquals("hi", Spacing.withLeadingSpace("ok ", "hi"))
    @Test fun noSpaceAtStart() = assertEquals("hi", Spacing.withLeadingSpace("", "hi"))

    @Test fun undoRemovesInsertedText() {
        out.commit("Hello"); dictate(TranscribeResult.Text("world."))
        assertEquals("Hello world.", out.toString())
        vc.undo(); assertEquals("Hello", out.toString()); assertNull(vc.chip.value)
    }

    @Test fun undoIgnoredIfTextChanged() {
        dictate(TranscribeResult.Text("hello")); out.commit("!")
        vc.undo(); assertEquals("hello!", out.toString())
    }

    @Test fun undoChipExpiresAfterFiveSeconds() {
        results += TranscribeResult.Text("hi"); vc.start(); vc.stop(); scope.runCurrent()
        assertEquals(VoiceChip.UNDO, vc.chip.value)
        scope.advanceTimeBy(5_001); assertNull(vc.chip.value)
    }

    @Test fun networkFailureKeepsClipAndOffersRetry() {
        dictate(TranscribeResult.Failed("Couldn't reach Gemini"))
        assertTrue((vc.state.value as VoiceState.Error).canRetry)
        assertEquals(VoiceChip.RETRY, vc.chip.value); assertTrue(clips.clip != null)
        assertEquals("", out.toString())
    }

    @Test fun retrySendsSameClipOnce() {
        dictate(TranscribeResult.Failed("x"))
        results += TranscribeResult.Text("ok"); vc.retry(); scope.advanceUntilIdle()
        assertEquals(2, sent.size); assertArrayEquals(sent[0], sent[1])
        assertEquals("ok", out.toString())
        vc.retry(); scope.advanceUntilIdle()
        assertEquals(2, sent.size)
    }

    @Test fun dismissMessageKeepsRetryChip() {
        dictate(TranscribeResult.Failed("x")); vc.dismissMessage()
        assertEquals(VoiceState.Idle, vc.state.value); assertEquals(VoiceChip.RETRY, vc.chip.value)
    }

    @Test fun badKeyShowsSettingsMessageNoRetry() {
        dictate(TranscribeResult.BadKey)
        val e = vc.state.value as VoiceState.Error
        assertEquals("Check your Gemini key in Settings", e.message); assertEquals(false, e.canRetry)
        assertNull(vc.chip.value)
    }

    @Test fun emptyResultShowsTryAgain() {
        dictate(TranscribeResult.Empty)
        assertEquals("Couldn't hear anything — try again", (vc.state.value as VoiceState.Error).message)
    }

    @Test fun cancelDeletesClipAndInsertsNothing() {
        results += TranscribeResult.Text("late")
        vc.start(); vc.cancel(); scope.advanceUntilIdle()
        assertEquals(1, rec.cancelled); assertEquals(VoiceState.Idle, vc.state.value)
        assertEquals("", out.toString()); assertTrue(sent.isEmpty()); assertNull(clips.clip)
    }

    @Test fun cancelWhileTranscribingInsertsNothing() {
        results += TranscribeResult.Text("late")
        vc.start(); vc.stop(); vc.cancel(); scope.advanceUntilIdle()
        assertEquals("", out.toString()); assertEquals(VoiceState.Idle, vc.state.value)
    }

    @Test fun shortClipIsDiscarded() {
        rec.pcm = ShortArray(4_000); vc.start(); vc.stop(); scope.advanceUntilIdle()
        assertTrue(sent.isEmpty()); assertTrue(vc.state.value is VoiceState.Error)
    }

    @Test fun deadMicClipIsDiscarded() {
        rec.peak = 0; vc.start(); vc.stop(); scope.advanceUntilIdle()
        assertTrue(sent.isEmpty())
        assertEquals("No sound from the microphone — is another app using it?", (vc.state.value as VoiceState.Error).message)
    }

    @Test fun quietSpeechIsStillSent() {
        rec.peak = 200; results += TranscribeResult.Text("เบาๆ")
        vc.start(); vc.stop(); scope.runCurrent()
        assertEquals(1, sent.size); assertEquals("เบาๆ", out.toString())
    }

    @Test fun unexpectedErrorShowsRetryInsteadOfCrashing() {
        throwOnTranscribe = true; vc.start(); vc.stop(); scope.advanceUntilIdle()
        assertTrue((vc.state.value as VoiceState.Error).canRetry); assertEquals(VoiceChip.RETRY, vc.chip.value)
    }

    @Test fun autoStopTranscribes() {
        results += TranscribeResult.Text("auto"); vc.start(); rec.onAutoStop!!.invoke(); scope.advanceUntilIdle()
        assertEquals("auto", out.toString())
    }

    @Test fun cursorMovedTextGoesAtCurrentCursor() {
        out.commit("ab")
        results += TranscribeResult.Text("X")
        vc.start(); vc.stop()
        out.selStart = 1; out.selEnd = 1
        scope.advanceUntilIdle()
        assertEquals("a Xb", out.toString())
    }

    // --- 0.7.0 live dictation ---
    private val session = FakeLiveSession("สวัสดีครับ")
    private var liveTexts: ((LiveText) -> Unit)? = null
    private val liveVc = VoiceController(
        scope, out, rec,
        transcribe = { sent += it; results.removeFirst() },
        clips = clips, now = { scope.testScheduler.currentTime },
        live = { cb -> liveTexts = cb; session },
    )

    @Test fun liveTextIsShownAndInsertedOnStop() {
        liveVc.start()
        rec.heldListener!!(ShortArray(1600), 1600)
        assertEquals(listOf(1600), session.chunks)
        liveTexts!!(LiveText("สวัสดี", "ครับ"))
        assertEquals(LiveText("สวัสดี", "ครับ"), liveVc.liveText.value)
        liveVc.stop(); scope.runCurrent()
        assertEquals("สวัสดีครับ", out.toString())
        assertTrue(sent.isEmpty())
        assertEquals(VoiceChip.UNDO, liveVc.chip.value)
        assertNull(liveVc.liveText.value)
    }

    @Test fun liveFailureFallsBackToTheRecording() {
        session.result = null
        results += TranscribeResult.Text("ประชุม")
        liveVc.start(); liveVc.stop(); scope.runCurrent()
        assertTrue(session.finished)
        assertEquals(1, sent.size)
        assertEquals("ประชุม", out.toString())
    }

    @Test fun cancelClosesTheLiveSession() {
        liveVc.start(); liveVc.cancel()
        assertTrue(session.cancelled); assertNull(rec.heldListener)
    }

    @Test fun tooShortClipClosesTheLiveSession() {
        rec.pcm = ShortArray(100)
        liveVc.start(); liveVc.stop(); scope.runCurrent()
        assertTrue(session.cancelled); assertEquals("", out.toString())
    }

    @Test fun noLiveSessionMeansNormalDictation() {
        val vc2 = VoiceController(scope, out, rec, transcribe = { sent += it; results.removeFirst() },
            clips = clips, now = { 0L }, live = { null })
        results += TranscribeResult.Text("hi"); vc2.start(); vc2.stop(); scope.runCurrent()
        assertEquals("hi", out.toString())
    }
}

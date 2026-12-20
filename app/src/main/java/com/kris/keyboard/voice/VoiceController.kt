package com.kris.keyboard.voice

import com.kris.keyboard.ime.TextOutput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed interface VoiceState {
    data object Idle : VoiceState
    data class Recording(val level: Int, val elapsedMs: Long) : VoiceState
    data object Transcribing : VoiceState
    data class Error(val message: String, val canRetry: Boolean) : VoiceState
}

enum class VoiceChip { UNDO, RETRY }

object Spacing {
    private fun isThai(c: Char) = c in '\u0E00'..'\u0E7F'

    /** Adds a space before [text] unless it follows whitespace, the field start, or Thai joins Thai. */
    fun withLeadingSpace(before: String, text: String): String {
        if (before.isEmpty() || text.isEmpty() || before.last().isWhitespace()) return text
        if (isThai(before.last()) && isThai(text.first())) return text
        return " $text"
    }
}

class VoiceController(
    private val scope: CoroutineScope,
    private val out: TextOutput,
    private val recorder: Recorder,
    private val transcribe: suspend (ByteArray) -> TranscribeResult,
    private val clips: ClipStore,
    private val now: () -> Long,
    /** Opens a live dictation session, or null for plain recording (live off, no key, offline). */
    private val live: ((onText: (LiveText) -> Unit) -> LiveSession?)? = null,
) {
    private val _liveText = MutableStateFlow<LiveText?>(null)
    /** Words heard so far while dictating live; null when not live. */
    val liveText: StateFlow<LiveText?> = _liveText
    private var session: LiveSession? = null

    private fun closeLive() {
        recorder.setPcmListener(null)
        session?.cancel()
        session = null
        _liveText.value = null
    }

    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    val state: StateFlow<VoiceState> = _state
    private val _chip = MutableStateFlow<VoiceChip?>(null)
    val chip: StateFlow<VoiceChip?> = _chip

    private val _lastTranscribeMs = MutableStateFlow<Long?>(null)
    /** How long the last clip took from Stop to text, for the Undo chip. */
    val lastTranscribeMs: StateFlow<Long?> = _lastTranscribeMs

    private var startedAt = 0L
    private var job: Job? = null
    private var lastInserted: String? = null

    fun start() {
        if (_state.value is VoiceState.Recording || _state.value is VoiceState.Transcribing) return
        _chip.value = null
        lastInserted = null
        clips.clear()
        startedAt = now()
        _state.value = VoiceState.Recording(0, 0)
        closeLive()
        session = live?.invoke { t -> if (session != null) _liveText.value = t }?.also { s ->
            _liveText.value = LiveText("", "")
            recorder.setPcmListener { pcm, n -> s.send(pcm, n) }
        }
        val ok = recorder.start(
            onLevel = { level ->
                if (_state.value is VoiceState.Recording) _state.value = VoiceState.Recording(level, now() - startedAt)
            },
            onAutoStop = { scope.launch { stop() } },
        )
        if (!ok) { closeLive(); _state.value = VoiceState.Error("Microphone unavailable", canRetry = false) }
    }

    fun stop() {
        if (_state.value !is VoiceState.Recording) return
        val pcm = recorder.stop()
        recorder.setPcmListener(null)
        if (pcm.size < MIN_SAMPLES) {
            closeLive()
            _state.value = VoiceState.Error(NOTHING_HEARD, canRetry = false)
            return
        }
        if (recorder.peakLevel < DEAD_MIC_LEVEL) {
            closeLive()
            _state.value = VoiceState.Error(DEAD_MIC, canRetry = false)
            return
        }
        val wav = WavEncoder.encode(pcm)
        clips.save(wav)
        val s = session
        if (s == null) { send(wav); return }
        // Live: take the streamed text; if the session failed or heard nothing, transcribe the recording instead.
        _state.value = VoiceState.Transcribing
        val sentAt = now()
        job = scope.launch {
            val text = try { s.finish(LIVE_FINISH_MS) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            session = null
            _liveText.value = null
            if (text.isNullOrBlank()) send(wav) else insert(text, sentAt)
        }
    }

    fun retry() {
        val wav = clips.load() ?: return
        if (_state.value is VoiceState.Recording || _state.value is VoiceState.Transcribing) return
        _chip.value = null
        send(wav)
    }

    fun cancel() {
        if (_state.value is VoiceState.Recording) recorder.cancel()
        closeLive()
        job?.cancel()
        job = null
        clips.clear()
        _state.value = VoiceState.Idle
        if (_chip.value == VoiceChip.RETRY) _chip.value = null
    }

    /** Clears an error message from the strip; a Retry chip stays. */
    fun dismissMessage() {
        if (_state.value is VoiceState.Error) _state.value = VoiceState.Idle
    }

    fun undo() {
        val inserted = lastInserted
        if (_chip.value == VoiceChip.UNDO && inserted != null &&
            out.textBeforeCursor(inserted.length) == inserted
        ) {
            out.deleteChars(inserted.length)
        }
        lastInserted = null
        _chip.value = null
    }

    private fun send(wav: ByteArray) {
        _state.value = VoiceState.Transcribing
        val sentAt = now()
        job = scope.launch {
            val r = try {
                transcribe(wav)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                TranscribeResult.Failed("Couldn't reach Gemini")
            }
            when (r) {
                is TranscribeResult.Text -> insert(r.text, sentAt)
                TranscribeResult.Empty -> fail(NOTHING_HEARD, retry = true)
                TranscribeResult.BadKey -> {
                    clips.clear()
                    fail("Check your Gemini key in Settings", retry = false)
                }
                is TranscribeResult.Failed -> fail(r.message, retry = true)
            }
        }
    }

    private suspend fun insert(raw: String, sentAt: Long) {
        val text = Spacing.withLeadingSpace(out.textBeforeCursor(1), raw)
        out.commit(text)
        lastInserted = text
        _lastTranscribeMs.value = now() - sentAt
        clips.clear()
        _state.value = VoiceState.Idle
        _chip.value = VoiceChip.UNDO
        delay(UNDO_MS)
        if (_chip.value == VoiceChip.UNDO && lastInserted === text) _chip.value = null
    }

    private fun fail(message: String, retry: Boolean) {
        _state.value = VoiceState.Error(message, retry)
        _chip.value = if (retry) VoiceChip.RETRY else null
    }

    private companion object {
        const val MIN_SAMPLES = 8_000 // 0.5 s at 16 kHz
        /** Below this the mic delivered (almost) pure silence; quieter speech still goes to Gemini. */
        const val DEAD_MIC_LEVEL = 30
        const val DEAD_MIC = "No sound from the microphone — is another app using it?"
        const val UNDO_MS = 5_000L
        /** How long Stop waits for the live session's last words. */
        const val LIVE_FINISH_MS = 3_000L
        const val NOTHING_HEARD = "Couldn't hear anything — try again"
    }
}

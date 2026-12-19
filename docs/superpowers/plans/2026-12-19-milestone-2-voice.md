# Kris Keyboard — Milestone 2 (Voice) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Tap the mic, speak mixed Thai and English, and get clean punctuated text at the cursor from Gemini 3.5 Transcribe, with Undo and Retry.

**Architecture:** Pure-Kotlin pieces (`WavEncoder`, `SilenceDetector`, `GeminiClient`, `VoiceController`) hold the logic and are unit-tested, Gemini via MockWebServer. A thin `MicRecorder` wraps `AudioRecord`. The Compose strip gets a mic key and chips; a `VoicePanel` replaces the keys while listening, as in the approved *Voice dictation* artboard.

**Tech Stack:** as milestone 1, plus OkHttp 4.12.0, okhttp-mockwebserver 4.12.0 (tests), org.json (Android built-in; `org.json:json:20240303` for JVM tests).

**Spec:** Kris Keyboard design document (https://claude.ai/artifact/UEZgZZXhrWqrwtsvn2BCXt), sections *User experience → Voice flow* and *Architecture and voice pipeline*. Reference UI: *Voice dictation* artboard.

## Global Constraints

- Endpoint: `POST https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent`, header `x-goog-api-key`. Model from Settings, default `gemini-3.5-transcribe`.
- Body: `contents[0].parts[0]` = audio; `generationConfig.audioTranscriptionConfig` = `{"mode": "SMART"|"VERBATIM", "customVocabulary": [...]}`; `languageCodes` is omitted (auto-detect handles Thai–English switching). SMART when "Clean up speech" is on.
- Audio: 16 kHz, mono, 16-bit PCM, sent as WAV (`audio/wav`).
- Inline audio first (`inlineData`, base64). If Gemini answers 400, upload the clip with the Files API (resumable, two calls) and send `fileData`; remember for the session that inline failed.
- Timeouts: connect 10 s, whole call 30 s. One automatic retry on network error or 5xx; then the Retry chip. 401/403 → "Check your Gemini key in Settings" (no retry).
- Recording stops on Stop, after 3 s of silence once speech was heard, or at 2:00.
- The clip is kept in the app cache until its text is inserted; cancelling deletes it.
- Undo chip shows 5 s after insertion; Retry chip stays until used or a new dictation starts.
- Spacing on insert: add one space before the text when the character before the cursor is not whitespace and either it or the text's first character is not Thai. Thai after Thai joins with no space.
- No mic key in PASSWORD and PIN fields. No network call happens unless Kris taps the mic.
- Without mic permission, the mic opens Settings, which asks for it. Without an API key, the strip shows "Add your Gemini key in Settings".

## Review Focus

1. **Network drops mid-transcription.** Clip is kept, Retry chip shows, Retry sends the same clip; nothing is typed twice. Tested in Task 3.
2. **Keyboard hidden while recording** (Kris switches apps). Recording stops and is discarded; the mic is released. Tested in Task 3.
3. **Kris taps elsewhere before text arrives.** Text goes in at the current cursor; Undo removes it only if the text before the cursor still ends with it. Tested in Task 3.
4. **Empty or silent clip.** No request when no speech was heard; a clip shorter than 0.5 s is discarded. Tested in Task 3.
5. **Gemini returns no text or an error body.** No crash, shows "Couldn't hear anything — try again", clip kept. Tested in Task 2.

---

### Task 1: WAV encoding and silence detection

**Files:** Create `voice/WavEncoder.kt`, `voice/SilenceDetector.kt`; Test `voice/WavEncoderTest.kt`, `voice/SilenceDetectorTest.kt`

**Interfaces — Produces:**
- `object WavEncoder { fun encode(pcm: ShortArray, sampleRate: Int = 16_000): ByteArray }` — 44-byte RIFF header, little-endian.
- `class SilenceDetector(threshold: Int = 1200, silenceMs: Long = 3_000) { fun onChunk(rms: Int, atMs: Long): Boolean /* true = stop now */; val heardSpeech: Boolean }`
- `fun rms(chunk: ShortArray, length: Int): Int`

- [ ] Tests: `headerIsRiffWave` (bytes 0–3 `RIFF`, 8–11 `WAVE`, sample rate at 24 = 16000, data size at 40 = 2×samples); `totalLengthIs44PlusData`; `noStopBeforeSpeech` (silence for 10 s → never true); `stopsAfterThreeSecondsOfSilenceFollowingSpeech`; `speechResetsSilenceTimer`.
- [ ] Run → FAIL; implement; run → PASS; commit `add WAV encoder and silence detector`.

### Task 2: Gemini client

**Files:** Create `voice/GeminiClient.kt`; Test `voice/GeminiClientTest.kt` (MockWebServer)

**Interfaces — Produces:**
- `sealed interface TranscribeResult { data class Text(val text: String); data object Empty; data object BadKey; data class Failed(val message: String) }`
- `class GeminiClient(http: OkHttpClient, baseUrl: String = "https://generativelanguage.googleapis.com/") { suspend fun transcribe(wav: ByteArray, apiKey: String, model: String, smart: Boolean, vocabulary: List<String>): TranscribeResult }`
- Text = all `candidates[0].content.parts[*].text` joined and trimmed.

- [ ] Tests: `sendsInlineWavWithSmartModeAndVocabulary` (request path `/v1beta/models/gemini-3.5-transcribe:generateContent`, header key, JSON fields per Global Constraints, no `languageCodes`); `verbatimWhenCleanUpOff`; `parsesTextFromParts`; `emptyCandidatesIsEmpty`; `unauthorizedIsBadKey` (401 and 403); `retriesOnceOn503ThenSucceeds`; `twoFailuresIsFailed`; `badRequestFallsBackToFilesApi` (400 → start upload, receives `x-goog-upload-url`, upload, then `fileData` request; second call goes straight to Files API); `malformedJsonIsFailed`.
- [ ] Run → FAIL; implement; run → PASS; commit `add Gemini transcription client`.

### Task 3: Voice controller

**Files:** Create `voice/VoiceController.kt`, `voice/Recorder.kt` (interface); Test `voice/VoiceControllerTest.kt` (fake recorder, fake transcriber, `FakeTextOutput`, `StandardTestDispatcher`)

**Interfaces — Consumes:** `TextOutput`, `TranscribeResult`. **Produces:**
- `interface Recorder { fun start(onLevel: (Int) -> Unit, onAutoStop: () -> Unit): Boolean; fun stop(): ShortArray; fun cancel() }`
- `sealed interface VoiceState { Idle; Recording(level: Int, elapsedMs: Long); Transcribing; Error(message: String, canRetry: Boolean) }` plus `val chip: StateFlow<VoiceChip?>` where `enum class VoiceChip { UNDO, RETRY }`
- `class VoiceController(scope: CoroutineScope, out: TextOutput, recorder: Recorder, transcribe: suspend (ByteArray) -> TranscribeResult, clipStore: ClipStore, now: () -> Long)` with `start()`, `stop()`, `cancel()`, `retry()`, `undo()`, `val state: StateFlow<VoiceState>`
- `interface ClipStore { fun save(wav: ByteArray); fun load(): ByteArray?; fun clear() }`
- `object Spacing { fun withLeadingSpace(before: String, text: String): String }`

- [ ] Tests: `stopTranscribesAndInsertsText`; `thaiAfterThaiHasNoSpace`, `englishAfterThaiGetsSpace`, `noSpaceAfterWhitespace`; `undoRemovesInsertedText` and `undoIgnoredIfTextChanged`; `undoChipExpiresAfterFiveSeconds`; `networkFailureKeepsClipAndOffersRetry`; `retrySendsSameClipOnce`; `badKeyShowsSettingsMessageNoRetry`; `emptyResultShowsTryAgain`; `cancelDeletesClipAndInsertsNothing`; `shortClipIsDiscarded` (< 0.5 s → no transcribe call); `silentClipIsDiscarded` (recorder reports no speech); `cursorMovedTextGoesAtCurrentCursor`.
- [ ] Run → FAIL; implement; run → PASS; commit `add voice controller`.

### Task 4: Mic recorder and clip store (Android)

**Files:** Create `voice/MicRecorder.kt` (AudioRecord, `VOICE_RECOGNITION` source, 16 kHz mono PCM16, reads 100 ms chunks on a background thread, feeds `rms` to `SilenceDetector`, auto-stops at 120 s), `voice/FileClipStore.kt` (`cacheDir/clip.wav`); Test `voice/FileClipStoreTest.kt` (Robolectric).

- [ ] Tests: `saveLoadClear`; `loadWithNoClipIsNull`.
- [ ] Run → FAIL; implement; run → PASS; `assembleRelease` succeeds; commit `add mic recorder and clip store`.

### Task 5: Voice UI and wiring

**Files:** Create `ui/VoicePanel.kt`, `ui/SuggestionStrip.kt`; Modify `ui/KeyboardView.kt` (strip slot shows `SuggestionStrip`; when voice state is not Idle the key rows are replaced by `VoicePanel` of the same height), `ime/KrisImeService.kt` (builds `VoiceController` with `GeminiClient`, `SecureKeyStore`, `Prefs`; mic without permission opens `SettingsActivity` with `FLAG_ACTIVITY_NEW_TASK`; `onFinishInputView` calls `voice.cancel()` when recording); Test `ui/VoiceUiTest.kt`.

UI per the *Voice dictation* artboard: red dot + "Listening · Thai + English", timer `0:07 / 2:00`, 32-bar level waveform, Cancel (✕), Stop (large accent circle), back-to-keyboard; while transcribing the waveform is replaced by "Transcribing…". Strip: mic button (44 dp circle) at the right; Undo / Retry chips at the left; error text in the strip in the hint colour.

- [ ] Tests: `micButtonHiddenInPasswordField`; `tapMicCallsStart`; `recordingShowsPanelWithStopAndCancel`; `stopButtonCallsStop`; `undoChipCallsUndo`; `retryChipCallsRetry`.
- [ ] Run → FAIL; implement; run → PASS; full suite + `assembleRelease`; versionCode 3, versionName 0.2.0; commit `add voice panel, strip and service wiring`.

### Task 6: Review and deliver

- [ ] Whole-branch review by a fresh reviewer; fix Critical/Important with tests.
- [ ] Send `Kris Keyboard M2.apk`. Kris checks: mic asks for permission once; Thai, English and mixed sentences come out right with punctuation; "umm" removed; Stop and 3 s pause both work; Undo; airplane mode → Retry works after reconnecting; switching apps while listening stops it; no mic in a password field.

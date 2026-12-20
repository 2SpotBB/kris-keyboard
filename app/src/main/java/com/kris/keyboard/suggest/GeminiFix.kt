package com.kris.keyboard.suggest

import com.kris.keyboard.ime.TextOutput
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

sealed interface FixResult {
    data class Fixed(val text: String) : FixResult
    data object Unchanged : FixResult
    data object BadKey : FixResult
    data class Failed(val message: String) : FixResult
}

/** What ✨ does to the line: fix spelling, or translate it between Thai and English. */
enum class FixMode {
    SPELLING, TO_ENGLISH, TO_THAI;

    companion object {
        private fun isThai(c: Char) = c in '\u0E00'..'\u0E7F'
        /** Mostly-Thai text goes to English; anything else goes to Thai. */
        fun translateFor(text: String): FixMode {
            val thai = text.count(::isThai)
            val latin = text.count { it in 'a'..'z' || it in 'A'..'Z' }
            return if (thai >= latin && thai > 0) TO_ENGLISH else TO_THAI
        }
    }
}

/** Asks a Gemini text model to fix spelling, or to translate between Thai and English. */
class GeminiFixClient(private val http: OkHttpClient, baseUrl: String = "https://generativelanguage.googleapis.com/") {
    private val base = baseUrl.trimEnd('/') + "/"
    /** Called with the tokens each successful ✨ แก้ request used. */
    @Volatile var onUsage: ((com.kris.keyboard.usage.Usage) -> Unit)? = null

    suspend fun fix(text: String, apiKey: String, model: String, mode: FixMode = FixMode.SPELLING): FixResult {
        val prompt = when (mode) {
            FixMode.SPELLING -> PROMPT
            FixMode.TO_ENGLISH -> TO_ENGLISH
            FixMode.TO_THAI -> TO_THAI
        }
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", text)))))
            .put("generationConfig", JSONObject().put("temperature", 0))
        val req = Request.Builder()
            .url("${base}v1beta/models/$model:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        return try {
            send(req).use { r ->
                val raw = r.body?.string().orEmpty()
                when {
                    r.code == 401 || r.code == 403 || raw.contains("API_KEY_INVALID") -> FixResult.BadKey
                    !r.isSuccessful -> FixResult.Failed("Gemini error ${r.code}")
                    else -> {
                        val reply = JSONObject(raw)
                        com.kris.keyboard.usage.usageOf(reply)?.let { u -> runCatching { onUsage?.invoke(u) } }
                        val parts = reply.optJSONArray("candidates")?.optJSONObject(0)
                            ?.optJSONObject("content")?.optJSONArray("parts")
                        val fixed = buildString { for (i in 0 until (parts?.length() ?: 0)) append(parts!!.getJSONObject(i).optString("text")) }.trim()
                        when {
                            fixed.isEmpty() -> FixResult.Failed("No answer from Gemini")
                            fixed == text.trim() -> FixResult.Unchanged
                            else -> FixResult.Fixed(fixed)
                        }
                    }
                }
            }
        } catch (e: IOException) {
            FixResult.Failed("Couldn't reach Gemini")
        } catch (e: org.json.JSONException) {
            FixResult.Failed("Unexpected reply from Gemini")
        }
    }

    private suspend fun send(req: Request): Response = suspendCancellableCoroutine { cont ->
        val call = http.newCall(req)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { cont.resumeWithException(e) }
            override fun onResponse(call: Call, response: Response) { cont.resume(response) }
        })
    }

    private companion object {
        const val PROMPT = "You fix spelling and typing mistakes in a message written on a phone keyboard. " +
            "The text may mix Thai and English. Fix only spelling, typos, wrong tone marks and missing ์. " +
            "Do not change the wording, tone, formality, punctuation style or language mix. Do not translate. " +
            "Return only the corrected text, nothing else."
        const val TO_ENGLISH = "Translate this message, typed on a phone, into natural English as the writer would say it. " +
            "Keep names, brands, numbers, emoji and the tone (casual or polite) as they are. " +
            "Return only the translation, nothing else."
        const val TO_THAI = "Translate this message, typed on a phone, into natural Thai as the writer would say it. " +
            "Keep names, brands, numbers, emoji and the tone (casual or polite) as they are; " +
            "use ครับ where a Thai speaker would add a polite particle. Return only the translation, nothing else."
    }
}

/** Character spans in the new text that differ from the old, and how many separate changes there are. */
data class Diff(val spans: List<IntRange>, val changes: Int)

fun diff(old: String, new: String): Diff {
    val n = old.length; val m = new.length
    val dp = Array(n + 1) { IntArray(m + 1) }
    for (i in n - 1 downTo 0) for (j in m - 1 downTo 0)
        dp[i][j] = if (old[i] == new[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
    val spans = mutableListOf<IntRange>()
    var changes = 0
    var i = 0; var j = 0; var inChange = false; var spanStart = -1
    // A change is highlighted together with the letter before it, so a removed mark or a single
    // added letter is still visible; a pure deletion highlights the letter it followed.
    fun close() {
        if (spanStart >= 0) {
            val from = maxOf(0, spanStart - 1)
            val to = maxOf(j, from + 1).coerceAtMost(m)
            if (to > from) spans += from until to
        }
        spanStart = -1
    }
    while (i < n || j < m) {
        if (i < n && j < m && old[i] == new[j]) {
            if (inChange) { close(); inChange = false }
            i++; j++
        } else {
            if (!inChange) { inChange = true; changes++; spanStart = j }
            if (j < m && (i == n || dp[i][j + 1] >= dp[i + 1][j])) j++ else i++
        }
    }
    if (inChange) close()
    return Diff(spans, changes)
}

sealed interface FixState {
    data object Idle : FixState
    data object Working : FixState
    /** The ✨ action row is open; [translate] is the direction the Translate button will use. */
    data class Choosing(val translate: FixMode) : FixState
    data class Ready(val original: String, val fixed: String, val diff: Diff, val mode: FixMode = FixMode.SPELLING) : FixState
    data object NoChanges : FixState
    data class Error(val message: String) : FixState
}

/** ✨ แก้: sends the current line to Gemini, shows the fix, and applies it only when Kris taps. */
class FixController(
    private val scope: CoroutineScope,
    private val out: TextOutput,
    private val fix: suspend (String, FixMode) -> FixResult,
) {
    private val _state = MutableStateFlow<FixState>(FixState.Idle)
    val state: StateFlow<FixState> = _state
    private val _mode = MutableStateFlow(FixMode.SPELLING)
    /** What the last ✨ request was for, so the card can say "checking" or "translating". */
    val mode: StateFlow<FixMode> = _mode
    private var job: Job? = null

    /** ✨ tapped: offer the actions for the current line. */
    fun open() {
        val text = currentLine(out)
        if (text.trim().length < 2) return
        _state.value = FixState.Choosing(FixMode.translateFor(text))
    }

    fun start(mode: FixMode = FixMode.SPELLING) {
        val text = currentLine(out)
        if (text.trim().length < 2) return
        val lead = text.takeWhile(Char::isWhitespace)
        val trail = text.takeLastWhile(Char::isWhitespace)
        job?.cancel()
        _mode.value = mode
        _state.value = FixState.Working
        job = scope.launch {
            val r = try { fix(text.trim(), mode) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                FixResult.Failed("Couldn't reach Gemini")
            }
            _state.value = when (r) {
                is FixResult.Fixed -> (lead + r.text + trail).let { fixed ->
                    FixState.Ready(text, fixed, if (mode == FixMode.SPELLING) diff(text, fixed) else Diff(emptyList(), 1), mode)
                }
                FixResult.Unchanged -> FixState.NoChanges
                FixResult.BadKey -> FixState.Error("Check your Gemini key in Settings")
                is FixResult.Failed -> FixState.Error(r.message)
            }
        }
    }

    fun apply() {
        val s = _state.value as? FixState.Ready ?: return
        if (out.hasSelection() || out.textBeforeCursor(s.original.length) != s.original) {
            _state.value = FixState.Error("The text changed — tap ✨ แก้ again")
            return
        }
        out.deleteChars(s.original.length)
        out.commit(s.fixed)
        _state.value = FixState.Idle
    }

    fun dismiss() {
        job?.cancel()
        _state.value = FixState.Idle
    }

    companion object {
        private const val MAX = 500
        /** The line ✨ แก้ works on; it is offered only when this holds at least 2 characters. */
        fun currentLine(out: TextOutput): String = out.textBeforeCursor(MAX).substringAfterLast('\n')
        fun canFix(out: TextOutput): Boolean = currentLine(out).trim().length >= 2
    }
}

package com.kris.keyboard.voice

import java.io.IOException
import java.util.Base64
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

sealed interface TranscribeResult {
    data class Text(val text: String) : TranscribeResult
    data object Empty : TranscribeResult
    data object BadKey : TranscribeResult
    data class Failed(val message: String) : TranscribeResult
}

sealed interface KeyCheck {
    data object Ok : KeyCheck
    data object BadKey : KeyCheck
    data object ModelNotFound : KeyCheck
    data class Unreachable(val message: String) : KeyCheck
}

/** Sends a WAV clip to Gemini's transcription model. Inline first; Files API if inline is refused. */
class GeminiClient(
    private val http: OkHttpClient,
    baseUrl: String = "https://generativelanguage.googleapis.com/",
) {
    private val base = baseUrl.trimEnd('/') + "/"
    @Volatile private var inlineRefused = false
    /** Called with the tokens each successful transcription used. */
    @Volatile var onUsage: ((com.kris.keyboard.usage.Usage) -> Unit)? = null

    suspend fun transcribe(
        wav: ByteArray,
        apiKey: String,
        model: String,
        smart: Boolean,
        vocabulary: List<String>,
    ): TranscribeResult {
        var attempt = 0
        while (true) {
            kotlin.coroutines.coroutineContext.ensureActive()
            attempt++
            val outcome = try {
                once(wav, apiKey, model, smart, vocabulary)
            } catch (e: IOException) {
                Outcome.Retryable(e.message ?: "network error")
            } catch (e: org.json.JSONException) {
                Outcome.Done(TranscribeResult.Failed("Unexpected reply from Gemini"))
            }
            when (outcome) {
                is Outcome.Done -> return outcome.result
                is Outcome.Retryable ->
                    if (attempt >= 2) return TranscribeResult.Failed("Couldn't reach Gemini: ${outcome.reason}")
            }
        }
    }

    /** Opens (and pools) the TLS connection to Gemini while Kris is still speaking. Fire and forget. */
    fun warmUp() {
        val req = Request.Builder().url(base).head().build()
        http.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = Unit
            override fun onResponse(call: Call, response: Response) = response.close()
        })
    }

    /** Asks Gemini about [model] with [apiKey]: proves the key works and the model name exists, sends no audio. */
    suspend fun checkKey(apiKey: String, model: String): KeyCheck = try {
        val req = Request.Builder().url("${base}v1beta/models/$model").header("x-goog-api-key", apiKey).get().build()
        req.send().use { r ->
            val body = r.body?.string().orEmpty()
            when {
                r.isSuccessful -> KeyCheck.Ok
                r.code == 401 || r.code == 403 || body.contains("API_KEY_INVALID") -> KeyCheck.BadKey
                r.code == 404 -> KeyCheck.ModelNotFound
                else -> KeyCheck.Unreachable("Gemini answered ${r.code}")
            }
        }
    } catch (e: IOException) {
        KeyCheck.Unreachable(e.message ?: "network error")
    }

    /** The Gemini models this key can call with generateContent, without the "models/" prefix. */
    suspend fun listModels(apiKey: String): ModelList = try {
        val req = Request.Builder().url("${base}v1beta/models?pageSize=1000").header("x-goog-api-key", apiKey).get().build()
        req.send().use { r ->
            val body = r.body?.string().orEmpty()
            when {
                r.code == 401 || r.code == 403 || body.contains("API_KEY_INVALID") -> ModelList.BadKey
                !r.isSuccessful -> ModelList.Unreachable("Gemini answered ${r.code}")
                else -> {
                    val arr = JSONObject(body).optJSONArray("models") ?: JSONArray()
                    val ids = (0 until arr.length()).map { arr.getJSONObject(it) }.filter { m ->
                        val methods = m.optJSONArray("supportedGenerationMethods")
                        methods != null && (0 until methods.length()).any { methods.getString(it) == "generateContent" }
                    }.map { it.optString("name").removePrefix("models/") }.filter { it.startsWith("gemini") }
                    ModelList.Ok(ids)
                }
            }
        }
    } catch (e: IOException) {
        ModelList.Unreachable(e.message ?: "network error")
    } catch (e: org.json.JSONException) {
        ModelList.Unreachable("Unexpected reply from Gemini")
    }

    /** Runs the call off the main thread; cancelling the coroutine cancels the HTTP request. */
    private suspend fun Request.send(): Response = suspendCancellableCoroutine { cont ->
        val call = http.newCall(this)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { cont.resumeWithException(e) }
            override fun onResponse(call: Call, response: Response) { cont.resume(response) }
        })
    }

    private sealed interface Outcome {
        data class Done(val result: TranscribeResult) : Outcome
        data class Retryable(val reason: String) : Outcome
    }

    private suspend fun once(wav: ByteArray, key: String, model: String, smart: Boolean, vocab: List<String>): Outcome {
        if (!inlineRefused) {
            val inline = JSONObject().put("inlineData", JSONObject()
                .put("mimeType", MIME).put("data", Base64.getEncoder().encodeToString(wav)))
            val r = generate(key, model, inline, smart, vocab, wav.size)
            if (r !is Outcome.Done || r.result != INLINE_REFUSED) return r
            inlineRefused = true
        }
        val uri = upload(wav, key) ?: return Outcome.Retryable("upload failed")
        val filePart = JSONObject().put("fileData", JSONObject().put("mimeType", MIME).put("fileUri", uri))
        val r = generate(key, model, filePart, smart, vocab, wav.size)
        return if (r is Outcome.Done && r.result == INLINE_REFUSED) {
            Outcome.Done(TranscribeResult.Failed("Gemini refused the request"))
        } else r
    }

    private suspend fun generate(key: String, model: String, part: JSONObject, smart: Boolean, vocab: List<String>, wavBytes: Int): Outcome {
        val body = if (Models.isTranscribe(model)) {
            val cfg = JSONObject().put("mode", if (smart) "SMART" else "VERBATIM")
            if (vocab.isNotEmpty()) cfg.put("customVocabulary", JSONArray(vocab))
            JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(part))))
                .put("generationConfig", JSONObject().put("audioTranscriptionConfig", cfg))
        } else {
            // Ordinary Gemini models have no transcription mode: ask for it in words.
            JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt(smart, vocab)))))
                .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(part))))
                .put("generationConfig", JSONObject().put("temperature", 0))
        }
        val req = Request.Builder()
            .url("${base}v1beta/models/$model:generateContent")
            .header("x-goog-api-key", key)
            .post(body.toString().toRequestBody(JSON))
            .build()
        req.send().use { resp ->
            return when {
                resp.code == 401 || resp.code == 403 -> Outcome.Done(TranscribeResult.BadKey)
                resp.code == 413 -> Outcome.Done(INLINE_REFUSED)
                resp.code == 400 -> classify400(resp.body?.string().orEmpty())
                resp.code >= 500 || resp.code == 429 -> Outcome.Retryable("HTTP ${resp.code}")
                !resp.isSuccessful -> Outcome.Done(TranscribeResult.Failed("Gemini error ${resp.code}"))
                else -> Outcome.Done(parse(resp.body?.string().orEmpty(), wavBytes))
            }
        }
    }

    private fun prompt(smart: Boolean, vocab: List<String>): String = buildString {
        append("Transcribe the audio. Reply with the transcript only: no quotes, labels, notes or translation. ")
        append("Keep each part in the language it was spoken in; the speaker mixes Thai and English. ")
        append(
            if (smart) "Remove filler sounds (umm, uh, เอ่อ, อ่า), keep only the final version of self-corrections, and add normal punctuation. "
            else "Write every word word for word as spoken, including fillers and repeats. ",
        )
        if (vocab.isNotEmpty()) append("Spell these names exactly like this: ").append(vocab.joinToString(", ")).append(". ")
        append("If there is no speech, reply with nothing.")
    }

    /** A bad key comes back as 400; only a size complaint means "send the clip as a file". */
    private fun classify400(body: String): Outcome {
        val message = runCatching { JSONObject(body).getJSONObject("error").optString("message") }.getOrDefault("")
        return when {
            body.contains("API_KEY_INVALID") || message.contains("API key", ignoreCase = true) ->
                Outcome.Done(TranscribeResult.BadKey)
            SIZE_WORDS.any { message.contains(it, ignoreCase = true) } -> Outcome.Done(INLINE_REFUSED)
            else -> Outcome.Done(TranscribeResult.Failed("Gemini error: ${message.ifEmpty { "bad request" }}"))
        }
    }

    private fun parse(json: String, wavBytes: Int): TranscribeResult {
        val reply = JSONObject(json)
        com.kris.keyboard.usage.usageOf(reply)?.let { u ->
            // 16 kHz mono 16-bit: 32 bytes per millisecond after the 44-byte header.
            runCatching { onUsage?.invoke(u.copy(audioMs = ((wavBytes - 44).coerceAtLeast(0) / 32).toLong())) }
        }
        val candidates = reply.optJSONArray("candidates") ?: return TranscribeResult.Empty
        if (candidates.length() == 0) return TranscribeResult.Empty
        val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts")
            ?: return TranscribeResult.Empty
        val text = buildString {
            for (i in 0 until parts.length()) append(parts.getJSONObject(i).optString("text"))
        }.trim()
        return if (text.isEmpty()) TranscribeResult.Empty else TranscribeResult.Text(text)
    }

    /** Files API resumable upload; returns the file URI. */
    private suspend fun upload(wav: ByteArray, key: String): String? {
        val start = Request.Builder()
            .url("${base}upload/v1beta/files")
            .header("x-goog-api-key", key)
            .header("X-Goog-Upload-Protocol", "resumable")
            .header("X-Goog-Upload-Command", "start")
            .header("X-Goog-Upload-Header-Content-Length", wav.size.toString())
            .header("X-Goog-Upload-Header-Content-Type", MIME)
            .post(JSONObject().put("file", JSONObject().put("display_name", "kkb-clip")).toString().toRequestBody(JSON))
            .build()
        val session = start.send().use { r ->
            if (r.code == 401 || r.code == 403) throw IOException("upload not allowed")
            r.header("x-goog-upload-url")
        } ?: return null
        val put = Request.Builder()
            .url(session)
            .header("X-Goog-Upload-Offset", "0")
            .header("X-Goog-Upload-Command", "upload, finalize")
            .post(wav.toRequestBody(MIME.toMediaType()))
            .build()
        return put.send().use { r ->
            if (!r.isSuccessful) null
            else JSONObject(r.body?.string().orEmpty()).optJSONObject("file")?.optString("uri")?.ifEmpty { null }
        }
    }

    private companion object {
        const val MIME = "audio/wav"
        val JSON = "application/json".toMediaType()
        val INLINE_REFUSED = TranscribeResult.Failed("inline refused")
        val SIZE_WORDS = listOf("size", "too large", "exceeds", "inline")
    }
}

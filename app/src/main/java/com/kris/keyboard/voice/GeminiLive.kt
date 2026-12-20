package com.kris.keyboard.voice

import com.kris.keyboard.usage.Usage
import java.util.Base64
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject

/** What live dictation has heard so far: settled text, and the guess still changing. */
data class LiveText(val final: String, val interim: String)

/** One live dictation: audio in, text out. */
interface LiveSession {
    /** Streams [n] samples of 16 kHz mono PCM; may be called from the mic thread. */
    fun send(pcm: ShortArray, n: Int)
    /** Ends the audio and waits up to [timeoutMs] for the last text; null when the session failed or heard nothing. */
    suspend fun finish(timeoutMs: Long): String?
    /** Closes the connection and drops everything. */
    fun cancel()
}

/** Gemini Live API transcription over a WebSocket (model gemini-3.5-transcribe-live by default). */
class GeminiLive(
    private val http: OkHttpClient,
    baseUrl: String = "wss://generativelanguage.googleapis.com/",
) {
    private val base = baseUrl.trimEnd('/') + "/"
    /** Called once per session with the tokens it used (from the server, or estimated). */
    @Volatile var onUsage: ((Usage) -> Unit)? = null

    fun start(apiKey: String, model: String, vocabulary: List<String>, onText: (LiveText) -> Unit): LiveSession {
        val s = Session(onText)
        // The key goes only in the documented key= query parameter of the Live API endpoint.
        val req = Request.Builder().url("${base}ws/$ENDPOINT?key=$apiKey").build()
        s.socket = http.newWebSocket(req, s.listener)
        val transcription = JSONObject().put("languageCodes", JSONArray())
        if (vocabulary.isNotEmpty()) transcription.put("customVocabulary", JSONArray(vocabulary))
        val setup = JSONObject().put("setup", JSONObject()
            .put("model", "models/$model")
            .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("TEXT")))
            .put("inputAudioTranscription", transcription))
        s.socket?.send(setup.toString())
        return s
    }

    private inner class Session(private val onText: (LiveText) -> Unit) : LiveSession {
        var socket: WebSocket? = null
        private val lock = Any()
        private var ready = false
        @Volatile private var failed = false
        @Volatile private var closed = false
        private val waiting = ArrayList<String>()
        private val finals = StringBuilder()
        private var interim = ""
        @Volatile private var lastMessageAt = System.nanoTime()
        private var samples = 0L
        private var usage: Usage? = null

        val listener = object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) = handle(text)
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) = handle(bytes.utf8())
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                closed = true
                if (!ready) failed = true
                webSocket.close(1000, null)
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { closed = true }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { failed = true; closed = true }
        }

        private fun handle(raw: String) {
            lastMessageAt = System.nanoTime()
            val m = runCatching { JSONObject(raw) }.getOrNull() ?: return
            if (m.has("setupComplete")) {
                val pending = synchronized(lock) { ready = true; ArrayList(waiting).also { waiting.clear() } }
                pending.forEach { socket?.send(it) }
            }
            m.optJSONObject("usageMetadata")?.let { u ->
                synchronized(lock) {
                    usage = Usage(u.optInt("promptTokenCount"), u.optInt("responseTokenCount") + u.optInt("candidatesTokenCount"))
                }
            }
            val content = m.optJSONObject("serverContent") ?: return
            val update = synchronized(lock) {
                content.optJSONObject("interimInputTranscription")?.optString("text")?.let { interim = it }
                content.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let { t ->
                    finals.append(Spacing.withLeadingSpace(finals.toString(), t.trim()))
                    interim = ""
                }
                LiveText(finals.toString(), interim)
            }
            onText(update)
        }

        override fun send(pcm: ShortArray, n: Int) {
            if (failed || n <= 0) return
            val bytes = ByteArray(n * 2)
            for (i in 0 until n) {
                bytes[2 * i] = (pcm[i].toInt() and 0xFF).toByte()
                bytes[2 * i + 1] = (pcm[i].toInt() shr 8 and 0xFF).toByte()
            }
            val msg = JSONObject().put("realtimeInput", JSONObject().put("audio", JSONObject()
                .put("data", Base64.getEncoder().encodeToString(bytes))
                .put("mimeType", "audio/pcm;rate=16000"))).toString()
            val now = synchronized(lock) {
                samples += n
                if (!ready) { waiting += msg; false } else true
            }
            if (now) socket?.send(msg)
        }

        override suspend fun finish(timeoutMs: Long): String? {
            val end = JSONObject().put("realtimeInput", JSONObject().put("audioStreamEnd", true)).toString()
            val sendNow = synchronized(lock) { if (ready) true else { waiting += end; false } }
            if (sendNow) socket?.send(end)
            val sentAt = System.nanoTime()
            val deadline = sentAt + timeoutMs * 1_000_000
            // Done once no guess is pending and the server has been quiet for a moment.
            while (System.nanoTime() < deadline && !failed && !closed) {
                val (pending, any) = synchronized(lock) { interim.isNotEmpty() to finals.isNotEmpty() }
                val now = System.nanoTime()
                val quiet = now - maxOf(lastMessageAt, sentAt) > QUIET_NS
                if (!pending && quiet && (any || now - sentAt > EMPTY_WAIT_NS)) break
                delay(POLL_MS)
            }
            val text = synchronized(lock) { finals.toString().trim() }
            val audioMs = synchronized(lock) { samples * 1000 / 16_000 }
            val used = synchronized(lock) { usage }?.copy(audioMs = audioMs) ?: estimate(audioMs, text)
            if (text.isNotEmpty() || used.input > 0) runCatching { onUsage?.invoke(used) }
            socket?.close(1000, null)
            return text.takeIf { it.isNotEmpty() }
        }

        override fun cancel() {
            failed = true
            socket?.cancel()
        }
    }

    companion object {
        private const val ENDPOINT = "google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        private const val POLL_MS = 50L
        /** After the last final text, this much quiet means the server is done. */
        private const val QUIET_NS = 400_000_000L
        /** With nothing heard yet, how long to wait for a first answer after the end. */
        private const val EMPTY_WAIT_NS = 1_500_000_000L
        const val DEFAULT_MODEL = "gemini-3.5-transcribe-live"

        /** Token estimate when the server sends no usage: 32 audio tokens a second in, a token per 3 characters out. */
        fun estimate(audioMs: Long, text: String) = Usage((audioMs * 32 / 1000).toInt(), text.length / 3, audioMs)
    }
}

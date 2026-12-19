package com.kris.keyboard.voice

import java.util.Base64
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiClientTest {
    private val server = MockWebServer().apply { start() }
    private val client = GeminiClient(OkHttpClient(), server.url("/").toString())
    private val wav = byteArrayOf(1, 2, 3, 4)

    @After fun stop() = server.shutdown()

    private fun ok(text: String) = MockResponse().setBody(
        """{"candidates":[{"content":{"parts":[{"text":"$text"}]}}]}""",
    )
    private fun call(smart: Boolean = true) = runBlocking {
        client.transcribe(wav, "KEY123", "gemini-3.5-transcribe", smart, listOf("2Spot", "BB Store"))
    }

    @Test fun sendsInlineWavWithSmartModeAndVocabulary() {
        server.enqueue(ok("สวัสดี"))
        call()
        val req = server.takeRequest()
        assertEquals("/v1beta/models/gemini-3.5-transcribe:generateContent", req.path)
        assertEquals("KEY123", req.getHeader("x-goog-api-key"))
        val body = JSONObject(req.body.readUtf8())
        val inline = body.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getJSONObject("inlineData")
        assertEquals("audio/wav", inline.getString("mimeType"))
        assertEquals(Base64.getEncoder().encodeToString(wav), inline.getString("data"))
        val cfg = body.getJSONObject("generationConfig").getJSONObject("audioTranscriptionConfig")
        assertEquals("SMART", cfg.getString("mode"))
        assertEquals("BB Store", cfg.getJSONArray("customVocabulary").getString(1))
        assertFalse(cfg.has("languageCodes"))
    }

    @Test fun verbatimWhenCleanUpOff() {
        server.enqueue(ok("x")); call(smart = false)
        val cfg = JSONObject(server.takeRequest().body.readUtf8()).getJSONObject("generationConfig").getJSONObject("audioTranscriptionConfig")
        assertEquals("VERBATIM", cfg.getString("mode"))
    }

    @Test fun parsesTextFromParts() {
        server.enqueue(MockResponse().setBody("""{"candidates":[{"content":{"parts":[{"text":"ประชุม "},{"text":"at 3pm. "}]}}]}"""))
        assertEquals(TranscribeResult.Text("ประชุม at 3pm."), call())
    }

    @Test fun emptyCandidatesIsEmpty() {
        server.enqueue(MockResponse().setBody("""{"candidates":[]}"""))
        assertEquals(TranscribeResult.Empty, call())
    }

    @Test fun unauthorizedIsBadKey() {
        server.enqueue(MockResponse().setResponseCode(401)); assertEquals(TranscribeResult.BadKey, call())
        server.enqueue(MockResponse().setResponseCode(403)); assertEquals(TranscribeResult.BadKey, call())
    }

    @Test fun retriesOnceOn503ThenSucceeds() {
        server.enqueue(MockResponse().setResponseCode(503)); server.enqueue(ok("hi"))
        assertEquals(TranscribeResult.Text("hi"), call()); assertEquals(2, server.requestCount)
    }

    @Test fun twoFailuresIsFailed() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        server.enqueue(MockResponse().setResponseCode(500))
        assertTrue(call() is TranscribeResult.Failed); assertEquals(2, server.requestCount)
    }

    @Test fun badRequestFallsBackToFilesApi() {
        val session = server.url("/upload-session").toString()
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"message":"Request payload size exceeds the limit"}}"""))
        server.enqueue(MockResponse().addHeader("x-goog-upload-url", session))
        server.enqueue(MockResponse().setBody("""{"file":{"uri":"https://files/abc"}}"""))
        server.enqueue(ok("ok"))
        assertEquals(TranscribeResult.Text("ok"), call())
        server.takeRequest()
        val start = server.takeRequest()
        assertEquals("/upload/v1beta/files", start.path)
        assertEquals("start", start.getHeader("X-Goog-Upload-Command"))
        val upload = server.takeRequest()
        assertEquals("/upload-session", upload.path)
        assertEquals("upload, finalize", upload.getHeader("X-Goog-Upload-Command"))
        val gen = JSONObject(server.takeRequest().body.readUtf8())
        val fd = gen.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getJSONObject("fileData")
        assertEquals("https://files/abc", fd.getString("fileUri"))
        // Second call skips inline.
        server.enqueue(MockResponse().addHeader("x-goog-upload-url", session))
        server.enqueue(MockResponse().setBody("""{"file":{"uri":"https://files/def"}}"""))
        server.enqueue(ok("again"))
        assertEquals(TranscribeResult.Text("again"), call())
        assertEquals("/upload/v1beta/files", server.takeRequest().path)
    }

    @Test fun invalidKeyAs400IsBadKey() {
        server.enqueue(MockResponse().setResponseCode(400).setBody(
            """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT","details":[{"reason":"API_KEY_INVALID"}]}}"""))
        assertEquals(TranscribeResult.BadKey, call()); assertEquals(1, server.requestCount)
    }

    @Test fun other400IsFailedAndKeepsInline() {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"message":"models/xyz is not found"}}"""))
        val r = call()
        assertTrue(r is TranscribeResult.Failed && r.message.contains("not found"))
        server.enqueue(ok("hi")); call()
        server.takeRequest()
        assertEquals("/v1beta/models/gemini-3.5-transcribe:generateContent", server.takeRequest().path)
    }

    @Test fun payloadTooLarge413FallsBackToFilesApi() {
        server.enqueue(MockResponse().setResponseCode(413))
        server.enqueue(MockResponse().addHeader("x-goog-upload-url", server.url("/s").toString()))
        server.enqueue(MockResponse().setBody("""{"file":{"uri":"u"}}"""))
        server.enqueue(ok("big"))
        assertEquals(TranscribeResult.Text("big"), call())
    }

    @Test fun cancellingStopsTheRequestAndRetry() = kotlinx.coroutines.runBlocking {
        server.enqueue(MockResponse().setHeadersDelay(1, java.util.concurrent.TimeUnit.SECONDS).setResponseCode(503))
        server.enqueue(ok("never"))
        val job = launch(kotlinx.coroutines.Dispatchers.Default) {
            client.transcribe(wav, "K", "m", true, emptyList())
        }
        kotlinx.coroutines.delay(300); job.cancel()
        kotlinx.coroutines.delay(2000)
        assertEquals(1, server.requestCount)
    }

    private fun check() = runBlocking { client.checkKey("KEY123", "gemini-3.5-transcribe") }

    @Test fun checkKeyOk() {
        server.enqueue(MockResponse().setBody("""{"name":"models/gemini-3.5-transcribe"}"""))
        assertEquals(KeyCheck.Ok, check())
        val req = server.takeRequest()
        assertEquals("GET", req.method); assertEquals("/v1beta/models/gemini-3.5-transcribe", req.path)
        assertEquals("KEY123", req.getHeader("x-goog-api-key"))
    }

    @Test fun checkKeyBad() {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"message":"API key not valid.","details":[{"reason":"API_KEY_INVALID"}]}}"""))
        assertEquals(KeyCheck.BadKey, check())
    }

    @Test fun checkKeyModelMissing() {
        server.enqueue(MockResponse().setResponseCode(404)); assertEquals(KeyCheck.ModelNotFound, check())
    }

    @Test fun checkKeyNetwork() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        assertTrue(check() is KeyCheck.Unreachable)
    }

    @Test fun warmUpOpensAConnection() {
        server.enqueue(MockResponse().setResponseCode(404))
        client.warmUp()
        val req = server.takeRequest(2, java.util.concurrent.TimeUnit.SECONDS)
        assertTrue(req != null)
    }

    @Test fun malformedJsonIsFailed() {
        server.enqueue(MockResponse().setBody("not json"))
        assertTrue(call() is TranscribeResult.Failed)
    }

    @Test fun reportsTokensAndClipLength() {
        val seen = mutableListOf<com.kris.keyboard.usage.Usage>()
        client.onUsage = { seen += it }
        server.enqueue(MockResponse().setBody(
            """{"candidates":[{"content":{"parts":[{"text":"hi"}]}}],"usageMetadata":{"promptTokenCount":80,"candidatesTokenCount":4}}"""))
        val oneSecond = ByteArray(44 + 32_000)
        runBlocking { client.transcribe(oneSecond, "K", "m", true, emptyList()) }
        assertEquals(listOf(com.kris.keyboard.usage.Usage(80, 4, 1_000)), seen)
    }

    @Test fun noUsageReportedOnError() {
        var called = false
        client.onUsage = { called = true }
        server.enqueue(MockResponse().setResponseCode(403))
        call()
        assertFalse(called)
    }

    @Test fun ordinaryModelGetsAPromptInsteadOfTranscriptionConfig() {
        server.enqueue(ok("hi"))
        runBlocking { client.transcribe(wav, "K", "gemini-3.5-flash-lite", true, listOf("2Spot")) }
        val req = server.takeRequest()
        assertEquals("/v1beta/models/gemini-3.5-flash-lite:generateContent", req.path)
        val body = JSONObject(req.body.readUtf8())
        val parts = body.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertTrue(parts.getJSONObject(0).has("inlineData"))
        val prompt = body.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text")
        assertTrue(prompt.contains("2Spot"))
        assertTrue(prompt.contains("filler"))
        val cfg = body.getJSONObject("generationConfig")
        assertFalse(cfg.has("audioTranscriptionConfig"))
        assertEquals(0, cfg.getInt("temperature"))
    }

    @Test fun verbatimPromptForOrdinaryModel() {
        server.enqueue(ok("hi"))
        runBlocking { client.transcribe(wav, "K", "gemini-3.5-flash", false, emptyList()) }
        val prompt = JSONObject(server.takeRequest().body.readUtf8())
            .getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text")
        assertTrue(prompt.contains("word for word"))
    }

    @Test fun listsGenerateContentGeminiModels() {
        server.enqueue(MockResponse().setBody("""{"models":[
            {"name":"models/gemini-3.5-flash","supportedGenerationMethods":["generateContent","countTokens"]},
            {"name":"models/gemini-embedding-2","supportedGenerationMethods":["embedContent"]},
            {"name":"models/imagen-5","supportedGenerationMethods":["predict"]},
            {"name":"models/gemini-3.5-transcribe","supportedGenerationMethods":["generateContent"]}]}"""))
        val r = runBlocking { client.listModels("K") }
        assertEquals(ModelList.Ok(listOf("gemini-3.5-flash", "gemini-3.5-transcribe")), r)
        val req = server.takeRequest()
        assertTrue(req.path!!.startsWith("/v1beta/models"))
        assertEquals("K", req.getHeader("x-goog-api-key"))
    }

    @Test fun listModelsBadKey() {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"message":"API key not valid","status":"INVALID_ARGUMENT","details":[{"reason":"API_KEY_INVALID"}]}}"""))
        assertEquals(ModelList.BadKey, runBlocking { client.listModels("K") })
    }
}

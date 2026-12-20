package com.kris.keyboard.voice

import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A pretend Live API: answers setup, echoes an interim per audio chunk, gives finals at the end. */
private class FakeLiveServer(private val finals: List<String>, private val answerSetup: Boolean = true) : WebSocketListener() {
    val received = CopyOnWriteArrayList<JSONObject>()
    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null) }
    override fun onMessage(webSocket: WebSocket, text: String) {
        val m = JSONObject(text)
        received += m
        when {
            m.has("setup") -> if (answerSetup) webSocket.send("""{"setupComplete":{}}""") else webSocket.close(1008, "model not found")
            m.optJSONObject("realtimeInput")?.optBoolean("audioStreamEnd") == true -> {
                finals.forEach { f -> webSocket.send(JSONObject().put("serverContent", JSONObject().put("inputTranscription", JSONObject().put("text", f))).toString()) }
                webSocket.send("""{"usageMetadata":{"promptTokenCount":120,"responseTokenCount":9}}""")
            }
            m.has("realtimeInput") -> webSocket.send("""{"serverContent":{"interimInputTranscription":{"text":"สวัส"}}}""")
        }
    }
}

class LiveTranscriberTest {
    private val server = MockWebServer().apply { start() }
    private val http = OkHttpClient.Builder().readTimeout(5, TimeUnit.SECONDS).build()
    private fun live() = GeminiLive(http, server.url("/").toString().replace("http://", "ws://"))
    private val texts = CopyOnWriteArrayList<LiveText>()

    @After fun stop() = server.shutdown()

    @Test fun setupAudioAndFinalText() {
        val fake = FakeLiveServer(listOf("สวัสดีครับ", "ประชุมพรุ่งนี้"))
        server.enqueue(MockResponse().withWebSocketUpgrade(fake))
        val session = live().start("K", "gemini-3.5-transcribe-live", listOf("2Spot")) { texts += it }
        session.send(shortArrayOf(1, -2, 300), 3)
        val text = runBlocking { session.finish(3_000) }
        assertEquals("สวัสดีครับประชุมพรุ่งนี้", text)

        val req = server.takeRequest()
        assertTrue(req.path!!.contains("BidiGenerateContent?key=K"))
        val setup = fake.received[0].getJSONObject("setup")
        assertEquals("models/gemini-3.5-transcribe-live", setup.getString("model"))
        assertEquals("TEXT", setup.getJSONObject("generationConfig").getJSONArray("responseModalities").getString(0))
        assertEquals("2Spot", setup.getJSONObject("inputAudioTranscription").getJSONArray("customVocabulary").getString(0))
        val audio = fake.received[1].getJSONObject("realtimeInput").getJSONObject("audio")
        assertEquals("audio/pcm;rate=16000", audio.getString("mimeType"))
        assertEquals(listOf<Byte>(1, 0, -2, -1, 44, 1), Base64.getDecoder().decode(audio.getString("data")).toList())
        assertTrue(texts.any { it.interim == "สวัส" })
        assertEquals(LiveText("สวัสดีครับประชุมพรุ่งนี้", ""), texts.last())
    }

    @Test fun englishSegmentsGetASpace() {
        server.enqueue(MockResponse().withWebSocketUpgrade(FakeLiveServer(listOf("See you", "tomorrow."))))
        val session = live().start("K", "m", emptyList()) { texts += it }
        assertEquals("See you tomorrow.", runBlocking { session.finish(3_000) })
    }

    @Test fun refusedSetupGivesNull() {
        server.enqueue(MockResponse().withWebSocketUpgrade(FakeLiveServer(emptyList(), answerSetup = false)))
        val session = live().start("K", "bad-model", emptyList()) { texts += it }
        session.send(ShortArray(1600), 1600)
        val t0 = System.nanoTime()
        assertNull(runBlocking { session.finish(3_000) })
        assertTrue("took too long", System.nanoTime() - t0 < 2_500_000_000L)
    }

    @Test fun reportsUsage() {
        server.enqueue(MockResponse().withWebSocketUpgrade(FakeLiveServer(listOf("hi"))))
        val l = live()
        var used: com.kris.keyboard.usage.Usage? = null
        l.onUsage = { used = it }
        val session = l.start("K", "m", emptyList()) { }
        session.send(ShortArray(16_000), 16_000)
        runBlocking { session.finish(3_000) }
        assertEquals(120, used?.input); assertEquals(9, used?.output); assertEquals(1_000L, used?.audioMs)
    }

    @Test fun estimatesUsageWhenServerSendsNone() = assertEquals(
        com.kris.keyboard.usage.Usage(64, 4, 2_000), GeminiLive.estimate(2_000, "hello world!"),
    )
}

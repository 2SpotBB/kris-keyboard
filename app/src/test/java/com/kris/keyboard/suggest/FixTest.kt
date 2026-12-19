package com.kris.keyboard.suggest

import com.kris.keyboard.ime.FakeTextOutput
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FixTest {
    @Test fun requestShape() {
        val server = MockWebServer().apply { start() }
        server.enqueue(MockResponse().setBody("""{"candidates":[{"content":{"parts":[{"text":"ขออนุญาต"}]}}]}"""))
        val r = runBlocking { GeminiFixClient(OkHttpClient(), server.url("/").toString()).fix("ขออนุญาติ", "K", "gemini-3.5-flash-lite") }
        assertEquals(FixResult.Fixed("ขออนุญาต"), r)
        val req = server.takeRequest()
        assertEquals("/v1beta/models/gemini-3.5-flash-lite:generateContent", req.path)
        val body = JSONObject(req.body.readUtf8())
        assertTrue(body.getJSONObject("systemInstruction").toString().contains("spelling"))
        assertEquals("ขออนุญาติ", body.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text"))
        assertEquals(0.0, body.getJSONObject("generationConfig").getDouble("temperature"), 0.0)
        server.shutdown()
    }

    @Test fun sameTextIsUnchanged() {
        val server = MockWebServer().apply { start() }
        server.enqueue(MockResponse().setBody("""{"candidates":[{"content":{"parts":[{"text":"ok \n"}]}}]}"""))
        assertEquals(FixResult.Unchanged, runBlocking { GeminiFixClient(OkHttpClient(), server.url("/").toString()).fix("ok", "K", "m") })
        server.shutdown()
    }

    @Test fun countsChangesAndSpans() {
        val d = diff("ขออนุญาติเลื่อนประชุม เพาะติดธุระ", "ขออนุญาตเลื่อนประชุม เพราะติดธุระ")
        assertEquals(2, d.changes)
        assertTrue(d.spans.isNotEmpty())
    }

    private val scope = TestScope()
    private val out = FakeTextOutput("hi\nขออนุญาติเลื่อน")
    private val fc = FixController(scope, out) { FixResult.Fixed("ขออนุญาตเลื่อน") }

    @Test fun sendsOnlyCurrentLine() {
        var sent = ""
        FixController(scope, out) { sent = it; FixResult.Unchanged }.start(); scope.runCurrent()
        assertEquals("ขออนุญาติเลื่อน", sent)
    }

    @Test fun applyReplacesSentence() {
        fc.start(); scope.runCurrent(); assertTrue(fc.state.value is FixState.Ready)
        fc.apply(); assertEquals("hi\nขออนุญาตเลื่อน", out.toString()); assertEquals(FixState.Idle, fc.state.value)
    }

    @Test fun applyRefusedWhenTextChanged() {
        fc.start(); scope.runCurrent(); out.commit("!")
        fc.apply(); assertEquals("hi\nขออนุญาติเลื่อน!", out.toString()); assertTrue(fc.state.value is FixState.Error)
    }

    @Test fun applyRefusedWithSelection() {
        fc.start(); scope.runCurrent(); out.selStart = 3
        fc.apply(); assertEquals("hi\nขออนุญาติเลื่อน", out.toString())
    }

    @Test fun trailingSpaceKept() {
        val o = FakeTextOutput("ขออนุญาติ ")
        val f = FixController(scope, o) { FixResult.Fixed("ขออนุญาต") }
        f.start(); scope.runCurrent(); f.apply(); assertEquals("ขออนุญาต ", o.toString())
    }

    @Test fun dismissChangesNothing() {
        fc.start(); scope.runCurrent(); fc.dismiss()
        assertEquals("hi\nขออนุญาติเลื่อน", out.toString()); assertEquals(FixState.Idle, fc.state.value)
    }

    @Test fun fixReportsTokens() {
        val server = MockWebServer().apply { start() }
        server.enqueue(okhttp3.mockwebserver.MockResponse().setBody(
            """{"candidates":[{"content":{"parts":[{"text":"ขออนุญาต"}]}}],"usageMetadata":{"promptTokenCount":60,"candidatesTokenCount":6,"thoughtsTokenCount":2}}"""))
        val c = GeminiFixClient(OkHttpClient(), server.url("/").toString())
        var u: com.kris.keyboard.usage.Usage? = null
        c.onUsage = { u = it }
        runBlocking { c.fix("ขออนุญาติ", "K", "m") }
        assertEquals(com.kris.keyboard.usage.Usage(60, 8), u)
        server.shutdown()
    }
}

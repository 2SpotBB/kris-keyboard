package com.kris.keyboard.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class MicPumpTest {
    @Test fun readErrorStopsTheLoop() {
        var stops = 0; var reads = 0; var running = true
        pumpMic(
            read = { reads++; -6 }, elapsedMs = { 0L }, detector = SilenceDetector(), maxMs = 120_000,
            isRunning = { running }, onSamples = { _, _ -> }, onLevel = {}, onStop = { stops++; running = false },
        )
        assertEquals(1, stops); assertEquals(1, reads)
    }

    @Test fun capStopsEvenWithoutAudio() {
        var stops = 0; var running = true; var t = 0L
        pumpMic(
            read = { 0 }, elapsedMs = { t += 1000; t }, detector = SilenceDetector(), maxMs = 5_000,
            isRunning = { running }, onSamples = { _, _ -> }, onLevel = {}, onStop = { stops++; running = false },
        )
        assertEquals(1, stops)
    }
}

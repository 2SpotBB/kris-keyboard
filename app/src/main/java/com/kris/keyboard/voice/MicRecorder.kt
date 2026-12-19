package com.kris.keyboard.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import kotlin.concurrent.thread

/** 16 kHz mono PCM16 from the mic, 100 ms chunks on a background thread. */
class MicRecorder(private val maxMs: Long = 120_000) : Recorder {
    private var record: AudioRecord? = null
    private var worker: Thread? = null
    @Volatile private var running = false
    private val samples = ShortArrayBuilder()
    private var detector = SilenceDetector()

    override val heardSpeech: Boolean get() = detector.heardSpeech

    @SuppressLint("MissingPermission") // Callers check RECORD_AUDIO first.
    override fun start(onLevel: (Int) -> Unit, onAutoStop: () -> Unit): Boolean {
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return false
        val r = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(min, CHUNK * 4))
        } catch (e: Exception) { return false }
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return false }
        try { r.startRecording() } catch (e: IllegalStateException) { r.release(); return false }
        record = r
        detector = SilenceDetector()
        samples.clear()
        running = true
        val startedAt = SystemClock.elapsedRealtime()
        worker = thread(name = "kkb-mic") {
            val buf = ShortArray(CHUNK)
            while (running) {
                val n = r.read(buf, 0, buf.size)
                if (n <= 0) continue
                synchronized(samples) { samples.append(buf, n) }
                val level = rms(buf, n)
                onLevel(level)
                val elapsed = SystemClock.elapsedRealtime() - startedAt
                if (detector.onChunk(level, elapsed) || elapsed >= maxMs) {
                    running = false
                    onAutoStop()
                }
            }
        }
        return true
    }

    override fun stop(): ShortArray {
        release()
        return synchronized(samples) { samples.toArray() }
    }

    override fun cancel() {
        release()
        synchronized(samples) { samples.clear() }
    }

    private fun release() {
        running = false
        worker?.join(500)
        worker = null
        record?.let { runCatching { it.stop() }; it.release() }
        record = null
    }

    private companion object {
        const val RATE = 16_000
        const val CHUNK = 1_600 // 100 ms
    }
}

/** Growable ShortArray. */
internal class ShortArrayBuilder {
    private var data = ShortArray(16_000)
    private var size = 0
    fun append(src: ShortArray, n: Int) {
        if (size + n > data.size) data = data.copyOf(maxOf(data.size * 2, size + n))
        System.arraycopy(src, 0, data, size, n)
        size += n
    }
    fun toArray(): ShortArray = data.copyOf(size)
    fun clear() { size = 0 }
}

package com.kris.keyboard.voice

import java.nio.ByteBuffer
import java.nio.ByteOrder

object WavEncoder {
    /** Mono 16-bit PCM samples to a WAV file. */
    fun encode(pcm: ShortArray, sampleRate: Int = 16_000): ByteArray {
        val dataBytes = pcm.size * 2
        val b = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + dataBytes).put("WAVE".toByteArray())
        b.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(sampleRate).putInt(sampleRate * 2).putShort(2).putShort(16)
        b.put("data".toByteArray()).putInt(dataBytes)
        pcm.forEach { b.putShort(it) }
        return b.array()
    }
}

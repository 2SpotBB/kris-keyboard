package com.kris.keyboard.voice

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class WavEncoderTest {
    private val wav = WavEncoder.encode(ShortArray(1600) { (it % 100).toShort() })
    private fun int(at: Int) = ByteBuffer.wrap(wav, at, 4).order(ByteOrder.LITTLE_ENDIAN).int

    @Test fun headerIsRiffWave() {
        assertEquals("RIFF", String(wav, 0, 4)); assertEquals("WAVE", String(wav, 8, 4))
        assertEquals(16_000, int(24)); assertEquals(3200, int(40))
    }
    @Test fun totalLengthIs44PlusData() = assertEquals(44 + 3200, wav.size)
}

package com.kris.keyboard.voice

import kotlin.math.sqrt

/** Root-mean-square level of the first [length] samples. */
fun rms(chunk: ShortArray, length: Int): Int {
    if (length <= 0) return 0
    var sum = 0.0
    for (i in 0 until length) sum += chunk[i].toDouble() * chunk[i]
    return sqrt(sum / length).toInt()
}

/** Says when to stop: [silenceMs] of quiet after speech was heard. Never stops before speech. */
class SilenceDetector(private val threshold: Int = 1200, private val silenceMs: Long = 3_000) {
    var heardSpeech = false
        private set
    private var lastSpeechAt = 0L

    fun onChunk(rms: Int, atMs: Long): Boolean {
        if (rms >= threshold) {
            heardSpeech = true
            lastSpeechAt = atMs
            return false
        }
        return heardSpeech && atMs - lastSpeechAt >= silenceMs
    }
}

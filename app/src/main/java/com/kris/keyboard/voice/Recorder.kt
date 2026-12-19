package com.kris.keyboard.voice

/** Microphone source. Callbacks may arrive on a background thread. */
interface Recorder {
    /** Starts listening; false when the mic is unavailable. */
    fun start(onLevel: (Int) -> Unit, onAutoStop: () -> Unit): Boolean
    /** Stops and returns the 16 kHz mono samples recorded. */
    fun stop(): ShortArray
    /** Stops and throws the recording away. */
    fun cancel()
    /** Whether anything louder than background noise was heard since start. */
    val heardSpeech: Boolean
}

/** Keeps the last clip until its text is inserted, so Retry can resend it. */
interface ClipStore {
    fun save(wav: ByteArray)
    fun load(): ByteArray?
    fun clear()
}

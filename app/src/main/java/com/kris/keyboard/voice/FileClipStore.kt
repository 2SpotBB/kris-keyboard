package com.kris.keyboard.voice

import java.io.File

/** Last clip as `clip.wav` in [dir] (the app cache). */
class FileClipStore(dir: File) : ClipStore {
    private val file = File(dir, "clip.wav")
    override fun save(wav: ByteArray) = file.writeBytes(wav)
    override fun load(): ByteArray? = if (file.exists()) file.readBytes() else null
    override fun clear() { file.delete() }
}

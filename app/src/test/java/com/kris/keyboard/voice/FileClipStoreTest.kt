package com.kris.keyboard.voice

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileClipStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun saveLoadClear() {
        val s = FileClipStore(tmp.root)
        s.save(byteArrayOf(1, 2, 3)); assertArrayEquals(byteArrayOf(1, 2, 3), s.load())
        s.clear(); assertNull(s.load())
    }

    @Test fun loadWithNoClipIsNull() = assertNull(FileClipStore(tmp.root).load())
}

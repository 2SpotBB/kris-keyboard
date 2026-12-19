package com.kris.keyboard.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SecureKeyStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private val scope = TestScope(UnconfinedTestDispatcher())
    private val prefs = Prefs(PreferenceDataStoreFactory.create(scope = scope) { tmp.newFile("k.preferences_pb") })
    private val fixedKey = object : KeyProvider { override fun key() = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES") }
    private val store = SecureKeyStore(prefs, fixedKey)

    @Test fun roundTrip() = scope.runTest {
        store.save("AIzaSyTEST-key-1234"); assertEquals("AIzaSyTEST-key-1234", store.load())
    }

    @Test fun storedValueIsNotPlaintext() = scope.runTest {
        store.save("AIzaSyTEST-key-1234")
        val raw = prefs.encryptedApiKey.first()!!
        assertFalse(raw.contains("AIza"))
    }

    @Test fun saveReportsFailureInsteadOfCrashing() = scope.runTest {
        val broken = SecureKeyStore(prefs, object : KeyProvider { override fun key() = throw java.security.KeyStoreException("no keystore") })
        assertEquals(false, broken.save("x"))
    }

    @Test fun clearRemovesKey() = scope.runTest {
        store.save("x"); store.clear(); assertNull(store.load())
    }
}

package com.kris.keyboard.settings

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.first

interface KeyProvider {
    fun key(): SecretKey
}

/** AES-256-GCM key held in Android Keystore; it never leaves the secure hardware. */
class AndroidKeystoreProvider : KeyProvider {
    override fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private companion object { const val ALIAS = "kris_gemini_key" }
}

/** Stores the Gemini API key as Base64(12-byte IV + AES-GCM ciphertext). */
class SecureKeyStore(private val prefs: Prefs, private val keys: KeyProvider) {

    /** Returns false instead of throwing when the Keystore refuses (the key is then not saved). */
    suspend fun save(apiKey: String): Boolean {
        val sealed = runCatching {
            val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, keys.key()) }
            cipher.iv + cipher.doFinal(apiKey.trim().toByteArray(Charsets.UTF_8))
        }.getOrElse { return false }
        prefs.setEncryptedApiKey(Base64.getEncoder().encodeToString(sealed))
        return true
    }

    suspend fun load(): String? {
        val stored = prefs.encryptedApiKey.first() ?: return null
        return runCatching {
            val bytes = Base64.getDecoder().decode(stored)
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, keys.key(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
            String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
        }.getOrNull()
    }

    suspend fun clear() = prefs.setEncryptedApiKey(null)

    private companion object {
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}

package com.example.data.local

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts user-supplied BYOK API keys using Android Keystore AES-256-GCM.
 */
object SecureKeyStore {
    private const val TAG = "SecureKeyStore"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "ramble_byok_aes_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BYTES = 16
    private const val GCM_TAG_BITS = 128

    @Synchronized
    private fun getOrCreateKey(recreateOnFailure: Boolean = false): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = try {
            keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        } catch (e: UnrecoverableKeyException) {
            if (!recreateOnFailure) throw e
            try { keyStore.deleteEntry(KEY_ALIAS) } catch (_: Exception) { }
            null
        }
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    @Synchronized
    private fun deleteAndCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        try {
            keyStore.deleteEntry(KEY_ALIAS)
        } catch (_: Exception) {
        }
        return getOrCreateKey(recreateOnFailure = true)
    }

    fun encrypt(plainText: String): String {
        if (plainText.isBlank()) return ""
        return try {
            encryptWithKey(plainText, getOrCreateKey(recreateOnFailure = true))
        } catch (e: KeyPermanentlyInvalidatedException) {
            Log.w(TAG, "Key invalidated; recreating key for encryption", e)
            try {
                encryptWithKey(plainText, deleteAndCreateKey())
            } catch (retryErr: Exception) {
                Log.e(TAG, "Encryption retry failed", retryErr)
                ""
            }
        } catch (e: UnrecoverableKeyException) {
            Log.w(TAG, "Key unrecoverable; recreating key for encryption", e)
            try {
                encryptWithKey(plainText, deleteAndCreateKey())
            } catch (retryErr: Exception) {
                Log.e(TAG, "Encryption retry failed", retryErr)
                ""
            }
        } catch (e: Exception) {
            Log.e(TAG, "Encryption failed", e)
            ""
        }
    }

    private fun encryptWithKey(plainText: String, key: SecretKey): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + cipherBytes.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decrypt(encoded: String): String {
        if (encoded.isBlank()) return ""
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size < 2) return ""
            val ivLen = combined[0].toInt() and 0xFF
            if (ivLen != GCM_IV_BYTES) return ""
            val cipherLen = combined.size - (1 + ivLen)
            if (cipherLen < GCM_TAG_BYTES) return ""
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(recreateOnFailure = false), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (e: KeyPermanentlyInvalidatedException) {
            Log.w(TAG, "Stored BYOK key can no longer be decrypted (key invalidated)", e)
            ""
        } catch (e: UnrecoverableKeyException) {
            Log.w(TAG, "Stored BYOK key can no longer be decrypted (key unrecoverable)", e)
            ""
        } catch (e: Exception) {
            Log.e(TAG, "Decryption failed", e)
            ""
        }
    }
}

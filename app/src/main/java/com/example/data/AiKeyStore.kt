package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.model.AiProvider
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encryption abstraction so production uses hardware-backed Android Keystore AES-256-GCM
 * and unit tests can verify encryption/deletion behavior cleanly without a device keystore.
 */
interface KeyCipher {
    fun encrypt(plainText: String): String
    fun decrypt(cipherBlob: String): String?
}

class AndroidKeyStoreCipher(
    private val keyAlias: String = "yuna_ai_provider_key_v1"
) : KeyCipher {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val IV_SEPARATOR = ":"
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    override fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "$ivB64$IV_SEPARATOR$ctB64"
    }

    override fun decrypt(cipherBlob: String): String? = runCatching {
        val parts = cipherBlob.split(IV_SEPARATOR)
        if (parts.size != 2) return null
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ct = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(ct), Charsets.UTF_8)
    }.getOrNull()
}

/**
 * Encrypted local store for user-entered AI provider API keys.
 * - Uses dedicated SharedPreferences file excluded from cloud backups and device transfers.
 * - Encrypts every value with Android Keystore AES-256-GCM before writing to disk.
 * - Never logs keys, never includes them in folder sync, and never hardcodes defaults.
 */
class AiKeyStore(
    context: Context,
    private val cipher: KeyCipher = AndroidKeyStoreCipher()
) {
    companion object {
        const val PREFS_NAME = "yuna_ai_keys_encrypted"
        private const val KEY_PREFIX = "enc_key_"
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveKey(provider: AiProvider, rawKey: String): Boolean {
        val trimmed = rawKey.trim()
        if (trimmed.isBlank()) {
            deleteKey(provider)
            return true
        }
        return runCatching {
            val encrypted = cipher.encrypt(trimmed)
            prefs.edit().putString(KEY_PREFIX + provider.id, encrypted).apply()
            true
        }.getOrDefault(false)
    }

    fun getKey(provider: AiProvider): String? {
        val blob = prefs.getString(KEY_PREFIX + provider.id, null)?.takeIf { it.isNotBlank() } ?: return null
        return cipher.decrypt(blob)?.takeIf { it.isNotBlank() }
    }

    fun hasKey(provider: AiProvider): Boolean =
        !prefs.getString(KEY_PREFIX + provider.id, null).isNullOrBlank()

    fun deleteKey(provider: AiProvider) {
        prefs.edit().remove(KEY_PREFIX + provider.id).apply()
    }

    fun deleteAllKeys() {
        prefs.edit().clear().apply()
    }

    fun saveNamedKey(slot: String, rawKey: String): Boolean {
        val safeSlot = slot.trim().lowercase().replace(Regex("[^a-z0-9_]"), "")
        if (safeSlot.isBlank()) return false
        val trimmed = rawKey.trim()
        if (trimmed.isBlank()) {
            deleteNamedKey(safeSlot)
            return true
        }
        return runCatching {
            val encrypted = cipher.encrypt(trimmed)
            prefs.edit().putString("${KEY_PREFIX}named_$safeSlot", encrypted).apply()
            true
        }.getOrDefault(false)
    }

    fun getNamedKey(slot: String): String? {
        val safeSlot = slot.trim().lowercase().replace(Regex("[^a-z0-9_]"), "")
        if (safeSlot.isBlank()) return null
        val blob = prefs.getString("${KEY_PREFIX}named_$safeSlot", null)?.takeIf { it.isNotBlank() } ?: return null
        return cipher.decrypt(blob)?.takeIf { it.isNotBlank() }
    }

    fun hasNamedKey(slot: String): Boolean {
        val safeSlot = slot.trim().lowercase().replace(Regex("[^a-z0-9_]"), "")
        if (safeSlot.isBlank()) return false
        return !prefs.getString("${KEY_PREFIX}named_$safeSlot", null).isNullOrBlank()
    }

    fun deleteNamedKey(slot: String) {
        val safeSlot = slot.trim().lowercase().replace(Regex("[^a-z0-9_]"), "")
        if (safeSlot.isBlank()) return
        prefs.edit().remove("${KEY_PREFIX}named_$safeSlot").apply()
    }
}

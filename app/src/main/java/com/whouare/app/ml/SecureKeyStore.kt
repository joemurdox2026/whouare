package com.whouare.app.ml

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Menyimpan Gemini API Key secara terenkripsi menggunakan Android Keystore (AES-256-GCM).
 * Kunci enkripsi disimpan di hardware keystore perangkat (tidak pernah ditulis ke SharedPreferences).
 */
object SecureKeyStore {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "whouare_gemini_api_key_aes"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val IV_SIZE_BYTES = 12

    private const val PREFS_NAME = "whouare_ai_settings"
    private const val KEY_ENCRYPTED_API_KEY = "gemini_api_key_enc"
    private const val KEY_LEGACY_PLAIN_API_KEY = "gemini_api_key"
    private const val KEY_GEMINI_MODEL = "gemini_model"

    fun saveApiKey(context: Context, apiKey: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val trimmed = apiKey.trim()
        val editor = prefs.edit().remove(KEY_LEGACY_PLAIN_API_KEY)
        if (trimmed.isEmpty()) {
            editor.remove(KEY_ENCRYPTED_API_KEY).apply()
            return
        }

        val encrypted = encrypt(trimmed)
        if (encrypted != null) {
            editor.putString(KEY_ENCRYPTED_API_KEY, encrypted).apply()
        }
    }

    fun loadApiKey(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // Migrasi otomatis sekali jalan dari key lama (plaintext) ke terenkripsi Keystore
        val legacyPlain = prefs.getString(KEY_LEGACY_PLAIN_API_KEY, null)
        if (!legacyPlain.isNullOrBlank()) {
            saveApiKey(context, legacyPlain)
            return legacyPlain.trim()
        }

        val encrypted = prefs.getString(KEY_ENCRYPTED_API_KEY, null) ?: return ""
        return decrypt(encrypted).orEmpty()
    }

    fun saveModel(context: Context, model: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val clean = model.trim().ifBlank { GeminiVisionClient.DEFAULT_MODEL }
        prefs.edit().putString(KEY_GEMINI_MODEL, clean).apply()
    }

    fun loadModel(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_GEMINI_MODEL, GeminiVisionClient.DEFAULT_MODEL)
            .orEmpty()
            .ifBlank { GeminiVisionClient.DEFAULT_MODEL }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existingKey != null) return existingKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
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

    private fun encrypt(plainText: String): String? {
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + cipherBytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrNull()
    }

    private fun decrypt(encoded: String): String? {
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= IV_SIZE_BYTES) return null
            val iv = combined.copyOfRange(0, IV_SIZE_BYTES)
            val cipherBytes = combined.copyOfRange(IV_SIZE_BYTES, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateSecretKey(),
                GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
            )
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrNull()
    }
}

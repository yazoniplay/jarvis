package com.openminde.jarvis.ai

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
 * Encrypts provider credentials with a non-exportable AES key held by Android Keystore.
 * Only ciphertext and the GCM IV are persisted in app-private preferences.
 */
class SecureApiKeyStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    fun save(apiKey: String) {
        require(apiKey.isNotBlank()) { "API key cannot be empty." }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(apiKey.trim().toByteArray(Charsets.UTF_8))
        val encoded = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        check(preferences.edit().putString(KEY_CIPHERTEXT, encoded)
            .putString(KEY_IV, iv).commit()) { "Could not save the encrypted API key." }
    }

    fun read(): String? {
        val encoded = preferences.getString(KEY_CIPHERTEXT, null) ?: return null
        val ivEncoded = preferences.getString(KEY_IV, null) ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(128, Base64.decode(ivEncoded, Base64.NO_WRAP))
        )
        val plain = cipher.doFinal(Base64.decode(encoded, Base64.NO_WRAP))
        return plain.toString(Charsets.UTF_8)
    }

    /** Save an additional provider key without overwriting the legacy Gemini key. */
    fun save(provider: String, apiKey: String) {
        require(provider in SUPPORTED_PROVIDERS) { "Unsupported AI provider." }
        require(apiKey.isNotBlank()) { "API key cannot be empty." }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(apiKey.trim().toByteArray(Charsets.UTF_8))
        val editor = preferences.edit()
            .putString(provider + "_ciphertext", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(provider + "_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
        check(editor.commit()) { "Could not save the encrypted API key." }
    }

    /** Read a provider key encrypted with Android Keystore. */
    fun read(provider: String): String? {
        require(provider in SUPPORTED_PROVIDERS) { "Unsupported AI provider." }
        val encoded = preferences.getString(provider + "_ciphertext", null) ?: return null
        val ivEncoded = preferences.getString(provider + "_iv", null) ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(128, Base64.decode(ivEncoded, Base64.NO_WRAP))
        )
        return cipher.doFinal(Base64.decode(encoded, Base64.NO_WRAP)).toString(Charsets.UTF_8)
    }

    fun clear(provider: String) {
        require(provider in SUPPORTED_PROVIDERS) { "Unsupported AI provider." }
        preferences.edit().remove(provider + "_ciphertext").remove(provider + "_iv").apply()
    }

    fun saveFishVoiceId(voiceId: String) {
        preferences.edit().putString(FISH_VOICE_ID, voiceId.trim()).apply()
    }

    fun readFishVoiceId(): String? = preferences.getString(FISH_VOICE_ID, null)
    fun clear() {
        preferences.edit().remove(KEY_CIPHERTEXT).remove(KEY_IV).apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val PREFERENCES = "jarvis_secure_settings"
        val SUPPORTED_PROVIDERS = setOf("groq", "fish")
        const val FISH_VOICE_ID = "fish_voice_id"
        const val KEY_ALIAS = "jarvis_gemini_api_key_v1"
        const val KEY_CIPHERTEXT = "gemini_api_key_ciphertext"
        const val KEY_IV = "gemini_api_key_iv"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

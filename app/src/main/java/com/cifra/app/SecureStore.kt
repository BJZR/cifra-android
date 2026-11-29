package com.cifra.app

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
 * Small helper that encrypts secrets with a device-local Android Keystore AES key
 * before writing them to app-private SharedPreferences.
 *
 * NOTE: the Keystore key only protects secrets at rest. It is NOT used on the
 * ciphertext sent to the other person, so messages stay portable across platforms.
 */
object SecureStore {

    const val KEY_PASSWORD = "password"
    const val KEY_PUBLIC = "rsa_public"
    const val KEY_PRIVATE = "rsa_private"

    private const val PREFS_NAME = "cifra_storage"
    private const val ALIAS = "cifra_master_key_v1"
    private const val PREFIX = "secured_"
    private const val IV_LENGTH = 12
    private const val TAG_BITS = 128

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun masterKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }

        val spec = KeyGenParameterSpec.Builder(
            ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(spec)
        return generator.generateKey()
    }

    fun put(context: Context, name: String, value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, masterKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val blob = iv + encrypted
        preferences(context).edit()
            .putString(PREFIX + name, Base64.encodeToString(blob, Base64.NO_WRAP))
            .apply()
    }

    fun get(context: Context, name: String): String? {
        val stored = preferences(context).getString(PREFIX + name, null) ?: return null
        return try {
            val blob = Base64.decode(stored, Base64.NO_WRAP)
            if (blob.size <= IV_LENGTH + TAG_BITS / 8) return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                masterKey(),
                GCMParameterSpec(TAG_BITS, blob.copyOfRange(0, IV_LENGTH))
            )
            String(cipher.doFinal(blob.copyOfRange(IV_LENGTH, blob.size)), Charsets.UTF_8)
        } catch (error: Exception) {
            null
        }
    }

    fun remove(context: Context, name: String) {
        preferences(context).edit().remove(PREFIX + name).apply()
    }
}

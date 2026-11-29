package com.cifra.app

import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.MGF1ParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec
import javax.crypto.SecretKeyFactory

/**
 * Portable crypto format shared by the Android app, the web viewer and the Python CLI.
 *
 * CIFRA1 (password): "CIFRA1:" || base64url( salt[16] || iv[12] || AES-GCM(payload) )
 * CIFRA2 (RSA hybrid): "CIFRA2:" || base64url( len[2] || wrappedAES[ len ] || iv[12] || AES-GCM(payload) )
 *
 * Key derivation for CIFRA1 is PBKDF2-HMAC-SHA256, 150000 iterations, 256-bit output.
 * There is no device Keystore dependency in the ciphertext: any platform can read it.
 */
object Crypto {

    const val PREFIX_PASSWORD = "CIFRA1:"
    const val PREFIX_RSA = "CIFRA2:"

    private const val SALT_LENGTH = 16
    private const val IV_LENGTH = 12
    private const val ITERATIONS = 150_000
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    private const val TAG_BYTES = TAG_BITS / 8

    private val random = SecureRandom()
    private val oaepSpec = OAEPParameterSpec(
        "SHA-1", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT
    )

    private fun encode(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    private fun decode(text: String): ByteArray =
        Base64.decode(text.trim(), Base64.URL_SAFE or Base64.NO_WRAP)

    private fun deriveKey(password: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, salt, ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun aesCipher(mode: Int, key: ByteArray, iv: ByteArray): Cipher {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        return cipher
    }

    // ---------------------------------------------------------------- password mode

    fun encrypt(password: String, plainText: String): String {
        require(password.isNotEmpty()) { "La contraseña no puede estar vacía." }
        val salt = ByteArray(SALT_LENGTH).also { random.nextBytes(it) }
        val iv = ByteArray(IV_LENGTH).also { random.nextBytes(it) }
        val key = deriveKey(password.toCharArray(), salt)
        val cipherText = aesCipher(Cipher.ENCRYPT_MODE, key, iv)
            .doFinal(plainText.toByteArray(Charsets.UTF_8))
        val payload = salt + iv + cipherText
        return PREFIX_PASSWORD + encode(payload)
    }

    fun decrypt(password: String, token: String): String {
        require(password.isNotEmpty()) { "La contraseña no puede estar vacía." }
        val clean = token.trim()
        if (!clean.startsWith(PREFIX_PASSWORD, ignoreCase = true)) {
            throw GeneralSecurityException("El texto no es un mensaje CIFRA1.")
        }
        val payload = decode(clean.substring(PREFIX_PASSWORD.length))
        if (payload.size < SALT_LENGTH + IV_LENGTH + TAG_BYTES) {
            throw GeneralSecurityException("El mensaje cifrado está incompleto.")
        }
        val salt = payload.copyOfRange(0, SALT_LENGTH)
        val iv = payload.copyOfRange(SALT_LENGTH, SALT_LENGTH + IV_LENGTH)
        val cipherText = payload.copyOfRange(SALT_LENGTH + IV_LENGTH, payload.size)
        val key = deriveKey(password.toCharArray(), salt)
        val plain = aesCipher(Cipher.DECRYPT_MODE, key, iv).doFinal(cipherText)
        return String(plain, Charsets.UTF_8)
    }

    // ------------------------------------------------------------------ RSA mode

    fun generateKeyPair(): KeyPair {
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048, random)
        return generator.generateKeyPair()
    }

    fun exportPublic(pair: KeyPair): String = encode(pair.public.encoded)

    fun exportPrivate(pair: KeyPair): String = encode(pair.private.encoded)

    fun importPublic(encoded: String): RSAPublicKey =
        KeyFactory.getInstance("RSA").generatePublic(
            X509EncodedKeySpec(decode(encoded))
        ) as RSAPublicKey

    fun importPrivate(encoded: String): RSAPrivateKey =
        KeyFactory.getInstance("RSA").generatePrivate(
            PKCS8EncodedKeySpec(decode(encoded))
        ) as RSAPrivateKey

    fun encryptWithPublic(publicKeyBase64: String, plainText: String): String {
        val publicKey = importPublic(publicKeyBase64)
        val aesKey = ByteArray(32).also { random.nextBytes(it) }
        val iv = ByteArray(IV_LENGTH).also { random.nextBytes(it) }
        val cipherText = aesCipher(Cipher.ENCRYPT_MODE, aesKey, iv)
            .doFinal(plainText.toByteArray(Charsets.UTF_8))

        val rsa = Cipher.getInstance("RSA/ECB/OAEPWithSHA-1AndMGF1Padding")
        rsa.init(Cipher.ENCRYPT_MODE, publicKey, oaepSpec)
        val wrapped = rsa.doFinal(aesKey)

        val header = byteArrayOf(
            ((wrapped.size ushr 8) and 0xFF).toByte(),
            (wrapped.size and 0xFF).toByte()
        )
        return PREFIX_RSA + encode(header + wrapped + iv + cipherText)
    }

    fun decryptWithPrivate(privateKeyBase64: String, token: String): String {
        val clean = token.trim()
        if (!clean.startsWith(PREFIX_RSA, ignoreCase = true)) {
            throw GeneralSecurityException("El texto no es un mensaje CIFRA2.")
        }
        val payload = decode(clean.substring(PREFIX_RSA.length))
        if (payload.size < 2 + IV_LENGTH + TAG_BYTES) {
            throw GeneralSecurityException("El mensaje cifrado está incompleto.")
        }
        val wrappedLength = ((payload[0].toInt() and 0xFF) shl 8) or (payload[1].toInt() and 0xFF)
        if (wrappedLength <= 0 || payload.size < 2 + wrappedLength + IV_LENGTH + TAG_BYTES) {
            throw GeneralSecurityException("Longitud de clave inválida.")
        }
        val wrapped = payload.copyOfRange(2, 2 + wrappedLength)
        val iv = payload.copyOfRange(2 + wrappedLength, 2 + wrappedLength + IV_LENGTH)
        val cipherText = payload.copyOfRange(2 + wrappedLength + IV_LENGTH, payload.size)

        val privateKey = importPrivate(privateKeyBase64)
        val rsa = Cipher.getInstance("RSA/ECB/OAEPWithSHA-1AndMGF1Padding")
        rsa.init(Cipher.DECRYPT_MODE, privateKey, oaepSpec)
        val aesKey = rsa.doFinal(wrapped)
        val plain = aesCipher(Cipher.DECRYPT_MODE, aesKey, iv).doFinal(cipherText)
        return String(plain, Charsets.UTF_8)
    }

    fun isEncrypted(text: String): Boolean {
        val clean = text.trim()
        return clean.startsWith(PREFIX_PASSWORD, ignoreCase = true) ||
            clean.startsWith(PREFIX_RSA, ignoreCase = true)
    }
}

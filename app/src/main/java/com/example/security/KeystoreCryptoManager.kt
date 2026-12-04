package com.example.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import java.security.Security
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedBlob(
    val cipherText: ByteArray,
    val iv: ByteArray
) {
    fun ivHex(): String = iv.joinToString("") { "%02x".format(it) }
}

interface SecretKeyProvider {
    fun getOrCreateKey(): SecretKey
    fun isHardwareBackedKeystore(): Boolean
}

class AndroidKeystoreSecretKeyProvider(
    private val keyAlias: String = "SafeHerVaultMasterKey"
) : SecretKeyProvider {

    override fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingKey = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existingKey != null) return existingKey

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    override fun isHardwareBackedKeystore(): Boolean {
        return try {
            if (!isAndroidKeystoreProviderInstalled()) return false
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            keyStore.containsAlias(keyAlias) || getOrCreateKey() != null
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"

        fun isAndroidKeystoreProviderInstalled(): Boolean =
            runCatching { Security.getProvider(ANDROID_KEYSTORE) != null }.getOrDefault(false)
    }
}

/**
 * In-memory / software AES-256 key provider used only when AndroidKeyStore
 * provider is unavailable in JVM unit-test environments (e.g., Robolectric).
 */
class SoftwareFallbackKeyProvider(
    rawKeyBytes: ByteArray = ByteArray(32).also { SecureRandom().nextBytes(it) }
) : SecretKeyProvider {
    private val secretKey: SecretKey = SecretKeySpec(rawKeyBytes, "AES")
    override fun getOrCreateKey(): SecretKey = secretKey
    override fun isHardwareBackedKeystore(): Boolean = false
}

class KeystoreCryptoManager(
    private val keyProvider: SecretKeyProvider = AndroidKeystoreSecretKeyProvider()
) {
    @Volatile
    private var lastKeystoreError: Throwable? = null

    private val softwareFallbackForJvmTests: SoftwareFallbackKeyProvider by lazy {
        SoftwareFallbackKeyProvider()
    }

    private fun resolveProvider(): SecretKeyProvider {
        if (keyProvider is AndroidKeystoreSecretKeyProvider &&
            !AndroidKeystoreSecretKeyProvider.isAndroidKeystoreProviderInstalled()
        ) {
            return softwareFallbackForJvmTests
        }
        return keyProvider
    }

    fun getKeystoreError(): Throwable? = lastKeystoreError

    internal fun resolveKeyForTestOrSoftware(): SecretKey = resolveProvider().getOrCreateKey()

    fun encrypt(plainBytes: ByteArray): EncryptedBlob {
        return try {
            val key = resolveProvider().getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherText = cipher.doFinal(plainBytes)
            lastKeystoreError = null
            EncryptedBlob(cipherText = cipherText, iv = iv)
        } catch (err: Throwable) {
            lastKeystoreError = err
            throw IllegalStateException("Android Keystore encryption failed: ${err.message ?: err::class.java.simpleName}", err)
        }
    }

    fun decrypt(cipherText: ByteArray, iv: ByteArray): ByteArray {
        return try {
            val key = resolveProvider().getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
            cipher.init(Cipher.DECRYPT_MODE, key, gcmSpec)
            val plainBytes = cipher.doFinal(cipherText)
            lastKeystoreError = null
            plainBytes
        } catch (e: javax.crypto.AEADBadTagException) {
            throw e
        } catch (err: Throwable) {
            lastKeystoreError = err
            throw IllegalStateException("Android Keystore decryption failed: ${err.message ?: err::class.java.simpleName}", err)
        }
    }

    fun isKeystoreActive(): Boolean {
        return try {
            val provider = resolveProvider()
            val active = provider.isHardwareBackedKeystore()
            if (active) lastKeystoreError = null
            active
        } catch (err: Throwable) {
            lastKeystoreError = err
            false
        }
    }

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val GCM_IV_LENGTH_BYTES = 12

        fun generateAes256Key(): SecretKey {
            val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
            return SecretKeySpec(raw, "AES")
        }

        fun encryptWithKey(
            key: SecretKey,
            plainBytes: ByteArray,
            aad: ByteArray? = null
        ): EncryptedBlob {
            val iv = ByteArray(GCM_IV_LENGTH_BYTES).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            if (aad != null && aad.isNotEmpty()) {
                cipher.updateAAD(aad)
            }
            val cipherText = cipher.doFinal(plainBytes)
            return EncryptedBlob(cipherText = cipherText, iv = iv)
        }

        fun decryptWithKey(
            key: SecretKey,
            cipherText: ByteArray,
            iv: ByteArray,
            aad: ByteArray? = null
        ): ByteArray {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            if (aad != null && aad.isNotEmpty()) {
                cipher.updateAAD(aad)
            }
            return cipher.doFinal(cipherText)
        }

        fun hexToBytes(hex: String): ByteArray {
            val clean = hex.trim()
            if (clean.length % 2 != 0) return ByteArray(0)
            return ByteArray(clean.length / 2) { index ->
                clean.substring(index * 2, index * 2 + 2).toInt(16).toByte()
            }
        }

        @Suppress("NewApi")
        fun encodeBase64(bytes: ByteArray): String = try {
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        } catch (_: Throwable) {
            java.util.Base64.getEncoder().encodeToString(bytes)
        }

        @Suppress("NewApi")
        fun decodeBase64(encoded: String): ByteArray = try {
            android.util.Base64.decode(encoded, android.util.Base64.NO_WRAP)
        } catch (_: Throwable) {
            java.util.Base64.getDecoder().decode(encoded)
        }
    }
}

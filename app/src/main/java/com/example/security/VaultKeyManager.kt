package com.example.security

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

@Serializable
data class DekEnvelope(
    val cryptoVersion: Int = VaultKeyManager.CRYPTO_VERSION_DEK,
    val wrappedDekCipherBase64: String,
    val wrappedDekIvHex: String,
    val createdAtIso: String
)

/**
 * Manages SafeHer's random 256-bit Data Encryption Key (DEK) wrapped by the
 * Android Keystore Key Encryption Key (KEK via [KeystoreCryptoManager]).
 *
 * - Daily record/attachment encryption uses the random DEK + fresh 12-byte IV.
 * - Legacy cryptoVersion == 1 records encrypted directly with the Keystore key can
 *   still be decrypted using [decryptAuto] and migrated cleanly to DEK.
 * - During encrypted backup restore, the restored DEK is re-wrapped under the new
 *   device's Keystore KEK without storing raw key material in plaintext.
 */
class VaultKeyManager(
    private val keyMetaDir: File,
    val kekCryptoManager: KeystoreCryptoManager = KeystoreCryptoManager()
) {
    constructor(
        context: Context,
        kekCryptoManager: KeystoreCryptoManager = KeystoreCryptoManager()
    ) : this(File(context.filesDir, "crypto_meta"), kekCryptoManager)

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val lock = Any()

    @Volatile
    private var cachedDek: SecretKey? = null

    private val dekFile: File
        get() = File(keyMetaDir.apply { if (!exists()) mkdirs() }, "dek_envelope.json")

    fun hasDekConfigured(): Boolean = synchronized(lock) {
        cachedDek != null || dekFile.isFile
    }

    fun getOrCreateDek(): SecretKey = synchronized(lock) {
        cachedDek?.let { return it }

        if (dekFile.isFile) {
            val env = try {
                json.decodeFromString<DekEnvelope>(dekFile.readText(Charsets.UTF_8))
            } catch (parseErr: Throwable) {
                throw IllegalStateException(
                    "Vault encryption key envelope could not be read (${parseErr.message ?: parseErr::class.java.simpleName}). Restore from backup or retry.",
                    parseErr
                )
            }
            val loaded = try {
                val cipherBytes = KeystoreCryptoManager.decodeBase64(env.wrappedDekCipherBase64)
                val iv = KeystoreCryptoManager.hexToBytes(env.wrappedDekIvHex)
                val rawKey = kekCryptoManager.decrypt(cipherBytes, iv)
                SecretKeySpec(rawKey, "AES")
            } catch (unwrapErr: Throwable) {
                throw IllegalStateException(
                    "Unable to unlock local Vault encryption key via Android Keystore. Your existing records are preserved; retry or restore from backup.",
                    unwrapErr
                )
            }
            cachedDek = loaded
            return loaded
        }

        val freshDek = KeystoreCryptoManager.generateAes256Key()
        wrapAndPersistDek(freshDek)
        freshDek
    }

    fun exportRawDekCopy(): ByteArray {
        val key = getOrCreateDek()
        return key.encoded.copyOf()
    }

    fun replaceDekAfterRestore(restoredDek: SecretKey) = synchronized(lock) {
        val copy = SecretKeySpec(restoredDek.encoded.copyOf(), "AES")
        wrapAndPersistDek(copy)
    }

    private fun wrapAndPersistDek(dek: SecretKey) {
        val raw = dek.encoded
        val wrapped = kekCryptoManager.encrypt(raw)
        val env = DekEnvelope(
            cryptoVersion = CRYPTO_VERSION_DEK,
            wrappedDekCipherBase64 = KeystoreCryptoManager.encodeBase64(wrapped.cipherText),
            wrappedDekIvHex = wrapped.ivHex(),
            createdAtIso = utcIsoNow()
        )
        val dir = keyMetaDir.apply { if (!exists()) mkdirs() }
        val tmpFile = File(dir, "dek_envelope.json.tmp")
        val target = File(dir, "dek_envelope.json")
        tmpFile.writeText(json.encodeToString(env), Charsets.UTF_8)
        if (target.exists()) target.delete()
        if (!tmpFile.renameTo(target)) {
            target.writeBytes(tmpFile.readBytes())
            tmpFile.delete()
        }
        cachedDek = dek
    }

    fun encryptData(plainBytes: ByteArray): EncryptedBlob {
        val dek = getOrCreateDek()
        return KeystoreCryptoManager.encryptWithKey(dek, plainBytes)
    }

    fun decryptData(
        cipherText: ByteArray,
        iv: ByteArray,
        cryptoVersion: Int = CRYPTO_VERSION_DEK
    ): ByteArray {
        if (cryptoVersion == CRYPTO_VERSION_LEGACY_KEK) {
            return kekCryptoManager.decrypt(cipherText, iv)
        }
        return runCatching {
            val dek = getOrCreateDek()
            KeystoreCryptoManager.decryptWithKey(dek, cipherText, iv)
        }.getOrElse { dekErr ->
            // Fallback for any unmarked legacy record encrypted directly with KEK
            runCatching { kekCryptoManager.decrypt(cipherText, iv) }
                .getOrElse { throw dekErr }
        }
    }

    fun decryptLegacyKekOnly(cipherText: ByteArray, iv: ByteArray): ByteArray =
        kekCryptoManager.decrypt(cipherText, iv)

    fun isKeystoreActive(): Boolean = kekCryptoManager.isKeystoreActive()

    fun wipeKeys() = synchronized(lock) {
        cachedDek = null
        if (keyMetaDir.exists()) {
            keyMetaDir.listFiles()?.forEach { it.delete() }
        }
    }

    companion object {
        const val CRYPTO_VERSION_LEGACY_KEK = 1
        const val CRYPTO_VERSION_DEK = 2

        fun utcIsoNow(nowMs: Long = System.currentTimeMillis()): String =
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(Date(nowMs))
    }
}

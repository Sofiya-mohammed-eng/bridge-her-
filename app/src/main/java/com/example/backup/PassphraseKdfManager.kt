package com.example.backup

import android.content.Context
import com.example.security.KeystoreCryptoManager
import com.example.security.PinSecurityManager
import com.example.security.VaultKeyManager
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class PassphraseStrength {
    TOO_SHORT,
    WEAK,
    FAIR,
    GOOD,
    STRONG
}

data class PassphraseValidationResult(
    val isValid: Boolean,
    val strength: PassphraseStrength,
    val length: Int,
    val wordCount: Int
)

@Serializable
data class RecoveryPassphraseEnvelope(
    val kdfAlgorithm: String = PassphraseKdfManager.KDF_ALGORITHM,
    val iterations: Int = PassphraseKdfManager.DEFAULT_ITERATIONS,
    val saltBase64: String,
    val wrappedDekCipherBase64: String,
    val wrappedDekIvHex: String,
    val updatedAtIso: String
)

/**
 * Local passphrase validation, random diceware-style 5–6 word suggestion,
 * and PBKDF2WithHmacSHA256 (>= 600,000 iterations) DEK wrapping.
 *
 * Never stores plaintext passphrases or prints secrets on Recovery Cards.
 */
class PassphraseKdfManager(
    private val keyMetaDir: File,
    private val vaultKeyManager: VaultKeyManager
) {
    constructor(
        context: Context,
        vaultKeyManager: VaultKeyManager
    ) : this(File(context.filesDir, "crypto_meta"), vaultKeyManager)

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    private val recoveryEnvelopeFile: File
        get() = File(keyMetaDir.apply { if (!exists()) mkdirs() }, "recovery_passphrase_envelope.json")

    fun hasRecoveryPassphraseConfigured(): Boolean = recoveryEnvelopeFile.isFile

    fun getConfiguredIterations(): Int = runCatching {
        if (!recoveryEnvelopeFile.isFile) return DEFAULT_ITERATIONS
        json.decodeFromString<RecoveryPassphraseEnvelope>(
            recoveryEnvelopeFile.readText(Charsets.UTF_8)
        ).iterations
    }.getOrDefault(DEFAULT_ITERATIONS)

    fun setOrChangeRecoveryPassphrase(
        passphrase: CharArray,
        iterations: Int = DEFAULT_ITERATIONS
    ) {
        val clean = passphrase.concatToString()
        val validation = validatePassphrase(clean)
        require(validation.isValid) { "Recovery passphrase does not meet minimum strength requirements." }
        require(iterations >= MIN_ITERATIONS) { "KDF iterations must be at least $MIN_ITERATIONS." }

        val dekBytes = vaultKeyManager.exportRawDekCopy()
        try {
            val dek = SecretKeySpec(dekBytes, "AES")
            val salt = generateSalt()
            val wrappingKey = deriveWrappingKey(passphrase, salt, iterations)
            val wrapped = KeystoreCryptoManager.encryptWithKey(wrappingKey, dek.encoded)
            val envelope = RecoveryPassphraseEnvelope(
                kdfAlgorithm = KDF_ALGORITHM,
                iterations = iterations,
                saltBase64 = KeystoreCryptoManager.encodeBase64(salt),
                wrappedDekCipherBase64 = KeystoreCryptoManager.encodeBase64(wrapped.cipherText),
                wrappedDekIvHex = wrapped.ivHex(),
                updatedAtIso = VaultKeyManager.utcIsoNow()
            )
            recoveryEnvelopeFile.writeText(json.encodeToString(envelope), Charsets.UTF_8)
        } finally {
            dekBytes.fill(0)
        }
    }

    fun verifyCurrentRecoveryPassphrase(passphrase: CharArray): Boolean {
        if (!recoveryEnvelopeFile.isFile || passphrase.isEmpty()) return false
        return runCatching {
            val env = json.decodeFromString<RecoveryPassphraseEnvelope>(
                recoveryEnvelopeFile.readText(Charsets.UTF_8)
            )
            val salt = KeystoreCryptoManager.decodeBase64(env.saltBase64)
            val cipher = KeystoreCryptoManager.decodeBase64(env.wrappedDekCipherBase64)
            val iv = KeystoreCryptoManager.hexToBytes(env.wrappedDekIvHex)
            val wrappingKey = deriveWrappingKey(passphrase, salt, env.iterations)
            val rawDek = KeystoreCryptoManager.decryptWithKey(wrappingKey, cipher, iv)
            rawDek.fill(0)
            true
        }.getOrDefault(false)
    }

    fun wrapActiveDekForBackup(
        passphrase: CharArray,
        iterations: Int = DEFAULT_ITERATIONS
    ): Triple<ByteArray, com.example.security.EncryptedBlob, Int> {
        require(validatePassphrase(passphrase.concatToString()).isValid) {
            "Recovery passphrase does not meet minimum length."
        }
        require(iterations >= MIN_ITERATIONS) {
            "PBKDF2 iterations must be at least $MIN_ITERATIONS."
        }
        val salt = generateSalt()
        val wrappingKey = deriveWrappingKey(passphrase, salt, iterations)
        val dekBytes = vaultKeyManager.exportRawDekCopy()
        return try {
            val wrapped = KeystoreCryptoManager.encryptWithKey(wrappingKey, dekBytes)
            Triple(salt, wrapped, iterations)
        } finally {
            dekBytes.fill(0)
        }
    }

    fun unwrapDekFromBackup(
        passphrase: CharArray,
        salt: ByteArray,
        iterations: Int,
        wrappedDekCipherText: ByteArray,
        wrappedDekIv: ByteArray
    ): SecretKey {
        require(iterations >= MIN_ITERATIONS) { "Unsupported KDF iteration count ($iterations)." }
        val wrappingKey = deriveWrappingKey(passphrase, salt, iterations)
        val rawDek = KeystoreCryptoManager.decryptWithKey(wrappingKey, wrappedDekCipherText, wrappedDekIv)
        return SecretKeySpec(rawDek, "AES")
    }

    fun wipeRecoveryEnvelope() {
        if (recoveryEnvelopeFile.isFile) {
            recoveryEnvelopeFile.delete()
        }
    }

    companion object {
        const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
        const val MIN_ITERATIONS = 600_000
        const val DEFAULT_ITERATIONS = 600_000
        const val SALT_BYTES = 16
        const val MIN_PASSPHRASE_LENGTH = 14

        fun generateSalt(): ByteArray = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }

        fun deriveWrappingKey(
            passphrase: CharArray,
            salt: ByteArray,
            iterations: Int = DEFAULT_ITERATIONS
        ): SecretKey {
            require(iterations >= MIN_ITERATIONS) { "KDF iterations must be >= $MIN_ITERATIONS" }
            val spec = PBEKeySpec(passphrase, salt, iterations, 256)
            return try {
                val rawBytes = try {
                    val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
                    factory.generateSecret(spec).encoded
                } catch (_: NoSuchAlgorithmException) {
                    PinSecurityManager.pbkdf2HmacSha256Fallback(passphrase, salt, iterations, 32)
                }
                SecretKeySpec(rawBytes, "AES")
            } finally {
                spec.clearPassword()
            }
        }

        fun validatePassphrase(raw: String): PassphraseValidationResult {
            val trimmed = raw.trim()
            val words = trimmed.split(Regex("[\\s\\-_]+")).filter { it.isNotBlank() }
            val len = trimmed.length
            if (len < MIN_PASSPHRASE_LENGTH && words.size < 5) {
                return PassphraseValidationResult(
                    isValid = false,
                    strength = PassphraseStrength.TOO_SHORT,
                    length = len,
                    wordCount = words.size
                )
            }
            val uniqueChars = trimmed.toSet().size
            val hasUpper = trimmed.any { it.isUpperCase() }
            val hasLower = trimmed.any { it.isLowerCase() }
            val hasDigitOrSymbol = trimmed.any { !it.isLetter() }
            val distinctWords = words.map { it.lowercase() }.toSet().size

            var score = 0
            if (len >= 14) score++
            if (len >= 20) score++
            if (len >= 28 || distinctWords >= 5) score += 2
            if (distinctWords >= 6) score++
            if (uniqueChars >= 10) score++
            if ((hasUpper && hasLower) || hasDigitOrSymbol) score++

            val strength = when {
                uniqueChars < 4 -> PassphraseStrength.WEAK
                score <= 2 -> PassphraseStrength.FAIR
                score <= 4 -> PassphraseStrength.GOOD
                else -> PassphraseStrength.STRONG
            }
            return PassphraseValidationResult(
                isValid = strength != PassphraseStrength.WEAK,
                strength = strength,
                length = len,
                wordCount = words.size
            )
        }

        /**
         * Suggests a 5- or 6-word memorable offline recovery passphrase using SecureRandom.
         */
        fun suggestWordsPassphrase(wordCount: Int = 5): String {
            val count = wordCount.coerceIn(5, 6)
            val rnd = SecureRandom()
            return List(count) { PASSPHRASE_WORDS[rnd.nextInt(PASSPHRASE_WORDS.size)] }
                .joinToString("-")
        }

        /**
         * Generates plain-language recovery instructions WITHOUT printing any secret values.
         */
        fun buildPlainLanguageRecoveryCard(): String = buildString {
            appendLine("=======================================================")
            appendLine("SAFEHER ETHIOPIA - RECOVERY CARD (NO SECRETS PRINTED)")
            appendLine("=======================================================")
            appendLine()
            appendLine("1. What this card is:")
            appendLine("   Your encrypted backups (.shbak) can ONLY be unlocked using the")
            appendLine("   recovery passphrase you chose. SafeHer never prints or stores")
            appendLine("   your plaintext passphrase here.")
            appendLine()
            appendLine("2. Write your passphrase by hand in a private physical place")
            appendLine("   (not in the same folder as your .shbak backup file):")
            appendLine("   Passphrase: ________________________________________________")
            appendLine("   Hint (optional, avoid writing the passphrase itself):")
            appendLine("   ____________________________________________________________")
            appendLine()
            appendLine("3. Important reminders:")
            appendLine("   - SafeHer has NO cloud account and NO 'Forgot Passphrase' reset.")
            appendLine("   - If your recovery passphrase is lost, .shbak backups cannot be opened.")
            appendLine("   - Keep backups private (encrypted storage / offline drive).")
            appendLine("=======================================================")
        }

        private val PASSPHRASE_WORDS = listOf(
            "acacia", "addis", "amber", "anchor", "apricot", "arch", "atlas", "autumn",
            "bamboo", "breeze", "bridge", "brook", "canyon", "cedar", "cloud", "clover",
            "coffee", "copper", "coral", "cradle", "creek", "crest", "cypress", "dawn",
            "desert", "dove", "dusk", "eagle", "ember", "emerald", "fable", "falcon",
            "feather", "fern", "field", "flame", "forest", "fountain", "garden", "garnet",
            "glacier", "gold", "granite", "grove", "harbor", "harvest", "haven", "hazel",
            "heather", "highland", "hill", "honey", "horizon", "indigo", "iris", "island",
            "ivory", "jasmine", "jasper", "juniper", "kestrel", "key", "kindle", "lagoon",
            "lantern", "lark", "laurel", "leaf", "lemon", "lily", "linen", "lotus",
            "maple", "meadow", "mesa", "mint", "mist", "moon", "moss", "mountain",
            "nectar", "nest", "north", "nutmeg", "oak", "oasis", "olive", "opal",
            "orchard", "oriole", "palm", "pebble", "pepper", "petal", "pine", "planet",
            "plume", "pond", "poplar", "prairie", "prism", "quartz", "quiet", "rain",
            "raven", "reed", "ridge", "ripple", "river", "robin", "rock", "rose",
            "saffron", "sage", "sand", "sapphire", "seed", "shade", "shell", "shelter",
            "silver", "sky", "snow", "solar", "song", "spark", "spruce", "star",
            "stone", "stream", "summit", "sun", "swift", "teak", "thistle", "timber",
            "topaz", "trail", "tree", "tulip", "valley", "velvet", "violet", "walnut",
            "water", "wheat", "willow", "wind", "winter", "wren", "zephyr", "zinnia"
        )
    }
}

package com.example.security

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class PinHashResult(
    val hashBase64: String,
    val saltBase64: String
)

object PinLockoutPolicy {
    const val MAX_ATTEMPTS_BEFORE_LOCKOUT = 5
    const val BASE_LOCKOUT_SECONDS = 30
    const val MAX_LOCKOUT_SECONDS = 300

    fun lockoutDurationSeconds(failedAttempts: Int): Int {
        if (failedAttempts < MAX_ATTEMPTS_BEFORE_LOCKOUT) return 0
        val exponent = (failedAttempts - MAX_ATTEMPTS_BEFORE_LOCKOUT).coerceAtMost(4)
        return minOf(MAX_LOCKOUT_SECONDS, BASE_LOCKOUT_SECONDS shl exponent)
    }

    fun isLockoutTriggered(failedAttempts: Int): Boolean =
        failedAttempts >= MAX_ATTEMPTS_BEFORE_LOCKOUT
}

object PinSecurityManager {
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    fun hashPin(pin: String): PinHashResult {
        require(pin.length in 4..8 && pin.all { it.isDigit() }) {
            "PIN must be 4 to 8 digits."
        }
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(pin.toCharArray(), salt)
        return PinHashResult(
            hashBase64 = toHex(hash),
            saltBase64 = toHex(salt)
        )
    }

    fun verifyPin(pin: String, storedHashHex: String, storedSaltHex: String): Boolean {
        if (pin.isEmpty() || storedHashHex.isBlank() || storedSaltHex.isBlank()) return false
        return try {
            val salt = fromHex(storedSaltHex)
            val expectedHash = fromHex(storedHashHex)
            if (salt.isEmpty() || expectedHash.isEmpty()) return false
            val candidateHash = pbkdf2(pin.toCharArray(), salt)
            MessageDigest.isEqual(expectedHash, candidateHash)
        } catch (_: Throwable) {
            false
        }
    }

    private fun pbkdf2(chars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            try {
                val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                factory.generateSecret(spec).encoded
            } catch (_: NoSuchAlgorithmException) {
                pbkdf2HmacSha256Fallback(chars, salt, ITERATIONS, KEY_LENGTH_BITS / 8)
            }
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    internal fun pbkdf2HmacSha256Fallback(
        chars: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBytes: Int
    ): ByteArray {
        val encodedBuf: ByteBuffer = Charsets.UTF_8.encode(CharBuffer.wrap(chars))
        val passwordBytes = ByteArray(encodedBuf.remaining())
        encodedBuf.get(passwordBytes)
        if (encodedBuf.hasArray()) encodedBuf.array().fill(0)
        return try {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(if (passwordBytes.isEmpty()) ByteArray(1) else passwordBytes, "HmacSHA256"))
            val blockCount = (keyLengthBytes + 31) / 32
            val out = ByteArray(blockCount * 32)
            val saltBlock = ByteArray(salt.size + 4)
            System.arraycopy(salt, 0, saltBlock, 0, salt.size)
            for (blockIndex in 1..blockCount) {
                saltBlock[salt.size] = (blockIndex ushr 24).toByte()
                saltBlock[salt.size + 1] = (blockIndex ushr 16).toByte()
                saltBlock[salt.size + 2] = (blockIndex ushr 8).toByte()
                saltBlock[salt.size + 3] = blockIndex.toByte()
                var u = mac.doFinal(saltBlock)
                val t = u.copyOf()
                for (iter in 2..iterations) {
                    u = mac.doFinal(u)
                    for (j in t.indices) {
                        t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                    }
                }
                System.arraycopy(t, 0, out, (blockIndex - 1) * 32, 32)
            }
            out.copyOf(keyLengthBytes)
        } finally {
            passwordBytes.fill(0)
        }
    }

    private fun toHex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    private fun fromHex(hex: String): ByteArray {
        val clean = hex.trim()
        if (clean.length % 2 != 0) return ByteArray(0)
        return ByteArray(clean.length / 2) { index ->
            clean.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }
}

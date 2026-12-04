package com.example.security

import java.security.MessageDigest

object Sha256Integrity {
    fun digestHex(vararg chunks: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        for (chunk in chunks) {
            digest.update(chunk)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun verify(expectedHex: String, vararg chunks: ByteArray): Boolean {
        val actual = digestHex(*chunks)
        return MessageDigest.isEqual(
            expectedHex.lowercase().toByteArray(Charsets.UTF_8),
            actual.lowercase().toByteArray(Charsets.UTF_8)
        )
    }
}

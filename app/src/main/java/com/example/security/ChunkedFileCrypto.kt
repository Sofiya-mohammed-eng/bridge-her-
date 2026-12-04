package com.example.security

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class ChunkedEncryptResult(
    val encryptedFileName: String,
    val plainByteSize: Long,
    val sha256Hex: String,
    val chunkCount: Int
)

/**
 * Streaming AES-256-GCM chunked file encryptor/decryptor (~1 MB chunks) so large
 * screen-recording videos and chat exports encrypt locally without loading entire
 * files into memory (avoiding OOM on phones).
 *
 * Wire format:
 * - Magic: "SHCF" (4 bytes)
 * - Version: 1 (1 byte)
 * - Chunk size: Int (4 bytes)
 * - Repeated chunks until EOF:
 *   - Plaintext length check via signed chunkLen: Int (4 bytes, encrypted blob length = iv(12) + ctWithTag)
 *   - 12-byte random IV
 *   - AES-256-GCM ciphertext + 16-byte tag with AAD = [chunkIndex (4B BE) || isFinal (1B)]
 *
 * Binding chunkIndex and isFinal into GCM AAD prevents chunk reordering, duplication,
 * or silent truncation.
 */
object ChunkedFileCrypto {
    private val MAGIC = byteArrayOf('S'.code.toByte(), 'H'.code.toByte(), 'C'.code.toByte(), 'F'.code.toByte())
    private const val FORMAT_VERSION: Byte = 1
    const val DEFAULT_CHUNK_SIZE_BYTES = 1024 * 1024 // 1 MB
    const val LARGE_VIDEO_WARNING_BYTES = 25L * 1024L * 1024L // 25 MB
    const val MAX_ATTACHMENT_BYTES = 250L * 1024L * 1024L // 250 MB safety cap

    private const val GCM_IV_LEN = 12
    private const val GCM_TAG_BITS = 128

    fun encryptStreamToFile(
        inputStream: InputStream,
        targetFile: File,
        dek: SecretKey,
        chunkSizeBytes: Int = DEFAULT_CHUNK_SIZE_BYTES,
        maxAllowedBytes: Long = MAX_ATTACHMENT_BYTES
    ): ChunkedEncryptResult {
        require(chunkSizeBytes in 4096..(4 * 1024 * 1024)) { "Invalid chunk size" }
        val tmpFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        val random = SecureRandom()
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(chunkSizeBytes)
        var totalBytes = 0L
        var chunkIndex = 0

        try {
            tmpFile.outputStream().buffered().use { out ->
                out.write(MAGIC)
                out.write(FORMAT_VERSION.toInt())
                out.write(ByteBuffer.allocate(4).putInt(chunkSizeBytes).array())

                var pendingChunk: ByteArray? = readChunkExactlyOrEof(inputStream, buffer)
                if (pendingChunk == null) {
                    // Empty input: write 1 final zero-byte chunk so truncation/integrity still holds
                    val iv = ByteArray(GCM_IV_LEN).also(random::nextBytes)
                    val aad = buildAad(chunkIndex = 0, isFinal = true)
                    val ct = gcmDoFinal(Cipher.ENCRYPT_MODE, dek, iv, aad, ByteArray(0), 0)
                    writeChunkFrame(out, iv, ct)
                    chunkIndex = 1
                } else {
                    while (pendingChunk != null) {
                        totalBytes += pendingChunk.size
                        if (totalBytes > maxAllowedBytes) {
                            throw IllegalArgumentException(
                                "File exceeds maximum supported size (${maxAllowedBytes / (1024 * 1024)} MB)."
                            )
                        }
                        digest.update(pendingChunk)
                        val nextChunk = readChunkExactlyOrEof(inputStream, buffer)
                        val isFinal = (nextChunk == null)

                        val iv = ByteArray(GCM_IV_LEN).also(random::nextBytes)
                        val aad = buildAad(chunkIndex = chunkIndex, isFinal = isFinal)
                        val ct = gcmDoFinal(Cipher.ENCRYPT_MODE, dek, iv, aad, pendingChunk, pendingChunk.size)
                        writeChunkFrame(out, iv, ct)

                        chunkIndex++
                        pendingChunk = nextChunk
                    }
                }
                out.flush()
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }

            val shaHex = digest.digest().joinToString("") { "%02x".format(it) }
            return ChunkedEncryptResult(
                encryptedFileName = targetFile.name,
                plainByteSize = totalBytes,
                sha256Hex = shaHex,
                chunkCount = chunkIndex
            )
        } catch (t: Throwable) {
            runCatching { tmpFile.delete() }
            throw t
        }
    }

    fun decryptFileToStream(
        encryptedFile: File,
        dek: SecretKey,
        outputStream: OutputStream
    ): Long {
        require(encryptedFile.isFile) { "Encrypted attachment file missing." }
        var totalPlainBytes = 0L

        encryptedFile.inputStream().buffered().use { inp ->
            val header = ByteArray(9)
            readFullyOrThrow(inp, header, 0, 9)
            require(header.copyOfRange(0, 4).contentEquals(MAGIC)) { "Invalid chunked file magic." }
            require(header[4] == FORMAT_VERSION) { "Unsupported chunked file version: ${header[4]}." }
            val chunkSize = ByteBuffer.wrap(header, 5, 4).int
            require(chunkSize in 4096..(4 * 1024 * 1024)) { "Invalid chunk size in header." }

            var chunkIndex = 0
            var sawFinal = false
            val intBuf = ByteArray(4)

            while (true) {
                val firstLenByte = inp.read()
                if (firstLenByte == -1) break
                if (sawFinal) {
                    throw IllegalStateException("Unexpected trailing data after final encrypted chunk.")
                }
                intBuf[0] = firstLenByte.toByte()
                readFullyOrThrow(inp, intBuf, 1, 3)

                val frameLen = ByteBuffer.wrap(intBuf).int
                require(frameLen in (GCM_IV_LEN + 16)..(chunkSize + GCM_IV_LEN + 1024)) {
                    "Corrupted encrypted chunk length: $frameLen"
                }

                val iv = ByteArray(GCM_IV_LEN)
                readFullyOrThrow(inp, iv, 0, GCM_IV_LEN)
                val ctLen = frameLen - GCM_IV_LEN
                val cipherText = ByteArray(ctLen)
                readFullyOrThrow(inp, cipherText, 0, ctLen)

                // Peek ahead 1 byte? Instead check if next read is EOF; markBuffered stream supports mark(1).
                // Or try isFinal = false; wait—since BufferedInputStream supports mark, we can peek!
                inp.mark(1)
                val peekNext = inp.read()
                val isFinal = (peekNext == -1)
                if (!isFinal) {
                    inp.reset()
                }

                val aad = buildAad(chunkIndex = chunkIndex, isFinal = isFinal)
                val plain = gcmDoFinal(Cipher.DECRYPT_MODE, dek, iv, aad, cipherText, cipherText.size)
                outputStream.write(plain)
                totalPlainBytes += plain.size
                if (isFinal) sawFinal = true
                chunkIndex++
            }

            if (!sawFinal || chunkIndex == 0) {
                throw IllegalStateException("Encrypted file is truncated or missing final chunk.")
            }
            outputStream.flush()
        }
        return totalPlainBytes
    }

    private fun writeChunkFrame(out: OutputStream, iv: ByteArray, cipherText: ByteArray) {
        val frameLen = iv.size + cipherText.size
        out.write(ByteBuffer.allocate(4).putInt(frameLen).array())
        out.write(iv)
        out.write(cipherText)
    }

    private fun readChunkExactlyOrEof(input: InputStream, buffer: ByteArray): ByteArray? {
        var offset = 0
        while (offset < buffer.size) {
            val read = input.read(buffer, offset, buffer.size - offset)
            if (read == -1) break
            offset += read
        }
        return if (offset == 0) null else buffer.copyOf(offset)
    }

    private fun readFullyOrThrow(input: InputStream, dst: ByteArray, offset: Int, len: Int) {
        var pos = offset
        val end = offset + len
        while (pos < end) {
            val r = input.read(dst, pos, end - pos)
            if (r == -1) throw IllegalStateException("Unexpected end of encrypted file.")
            pos += r
        }
    }

    private fun buildAad(chunkIndex: Int, isFinal: Boolean): ByteArray =
        ByteBuffer.allocate(5)
            .putInt(chunkIndex)
            .put(if (isFinal) 1.toByte() else 0.toByte())
            .array()

    private fun gcmDoFinal(
        mode: Int,
        key: SecretKey,
        iv: ByteArray,
        aad: ByteArray,
        input: ByteArray,
        len: Int
    ): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(mode, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(input, 0, len)
    }
}

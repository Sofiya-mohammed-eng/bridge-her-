package com.example

import com.example.ai.ThreatCategory
import com.example.data.local.SafetyDatabase
import com.example.media.ImageSafetyAnalyzer
import com.example.media.ScanMediaType
import com.example.security.KeystoreCryptoManager
import com.example.security.PinSecurityManager
import com.example.security.Sha256Integrity
import com.example.security.SoftwareFallbackKeyProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.crypto.AEADBadTagException

class SafeHerIntegrationRobolectricTest {

    @Test
    fun `aes 256 gcm encryption decryption and sha256 integrity verification`() {
        val crypto = KeystoreCryptoManager(SoftwareFallbackKeyProvider())
        val plainText = "Reference SH-ETH-20261130-ABC123 | ገንዘብ ካልላክሽ ፎቶሽን እለቀዋለሁ".toByteArray(Charsets.UTF_8)
        val expectedHash = Sha256Integrity.digestHex(plainText)

        val encrypted1 = crypto.encrypt(plainText)
        val encrypted2 = crypto.encrypt(plainText)

        // Randomized IV guarantees distinct ciphertexts for identical plaintexts
        assertFalse(encrypted1.iv.contentEquals(encrypted2.iv))
        assertFalse(encrypted1.cipherText.contentEquals(plainText))

        val decrypted = crypto.decrypt(encrypted1.cipherText, encrypted1.iv)
        assertArrayEquals(plainText, decrypted)
        assertTrue(Sha256Integrity.verify(expectedHash, decrypted))

        // Tamper detection: modifying 1 byte of ciphertext fails GCM auth tag
        val tampered = encrypted1.cipherText.copyOf()
        tampered[0] = (tampered[0].toInt() xor 0xFF).toByte()
        var failedAuth = false
        try {
            crypto.decrypt(tampered, encrypted1.iv)
        } catch (_: AEADBadTagException) {
            failedAuth = true
        }
        assertTrue(failedAuth)
    }

    @Test
    fun `pbkdf2 pin hashing verifies valid pin and rejects invalid pin`() {
        val hashed = PinSecurityManager.hashPin("4829")
        assertTrue(PinSecurityManager.verifyPin("4829", hashed.hashBase64, hashed.saltBase64))
        assertFalse(PinSecurityManager.verifyPin("0000", hashed.hashBase64, hashed.saltBase64))
    }

    @Test
    fun `image safety analyzer detects high skin exposure and spares safe dark scenes`() {
        val analyzer = ImageSafetyAnalyzer()
        val w = 64
        val h = 64

        val darkArgb = (0xFF shl 24) or (14 shl 16) or (22 shl 8) or 56
        val darkPixels = IntArray(w * h) { darkArgb }
        val safeResult = analyzer.analyzeRgbGrid(darkPixels, w, h, ScanMediaType.IMAGE)
        assertFalse(safeResult.shouldBlurPreview)
        assertEquals(ThreatCategory.SAFE, safeResult.threatCategory)

        val skinArgb = (0xFF shl 24) or (210 shl 16) or (150 shl 8) or 115
        val skinPixels = IntArray(w * h) { skinArgb }
        val flaggedResult = analyzer.analyzeRgbGrid(skinPixels, w, h, ScanMediaType.IMAGE)
        assertTrue(flaggedResult.shouldBlurPreview)
    }

    @Test
    fun `default app integrations include all required messaging platforms with honest limitations`() {
        val apps = SafetyDatabase.defaultSupportedIntegrations()
        val names = apps.map { it.appName }
        assertTrue(names.contains("WhatsApp"))
        assertTrue(names.contains("Instagram"))
        assertTrue(names.contains("TikTok"))
        assertTrue(names.contains("Telegram"))
        assertTrue(names.contains("Facebook Messenger"))
        assertTrue(names.contains("SMS Messaging"))
        assertTrue(apps.all { it.knownLimitations.isNotBlank() && it.requiredPermissions.isNotBlank() })
    }

    @Test
    fun `manifest enforces offline zero-internet and backup-disabled privacy guarantees`() {
        val manifestCandidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        )
        val manifestFile = manifestCandidates.firstOrNull { it.exists() }
        assertTrue("AndroidManifest.xml must exist", manifestFile != null)
        val xml = manifestFile!!.readText()

        val internetLines = xml.lines().filter { it.contains("android.permission.INTERNET") }
        assertTrue(
            "INTERNET permission must either be absent or strictly marked tools:node=\"remove\"",
            internetLines.all { it.contains("tools:node=\"remove\"") }
        )
        // Scoped legacy storage permission only up to API 32; Android 13+ uses granular READ_MEDIA_* / Visual User Selected
        val externalStorageLine = xml.lines().dropWhile { !it.contains("READ_EXTERNAL_STORAGE") }.take(2).joinToString(" ")
        assertTrue(
            "READ_EXTERNAL_STORAGE must be scoped with android:maxSdkVersion=\"32\"",
            externalStorageLine.contains("maxSdkVersion=\"32\"")
        )
        assertTrue("Must declare granular READ_MEDIA_IMAGES for pre-consented Gallery Watcher", xml.contains("READ_MEDIA_IMAGES"))
        assertTrue("Must declare granular READ_MEDIA_VISUAL_USER_SELECTED", xml.contains("READ_MEDIA_VISUAL_USER_SELECTED"))
        assertFalse("Must NOT declare CALL_PHONE permission (uses ACTION_DIAL only)", xml.contains("android.permission.CALL_PHONE"))
        assertTrue("Must disable cloud backup", xml.contains("android:allowBackup=\"false\""))
        assertTrue("Must declare NotificationListenerService", xml.contains("BIND_NOTIFICATION_LISTENER_SERVICE"))
        assertTrue("Must declare AccessibilityService", xml.contains("BIND_ACCESSIBILITY_SERVICE"))
        assertFalse("Must NOT declare removed mediaProjection FGS type", xml.contains("mediaProjection"))
        assertFalse("Must NOT declare FOREGROUND_SERVICE_MEDIA_PROJECTION", xml.contains("FOREGROUND_SERVICE_MEDIA_PROJECTION"))
        assertTrue("Must declare specialUse FGS type for opted-in Gallery Watcher", xml.contains("android:foregroundServiceType=\"specialUse\""))
        assertTrue("Must declare Share Sheet ACTION_SEND", xml.contains("android.intent.action.SEND"))

        val modelFile = listOf(
            File("src/main/assets/nsfw_visual_classifier.tflite"),
            File("app/src/main/assets/nsfw_visual_classifier.tflite")
        ).firstOrNull { it.isFile }
        assertTrue("Bundled nsfw_visual_classifier.tflite asset must exist", modelFile != null && modelFile.length() > 0L)
    }
}

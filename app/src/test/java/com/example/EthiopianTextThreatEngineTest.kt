package com.example

import com.example.ai.EthiopianTextThreatEngine
import com.example.ai.RiskLevel
import com.example.ai.SupportedLanguage
import com.example.ai.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EthiopianTextThreatEngineTest {

    private val engine = EthiopianTextThreatEngine()

    @Test
    fun `english blackmail message is detected as high risk`() {
        val msg = "If you don't send me 5000 birr tonight I will leak your photos to your family."
        val result = engine.analyze(msg)

        assertEquals(SupportedLanguage.ENGLISH, result.detectedLanguage)
        assertEquals(ThreatCategory.BLACKMAIL, result.category)
        assertEquals(RiskLevel.HIGH, result.riskLevel)
        assertTrue(result.isPotentiallyHarmful)
        assertTrue(result.confidenceScore >= 0.70f)
    }

    @Test
    fun `english cyberstalking message is flagged`() {
        val msg = "watching you right now outside and tracking your phone"
        val result = engine.analyze(msg)

        assertEquals(ThreatCategory.CYBERSTALKING, result.category)
        assertEquals(RiskLevel.HIGH, result.riskLevel)
        assertTrue(result.isPotentiallyHarmful)
    }

    @Test
    fun `amharic blackmail message is detected accurately`() {
        val msg = "ገንዘብ ካልላክሽ ፎቶሽን ኢንተርኔት ላይ እለቀዋለሁ"
        val result = engine.analyze(msg)

        assertEquals(SupportedLanguage.AMHARIC, result.detectedLanguage)
        assertEquals(ThreatCategory.BLACKMAIL, result.category)
        assertEquals(RiskLevel.HIGH, result.riskLevel)
        assertTrue(result.isPotentiallyHarmful)
    }

    @Test
    fun `amharic threat message is detected`() {
        val msg = "ካልመጣሽ እገድልሻለሁ"
        val result = engine.analyze(msg)

        assertEquals(SupportedLanguage.AMHARIC, result.detectedLanguage)
        assertEquals(ThreatCategory.THREAT, result.category)
        assertTrue(result.isPotentiallyHarmful)
    }

    @Test
    fun `afaan oromo blackmail and threat messages are detected`() {
        val blackmail = "Qarshii ergi yoo didde suuraa kee nan maxxansa"
        val res1 = engine.analyze(blackmail)
        assertEquals(SupportedLanguage.AFAAN_OROMO, res1.detectedLanguage)
        assertEquals(ThreatCategory.BLACKMAIL, res1.category)
        assertEquals(RiskLevel.HIGH, res1.riskLevel)
        assertTrue(res1.isPotentiallyHarmful)

        val threat = "Bakka ati jirtu beeka si ajjeesa"
        val res2 = engine.analyze(threat)
        assertEquals(SupportedLanguage.AFAAN_OROMO, res2.detectedLanguage)
        assertTrue(res2.isPotentiallyHarmful)
    }

    @Test
    fun `ordinary affectionate messages in all three languages are not flagged`() {
        val enSafe = engine.analyze("Good morning sister, I love you and hope you stay safe today!")
        assertFalse(enSafe.isPotentiallyHarmful)
        assertEquals(ThreatCategory.SAFE, enSafe.category)

        val amSafe = engine.analyze("እወድሻለሁ እህቴ፣ መልካም ቀን ይሁንልሽ!")
        assertFalse(amSafe.isPotentiallyHarmful)
        assertEquals(ThreatCategory.SAFE, amSafe.category)

        val omSafe = engine.analyze("Sin jaalladha obboleettii koo, nagaa ooli!")
        assertFalse(omSafe.isPotentiallyHarmful)
        assertEquals(ThreatCategory.SAFE, omSafe.category)
    }

    @Test
    fun `otp and banking credentials are skipped by privacy filter`() {
        val otp = "Your Telebirr verification code is 492817. Do not share this OTP."
        val res = engine.analyze(otp)

        assertFalse(res.isPotentiallyHarmful)
        assertTrue(res.wasRedactedForCredentials)
        assertEquals(ThreatCategory.SAFE, res.category)
    }

    @Test
    fun `user false positive feedback suppresses repeated flagging`() {
        val phrase = "If you don't send money I will leak your photos"
        val before = engine.analyze(phrase)
        assertTrue(before.isPotentiallyHarmful)

        engine.registerFalsePositive(phrase)
        val after = engine.analyze(phrase)
        assertFalse(after.isPotentiallyHarmful)
        assertEquals(ThreatCategory.SAFE, after.category)
    }
}

package com.example

import androidx.compose.ui.unit.dp
import com.example.ai.LanguagePreference
import com.example.ai.RiskLevel
import com.example.ai.ThreatCategory
import com.example.ai.litert.MultilingualThreatEngine
import com.example.media.MediaAnalysisResult
import com.example.media.ScanMediaType
import com.example.ui.components.PrivacyShieldEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyShieldEvaluatorTest {

    private val multilingualEngine: MultilingualThreatEngine by lazy {
        MultilingualThreatEngine.fromBundledFiles()
    }

    @Test
    fun highRiskImageFromMultilingualEngine_automaticallyAppliesGaussianBlur() {
        val threatResult = multilingualEngine.analyze(
            rawText = "ገንዘብ ካልላክሽ ፎቶሽን ኢንተርኔት ላይ እለቀዋለሁ",
            languagePreference = LanguagePreference.AMHARIC
        )
        assertEquals(RiskLevel.HIGH, threatResult.riskLevel)

        val mediaResult = MediaAnalysisResult(
            mediaType = ScanMediaType.IMAGE,
            threatCategory = threatResult.category,
            riskLevel = threatResult.riskLevel,
            confidenceScore = threatResult.confidenceScore,
            shouldBlurPreview = true,
            explanation = threatResult.explanation,
            detectedSignals = threatResult.detectedSignals,
            recommendedActions = threatResult.recommendedActions,
            textThreatResult = threatResult
        )

        val shieldState = PrivacyShieldEvaluator.evaluate(
            mediaType = ScanMediaType.IMAGE,
            mediaAnalysisResult = mediaResult,
            languagePreference = LanguagePreference.AMHARIC
        )

        assertTrue(shieldState.isShieldActive)
        assertTrue(shieldState.shouldApplyGaussianBlur)
        assertTrue(shieldState.isHighRisk)
        assertEquals(32.dp, shieldState.blurRadius)
    }

    @Test
    fun highRiskVideo_blursUntilShowOrIgnoreClicked() {
        val threatResult = multilingualEngine.analyze(
            rawText = "Qarshii ergi yoo didde suuraa kee nan maxxansa",
            languagePreference = LanguagePreference.AFAAN_OROMO
        )
        assertEquals(RiskLevel.HIGH, threatResult.riskLevel)

        val initial = PrivacyShieldEvaluator.evaluate(
            mediaType = ScanMediaType.VIDEO,
            threatResult = threatResult,
            languagePreference = LanguagePreference.AFAAN_OROMO
        )
        assertTrue(initial.isShieldActive)
        assertTrue(initial.shouldApplyGaussianBlur)
        assertEquals(32.dp, initial.blurRadius)

        val afterShow = PrivacyShieldEvaluator.evaluate(
            mediaType = ScanMediaType.VIDEO,
            threatResult = threatResult,
            languagePreference = LanguagePreference.AFAAN_OROMO,
            isExplicitlyShown = true
        )
        assertFalse(afterShow.isShieldActive)
        assertFalse(afterShow.shouldApplyGaussianBlur)
        assertEquals(0.dp, afterShow.blurRadius)

        val afterIgnore = PrivacyShieldEvaluator.evaluate(
            mediaType = ScanMediaType.VIDEO,
            threatResult = threatResult,
            languagePreference = LanguagePreference.AFAAN_OROMO,
            isIgnored = true
        )
        assertFalse(afterIgnore.isShieldActive)
        assertFalse(afterIgnore.shouldApplyGaussianBlur)
        assertEquals(0.dp, afterIgnore.blurRadius)
    }

    @Test
    fun safeImage_doesNotApplyBlur() {
        val safeResult = MediaAnalysisResult(
            mediaType = ScanMediaType.IMAGE,
            threatCategory = ThreatCategory.SAFE,
            riskLevel = RiskLevel.LOW,
            confidenceScore = 0.92f,
            shouldBlurPreview = false,
            explanation = "Safe",
            detectedSignals = emptyList(),
            recommendedActions = emptyList()
        )

        val shield = PrivacyShieldEvaluator.evaluate(
            mediaType = ScanMediaType.IMAGE,
            mediaAnalysisResult = safeResult
        )

        assertFalse(shield.isShieldActive)
        assertFalse(shield.shouldApplyGaussianBlur)
        assertEquals(0.dp, shield.blurRadius)
    }
}

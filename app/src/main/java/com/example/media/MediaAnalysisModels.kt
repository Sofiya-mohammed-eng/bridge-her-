package com.example.media

import com.example.ai.RiskLevel
import com.example.ai.TextThreatResult
import com.example.ai.ThreatCategory
import kotlinx.serialization.Serializable

@Serializable
enum class ScanMediaType(val label: String) {
    TEXT("Text Message"),
    IMAGE("Image / Photo"),
    SCREENSHOT("Screenshot"),
    VIDEO("Video"),
    AUDIO("Voice / Audio")
}

@Serializable
data class FrameRiskFinding(
    val timestampMs: Long,
    val skinExposureRatio: Float,
    val riskScore: Float,
    val note: String
)

@Serializable
data class MediaAnalysisResult(
    val mediaType: ScanMediaType,
    val threatCategory: ThreatCategory,
    val riskLevel: RiskLevel,
    val confidenceScore: Float,
    val shouldBlurPreview: Boolean,
    val explanation: String,
    val detectedSignals: List<String>,
    val recommendedActions: List<String>,
    val frameFindings: List<FrameRiskFinding> = emptyList(),
    val transcriptUsed: String? = null,
    val extractedOcrText: String? = null,
    val ocrEngineNote: String? = null,
    val textThreatResult: TextThreatResult? = null,
    val durationMs: Long = 0L,
    val isUncertain: Boolean = false
)

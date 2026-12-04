package com.example.ai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class ThreatCategory(
    val displayName: String,
    val jsonKey: String,
    val description: String
) {
    SAFE("Safe / Harmless", "safe", "No harmful or coercive intent detected."),
    HARASSMENT("Online Harassment", "harassment", "Persistent abusive, demeaning, or targeted hostile messaging."),
    THREAT("Threat of Harm", "threat", "Direct or implied threat of physical violence or intimidation."),
    BLACKMAIL("Digital Blackmail", "blackmail", "Extortion or coercion threatening to share private media or secrets."),
    CYBERSTALKING("Cyberstalking", "cyberstalking", "Unwanted surveillance, location tracking, or obsessive monitoring."),
    SEXUAL_HARASSMENT("Sexual Harassment", "sexual_harassment", "Unwanted sexual remarks, advances, or explicit coercion."),
    COERCION("Coercion", "coercion", "Pressuring or forcing someone to act against their will."),
    IMPERSONATION("Impersonation Attempt", "impersonation", "Deceptive attempt to pose as another person or authority."),
    DOXXING("Doxxing / Private Info Threat", "doxxing", "Threatening to expose private phone numbers, addresses, or personal data."),
    NON_CONSENSUAL_SHARING("Non-Consensual Content Sharing", "ncii", "Sharing or threatening to share intimate images/videos without consent."),
    MANIPULATIVE("Manipulative / Suspicious", "manipulative", "Grooming, gaslighting, or deceptive social engineering."),
    UNCLEAR_HARMFUL("Unclear / Potentially Harmful", "unclear_harmful", "Ambiguous or unrecognized phrasing that cannot be confidently verified.")
}

@Serializable
enum class RiskLevel(val displayName: String, val jsonKey: String, val priority: Int) {
    LOW("LOW", "low", 1),
    MEDIUM("MEDIUM", "medium", 2),
    HIGH("HIGH", "high", 3),
    CRITICAL("CRITICAL", "critical", 4)
}

@Serializable
enum class SupportedLanguage(val displayName: String, val isoCode: String, val badgeLabel: String) {
    ENGLISH("English", "en", "EN"),
    AMHARIC("Amharic (አማርኛ)", "am", "አማ"),
    AFAAN_OROMO("Afaan Oromo", "om", "OM"),
    UNKNOWN("Mixed / Unknown", "und", "AUTO")
}

@Serializable
enum class LanguagePreference(val displayName: String, val storageKey: String, val localeTag: String) {
    AUTO("Automatic Detection", "auto", ""),
    ENGLISH("English", "en", "en-US"),
    AMHARIC("አማርኛ (Amharic)", "am", "am-ET"),
    AFAAN_OROMO("Afaan Oromoo", "om", "om-ET");

    companion object {
        fun fromStorageKey(key: String?): LanguagePreference =
            entries.firstOrNull { it.storageKey == key } ?: AUTO
    }
}

@Serializable
data class LanguageDetectionResult(
    val primaryLanguage: SupportedLanguage,
    val detectedLanguages: List<SupportedLanguage>,
    val isCodeSwitched: Boolean,
    val displayLabel: String
)

@Serializable
data class StructuredThreatJson(
    @SerialName("detected_language") val detectedLanguage: String,
    @SerialName("threat_category") val threatCategory: String,
    @SerialName("risk_level") val riskLevel: String,
    @SerialName("confidence") val confidence: Float,
    @SerialName("explanation") val explanation: String,
    @SerialName("detected_signals") val detectedSignals: List<String>,
    @SerialName("recommended_actions") val recommendedActions: List<String>
)

@Serializable
data class TextThreatResult(
    val category: ThreatCategory,
    val riskLevel: RiskLevel,
    val confidenceScore: Float,
    val detectedLanguage: SupportedLanguage,
    val languageDetection: LanguageDetectionResult = LanguageDetectionResult(
        primaryLanguage = detectedLanguage,
        detectedLanguages = listOf(detectedLanguage),
        isCodeSwitched = false,
        displayLabel = detectedLanguage.displayName
    ),
    val explanationLanguage: SupportedLanguage = detectedLanguage,
    val explanation: String,
    val detectedSignals: List<String>,
    val recommendedActions: List<String>,
    val isPotentiallyHarmful: Boolean,
    val isUncertain: Boolean,
    val wasRedactedForCredentials: Boolean = false,
    val modelVersion: String = "SafeHer-Multilingual-NLP-v2.0",
    val originalText: String = "",
    val indicatorDisclaimer: String = ""
) {
    fun toStructuredJson(): String {
        val roundedConfidence = (kotlin.math.round(confidenceScore * 100f) / 100f)
        val payload = StructuredThreatJson(
            detectedLanguage = languageDetection.displayLabel,
            threatCategory = category.jsonKey,
            riskLevel = riskLevel.jsonKey,
            confidence = roundedConfidence,
            explanation = explanation,
            detectedSignals = detectedSignals,
            recommendedActions = listOf("report", "block", "ignore", "proceed")
        )
        return prettyJson.encodeToString(payload)
    }

    companion object {
        private val prettyJson = Json { prettyPrint = true }
    }
}

enum class SemanticSlot {
    THREAT_VIOLENCE,
    BLACKMAIL_ASSET,
    BLACKMAIL_EXPOSURE,
    EXTORTION_DEMAND,
    DOXXING_PRIVATE_INFO,
    SURVEILLANCE_STALKING,
    SEXUAL_HARASSMENT,
    COERCION_ISOLATION,
    IMPERSONATION_DECEPTION,
    HARASSMENT_ABUSE,
    BLACKMAIL_TARGET
}

data class WeightedSignalRule(
    val pattern: Regex,
    val category: ThreatCategory,
    val weight: Float,
    val signalDescription: String,
    val isStrongTrigger: Boolean = false,
    val semanticSlot: SemanticSlot? = null
)

interface LanguageThreatPack {
    val language: SupportedLanguage
    val rules: List<WeightedSignalRule>
    val affectionateOrBenignMarkers: List<Regex>
    val negationOrAwarenessMitigators: List<Regex>
    val sarcasmMarkers: List<Regex>
}

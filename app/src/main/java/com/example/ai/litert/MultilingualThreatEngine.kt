package com.example.ai.litert

import android.content.Context
import com.example.ai.AfaanOromoThreatPack
import com.example.ai.AmharicThreatPack
import com.example.ai.EnglishThreatPack
import com.example.ai.LanguageDetectionResult
import com.example.ai.LanguageDetector
import com.example.ai.LanguagePreference
import com.example.ai.LanguageThreatPack
import com.example.ai.LocalizedExplanations
import com.example.ai.RiskLevel
import com.example.ai.SemanticSlot
import com.example.ai.SupportedLanguage
import com.example.ai.TextThreatResult
import com.example.ai.ThreatCategory
import java.io.File
import kotlin.math.max

data class MultilingualClassificationSnapshot(
    val textThreatResult: TextThreatResult,
    val tokenizedInput: TokenizedInput,
    val languageProbabilities: Map<SupportedLanguage, Float>,
    val threatClassProbabilities: Map<ThreatCategory, Float>,
    val inferenceBackend: String
)

/**
 * Modular, 100% offline MultilingualThreatEngine powered by bundled LiteRT (.tflite) models.
 *
 * Architecture:
 * 1. Credential / OTP Privacy Guardrail (skips Telebirr/CBE/OTP verification codes).
 * 2. MultilingualTokenizer (English, Amharic Ge'ez + translit, Afaan Oromo dh/ch/ny/ph/q/x/').
 * 3. LiteRT Model 1 (`multilingual_lang_detector.tflite`): Multi-label sigmoid inference for
 *    single-language and mixed/code-switched detection across [en, am, om].
 * 4. LiteRT Model 2 (`multilingual_threat_classifier.tflite`): 10-class neural threat softmax
 *    fused with cross-lingual semantic slot verification and sarcasm/awareness disambiguation.
 * 5. LocalizedExplanations: Explains findings in the user's selected or detected language.
 */
class MultilingualThreatEngine(
    val tokenizer: MultilingualTokenizer,
    private val languageModelRunner: ThreatModelRunner,
    private val threatModelRunner: ThreatModelRunner,
    private val languagePacks: List<LanguageThreatPack> = listOf(
        EnglishThreatPack,
        AmharicThreatPack,
        AfaanOromoThreatPack
    )
) : AutoCloseable {

    private val falsePositiveOverrides = mutableSetOf<String>()

    val backendSummary: String
        get() = "${languageModelRunner.backendName} + ${threatModelRunner.backendName}"

    fun registerFalsePositive(text: String) {
        val normalized = normalizeText(text)
        if (normalized.length >= 4) {
            falsePositiveOverrides.add(normalized)
        }
    }

    fun clearOverrides() {
        falsePositiveOverrides.clear()
    }

    fun analyze(
        rawText: String,
        languagePreference: LanguagePreference = LanguagePreference.AUTO,
        autoDetectLanguage: Boolean = true,
        manualAnalysisLanguage: LanguagePreference = LanguagePreference.ENGLISH
    ): TextThreatResult = analyzeWithDiagnostics(
        rawText = rawText,
        languagePreference = languagePreference,
        autoDetectLanguage = autoDetectLanguage,
        manualAnalysisLanguage = manualAnalysisLanguage
    ).textThreatResult

    suspend fun analyzeAsync(
        rawText: String,
        languagePreference: LanguagePreference = LanguagePreference.AUTO,
        autoDetectLanguage: Boolean = true,
        manualAnalysisLanguage: LanguagePreference = LanguagePreference.ENGLISH
    ): TextThreatResult = analyzeWithDiagnosticsAsync(
        rawText = rawText,
        languagePreference = languagePreference,
        autoDetectLanguage = autoDetectLanguage,
        manualAnalysisLanguage = manualAnalysisLanguage
    ).textThreatResult

    fun analyzeWithDiagnostics(
        rawText: String,
        languagePreference: LanguagePreference = LanguagePreference.AUTO,
        autoDetectLanguage: Boolean = true,
        manualAnalysisLanguage: LanguagePreference = LanguagePreference.ENGLISH
    ): MultilingualClassificationSnapshot {
        val tokenized = tokenizer.tokenize(rawText)
        val langProbs = languageModelRunner.infer(tokenized.featureVector)
        val threatProbs = threatModelRunner.infer(tokenized.featureVector)
        return buildSnapshot(
            rawText = rawText,
            languagePreference = languagePreference,
            autoDetectLanguage = autoDetectLanguage,
            manualAnalysisLanguage = manualAnalysisLanguage,
            tokenized = tokenized,
            rawLangProbs = langProbs,
            rawThreatProbs = threatProbs
        )
    }

    suspend fun analyzeWithDiagnosticsAsync(
        rawText: String,
        languagePreference: LanguagePreference = LanguagePreference.AUTO,
        autoDetectLanguage: Boolean = true,
        manualAnalysisLanguage: LanguagePreference = LanguagePreference.ENGLISH
    ): MultilingualClassificationSnapshot {
        val tokenized = tokenizer.tokenize(rawText)
        val langProbs = languageModelRunner.inferAsync(tokenized.featureVector)
        val threatProbs = threatModelRunner.inferAsync(tokenized.featureVector)
        return buildSnapshot(
            rawText = rawText,
            languagePreference = languagePreference,
            autoDetectLanguage = autoDetectLanguage,
            manualAnalysisLanguage = manualAnalysisLanguage,
            tokenized = tokenized,
            rawLangProbs = langProbs,
            rawThreatProbs = threatProbs
        )
    }

    private fun buildSnapshot(
        rawText: String,
        languagePreference: LanguagePreference,
        autoDetectLanguage: Boolean,
        manualAnalysisLanguage: LanguagePreference,
        tokenized: TokenizedInput,
        rawLangProbs: FloatArray,
        rawThreatProbs: FloatArray
    ): MultilingualClassificationSnapshot {
        val langProbMap = mapOf(
            SupportedLanguage.ENGLISH to (rawLangProbs.getOrNull(0) ?: 0f),
            SupportedLanguage.AMHARIC to (rawLangProbs.getOrNull(1) ?: 0f),
            SupportedLanguage.AFAAN_OROMO to (rawLangProbs.getOrNull(2) ?: 0f)
        )
        val threatProbMap = THREAT_LABEL_ORDER.indices.associate { idx ->
            THREAT_LABEL_ORDER[idx] to (rawThreatProbs.getOrNull(idx) ?: 0f)
        }

        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            val fallbackLang = LocalizedExplanations.resolveTargetLanguage(
                languagePreference,
                LanguageDetectionResult(SupportedLanguage.ENGLISH, listOf(SupportedLanguage.ENGLISH), false, "English")
            )
            return MultilingualClassificationSnapshot(
                textThreatResult = safeResult(
                    rawText = rawText,
                    detection = LanguageDetectionResult(SupportedLanguage.UNKNOWN, emptyList(), false, "Unknown"),
                    targetLang = fallbackLang,
                    explanation = "No text content provided for analysis."
                ),
                tokenizedInput = tokenized,
                languageProbabilities = langProbMap,
                threatClassProbabilities = threatProbMap,
                inferenceBackend = backendSummary
            )
        }

        val detection = combineLanguageDetection(
            rawText = trimmed,
            tokenized = tokenized,
            langProbs = langProbMap,
            autoDetectLanguage = autoDetectLanguage,
            manualAnalysisLanguage = manualAnalysisLanguage
        )
        val explanationLang = LocalizedExplanations.resolveTargetLanguage(languagePreference, detection)

        // Stage 1: OTP & Banking Credential Privacy Exclusion
        if (containsSensitiveCredentialOrOtp(trimmed)) {
            return MultilingualClassificationSnapshot(
                textThreatResult = TextThreatResult(
                    category = ThreatCategory.SAFE,
                    riskLevel = RiskLevel.LOW,
                    confidenceScore = 0.99f,
                    detectedLanguage = detection.primaryLanguage,
                    languageDetection = detection,
                    explanationLanguage = explanationLang,
                    explanation = LocalizedExplanations.buildCredentialRedactedExplanation(explanationLang),
                    detectedSignals = listOf("Credential/OTP privacy filter triggered"),
                    recommendedActions = listOf("Never share OTP codes or banking PINs with anyone."),
                    isPotentiallyHarmful = false,
                    isUncertain = false,
                    wasRedactedForCredentials = true,
                    modelVersion = MODEL_VERSION,
                    originalText = rawText,
                    indicatorDisclaimer = LocalizedExplanations.buildIndicatorDisclaimer(explanationLang)
                ),
                tokenizedInput = tokenized,
                languageProbabilities = langProbMap,
                threatClassProbabilities = threatProbMap,
                inferenceBackend = backendSummary
            )
        }

        val normalized = tokenized.normalizedText
        if (falsePositiveOverrides.contains(normalized)) {
            return MultilingualClassificationSnapshot(
                textThreatResult = safeResult(
                    rawText = rawText,
                    detection = detection,
                    targetLang = explanationLang,
                    explanation = LocalizedExplanations.buildSafeExplanation(
                        targetLang = explanationLang,
                        affectionateOrHarmless = true,
                        awarenessOrSarcasm = false
                    )
                ),
                tokenizedInput = tokenized,
                languageProbabilities = langProbMap,
                threatClassProbabilities = threatProbMap,
                inferenceBackend = backendSummary
            )
        }

        // Stage 2: Extract LiteRT neural softmax prediction + contextual semantic slot evidence
        val topNeuralThreat = threatProbMap
            .filterKeys { it != ThreatCategory.SAFE }
            .maxByOrNull { it.value }
        val neuralSafeProb = threatProbMap[ThreatCategory.SAFE] ?: 0f
        val neuralHarmfulProb = 1f - neuralSafeProb

        val clauses = normalized.split(Regex("[.!?\\n;]+")).map { it.trim() }.filter { it.isNotEmpty() }
        val slotScores = ThreatCategory.entries
            .filter { it != ThreatCategory.SAFE && it != ThreatCategory.UNCLEAR_HARMFUL }
            .associateWith { 0f }
            .toMutableMap()

        val activeSlots = mutableSetOf<SemanticSlot>()
        val matchedSignals = mutableListOf<String>()
        var affectionateMitigation = 0f
        var awarenessMitigation = 0f
        var sarcasmMitigation = 0f

        for (pack in languagePacks) {
            val langPresent = detection.detectedLanguages.contains(pack.language)
            val langWeight = if (langPresent) 1.12f else 0.95f

            for (rule in pack.rules) {
                val matched = rule.pattern.containsMatchIn(normalized) ||
                    rule.pattern.containsMatchIn(trimmed) ||
                    clauses.any { rule.pattern.containsMatchIn(it) }
                if (matched) {
                    slotScores[rule.category] = (slotScores[rule.category] ?: 0f) + (rule.weight * langWeight)
                    matchedSignals.add("${pack.language.badgeLabel}: ${rule.signalDescription}")
                    if (rule.semanticSlot != null) activeSlots.add(rule.semanticSlot)
                }
            }

            for (benign in pack.affectionateOrBenignMarkers) {
                val hits = benign.findAll(normalized).map { it.value }.distinct().take(3).count()
                if (hits > 0) affectionateMitigation += hits * 0.65f
            }
            for (mitigator in pack.negationOrAwarenessMitigators) {
                val hits = mitigator.findAll(normalized).map { it.value }.distinct().take(3).count()
                if (hits > 0) awarenessMitigation += hits * 0.95f
            }
            for (sarcasm in pack.sarcasmMarkers) {
                val hits = sarcasm.findAll(normalized).map { it.value }.distinct().take(4).count()
                if (hits > 0) sarcasmMitigation += hits * 0.65f
            }
        }

        // Cross-lingual slot composition (handles mixed Amharic+English / Oromo+English blackmail & doxxing)
        if (activeSlots.contains(SemanticSlot.BLACKMAIL_ASSET) &&
            (activeSlots.contains(SemanticSlot.BLACKMAIL_EXPOSURE) ||
                activeSlots.contains(SemanticSlot.EXTORTION_DEMAND) ||
                activeSlots.contains(SemanticSlot.COERCION_ISOLATION))
        ) {
            slotScores[ThreatCategory.BLACKMAIL] = (slotScores[ThreatCategory.BLACKMAIL] ?: 0f) + 1.85f
            matchedSignals.add("Cross-lingual intent: Private media asset + exposure/extortion demand")
        }

        if (activeSlots.contains(SemanticSlot.DOXXING_PRIVATE_INFO) &&
            (activeSlots.contains(SemanticSlot.BLACKMAIL_EXPOSURE) ||
                activeSlots.contains(SemanticSlot.EXTORTION_DEMAND) ||
                activeSlots.contains(SemanticSlot.THREAT_VIOLENCE))
        ) {
            slotScores[ThreatCategory.DOXXING] = (slotScores[ThreatCategory.DOXXING] ?: 0f) + 1.65f
            matchedSignals.add("Cross-lingual intent: Personal data exposure threat (Doxxing)")
        }

        if (activeSlots.contains(SemanticSlot.THREAT_VIOLENCE) && activeSlots.contains(SemanticSlot.SURVEILLANCE_STALKING)) {
            slotScores[ThreatCategory.THREAT] = (slotScores[ThreatCategory.THREAT] ?: 0f) + 0.75f
            slotScores[ThreatCategory.CYBERSTALKING] = (slotScores[ThreatCategory.CYBERSTALKING] ?: 0f) + 0.55f
        }

        val topSlotEntry = slotScores.maxByOrNull { it.value }
        val rawSlotScore = topSlotEntry?.value ?: 0f
        val hasSevereThreatSlot = activeSlots.any { it != SemanticSlot.HARASSMENT_ABUSE }

        // Fuse LiteRT neural output + contextual semantic evidence
        val strongNeuralSignal = neuralHarmfulProb >= 0.72f &&
            (topNeuralThreat?.value ?: 0f) >= 0.58f &&
            awarenessMitigation < 0.9f &&
            !(affectionateMitigation >= 1.2f && rawSlotScore <= 0f) &&
            !(!hasSevereThreatSlot && sarcasmMitigation >= 1.2f && rawSlotScore <= 2.3f)

        val hasBenignOrMitigatingContext = affectionateMitigation > 0f || awarenessMitigation > 0f || sarcasmMitigation > 0f
        val recognizedWholeWords = tokenized.words.count { word ->
            tokenized.matchedVocabTokens.contains("w:$word")
        }
        val lowConfidenceUnrecognizedLocal = rawSlotScore <= 0f &&
            !strongNeuralSignal &&
            !hasBenignOrMitigatingContext &&
            tokenized.words.size >= 2 &&
            recognizedWholeWords == 0 &&
            detection.primaryLanguage != SupportedLanguage.ENGLISH

        val borderlineUnclearNeural = rawSlotScore <= 0f &&
            !strongNeuralSignal &&
            !hasBenignOrMitigatingContext &&
            neuralHarmfulProb in 0.42f..0.71f

        if (lowConfidenceUnrecognizedLocal || borderlineUnclearNeural) {
            val isBorderlineHarmful = neuralHarmfulProb >= 0.42f
            val unclearResult = TextThreatResult(
                category = ThreatCategory.UNCLEAR_HARMFUL,
                riskLevel = if (neuralHarmfulProb >= 0.50f) RiskLevel.MEDIUM else RiskLevel.LOW,
                confidenceScore = (if (isBorderlineHarmful) neuralHarmfulProb else 0.35f).coerceIn(0.20f, 0.65f),
                detectedLanguage = detection.primaryLanguage,
                languageDetection = detection,
                explanationLanguage = explanationLang,
                explanation = LocalizedExplanations.buildLowConfidenceLocalLanguageExplanation(
                    targetLang = explanationLang,
                    detectedLanguages = detection.detectedLanguages
                ),
                detectedSignals = listOf("Low confidence / unrecognized local-language phrasing"),
                recommendedActions = LocalizedExplanations.buildRecommendedActions(
                    targetLang = explanationLang,
                    category = ThreatCategory.UNCLEAR_HARMFUL,
                    riskLevel = if (neuralHarmfulProb >= 0.50f) RiskLevel.MEDIUM else RiskLevel.LOW
                ),
                isPotentiallyHarmful = isBorderlineHarmful,
                isUncertain = true,
                modelVersion = MODEL_VERSION,
                originalText = rawText,
                indicatorDisclaimer = LocalizedExplanations.buildIndicatorDisclaimer(explanationLang)
            )
            return MultilingualClassificationSnapshot(
                textThreatResult = unclearResult,
                tokenizedInput = tokenized,
                languageProbabilities = langProbMap,
                threatClassProbabilities = threatProbMap,
                inferenceBackend = backendSummary
            )
        }

        val suppressedByContext = when {
            awarenessMitigation >= 0.9f -> true
            rawSlotScore <= 0f && !strongNeuralSignal -> true
            !hasSevereThreatSlot && (affectionateMitigation + sarcasmMitigation) >= max(rawSlotScore, 2.2f) * 0.80f -> true
            else -> false
        }

        if (suppressedByContext) {
            return MultilingualClassificationSnapshot(
                textThreatResult = safeResult(
                    rawText = rawText,
                    detection = detection,
                    targetLang = explanationLang,
                    explanation = LocalizedExplanations.buildSafeExplanation(
                        targetLang = explanationLang,
                        affectionateOrHarmless = affectionateMitigation > 0f,
                        awarenessOrSarcasm = awarenessMitigation > 0f || sarcasmMitigation > 0f
                    )
                ),
                tokenizedInput = tokenized,
                languageProbabilities = langProbMap,
                threatClassProbabilities = threatProbMap,
                inferenceBackend = backendSummary
            )
        }

        // Resolve category (respecting blackmail/doxxing composition & LiteRT neural prediction)
        val blackmailScore = slotScores[ThreatCategory.BLACKMAIL] ?: 0f
        val doxxingScore = slotScores[ThreatCategory.DOXXING] ?: 0f
        val threatScore = slotScores[ThreatCategory.THREAT] ?: 0f

        val finalCategory = when {
            blackmailScore >= 1.8f && blackmailScore >= doxxingScore -> ThreatCategory.BLACKMAIL
            doxxingScore >= 1.8f && doxxingScore >= threatScore -> ThreatCategory.DOXXING
            rawSlotScore > 0f && topSlotEntry != null -> topSlotEntry.key
            topNeuralThreat != null -> topNeuralThreat.key
            else -> ThreatCategory.MANIPULATIVE
        }

        val neuralCategoryProb = threatProbMap[finalCategory] ?: (topNeuralThreat?.value ?: 0f)
        val totalMitigation = if (hasSevereThreatSlot) {
            (sarcasmMitigation * 0.40f) + (affectionateMitigation * 0.25f)
        } else {
            affectionateMitigation + sarcasmMitigation
        }
        val slotCalibrated = sigmoid((rawSlotScore - totalMitigation) - 1.05f)
        val fusedConfidence = ((0.60f * max(neuralHarmfulProb, neuralCategoryProb)) + (0.40f * slotCalibrated))
            .coerceIn(0.46f, 0.99f)

        val isCompoundEmergency =
            (activeSlots.contains(SemanticSlot.THREAT_VIOLENCE) &&
                (activeSlots.contains(SemanticSlot.SURVEILLANCE_STALKING) ||
                    activeSlots.contains(SemanticSlot.BLACKMAIL_EXPOSURE) ||
                    activeSlots.contains(SemanticSlot.DOXXING_PRIVATE_INFO) ||
                    activeSlots.contains(SemanticSlot.EXTORTION_DEMAND))) ||
                (activeSlots.contains(SemanticSlot.BLACKMAIL_ASSET) &&
                    activeSlots.contains(SemanticSlot.BLACKMAIL_EXPOSURE) &&
                    activeSlots.contains(SemanticSlot.EXTORTION_DEMAND) &&
                    activeSlots.contains(SemanticSlot.COERCION_ISOLATION))

        val riskLevel = when {
            isCompoundEmergency && fusedConfidence >= 0.72f -> RiskLevel.CRITICAL
            fusedConfidence >= 0.72f || (hasSevereThreatSlot && fusedConfidence >= 0.60f) -> RiskLevel.HIGH
            fusedConfidence >= 0.50f -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }

        val isUncertain = fusedConfidence in 0.46f..0.68f
        val allSignals = buildList {
            add("LiteRT(${finalCategory.jsonKey}=${(neuralCategoryProb * 100).toInt()}%, tokens=${tokenized.matchedVocabTokens.size})")
            addAll(matchedSignals)
        }.distinct().take(6)

        val explanation = LocalizedExplanations.buildExplanation(
            targetLang = explanationLang,
            category = finalCategory,
            riskLevel = riskLevel,
            detection = detection,
            isUncertain = isUncertain,
            signalCount = allSignals.size
        )

        val actions = LocalizedExplanations.buildRecommendedActions(
            targetLang = explanationLang,
            category = finalCategory,
            riskLevel = riskLevel
        )

        val result = TextThreatResult(
            category = finalCategory,
            riskLevel = riskLevel,
            confidenceScore = fusedConfidence,
            detectedLanguage = detection.primaryLanguage,
            languageDetection = detection,
            explanationLanguage = explanationLang,
            explanation = explanation,
            detectedSignals = allSignals,
            recommendedActions = actions,
            isPotentiallyHarmful = riskLevel != RiskLevel.LOW || fusedConfidence >= 0.50f,
            isUncertain = isUncertain,
            modelVersion = MODEL_VERSION,
            originalText = rawText,
            indicatorDisclaimer = LocalizedExplanations.buildIndicatorDisclaimer(explanationLang)
        )

        return MultilingualClassificationSnapshot(
            textThreatResult = result,
            tokenizedInput = tokenized,
            languageProbabilities = langProbMap,
            threatClassProbabilities = threatProbMap,
            inferenceBackend = backendSummary
        )
    }

    /**
     * Identifies English, Amharic (Ethiopic Ge'ez script and Latin transliteration), and
     * Afaan Oromo (lexicon and Oromo orthography: dh, ch, ny, ph, q, x, and glottal apostrophes),
     * including code-switched / mixed-language strings, using 100% on-device heuristics.
     */
    fun detectLanguage(
        rawText: String,
        autoDetectLanguage: Boolean = true,
        manualAnalysisLanguage: LanguagePreference = LanguagePreference.ENGLISH
    ): LanguageDetectionResult {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return LanguageDetectionResult(
                primaryLanguage = SupportedLanguage.UNKNOWN,
                detectedLanguages = emptyList(),
                isCodeSwitched = false,
                displayLabel = SupportedLanguage.UNKNOWN.displayName
            )
        }

        val heuristic = detectLanguageByHeuristics(trimmed)
        if (!autoDetectLanguage && manualAnalysisLanguage != LanguagePreference.AUTO) {
            val forced = when (manualAnalysisLanguage) {
                LanguagePreference.AMHARIC -> SupportedLanguage.AMHARIC
                LanguagePreference.AFAAN_OROMO -> SupportedLanguage.AFAAN_OROMO
                else -> SupportedLanguage.ENGLISH
            }
            val combined = (listOf(forced) + heuristic.detectedLanguages.filter { it != SupportedLanguage.UNKNOWN })
                .distinct()
            val isMixed = combined.size > 1
            val label = if (isMixed) {
                "${combined.joinToString(" + ") { shortLangName(it) }} (Manual: ${shortLangName(forced)})"
            } else {
                "${shortLangName(forced)} (Manual)"
            }
            return LanguageDetectionResult(
                primaryLanguage = forced,
                detectedLanguages = combined,
                isCodeSwitched = isMixed,
                displayLabel = label
            )
        }

        return heuristic
    }

    private fun detectLanguageByHeuristics(text: String): LanguageDetectionResult {
        val ethiopicCount = text.count { isEthiopicChar(it) }
        val normalized = normalizeApostrophes(text).lowercase()
        val letterTokens = normalized
            .split(TOKEN_SPLIT_REGEX)
            .map { it.trim('\'', '-', '_') }
            .filter { tok -> tok.isNotBlank() && tok.any { ch -> ch.isLetter() } }

        if (ethiopicCount == 0 && letterTokens.isEmpty()) {
            return LanguageDetectionResult(
                primaryLanguage = SupportedLanguage.UNKNOWN,
                detectedLanguages = emptyList(),
                isCodeSwitched = false,
                displayLabel = SupportedLanguage.UNKNOWN.displayName
            )
        }

        val latinTokens = letterTokens.filter { tok -> tok.none { isEthiopicChar(it) } }

        var amharicScore = when {
            ethiopicCount >= 3 -> 2.2f + (ethiopicCount * 0.45f)
            ethiopicCount == 2 -> 2.2f
            ethiopicCount == 1 -> 1.8f
            else -> 0f
        }
        var oromoScore = 0f
        var englishScore = 0f

        for (token in latinTokens) {
            val basePossessive = if (token.endsWith("'s") && token.length > 3) {
                token.dropLast(2)
            } else {
                token
            }
            val isEnglishContraction = ENGLISH_CONTRACTIONS.contains(token) ||
                ENGLISH_CONTRACTION_SUFFIXES.any { suffix ->
                    token.endsWith(suffix) && token.length > suffix.length + 1
                }
            val isEnglishLexicon = ENGLISH_MARKERS.contains(token) || ENGLISH_MARKERS.contains(basePossessive)
            val isAmharicTranslit = TRANSLITERATED_AMHARIC_MARKERS.contains(token) ||
                AMHARIC_TRANSLIT_SUFFIXES.any { suffix ->
                    token.endsWith(suffix) && token.length > suffix.length + 2
                }
            val isOromoLexicon = OROMO_MARKERS.contains(token)
            val isNeutral = NEUTRAL_SHARED_TOKENS.contains(token)

            if (isAmharicTranslit && !isEnglishLexicon && !isEnglishContraction) {
                amharicScore += 2.2f
            }

            val oromoOrthoBoost = if (!isEnglishLexicon && !isEnglishContraction && !isAmharicTranslit && !isNeutral) {
                computeOromoOrthographicScore(token)
            } else {
                0f
            }

            if (isOromoLexicon) {
                oromoScore += when {
                    token == "sin" -> 1.2f
                    token.length <= 3 -> 1.5f
                    else -> 2.2f
                }
            } else if (oromoOrthoBoost > 0f) {
                oromoScore += oromoOrthoBoost
            }

            when {
                isEnglishContraction -> englishScore += 2.2f
                isEnglishLexicon -> englishScore += if (token.length <= 2) 1.15f else 1.65f
                !isOromoLexicon && !isAmharicTranslit && !isNeutral && oromoOrthoBoost == 0f -> {
                    val hasEnglishSuffix = ENGLISH_MORPHOLOGY_SUFFIXES.any { suffix ->
                        token.endsWith(suffix) && token.length >= suffix.length + 3
                    }
                    if (hasEnglishSuffix) {
                        englishScore += 1.0f
                    } else if (token.length >= 3 && token.all { it in 'a'..'z' }) {
                        englishScore += 0.35f
                    }
                }
            }
        }

        val detected = mutableListOf<Pair<SupportedLanguage, Float>>()
        if (amharicScore >= 1.8f) {
            detected.add(SupportedLanguage.AMHARIC to amharicScore)
        }
        if (oromoScore >= 2.0f) {
            detected.add(SupportedLanguage.AFAAN_OROMO to oromoScore)
        }
        val englishThresholdMet = englishScore >= 2.0f ||
            (englishScore >= 1.6f && letterTokens.size <= 3) ||
            (englishScore >= 1.6f && amharicScore < 1.8f && oromoScore < 2.0f)
        if (englishThresholdMet) {
            detected.add(SupportedLanguage.ENGLISH to englishScore)
        }

        if (detected.isEmpty()) {
            val fallback = when {
                ethiopicCount > 0 -> SupportedLanguage.AMHARIC
                oromoScore > englishScore -> SupportedLanguage.AFAAN_OROMO
                latinTokens.isNotEmpty() -> SupportedLanguage.ENGLISH
                else -> SupportedLanguage.UNKNOWN
            }
            val list = if (fallback == SupportedLanguage.UNKNOWN) emptyList() else listOf(fallback)
            return LanguageDetectionResult(
                primaryLanguage = fallback,
                detectedLanguages = list,
                isCodeSwitched = false,
                displayLabel = shortLangName(fallback)
            )
        }

        val sorted = detected.sortedByDescending { it.second }.map { it.first }
        val primary = sorted.first()
        val isMixed = sorted.size > 1
        val label = if (isMixed) {
            sorted.joinToString(" + ") { shortLangName(it) } + " (Code-Switched)"
        } else {
            shortLangName(primary)
        }

        return LanguageDetectionResult(
            primaryLanguage = primary,
            detectedLanguages = sorted,
            isCodeSwitched = isMixed,
            displayLabel = label
        )
    }

    private fun computeOromoOrthographicScore(token: String): Float {
        if (token.length < 3) return 0f
        var score = 0f

        // Oromo glottal stop (hudhaa) inside alphabetic words (English contractions already excluded)
        if (token.contains('\'') && !token.endsWith("'s") && token.any { it.isLetter() }) {
            score += 1.9f
        }

        // Oromo ejective 'q' not followed by 'u' (English 'q' is almost always 'qu')
        if (OROMO_Q_REGEX.containsMatchIn(token)) {
            score += 1.5f
        }

        // Distinctive Oromo digraphs: dh, ny, -chuu/-chu, and ph (excluding English ph- words)
        val hasPhInOromo = token.contains("ph") && !ENGLISH_PH_EXCEPTIONS.contains(token)
        val hasOromoCh = token.endsWith("chuu") || token.endsWith("chu") || token.startsWith("choph")
        if (token.contains("dh") || token.contains("ny") || hasPhInOromo || hasOromoCh) {
            score += 1.2f
        }

        // Oromo ejective 'x' (initial x- or geminated/medial -xx- / saaxila)
        if (token.startsWith("x") && token != "xray" && token != "xbox") {
            score += 1.1f
        } else if (token.contains("xx") || token.contains("aax")) {
            score += 1.1f
        }

        // Oromo geminated long-vowel endings (-uu, -ii, -aa, -ee, -oo)
        if (token.length >= 4 && !ENGLISH_LONG_VOWEL_EXCEPTIONS.contains(token)) {
            if (token.endsWith("uu") || token.endsWith("ii") || token.endsWith("aa") ||
                token.endsWith("ee") || token.endsWith("oo")
            ) {
                score += 1.0f
            }
        }

        return score
    }

    /**
     * Fuses multi-label LiteRT language probabilities `[en, am, om]` with on-device heuristics
     * from [detectLanguage] so both trained and unseen code-switched utterances accurately report
     * all active languages.
     */
    private fun combineLanguageDetection(
        rawText: String,
        tokenized: TokenizedInput,
        langProbs: Map<SupportedLanguage, Float>,
        autoDetectLanguage: Boolean,
        manualAnalysisLanguage: LanguagePreference
    ): LanguageDetectionResult {
        val heuristic = detectLanguage(
            rawText = rawText,
            autoDetectLanguage = autoDetectLanguage,
            manualAnalysisLanguage = manualAnalysisLanguage
        )
        if (!autoDetectLanguage && manualAnalysisLanguage != LanguagePreference.AUTO) {
            return heuristic
        }

        val combinedScores = linkedMapOf(
            SupportedLanguage.AMHARIC to (
                (langProbs[SupportedLanguage.AMHARIC] ?: 0f) +
                    if (tokenized.ethiopicCharCount >= 2 || heuristic.detectedLanguages.contains(SupportedLanguage.AMHARIC)) 0.45f else 0f
                ),
            SupportedLanguage.AFAAN_OROMO to (
                (langProbs[SupportedLanguage.AFAAN_OROMO] ?: 0f) +
                    if (tokenized.oromoOrthographicWordCount >= 1 || heuristic.detectedLanguages.contains(SupportedLanguage.AFAAN_OROMO)) 0.45f else 0f
                ),
            SupportedLanguage.ENGLISH to (
                (langProbs[SupportedLanguage.ENGLISH] ?: 0f) +
                    if (heuristic.detectedLanguages.contains(SupportedLanguage.ENGLISH)) 0.45f else 0f
                )
        )

        val active = combinedScores.entries
            .filter { it.value >= 0.65f }
            .sortedByDescending { it.value }
            .map { it.key }

        if (active.isEmpty()) return heuristic

        val primary = if (heuristic.detectedLanguages.isNotEmpty() && heuristic.detectedLanguages.first() in active) {
            heuristic.detectedLanguages.first()
        } else {
            active.first()
        }
        val orderedActive = (listOf(primary) + active + heuristic.detectedLanguages).distinct()
            .filter { it != SupportedLanguage.UNKNOWN }
        val isMixed = orderedActive.size > 1
        val displayLabel = if (isMixed) {
            orderedActive.joinToString(" + ") { shortLangName(it) } + " (Code-Switched)"
        } else {
            shortLangName(primary)
        }

        return LanguageDetectionResult(
            primaryLanguage = primary,
            detectedLanguages = orderedActive,
            isCodeSwitched = isMixed,
            displayLabel = displayLabel
        )
    }

    private fun isEthiopicChar(ch: Char): Boolean =
        ch.code in 0x1200..0x137F || ch.code in 0x1380..0x139F || ch.code in 0x2D80..0x2DDF

    private fun normalizeApostrophes(input: String): String =
        input.replace('’', '\'').replace('‘', '\'').replace('`', '\'').replace('ʼ', '\'')

    private fun shortLangName(lang: SupportedLanguage): String = when (lang) {
        SupportedLanguage.ENGLISH -> "English"
        SupportedLanguage.AMHARIC -> "Amharic"
        SupportedLanguage.AFAAN_OROMO -> "Afaan Oromo"
        SupportedLanguage.UNKNOWN -> "Unknown"
    }

    private fun safeResult(
        rawText: String,
        detection: LanguageDetectionResult,
        targetLang: SupportedLanguage,
        explanation: String
    ): TextThreatResult = TextThreatResult(
        category = ThreatCategory.SAFE,
        riskLevel = RiskLevel.LOW,
        confidenceScore = 0.93f,
        detectedLanguage = detection.primaryLanguage,
        languageDetection = detection,
        explanationLanguage = targetLang,
        explanation = explanation,
        detectedSignals = emptyList(),
        recommendedActions = listOf("No action required. Stay alert and keep privacy controls updated."),
        isPotentiallyHarmful = false,
        isUncertain = false,
        modelVersion = MODEL_VERSION,
        originalText = rawText,
        indicatorDisclaimer = LocalizedExplanations.buildIndicatorDisclaimer(targetLang)
    )

    private fun containsSensitiveCredentialOrOtp(text: String): Boolean {
        val lower = LanguageDetector.normalizeApostrophes(text).lowercase()
        val hasOtpWord = Regex("\\b(otp|verification code|one[- ]time password|auth code|2fa|pin code|cvv|passcode)\\b")
            .containsMatchIn(lower) ||
            text.contains("የማረጋገጫ ኮድ") ||
            lower.contains("koodii mirkaneessaa")
        val hasDigits = Regex("\\b\\d{4,8}\\b").containsMatchIn(text)
        val hasBalanceOrTxnDigits = Regex("\\b\\d+([.,]\\d{2})?\\s*(etb|birr)\\b").containsMatchIn(lower) ||
            Regex("\\b(balance|credited|debited)\\s*:?\\s*\\d+").containsMatchIn(lower)
        val hasBankName = Regex("\\b(telebirr|cbe|dashen|awash|abyssinia|mpesa|bank|baankii)\\b").containsMatchIn(lower)
        val hasSecretFieldWithValue = Regex("\\b(pin|password|passcode|iccitii)\\b").containsMatchIn(lower) && hasDigits
        return (hasOtpWord && hasDigits) ||
            (hasBankName && (hasBalanceOrTxnDigits || hasSecretFieldWithValue))
    }

    private fun normalizeText(input: String): String =
        LanguageDetector.normalizeApostrophes(input)
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun sigmoid(x: Float): Float = (1f / (1f + kotlin.math.exp(-x)))

    override fun close() {
        runCatching { languageModelRunner.close() }
        runCatching { threatModelRunner.close() }
    }

    companion object {
        const val LANG_MODEL_ASSET = "multilingual_lang_detector.tflite"
        const val THREAT_MODEL_ASSET = "multilingual_threat_classifier.tflite"
        const val MODEL_VERSION = "SafeHer-LiteRT-Multilingual-v2.3"

        val THREAT_LABEL_ORDER = listOf(
            ThreatCategory.SAFE,
            ThreatCategory.HARASSMENT,
            ThreatCategory.THREAT,
            ThreatCategory.BLACKMAIL,
            ThreatCategory.CYBERSTALKING,
            ThreatCategory.SEXUAL_HARASSMENT,
            ThreatCategory.COERCION,
            ThreatCategory.IMPERSONATION,
            ThreatCategory.DOXXING,
            ThreatCategory.MANIPULATIVE
        )

        private val TOKEN_SPLIT_REGEX = Regex("[\\s,.!?;:\"()\\[\\]{}/\\\\]+")
        private val OROMO_Q_REGEX = Regex("q[aeio]")

        private val OROMO_MARKERS = setOf(
            "akkam", "maal", "ani", "ati", "isin", "nuti", "isaan", "kee", "kankee", "keessan",
            "kooti", "koo", "hin", "yoo", "qaba", "qabdu", "jira", "jirtu", "jirti", "dhuf",
            "dhufne", "dhufte", "deem", "deemi", "ergi", "ergine", "qarshii", "maallaqa",
            "suuraa", "viidiyoo", "ajjeesa", "hordofa", "arrabs", "arrabsoo", "sodaachis",
            "doorsis", "doorsisaa", "doorsisuu", "maxxansa", "jaalladha", "sin", "nan", "siif",
            "naaf", "galatoomi", "nagaa", "nagaan", "baga", "didde", "saalqunnamtii", "badi",
            "dhoksa", "halkan", "ganama", "har'a", "bor", "iccitii", "maatii", "teessoo",
            "bilbila", "bilbilaa", "lakkoofsa", "eenyummaa", "rukuta", "miidha", "miidhaa",
            "balleessa", "lubbuu", "duuta", "dhiiga", "baasa", "saaxila", "callisi", "gowwaa",
            "fokkisaa", "saree", "jibba", "qullaa", "qaama", "agarsiisi", "dirqama", "filannoo",
            "gaabbita", "namatti", "himin", "bakka", "mana", "duuba", "dhokachuu", "dandeessu",
            "hunda", "hundaa", "hundatti", "hima", "maqaa", "keetiin", "akaawuntii", "baneera",
            "poolisii", "baankii", "irraan", "irratti", "uummataaf", "qoosaadha", "qoosaa",
            "hubannoo", "obboleettii", "ooli", "buli", "baay'ee", "ta'e", "ta'a", "ta'u",
            "mi'a", "dhiifama", "dhugaa", "barnoota", "oduu", "qorannoo", "nyaphaa", "chophii",
            "xiqqaadha", "sharmuuxa", "xuraawaa", "doofaa", "koottu", "kophaa", "kaffali",
            "interneetii", "godha", "godhi", "fakkii", "beeka", "beekta", "waliin", "asii",
            "keessa", "garuu", "malee", "akka", "kana", "sun", "kun", "yeroo", "guyyaa",
            "namni", "nama", "dubbii", "hojii", "argattu", "dhiisu", "kenni", "eegaan",
            "sirraan", "keetti", "haaraa", "haadha", "abbaa", "gaarii", "hamaa", "rakkoo",
            "gargaarsa", "qopheessinee", "xumurtanii", "waan", "jirruuf", "ittisa", "uumuuf",
            "qophaa'e", "nyaata", "jaalala", "ayyaana", "fi", "ti", "si"
        )

        private val ENGLISH_MARKERS = setOf(
            "i", "you", "your", "yours", "we", "our", "they", "their", "he", "she", "it", "its",
            "me", "my", "him", "her", "us", "them", "the", "a", "an", "is", "am", "are", "was",
            "were", "be", "been", "being", "have", "has", "had", "do", "does", "did", "will",
            "would", "shall", "should", "can", "could", "may", "might", "must", "if", "unless",
            "or", "and", "but", "because", "so", "that", "this", "these", "those", "what",
            "where", "when", "who", "why", "how", "not", "no", "yes", "never", "for", "from",
            "with", "without", "about", "to", "of", "in", "on", "at", "by", "into", "onto",
            "send", "money", "cash", "pay", "transfer", "photo", "photos", "picture", "pictures",
            "video", "videos", "nudes", "private", "leak", "post", "online", "share", "publish",
            "upload", "expose", "kill", "hurt", "harm", "watch", "follow", "track", "know",
            "live", "home", "address", "phone", "number", "workplace", "location", "block",
            "ignore", "call", "police", "family", "everyone", "everybody", "everywhere", "tonight",
            "now", "right", "today", "tomorrow", "good", "morning", "night", "love", "miss",
            "friend", "sister", "safe", "help", "report", "please", "stop", "text", "message",
            "secret", "trust", "delete", "stupid", "ugly", "worthless", "shut", "die", "account",
            "profile", "verify", "password", "code", "notes", "library", "meet", "group", "study",
            "research", "awareness", "prevent", "harassment", "support", "survivors", "sweetheart",
            "cake", "homework", "hello", "hi", "thanks", "thank", "sorry", "going", "want",
            "need", "make", "tell", "say", "there", "here", "again", "badly", "outside", "alone",
            "nobody", "believe", "acting", "shy", "body", "show", "suspended", "security", "eat",
            "finish", "much", "stay", "up", "hope", "biology", "lecture", "around"
        )

        private val ENGLISH_CONTRACTIONS = setOf(
            "don't", "dont", "won't", "wont", "can't", "cant", "didn't", "didnt", "isn't",
            "aren't", "wasn't", "weren't", "couldn't", "wouldn't", "shouldn't", "doesn't",
            "hasn't", "haven't", "hadn't", "i'm", "i'll", "i've", "i'd", "you're", "you'll",
            "you've", "you'd", "we're", "we'll", "we've", "they're", "they'll", "they've",
            "it's", "that's", "what's", "here's", "there's", "let's", "she's", "he's"
        )

        private val ENGLISH_CONTRACTION_SUFFIXES = listOf("n't", "'ll", "'re", "'ve", "'m", "'d")

        private val ENGLISH_MORPHOLOGY_SUFFIXES = listOf(
            "tion", "sion", "ment", "ness", "able", "ible", "ing", "ful", "less", "ally", "ily"
        )

        private val TRANSLITERATED_AMHARIC_MARKERS = setOf(
            "selam", "endemin", "egedilshalehu", "gedilshalehu", "ilekewalehu", "foton",
            "genzeb", "asadedshalehu", "ekettelshalehu", "sidib", "masferariya",
            "ewedishalehu", "ameseginalehu", "tadiya", "kalseteshign", "kalmentash",
            "ayzosh", "betam", "dehna", "yikerta", "konjo", "minew", "anchi", "ante",
            "zare", "nege", "ishi", "nesh", "neh", "ewedshalehu", "tew"
        )

        private val AMHARIC_TRANSLIT_SUFFIXES = listOf("shalehu", "walehu", "alehu", "eshign", "achihu")

        private val NEUTRAL_SHARED_TOKENS = setOf(
            "birr", "etb", "telebirr", "cbe", "otp", "2fa", "sms", "ok", "okay",
            "haha", "hahaha", "lol", "lmao", "jk", "pm", "am"
        )

        private val ENGLISH_PH_EXCEPTIONS = setOf(
            "photo", "photos", "phone", "phones", "graph", "graphs", "phase", "alpha",
            "dolphin", "sphere", "physics", "physical", "nephew", "orphan", "trophy",
            "elephant", "alphabet", "phrase", "paragraph", "biography", "atmosphere"
        )

        private val ENGLISH_LONG_VOWEL_EXCEPTIONS = setOf(
            "tree", "free", "see", "agree", "degree", "coffee", "cookie", "bamboo", "tattoo",
            "shampoo", "kangaroo", "igloo", "voodoo", "zoo", "boo", "too", "goo", "moo",
            "knee", "three", "flee", "committee", "employee", "guarantee", "referee"
        )

        fun fromContext(context: Context): MultilingualThreatEngine {
            val tokenizer = MultilingualTokenizer.fromAssets(context.assets)
            val langRunner = LiteRtCompiledModelRunner(context, LANG_MODEL_ASSET, tokenizer.vocabSize)
            val threatRunner = LiteRtCompiledModelRunner(context, THREAT_MODEL_ASSET, tokenizer.vocabSize)
            return MultilingualThreatEngine(tokenizer, langRunner, threatRunner)
        }

        fun fromBundledFiles(): MultilingualThreatEngine {
            val tokenizer = MultilingualTokenizer.fromFileCandidates()
            val langFile = locateAssetFile(LANG_MODEL_ASSET)
            val threatFile = locateAssetFile(THREAT_MODEL_ASSET)
            return MultilingualThreatEngine(
                tokenizer = tokenizer,
                languageModelRunner = JvmFlatBufferRunner(langFile),
                threatModelRunner = JvmFlatBufferRunner(threatFile)
            )
        }

        private fun locateAssetFile(name: String): File {
            val candidates = listOf(
                File("app/src/main/assets/$name"),
                File("src/main/assets/$name")
            )
            return candidates.firstOrNull { it.isFile }
                ?: error("Could not locate bundled LiteRT model asset: $name")
        }
    }
}

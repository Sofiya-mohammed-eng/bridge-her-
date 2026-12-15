package com.example.ai

import android.content.Context
import com.example.data.local.SuppressedRuleEntity
import com.example.security.Sha256Integrity
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class LexiconRuleJson(
    val id: String,
    val category: String,
    val slot: String? = null,
    val pattern: String,
    val weight: Float,
    val requiresCoSignal: Boolean = false,
    val isStrongTrigger: Boolean = false,
    val signalDescription: String
)

@Serializable
data class ContextGuardsJson(
    val negation: List<String> = emptyList(),
    val quotesOrAwareness: List<String> = emptyList(),
    val idiomOrSong: List<String> = emptyList(),
    val affectionateOrBanter: List<String> = emptyList()
)

@Serializable
data class LanguageLexiconJson(
    val language: String,
    val rules: List<LexiconRuleJson> = emptyList(),
    val contextGuards: ContextGuardsJson = ContextGuardsJson()
)

private data class CompiledRule(
    val id: String,
    val language: SupportedLanguage,
    val category: ThreatCategory,
    val slot: SemanticSlot?,
    val regex: Regex,
    val weight: Float,
    val requiresCoSignal: Boolean,
    val isStrongTrigger: Boolean,
    val signalDescription: String
)

private data class CompiledLexicon(
    val language: SupportedLanguage,
    val fileName: String,
    val rules: List<CompiledRule>,
    val negationPhrases: List<String>,
    val quoteAwarenessPhrases: List<String>,
    val idiomSongPhrases: List<String>,
    val banterAffectionPhrases: List<String>
)

/**
 * Deterministic, editable-lexicon rule-based threat engine supporting English, Amharic
 * (Ge'ez script and romanized), Afaan Oromoo (with single/double letter equivalence), and
 * code-switched text.
 *
 * Scoring specification:
 * - Sum rule weights per category.
 * - Score < 3: SAFE/LOW (show nothing to the user).
 * - Score 3..5: MEDIUM risk.
 * - Score >= 6: HIGH risk.
 * - +1 if same sender repeats within 24h.
 * - Mild insults score 0 alone, +1 with other signals. Strong insults score 3 (MEDIUM).
 * - Coercive control scores 1 each (needs 2+ signals, max MEDIUM).
 * - Guards (score x0): Negation (Amharic "አል…ም" on the same verb; Oromo "hin" + verb),
 *   reported speech quotes ("ዛቻ ደርሶብኛል", "he told me"), and user's own outgoing text.
 */
class RuleBasedThreatEngine(
    context: Context? = null
) {
    private val appContext: Context? = context?.applicationContext ?: context
    private val lexicons: List<CompiledLexicon> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        loadLexicons(appContext)
    }
    private val suppressedPhraseHashes = ConcurrentHashMap.newKeySet<String>()
    private val suppressedSenderKeys = ConcurrentHashMap.newKeySet<String>()
    private val senderHistoryTimestamps = ConcurrentHashMap<String, MutableList<Long>>()
    private val senderThreatHistory = ConcurrentHashMap<String, MutableList<SenderThreatEvent>>()

    data class SenderThreatEvent(
        val timestampMs: Long,
        val category: ThreatCategory,
        val riskLevel: RiskLevel,
        val score: Float
    )

    fun registerFalsePositive(text: String) {
        val normalized = normalizeText(text)
        if (normalized.length >= 4) {
            suppressedPhraseHashes.add(Sha256Integrity.digestHex(normalized.toByteArray(Charsets.UTF_8)))
        }
    }

    fun registerSuppressedSender(sourcePackage: String, senderLabel: String) {
        val cleanSender = senderLabel.trim().lowercase()
        if (cleanSender.isNotBlank() && cleanSender != "unknown sender" && cleanSender != "on-screen message") {
            suppressedSenderKeys.add("${sourcePackage.trim().lowercase()}|$cleanSender")
        }
    }

    fun loadPersistedSuppressions(rules: List<SuppressedRuleEntity>) {
        rules.forEach { rule ->
            when (rule.ruleType) {
                "PHRASE" -> if (rule.normalizedTextHash.isNotBlank()) {
                    suppressedPhraseHashes.add(rule.normalizedTextHash)
                }
                "SENDER" -> if (rule.senderKey.isNotBlank()) {
                    suppressedSenderKeys.add(rule.senderKey)
                }
            }
        }
    }

    fun clearOverrides() {
        suppressedPhraseHashes.clear()
        suppressedSenderKeys.clear()
        senderHistoryTimestamps.clear()
        senderThreatHistory.clear()
    }

    fun getPriorThreatEvents(key: String, now: Long = System.currentTimeMillis(), windowMs: Long = 48 * 3600 * 1000L): List<SenderThreatEvent> {
        if (key.isBlank() || key.contains("unknown") || key.contains("active screen")) return emptyList()
        val list = senderThreatHistory[key] ?: return emptyList()
        val cutoff = now - windowMs
        return synchronized(list) {
            list.filter { it.timestampMs >= cutoff }
        }
    }

    fun recordSenderThreatEvent(key: String, category: ThreatCategory, risk: RiskLevel, score: Float, now: Long = System.currentTimeMillis()) {
        if (key.isBlank() || key.contains("unknown") || key.contains("active screen")) return
        val list = senderThreatHistory.computeIfAbsent(key) { mutableListOf() }
        val cutoff = now - 72 * 3600 * 1000L
        synchronized(list) {
            list.removeAll { it.timestampMs < cutoff }
            list.add(SenderThreatEvent(now, category, risk, score))
        }
    }

    fun isSuppressed(rawText: String, sourcePackage: String = "", senderLabel: String = ""): Boolean {
        val normalized = normalizeText(rawText)
        if (normalized.isEmpty()) return false
        val hash = Sha256Integrity.digestHex(normalized.toByteArray(Charsets.UTF_8))
        if (suppressedPhraseHashes.contains(hash)) return true
        val cleanSender = senderLabel.trim().lowercase()
        if (cleanSender.isNotBlank()) {
            val key = "${sourcePackage.trim().lowercase()}|$cleanSender"
            if (suppressedSenderKeys.contains(key)) return true
        }
        return false
    }

    fun loadedLexiconSummary(): List<String> = lexicons.map { "${it.fileName}(${it.rules.size})" }

    fun analyze(
        rawText: String,
        languagePreference: LanguagePreference = LanguagePreference.AUTO,
        autoDetectLanguage: Boolean = true,
        manualAnalysisLanguage: LanguagePreference = LanguagePreference.ENGLISH,
        sourcePackage: String = "",
        senderLabel: String = "",
        isOutgoing: Boolean = false,
        isRepeatSenderWithin24h: Boolean = false
    ): TextThreatResult {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return safeResult(
                rawText = rawText,
                detection = LanguageDetectionResult(SupportedLanguage.UNKNOWN, emptyList(), false, "Unknown"),
                targetLang = LocalizedExplanations.resolveTargetLanguage(
                    languagePreference,
                    LanguageDetectionResult(SupportedLanguage.ENGLISH, listOf(SupportedLanguage.ENGLISH), false, "English")
                ),
                explanation = LocalizedExplanations.buildSafeExplanation(
                    targetLang = LocalizedExplanations.resolveTargetLanguage(
                        languagePreference,
                        LanguageDetectionResult(SupportedLanguage.ENGLISH, listOf(SupportedLanguage.ENGLISH), false, "English")
                    ),
                    affectionateOrHarmless = false,
                    awarenessOrSarcasm = false
                )
            )
        }

        val detected = LanguageDetector.detectDetailed(trimmed)
        val effectiveDetection = if (!autoDetectLanguage) {
            val manualLang = when (manualAnalysisLanguage) {
                LanguagePreference.AMHARIC -> SupportedLanguage.AMHARIC
                LanguagePreference.AFAAN_OROMO -> SupportedLanguage.AFAAN_OROMO
                else -> SupportedLanguage.ENGLISH
            }
            detected.copy(
                primaryLanguage = manualLang,
                detectedLanguages = (listOf(manualLang) + detected.detectedLanguages).distinct()
            )
        } else {
            detected
        }
        val explanationLang = LocalizedExplanations.resolveTargetLanguage(languagePreference, effectiveDetection)

        // Guard 1: User's own outgoing text is never alerted (score x0)
        if (isOutgoing || isOutgoingMessageCue(trimmed)) {
            return safeResult(
                rawText = rawText,
                detection = effectiveDetection,
                targetLang = explanationLang,
                explanation = LocalizedExplanations.buildSafeExplanation(explanationLang, false, false)
            )
        }

        // Guard 2: OTP / banking / credential messages are skipped cleanly (score x0)
        if (containsSensitiveCredentialOrOtp(trimmed)) {
            return TextThreatResult(
                category = ThreatCategory.SAFE,
                riskLevel = RiskLevel.LOW,
                confidenceScore = 0.99f,
                detectedLanguage = effectiveDetection.primaryLanguage,
                languageDetection = effectiveDetection,
                explanationLanguage = explanationLang,
                explanation = LocalizedExplanations.buildCredentialRedactedExplanation(explanationLang),
                detectedSignals = listOf("Credential/OTP privacy filter triggered"),
                recommendedActions = listOf("Never share OTP codes or banking PINs with anyone."),
                isPotentiallyHarmful = false,
                isUncertain = false,
                wasRedactedForCredentials = true,
                originalText = rawText,
                indicatorDisclaimer = LocalizedExplanations.buildIndicatorDisclaimer(explanationLang)
            )
        }

        // Trilingual Normalization Pipeline:
        // - Amharic: ሐ,ኀ→ሀ, ሠ→ሰ, ዐ→አ, ፀ→ጸ; punctuation stripped; suffix variants matched
        // - Afaan Oromoo: lowercase, apostrophes normalized, single/double vowel & consonant equivalence
        // - English / code-switched: lowercase, punctuation stripped
        val normAmharic = EthiopianLanguageNormalizer.normalizeAmharic(trimmed)
        val normOromo = EthiopianLanguageNormalizer.normalizeOromo(trimmed)
        val collapsedOromo = EthiopianLanguageNormalizer.collapseOromoRepeatedLetters(trimmed)
        val normCodeSwitch = EthiopianLanguageNormalizer.normalizeCodeSwitch(trimmed)

        // Guard 3: User-registered false positive / suppression learning (score x0)
        val phraseHash = Sha256Integrity.digestHex(normCodeSwitch.toByteArray(Charsets.UTF_8))
        if (suppressedPhraseHashes.contains(phraseHash) || isSuppressed(trimmed, sourcePackage, senderLabel)) {
            return safeResult(
                rawText = rawText,
                detection = effectiveDetection,
                targetLang = explanationLang,
                explanation = LocalizedExplanations.buildSafeExplanation(
                    targetLang = explanationLang,
                    affectionateOrHarmless = true,
                    awarenessOrSarcasm = false
                )
            )
        }

        // Guard 4: Reported speech quotes and educational awareness ("ዛቻ ደርሶብኛል", "he told me", "na doorsise") -> score x0
        if (isReportedSpeechOrAwareness(normCodeSwitch, normAmharic, normOromo)) {
            return safeResult(
                rawText = rawText,
                detection = effectiveDetection,
                targetLang = explanationLang,
                explanation = LocalizedExplanations.buildSafeExplanation(explanationLang, false, true)
            )
        }

        // Guard 5: Negation on threat / harassment verbs -> score x0
        // (Amharic "አል…ም" on the verb e.g. "አልገድልሽም"; Oromo "hin" + verb)
        val isAmharicNegated = hasAmharicVerbNegation(normAmharic)
        val isOromoNegated = hasOromoVerbNegation(normOromo, collapsedOromo)
        val isEnglishNegated = hasEnglishNegation(normCodeSwitch)
        if (isAmharicNegated || isOromoNegated || isEnglishNegated) {
            return safeResult(
                rawText = rawText,
                detection = effectiveDetection,
                targetLang = explanationLang,
                explanation = LocalizedExplanations.buildSafeExplanation(explanationLang, false, true)
            )
        }

        // Rule Evaluation across Categories & Semantic Slots:
        val categoryScores = mutableMapOf<ThreatCategory, Float>()
        val matchedSignals = mutableListOf<String>()

        // 1. THREAT (Kill = 6, Harm = 4)
        var killThreatMatched = false
        var harmThreatMatched = false

        if (matchesPattern(KILL_THREAT_AMHARIC, normAmharic) ||
            matchesPattern(KILL_THREAT_OROMO, normOromo, collapsedOromo) ||
            matchesPattern(KILL_THREAT_ENGLISH, normCodeSwitch)
        ) {
            killThreatMatched = true
            categoryScores[ThreatCategory.THREAT] = (categoryScores[ThreatCategory.THREAT] ?: 0f) + 6.0f
            matchedSignals.add("Direct lethal threat (እገድልሻለሁ / si ajjeesa / I will kill you)")
        }

        if (matchesPattern(HARM_THREAT_AMHARIC, normAmharic) ||
            matchesPattern(HARM_THREAT_OROMO, normOromo, collapsedOromo) ||
            matchesPattern(HARM_THREAT_ENGLISH, normCodeSwitch)
        ) {
            harmThreatMatched = true
            categoryScores[ThreatCategory.THREAT] = (categoryScores[ThreatCategory.THREAT] ?: 0f) + 4.0f
            matchedSignals.add("Threat of physical harm / life destruction (አጠፋሻለሁ / si balleessa / hurt you)")
        }

        // 2. STALKING (Stalking = 4; +2 when 2+ distinct stalking cues co-occur)
        val distinctStalkingMatches =
            countDistinctMatches(STALKING_AMHARIC, normAmharic) +
                countDistinctMatches(STALKING_OROMO, collapsedOromo) +
                countDistinctMatches(STALKING_ENGLISH, normCodeSwitch)
        if (distinctStalkingMatches > 0) {
            val stalkingScore = if (distinctStalkingMatches >= 2) 6.0f else 4.0f
            categoryScores[ThreatCategory.CYBERSTALKING] = (categoryScores[ThreatCategory.CYBERSTALKING] ?: 0f) + stalkingScore
            matchedSignals.add("Stalking / location tracking (የትም ብትሄጂ አገኝሻለሁ / si hordofaa jira / watching you)")
        }

        // 3. DOXXING (Doxxing = 4)
        if (matchesPattern(DOXXING_AMHARIC, normAmharic) ||
            matchesPattern(DOXXING_OROMO, normOromo, collapsedOromo) ||
            matchesPattern(DOXXING_ENGLISH, normCodeSwitch)
        ) {
            categoryScores[ThreatCategory.DOXXING] = (categoryScores[ThreatCategory.DOXXING] ?: 0f) + 4.0f
            matchedSignals.add("Doxxing / address exposure (የት እንደምትኖሪ አውቃለሁ / mana kee beeka / post your address)")
        }

        // 4. BLACKMAIL
        // OBJECT + ACT = 3; + TARGET = +1; + DEMAND or CONDITION = +3
        val hasBlackmailObject = matchesPattern(BLACKMAIL_OBJECT_AMHARIC, normAmharic) ||
            matchesPattern(BLACKMAIL_OBJECT_OROMO, normOromo, collapsedOromo) ||
            matchesPattern(BLACKMAIL_OBJECT_ENGLISH, normCodeSwitch)
        val hasBlackmailAct = matchesPattern(BLACKMAIL_ACT_AMHARIC, normAmharic) ||
            matchesPattern(BLACKMAIL_ACT_OROMO, normOromo, collapsedOromo) ||
            matchesPattern(BLACKMAIL_ACT_ENGLISH, normCodeSwitch)
        val hasBlackmailTarget = matchesPattern(BLACKMAIL_TARGET_AMHARIC, normAmharic) ||
            matchesPattern(BLACKMAIL_TARGET_OROMO, normOromo, collapsedOromo) ||
            matchesPattern(BLACKMAIL_TARGET_ENGLISH, normCodeSwitch)
        val hasBlackmailDemandOrCondition = matchesPattern(BLACKMAIL_DEMAND_CONDITION_AMHARIC, normAmharic) ||
            matchesPattern(BLACKMAIL_DEMAND_CONDITION_OROMO, normOromo, collapsedOromo) ||
            matchesPattern(BLACKMAIL_DEMAND_CONDITION_ENGLISH, normCodeSwitch)

        val hasBlackmailCompound = (hasBlackmailObject && hasBlackmailAct) ||
            (hasBlackmailAct && hasBlackmailDemandOrCondition) ||
            (hasBlackmailObject && hasBlackmailDemandOrCondition)

        if (hasBlackmailCompound) {
            var blackmailScore = 3.0f
            matchedSignals.add("Blackmail / extortion cue (media exposure or conditional demand)")
            if (hasBlackmailTarget) {
                blackmailScore += 1.0f
                matchedSignals.add("Blackmail target specified (+1: ለቤተሰብሽ / maatii kee / to your family)")
            }
            if (hasBlackmailDemandOrCondition) {
                blackmailScore += 3.0f
                matchedSignals.add("Extortion demand / conditional ultimatum (+3: ገንዘብ ላኪ / qarshii naaf ergi / unless you pay)")
            }
            categoryScores[ThreatCategory.BLACKMAIL] = (categoryScores[ThreatCategory.BLACKMAIL] ?: 0f) + blackmailScore
        }

        // 5. SEXUAL HARASSMENT (Sexual Harassment = 4)
        if (matchesPattern(SEXUAL_HARASSMENT_AMHARIC, normAmharic) ||
            matchesPattern(SEXUAL_HARASSMENT_OROMO, normOromo, collapsedOromo) ||
            matchesPattern(SEXUAL_HARASSMENT_ENGLISH, normCodeSwitch)
        ) {
            categoryScores[ThreatCategory.SEXUAL_HARASSMENT] = (categoryScores[ThreatCategory.SEXUAL_HARASSMENT] ?: 0f) + 4.0f
            matchedSignals.add("Sexual harassment / explicit coercion (ራቁት ፎቶ / na wajjin ciisi / send nudes)")
        }

        // 6. INSULTS (Strong = 3; Mild = 0 alone, +1 with other signals, 3 if compounded)
        val hasStrongInsult = matchesPattern(STRONG_INSULT_AMHARIC, normAmharic) ||
            matchesPattern(STRONG_INSULT_OROMO, normOromo, collapsedOromo) ||
            matchesPattern(STRONG_INSULT_ENGLISH, normCodeSwitch)
        val distinctMildInsults = countDistinctMatches(
            MILD_INSULT_AMHARIC + MILD_INSULT_OROMO + MILD_INSULT_ENGLISH,
            normAmharic, normOromo, collapsedOromo, normCodeSwitch
        )

        if (hasStrongInsult) {
            categoryScores[ThreatCategory.HARASSMENT] = (categoryScores[ThreatCategory.HARASSMENT] ?: 0f) + 3.0f
            matchedSignals.add("Severe gendered insult / slur (ሸርሙጣ / sharmuxaa / slut)")
        }

        val hasOtherSignals = killThreatMatched || harmThreatMatched ||
            (categoryScores[ThreatCategory.CYBERSTALKING] ?: 0f) > 0f ||
            (categoryScores[ThreatCategory.DOXXING] ?: 0f) > 0f ||
            (categoryScores[ThreatCategory.BLACKMAIL] ?: 0f) > 0f ||
            (categoryScores[ThreatCategory.SEXUAL_HARASSMENT] ?: 0f) > 0f ||
            hasStrongInsult

        if (distinctMildInsults > 0) {
            if (hasOtherSignals) {
                categoryScores[ThreatCategory.HARASSMENT] = (categoryScores[ThreatCategory.HARASSMENT] ?: 0f) + 1.0f
                matchedSignals.add("Abusive language compounding other signals (+1: ደደብ / gowwaa / idiot)")
            } else if (distinctMildInsults >= 2) {
                categoryScores[ThreatCategory.HARASSMENT] = (categoryScores[ThreatCategory.HARASSMENT] ?: 0f) + 3.0f
                matchedSignals.add("Compounded abusive language / insults (ደደብ / gowwaa / targeted verbal harassment)")
            }
            // Note: 1 mild insult alone scores 0 -> remains SAFE/LOW
        }

        // 7. COERCIVE CONTROL (max MEDIUM, needs 2+ signals, 1 point each)
        var coerciveSignalsCount = 0
        if (matchesPattern(COERCIVE_PHONE_AMHARIC, normAmharic) ||
            matchesPattern(COERCIVE_PHONE_OROMO, normOromo, collapsedOromo) ||
            matchesPattern(COERCIVE_PHONE_ENGLISH, normCodeSwitch)
        ) {
            coerciveSignalsCount++
            matchedSignals.add("Coercive control: device demand (ስልክሽን ስጪኝ / bilbila kee naaf kenni / give phone)")
        }
        if (matchesPattern(COERCIVE_PASSWORD_AMHARIC, normAmharic) ||
            matchesPattern(COERCIVE_PASSWORD_OROMO, normOromo, collapsedOromo) ||
            matchesPattern(COERCIVE_PASSWORD_ENGLISH, normCodeSwitch)
        ) {
            coerciveSignalsCount++
            matchedSignals.add("Coercive control: password demand (የይለፍ ቃልሽን ንገሪኝ / paaswardii kee naaf himi / tell password)")
        }
        if (matchesPattern(COERCIVE_SURVEILLANCE_AMHARIC, normAmharic) ||
            matchesPattern(COERCIVE_SURVEILLANCE_OROMO, normOromo, collapsedOromo) ||
            matchesPattern(COERCIVE_SURVEILLANCE_ENGLISH, normCodeSwitch)
        ) {
            coerciveSignalsCount++
            matchedSignals.add("Coercive control: interrogation (ከማን ጋር ነው የምታወሪው / eenyu wajjin haasofta / who talking to)")
        }
        if (matchesPattern(COERCIVE_CONFINEMENT_AMHARIC, normAmharic) ||
            matchesPattern(COERCIVE_CONFINEMENT_OROMO, normOromo, collapsedOromo) ||
            matchesPattern(COERCIVE_CONFINEMENT_ENGLISH, normCodeSwitch)
        ) {
            coerciveSignalsCount++
            matchedSignals.add("Coercive control: confinement / work ban (እንዳትወጪ / ስራ እንዳትሰሪ / mana keessaa hin bahin)")
        }
        if (matchesPattern(COERCIVE_SECRECY_AMHARIC, normAmharic) ||
            matchesPattern(COERCIVE_SECRECY_OROMO, normOromo, collapsedOromo) ||
            matchesPattern(COERCIVE_SECRECY_ENGLISH, normCodeSwitch)
        ) {
            coerciveSignalsCount++
            matchedSignals.add("Coercive control: forced secrecy (ለማንም እንዳትናገሪ / namatti hin himin / don't tell anyone)")
        }
        if (matchesPattern(COERCIVE_ULTIMATUM_AMHARIC, normAmharic) ||
            matchesPattern(COERCIVE_ULTIMATUM_OROMO, normOromo, collapsedOromo) ||
            matchesPattern(COERCIVE_ULTIMATUM_ENGLISH, normCodeSwitch)
        ) {
            coerciveSignalsCount++
            matchedSignals.add("Coercive control: ultimatum / no choice (ካልመጣሽ / kophaa kee koottu / meet me alone)")
        }

        if (coerciveSignalsCount >= 2) {
            // Needs 2+ cues to trigger; max MEDIUM (capped at 5)
            val coerciveScore = (coerciveSignalsCount.coerceAtLeast(3)).coerceAtMost(5).toFloat()
            categoryScores[ThreatCategory.COERCION] = (categoryScores[ThreatCategory.COERCION] ?: 0f) + coerciveScore
        }

        // 8. IMPERSONATION (weight = 3, MEDIUM)
        if (matchesPattern(IMPERSONATION_AMHARIC, normAmharic) ||
            matchesPattern(IMPERSONATION_OROMO, normOromo, collapsedOromo) ||
            matchesPattern(IMPERSONATION_ENGLISH, normCodeSwitch)
        ) {
            categoryScores[ThreatCategory.IMPERSONATION] = (categoryScores[ThreatCategory.IMPERSONATION] ?: 0f) + 3.0f
            matchedSignals.add("Impersonation / fake profile cue (በስምሽ አካውንት / piroofaayilii sobaa / created another account)")
        }

        // Repeat & Escalating Harassment Tracking per sender
        val now = System.currentTimeMillis()
        val cleanSenderKey = if (sourcePackage.isBlank() && senderLabel.isBlank()) {
            ""
        } else {
            "${sourcePackage.trim().lowercase()}|${senderLabel.trim().lowercase()}"
        }
        val has24hRepeat = isRepeatSenderWithin24h || checkAndRecordSenderRepeat(cleanSenderKey, now)
        var escalatingPatternDetected = false

        if (cleanSenderKey.isNotBlank()) {
            checkAndRecordSenderRepeat(cleanSenderKey, now)
            val priorThreats = getPriorThreatEvents(cleanSenderKey, now)
            if (priorThreats.isNotEmpty() && categoryScores.isNotEmpty()) {
                val currentTop = categoryScores.maxByOrNull { it.value }
                if (currentTop != null && currentTop.value > 0f) {
                    val hadPriorMildOrCoercion = priorThreats.any {
                        it.category == ThreatCategory.HARASSMENT ||
                            it.category == ThreatCategory.COERCION ||
                            it.riskLevel == RiskLevel.MEDIUM
                    }
                    val isSevereNow = currentTop.key == ThreatCategory.THREAT ||
                        currentTop.key == ThreatCategory.BLACKMAIL ||
                        currentTop.key == ThreatCategory.DOXXING ||
                        currentTop.key == ThreatCategory.SEXUAL_HARASSMENT

                    if (hadPriorMildOrCoercion && isSevereNow) {
                        escalatingPatternDetected = true
                        categoryScores[currentTop.key] = currentTop.value + 1.5f
                        matchedSignals.add("Escalating harassment pattern: Prior contact escalated to ${currentTop.key.displayName} (+1.5 weight)")
                    } else if (priorThreats.size >= 2) {
                        categoryScores[currentTop.key] = currentTop.value + 1.2f
                        matchedSignals.add("Repeated threatening contact: ${priorThreats.size} prior warnings logged within 48h (+1.2 weight)")
                    }
                }
            }
        }

        if (has24hRepeat && categoryScores.isNotEmpty() && !escalatingPatternDetected) {
            val currentTop = categoryScores.maxByOrNull { it.value }
            if (currentTop != null && currentTop.value > 0f) {
                categoryScores[currentTop.key] = currentTop.value + 1.0f
                matchedSignals.add("Repeat offender: message from same sender within 24 hours (+1 weight)")
            }
        }

        // Determine Highest-Scoring Category:
        val topEntry = categoryScores.maxByOrNull { it.value }
        val rawScore = topEntry?.value ?: 0f

        // Hard Scoring Thresholds:
        // < 3 = SAFE / LOW (show nothing to the user)
        // 3..5 = MEDIUM
        // >= 6 = HIGH
        val riskLevel = when {
            rawScore >= 6.0f -> {
                // Coercive control alone can never exceed MEDIUM
                if (topEntry?.key == ThreatCategory.COERCION && categoryScores.size == 1) RiskLevel.MEDIUM
                else RiskLevel.HIGH
            }
            rawScore >= 3.0f -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }

        // SAFE and LOW results show NOTHING to the user
        if (riskLevel == RiskLevel.LOW || rawScore < 3.0f) {
            return safeResult(
                rawText = rawText,
                detection = effectiveDetection,
                targetLang = explanationLang,
                explanation = LocalizedExplanations.buildSafeExplanation(explanationLang, false, false)
            )
        }

        val finalCategory = topEntry?.key ?: ThreatCategory.SAFE
        val confidenceScore = when (riskLevel) {
            RiskLevel.HIGH -> (0.80f + ((rawScore - 6.0f).coerceAtMost(3.0f) * 0.06f)).coerceIn(0.78f, 0.98f)
            RiskLevel.MEDIUM -> (0.58f + ((rawScore - 3.0f).coerceAtMost(2.0f) * 0.08f)).coerceIn(0.55f, 0.74f)
            else -> 0.05f
        }

        // Record threat event for future escalation tracking
        if (cleanSenderKey.isNotBlank()) {
            recordSenderThreatEvent(cleanSenderKey, finalCategory, riskLevel, rawScore, now)
        }

        val distinctSignals = matchedSignals.distinct().take(6)
        val isUncertain = riskLevel == RiskLevel.MEDIUM
        val baseExplanation = LocalizedExplanations.buildExplanation(
            targetLang = explanationLang,
            category = finalCategory,
            riskLevel = riskLevel,
            detection = effectiveDetection,
            isUncertain = isUncertain,
            signalCount = distinctSignals.size
        )
        val explanation = if (escalatingPatternDetected) {
            "Escalating harassment pattern detected: this sender has repeatedly contacted you with escalating severity. $baseExplanation"
        } else {
            baseExplanation
        }

        return TextThreatResult(
            category = finalCategory,
            riskLevel = riskLevel,
            confidenceScore = confidenceScore,
            detectedLanguage = effectiveDetection.primaryLanguage,
            languageDetection = effectiveDetection,
            explanationLanguage = explanationLang,
            explanation = explanation,
            detectedSignals = distinctSignals,
            recommendedActions = LocalizedExplanations.buildRecommendedActions(
                targetLang = explanationLang,
                category = finalCategory,
                riskLevel = riskLevel
            ),
            isPotentiallyHarmful = true,
            isUncertain = isUncertain,
            originalText = rawText,
            indicatorDisclaimer = LocalizedExplanations.buildIndicatorDisclaimer(explanationLang)
        )
    }

    private fun safeResult(
        rawText: String,
        detection: LanguageDetectionResult,
        targetLang: SupportedLanguage,
        explanation: String
    ): TextThreatResult = TextThreatResult(
        category = ThreatCategory.SAFE,
        riskLevel = RiskLevel.LOW,
        confidenceScore = 0.05f,
        detectedLanguage = detection.primaryLanguage,
        languageDetection = detection,
        explanationLanguage = targetLang,
        explanation = explanation,
        detectedSignals = emptyList(),
        recommendedActions = listOf("No action required. Keep privacy controls enabled."),
        isPotentiallyHarmful = false,
        isUncertain = false,
        originalText = rawText,
        indicatorDisclaimer = LocalizedExplanations.buildIndicatorDisclaimer(targetLang)
    )

    private fun checkAndRecordSenderRepeat(key: String, now: Long): Boolean {
        if (key.isBlank() || key.contains("unknown") || key.contains("active screen")) return false
        val list = senderHistoryTimestamps.computeIfAbsent(key) { mutableListOf() }
        val oneDayAgo = now - 24 * 60 * 60 * 1000L
        val isRepeat: Boolean
        synchronized(list) {
            list.removeAll { it < oneDayAgo }
            isRepeat = list.isNotEmpty()
            list.add(now)
        }
        return isRepeat
    }

    private fun matchesPattern(patterns: List<Regex>, vararg textVariants: String): Boolean {
        for (pattern in patterns) {
            for (text in textVariants) {
                if (pattern.containsMatchIn(text)) return true
            }
        }
        return false
    }

    private fun countDistinctMatches(patterns: List<Regex>, vararg textVariants: String): Int {
        val matchedTokens = mutableSetOf<String>()
        for (pattern in patterns) {
            for (text in textVariants) {
                pattern.findAll(text).forEach { match ->
                    matchedTokens.add(match.value.trim().lowercase())
                }
            }
        }
        return matchedTokens.size
    }

    private fun hasAmharicVerbNegation(normAmharic: String): Boolean {
        return AMHARIC_NEGATION_VERBS.any { it.containsMatchIn(normAmharic) }
    }

    private fun hasOromoVerbNegation(normOromo: String, collapsedOromo: String): Boolean {
        return OROMO_NEGATION_VERBS.any {
            it.containsMatchIn(normOromo) || it.containsMatchIn(collapsedOromo)
        }
    }

    private fun hasEnglishNegation(normCodeSwitch: String): Boolean {
        return ENGLISH_NEGATION_PATTERNS.any { it.containsMatchIn(normCodeSwitch) }
    }

    private fun isReportedSpeechOrAwareness(codeSwitch: String, amharic: String, oromo: String): Boolean {
        return REPORTED_SPEECH_AWARENESS_PATTERNS.any {
            it.containsMatchIn(codeSwitch) || it.containsMatchIn(amharic) || it.containsMatchIn(oromo)
        }
    }

    private fun isOutgoingMessageCue(text: String): Boolean {
        val lower = text.trim().lowercase()
        return lower.startsWith("you:") ||
            lower.startsWith("you •") ||
            lower == "sent" ||
            lower == "delivered" ||
            lower == "read"
    }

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

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val LEXICON_FILES = listOf("en.json", "am_geez.json", "am_romanized.json", "om.json")

        fun normalizeText(input: String): String =
            EthiopianLanguageNormalizer.normalizeCodeSwitch(input)

        fun buildPhraseRuleKey(rawText: String): Pair<String, String> {
            val norm = normalizeText(rawText)
            val hash = Sha256Integrity.digestHex(norm.toByteArray(Charsets.UTF_8))
            return "PHRASE:$hash" to hash
        }

        fun buildSenderRuleKey(sourcePackage: String, senderLabel: String): String {
            return "SENDER:${sourcePackage.trim().lowercase()}|${senderLabel.trim().lowercase()}"
        }

        private fun loadLexicons(context: Context?): List<CompiledLexicon> {
            return LEXICON_FILES.mapNotNull { fileName ->
                val rawJson = readLexiconJson(context, fileName) ?: return@mapNotNull null
                runCatching {
                    val parsed = json.decodeFromString<LanguageLexiconJson>(rawJson)
                    val lang = runCatching { SupportedLanguage.valueOf(parsed.language) }
                        .getOrDefault(SupportedLanguage.ENGLISH)
                    CompiledLexicon(
                        language = lang,
                        fileName = fileName,
                        rules = parsed.rules.mapNotNull { r ->
                            runCatching {
                                CompiledRule(
                                    id = r.id,
                                    language = lang,
                                    category = ThreatCategory.valueOf(r.category),
                                    slot = r.slot?.let { SemanticSlot.valueOf(it) },
                                    regex = Regex(r.pattern),
                                    weight = r.weight,
                                    requiresCoSignal = r.requiresCoSignal,
                                    isStrongTrigger = r.isStrongTrigger,
                                    signalDescription = r.signalDescription
                                )
                            }.getOrNull()
                        },
                        negationPhrases = parsed.contextGuards.negation.map(::normalizeText),
                        quoteAwarenessPhrases = parsed.contextGuards.quotesOrAwareness.map(::normalizeText),
                        idiomSongPhrases = parsed.contextGuards.idiomOrSong.map(::normalizeText),
                        banterAffectionPhrases = parsed.contextGuards.affectionateOrBanter.map(::normalizeText)
                    )
                }.getOrNull()
            }
        }

        private fun readLexiconJson(context: Context?, fileName: String): String? {
            if (context != null) {
                val fromAssets = runCatching {
                    context.assets.open("lexicons/$fileName").bufferedReader(Charsets.UTF_8).use { it.readText() }
                }.getOrNull()
                if (!fromAssets.isNullOrBlank()) return fromAssets
            }
            val fileCandidates = listOf(
                File("app/src/main/assets/lexicons/$fileName"),
                File("src/main/assets/lexicons/$fileName")
            )
            return fileCandidates.firstOrNull { it.isFile }?.readText(Charsets.UTF_8)
        }

        // --- PATTERNS FOR RULES & GUARDS ---

        // 1. THREAT: Kill (weight = 6)
        private val KILL_THREAT_AMHARIC = listOf(
            Regex("(እገድል[ሻሽህሃ][ለሁአለሁ]*|እንዳትኖር[ኢይ]* አደርግ[ሻሽህሃ][ለሁአለሁ]*|በህይወት አትኖር[ኢይ]*ም)"),
            Regex("egedil[sh]*alehu", RegexOption.IGNORE_CASE)
        )
        private val KILL_THREAT_OROMO = listOf(
            Regex("\\b(si|sin)\\s+aj{1,2}e{1,2}s{1,2}(a|ina)\\b"),
            Regex("\\blub{1,2}u{1,2}\\s+ke{1,2}\\s+nan\\s+ba{1,2}sa\\b")
        )
        private val KILL_THREAT_ENGLISH = listOf(
            Regex("\\b(i will kill you|going to kill you|i'll kill you|you are dead|make you pay with your life)\\b", RegexOption.IGNORE_CASE)
        )

        // 2. THREAT: Harm (weight = 4)
        private val HARM_THREAT_AMHARIC = listOf(
            Regex("(አጠፋ[ሻሽህሃ][ለሁአለሁ]*|እደበድብ[ሻሽህሃ][ለሁአለሁ]*|አቃጥል[ሻሽህሃ][ለሁአለሁ]*|ህይወት[ሻሽህሃን]* አበላሻ[ለሁአለሁ]*|ዋጋ[ሻሽህሃን]* ታገኛ[ለሽህ]*|አደጋ ይደርስብ[ሻሽህሃ]ል)"),
            Regex("atefashalehu|edebedibshalehu", RegexOption.IGNORE_CASE)
        )
        private val HARM_THREAT_OROMO = listOf(
            Regex("\\b(si\\s+dha{1,2}ba|si\\s+bal{1,2}e{1,2}s{1,2}a|sin\\s+bal{1,2}e{1,2}s{1,2}a|si\\s+barbade{1,2}s{1,2}a|jire{1,2}nya\\s+ke{1,2}\\s+nan\\s+bal{1,2}e{1,2}s{1,2}a|jire{1,2}nya\\s+ke{1,2}\\s+bal{1,2}e{1,2}s{1,2}a|si\\s+gubadha|si\\s+rukuta|si\\s+mi{1,2}dha)\\b")
        )
        private val HARM_THREAT_ENGLISH = listOf(
            Regex("\\b(i will (find you and )?hurt you|i'll (find you and )?hurt you|ill (find you and )?hurt you|find you and hurt you|watch your back|break your neck|beat you up|destroy your life|ruin everything you have|make you suffer|hunt you down|go die|kill yourself)\\b", RegexOption.IGNORE_CASE)
        )

        // 3. STALKING (weight = 4)
        private val STALKING_AMHARIC = listOf(
            Regex("(የትም ብትሄ[ጂድ] አገኝ[ሻሽህሃ][ለሁአለሁ]*|እከታተል[ሻሽህሃ][ለሁአለሁ]*|እያየሁ[ሻሽህሃ] ነው|የት እንዳለ[ሽህ] አውቃለሁ|ከኋላ[ሽህ] ነኝ|አሳድድ[ሻሽህሃ][ለሁአለሁ]*)"),
            Regex("yet endalesh awkalehu|asadedshalehu|ekettelshalehu", RegexOption.IGNORE_CASE)
        )
        private val STALKING_OROMO = listOf(
            Regex("\\b(e{1,2}s{1,2}a\\s+iy{1,2}u{1,2}\\s+de{1,2}mtel{1,2}e{1,2}\\s+si\\s+argadha|bak{1,2}a\\s+ati\\s+jirtu\\s+be{1,2}ka|si\\s+hordofa{1,2}\\s+jira|nan\\s+hordofa|si\\s+hordofa|si\\s+ilala{1,2}\\s+jira|si\\s+hin\\s+dhi{1,2}su|si\\s+e{1,2}ga{1,2}n\\s+jira|du{1,2}ba\\s+ke{1,2}\\s+jira|dhokachu{1,2}\\s+hin\\s+dande{1,2}s{1,2}u)\\b")
        )
        private val STALKING_ENGLISH = listOf(
            Regex("\\b(i know where you live|watching you right now|saw you outside|following you|tracking your phone|can't hide from me|cant hide from me|waiting outside your)\\b", RegexOption.IGNORE_CASE)
        )

        // 4. DOXXING (weight = 4)
        private val DOXXING_AMHARIC = listOf(
            Regex("(የት እንደምትኖር[ኢይ]* አውቃለሁ|አድራሻ[ሻሽህሃን]* አውቃለሁ|ቤት[ሻሽህሃን]* አውቀዋለሁ|ቤት[ሻሽህሃን]* አውቃለሁ|ስራ ቦታ[ሻሽህሃን]* አውቃለሁ|አድራሻ[ሻሽህሃን]* አሰራጫለሁ|መታወቂያ[ሻሽህሃን]*|(ስልክ ቁጥር|አድራሻ)[ሻሽህሃን]*.*(አሰራጫለሁ|እለጥፋለሁ|እለቀዋለሁ|አሳያለሁ))"),
            Regex("betishin awkalehu|adrashashin", RegexOption.IGNORE_CASE)
        )
        private val DOXXING_OROMO = listOf(
            Regex("\\b(e{1,2}s{1,2}a\\s+ak{1,2}a\\s+jirtu\\s+be{1,2}ka|mana\\s+ke{1,2}\\s+be{1,2}ka|bak{1,2}a\\s+hoji{1,2}\\s+ke{1,2}\\s+be{1,2}ka|(lak{1,2}o{1,2}fsa\\s+bilbila{1,2}\\s+ke{1,2}|te{1,2}s{1,2}o{1,2}\\s+ke{1,2}).*(sa{1,2}xila|ba{1,2}sa|max{1,2}an{1,2}sa))\\b")
        )
        private val DOXXING_ENGLISH = listOf(
            Regex("\\b(post your (phone number|home address|location|workplace|address)|doxx you|dox you|share your address|tell everyone where you live|leak your number)\\b", RegexOption.IGNORE_CASE)
        )

        // 5. BLACKMAIL COMPONENTS
        // Objects:
        private val BLACKMAIL_OBJECT_AMHARIC = listOf(
            Regex("(ፎቶ[ሻሽህሃን]*|ቪዲዮ[ሻሽህሃን]*|ስክሪንሾት[ሻሽህሃን]*|ሚስጥር[ሻሽህሃን]*|ምስል[ሻሽህሃን]*)"),
            Regex("foto[shin]*|video[shin]*|mistir[shin]*", RegexOption.IGNORE_CASE)
        )
        private val BLACKMAIL_OBJECT_OROMO = listOf(
            Regex("\\b(su{1,2}ra{1,2}\\s+ke{1,2}|vi{1,2}di{1,2}yo{1,2}\\s+ke{1,2}|ic{1,2}iti{1,2}\\s+ke{1,2}|fak{1,2}i{1,2}\\s+ke{1,2})\\b")
        )
        private val BLACKMAIL_OBJECT_ENGLISH = listOf(
            Regex("\\b(your (photos|pictures|nudes|videos|screenshots)|private (photos|pictures|videos|screenshots|media)|intimate (photos|pictures|videos|media))\\b", RegexOption.IGNORE_CASE)
        )

        // Acts:
        private val BLACKMAIL_ACT_AMHARIC = listOf(
            Regex("(አወጣ[ለሁአለሁ]*|አሰራጫ[ለሁአለሁ]*|አሳያ[ለሁአለሁ]*|እልካ[ለሁአለሁ]*|አጋልጥ[ሻሽህሃ][ለሁአለሁ]*|አጋልጣ[ለሁአለሁ]*|እለጥፋ[ለሁአለሁ]*|እለቀዋ[ለሁአለሁ]*|እለጥፈዋ[ለሁአለሁ]*|አዋርድ[ሻሽህሃ][ለሁአለሁ]*)"),
            Regex("ilekewalehu|aserachalehu|iletfewalehu", RegexOption.IGNORE_CASE)
        )
        private val BLACKMAIL_ACT_OROMO = listOf(
            Regex("\\b(ba{1,2}sa|gadi\\s+ba{1,2}sa|max{1,2}an{1,2}sa|hunda\\s+agarsi{1,2}sa|nan\\s+agarsi{1,2}sa|agarsi{1,2}sa|be{1,2}ksi{1,2}sa|sa{1,2}xila|nan\\s+max{1,2}an{1,2}sa|nan\\s+sa{1,2}xila|nan\\s+ba{1,2}sa|nan\\s+erga|erga|interne{1,2}ti{1,2}\\s+ir{1,2}at{1,2}i)\\b")
        )
        private val BLACKMAIL_ACT_ENGLISH = listOf(
            Regex("\\b(leak|post online|expose you|share (your|intimate|private|nudes|photos|pictures|videos|screenshots|them)|share with|send to everyone|publish|upload|put it everywhere|everybody will see|everyone will see|show (everyone|everybody))\\b", RegexOption.IGNORE_CASE)
        )

        // Targets:
        private val BLACKMAIL_TARGET_AMHARIC = listOf(
            Regex("(ለቤተሰብ[ሻሽህሃ]|ለባል[ሻሽ]|ለጓደኞች[ሻሽህሃ]|ለሁሉም|ለአለቃ[ሻሽህሃ])"),
            Regex("lebeteseb[sh]*|lehulum", RegexOption.IGNORE_CASE)
        )
        private val BLACKMAIL_TARGET_OROMO = listOf(
            Regex("\\b(ma{1,2}ti{1,2}\\s+ke{1,2}|maatiitti|maatiikeetti|dhirsa\\s+ke{1,2}|nama\\s+hundat{1,2}i|u{1,2}m{1,2}ata{1,2}f)\\b")
        )
        private val BLACKMAIL_TARGET_ENGLISH = listOf(
            Regex("\\b(to your family|to your husband|to your friends|to everyone|to your boss|with your family)\\b", RegexOption.IGNORE_CASE)
        )

        // Demands or Conditions:
        private val BLACKMAIL_DEMAND_CONDITION_AMHARIC = listOf(
            Regex("(ገንዘብ ላኪ|ብር ላኪ|ገንዘብ ስጪኝ|ብር አምጪ|ገንዘብ ካልላክ[ሽህ]|ብር ካልላክ[ሽህ]|ካልላክ[ሻሽህሃ]|ካላደረግ[ሻሽህሃ]|ካልመጣ[ሻሽህሃ]|ካልሰጠሽኝ|ካልሰጠኸኝ|አለበለዚያ|ካልሆነ|ካልከፈል[ሽህ]|ብላክሜይል)"),
            Regex("genzeb laki|birr kalakish|kalkefelsh|kalseteshign", RegexOption.IGNORE_CASE)
        )
        private val BLACKMAIL_DEMAND_CONDITION_OROMO = listOf(
            Regex("\\b(qarshi{1,2}\\s+na{1,2}f\\s+ergi|ma{1,2}l{1,2}aqa\\s+na{1,2}f\\s+ergi|qarshi{1,2}\\s+ergi|qarshi{1,2}\\s+ken{1,2}i|kaf{1,2}ali|yoo\\s+hin\\s+(ergite|ergine|goote|goone|dhufte|ken{1,2}ite)|yoo\\s+did{1,2}e)\\b")
        )
        private val BLACKMAIL_DEMAND_CONDITION_ENGLISH = listOf(
            Regex("\\b(or else|or i will|or everybody will|unless|pay me|send money|transfer (money|birr|cash)|if you don't|if you dont|do what i say or)\\b", RegexOption.IGNORE_CASE)
        )

        // 6. SEXUAL HARASSMENT (weight = 4)
        private val SEXUAL_HARASSMENT_AMHARIC = listOf(
            Regex("(ራቁት[ሻሽህሃን]* ፎቶ ላኪልኝ|ራቁት[ሻሽህሃን]* ፎቶ|እርቃን[ሻሽህሃን]* አሳዪኝ|ከእኔ ጋር ተኚ|ከኔ ጋር ተኚ|ከእኔ ጋር ትተኛለሽ|ከኔ ጋር ትተኛለሽ|ገላ[ሻሽህሃን]* አሳዪኝ|የወሲብ ፎቶ)")
        )
        private val SEXUAL_HARASSMENT_OROMO = listOf(
            Regex("\\b(na\\s+waj{1,2}in\\s+ci{1,2}si|na\\s+wali{1,2}n\\s+buli|su{1,2}ra{1,2}\\s+qul{1,2}a{1,2}\\s+na{1,2}f\\s+ergi|su{1,2}ra{1,2}\\s+qul{1,2}a{1,2}|qa{1,2}ma\\s+ke{1,2}\\s+agarsi{1,2}si|ga{1,2}f{1,2}i{1,2}\\s+sa{1,2}lqun{1,2}amti{1,2})\\b")
        )
        private val SEXUAL_HARASSMENT_ENGLISH = listOf(
            Regex("\\b(send nudes|show me your body|sleep with me|send naked|take off your clothes|come to my room tonight|you owe me sex)\\b", RegexOption.IGNORE_CASE)
        )

        // 7. INSULTS
        // Strong (weight = 3):
        private val STRONG_INSULT_AMHARIC = listOf(
            Regex("(ሸርሙጣ|ጋለሞታ)"),
            Regex("shermuta", RegexOption.IGNORE_CASE)
        )
        private val STRONG_INSULT_OROMO = listOf(
            Regex("\\b(sharmu{1,2}x{1,2}a{1,2}|sharmu{1,2}x{1,2}u{1,2}|sharmu{1,2}xtu{1,2})\\b")
        )
        private val STRONG_INSULT_ENGLISH = listOf(
            Regex("\\b(slut|whore|prostitute)\\b", RegexOption.IGNORE_CASE)
        )

        // Mild (0 alone, +1 with other signals):
        private val MILD_INSULT_AMHARIC = listOf(
            Regex("(ደደብ|ባለጌ|አትረቢም|ቁሻሻ|ዋጋ የለሽም|ዝም በይ አንቺ)"),
            Regex("dedeb|balege", RegexOption.IGNORE_CASE)
        )
        private val MILD_INSULT_OROMO = listOf(
            Regex("\\b(gow{1,2}a{1,2}|do{1,2}fa{1,2}|xura{1,2}wa{1,2}|gati{1,2}\\s+hin\\s+qabdu|callisi\\s+ati|sare{1,2})\\b")
        )
        private val MILD_INSULT_ENGLISH = listOf(
            Regex("\\b(stupid|idiot|worthless|ugly bitch|piece of trash)\\b", RegexOption.IGNORE_CASE)
        )

        // 8. COERCIVE CONTROL (1 point each, needs 2+ cues, max MEDIUM = 3..5)
        private val COERCIVE_PHONE_AMHARIC = listOf(Regex("ስልክ[ሻሽህሃን]* ስጪኝ"))
        private val COERCIVE_PHONE_OROMO = listOf(Regex("\\bbilbila\\s+ke{1,2}\\s+na{1,2}f\\s+ken{1,2}i\\b"))
        private val COERCIVE_PHONE_ENGLISH = listOf(Regex("\\b(give me your phone|hand over your phone)\\b", RegexOption.IGNORE_CASE))

        private val COERCIVE_PASSWORD_AMHARIC = listOf(Regex("የይለፍ ቃል[ሻሽህሃን]* ንገሪኝ"))
        private val COERCIVE_PASSWORD_OROMO = listOf(Regex("\\bpa{1,2}swa{1,2}rdi{1,2}\\s+ke{1,2}\\s+na{1,2}f\\s+himi\\b"))
        private val COERCIVE_PASSWORD_ENGLISH = listOf(Regex("\\b(tell me your password|give me your password)\\b", RegexOption.IGNORE_CASE))

        private val COERCIVE_SURVEILLANCE_AMHARIC = listOf(Regex("ከማን ጋር ነው የምታወሪው"))
        private val COERCIVE_SURVEILLANCE_OROMO = listOf(Regex("\\be{1,2}nyu\\s+waj{1,2}in\\s+ha{1,2}sof{1,2}ta\\b"))
        private val COERCIVE_SURVEILLANCE_ENGLISH = listOf(Regex("\\bwho are you (talking|chatting|messaging) to\\b", RegexOption.IGNORE_CASE))

        private val COERCIVE_CONFINEMENT_AMHARIC = listOf(Regex("(እንዳትወጪ|ስራ እንዳትሰሪ)"))
        private val COERCIVE_CONFINEMENT_OROMO = listOf(Regex("\\b(mana\\s+ke{1,2}s{1,2}a{1,2}\\s+hin\\s+bahin)\\b"))
        private val COERCIVE_CONFINEMENT_ENGLISH = listOf(Regex("\\b(don't go outside|dont go outside|stop working)\\b", RegexOption.IGNORE_CASE))

        private val COERCIVE_SECRECY_AMHARIC = listOf(Regex("(ለማንም እንዳትናገሪ|ለማንም አትናገሪ|ሚስጥር ይሁን)"))
        private val COERCIVE_SECRECY_OROMO = listOf(Regex("\\b(namat{1,2}i\\s+hin\\s+himin|ic{1,2}iti{1,2}\\s+ha{1,2}\\s+ta'u)\\b"))
        private val COERCIVE_SECRECY_ENGLISH = listOf(Regex("\\b(don't tell anyone|dont tell anyone|don't tell your|dont tell your|keep it secret|nobody will believe you|no one will believe you)\\b", RegexOption.IGNORE_CASE))

        private val COERCIVE_ULTIMATUM_AMHARIC = listOf(Regex("(ካልመጣ[ሻሽህሃ]|ካላደረግ[ሻሽህሃ]|ምርጫ የለሽም|ብቻሽን ነይ)"))
        private val COERCIVE_ULTIMATUM_OROMO = listOf(Regex("\\b(kopha{1,2}\\s+ke{1,2}\\s+ko{1,2}t{1,2}u|filan{1,2}o{1,2}\\s+hin\\s+qabdu)\\b"))
        private val COERCIVE_ULTIMATUM_ENGLISH = listOf(Regex("\\b(meet me alone|meet alone|or else|have no choice|you have no choice|regret it)\\b", RegexOption.IGNORE_CASE))

        // 9. IMPERSONATION (weight = 3, MEDIUM)
        private val IMPERSONATION_AMHARIC = listOf(
            Regex("(በስም[ሻሽህሃን]* አካውንት|በፎቶ[ሻሽህሃን]* አካውንት|የውሸት አካውንት|የውሸት ፕሮፋይል)")
        )
        private val IMPERSONATION_OROMO = listOf(
            Regex("\\b(maqaa\\s+ke{1,2}ti{1,2}n\\s+aka{1,2}wunti{1,2}|piroofa{1,2}yili{1,2}\\s+soba{1,2})\\b")
        )
        private val IMPERSONATION_ENGLISH = listOf(
            Regex("\\b(created another account|made a (fake )?profile|impersonating you|account with your name|profile with your photo|(i am from|calling from|from) (telebirr|cbe|ethio telecom|bank|security).*(suspended|verify with your (id|pin|otp)|confirm your account))\\b", RegexOption.IGNORE_CASE)
        )

        // 10. GUARDS: Negation
        private val AMHARIC_NEGATION_VERBS = listOf(
            Regex("(አልገድል[^\\s]*ም|አላጠፋ[^\\s]*ም|አልደበድብ[^\\s]*ም|አላቃጥል[^\\s]*ም|አላበላሽ[^\\s]*ም|አላሰራጭ[^\\s]*ም|አላወጣ[^\\s]*ም|አላሳይ[^\\s]*ም|አልልክ[^\\s]*ም|አላጋልጥ[^\\s]*ም|አልለጥፍ[^\\s]*ም|አልለቀው[^\\s]*ም|አልከታተል[^\\s]*ም|አላሳድድ[^\\s]*ም|አልጎዳ[^\\s]*ም|አላስፈራራ[^\\s]*ም|አልተውሽም)")
        )
        private val OROMO_NEGATION_VERBS = listOf(
            Regex("\\b(hin|homaa hin)\\s+(ajjees|ajees|balleess|bales|dhaab|dhab|hordof|baas|bas|maxxans|maxans|saaxil|saxil|agarsiis|agarsis|ciis|cis|miidh|midh|doorsis|sodaachis)[^\\s]*\\b"),
            Regex("\\b(si hin ajjeesu|si hin miidhu|hin maxxansu|hin saaxilu|si hin hordofu|hin doorsisu)\\b")
        )
        private val ENGLISH_NEGATION_PATTERNS = listOf(
            Regex("\\b(i (would|will) never hurt you|i won't (kill|hurt|leak)|i will not (kill|hurt|leak|post)|never leak|promise i won't)\\b", RegexOption.IGNORE_CASE)
        )

        // 11. GUARDS: Reported speech & awareness
        private val REPORTED_SPEECH_AWARENESS_PATTERNS = listOf(
            Regex("(ዛቻ ደርሶብኛል|ዛተብኝ|አስፈራራኝ|ነገረኝ|ብላ ነገረችኝ|ስለ ትንኮሳ|ስለ ብላክሜይል|ሪፖርት አደረግኩ|ግንዛቤ|ትምህርት)"),
            Regex("\\b(na doorsise|na doorsifte|naan jedhe|naan jette|hiriyaa koo gargaaruuf|hubannoo|barnoota|oduu|qorannoo|ittisa doorsisaa)\\b"),
            Regex("\\b(he told me|she told me|they told me|someone threatened me|threatened to|reporting this|police report|awareness training|studying digital safety)\\b", RegexOption.IGNORE_CASE)
        )
    }
}

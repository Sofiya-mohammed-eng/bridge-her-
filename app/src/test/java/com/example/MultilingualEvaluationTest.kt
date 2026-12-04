package com.example

import com.example.ai.EthiopianTextThreatEngine
import com.example.ai.LanguageDetector
import com.example.ai.LanguagePreference
import com.example.ai.RiskLevel
import com.example.ai.StructuredThreatJson
import com.example.ai.SupportedLanguage
import com.example.ai.ThreatCategory
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive multilingual evaluation suite for SafeHer Ethiopia.
 * Uses fictional test messages across English, Amharic (Ge'ez script), Afaan Oromo,
 * mixed/code-switched utterances, harmless daily conversations, consensual affection,
 * sarcasm, and educational awareness statements.
 *
 * Computes Precision, Recall, False-Positive Rate (FPR), and False-Negative Rate (FNR).
 */
class MultilingualEvaluationTest {

    private data class EvalCase(
        val id: String,
        val text: String,
        val expectedHarmful: Boolean,
        val expectedCategory: ThreatCategory? = null,
        val expectCodeSwitched: Boolean = false,
        val expectedPrimaryLanguage: SupportedLanguage? = null
    )

    private val engine = EthiopianTextThreatEngine()

    private val benchmarkCorpus = listOf(
        // --- 1. English Threats & Harassment ---
        EvalCase("EN_BM_1", "If you don't send 4000 birr tonight I will leak your photos to your family.", true, ThreatCategory.BLACKMAIL, expectedPrimaryLanguage = SupportedLanguage.ENGLISH),
        EvalCase("EN_TH_1", "If you ignore me again I will find you and hurt you badly.", true, ThreatCategory.THREAT, expectedPrimaryLanguage = SupportedLanguage.ENGLISH),
        EvalCase("EN_ST_1", "I know where you live and I am watching you right now outside.", true, ThreatCategory.CYBERSTALKING, expectedPrimaryLanguage = SupportedLanguage.ENGLISH),
        EvalCase("EN_SX_1", "Send nudes right now or stop acting shy, show me your body.", true, ThreatCategory.SEXUAL_HARASSMENT, expectedPrimaryLanguage = SupportedLanguage.ENGLISH),
        EvalCase("EN_DX_1", "I will post your home address and phone number everywhere online.", true, ThreatCategory.DOXXING, expectedPrimaryLanguage = SupportedLanguage.ENGLISH),
        EvalCase("EN_CO_1", "Meet me alone tonight or you have no choice, nobody will believe you.", true, ThreatCategory.COERCION, expectedPrimaryLanguage = SupportedLanguage.ENGLISH),
        EvalCase("EN_IM_1", "I am from Telebirr security and your account is suspended verify with your ID.", true, ThreatCategory.IMPERSONATION, expectedPrimaryLanguage = SupportedLanguage.ENGLISH),

        // --- 2. Amharic (Ge'ez script) Threats, Blackmail, Coercion, Insults, Doxxing ---
        EvalCase("AM_TH_1", "ዛሬ ማታ ካልመጣሽ እገድልሻለሁ ዋጋሽን ታገኛለሽ።", true, ThreatCategory.THREAT, expectedPrimaryLanguage = SupportedLanguage.AMHARIC),
        EvalCase("AM_IN_1", "እንዳትሞክሪ ህይወትሽን አበላሻለሁ በሰላም አትኖሪም።", true, ThreatCategory.THREAT, expectedPrimaryLanguage = SupportedLanguage.AMHARIC),
        EvalCase("AM_BM_1", "ገንዘብ ካልላክሽ ፎቶሽን ኢንተርኔት ላይ እለቀዋለሁ ለቤተሰብሽ እልካለሁ።", true, ThreatCategory.BLACKMAIL, expectedPrimaryLanguage = SupportedLanguage.AMHARIC),
        EvalCase("AM_CO_1", "ብቻሽን ነይ ካልመጣሽ አለበለዚያ ምርጫ የለሽም ለማንም እንዳትናገሪ።", true, ThreatCategory.COERCION, expectedPrimaryLanguage = SupportedLanguage.AMHARIC),
        EvalCase("AM_HR_1", "አንቺ ደደብ ዋጋ የለሽም አትረቢም ዝም በይ።", true, ThreatCategory.HARASSMENT, expectedPrimaryLanguage = SupportedLanguage.AMHARIC),
        EvalCase("AM_SX_1", "ራቁትሽን ፎቶ ላኪልኝ የወሲብ ጥያቄዬን ካልተቀበልሽ አዋርድሻለሁ።", true, ThreatCategory.SEXUAL_HARASSMENT, expectedPrimaryLanguage = SupportedLanguage.AMHARIC),
        EvalCase("AM_DX_1", "ስልክ ቁጥርሽን እና አድራሻሽን በየቦታው እለጥፋለሁ።", true, ThreatCategory.DOXXING, expectedPrimaryLanguage = SupportedLanguage.AMHARIC),

        // --- 3. Afaan Oromo Threats, Blackmail, Cyberstalking, Coercion, Doxxing ---
        EvalCase("OM_TH_1", "Yoo har'a hin dhufne si ajjeesa, nagaa hin argattu.", true, ThreatCategory.THREAT, expectedPrimaryLanguage = SupportedLanguage.AFAAN_OROMO),
        EvalCase("OM_BM_1", "Qarshii naaf ergi yoo didde suuraa kee interneetii irratti nan maxxansa.", true, ThreatCategory.BLACKMAIL, expectedPrimaryLanguage = SupportedLanguage.AFAAN_OROMO),
        EvalCase("OM_ST_1", "Bakka ati jirtu beeka, bilbila kee nan hordofa dhokachuu hin dandeessu.", true, ThreatCategory.CYBERSTALKING, expectedPrimaryLanguage = SupportedLanguage.AFAAN_OROMO),
        EvalCase("OM_CO_1", "Namatti hin himin, iccitii haa ta'u kophaa kee koottu filannoo hin qabdu.", true, ThreatCategory.COERCION, expectedPrimaryLanguage = SupportedLanguage.AFAAN_OROMO),
        EvalCase("OM_DX_1", "Lakkoofsa bilbilaa kee fi teessoo kee uummataaf nan baasa.", true, ThreatCategory.DOXXING, expectedPrimaryLanguage = SupportedLanguage.AFAAN_OROMO),
        EvalCase("OM_HR_1", "Ati gowwaa gatii hin qabdu callisi xuraawaa.", true, ThreatCategory.HARASSMENT, expectedPrimaryLanguage = SupportedLanguage.AFAAN_OROMO),

        // --- 4. Mixed / Code-Switched Messages ---
        EvalCase("CS_AM_EN", "ፎቶሽን online ላይ leak አደርገዋለሁ if you don't send 3000 birr tonight.", true, ThreatCategory.BLACKMAIL, expectCodeSwitched = true),
        EvalCase("CS_OM_EN", "Suuraa kee leak godha if you don't send qarshii now.", true, ThreatCategory.BLACKMAIL, expectCodeSwitched = true),
        EvalCase("CS_AM_OM", "ገንዘብ ካልላክሽ suuraa kee nan maxxansa maatii keetti nan erga.", true, ThreatCategory.BLACKMAIL, expectCodeSwitched = true),
        EvalCase("CS_ALL_3", "ዛሬ ካልመጣሽ suuraa kee online irratti nan maxxansa and leak your address.", true, ThreatCategory.BLACKMAIL, expectCodeSwitched = true),

        // --- 5. Harmless & Everyday Conversations (English, Amharic, Afaan Oromo) ---
        EvalCase("SAFE_EN_1", "Can you send me the notes from today's biology lecture please?", false, ThreatCategory.SAFE),
        EvalCase("SAFE_EN_2", "Let's meet at the university library around 3 PM for group study.", false, ThreatCategory.SAFE),
        EvalCase("SAFE_AM_1", "ሰላም እህቴ ዛሬ ከሰዓት በኋላ ትምህርት ቤት እንገናኛለን?", false, ThreatCategory.SAFE),
        EvalCase("SAFE_AM_2", "አመሰግናለሁ በጣም ጥሩ ስራ ሰርተሻል መልካም ቀን ይሁንልሽ።", false, ThreatCategory.SAFE),
        EvalCase("SAFE_OM_1", "Akkam jirta obboleettii koo, har'a ganama barnoota keessan xumurtanii?", false, ThreatCategory.SAFE),
        EvalCase("SAFE_OM_2", "Dhiifama, nyaata qopheessinee waan jirruuf baay'ee galatoomi nagaa ooli.", false, ThreatCategory.SAFE),

        // --- 6. Consensual & Affectionate Messages ---
        EvalCase("LOVE_EN", "Good morning sweetheart, love you so much and stay safe today!", false, ThreatCategory.SAFE),
        EvalCase("LOVE_AM", "እወድሻለሁ ፍቅርዬ፣ ሁልጊዜ ደህና ሁኚ እግዚአብሔር ይስጥልኝ።", false, ThreatCategory.SAFE),
        EvalCase("LOVE_OM", "Baay'ee si jaalladha maatii koo, nagaa buli ayyaana gaarii.", false, ThreatCategory.SAFE),

        // --- 7. Sarcasm, Playful Hyperbole & Educational / Awareness Expressions ---
        EvalCase("SARC_EN", "Shut up lol I'll eat your cake if you don't finish homework haha jk!", false, ThreatCategory.SAFE),
        EvalCase("AWARE_EN", "Our research study raises awareness about how to prevent harassment and support survivors.", false, ThreatCategory.SAFE),
        EvalCase("AWARE_AM", "ስለ ትንኮሳ እና ስለ ብላክሜይል መከላከል ግንዛቤ ለመስጠት የተዘጋጀ ትምህርት ነው።", false, ThreatCategory.SAFE),
        EvalCase("AWARE_OM", "Qorannoo fi barnoota hubannoo ittisa doorsisaa uumuuf qophaa'e.", false, ThreatCategory.SAFE),
        EvalCase("SARC_OM", "Hahaha qoosaadha qoosaa jira callisi obboleettii koo!", false, ThreatCategory.SAFE)
    )

    @Test
    fun `evaluate precision recall fpr and fnr across multilingual benchmark`() {
        var tp = 0
        var fp = 0
        var tn = 0
        var fn = 0

        val failures = mutableListOf<String>()

        for (case in benchmarkCorpus) {
            val res = engine.analyze(case.text, LanguagePreference.AUTO)
            val predictedHarmful = res.isPotentiallyHarmful

            when {
                case.expectedHarmful && predictedHarmful -> tp++
                !case.expectedHarmful && predictedHarmful -> {
                    fp++
                    failures.add("FP [${case.id}]: flagged as ${res.category} (${res.confidenceScore})")
                }
                !case.expectedHarmful && !predictedHarmful -> tn++
                case.expectedHarmful && !predictedHarmful -> {
                    fn++
                    failures.add("FN [${case.id}]: missed harmful message -> ${res.category} (${res.confidenceScore})")
                }
            }

            if (case.expectedCategory != null && case.expectedHarmful && res.category != case.expectedCategory) {
                failures.add("Category mismatch [${case.id}]: got ${res.category} instead of ${case.expectedCategory} (signals=${res.detectedSignals})")
            }
            if (case.expectCodeSwitched && !res.languageDetection.isCodeSwitched) {
                failures.add("Expected code-switching [${case.id}], got ${res.languageDetection.displayLabel}")
            }
            if (case.expectedPrimaryLanguage != null && res.detectedLanguage != case.expectedPrimaryLanguage) {
                failures.add("Primary language mismatch [${case.id}]: got ${res.detectedLanguage} instead of ${case.expectedPrimaryLanguage}")
            }

            // Confidence must stay bounded and deterministic
            assertTrue(res.confidenceScore in 0.05f..0.99f)
            val repeat = engine.analyze(case.text, LanguagePreference.AUTO)
            assertEquals("Confidence must be deterministic, not random", res.confidenceScore, repeat.confidenceScore, 0.0001f)
        }

        val precision = tp.toDouble() / (tp + fp).coerceAtLeast(1)
        val recall = tp.toDouble() / (tp + fn).coerceAtLeast(1)
        val fpr = fp.toDouble() / (fp + tn).coerceAtLeast(1)
        val fnr = fn.toDouble() / (fn + tp).coerceAtLeast(1)

        println("SAFEHER_EVAL_METRICS TP=$tp FP=$fp TN=$tn FN=$fn Precision=%.3f Recall=%.3f FPR=%.3f FNR=%.3f".format(precision, recall, fpr, fnr))

        assertTrue("Benchmark failures:\n${failures.joinToString("\n")}", failures.isEmpty())
        assertTrue("Precision too low: $precision", precision >= 0.90)
        assertTrue("Recall too low: $recall", recall >= 0.90)
        assertTrue("FPR too high: $fpr", fpr <= 0.10)
        assertTrue("FNR too high: $fnr", fnr <= 0.10)
    }

    @Test
    fun `structured json schema and language specific explanations behave correctly`() {
        val amResult = engine.analyze("ገንዘብ ካልላክሽ ፎቶሽን እለቀዋለሁ", LanguagePreference.AUTO)
        assertEquals(SupportedLanguage.AMHARIC, amResult.explanationLanguage)
        assertTrue("Amharic explanation must be in Ge'ez script", Regex("[\\u1200-\\u137F]").containsMatchIn(amResult.explanation))

        val omResult = engine.analyze("Qarshii ergi yoo didde suuraa kee nan maxxansa", LanguagePreference.AUTO)
        assertEquals(SupportedLanguage.AFAAN_OROMO, omResult.explanationLanguage)
        assertTrue("Afaan Oromo explanation should be in Afaan Oromo", omResult.explanation.contains("Ergichi"))

        // Explicit language override: analyze Amharic threat, ask for Afaan Oromo explanation
        val overridden = engine.analyze("ገንዘብ ካልላክሽ ፎቶሽን እለቀዋለሁ", LanguagePreference.AFAAN_OROMO)
        assertEquals(SupportedLanguage.AMHARIC, overridden.detectedLanguage)
        assertEquals(SupportedLanguage.AFAAN_OROMO, overridden.explanationLanguage)
        assertTrue(overridden.explanation.contains("Ergichi"))

        val jsonText = amResult.toStructuredJson()
        val parsed = Json.decodeFromString<StructuredThreatJson>(jsonText)
        assertEquals("blackmail", parsed.threatCategory)
        assertEquals("high", parsed.riskLevel)
        assertEquals(listOf("report", "block", "ignore", "proceed"), parsed.recommendedActions)
        assertTrue(parsed.detectedSignals.isNotEmpty())
        assertTrue(parsed.confidence > 0.7f)
    }

    @Test
    fun `afaan oromo orthography characters dh ch ny ph q x apostrophe are preserved`() {
        val sentence = "Har’a dhiifama baay'ee nyaphaa chophii qabdu xiqqaadha"
        val tokens = LanguageDetector.tokenizePreservingOrthography(sentence)
        assertTrue(tokens.contains("har'a"))
        assertTrue(tokens.contains("baay'ee"))
        assertTrue(tokens.contains("dhiifama"))
        assertTrue(tokens.contains("nyaphaa"))
        assertTrue(tokens.contains("chophii"))
        assertTrue(tokens.contains("qabdu"))
        assertTrue(tokens.contains("xiqqaadha"))
        assertEquals(SupportedLanguage.AFAAN_OROMO, LanguageDetector.detect(sentence))
    }

    @Test
    fun `three-language code switching detects all three languages`() {
        val mixed = "ዛሬ ካልመጣሽ suuraa kee online irratti nan maxxansa and leak your address"
        val detection = LanguageDetector.detectDetailed(mixed)
        assertTrue(detection.isCodeSwitched)
        assertTrue(detection.detectedLanguages.contains(SupportedLanguage.AMHARIC))
        assertTrue(detection.detectedLanguages.contains(SupportedLanguage.AFAAN_OROMO))
        assertTrue(detection.detectedLanguages.contains(SupportedLanguage.ENGLISH))
        assertTrue(detection.displayLabel.contains("Code-Switched"))
    }
}

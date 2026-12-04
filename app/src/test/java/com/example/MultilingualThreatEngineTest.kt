package com.example

import com.example.ai.LanguagePreference
import com.example.ai.SupportedLanguage
import com.example.ai.ThreatCategory
import com.example.ai.litert.MultilingualThreatEngine
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MultilingualThreatEngineTest {

    private lateinit var engine: MultilingualThreatEngine

    @Before
    fun setUp() {
        engine = MultilingualThreatEngine.fromBundledFiles()
    }

    @After
    fun tearDown() {
        engine.close()
    }

    @Test
    fun `tokenizer preserves oromo orthography ethiopic ge'ez ngrams and english subwords`() {
        val mixed = "ዛሬ ካልመጣሽ har'a dhiifama suuraa kee leak godha"
        val tokenized = engine.tokenizer.tokenize(mixed)

        assertTrue("Expected non-empty vocab token IDs", tokenized.tokenIds.isNotEmpty())
        assertTrue("Expected Ethiopic character count > 0", tokenized.ethiopicCharCount > 0)
        assertTrue("Expected Latin character count > 0", tokenized.latinCharCount > 0)
        assertTrue("Expected Oromo orthography words > 0", tokenized.oromoOrthographicWordCount > 0)
        assertTrue(tokenized.words.contains("har'a"))
        assertTrue(tokenized.words.contains("dhiifama"))
        assertTrue(tokenized.matchedVocabTokens.any { it.startsWith("e:") })
        assertTrue(tokenized.matchedVocabTokens.any { it.startsWith("w:") })
        assertEquals(engine.tokenizer.vocabSize, tokenized.featureVector.size)
    }

    @Test
    fun `bundled litert language detector detects single and mixed languages`() {
        val enDiag = engine.analyzeWithDiagnostics("I will post your home address everywhere online")
        assertEquals(SupportedLanguage.ENGLISH, enDiag.textThreatResult.detectedLanguage)
        assertTrue(enDiag.languageProbabilities[SupportedLanguage.ENGLISH]!! >= 0.70f)
        assertFalse(enDiag.textThreatResult.languageDetection.isCodeSwitched)

        val amDiag = engine.analyzeWithDiagnostics("ገንዘብ ካልላክሽ ፎቶሽን ኢንተርኔት ላይ እለቀዋለሁ")
        assertEquals(SupportedLanguage.AMHARIC, amDiag.textThreatResult.detectedLanguage)
        assertTrue(amDiag.languageProbabilities[SupportedLanguage.AMHARIC]!! >= 0.70f)

        val omDiag = engine.analyzeWithDiagnostics("Qarshii naaf ergi yoo didde suuraa kee nan maxxansa")
        assertEquals(SupportedLanguage.AFAAN_OROMO, omDiag.textThreatResult.detectedLanguage)
        assertTrue(omDiag.languageProbabilities[SupportedLanguage.AFAAN_OROMO]!! >= 0.70f)

        val threeWayDiag = engine.analyzeWithDiagnostics(
            "ዛሬ ካልመጣሽ suuraa kee online irratti nan maxxansa and leak your photos"
        )
        assertTrue(threeWayDiag.textThreatResult.languageDetection.isCodeSwitched)
        assertTrue(threeWayDiag.languageProbabilities[SupportedLanguage.ENGLISH]!! >= 0.50f)
        assertTrue(threeWayDiag.languageProbabilities[SupportedLanguage.AMHARIC]!! >= 0.50f)
        assertTrue(threeWayDiag.languageProbabilities[SupportedLanguage.AFAAN_OROMO]!! >= 0.50f)
        assertTrue(threeWayDiag.textThreatResult.languageDetection.detectedLanguages.size == 3)
    }

    @Test
    fun `bundled litert threat classifier classifies threats accurately offline`() = runBlocking {
        val blackmail = engine.analyzeWithDiagnosticsAsync(
            "ፎቶሽን online ላይ leak አደርገዋለሁ if you don't send 3000 birr tonight",
            LanguagePreference.AUTO
        )
        assertEquals(ThreatCategory.BLACKMAIL, blackmail.textThreatResult.category)
        assertTrue(blackmail.textThreatResult.isPotentiallyHarmful)
        assertEquals(MultilingualThreatEngine.MODEL_VERSION, blackmail.textThreatResult.modelVersion)
        assertTrue(
            "Expected LiteRT blackmail class probability >= 0.50, got ${blackmail.threatClassProbabilities[ThreatCategory.BLACKMAIL]}",
            blackmail.threatClassProbabilities[ThreatCategory.BLACKMAIL]!! >= 0.50f
        )

        val safeOromo = engine.analyzeWithDiagnosticsAsync(
            "Sin jaalladha obboleettii koo, nagaa ooli!",
            LanguagePreference.AUTO
        )
        assertEquals(ThreatCategory.SAFE, safeOromo.textThreatResult.category)
        assertFalse(safeOromo.textThreatResult.isPotentiallyHarmful)
        assertTrue(safeOromo.threatClassProbabilities[ThreatCategory.SAFE]!! >= 0.60f)
    }

    @Test
    fun `manual language mode and preferred explanation language work independently`() {
        // Automatic detection enabled, preferred explanation explicitly set to Afaan Oromo
        val autoWithOromoExplain = engine.analyze(
            rawText = "If you don't send me 5000 birr tonight I will leak your photos.",
            languagePreference = LanguagePreference.AFAAN_OROMO,
            autoDetectLanguage = true
        )
        assertEquals(SupportedLanguage.ENGLISH, autoWithOromoExplain.detectedLanguage)
        assertEquals(SupportedLanguage.AFAAN_OROMO, autoWithOromoExplain.explanationLanguage)
        assertTrue(autoWithOromoExplain.explanation.contains("Ergichi"))

        // Manual language selection set to Amharic, preferred explanation set to Match Detected (AUTO)
        val manualAmharic = engine.analyze(
            rawText = "ገንዘብ ካልላክሽ ፎቶሽን እለቀዋለሁ",
            languagePreference = LanguagePreference.AUTO,
            autoDetectLanguage = false,
            manualAnalysisLanguage = LanguagePreference.AMHARIC
        )
        assertEquals(SupportedLanguage.AMHARIC, manualAmharic.detectedLanguage)
        assertEquals(SupportedLanguage.AMHARIC, manualAmharic.explanationLanguage)
        assertTrue(manualAmharic.languageDetection.displayLabel.contains("Manual"))
        assertTrue(Regex("[\\u1200-\\u137F]").containsMatchIn(manualAmharic.explanation))
    }

    @Test
    fun `detectLanguage identifies single languages using on-device heuristics`() {
        val en = engine.detectLanguage("If you don't send me 5000 birr tonight, today's photos go online.")
        assertEquals(SupportedLanguage.ENGLISH, en.primaryLanguage)
        assertFalse(en.isCodeSwitched)
        assertEquals(listOf(SupportedLanguage.ENGLISH), en.detectedLanguages)

        val amGeez = engine.detectLanguage("ሰላም እህቴ ዛሬ ደህና ነሽ?")
        assertEquals(SupportedLanguage.AMHARIC, amGeez.primaryLanguage)
        assertFalse(amGeez.isCodeSwitched)
        assertEquals(listOf(SupportedLanguage.AMHARIC), amGeez.detectedLanguages)

        val amTranslit = engine.detectLanguage("Selam endemin nesh, genzeb kalseteshign foton ilekewalehu")
        assertEquals(SupportedLanguage.AMHARIC, amTranslit.primaryLanguage)
        assertFalse(amTranslit.isCodeSwitched)

        val om = engine.detectLanguage("Har’a dhiifama baay'ee nyaphaa chophii qabdu xiqqaadha")
        assertEquals(SupportedLanguage.AFAAN_OROMO, om.primaryLanguage)
        assertFalse(om.isCodeSwitched)
        assertEquals(listOf(SupportedLanguage.AFAAN_OROMO), om.detectedLanguages)

        val omUnseenOrtho = engine.detectLanguage("Dhalootaa qophii barreeffama ta'uu danda'a")
        assertEquals(SupportedLanguage.AFAAN_OROMO, omUnseenOrtho.primaryLanguage)
        assertFalse(omUnseenOrtho.isCodeSwitched)

        val empty = engine.detectLanguage("   12345 ?!  ")
        assertEquals(SupportedLanguage.UNKNOWN, empty.primaryLanguage)
        assertFalse(empty.isCodeSwitched)
        assertTrue(empty.detectedLanguages.isEmpty())
    }

    @Test
    fun `detectLanguage identifies mixed and code-switched strings accurately`() {
        val amEn = engine.detectLanguage("ፎቶሽን online ላይ leak አደርገዋለሁ if you don't send money tonight.")
        assertTrue(amEn.isCodeSwitched)
        assertTrue(amEn.detectedLanguages.containsAll(listOf(SupportedLanguage.AMHARIC, SupportedLanguage.ENGLISH)))
        assertTrue(amEn.displayLabel.contains("Code-Switched"))

        val omEn = engine.detectLanguage("Suuraa kee leak godha if you don't send qarshii now.")
        assertTrue(omEn.isCodeSwitched)
        assertTrue(omEn.detectedLanguages.containsAll(listOf(SupportedLanguage.AFAAN_OROMO, SupportedLanguage.ENGLISH)))

        val amOm = engine.detectLanguage("ገንዘብ ካልላክሽ suuraa kee nan maxxansa maatii keetti nan erga.")
        assertTrue(amOm.isCodeSwitched)
        assertTrue(amOm.detectedLanguages.containsAll(listOf(SupportedLanguage.AMHARIC, SupportedLanguage.AFAAN_OROMO)))

        val allThree = engine.detectLanguage("ዛሬ ካልመጣሽ suuraa kee online irratti nan maxxansa and leak your address.")
        assertTrue(allThree.isCodeSwitched)
        assertEquals(3, allThree.detectedLanguages.size)
        assertTrue(
            allThree.detectedLanguages.containsAll(
                listOf(SupportedLanguage.AMHARIC, SupportedLanguage.AFAAN_OROMO, SupportedLanguage.ENGLISH)
            )
        )

        val shortMixed = engine.detectLanguage("ሰላም hello")
        assertTrue(shortMixed.isCodeSwitched)
        assertTrue(shortMixed.detectedLanguages.containsAll(listOf(SupportedLanguage.AMHARIC, SupportedLanguage.ENGLISH)))

        val manual = engine.detectLanguage(
            rawText = "Hello sister",
            autoDetectLanguage = false,
            manualAnalysisLanguage = LanguagePreference.AFAAN_OROMO
        )
        assertEquals(SupportedLanguage.AFAAN_OROMO, manual.primaryLanguage)
        assertTrue(manual.displayLabel.contains("Manual"))
    }
}

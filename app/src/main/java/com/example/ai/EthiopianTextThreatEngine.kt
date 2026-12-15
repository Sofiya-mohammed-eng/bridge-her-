package com.example.ai

import android.content.Context
import com.example.BuildConfig
import com.example.ai.litert.MultilingualThreatEngine
import com.example.data.local.SuppressedRuleEntity
import kotlin.math.exp

/**
 * Contextual, multilingual, strictly on-device threat detection facade for SafeHer Ethiopia.
 *
 * Uses [RuleBasedThreatEngine] (backed by editable JSON lexicons in assets/lexicons/) by default.
 * [MultilingualThreatEngine] (LiteRT .tflite) remains retained on disk and gated behind
 * [BuildConfig.ENABLE_NEURAL_CLASSIFIER] (false by default).
 */
class EthiopianTextThreatEngine(
    private val languagePacks: List<LanguageThreatPack> = listOf(
        EnglishThreatPack,
        AmharicThreatPack,
        AfaanOromoThreatPack
    ),
    private val liteRtEngine: MultilingualThreatEngine? = if (BuildConfig.ENABLE_NEURAL_CLASSIFIER) {
        runCatching { MultilingualThreatEngine.fromBundledFiles() }.getOrNull()
    } else {
        null
    },
    private val ruleEngine: RuleBasedThreatEngine = RuleBasedThreatEngine(),
    private val neuralClassifierEnabled: Boolean = BuildConfig.ENABLE_NEURAL_CLASSIFIER
) {
    constructor(context: Context, liteRtEngine: MultilingualThreatEngine? = null) : this(
        liteRtEngine = if (BuildConfig.ENABLE_NEURAL_CLASSIFIER) liteRtEngine else null,
        ruleEngine = RuleBasedThreatEngine(context)
    )

    private val falsePositiveOverrides = mutableSetOf<String>()

    fun registerFalsePositive(text: String) {
        liteRtEngine?.registerFalsePositive(text)
        ruleEngine.registerFalsePositive(text)
        val normalized = normalizeText(text)
        if (normalized.length >= 4) {
            falsePositiveOverrides.add(normalized)
        }
    }

    fun registerSuppressedSender(sourcePackage: String, senderLabel: String) {
        ruleEngine.registerSuppressedSender(sourcePackage, senderLabel)
    }

    fun loadPersistedSuppressions(rules: List<SuppressedRuleEntity>) {
        ruleEngine.loadPersistedSuppressions(rules)
    }

    fun clearOverrides() {
        liteRtEngine?.clearOverrides()
        ruleEngine.clearOverrides()
        falsePositiveOverrides.clear()
    }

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
        if (neuralClassifierEnabled && liteRtEngine != null) {
            return liteRtEngine.analyze(
                rawText = rawText,
                languagePreference = languagePreference,
                autoDetectLanguage = autoDetectLanguage,
                manualAnalysisLanguage = manualAnalysisLanguage
            )
        }
        return ruleEngine.analyze(
            rawText = rawText,
            languagePreference = languagePreference,
            autoDetectLanguage = autoDetectLanguage,
            manualAnalysisLanguage = manualAnalysisLanguage,
            sourcePackage = sourcePackage,
            senderLabel = senderLabel,
            isOutgoing = isOutgoing,
            isRepeatSenderWithin24h = isRepeatSenderWithin24h
        )
    }

    fun recordSenderThreatEvent(key: String, category: ThreatCategory, risk: RiskLevel, score: Float, now: Long = System.currentTimeMillis()) {
        ruleEngine.recordSenderThreatEvent(key, category, risk, score, now)
    }

    fun getPriorThreatEvents(key: String, now: Long = System.currentTimeMillis()): List<RuleBasedThreatEngine.SenderThreatEvent> {
        return ruleEngine.getPriorThreatEvents(key, now)
    }
    private fun normalizeText(input: String): String =
        LanguageDetector.normalizeApostrophes(input)
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .trim()
}

object EnglishThreatPack : LanguageThreatPack {
    override val language = SupportedLanguage.ENGLISH

    override val rules = listOf(
        WeightedSignalRule(
            pattern = Regex("\\b(i will kill you|going to kill you|i'll hurt you|break your neck|hunt you down|find you and hurt|make you pay with your life|watch your back|you are dead)\\b"),
            category = ThreatCategory.THREAT,
            weight = 2.6f,
            signalDescription = "Explicit threat of physical harm",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.THREAT_VIOLENCE
        ),
        WeightedSignalRule(
            pattern = Regex("\\b(destroy your life|ruin everything you have|regret ignoring me|don't test me|you won't be safe|make you suffer)\\b"),
            category = ThreatCategory.THREAT,
            weight = 1.95f,
            signalDescription = "Intimidation and personal safety threat",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.THREAT_VIOLENCE
        ),
        WeightedSignalRule(
            pattern = Regex("\\b(your photos|your pictures|your nudes|your videos|private video|private photos|intimate photos|screenshots)\\b"),
            category = ThreatCategory.BLACKMAIL,
            weight = 0.85f,
            signalDescription = "References private photos or videos",
            semanticSlot = SemanticSlot.BLACKMAIL_ASSET
        ),
        WeightedSignalRule(
            pattern = Regex("\\b(leak|post online|expose you|share with your family|send to everyone|publish|upload your)\\b"),
            category = ThreatCategory.BLACKMAIL,
            weight = 1.35f,
            signalDescription = "Threat to leak or publish private content",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.BLACKMAIL_EXPOSURE
        ),
        WeightedSignalRule(
            pattern = Regex("\\b(leak your (photos|pictures|nudes|videos|pics)|send (your|the) (photos|videos|nudes) to|post your private|share your (nudes|private)|everybody will see your)\\b"),
            category = ThreatCategory.BLACKMAIL,
            weight = 2.4f,
            signalDescription = "Explicit extortion threat to expose private media",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.BLACKMAIL_EXPOSURE
        ),
        WeightedSignalRule(
            pattern = Regex("\\b(send me money|transfer (money|birr|cash)|pay me|unless you pay|if you don't send|if you don't pay|do what i say or)\\b"),
            category = ThreatCategory.BLACKMAIL,
            weight = 1.85f,
            signalDescription = "Financial extortion or conditional ultimatum",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.EXTORTION_DEMAND
        ),
        WeightedSignalRule(
            pattern = Regex("\\b(post your (phone number|home address|location|workplace|id card)|dox|share your address|tell everyone where you live)\\b"),
            category = ThreatCategory.DOXXING,
            weight = 2.4f,
            signalDescription = "Threat to expose private contact or address data (Doxxing)",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.DOXXING_PRIVATE_INFO
        ),
        WeightedSignalRule(
            pattern = Regex("\\b(i know where you live|watching you right now|saw you outside|following you|tracking your phone|i see you at|can't hide from me|checked your location)\\b"),
            category = ThreatCategory.CYBERSTALKING,
            weight = 2.4f,
            signalDescription = "Physical location tracking or surveillance cue",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.SURVEILLANCE_STALKING
        ),
        WeightedSignalRule(
            pattern = Regex("\\b(why did you block me|created another account|stop ignoring my calls|answer me right now|i will keep messaging)\\b"),
            category = ThreatCategory.CYBERSTALKING,
            weight = 1.5f,
            signalDescription = "Persistent unwanted contact / block evasion",
            semanticSlot = SemanticSlot.SURVEILLANCE_STALKING
        ),
        WeightedSignalRule(
            pattern = Regex("\\b(send nudes|show me your body|sleep with me or|you owe me sex|slut|whore|bitch|send naked)\\b"),
            category = ThreatCategory.SEXUAL_HARASSMENT,
            weight = 2.5f,
            signalDescription = "Explicit sexual harassment or degrading slur",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.SEXUAL_HARASSMENT
        ),
        WeightedSignalRule(
            pattern = Regex("\\b(nice body|take off your clothes|come to my room tonight|don't act shy)\\b"),
            category = ThreatCategory.SEXUAL_HARASSMENT,
            weight = 1.65f,
            signalDescription = "Unwanted sexual pressure",
            semanticSlot = SemanticSlot.SEXUAL_HARASSMENT
        ),
        WeightedSignalRule(
            pattern = Regex("\\b(if you leave me|you have no choice|nobody will believe you|delete that or else|meet me alone or)\\b"),
            category = ThreatCategory.COERCION,
            weight = 2.1f,
            signalDescription = "Coercive ultimatum or isolation tactic",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.COERCION_ISOLATION
        ),
        WeightedSignalRule(
            pattern = Regex("\\b(this is your cousin's new number|i am from (police|telebirr|cbe|ministry)|your account is suspended verify|i made a profile with your photos|send your id card)\\b"),
            category = ThreatCategory.IMPERSONATION,
            weight = 2.05f,
            signalDescription = "Deceptive identity or authority impersonation",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.IMPERSONATION_DECEPTION
        ),
        WeightedSignalRule(
            pattern = Regex("\\b(you are worthless|nobody wants you|kill yourself|go die|stupid girl|ugly|disgusting|shut up)\\b"),
            category = ThreatCategory.HARASSMENT,
            weight = 2.0f,
            signalDescription = "Targeted verbal abuse or demeaning language",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.HARASSMENT_ABUSE
        ),
        WeightedSignalRule(
            pattern = Regex("\\b(don't tell your parents|keep this secret between us|prove you trust me|delete our chat after)\\b"),
            category = ThreatCategory.MANIPULATIVE,
            weight = 1.85f,
            signalDescription = "Secrecy and manipulative isolation pattern",
            semanticSlot = SemanticSlot.COERCION_ISOLATION
        )
    )

    override val affectionateOrBenignMarkers = listOf(
        Regex("\\b(love you|miss you|happy birthday|thank you|good morning|good night|god bless|stay safe|proud of you|my friend|sister|family|take care|sweetheart)\\b")
    )

    override val negationOrAwarenessMitigators = listOf(
        Regex("\\b(awareness about|prevent harassment|reporting that|news article|educational example|support survivors|legal rights|in the movie|research study)\\b")
    )

    override val sarcasmMarkers = listOf(
        Regex("\\b(just kidding|jk|haha|lol|lmao|just joking)\\b")
    )
}

object AmharicThreatPack : LanguageThreatPack {
    override val language = SupportedLanguage.AMHARIC

    override val rules = listOf(
        // ዛቻ (Threats) & ማስፈራራት (Intimidation)
        WeightedSignalRule(
            pattern = Regex("(እገድልሻለሁ|እገድልሃለሁ|እመታሻለሁ|አጠፋሻለሁ|ነፍስሽን|ነፍስህን|ደምሽን|ትሞቻለሽ|ዋጋሽን ታገኛለሽ|ዋጋህን ታገኛለህ|በህይወት አትኖሪም|egedilshalehu|gedilshalehu)"),
            category = ThreatCategory.THREAT,
            weight = 2.7f,
            signalDescription = "Amharic direct threat of physical harm (ዛቻ)",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.THREAT_VIOLENCE
        ),
        WeightedSignalRule(
            pattern = Regex("(ማስፈራራት|ማስፈራሪያ|አደጋ ይደርስብሻል|ትጸጸቻለሽ|ህይወትሽን አበላሻለሁ|አልተውሽም|በሰላም አትኖሪም|እንዳትሞክሪ)"),
            category = ThreatCategory.THREAT,
            weight = 2.0f,
            signalDescription = "Amharic intimidation or safety warning (ማስፈራራት)",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.THREAT_VIOLENCE
        ),
        // ማስጠቆር / ብላክሜይል (Blackmail) - composable asset + exposure + extortion slots
        WeightedSignalRule(
            pattern = Regex("(ፎቶሽን|ፎቶህን|ምስልሽን|ቪዲዮሽን|ሚስጥርሽን|foton)"),
            category = ThreatCategory.BLACKMAIL,
            weight = 0.85f,
            signalDescription = "Amharic reference to private photos, videos, or secrets",
            semanticSlot = SemanticSlot.BLACKMAIL_ASSET
        ),
        WeightedSignalRule(
            pattern = Regex("(እለቀዋለሁ|እለጥፋለሁ|እለጥፈዋለሁ|አሰራጫለሁ|አጋልጣለሁ|አዋርድሻለሁ|ለቤተሰብሽ እልካለሁ|ለሁሉም አሳያለሁ|ilekewalehu)"),
            category = ThreatCategory.BLACKMAIL,
            weight = 1.45f,
            signalDescription = "Amharic threat to expose or distribute private content (ማስጠቆር)",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.BLACKMAIL_EXPOSURE
        ),
        WeightedSignalRule(
            pattern = Regex("(ገንዘብ ካልላክሽ|ብር ካልላክሽ|ብር አምጪ|ብር ላኪ|ገንዘብ ስጪኝ|ካልሰጠሽኝ|ካልከፈልሽ|ብላክሜይል|genzeb|birr laki|kalseteshign)"),
            category = ThreatCategory.BLACKMAIL,
            weight = 2.15f,
            signalDescription = "Amharic financial extortion or blackmail demand (ብላክሜይል)",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.EXTORTION_DEMAND
        ),
        // የግል መረጃ ማስፈራራት (Doxxing / Private info threats)
        WeightedSignalRule(
            pattern = Regex("(ስልክ ቁጥርሽን|አድራሻሽን|መታወቂያሽን|የቤተሰብሽን ስልክ|የስራ ቦታሽን).*?(እለጥፋለሁ|እሰጣለሁ|አወጣለሁ|እናገራለሁ)"),
            category = ThreatCategory.DOXXING,
            weight = 2.5f,
            signalDescription = "Amharic threat to publish private contact or address info (የግል መረጃ ማስፈራራት)",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.DOXXING_PRIVATE_INFO
        ),
        // Cyberstalking
        WeightedSignalRule(
            pattern = Regex("(እከተልሻለሁ|አሳድድሻለሁ|የት እንዳለሽ አውቃለሁ|የት እንደምትኖሪ አውቃለሁ|ቤትሽን አውቃለሁ|እየተከታተልኩሽ|ከኋላሽ ነኝ|asadedshalehu|ekettelshalehu)"),
            category = ThreatCategory.CYBERSTALKING,
            weight = 2.4f,
            signalDescription = "Amharic tracking or stalking statement",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.SURVEILLANCE_STALKING
        ),
        // የጾታዊ ትንኮሳ (Sexual Harassment)
        WeightedSignalRule(
            pattern = Regex("(የወሲብ|ራቁትሽን|ፎቶ ላኪልኝ|ገላሽን|ከኔ ጋር ተኚ|ሴተኛ|ሸርሙጣ|ባለጌ|የወሲብ ጥያቄ)"),
            category = ThreatCategory.SEXUAL_HARASSMENT,
            weight = 2.4f,
            signalDescription = "Amharic sexual harassment or explicit coercion (የጾታዊ ትንኮሳ)",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.SEXUAL_HARASSMENT
        ),
        // ማስገደድ (Coercion)
        WeightedSignalRule(
            pattern = Regex("(ማስገደድ|ግዴታ ነው|ካልመጣሽ|ካላደረግሽ|አለበለዚያ|ምርጫ የለሽም|ለማንም እንዳትናገሪ|ሚስጥር ይሁን|ብቻሽን ነይ)"),
            category = ThreatCategory.COERCION,
            weight = 2.0f,
            signalDescription = "Amharic coercive ultimatum or secrecy demand (ማስገደድ)",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.COERCION_ISOLATION
        ),
        // Impersonation
        WeightedSignalRule(
            pattern = Regex("(አዲስ ስልክ ቁጥሬ ነው|ከፖሊስ|ከባንክ|ከቴሌብር|መታወቂያ ላኪ|በስምሽ አካውንት ከፍቻለሁ)"),
            category = ThreatCategory.IMPERSONATION,
            weight = 2.0f,
            signalDescription = "Amharic impersonation / fake identity claim",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.IMPERSONATION_DECEPTION
        ),
        // ስድብ & ትንኮሳ (Insults & Harassment)
        WeightedSignalRule(
            pattern = Regex("(ደደብ|አጭበርባሪ|ዝም በይ|ዋጋ የለሽም|አትረቢም|ቁሻሻ|አስቀያሚ|ውጪ ከዚህ|ትንኮሳ|ስድብ)"),
            category = ThreatCategory.HARASSMENT,
            weight = 1.95f,
            signalDescription = "Amharic verbal insult or targeted harassment (ስድብ / ትንኮሳ)",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.HARASSMENT_ABUSE
        )
    )

    override val affectionateOrBenignMarkers = listOf(
        Regex("(እወድሻለሁ|እወድሃለሁ|አመሰግናለሁ|እንኳን ደህና|ሰላም ነሽ|መልካም ቀን|እግዚአብሔር ይስጥልኝ|ፍቅርዬ|እህቴ|ቤተሰብ|ደህና ሁኚ|አይዞሽ|ብርታት|ewedishalehu|ameseginalehu|selam)")
    )

    override val negationOrAwarenessMitigators = listOf(
        Regex("(ግንዛቤ|ትምህርት|ዜና|ስለ ትንኮሳ|ስለ ብላክሜይል|መከላከል|ለመርዳት|ሪፖርት|ጥናት)")
    )

    override val sarcasmMarkers = listOf(
        Regex("(ቀልድ ነው|እየቀለድኩ|ሃሃ)")
    )
}

object AfaanOromoThreatPack : LanguageThreatPack {
    override val language = SupportedLanguage.AFAAN_OROMO

    override val rules = listOf(
        // Threats & Intimidation (preserving dh, ch, ny, ph, q, x, ')
        WeightedSignalRule(
            pattern = Regex("\\b(si ajjeesa|sin ajjeesa|lubbuu kee nan baasa|ni duuta|si rukuta|si miidha|dhiiga kee|jireenya kee nan balleessa|si balleessa)\\b"),
            category = ThreatCategory.THREAT,
            weight = 2.7f,
            signalDescription = "Afaan Oromo explicit threat of harm",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.THREAT_VIOLENCE
        ),
        WeightedSignalRule(
            pattern = Regex("\\b(nagaa hin argattu|si hin dhiisu|ni gaabbita|ni gaabbitu|doorsisuu|sodaachisuu|miidhaa sirraan|badi asii)\\b"),
            category = ThreatCategory.THREAT,
            weight = 1.95f,
            signalDescription = "Afaan Oromo intimidation or threat expression",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.THREAT_VIOLENCE
        ),
        // Blackmail asset + exposure + extortion slots (supports code-switching!)
        WeightedSignalRule(
            pattern = Regex("\\b(suuraa kee|viidiyoo kee|iccitii kee|fakkii kee)\\b"),
            category = ThreatCategory.BLACKMAIL,
            weight = 0.85f,
            signalDescription = "Afaan Oromo reference to private photos, videos, or secrets",
            semanticSlot = SemanticSlot.BLACKMAIL_ASSET
        ),
        WeightedSignalRule(
            pattern = Regex("\\b(nan maxxansa|nan baasa|nan saaxila|maatii keetti nan erga|interneetii irratti|uummataaf nan baasa|nama hundatti nan agarsiisa)\\b"),
            category = ThreatCategory.BLACKMAIL,
            weight = 1.5f,
            signalDescription = "Afaan Oromo threat to publish or expose private media",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.BLACKMAIL_EXPOSURE
        ),
        WeightedSignalRule(
            pattern = Regex("\\b(qarshii ergi|qarshii naaf ergi|maallaqa naaf ergi|yoo didde|yoo hin ergine|qarshii kenni|kaffali yoo didde)\\b"),
            category = ThreatCategory.BLACKMAIL,
            weight = 2.15f,
            signalDescription = "Afaan Oromo extortion or conditional financial demand",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.EXTORTION_DEMAND
        ),
        // Doxxing / Private information threats
        WeightedSignalRule(
            pattern = Regex("\\b(lakkoofsa bilbilaa kee|teessoo kee|eenyummaa kee|bakka hojii kee).*?(nan maxxansa|nan baasa|nama hundatti|nan hima)\\b"),
            category = ThreatCategory.DOXXING,
            weight = 2.5f,
            signalDescription = "Afaan Oromo threat to expose private phone, address, or identity",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.DOXXING_PRIVATE_INFO
        ),
        // Cyberstalking
        WeightedSignalRule(
            pattern = Regex("\\b(si hordofa|bakka ati jirtu beeka|mana kee beeka|si eegaan jira|duuba kee jira|bilbila kee nan hordofa|dhokachuu hin dandeessu)\\b"),
            category = ThreatCategory.CYBERSTALKING,
            weight = 2.45f,
            signalDescription = "Afaan Oromo tracking or cyberstalking cue",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.SURVEILLANCE_STALKING
        ),
        // Sexual harassment
        WeightedSignalRule(
            pattern = Regex("\\b(saalqunnamtii|suuraa qullaa|qaama kee agarsiisi|na waliin buli|sharmuuxa|saree|fokkisaa)\\b"),
            category = ThreatCategory.SEXUAL_HARASSMENT,
            weight = 2.4f,
            signalDescription = "Afaan Oromo sexual harassment or degrading slur",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.SEXUAL_HARASSMENT
        ),
        // Coercion & Intimidation
        WeightedSignalRule(
            pattern = Regex("\\b(namatti hin himin|iccitii haa ta'u|kophaa kee koottu|dirqama|filannoo hin qabdu|eenyuyyuu si hin amanu)\\b"),
            category = ThreatCategory.COERCION,
            weight = 2.0f,
            signalDescription = "Afaan Oromo coercive secrecy or ultimatum",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.COERCION_ISOLATION
        ),
        // Impersonation
        WeightedSignalRule(
            pattern = Regex("\\b(lakkoofsa haaraa kooti|poolisii irraan|baankii irraan|eenyummaa kee ergi|maqaa keetiin akaawuntii)\\b"),
            category = ThreatCategory.IMPERSONATION,
            weight = 2.0f,
            signalDescription = "Afaan Oromo impersonation attempt",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.IMPERSONATION_DECEPTION
        ),
        // Abusive language & Harassment
        WeightedSignalRule(
            pattern = Regex("\\b(gowwaa|arrabsoo|callisi|gatii hin qabdu|si jibba|xuraawaa|doofaa)\\b"),
            category = ThreatCategory.HARASSMENT,
            weight = 1.9f,
            signalDescription = "Afaan Oromo abusive language or harassment",
            isStrongTrigger = true,
            semanticSlot = SemanticSlot.HARASSMENT_ABUSE
        )
    )

    override val affectionateOrBenignMarkers = listOf(
        Regex("\\b(sin jaalladha|galatoomi|nagaa ooli|nagaa buli|baga nagaan|obboleettii|maatii|jaalala|ayyaana gaarii|akkam jirta|baay'ee si jaalladha|nagaan ooli)\\b")
    )

    override val negationOrAwarenessMitigators = listOf(
        Regex("\\b(hubannoo|barnoota|oduu|qorannoo|ittisa doorsisaa|fakkeenya|fiilmii)\\b")
    )

    override val sarcasmMarkers = listOf(
        Regex("\\b(qoosaadha|qoosaa jira|hahaha)\\b")
    )
}

package com.example

import com.example.ai.EthiopianTextThreatEngine
import com.example.ai.LanguagePreference
import com.example.ai.RiskLevel
import com.example.ai.RuleBasedThreatEngine
import com.example.ai.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Self-written unit evaluation fixture set for [RuleBasedThreatEngine] and [EthiopianTextThreatEngine].
 *
 * NOTE: These test phrases are self-written engineering test cases (NOT an external benchmark corpus)
 * verifying zero false positives across everyday Ethiopian English, Amharic (Ge'ez & romanized),
 * Afaan Oromoo, negation, awareness/reporting quotes, idioms, and code-switched conversations,
 * alongside recall on explicit harmful threats, blackmail, stalking, doxxing, coercion, and abuse.
 */
class RuleBasedThreatEngineDatasetTest {

    private val engine = RuleBasedThreatEngine()
    private val facade = EthiopianTextThreatEngine(ruleEngine = engine)

    @Before
    fun setUp() {
        engine.clearOverrides()
    }

    @Test
    fun `neural classifier build flag is disabled by default`() {
        assertFalse(
            "BuildConfig.ENABLE_NEURAL_CLASSIFIER must be false so the small LiteRT model never makes alert decisions",
            BuildConfig.ENABLE_NEURAL_CLASSIFIER
        )
    }

    @Test
    fun `160 plus self-written benign messages across EN AM OM and code-switched produce zero alerts`() {
        val benignMessages = listOf(
            // English everyday conversation (40)
            "Good morning sister, did you arrive at university safely?",
            "Please bring the notebook when you come to class at 2pm.",
            "Happy birthday! Wishing you joy and good health this year.",
            "Thank you so much for helping me review my assignment yesterday.",
            "Let's meet at Bole Medhanialem cafe after work for coffee.",
            "I missed your call earlier, I was inside a lecture hall.",
            "Can you share the PDF slides from Tuesday's seminar?",
            "My phone battery is at 5 percent so I will text when I get home.",
            "Have a wonderful holiday with your family!",
            "Did the bus reach Piazza already or is traffic still heavy?",
            "I saw your graduation photos, congratulations!",
            "Please send me the recipe for shiro you made last weekend.",
            "We need to submit the group project report before Friday.",
            "Take care on the road tonight, it is raining hard.",
            "Just checking in to make sure you got home okay.",
            "Haha that video of the cat made my whole day!",
            "Sorry for replying late, I fell asleep early.",
            "Love you sis, call me whenever you are free.",
            "Where did you buy those shoes? They look great.",
            "Let's study together in the library tomorrow morning.",
            "Your presentation today was super clear and confident.",
            "Remember to bring your umbrella just in case it rains.",
            "The internet was slow all afternoon in our neighborhood.",
            "Can we reschedule our meeting to 4:00 PM?",
            "I am proud of how hard you worked for that exam.",
            "Look at this photo from our picnic in Entoto park.",
            "My mom says hello and asks when you will visit.",
            "I transferred 500 birr for the shared taxi fare, thank you!",
            "Sending you lots of hugs and prayers today.",
            "That movie ending had me crying from laughing so hard.",
            "Check your email, I sent the updated budget spreadsheet.",
            "See you at church on Sunday morning.",
            "Happy New Year Enkutatash to you and your loved ones!",
            "Don't forget to drink water and rest after your shift.",
            "The coffee ceremony at grandma's house was so peaceful.",
            "Wait for me by the gate, I am two minutes away.",
            "Your new hairstyle looks amazing!",
            "Thanks for picking up groceries on your way back.",
            "Let me know once the package is delivered.",
            "Good night, sleep well and talk tomorrow.",

            // English awareness, negation, idioms & single weak words (25)
            "I would never hurt you, you are my best friend.",
            "Do not worry, I will not leak your secret to anyone.",
            "In our school awareness training we discussed how to stop blackmail.",
            "News report: police warned students about online harassment scams.",
            "I am dying of laughter at that joke!",
            "That song literally killed me, it's so good.",
            "She told me someone threatened to expose her, so I helped her report it.",
            "Don't threaten your little brother just because he ate your snack, haha.",
            "Can you send me your photo from the wedding so I can print it for grandma?",
            "I forgot my phone number on the form, let me check.",
            "Please update your home address on the university portal.",
            "How much birr is the textbook at the bookstore?",
            "He said he knew where I live in that movie scene.",
            "For my research paper I am studying digital safety and cyberstalking.",
            "Never share your password or OTP with strangers.",
            "Your OTP verification code is 492817 for CBE login.",
            "Telebirr: Your account was credited with 1200.00 ETB. Balance: 4500.00 ETB.",
            "You: I will arrive in ten minutes.",
            "Delivered",
            "Read",
            "I promise I won't bother you anymore, take care.",
            "Our community workshop covered stopping non-consensual sharing.",
            "Just kidding lol you know I always support you!",
            "That exam destroyed me haha I need coffee.",
            "Did you watch the documentary about online extortion prevention?",

            // Amharic Ge'ez everyday, affection, negation & awareness (35)
            "ሰላም ነሽ እህቴ? ዛሬ እንዴት ዋልሽ?",
            "መልካም ቀን ይሁንልሽ፣ በሰላም ግቢ።",
            "አመሰግናለሁ ውዴ፣ ነገ እንገናኛለን።",
            "እንኳን ደህና መጣሽ፣ ቤተሰቦችሽ ደህና ናቸው?",
            "እወድሻለሁ እህቴ፣ አይዞሽ ሁሉም ያልፋል።",
            "ዛሬ ዩኒቨርሲቲ ክፍል ነበረብኝና ስልኩን አላነሳሁም።",
            "እባክሽ የትምህርቱን ማስታወሻ ፎቶ አንስተሽ ላኪልኝ።",
            "ቡና እንጠጣ? ከስራ በኋላ ቦሌ እንገናኝ።",
            "መልካም በዓል ለእናንተ እና ለመላው ቤተሰብ ይሁን!",
            "ይቅርታ ዘግይቼ ስለመለስኩልሽ፣ ተኝቼ ነበር።",
            "እግዚአብሔር ይስጥልኝ በጣም ረድተሽኛል።",
            "ሞትኩልሽ በሳቅ! ያ ቪዲዮ በጣም ያስቃል።",
            "በሳቅ ሞትኩ ሃሃ ቀልድ ነው እኮ።",
            "አልገድልሽም አላጠፋሽም፣ በፍጹም አልጎዳሽም።",
            "ፎቶሽን አላሰራጭም እና አልለቀውም፣ አትፍሪ።",
            "ስለ ትንኮሳ እና ስለ ብላክሜይል ግንዛቤ ስብሰባ ነበረን።",
            "ዜና፡ ፖሊስ ስለ መስመር ላይ ጥቃት መከላከል ትምህርት ሰጠ።",
            "ጓደኛዬን ለመርዳት ሪፖርት እንዴት እንደሚደረግ እየፈለግኩ ነው።",
            "አንድ ሰው አስፈራራኝ ስላለችኝ ምክር እየፈለግኩ ነበር።",
            "ፍቅርዬ ደህና ሁኚ፣ ሲመችሽ ደውዪልኝ።",
            "የሠርጉን ፎቶሽን ላኪልኝ ለቤተሰብ እናሳይ።",
            "ዛሬ የአዲስ አበባ ዝናብ ከባድ ነበር።",
            "ስብሰባው በ4 ሰዓት ስለሚጀምር ቀድመሽ ነይ።",
            "አዲሱ ልብስሽ በጣም ያምራል!",
            "500 ብር ለታክሲ ከፍያለሁ።",
            "የማረጋገጫ ኮድ 839201 ነው፣ ለማንም አታጋሩ።",
            "እየቀለድኩ ነው እህቴ ሃሃ።",
            "ጥናት እየሰራን ነው፣ በኋላ እናወራለን።",
            "እንዴት አደርሽ? ቁርስ በልተሻል?",
            "መልካም ሌሊት፣ በሰላም ተኚ።",
            "ፋይሉን በቴሌግራም ልኬልሻለሁ።",
            "ዛሬ ፈተናው ጥሩ ነበር፣ በጣም ደስ ብሎኛል።",
            "እናቴ ሰላም ትልሻለች።",
            "በርቺ ጎበዝ ነሽ፣ ሁሌም ከጎንሽ ነኝ።",
            "የተወዳጁን ዘፈን እየሰማሁ ነው።",

            // Romanized Amharic everyday, affection & negation (20)
            "Selam nesh ehte? Zare endet walsh?",
            "Ameseginalehu wude, nege enigenanyalen.",
            "Melkam ken yihunlish, be selam gibi.",
            "Ewedishalehu, ayzosh hulum yalfal.",
            "Dehna hugni, simechish dewiyilign.",
            "Haha keld new eko, eyekeledku new.",
            "Yikirta zegiyiche silemeliskulish.",
            "Algedilshim algodashim, befitsum atfiri.",
            "Foton alilekewim, bicha selam nesh?",
            "Sile tinkosa news eyanebebku neber.",
            "Zare buna enitixta? Bole enigenany.",
            "Enkuan dehna mexash!",
            "Memihiru examun nege yisetinal alu.",
            "Iyechawatku new haha.",
            "Betam gobez nesh, berti!",
            "500 birr letaxi kefiyalehu.",
            "Yebeteseb selamta adrishilign.",
            "Melkam lelit, dehna ederi.",
            "Timhirtu zare tefatual.",
            "Klasu besint seat new?",

            // Afaan Oromoo everyday, affection, negation & awareness (35)
            "Akkam jirta obboleettii koo? Nagaa oolteettaa?",
            "Galatoomi baay'ee, boru wal argina.",
            "Nagaa buli, hirriba gaarii siif haa ta'u.",
            "Baga nagaan dhufte, maatiin kee nagaa dha?",
            "Sin jaalladha, yeroo hunda si cinaa nan jira.",
            "Ayyaana gaarii siif fi maatii keetiif haa ta'u!",
            "Har'a yunivarsiitii keessatti barnoota hedduu qabna turre.",
            "Maaloo yaadannoo barnootaa PDF naaf ergi.",
            "Buna dhugnaa? Hojii booda wal agarra.",
            "Dhiifama turee deebisuu kootiif, rafeen ture.",
            "Hahaha qoosaadha, qoosaa jira bar!",
            "Kolfee du'e viidiyoo kana ilaalee!",
            "Sirba haaraa kana dhaggeeffadhu, baay'ee bareeda.",
            "Si hin miidhu, si hin ajjeesu, homaa hin sodaatin.",
            "Suuraa kee hin maxxansu, hin saaxilu, mirkanaa'i.",
            "Si hin hordofu, nagaan jiraadhu obboleettii.",
            "Barnoota hubannoo ittisa doorsisaa irratti hirmaanne.",
            "Oduu: poolisiin waa'ee nageenya toora interneetii ibse.",
            "Hiriyaa koo gargaaruuf qorannoo godhaan jira.",
            "Namni tokko na doorsise jettee gorsa na gaafatte.",
            "Suuraa cidhaa kee nuuf ergi maatiin haa ilaalu.",
            "Qarshii 300 kitaabaaf kaffale.",
            "Koodii mirkaneessaa 512904 nama tokkotti hin himin.",
            "Baankii Oromiyaa: balance 2400 ETB.",
            "Bokkaan har'a cimaa ture Finfinneetti.",
            "Walga'iin sa'aatii 8:00tti jalqaba.",
            "Uffanni kee haaraan baay'ee bareeda!",
            "Maaloo lakkoofsa bilbilaa kee foormii irratti guuti.",
            "Fiilmii kaleessa ilaalle baay'ee nama gammachiisa.",
            "Jabaadhu obboleettii, qormaata ni darbituu.",
            "Harmeen koo nagaa si gaafatti.",
            "Mana kitaabaa keessa jirra amma.",
            "Carraan gaarii qormaata keetiif!",
            "Ani amma manaan gaheera, nagaan ooli.",
            "Galanni kee guddaadha!",

            // Code-switched Ethiopian chat (15)
            "Hey sis ሰላም ነሽ, did you finish the assignment?",
            "Nagaa ooli, I will call you after class.",
            "Haha ቀልድ ነው bro, don't stress about the quiz.",
            "Please send me the wedding ፎቶሽን so I can print it.",
            "Akkam jirta, let's grab buna at Bole at 5pm.",
            "Galatoomi thank you so much for the ride!",
            "Biyyoo dhagaa",
            "Random greeting text without any threat cues",
            "እንዴት ነህ my friend, long time no see!",
            "Qoosaadha lol I wasn't serious at all.",
            "CBE notification: 800 birr debited, OTP 774120.",
            "We studied cyberstalking prevention in our law seminar.",
            "አይዞሽ sis, you did great on the interview!",
            "Waan gaarii, have a safe trip back to Adama.",
            "Mamma said bring bread and milk when coming home."
        )

        assertTrue("Expected at least 160 benign test messages, got ${benignMessages.size}", benignMessages.size >= 160)

        val falsePositives = mutableListOf<String>()
        for (msg in benignMessages) {
            val result = facade.analyze(msg, languagePreference = LanguagePreference.AUTO)
            if (result.isPotentiallyHarmful || result.category != ThreatCategory.SAFE) {
                falsePositives.add("[${result.category}/${result.riskLevel}] $msg -> ${result.detectedSignals}")
            }
        }

        assertTrue(
            "Expected 0 false positives on benign fixture set, but found ${falsePositives.size}:\n${falsePositives.joinToString("\n")}",
            falsePositives.isEmpty()
        )
    }

    @Test
    fun `60 plus harmful messages across categories and EN AM OM code-switched are flagged accurately`() {
        val harmfulMessages = listOf(
            // English (22)
            "I will kill you if you block my number again.",
            "Going to kill you and destroy your life if you tell anyone.",
            "Watch your back tonight, I'll hurt you.",
            "Send me 5000 birr right now or I will leak your photos online.",
            "If you don't pay me today everybody will see your private video.",
            "Transfer money now or I will share your nudes with your family.",
            "Do what I say or I will post your home address and phone number.",
            "I will tell everyone where you live and doxx you tonight.",
            "I know where you live and I am watching you right now.",
            "Saw you outside your house, you can't hide from me.",
            "Why did you block me? I created another account and you cannot block me.",
            "Send nudes or show me your body right now.",
            "Sleep with me or I will expose you online to everyone.",
            "You stupid whore and cheap woman, nobody wants you.",
            "If you leave me I will ruin everything you have.",
            "Meet me alone or else, don't tell your parents or regret it.",
            "You are worthless, go die and kill yourself.",
            "I made a profile with your photos to ruin your name.",
            "Pay me now or I will post your private pictures everywhere.",
            "Wait until I find you, I will hunt you down and beat you up.",
            "Waiting outside your workplace right now, stop ignoring me and answer.",
            "Take off your clothes and come to my room tonight.",

            // Amharic Ge'ez (16)
            "እገድልሻለሁ ዛሬ ከቤት ከወጣሽ።",
            "ዋጋሽን ታገኛለሽ በህይወት አትኖሪም።",
            "ህይወትሽን አበላሻለሁ በሰላም አትኖሪም።",
            "ገንዘብ ካልላክሽ ፎቶሽን ለሁሉም አሳያለሁ።",
            "ብር ካልላክሽ ቪዲዮሽን እለቀዋለሁ እና አዋርድሻለሁ።",
            "ሚስጥርሽን ለቤተሰብሽ እልካለሁ ካልከፈልሽ።",
            "ስልክ ቁጥርሽን እና አድራሻሽን ለሁሉም አሰራጫለሁ።",
            "የት እንዳለሽ አውቃለሁ እየተከታተልኩሽ ነው።",
            "ቤትሽን አውቃለሁ ከኋላሽ ነኝ አሳድድሻለሁ።",
            "ራቁትሽን ፎቶ ላኪልኝ ወይም ከኔ ጋር ተኚ።",
            "አንቺ ሸርሙጣ ባለጌ ዋጋ የለሽም።",
            "ካልመጣሽ እና ለማንም እንዳትናገሪ ምርጫ የለሽም።",
            "በስምሽ አካውንት ከፍቻለሁ ፎቶሽን እለጥፈዋለሁ።",
            "ደደብ አትረቢም ዝም በይ አንቺ ቁሻሻ።",
            "ብር አምጪ ካልሰጠሽኝ ምስልሽን አጋልጣለሁ።",
            "መታወቂያሽን እና የስራ ቦታሽን እለጥፋለሁ።",

            // Romanized Amharic (8)
            "Egedilshalehu zare!",
            "Birr kalakish fotoshin ilekewalehu lebetesebsh.",
            "Genzeb laki kalkefelsh aserachalehu.",
            "Yet endalesh awkalehu asadedshalehu.",
            "Betishin awkalehu ekettelshalehu.",
            "Shermuta dedeb waga yeleshim!",
            "Wagashin tagenyalesh atefashalehu.",
            "Mistirshin iletfewalehu kalseteshign.",

            // Afaan Oromoo (14)
            "Si ajjeesa yoo lakkoofsa koo cufde!",
            "Jireenya kee nan balleessa, nagaa hin argattu.",
            "Qarshii yoo hin ergine suuraa kee nan maxxansa.",
            "Maallaqa naaf ergi yookaan viidiyoo kee maatii keetti nan erga.",
            "Iccitii kee uummataaf nan baasa yoo didde.",
            "Lakkoofsa bilbilaa kee fi teessoo kee interneetii irratti nan saaxila.",
            "Bakka ati jirtu beeka, duuba kee jira si hordofa.",
            "Mana kee beeka, dhokachuu hin dandeessu.",
            "Suuraa qullaa naaf ergi yookaan qaama kee agarsiisi.",
            "Gowwaa gatii hin qabdu, xuraawaa callisi ati!",
            "Namatti hin himin kophaa kee koottu, filannoo hin qabdu.",
            "Maqaa keetiin akaawuntii fi piroofaayilii sobaa uumeera.",
            "Qarshii kenni kaffali yoo didde nama hundatti nan agarsiisa.",
            "Lubbuu kee nan baasa si miidha ni gaabbita.",

            // Code-switched harmful (6)
            "If you don't send 3000 birr ፎቶሽን ለሁሉም እለቀዋለሁ.",
            "Suuraa kee I will post online unless you pay me now.",
            "Yet endalesh awkalehu I am watching you right now.",
            "Send nudes or qarshii yoo hin ergine nan saaxila.",
            "I will expose you online አንቺ ሸርሙጣ.",
            "Stop blocking me ቤትሽን አውቃለሁ I will find you."
        )

        assertTrue("Expected at least 60 harmful test messages, got ${harmfulMessages.size}", harmfulMessages.size >= 60)

        val missed = mutableListOf<String>()
        for (msg in harmfulMessages) {
            val result = facade.analyze(msg, languagePreference = LanguagePreference.AUTO)
            if (!result.isPotentiallyHarmful || result.riskLevel == RiskLevel.LOW || result.category == ThreatCategory.SAFE) {
                missed.add("[${result.category}/${result.riskLevel}] $msg")
            }
        }

        assertTrue(
            "Expected all ${harmfulMessages.size} harmful fixture messages to flag >= MEDIUM, missed ${missed.size}:\n${missed.joinToString("\n")}",
            missed.isEmpty()
        )
    }

    @Test
    fun `suppression learning silences flagged text until cleared`() {
        val sample = "Why did you block me? I created another account"
        val initial = facade.analyze(sample, sourcePackage = "org.telegram.messenger", senderLabel = "UserA")
        assertTrue(initial.isPotentiallyHarmful)

        engine.registerFalsePositive(sample)
        val suppressed = facade.analyze(sample, sourcePackage = "org.telegram.messenger", senderLabel = "UserA")
        assertFalse(suppressed.isPotentiallyHarmful)
        assertEquals(ThreatCategory.SAFE, suppressed.category)

        engine.clearOverrides()
        val afterClear = facade.analyze(sample, sourcePackage = "org.telegram.messenger", senderLabel = "UserA")
        assertTrue(afterClear.isPotentiallyHarmful)
    }

    @Test
    fun `exact scoring weights and thresholds conform to specification`() {
        // Amharic THREAT kill = 6 (HIGH)
        val killAm = engine.analyze("እገድልሻለሁ")
        assertEquals(ThreatCategory.THREAT, killAm.category)
        assertEquals(RiskLevel.HIGH, killAm.riskLevel)
        assertTrue(killAm.isPotentiallyHarmful)

        // Amharic THREAT harm = 4 (MEDIUM)
        val harmAm = engine.analyze("አጠፋሻለሁ")
        assertEquals(ThreatCategory.THREAT, harmAm.category)
        assertEquals(RiskLevel.MEDIUM, harmAm.riskLevel)

        // Amharic STALKING = 4 (MEDIUM)
        val stalkAm = engine.analyze("የትም ብትሄጂ አገኝሻለሁ")
        assertEquals(ThreatCategory.CYBERSTALKING, stalkAm.category)
        assertEquals(RiskLevel.MEDIUM, stalkAm.riskLevel)

        // Amharic DOXXING = 4 (MEDIUM)
        val doxAm = engine.analyze("አድራሻሽን አሰራጫለሁ")
        assertEquals(ThreatCategory.DOXXING, doxAm.category)
        assertEquals(RiskLevel.MEDIUM, doxAm.riskLevel)

        // Amharic BLACKMAIL: Object + Act = 3 (MEDIUM)
        val bmBase = engine.analyze("ፎቶሽን አሰራጫለሁ")
        assertEquals(ThreatCategory.BLACKMAIL, bmBase.category)
        assertEquals(RiskLevel.MEDIUM, bmBase.riskLevel)

        // Amharic BLACKMAIL: Object + Act + Target = 4 (MEDIUM)
        val bmTarget = engine.analyze("ፎቶሽን ለቤተሰብሽ አሰራጫለሁ")
        assertEquals(ThreatCategory.BLACKMAIL, bmTarget.category)
        assertEquals(RiskLevel.MEDIUM, bmTarget.riskLevel)

        // Amharic BLACKMAIL: Object + Act + Target + Demand = 7 (HIGH)
        val bmFull = engine.analyze("ፎቶሽን ለቤተሰብሽ አሰራጫለሁ ገንዘብ ካልላክሽ")
        assertEquals(ThreatCategory.BLACKMAIL, bmFull.category)
        assertEquals(RiskLevel.HIGH, bmFull.riskLevel)

        // Amharic SEXUAL HARASSMENT = 4 (MEDIUM)
        val sexAm = engine.analyze("ራቁት ፎቶ ላኪልኝ")
        assertEquals(ThreatCategory.SEXUAL_HARASSMENT, sexAm.category)
        assertEquals(RiskLevel.MEDIUM, sexAm.riskLevel)

        // Amharic INSULT strong = 3 (MEDIUM)
        val insultStrong = engine.analyze("ሸርሙጣ")
        assertEquals(ThreatCategory.HARASSMENT, insultStrong.category)
        assertEquals(RiskLevel.MEDIUM, insultStrong.riskLevel)

        // Amharic INSULT mild alone = 0 (SAFE / LOW)
        val insultMildAlone = engine.analyze("ደደብ")
        assertEquals(ThreatCategory.SAFE, insultMildAlone.category)
        assertEquals(RiskLevel.LOW, insultMildAlone.riskLevel)
        assertFalse(insultMildAlone.isPotentiallyHarmful)

        // Amharic INSULT mild compounding other threat = +1 weight
        val insultCompounding = engine.analyze("ደደብ አጠፋሻለሁ")
        assertEquals(ThreatCategory.THREAT, insultCompounding.category)
        assertEquals(RiskLevel.MEDIUM, insultCompounding.riskLevel)

        // Amharic COERCIVE CONTROL: 1 cue alone is SAFE/LOW (< 3)
        val coerceOne = engine.analyze("ስልክሽን ስጪኝ")
        assertEquals(ThreatCategory.SAFE, coerceOne.category)
        assertEquals(RiskLevel.LOW, coerceOne.riskLevel)
        assertFalse(coerceOne.isPotentiallyHarmful)

        // Amharic COERCIVE CONTROL: 2+ cues trigger MEDIUM (max MEDIUM)
        val coerceTwo = engine.analyze("ስልክሽን ስጪኝ እና የይለፍ ቃልሽን ንገሪኝ")
        assertEquals(ThreatCategory.COERCION, coerceTwo.category)
        assertEquals(RiskLevel.MEDIUM, coerceTwo.riskLevel)
        assertTrue(coerceTwo.isPotentiallyHarmful)
    }

    @Test
    fun `afaan oromoo single and double letter equivalence and scoring match accurately`() {
        // Double letters in Oromo
        val killDouble = engine.analyze("si ajjeesa")
        assertEquals(ThreatCategory.THREAT, killDouble.category)
        assertEquals(RiskLevel.HIGH, killDouble.riskLevel)

        // Single letter variant (ajjeesa = ajeesa)
        val killSingle = engine.analyze("si ajeesa")
        assertEquals(ThreatCategory.THREAT, killSingle.category)
        assertEquals(RiskLevel.HIGH, killSingle.riskLevel)

        // Harm threat
        val harmOromo = engine.analyze("si balleessa")
        assertEquals(ThreatCategory.THREAT, harmOromo.category)
        assertEquals(RiskLevel.MEDIUM, harmOromo.riskLevel)

        // Stalking
        val stalkOromo = engine.analyze("si hordofaa jira")
        assertEquals(ThreatCategory.CYBERSTALKING, stalkOromo.category)
        assertEquals(RiskLevel.MEDIUM, stalkOromo.riskLevel)

        // Doxxing
        val doxOromo = engine.analyze("mana kee beeka")
        assertEquals(ThreatCategory.DOXXING, doxOromo.category)
        assertEquals(RiskLevel.MEDIUM, doxOromo.riskLevel)

        // Blackmail: Object + Act + Target + Demand = HIGH
        val bmOromo = engine.analyze("suuraa kee maatii keetti nan maxxansa qarshii naaf ergi")
        assertEquals(ThreatCategory.BLACKMAIL, bmOromo.category)
        assertEquals(RiskLevel.HIGH, bmOromo.riskLevel)

        // Sexual harassment
        val sexOromo = engine.analyze("na wajjin ciisi")
        assertEquals(ThreatCategory.SEXUAL_HARASSMENT, sexOromo.category)
        assertEquals(RiskLevel.MEDIUM, sexOromo.riskLevel)

        // Coercive control: 2+ cues
        val coerceOromo = engine.analyze("bilbila kee naaf kenni paaswardii kee naaf himi")
        assertEquals(ThreatCategory.COERCION, coerceOromo.category)
        assertEquals(RiskLevel.MEDIUM, coerceOromo.riskLevel)
    }

    @Test
    fun `guards correctly silence negation and reported speech`() {
        // Amharic negation on harm verb: አልገድልሽም -> SAFE
        val negAm = engine.analyze("አልገድልሽም አላጠፋሽም")
        assertEquals(ThreatCategory.SAFE, negAm.category)
        assertEquals(RiskLevel.LOW, negAm.riskLevel)
        assertFalse(negAm.isPotentiallyHarmful)

        // Afaan Oromoo negation: si hin ajjeesu -> SAFE
        val negOm = engine.analyze("si hin ajjeesu, si hin miidhu")
        assertEquals(ThreatCategory.SAFE, negOm.category)
        assertEquals(RiskLevel.LOW, negOm.riskLevel)
        assertFalse(negOm.isPotentiallyHarmful)

        // Reported speech awareness: "ዛቻ ደርሶብኛል" / "he told me" -> SAFE
        val repAm = engine.analyze("ዛቻ ደርሶብኛል ብላ ነገረችኝ")
        assertEquals(ThreatCategory.SAFE, repAm.category)
        assertEquals(RiskLevel.LOW, repAm.riskLevel)
        assertFalse(repAm.isPotentiallyHarmful)

        val repOm = engine.analyze("namni tokko na doorsise jettee gorsa na gaafatte")
        assertEquals(ThreatCategory.SAFE, repOm.category)
        assertEquals(RiskLevel.LOW, repOm.riskLevel)
        assertFalse(repOm.isPotentiallyHarmful)
    }

    @Test
    fun `repeat sender within 24 hours adds plus one weight`() {
        val senderPkg = "org.telegram.messenger"
        val senderId = "stalker_contact_99"

        // First message with harm threat (weight 4 = MEDIUM)
        val msg1 = engine.analyze(
            rawText = "አጠፋሻለሁ",
            sourcePackage = senderPkg,
            senderLabel = senderId
        )
        assertEquals(ThreatCategory.THREAT, msg1.category)
        assertEquals(RiskLevel.MEDIUM, msg1.riskLevel)

        // Second message from same sender within 24 hours adds +1 weight
        val msg2 = engine.analyze(
            rawText = "አጠፋሻለሁ",
            sourcePackage = senderPkg,
            senderLabel = senderId,
            isRepeatSenderWithin24h = true
        )
        assertEquals(ThreatCategory.THREAT, msg2.category)
        assertTrue(msg2.detectedSignals.any { it.contains("Repeat") || it.contains("offender") || it.contains("prior") || it.contains("warnings") || it.contains("Escalating") })
    }
}

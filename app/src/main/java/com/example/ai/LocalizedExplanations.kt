package com.example.ai

/**
 * Generates clear, empathetic, culturally appropriate explanations and safety guidance
 * in English, Amharic (አማርኛ), and Afaan Oromo (Afaan Oromoo).
 */
object LocalizedExplanations {

    fun resolveTargetLanguage(
        preference: LanguagePreference,
        detection: LanguageDetectionResult
    ): SupportedLanguage {
        return when (preference) {
            LanguagePreference.ENGLISH -> SupportedLanguage.ENGLISH
            LanguagePreference.AMHARIC -> SupportedLanguage.AMHARIC
            LanguagePreference.AFAAN_OROMO -> SupportedLanguage.AFAAN_OROMO
            LanguagePreference.AUTO -> {
                if (detection.primaryLanguage == SupportedLanguage.UNKNOWN) {
                    SupportedLanguage.ENGLISH
                } else {
                    detection.primaryLanguage
                }
            }
        }
    }

    fun buildExplanation(
        targetLang: SupportedLanguage,
        category: ThreatCategory,
        riskLevel: RiskLevel,
        detection: LanguageDetectionResult,
        isUncertain: Boolean,
        signalCount: Int
    ): String {
        val mixedNote = if (detection.isCodeSwitched) {
            when (targetLang) {
                SupportedLanguage.AMHARIC -> " (የተቀላቀሉ ቋንቋዎች፡ ${detection.displayLabel})"
                SupportedLanguage.AFAAN_OROMO -> " (Afaanota walmakaa: ${detection.displayLabel})"
                else -> " (Detected in ${detection.displayLabel})"
            }
        } else {
            ""
        }

        val core = when (targetLang) {
            SupportedLanguage.AMHARIC -> amharicCategoryText(category, signalCount)
            SupportedLanguage.AFAAN_OROMO -> oromoCategoryText(category, signalCount)
            else -> englishCategoryText(category, signalCount)
        }

        val uncertaintyNote = if (isUncertain) {
            when (targetLang) {
                SupportedLanguage.AMHARIC -> " ማሳሰቢያ፡ በህግ የተመሰረተው የተዛማጅነት ጥንካሬ መጠነኛ (${riskLevel.displayName}) ነው፤ የህግ ሞተሩ ስህተት ሊሰራ ስለሚችል እባክዎ ሙሉ ሁኔታውን በጥንቃቄ ይገምግሙ።"
                SupportedLanguage.AFAAN_OROMO -> " Hubachiisa: Ciminni walsimannaa (seera irratti hundaa'e) giddugaleessa (${riskLevel.displayName}) dha; dogoggora uumuu waan danda'uuf haala waliigalaa of eeggannoon ilaalaa."
                else -> " Note: Match strength (rule-based) is moderate (${riskLevel.displayName}); rule-based checks can make mistakes—please review the full conversation context."
            }
        } else {
            ""
        }

        return core + mixedNote + uncertaintyNote
    }

    fun buildSafeExplanation(
        targetLang: SupportedLanguage,
        affectionateOrHarmless: Boolean,
        awarenessOrSarcasm: Boolean
    ): String {
        return when (targetLang) {
            SupportedLanguage.AMHARIC -> when {
                awarenessOrSarcasm -> "ይህ መልዕክት የቀልድ፣ የትምህርት ወይም የግንዛቤ ማስጨበጫ ይዘት ያለው ስለሚመስል ከፍተኛ ስጋት አልተገኘበትም።"
                affectionateOrHarmless -> "መልዕክቱ ወዳጃዊ ወይም የተለመደ የፍቅር/የሰላምታ ንግግር ሲሆን የማስፈራራት ወይም የትንኮሳ ምልክት አልተገኘም።"
                else -> "በዚህ መልዕክት ውስጥ የዛቻ፣ የብላክሜይል፣ የትንኮሳ ወይም የክትትል ምልክቶች አልተገኙም።"
            }
            SupportedLanguage.AFAAN_OROMO -> when {
                awarenessOrSarcasm -> "Ergichi haala qoosaa, barnootaa ykn hubannoo uumuu fakkaata; balaan cimaan hin argamne."
                affectionateOrHarmless -> "Ergichi haasaa jaalalaa ykn nagaa gaafachuu idilee waan ta'eef sodaachisni ykn doorsisni hin argamne."
                else -> "Ergicha keessatti mallattoon doorsisaa, saaxiluu (blackmail), arrabsoo ykn hordoffii hin argamne."
            }
            else -> when {
                awarenessOrSarcasm -> "Message appears to be awareness, reporting, or harmless humor rather than a direct threat."
                affectionateOrHarmless -> "Message reflects affectionate or friendly conversation with no coercive or threatening intent."
                else -> "No threatening, blackmail, doxxing, stalking, or harassment indicators were detected."
            }
        }
    }

    fun buildCredentialRedactedExplanation(targetLang: SupportedLanguage): String = when (targetLang) {
        SupportedLanguage.AMHARIC -> "ይህ መልዕክት የባንክ የይለፍ ቃል ወይም የማረጋገጫ ኮድ (OTP) የያዘ ስለሚመስል SafeHer ለደህንነትዎ ሲል ይዘቱን አላነበበውም።"
        SupportedLanguage.AFAAN_OROMO -> "Ergichi koodii mirkaneessaa (OTP) ykn iccitii baankii waan qabu fakkaatuuf, SafeHer nageenya keessaniif jecha qabiyyee isaa utuu hin sakatta'in bira darbeera."
        else -> "Message appears to contain an authentication code, OTP, or banking credential. SafeHer skipped inspection to protect your private credentials."
    }

    fun buildLowConfidenceLocalLanguageExplanation(
        targetLang: SupportedLanguage,
        detectedLanguages: List<SupportedLanguage>
    ): String {
        val langNames = detectedLanguages.joinToString(", ") { it.displayName }.ifBlank { "local language" }
        return when (targetLang) {
            SupportedLanguage.AMHARIC ->
                "SafeHer በዚህ መልዕክት ውስጥ ያሉ አንዳንድ የአካባቢ ቋንቋ ቃላትን ($langNames) በእርግጠኝነት መረዳት ስላልቻለ መላምት አይሰጥም። እባክዎ ሙሉ ሁኔታውን በጥንቃቄ ይገምግሙ።"
            SupportedLanguage.AFAAN_OROMO ->
                "SafeHer jechoota afaan naannoo ($langNames) ergicha keessa jiran tokko tokko sirriitti hubachuu waan hin dandeenyeef tilmaama hin kennu. Haala waliigalaa isaa of eeggannoon ilaalaa."
            else ->
                "SafeHer cannot confidently interpret all local-language words in this message ($langNames) and defaults to safe rather than guessing."
        }
    }

    fun buildIndicatorDisclaimer(targetLang: SupportedLanguage): String = when (targetLang) {
        SupportedLanguage.AMHARIC ->
            "ማሳሰቢያ፡ እነዚህ ውጤቶች በህግ-ተመስርተው የሚሰሩ የደህንነት ምልክቶች ብቻ ናቸው — ስህተት ሊሰሩ ይችላሉ፣ ወንጀል መፈጸሙን አያረጋግጡም ወይም የላኪውን ማንነት አይለዩም።"
        SupportedLanguage.AFAAN_OROMO ->
            "Hubachiisa: Bu'aan kun akeektota nageenyaa seera irratti hundaa'an qofa — dogoggora uumuu danda'u, yakka ta'uu isaa hin mirkaneessan, eenyummaa ergaas adda hin baasan."
        else ->
            "Safety indicators use on-device rules that can make mistakes — they never prove a crime occurred or identify an attacker."
    }

    fun buildRecommendedActions(
        targetLang: SupportedLanguage,
        category: ThreatCategory,
        riskLevel: RiskLevel
    ): List<String> {
        return when (targetLang) {
            SupportedLanguage.AMHARIC -> buildList {
                if (riskLevel == RiskLevel.CRITICAL || riskLevel == RiskLevel.HIGH || category == ThreatCategory.BLACKMAIL || category == ThreatCategory.THREAT || category == ThreatCategory.DOXXING || category == ThreatCategory.NON_CONSENSUAL_SHARING) {
                    add("REPORT በመጫን የተመሰጠረ ማስረጃ በEvidence Vault ውስጥ በስልክዎ ላይ ያስቀምጡ።")
                    add("ገንዘብ አይላኩ፣ ተጨማሪ ፎቶ ወይም የግል መረጃ አይስጡ።")
                } else {
                    add("መልዕክቱ የማይመች ከሆነ በEvidence Vault ውስጥ መረጃውን መመዝገብ ይችላሉ።")
                }
                add("ላኪውን በመልዕክት መተግበሪያው ውስጥ ለማገድ (Block) የBLOCK መመሪያን ይጠቀሙ።")
                if (riskLevel == RiskLevel.CRITICAL || riskLevel == RiskLevel.HIGH) {
                    add("አደጋ ከተሰማዎት ለሚያምኑት ቤተሰብ፣ ጓደኛ ወይም የድጋፍ ማዕከል (991 / 933) ያሳውቁ።")
                }
            }
            SupportedLanguage.AFAAN_OROMO -> buildList {
                if (riskLevel == RiskLevel.CRITICAL || riskLevel == RiskLevel.HIGH || category == ThreatCategory.BLACKMAIL || category == ThreatCategory.THREAT || category == ThreatCategory.DOXXING || category == ThreatCategory.NON_CONSENSUAL_SHARING) {
                    add("REPORT tuquudhaan ragaa icciitiin eegame (encrypted) Evidence Vault bilbila keessanii keessatti olkaa'aa.")
                    add("Maallaqa hin erginaa, suuraa dabalataa ykn odeeffannoo dhuunfaa hin kenninaa.")
                } else {
                    add("Haala ergichaa of eeggannoon ilaalaa; yoo itti fufe Evidence Vault keessatti galmeessaa.")
                }
                add("Nama ergaa erge appii sana keessatti cufuuf (Block) qajeelfama BLOCK fayyadamaa.")
                if (riskLevel == RiskLevel.CRITICAL || riskLevel == RiskLevel.HIGH) {
                    add("Yoo balaan isinitti dhagahame maatii amanamaa ykn qaama deeggarsaa (991 / 933) beeksisaa.")
                }
            }
            else -> buildList {
                if (riskLevel == RiskLevel.CRITICAL || riskLevel == RiskLevel.HIGH || category == ThreatCategory.BLACKMAIL || category == ThreatCategory.THREAT || category == ThreatCategory.DOXXING || category == ThreatCategory.NON_CONSENSUAL_SHARING) {
                    add("Tap REPORT or CAPTURE EVIDENCE to save an AES-256-GCM encrypted record locally.")
                    add("Do not pay money, send more photos, or comply with threats.")
                } else {
                    add("Review context carefully. Save to Evidence Vault if unwanted behavior continues.")
                }
                add("Tap BLOCK for honest instructions to block the sender or open system block settings.")
                if (riskLevel == RiskLevel.CRITICAL || riskLevel == RiskLevel.HIGH) {
                    add("Reach out to a trusted family member, counselor, or Find Help in Ethiopia (991 / 933) if you feel unsafe.")
                }
            }
        }
    }

    private fun amharicCategoryText(category: ThreatCategory, signalCount: Int): String = when (category) {
        ThreatCategory.BLACKMAIL -> "ይህ መልዕክት የግል ፎቶዎችን፣ ቪዲዮዎችን ወይም ሚስጥርን በማውጣት የማስጠቆር እና የብላክሜይል (Blackmail) ማስፈራሪያ ምልክቶችን ($signalCount ምልክቶች) ይዟል።"
        ThreatCategory.THREAT -> "ይህ መልዕክት የአካል ጉዳት ወይም የህይወት ዛቻ እና ማስፈራራት ($signalCount ምልክቶች) ያለው ይመስላል።"
        ThreatCategory.DOXXING -> "ይህ መልዕክት የግል መረጃዎን (ስልክ ቁጥር፣ አድራሻ ወይም መታወቂያ) በመለጠፍ የማስፈራራት ምልክት ($signalCount ምልክቶች) ይዟል።"
        ThreatCategory.NON_CONSENSUAL_SHARING -> "ይህ ይዘት ያለፈቃድ የግል ምስሎችን ወይም ቪዲዮዎችን የማጋራት/የማሰራጨት ስጋት ($signalCount ምልክቶች) ያሳያል። SafeHer የግል ፎቶዎችን አያስቀምጥም።"
        ThreatCategory.CYBERSTALKING -> "ይህ መልዕክት ያለፈቃድ መከታተልን፣ የመኖሪያ ቦታ ማወቅን ወይም የሳይበር ክትትል ($signalCount ምልክቶች) ያሳያል።"
        ThreatCategory.SEXUAL_HARASSMENT -> "ይህ መልዕክት ያልተፈለገ የጾታዊ ትንኮሳ ወይም አስገዳጅ የወሲብ ንግግር ($signalCount ምልክቶች) ይዟል።"
        ThreatCategory.COERCION -> "ይህ መልዕክት ያለፈቃድዎ እንዲታዘዙ የማስገደድ እና የጫና ንግግር ($signalCount ምልክቶች) ይዟል።"
        ThreatCategory.IMPERSONATION -> "ይህ መልዕክት የሌላ ሰው ወይም የተቋም ስም በመጠቀም የማጭበርበር ሙከራ ($signalCount ምልክቶች) ያሳያል።"
        ThreatCategory.HARASSMENT -> "ይህ መልዕክት የታለመ ስድብ እና የመስመር ላይ ትንኮሳ ($signalCount ምልክቶች) ይዟል።"
        ThreatCategory.MANIPULATIVE -> "ይህ መልዕክት አጠራጣሪ የስነ-ልቦና ተጽዕኖ ወይም ማግለያ ንግግር ($signalCount ምልክቶች) ይዟል።"
        ThreatCategory.UNCLEAR_HARMFUL -> "የመልዕክቱ ትርጉም ግልጽ አይደለም ወይም በቂ የቋንቋ እርግጠኝነት የለም ($signalCount ምልክቶች)። እባክዎ ከሙሉ ሁኔታው ጋር በጥንቃቄ ይገምግሙ።"
        ThreatCategory.SAFE -> "ምንም አደገኛ ይዘት አልተገኘም።"
    }

    private fun oromoCategoryText(category: ThreatCategory, signalCount: Int): String = when (category) {
        ThreatCategory.BLACKMAIL -> "Ergichi suuraa dhuunfaa, viidiyoo ykn iccitii maxxansuudhaan doorsisuu fi maallaqa gaafachuu (Blackmail) agarsiisa ($signalCount mallattoolee)."
        ThreatCategory.THREAT -> "Ergichi doorsisa miidhaa qaamaa ykn lubbuu balleessuu ($signalCount mallattoolee) of keessaa qaba."
        ThreatCategory.DOXXING -> "Ergichi lakkoofsa bilbilaa, teessoo ykn odeeffannoo dhuunfaa keessanii uummataaf saaxiluuf doorsisa ($signalCount mallattoolee) agarsiisa."
        ThreatCategory.NON_CONSENSUAL_SHARING -> "Qabiyyeen kun hayyama malee suuraa ykn viidiyoo dhuunfaa qooduu/tamsaasuu ($signalCount mallattoolee) agarsiisa. SafeHer suuraa dhuunfaa hin kuusu."
        ThreatCategory.CYBERSTALKING -> "Ergichi hayyama malee bakka jirtan hordofuu fi to'annoo marsariitii (Cyberstalking) ($signalCount mallattoolee) mul'isa."
        ThreatCategory.SEXUAL_HARASSMENT -> "Ergichi arrabsoo ykn gaaffii saalqunnamtii hin barbaadamnee fi dirqisiisaa ($signalCount mallattoolee) qaba."
        ThreatCategory.COERCION -> "Ergichi fedhii keessaniin ala akka hojjettan dirqisiisuu fi sodaachisuu ($signalCount mallattoolee) agarsiisa."
        ThreatCategory.IMPERSONATION -> "Ergichi maqaa keessaniin ykn maqaa qaama biraatiin gowwoomsuu (Impersonation) ($signalCount mallattoolee) fakkaata."
        ThreatCategory.HARASSMENT -> "Ergichi arrabsoo fi miidhaa sammuu (Harassment) ($signalCount mallattoolee) of keessaa qaba."
        ThreatCategory.MANIPULATIVE -> "Ergichi tooftaa shakkisiisaa ykn nama qofaatti baasuu ($signalCount mallattoolee) agarsiisa."
        ThreatCategory.UNCLEAR_HARMFUL -> "Hiikni ergichaa sirriitti hin hubatamne ykn mirkaneeffannaan gahaan hin jiru ($signalCount mallattoolee). Haala waliigalaa of eeggannoon ilaalaa."
        ThreatCategory.SAFE -> "Ergichi nagaadha; balaan hin argamne."
    }

    private fun englishCategoryText(category: ThreatCategory, signalCount: Int): String = when (category) {
        ThreatCategory.BLACKMAIL -> "This message appears to contain digital blackmail threatening to leak private media, secrets, or extort money ($signalCount signal(s))."
        ThreatCategory.THREAT -> "This message contains threatening language indicating intimidation or risk of physical harm ($signalCount signal(s))."
        ThreatCategory.DOXXING -> "This message threatens to expose private personal information such as your phone number, address, or identity ($signalCount signal(s))."
        ThreatCategory.NON_CONSENSUAL_SHARING -> "This content shows indicators of non-consensual intimate content sharing ($signalCount signal(s)). SafeHer keeps previews hidden and never stores intimate media bytes."
        ThreatCategory.CYBERSTALKING -> "This message shows unwanted surveillance, location tracking, or persistent monitoring cues ($signalCount signal(s))."
        ThreatCategory.SEXUAL_HARASSMENT -> "This message contains unwanted sexual advances, degrading slurs, or explicit coercion ($signalCount signal(s))."
        ThreatCategory.COERCION -> "This message uses ultimatums, secrecy pressure, or intimidation to force compliance ($signalCount signal(s))."
        ThreatCategory.IMPERSONATION -> "This message shows signs of deceptive identity, authority, or profile impersonation ($signalCount signal(s))."
        ThreatCategory.HARASSMENT -> "This message appears to contain targeted online harassment or abusive language ($signalCount signal(s))."
        ThreatCategory.MANIPULATIVE -> "This message contains manipulative isolation or social-engineering cues ($signalCount signal(s))."
        ThreatCategory.UNCLEAR_HARMFUL -> "This message uses unclear or low-confidence phrasing ($signalCount signal(s)). Review carefully in context before taking action."
        ThreatCategory.SAFE -> "No harmful indicators detected."
    }
}

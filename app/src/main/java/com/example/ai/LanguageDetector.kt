package com.example.ai

/**
 * Multilingual and code-switching detector for English, Amharic (Ge'ez & Latin transliteration),
 * and Afaan Oromo (preserving Oromo orthography: dh, ch, ny, ph, q, x, and glottal apostrophes).
 */
object LanguageDetector {
    private val ethiopicRegex = Regex("[\\u1200-\\u137F]")

    // Afaan Oromo vocabulary & morpho-syntactic markers (respecting dh, ch, ny, ph, q, x, ')
    private val oromoMarkers = setOf(
        "akkam", "maal", "ani", "ati", "isin", "nuti", "isaan", "kee", "kankee", "keessan",
        "kooti", "koo", "hin", "yoo", "qaba", "qabdu", "jira", "jirtu", "jirti", "dhuf",
        "dhufte", "deem", "ergi", "ergine", "qarshii", "maallaqa", "suuraa", "viidiyoo",
        "ajjeesa", "hordofa", "arrabs", "arrabsoo", "sodaachis", "doorsis", "doorsisuu",
        "maxxansa", "jaalladha", "sin", "nan", "siif", "naaf", "si", "galatoomi", "nagaa",
        "baga", "didde", "saalqunnamtii", "badi", "dhoksa", "halkan", "ganama", "har'a",
        "bor", "iccitii", "maatii", "teessoo", "bilbila", "lakkoofsa", "eenyummaa",
        "rukuta", "miidha", "balleessa", "lubbuu", "duuta", "dhiiga", "baasa", "saaxila",
        "callisi", "gowwaa", "fokkisaa", "saree", "jibba", "qullaa", "qaama", "agarsiisi",
        "dirqama", "filannoo", "gaabbita", "namatti", "himin", "bakka", "mana", "duuba",
        "dhokachuu", "dandeessu", "hunda", "hundatti", "hima", "maqaa", "keetiin",
        "akaawuntii", "baneera", "poolisii", "baankii", "irraan", "qoosaadha", "hubannoo",
        "obboleettii", "ooli", "buli", "baay'ee", "ta'e", "ta'a", "mi'a", "dhiifama", "dhugaa"
    )

    // Common English structural/function & threat markers to detect English presence inside mixed text
    private val englishMarkers = setOf(
        "the", "is", "are", "you", "your", "me", "my", "will", "if", "don't", "dont",
        "send", "money", "photo", "photos", "video", "videos", "leak", "post", "share",
        "kill", "hurt", "watch", "know", "where", "live", "block", "police", "family",
        "tonight", "now", "right", "today", "good", "morning", "love", "sister", "safe",
        "help", "report", "please", "stop", "text", "number", "address", "secret", "or"
    )

    // Latin-script transliterated Amharic tokens
    private val transliteratedAmharicMarkers = setOf(
        "selam", "endemin", "egedilshalehu", "gedilshalehu", "ilekewalehu", "foton",
        "genzeb", "asadedshalehu", "ekettelshalehu", "sidib", "masferariya",
        "ewedishalehu", "ameseginalehu", "tadiya", "kalseteshign", "kalmentash", "birr"
    )

    fun normalizeApostrophes(input: String): String =
        input.replace('’', '\'').replace('‘', '\'').replace('`', '\'')

    fun tokenizePreservingOrthography(input: String): List<String> {
        val normalized = normalizeApostrophes(input).lowercase()
        return normalized
            .split(Regex("[\\s,.!?;:\"()\\[\\]{}/\\\\]+"))
            .map { it.trim('\'', '-', '_') }
            .filter { it.isNotBlank() }
    }

    fun detect(text: String): SupportedLanguage = detectDetailed(text).primaryLanguage

    fun detectDetailed(text: String): LanguageDetectionResult {
        if (text.isBlank()) {
            return LanguageDetectionResult(
                primaryLanguage = SupportedLanguage.UNKNOWN,
                detectedLanguages = emptyList(),
                isCodeSwitched = false,
                displayLabel = SupportedLanguage.UNKNOWN.displayName
            )
        }

        val ethiopicCount = ethiopicRegex.findAll(text).count()
        val tokens = tokenizePreservingOrthography(text)
        val latinTokens = tokens.filter { !ethiopicRegex.containsMatchIn(it) }

        var amharicScore = if (ethiopicCount >= 2) ethiopicCount.toFloat() else if (ethiopicCount == 1) 1.5f else 0f
        var oromoScore = 0f
        var englishScore = 0f

        for (token in latinTokens) {
            if (oromoMarkers.contains(token) || hasOromoOrthographicShape(token)) {
                oromoScore += if (oromoMarkers.contains(token)) 2.2f else 0.9f
            }
            if (transliteratedAmharicMarkers.contains(token)) {
                amharicScore += 2.0f
            }
            if (englishMarkers.contains(token)) {
                englishScore += 1.6f
            } else if (token.length >= 3 && token.all { it in 'a'..'z' } && !oromoMarkers.contains(token) && !hasOromoOrthographicShape(token)) {
                englishScore += 0.35f
            }
        }

        val detected = mutableListOf<Pair<SupportedLanguage, Float>>()
        if (amharicScore >= 2.0f) detected.add(SupportedLanguage.AMHARIC to amharicScore)
        if (oromoScore >= 2.0f) detected.add(SupportedLanguage.AFAAN_OROMO to oromoScore)
        if (englishScore >= 2.2f) detected.add(SupportedLanguage.ENGLISH to englishScore)

        if (detected.isEmpty()) {
            val fallback = when {
                ethiopicCount > 0 -> SupportedLanguage.AMHARIC
                oromoScore > englishScore -> SupportedLanguage.AFAAN_OROMO
                latinTokens.isNotEmpty() -> SupportedLanguage.ENGLISH
                else -> SupportedLanguage.UNKNOWN
            }
            return LanguageDetectionResult(
                primaryLanguage = fallback,
                detectedLanguages = listOf(fallback),
                isCodeSwitched = false,
                displayLabel = fallback.displayName
            )
        }

        val sorted = detected.sortedByDescending { it.second }.map { it.first }
        val primary = sorted.first()
        val isMixed = sorted.size > 1
        val label = if (isMixed) {
            sorted.joinToString(" + ") {
                when (it) {
                    SupportedLanguage.AMHARIC -> "Amharic"
                    SupportedLanguage.AFAAN_OROMO -> "Afaan Oromo"
                    SupportedLanguage.ENGLISH -> "English"
                    SupportedLanguage.UNKNOWN -> "Unknown"
                }
            } + " (Code-Switched)"
        } else {
            when (primary) {
                SupportedLanguage.AMHARIC -> "Amharic"
                SupportedLanguage.AFAAN_OROMO -> "Afaan Oromo"
                SupportedLanguage.ENGLISH -> "English"
                SupportedLanguage.UNKNOWN -> "Unknown"
            }
        }

        return LanguageDetectionResult(
            primaryLanguage = primary,
            detectedLanguages = sorted,
            isCodeSwitched = isMixed,
            displayLabel = label
        )
    }

    private fun hasOromoOrthographicShape(token: String): Boolean {
        if (token.length < 3) return false
        val hasGlottalStop = token.contains('\'') && token.any { it.isLetter() }
        val hasOromoDigraphOrCluster = token.contains("dh") ||
            token.contains("ny") ||
            token.contains("qaa") ||
            token.contains("aa'") ||
            token.endsWith("uu") ||
            token.endsWith("ii") ||
            token.endsWith("ee") ||
            token.endsWith("oo")
        return hasGlottalStop || hasOromoDigraphOrCluster
    }
}

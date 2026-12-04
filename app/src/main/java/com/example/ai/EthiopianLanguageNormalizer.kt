package com.example.ai

/**
 * Deterministic text normalizers for Ethiopian languages:
 *
 * 1. Amharic (Ge'ez script):
 *    - Orthographic letter unification:
 *      ሐ, ኀ -> ሀ (all 7 vowel orders)
 *      ሠ -> ሰ (all 7 vowel orders)
 *      ዐ -> አ (all 7 vowel orders, with ኣ -> አ)
 *      ፀ -> ጸ (all 7 vowel orders)
 *    - Ethiopic and standard punctuation stripped to spaces
 *    - 2nd person suffix variants: feminine (ሽ/ሻ) and masculine (ህ/ሃ)
 *
 * 2. Afaan Oromoo (Latin script):
 *    - Lowercase
 *    - Glottal apostrophes normalized: ’ ʼ ` ‘ -> '
 *    - Punctuation stripped
 *    - Single/double vowel and consonant equivalence (ajjeesa = ajeesa, baasa = basa)
 *      via canonical collapsed letter representation.
 *
 * 3. English and romanized code-switching:
 *    - Lowercase, punctuation stripped, normalized spacing.
 */
object EthiopianLanguageNormalizer {

    private val GEEZ_LETTER_MAP = mapOf(
        // ሐ, ኀ -> ሀ series
        'ሐ' to 'ሀ', 'ሑ' to 'ሁ', 'ሒ' to 'ሂ', 'ሓ' to 'ሃ', 'ሔ' to 'ሄ', 'ሕ' to 'ህ', 'ሖ' to 'ሆ',
        'ኀ' to 'ሀ', 'ኁ' to 'ሁ', 'ኂ' to 'ሂ', 'ኃ' to 'ሃ', 'ኄ' to 'ሄ', 'ኅ' to 'ህ', 'ኆ' to 'ሆ',
        // ሠ -> ሰ series
        'ሠ' to 'ሰ', 'ሡ' to 'ሱ', 'ሢ' to 'ሲ', 'ሣ' to 'ሳ', 'ሤ' to 'ሴ', 'ሥ' to 'ስ', 'ሦ' to 'ሶ',
        // ዐ -> አ series (and equate fourth-order ኣ to አ for stem invariance)
        'ዐ' to 'አ', 'ዑ' to 'ኡ', 'ዒ' to 'ኢ', 'ዓ' to 'አ', 'ዔ' to 'ኤ', 'ዕ' to 'እ', 'ዖ' to 'ኦ',
        'ኣ' to 'አ',
        // ፀ -> ጸ series
        'ፀ' to 'ጸ', 'ፁ' to 'ጹ', 'ፂ' to 'ጺ', 'ፃ' to 'ጻ', 'ፄ' to 'ጼ', 'ፅ' to 'ጽ', 'ፆ' to 'ጾ'
    )

    private val ETHIOPIC_PUNCTUATION = setOf(
        '፡', '።', '፣', '፤', '፥', '፦', '፧', '፨'
    )

    private val STANDARD_PUNCTUATION = setOf(
        '.', ',', '!', '?', ';', ':', '"',
        '-', '_', '(', ')', '[', ']', '{', '}', '/', '\\', '|',
        '*', '#', '@', '~', '^', '+', '=', '<', '>', '%', '&', '$'
    )

    /**
     * Normalizes Amharic Ge'ez script text:
     * - Maps ሐ, ኀ -> ሀ; ሠ -> ሰ; ዐ -> አ; ፀ -> ጸ across all vowel forms.
     * - Strips Ethiopic and standard punctuation.
     * - Collapses whitespace into single spaces.
     */
    fun normalizeAmharic(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            when {
                ch in ETHIOPIC_PUNCTUATION || ch in STANDARD_PUNCTUATION || ch == '\'' || ch == '’' || ch == '‘' -> sb.append(' ')
                ch in GEEZ_LETTER_MAP -> sb.append(GEEZ_LETTER_MAP[ch])
                ch.isWhitespace() -> sb.append(' ')
                else -> sb.append(ch)
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Normalizes Afaan Oromoo text:
     * - Lowercases text.
     * - Unifies glottal apostrophes to single straight apostrophe (').
     * - Strips non-apostrophe punctuation to spaces.
     */
    fun normalizeOromo(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text.lowercase()) {
            when {
                ch == '\'' || ch == '’' || ch == 'ʼ' || ch == '`' || ch == '‘' -> sb.append('\'')
                ch in STANDARD_PUNCTUATION || ch in ETHIOPIC_PUNCTUATION -> sb.append(' ')
                ch.isWhitespace() -> sb.append(' ')
                else -> sb.append(ch)
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Collapses consecutive identical characters in Afaan Oromoo words
     * to allow single/double vowel and consonant equivalence:
     * e.g., "ajjeesa" -> "ajesa", "ajeesa" -> "ajesa", "baasa" -> "basa", "basa" -> "basa".
     * Preserves single straight apostrophe for glottal stops.
     */
    fun collapseOromoRepeatedLetters(text: String): String {
        val normalized = normalizeOromo(text)
        val sb = StringBuilder(normalized.length)
        var prevChar = '\u0000'
        for (ch in normalized) {
            if (ch == prevChar && ch != '\'' && ch != ' ') {
                continue
            }
            sb.append(ch)
            prevChar = ch
        }
        return sb.toString()
    }

    /**
     * General normalization for English, romanized Amharic, and code-switched text.
     */
    fun normalizeCodeSwitch(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text.lowercase()) {
            when {
                ch == '\'' || ch == '’' || ch == 'ʼ' || ch == '`' || ch == '‘' -> sb.append('\'')
                ch in STANDARD_PUNCTUATION || ch in ETHIOPIC_PUNCTUATION -> sb.append(' ')
                ch.isWhitespace() -> sb.append(' ')
                else -> sb.append(ch)
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Helper to build regex pattern that matches Amharic verb or noun stems
     * with feminine (ሽ/ሻ) and masculine (ህ/ሃ) 2nd person suffix variants.
     */
    fun buildAmharicSuffixRegex(stem: String, suffixRest: String = ""): Regex {
        val normStem = normalizeAmharic(stem)
        val normRest = if (suffixRest.isNotBlank()) normalizeAmharic(suffixRest) else ""
        return Regex("${Regex.escape(normStem)}[ሻሽህሃ]$normRest")
    }
}

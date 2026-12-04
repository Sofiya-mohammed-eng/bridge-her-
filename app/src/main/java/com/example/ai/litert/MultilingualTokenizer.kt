package com.example.ai.litert

import android.content.res.AssetManager
import com.example.ai.LanguageDetector
import java.io.File
import kotlin.math.min
import kotlin.math.sqrt

data class TokenizedInput(
    val normalizedText: String,
    val words: List<String>,
    val tokenIds: IntArray,
    val matchedVocabTokens: List<String>,
    val featureVector: FloatArray,
    val ethiopicCharCount: Int,
    val latinCharCount: Int,
    val oromoOrthographicWordCount: Int
)

/**
 * On-device multilingual tokenizer for English, Amharic (Ethiopic/Ge'ez & Latin transliteration),
 * and Afaan Oromo (preserving dh, ch, ny, ph, q, x, and glottal apostrophes).
 *
 * Produces deterministic vocabulary token IDs and L2-normalized feature vectors matching
 * the bundled LiteRT (.tflite) models in app/src/main/assets/.
 */
class MultilingualTokenizer private constructor(
    val vocabTokens: List<String>
) {
    private val vocabIndex: Map<String, Int> = vocabTokens
        .mapIndexed { index, token -> token to index }
        .toMap()

    val vocabSize: Int = vocabTokens.size

    fun tokenize(rawText: String): TokenizedInput {
        val normalized = LanguageDetector.normalizeApostrophes(rawText)
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .trim()

        val words = normalized
            .split(Regex("[\\s,.!?;:\"()\\[\\]{}/\\\\]+"))
            .map { it.trim('\'', '-', '_') }
            .filter { it.isNotBlank() }

        val extractedFeatures = mutableListOf<String>()
        var oromoWordCount = 0

        for (w in words) {
            extractedFeatures.add("w:$w")
            val ethChars = w.filter { isEthiopic(it) }
            if (ethChars.isNotEmpty()) {
                for (n in 2..3) {
                    if (ethChars.length >= n) {
                        for (i in 0..(ethChars.length - n)) {
                            extractedFeatures.add("e:${ethChars.substring(i, i + n)}")
                        }
                    }
                }
            } else {
                if (hasOromoShape(w)) {
                    oromoWordCount++
                }
                val clean = w.filter { it in 'a'..'z' || it == '\'' }
                if (clean.length >= 3) {
                    for (n in 3..4) {
                        if (clean.length >= n) {
                            for (i in 0..(clean.length - n)) {
                                extractedFeatures.add("c:${clean.substring(i, i + n)}")
                            }
                        }
                    }
                }
            }
        }

        val vec = FloatArray(vocabSize)
        var nonSpaceTotal = 0
        var ethCount = 0
        var latCount = 0
        for (ch in rawText) {
            if (!ch.isWhitespace()) {
                nonSpaceTotal++
                if (isEthiopic(ch)) ethCount++
                val lc = ch.lowercaseChar()
                if (lc in 'a'..'z') latCount++
            }
        }
        val denom = nonSpaceTotal.coerceAtLeast(1).toFloat()
        val latinWordsCount = words.count { w -> w.none { isEthiopic(it) } }
        val punctCount = rawText.count { it == '!' || it == '?' }

        if (vocabSize >= FIXED_FEATURE_COUNT) {
            vec[0] = min(1f, ethCount / denom)
            vec[1] = min(1f, latCount / denom)
            vec[2] = if (latinWordsCount > 0) oromoWordCount.toFloat() / latinWordsCount else 0f
            vec[3] = min(1f, punctCount / 4f)
        }

        val counts = HashMap<Int, Int>()
        val matchedLabels = mutableListOf<String>()
        val orderedIds = mutableListOf<Int>()

        for (feat in extractedFeatures) {
            val id = vocabIndex[feat]
            if (id != null && id >= FIXED_FEATURE_COUNT) {
                counts[id] = (counts[id] ?: 0) + 1
                orderedIds.add(id)
                matchedLabels.add(feat)
            }
        }

        var normSq = 0f
        for ((id, count) in counts) {
            val tf = min(2f, sqrt(count.toFloat()))
            vec[id] = tf
            normSq += tf * tf
        }
        if (normSq > 1e-8f) {
            val invNorm = 1f / sqrt(normSq)
            for (id in counts.keys) {
                vec[id] *= invNorm
            }
        }

        return TokenizedInput(
            normalizedText = normalized,
            words = words,
            tokenIds = orderedIds.toIntArray(),
            matchedVocabTokens = matchedLabels.distinct(),
            featureVector = vec,
            ethiopicCharCount = ethCount,
            latinCharCount = latCount,
            oromoOrthographicWordCount = oromoWordCount
        )
    }

    private fun isEthiopic(ch: Char): Boolean = ch.code in 0x1200..0x137F

    private fun hasOromoShape(token: String): Boolean {
        if (token.length < 3) return false
        if (OROMO_LEXICON.contains(token)) return true
        if (token.contains('\'') && token.any { it.isLetter() }) return true
        return token.contains("dh") ||
            token.contains("ny") ||
            token.contains("ph") ||
            token.contains("qaa") ||
            token.endsWith("uu") ||
            token.endsWith("ii") ||
            token.endsWith("ee") ||
            token.endsWith("oo")
    }

    companion object {
        const val FIXED_FEATURE_COUNT = 4
        const val VOCAB_ASSET_NAME = "multilingual_vocab.txt"

        private val OROMO_LEXICON = setOf(
            "akkam", "maal", "ani", "ati", "isin", "nuti", "isaan", "kee", "kankee", "keessan",
            "kooti", "koo", "hin", "yoo", "qaba", "qabdu", "jira", "jirtu", "jirti", "dhufne",
            "dhuf", "dhufte", "ergi", "ergine", "qarshii", "maallaqa", "suuraa", "viidiyoo",
            "ajjeesa", "hordofa", "arrabsoo", "doorsisuu", "maxxansa", "jaalladha", "sin", "nan",
            "siif", "naaf", "galatoomi", "nagaa", "baga", "didde", "saalqunnamtii", "badi",
            "har'a", "iccitii", "maatii", "teessoo", "bilbila", "bilbilaa", "lakkoofsa", "eenyummaa",
            "rukuta", "miidha", "balleessa", "lubbuu", "duuta", "dhiiga", "baasa", "saaxila",
            "callisi", "gowwaa", "fokkisaa", "saree", "jibba", "qullaa", "qaama", "agarsiisi",
            "dirqama", "filannoo", "gaabbita", "namatti", "himin", "bakka", "mana", "duuba",
            "dhokachuu", "dandeessu", "hunda", "hundatti", "hima", "maqaa", "keetiin", "akaawuntii",
            "poolisii", "baankii", "irraan", "qoosaadha", "qoosaa", "hubannoo", "obboleettii",
            "ooli", "buli", "baay'ee", "ta'e", "ta'u", "dhiifama", "barnoota", "oduu", "qorannoo",
            "nyaphaa", "chophii", "xiqqaadha", "sharmuuxa", "xuraawaa", "doofaa", "koottu", "kophaa",
            "kaffali", "interneetii", "irratti", "uummataaf", "hojii", "argattu", "dhiisu"
        )

        fun fromAssets(assets: AssetManager, assetName: String = VOCAB_ASSET_NAME): MultilingualTokenizer {
            val lines = assets.open(assetName).bufferedReader(Charsets.UTF_8).useLines { seq ->
                seq.map { it.trim() }.filter { it.isNotEmpty() }.toList()
            }
            return MultilingualTokenizer(lines)
        }

        fun fromFileCandidates(): MultilingualTokenizer {
            val candidates = listOf(
                File("app/src/main/assets/$VOCAB_ASSET_NAME"),
                File("src/main/assets/$VOCAB_ASSET_NAME")
            )
            val file = candidates.firstOrNull { it.isFile }
                ?: error("Could not locate $VOCAB_ASSET_NAME on disk for JVM tokenizer initialization.")
            val lines = file.readLines(Charsets.UTF_8)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            return MultilingualTokenizer(lines)
        }
    }
}

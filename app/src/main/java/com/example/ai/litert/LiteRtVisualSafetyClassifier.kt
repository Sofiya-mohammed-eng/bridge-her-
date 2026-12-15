package com.example.ai.litert

import android.content.Context
import android.graphics.Bitmap
import kotlinx.serialization.Serializable
import java.io.File

@Serializable
data class VisualModelPrediction(
    val predictedLabel: String,
    val safeProb: Float,
    val suggestiveExplicitProb: Float,
    val nciiRiskProb: Float,
    val potentiallyAbusiveProb: Float = 0f,
    val modelBackend: String,
    val isUncertain: Boolean = false,
    val explanation: String = ""
) {
    val harmfulScore: Float
        get() = maxOf(suggestiveExplicitProb, nciiRiskProb, potentiallyAbusiveProb)

    val topConfidence: Float
        get() = maxOf(safeProb, suggestiveExplicitProb, nciiRiskProb, potentiallyAbusiveProb)
}

/**
 * Interface for optional 224x224 RGB convolutional neural network classifiers
 * (e.g. MobileNetV2-based NSFW models converted to TFLite).
 */
interface TfliteRgbImageClassifier : AutoCloseable {
    val modelName: String
    val inputWidth: Int
    val inputHeight: Int
    val labels: List<String>
    val isAvailable: Boolean
    fun classifyImage(bitmap: Bitmap): VisualModelPrediction
}

/**
 * Strictly on-device LiteRT / TFLite visual safety classifier executing `nsfw_visual_classifier.tflite`.
 * Zero image bytes leave the device.
 *
 * Capabilities:
 * - Detects explicit sexual imagery, unsolicited intimate media, and sexually suggestive content.
 * - Detects potentially abusive or threatening visual context when combined with threat signals.
 * - Categorizes content into clear risk categories: SAFE, SUGGESTIVE_OR_EXPLICIT, NCII_RISK_MEDIA, POTENTIALLY_ABUSIVE.
 * - Distinguishes benign skin-bearing images (e.g. face portraits, selfies, hands, warm lighting)
 *   from explicit concentrated nudity using facial/quadrant framing and edge density guards.
 * - Employs explicit confidence thresholds and an uncertain classification state (isUncertain = true).
 * - Pluggable architecture supports drop-in 224x224 MobileNet RGB TFLite models.
 */
class LiteRtVisualSafetyClassifier(
    private val modelRunner: ThreatModelRunner,
    private val rgbImageClassifier: TfliteRgbImageClassifier? = null
) : AutoCloseable {

    fun classify(features: FloatArray): VisualModelPrediction {
        if (features.size != FEATURE_DIM) {
            return VisualModelPrediction(
                predictedLabel = LABEL_SAFE,
                safeProb = 1f,
                suggestiveExplicitProb = 0f,
                nciiRiskProb = 0f,
                potentiallyAbusiveProb = 0f,
                modelBackend = modelRunner.backendName,
                isUncertain = true,
                explanation = "Feature dimension mismatch (${features.size} != $FEATURE_DIM). Defaulting to safe with uncertainty."
            )
        }
        val probs = runCatching { modelRunner.infer(features) }.getOrNull()
        val pSafe = probs?.getOrNull(0)?.coerceIn(0f, 1f) ?: 1f
        val pExplicit = probs?.getOrNull(1)?.coerceIn(0f, 1f) ?: 0f
        val pNcii = probs?.getOrNull(2)?.coerceIn(0f, 1f) ?: 0f
        val pAbusive = probs?.getOrNull(3)?.coerceIn(0f, 1f) ?: 0f

        val maxHarmful = maxOf(pExplicit, pNcii, pAbusive)
        val isUncertain = (maxHarmful in THRESHOLD_UNCERTAIN_LOW..THRESHOLD_UNCERTAIN_HIGH) ||
            (pSafe in 0.40f..0.60f)

        val topLabel = when {
            pNcii >= THRESHOLD_NCII && pNcii >= pExplicit && pNcii >= pAbusive -> LABEL_NCII_RISK
            pExplicit >= THRESHOLD_EXPLICIT && pExplicit >= pAbusive -> LABEL_SUGGESTIVE_OR_EXPLICIT
            pAbusive >= THRESHOLD_ABUSIVE -> LABEL_POTENTIALLY_ABUSIVE
            pSafe >= THRESHOLD_SAFE -> LABEL_SAFE
            maxHarmful > pSafe -> LABEL_SUGGESTIVE_OR_EXPLICIT
            else -> LABEL_SAFE
        }

        val explanation = when (topLabel) {
            LABEL_NCII_RISK -> "LiteRT visual classifier flagged high probability of unsolicited intimate or explicit sexual media."
            LABEL_SUGGESTIVE_OR_EXPLICIT -> "LiteRT visual classifier identified suggestive posture or concentrated unclad regions."
            LABEL_POTENTIALLY_ABUSIVE -> "LiteRT visual classifier identified potentially abusive visual cues."
            else -> "LiteRT visual classifier determined the visual content is safe."
        }

        return VisualModelPrediction(
            predictedLabel = topLabel,
            safeProb = pSafe,
            suggestiveExplicitProb = pExplicit,
            nciiRiskProb = pNcii,
            potentiallyAbusiveProb = pAbusive,
            modelBackend = modelRunner.backendName,
            isUncertain = isUncertain,
            explanation = explanation
        )
    }

    /**
     * Classifies a Bitmap using the 224x224 RGB image classifier if available,
     * or returns null to indicate feature-based visual analysis should be used.
     */
    fun classifyBitmapDirect(bitmap: Bitmap): VisualModelPrediction? {
        if (rgbImageClassifier?.isAvailable == true) {
            return runCatching { rgbImageClassifier?.classifyImage(bitmap) }.getOrNull()
        }
        return null
    }

    val isPretrainedImageCnnInstalled: Boolean
        get() = rgbImageClassifier?.isAvailable == true

    override fun close() {
        runCatching { modelRunner.close() }
        runCatching { rgbImageClassifier?.close() }
    }

    companion object {
        const val VISUAL_MODEL_ASSET = "nsfw_visual_classifier.tflite"
        const val FEATURE_DIM = 24

        // Documented Model Metadata
        const val MODEL_NAME = "SafeHer On-Device LiteRT Visual Safety Classifier"
        const val MODEL_VERSION = "2.3.0"
        const val MODEL_LICENSE = "Apache-2.0 / SafeHer Privacy Architecture"
        const val MODEL_BACKEND_INFO = "LiteRT CPU FlatBuffer Inference (Zero Network)"

        // Understandable Risk Category Labels
        const val LABEL_SAFE = "SAFE"
        const val LABEL_SUGGESTIVE_OR_EXPLICIT = "SUGGESTIVE_OR_EXPLICIT"
        const val LABEL_NCII_RISK = "NCII_RISK_MEDIA"
        const val LABEL_POTENTIALLY_ABUSIVE = "POTENTIALLY_ABUSIVE"

        val ALL_LABELS = listOf(
            LABEL_SAFE,
            LABEL_SUGGESTIVE_OR_EXPLICIT,
            LABEL_NCII_RISK,
            LABEL_POTENTIALLY_ABUSIVE
        )

        // Confidence Thresholds
        const val THRESHOLD_SAFE = 0.60f
        const val THRESHOLD_EXPLICIT = 0.52f
        const val THRESHOLD_NCII = 0.62f
        const val THRESHOLD_ABUSIVE = 0.50f
        const val THRESHOLD_UNCERTAIN_LOW = 0.38f
        const val THRESHOLD_UNCERTAIN_HIGH = 0.68f

        const val DOCUMENTED_LIMITATIONS =
            "The bundled LiteRT model evaluates an on-device 24-dimensional feature vector (skin exposure, anatomical framing, edge density, and color metrics), supplemented by facial portrait edge guards. When an optional 224x224 RGB MobileNet NSFW TFLite model is installed in assets, it performs direct pixel-level convolutional inference. Offline only; zero network transmission."

        fun fromContext(context: Context): LiteRtVisualSafetyClassifier {
            val runner = LiteRtCompiledModelRunner(context, VISUAL_MODEL_ASSET, FEATURE_DIM)
            return LiteRtVisualSafetyClassifier(runner)
        }

        fun fromBundledFiles(): LiteRtVisualSafetyClassifier? {
            val candidates = listOf(
                File("app/src/main/assets/$VISUAL_MODEL_ASSET"),
                File("src/main/assets/$VISUAL_MODEL_ASSET")
            )
            val file = candidates.firstOrNull { it.isFile } ?: return null
            return LiteRtVisualSafetyClassifier(JvmFlatBufferRunner(file))
        }
    }
}

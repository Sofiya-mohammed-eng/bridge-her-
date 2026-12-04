package com.example.ai.litert

import android.content.Context
import java.io.File

data class VisualModelPrediction(
    val predictedLabel: String,
    val safeProb: Float,
    val suggestiveExplicitProb: Float,
    val nciiRiskProb: Float,
    val modelBackend: String
) {
    val harmfulScore: Float
        get() = maxOf(suggestiveExplicitProb, nciiRiskProb)
}

/**
 * On-device LiteRT / TFLite visual NSFW & NCII-risk classifier executing `nsfw_visual_classifier.tflite`.
 * Zero image bytes leave the device.
 */
class LiteRtVisualSafetyClassifier(
    private val modelRunner: ThreatModelRunner
) : AutoCloseable {

    fun classify(features: FloatArray): VisualModelPrediction {
        if (features.size != FEATURE_DIM) {
            return VisualModelPrediction(
                predictedLabel = "SAFE",
                safeProb = 1f,
                suggestiveExplicitProb = 0f,
                nciiRiskProb = 0f,
                modelBackend = modelRunner.backendName
            )
        }
        val probs = runCatching { modelRunner.infer(features) }.getOrNull()
        val pSafe = probs?.getOrNull(0)?.coerceIn(0f, 1f) ?: 1f
        val pExplicit = probs?.getOrNull(1)?.coerceIn(0f, 1f) ?: 0f
        val pNcii = probs?.getOrNull(2)?.coerceIn(0f, 1f) ?: 0f
        val topLabel = when {
            pNcii >= pExplicit && pNcii >= pSafe -> "NCII_RISK_MEDIA"
            pExplicit >= pSafe -> "SUGGESTIVE_OR_EXPLICIT"
            else -> "SAFE"
        }
        return VisualModelPrediction(
            predictedLabel = topLabel,
            safeProb = pSafe,
            suggestiveExplicitProb = pExplicit,
            nciiRiskProb = pNcii,
            modelBackend = modelRunner.backendName
        )
    }

    val isPretrainedImageCnnInstalled: Boolean
        get() = false // Bundled `nsfw_visual_classifier.tflite` is a 24-dim feature-vector placeholder, not a pretrained 224x224 RGB CNN.

    override fun close() {
        runCatching { modelRunner.close() }
    }

    companion object {
        const val VISUAL_MODEL_ASSET = "nsfw_visual_classifier.tflite"
        const val FEATURE_DIM = 24
        const val RECOMMENDED_OPENSOURCE_MODEL_NOTE =
            "Bundled model uses 24 numeric features + skin-tone heuristic (low-trust fallback). Replace assets/$VISUAL_MODEL_ASSET with a pretrained 224x224 NSFW TFLite CNN (e.g., GantMan/nsfw_model MobileNetV2 after verifying license) for full image classification."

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

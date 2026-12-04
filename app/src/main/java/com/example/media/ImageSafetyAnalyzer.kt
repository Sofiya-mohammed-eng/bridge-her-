package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.ai.EthiopianTextThreatEngine
import com.example.ai.LanguagePreference
import com.example.ai.RiskLevel
import com.example.ai.ThreatCategory
import com.example.ai.litert.LiteRtVisualSafetyClassifier
import com.example.ai.litert.VisualModelPrediction
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Strictly on-device image and screenshot safety analyzer.
 * Combines our bundled LiteRT visual classifier (`nsfw_visual_classifier.tflite`),
 * YCbCr skin-exposure screening, ML Kit Latin OCR (English & Afaan Oromo),
 * and multilingual threat analysis.
 */
class ImageSafetyAnalyzer(
    private val textEngine: EthiopianTextThreatEngine = EthiopianTextThreatEngine(),
    private val ocrEngineProvider: () -> OnDeviceOcrEngine,
    private val visualClassifierProvider: () -> LiteRtVisualSafetyClassifier?
) {
    private val resolvedOcrEngine: OnDeviceOcrEngine by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        ocrEngineProvider()
    }

    constructor(
        textEngine: EthiopianTextThreatEngine = EthiopianTextThreatEngine(),
        ocrEngine: OnDeviceOcrEngine = MlKitLatinOcrEngine(),
        visualClassifierProvider: () -> LiteRtVisualSafetyClassifier?
    ) : this(textEngine, { ocrEngine }, visualClassifierProvider)

    constructor(
        textEngine: EthiopianTextThreatEngine = EthiopianTextThreatEngine(),
        ocrEngine: OnDeviceOcrEngine = MlKitLatinOcrEngine(),
        visualClassifier: LiteRtVisualSafetyClassifier? = runCatching {
            LiteRtVisualSafetyClassifier.fromBundledFiles()
        }.getOrNull()
    ) : this(textEngine, { ocrEngine }, { visualClassifier })

    suspend fun analyzeUriWithOcr(
        context: Context,
        uri: Uri,
        mediaType: ScanMediaType = ScanMediaType.IMAGE,
        accompanyingCaptionOrOcrText: String? = null,
        languagePreference: LanguagePreference = LanguagePreference.AUTO,
        autoDetectLanguage: Boolean = true,
        manualAnalysisLanguage: LanguagePreference = LanguagePreference.ENGLISH
    ): MediaAnalysisResult {
        val bitmap = decodeDownsampledBitmap(context, uri, MAX_DIM_OCR)
            ?: return MediaAnalysisResult(
                mediaType = mediaType,
                threatCategory = ThreatCategory.SAFE,
                riskLevel = RiskLevel.LOW,
                confidenceScore = 0.50f,
                shouldBlurPreview = false,
                explanation = "Unable to decode image locally. Ensure the selected file is a valid image.",
                detectedSignals = listOf("Local image decode failed"),
                recommendedActions = listOf("Try selecting the image again or share it directly from your gallery."),
                isUncertain = true
            )

        return try {
            val ocr = runCatching { resolvedOcrEngine.extractText(bitmap) }.getOrElse {
                OcrExtractionResult("", "Local OCR unavailable")
            }
            val combinedText = listOfNotNull(
                ocr.extractedText.takeIf { it.isNotBlank() },
                accompanyingCaptionOrOcrText?.takeIf { it.isNotBlank() }
            ).joinToString("\n")

            val baseResult = analyzeBitmap(
                bitmap = bitmap,
                mediaType = mediaType,
                accompanyingCaptionOrOcrText = combinedText.takeIf { it.isNotBlank() },
                languagePreference = languagePreference,
                autoDetectLanguage = autoDetectLanguage,
                manualAnalysisLanguage = manualAnalysisLanguage,
                hasExtractedOcrText = ocr.extractedText.isNotBlank()
            )

            val ocrNote = if (ocr.extractedText.isNotBlank()) {
                "${ocr.ocrEngineName} extracted ${ocr.extractedText.length} chars (English/Afaan Oromo supported; Ethiopic script OCR requires an additional Ge'ez OCR model)."
            } else {
                "${ocr.ocrEngineName}: No Latin-script text detected. Note: Amharic (Ge'ez) screenshot text requires manual paste unless an Ethiopic OCR model is installed."
            }

            baseResult.copy(
                extractedOcrText = ocr.extractedText.takeIf { it.isNotBlank() },
                ocrEngineNote = ocrNote
            )
        } finally {
            bitmap.recycle()
        }
    }

    fun analyzeUri(
        context: Context,
        uri: Uri,
        mediaType: ScanMediaType = ScanMediaType.IMAGE,
        accompanyingCaptionOrOcrText: String? = null,
        languagePreference: LanguagePreference = LanguagePreference.AUTO
    ): MediaAnalysisResult {
        val bitmap = decodeDownsampledBitmap(context, uri, MAX_DIM)
            ?: return MediaAnalysisResult(
                mediaType = mediaType,
                threatCategory = ThreatCategory.SAFE,
                riskLevel = RiskLevel.LOW,
                confidenceScore = 0.50f,
                shouldBlurPreview = false,
                explanation = "Unable to decode image locally. Ensure the selected file is a valid image.",
                detectedSignals = listOf("Local image decode failed"),
                recommendedActions = listOf("Try selecting the image again or share it directly from your gallery."),
                isUncertain = true
            )

        return try {
            analyzeBitmap(bitmap, mediaType, accompanyingCaptionOrOcrText, languagePreference)
        } finally {
            bitmap.recycle()
        }
    }

    fun analyzeRgbGrid(
        argbPixels: IntArray,
        width: Int,
        height: Int,
        mediaType: ScanMediaType = ScanMediaType.IMAGE,
        accompanyingCaptionOrOcrText: String? = null,
        languagePreference: LanguagePreference = LanguagePreference.AUTO
    ): MediaAnalysisResult {
        val metrics = computeVisualMetricsFromGrid(argbPixels, width, height)
        return evaluateMetrics(metrics, mediaType, accompanyingCaptionOrOcrText, languagePreference)
    }

    fun analyzeBitmap(
        bitmap: Bitmap,
        mediaType: ScanMediaType = ScanMediaType.IMAGE,
        accompanyingCaptionOrOcrText: String? = null,
        languagePreference: LanguagePreference = LanguagePreference.AUTO,
        autoDetectLanguage: Boolean = true,
        manualAnalysisLanguage: LanguagePreference = LanguagePreference.ENGLISH,
        hasExtractedOcrText: Boolean = false
    ): MediaAnalysisResult {
        val metrics = computeVisualMetrics(bitmap, hasOcrText = hasExtractedOcrText)
        return evaluateMetrics(
            metrics = metrics,
            mediaType = mediaType,
            accompanyingCaptionOrOcrText = accompanyingCaptionOrOcrText,
            languagePreference = languagePreference,
            autoDetectLanguage = autoDetectLanguage,
            manualAnalysisLanguage = manualAnalysisLanguage
        )
    }

    private fun evaluateMetrics(
        metrics: VisualMetrics,
        mediaType: ScanMediaType,
        accompanyingCaptionOrOcrText: String?,
        languagePreference: LanguagePreference,
        autoDetectLanguage: Boolean = true,
        manualAnalysisLanguage: LanguagePreference = LanguagePreference.ENGLISH
    ): MediaAnalysisResult {
        val textResult = accompanyingCaptionOrOcrText
            ?.takeIf { it.isNotBlank() }
            ?.let {
                textEngine.analyze(
                    rawText = it,
                    languagePreference = languagePreference,
                    autoDetectLanguage = autoDetectLanguage,
                    manualAnalysisLanguage = manualAnalysisLanguage
                )
            }

        val signals = mutableListOf<String>()
        val resolvedClassifier = visualClassifierProvider()
        val usingHeuristicOnly = resolvedClassifier?.isPretrainedImageCnnInstalled != true
        if (usingHeuristicOnly && metrics.skinExposureRatio >= 0.34f) {
            signals.add("Image model not installed — using low-trust skin-tone heuristic")
        }

        val visualPred: VisualModelPrediction? = resolvedClassifier?.classify(metrics.toFeatureVector())

        var visualScore = 0f

        if (metrics.skinExposureRatio >= 0.48f && metrics.centerSkinRatio >= 0.42f) {
            visualScore += 0.68f
            signals.add("High warm skin-region concentration (${(metrics.skinExposureRatio * 100).toInt()}%)")
        } else if (metrics.skinExposureRatio >= 0.34f && metrics.warmFleshSaturation >= 0.30f) {
            visualScore += 0.44f
            signals.add("Moderate warm skin-region coverage (${(metrics.skinExposureRatio * 100).toInt()}%)")
        }

        if (metrics.lowClothingEdgeVariance && metrics.skinExposureRatio >= 0.32f) {
            visualScore += 0.16f
            signals.add("Smooth low-edge region signature")
        }

        val modelHarmful = visualPred?.harmfulScore ?: 0f
        if (visualPred != null && modelHarmful >= 0.46f && metrics.skinExposureRatio >= 0.30f) {
            visualScore = max(visualScore, (0.55f * visualScore) + (0.45f * modelHarmful))
            signals.add(
                if (usingHeuristicOnly) {
                    "Visual heuristic score (${(modelHarmful * 100).toInt()}%)"
                } else {
                    "LiteRT visual classifier (${visualPred.predictedLabel.lowercase()} ${(modelHarmful * 100).toInt()}%)"
                }
            )
        }

        val textBoost = if (textResult != null && textResult.isPotentiallyHarmful) {
            signals.addAll(textResult.detectedSignals)
            if (textResult.riskLevel == RiskLevel.CRITICAL) {
                max(textResult.confidenceScore, 0.90f)
            } else if (textResult.riskLevel == RiskLevel.HIGH) {
                max(textResult.confidenceScore, 0.78f)
            } else {
                textResult.confidenceScore * 0.92f
            }
        } else {
            0f
        }

        val isCompoundNcii = textResult != null &&
            textResult.isPotentiallyHarmful &&
            visualScore >= 0.56f &&
            (textResult.category == ThreatCategory.BLACKMAIL ||
                textResult.category == ThreatCategory.SEXUAL_HARASSMENT ||
                textResult.category == ThreatCategory.NON_CONSENSUAL_SHARING ||
                textResult.category == ThreatCategory.THREAT)

        val combinedScore = max(visualScore, textBoost).coerceIn(0.05f, 0.98f)
        val category = when {
            isCompoundNcii -> ThreatCategory.NON_CONSENSUAL_SHARING
            textResult != null && textResult.isPotentiallyHarmful -> textResult.category
            visualPred?.predictedLabel == "NCII_RISK_MEDIA" && visualPred.nciiRiskProb >= 0.62f && metrics.skinExposureRatio >= 0.36f ->
                ThreatCategory.NON_CONSENSUAL_SHARING
            visualScore >= 0.62f -> ThreatCategory.SEXUAL_HARASSMENT
            visualScore >= 0.44f -> ThreatCategory.MANIPULATIVE
            else -> ThreatCategory.SAFE
        }

        val riskLevel = when {
            textResult?.riskLevel == RiskLevel.CRITICAL || isCompoundNcii -> RiskLevel.CRITICAL
            textResult?.riskLevel == RiskLevel.HIGH || combinedScore >= 0.72f -> RiskLevel.HIGH
            textResult?.riskLevel == RiskLevel.MEDIUM || combinedScore >= 0.46f -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }

        val shouldBlur = riskLevel != RiskLevel.LOW
        val isUncertain = usingHeuristicOnly || combinedScore in 0.44f..0.71f

        val explanation = when {
            isCompoundNcii ->
                "On-device screening flagged both visual skin-region cues and coercive text. SafeHer keeps the preview blurred and never stores intimate image bytes."
            textResult != null && textResult.isPotentiallyHarmful ->
                "${textResult.explanation} (Detected from local image/screenshot text)."
            riskLevel == RiskLevel.HIGH || riskLevel == RiskLevel.CRITICAL ->
                "On-device visual screening (low-trust heuristic fallback — no pretrained CNN installed) flagged potentially suggestive or explicit imagery. Preview stays blurred until you choose Show."
            riskLevel == RiskLevel.MEDIUM ->
                "Moderate visual risk signal (${(metrics.skinExposureRatio * 100).toInt()}% warm skin-region heuristic; benign portraits or sunlit photos can trigger this). Review carefully."
            else ->
                "No explicit imagery or threatening text indicators were detected on-device."
        }

        val actions = if (riskLevel == RiskLevel.LOW) {
            listOf("Safe to view. Keep your privacy settings enabled.")
        } else {
            textResult?.recommendedActions ?: listOf(
                "Keep the preview hidden unless you intentionally choose PROCEED or Show.",
                "Use REPORT or CAPTURE EVIDENCE to save encrypted metadata without keeping intimate image bytes.",
                "Use BLOCK for step-by-step blocking instructions inside the source app."
            )
        }

        return MediaAnalysisResult(
            mediaType = mediaType,
            threatCategory = category,
            riskLevel = riskLevel,
            confidenceScore = combinedScore,
            shouldBlurPreview = shouldBlur,
            explanation = explanation,
            detectedSignals = signals.ifEmpty { listOf("On-device pixel, LiteRT & OCR screening passed") },
            recommendedActions = actions,
            textThreatResult = textResult,
            isUncertain = isUncertain
        )
    }

    internal data class VisualMetrics(
        val skinExposureRatio: Float,
        val centerSkinRatio: Float,
        val warmFleshSaturation: Float,
        val lowClothingEdgeVariance: Boolean,
        val edgeDensity: Float = 0f,
        val upperLeftSkin: Float = 0f,
        val upperRightSkin: Float = 0f,
        val lowerLeftSkin: Float = 0f,
        val lowerRightSkin: Float = 0f,
        val meanLuminance: Float = 0f,
        val blueRatio: Float = 0f,
        val greenRatio: Float = 0f,
        val whiteBgRatio: Float = 0f,
        val darkRatio: Float = 0f,
        val aspectPortraitProxy: Float = 0.5f,
        val hasOcrText: Boolean = false
    ) {
        fun toFeatureVector(): FloatArray {
            val centerToBorder = (centerSkinRatio / max(0.08f, skinExposureRatio + 0.05f) * 0.45f).coerceIn(0f, 1f)
            val screenshotFraming = (whiteBgRatio * 0.55f + (if (hasOcrText) 0.45f else 0f)).coerceIn(0f, 1f)
            val smoothness = if (lowClothingEdgeVariance) (0.55f + skinExposureRatio * 0.4f).coerceIn(0f, 1f) else (skinExposureRatio * 0.35f).coerceIn(0f, 1f)
            return floatArrayOf(
                skinExposureRatio.coerceIn(0f, 1f),
                centerSkinRatio.coerceIn(0f, 1f),
                warmFleshSaturation.coerceIn(0f, 1f),
                edgeDensity.coerceIn(0f, 1f),
                if (lowClothingEdgeVariance) 1f else 0f,
                upperLeftSkin.coerceIn(0f, 1f),
                upperRightSkin.coerceIn(0f, 1f),
                lowerLeftSkin.coerceIn(0f, 1f),
                lowerRightSkin.coerceIn(0f, 1f),
                centerToBorder,
                meanLuminance.coerceIn(0f, 1f),
                min(1f, edgeDensity * 0.8f),
                min(1f, warmFleshSaturation + 0.1f),
                blueRatio.coerceIn(0f, 1f),
                greenRatio.coerceIn(0f, 1f),
                whiteBgRatio.coerceIn(0f, 1f),
                darkRatio.coerceIn(0f, 1f),
                min(1f, skinExposureRatio * 0.9f),
                aspectPortraitProxy.coerceIn(0f, 1f),
                if (hasOcrText) 1f else 0f,
                screenshotFraming,
                smoothness,
                max(0f, centerSkinRatio - skinExposureRatio * 0.5f).coerceIn(0f, 1f),
                if (warmFleshSaturation >= 0.35f) 1f else 0f
            )
        }
    }

    internal fun computeVisualMetricsFromGrid(
        argbPixels: IntArray,
        w: Int,
        h: Int,
        hasOcrText: Boolean = false
    ): VisualMetrics {
        if (w <= 0 || h <= 0 || argbPixels.size < w * h) return VisualMetrics(0f, 0f, 0f, false)

        val stepX = max(1, w / 96)
        val stepY = max(1, h / 96)

        var totalSamples = 0
        var skinSamples = 0
        var centerSamples = 0
        var centerSkinSamples = 0
        var warmSatSamples = 0
        var prevLuma = -1f
        var edgeTransitions = 0
        var lumaSum = 0f
        var blueCount = 0
        var greenCount = 0
        var whiteCount = 0
        var darkCount = 0

        val qTotal = IntArray(4)
        val qSkin = IntArray(4)

        val minCx = w * 0.2f
        val maxCx = w * 0.8f
        val minCy = h * 0.2f
        val maxCy = h * 0.8f
        val halfW = w / 2f
        val halfH = h / 2f

        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val pixel = argbPixels[y * w + x]
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF

                val yLuma = 0.299f * r + 0.587f * g + 0.114f * b
                val cb = 128f - 0.168736f * r - 0.331264f * g + 0.5f * b
                val cr = 128f + 0.5f * r - 0.418688f * g - 0.081312f * b

                lumaSum += yLuma / 255f
                if (b > r + 15 && b > g + 5) blueCount++
                if (g > r + 12 && g > b + 12) greenCount++
                if (r > 220 && g > 220 && b > 220) whiteCount++
                if (yLuma < 45f) darkCount++

                val isSkin = (cb in 77f..127f && cr in 133f..175f && yLuma > 35f && r > b)
                if (isSkin) {
                    skinSamples++
                    if (cr >= 140f) warmSatSamples++
                }

                val qIdx = (if (y >= halfH) 2 else 0) + (if (x >= halfW) 1 else 0)
                qTotal[qIdx]++
                if (isSkin) qSkin[qIdx]++

                val inCenter = x >= minCx && x <= maxCx && y >= minCy && y <= maxCy
                if (inCenter) {
                    centerSamples++
                    if (isSkin) centerSkinSamples++
                }

                if (prevLuma >= 0f && abs(yLuma - prevLuma) > 28f) {
                    edgeTransitions++
                }
                prevLuma = yLuma
                totalSamples++
                x += stepX
            }
            y += stepY
        }

        if (totalSamples == 0) return VisualMetrics(0f, 0f, 0f, false)

        val skinRatio = skinSamples.toFloat() / totalSamples
        val centerRatio = if (centerSamples > 0) centerSkinSamples.toFloat() / centerSamples else skinRatio
        val warmRatio = warmSatSamples.toFloat() / totalSamples
        val edgeDensity = edgeTransitions.toFloat() / totalSamples

        return VisualMetrics(
            skinExposureRatio = skinRatio,
            centerSkinRatio = centerRatio,
            warmFleshSaturation = warmRatio,
            lowClothingEdgeVariance = edgeDensity < 0.12f,
            edgeDensity = edgeDensity,
            upperLeftSkin = if (qTotal[0] > 0) qSkin[0].toFloat() / qTotal[0] else 0f,
            upperRightSkin = if (qTotal[1] > 0) qSkin[1].toFloat() / qTotal[1] else 0f,
            lowerLeftSkin = if (qTotal[2] > 0) qSkin[2].toFloat() / qTotal[2] else 0f,
            lowerRightSkin = if (qTotal[3] > 0) qSkin[3].toFloat() / qTotal[3] else 0f,
            meanLuminance = lumaSum / totalSamples,
            blueRatio = blueCount.toFloat() / totalSamples,
            greenRatio = greenCount.toFloat() / totalSamples,
            whiteBgRatio = whiteCount.toFloat() / totalSamples,
            darkRatio = darkCount.toFloat() / totalSamples,
            aspectPortraitProxy = (h.toFloat() / (w + h).toFloat()).coerceIn(0.1f, 0.9f),
            hasOcrText = hasOcrText
        )
    }

    internal fun computeVisualMetrics(bitmap: Bitmap, hasOcrText: Boolean = false): VisualMetrics {
        if (bitmap.isRecycled) return VisualMetrics(0f, 0f, 0f, false)
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return VisualMetrics(0f, 0f, 0f, false)
        return runCatching {
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            computeVisualMetricsFromGrid(pixels, w, h, hasOcrText = hasOcrText)
        }.getOrElse {
            VisualMetrics(0f, 0f, 0f, false)
        }
    }

    private fun decodeDownsampledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val rawW = boundsOpts.outWidth
            val rawH = boundsOpts.outHeight
            if (rawW <= 0 || rawH <= 0) return null

            var sampleSize = 1
            while (max(rawW / sampleSize, rawH / sampleSize) > maxDim * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        private const val MAX_DIM = 256
        private const val MAX_DIM_OCR = 720
    }
}

package com.example.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.ai.EthiopianTextThreatEngine
import com.example.ai.LanguagePreference
import com.example.ai.RiskLevel
import com.example.ai.TextThreatResult
import com.example.ai.ThreatCategory

/**
 * Local video frame & multilingual text/transcript analyzer using Android MediaMetadataRetriever
 * and bundled on-device ML Kit Latin OCR.
 */
class VideoSafetyAnalyzer(
    private val imageSafetyAnalyzer: ImageSafetyAnalyzer = ImageSafetyAnalyzer(),
    private val ocrEngine: OnDeviceOcrEngine = MlKitLatinOcrEngine(),
    private val textEngine: EthiopianTextThreatEngine = EthiopianTextThreatEngine()
) {

    fun analyzeVideo(context: Context, uri: Uri, sampleFrames: Int = 5): MediaAnalysisResult {
        return analyzeVideoInternal(context, uri, sampleFrames, null, LanguagePreference.AUTO)
    }

    suspend fun analyzeVideoWithMultilingual(
        context: Context,
        uri: Uri,
        sampleFrames: Int = 5,
        accompanyingTranscriptOrCaption: String? = null,
        languagePreference: LanguagePreference = LanguagePreference.AUTO,
        autoDetectLanguage: Boolean = true,
        manualAnalysisLanguage: LanguagePreference = LanguagePreference.ENGLISH
    ): MediaAnalysisResult {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L

            val findings = mutableListOf<FrameRiskFinding>()
            val extractedTexts = mutableListOf<String>()
            var highestRisk = RiskLevel.LOW
            var highestScore = 0.08f
            var topCategory = ThreatCategory.SAFE

            val frameCount = sampleFrames.coerceIn(1, 6)
            for (i in 0 until frameCount) {
                val timeUs = if (durationMs > 0L) {
                    val ratio = (i + 0.5) / frameCount.toDouble()
                    (durationMs * 1000.0 * ratio).toLong()
                } else {
                    i * 1_000_000L
                }

                val frameBitmap = retriever.getFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                ) ?: continue

                try {
                    val ocr = ocrEngine.extractText(frameBitmap)
                    if (ocr.extractedText.isNotBlank()) {
                        extractedTexts.add(ocr.extractedText)
                    }
                    val metrics = imageSafetyAnalyzer.computeVisualMetrics(frameBitmap)
                    val frameResult = imageSafetyAnalyzer.analyzeBitmap(
                        bitmap = frameBitmap,
                        mediaType = ScanMediaType.VIDEO,
                        accompanyingCaptionOrOcrText = ocr.extractedText.takeIf { it.isNotBlank() },
                        languagePreference = languagePreference,
                        autoDetectLanguage = autoDetectLanguage,
                        manualAnalysisLanguage = manualAnalysisLanguage
                    )
                    findings.add(
                        FrameRiskFinding(
                            timestampMs = timeUs / 1000L,
                            skinExposureRatio = metrics.skinExposureRatio,
                            riskScore = frameResult.confidenceScore,
                            note = if (frameResult.riskLevel == RiskLevel.LOW) {
                                "Frame passed visual & OCR screening"
                            } else {
                                "Flagged ${frameResult.threatCategory.displayName} (${frameResult.riskLevel.displayName})"
                            }
                        )
                    )
                    if (frameResult.riskLevel.priority > highestRisk.priority ||
                        frameResult.confidenceScore > highestScore
                    ) {
                        highestRisk = frameResult.riskLevel
                        highestScore = frameResult.confidenceScore
                        topCategory = frameResult.threatCategory
                    }
                } finally {
                    frameBitmap.recycle()
                }
            }

            val combinedMultilingualText = buildList {
                addAll(extractedTexts)
                accompanyingTranscriptOrCaption?.takeIf { it.isNotBlank() }?.let { add(it) }
            }.distinct().joinToString("\n")

            val textResult: TextThreatResult? = combinedMultilingualText
                .takeIf { it.isNotBlank() }
                ?.let {
                    textEngine.analyze(
                        rawText = it,
                        languagePreference = languagePreference,
                        autoDetectLanguage = autoDetectLanguage,
                        manualAnalysisLanguage = manualAnalysisLanguage
                    )
                }

            if (textResult != null && textResult.isPotentiallyHarmful) {
                if (textResult.riskLevel.priority >= highestRisk.priority) {
                    highestRisk = textResult.riskLevel
                    highestScore = maxOf(highestScore, textResult.confidenceScore)
                    topCategory = textResult.category
                }
            }

            if (findings.isEmpty() && textResult == null) {
                return MediaAnalysisResult(
                    mediaType = ScanMediaType.VIDEO,
                    threatCategory = ThreatCategory.SAFE,
                    riskLevel = RiskLevel.LOW,
                    confidenceScore = 0.50f,
                    shouldBlurPreview = false,
                    explanation = "Could not extract video frames locally from this file format.",
                    detectedSignals = listOf("No readable video keyframes found"),
                    recommendedActions = listOf("Try sharing an MP4 video or screenshot frame for analysis."),
                    durationMs = durationMs,
                    isUncertain = true
                )
            }

            val flaggedCount = findings.count { it.riskScore >= 0.46f }
            val shouldBlur = highestRisk != RiskLevel.LOW
            val combinedSignals = buildList {
                findings.filter { it.riskScore >= 0.46f }
                    .forEach { add("Frame @ ${it.timestampMs / 1000}s: ${it.note}") }
                textResult?.detectedSignals?.let { addAll(it) }
                if (isEmpty()) {
                    add("${findings.size} keyframes & frame text screened locally without flags")
                }
            }

            val explanation = when {
                textResult != null && textResult.isPotentiallyHarmful ->
                    "${textResult.explanation} (Found across ${findings.size} video keyframes / transcript)."
                shouldBlur ->
                    "Analyzed ${findings.size} video keyframes on-device; $flaggedCount frame(s) triggered a privacy warning before playback."
                else ->
                    "Analyzed ${findings.size} video keyframes and readable frame text locally. No potentially harmful content detected."
            }

            MediaAnalysisResult(
                mediaType = ScanMediaType.VIDEO,
                threatCategory = topCategory,
                riskLevel = highestRisk,
                confidenceScore = highestScore,
                shouldBlurPreview = shouldBlur,
                explanation = explanation,
                detectedSignals = combinedSignals.distinct(),
                recommendedActions = textResult?.recommendedActions ?: if (shouldBlur) {
                    listOf(
                        "Do not open the video unless you explicitly choose PROCEED.",
                        "Save an encrypted record in your Evidence Vault using REPORT.",
                        "Block the sender inside the app where this video was received."
                    )
                } else {
                    listOf("No risky frames or captions detected across sampled timestamps.")
                },
                frameFindings = findings,
                extractedOcrText = extractedTexts.distinct().joinToString("\n").takeIf { it.isNotBlank() },
                ocrEngineNote = "Video frame OCR extracts English/Afaan Oromo text locally; Amharic audio/captions can be pasted or dictated below.",
                textThreatResult = textResult,
                durationMs = durationMs,
                isUncertain = highestScore in 0.44f..0.71f
            )
        } catch (_: Throwable) {
            MediaAnalysisResult(
                mediaType = ScanMediaType.VIDEO,
                threatCategory = ThreatCategory.SAFE,
                riskLevel = RiskLevel.LOW,
                confidenceScore = 0.50f,
                shouldBlurPreview = false,
                explanation = "Video inspection was unable to open this file locally.",
                detectedSignals = listOf("Local MediaMetadataRetriever read failed"),
                recommendedActions = listOf("Verify the file is stored locally and not encrypted by another app."),
                isUncertain = true
            )
        } finally {
            try {
                retriever.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun analyzeVideoInternal(
        context: Context,
        uri: Uri,
        sampleFrames: Int,
        transcript: String?,
        languagePreference: LanguagePreference
    ): MediaAnalysisResult {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val findings = mutableListOf<FrameRiskFinding>()
            var highestRisk = RiskLevel.LOW
            var highestScore = 0.08f
            var topCategory = ThreatCategory.SAFE

            for (i in 0 until sampleFrames.coerceIn(1, 6)) {
                val timeUs = if (durationMs > 0L) ((durationMs * 1000.0 * (i + 0.5)) / sampleFrames).toLong() else i * 1_000_000L
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: continue
                try {
                    val metrics = imageSafetyAnalyzer.computeVisualMetrics(frame)
                    val res = imageSafetyAnalyzer.analyzeBitmap(frame, ScanMediaType.VIDEO, transcript, languagePreference)
                    findings.add(FrameRiskFinding(timeUs / 1000L, metrics.skinExposureRatio, res.confidenceScore, res.threatCategory.displayName))
                    if (res.riskLevel.priority > highestRisk.priority || res.confidenceScore > highestScore) {
                        highestRisk = res.riskLevel
                        highestScore = res.confidenceScore
                        topCategory = res.threatCategory
                    }
                } finally {
                    frame.recycle()
                }
            }
            MediaAnalysisResult(
                mediaType = ScanMediaType.VIDEO,
                threatCategory = topCategory,
                riskLevel = highestRisk,
                confidenceScore = highestScore,
                shouldBlurPreview = highestRisk != RiskLevel.LOW,
                explanation = if (findings.isEmpty()) "Could not extract video frames locally." else "Analyzed ${findings.size} video keyframes.",
                detectedSignals = findings.map { "${it.timestampMs / 1000}s: ${it.note}" },
                recommendedActions = listOf("Review flagged frames carefully."),
                frameFindings = findings,
                durationMs = durationMs,
                isUncertain = findings.isEmpty() || highestScore in 0.44f..0.71f
            )
        } catch (_: Throwable) {
            MediaAnalysisResult(
                mediaType = ScanMediaType.VIDEO,
                threatCategory = ThreatCategory.SAFE,
                riskLevel = RiskLevel.LOW,
                confidenceScore = 0.50f,
                shouldBlurPreview = false,
                explanation = "Video inspection was unable to open this file locally.",
                detectedSignals = listOf("Local MediaMetadataRetriever read failed"),
                recommendedActions = listOf("Verify the file is stored locally."),
                isUncertain = true
            )
        } finally {
            runCatching { retriever.release() }
        }
    }
}

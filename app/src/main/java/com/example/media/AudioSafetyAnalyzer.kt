package com.example.media

import android.content.Context
import android.content.Intent
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.ai.EthiopianTextThreatEngine
import com.example.ai.LanguagePreference
import com.example.ai.RiskLevel
import com.example.ai.ThreatCategory

/**
 * Local voice & audio analysis engine.
 * Supports multilingual transcript analysis (English, Amharic, Afaan Oromo) and user-triggered
 * offline Android SpeechRecognizer locale configuration without ever silently recording audio.
 */
class AudioSafetyAnalyzer(
    private val textEngine: EthiopianTextThreatEngine = EthiopianTextThreatEngine()
) {

    fun isSpeechRecognitionAvailable(context: Context): Boolean {
        return try {
            SpeechRecognizer.isRecognitionAvailable(context)
        } catch (_: Throwable) {
            false
        }
    }

    fun buildOfflineSpeechIntent(languagePreference: LanguagePreference): Intent {
        val localeTag = when (languagePreference) {
            LanguagePreference.AMHARIC -> "am-ET"
            LanguagePreference.AFAAN_OROMO -> "om-ET"
            LanguagePreference.ENGLISH -> "en-US"
            LanguagePreference.AUTO -> "am-ET" // Default to Ethiopian primary locale with multi-script support
        }
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Play voice note or speak (${languagePreference.displayName}) for offline check")
        }
    }

    fun analyzeAudio(
        context: Context,
        uri: Uri?,
        transcriptText: String? = null,
        languagePreference: LanguagePreference = LanguagePreference.AUTO,
        autoDetectLanguage: Boolean = true,
        manualAnalysisLanguage: LanguagePreference = LanguagePreference.ENGLISH
    ): MediaAnalysisResult {
        var durationMs = 0L
        var mimeType = "audio/unknown"
        var sampleRateHz = 0

        if (uri != null) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                    ?: "audio/unknown"
            } catch (_: Throwable) {
            } finally {
                runCatching { retriever.release() }
            }

            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, uri, null)
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val trackMime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (trackMime.startsWith("audio/")) {
                        mimeType = trackMime
                        if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRateHz = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        break
                    }
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { extractor.release() }
            }
        }

        val cleanTranscript = transcriptText?.trim().orEmpty()
        if (cleanTranscript.isNotEmpty()) {
            val textResult = textEngine.analyze(
                rawText = cleanTranscript,
                languagePreference = languagePreference,
                autoDetectLanguage = autoDetectLanguage,
                manualAnalysisLanguage = manualAnalysisLanguage
            )
            val signals = buildList {
                add("Audio metadata: $mimeType${if (durationMs > 0) " (${durationMs / 1000}s)" else ""}${if (sampleRateHz > 0) " @ ${sampleRateHz}Hz" else ""}")
                addAll(textResult.detectedSignals)
            }
            return MediaAnalysisResult(
                mediaType = ScanMediaType.AUDIO,
                threatCategory = textResult.category,
                riskLevel = textResult.riskLevel,
                confidenceScore = textResult.confidenceScore,
                shouldBlurPreview = false,
                explanation = textResult.explanation,
                detectedSignals = signals,
                recommendedActions = textResult.recommendedActions,
                transcriptUsed = cleanTranscript,
                textThreatResult = textResult,
                durationMs = durationMs,
                isUncertain = textResult.isUncertain
            )
        }

        return MediaAnalysisResult(
            mediaType = ScanMediaType.AUDIO,
            threatCategory = ThreatCategory.SAFE,
            riskLevel = RiskLevel.LOW,
            confidenceScore = 0.50f,
            shouldBlurPreview = false,
            explanation = "Audio container verified locally ($mimeType, ${durationMs / 1000}s). Android does not bundle an offline Afaan Oromo or Amharic file-to-text ASR decoder on all devices; use Offline Speech-to-Text (if your device has language packs installed) or type/paste the spoken words to run full multilingual threat analysis.",
            detectedSignals = listOf(
                "Local audio container verified: $mimeType",
                if (durationMs > 0) "Duration: ${durationMs / 1000}s" else "Duration unavailable"
            ),
            recommendedActions = listOf(
                "Tap 'Offline Speech-to-Text' or enter the spoken English, አማርኛ, or Afaan Oromo words below.",
                "If the voice message feels threatening, tap REPORT to archive the audio file in your encrypted Evidence Vault."
            ),
            durationMs = durationMs,
            isUncertain = true
        )
    }
}

package com.example.media

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class OcrExtractionResult(
    val extractedText: String,
    val ocrEngineName: String,
    val supportsLatinEnglishAndOromo: Boolean = true,
    val supportsEthiopicScript: Boolean = false
)

interface OnDeviceOcrEngine {
    suspend fun extractText(bitmap: Bitmap): OcrExtractionResult
}

/**
 * Bundled on-device ML Kit Latin Text Recognition v2.
 * Supports English and Afaan Oromo Latin script offline.
 * Note: ML Kit v2 bundled models do not support Ethiopic/Ge'ez (Amharic) script OCR.
 */
class MlKitLatinOcrEngine : OnDeviceOcrEngine {
    override suspend fun extractText(bitmap: Bitmap): OcrExtractionResult {
        return try {
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val image = InputImage.fromBitmap(bitmap, 0)
            suspendCancellableCoroutine { cont ->
                recognizer.process(image)
                    .addOnSuccessListener { visionText ->
                        runCatching { recognizer.close() }
                        if (cont.isActive) {
                            cont.resume(
                                OcrExtractionResult(
                                    extractedText = visionText.text.trim(),
                                    ocrEngineName = "ML Kit Latin On-Device OCR v2"
                                )
                            )
                        }
                    }
                    .addOnFailureListener {
                        runCatching { recognizer.close() }
                        if (cont.isActive) {
                            cont.resume(
                                OcrExtractionResult(
                                    extractedText = "",
                                    ocrEngineName = "ML Kit Latin On-Device OCR v2 (Unavailable)"
                                )
                            )
                        }
                    }
            }
        } catch (_: Throwable) {
            OcrExtractionResult(
                extractedText = "",
                ocrEngineName = "OCR Fallback (No native runtime)"
            )
        }
    }
}

package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin / Android CPU pre-blur utility that obscures flagged images and video frames
 * across ALL Android versions (API 24 to API 36+), never relying solely on Compose `Modifier.blur`
 * which is a no-op below Android 12 (API 31).
 */
object BitmapBlurUtils {

    /**
     * Produces a heavily blurred bitmap copy using downsampling + separable 2D box blur passes.
     * Safe for Robolectric JVM and hardware devices; never mutates [source].
     */
    fun blurBitmapDownsampled(
        source: Bitmap,
        targetSampleMaxDim: Int = 96,
        radius: Int = 12,
        passes: Int = 2
    ): Bitmap {
        if (source.isRecycled || source.width <= 0 || source.height <= 0) {
            return Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        }
        val maxDim = max(source.width, source.height).coerceAtLeast(1)
        val scale = min(1f, targetSampleMaxDim.toFloat() / maxDim.toFloat())
        val smallW = (source.width * scale).toInt().coerceAtLeast(8)
        val smallH = (source.height * scale).toInt().coerceAtLeast(8)

        val working = Bitmap.createScaledBitmap(source, smallW, smallH, true)
            .let { bmp ->
                if (bmp.config == Bitmap.Config.ARGB_8888) bmp
                else bmp.copy(Bitmap.Config.ARGB_8888, true).also {
                    if (bmp !== source) bmp.recycle()
                }
            }

        val pixels = IntArray(smallW * smallH)
        working.getPixels(pixels, 0, smallW, 0, 0, smallW, smallH)

        val blurred = blurPixels(pixels, smallW, smallH, radius.coerceIn(2, 24), passes.coerceIn(1, 3))
        working.setPixels(blurred, 0, smallW, 0, 0, smallW, smallH)
        return working
    }

    internal fun blurPixels(
        src: IntArray,
        w: Int,
        h: Int,
        radius: Int,
        passes: Int
    ): IntArray {
        if (w <= 1 || h <= 1 || src.size < w * h) return src.copyOf()
        var current = src.copyOf()
        val temp = IntArray(w * h)
        val out = IntArray(w * h)
        val window = radius * 2 + 1

        repeat(passes) {
            // Horizontal pass
            for (y in 0 until h) {
                val rowOff = y * w
                for (x in 0 until w) {
                    var sumA = 0
                    var sumR = 0
                    var sumG = 0
                    var sumB = 0
                    for (dx in -radius..radius) {
                        val sx = (x + dx).coerceIn(0, w - 1)
                        val px = current[rowOff + sx]
                        sumA += (px ushr 24) and 0xFF
                        sumR += (px ushr 16) and 0xFF
                        sumG += (px ushr 8) and 0xFF
                        sumB += px and 0xFF
                    }
                    temp[rowOff + x] = ((sumA / window) shl 24) or
                        ((sumR / window) shl 16) or
                        ((sumG / window) shl 8) or
                        (sumB / window)
                }
            }

            // Vertical pass
            for (y in 0 until h) {
                for (x in 0 until w) {
                    var sumA = 0
                    var sumR = 0
                    var sumG = 0
                    var sumB = 0
                    for (dy in -radius..radius) {
                        val sy = (y + dy).coerceIn(0, h - 1)
                        val px = temp[sy * w + x]
                        sumA += (px ushr 24) and 0xFF
                        sumR += (px ushr 16) and 0xFF
                        sumG += (px ushr 8) and 0xFF
                        sumB += px and 0xFF
                    }
                    out[y * w + x] = ((sumA / window) shl 24) or
                        ((sumR / window) shl 16) or
                        ((sumG / window) shl 8) or
                        (sumB / window)
                }
            }
            current = out.copyOf()
        }
        return current
    }

    fun loadBlurredPreviewFromUri(
        context: Context,
        uri: Uri,
        isVideo: Boolean
    ): Pair<Bitmap?, Bitmap?> {
        return runCatching {
            val original: Bitmap? = if (isVideo) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.frameAtTime
                } finally {
                    runCatching { retriever.release() }
                }
            } else {
                decodeDownsampledSafe(context, uri, 512)
            }
            if (original == null) return@runCatching null to null
            val blurred = blurBitmapDownsampled(original)
            original to blurred
        }.getOrElse { null to null }
    }

    fun decodeDownsampledSafe(context: Context, uri: Uri, maxDim: Int = 512): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sampleSize = 1
            while (max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxDim * 2) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }.getOrNull()
    }
}

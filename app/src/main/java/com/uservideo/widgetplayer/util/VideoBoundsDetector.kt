package com.uservideo.widgetplayer.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * Normalized [0f..1f] rectangle representing the visible non-black content region of a video frame.
 * Used to eliminate baked-in black pillarboxes/letterboxes during playback while never cutting off
 * actual video content.
 */
data class ContentBounds(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val widthFraction: Float get() = (right - left).coerceIn(0.05f, 1f)
    val heightFraction: Float get() = (bottom - top).coerceIn(0.05f, 1f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f

    companion object {
        val FULL = ContentBounds(0f, 0f, 1f, 1f)
    }
}

object VideoBoundsDetector {
    private val cache = LruCache<String, ContentBounds>(200)

    fun getCached(videoPath: String): ContentBounds? = cache.get(videoPath)

    suspend fun detect(videoPath: String, thumbnailPath: String?): ContentBounds {
        cache.get(videoPath)?.let { return it }

        val detected = withContext(Dispatchers.IO) {
            val frames = mutableListOf<Bitmap>()
            try {
                // Sample up to 3 small frames across the video so dark scenes don't cause false crops
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(videoPath)
                    val durationMs = retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L

                    val sampleTimesUs = if (durationMs > 1200L) {
                        listOf(
                            (durationMs * 0.20 * 1000).toLong(),
                            (durationMs * 0.50 * 1000).toLong(),
                            (durationMs * 0.80 * 1000).toLong()
                        )
                    } else {
                        listOf(0L)
                    }

                    for (timeUs in sampleTimesUs) {
                        val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            retriever.getScaledFrameAtTime(
                                timeUs,
                                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                160,
                                160
                            )
                        } else {
                            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        }
                        if (bmp != null) frames.add(bmp)
                    }
                } catch (_: Exception) {
                } finally {
                    try { retriever.release() } catch (_: Exception) {}
                }

                // Fallback to thumbnail if metadata retriever returned nothing
                if (frames.isEmpty() && !thumbnailPath.isNullOrBlank()) {
                    val thumbFile = File(thumbnailPath)
                    if (thumbFile.exists()) {
                        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                        BitmapFactory.decodeFile(thumbFile.absolutePath, opts)?.let { frames.add(it) }
                    }
                }

                if (frames.isEmpty()) {
                    ContentBounds.FULL
                } else {
                    computeUnionContentBounds(frames)
                }
            } finally {
                frames.forEach { if (!it.isRecycled) it.recycle() }
            }
        }

        cache.put(videoPath, detected)
        return detected
    }

    private fun computeUnionContentBounds(frames: List<Bitmap>): ContentBounds {
        var minLeft = 1f
        var minTop = 1f
        var maxRight = 0f
        var maxBottom = 0f
        var validCount = 0

        for (raw in frames) {
            val w = raw.width
            val h = raw.height
            if (w < 16 || h < 16) continue

            val pixels = IntArray(w * h)
            raw.getPixels(pixels, 0, w, 0, 0, w, h)

            var left = 0
            while (left < w && isColumnBlack(pixels, w, h, left)) left++

            var right = w - 1
            while (right > left && isColumnBlack(pixels, w, h, right)) right--

            var top = 0
            while (top < h && isRowBlack(pixels, w, left, right, top)) top++

            var bottom = h - 1
            while (bottom > top && isRowBlack(pixels, w, left, right, bottom)) bottom--

            // Skip nearly-all-black transition frames
            val contentW = (right - left + 1).toFloat() / w
            val contentH = (bottom - top + 1).toFloat() / h
            if (contentW < 0.12f || contentH < 0.12f) continue

            validCount++
            minLeft = min(minLeft, left.toFloat() / w)
            minTop = min(minTop, top.toFloat() / h)
            maxRight = max(maxRight, (right + 1).toFloat() / w)
            maxBottom = max(maxBottom, (bottom + 1).toFloat() / h)
        }

        if (validCount == 0) return ContentBounds.FULL

        // Add tiny 0.8% safety cushion so we NEVER cut off a single edge pixel of actual content
        val safeLeft = (minLeft - 0.008f).coerceAtLeast(0f)
        val safeTop = (minTop - 0.008f).coerceAtLeast(0f)
        val safeRight = (maxRight + 0.008f).coerceAtMost(1f)
        val safeBottom = (maxBottom + 0.008f).coerceAtMost(1f)

        val hBarFraction = safeLeft + (1f - safeRight)
        val vBarFraction = safeTop + (1f - safeBottom)

        // Only apply bar removal when genuine black bars exceed 6% of a dimension
        val finalLeft = if (hBarFraction > 0.06f) safeLeft else 0f
        val finalRight = if (hBarFraction > 0.06f) safeRight else 1f
        val finalTop = if (vBarFraction > 0.06f) safeTop else 0f
        val finalBottom = if (vBarFraction > 0.06f) safeBottom else 1f

        return ContentBounds(finalLeft, finalTop, finalRight, finalBottom)
    }

    private fun isColumnBlack(pixels: IntArray, w: Int, h: Int, x: Int): Boolean {
        val step = max(1, h / 40)
        var brightPixels = 0
        var samples = 0
        var y = 0
        while (y < h) {
            val c = pixels[y * w + x]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            if (r > 22 || g > 22 || b > 22) {
                brightPixels++
            }
            samples++
            y += step
        }
        return brightPixels <= max(1, samples / 25)
    }

    private fun isRowBlack(pixels: IntArray, w: Int, left: Int, right: Int, y: Int): Boolean {
        val span = (right - left + 1).coerceAtLeast(1)
        val step = max(1, span / 40)
        var brightPixels = 0
        var samples = 0
        var x = left
        val rowOffset = y * w
        while (x <= right) {
            val c = pixels[rowOffset + x]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            if (r > 22 || g > 22 || b > 22) {
                brightPixels++
            }
            samples++
            x += step
        }
        return brightPixels <= max(1, samples / 25)
    }
}

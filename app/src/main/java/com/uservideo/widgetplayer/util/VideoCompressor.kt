package com.uservideo.widgetplayer.util

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Fast-copies already compact <=720p videos in milliseconds, and re-encodes larger
 * videos using Media3 Transformer while strictly preserving native portrait/landscape orientation.
 */
@OptIn(UnstableApi::class)
class VideoCompressor(private val context: Context) {

    companion object {
        private const val MAX_FAST_COPY_BYTES = 25L * 1024 * 1024 // 25 MB
    }

    suspend fun compress(sourceUri: Uri, outputFile: File): File {
        val analysis = analyzeVideo(sourceUri)

        // Fast-copy path: if video is already <=720p and compact MP4, skip slow re-encoding
        if (analysis.canFastCopy) {
            val copied = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(sourceUri)?.use { input ->
                        FileOutputStream(outputFile).use { output -> input.copyTo(output) }
                    }
                    outputFile.exists() && outputFile.length() > 0L
                } catch (_: Exception) {
                    false
                }
            }
            if (copied) return outputFile
        }

        return withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                val mediaItem = MediaItem.fromUri(sourceUri)

                val effectsList: List<Effect> = if (analysis.targetHeight != null) {
                    listOf(Presentation.createForHeight(analysis.targetHeight))
                } else {
                    emptyList()
                }

                val editedItem = EditedMediaItem.Builder(mediaItem)
                    .setEffects(Effects(emptyList(), effectsList))
                    .build()

                val transformer = Transformer.Builder(context)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, result: ExportResult) {
                            if (cont.isActive) cont.resume(outputFile)
                        }

                        override fun onError(
                            composition: Composition,
                            result: ExportResult,
                            exception: ExportException
                        ) {
                            if (cont.isActive) cont.resumeWithException(exception)
                        }
                    })
                    .build()

                try {
                    transformer.start(editedItem, outputFile.absolutePath)
                } catch (e: Exception) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                cont.invokeOnCancellation {
                    transformer.cancel()
                }
            }
        }
    }

    private data class VideoAnalysis(
        val canFastCopy: Boolean,
        val targetHeight: Int?
    )

    private suspend fun analyzeVideo(uri: Uri): VideoAnalysis = withContext(Dispatchers.IO) {
        val fileSizeBytes = queryFileSize(uri)
        val mimeType = context.contentResolver.getType(uri).orEmpty()
        val isMp4 = mimeType.equals("video/mp4", ignoreCase = true)

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                ?: return@withContext VideoAnalysis(canFastCopy = false, targetHeight = null)
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                ?: return@withContext VideoAnalysis(canFastCopy = false, targetHeight = null)
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()
                ?: 0

            val (effectiveW, effectiveH) = if (rotation == 90 || rotation == 270) {
                rawH to rawW
            } else {
                rawW to rawH
            }

            if (effectiveW <= 0 || effectiveH <= 0) {
                return@withContext VideoAnalysis(canFastCopy = false, targetHeight = null)
            }

            val shortSide = min(effectiveW, effectiveH)
            if (shortSide <= 720) {
                val fastCopy = isMp4 && fileSizeBytes in 1L..MAX_FAST_COPY_BYTES
                return@withContext VideoAnalysis(canFastCopy = fastCopy, targetHeight = null)
            }

            val scale = 720.0 / shortSide.toDouble()
            val scaledHeight = (effectiveH * scale).roundToInt().coerceAtLeast(2)
            val evenHeight = if (scaledHeight % 2 == 0) scaledHeight else scaledHeight - 1
            VideoAnalysis(canFastCopy = false, targetHeight = evenHeight)
        } catch (_: Exception) {
            VideoAnalysis(canFastCopy = false, targetHeight = null)
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    private fun queryFileSize(uri: Uri): Long {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0) cursor.getLong(idx) else -1L
                } else -1L
            } ?: -1L
        } catch (_: Exception) {
            -1L
        }
    }
}

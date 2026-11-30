package com.uservideo.widgetplayer.util

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Effects
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Re-encodes an uploaded video down to a phone-friendly size.
 * Media3 Transformer requires being started on a thread with a Looper
 * to receive callbacks on that same thread.
 */
@OptIn(UnstableApi::class)
class VideoCompressor(private val context: Context) {

    suspend fun compress(sourceUri: Uri, outputFile: File): File = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val mediaItem = MediaItem.fromUri(sourceUri)

            val effectsList: List<Effect> = listOf(
                Presentation.createForWidthAndHeight(
                    1280, 720, Presentation.LAYOUT_SCALE_TO_FIT
                )
            )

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

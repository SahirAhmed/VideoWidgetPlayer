package com.uservideo.widgetplayer.util

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.uservideo.widgetplayer.data.MediaEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Manages isolated per-collection storage:
 * 1) App-private per-collection directory (`filesDir/collections/collection_<id>/`) for fast playback & thumbnails.
 * 2) Dedicated device-visible local folder (`Pictures/Video Widgets/<FolderName>/` & `Movies/Video Widgets/<FolderName>/`)
 *    so each collection's chosen media is neatly separated from the main camera roll.
 *
 * Deletion strictly targets ONLY the app-created copies stored in `localFolderUris` and never touches original source URIs.
 */
class CollectionStorageManager(private val context: Context) {

    companion object {
        const val ROOT_FOLDER_NAME = "Video Widgets"
    }

    fun sanitizeFolderName(name: String, collectionId: Long): String {
        val cleaned = name
            .replace(Regex("[^a-zA-Z0-9 _-]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(40)
            .trim()
        return cleaned.ifEmpty { "Collection $collectionId" }
    }

    fun getInternalCollectionDir(collectionId: Long): File {
        val dir = File(File(context.filesDir, "collections"), "collection_$collectionId")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    suspend fun saveVideoToLocalFolder(
        sourceFile: File,
        folderName: String,
        displayName: String
    ): String? = withContext(Dispatchers.IO) {
        val baseName = displayName
            .substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9 _-]"), "_")
            .trim()
            .ifEmpty { "video_${System.currentTimeMillis()}" }
        val finalName = "${baseName}_${System.currentTimeMillis() % 10000}.mp4"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val relativePath = "${Environment.DIRECTORY_MOVIES}/$ROOT_FOLDER_NAME/$folderName"
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, finalName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, relativePath)
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext null

                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(sourceFile).use { input ->
                            input.copyTo(out)
                        }
                    } ?: run {
                        resolver.delete(uri, null, null)
                        return@withContext null
                    }
                    val finishValues = ContentValues().apply {
                        put(MediaStore.Video.Media.IS_PENDING, 0)
                    }
                    resolver.update(uri, finishValues, null, null)
                    uri.toString()
                } catch (_: Exception) {
                    try { resolver.delete(uri, null, null) } catch (_: Exception) {}
                    null
                }
            } catch (_: Exception) {
                null
            }
        } else {
            try {
                val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: return@withContext null
                val folder = File(File(baseDir, ROOT_FOLDER_NAME), folderName).apply { mkdirs() }
                val dest = File(folder, finalName)
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(dest).use { out -> input.copyTo(out) }
                }
                dest.absolutePath
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun saveImageToLocalFolder(
        sourceFile: File,
        folderName: String,
        displayName: String
    ): String? = withContext(Dispatchers.IO) {
        val baseName = displayName
            .substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9 _-]"), "_")
            .trim()
            .ifEmpty { "photo_${System.currentTimeMillis()}" }
        val finalName = "${baseName}_${System.currentTimeMillis() % 10000}.jpg"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val relativePath = "${Environment.DIRECTORY_PICTURES}/$ROOT_FOLDER_NAME/$folderName"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, finalName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext null

                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(sourceFile).use { input ->
                            input.copyTo(out)
                        }
                    } ?: run {
                        resolver.delete(uri, null, null)
                        return@withContext null
                    }
                    val finishValues = ContentValues().apply {
                        put(MediaStore.Images.Media.IS_PENDING, 0)
                    }
                    resolver.update(uri, finishValues, null, null)
                    uri.toString()
                } catch (_: Exception) {
                    try { resolver.delete(uri, null, null) } catch (_: Exception) {}
                    null
                }
            } catch (_: Exception) {
                null
            }
        } else {
            try {
                val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: return@withContext null
                val folder = File(File(baseDir, ROOT_FOLDER_NAME), folderName).apply { mkdirs() }
                val dest = File(folder, finalName)
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(dest).use { out -> input.copyTo(out) }
                }
                dest.absolutePath
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun renameLocalFolder(
        newFolderName: String,
        items: List<MediaEntity>
    ) = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext
        val resolver = context.contentResolver
        items.forEach { item ->
            val uris = item.localFolderUris?.split(";")?.filter { it.isNotBlank() } ?: return@forEach
            val baseDir = if (item.type == "VIDEO") Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
            val newRelativePath = "$baseDir/$ROOT_FOLDER_NAME/$newFolderName"
            uris.forEach { rawUri ->
                if (rawUri.startsWith("content://")) {
                    try {
                        val values = ContentValues().apply {
                            put(MediaStore.MediaColumns.RELATIVE_PATH, newRelativePath)
                        }
                        resolver.update(Uri.parse(rawUri), values, null, null)
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    /**
     * Checks whether this collection has a local folder (either tracked media entries or existing folder files).
     */
    suspend fun hasLocalCollectionFolder(
        folderName: String,
        items: List<MediaEntity>
    ): Boolean = withContext(Dispatchers.IO) {
        if (folderName.isBlank()) return@withContext false
        if (items.any { !it.localFolderUris.isNullOrBlank() }) return@withContext true

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val checks = listOf(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/$ROOT_FOLDER_NAME/$folderName/",
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MOVIES}/$ROOT_FOLDER_NAME/$folderName/"
            )
            checks.any { (uri, relPath) ->
                try {
                    resolver.query(
                        uri,
                        arrayOf(MediaStore.MediaColumns._ID),
                        "${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
                        arrayOf(relPath),
                        null
                    )?.use { it.count > 0 } == true
                } catch (_: Exception) {
                    false
                }
            }
        } else {
            val picDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                ?.let { File(File(it, ROOT_FOLDER_NAME), folderName) }
            val movDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?.let { File(File(it, ROOT_FOLDER_NAME), folderName) }
            (picDir?.exists() == true) || (movDir?.exists() == true)
        }
    }

    /**
     * Deletes ONLY the copied media files created inside this collection's dedicated local folder.
     * Never deletes or touches the user's original gallery/source files.
     */
    suspend fun deleteLocalFolderEntries(items: List<MediaEntity>) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val touchedParentDirs = mutableSetOf<File>()
        items.forEach { item ->
            val entries = item.localFolderUris?.split(";")?.filter { it.isNotBlank() } ?: return@forEach
            entries.forEach { entry ->
                try {
                    if (entry.startsWith("content://")) {
                        resolver.delete(Uri.parse(entry), null, null)
                    } else {
                        val file = File(entry)
                        file.parentFile?.let { touchedParentDirs.add(it) }
                        if (file.exists()) file.delete()
                    }
                } catch (_: Exception) {
                }
            }
        }
        touchedParentDirs.forEach { dir ->
            try {
                if (dir.exists() && dir.listFiles().isNullOrEmpty()) {
                    dir.delete()
                }
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Deletes all app-created files inside a collection's dedicated local folder and removes the folder itself
     * if empty. Original source files in the user's main gallery are never touched.
     */
    suspend fun deleteLocalCollectionFolder(
        folderName: String,
        items: List<MediaEntity>
    ) = withContext(Dispatchers.IO) {
        deleteLocalFolderEntries(items)
        if (folderName.isBlank()) return@withContext

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val targets = listOf(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/$ROOT_FOLDER_NAME/$folderName/",
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MOVIES}/$ROOT_FOLDER_NAME/$folderName/"
            )
            targets.forEach { (contentUri, relPath) ->
                try {
                    resolver.delete(
                        contentUri,
                        "${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
                        arrayOf(relPath)
                    )
                } catch (_: Exception) {
                }
            }
            // Remove empty folder shells on external storage if accessible
            listOf(Environment.DIRECTORY_PICTURES, Environment.DIRECTORY_MOVIES).forEach { dirType ->
                try {
                    @Suppress("DEPRECATION")
                    val publicRoot = Environment.getExternalStoragePublicDirectory(dirType)
                    val folder = File(File(publicRoot, ROOT_FOLDER_NAME), folderName)
                    if (folder.exists() && folder.isDirectory && folder.listFiles().isNullOrEmpty()) {
                        folder.delete()
                    }
                } catch (_: Exception) {
                }
            }
        } else {
            listOf(Environment.DIRECTORY_PICTURES, Environment.DIRECTORY_MOVIES).forEach { dirType ->
                try {
                    val baseDir = context.getExternalFilesDir(dirType) ?: return@forEach
                    val folder = File(File(baseDir, ROOT_FOLDER_NAME), folderName)
                    if (folder.exists()) {
                        folder.deleteRecursively()
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    fun deleteInternalMediaFiles(item: MediaEntity) {
        item.localFilePath?.let { try { File(it).delete() } catch (_: Exception) {} }
        item.thumbnailPath?.let { try { File(it).delete() } catch (_: Exception) {} }
        item.audioFilePath?.let { try { File(it).delete() } catch (_: Exception) {} }
        item.imagePaths?.split(";")?.forEach { try { File(it).delete() } catch (_: Exception) {} }
    }

    fun deleteInternalCollectionDir(collectionId: Long) {
        try {
            val dir = File(File(context.filesDir, "collections"), "collection_$collectionId")
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        } catch (_: Exception) {
        }
    }
}

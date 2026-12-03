package com.uservideo.widgetplayer.util

import android.content.Context
import android.content.Intent
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class AppEntry(
    val packageName: String,
    val label: String
)

/**
 * High-speed cached repository for installed launchable apps.
 * Loads lightweight package/label metadata once (and pre-warms in background),
 * while decoding app icons lazily per visible row with an in-memory LruCache.
 */
object AppListRepository {
    @Volatile
    private var cachedEntries: List<AppEntry>? = null

    private val loadMutex = Mutex()
    private val iconCache = LruCache<String, ImageBitmap>(250)

    fun getCachedApps(): List<AppEntry>? = cachedEntries

    fun getCachedIcon(packageName: String): ImageBitmap? = iconCache.get(packageName)

    suspend fun preload(context: Context) {
        if (cachedEntries == null) {
            getInstalledApps(context)
        }
    }

    suspend fun getInstalledApps(context: Context): List<AppEntry> {
        cachedEntries?.let { return it }
        return loadMutex.withLock {
            cachedEntries?.let { return@withLock it }
            val loaded = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }
                val resolveInfos = pm.queryIntentActivities(mainIntent, 0)
                val seen = HashSet<String>(resolveInfos.size)
                val result = ArrayList<AppEntry>(resolveInfos.size)
                for (info in resolveInfos) {
                    val pkg = info.activityInfo?.packageName ?: continue
                    if (seen.add(pkg)) {
                        val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                        result.add(AppEntry(packageName = pkg, label = label))
                    }
                }
                result.sortWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
                result
            }
            cachedEntries = loaded
            loaded
        }
    }

    suspend fun loadIcon(context: Context, packageName: String): ImageBitmap? {
        iconCache.get(packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                val bitmap = drawable.toBitmap(width = 72, height = 72).asImageBitmap()
                iconCache.put(packageName, bitmap)
                bitmap
            } catch (_: Exception) {
                null
            }
        }
    }
}

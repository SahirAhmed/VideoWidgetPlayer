package com.uservideo.widgetplayer

import android.Manifest
import android.app.AppOpsManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import com.github.skydoves.colorpicker.compose.HsvColorPicker
import com.github.skydoves.colorpicker.compose.rememberColorPickerController
import com.uservideo.widgetplayer.data.AppDatabase
import com.uservideo.widgetplayer.data.CollectionEntity
import com.uservideo.widgetplayer.data.MediaEntity
import com.uservideo.widgetplayer.service.AppRestrictionService
import com.uservideo.widgetplayer.util.IconRenderer
import com.uservideo.widgetplayer.util.ThemeSettings
import com.uservideo.widgetplayer.util.VideoCompressor
import com.uservideo.widgetplayer.widget.VideoWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.*
import sh.calvin.reorderable.reorderable
import java.io.File
import java.io.FileOutputStream
import java.util.Collections
import java.util.Locale
import java.util.UUID

class MainActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = AppDatabase.get(this)
        val themeSettings = ThemeSettings(this)

        setContent {
            val savedDarkMode by themeSettings.isDarkMode.collectAsState(initial = null)
            val useDarkTheme = savedDarkMode ?: isSystemInDarkTheme()
            val scope = rememberCoroutineScope()

            MaterialTheme(
                colorScheme = if (useDarkTheme) darkColorScheme() else lightColorScheme(),
                typography = Typography(
                    titleLarge = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp
                    )
                )
            ) {
                val snackbarHostState = remember { SnackbarHostState() }
                var selectedCollectionId by remember { mutableStateOf<Long?>(null) }
                var selectedMediaId by remember { mutableStateOf<Long?>(null) }
                
                var showRenameDialog by remember { mutableStateOf<CollectionEntity?>(null) }
                var showColorPickerDialog by remember { mutableStateOf<CollectionEntity?>(null) }
                var showIconPickerDialog by remember { mutableStateOf<CollectionEntity?>(null) }
                var showUploadOptions by remember { mutableStateOf<Long?>(null) }
                var showAppPickerDialog by remember { mutableStateOf<CollectionEntity?>(null) }
                var showDeleteConfirmDialog by remember { mutableStateOf<CollectionEntity?>(null) }
                
                var isUploading by remember { mutableStateOf(false) }
                var uploadProgress by remember { mutableStateOf("") }
                var expandedCollectionId by remember { mutableStateOf<Long?>(null) }

                val focusState by AppRestrictionService.focusState.collectAsState()
                
                var hasVideoPermission by remember {
                    mutableStateOf(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
                        } else {
                            ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                        }
                    )
                }

                var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(this@MainActivity)) }
                var hasUsageStats by remember { mutableStateOf(hasUsageStatsPermission()) }

                val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasVideoPermission = it }

                DisposableEffect(Unit) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            canDrawOverlays = Settings.canDrawOverlays(this@MainActivity)
                            hasUsageStats = hasUsageStatsPermission()
                        }
                    }
                    lifecycle.addObserver(observer)
                    onDispose { lifecycle.removeObserver(observer) }
                }

                LaunchedEffect(Unit) {
                    if (!hasVideoPermission) {
                        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE
                        permissionLauncher.launch(perm)
                    }
                }

                val collections by db.collectionDao().getAll().collectAsState(initial = emptyList())
                var listForReorder by remember { mutableStateOf(emptyList<CollectionEntity>()) }
                LaunchedEffect(collections) {
                    if (listForReorder.isEmpty() || listForReorder.size != collections.size) {
                        listForReorder = collections
                    }
                }

                val pickVideos = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
                    val collectionId = selectedCollectionId ?: return@rememberLauncherForActivityResult
                    if (uris.isNotEmpty()) {
                        scope.launch {
                            isUploading = true
                            try {
                                val existingItems = db.mediaDao().getForCollectionOnce(collectionId)
                                var successCount = 0
                                uris.forEachIndexed { index, uri ->
                                    val fileName = getFileName(uri) ?: "Video ${UUID.randomUUID().toString().take(4)}"
                                    uploadProgress = "Processing ${index + 1} of ${uris.size}: $fileName"
                                    if (importSingleVideo(uri, fileName, collectionId, existingItems.size + successCount, db)) successCount++
                                }
                                VideoWidget().updateAll(this@MainActivity)
                            } finally { isUploading = false; uploadProgress = "" }
                        }
                    }
                }

                val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
                    val collectionId = selectedCollectionId ?: return@rememberLauncherForActivityResult
                    if (uris.isNotEmpty()) {
                        scope.launch {
                            isUploading = true
                            uploadProgress = "Preparing image carousel..."
                            try {
                                val existingItems = db.mediaDao().getForCollectionOnce(collectionId)
                                if (importImageSet(uris, collectionId, existingItems.size, db)) snackbarHostState.showSnackbar("Carousel added")
                                VideoWidget().updateAll(this@MainActivity)
                            } finally { isUploading = false; uploadProgress = "" }
                        }
                    }
                }

                val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                    val mediaId = selectedMediaId ?: return@rememberLauncherForActivityResult
                    uri?.let {
                        scope.launch {
                            isUploading = true
                            uploadProgress = "Attaching audio..."
                            try {
                                if (attachAudioToMedia(it, mediaId, db)) snackbarHostState.showSnackbar("Audio attached")
                            } finally { isUploading = false }
                        }
                    }
                }

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = { 
                        CenterAlignedTopAppBar(
                            title = { Text("AppZero Video Widgets", style = MaterialTheme.typography.titleLarge.copy(brush = Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)))) },
                            actions = { IconButton(onClick = { scope.launch { themeSettings.setDarkMode(!useDarkTheme) } }) { Icon(if (useDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode, null) } }
                        ) 
                    },
                    floatingActionButton = {
                        ExtendedFloatingActionButton(text = { Text("New Collection") }, icon = { Icon(Icons.Default.Add, null) },
                            onClick = { 
                                scope.launch { 
                                    val currentCount = collections.size
                                    val newId = db.collectionDao().insert(CollectionEntity(name = "New Collection", color = Color(0xFFCC1D1D).toArgb(), sortOrder = currentCount, restrictionDurationMinutes = 0))
                                    showRenameDialog = db.collectionDao().getById(newId) 
                                } 
                            }
                        )
                    }
                ) { padding ->
                    Box(modifier = Modifier.fillMaxSize().padding(padding).background(MaterialTheme.colorScheme.background)) {
                        Column(Modifier.padding(16.dp)) {
                            // Focus Banner
                            AnimatedVisibility(visible = focusState != null) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("Focus: ${focusState?.collectionName}", fontWeight = FontWeight.Bold)
                                            val remaining = focusState?.remainingMillis ?: 0L
                                            val mins = (remaining / 60000)
                                            val secs = (remaining % 60000) / 1000
                                            Text(String.format(Locale.getDefault(), "Time left: %02d:%02d", mins, secs), style = MaterialTheme.typography.bodySmall)
                                        }
                                        Button(
                                            onClick = { AppRestrictionService.stopFocusMode(this@MainActivity) },
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                        ) {
                                            Text("End Early")
                                        }
                                    }
                                }
                            }

                            if (!hasVideoPermission || !canDrawOverlays || !hasUsageStats) {
                                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text("Setup Required", fontWeight = FontWeight.Bold)
                                        Text("Grant permissions for all features.", style = MaterialTheme.typography.bodySmall)
                                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (!hasVideoPermission) Button(onClick = { permissionLauncher.launch(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Media", fontSize = 12.sp) }
                                            if (!canDrawOverlays) Button(onClick = { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Overlay", fontSize = 12.sp) }
                                            if (!hasUsageStats) Button(onClick = { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Focus", fontSize = 12.sp) }
                                        }
                                    }
                                }
                            }

                            val lazyListState = rememberLazyListState()
                            val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
                                listForReorder = listForReorder.toMutableList().apply {
                                    add(to.index, removeAt(from.index))
                                }
                                scope.launch {
                                    listForReorder.forEachIndexed { index, entity ->
                                        db.collectionDao().update(entity.copy(sortOrder = index))
                                    }
                                }
                            }

                            LazyColumn(
                                state = lazyListState,
                                modifier = Modifier
                                    .weight(1f)
                                    .reorderable(reorderableState),
                                contentPadding = PaddingValues(bottom = 80.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(listForReorder, key = { it.id }) { collection ->
                                    ReorderableItem(reorderableState, key = collection.id) { isDragging ->
                                        val elevation by animateDpAsState(if (isDragging) 8.dp else 0.dp)
                                        Box(modifier = Modifier.shadow(elevation)) {
                                            CollectionItem(
                                                collection = collection,
                                                isExpanded = expandedCollectionId == collection.id,
                                                onExpandToggle = { expandedCollectionId = if (expandedCollectionId == collection.id) null else collection.id },
                                                onUploadClick = { showUploadOptions = collection.id },
                                                onAttachAudio = { mediaId -> selectedMediaId = mediaId; pickAudio.launch("audio/*") },
                                                onRemoveAudio = { mediaId ->
                                                    scope.launch {
                                                        val media = db.mediaDao().getById(mediaId)
                                                        if (media?.audioFilePath != null) {
                                                            try { File(media.audioFilePath).delete() } catch (e: Exception) {}
                                                            db.mediaDao().update(media.copy(audioFilePath = null))
                                                            snackbarHostState.showSnackbar("Audio removed")
                                                        }
                                                    }
                                                },
                                                onRename = { showRenameDialog = collection },
                                                onColorPickRequest = { showColorPickerDialog = collection },
                                                onIconPickRequest = { showIconPickerDialog = collection },
                                                onAppPickRequest = { showAppPickerDialog = collection },
                                                onDeleteRequest = { showDeleteConfirmDialog = collection },
                                                onUpdateCollection = { 
                                                    scope.launch { 
                                                        db.collectionDao().update(it)
                                                        VideoWidget().updateAll(this@MainActivity)
                                                    } 
                                                },
                                                onSaveTimer = {
                                                    scope.launch {
                                                        db.collectionDao().update(it)
                                                        VideoWidget().updateAll(this@MainActivity)
                                                        snackbarHostState.showSnackbar("Settings saved")
                                                        expandedCollectionId = null 
                                                    }
                                                },
                                                db = db,
                                                scope = scope,
                                                dragHandleModifier = Modifier.draggableHandle()
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (isUploading) {
                            Surface(modifier = Modifier.fillMaxSize(), color = Color.Black.copy(alpha = 0.7f)) {
                                Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(strokeWidth = 4.dp, color = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.height(16.dp))
                                    Text(uploadProgress, color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                if (showRenameDialog != null) {
                    RenameDialog(showRenameDialog?.name ?: "", { showRenameDialog = null }, { newName ->
                        val col = showRenameDialog ?: return@RenameDialog
                        scope.launch { db.collectionDao().update(col.copy(name = newName)); VideoWidget().updateAll(this@MainActivity); showRenameDialog = null }
                    })
                }

                if (showColorPickerDialog != null) {
                    ImprovedColorPickerDialog(Color(showColorPickerDialog?.color ?: 0xFFCC1D1D.toInt()), { showColorPickerDialog = null }, { color ->
                        val col = showColorPickerDialog ?: return@ImprovedColorPickerDialog
                        scope.launch { db.collectionDao().update(col.copy(color = color.toArgb())); VideoWidget().updateAll(this@MainActivity); showColorPickerDialog = null }
                    })
                }

                if (showIconPickerDialog != null) {
                    IconPickerDialog({ showIconPickerDialog = null }, { iconName ->
                        val col = showIconPickerDialog ?: return@IconPickerDialog
                        scope.launch { db.collectionDao().update(col.copy(iconName = iconName)); VideoWidget().updateAll(this@MainActivity); showIconPickerDialog = null }
                    })
                }

                if (showUploadOptions != null) {
                    UploadOptionsDialog({ showUploadOptions = null }, { type ->
                        selectedCollectionId = showUploadOptions; showUploadOptions = null
                        if (type == "VIDEO") pickVideos.launch("video/*") else pickImages.launch("image/*")
                    })
                }

                if (showAppPickerDialog != null) {
                    AppPickerDialog(
                        initiallySelected = showAppPickerDialog?.restrictedApps?.split(";")?.filter { it.isNotEmpty() }?.toSet() ?: emptySet(),
                        onDismiss = { showAppPickerDialog = null },
                        onConfirm = { apps ->
                            val col = showAppPickerDialog ?: return@AppPickerDialog
                            scope.launch { 
                                db.collectionDao().update(col.copy(restrictedApps = apps.joinToString(";")))
                                snackbarHostState.showSnackbar("Focus list updated")
                                showAppPickerDialog = null 
                            }
                        }
                    )
                }

                if (showDeleteConfirmDialog != null) {
                    AlertDialog(
                        onDismissRequest = { showDeleteConfirmDialog = null },
                        title = { Text("Delete Collection?") },
                        text = { Text("This will permanently remove '${showDeleteConfirmDialog?.name}' and all its media files.") },
                        confirmButton = {
                            Button(
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                onClick = {
                                    val collection = showDeleteConfirmDialog ?: return@Button
                                    scope.launch {
                                        val items = db.mediaDao().getForCollectionOnce(collection.id)
                                        items.forEach { item ->
                                            item.localFilePath?.let { try { File(it).delete() } catch (e: Exception) {} }
                                            item.thumbnailPath?.let { try { File(it).delete() } catch (e: Exception) {} }
                                            item.audioFilePath?.let { try { File(it).delete() } catch (e: Exception) {} }
                                            item.imagePaths?.split(";")?.forEach { try { File(it).delete() } catch (e: Exception) {} }
                                        }
                                        db.collectionDao().delete(collection)
                                        VideoWidget().updateAll(this@MainActivity)
                                        showDeleteConfirmDialog = null
                                        snackbarHostState.showSnackbar("Collection deleted")
                                    }
                                }
                            ) { Text("Delete") }
                        },
                        dismissButton = { OutlinedButton(onClick = { showDeleteConfirmDialog = null }) { Text("Cancel") } }
                    )
                }
            }
        }
    }

    private fun hasUsageStatsPermission(): Boolean {
        val appOps = getSystemService(APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private suspend fun importSingleVideo(uri: Uri, fileName: String, collectionId: Long, sortOrder: Int, db: AppDatabase): Boolean {
        val compressor = VideoCompressor(this)
        val outFile = File(filesDir, "video_${UUID.randomUUID()}.mp4")
        val thumbFile = File(filesDir, "thumb_${UUID.randomUUID()}.jpg")
        return try {
            val compressed = compressor.compress(uri, outFile)
            val thumbnail = generateThumbnail(uri)
            withContext(Dispatchers.IO) {
                thumbnail?.let { FileOutputStream(thumbFile).use { out -> it.compress(Bitmap.CompressFormat.JPEG, 70, out) } }
                db.mediaDao().insert(MediaEntity(collectionId = collectionId, type = "VIDEO", title = fileName, localFilePath = compressed.absolutePath, imagePaths = null, audioFilePath = null, thumbnailPath = if (thumbFile.exists()) thumbFile.absolutePath else null, sortOrder = sortOrder))
            }
            true
        } catch (e: Exception) { false }
    }

    private suspend fun importImageSet(uris: List<Uri>, collectionId: Long, sortOrder: Int, db: AppDatabase): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val savedPaths = uris.map { uri ->
                    val outFile = File(filesDir, "img_${UUID.randomUUID()}.jpg")
                    contentResolver.openInputStream(uri)?.use { input -> FileOutputStream(outFile).use { output -> input.copyTo(output) } }
                    outFile.absolutePath
                }
                if (savedPaths.isNotEmpty()) {
                    db.mediaDao().insert(MediaEntity(collectionId = collectionId, type = "IMAGE_SET", title = "Gallery (${savedPaths.size})", localFilePath = null, imagePaths = savedPaths.joinToString(";"), audioFilePath = null, thumbnailPath = savedPaths.first(), sortOrder = sortOrder))
                    true
                } else false
            } catch (e: Exception) { false }
        }
    }

    private suspend fun attachAudioToMedia(uri: Uri, mediaId: Long, db: AppDatabase): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val outFile = File(filesDir, "audio_${UUID.randomUUID()}.mp3")
                contentResolver.openInputStream(uri)?.use { input -> FileOutputStream(outFile).use { output -> input.copyTo(output) } }
                val media = db.mediaDao().getById(mediaId)
                if (media != null) {
                    db.mediaDao().update(media.copy(audioFilePath = outFile.absolutePath))
                    true
                } else false
            } catch (e: Exception) { false }
        }
    }

    private fun getFileName(uri: Uri): String? {
        val cursor = contentResolver.query(uri, null, null, null, null)
        return cursor?.use { if (it.moveToFirst()) it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null }
    }

    private suspend fun generateThumbnail(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(this@MainActivity, uri)
            retriever.getFrameAtTime(1000000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (e: Exception) { null } finally { try { retriever.release() } catch (e: Exception) {} }
    }

@Composable
fun CollectionItem(
    collection: CollectionEntity,
    isExpanded: Boolean,
    onExpandToggle: () -> Unit,
    onUploadClick: () -> Unit,
    onAttachAudio: (Long) -> Unit,
    onRemoveAudio: (Long) -> Unit,
    onRename: () -> Unit,
    onColorPickRequest: () -> Unit,
    onIconPickRequest: () -> Unit,
    onAppPickRequest: () -> Unit,
    onDeleteRequest: () -> Unit,
    onUpdateCollection: (CollectionEntity) -> Unit,
    onSaveTimer: (CollectionEntity) -> Unit,
    db: AppDatabase,
    scope: CoroutineScope,
    dragHandleModifier: Modifier = Modifier
) {
    val itemsFlow = db.mediaDao().getForCollection(collection.id)
    val items by itemsFlow.collectAsState(initial = emptyList())
    var mediaForReorder by remember { mutableStateOf(emptyList<MediaEntity>()) }
    LaunchedEffect(items) { mediaForReorder = items }

    val collectionColor = Color(collection.color)

    Card(modifier = Modifier.fillMaxWidth().border(1.dp, collectionColor.copy(alpha = 0.3f), RoundedCornerShape(16.dp)), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column {
            ListItem(
                headlineContent = { Text(collection.name, fontWeight = FontWeight.Bold) },
                supportingContent = { 
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${items.size} media • ${if (collection.isRandomOrder) "Shuffle" else "In Order"}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (collection.isRestrictionEnabled) {
                            Spacer(Modifier.width(8.dp))
                            Surface(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), shape = RoundedCornerShape(4.dp)) {
                                Text("FOCUS ON", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary), modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                            }
                        }
                    }
                },
                leadingContent = { 
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // DRAG HANDLE for Collections
                        Icon(
                            Icons.Default.Menu, 
                            null, 
                            modifier = dragHandleModifier.size(24.dp).padding(end = 8.dp), 
                            tint = MaterialTheme.colorScheme.outline
                        )
                        Surface(modifier = Modifier.size(44.dp).clip(CircleShape).clickable { onIconPickRequest() }, color = collectionColor.copy(alpha = 0.15f), shape = CircleShape, border = BorderStroke(2.dp, collectionColor.copy(alpha = 0.5f))) { Box(contentAlignment = Alignment.Center) { Icon(painterResource(IconRenderer.getDrawableIdForIcon(collection.iconName)), null, tint = collectionColor, modifier = Modifier.size(22.dp)) } } 
                    }
                },
                trailingContent = { IconButton(onClick = onExpandToggle) { Icon(if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null) } }
            )
            
            AnimatedVisibility(visible = isExpanded, enter = expandVertically(), exit = shrinkVertically()) {
                Column(Modifier.padding(16.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onColorPickRequest, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = collectionColor)) { Text("Color", fontSize = 12.sp) }
                        if (collection.isRestrictionEnabled) {
                            OutlinedButton(onClick = onAppPickRequest, modifier = Modifier.weight(1f)) { Text("Focus List", fontSize = 12.sp) }
                        }
                    }
                    
                    if (collection.isRestrictionEnabled) {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.3f)), modifier = Modifier.padding(top = 8.dp).fillMaxWidth()) {
                            Column(Modifier.padding(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.LockClock, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Focus Mode Active: ${collection.restrictionDurationMinutes}m", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 16.dp)) {
                        Text("Shuffle Playback", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = collection.isRandomOrder, onCheckedChange = { onUpdateCollection(collection.copy(isRandomOrder = it)) })
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Enable Focus Mode", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = collection.isRestrictionEnabled, onCheckedChange = { onUpdateCollection(collection.copy(isRestrictionEnabled = it)) })
                    }
                    
                    if (collection.isRestrictionEnabled) {
                        var timerInput by remember { mutableStateOf(collection.restrictionDurationMinutes.toString()) }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                            OutlinedTextField(
                                value = if (timerInput == "0") "" else timerInput,
                                onValueChange = { 
                                    if (it.length <= 2) {
                                        val mins = it.toIntOrNull() ?: 0
                                        if (mins <= 10) timerInput = it
                                    } else if (it.isEmpty()) {
                                        timerInput = "0"
                                    }
                                },
                                label = { Text("Timer (minutes)") },
                                placeholder = { Text("0") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            Spacer(Modifier.width(8.dp))
                            IconButton(onClick = { 
                                val mins = timerInput.toIntOrNull()?.coerceIn(0, 10) ?: 0
                                onSaveTimer(collection.copy(restrictionDurationMinutes = mins))
                            }) {
                                Icon(Icons.Default.Save, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    Button(onClick = onDeleteRequest, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Icon(Icons.Default.Delete, null); Spacer(Modifier.width(8.dp)); Text("Delete Collection") }
                    HorizontalDivider(Modifier.padding(vertical = 16.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Button(onClick = onUploadClick, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.AddPhotoAlternate, null); Spacer(Modifier.width(8.dp)); Text("Add Media Content") }
                    
                    val mediaListState = rememberLazyListState()
                    val reorderableMediaState = rememberReorderableLazyListState(mediaListState) { from, to ->
                        mediaForReorder = mediaForReorder.toMutableList().apply {
                            add(to.index, removeAt(from.index))
                        }
                        scope.launch {
                            mediaForReorder.forEachIndexed { idx, media ->
                                db.mediaDao().update(media.copy(sortOrder = idx))
                            }
                        }
                    }

                    LazyColumn(
                        state = mediaListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                            .reorderable(reorderableMediaState),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(mediaForReorder, key = { it.id }) { item ->
                            ReorderableItem(reorderableMediaState, key = item.id) { isDragging ->
                        val elevation by animateDpAsState(if (isDragging) 4.dp else 0.dp)
                        Box(modifier = Modifier.shadow(elevation).background(MaterialTheme.colorScheme.surface)) {
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                // DRAG HANDLE for Media
                                Icon(Icons.Default.Menu, null, modifier = Modifier.draggableHandle().size(32.dp).padding(horizontal = 4.dp), tint = MaterialTheme.colorScheme.outlineVariant)
                                
                                AsyncImage(model = item.thumbnailPath, contentDescription = null, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                    if (item.type == "IMAGE_SET") {
                                        Text(if (item.audioFilePath != null) "✓ Audio attached" else "No audio", style = MaterialTheme.typography.labelSmall, color = if (item.audioFilePath != null) Color(0xFF4CAF50) else Color.Gray)
                                    }
                                }
                                if (item.type == "IMAGE_SET") {
                                    if (item.audioFilePath == null) {
                                        IconButton(onClick = { onAttachAudio(item.id) }) { Icon(Icons.Default.MusicNote, null, Modifier.size(18.dp)) }
                                    } else {
                                        IconButton(onClick = { onRemoveAudio(item.id) }) { Icon(Icons.Default.MusicOff, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error) }
                                    }
                                }
                                IconButton(onClick = { scope.launch { item.localFilePath?.let { try { File(it).delete() } catch (e: Exception) {} }; item.thumbnailPath?.let { try { File(it).delete() } catch (e: Exception) {} }; item.audioFilePath?.let { try { File(it).delete() } catch (e: Exception) {} }; item.imagePaths?.split(";")?.forEach { try { File(it).delete() } catch (e: Exception) {} }; db.mediaDao().delete(item) } }) { Icon(Icons.Default.Close, null, Modifier.size(18.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }
}
}

data class AppInfoUi(val packageName: String, val label: String, val icon: Bitmap)

@Composable
fun AppPickerDialog(initiallySelected: Set<String>, onDismiss: () -> Unit, onConfirm: (Set<String>) -> Unit) {
    val context = LocalContext.current
    val pm = context.packageManager
    var apps by remember { mutableStateOf(emptyList<AppInfoUi>()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val mainIntent = Intent(Intent.ACTION_MAIN, null)
            mainIntent.addCategory(Intent.CATEGORY_LAUNCHER)
            val launchableApps = pm.queryIntentActivities(mainIntent, 0)
            
            apps = launchableApps.map { resolveInfo ->
                val appInfo = resolveInfo.activityInfo.applicationInfo
                AppInfoUi(
                    packageName = appInfo.packageName,
                    label = resolveInfo.loadLabel(pm).toString(),
                    icon = resolveInfo.loadIcon(pm).toBitmap(width = 100, height = 100)
                )
            }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
            isLoading = false
        }
    }

    var selectedApps by remember { mutableStateOf(initiallySelected) }
    
    Dialog(onDismissRequest = onDismiss) {
        Card(modifier = Modifier.fillMaxWidth().height(550.dp).padding(16.dp), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(20.dp)) {
                Text("Restrict Apps", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Selected apps will be blocked during Focus Mode.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(16.dp))
                
                if (isLoading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    LazyColumn(Modifier.weight(1f)) {
                        items(apps) { app ->
                            Row(Modifier.fillMaxWidth().clickable { selectedApps = if (selectedApps.contains(app.packageName)) selectedApps - app.packageName else selectedApps + app.packageName }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Image(bitmap = app.icon.asImageBitmap(), contentDescription = null, modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)))
                                Spacer(Modifier.width(12.dp))
                                Text(app.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Checkbox(checked = selectedApps.contains(app.packageName), onCheckedChange = null)
                            }
                        }
                    }
                }
                Row(Modifier.padding(top = 16.dp).align(Alignment.End)) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Button(onClick = { onConfirm(selectedApps) }) { Text("Save Selection") }
                }
            }
        }
    }
}

@Composable
fun ImprovedColorPickerDialog(initialColor: Color, onDismiss: () -> Unit, onConfirm: (Color) -> Unit) {
    val controller = rememberColorPickerController()
    var selectedColor by remember { mutableStateOf(initialColor) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(modifier = Modifier.fillMaxWidth(0.92f).padding(16.dp), shape = RoundedCornerShape(24.dp), elevation = CardDefaults.cardElevation(8.dp)) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Vibrant Themes", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(24.dp))
                HsvColorPicker(modifier = Modifier.fillMaxWidth().height(280.dp), controller = controller, onColorChanged = { selectedColor = it.color }, initialColor = initialColor)
                Spacer(Modifier.height(24.dp))
                Surface(modifier = Modifier.fillMaxWidth().height(60.dp), shape = RoundedCornerShape(12.dp), color = selectedColor, border = BorderStroke(2.dp, Color.White.copy(0.3f))) { Box(contentAlignment = Alignment.Center) { Text("Color Preview", color = if (selectedColor.luminance() > 0.5f) Color.Black else Color.White, fontWeight = FontWeight.Bold) } }
                Spacer(Modifier.height(24.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancel") }; Button(onClick = { onConfirm(selectedColor) }, modifier = Modifier.weight(1f)) { Text("Apply") } }
            }
        }
    }
}

fun Color.luminance(): Float = 0.299f * red + 0.587f * green + 0.114f * blue

@Composable
fun UploadOptionsDialog(onDismiss: () -> Unit, onOptionSelected: (String) -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add Media", fontWeight = FontWeight.Bold) }, text = { Text("Upload a video or create a photo carousel slide.") }, confirmButton = { Button(onClick = { onOptionSelected("VIDEO") }) { Text("Video") } }, dismissButton = { FilledTonalButton(onClick = { onOptionSelected("IMAGE_SET") }) { Text("Photo Carousel") } })
}

@Composable
fun IconPickerDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val icons = listOf("Favorite", "Star", "Home", "Work", "School", "Pets", "ShoppingBag", "Restaurant", "DirectionsCar", "Flight", "FitnessCenter", "MusicNote", "Movie", "CameraAlt", "Brush", "Nature", "BeachAccess", "WbSunny", "Celebration", "Cake", "Group", "Person", "Settings", "Build", "AutoStories", "Public", "EmojiEvents", "Gamepad", "LocalLibrary", "Coffee")
    Dialog(onDismissRequest = onDismiss) {
        Card(modifier = Modifier.fillMaxWidth().height(480.dp).padding(16.dp), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(20.dp)) {
                Text("Pick an Icon", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                LazyVerticalGrid(columns = GridCells.Adaptive(60.dp), modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(icons) { name -> Surface(onClick = { onConfirm(name) }, modifier = Modifier.aspectRatio(1f), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(0.4f)) { Box(contentAlignment = Alignment.Center) { Icon(painterResource(IconRenderer.getDrawableIdForIcon(name)), null, modifier = Modifier.size(28.dp)) } } } }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End).padding(top = 16.dp)) { Text("Close") }
            }
        }
    }
}

@Composable
fun RenameDialog(initialName: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initialName) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Rename") }, text = { TextField(value = text, onValueChange = { text = it }, singleLine = true, shape = RoundedCornerShape(12.dp)) }, confirmButton = { Button(onClick = { onConfirm(text) }) { Text("Save") } })
}
}
}

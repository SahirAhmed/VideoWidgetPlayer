package com.uservideo.widgetplayer

import android.Manifest
import android.app.AppOpsManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.uservideo.widgetplayer.data.AppDatabase
import com.uservideo.widgetplayer.data.CollectionEntity
import com.uservideo.widgetplayer.data.MediaEntity
import com.uservideo.widgetplayer.service.AppRestrictionService
import com.uservideo.widgetplayer.ui.components.AppPickerDialog
import com.uservideo.widgetplayer.ui.components.CollectionItem
import com.uservideo.widgetplayer.ui.components.DeleteCollectionDialog
import com.uservideo.widgetplayer.ui.components.IconPickerDialog
import com.uservideo.widgetplayer.ui.components.ImprovedColorPickerDialog
import com.uservideo.widgetplayer.ui.components.RemoveMediaDialog
import com.uservideo.widgetplayer.ui.components.RenameDialog
import com.uservideo.widgetplayer.ui.components.SupportScreen
import com.uservideo.widgetplayer.ui.components.UploadOptionsDialog
import com.uservideo.widgetplayer.ui.theme.JetBrainsMonoFontFamily
import com.uservideo.widgetplayer.ui.theme.VideoWidgetsTheme
import com.uservideo.widgetplayer.util.AppListRepository
import com.uservideo.widgetplayer.util.CollectionStorageManager
import com.uservideo.widgetplayer.util.ThemeSettings
import com.uservideo.widgetplayer.util.VideoCompressor
import com.uservideo.widgetplayer.widget.VideoWidget
import com.uservideo.widgetplayer.widget.VideoWidgetReceiver
import com.uservideo.widgetplayer.widget.WidgetPinReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = AppDatabase.get(this)
        val themeSettings = ThemeSettings(this)
        val storageManager = CollectionStorageManager(this)

        setContent {
            val savedDarkMode by themeSettings.isDarkMode.collectAsState(initial = null)
            val useDarkTheme = savedDarkMode ?: isSystemInDarkTheme()
            val scope = rememberCoroutineScope()

            LaunchedEffect(useDarkTheme) {
                val barStyle = if (useDarkTheme) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            VideoWidgetsTheme(darkTheme = useDarkTheme) {
                val snackbarHostState = remember { SnackbarHostState() }
                var selectedCollectionId by remember { mutableStateOf<Long?>(null) }
                var selectedMediaId by remember { mutableStateOf<Long?>(null) }

                var showRenameDialog by remember { mutableStateOf<CollectionEntity?>(null) }
                var showColorPickerDialog by remember { mutableStateOf<CollectionEntity?>(null) }
                var showIconPickerDialog by remember { mutableStateOf<CollectionEntity?>(null) }
                var showUploadOptions by remember { mutableStateOf<Long?>(null) }
                var showAppPickerDialog by remember { mutableStateOf<CollectionEntity?>(null) }
                var showDeleteConfirmDialog by remember { mutableStateOf<CollectionEntity?>(null) }
                var deleteDialogHasLocalMedia by remember { mutableStateOf(false) }
                var pendingRemoveMedia by remember { mutableStateOf<Pair<CollectionEntity, MediaEntity>?>(null) }

                var isUploading by remember { mutableStateOf(false) }
                var uploadProgress by remember { mutableStateOf("") }
                var expandedCollectionId by remember { mutableStateOf<Long?>(null) }
                var showSupportScreen by remember { mutableStateOf(false) }

                var hasVideoPermission by remember {
                    mutableStateOf(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.READ_MEDIA_VIDEO
                            ) == PackageManager.PERMISSION_GRANTED
                        } else {
                            ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.READ_EXTERNAL_STORAGE
                            ) == PackageManager.PERMISSION_GRANTED
                        }
                    )
                }

                var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(this@MainActivity)) }
                var hasUsageStats by remember { mutableStateOf(hasUsageStatsPermission()) }

                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { hasVideoPermission = it }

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
                        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Manifest.permission.READ_MEDIA_VIDEO
                        } else {
                            Manifest.permission.READ_EXTERNAL_STORAGE
                        }
                        permissionLauncher.launch(perm)
                    }
                    // Refresh placed home-screen widgets & pre-warm app labels in background
                    runCatching { VideoWidget().updateAll(this@MainActivity) }
                    delay(350)
                    AppListRepository.preload(applicationContext)
                }

                val collections by db.collectionDao().getAll().collectAsState(initial = emptyList())
                var listForReorder by remember { mutableStateOf(emptyList<CollectionEntity>()) }
                LaunchedEffect(collections) {
                    listForReorder = collections
                }

                val createNewCollection: () -> Unit = {
                    scope.launch {
                        val currentCount = collections.size
                        val defaultColor = Color(0xFFFFFFFF).toArgb()
                        val newId = db.collectionDao().insert(
                            CollectionEntity(
                                name = "New Collection",
                                color = defaultColor,
                                sortOrder = currentCount,
                                restrictionDurationMinutes = 0
                            )
                        )
                        showRenameDialog = db.collectionDao().getById(newId)
                    }
                }

                val pickVideos = rememberLauncherForActivityResult(
                    ActivityResultContracts.GetMultipleContents()
                ) { uris ->
                    val collectionId = selectedCollectionId ?: return@rememberLauncherForActivityResult
                    if (uris.isNotEmpty()) {
                        scope.launch {
                            isUploading = true
                            try {
                                val existingItems = db.mediaDao().getForCollectionOnce(collectionId)
                                var successCount = 0
                                uris.forEachIndexed { index, uri ->
                                    val fileName = getFileName(uri) ?: "Video ${UUID.randomUUID().toString().take(4)}"
                                    uploadProgress = "Processing ${index + 1}/${uris.size} · $fileName"
                                    if (importSingleVideo(uri, fileName, collectionId, existingItems.size + successCount, db, storageManager)) {
                                        successCount++
                                    }
                                }
                                if (successCount > 0) {
                                    val folder = db.collectionDao().getById(collectionId)?.folderName.orEmpty()
                                    val msg = if (folder.isNotBlank()) "Saved to Video Widgets/$folder" else "Video added"
                                    snackbarHostState.showSnackbar(msg)
                                }
                                VideoWidget().updateAll(this@MainActivity)
                            } finally {
                                isUploading = false
                                uploadProgress = ""
                            }
                        }
                    }
                }

                val pickImages = rememberLauncherForActivityResult(
                    ActivityResultContracts.GetMultipleContents()
                ) { uris ->
                    val collectionId = selectedCollectionId ?: return@rememberLauncherForActivityResult
                    if (uris.isNotEmpty()) {
                        scope.launch {
                            isUploading = true
                            uploadProgress = "Preparing photo carousel..."
                            try {
                                val existingItems = db.mediaDao().getForCollectionOnce(collectionId)
                                if (importImageSet(uris, collectionId, existingItems.size, db, storageManager)) {
                                    val folder = db.collectionDao().getById(collectionId)?.folderName.orEmpty()
                                    val msg = if (folder.isNotBlank()) "Saved to Video Widgets/$folder" else "Carousel added"
                                    snackbarHostState.showSnackbar(msg)
                                }
                                VideoWidget().updateAll(this@MainActivity)
                            } finally {
                                isUploading = false
                                uploadProgress = ""
                            }
                        }
                    }
                }

                val pickAudio = rememberLauncherForActivityResult(
                    ActivityResultContracts.GetContent()
                ) { uri ->
                    val mediaId = selectedMediaId ?: return@rememberLauncherForActivityResult
                    uri?.let {
                        scope.launch {
                            isUploading = true
                            uploadProgress = "Attaching audio..."
                            try {
                                if (attachAudioToMedia(it, mediaId, db, storageManager)) {
                                    snackbarHostState.showSnackbar("Audio attached")
                                }
                            } finally {
                                isUploading = false
                                uploadProgress = ""
                            }
                        }
                    }
                }

                if (showSupportScreen) {
                    SupportScreen(
                        onBack = { showSupportScreen = false }
                    )
                } else {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = {
                        SnackbarHost(snackbarHostState) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = MaterialTheme.colorScheme.inverseSurface,
                                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                                shape = RoundedCornerShape(14.dp)
                            )
                        }
                    },
                    topBar = {
                        MinimalHeaderBar(
                            title = stringResource(R.string.app_name),
                            collectionCount = collections.size,
                            useDarkTheme = useDarkTheme,
                            onOpenSupport = { showSupportScreen = true },
                            onToggleTheme = { scope.launch { themeSettings.setDarkMode(!useDarkTheme) } }
                        )
                    },
                    floatingActionButton = {
                        if (listForReorder.isNotEmpty()) {
                            ExtendedFloatingActionButton(
                                onClick = createNewCollection,
                                shape = CircleShape,
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                elevation = FloatingActionButtonDefaults.elevation(
                                    defaultElevation = 2.dp,
                                    pressedElevation = 4.dp
                                ),
                                modifier = Modifier.testTag("new_collection_fab"),
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                text = {
                                    Text(
                                        text = "New Collection",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            )
                        }
                    }
                ) { padding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 600.dp)
                                .padding(horizontal = 16.dp)
                        ) {
                            // Active Focus Mode Banner (isolated composable so timer ticks never recompose the collections list)
                            FocusStatusBanner(
                                onEndEarly = { AppRestrictionService.stopFocusMode(this@MainActivity) }
                            )

                            // Permissions Checklist Card
                            if (!hasVideoPermission || !canDrawOverlays || !hasUsageStats) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 16.dp),
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "SETUP PERMISSIONS",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "OPTIONAL",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "Enable access for imports, popup overlays, and Focus Mode.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.height(12.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            if (!hasVideoPermission) {
                                                PermissionPill(
                                                    icon = Icons.Outlined.PermMedia,
                                                    label = "Media",
                                                    tag = "permission_media_button",
                                                    modifier = Modifier.weight(1f),
                                                    onClick = {
                                                        permissionLauncher.launch(
                                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                                Manifest.permission.READ_MEDIA_VIDEO
                                                            } else {
                                                                Manifest.permission.READ_EXTERNAL_STORAGE
                                                            }
                                                        )
                                                    }
                                                )
                                            }
                                            if (!canDrawOverlays) {
                                                PermissionPill(
                                                    icon = Icons.Outlined.Layers,
                                                    label = "Overlay",
                                                    tag = "permission_overlay_button",
                                                    modifier = Modifier.weight(1f),
                                                    onClick = {
                                                        startActivity(
                                                            Intent(
                                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                                Uri.parse("package:$packageName")
                                                            )
                                                        )
                                                    }
                                                )
                                            }
                                            if (!hasUsageStats) {
                                                PermissionPill(
                                                    icon = Icons.Outlined.Lock,
                                                    label = "Focus",
                                                    tag = "permission_focus_button",
                                                    modifier = Modifier.weight(1f),
                                                    onClick = {
                                                        startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Collections List or Minimalist Empty State
                            if (listForReorder.isEmpty()) {
                                EmptyCollectionsState(
                                    onCreateClick = createNewCollection,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                            } else {
                                val lazyListState = rememberLazyListState()
                                val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
                                    listForReorder = listForReorder.toMutableList().apply {
                                        add(to.index, removeAt(from.index))
                                    }
                                }

                                LazyColumn(
                                    state = lazyListState,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(listForReorder, key = { it.id }) { collection ->
                                        ReorderableItem(reorderableState, key = collection.id) { isDragging ->
                                            val elevation by animateDpAsState(
                                                targetValue = if (isDragging) 10.dp else 0.dp,
                                                label = "collection_drag_elevation"
                                            )
                                            Box(
                                                modifier = Modifier.shadow(
                                                    elevation = elevation,
                                                    shape = RoundedCornerShape(20.dp)
                                                )
                                            ) {
                                                CollectionItem(
                                                    collection = collection,
                                                    isExpanded = expandedCollectionId == collection.id,
                                                    isDragging = isDragging,
                                                    onExpandToggle = {
                                                        expandedCollectionId = if (expandedCollectionId == collection.id) {
                                                            null
                                                        } else {
                                                            collection.id
                                                        }
                                                    },
                                                    onUploadClick = { showUploadOptions = collection.id },
                                                    onAttachAudio = { mediaId ->
                                                        selectedMediaId = mediaId
                                                        pickAudio.launch("audio/*")
                                                    },
                                                    onRemoveAudio = { mediaId ->
                                                        scope.launch {
                                                            val media = db.mediaDao().getById(mediaId)
                                                            if (media?.audioFilePath != null) {
                                                                try { File(media.audioFilePath).delete() } catch (_: Exception) {}
                                                                db.mediaDao().update(media.copy(audioFilePath = null))
                                                                snackbarHostState.showSnackbar("Audio removed")
                                                            }
                                                        }
                                                    },
                                                    onRename = { showRenameDialog = collection },
                                                    onColorPickRequest = { showColorPickerDialog = collection },
                                                    onIconPickRequest = { showIconPickerDialog = collection },
                                                    onAppPickRequest = { showAppPickerDialog = collection },
                                                    onPinWidgetRequest = {
                                                        val pinned = pinCollectionWidget(collection)
                                                        if (!pinned) {
                                                            scope.launch {
                                                                snackbarHostState.showSnackbar(
                                                                    "Long-press your home screen → Widgets → Video Widgets to add"
                                                                )
                                                            }
                                                        }
                                                    },
                                                    onDeleteRequest = {
                                                        scope.launch {
                                                            val items = db.mediaDao().getForCollectionOnce(collection.id)
                                                            deleteDialogHasLocalMedia = storageManager.hasLocalCollectionFolder(
                                                                collection.folderName,
                                                                items
                                                            )
                                                            showDeleteConfirmDialog = collection
                                                        }
                                                    },
                                                    onDeleteMediaItem = { mediaItem ->
                                                        pendingRemoveMedia = collection to mediaItem
                                                    },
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
                                                            snackbarHostState.showSnackbar("Timer saved")
                                                            expandedCollectionId = null
                                                        }
                                                    },
                                                    db = db,
                                                    scope = scope,
                                                    dragHandleModifier = Modifier.draggableHandle(
                                                        onDragStopped = {
                                                            val snapshot = listForReorder.mapIndexed { index, entity ->
                                                                entity.copy(sortOrder = index)
                                                            }
                                                            scope.launch {
                                                                db.collectionDao().updateAll(snapshot)
                                                            }
                                                        }
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (isUploading) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = Color.Black.copy(alpha = 0.78f)
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(32.dp)
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.5.dp,
                                        color = Color.White,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Spacer(Modifier.height(18.dp))
                                    Text(
                                        text = uploadProgress.ifEmpty { "Importing..." },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }

                showRenameDialog?.let { target ->
                    RenameDialog(
                        initialName = target.name,
                        onDismiss = { showRenameDialog = null },
                        onConfirm = { newName ->
                            scope.launch {
                                val updatedFolderName = if (target.folderName.isNotBlank()) {
                                    val newFolder = storageManager.sanitizeFolderName(newName, target.id)
                                    if (newFolder != target.folderName) {
                                        val existingItems = db.mediaDao().getForCollectionOnce(target.id)
                                        storageManager.renameLocalFolder(newFolder, existingItems)
                                    }
                                    newFolder
                                } else {
                                    target.folderName
                                }
                                db.collectionDao().update(target.copy(name = newName, folderName = updatedFolderName))
                                VideoWidget().updateAll(this@MainActivity)
                                showRenameDialog = null
                            }
                        }
                    )
                }

                showColorPickerDialog?.let { target ->
                    ImprovedColorPickerDialog(
                        initialColor = Color(target.color),
                        iconName = target.iconName,
                        collectionName = target.name,
                        onDismiss = { showColorPickerDialog = null },
                        onConfirm = { color ->
                            scope.launch {
                                db.collectionDao().update(target.copy(color = color.toArgb()))
                                VideoWidget().updateAll(this@MainActivity)
                                showColorPickerDialog = null
                            }
                        }
                    )
                }

                showIconPickerDialog?.let { target ->
                    IconPickerDialog(
                        currentIcon = target.iconName,
                        onDismiss = { showIconPickerDialog = null },
                        onConfirm = { iconName ->
                            scope.launch {
                                db.collectionDao().update(target.copy(iconName = iconName))
                                VideoWidget().updateAll(this@MainActivity)
                                showIconPickerDialog = null
                            }
                        }
                    )
                }

                showUploadOptions?.let { colId ->
                    UploadOptionsDialog(
                        onDismiss = { showUploadOptions = null },
                        onOptionSelected = { type ->
                            selectedCollectionId = colId
                            showUploadOptions = null
                            if (type == "VIDEO") pickVideos.launch("video/*") else pickImages.launch("image/*")
                        }
                    )
                }

                showAppPickerDialog?.let { target ->
                    AppPickerDialog(
                        initiallySelected = target.restrictedApps
                            .split(";")
                            .filter { it.isNotEmpty() }
                            .toSet(),
                        onDismiss = { showAppPickerDialog = null },
                        onConfirm = { apps ->
                            scope.launch {
                                db.collectionDao().update(target.copy(restrictedApps = apps.joinToString(";")))
                                snackbarHostState.showSnackbar("Focus list updated")
                                showAppPickerDialog = null
                            }
                        }
                    )
                }

                showDeleteConfirmDialog?.let { target ->
                    DeleteCollectionDialog(
                        collectionName = target.name,
                        folderName = target.folderName,
                        hasLocalFolderMedia = deleteDialogHasLocalMedia,
                        onDismiss = { showDeleteConfirmDialog = null },
                        onConfirm = { deleteLocalFolderMedia ->
                            scope.launch {
                                val items = db.mediaDao().getForCollectionOnce(target.id)
                                items.forEach { item ->
                                    storageManager.deleteInternalMediaFiles(item)
                                }
                                storageManager.deleteInternalCollectionDir(target.id)
                                if (deleteLocalFolderMedia) {
                                    storageManager.deleteLocalCollectionFolder(target.folderName, items)
                                }
                                db.collectionDao().delete(target)
                                VideoWidget().updateAll(this@MainActivity)
                                showDeleteConfirmDialog = null
                                val message = when {
                                    deleteLocalFolderMedia -> "Collection and local folder deleted"
                                    deleteDialogHasLocalMedia -> "Collection deleted · local folder kept"
                                    else -> "Collection deleted"
                                }
                                snackbarHostState.showSnackbar(message)
                            }
                        }
                    )
                }

                pendingRemoveMedia?.let { (collection, mediaItem) ->
                    val hasLocalCopy = !mediaItem.localFolderUris.isNullOrBlank()
                    RemoveMediaDialog(
                        mediaTitle = mediaItem.title,
                        collectionName = collection.name,
                        folderName = collection.folderName,
                        isImageSet = mediaItem.type == "IMAGE_SET",
                        hasLocalFolderCopy = hasLocalCopy,
                        onDismiss = { pendingRemoveMedia = null },
                        onConfirm = {
                            scope.launch {
                                storageManager.deleteInternalMediaFiles(mediaItem)
                                storageManager.deleteLocalFolderEntries(listOf(mediaItem))
                                db.mediaDao().delete(mediaItem)
                                VideoWidget().updateAll(this@MainActivity)
                                pendingRemoveMedia = null
                                val message = if (hasLocalCopy) {
                                    "Media removed and deleted from local folder"
                                } else {
                                    "Media removed"
                                }
                                snackbarHostState.showSnackbar(message)
                            }
                        }
                    )
                }
                }
            }
        }
    }

    private fun pinCollectionWidget(collection: CollectionEntity): Boolean {
        val appWidgetManager = AppWidgetManager.getInstance(this)
        if (!appWidgetManager.isRequestPinAppWidgetSupported) {
            return false
        }
        val provider = ComponentName(this, VideoWidgetReceiver::class.java)
        val callbackIntent = Intent(this, WidgetPinReceiver::class.java).apply {
            putExtra(WidgetPinReceiver.EXTRA_COLLECTION_ID, collection.id)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val successCallback = PendingIntent.getBroadcast(
            this,
            collection.id.toInt(),
            callbackIntent,
            flags
        )
        return appWidgetManager.requestPinAppWidget(provider, null, successCallback)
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

    private suspend fun ensureCollectionFolderName(
        collectionId: Long,
        db: AppDatabase,
        storageManager: CollectionStorageManager
    ): String {
        val collection = db.collectionDao().getById(collectionId) ?: return "Collection $collectionId"
        if (collection.folderName.isNotBlank()) return collection.folderName
        val generated = storageManager.sanitizeFolderName(collection.name, collection.id)
        db.collectionDao().update(collection.copy(folderName = generated))
        return generated
    }

    private suspend fun importSingleVideo(
        uri: Uri,
        fileName: String,
        collectionId: Long,
        sortOrder: Int,
        db: AppDatabase,
        storageManager: CollectionStorageManager
    ): Boolean {
        val compressor = VideoCompressor(this)
        val collectionDir = storageManager.getInternalCollectionDir(collectionId)
        val outFile = File(collectionDir, "video_${UUID.randomUUID()}.mp4")
        val thumbFile = File(collectionDir, "thumb_${UUID.randomUUID()}.jpg")
        return try {
            val folderName = ensureCollectionFolderName(collectionId, db, storageManager)
            val compressed = compressor.compress(uri, outFile)
            val thumbnail = generateThumbnail(uri)
            val exportedUri = storageManager.saveVideoToLocalFolder(compressed, folderName, fileName)
            withContext(Dispatchers.IO) {
                thumbnail?.let {
                    FileOutputStream(thumbFile).use { out -> it.compress(Bitmap.CompressFormat.JPEG, 70, out) }
                }
                db.mediaDao().insert(
                    MediaEntity(
                        collectionId = collectionId,
                        type = "VIDEO",
                        title = fileName,
                        localFilePath = compressed.absolutePath,
                        imagePaths = null,
                        audioFilePath = null,
                        thumbnailPath = if (thumbFile.exists()) thumbFile.absolutePath else null,
                        sortOrder = sortOrder,
                        localFolderUris = exportedUri
                    )
                )
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun importImageSet(
        uris: List<Uri>,
        collectionId: Long,
        sortOrder: Int,
        db: AppDatabase,
        storageManager: CollectionStorageManager
    ): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val folderName = ensureCollectionFolderName(collectionId, db, storageManager)
                val collectionDir = storageManager.getInternalCollectionDir(collectionId)
                val savedPaths = mutableListOf<String>()
                val exportedUris = mutableListOf<String>()

                uris.forEachIndexed { index, uri ->
                    val outFile = File(collectionDir, "img_${UUID.randomUUID()}.jpg")
                    contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(outFile).use { output -> input.copyTo(output) }
                    }
                    if (outFile.exists()) {
                        savedPaths.add(outFile.absolutePath)
                        val displayName = getFileName(uri) ?: "photo_${index + 1}.jpg"
                        storageManager.saveImageToLocalFolder(outFile, folderName, displayName)?.let {
                            exportedUris.add(it)
                        }
                    }
                }
                if (savedPaths.isNotEmpty()) {
                    db.mediaDao().insert(
                        MediaEntity(
                            collectionId = collectionId,
                            type = "IMAGE_SET",
                            title = "Gallery (${savedPaths.size})",
                            localFilePath = null,
                            imagePaths = savedPaths.joinToString(";"),
                            audioFilePath = null,
                            thumbnailPath = savedPaths.first(),
                            sortOrder = sortOrder,
                            localFolderUris = exportedUris.takeIf { it.isNotEmpty() }?.joinToString(";")
                        )
                    )
                    true
                } else {
                    false
                }
            } catch (_: Exception) {
                false
            }
        }
    }

    private suspend fun attachAudioToMedia(
        uri: Uri,
        mediaId: Long,
        db: AppDatabase,
        storageManager: CollectionStorageManager
    ): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val media = db.mediaDao().getById(mediaId) ?: return@withContext false
                val collectionDir = storageManager.getInternalCollectionDir(media.collectionId)
                val outFile = File(collectionDir, "audio_${UUID.randomUUID()}.mp3")
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                }
                db.mediaDao().update(media.copy(audioFilePath = outFile.absolutePath))
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun getFileName(uri: Uri): String? {
        val cursor = contentResolver.query(uri, null, null, null, null)
        return cursor?.use {
            if (it.moveToFirst()) it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
        }
    }

    private suspend fun generateThumbnail(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(this@MainActivity, uri)
            retriever.getFrameAtTime(1000000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (_: Exception) {
            null
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }
}

@Composable
private fun FocusStatusBanner(
    onEndEarly: () -> Unit
) {
    val focusState by AppRestrictionService.focusState.collectAsState()
    AnimatedVisibility(visible = focusState != null) {
        val state = focusState ?: return@AnimatedVisibility
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.inverseSurface
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "FOCUS ACTIVE · ${state.collectionName.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.7f)
                    )
                    Spacer(Modifier.height(4.dp))
                    val mins = state.remainingMillis / 60000
                    val secs = (state.remainingMillis % 60000) / 1000
                    Text(
                        text = String.format(Locale.getDefault(), "%02d:%02d", mins, secs),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 26.sp,
                        color = MaterialTheme.colorScheme.inverseOnSurface
                    )
                }
                OutlinedButton(
                    onClick = onEndEarly,
                    shape = CircleShape,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.4f)
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface
                    ),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag("end_focus_button")
                ) {
                    Text("End Early", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun MinimalHeaderBar(
    title: String,
    collectionCount: Int,
    useDarkTheme: Boolean,
    onOpenSupport: () -> Unit,
    onToggleTheme: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(2.dp))
                val subtitle = if (collectionCount == 1) "1 COLLECTION" else "$collectionCount COLLECTIONS"
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onOpenSupport,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("open_support_button"),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.HelpOutline,
                            contentDescription = stringResource(R.string.support_open_description),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Surface(
                    onClick = onToggleTheme,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("theme_toggle_button"),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (useDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            contentDescription = if (useDarkTheme) "Switch to light theme" else "Switch to dark theme",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionPill(
    icon: ImageVector,
    label: String,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 44.dp)
            .testTag(tag),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1
        )
    }
}

@Composable
private fun EmptyCollectionsState(
    onCreateClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Thick-outline geometric play mark echoing the app icon
        Surface(
            modifier = Modifier.size(88.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            val strokeColor = MaterialTheme.colorScheme.onSurface
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                val w = size.width
                val h = size.height
                val path = Path().apply {
                    moveTo(w * 0.22f, h * 0.12f)
                    lineTo(w * 0.88f, h * 0.50f)
                    lineTo(w * 0.22f, h * 0.88f)
                    close()
                }
                drawPath(
                    path = path,
                    color = strokeColor,
                    style = Stroke(
                        width = 4.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        Text(
            text = "No collections yet",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Group your videos or photo carousels, then add a widget to your home screen for instant playback.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onCreateClick,
            shape = CircleShape,
            modifier = Modifier
                .heightIn(min = 50.dp)
                .testTag("empty_create_collection_button"),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("Create Collection", style = MaterialTheme.typography.labelLarge)
        }
    }
}

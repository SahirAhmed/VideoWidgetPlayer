package com.uservideo.widgetplayer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.uservideo.widgetplayer.data.AppDatabase
import com.uservideo.widgetplayer.data.CollectionEntity
import com.uservideo.widgetplayer.data.MediaEntity
import com.uservideo.widgetplayer.util.IconRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CollectionItem(
    collection: CollectionEntity,
    isExpanded: Boolean,
    isDragging: Boolean,
    onExpandToggle: () -> Unit,
    onUploadClick: () -> Unit,
    onAttachAudio: (Long) -> Unit,
    onRemoveAudio: (Long) -> Unit,
    onRename: () -> Unit,
    onColorPickRequest: () -> Unit,
    onIconPickRequest: () -> Unit,
    onAppPickRequest: () -> Unit,
    onPinWidgetRequest: () -> Unit,
    onDeleteRequest: () -> Unit,
    onDeleteMediaItem: (MediaEntity) -> Unit,
    onUpdateCollection: (CollectionEntity) -> Unit,
    onSaveTimer: (CollectionEntity) -> Unit,
    db: AppDatabase,
    scope: CoroutineScope,
    dragHandleModifier: Modifier = Modifier
) {
    val itemsFlow = remember(collection.id) { db.mediaDao().getForCollection(collection.id) }
    val items by itemsFlow.collectAsState(initial = emptyList())
    var mediaForReorder by remember { mutableStateOf(emptyList<MediaEntity>()) }
    LaunchedEffect(items) { mediaForReorder = items }

    val widgetAccentColor = Color(collection.color)
    val borderColor = if (isExpanded || isDragging) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    val restrictedAppCount = remember(collection.restrictedApps) {
        collection.restrictedApps.split(";").count { it.isNotBlank() }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("collection_card_${collection.id}"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (isDragging) 1.5.dp else 1.dp, borderColor)
    ) {
        Column {
            // Card Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onExpandToggle)
                    .padding(start = 6.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = dragHandleModifier
                        .width(32.dp)
                        .height(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = "Reorder collection",
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Live preview of how the widget icon looks on the home screen (black circle + tinted glyph)
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0A0A0A))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .clickable(onClick = onIconPickRequest)
                        .testTag("collection_icon_${collection.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(IconRenderer.getDrawableIdForIcon(collection.iconName)),
                        contentDescription = "Change icon",
                        tint = widgetAccentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = collection.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val itemLabel = if (items.size == 1) "1 ITEM" else "${items.size} ITEMS"
                        val orderLabel = if (collection.isRandomOrder) "SHUFFLE" else "ORDERED"
                        Text(
                            text = "$itemLabel · $orderLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                        if (collection.isRestrictionEnabled) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary,
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier.align(Alignment.CenterVertically)
                            ) {
                                Text(
                                    text = "FOCUS ${collection.restrictionDurationMinutes}M",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(4.dp))

                IconButton(
                    onClick = onPinWidgetRequest,
                    modifier = Modifier.testTag("collection_quick_pin_${collection.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AddToHomeScreen,
                        contentDescription = "Add widget to home screen",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = onExpandToggle,
                    modifier = Modifier.testTag("collection_expand_${collection.id}")
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (isExpanded) "Collapse collection" else "Expand collection",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Expanded Body
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(animationSpec = spring()) + fadeIn(),
                exit = shrinkVertically(animationSpec = spring()) + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp)
                ) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Spacer(Modifier.height(14.dp))

                    // Quick customization action pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MinimalActionChip(
                            icon = Icons.Outlined.Edit,
                            label = "Rename",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("collection_rename_${collection.id}"),
                            onClick = onRename
                        )
                        MinimalActionChip(
                            icon = Icons.Outlined.GridView,
                            label = "Icon",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("collection_icon_btn_${collection.id}"),
                            onClick = onIconPickRequest
                        )
                        MinimalActionChip(
                            icon = Icons.Outlined.Palette,
                            label = "Tint",
                            dotColor = widgetAccentColor,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("collection_color_btn_${collection.id}"),
                            onClick = onColorPickRequest
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = onPinWidgetRequest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .testTag("collection_pin_widget_btn_${collection.id}"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddToHomeScreen,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Add Widget to Home Screen", style = MaterialTheme.typography.labelLarge)
                    }

                    Spacer(Modifier.height(14.dp))

                    // Settings Group
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Shuffle Playback",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Randomize clip order on launch",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = collection.isRandomOrder,
                                    onCheckedChange = { onUpdateCollection(collection.copy(isRandomOrder = it)) },
                                    modifier = Modifier.testTag("collection_shuffle_${collection.id}"),
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        uncheckedTrackColor = MaterialTheme.colorScheme.surface,
                                        uncheckedBorderColor = MaterialTheme.colorScheme.outline
                                    )
                                )
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 4.dp),
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Focus Mode",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (collection.isRestrictionEnabled) {
                                            "$restrictedAppCount apps · ${collection.restrictionDurationMinutes} min timer"
                                        } else {
                                            "Block distracting apps when opened"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = collection.isRestrictionEnabled,
                                    onCheckedChange = { onUpdateCollection(collection.copy(isRestrictionEnabled = it)) },
                                    modifier = Modifier.testTag("collection_focus_${collection.id}"),
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        uncheckedTrackColor = MaterialTheme.colorScheme.surface,
                                        uncheckedBorderColor = MaterialTheme.colorScheme.outline
                                    )
                                )
                            }

                            AnimatedVisibility(visible = collection.isRestrictionEnabled) {
                                var timerInput by remember(collection.restrictionDurationMinutes) {
                                    mutableStateOf(collection.restrictionDurationMinutes.toString())
                                }
                                Column(modifier = Modifier.padding(top = 8.dp, bottom = 6.dp)) {
                                    OutlinedButton(
                                        onClick = onAppPickRequest,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 44.dp)
                                            .testTag("collection_focus_apps_${collection.id}"),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Apps,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Restricted Apps ($restrictedAppCount)")
                                    }

                                    Spacer(Modifier.height(10.dp))

                                    // Quick 1-tap timer presets up to 60 minutes
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(5, 15, 30, 60).forEach { preset ->
                                            val isSelected = timerInput.toIntOrNull() == preset
                                            Surface(
                                                onClick = {
                                                    timerInput = preset.toString()
                                                    onSaveTimer(collection.copy(restrictionDurationMinutes = preset))
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 36.dp)
                                                    .testTag("timer_preset_${preset}_${collection.id}"),
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                                )
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = "${preset}m",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Spacer(Modifier.height(10.dp))

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        OutlinedTextField(
                                            value = if (timerInput == "0") "" else timerInput,
                                            onValueChange = { value ->
                                                if (value.isEmpty()) {
                                                    timerInput = "0"
                                                } else if (value.length <= 2) {
                                                    val mins = value.toIntOrNull()
                                                    if (mins != null && mins in 0..60) {
                                                        timerInput = value
                                                    }
                                                }
                                            },
                                            label = { Text("Timer (0–60 min)") },
                                            placeholder = { Text("0") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("collection_timer_input_${collection.id}"),
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                            )
                                        )
                                        Button(
                                            onClick = {
                                                val mins = timerInput.toIntOrNull()?.coerceIn(0, 60) ?: 0
                                                onSaveTimer(collection.copy(restrictionDurationMinutes = mins))
                                            },
                                            modifier = Modifier
                                                .heightIn(min = 52.dp)
                                                .testTag("collection_timer_save_${collection.id}"),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("Save")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // Media Section Header + Add button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "MEDIA (${items.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (collection.folderName.isNotBlank() && items.isNotEmpty()) {
                                Spacer(Modifier.height(3.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Video Widgets/${collection.folderName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onUploadClick,
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("collection_add_media_${collection.id}"),
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Add Media", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    if (mediaForReorder.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = "No clips yet. Tap Add Media to import videos or photos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp)
                            )
                        }
                    } else {
                        val context = LocalContext.current
                        val mediaListState = rememberLazyListState()
                        val reorderableMediaState = rememberReorderableLazyListState(mediaListState) { from, to ->
                            mediaForReorder = mediaForReorder.toMutableList().apply {
                                add(to.index, removeAt(from.index))
                            }
                        }

                        LazyColumn(
                            state = mediaListState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(mediaForReorder, key = { it.id }) { item ->
                                ReorderableItem(reorderableMediaState, key = item.id) { itemDragging ->
                                    val elevation by animateDpAsState(
                                        targetValue = if (itemDragging) 6.dp else 0.dp,
                                        label = "media_drag_elevation"
                                    )
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .shadow(elevation, RoundedCornerShape(14.dp)),
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(
                                            1.dp,
                                            if (itemDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .draggableHandle(
                                                        onDragStopped = {
                                                            val snapshot = mediaForReorder.mapIndexed { idx, media ->
                                                                media.copy(sortOrder = idx)
                                                            }
                                                            scope.launch {
                                                                db.mediaDao().updateAll(snapshot)
                                                            }
                                                        }
                                                    )
                                                    .size(36.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DragHandle,
                                                    contentDescription = "Reorder media",
                                                    tint = MaterialTheme.colorScheme.outline,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            val thumbRequest = remember(item.thumbnailPath) {
                                                ImageRequest.Builder(context)
                                                    .data(item.thumbnailPath)
                                                    .size(132, 132)
                                                    .memoryCacheKey(item.thumbnailPath)
                                                    .build()
                                            }
                                            AsyncImage(
                                                model = thumbRequest,
                                                contentDescription = item.title,
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surface),
                                                contentScale = ContentScale.Crop
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.title,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                val subtitle = when {
                                                    item.type == "IMAGE_SET" && item.audioFilePath != null -> "CAROUSEL · AUDIO ON"
                                                    item.type == "IMAGE_SET" -> "CAROUSEL · SILENT"
                                                    else -> "VIDEO"
                                                }
                                                Text(
                                                    text = subtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (item.type == "IMAGE_SET") {
                                                if (item.audioFilePath == null) {
                                                    IconButton(onClick = { onAttachAudio(item.id) }) {
                                                        Icon(
                                                            imageVector = Icons.Outlined.MusicNote,
                                                            contentDescription = "Attach audio",
                                                            tint = MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                } else {
                                                    IconButton(onClick = { onRemoveAudio(item.id) }) {
                                                        Icon(
                                                            imageVector = Icons.Outlined.MusicOff,
                                                            contentDescription = "Remove audio",
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            IconButton(
                                                onClick = { onDeleteMediaItem(item) },
                                                modifier = Modifier.testTag("media_delete_${item.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Remove media",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    TextButton(
                        onClick = onDeleteRequest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .testTag("collection_delete_${collection.id}"),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Delete Collection", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimalActionChip(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 42.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

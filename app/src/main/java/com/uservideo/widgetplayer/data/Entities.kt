package com.uservideo.widgetplayer.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: Int = 0xFFFFFFFF.toInt(),
    val iconName: String = "Movie",
    val isRandomOrder: Boolean = false,
    // App Restriction Features
    val isRestrictionEnabled: Boolean = false,
    val restrictedApps: String = "", // Semicolon separated package names
    val restrictionDurationMinutes: Int = 0, // Set default to 0 as requested
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val folderName: String = "" // Dedicated local folder name under Video Widgets/<folderName>
)

@Entity(
    tableName = "media_items",
    foreignKeys = [
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collectionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("collectionId")]
)
data class MediaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val collectionId: Long,
    val type: String, // "VIDEO" or "IMAGE_SET"
    val title: String,
    val localFilePath: String? = null,
    val imagePaths: String? = null,
    val audioFilePath: String? = null, // Optional audio for image sets
    val thumbnailPath: String?,
    val sortOrder: Int,
    val addedAt: Long = System.currentTimeMillis(),
    val localFolderUris: String? = null // Semicolon-separated URIs/paths of copies inside the collection's dedicated local folder (never original source URIs)
)

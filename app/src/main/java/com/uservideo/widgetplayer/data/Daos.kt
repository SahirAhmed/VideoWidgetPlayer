package com.uservideo.widgetplayer.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface CollectionDao {
    @Query("SELECT * FROM collections ORDER BY sortOrder ASC")
    fun getAll(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections WHERE id = :id")
    suspend fun getById(id: Long): CollectionEntity?

    @Insert
    suspend fun insert(collection: CollectionEntity): Long

    @Update
    suspend fun update(collection: CollectionEntity)

    @Update
    suspend fun updateAll(collections: List<CollectionEntity>)

    @Delete
    suspend fun delete(collection: CollectionEntity)
}

@Dao
interface MediaDao {
    @Query("SELECT * FROM media_items WHERE id = :id")
    suspend fun getById(id: Long): MediaEntity?

    @Query("SELECT * FROM media_items WHERE collectionId = :collectionId ORDER BY sortOrder ASC")
    fun getForCollection(collectionId: Long): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE collectionId = :collectionId ORDER BY sortOrder ASC")
    suspend fun getForCollectionOnce(collectionId: Long): List<MediaEntity>

    @Insert
    suspend fun insert(item: MediaEntity): Long

    @Update
    suspend fun update(item: MediaEntity)

    @Update
    suspend fun updateAll(items: List<MediaEntity>)

    @Delete
    suspend fun delete(item: MediaEntity)
}

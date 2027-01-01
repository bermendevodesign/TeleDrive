package com.bermendevodesign.teledrive.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE id = :id")
    suspend fun getById(id: Long): FolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: FolderEntity): Long

    @Update
    suspend fun update(folder: FolderEntity)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface FileDao {
    @Query("SELECT * FROM files ORDER BY uploadedAt DESC, updatedAt DESC")
    fun observeAll(): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE folderId = :folderId ORDER BY name COLLATE NOCASE ASC")
    fun observeByFolder(folderId: Long): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE folderId IS NULL ORDER BY name COLLATE NOCASE ASC")
    fun observeRoot(): Flow<List<FileEntity>>

    @Query(
        "SELECT * FROM files WHERE name LIKE '%' || :query || '%' " +
            "ORDER BY updatedAt DESC"
    )
    fun search(query: String): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE category = :category ORDER BY updatedAt DESC")
    fun observeByCategory(category: String): Flow<List<FileEntity>>

    @Query("SELECT * FROM files ORDER BY updatedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE id = :id")
    suspend fun getById(id: Long): FileEntity?

    @Query("SELECT * FROM files WHERE id = :id")
    fun observeById(id: Long): Flow<FileEntity?>

    @Query("SELECT * FROM files WHERE telegramMessageId = :messageId LIMIT 1")
    suspend fun getByMessageId(messageId: Long): FileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(file: FileEntity): Long

    @Update
    suspend fun update(file: FileEntity)

    @Query("DELETE FROM files WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM files")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM files")
    fun observeCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM files")
    fun observeTotalBytes(): Flow<Long>
}

@Dao
interface TransferDao {
    @Query("SELECT * FROM transfers ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<TransferEntity>>

    @Query("SELECT * FROM transfers WHERE status IN ('QUEUED','UPLOADING','DOWNLOADING') ORDER BY createdAt ASC")
    fun observeActive(): Flow<List<TransferEntity>>

    @Query("SELECT * FROM transfers WHERE id = :id")
    suspend fun getById(id: Long): TransferEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: TransferEntity): Long

    @Update
    suspend fun update(task: TransferEntity)

    @Query("DELETE FROM transfers WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM transfers WHERE status IN ('COMPLETED','FAILED','CANCELED')")
    suspend fun clearFinished()
}

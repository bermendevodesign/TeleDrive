package com.bermendevodesign.teledrive.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.bermendevodesign.teledrive.domain.model.DriveFile
import com.bermendevodesign.teledrive.domain.model.DriveFolder
import com.bermendevodesign.teledrive.domain.model.FileCategory
import com.bermendevodesign.teledrive.domain.model.TransferDirection
import com.bermendevodesign.teledrive.domain.model.TransferStatus
import com.bermendevodesign.teledrive.domain.model.TransferTask

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "files",
    indices = [
        Index("folderId"),
        Index("telegramMessageId"),
        Index("name"),
        Index("category"),
        Index("uploadedAt"),
    ]
)
data class FileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val folderId: Long? = null,
    val name: String,
    val sizeBytes: Long = 0,
    val mimeType: String = "application/octet-stream",
    val category: String = FileCategory.OTHER.name,
    val telegramMessageId: Long? = null,
    val telegramFileId: String? = null,
    val telegramFileUniqueId: String? = null,
    val localUri: String? = null,
    val cachedPath: String? = null,
    val thumbnailPath: String? = null,
    val isAvailableOffline: Boolean = false,
    val uploadedAt: Long? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val captionTag: String? = null,
)

@Entity(tableName = "transfers", indices = [Index("status"), Index("createdAt")])
data class TransferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val localUri: String? = null,
    val fileName: String,
    val mimeType: String = "application/octet-stream",
    val sizeBytes: Long = 0,
    val folderId: Long? = null,
    val driveFileId: Long? = null,
    val direction: String,
    val status: String = TransferStatus.QUEUED.name,
    val progress: Float = 0f,
    val bytesTransferred: Long = 0,
    val message: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

fun FolderEntity.toModel() = DriveFolder(id = id, name = name, createdAt = createdAt)
fun DriveFolder.toEntity() = FolderEntity(id = id, name = name, createdAt = createdAt)

fun FileEntity.toModel() = DriveFile(
    id = id,
    folderId = folderId,
    name = name,
    sizeBytes = sizeBytes,
    mimeType = mimeType,
    category = runCatching { FileCategory.valueOf(category) }.getOrDefault(FileCategory.OTHER),
    telegramMessageId = telegramMessageId,
    telegramFileId = telegramFileId,
    telegramFileUniqueId = telegramFileUniqueId,
    localUri = localUri,
    cachedPath = cachedPath,
    thumbnailPath = thumbnailPath,
    isAvailableOffline = isAvailableOffline,
    uploadedAt = uploadedAt,
    updatedAt = updatedAt,
    captionTag = captionTag,
)

fun DriveFile.toEntity() = FileEntity(
    id = id,
    folderId = folderId,
    name = name,
    sizeBytes = sizeBytes,
    mimeType = mimeType,
    category = category.name,
    telegramMessageId = telegramMessageId,
    telegramFileId = telegramFileId,
    telegramFileUniqueId = telegramFileUniqueId,
    localUri = localUri,
    cachedPath = cachedPath,
    thumbnailPath = thumbnailPath,
    isAvailableOffline = isAvailableOffline,
    uploadedAt = uploadedAt,
    updatedAt = updatedAt,
    captionTag = captionTag,
)

fun TransferEntity.toModel() = TransferTask(
    id = id,
    localUri = localUri,
    fileName = fileName,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    folderId = folderId,
    driveFileId = driveFileId,
    direction = TransferDirection.valueOf(direction),
    status = runCatching { TransferStatus.valueOf(status) }.getOrDefault(TransferStatus.FAILED),
    progress = progress,
    bytesTransferred = bytesTransferred,
    message = message,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun TransferTask.toEntity() = TransferEntity(
    id = id,
    localUri = localUri,
    fileName = fileName,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    folderId = folderId,
    driveFileId = driveFileId,
    direction = direction.name,
    status = status.name,
    progress = progress,
    bytesTransferred = bytesTransferred,
    message = message,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

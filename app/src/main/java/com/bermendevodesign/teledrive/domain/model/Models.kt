package com.bermendevodesign.teledrive.domain.model

enum class FileCategory { IMAGE, VIDEO, DOCUMENT, ARCHIVE, AUDIO, OTHER }

enum class TransferStatus { IDLE, QUEUED, UPLOADING, DOWNLOADING, COMPLETED, FAILED, CANCELED }

data class DriveFolder(
    val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

data class DriveFile(
    val id: Long = 0,
    val folderId: Long? = null,
    val name: String,
    val sizeBytes: Long = 0,
    val mimeType: String = "application/octet-stream",
    val category: FileCategory = FileCategory.OTHER,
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

data class TransferTask(
    val id: Long = 0,
    val localUri: String? = null,
    val fileName: String,
    val mimeType: String = "application/octet-stream",
    val sizeBytes: Long = 0,
    val folderId: Long? = null,
    val driveFileId: Long? = null,
    val direction: TransferDirection,
    val status: TransferStatus = TransferStatus.QUEUED,
    val progress: Float = 0f,
    val bytesTransferred: Long = 0,
    val message: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

enum class TransferDirection { UPLOAD, DOWNLOAD }

data class TelegramConfig(
    val botToken: String = "",
    val channelId: String = "",
) {
    val isConfigured: Boolean get() = botToken.isNotBlank() && channelId.isNotBlank()
}

data class StorageQuotaHint(
    val usedBytes: Long = 0,
    val fileCount: Int = 0,
)

sealed class AppResult<out T> {
    data class Success<T>(val data: T) : AppResult<T>()
    data class Error(val message: String, val cause: Throwable? = null) : AppResult<Nothing>()
}

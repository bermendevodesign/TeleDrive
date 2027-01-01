package com.bermendevodesign.teledrive.data.remote

import com.bermendevodesign.teledrive.domain.model.AppResult
import com.bermendevodesign.teledrive.domain.model.TelegramConfig
import java.io.File
import java.io.InputStream

/**
 * Abstraction over Telegram transport.
 * Implementations:
 *  - BotApiTelegramClient: uses Telegram Bot API (easy to set up, file size limits apply).
 *  - A future TDLib/MTProto implementation can be swapped in for larger files.
 */
interface TelegramStorageClient {
    suspend fun testConnection(config: TelegramConfig): AppResult<String>

    suspend fun uploadFile(
        config: TelegramConfig,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        inputStream: InputStream,
        caption: String,
        onProgress: (bytesSent: Long, totalBytes: Long) -> Unit,
    ): AppResult<TelegramUploadResult>

    suspend fun downloadFile(
        config: TelegramConfig,
        fileId: String,
        destination: File,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit,
    ): AppResult<File>

    suspend fun deleteMessage(config: TelegramConfig, messageId: Long): AppResult<Unit>
}

data class TelegramUploadResult(
    val messageId: Long,
    val fileId: String,
    val fileUniqueId: String?,
    val fileName: String?,
    val sizeBytes: Long,
)

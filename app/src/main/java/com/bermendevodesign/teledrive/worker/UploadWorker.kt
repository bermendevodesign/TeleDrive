package com.bermendevodesign.teledrive.worker

import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.bermendevodesign.teledrive.data.repository.TeleDriveRepository
import com.bermendevodesign.teledrive.domain.model.AppResult
import com.bermendevodesign.teledrive.domain.model.DriveFile
import com.bermendevodesign.teledrive.domain.model.TransferDirection
import com.bermendevodesign.teledrive.domain.model.TransferStatus
import com.bermendevodesign.teledrive.domain.model.TransferTask

class UploadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = TeleDriveRepository(applicationContext)
        val uriStr = inputData.getString(KEY_URI) ?: return Result.failure(workDataOf(KEY_ERROR to "Missing file URI"))
        val fileName = inputData.getString(KEY_NAME) ?: "upload"
        val mime = inputData.getString(KEY_MIME) ?: "application/octet-stream"
        val size = inputData.getLong(KEY_SIZE, 0L)
        val folderId = inputData.getLong(KEY_FOLDER_ID, -1L).takeIf { it >= 0 }
        val transferId = inputData.getLong(KEY_TRANSFER_ID, -1L).takeIf { it >= 0 }

        val transfer = transferId?.let { repo.getTransfer(it) } ?: TransferTask(
            localUri = uriStr,
            fileName = fileName,
            mimeType = mime,
            sizeBytes = size,
            folderId = folderId,
            direction = TransferDirection.UPLOAD,
            status = TransferStatus.QUEUED,
        )
        val trackedId = transferId ?: repo.createTransfer(transfer)

        suspend fun update(status: TransferStatus, progress: Float, bytes: Long, message: String? = null) {
            val current = repo.getTransfer(trackedId) ?: return
            repo.updateTransfer(current.copy(status = status, progress = progress, bytesTransferred = bytes, message = message))
            setProgress(workDataOf(KEY_PROGRESS to progress, KEY_BYTES to bytes, KEY_STATUS to status.name))
        }

        update(TransferStatus.UPLOADING, 0f, 0L)
        setForegroundSafe(fileName)

        val uri = Uri.parse(uriStr)
        val resolver = applicationContext.contentResolver
        val input = try {
            resolver.openInputStream(uri)
        } catch (e: Exception) {
            update(TransferStatus.FAILED, 0f, 0L, "Cannot open selected file: ${e.message}")
            return Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Cannot open file")))
        } ?: run {
            update(TransferStatus.FAILED, 0f, 0L, "Cannot open selected file.")
            return Result.failure(workDataOf(KEY_ERROR to "Cannot open file"))
        }

        val config = repo.configStore.read()
        val caption = repo.buildCaption(fileName, mime, size, folderId)
        val result = input.use { stream ->
            repo.telegram.uploadFile(
                config = config,
                fileName = fileName,
                mimeType = mime,
                sizeBytes = size,
                inputStream = stream,
                caption = caption,
                onProgress = { sent, total ->
                    val p = if (total > 0) (sent.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                    // Best-effort progress; ignore failures from callback context.
                    try { kotlinx.coroutines.runBlocking { update(TransferStatus.UPLOADING, p, sent) } } catch (_: Exception) {}
                }
            )
        }

        return when (result) {
            is AppResult.Success -> {
                val uploaded = result.data
                val driveFile = DriveFile(
                    folderId = folderId,
                    name = fileName,
                    sizeBytes = if (uploaded.sizeBytes > 0) uploaded.sizeBytes else size,
                    mimeType = mime,
                    category = repo.categoryFor(mime, fileName),
                    telegramMessageId = uploaded.messageId,
                    telegramFileId = uploaded.fileId,
                    telegramFileUniqueId = uploaded.fileUniqueId,
                    localUri = uriStr,
                    isAvailableOffline = false,
                    uploadedAt = System.currentTimeMillis(),
                    captionTag = caption,
                )
                val fileId = repo.upsertFile(driveFile)
                val current = repo.getTransfer(trackedId)
                if (current != null) repo.updateTransfer(current.copy(driveFileId = fileId))
                update(TransferStatus.COMPLETED, 1f, size, "Uploaded")
                Result.success(workDataOf(KEY_FILE_ID to fileId, KEY_STATUS to TransferStatus.COMPLETED.name))
            }
            is AppResult.Error -> {
                update(TransferStatus.FAILED, 0f, 0L, result.message)
                Result.failure(workDataOf(KEY_ERROR to result.message))
            }
        }
    }

    private suspend fun setForegroundSafe(title: String) {
        try {
            val info = WorkerNotif.foregroundInfo(applicationContext, id.hashCode(), "Uploading $title")
            setForeground(info)
        } catch (_: Throwable) {
            // Foreground is best-effort; the upload can still proceed.
        }
    }

    companion object {
        const val KEY_URI = "uri"
        const val KEY_NAME = "name"
        const val KEY_MIME = "mime"
        const val KEY_SIZE = "size"
        const val KEY_FOLDER_ID = "folderId"
        const val KEY_TRANSFER_ID = "transferId"
        const val KEY_FILE_ID = "fileId"
        const val KEY_PROGRESS = "progress"
        const val KEY_BYTES = "bytes"
        const val KEY_STATUS = "status"
        const val KEY_ERROR = "error"
    }
}

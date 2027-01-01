package com.bermendevodesign.teledrive.worker

import android.content.Context
import android.os.Environment
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.bermendevodesign.teledrive.data.repository.TeleDriveRepository
import com.bermendevodesign.teledrive.domain.model.AppResult
import com.bermendevodesign.teledrive.domain.model.TransferDirection
import com.bermendevodesign.teledrive.domain.model.TransferStatus
import com.bermendevodesign.teledrive.domain.model.TransferTask
import java.io.File

class DownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = TeleDriveRepository(applicationContext)
        val fileId = inputData.getLong(KEY_DRIVE_FILE_ID, -1L)
        if (fileId < 0) return Result.failure(workDataOf(KEY_ERROR to "Missing file id"))
        val driveFile = repo.getFile(fileId) ?: return Result.failure(workDataOf(KEY_ERROR to "File not found in index"))
        val telegramFileId = driveFile.telegramFileId
            ?: return Result.failure(workDataOf(KEY_ERROR to "This file has no Telegram file reference."))

        val transferId = inputData.getLong(KEY_TRANSFER_ID, -1L).takeIf { it >= 0 }
        val trackedId = transferId ?: repo.createTransfer(
            TransferTask(
                fileName = driveFile.name,
                mimeType = driveFile.mimeType,
                sizeBytes = driveFile.sizeBytes,
                driveFileId = driveFile.id,
                direction = TransferDirection.DOWNLOAD,
                status = TransferStatus.QUEUED,
            )
        )

        suspend fun update(status: TransferStatus, progress: Float, bytes: Long, message: String? = null) {
            val current = repo.getTransfer(trackedId) ?: return
            repo.updateTransfer(current.copy(status = status, progress = progress, bytesTransferred = bytes, message = message))
            setProgress(workDataOf(KEY_PROGRESS to progress, KEY_BYTES to bytes, KEY_STATUS to status.name))
        }

        update(TransferStatus.DOWNLOADING, 0f, 0L)
        setForegroundSafe(driveFile.name)

        val target = resolveTarget(driveFile.name, inputData.getBoolean(KEY_OFFLINE, false), repo)
        val result = repo.telegram.downloadFile(
            config = repo.configStore.read(),
            fileId = telegramFileId,
            destination = target,
            onProgress = { read, total ->
                val p = if (total > 0) (read.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                try { kotlinx.coroutines.runBlocking { update(TransferStatus.DOWNLOADING, p, read) } } catch (_: Exception) {}
            }
        )

        return when (result) {
            is AppResult.Success -> {
                val downloaded = result.data
                val keepOffline = inputData.getBoolean(KEY_OFFLINE, false)
                repo.updateFile(
                    driveFile.copy(
                        cachedPath = downloaded.absolutePath,
                        isAvailableOffline = keepOffline || driveFile.isAvailableOffline,
                        localUri = if (!keepOffline) downloaded.toURI().toString() else driveFile.localUri,
                    )
                )
                update(TransferStatus.COMPLETED, 1f, downloaded.length(), "Downloaded")
                Result.success(workDataOf(KEY_PATH to downloaded.absolutePath, KEY_STATUS to TransferStatus.COMPLETED.name))
            }
            is AppResult.Error -> {
                update(TransferStatus.FAILED, 0f, 0L, result.message)
                Result.failure(workDataOf(KEY_ERROR to result.message))
            }
        }
    }

    private fun resolveTarget(name: String, offline: Boolean, repo: TeleDriveRepository): File {
        val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "download" }
        val dir = if (offline) repo.offlineDir() else {
            applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: repo.cacheDir()
        }
        if (!dir.exists()) dir.mkdirs()
        val base = safe.substringBeforeLast('.')
        val ext = safe.substringAfterLast('.', "")
        var candidate = File(dir, safe)
        var i = 1
        while (candidate.exists()) {
            candidate = File(dir, if (ext.isBlank()) "$base ($i)" else "$base ($i).$ext")
            i++
        }
        return candidate
    }

    private suspend fun setForegroundSafe(title: String) {
        try {
            setForeground(WorkerNotif.foregroundInfo(applicationContext, id.hashCode() + 1, "Downloading $title"))
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val KEY_DRIVE_FILE_ID = "driveFileId"
        const val KEY_TRANSFER_ID = "transferId"
        const val KEY_OFFLINE = "offline"
        const val KEY_PATH = "path"
        const val KEY_PROGRESS = "progress"
        const val KEY_BYTES = "bytes"
        const val KEY_STATUS = "status"
        const val KEY_ERROR = "error"
    }
}

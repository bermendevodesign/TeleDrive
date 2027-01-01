package com.bermendevodesign.teledrive.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.bermendevodesign.teledrive.data.local.FileDao
import com.bermendevodesign.teledrive.data.local.FolderDao
import com.bermendevodesign.teledrive.data.local.TeleDriveDatabase
import com.bermendevodesign.teledrive.data.local.TransferDao
import com.bermendevodesign.teledrive.data.local.toEntity
import com.bermendevodesign.teledrive.data.local.toModel
import com.bermendevodesign.teledrive.data.remote.BotApiTelegramClient
import com.bermendevodesign.teledrive.data.remote.TelegramStorageClient
import com.bermendevodesign.teledrive.data.security.SecureConfigStore
import com.bermendevodesign.teledrive.domain.model.AppResult
import com.bermendevodesign.teledrive.domain.model.DriveFile
import com.bermendevodesign.teledrive.domain.model.DriveFolder
import com.bermendevodesign.teledrive.domain.model.FileCategory
import com.bermendevodesign.teledrive.domain.model.StorageQuotaHint
import com.bermendevodesign.teledrive.domain.model.TelegramConfig
import com.bermendevodesign.teledrive.domain.model.TransferDirection
import com.bermendevodesign.teledrive.domain.model.TransferStatus
import com.bermendevodesign.teledrive.domain.model.TransferTask
import com.google.gson.Gson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.Locale

class TeleDriveRepository(
    private val context: Context,
    private val db: TeleDriveDatabase = TeleDriveDatabase.get(context),
    private val folderDao: FolderDao = db.folderDao(),
    private val fileDao: FileDao = db.fileDao(),
    private val transferDao: TransferDao = db.transferDao(),
    val configStore: SecureConfigStore = SecureConfigStore(context),
    val telegram: TelegramStorageClient = BotApiTelegramClient(),
    private val gson: Gson = Gson(),
) {
    val configFlow: Flow<TelegramConfig> = configStore.configFlow

    fun observeFolders(): Flow<List<DriveFolder>> = folderDao.observeAll().map { it.map { e -> e.toModel() } }
    fun observeFiles(folderId: Long?): Flow<List<DriveFile>> =
        (if (folderId == null) fileDao.observeRoot() else fileDao.observeByFolder(folderId)).map { it.map { e -> e.toModel() } }
    fun observeAllFiles(): Flow<List<DriveFile>> = fileDao.observeAll().map { it.map { e -> e.toModel() } }
    fun observeRecent(limit: Int = 30): Flow<List<DriveFile>> = fileDao.observeRecent(limit).map { it.map { e -> e.toModel() } }
    fun search(query: String): Flow<List<DriveFile>> = fileDao.search(query).map { it.map { e -> e.toModel() } }
    fun observeCategory(category: FileCategory): Flow<List<DriveFile>> = fileDao.observeByCategory(category.name).map { it.map { e -> e.toModel() } }
    fun observeFile(id: Long): Flow<DriveFile?> = fileDao.observeById(id).map { it?.toModel() }
    fun observeTransfers(): Flow<List<TransferTask>> = transferDao.observeAll().map { it.map { e -> e.toModel() } }
    fun observeActiveTransfers(): Flow<List<TransferTask>> = transferDao.observeActive().map { it.map { e -> e.toModel() } }

    fun observeQuota(): Flow<StorageQuotaHint> = combine(fileDao.observeCount(), fileDao.observeTotalBytes()) { count, bytes ->
        StorageQuotaHint(usedBytes = bytes, fileCount = count)
    }

    suspend fun createFolder(name: String): Long = folderDao.insert(DriveFolder(name = name.trim()).toEntity())
    suspend fun renameFolder(folder: DriveFolder, name: String) = folderDao.update(folder.copy(name = name.trim()).toEntity())
    suspend fun deleteFolder(id: Long) = folderDao.delete(id)

    suspend fun getFile(id: Long): DriveFile? = fileDao.getById(id)?.toModel()
    suspend fun upsertFile(file: DriveFile): Long = fileDao.insert(file.toEntity())
    suspend fun updateFile(file: DriveFile) = fileDao.update(file.copy(updatedAt = System.currentTimeMillis()).toEntity())
    suspend fun deleteFileLocal(id: Long) = fileDao.delete(id)
    suspend fun clearIndex() = fileDao.clearAll()

    suspend fun createTransfer(task: TransferTask): Long = transferDao.insert(task.toEntity())
    suspend fun updateTransfer(task: TransferTask) = transferDao.update(task.copy(updatedAt = System.currentTimeMillis()).toEntity())
    suspend fun getTransfer(id: Long): TransferTask? = transferDao.getById(id)?.toModel()
    suspend fun clearFinishedTransfers() = transferDao.clearFinished()

    suspend fun deleteRemoteMessage(file: DriveFile): AppResult<Unit> {
        val msgId = file.telegramMessageId ?: return AppResult.Success(Unit)
        return telegram.deleteMessage(configStore.read(), msgId)
    }

    fun buildCaption(fileName: String, mimeType: String, size: Long, folderId: Long?): String {
        val tag = mapOf(
            "app" to "TeleDrive",
            "v" to 1,
            "name" to fileName,
            "mime" to mimeType,
            "size" to size,
            "folderId" to folderId,
            "ts" to System.currentTimeMillis(),
        )
        // Caption is visible in Telegram and also machine-readable for re-indexing.
        return "TeleDrive | $fileName\n${gson.toJson(tag)}"
    }

    fun resolveDisplayName(uri: Uri): String {
        val resolver = context.contentResolver
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (c.moveToFirst() && idx >= 0) return c.getString(idx)
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "file"
    }

    fun resolveSize(uri: Uri): Long {
        val resolver = context.contentResolver
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.SIZE)
            if (c.moveToFirst() && idx >= 0) return c.getLong(idx)
        }
        return runCatching { resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L }.getOrDefault(0L)
    }

    fun resolveMime(uri: Uri, name: String): String {
        val fromResolver = context.contentResolver.getType(uri)
        if (!fromResolver.isNullOrBlank()) return fromResolver
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    fun categoryFor(mime: String, name: String): FileCategory {
        val m = mime.lowercase(Locale.ROOT)
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when {
            m.startsWith("image/") -> FileCategory.IMAGE
            m.startsWith("video/") -> FileCategory.VIDEO
            m.startsWith("audio/") -> FileCategory.AUDIO
            m == "application/zip" || m == "application/x-7z-compressed" || m == "application/x-rar-compressed" ||
                m == "application/gzip" || ext in setOf("zip", "rar", "7z", "tar", "gz", "bz2") -> FileCategory.ARCHIVE
            m == "application/pdf" || m.startsWith("text/") || m.contains("document") || m.contains("sheet") ||
                m.contains("presentation") || ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "md") -> FileCategory.DOCUMENT
            else -> FileCategory.OTHER
        }
    }

    fun cacheDir(): File = File(context.cacheDir, "downloads").apply { mkdirs() }
    fun offlineDir(): File = File(context.filesDir, "offline").apply { mkdirs() }

    /**
     * Copies a SAF-picked document into app cache while the picker's temporary read
     * permission is still valid, so WorkManager can read it reliably in the background.
     */
    fun stageUpload(context: Context, uri: Uri, name: String): File? {
        val dir = File(context.cacheDir, "staged_uploads").apply { mkdirs() }
        val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "upload" }
        val target = File(dir, "${System.currentTimeMillis()}_$safe")
        return try {
            val stream = context.contentResolver.openInputStream(uri) ?: return null
            stream.use { input -> target.outputStream().use { out -> input.copyTo(out, 8192) } }
            if (target.length() == 0L && resolveSize(uri) > 0L) {
                target.delete()
                return null
            }
            target
        } catch (e: Exception) {
            target.delete()
            null
        }
    }
}

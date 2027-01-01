package com.bermendevodesign.teledrive.ui.screens.browser

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.bermendevodesign.teledrive.data.repository.TeleDriveRepository
import com.bermendevodesign.teledrive.domain.model.AppResult
import com.bermendevodesign.teledrive.domain.model.DriveFile
import com.bermendevodesign.teledrive.domain.model.DriveFolder
import com.bermendevodesign.teledrive.domain.model.FileCategory
import com.bermendevodesign.teledrive.domain.model.TransferDirection
import com.bermendevodesign.teledrive.domain.model.TransferStatus
import com.bermendevodesign.teledrive.domain.model.TransferTask
import com.bermendevodesign.teledrive.worker.DownloadWorker
import com.bermendevodesign.teledrive.worker.UploadWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class BrowserFilter { ALL, RECENT, IMAGES, VIDEOS, DOCUMENTS, ARCHIVES, AUDIO, OTHER }
enum class BrowserLayout { GRID, LIST }

data class BrowserUiState(
    val folderId: Long? = null,
    val folders: List<DriveFolder> = emptyList(),
    val files: List<DriveFile> = emptyList(),
    val transfers: List<TransferTask> = emptyList(),
    val query: String = "",
    val filter: BrowserFilter = BrowserFilter.ALL,
    val layout: BrowserLayout = BrowserLayout.LIST,
    val isBusy: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val totalBytes: Long = 0,
    val fileCount: Int = 0,
)

class BrowserViewModel(
    private val repo: TeleDriveRepository,
    private val folderId: Long?,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow(BrowserFilter.ALL)
    private val layout = MutableStateFlow(BrowserLayout.LIST)
    private val busy = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)
    private val error = MutableStateFlow<String?>(null)


    private data class UiBits(
        val query: String,
        val filter: BrowserFilter,
        val layout: BrowserLayout,
        val isBusy: Boolean,
        val message: String?,
        val error: String?,
    )

    private val bits = combine(
        combine(
            combine(query, filter) { q, f -> Pair(q, f) },
            combine(layout, busy) { l, b -> Pair(l, b) },
        ) { qf, lb -> Quadruple(qf.first, qf.second, lb.first, lb.second) },
        combine(message, error) { m, e -> Pair(m, e) },
    ) { qlb, me ->
        UiBits(qlb.first, qlb.second, qlb.third, qlb.fourth, me.first, me.second)
    }

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private data class Quad(
        val folders: List<DriveFolder>,
        val files: List<DriveFile>,
        val transfers: List<TransferTask>,
        val quota: com.bermendevodesign.teledrive.domain.model.StorageQuotaHint,
    )

    private val dataBits = combine(
        combine(repo.observeFolders(), repo.observeAllFiles()) { folders, files -> Pair(folders, files) },
        combine(repo.observeTransfers(), repo.observeQuota()) { transfers, quota -> Pair(transfers, quota) },
    ) { fa, tq -> Quad(fa.first, fa.second, tq.first, tq.second) }

    val ui: StateFlow<BrowserUiState> = combine(dataBits, bits) { d, b ->
        val folders = d.folders
        val allFiles = d.files
        val transfers = d.transfers
        val quota = d.quota
        val scoped = when (b.filter) {
            BrowserFilter.ALL -> allFiles.filter { it.folderId == folderId }
            BrowserFilter.RECENT -> allFiles.sortedByDescending { it.updatedAt }.take(50)
            BrowserFilter.IMAGES -> allFiles.filter { it.category == FileCategory.IMAGE }
            BrowserFilter.VIDEOS -> allFiles.filter { it.category == FileCategory.VIDEO }
            BrowserFilter.DOCUMENTS -> allFiles.filter { it.category == FileCategory.DOCUMENT }
            BrowserFilter.ARCHIVES -> allFiles.filter { it.category == FileCategory.ARCHIVE }
            BrowserFilter.AUDIO -> allFiles.filter { it.category == FileCategory.AUDIO }
            BrowserFilter.OTHER -> allFiles.filter { it.category == FileCategory.OTHER }
        }
        val visible = if (b.query.isBlank()) scoped else scoped.filter { it.name.contains(b.query, ignoreCase = true) }
        val visibleFolders = if (folderId == null && b.filter == BrowserFilter.ALL && b.query.isBlank()) folders else emptyList()

        BrowserUiState(
            folderId = folderId,
            folders = visibleFolders,
            files = visible,
            transfers = transfers.take(20),
            query = b.query,
            filter = b.filter,
            layout = b.layout,
            isBusy = b.isBusy,
            message = b.message,
            error = b.error,
            totalBytes = quota.usedBytes,
            fileCount = quota.fileCount,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BrowserUiState(folderId = folderId))

    fun setQuery(v: String) { query.value = v }
    fun setFilter(v: BrowserFilter) { filter.value = v }
    fun toggleLayout() { layout.value = if (layout.value == BrowserLayout.LIST) BrowserLayout.GRID else BrowserLayout.LIST }
    fun consumeMessage() { message.value = null; error.value = null }

    fun createFolder(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { repo.createFolder(name); message.value = "Folder created" }
    }

    fun renameFile(file: DriveFile, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch { repo.updateFile(file.copy(name = newName.trim())); message.value = "Renamed" }
    }

    fun moveFile(file: DriveFile, targetFolderId: Long?) {
        viewModelScope.launch { repo.updateFile(file.copy(folderId = targetFolderId)); message.value = "Moved" }
    }

    fun deleteFile(file: DriveFile, deleteRemote: Boolean) {
        viewModelScope.launch {
            busy.value = true
            if (deleteRemote && file.telegramMessageId != null) {
                when (val res = repo.deleteRemoteMessage(file)) {
                    is AppResult.Error -> { error.value = "Local entry removed, but Telegram delete failed: ${res.message}" }
                    else -> {}
                }
            }
            repo.deleteFileLocal(file.id)
            busy.value = false
            if (error.value == null) message.value = "Deleted"
        }
    }

    fun enqueueUploads(context: Context, uris: List<Uri>) {
        val wm = WorkManager.getInstance(context)
        viewModelScope.launch {
            var queued = 0
            var failed = 0
            for (uri in uris) {
                val name = repo.resolveDisplayName(uri)
                val mime = repo.resolveMime(uri, name)
                // Ask for a persistable read grant when the provider permits it.
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                // Stage a local copy immediately while picker permission is active.
                val staged = withContext(Dispatchers.IO) { repo.stageUpload(context, uri, name) }
                if (staged == null) {
                    failed++
                    continue
                }
                val size = staged.length()
                val transferId = repo.createTransfer(
                    TransferTask(
                        localUri = uri.toString(),
                        fileName = name,
                        mimeType = mime,
                        sizeBytes = size,
                        folderId = folderId,
                        direction = TransferDirection.UPLOAD,
                        status = TransferStatus.QUEUED,
                    )
                )
                val data = Data.Builder()
                    .putString(UploadWorker.KEY_PATH, staged.absolutePath)
                    .putString(UploadWorker.KEY_URI, uri.toString())
                    .putString(UploadWorker.KEY_NAME, name)
                    .putString(UploadWorker.KEY_MIME, mime)
                    .putLong(UploadWorker.KEY_SIZE, size)
                    .putLong(UploadWorker.KEY_FOLDER_ID, folderId ?: -1L)
                    .putLong(UploadWorker.KEY_TRANSFER_ID, transferId)
                    .build()
                val req = OneTimeWorkRequestBuilder<UploadWorker>()
                    .setInputData(data)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .addTag("upload")
                    .build()
                wm.enqueueUniqueWork("upload_$transferId", ExistingWorkPolicy.KEEP, req)
                queued++
            }
            when {
                failed > 0 -> error.value = "$failed file(s) could not be read from storage; the rest were queued."
                queued == 1 -> message.value = "Upload queued"
                else -> message.value = "$queued uploads queued"
            }
        }
    }

    fun enqueueDownload(context: Context, file: DriveFile, offline: Boolean) {
        val wm = WorkManager.getInstance(context)
        viewModelScope.launch {
            val transferId = repo.createTransfer(
                TransferTask(
                    fileName = file.name,
                    mimeType = file.mimeType,
                    sizeBytes = file.sizeBytes,
                    driveFileId = file.id,
                    direction = TransferDirection.DOWNLOAD,
                    status = TransferStatus.QUEUED,
                )
            )
            val data = Data.Builder()
                .putLong(DownloadWorker.KEY_DRIVE_FILE_ID, file.id)
                .putLong(DownloadWorker.KEY_TRANSFER_ID, transferId)
                .putBoolean(DownloadWorker.KEY_OFFLINE, offline)
                .build()
            val req = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(data)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .addTag("download")
                .build()
            wm.enqueueUniqueWork("download_${file.id}", ExistingWorkPolicy.REPLACE, req)
            message.value = if (offline) "Download queued (offline)" else "Download queued"
        }
    }

    companion object {
        fun factory(repo: TeleDriveRepository, folderId: Long?) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = BrowserViewModel(repo, folderId) as T
        }
    }
}

package com.bermendevodesign.teledrive.ui.screens.viewer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bermendevodesign.teledrive.data.repository.TeleDriveRepository
import com.bermendevodesign.teledrive.domain.model.AppResult
import com.bermendevodesign.teledrive.domain.model.DriveFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLDecoder
import java.util.Locale

class ViewerViewModel(
    private val repo: TeleDriveRepository,
    private val fileId: Long,
) : ViewModel() {

    data class State(
        val file: DriveFile? = null,
        val localFile: File? = null,
        val loading: Boolean = true,
        val progress: Float = 0f,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state = _state.asStateFlow()

    private var downloadJob: Job? = null

    init {
        viewModelScope.launch {
            repo.observeFile(fileId).collect { file ->
                _state.value = _state.value.copy(file = file)
                if (file != null) ensureAvailable(file)
            }
        }
    }

    fun retry() {
        val file = _state.value.file ?: return
        ensureAvailable(file, force = true)
    }

    fun cancel() {
        downloadJob?.cancel()
        downloadJob = null
        _state.value = _state.value.copy(loading = false, progress = 0f, error = "Preview canceled")
    }

    private fun localCopy(file: DriveFile): File? {
        file.cachedPath?.let { path ->
            val f = File(path)
            if (f.exists() && f.length() > 0) return f
        }
        val local = file.localUri ?: return null
        if (local.startsWith("file://", ignoreCase = true)) {
            val path = runCatching { URLDecoder.decode(local.removePrefix("file://"), "UTF-8") }.getOrDefault(local.removePrefix("file://"))
            val f = File(path)
            if (f.exists() && f.length() > 0) return f
        }
        return null
    }

    private fun ensureAvailable(file: DriveFile, force: Boolean = false) {
        if (!force) {
            val existing = localCopy(file)
            if (existing != null) {
                _state.value = State(file = file, localFile = existing, loading = false)
                return
            }
        }
        val fileId = file.telegramFileId
        if (fileId.isNullOrBlank()) {
            _state.value = State(
                file = file,
                loading = false,
                error = "This file has not been uploaded to Telegram yet. Download it first or re-upload it.",
            )
            return
        }
        downloadJob?.cancel()
        _state.value = _state.value.copy(loading = true, progress = 0f, error = null, localFile = null)
        downloadJob = viewModelScope.launch(Dispatchers.IO) {
            val safe = file.name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "file" }
            val target = File(repo.cacheDir(), "preview_${file.id}_$safe")
            val result = repo.telegram.downloadFile(
                config = repo.configStore.read(),
                fileId = fileId,
                destination = target,
                onProgress = { read, total ->
                    val p = if (total > 0) (read.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                    _state.value = _state.value.copy(progress = p)
                },
            )
            withContext(Dispatchers.Main) {
                when (result) {
                    is AppResult.Success -> {
                        val downloaded = result.data
                        repo.updateFile(file.copy(cachedPath = downloaded.absolutePath))
                        _state.value = State(file = file.copy(cachedPath = downloaded.absolutePath), localFile = downloaded, loading = false)
                    }
                    is AppResult.Error -> {
                        val hint = if (file.sizeBytes > 20L * 1024 * 1024) {
                            "${result.message} (Bot API downloads are limited to ~20 MB; re-upload in smaller parts or open from Telegram.)"
                        } else result.message
                        _state.value = _state.value.copy(loading = false, error = hint)
                    }
                }
            }
        }
    }

    companion object {
        fun factory(repo: TeleDriveRepository, fileId: Long) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ViewerViewModel(repo, fileId) as T
        }
    }
}

internal fun extensionOf(name: String): String =
    name.substringAfterLast('.', "").lowercase(Locale.ROOT)

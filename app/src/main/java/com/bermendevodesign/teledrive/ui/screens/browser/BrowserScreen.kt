@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.bermendevodesign.teledrive.ui.screens.browser

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bermendevodesign.teledrive.data.remote.BotApiTelegramClient
import com.bermendevodesign.teledrive.domain.model.DriveFile
import com.bermendevodesign.teledrive.domain.model.DriveFolder
import com.bermendevodesign.teledrive.domain.model.FileCategory
import com.bermendevodesign.teledrive.domain.model.TransferDirection
import com.bermendevodesign.teledrive.domain.model.TransferStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    folderName: String,
    viewModel: BrowserViewModel,
    onOpenFolder: (DriveFolder) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenViewer: (DriveFile) -> Unit,
    onBack: () -> Unit,
    isRoot: Boolean,
) {
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var showCreateFolder by remember { mutableStateOf(false) }
    var selectedFile by remember { mutableStateOf<DriveFile?>(null) }
    var renameTarget by remember { mutableStateOf<DriveFile?>(null) }
    var moveTarget by remember { mutableStateOf<DriveFile?>(null) }
    var deleteTarget by remember { mutableStateOf<DriveFile?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) viewModel.enqueueUploads(context, uris)
    }

    LaunchedEffect(state.message, state.error) {
        val msg = state.error ?: state.message
        if (msg != null) {
            snackbar.showSnackbar(msg)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Column { Text(folderName); Text("${state.fileCount} files • ${BotApiTelegramClient.formatBytes(state.totalBytes)} indexed", style = MaterialTheme.typography.labelSmall) } },
                navigationIcon = {
                    if (!isRoot) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = viewModel::toggleLayout) {
                        Icon(if (state.layout == BrowserLayout.LIST) Icons.Default.GridView else Icons.Default.ViewList, contentDescription = "Layout")
                    }
                    IconButton(onClick = { showCreateFolder = true }) { Icon(Icons.Default.CreateNewFolder, contentDescription = "New folder") }
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, contentDescription = "Settings") }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { picker.launch(arrayOf("*/*")) },
                icon = { Icon(Icons.Default.CloudUpload, contentDescription = null) },
                text = { Text("Upload") }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Search files") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
            )

            FilterRow(selected = state.filter, onSelect = viewModel::setFilter)

            val active = state.transfers.filter { it.status == TransferStatus.QUEUED || it.status == TransferStatus.UPLOADING || it.status == TransferStatus.DOWNLOADING || it.status == TransferStatus.FAILED }
            if (active.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    active.take(3).forEach { t -> TransferRow(t) }
                }
            }

            val folders = state.folders
            val files = state.files
            if (folders.isEmpty() && files.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No files yet. Tap Upload to store files in your private Telegram channel.", modifier = Modifier.padding(24.dp))
                }
            } else if (state.layout == BrowserLayout.GRID) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(folders, key = { "folder-${it.id}" }) { folder -> FolderGridItem(folder) { onOpenFolder(folder) } }
                    items(files, key = { "file-${it.id}" }) { file -> FileGridItem(file, onClick = { onOpenViewer(file) }, onLongClick = { selectedFile = file }) }
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(folders, key = { "folder-${it.id}" }) { folder -> FolderListItem(folder) { onOpenFolder(folder) } }
                    items(files, key = { "file-${it.id}" }) { file -> FileListItem(file, onClick = { onOpenViewer(file) }, onLongClick = { selectedFile = file }) }
                }
            }
        }
    }

    if (showCreateFolder) {
        NameDialog(title = "New folder", initial = "", confirmLabel = "Create", onDismiss = { showCreateFolder = false }) { name ->
            viewModel.createFolder(name); showCreateFolder = false
        }
    }
    val fileForRename = renameTarget
    if (fileForRename != null) {
        NameDialog(title = "Rename file", initial = fileForRename.name, confirmLabel = "Save", onDismiss = { renameTarget = null }) { name ->
            viewModel.renameFile(fileForRename, name); renameTarget = null
        }
    }
    val fileForMove = moveTarget
    if (fileForMove != null) {
        MoveDialog(folders = state.folders, onDismiss = { moveTarget = null }) { folderId ->
            viewModel.moveFile(fileForMove, folderId); moveTarget = null
        }
    }
    val fileForDelete = deleteTarget
    if (fileForDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete file") },
            text = { Text("Remove \"${fileForDelete.name}\" from the local index? You can also delete the Telegram message.") },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteFile(fileForDelete, deleteRemote = true); deleteTarget = null }) { Text("Delete + Telegram") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
                    TextButton(onClick = { viewModel.deleteFile(fileForDelete, deleteRemote = false); deleteTarget = null }) { Text("Local only") }
                }
            }
        )
    }

    val sheetFile = selectedFile
    if (sheetFile != null) {
        FileActionsSheet(
            file = sheetFile,
            onDismiss = { selectedFile = null },
            onDownload = { viewModel.enqueueDownload(context, sheetFile, offline = false); selectedFile = null },
            onOffline = { viewModel.enqueueDownload(context, sheetFile, offline = true); selectedFile = null },
            onReadInApp = { onOpenViewer(sheetFile); selectedFile = null },
            onOpen = { openFile(context, sheetFile) },
            onShare = { shareFile(context, sheetFile) },
            onRename = { renameTarget = sheetFile; selectedFile = null },
            onMove = { moveTarget = sheetFile; selectedFile = null },
            onDelete = { deleteTarget = sheetFile; selectedFile = null },
        )
    }
}

@Composable
private fun FilterRow(selected: BrowserFilter, onSelect: (BrowserFilter) -> Unit) {
    val items = listOf(
        BrowserFilter.ALL to "All",
        BrowserFilter.RECENT to "Recent",
        BrowserFilter.IMAGES to "Images",
        BrowserFilter.VIDEOS to "Videos",
        BrowserFilter.DOCUMENTS to "Docs",
        BrowserFilter.ARCHIVES to "Archives",
        BrowserFilter.AUDIO to "Audio",
        BrowserFilter.OTHER to "Other",
    )
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(items.size) { i ->
            val (f, label) = items[i]
            AssistChip(
                onClick = { onSelect(f) },
                label = { Text(label) },
                leadingIcon = if (f == selected) ({ Text("•") }) else null,
            )
        }
    }
}

@Composable
private fun TransferRow(task: com.bermendevodesign.teledrive.domain.model.TransferTask) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            "${if (task.direction == TransferDirection.UPLOAD) "Uploading" else "Downloading"} ${task.fileName}" +
                if (task.status == TransferStatus.FAILED) " — ${task.message ?: "failed"}" else "",
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (task.status == TransferStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
        if (task.status == TransferStatus.UPLOADING || task.status == TransferStatus.DOWNLOADING || task.status == TransferStatus.QUEUED) {
            LinearProgressIndicator(progress = { task.progress }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderListItem(folder: DriveFolder, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(folder.name, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderGridItem(folder: DriveFolder, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
            Spacer(Modifier.height(8.dp))
            Text(folder.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileListItem(file: DriveFile, onClick: () -> Unit, onLongClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FileIcon(file)
            Column(Modifier.weight(1f)) {
                Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                Text(metaLine(file), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.MoreVert, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileGridItem(file: DriveFile, onClick: () -> Unit, onLongClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            FileIcon(file, modifier = Modifier.size(34.dp))
            Spacer(Modifier.height(8.dp))
            Text(file.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Text(BotApiTelegramClient.formatBytes(file.sizeBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FileIcon(file: DriveFile, modifier: Modifier = Modifier) {
    val icon = when (file.category) {
        FileCategory.IMAGE -> Icons.Default.Image
        FileCategory.VIDEO -> Icons.Default.Movie
        else -> Icons.AutoMirrored.Filled.InsertDriveFile
    }
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = modifier)
}

private fun metaLine(file: DriveFile): String {
    val size = BotApiTelegramClient.formatBytes(file.sizeBytes)
    val status = when {
        file.isAvailableOffline -> "offline"
        file.telegramMessageId != null -> "in Telegram"
        else -> "local"
    }
    return "$size • $status"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FileActionsSheet(
    file: DriveFile,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onOffline: () -> Unit,
    onReadInApp: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(file.name, style = MaterialTheme.typography.titleMedium)
            Text(metaLine(file), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            ActionRow(Icons.Default.Download, "Download") { onDownload() }
            ActionRow(Icons.Default.Download, "Download & mark offline") { onOffline() }
            ActionRow(Icons.AutoMirrored.Filled.InsertDriveFile, "Read in TeleDrive") { onReadInApp() }
            ActionRow(Icons.Default.OpenInNew, "Open with another app") { onOpen() }
            ActionRow(Icons.Default.Share, "Share / export") { onShare() }
            ActionRow(Icons.Default.Edit, "Rename") { onRename() }
            ActionRow(Icons.Default.DriveFileMove, "Move to folder") { onMove() }
            ActionRow(Icons.Default.Delete, "Delete") { onDelete() }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ActionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Icon(icon, contentDescription = null)
        Spacer(Modifier.size(12.dp))
        Text(label, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun NameDialog(title: String, initial: String, confirmLabel: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = value, onValueChange = { value = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onConfirm(value) }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun MoveDialog(folders: List<DriveFolder>, onDismiss: () -> Unit, onSelect: (Long?) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move to folder") },
        text = {
            LazyColumn {
                item { TextButton(onClick = { onSelect(null) }, modifier = Modifier.fillMaxWidth()) { Text("Root (no folder)") } }
                items(folders) { folder -> TextButton(onClick = { onSelect(folder.id) }, modifier = Modifier.fillMaxWidth()) { Text(folder.name) } }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun openFile(context: android.content.Context, file: DriveFile) {
    val uri = resolveOpenUri(context, file) ?: return
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, file.mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Open with")) }
}

private fun shareFile(context: android.content.Context, file: DriveFile) {
    val uri = resolveOpenUri(context, file) ?: return
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = file.mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Share file")) }
}

private fun resolveOpenUri(context: android.content.Context, file: DriveFile): Uri? {
    val path = file.cachedPath
    if (!path.isNullOrBlank()) {
        val f = java.io.File(path)
        if (f.exists()) {
            return androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
        }
    }
    val local = file.localUri ?: return null
    return runCatching { Uri.parse(local) }.getOrNull()
}

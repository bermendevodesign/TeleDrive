@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.bermendevodesign.teledrive.ui.screens.viewer

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.os.ParcelFileDescriptor
import android.view.ViewGroup
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.bermendevodesign.teledrive.data.remote.BotApiTelegramClient
import com.bermendevodesign.teledrive.data.repository.TeleDriveRepository
import com.bermendevodesign.teledrive.domain.model.FileCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharsetDecoder
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.ZipFile

@Composable
fun ViewerScreen(
    repository: TeleDriveRepository,
    fileId: Long,
    onBack: () -> Unit,
) {
    val vm: ViewerViewModel = viewModel(factory = ViewerViewModel.factory(repository, fileId))
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val driveFile = state.file

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(driveFile?.name ?: "File", maxLines = 1)
                        Text(
                            driveFile?.let { "${BotApiTelegramClient.formatBytes(it.sizeBytes)} • ${it.mimeType}" } ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    state.localFile?.let { local ->
                        IconButton(onClick = { shareLocal(context, local, driveFile?.mimeType) }) {
                            Icon(Icons.Default.Share, contentDescription = "Share")
                        }
                        IconButton(onClick = { openExternal(context, local, driveFile?.mimeType) }) {
                            Icon(Icons.Default.OpenInNew, contentDescription = "Open with another app")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> LoadingView(state.progress, onCancel = vm::cancel)
                state.error != null && state.localFile == null -> ErrorView(state.error!!, onRetry = vm::retry, onBack = onBack)
                state.localFile == null -> LoadingView(0f, onCancel = vm::cancel)
                else -> FileContent(file = state.localFile!!, driveFile = driveFile, onOpenExternal = {
                    openExternal(context, state.localFile!!, driveFile?.mimeType)
                })
            }
        }
    }
}

@Composable
private fun LoadingView(progress: Float, onCancel: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(progress = { progress })
        Spacer(Modifier.height(16.dp))
        Text(if (progress > 0f) "Downloading for preview… ${(progress * 100).toInt()}%" else "Preparing file…")
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onCancel) { Icon(Icons.Default.Close, contentDescription = null); Spacer(Modifier.size(8.dp)); Text("Cancel") }
    }
}

@Composable
private fun ErrorView(message: String, onRetry: () -> Unit, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Cannot preview file", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onRetry) { Icon(Icons.Default.Refresh, contentDescription = null); Spacer(Modifier.size(8.dp)); Text("Retry") }
            TextButton(onClick = onBack) { Text("Back") }
        }
    }
}

@Composable
private fun FileContent(
    file: File,
    driveFile: com.bermendevodesign.teledrive.domain.model.DriveFile?,
    onOpenExternal: () -> Unit,
) {
    val name = driveFile?.name ?: file.name
    val mime = driveFile?.mimeType ?: "application/octet-stream"
    val ext = extensionOf(name)
    val category = driveFile?.category ?: FileCategory.OTHER

    when {
        ext == "pdf" || mime == "application/pdf" -> PdfViewer(file)
        category == FileCategory.IMAGE || mime.startsWith("image/") -> ImageViewer(file)
        isTextFormat(mime, ext) -> TextViewerView(file)
        category == FileCategory.VIDEO || mime.startsWith("video/") -> VideoViewer(file)
        category == FileCategory.AUDIO || mime.startsWith("audio/") -> AudioViewer(file)
        category == FileCategory.ARCHIVE && ext == "zip" -> ZipListViewer(file, onOpenExternal)
        else -> UnsupportedView(file, onOpenExternal)
    }
}

private fun isTextFormat(mime: String, ext: String): Boolean {
    val textExts = setOf(
        "txt", "md", "csv", "json", "xml", "html", "htm", "log", "ini", "yaml", "yml",
        "kt", "java", "py", "js", "ts", "css", "sql", "sh", "bat", "cfg", "conf", "properties", "svg"
    )
    return mime.startsWith("text/") || mime == "application/json" || mime == "application/xml" ||
        mime == "application/javascript" || ext in textExts
}

@Composable
private fun PdfViewer(file: File) {
    val density = LocalDensity.current
    val maxWidthPx = with(density) { (LocalConfiguration.current.screenWidthDp * 1.35f).dp.toPx() }.toInt()
    var pageCount by remember(file) { mutableIntStateOf(0) }
    var page by remember(file) { mutableIntStateOf(0) }
    var bitmap by remember(file) { mutableStateOf<ImageBitmap?>(null) }
    var error by remember(file) { mutableStateOf<String?>(null) }
    var rendering by remember(file) { mutableStateOf(true) }
    var zoom by remember(file) { mutableFloatStateOf(1f) }
    var offset by remember(file) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        zoom = (zoom * zoomChange).coerceIn(1f, 5f)
        offset += panChange
    }

    LaunchedEffect(file, page) {
        zoom = 1f
        offset = androidx.compose.ui.geometry.Offset.Zero
        rendering = true
        error = null
        withContext(Dispatchers.IO) {
            var renderer: PdfRenderer? = null
            var parcel: ParcelFileDescriptor? = null
            try {
                parcel = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(parcel)
                pageCount = renderer.pageCount
                val index = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                renderer.openPage(index).use { pdfPage ->
                    val scale = (maxWidthPx.toFloat() / pdfPage.width.toFloat()).coerceIn(0.35f, 2.5f)
                    val w = (pdfPage.width * scale).toInt().coerceAtLeast(1)
                    val h = (pdfPage.height * scale).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    pdfPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap = bmp.asImageBitmap()
                }
                page = index
            } catch (e: Exception) {
                error = "Cannot render PDF: ${e.message}"
                bitmap = null
            } finally {
                runCatching { renderer?.close() }
                runCatching { parcel?.close() }
                rendering = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().weight(1f).background(MaterialTheme.colorScheme.surfaceVariant)
                .transformable(transformState)
                .graphicsLayer(scaleX = zoom, scaleY = zoom, translationX = offset.x, translationY = offset.y),
            contentAlignment = Alignment.Center,
        ) {
            when {
                rendering && bitmap == null -> CircularProgressIndicator()
                error != null -> Text(error!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(24.dp))
                bitmap != null -> Image(bitmap!!, contentDescription = "PDF page ${page + 1}", contentScale = ContentScale.Fit)
            }
        }
        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { zoom = (zoom / 1.25f).coerceAtLeast(1f) }) { Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out") }
                IconButton(onClick = { zoom = (zoom * 1.25f).coerceAtMost(5f) }) { Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(enabled = page > 0, onClick = { page-- }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous page") }
                Text("${page + 1} / ${pageCount.coerceAtLeast(1)}", style = MaterialTheme.typography.bodyMedium)
                IconButton(enabled = page < pageCount - 1, onClick = { page++ }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next page") }
            }
        }
    }
}

@Composable
private fun ImageViewer(file: File) {
    var zoom by remember(file) { mutableFloatStateOf(1f) }
    var offset by remember(file) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        zoom = (zoom * zoomChange).coerceIn(1f, 6f)
        offset += panChange
    }
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant)
            .transformable(transformState)
            .graphicsLayer(scaleX = zoom, scaleY = zoom, translationX = offset.x, translationY = offset.y),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = file,
            contentDescription = file.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun TextViewerView(file: File) {
    val text by remember(file) {
        mutableStateOf(
            runCatching {
                val bytes = file.readBytes()
                val slice = bytes.copyOf(minOf(bytes.size, 2 * 1024 * 1024))
                val decoder: CharsetDecoder = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                val decoded = runCatching { decoder.decode(ByteBuffer.wrap(slice)).toString() }
                    .getOrDefault(String(slice, Charsets.ISO_8859_1))
                decoded.removePrefix("\uFEFF")
            }.getOrDefault("Unable to read this text file.")
        )
    }
    val truncated = file.length() > 2 * 1024 * 1024
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        if (truncated) {
            Text("Showing first 2 MB of a larger file.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
        }
        SelectionContainer { Text(text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun VideoViewer(file: File) {
    val context = LocalContext.current
    AndroidView(
        factory = {
            VideoView(it).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                setVideoPath(file.absolutePath)
                val controller = MediaController(it).apply { setAnchorView(this@apply) }
                setMediaController(controller)
                setOnPreparedListener { start() }
            }
        },
        modifier = Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black),
    )
}

@Composable
private fun AudioViewer(file: File) {
    val player = remember(file) { MediaPlayer() }
    var playing by remember(file) { mutableStateOf(false) }
    var position by remember(file) { mutableIntStateOf(0) }
    var duration by remember(file) { mutableIntStateOf(0) }
    var error by remember(file) { mutableStateOf<String?>(null) }

    DisposableEffect(player) {
        val listener = MediaPlayer.OnPreparedListener { media ->
            duration = media.duration
            media.start()
            playing = true
        }
        player.setOnPreparedListener(listener)
        player.setOnCompletionListener { playing = false }
        player.setOnErrorListener { _, _, _ -> error = "Cannot play this audio format."; playing = false; true }
        runCatching {
            player.setDataSource(file.absolutePath)
            player.prepareAsync()
        }.onFailure { error = "Cannot play this audio format: ${it.message}" }
        onDispose {
            runCatching { player.stop() }
            player.release()
        }
    }

    LaunchedEffect(playing) {
        while (playing && isActive) {
            position = runCatching { player.currentPosition }.getOrDefault(0)
            delay(400)
        }
    }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(file.name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        if (error != null) {
            Text(error!!, color = MaterialTheme.colorScheme.error)
        } else {
            IconButton(
                onClick = {
                    if (playing) { player.pause(); playing = false }
                    else { player.start(); playing = true }
                },
                modifier = Modifier.size(72.dp),
            ) {
                Icon(
                    if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (playing) "Pause" else "Play",
                    modifier = Modifier.size(48.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Slider(
                value = position.toFloat().coerceIn(0f, duration.toFloat().coerceAtLeast(1f)),
                onValueChange = { position = it.toInt() },
                onValueChangeFinished = { runCatching { player.seekTo(position) } },
                valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(position), style = MaterialTheme.typography.labelSmall)
                Text(formatTime(duration), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private fun formatTime(ms: Int): String {
    val total = ms / 1000
    return "%d:%02d".format(Locale.ROOT, total / 60, total % 60)
}

@Composable
private fun ZipListViewer(file: File, onOpenExternal: () -> Unit) {
    val entries = remember(file) {
        runCatching {
            ZipFile(file).use { zip -> zip.entries().toList().filter { !it.isDirectory }.map { it.name to it.size } }
        }.getOrElse { emptyList() }
    }
    Column(Modifier.fillMaxSize()) {
        Text(
            "${entries.size} files inside this ZIP • extract with a file/app manager to use them",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            items(entries) { (name, size) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    Text(BotApiTelegramClient.formatBytes(size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider()
            }
        }
        if (entries.isEmpty()) {
            UnsupportedView(file, onOpenExternal)
        }
    }
}

@Composable
private fun UnsupportedView(file: File, onOpenExternal: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("No built-in preview for this format", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text("${file.name} (${BotApiTelegramClient.formatBytes(file.length())})", textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Button(onClick = onOpenExternal) { Text("Open with another app") }
    }
}

private fun fileUri(context: android.content.Context, file: File) =
    androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

private fun openExternal(context: android.content.Context, file: File, mime: String?) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(fileUri(context, file), mime ?: "application/octet-stream")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Open with")) }
}

private fun shareLocal(context: android.content.Context, file: File, mime: String?) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime ?: "application/octet-stream"
        putExtra(Intent.EXTRA_STREAM, fileUri(context, file))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Share file")) }
}

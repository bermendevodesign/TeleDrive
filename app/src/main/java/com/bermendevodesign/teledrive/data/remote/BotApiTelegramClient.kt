package com.bermendevodesign.teledrive.data.remote

import com.bermendevodesign.teledrive.domain.model.AppResult
import com.bermendevodesign.teledrive.domain.model.TelegramConfig
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.logging.HttpLoggingInterceptor
import okio.BufferedSink
import okio.source
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

/**
 * Telegram Bot API implementation.
 *
 * Limits (important): Bot API getFile/download is limited to ~20 MB and sendDocument
 * upload to ~50 MB for bots. The UI surfaces these errors clearly. For larger personal
 * cloud use, swap this class for a TDLib (MTProto) implementation behind
 * [TelegramStorageClient].
 */
class BotApiTelegramClient(
    private val gson: Gson = Gson(),
) : TelegramStorageClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        })
        .build()

    override suspend fun testConnection(config: TelegramConfig): AppResult<String> = withContext(Dispatchers.IO) {
        if (!config.isConfigured) return@withContext AppResult.Error("Bot token and channel ID are required.")
        try {
            val me = apiGet(config, "getMe")
            val username = me.getAsJsonObject("result")?.get("username")?.asString ?: "bot"
            val chat = apiGet(config, "getChat?chat_id=${encode(config.channelId)}")
            val title = chat.getAsJsonObject("result")?.get("title")?.asString
                ?: chat.getAsJsonObject("result")?.get("username")?.asString
                ?: config.channelId
            // Verify we can post by requesting chat member/admin status is not strictly required;
            // posting permission is validated on first upload. getChat confirms the channel is reachable.
            AppResult.Success("Connected as @$username. Channel: $title")
        } catch (e: Exception) {
            AppResult.Error(humanError(e), e)
        }
    }

    override suspend fun uploadFile(
        config: TelegramConfig,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        inputStream: InputStream,
        caption: String,
        onProgress: (bytesSent: Long, totalBytes: Long) -> Unit,
    ): AppResult<TelegramUploadResult> = withContext(Dispatchers.IO) {
        if (!config.isConfigured) return@withContext AppResult.Error("Telegram is not configured. Open Setup first.")
        // Bot API upload limit is 50 MB for sendDocument.
        val maxBotUpload = 50L * 1024L * 1024L
        if (sizeBytes > maxBotUpload) {
            return@withContext AppResult.Error(
                "This file is ${formatBytes(sizeBytes)}, which exceeds the Telegram Bot API upload limit of 50 MB. " +
                    "Use a smaller file, or switch the transport to a TDLib/MTProto client for large-file support."
            )
        }
        try {
            val body = ProgressRequestBody(
                inputStream = inputStream,
                contentType = mimeType.toMediaTypeOrNull() ?: "application/octet-stream".toMediaTypeOrNull()!!,
                contentLength = sizeBytes,
                onProgress = onProgress,
            )
            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("chat_id", config.channelId)
                .addFormDataPart("caption", caption.take(1024))
                .addFormDataPart("document", fileName, body)
                .addFormDataPart("disable_content_type_detection", "false")
                .build()

            val request = Request.Builder()
                .url(apiUrl(config, "sendDocument"))
                .post(multipart)
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = runCatching { gson.fromJson(raw, JsonObject::class.java) }.getOrNull()
                if (!response.isSuccessful || json?.get("ok")?.asBoolean != true) {
                    val desc = json?.get("description")?.asString ?: "HTTP ${response.code}"
                    return@withContext AppResult.Error(mapTelegramError(desc))
                }
                val result = json.getAsJsonObject("result")
                val messageId = result.get("message_id").asLong
                val doc = result.getAsJsonObject("document")
                    ?: result.getAsJsonObject("video")
                    ?: result.getAsJsonObject("audio")
                    ?: result.getAsJsonObject("sticker")
                val fileId = doc?.get("file_id")?.asString ?: ""
                val uniqueId = doc?.get("file_unique_id")?.asString
                val remoteName = doc?.get("file_name")?.asString ?: fileName
                val remoteSize = doc?.get("file_size")?.asLong ?: sizeBytes
                if (fileId.isBlank()) {
                    return@withContext AppResult.Error("Upload succeeded but Telegram did not return a file_id.")
                }
                AppResult.Success(
                    TelegramUploadResult(
                        messageId = messageId,
                        fileId = fileId,
                        fileUniqueId = uniqueId,
                        fileName = remoteName,
                        sizeBytes = remoteSize,
                    )
                )
            }
        } catch (e: Exception) {
            AppResult.Error(humanError(e), e)
        }
    }

    override suspend fun downloadFile(
        config: TelegramConfig,
        fileId: String,
        destination: File,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit,
    ): AppResult<File> = withContext(Dispatchers.IO) {
        if (!config.isConfigured) return@withContext AppResult.Error("Telegram is not configured.")
        try {
            val meta = apiGet(config, "getFile?file_id=${encode(fileId)}")
            val result = meta.getAsJsonObject("result")
            val filePath = result?.get("file_path")?.asString
                ?: return@withContext AppResult.Error("Telegram did not return a file_path. The file may be too large for Bot API downloads (20 MB limit) or the file_id expired.")
            val total = result.get("file_size")?.asLong ?: -1L
            if (total > 20L * 1024L * 1024L) {
                return@withContext AppResult.Error(
                    "This file is ${formatBytes(total)}, which exceeds the Telegram Bot API download limit of 20 MB. " +
                        "Use a TDLib/MTProto client for large-file support."
                )
            }
            val url = "https://api.telegram.org/file/bot${config.botToken}/$filePath"
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext AppResult.Error("Download failed: HTTP ${response.code}")
                }
                val body = response.body ?: return@withContext AppResult.Error("Download failed: empty response body.")
                destination.parentFile?.mkdirs()
                destination.outputStream().use { out ->
                    val source = body.byteStream()
                    val buf = ByteArray(DEFAULT_BUFFER_SIZE)
                    var readTotal = 0L
                    while (true) {
                        ensureActive()
                        val n = source.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        readTotal += n
                        onProgress(readTotal, if (total > 0) total else body.contentLength())
                    }
                    out.flush()
                }
            }
            AppResult.Success(destination)
        } catch (e: Exception) {
            destination.delete()
            AppResult.Error(humanError(e), e)
        }
    }

    override suspend fun deleteMessage(config: TelegramConfig, messageId: Long): AppResult<Unit> = withContext(Dispatchers.IO) {
        if (!config.isConfigured) return@withContext AppResult.Error("Telegram is not configured.")
        try {
            val json = apiPostForm(config, "deleteMessage", mapOf("chat_id" to config.channelId, "message_id" to messageId.toString()))
            val ok = json.get("ok")?.asBoolean == true
            if (!ok) {
                val desc = json.get("description")?.asString ?: "Unknown error"
                return@withContext AppResult.Error(mapTelegramError(desc))
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(humanError(e), e)
        }
    }

    private fun apiGet(config: TelegramConfig, methodAndQuery: String): JsonObject {
        val request = Request.Builder().url(apiUrl(config, methodAndQuery)).get().build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val json = runCatching { gson.fromJson(raw, JsonObject::class.java) }.getOrNull()
                ?: throw IOException("Unexpected Telegram response: ${raw.take(200)}")
            if (!response.isSuccessful || json.get("ok")?.asBoolean != true) {
                val desc = json.get("description")?.asString ?: "HTTP ${response.code}"
                throw IOException(desc)
            }
            return json
        }
    }

    private fun apiPostForm(config: TelegramConfig, method: String, fields: Map<String, String>): JsonObject {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM).apply {
            fields.forEach { (k, v) -> addFormDataPart(k, v) }
        }.build()
        val request = Request.Builder().url(apiUrl(config, method)).post(body).build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            return runCatching { gson.fromJson(raw, JsonObject::class.java) }.getOrNull()
                ?: throw IOException("Unexpected Telegram response: ${raw.take(200)}")
        }
    }

    private fun apiUrl(config: TelegramConfig, methodAndQuery: String): String =
        "https://api.telegram.org/bot${config.botToken}/$methodAndQuery"

    private fun encode(value: String): String = java.net.URLEncoder.encode(value, Charsets.UTF_8.name())

    private fun humanError(e: Exception): String = when (e) {
        is SocketTimeoutException -> "Network timeout while contacting Telegram. Check your connection and try again."
        is IOException -> mapTelegramError(e.message ?: "Network error")
        else -> e.message ?: "Unexpected error"
    }

    private fun mapTelegramError(description: String): String {
        val d = description.lowercase()
        return when {
            "unauthorized" in d -> "Invalid bot token. Check the token from @BotFather."
            "chat not found" in d -> "Channel not found. Make sure the channel ID is correct and the bot is added as an admin."
            "not enough rights" in d || "administrator" in d -> "The bot needs permission to post/read messages in this channel. Add it as an admin."
            "too many requests" in d || "retry after" in d -> "Telegram rate limit reached. Please wait a moment and retry. ($description)"
            "file is too big" in d -> "File is too large for Telegram Bot API. Bot uploads are limited to 50 MB and downloads to 20 MB."
            "message to delete not found" in d -> "The Telegram message was already deleted."
            else -> description
        }
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes < 1024) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024) return String.format("%.1f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024) return String.format("%.1f MB", mb)
            val gb = mb / 1024.0
            return String.format("%.2f GB", gb)
        }
    }
}

/** Streams request body with progress callbacks for OkHttp uploads. */
private class ProgressRequestBody(
    private val inputStream: InputStream,
    private val contentType: okhttp3.MediaType,
    private val contentLength: Long,
    private val onProgress: (bytesSent: Long, totalBytes: Long) -> Unit,
) : RequestBody() {
    override fun contentType() = contentType
    override fun contentLength(): Long = contentLength
    override fun writeTo(sink: BufferedSink) {
        inputStream.source().use { source ->
            var total = 0L
            var read: Long
            val bufSize = 8_192L
            while (source.read(sink.buffer, bufSize).also { read = it } != -1L) {
                sink.flush()
                total += read
                onProgress(total, contentLength)
            }
        }
    }
}

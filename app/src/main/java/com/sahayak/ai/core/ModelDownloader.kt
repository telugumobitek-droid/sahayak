package com.sahayak.ai.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed class DownloadState {
    data object NotDownloaded : DownloadState()
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : DownloadState() {
        val progress: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data class Paused(val downloadedBytes: Long, val totalBytes: Long, val reason: String) : DownloadState()
    data class Ready(val modelFile: File) : DownloadState()
    data class Error(val message: String) : DownloadState()
}

/**
 * Downloads the open-weight Qwen2.5-1.5B-Instruct (Apache 2.0) model once
 * into app-private storage with HTTP Range resume support.
 */
class ModelDownloader(private val context: Context) {

    companion object {
        // Default open-weight Apache 2.0 LiteRT-LM / GGUF model URL (user can also override in Stage 2 settings)
        const val MODEL_FILE_NAME = "qwen2.5-1.5b-instruct-q4.litertlm"
        const val PART_FILE_NAME = "$MODEL_FILE_NAME.part"
        const val MODEL_URL =
            "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv1280.task"
        const val LICENSE_NAME = "Apache 2.0"
    }

    private val modelDir: File by lazy {
        File(context.filesDir, "models").apply { mkdirs() }
    }

    val modelFile: File get() = File(modelDir, MODEL_FILE_NAME)
    private val partFile: File get() = File(modelDir, PART_FILE_NAME)

    private val _state = MutableStateFlow<DownloadState>(initialState())
    val state: StateFlow<DownloadState> = _state.asStateFlow()

    @Volatile
    private var cancelled = false

    private fun initialState(): DownloadState {
        return when {
            modelFile.exists() && modelFile.length() > 10_000_000L -> DownloadState.Ready(modelFile)
            partFile.exists() && partFile.length() > 0L ->
                DownloadState.Paused(partFile.length(), 0L, "Download paused — tap Resume to continue.")
            else -> DownloadState.NotDownloaded
        }
    }

    fun pause() {
        cancelled = true
    }

    suspend fun downloadOrResume(urlStr: String = MODEL_URL) = withContext(Dispatchers.IO) {
        if (modelFile.exists() && modelFile.length() > 10_000_000L) {
            _state.value = DownloadState.Ready(modelFile)
            return@withContext
        }

        val health = DeviceCheck.inspect(context)
        if (!health.canDownloadModel) {
            _state.value = DownloadState.Error(
                health.warningMessage ?: "Not enough free storage to download model."
            )
            return@withContext
        }

        cancelled = false
        var existingBytes = if (partFile.exists()) partFile.length() else 0L
        var conn: HttpURLConnection? = null

        try {
            val url = URL(urlStr)
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                if (existingBytes > 0L) {
                    setRequestProperty("Range", "bytes=$existingBytes-")
                }
            }
            conn.connect()

            val code = conn.responseCode
            val isResumed = (code == HttpURLConnection.HTTP_PARTIAL)
            if (!isResumed && code != HttpURLConnection.HTTP_OK) {
                _state.value = DownloadState.Error("Download failed (HTTP $code). Tap Retry.")
                return@withContext
            }

            if (!isResumed && existingBytes > 0L) {
                // Server ignored Range header; restart cleanly
                existingBytes = 0L
            }

            val contentLen = conn.contentLengthLong
            val totalBytes = if (contentLen > 0L) existingBytes + contentLen else 0L

            _state.value = DownloadState.Downloading(existingBytes, totalBytes)

            conn.inputStream.use { input ->
                FileOutputStream(partFile, isResumed).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = existingBytes
                    var lastEmit = 0L
                    while (!cancelled) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 200L) {
                            _state.value = DownloadState.Downloading(downloaded, totalBytes)
                            lastEmit = now
                        }
                    }
                    output.fd.sync()

                    if (cancelled) {
                        _state.value = DownloadState.Paused(downloaded, totalBytes, "Paused. Tap Resume anytime.")
                        return@withContext
                    }
                }
            }

            if (modelFile.exists()) modelFile.delete()
            if (partFile.renameTo(modelFile)) {
                _state.value = DownloadState.Ready(modelFile)
            } else {
                _state.value = DownloadState.Error("Could not finalize downloaded model file.")
            }
        } catch (e: Exception) {
            val saved = if (partFile.exists()) partFile.length() else 0L
            if (saved > 0L) {
                _state.value = DownloadState.Paused(saved, 0L, "Connection interrupted. Tap Resume.")
            } else {
                _state.value = DownloadState.Error(e.message ?: "Network error while downloading model.")
            }
        } finally {
            conn?.disconnect()
        }
    }
}

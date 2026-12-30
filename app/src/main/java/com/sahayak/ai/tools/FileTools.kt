package com.sahayak.ai.tools

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

/**
 * Reads and writes ONLY user-selected files via Android Storage Access Framework.
 * Callers MUST show an explicit user confirmation dialog before invoking writeText().
 */
object FileTools {
    private const val MAX_READ_CHARS = 50_000

    suspend fun readText(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val text = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(StandardCharsets.UTF_8).readText().take(MAX_READ_CHARS)
            } ?: return@withContext Result.failure(IllegalStateException("Could not open selected file."))
            Result.success(text)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun writeText(context: Context, uri: Uri, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(content.toByteArray(StandardCharsets.UTF_8))
                out.flush()
            } ?: return@withContext Result.failure(IllegalStateException("Could not write to selected file."))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

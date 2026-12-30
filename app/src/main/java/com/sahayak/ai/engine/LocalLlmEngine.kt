package com.sahayak.ai.engine

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.sahayak.ai.core.DeviceCheck
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

sealed class EngineStatus {
    data object Unloaded : EngineStatus()
    data class Loading(val backendLabel: String) : EngineStatus()
    data class Ready(val backendLabel: String) : EngineStatus()
    data class Error(val message: String) : EngineStatus()
}

/**
 * Single-owner wrapper around Google AI Edge LiteRT-LM.
 * Follows strict rules:
 * - Never initialize on the main thread.
 * - One single-thread executor owns Engine and Conversation.
 * - Close each AutoCloseable at most once (never close if initialize threw).
 * - Tries GPU first, then falls back cleanly to CPU.
 */
class LocalLlmEngine(private val context: Context) {

    private val tag = "SahayakLLM"
    private val singleExecutor = Executors.newSingleThreadExecutor()
    private val dispatcher = singleExecutor.asCoroutineDispatcher()

    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var loadedModelPath: String? = null
    private var loadedSystemPrompt: String? = null
    private val cancelRequested = AtomicBoolean(false)

    private val _status = MutableStateFlow<EngineStatus>(EngineStatus.Unloaded)
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    suspend fun loadIfNeeded(modelFile: File, systemPrompt: String): Result<String> =
        withContext(dispatcher) {
            if (!modelFile.exists()) {
                val msg = "Model file not found. Download it first."
                _status.value = EngineStatus.Error(msg)
                return@withContext Result.failure(IllegalStateException(msg))
            }

            val health = DeviceCheck.inspect(context)
            if (!health.canLoadModel) {
                unloadInternal()
                val msg = health.warningMessage ?: "Low RAM — close background apps and try again."
                _status.value = EngineStatus.Error(msg)
                return@withContext Result.failure(IllegalStateException(msg))
            }

            if (engine != null && loadedModelPath == modelFile.absolutePath && loadedSystemPrompt == systemPrompt) {
                val cur = _status.value
                if (cur is EngineStatus.Ready) return@withContext Result.success(cur.backendLabel)
            }

            // Clean up any previous instance before re-initializing
            unloadInternal()

            // Try GPU first, fall back to CPU automatically
            val attempts = listOf<Pair<Backend, String>>(
                Backend.GPU() to "GPU",
                Backend.CPU() to "CPU"
            )

            var lastError: Throwable? = null
            for ((backend, label) in attempts) {
                try {
                    _status.value = EngineStatus.Loading(label)
                    val cfg = EngineConfig(
                        modelPath = modelFile.absolutePath,
                        backend = backend,
                        cacheDir = context.cacheDir.absolutePath
                    )
                    val candidate = Engine(cfg)
                    candidate.initialize()
                    // Store only after initialize() returns without throwing
                    engine = candidate
                    conversation = candidate.createConversation(
                        ConversationConfig(
                            systemInstruction = Contents.of(systemPrompt)
                        )
                    )
                    loadedModelPath = modelFile.absolutePath
                    loadedSystemPrompt = systemPrompt
                    _status.value = EngineStatus.Ready(label)
                    Log.i(tag, "Loaded model on $label backend")
                    return@withContext Result.success(label)
                } catch (t: Throwable) {
                    Log.w(tag, "Failed loading on $label backend: ${t.message}")
                    lastError = t
                }
            }

            val errMsg = lastError?.message ?: "Could not load on-device model."
            _status.value = EngineStatus.Error(errMsg)
            Result.failure(lastError ?: RuntimeException(errMsg))
        }

    fun generateStream(userPrompt: String): Flow<String> = callbackFlow {
        cancelRequested.set(false)
        val conv = conversation
        if (conv == null) {
            close(IllegalStateException("Model is not loaded."))
            return@callbackFlow
        }

        try {
            conv.sendMessageAsync(userPrompt).collect { chunk ->
                if (cancelRequested.get()) {
                    close()
                    return@collect
                }
                val text = chunk.toString()
                if (text.isNotEmpty()) {
                    trySend(text)
                }
            }
            close()
        } catch (t: Throwable) {
            if (!cancelRequested.get()) {
                close(t)
            } else {
                close()
            }
        }

        awaitClose {
            cancelRequested.set(true)
        }
    }.flowOn(dispatcher)

    fun stopGeneration() {
        cancelRequested.set(true)
        singleExecutor.execute {
            try {
                conversation?.cancelProcess()
            } catch (t: Throwable) {
                Log.w(tag, "Cancel ignored: ${t.message}")
            }
        }
    }

    /** Safe to call from Application.onTrimMemory() under low memory pressure. */
    fun unloadAsync() {
        cancelRequested.set(true)
        singleExecutor.execute {
            unloadInternal()
        }
    }

    private fun unloadInternal() {
        val conv = conversation
        conversation = null
        if (conv != null) {
            try {
                conv.close()
            } catch (t: Throwable) {
                Log.w(tag, "Conversation close warning: ${t.message}")
            }
        }
        val eng = engine
        engine = null
        if (eng != null) {
            try {
                eng.close()
            } catch (t: Throwable) {
                Log.w(tag, "Engine close warning: ${t.message}")
            }
        }
        loadedModelPath = null
        loadedSystemPrompt = null
        _status.value = EngineStatus.Unloaded
    }
}

package com.sahayak.ai.ui.chat

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sahayak.ai.SahayakApp
import com.sahayak.ai.core.DeviceCheck
import com.sahayak.ai.core.DeviceHealth
import com.sahayak.ai.core.DownloadState
import com.sahayak.ai.data.db.AgentEntity
import com.sahayak.ai.data.db.ConversationEntity
import com.sahayak.ai.data.db.MemoryEntity
import com.sahayak.ai.data.db.MessageEntity
import com.sahayak.ai.data.db.ScheduledTaskEntity
import com.sahayak.ai.engine.EngineStatus
import com.sahayak.ai.schedule.TaskScheduler
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SahayakApp
    private val db = app.database
    private val downloader = app.modelDownloader
    private val engine = app.llmEngine

    val downloadState: StateFlow<DownloadState> = downloader.state
    val engineStatus: StateFlow<EngineStatus> = engine.status

    private val _deviceHealth = MutableStateFlow(DeviceCheck.inspect(app))
    val deviceHealth: StateFlow<DeviceHealth> = _deviceHealth.asStateFlow()

    private val _agents = MutableStateFlow<List<AgentEntity>>(emptyList())
    val agents: StateFlow<List<AgentEntity>> = _agents.asStateFlow()

    private val _agent = MutableStateFlow<AgentEntity?>(null)
    val agent: StateFlow<AgentEntity?> = _agent.asStateFlow()

    private val _memories = MutableStateFlow<List<MemoryEntity>>(emptyList())
    val memories: StateFlow<List<MemoryEntity>> = _memories.asStateFlow()

    private val _scheduledTasks = MutableStateFlow<List<ScheduledTaskEntity>>(emptyList())
    val scheduledTasks: StateFlow<List<ScheduledTaskEntity>> = _scheduledTasks.asStateFlow()

    private val _conversationId = MutableStateFlow<Long?>(null)
    private val _messages = MutableStateFlow<List<MessageEntity>>(emptyList())
    val messages: StateFlow<List<MessageEntity>> = _messages.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _errorText = MutableStateFlow<String?>(null)
    val errorText: StateFlow<String?> = _errorText.asStateFlow()

    private var streamJob: Job? = null
    private var downloadJob: Job? = null
    private var memoryJob: Job? = null
    private var messagesJob: Job? = null

    init {
        viewModelScope.launch {
            refreshHealth()
            db.agentDao().observeAll().collect { list ->
                _agents.value = list
                val currentId = _agent.value?.id
                val active = list.firstOrNull { it.id == currentId } ?: list.firstOrNull() ?: return@collect
                val changed = (_agent.value?.id != active.id)
                _agent.value = active
                if (changed || _conversationId.value == null) {
                    loadAgentContext(active)
                }
            }
        }
        viewModelScope.launch {
            db.scheduledTaskDao().observeAll().collect {
                _scheduledTasks.value = it
            }
        }
    }

    fun createTask(title: String, prompt: String, intervalMinutes: Long) {
        val activeAgentId = _agent.value?.id ?: 1L
        viewModelScope.launch {
            val task = ScheduledTaskEntity(
                agentId = activeAgentId,
                title = title,
                prompt = prompt,
                intervalMinutes = intervalMinutes,
                enabled = true,
                nextRunAt = System.currentTimeMillis() + intervalMinutes * 60_000L
            )
            val id = db.scheduledTaskDao().insert(task)
            TaskScheduler.schedule(app, task.copy(id = id))
        }
    }

    fun toggleTask(task: ScheduledTaskEntity, enabled: Boolean) {
        viewModelScope.launch {
            val updated = task.copy(enabled = enabled)
            db.scheduledTaskDao().update(updated)
            if (enabled) TaskScheduler.schedule(app, updated)
            else TaskScheduler.cancel(app, updated.id)
        }
    }

    fun deleteTask(task: ScheduledTaskEntity) {
        viewModelScope.launch {
            TaskScheduler.cancel(app, task.id)
            db.scheduledTaskDao().delete(task)
        }
    }

    private suspend fun loadAgentContext(active: AgentEntity) {
        observeMemories(active.id)
        val convs = db.chatDao().observeConversations(active.id).firstOrNull().orEmpty()
        val convId = convs.firstOrNull()?.id ?: db.chatDao().insertConversation(
            ConversationEntity(agentId = active.id, title = "Main Chat")
        )
        _conversationId.value = convId
        observeMessages(convId)
    }

    fun switchAgent(agent: AgentEntity) {
        if (_isGenerating.value) stopGenerating()
        _agent.value = agent
        viewModelScope.launch {
            loadAgentContext(agent)
        }
    }

    fun createAgent(name: String, role: String, instructions: String) {
        viewModelScope.launch {
            val newId = db.agentDao().insert(
                AgentEntity(name = name, role = role, instructions = instructions)
            )
            db.chatDao().insertConversation(ConversationEntity(agentId = newId, title = "Main Chat"))
            db.agentDao().getById(newId)?.let { switchAgent(it) }
        }
    }

    fun updateAgent(agent: AgentEntity, name: String, role: String, instructions: String) {
        viewModelScope.launch {
            db.agentDao().update(agent.copy(name = name, role = role, instructions = instructions))
        }
    }

    fun deleteAgent(agent: AgentEntity) {
        if (_agents.value.size <= 1) return
        viewModelScope.launch {
            db.agentDao().delete(agent)
        }
    }

    private fun observeMemories(agentId: Long) {
        memoryJob?.cancel()
        memoryJob = viewModelScope.launch {
            db.memoryDao().observeForAgent(agentId).collect {
                _memories.value = it
            }
        }
    }

    fun addMemory(fact: String) {
        val active = _agent.value ?: return
        val trimmed = fact.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            db.memoryDao().insert(MemoryEntity(agentId = active.id, fact = trimmed))
        }
    }

    fun updateMemory(memory: MemoryEntity, updatedFact: String) {
        val trimmed = updatedFact.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            db.memoryDao().update(memory.copy(fact = trimmed, updatedAt = System.currentTimeMillis()))
        }
    }

    fun deleteMemory(memory: MemoryEntity) {
        viewModelScope.launch {
            db.memoryDao().delete(memory)
        }
    }

    private fun observeMessages(convId: Long) {
        messagesJob?.cancel()
        messagesJob = viewModelScope.launch {
            db.chatDao().observeMessages(convId).collect {
                _messages.value = it
            }
        }
    }

    fun refreshHealth() {
        _deviceHealth.value = DeviceCheck.inspect(app)
    }

    fun onInputChange(value: String) {
        _inputText.value = value
    }

    fun startOrResumeDownload() {
        if (downloadJob?.isActive == true) return
        refreshHealth()
        downloadJob = viewModelScope.launch {
            downloader.downloadOrResume()
        }
    }

    fun pauseDownload() {
        downloader.pause()
    }

    fun clearError() {
        _errorText.value = null
    }

    fun clearChat() {
        val convId = _conversationId.value ?: return
        if (_isGenerating.value) stopGenerating()
        viewModelScope.launch {
            db.chatDao().clearConversation(convId)
        }
    }

    fun stopGenerating() {
        engine.stopGeneration()
        streamJob?.cancel()
        streamJob = null
        _isGenerating.value = false
    }

    fun sendMessage() {
        val prompt = _inputText.value.trim()
        val convId = _conversationId.value ?: return
        val activeAgent = _agent.value ?: return
        if (prompt.isEmpty() || _isGenerating.value) return

        val dl = downloadState.value
        if (dl !is DownloadState.Ready) {
            _errorText.value = "Download the offline AI model first to start chatting."
            return
        }

        _inputText.value = ""
        _errorText.value = null
        _isGenerating.value = true

        streamJob = viewModelScope.launch {
            // Save user message immediately in Room
            db.chatDao().insertMessage(
                MessageEntity(conversationId = convId, role = "user", content = prompt)
            )
            db.chatDao().touchConversation(convId)

            // Create placeholder assistant message for live streaming
            val replyId = db.chatDao().insertMessage(
                MessageEntity(conversationId = convId, role = "assistant", content = "")
            )

            try {
                // Inject agent instructions + saved memories (Stage 2 adds memory editor UI)
                val memories = db.memoryDao().getForAgent(activeAgent.id)
                val systemPrompt = buildString {
                    append(activeAgent.instructions.trim())
                    if (memories.isNotEmpty()) {
                        append("\n\nRemembered facts about the user:\n")
                        memories.forEach { append("- ${it.fact}\n") }
                    }
                }

                val loadResult = engine.loadIfNeeded(dl.modelFile, systemPrompt)
                if (loadResult.isFailure) {
                    val msg = loadResult.exceptionOrNull()?.message ?: "Failed to load model."
                    db.chatDao().updateMessageContent(replyId, "Error: $msg")
                    _errorText.value = msg
                    return@launch
                }

                val acc = StringBuilder()
                engine.generateStream(prompt).collect { chunk ->
                    acc.append(chunk)
                    db.chatDao().updateMessageContent(replyId, acc.toString())
                }
                if (acc.isEmpty()) {
                    db.chatDao().updateMessageContent(replyId, "(Stopped)")
                }
            } catch (t: Throwable) {
                val msg = t.message ?: "Generation stopped."
                _errorText.value = msg
            } finally {
                _isGenerating.value = false
                refreshHealth()
            }
        }
    }
}

package com.sahayak.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sahayak.ai.ui.agents.AgentsScreen
import com.sahayak.ai.ui.chat.ChatScreen
import com.sahayak.ai.ui.chat.ChatViewModel
import com.sahayak.ai.ui.memory.MemoryScreen
import com.sahayak.ai.ui.schedule.ScheduleScreen
import com.sahayak.ai.ui.theme.SahayakTheme
import com.sahayak.ai.ui.tools.ToolsScreen

private enum class SahayakRoute { CHAT, MEMORY, AGENTS, TOOLS, SCHEDULE }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SahayakTheme {
                val vm: ChatViewModel = viewModel()
                var route by remember { mutableStateOf(SahayakRoute.CHAT) }

                when (route) {
                    SahayakRoute.MEMORY -> {
                        val agent by vm.agent.collectAsState()
                        val memories by vm.memories.collectAsState()
                        MemoryScreen(
                            agentName = agent?.name ?: "Sahayak",
                            memories = memories,
                            onBack = { route = SahayakRoute.CHAT },
                            onAdd = { vm.addMemory(it) },
                            onUpdate = { item, updated -> vm.updateMemory(item, updated) },
                            onDelete = { vm.deleteMemory(it) }
                        )
                    }
                    SahayakRoute.AGENTS -> {
                        val agents by vm.agents.collectAsState()
                        val activeAgent by vm.agent.collectAsState()
                        AgentsScreen(
                            agents = agents,
                            activeAgentId = activeAgent?.id,
                            onBack = { route = SahayakRoute.CHAT },
                            onSelect = { vm.switchAgent(it) },
                            onCreate = { n, r, i -> vm.createAgent(n, r, i) },
                            onUpdate = { a, n, r, i -> vm.updateAgent(a, n, r, i) },
                            onDelete = { vm.deleteAgent(it) }
                        )
                    }
                    SahayakRoute.TOOLS -> {
                        ToolsScreen(
                            onBack = { route = SahayakRoute.CHAT },
                            onSendToChat = { vm.onInputChange(it) }
                        )
                    }
                    SahayakRoute.SCHEDULE -> {
                        val tasks by vm.scheduledTasks.collectAsState()
                        ScheduleScreen(
                            tasks = tasks,
                            onBack = { route = SahayakRoute.CHAT },
                            onCreate = { t, p, mins -> vm.createTask(t, p, mins) },
                            onToggle = { task, enabled -> vm.toggleTask(task, enabled) },
                            onDelete = { vm.deleteTask(it) }
                        )
                    }
                    SahayakRoute.CHAT -> {
                        ChatScreen(
                            viewModel = vm,
                            onOpenAgents = { route = SahayakRoute.AGENTS },
                            onOpenMemory = { route = SahayakRoute.MEMORY },
                            onOpenTools = { route = SahayakRoute.TOOLS },
                            onOpenSchedule = { route = SahayakRoute.SCHEDULE }
                        )
                    }
                }
            }
        }
    }
}

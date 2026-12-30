# Sahayak — Offline On-Device Android AI Assistant

**Sahayak** is an original Android AI assistant built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room**, **WorkManager**, and **Google AI Edge LiteRT-LM**.

- **No cloud AI APIs, no API keys, no AI accounts.**
- **Model:** `Qwen2.5-1.5B-Instruct` (**Apache 2.0 license**, open-weight, downloaded once on first run with HTTP `Range` resume support).
- **Internet use:** Strictly limited to the one-time model download and optional web tools. All chat works **100% offline**.

## Features Implemented
1. **Chat with History (`ChatScreen.kt`)**: Room-persisted chats, live streaming replies via LiteRT-LM (GPU first, automatic CPU fallback), **Stop** button, RAM/storage health check, and automatic low-memory model unload (`onTrimMemory`).
2. **Editable Memory per Agent (`MemoryScreen.kt`)**: Add, edit, and delete facts per agent. Automatically injected into that agent's offline system prompt.
3. **Multiple Agents (`AgentsScreen.kt`)**: Create, edit, delete, and switch between agents — each with its own name, role, instructions, memory, and chat history.
4. **Tools & Permission Gate (`ToolsScreen.kt`)**:
   - **Calculator**: Safe offline recursive-descent evaluator.
   - **Web Search & Page Reader**: No-paid-key DuckDuckGo search + reader with explicit source URLs and `<untrusted_web_data>` prompt-injection boundary.
   - **File Read/Write**: Android Storage Access Framework picker with a **mandatory confirmation dialog** before writing any file.
5. **Scheduled Tasks (`ScheduleScreen.kt`)**: WorkManager periodic tasks (`15m`, `1h`, `6h`, `12h`, `24h`) with local notifications.

## How to Build & Install the APK

1. Open `/home/antigravity/sahayak` in **Android Studio** (JDK 17, Android SDK 35).
2. Let Gradle sync (downloads Compose, Room, WorkManager, and `litertlm-android:0.20.0`).
3. Build the installable APK:
   - **Android Studio:** `Build → Build Bundle(s) / APK(s) → Build APK(s)`
   - **Command line:**
     ```bash
     ./gradlew assembleDebug
     ```
4. The APK will be at:
   `app/build/outputs/apk/debug/app-debug.apk`
5. Copy `app-debug.apk` to your Android phone (`arm64-v8a`, Android 7.0+ recommended, 6+ GB RAM & 1.5+ GB free storage), tap it, allow **Install from unknown sources**, and open **Sahayak**.

## First-Run Phone Test Checklist
- [ ] **Stage 1 (Chat):** Verify RAM/storage readout, start model download, pause/resume, send a prompt offline (airplane mode), verify streaming & **Stop** button.
- [ ] **Stage 2 (Memory):** Open **Memory**, add a fact, return to chat and confirm the agent recalls it.
- [ ] **Stage 3 (Agents):** Open **Agents**, create a second agent, switch between agents, verify separate chats & memories.
- [ ] **Stage 4 (Tools):** Test Calculator offline, Web Search with source links, and File Save confirmation dialog.
- [ ] **Stage 5 (Schedule):** Create a 15-minute task, verify notification toggle and deletion.

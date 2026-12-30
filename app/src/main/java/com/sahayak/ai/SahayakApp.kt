package com.sahayak.ai

import android.app.Application
import android.content.ComponentCallbacks2
import com.sahayak.ai.core.ModelDownloader
import com.sahayak.ai.data.db.SahayakDatabase
import com.sahayak.ai.engine.LocalLlmEngine

class SahayakApp : Application() {
    lateinit var database: SahayakDatabase
        private set
    lateinit var modelDownloader: ModelDownloader
        private set
    lateinit var llmEngine: LocalLlmEngine
        private set

    override fun onCreate() {
        super.onCreate()
        database = SahayakDatabase.getInstance(this)
        modelDownloader = ModelDownloader(this)
        llmEngine = LocalLlmEngine(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        ) {
            llmEngine.unloadAsync()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        llmEngine.unloadAsync()
    }
}

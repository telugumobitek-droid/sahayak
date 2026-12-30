package com.sahayak.ai.core

import android.app.ActivityManager
import android.content.Context
import android.os.StatFs

data class DeviceHealth(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val freeStorageMb: Long,
    val isLowMemory: Boolean,
    val canDownloadModel: Boolean,
    val canLoadModel: Boolean,
    val warningMessage: String?
)

object DeviceCheck {
    // Qwen2.5-1.5B-Instruct (4-bit) needs ~1.0 GB storage + buffer, and ~1.6 GB free RAM safely
    const val MIN_STORAGE_MB = 1500L
    const val MIN_FREE_RAM_MB = 1200L

    fun inspect(context: Context): DeviceHealth {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)

        val totalRamMb = mi.totalMem / (1024L * 1024L)
        val availableRamMb = mi.availMem / (1024L * 1024L)

        val stat = StatFs(context.filesDir.absolutePath)
        val freeStorageMb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L)

        val canDownload = freeStorageMb >= MIN_STORAGE_MB
        val canLoad = !mi.lowMemory && availableRamMb >= MIN_FREE_RAM_MB

        val warning = when {
            !canDownload -> "Low storage: ${freeStorageMb} MB free. At least ${MIN_STORAGE_MB} MB is recommended."
            !canLoad -> "Low memory: ${availableRamMb} MB RAM free. Close background apps to avoid crashes."
            else -> null
        }

        return DeviceHealth(
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            freeStorageMb = freeStorageMb,
            isLowMemory = mi.lowMemory,
            canDownloadModel = canDownload,
            canLoadModel = canLoad,
            warningMessage = warning
        )
    }
}

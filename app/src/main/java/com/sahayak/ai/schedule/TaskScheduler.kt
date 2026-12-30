package com.sahayak.ai.schedule

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.sahayak.ai.data.db.ScheduledTaskEntity
import java.util.concurrent.TimeUnit

object TaskScheduler {
    private fun workName(taskId: Long) = "sahayak_task_$taskId"

    fun schedule(context: Context, task: ScheduledTaskEntity) {
        val interval = task.intervalMinutes.coerceAtLeast(15L)
        val data = Data.Builder()
            .putLong(ScheduledTaskWorker.KEY_TASK_ID, task.id)
            .putString(ScheduledTaskWorker.KEY_TITLE, task.title)
            .putString(ScheduledTaskWorker.KEY_PROMPT, task.prompt)
            .build()

        val request = PeriodicWorkRequestBuilder<ScheduledTaskWorker>(interval, TimeUnit.MINUTES)
            .setInputData(data)
            .setInitialDelay(interval, TimeUnit.MINUTES)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            workName(task.id),
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancel(context: Context, taskId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(taskId))
    }
}

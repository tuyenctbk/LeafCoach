package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.CareScheduleEngine
import com.example.data.local.LeafCoachDatabase
import com.example.util.NotificationHelper
import com.example.widget.LeafCoachWidget
import java.util.concurrent.TimeUnit

/**
 * Quiet daily WorkManager digest & reliability sweeper that wakes at the user's chosen
 * check-in hour, refreshes the home screen widget, and posts a single gentle digest
 * when summary-only mode is active (avoiding duplicate spam when per-plant cards are enabled).
 */
class MorningCheckInWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val settings = ReminderPreferences.load(context)

        // Keep the home screen widget fresh each morning
        runCatching { LeafCoachWidget.refreshAll(context) }

        if (!settings.enabled) {
            return Result.success()
        }

        val plants = runCatching {
            LeafCoachDatabase.getInstance(context).dao().getAllPlantsSnapshot()
        }.getOrDefault(emptyList())

        val now = System.currentTimeMillis()
        val duePlants = plants.filter { CareScheduleEngine.daysUntilCheck(it.nextCheckAt, now) <= 0 }

        if (!settings.perPlantScheduleEnabled) {
            // Digest-only mode: post a single consolidated check-in summary
            if (duePlants.isNotEmpty() || !settings.quietWhenNoneDue) {
                NotificationHelper.showCheckInSummaryNotification(
                    context = context,
                    duePlantNames = duePlants.map { it.name }
                )
            }
        } else if (duePlants.isEmpty() && !settings.quietWhenNoneDue) {
            // User explicitly opted into daily "all hydrated" check-in reassurance
            NotificationHelper.showCheckInSummaryNotification(
                context = context,
                duePlantNames = emptyList()
            )
        }

        // Reschedule tomorrow's exact morning check-in
        MorningCheckInScheduler.scheduleNext(context, settings)
        return Result.success()
    }
}

object MorningCheckInScheduler {
    private const val UNIQUE_WORK_NAME = "leafcoach_morning_digest"

    fun syncSchedule(context: Context): ReminderSettings {
        val settings = ReminderPreferences.load(context)
        if (settings.enabled) {
            scheduleNext(context, settings)
        } else {
            cancel(context)
        }
        return settings
    }

    fun scheduleNext(context: Context, settings: ReminderSettings = ReminderPreferences.load(context)) {
        val delayMs = ReminderPreferences.calculateInitialDelayMillis(
            hourOfDay = settings.hourOfDay,
            minute = settings.minute
        )
        val request = OneTimeWorkRequestBuilder<MorningCheckInWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .addTag(UNIQUE_WORK_NAME)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
    }
}

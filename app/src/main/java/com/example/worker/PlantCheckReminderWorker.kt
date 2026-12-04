package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.CareScheduleEngine
import com.example.data.local.LeafCoachDatabase
import com.example.data.local.PlantEntity
import com.example.util.NotificationHelper
import com.example.widget.LeafCoachWidget
import java.util.concurrent.TimeUnit

/**
 * Per-plant WorkManager worker scheduled directly from a plant's calculated [PlantEntity.nextCheckAt].
 * Re-validates the latest Room state before notifying so plants already watered early never
 * trigger stale reminders, and automatically reschedules the next check-back cycle.
 */
class PlantCheckReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val settings = ReminderPreferences.load(context)
        if (!settings.enabled || !settings.perPlantScheduleEnabled) {
            return Result.success()
        }

        val plantId = inputData.getLong(KEY_PLANT_ID, -1L)
        if (plantId <= 0L) return Result.success()

        val dao = LeafCoachDatabase.getInstance(context).dao()
        val plant = runCatching { dao.getPlantById(plantId) }.getOrNull()
            ?: return Result.success()

        // Keep home widgets synchronized whenever a scheduled check arrives
        runCatching { LeafCoachWidget.refreshAll(context) }

        val now = System.currentTimeMillis()
        val daysUntil = CareScheduleEngine.daysUntilCheck(plant.nextCheckAt, now)

        if (daysUntil > 0) {
            // Plant was already watered or snoozed ahead of schedule; align WorkManager to new date
            PlantReminderScheduler.scheduleForPlant(context, plant, settings)
            return Result.success()
        }

        val allPlants = runCatching { dao.getAllPlantsSnapshot() }.getOrDefault(listOf(plant))
        val duePlants = allPlants.filter { CareScheduleEngine.daysUntilCheck(it.nextCheckAt, now) <= 0 }

        NotificationHelper.showPlantCheckNotification(
            context = context,
            plant = plant,
            totalDueCount = duePlants.size
        )

        // Schedule a gentle follow-up check tomorrow in case the user doesn't log care today
        PlantReminderScheduler.scheduleForPlant(context, plant, settings, nowMillis = now + 60_000L)
        return Result.success()
    }

    companion object {
        const val KEY_PLANT_ID = "plant_id"
        const val TAG_PLANT_SCHEDULE = "leafcoach_plant_schedule_reminder"
        fun uniqueWorkName(plantId: Long): String = "leafcoach_plant_check_$plantId"
    }
}

/**
 * Unified WorkManager scheduler coordinating both per-plant schedule reminders
 * (driven by [CareScheduleEngine] calculated `nextCheckAt`) and the daily morning digest.
 */
object PlantReminderScheduler {

    fun syncAll(
        context: Context,
        plants: List<PlantEntity>,
        settings: ReminderSettings = ReminderPreferences.load(context)
    ) {
        val appCtx = context.applicationContext
        MorningCheckInScheduler.syncSchedule(appCtx)

        val workManager = WorkManager.getInstance(appCtx)
        if (!settings.enabled || !settings.perPlantScheduleEnabled) {
            workManager.cancelAllWorkByTag(PlantCheckReminderWorker.TAG_PLANT_SCHEDULE)
            return
        }

        val activeIds = plants.map { it.id }.toSet()
        val previouslyTrackedIds = ReminderPreferences.loadScheduledPlantIds(appCtx)

        // Cancel WorkManager jobs for any plants removed since the last sync
        (previouslyTrackedIds - activeIds).forEach { removedId ->
            workManager.cancelUniqueWork(PlantCheckReminderWorker.uniqueWorkName(removedId))
        }

        val now = System.currentTimeMillis()
        plants.forEach { plant ->
            scheduleForPlant(appCtx, plant, settings, now)
        }
        ReminderPreferences.saveScheduledPlantIds(appCtx, activeIds)
    }

    fun scheduleForPlant(
        context: Context,
        plant: PlantEntity,
        settings: ReminderSettings = ReminderPreferences.load(context),
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val appCtx = context.applicationContext
        val workManager = WorkManager.getInstance(appCtx)
        val uniqueName = PlantCheckReminderWorker.uniqueWorkName(plant.id)

        if (!settings.enabled || !settings.perPlantScheduleEnabled) {
            workManager.cancelUniqueWork(uniqueName)
            return
        }

        val plan = PlantReminderPlanner.planForPlant(plant, settings, nowMillis)
        val request = OneTimeWorkRequestBuilder<PlantCheckReminderWorker>()
            .setInitialDelay(plan.delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(PlantCheckReminderWorker.KEY_PLANT_ID to plant.id))
            .addTag(PlantCheckReminderWorker.TAG_PLANT_SCHEDULE)
            .build()

        workManager.enqueueUniqueWork(uniqueName, ExistingWorkPolicy.REPLACE, request)

        val tracked = ReminderPreferences.loadScheduledPlantIds(appCtx).toMutableSet()
        if (tracked.add(plant.id)) {
            ReminderPreferences.saveScheduledPlantIds(appCtx, tracked)
        }
    }

    fun cancelForPlant(context: Context, plantId: Long) {
        val appCtx = context.applicationContext
        WorkManager.getInstance(appCtx).cancelUniqueWork(PlantCheckReminderWorker.uniqueWorkName(plantId))
        NotificationHelper.cancelPlantNotification(appCtx, plantId)
        val tracked = ReminderPreferences.loadScheduledPlantIds(appCtx).toMutableSet()
        if (tracked.remove(plantId)) {
            ReminderPreferences.saveScheduledPlantIds(appCtx, tracked)
        }
    }

    fun cancelAll(context: Context) {
        val appCtx = context.applicationContext
        MorningCheckInScheduler.cancel(appCtx)
        WorkManager.getInstance(appCtx).cancelAllWorkByTag(PlantCheckReminderWorker.TAG_PLANT_SCHEDULE)
        ReminderPreferences.saveScheduledPlantIds(appCtx, emptySet())
    }
}

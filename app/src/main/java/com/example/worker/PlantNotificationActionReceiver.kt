package com.example.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.PlantRepository
import com.example.data.local.LeafCoachDatabase
import com.example.util.NotificationHelper
import com.example.widget.LeafCoachWidget

/**
 * Handles 1-tap "Watered" and "Still Damp (+2d)" notification action buttons safely by
 * dismissing the notification immediately and delegating the Room DB + schedule update
 * to [PlantNotificationActionWorker].
 */
class PlantNotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val plantId = intent.getLongExtra(EXTRA_PLANT_ID, -1L)
        if (plantId <= 0L) return

        val actionType = when (intent.action) {
            ACTION_MARK_WATERED -> ACTION_MARK_WATERED
            ACTION_MARK_STILL_DAMP -> ACTION_MARK_STILL_DAMP
            else -> return
        }

        // Immediate tactile feedback: dismiss the notification right away
        NotificationHelper.cancelPlantNotification(context, plantId)

        val request = OneTimeWorkRequestBuilder<PlantNotificationActionWorker>()
            .setInputData(
                workDataOf(
                    PlantNotificationActionWorker.KEY_PLANT_ID to plantId,
                    PlantNotificationActionWorker.KEY_ACTION to actionType
                )
            )
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            "leafcoach_notif_action_${plantId}_$actionType",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    companion object {
        const val ACTION_MARK_WATERED = "com.soloprono.leafcoach.action.NOTIFICATION_WATERED"
        const val ACTION_MARK_STILL_DAMP = "com.soloprono.leafcoach.action.NOTIFICATION_STILL_DAMP"
        const val EXTRA_PLANT_ID = "extra_plant_id"
    }
}

class PlantNotificationActionWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val plantId = inputData.getLong(KEY_PLANT_ID, -1L)
        val action = inputData.getString(KEY_ACTION) ?: return Result.success()
        if (plantId <= 0L) return Result.success()

        val dao = LeafCoachDatabase.getInstance(context).dao()
        val plant = dao.getPlantById(plantId) ?: return Result.success()
        val repository = PlantRepository(dao)

        when (action) {
            PlantNotificationActionReceiver.ACTION_MARK_WATERED -> repository.logWatered(plant)
            PlantNotificationActionReceiver.ACTION_MARK_STILL_DAMP -> repository.logStillDamp(plant)
        }

        val updatedPlant = dao.getPlantById(plantId)
        if (updatedPlant != null) {
            PlantReminderScheduler.scheduleForPlant(context, updatedPlant)
        }
        runCatching { LeafCoachWidget.refreshAll(context) }
        return Result.success()
    }

    companion object {
        const val KEY_PLANT_ID = "plant_id"
        const val KEY_ACTION = "action"
    }
}

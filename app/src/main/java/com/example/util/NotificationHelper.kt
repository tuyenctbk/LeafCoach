package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CareScheduleEngine
import com.example.data.local.PlantEntity
import com.example.worker.PlantNotificationActionReceiver

object NotificationHelper {
    private const val CHANNEL_ID = "leafcoach_check_ins"
    private const val CHANNEL_NAME = "Moisture Check-Ins"
    private const val SUMMARY_NOTIFICATION_ID = 4102
    private const val PLANT_NOTIFICATION_BASE_ID = 50_000
    private const val GROUP_KEY_PLANT_CHECKS = "com.soloprono.leafcoach.PLANT_CHECKS"

    const val EXTRA_OPEN_PLANT_ID = "extra_open_plant_id"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun plantNotificationId(plantId: Long): Int =
        PLANT_NOTIFICATION_BASE_ID + (plantId.toInt() and 0x7FFF)

    fun cancelPlantNotification(context: Context, plantId: Long) {
        NotificationManagerCompat.from(context).cancel(plantNotificationId(plantId))
    }

    /**
     * Posts an individual schedule-triggered notification for [plant] with:
     * - Deep link to open [PlantDetailScreen] for this exact plant
     * - 1-tap "Watered" action button
     * - 1-tap "Still Damp (+2d)" action button
     * - Android notification group summary when multiple plants are due
     */
    fun showPlantCheckNotification(
        context: Context,
        plant: PlantEntity,
        totalDueCount: Int = 1
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val statusLabel = CareScheduleEngine.formatCheckStatus(plant.nextCheckAt)
        val title = context.getString(R.string.notif_plant_title, plant.name)
        val body = context.getString(
            R.string.notif_plant_body,
            statusLabel,
            plant.roomLocation,
            plant.computedIntervalDays
        )

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_PLANT_ID, plant.id)
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            plantNotificationId(plant.id),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val wateredIntent = Intent(context, PlantNotificationActionReceiver::class.java).apply {
            action = PlantNotificationActionReceiver.ACTION_MARK_WATERED
            putExtra(PlantNotificationActionReceiver.EXTRA_PLANT_ID, plant.id)
        }
        val wateredPendingIntent = PendingIntent.getBroadcast(
            context,
            plantNotificationId(plant.id) * 2 + 1,
            wateredIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dampIntent = Intent(context, PlantNotificationActionReceiver::class.java).apply {
            action = PlantNotificationActionReceiver.ACTION_MARK_STILL_DAMP
            putExtra(PlantNotificationActionReceiver.EXTRA_PLANT_ID, plant.id)
        }
        val dampPendingIntent = PendingIntent.getBroadcast(
            context,
            plantNotificationId(plant.id) * 2 + 2,
            dampIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openPendingIntent)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setGroup(GROUP_KEY_PLANT_CHECKS)
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.action_watered), wateredPendingIntent)
            .addAction(0, context.getString(R.string.action_still_damp_2d), dampPendingIntent)
            .build()

        return try {
            val manager = NotificationManagerCompat.from(context)
            manager.notify(plantNotificationId(plant.id), notification)

            if (totalDueCount > 1) {
                val summaryIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val summaryPendingIntent = PendingIntent.getActivity(
                    context,
                    SUMMARY_NOTIFICATION_ID,
                    summaryIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val summary = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_launcher_foreground)
                    .setContentTitle(context.getString(R.string.notif_summary_many_title, totalDueCount))
                    .setContentText(context.getString(R.string.notif_summary_many_body))
                    .setContentIntent(summaryPendingIntent)
                    .setGroup(GROUP_KEY_PLANT_CHECKS)
                    .setGroupSummary(true)
                    .setAutoCancel(true)
                    .build()
                manager.notify(SUMMARY_NOTIFICATION_ID, summary)
            }
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showCheckInSummaryNotification(context: Context, duePlantNames: List<String>): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val title = if (duePlantNames.isEmpty()) {
            context.getString(R.string.notif_all_hydrated_title)
        } else {
            context.getString(R.string.notif_check_count_title, duePlantNames.size)
        }
        val body = if (duePlantNames.isEmpty()) {
            context.getString(R.string.notif_all_hydrated_body)
        } else {
            val preview = duePlantNames.take(3).joinToString(", ")
            val overflow = if (duePlantNames.size > 3) {
                " " + context.getString(R.string.notif_more_suffix, duePlantNames.size - 3)
            } else {
                ""
            }
            context.getString(R.string.notif_check_count_body, preview + overflow)
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(SUMMARY_NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}

package com.example.worker

import android.content.Context
import java.util.Calendar
import java.util.Locale

data class ReminderSettings(
    val enabled: Boolean = false,
    val hourOfDay: Int = 8,
    val minute: Int = 30,
    val quietWhenNoneDue: Boolean = true,
    val perPlantScheduleEnabled: Boolean = true
) {
    val formattedTime: String
        get() {
            val isPm = hourOfDay >= 12
            val displayHour = when {
                hourOfDay == 0 -> 12
                hourOfDay > 12 -> hourOfDay - 12
                else -> hourOfDay
            }
            val amPm = if (isPm) "PM" else "AM"
            return String.format(Locale.US, "%d:%02d %s", displayHour, minute, amPm)
        }
}

object ReminderPreferences {
    private const val PREFS_NAME = "leafcoach_reminder_prefs"
    private const val KEY_ENABLED = "morning_digest_enabled"
    private const val KEY_HOUR = "morning_digest_hour"
    private const val KEY_MINUTE = "morning_digest_minute"
    private const val KEY_QUIET_EMPTY = "morning_digest_quiet_empty"
    private const val KEY_PER_PLANT_SCHEDULE = "per_plant_schedule_enabled"
    private const val KEY_SCHEDULED_PLANT_IDS = "scheduled_plant_ids"

    fun load(context: Context): ReminderSettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ReminderSettings(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            hourOfDay = prefs.getInt(KEY_HOUR, 8).coerceIn(0, 23),
            minute = prefs.getInt(KEY_MINUTE, 30).coerceIn(0, 59),
            quietWhenNoneDue = prefs.getBoolean(KEY_QUIET_EMPTY, true),
            perPlantScheduleEnabled = prefs.getBoolean(KEY_PER_PLANT_SCHEDULE, true)
        )
    }

    fun save(context: Context, settings: ReminderSettings) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, settings.enabled)
            .putInt(KEY_HOUR, settings.hourOfDay.coerceIn(0, 23))
            .putInt(KEY_MINUTE, settings.minute.coerceIn(0, 59))
            .putBoolean(KEY_QUIET_EMPTY, settings.quietWhenNoneDue)
            .putBoolean(KEY_PER_PLANT_SCHEDULE, settings.perPlantScheduleEnabled)
            .apply()
    }

    fun loadScheduledPlantIds(context: Context): Set<Long> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_SCHEDULED_PLANT_IDS, emptySet())
            .orEmpty()
        return raw.mapNotNull { it.toLongOrNull() }.toSet()
    }

    fun saveScheduledPlantIds(context: Context, ids: Set<Long>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_SCHEDULED_PLANT_IDS, ids.map { it.toString() }.toSet())
            .apply()
    }

    fun calculateInitialDelayMillis(
        hourOfDay: Int,
        minute: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val targetCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hourOfDay.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (targetCal.timeInMillis <= nowCal.timeInMillis + 60_000L) {
            targetCal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return (targetCal.timeInMillis - nowCal.timeInMillis).coerceAtLeast(60_000L)
    }
}

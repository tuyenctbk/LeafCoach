package com.example.worker

import com.example.data.CareScheduleEngine
import com.example.data.local.PlantEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ScheduledPlantReminder(
    val plantId: Long,
    val plantName: String,
    val species: String,
    val roomLocation: String,
    val computedIntervalDays: Int,
    val triggerAtMillis: Long,
    val delayMillis: Long,
    val isDueOrOverdue: Boolean
) {
    fun formattedSchedule(nowMillis: Long = System.currentTimeMillis()): String {
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val targetCal = Calendar.getInstance().apply { timeInMillis = triggerAtMillis }
        val timeText = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(triggerAtMillis))

        val sameYear = nowCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR)
        val dayDiff = targetCal.get(Calendar.DAY_OF_YEAR) - nowCal.get(Calendar.DAY_OF_YEAR)

        return when {
            sameYear && dayDiff == 0 -> "Today at $timeText"
            sameYear && dayDiff == 1 -> "Tomorrow at $timeText"
            else -> {
                val dateText = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(triggerAtMillis))
                "$dateText at $timeText"
            }
        }
    }
}

/**
 * Pure schedule-to-WorkManager delay calculator.
 * Converts each plant's calculated [PlantEntity.nextCheckAt] timestamp into a user-friendly
 * reminder timestamp aligned to the user's preferred check-in hour/minute so background
 * notifications never fire at disruptive overnight hours.
 */
object PlantReminderPlanner {

    private const val MIN_DELAY_MS = 60_000L

    fun planForPlant(
        plant: PlantEntity,
        settings: ReminderSettings,
        nowMillis: Long = System.currentTimeMillis()
    ): ScheduledPlantReminder {
        val targetHour = settings.hourOfDay.coerceIn(0, 23)
        val targetMinute = settings.minute.coerceIn(0, 59)
        val isDueOrOverdue = CareScheduleEngine.daysUntilCheck(plant.nextCheckAt, nowMillis) <= 0

        val triggerCal = Calendar.getInstance().apply {
            timeInMillis = if (isDueOrOverdue) nowMillis else plant.nextCheckAt
            set(Calendar.HOUR_OF_DAY, targetHour)
            set(Calendar.MINUTE, targetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        // If the aligned time on the target day has already passed (or is < 1 min away), roll to next morning
        if (triggerCal.timeInMillis <= nowMillis + MIN_DELAY_MS) {
            triggerCal.add(Calendar.DAY_OF_YEAR, 1)
        }

        val triggerAt = triggerCal.timeInMillis
        val delayMs = (triggerAt - nowMillis).coerceAtLeast(MIN_DELAY_MS)

        return ScheduledPlantReminder(
            plantId = plant.id,
            plantName = plant.name,
            species = plant.species,
            roomLocation = plant.roomLocation,
            computedIntervalDays = plant.computedIntervalDays,
            triggerAtMillis = triggerAt,
            delayMillis = delayMs,
            isDueOrOverdue = isDueOrOverdue
        )
    }

    fun planUpcomingSchedule(
        plants: List<PlantEntity>,
        settings: ReminderSettings,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ScheduledPlantReminder> {
        return plants
            .map { plant -> planForPlant(plant, settings, nowMillis) }
            .sortedWith(compareBy<ScheduledPlantReminder> { it.triggerAtMillis }.thenBy { it.plantName })
    }
}

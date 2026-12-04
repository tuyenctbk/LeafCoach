package com.example

import com.example.data.CareScheduleEngine
import com.example.data.local.PlantEntity
import com.example.worker.PlantReminderPlanner
import com.example.worker.ReminderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class PlantReminderPlannerTest {

    private fun samplePlant(
        id: Long,
        name: String,
        nextCheckAt: Long,
        intervalDays: Int = 7
    ): PlantEntity = PlantEntity(
        id = id,
        name = name,
        species = "Monstera Deliciosa",
        roomLocation = "Living Room",
        potMaterial = "TERRACOTTA",
        potDiameterInches = 6,
        hasDrainage = true,
        soilMix = "AROID_CHUNKY",
        baseWaterDays = intervalDays,
        computedIntervalDays = intervalDays,
        lastWateredAt = nextCheckAt - intervalDays * CareScheduleEngine.DAY_MILLIS,
        nextCheckAt = nextCheckAt
    )

    @Test
    fun futurePlantReminderAlignsToPreferredMorningHour() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 22, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val fourDaysLater = nowCal.timeInMillis + 4L * CareScheduleEngine.DAY_MILLIS
        val plant = samplePlant(1L, "Monty", fourDaysLater, intervalDays = 8)
        val settings = ReminderSettings(enabled = true, hourOfDay = 8, minute = 30)

        val plan = PlantReminderPlanner.planForPlant(plant, settings, nowCal.timeInMillis)
        val triggerCal = Calendar.getInstance().apply { timeInMillis = plan.triggerAtMillis }

        assertEquals(2026, triggerCal.get(Calendar.YEAR))
        assertEquals(Calendar.MAY, triggerCal.get(Calendar.MONTH))
        assertEquals(14, triggerCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, triggerCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, triggerCal.get(Calendar.MINUTE))
        assertFalse(plan.isDueOrOverdue)
        assertTrue(plan.delayMillis > 3L * CareScheduleEngine.DAY_MILLIS)
    }

    @Test
    fun duePlantSchedulesTodayBeforePreferredHourAndTomorrowAfter() {
        val morningNow = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 7, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val plant = samplePlant(2L, "Calathea", morningNow.timeInMillis - CareScheduleEngine.DAY_MILLIS)
        val settings = ReminderSettings(enabled = true, hourOfDay = 8, minute = 30)

        val morningPlan = PlantReminderPlanner.planForPlant(plant, settings, morningNow.timeInMillis)
        val morningTrigger = Calendar.getInstance().apply { timeInMillis = morningPlan.triggerAtMillis }
        assertEquals(10, morningTrigger.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, morningTrigger.get(Calendar.HOUR_OF_DAY))
        assertTrue(morningPlan.isDueOrOverdue)

        val afternoonNow = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 15, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val afternoonPlan = PlantReminderPlanner.planForPlant(plant, settings, afternoonNow.timeInMillis)
        val afternoonTrigger = Calendar.getInstance().apply { timeInMillis = afternoonPlan.triggerAtMillis }
        assertEquals(11, afternoonTrigger.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, afternoonTrigger.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun upcomingPlanSortsChronologicallyByTriggerTime() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 7, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val settings = ReminderSettings(enabled = true, hourOfDay = 9, minute = 0)

        val pLater = samplePlant(10L, "Snake Plant", now + 6L * CareScheduleEngine.DAY_MILLIS, 14)
        val pSoon = samplePlant(11L, "Basil", now + 2L * CareScheduleEngine.DAY_MILLIS, 3)
        val pDue = samplePlant(12L, "Fern", now - CareScheduleEngine.DAY_MILLIS, 4)

        val sorted = PlantReminderPlanner.planUpcomingSchedule(listOf(pLater, pSoon, pDue), settings, now)
        assertEquals(listOf("Fern", "Basil", "Snake Plant"), sorted.map { it.plantName })
    }
}

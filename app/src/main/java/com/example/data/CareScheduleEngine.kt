package com.example.data

import com.example.data.local.PlantEntity
import com.example.data.local.PotMaterial
import com.example.data.local.RoomMicroclimateEntity
import com.example.data.local.SoilMix
import java.util.Calendar
import kotlin.math.roundToInt

data class ScheduleFactor(
    val title: String,
    val impact: String,
    val isWarning: Boolean = false
)

data class ScheduleBreakdown(
    val computedDays: Int,
    val factors: List<ScheduleFactor>
)

data class SeasonalCareStatus(
    val isDue: Boolean,
    val label: String,
    val detail: String,
    val isPausedForWinter: Boolean = false
)

object CareScheduleEngine {

    const val DAY_MILLIS = 86_400_000L
    const val MONTH_MILLIS = 30L * DAY_MILLIS

    fun isGrowingSeason(monthZeroBased: Int = Calendar.getInstance().get(Calendar.MONTH)): Boolean {
        return monthZeroBased in Calendar.MARCH..Calendar.OCTOBER
    }

    fun isSpringRepotSeason(monthZeroBased: Int = Calendar.getInstance().get(Calendar.MONTH)): Boolean {
        return monthZeroBased in Calendar.MARCH..Calendar.JUNE
    }

    fun calculateSchedule(
        baseWaterDays: Int,
        potMaterial: PotMaterial,
        potDiameterInches: Int,
        hasDrainage: Boolean,
        soilMix: SoilMix,
        lastLuxReading: Int?,
        learnedDriftDays: Int,
        microclimate: RoomMicroclimateEntity? = null,
        monthZeroBased: Int = Calendar.getInstance().get(Calendar.MONTH)
    ): ScheduleBreakdown {
        val factors = mutableListOf<ScheduleFactor>()
        var days = baseWaterDays.coerceAtLeast(2).toDouble()
        factors.add(ScheduleFactor("Species Baseline", "Every ${baseWaterDays}d"))

        // 1. Pot material
        days *= potMaterial.multiplier
        factors.add(ScheduleFactor(potMaterial.label, potMaterial.explanation))

        // 2. Pot diameter adjustment (6" is neutral)
        when {
            potDiameterInches <= 4 -> {
                days *= 0.85
                factors.add(ScheduleFactor("Small ${potDiameterInches}\" Pot", "Small soil volume dries faster (-15%)"))
            }
            potDiameterInches >= 10 -> {
                days *= 1.25
                factors.add(ScheduleFactor("Large ${potDiameterInches}\" Pot", "Deep root ball holds water longer (+25%)"))
            }
            else -> {
                factors.add(ScheduleFactor("${potDiameterInches}\" Pot", "Standard soil volume (neutral)"))
            }
        }

        // 3. Soil mix
        days *= soilMix.multiplier
        factors.add(ScheduleFactor(soilMix.label, soilMix.explanation))

        // 4. Drainage safety guard
        if (!hasDrainage) {
            days += 2.0
            factors.add(
                ScheduleFactor(
                    title = "No Drainage Holes",
                    impact = "+2d root-rot buffer — check deep soil before pouring",
                    isWarning = true
                )
            )
        }

        // 5. Measured ambient light (plant-specific lux overrides room microclimate lux)
        val effectiveLux = lastLuxReading ?: microclimate?.measuredLux
        val luxSourcePrefix = if (lastLuxReading == null && microclimate?.measuredLux != null) "Room " else ""
        if (effectiveLux != null) {
            when {
                effectiveLux >= 5000 -> {
                    days *= 0.85
                    factors.add(ScheduleFactor("${luxSourcePrefix}Bright Light ($effectiveLux lx)", "Faster transpiration (-15%)"))
                }
                effectiveLux < 700 -> {
                    days *= 1.20
                    factors.add(ScheduleFactor("${luxSourcePrefix}Low Light ($effectiveLux lx)", "Slower water uptake (+20%)"))
                }
                else -> {
                    factors.add(ScheduleFactor("${luxSourcePrefix}Medium Light ($effectiveLux lx)", "Balanced water use"))
                }
            }
        }

        // 6. Room microclimate airflow & humidity adjustments
        if (microclimate?.hasRadiatorOrDryHeat == true) {
            days *= 0.85
            factors.add(
                ScheduleFactor(
                    title = "Dry Heat / Radiator (${microclimate.roomName})",
                    impact = "Warm dry air dries topsoil faster (-15%)",
                    isWarning = true
                )
            )
        }
        if (microclimate?.hasHumidifier == true) {
            days *= 1.10
            factors.add(
                ScheduleFactor(
                    title = "Room Humidifier (${microclimate.roomName})",
                    impact = "Higher humidity slows evaporation (+10%)"
                )
            )
        }

        // 7. Seasonal daylight adjustment (Northern hemisphere general indoor daylight cycle)
        when (monthZeroBased) {
            Calendar.NOVEMBER, Calendar.DECEMBER, Calendar.JANUARY, Calendar.FEBRUARY -> {
                days *= 1.20
                factors.add(ScheduleFactor("Winter Daylight", "Shorter days slow soil drying (+20%)"))
            }
            Calendar.JUNE, Calendar.JULY, Calendar.AUGUST -> {
                days *= 0.90
                factors.add(ScheduleFactor("Summer Growth", "Longer days boost transpiration (-10%)"))
            }
        }

        // 8. User check-back feedback loop drift
        if (learnedDriftDays != 0) {
            days += learnedDriftDays
            val sign = if (learnedDriftDays > 0) "+" else ""
            factors.add(
                ScheduleFactor(
                    title = "Your Check-Back Feedback",
                    impact = "Self-calibrated ${sign}${learnedDriftDays}d from past moisture checks"
                )
            )
        }

        val finalDays = days.roundToInt().coerceIn(2, 35)
        return ScheduleBreakdown(computedDays = finalDays, factors = factors)
    }

    fun calculateForPlant(
        plant: PlantEntity,
        microclimate: RoomMicroclimateEntity? = null
    ): ScheduleBreakdown {
        val pot = runCatching { PotMaterial.valueOf(plant.potMaterial) }.getOrDefault(PotMaterial.CERAMIC)
        val soil = runCatching { SoilMix.valueOf(plant.soilMix) }.getOrDefault(SoilMix.STANDARD)
        return calculateSchedule(
            baseWaterDays = plant.baseWaterDays,
            potMaterial = pot,
            potDiameterInches = plant.potDiameterInches,
            hasDrainage = plant.hasDrainage,
            soilMix = soil,
            lastLuxReading = plant.lastLuxReading,
            learnedDriftDays = plant.learnedDriftDays,
            microclimate = microclimate
        )
    }

    fun fertilizerStatus(
        plant: PlantEntity,
        nowMillis: Long = System.currentTimeMillis(),
        monthZeroBased: Int = Calendar.getInstance().get(Calendar.MONTH)
    ): SeasonalCareStatus {
        val interval = plant.fertilizeIntervalDays.coerceIn(14, 90)
        if (!isGrowingSeason(monthZeroBased)) {
            return SeasonalCareStatus(
                isDue = false,
                label = "Winter Pause",
                detail = "Fertilizing paused Nov–Feb to prevent dormant root burn",
                isPausedForWinter = true
            )
        }
        val lastFed = plant.lastFertilizedAt
        if (lastFed == null) {
            return SeasonalCareStatus(
                isDue = true,
                label = "Feed Ready",
                detail = "Active growing season — apply balanced liquid fertilizer at half strength"
            )
        }
        val daysSince = ((nowMillis - lastFed) / DAY_MILLIS).toInt().coerceAtLeast(0)
        val daysLeft = interval - daysSince
        return if (daysLeft <= 0) {
            SeasonalCareStatus(
                isDue = true,
                label = if (daysLeft == 0) "Feed Today" else "Feed Due (${-daysLeft}d)",
                detail = "Last fed ${daysSince}d ago (every ${interval}d during Mar–Oct)"
            )
        } else {
            SeasonalCareStatus(
                isDue = false,
                label = "Next feed in ${daysLeft}d",
                detail = "Last fed ${daysSince}d ago · active growing cadence (${interval}d)"
            )
        }
    }

    fun repotStatus(
        plant: PlantEntity,
        nowMillis: Long = System.currentTimeMillis(),
        monthZeroBased: Int = Calendar.getInstance().get(Calendar.MONTH)
    ): SeasonalCareStatus {
        val intervalMonths = plant.repotIntervalMonths.coerceIn(6, 48)
        val anchor = plant.lastRepottedAt ?: plant.createdAt
        val monthsSince = ((nowMillis - anchor) / MONTH_MILLIS).toInt().coerceAtLeast(0)
        val monthsLeft = intervalMonths - monthsSince
        return when {
            monthsLeft <= 0 -> SeasonalCareStatus(
                isDue = true,
                label = "Repot Check Due",
                detail = if (isSpringRepotSeason(monthZeroBased)) {
                    "Spring window! Inspect drainage holes for circling roots (${monthsSince} mo in pot)."
                } else {
                    "${monthsSince} mo since last repot — best done in spring if rootbound."
                }
            )
            monthsLeft <= 2 && isSpringRepotSeason(monthZeroBased) -> SeasonalCareStatus(
                isDue = true,
                label = "Spring Repot Window",
                detail = "Check rootball before summer growth (${monthsLeft} mo left in cycle)."
            )
            else -> SeasonalCareStatus(
                isDue = false,
                label = "Repot in ~${monthsLeft} mo",
                detail = if (plant.lastRepottedAt != null) {
                    "Repotted ${monthsSince} mo ago (every ${intervalMonths} mo)"
                } else {
                    "Tracking from date added (every ${intervalMonths} mo)"
                }
            )
        }
    }

    fun daysUntilCheck(nextCheckAt: Long, nowMillis: Long = System.currentTimeMillis()): Int {
        val diff = nextCheckAt - nowMillis
        return if (diff >= 0) {
            ((diff + DAY_MILLIS / 2) / DAY_MILLIS).toInt()
        } else {
            -(((-diff) + DAY_MILLIS / 2) / DAY_MILLIS).toInt()
        }
    }

    fun formatCheckStatus(nextCheckAt: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val days = daysUntilCheck(nextCheckAt, nowMillis)
        return when {
            days < -1 -> "Check overdue by ${-days}d"
            days == -1 -> "Check overdue by 1d"
            days == 0 -> "Check soil today"
            days == 1 -> "Check tomorrow"
            else -> "Check in ${days}d"
        }
    }

    fun formatCompactCheckStatus(nextCheckAt: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val days = daysUntilCheck(nextCheckAt, nowMillis)
        return when {
            days < -1 -> "Overdue ${-days}d"
            days == -1 -> "Overdue 1d"
            days == 0 -> "Today"
            days == 1 -> "Tomorrow"
            else -> "In ${days}d"
        }
    }
}

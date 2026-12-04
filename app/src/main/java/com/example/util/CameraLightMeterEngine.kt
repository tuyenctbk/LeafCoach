package com.example.util

import com.example.data.BotanicalCatalog
import com.example.data.BotanicalSpecies
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

enum class LightSuitabilityLevel(val badgeLabel: String) {
    IDEAL("Ideal Spot"),
    BORDERLINE_LOW("Slightly Dim"),
    TOO_DARK("Too Dark"),
    BORDERLINE_BRIGHT("Slightly Bright"),
    TOO_BRIGHT("Too Intense")
}

data class PlantLightSuitability(
    val species: BotanicalSpecies,
    val measuredLux: Int,
    val level: LightSuitabilityLevel,
    val headline: String,
    val recommendation: String,
    val idealMinLux: Int,
    val idealMaxLux: Int,
    val alternatives: List<BotanicalSpecies>
)

data class CameraLightTelemetry(
    val lux: Int = 0,
    val footCandles: Int = 0,
    val avgLumaNormalized: Float = 0f,
    val iso: Int? = null,
    val exposureTimeNs: Long? = null,
    val aperture: Float? = null,
    val usedExposureMetadata: Boolean = false
)

/**
 * Pure botanical light-metering engine supporting both Camera2 optical exposure physics
 * (ISO 2720 EV100 -> Lux) and Y-plane frame luminance fallback when exposure metadata
 * is unavailable on virtual/legacy cameras.
 */
object CameraLightMeterEngine {

    private const val LUX_MIN = 15
    private const val LUX_MAX = 45_000
    private const val FOOT_CANDLE_DIVISOR = 10.764
    private const val MIDDLE_GRAY_LUMA = 0.46

    fun luxToFootCandles(lux: Int): Int =
        (lux.coerceAtLeast(0) / FOOT_CANDLE_DIVISOR).roundToInt()

    fun classifyLuxZone(lux: Int): Pair<String, String> = when {
        lux < 500 -> "Low Light" to "Best for Snake Plant, ZZ Plant, and low-light Pothos"
        lux < 2000 -> "Medium Indirect" to "Great for Calathea, Peace Lily, Boston Fern, Parlor Palm"
        lux < 10000 -> "Bright Indirect" to "Ideal for Monstera, Fiddle Leaf Fig, Anthurium, Orchids"
        else -> "Direct Sun" to "Ideal for Succulents, Jade, Aloe Vera, Herbs & Citrus"
    }

    /**
     * Computes estimated illuminance (lux) using standard ISO 2720 APEX exposure math:
     *   EV100 = log2(N^2 / t) - log2(ISO / 100)
     *   Lux   = 2.5 * 2^(EV100) * (avgLuma / 0.46)^1.2
     *
     * Adjusting by avgLuma accounts for scenes where AE hasn't settled or hits hardware
     * exposure bounds (e.g., very dark corners or blazing windows).
     */
    fun estimateLuxFromExposure(
        aperture: Float,
        exposureTimeNs: Long,
        iso: Int,
        avgLumaNormalized: Float
    ): Int {
        if (aperture <= 0f || exposureTimeNs <= 0L || iso <= 0) {
            return estimateLuxFromLuma(avgLumaNormalized)
        }
        val shutterSeconds = exposureTimeNs.toDouble() / 1_000_000_000.0
        val apertureSqOverTime = (aperture.toDouble() * aperture.toDouble()) / shutterSeconds
        if (apertureSqOverTime <= 0.0) return estimateLuxFromLuma(avgLumaNormalized)

        val evAtIso = ln(apertureSqOverTime) / ln(2.0)
        val isoOffset = ln(iso.toDouble() / 100.0) / ln(2.0)
        val ev100 = evAtIso - isoOffset

        val lumaFactor = (max(avgLumaNormalized.toDouble(), 0.04) / MIDDLE_GRAY_LUMA).pow(1.2)
            .coerceIn(0.25, 3.0)
        val rawLux = 2.5 * 2.0.pow(ev100) * lumaFactor
        return rawLux.roundToInt().coerceIn(LUX_MIN, LUX_MAX)
    }

    /**
     * Fallback estimation using Y-plane luminance [0f..1f] mapped onto a perceptual
     * exponential botanical lighting curve when camera hardware does not expose AE metadata.
     */
    fun estimateLuxFromLuma(avgLumaNormalized: Float): Int {
        val clamped = avgLumaNormalized.coerceIn(0f, 1f).toDouble()
        val rawLux = 30.0 * (450.0).pow(clamped)
        return rawLux.roundToInt().coerceIn(LUX_MIN, 15_000)
    }

    /**
     * Samples the center 50% metering box of a YUV_420_888 Y-plane byte array to match
     * the on-screen viewfinder reticle while staying under 1ms per frame.
     */
    fun computeCenterWeightedLuma(
        yBytes: ByteArray,
        width: Int,
        height: Int,
        rowStride: Int
    ): Float {
        if (yBytes.isEmpty() || width <= 0 || height <= 0 || rowStride <= 0) return 0f

        val startRow = height / 4
        val endRow = (height * 3) / 4
        val startCol = width / 4
        val endCol = (width * 3) / 4
        val step = max(2, minOf(width, height) / 48)

        var sum = 0L
        var count = 0L
        var row = startRow
        while (row < endRow) {
            val rowOffset = row * rowStride
            var col = startCol
            while (col < endCol) {
                val idx = rowOffset + col
                if (idx < yBytes.size) {
                    sum += (yBytes[idx].toInt() and 0xFF)
                    count++
                }
                col += step
            }
            row += step
        }
        if (count == 0L) return 0f
        return (sum.toDouble() / (count * 255.0)).toFloat().coerceIn(0f, 1f)
    }

    /**
     * Exponential Moving Average smoother in log space so rapid brightness spikes
     * transition smoothly across both dim rooms and sunny windows.
     */
    fun smoothLux(previousLux: Int?, newLux: Int, alpha: Float = 0.28f): Int {
        if (previousLux == null || previousLux <= 0) return newLux.coerceIn(LUX_MIN, LUX_MAX)
        val prevLog = ln(previousLux.toDouble())
        val nextLog = ln(newLux.coerceAtLeast(1).toDouble())
        val blended = kotlin.math.exp(prevLog + alpha * (nextLog - prevLog))
        return blended.roundToInt().coerceIn(LUX_MIN, LUX_MAX)
    }

    /**
     * Normalizes a lux reading onto [0f..1f] using a logarithmic curve (matching human vision
     * and botanical intensity perception across 0..20,000 lx).
     */
    fun normalizeLuxForGauge(lux: Int, maxScaleLux: Double = 20_000.0): Float {
        if (lux <= 0) return 0f
        return (ln((lux + 1).toDouble()) / ln(maxScaleLux)).toFloat().coerceIn(0f, 1f)
    }

    /**
     * Evaluates whether the current measured light level is suitable for [species],
     * providing actionable placement guidance and alternative thriving plants if unsuitable.
     */
    fun evaluatePlantSuitability(
        lux: Int,
        species: BotanicalSpecies,
        catalog: List<BotanicalSpecies> = BotanicalCatalog.speciesList
    ): PlantLightSuitability {
        val minLux = species.idealMinLux
        val maxLux = species.idealMaxLux
        val lowThreshold = (minLux * 0.60).roundToInt()
        val highThreshold = (maxLux * 1.35).roundToInt()

        val (level, headline, recommendation) = when {
            lux in minLux..maxLux -> Triple(
                LightSuitabilityLevel.IDEAL,
                "Great spot for ${species.commonName}!",
                "Measured $lux lx sits right inside the ideal $minLux–$maxLux lx window. Expect steady, healthy growth here."
            )
            lux in lowThreshold until minLux -> Triple(
                LightSuitabilityLevel.BORDERLINE_LOW,
                "Slightly dim for ${species.commonName}",
                "Needs at least $minLux lx to thrive (currently $lux lx). Move 2–3 ft closer to a window or supplement with a small LED grow bulb."
            )
            lux < lowThreshold -> Triple(
                LightSuitabilityLevel.TOO_DARK,
                "Too dark for ${species.commonName}",
                "At $lux lx, soil will stay wet too long and risk root rot or leggy stems (needs $minLux–$maxLux lx). Move closer to a bright window or pick a low-light species below."
            )
            lux in (maxLux + 1)..highThreshold -> Triple(
                LightSuitabilityLevel.BORDERLINE_BRIGHT,
                "Slightly intense for ${species.commonName}",
                "Measured $lux lx is just above its $maxLux lx ceiling. Fine for gentle morning sun, or add a sheer curtain during midday peak."
            )
            else -> Triple(
                LightSuitabilityLevel.TOO_BRIGHT,
                "Too harsh for ${species.commonName}",
                "At $lux lx, direct rays can bleach or scorch leaves (prefers $minLux–$maxLux lx). Pull 3–4 ft back from glass or choose a sun-loving plant below."
            )
        }

        val alternatives = if (level == LightSuitabilityLevel.TOO_DARK || level == LightSuitabilityLevel.TOO_BRIGHT) {
            suggestThrivingPlantsForLux(lux, excludeSpeciesId = species.id, catalog = catalog, limit = 3)
        } else {
            emptyList()
        }

        return PlantLightSuitability(
            species = species,
            measuredLux = lux,
            level = level,
            headline = headline,
            recommendation = recommendation,
            idealMinLux = minLux,
            idealMaxLux = maxLux,
            alternatives = alternatives
        )
    }

    /**
     * Finds species from [catalog] whose ideal light range best matches [lux].
     */
    fun suggestThrivingPlantsForLux(
        lux: Int,
        excludeSpeciesId: String? = null,
        catalog: List<BotanicalSpecies> = BotanicalCatalog.speciesList,
        limit: Int = 3
    ): List<BotanicalSpecies> {
        val candidates = catalog.filter { it.id != excludeSpeciesId }
        val exactMatches = candidates
            .filter { lux in it.idealMinLux..it.idealMaxLux }
            .sortedBy { species ->
                val midpoint = (species.idealMinLux + species.idealMaxLux) / 2.0
                kotlin.math.abs(ln(lux.coerceAtLeast(1).toDouble()) - ln(midpoint.coerceAtLeast(1.0)))
            }
        if (exactMatches.size >= limit) return exactMatches.take(limit)

        val remaining = candidates
            .filter { candidate -> exactMatches.none { it.id == candidate.id } }
            .sortedBy { species ->
                when {
                    lux < species.idealMinLux -> species.idealMinLux - lux
                    lux > species.idealMaxLux -> lux - species.idealMaxLux
                    else -> 0
                }
            }
        return (exactMatches + remaining).take(limit)
    }

    fun formatShutterSpeed(exposureTimeNs: Long?): String {
        if (exposureTimeNs == null || exposureTimeNs <= 0L) return "--"
        val seconds = exposureTimeNs.toDouble() / 1_000_000_000.0
        return if (seconds >= 0.5) {
            String.format("%.1fs", seconds)
        } else {
            val denom = (1.0 / seconds).roundToInt().coerceAtLeast(1)
            "1/${denom}s"
        }
    }
}

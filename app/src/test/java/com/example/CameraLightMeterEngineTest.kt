package com.example

import com.example.data.BotanicalCatalog
import com.example.util.CameraLightMeterEngine
import com.example.util.LightSuitabilityLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraLightMeterEngineTest {

    @Test
    fun exposureMathEstimatesDimMediumBrightAndSunnyAccurately() {
        // Dim corner: f/1.8, 1/60s, ISO 200 -> ~240 lx
        val dimLux = CameraLightMeterEngine.estimateLuxFromExposure(
            aperture = 1.8f,
            exposureTimeNs = 16_666_667L,
            iso = 200,
            avgLumaNormalized = 0.46f
        )
        assertTrue("Expected dim room lux 150..350, got $dimLux", dimLux in 150..350)

        // Medium indirect: f/1.8, 1/125s, ISO 100 -> ~1000 lx
        val mediumLux = CameraLightMeterEngine.estimateLuxFromExposure(
            aperture = 1.8f,
            exposureTimeNs = 8_000_000L,
            iso = 100,
            avgLumaNormalized = 0.46f
        )
        assertTrue("Expected medium lux 750..1350, got $mediumLux", mediumLux in 750..1350)

        // Bright indirect window: f/1.8, 1/500s, ISO 100 -> ~4000 lx
        val brightLux = CameraLightMeterEngine.estimateLuxFromExposure(
            aperture = 1.8f,
            exposureTimeNs = 2_000_000L,
            iso = 100,
            avgLumaNormalized = 0.46f
        )
        assertTrue("Expected bright lux 3000..5500, got $brightLux", brightLux in 3000..5500)

        // Direct sun: f/1.8, 1/3000s, ISO 100 -> ~24,000 lx
        val sunLux = CameraLightMeterEngine.estimateLuxFromExposure(
            aperture = 1.8f,
            exposureTimeNs = 333_333L,
            iso = 100,
            avgLumaNormalized = 0.46f
        )
        assertTrue("Expected sunny lux 18000..32000, got $sunLux", sunLux in 18_000..32_000)
    }

    @Test
    fun lumaFallbackIncreasesMonotonicallyWithBrightness() {
        val dark = CameraLightMeterEngine.estimateLuxFromLuma(0.10f)
        val mid = CameraLightMeterEngine.estimateLuxFromLuma(0.50f)
        val bright = CameraLightMeterEngine.estimateLuxFromLuma(0.90f)
        assertTrue("Expected dark < mid < bright ($dark, $mid, $bright)", dark < mid && mid < bright)
    }

    @Test
    fun plantSuitabilityClassifiesAllFiveZonesAndSuggestsAlternatives() {
        val monstera = BotanicalCatalog.speciesList.first { it.id == "monstera_deliciosa" }
        // Monstera ideal: 2000..8000 lx

        val tooDark = CameraLightMeterEngine.evaluatePlantSuitability(500, monstera)
        assertEquals(LightSuitabilityLevel.TOO_DARK, tooDark.level)
        assertTrue("Should suggest low-light alternatives when too dark", tooDark.alternatives.isNotEmpty())
        assertTrue(
            "Suggested alternatives should tolerate 500 lx",
            tooDark.alternatives.any { it.idealMinLux <= 500 }
        )

        val borderlineLow = CameraLightMeterEngine.evaluatePlantSuitability(1500, monstera)
        assertEquals(LightSuitabilityLevel.BORDERLINE_LOW, borderlineLow.level)

        val ideal = CameraLightMeterEngine.evaluatePlantSuitability(4200, monstera)
        assertEquals(LightSuitabilityLevel.IDEAL, ideal.level)
        assertTrue("Ideal spot does not need alternatives", ideal.alternatives.isEmpty())

        val borderlineBright = CameraLightMeterEngine.evaluatePlantSuitability(9500, monstera)
        assertEquals(LightSuitabilityLevel.BORDERLINE_BRIGHT, borderlineBright.level)

        val tooBright = CameraLightMeterEngine.evaluatePlantSuitability(14_000, monstera)
        assertEquals(LightSuitabilityLevel.TOO_BRIGHT, tooBright.level)
        assertTrue("Should suggest sun-loving alternatives when too bright", tooBright.alternatives.isNotEmpty())
        assertTrue(
            "Suggested alternatives should handle 14,000 lx",
            tooBright.alternatives.any { it.idealMaxLux >= 14_000 }
        )
    }

    @Test
    fun centerWeightedLumaSamplesCorrectly() {
        val bytes = ByteArray(16 * 16) { 128.toByte() }
        val luma = CameraLightMeterEngine.computeCenterWeightedLuma(bytes, 16, 16, 16)
        assertTrue("Expected luma ~0.50, got $luma", luma in 0.49f..0.51f)
    }
}

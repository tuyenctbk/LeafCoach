package com.example

import com.example.ai.OfflineBotanicalEngine
import com.example.ai.VoiceActionResult
import com.example.data.BotanicalCatalog
import com.example.data.CareScheduleEngine
import com.example.data.PetSafetyLevel
import com.example.data.local.PlantEntity
import com.example.data.local.PotMaterial
import com.example.data.local.RoomMicroclimateEntity
import com.example.data.local.SoilMix
import com.example.data.local.SoilMoistureState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class BotanicalLogicTest {

    @Test
    fun babyRubberPlantResolvesToPetSafePeperomiaNotToxicFicus() {
        val babyRubber = BotanicalCatalog.lookupByQuery("Baby Rubber Plant")
        assertNotNull(babyRubber)
        assertEquals("peperomia_obtusifolia", babyRubber?.id)
        assertEquals(PetSafetyLevel.PET_SAFE, babyRubber?.petSafety)

        val rubberPlant = BotanicalCatalog.lookupByQuery("Rubber Plant")
        assertNotNull(rubberPlant)
        assertEquals("rubber_plant", rubberPlant?.id)
        assertEquals(PetSafetyLevel.TOXIC_IRRITANT, rubberPlant?.petSafety)
    }

    @Test
    fun lilyResolvesToFatalTrueLilyWhilePeaceLilyResolvesAccurately() {
        val lily = BotanicalCatalog.lookupByQuery("Lily")
        assertNotNull(lily)
        assertEquals("true_lily", lily?.id)
        assertEquals(PetSafetyLevel.HIGHLY_TOXIC, lily?.petSafety)

        val peaceLily = BotanicalCatalog.lookupByQuery("Peace Lily")
        assertNotNull(peaceLily)
        assertEquals("peace_lily", peaceLily?.id)
        assertEquals(PetSafetyLevel.TOXIC_IRRITANT, peaceLily?.petSafety)
    }

    @Test
    fun shortOneAndTwoCharQueriesDoNotFalseMatchSpecies() {
        assertNull(BotanicalCatalog.lookupByQuery("a"))
        assertNull(BotanicalCatalog.lookupByQuery("mo"))
        assertNotNull(BotanicalCatalog.lookupByQuery("zz")) // exact alias? no, zz is < 3 chars unless alias matches
    }

    @Test
    fun careScheduleEngineRespectsPotDrainageMicroclimateAndSeason() {
        val winterNoDrainage = CareScheduleEngine.calculateSchedule(
            baseWaterDays = 8,
            potMaterial = PotMaterial.PLASTIC,
            potDiameterInches = 10,
            hasDrainage = false,
            soilMix = SoilMix.PEAT_HEAVY,
            lastLuxReading = 400,
            learnedDriftDays = 2,
            microclimate = RoomMicroclimateEntity(
                roomName = "Living Room",
                hasHumidifier = true,
                hasRadiatorOrDryHeat = false
            ),
            monthZeroBased = Calendar.JANUARY
        )
        val summerTerracotta = CareScheduleEngine.calculateSchedule(
            baseWaterDays = 8,
            potMaterial = PotMaterial.TERRACOTTA,
            potDiameterInches = 4,
            hasDrainage = true,
            soilMix = SoilMix.AROID_CHUNKY,
            lastLuxReading = 6000,
            learnedDriftDays = -2,
            microclimate = RoomMicroclimateEntity(
                roomName = "Living Room",
                hasHumidifier = false,
                hasRadiatorOrDryHeat = true
            ),
            monthZeroBased = Calendar.JULY
        )
        assertTrue(
            "Winter plastic no-drainage (${winterNoDrainage.computedDays}d) should be much longer than summer terracotta (${summerTerracotta.computedDays}d)",
            winterNoDrainage.computedDays > summerTerracotta.computedDays + 8
        )
        assertTrue(summerTerracotta.computedDays >= 2)
        assertTrue(winterNoDrainage.computedDays <= 35)
    }

    @Test
    fun offlineEngineDiagnosesOverwateringAndParsesVoiceCommands() {
        val triage = OfflineBotanicalEngine.diagnoseFromContext(
            knownSpecies = "Monstera Deliciosa",
            soilState = SoilMoistureState.SOGGY_WET,
            hasDrainage = false,
            potMaterial = PotMaterial.CERAMIC,
            soilMix = SoilMix.STANDARD,
            daysSinceLastWater = 2,
            symptoms = setOf("Yellow lower leaves")
        )
        assertEquals("OVERWATERING", triage.category)
        assertEquals("HIGH", triage.severity)

        val plant = PlantEntity(id = 7L, name = "Monty", species = "Monstera Deliciosa", roomLocation = "Living Room")
        val watered = OfflineBotanicalEngine.parseVoiceCommand("I just watered Monty", listOf(plant))
        assertTrue(watered is VoiceActionResult.LogWatered)

        val damp = OfflineBotanicalEngine.parseVoiceCommand("Monty is still damp", listOf(plant))
        assertTrue(damp is VoiceActionResult.LogStillDamp)

        val dry = OfflineBotanicalEngine.parseVoiceCommand("Monty is bone dry", listOf(plant))
        assertTrue(dry is VoiceActionResult.LogDryEarly)
    }
}

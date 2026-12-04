package com.example.ai

import com.example.data.BotanicalCatalog
import com.example.data.CareScheduleEngine
import com.example.data.local.PlantEntity
import com.example.data.local.PotMaterial
import com.example.data.local.SoilMix
import com.example.data.local.SoilMoistureState

sealed interface VoiceActionResult {
    data class LogWatered(val plant: PlantEntity) : VoiceActionResult
    data class LogStillDamp(val plant: PlantEntity) : VoiceActionResult
    data class LogDryEarly(val plant: PlantEntity) : VoiceActionResult
    data class AskCoach(val spokenQuestion: String, val matchedPlant: PlantEntity?) : VoiceActionResult
}

/**
 * Tier 3 Zero-Cost Local Botanical Rule & Reflex Engine.
 * Works 100% offline with 0 cloud tokens whenever quota is exhausted or device is offline.
 */
object OfflineBotanicalEngine {

    fun diagnoseFromContext(
        knownSpecies: String?,
        soilState: SoilMoistureState,
        hasDrainage: Boolean,
        potMaterial: PotMaterial,
        soilMix: SoilMix,
        daysSinceLastWater: Int,
        symptoms: Set<String>
    ): TriageDiagnosisResult {
        val species = knownSpecies?.takeIf { it.isNotBlank() } ?: "Houseplant"
        val symptomLower = symptoms.map { it.lowercase() }
        val hasPests = symptomLower.any { it.contains("webbing") || it.contains("bug") }
        val hasMold = symptomLower.any { it.contains("powder") || it.contains("mold") }
        val hasYellowing = symptomLower.any { it.contains("yellow") }
        val hasCrispy = symptomLower.any { it.contains("crispy") || it.contains("brown") }
        val hasSpots = symptomLower.any { it.contains("spot") }
        val hasDraft = symptomLower.any { it.contains("draft") || it.contains("moved") }

        return when {
            hasPests -> TriageDiagnosisResult(
                suspectedSpecies = species,
                primaryIssue = "Likely Spider Mites or Sap-Sucking Pests",
                category = "PESTS",
                confidence = "Moderate",
                severity = "HIGH",
                whyItHappened = "Offline Rule Triage detected visible webbing or bugs. Dry indoor air and stagnant corners accelerate spider mite and mealybug outbreaks on foliage undersides.",
                immediateSteps = listOf(
                    "Quarantine this plant at least 6 feet from other houseplants immediately.",
                    "Rinse leaf tops and undersides under lukewarm gentle shower spray to knock off mites.",
                    "Wipe stems and undersides with diluted insecticidal soap or neem spray (avoid direct sun for 24h).",
                    "Repeat inspection and wipe-down every 5 days for 3 cycles to break the egg hatch cycle."
                ),
                preventionTip = "Wipe leaves monthly with a damp microfiber cloth and check undersides before watering.",
                recommendedCheckIntervalDays = 7,
                isSafetyBlocked = false,
                tierUsed = AiTierUsed.LOCAL_OFFLINE_ENGINE
            )

            soilState == SoilMoistureState.SOGGY_WET || (!hasDrainage && (hasYellowing || hasSpots)) -> TriageDiagnosisResult(
                suspectedSpecies = species,
                primaryIssue = "Overwatering & Root Oxygen Stress",
                category = "OVERWATERING",
                confidence = "High",
                severity = if (!hasDrainage) "HIGH" else "MODERATE",
                whyItHappened = "Offline Rule Triage matched soggy soil (${if (!hasDrainage) "with no drainage holes" else "in ${potMaterial.label}"}) alongside leaf stress. Prolonged wet roots suffocate and cause lower leaf yellowing or dark soggy spots.",
                immediateSteps = listOf(
                    "Pause watering completely until the top 2–3 inches of mix feel dry and airy.",
                    if (!hasDrainage) "Repot into a nursery pot with drainage holes inside your decorative cachepot." else "Empty any standing water from the saucer immediately.",
                    "Move to brighter indirect light with gentle airflow to help the root ball dry faster.",
                    "If soil smells sour, inspect roots and trim mushy black roots with clean scissors."
                ),
                preventionTip = "Switch to a breathier ${SoilMix.AROID_CHUNKY.label.lowercase()} and always tap 'Still Damp (+3d)' when soil isn't dry.",
                recommendedCheckIntervalDays = (daysSinceLastWater + 4).coerceIn(7, 16),
                isSafetyBlocked = false,
                tierUsed = AiTierUsed.LOCAL_OFFLINE_ENGINE
            )

            soilState == SoilMoistureState.BONE_DRY && (daysSinceLastWater >= 9 || hasCrispy) -> TriageDiagnosisResult(
                suspectedSpecies = species,
                primaryIssue = "Dehydration & Moisture Deficit",
                category = "UNDERWATERING",
                confidence = "High",
                severity = "MODERATE",
                whyItHappened = "Offline Rule Triage matched bone-dry soil (${daysSinceLastWater} days since last watering in ${potMaterial.label}) with crispy or drooping foliage signs.",
                immediateSteps = listOf(
                    "Bottom-water or soak slowly until water drains evenly out of the bottom holes (if pot drains).",
                    "If water rushes straight down the sides, the soil is hydrophobic—soak the pot in a basin for 20 minutes.",
                    "Trim completely crisp brown margins with clean shears, leaving a tiny brown sliver so you don't cut healthy tissue."
                ),
                preventionTip = "Tighten your check-back interval slightly using the 'Dry Early (-2d)' button on the Today tab.",
                recommendedCheckIntervalDays = (daysSinceLastWater - 2).coerceIn(3, 12),
                isSafetyBlocked = false,
                tierUsed = AiTierUsed.LOCAL_OFFLINE_ENGINE
            )

            hasMold -> TriageDiagnosisResult(
                suspectedSpecies = species,
                primaryIssue = "Topsoil Saprophytic Mold & Low Airflow",
                category = "FUNGAL",
                confidence = "Moderate",
                severity = "LOW",
                whyItHappened = "White fuzzy surface film on damp potting mix is usually harmless saprophytic fungus thriving on damp organic matter and low air circulation.",
                immediateSteps = listOf(
                    "Scrape off the top 0.5 inch of white-crusted topsoil and discard.",
                    "Let the top 2 inches of soil dry thoroughly before your next watering.",
                    "Dust lightly with ground cinnamon or increase indirect light and room airflow."
                ),
                preventionTip = "Avoid misting soil directly and consider bottom-watering so the surface stays dry.",
                recommendedCheckIntervalDays = (daysSinceLastWater + 3).coerceIn(6, 14),
                isSafetyBlocked = false,
                tierUsed = AiTierUsed.LOCAL_OFFLINE_ENGINE
            )

            hasDraft -> TriageDiagnosisResult(
                suspectedSpecies = species,
                primaryIssue = "Acclimation or Temperature Draft Shock",
                category = "LIGHT_STRESS",
                confidence = "Moderate",
                severity = "LOW",
                whyItHappened = "Moving a plant or exposing it to heating/AC vents triggers temporary leaf drop or discoloration while foliage adapts to new light and humidity levels.",
                immediateSteps = listOf(
                    "Move at least 3–5 feet away from cold window glass, heaters, or AC vents.",
                    "Measure light in this spot with LeafCoach's Ambient Light Meter in Tools.",
                    "Avoid fertilizing or repotting for 2–3 weeks until new growth stabilizes."
                ),
                preventionTip = "Introduce bright window changes gradually over 7–10 days.",
                recommendedCheckIntervalDays = 8,
                isSafetyBlocked = false,
                tierUsed = AiTierUsed.LOCAL_OFFLINE_ENGINE
            )

            else -> TriageDiagnosisResult(
                suspectedSpecies = species,
                primaryIssue = "General Stress Check (Offline Context Triage)",
                category = "NUTRIENT",
                confidence = "Low",
                severity = "LOW",
                whyItHappened = "No single extreme moisture or pest trigger was flagged from context alone. Queue your leaf photo for cloud Vision AI once quota resets for fine-grained visual leaf analysis.",
                immediateSteps = listOf(
                    "Check soil 2 inches deep before watering—only water when top layer feels dry.",
                    "Inspect undersides of leaves in bright daylight for subtle pests or sap.",
                    "Use the Ambient Light Meter in Tools to confirm this spot matches your species' lux range."
                ),
                preventionTip = "Track every check-back in LeafCoach so your watering cadence adapts to your home's microclimate.",
                recommendedCheckIntervalDays = 8,
                isSafetyBlocked = false,
                tierUsed = AiTierUsed.LOCAL_OFFLINE_ENGINE
            )
        }
    }

    fun buildOfflineCoachReply(
        question: String,
        plant: PlantEntity?,
        potMaterial: PotMaterial,
        hasDrainage: Boolean
    ): String {
        val q = question.lowercase()
        val speciesInfo = plant?.let { BotanicalCatalog.lookupByQuery(it.species) }
        val plantLabel = plant?.name ?: "your plant"

        return when {
            q.contains("prune") || q.contains("cut") || q.contains("yellow") ->
                "Offline Care Coach: Fully yellow or mushy leaves will not turn green again, so snip them cleanly near the base with sterilized scissors to redirect energy. If a leaf is still more than 50% green, leave it until a new leaf unfurls."

            q.contains("root") || q.contains("rot") ->
                "Offline Care Coach: Gently slide $plantLabel from its ${potMaterial.label.lowercase()} pot. Healthy roots are firm and pale cream/tan; rotted roots are dark brown, mushy, and smell earthy-sour. Trim mushy roots, rinse, and repot in airy chunky mix${if (!hasDrainage) " with drainage holes" else ""}."

            q.contains("water") || q.contains("tap") || q.contains("often") -> {
                val cadence = plant?.let { CareScheduleEngine.calculateForPlant(it).computedDays } ?: 8
                val tip = speciesInfo?.humidityNote ?: "Use room-temperature water and let excess drain."
                "Offline Care Coach: $plantLabel is currently calibrated to check every ${cadence}d in its ${potMaterial.label.lowercase()} pot. $tip Always verify the top 2 inches of soil feel dry before pouring."
            }

            q.contains("light") || q.contains("sun") || q.contains("window") -> {
                val ideal = speciesInfo?.let { "${it.idealMinLux}–${it.idealMaxLux} lx" } ?: "1,500–6,000 lx (bright indirect)"
                "Offline Care Coach: Aim for $ideal for $plantLabel. Open the Ambient Light Meter in Tools and hold your phone near the foliage with the top sensor unshaded to check your spot."
            }

            q.contains("cat") || q.contains("dog") || q.contains("pet") || q.contains("toxic") -> {
                if (speciesInfo != null) {
                    "Offline ASPCA Safety Check: ${speciesInfo.commonName} is marked '${speciesInfo.petSafety.label}'. ${speciesInfo.clinicalSigns}"
                } else {
                    "Offline Safety Tip: Look up the exact species in Tools → Verified Pet Safety Guide before placing it where cats or dogs can chew leaves."
                }
            }

            else -> {
                val cadence = plant?.let { CareScheduleEngine.calculateForPlant(it).computedDays } ?: 8
                "Offline Care Coach (0 cloud tokens): For $plantLabel (${potMaterial.label}, ${if (hasDrainage) "draining" else "no drainage"}), stick to checking soil every ${cadence}d and tap 'Still Damp (+3d)' whenever it feels cool or moist below the surface."
            }
        }
    }

    /**
     * Parses hands-free voice transcripts locally for instant 0-token check-back logging.
     */
    fun parseVoiceCommand(transcript: String, plants: List<PlantEntity>): VoiceActionResult {
        val lower = transcript.lowercase()
        val matchedPlant = plants.firstOrNull { plant ->
            lower.contains(plant.name.lowercase()) ||
                plant.name.lowercase().split(" ").any { word -> word.length >= 4 && lower.contains(word) } ||
                lower.contains(plant.species.lowercase())
        } ?: if (plants.size == 1) plants.first() else null

        if (matchedPlant != null) {
            when {
                lower.contains("still damp") || lower.contains("still wet") || lower.contains("snooze") || lower.contains("moist") ->
                    return VoiceActionResult.LogStillDamp(matchedPlant)
                lower.contains("dry early") || lower.contains("bone dry") || lower.contains("super dry") ->
                    return VoiceActionResult.LogDryEarly(matchedPlant)
                lower.contains("watered") || lower.contains("just watered") || lower.contains("gave water") ->
                    return VoiceActionResult.LogWatered(matchedPlant)
            }
        }
        return VoiceActionResult.AskCoach(transcript, matchedPlant)
    }
}

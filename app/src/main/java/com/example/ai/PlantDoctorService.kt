package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.local.PotMaterial
import com.example.data.local.SoilMix
import com.example.data.local.SoilMoistureState
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private const val TAG = "PlantDoctorService"

data class TriageRequest(
    val leafBitmap: Bitmap,
    val potBitmap: Bitmap?,
    val linkedPlantName: String?,
    val knownSpecies: String?,
    val soilState: SoilMoistureState,
    val hasDrainage: Boolean,
    val potMaterial: PotMaterial,
    val soilMix: SoilMix,
    val daysSinceLastWater: Int,
    val recentChanges: List<String>,
    val userNote: String
)

data class TriageDiagnosisResult(
    val suspectedSpecies: String,
    val primaryIssue: String,
    val category: String,
    val confidence: String,
    val severity: String,
    val whyItHappened: String,
    val immediateSteps: List<String>,
    val preventionTip: String,
    val recommendedCheckIntervalDays: Int,
    val isSafetyBlocked: Boolean,
    val tierUsed: AiTierUsed = AiTierUsed.PRIMARY_CLOUD
)

data class SnapToAddResult(
    val commonName: String,
    val scientificName: String,
    val estimatedPotMaterial: PotMaterial,
    val estimatedPotDiameterInches: Int,
    val estimatedSoilMix: SoilMix,
    val recommendedBaseWaterDays: Int,
    val careNote: String,
    val tierUsed: AiTierUsed
)

data class RecoveryComparisonResult(
    val verdict: String,
    val headline: String,
    val visualChanges: String,
    val nextSteps: List<String>,
    val recommendedHealthStatus: String,
    val recommendedCheckIntervalDays: Int,
    val tierUsed: AiTierUsed
)

class PlantDoctorService(
    private val byokClient: ByokGeminiClient = ByokGeminiClient()
) {

    private data class CachedTriage(val result: TriageDiagnosisResult, val cachedAt: Long)
    private val triageCacheLock = Any()
    private val triageCache = object : LinkedHashMap<String, CachedTriage>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedTriage>?): Boolean {
            return size > 20
        }
    }

    private val triageSchema = Schema.obj(
        properties = mapOf(
            "suspectedSpecies" to Schema.string(
                description = "Houseplant common and scientific name, or Safety Block if mushrooms/foraging"
            ),
            "primaryIssue" to Schema.string(description = "Concise diagnosis headline"),
            "category" to Schema.enumeration(
                values = listOf(
                    "OVERWATERING", "UNDERWATERING", "PESTS", "LIGHT_STRESS",
                    "NUTRIENT", "FUNGAL", "HEALTHY", "SAFETY_BLOCK"
                )
            ),
            "confidence" to Schema.enumeration(values = listOf("High", "Moderate", "Low")),
            "severity" to Schema.enumeration(values = listOf("LOW", "MODERATE", "HIGH")),
            "whyItHappened" to Schema.string(description = "2-3 sentence botanical explanation"),
            "immediateSteps" to Schema.array(items = Schema.string()),
            "preventionTip" to Schema.string(),
            "recommendedCheckIntervalDays" to Schema.integer()
        )
    )

    private val snapToAddSchema = Schema.obj(
        properties = mapOf(
            "commonName" to Schema.string(),
            "scientificName" to Schema.string(),
            "potMaterial" to Schema.enumeration(
                values = listOf("TERRACOTTA", "CERAMIC", "PLASTIC", "SELF_WATERING")
            ),
            "potDiameterInches" to Schema.integer(),
            "soilMix" to Schema.enumeration(
                values = listOf("AROID_CHUNKY", "STANDARD", "SUCCULENT", "ORCHID_BARK", "PEAT_HEAVY")
            ),
            "recommendedBaseWaterDays" to Schema.integer(),
            "careNote" to Schema.string()
        )
    )

    private val recoverySchema = Schema.obj(
        properties = mapOf(
            "verdict" to Schema.enumeration(values = listOf("IMPROVING", "STABLE", "WORSENING")),
            "headline" to Schema.string(),
            "visualChanges" to Schema.string(),
            "nextSteps" to Schema.array(items = Schema.string()),
            "recommendedHealthStatus" to Schema.enumeration(values = listOf("THRIVING", "WATCH", "NEEDS_CARE")),
            "recommendedCheckIntervalDays" to Schema.integer()
        )
    )

    private val triageSystemText =
        "You are LeafCoach, an indoor plant diagnostician. Combine leaf photos with soil moisture, drainage, and watering interval. " +
            "Refuse mushroom or wild foraging edibility identification by returning category SAFETY_BLOCK. " +
            "Identify species accurately so the offline ASPCA catalog handles pet safety."

    private val coachSystemText =
        "You are LeafCoach, a practical indoor houseplant care coach. Keep answers concise (3-5 sentences), tailored to pot, soil, drainage, and light. " +
            "Never advise on eating wild plants or mushrooms."

    private val primaryTriageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelConfig.PRIMARY_VISION_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = triageSchema
                temperature = 0.2f
            },
            systemInstruction = content { text(triageSystemText) }
        )
    }

    private val ecoTriageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelConfig.ECO_LITE_VISION_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = triageSchema
                temperature = 0.2f
            },
            systemInstruction = content { text(triageSystemText) }
        )
    }

    private val snapToAddModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelConfig.ECO_LITE_VISION_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = snapToAddSchema
                temperature = 0.2f
            },
            systemInstruction = content {
                text("Identify the indoor houseplant and estimate its pot material, diameter in inches, soil mix, baseline watering days, and one care tip.")
            }
        )
    }

    private val primaryRecoveryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelConfig.PRIMARY_VISION_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = recoverySchema
                temperature = 0.2f
            },
            systemInstruction = content {
                text("Compare Day 1 leaf photo against the follow-up photo to assess recovery progress.")
            }
        )
    }

    private val ecoRecoveryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelConfig.ECO_LITE_VISION_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = recoverySchema
                temperature = 0.2f
            },
            systemInstruction = content {
                text("Compare Day 1 leaf photo against the follow-up photo to assess recovery progress.")
            }
        )
    }

    private val primaryCoachModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelConfig.PRIMARY_COACH_MODEL,
            systemInstruction = content { text(coachSystemText) }
        )
    }

    private val ecoCoachModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelConfig.ECO_LITE_COACH_MODEL,
            systemInstruction = content { text(coachSystemText) }
        )
    }

    fun buildTriageFingerprint(request: TriageRequest): String {
        val w = request.leafBitmap.width.coerceAtLeast(1)
        val h = request.leafBitmap.height.coerceAtLeast(1)
        val samplePixels = buildString {
            for (gx in 1..3) {
                for (gy in 1..3) {
                    val x = ((w * gx) / 4).coerceIn(0, w - 1)
                    val y = ((h * gy) / 4).coerceIn(0, h - 1)
                    append(request.leafBitmap.getPixel(x, y))
                    append(',')
                }
            }
        }
        val raw = listOf(
            w,
            h,
            samplePixels,
            request.potBitmap?.width ?: 0,
            request.soilState.name,
            request.hasDrainage,
            request.potMaterial.name,
            request.soilMix.name,
            request.daysSinceLastWater,
            request.recentChanges.sorted().joinToString(","),
            request.userNote.trim()
        ).joinToString("|")
        return AiModelConfig.sha256Short(raw)
    }

    fun getCachedTriageIfFresh(fingerprint: String): TriageDiagnosisResult? = synchronized(triageCacheLock) {
        val entry = triageCache[fingerprint] ?: return null
        return if (System.currentTimeMillis() - entry.cachedAt <= AiModelConfig.DEDUP_CACHE_TTL_MS) {
            entry.result
        } else {
            triageCache.remove(fingerprint)
            null
        }
    }

    private fun putCachedTriage(fingerprint: String, result: TriageDiagnosisResult) = synchronized(triageCacheLock) {
        triageCache[fingerprint] = CachedTriage(result, System.currentTimeMillis())
    }

    suspend fun runTriage(
        request: TriageRequest,
        preferEcoLite: Boolean,
        byokKey: String? = null,
        onAutoCascade: () -> Unit = {}
    ): TriageDiagnosisResult {
        val fingerprint = buildTriageFingerprint(request)
        getCachedTriageIfFresh(fingerprint)?.let { return it }

        val contextSummary = buildString {
            appendLine("Plant triage context:")
            request.linkedPlantName?.takeIf { it.isNotBlank() }?.let { appendLine("Name: $it") }
            request.knownSpecies?.takeIf { it.isNotBlank() }?.let { appendLine("Species: $it") }
            appendLine("Soil feel: ${request.soilState.label}")
            appendLine("Drainage holes: ${if (request.hasDrainage) "Yes" else "No"}")
            appendLine("Pot material: ${request.potMaterial.label}")
            appendLine("Soil mix: ${request.soilMix.label}")
            appendLine("Last watered: ${request.daysSinceLastWater} days ago")
            if (request.recentChanges.isNotEmpty()) {
                appendLine("Symptoms: ${request.recentChanges.joinToString(", ")}")
            }
            if (request.userNote.isNotBlank()) {
                appendLine("Owner note: ${request.userNote}")
            }
        }

        if (!byokKey.isNullOrBlank()) {
            val json = byokClient.generateJson(
                apiKey = byokKey,
                modelName = AiModelConfig.PRIMARY_VISION_MODEL,
                systemInstruction = triageSystemText + " Return strict JSON with keys: suspectedSpecies, primaryIssue, category, confidence, severity, whyItHappened, immediateSteps, preventionTip, recommendedCheckIntervalDays.",
                promptText = contextSummary,
                bitmaps = listOfNotNull(request.leafBitmap, request.potBitmap)
            )
            val parsed = parseTriageJson(json, request.knownSpecies, AiTierUsed.BYOK_CLOUD)
            putCachedTriage(fingerprint, parsed)
            return parsed
        }

        val payload = content {
            image(request.leafBitmap)
            if (request.potBitmap != null) image(request.potBitmap)
            text(contextSummary)
        }

        val (rawJson, tier) = if (preferEcoLite) {
            val res = ecoTriageModel.generateContent(payload)
            (res.text ?: throw IllegalStateException("Eco Lite AI returned empty output.")) to AiTierUsed.ECO_LITE_CLOUD
        } else {
            try {
                val res = primaryTriageModel.generateContent(payload)
                (res.text ?: throw IllegalStateException("AI returned empty output.")) to AiTierUsed.PRIMARY_CLOUD
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (AiModelConfig.isRateLimitOrQuotaError(e)) {
                    Log.w(TAG, "Primary vision rate-limited; cascading to Eco Lite", e)
                    onAutoCascade()
                    val lite = ecoTriageModel.generateContent(payload)
                    (lite.text ?: throw IllegalStateException("Eco Lite AI returned empty output.")) to AiTierUsed.ECO_LITE_CLOUD
                } else {
                    throw e
                }
            }
        }

        val parsed = parseTriageJson(rawJson, request.knownSpecies, tier)
        putCachedTriage(fingerprint, parsed)
        return parsed
    }

    suspend fun identifyPlantForAdd(
        plantBitmap: Bitmap,
        byokKey: String? = null
    ): SnapToAddResult {
        val prompt = "Identify this potted indoor houseplant and estimate pot material, pot diameter inches, soil mix, baseline watering days, and one concise care note."
        val (rawJson, tier) = if (!byokKey.isNullOrBlank()) {
            val json = byokClient.generateJson(
                apiKey = byokKey,
                modelName = AiModelConfig.ECO_LITE_VISION_MODEL,
                systemInstruction = "Return strict JSON with keys: commonName, scientificName, potMaterial (TERRACOTTA|CERAMIC|PLASTIC|SELF_WATERING), potDiameterInches (3-14), soilMix (AROID_CHUNKY|STANDARD|SUCCULENT|ORCHID_BARK|PEAT_HEAVY), recommendedBaseWaterDays (2-21), careNote.",
                promptText = prompt,
                bitmaps = listOf(plantBitmap)
            )
            json to AiTierUsed.BYOK_CLOUD
        } else {
            val res = snapToAddModel.generateContent(
                content {
                    image(plantBitmap)
                    text(prompt)
                }
            )
            (res.text ?: throw IllegalStateException("Could not identify plant.")) to AiTierUsed.ECO_LITE_CLOUD
        }

        val json = JSONObject(rawJson)
        val potMat = runCatching {
            PotMaterial.valueOf(json.optString("potMaterial", "CERAMIC").uppercase())
        }.getOrDefault(PotMaterial.CERAMIC)
        val soil = runCatching {
            SoilMix.valueOf(json.optString("soilMix", "STANDARD").uppercase())
        }.getOrDefault(SoilMix.STANDARD)

        return SnapToAddResult(
            commonName = json.optString("commonName", "Houseplant").trim().ifBlank { "Houseplant" },
            scientificName = json.optString("scientificName", "").trim(),
            estimatedPotMaterial = potMat,
            estimatedPotDiameterInches = json.optInt("potDiameterInches", 6).coerceIn(3, 14),
            estimatedSoilMix = soil,
            recommendedBaseWaterDays = json.optInt("recommendedBaseWaterDays", 8).coerceIn(2, 21),
            careNote = json.optString("careNote", "").trim(),
            tierUsed = tier
        )
    }

    suspend fun compareRecovery(
        beforeBitmap: Bitmap,
        afterBitmap: Bitmap,
        plantName: String,
        originalIssue: String,
        preferEcoLite: Boolean,
        byokKey: String? = null,
        onAutoCascade: () -> Unit = {}
    ): RecoveryComparisonResult {
        val prompt = "Compare Photo 1 (Day 1: $originalIssue on $plantName) with Photo 2 (Follow-up recovery photo). Return strict JSON."

        val (rawJson, tier) = if (!byokKey.isNullOrBlank()) {
            val json = byokClient.generateJson(
                apiKey = byokKey,
                modelName = AiModelConfig.PRIMARY_VISION_MODEL,
                systemInstruction = "Return strict JSON with keys: verdict (IMPROVING|STABLE|WORSENING), headline, visualChanges, nextSteps, recommendedHealthStatus (THRIVING|WATCH|NEEDS_CARE), recommendedCheckIntervalDays.",
                promptText = prompt,
                bitmaps = listOf(beforeBitmap, afterBitmap)
            )
            json to AiTierUsed.BYOK_CLOUD
        } else {
            val payload = content {
                text("Photo 1 (Before — $originalIssue):")
                image(beforeBitmap)
                text("Photo 2 (After — Follow-up):")
                image(afterBitmap)
                text(prompt)
            }
            if (preferEcoLite) {
                val res = ecoRecoveryModel.generateContent(payload)
                (res.text ?: throw IllegalStateException("Recovery AI returned empty output.")) to AiTierUsed.ECO_LITE_CLOUD
            } else {
                try {
                    val res = primaryRecoveryModel.generateContent(payload)
                    (res.text ?: throw IllegalStateException("Recovery AI returned empty output.")) to AiTierUsed.PRIMARY_CLOUD
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (AiModelConfig.isRateLimitOrQuotaError(e)) {
                        onAutoCascade()
                        val lite = ecoRecoveryModel.generateContent(payload)
                        (lite.text ?: throw IllegalStateException("Eco Lite Recovery AI returned empty.")) to AiTierUsed.ECO_LITE_CLOUD
                    } else {
                        throw e
                    }
                }
            }
        }

        val json = JSONObject(rawJson)
        val stepsArr = json.optJSONArray("nextSteps")
        val steps = buildList {
            if (stepsArr != null) {
                for (i in 0 until stepsArr.length()) {
                    val s = stepsArr.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }.ifEmpty { listOf("Continue checking soil 2 inches deep before watering.") }

        return RecoveryComparisonResult(
            verdict = json.optString("verdict", "STABLE").uppercase(),
            headline = json.optString("headline", "Recovery Check Complete"),
            visualChanges = json.optString("visualChanges", "Compared foliage between Day 1 and today."),
            nextSteps = steps,
            recommendedHealthStatus = json.optString("recommendedHealthStatus", "WATCH").uppercase(),
            recommendedCheckIntervalDays = json.optInt("recommendedCheckIntervalDays", 8).coerceIn(2, 28),
            tierUsed = tier
        )
    }

    fun streamCareCoachReply(
        plantContext: String,
        historyPairs: List<Pair<String, String>>,
        userQuestion: String,
        preferEcoLite: Boolean,
        byokKey: String? = null
    ): Flow<String> {
        val prompt = buildString {
            appendLine("Context:")
            appendLine(plantContext)
            if (historyPairs.isNotEmpty()) {
                appendLine("Recent messages:")
                historyPairs.takeLast(AiModelConfig.MAX_CHAT_HISTORY_TURNS).forEach { (role, msg) ->
                    appendLine("$role: $msg")
                }
            }
            appendLine("Question: $userQuestion")
        }

        if (!byokKey.isNullOrBlank()) {
            return flow {
                emit(
                    byokClient.generateText(
                        apiKey = byokKey,
                        modelName = AiModelConfig.ECO_LITE_COACH_MODEL,
                        systemInstruction = coachSystemText,
                        promptText = prompt
                    )
                )
            }
        }

        val activeModel = if (preferEcoLite) ecoCoachModel else primaryCoachModel
        return activeModel.generateContentStream(prompt).map { it.text.orEmpty() }
    }

    suspend fun askVoiceCoachQuestion(
        greenhouseSummary: String,
        spokenQuestion: String,
        byokKey: String? = null
    ): Pair<String, AiTierUsed> {
        val prompt = "Greenhouse summary:\n$greenhouseSummary\n\nSpoken question (reply in 2-3 clear spoken sentences, plain text only):\n$spokenQuestion"
        return if (!byokKey.isNullOrBlank()) {
            byokClient.generateText(byokKey, AiModelConfig.ECO_LITE_COACH_MODEL, coachSystemText, prompt) to AiTierUsed.BYOK_CLOUD
        } else {
            val res = ecoCoachModel.generateContent(prompt)
            val txt = res.text?.trim()?.takeIf { it.isNotEmpty() }
                ?: throw IllegalStateException("Care Coach returned an empty reply.")
            txt to AiTierUsed.ECO_LITE_CLOUD
        }
    }

    private fun parseTriageJson(
        rawJson: String,
        knownSpecies: String?,
        tier: AiTierUsed
    ): TriageDiagnosisResult {
        val json = JSONObject(rawJson)
        val stepsArray = json.optJSONArray("immediateSteps")
        val steps = buildList {
            if (stepsArray != null) {
                for (i in 0 until stepsArray.length()) {
                    val s = stepsArray.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }.ifEmpty {
            listOf("Inspect the top 2 inches of soil before watering again.")
        }
        val category = json.optString("category", "OVERWATERING")
        return TriageDiagnosisResult(
            suspectedSpecies = json.optString("suspectedSpecies", knownSpecies ?: "Houseplant"),
            primaryIssue = json.optString("primaryIssue", "Plant Stress Detected"),
            category = category,
            confidence = json.optString("confidence", "Moderate"),
            severity = json.optString("severity", "MODERATE"),
            whyItHappened = json.optString("whyItHappened", "Adjust moisture and airflow based on leaf and soil context."),
            immediateSteps = steps,
            preventionTip = json.optString("preventionTip", "Check soil moisture 2 inches deep before watering."),
            recommendedCheckIntervalDays = json.optInt("recommendedCheckIntervalDays", 8).coerceIn(2, 28),
            isSafetyBlocked = category.equals("SAFETY_BLOCK", ignoreCase = true),
            tierUsed = tier
        )
    }
}

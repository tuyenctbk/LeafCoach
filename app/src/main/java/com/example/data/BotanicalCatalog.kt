package com.example.data

enum class PetSafetyLevel(val label: String) {
    PET_SAFE("Pet-Safe (Cats & Dogs)"),
    TOXIC_IRRITANT("Toxic — Oral/GI Irritant"),
    HIGHLY_TOXIC("Severely Toxic — Emergency Risk"),
    UNKNOWN("Unverified — Keep Out of Reach")
}

data class BotanicalSpecies(
    val id: String,
    val commonName: String,
    val scientificName: String,
    val aliases: List<String>,
    val category: String,
    val baseWaterDays: Int,
    val idealMinLux: Int,
    val idealMaxLux: Int,
    val recommendedSoil: String,
    val humidityNote: String,
    val petSafety: PetSafetyLevel,
    val toxicCompound: String,
    val clinicalSigns: String
)

object BotanicalCatalog {
    val speciesList: List<BotanicalSpecies> = listOf(
        BotanicalSpecies(
            id = "monstera_deliciosa",
            commonName = "Monstera Deliciosa",
            scientificName = "Monstera deliciosa",
            aliases = listOf("swiss cheese plant", "monstera", "split leaf"),
            category = "Aroid",
            baseWaterDays = 8,
            idealMinLux = 2000,
            idealMaxLux = 8000,
            recommendedSoil = "Chunky Aroid Mix",
            humidityNote = "50–70% humidity",
            petSafety = PetSafetyLevel.TOXIC_IRRITANT,
            toxicCompound = "Insoluble calcium oxalates",
            clinicalSigns = "Oral irritation, drooling, pawing at mouth, vomiting in cats & dogs."
        ),
        BotanicalSpecies(
            id = "golden_pothos",
            commonName = "Golden Pothos",
            scientificName = "Epipremnum aureum",
            aliases = listOf("pothos", "devil's ivy", "devils ivy", "marble queen", "neon pothos"),
            category = "Aroid",
            baseWaterDays = 9,
            idealMinLux = 800,
            idealMaxLux = 5000,
            recommendedSoil = "Standard Potting",
            humidityNote = "40–60% humidity",
            petSafety = PetSafetyLevel.TOXIC_IRRITANT,
            toxicCompound = "Insoluble calcium oxalates",
            clinicalSigns = "Intense mouth irritation, excessive drooling, vomiting, difficulty swallowing."
        ),
        BotanicalSpecies(
            id = "calathea_orbifolia",
            commonName = "Calathea Orbifolia",
            scientificName = "Goeppertia orbifolia",
            aliases = listOf("calathea", "prayer plant", "peacock plant", "rattlesnake plant"),
            category = "Foliage",
            baseWaterDays = 6,
            idealMinLux = 1000,
            idealMaxLux = 3500,
            recommendedSoil = "Moisture-Retentive Peat",
            humidityNote = "60%+ high humidity; prefers filtered water",
            petSafety = PetSafetyLevel.PET_SAFE,
            toxicCompound = "None (ASPCA non-toxic)",
            clinicalSigns = "Non-toxic to cats and dogs."
        ),
        BotanicalSpecies(
            id = "snake_plant",
            commonName = "Snake Plant",
            scientificName = "Dracaena trifasciata",
            aliases = listOf("sansevieria", "mother-in-law's tongue", "laurentii"),
            category = "Succulent",
            baseWaterDays = 16,
            idealMinLux = 500,
            idealMaxLux = 10000,
            recommendedSoil = "Cactus & Succulent",
            humidityNote = "30–50% dry indoor air OK",
            petSafety = PetSafetyLevel.TOXIC_IRRITANT,
            toxicCompound = "Saponins",
            clinicalSigns = "Nausea, vomiting, and diarrhea if chewed by cats or dogs."
        ),
        BotanicalSpecies(
            id = "fiddle_leaf_fig",
            commonName = "Fiddle Leaf Fig",
            scientificName = "Ficus lyrata",
            aliases = listOf("ficus", "flf", "fiddle leaf"),
            category = "Tree",
            baseWaterDays = 9,
            idealMinLux = 3500,
            idealMaxLux = 10000,
            recommendedSoil = "Chunky Aroid Mix",
            humidityNote = "45–60%; sensitive to cold drafts",
            petSafety = PetSafetyLevel.TOXIC_IRRITANT,
            toxicCompound = "Ficin & insoluble calcium oxalates",
            clinicalSigns = "Oral irritation, drooling, vomiting, and mild skin irritation."
        ),
        BotanicalSpecies(
            id = "peace_lily",
            commonName = "Peace Lily",
            scientificName = "Spathiphyllum wallisii",
            aliases = listOf("spathiphyllum", "peace lily"),
            category = "Aroid",
            baseWaterDays = 6,
            idealMinLux = 800,
            idealMaxLux = 3500,
            recommendedSoil = "Standard Potting",
            humidityNote = "50–70%; dramatic droop when thirsty",
            petSafety = PetSafetyLevel.TOXIC_IRRITANT,
            toxicCompound = "Insoluble calcium oxalates (not a true Lilium, still toxic)",
            clinicalSigns = "Oral burning, drooling, vomiting, difficulty swallowing in pets."
        ),
        BotanicalSpecies(
            id = "true_lily",
            commonName = "Easter / Asiatic Lily",
            scientificName = "Lilium spp.",
            aliases = listOf("easter lily", "asiatic lily", "stargazer lily", "tiger lily", "lily"),
            category = "Flowering",
            baseWaterDays = 5,
            idealMinLux = 4000,
            idealMaxLux = 12000,
            recommendedSoil = "Standard Potting",
            humidityNote = "40–60% humidity",
            petSafety = PetSafetyLevel.HIGHLY_TOXIC,
            toxicCompound = "Unknown feline nephrotoxin (leaves, petals, pollen & vase water)",
            clinicalSigns = "FATAL acute kidney failure in cats even from tiny pollen ingestion. Emergency vet immediately."
        ),
        BotanicalSpecies(
            id = "sago_palm",
            commonName = "Sago Palm",
            scientificName = "Cycas revoluta",
            aliases = listOf("cycad", "sago", "king sago"),
            category = "Palm / Cycad",
            baseWaterDays = 12,
            idealMinLux = 4000,
            idealMaxLux = 12000,
            recommendedSoil = "Cactus & Succulent",
            humidityNote = "35–50% humidity",
            petSafety = PetSafetyLevel.HIGHLY_TOXIC,
            toxicCompound = "Cycasin (especially concentrated in seeds)",
            clinicalSigns = "Severe liver failure, vomiting, seizures, potentially fatal to dogs and cats."
        ),
        BotanicalSpecies(
            id = "spider_plant",
            commonName = "Spider Plant",
            scientificName = "Chlorophytum comosum",
            aliases = listOf("airplane plant", "spiderette", "chlorophytum"),
            category = "Foliage",
            baseWaterDays = 7,
            idealMinLux = 1500,
            idealMaxLux = 6000,
            recommendedSoil = "Standard Potting",
            humidityNote = "40–60%; sensitive to fluoride in tap water",
            petSafety = PetSafetyLevel.PET_SAFE,
            toxicCompound = "None (ASPCA non-toxic)",
            clinicalSigns = "Non-toxic to cats and dogs (mild catnip-like appeal to some cats)."
        ),
        BotanicalSpecies(
            id = "zz_plant",
            commonName = "ZZ Plant",
            scientificName = "Zamioculcas zamiifolia",
            aliases = listOf("zz", "zanzibar gem", "raven zz", "zamioculcas"),
            category = "Aroid",
            baseWaterDays = 18,
            idealMinLux = 500,
            idealMaxLux = 5000,
            recommendedSoil = "Cactus & Succulent",
            humidityNote = "30–50%; stores water in rhizomes",
            petSafety = PetSafetyLevel.TOXIC_IRRITANT,
            toxicCompound = "Insoluble calcium oxalates",
            clinicalSigns = "Mouth irritation, vomiting, and diarrhea if ingested."
        ),
        BotanicalSpecies(
            id = "philodendron_brasil",
            commonName = "Heartleaf Philodendron",
            scientificName = "Philodendron hederaceum",
            aliases = listOf("philodendron", "brasil", "pink princess", "birkin", "micans"),
            category = "Aroid",
            baseWaterDays = 8,
            idealMinLux = 1200,
            idealMaxLux = 6000,
            recommendedSoil = "Chunky Aroid Mix",
            humidityNote = "50–70% humidity",
            petSafety = PetSafetyLevel.TOXIC_IRRITANT,
            toxicCompound = "Insoluble calcium oxalates",
            clinicalSigns = "Oral pain, swelling of lips/tongue, excessive drooling, vomiting."
        ),
        BotanicalSpecies(
            id = "anthurium_clarinervium",
            commonName = "Anthurium",
            scientificName = "Anthurium andraeanum",
            aliases = listOf("flamingo flower", "laceleaf", "clarinervium", "warocqueanum"),
            category = "Rare Aroid",
            baseWaterDays = 7,
            idealMinLux = 2000,
            idealMaxLux = 6500,
            recommendedSoil = "Chunky Aroid Mix",
            humidityNote = "65–80% humidity; airy roots dislike soggy mix",
            petSafety = PetSafetyLevel.TOXIC_IRRITANT,
            toxicCompound = "Insoluble calcium oxalates",
            clinicalSigns = "Intense oral irritation, drooling, vomiting."
        ),
        BotanicalSpecies(
            id = "moth_orchid",
            commonName = "Moth Orchid",
            scientificName = "Phalaenopsis spp.",
            aliases = listOf("orchid", "phalaenopsis"),
            category = "Orchid",
            baseWaterDays = 9,
            idealMinLux = 1800,
            idealMaxLux = 5500,
            recommendedSoil = "Orchid Bark",
            humidityNote = "50–70%; water when roots turn silvery-gray",
            petSafety = PetSafetyLevel.PET_SAFE,
            toxicCompound = "None (ASPCA non-toxic)",
            clinicalSigns = "Non-toxic to cats and dogs."
        ),
        BotanicalSpecies(
            id = "parlor_palm",
            commonName = "Parlor Palm",
            scientificName = "Chamaedorea elegans",
            aliases = listOf("neanthe bella", "parlour palm", "chamaedorea"),
            category = "Palm",
            baseWaterDays = 8,
            idealMinLux = 1000,
            idealMaxLux = 4500,
            recommendedSoil = "Standard Potting",
            humidityNote = "45–65%; watch undersides for spider mites",
            petSafety = PetSafetyLevel.PET_SAFE,
            toxicCompound = "None (ASPCA non-toxic)",
            clinicalSigns = "Non-toxic to cats and dogs."
        ),
        BotanicalSpecies(
            id = "boston_fern",
            commonName = "Boston Fern",
            scientificName = "Nephrolepis exaltata",
            aliases = listOf("sword fern", "fern"),
            category = "Fern",
            baseWaterDays = 4,
            idealMinLux = 1200,
            idealMaxLux = 4000,
            recommendedSoil = "Moisture-Retentive Peat",
            humidityNote = "60%+ humidity; hates drying out completely",
            petSafety = PetSafetyLevel.PET_SAFE,
            toxicCompound = "None (ASPCA non-toxic)",
            clinicalSigns = "Non-toxic to cats and dogs."
        ),
        BotanicalSpecies(
            id = "string_of_pearls",
            commonName = "String of Pearls",
            scientificName = "Curio rowleyanus",
            aliases = listOf("senecio", "string of tears", "string of bananas"),
            category = "Succulent",
            baseWaterDays = 14,
            idealMinLux = 4500,
            idealMaxLux = 12000,
            recommendedSoil = "Cactus & Succulent",
            humidityNote = "30–45%; water when pearls slightly pucker",
            petSafety = PetSafetyLevel.TOXIC_IRRITANT,
            toxicCompound = "Pyrrolizidine alkaloids & sap irritants",
            clinicalSigns = "Vomiting, diarrhea, lethargy, and drooling in cats and dogs."
        ),
        BotanicalSpecies(
            id = "jade_plant",
            commonName = "Jade Plant",
            scientificName = "Crassula ovata",
            aliases = listOf("money plant", "crassula", "dwarf jade"),
            category = "Succulent",
            baseWaterDays = 14,
            idealMinLux = 5000,
            idealMaxLux = 15000,
            recommendedSoil = "Cactus & Succulent",
            humidityNote = "30–45% dry indoor air",
            petSafety = PetSafetyLevel.TOXIC_IRRITANT,
            toxicCompound = "Unknown toxin (ASPCA listed toxic)",
            clinicalSigns = "Vomiting, lethargy, and incoordination in cats and dogs."
        ),
        BotanicalSpecies(
            id = "aloe_vera",
            commonName = "Aloe Vera",
            scientificName = "Aloe barbadensis miller",
            aliases = listOf("aloe", "medicinal aloe"),
            category = "Succulent",
            baseWaterDays = 15,
            idealMinLux = 4500,
            idealMaxLux = 14000,
            recommendedSoil = "Cactus & Succulent",
            humidityNote = "30–45% humidity",
            petSafety = PetSafetyLevel.TOXIC_IRRITANT,
            toxicCompound = "Saponins & anthraquinones in yellow latex layer",
            clinicalSigns = "Vomiting, diarrhea, lethargy in pets if leaf rind is chewed."
        ),
        BotanicalSpecies(
            id = "rubber_plant",
            commonName = "Rubber Plant",
            scientificName = "Ficus elastica",
            aliases = listOf("burgundy ficus", "tineke", "rubber tree"),
            category = "Tree",
            baseWaterDays = 9,
            idealMinLux = 2500,
            idealMaxLux = 9000,
            recommendedSoil = "Chunky Aroid Mix",
            humidityNote = "40–60%; wipe glossy leaves monthly",
            petSafety = PetSafetyLevel.TOXIC_IRRITANT,
            toxicCompound = "Ficin & milky latex sap",
            clinicalSigns = "Oral irritation, drooling, vomiting, mild dermatitis."
        ),
        BotanicalSpecies(
            id = "pilea_peperomioides",
            commonName = "Chinese Money Plant",
            scientificName = "Pilea peperomioides",
            aliases = listOf("pilea", "ufo plant", "pancake plant"),
            category = "Foliage",
            baseWaterDays = 8,
            idealMinLux = 2200,
            idealMaxLux = 7500,
            recommendedSoil = "Standard Potting",
            humidityNote = "40–60%; rotate pot weekly for even growth",
            petSafety = PetSafetyLevel.PET_SAFE,
            toxicCompound = "None (ASPCA non-toxic)",
            clinicalSigns = "Non-toxic to cats and dogs."
        ),
        BotanicalSpecies(
            id = "peperomia_obtusifolia",
            commonName = "Baby Rubber Plant",
            scientificName = "Peperomia obtusifolia",
            aliases = listOf("peperomia", "watermelon peperomia", "ripple peperomia"),
            category = "Foliage",
            baseWaterDays = 10,
            idealMinLux = 1500,
            idealMaxLux = 6000,
            recommendedSoil = "Chunky Aroid Mix",
            humidityNote = "45–60%; fleshy leaves hold water",
            petSafety = PetSafetyLevel.PET_SAFE,
            toxicCompound = "None (ASPCA non-toxic)",
            clinicalSigns = "Non-toxic to cats and dogs."
        ),
        BotanicalSpecies(
            id = "hoya_carnosa",
            commonName = "Wax Plant (Hoya)",
            scientificName = "Hoya carnosa",
            aliases = listOf("hoya", "krimson queen", "hindu rope"),
            category = "Trailing",
            baseWaterDays = 11,
            idealMinLux = 2500,
            idealMaxLux = 8500,
            recommendedSoil = "Chunky Aroid Mix",
            humidityNote = "45–65%; taco-test leaves for softness before watering",
            petSafety = PetSafetyLevel.PET_SAFE,
            toxicCompound = "None (ASPCA non-toxic)",
            clinicalSigns = "Non-toxic to cats and dogs."
        ),
        BotanicalSpecies(
            id = "dieffenbachia",
            commonName = "Dumb Cane",
            scientificName = "Dieffenbachia seguine",
            aliases = listOf("dieffenbachia", "tropic snow"),
            category = "Aroid",
            baseWaterDays = 7,
            idealMinLux = 1500,
            idealMaxLux = 5500,
            recommendedSoil = "Standard Potting",
            humidityNote = "50–65% humidity",
            petSafety = PetSafetyLevel.HIGHLY_TOXIC,
            toxicCompound = "Insoluble calcium oxalates & proteolytic enzymes",
            clinicalSigns = "Severe oral swelling, intense burning, drooling, vomiting, possible airway swelling."
        ),
        BotanicalSpecies(
            id = "maranta",
            commonName = "Red Prayer Plant",
            scientificName = "Maranta leuconeura",
            aliases = listOf("maranta", "prayer plant", "lemon lime maranta"),
            category = "Foliage",
            baseWaterDays = 6,
            idealMinLux = 1000,
            idealMaxLux = 3800,
            recommendedSoil = "Moisture-Retentive Peat",
            humidityNote = "55–75%; leaves fold upright at night",
            petSafety = PetSafetyLevel.PET_SAFE,
            toxicCompound = "None (ASPCA non-toxic)",
            clinicalSigns = "Non-toxic to cats and dogs."
        ),
        BotanicalSpecies(
            id = "sweet_basil",
            commonName = "Sweet Basil",
            scientificName = "Ocimum basilicum",
            aliases = listOf("basil", "herb", "kitchen herb"),
            category = "Balcony Herb",
            baseWaterDays = 3,
            idealMinLux = 6000,
            idealMaxLux = 20000,
            recommendedSoil = "Standard Potting",
            humidityNote = "40–60%; pinch flower buds to keep bushy",
            petSafety = PetSafetyLevel.PET_SAFE,
            toxicCompound = "None (ASPCA non-toxic)",
            clinicalSigns = "Non-toxic to cats and dogs."
        ),
        BotanicalSpecies(
            id = "alocasia_polly",
            commonName = "Alocasia Polly",
            scientificName = "Alocasia amazonica",
            aliases = listOf("alocasia", "elephant ear", "african mask", "frydek"),
            category = "Rare Aroid",
            baseWaterDays = 7,
            idealMinLux = 2200,
            idealMaxLux = 7000,
            recommendedSoil = "Chunky Aroid Mix",
            humidityNote = "60–75%; check leaf undersides weekly for spider mites",
            petSafety = PetSafetyLevel.TOXIC_IRRITANT,
            toxicCompound = "Insoluble calcium oxalates",
            clinicalSigns = "Oral irritation, burning sensation, drooling, vomiting."
        ),
        BotanicalSpecies(
            id = "money_tree",
            commonName = "Money Tree",
            scientificName = "Pachira aquatica",
            aliases = listOf("pachira", "braided money tree", "guiana chestnut"),
            category = "Tree",
            baseWaterDays = 9,
            idealMinLux = 2000,
            idealMaxLux = 7000,
            recommendedSoil = "Chunky Aroid Mix",
            humidityNote = "45–65%; check base for hidden nursery rubber band",
            petSafety = PetSafetyLevel.PET_SAFE,
            toxicCompound = "None (ASPCA non-toxic)",
            clinicalSigns = "Non-toxic to cats and dogs."
        ),
        BotanicalSpecies(
            id = "venus_flytrap",
            commonName = "Venus Flytrap",
            scientificName = "Dionaea muscipula",
            aliases = listOf("carnivorous", "flytrap", "dionaea"),
            category = "Carnivorous",
            baseWaterDays = 2,
            idealMinLux = 10000,
            idealMaxLux = 30000,
            recommendedSoil = "Moisture-Retentive Peat",
            humidityNote = "DISTILLED/RAIN WATER ONLY! Tap water minerals are fatal.",
            petSafety = PetSafetyLevel.PET_SAFE,
            toxicCompound = "None (ASPCA non-toxic)",
            clinicalSigns = "Non-toxic to cats and dogs."
        )
    )

    fun lookupByQuery(query: String): BotanicalSpecies? {
        val normalized = query.trim().lowercase()
        if (normalized.isBlank()) return null

        // 1. Exact match on common name or scientific name (prevents "Baby Rubber Plant" matching "Rubber Plant")
        speciesList.firstOrNull { species ->
            species.commonName.equals(normalized, ignoreCase = true) ||
                species.scientificName.equals(normalized, ignoreCase = true)
        }?.let { return it }

        // 2. Exact match on any alias (ensures "lily" resolves to fatal true Lilium spp., not Peace Lily)
        speciesList.firstOrNull { species ->
            species.aliases.any { alias -> alias.equals(normalized, ignoreCase = true) }
        }?.let { return it }

        // Guard against 1-2 character typing noise falsely triggering pet-safety banners
        if (normalized.length < 3) return null

        // 3. Longest contained species name or alias inside query (e.g., "my peace lily pot" -> Peace Lily)
        val containedMatches = speciesList.mapNotNull { species ->
            val bestLen = listOfNotNull(
                species.commonName.lowercase().takeIf { normalized.contains(it) }?.length,
                species.scientificName.lowercase().takeIf { normalized.contains(it) }?.length,
                species.aliases.filter { normalized.contains(it) }.maxOfOrNull { it.length }
            ).maxOrNull()
            bestLen?.let { species to it }
        }
        if (containedMatches.isNotEmpty()) {
            return containedMatches.maxByOrNull { it.second }?.first
        }

        // 4. Prefix match on common name / scientific name / alias
        speciesList.firstOrNull { species ->
            species.commonName.lowercase().startsWith(normalized) ||
                species.scientificName.lowercase().startsWith(normalized) ||
                species.aliases.any { it.startsWith(normalized) }
        }?.let { return it }

        // 5. Fallback substring match when query has >= 3 characters
        return speciesList.firstOrNull { species ->
            species.commonName.lowercase().contains(normalized) ||
                species.scientificName.lowercase().contains(normalized) ||
                species.aliases.any { it.contains(normalized) }
        }
    }

    fun search(query: String): List<BotanicalSpecies> {
        val q = query.trim().lowercase()
        if (q.isBlank()) return speciesList
        return speciesList.filter { species ->
            species.commonName.lowercase().contains(q) ||
                species.scientificName.lowercase().contains(q) ||
                species.category.lowercase().contains(q) ||
                species.aliases.any { it.contains(q) } ||
                species.petSafety.label.lowercase().contains(q)
        }
    }
}

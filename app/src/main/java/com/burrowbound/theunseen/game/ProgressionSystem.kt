package com.burrowbound.theunseen.game

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max

enum class TrophyTier(val label: String, val colorHex: Int) {
    BRONZE("BRONZE", 0xFFD98A4E.toInt()),
    SILVER("SILVER", 0xFFC5D2DC.toInt()),
    GOLD("GOLD", 0xFFF2C94C.toInt()),
    PLATINUM("PLATINUM", 0xFF7BE8F6.toInt())
}

enum class NeutralizationKind {
    DEFEATED,   // Destroyed/detonated via overheat blast or rogue Volt Robot zap
    DISABLED,   // Powered down/disabled via Neural Link or breaker
    HIJACKED,   // Possessed via Neural Link (VOLT-MK3)
    BYPASSED    // Passed alive and unalerted through a completed room (stealth honor stat)
}

data class SpecimenDef(
    val number: Int,
    val id: String,
    val codename: String,
    val classification: String,
    val location: String,
    val chapter: Int,
    val lore: String,
    val isSecret: Boolean = false,
    val accentR: Float = 0.24f,
    val accentG: Float = 0.90f,
    val accentB: Float = 0.86f
)

data class TrophyDef(
    val id: String,
    val title: String,
    val description: String,
    val tier: TrophyTier,
    val isSecret: Boolean = false,
    val targetCount: Int = 1
)

data class RoomDef(
    val id: String,
    val number: Int,
    val name: String,
    val minX: Float,
    val maxX: Float
)

data class RegistryUpdateBanner(
    val specimen: SpecimenDef,
    val rescuedCount: Int,
    val totalCount: Int,
    val isReEncounter: Boolean = false,
    var age: Float = 0f,
    val maxAge: Float = 5.4f
)

data class TrophyUnlockBanner(
    val trophy: TrophyDef,
    var age: Float = 0f,
    val maxAge: Float = 4.6f
)

object SpecimenCatalog {
    const val TOTAL_SPECIMENS = 50

    val all: List<SpecimenDef> = listOf(
        // --- CHAPTER 1: AREA 1051 (Playable Chambers SP-001 .. SP-008) ---
        SpecimenDef(1, "SP-001", "LUMEN-ECHO", "Bioluminescent Symbiote", "Area 1051 · Containment Bay 01", 1, "Emits low-frequency cyan pulses synchronized with nearby heartbeats. Shows non-hostile curiosity.", false, 0.22f, 0.92f, 0.88f),
        SpecimenDef(2, "SP-002", "GLASS-WEAVER", "Chitinous Mimic Larva", "Area 1051 · Observation Chamber", 1, "Refracts surveillance beams along segmented plates. Kept under constant halogen load.", false, 0.52f, 0.86f, 0.98f),
        SpecimenDef(3, "SP-003", "ARC-MITE", "Electro-Neural Parasite", "Area 1051 · Research Wing", 1, "Feeds passively on copper conduits. Can momentarily calm automated patrol sensors.", false, 0.34f, 0.78f, 1.0f),
        SpecimenDef(4, "SP-004", "NULL-MOTH", "Phase-Blind Aerial Organism", "Area 1051 · Security Catwalk", 1, "Hidden on the upper maintenance truss. Wing dust scrambles optical laser gates.", true, 0.88f, 0.62f, 1.0f),
        SpecimenDef(5, "SP-005", "MYCO-PULSE", "Sentient Spore Colony", "Area 1051 · Coolant Conduit 05", 1, "A single consciousness distributed across drifting pale tendrils. Reacts to bio-electric links.", true, 0.26f, 0.96f, 0.68f),
        SpecimenDef(6, "SP-006", "K9-WHISPER", "Ultrasonic Acoustic Leech", "Area 1051 · K9 Holding Airlock", 1, "Generates sub-audible hums that briefly unsettle facility attack hounds.", false, 0.98f, 0.68f, 0.30f),
        SpecimenDef(7, "SP-007", "CINDER-SHELL", "Thermophilic Armored Grub", "Area 1051 · Containment Yard", 1, "Survived containment breach fire inside an abandoned storm drain housing.", false, 1.0f, 0.48f, 0.24f),
        SpecimenDef(8, "SP-008", "PINE-WISP", "Nocturnal Canopy Drifter", "Area 1051 · Perimeter Forest", 1, "Recovered beyond the outer fence line before escaping back into the mist.", false, 0.58f, 0.96f, 0.76f),

        // --- CHAPTER 2: SUBTERRANEAN FOUNDRY (Cataloged Sectors SP-009 .. SP-020) ---
        SpecimenDef(9, "SP-009", "SLAG-BEETLE", "Ferro-Crust Arthropod", "Foundry · Smelter Intake", 2, "Digests oxidized steel dust to reinforce its shell plating.", false, 0.96f, 0.58f, 0.22f),
        SpecimenDef(10, "SP-010", "STEAM-COIL", "Thermal Vent Annelid", "Foundry · Boiler Gallery", 2, "Anchors inside high-pressure pipes and senses approaching footsteps via vibration.", false, 0.94f, 0.42f, 0.28f),
        SpecimenDef(11, "SP-011", "SOLDER-SEED", "Conductive Plantoid", "Foundry · Turbine Core", 2, "Root filaments bridge damaged circuit boards with living copper.", false, 0.30f, 0.88f, 0.56f),
        SpecimenDef(12, "SP-012", "HOLLOW-BELL", "Resonance Cephalopod", "Foundry · Cooling Basin", 2, "Its translucent mantle amplifies tiny echoes into deep metallic chimes.", false, 0.38f, 0.80f, 0.98f),
        SpecimenDef(13, "SP-013", "RUST-LUNG", "Atmospheric Filter Polyp", "Foundry · Exhaust Stack", 2, "Purifies toxic particulate air, leaving frost-cold oxygen pockets behind.", false, 0.62f, 0.84f, 0.88f),
        SpecimenDef(14, "SP-014", "STATIC-EEL", "Capacitive Swimmer", "Foundry · Conduit Trench", 2, "Stores arc charges capable of shorting floodlight relays for several seconds.", false, 0.28f, 0.92f, 1.0f),
        SpecimenDef(15, "SP-015", "ASH-MANTIS", "Ambush Predator Larva", "Foundry · Freight Elevator", 2, "Motionless against dark girders until prey enters within half a meter.", false, 0.72f, 0.64f, 0.58f),
        SpecimenDef(16, "SP-016", "QUARTZ-EYE", "Crystalline Optical Node", "Foundry · Inspection Bay", 2, "A detached sensory cluster that continues tracking movement without a body.", true, 0.84f, 0.92f, 1.0f),
        SpecimenDef(17, "SP-017", "ORE-THREAD", "Sub-Mineral Mycelium", "Foundry · Deep Bore 02", 2, "Spans hairline cracks in bedrock, relaying faint bioluminescent warnings.", false, 0.94f, 0.76f, 0.32f),
        SpecimenDef(18, "SP-018", "VALVE-MIMIC", "Metamorphic Invertebrate", "Foundry · Maintenance Spine", 2, "Curls cleanly around pressure handles to avoid facility sweep patrols.", false, 0.76f, 0.52f, 0.42f),
        SpecimenDef(19, "SP-019", "KILN-HEART", "Pyro-Luminescent Core", "Foundry · Furnace Overlook", 2, "Emits steady amber warmth even after complete power shutdown.", true, 1.0f, 0.38f, 0.16f),
        SpecimenDef(20, "SP-020", "CABLE-WORM", "Insulated Symbiont", "Foundry · Relay Junction", 2, "Weaves itself invisibly inside heavy overhead power bundles.", false, 0.42f, 0.82f, 0.72f),

        // --- CHAPTER 3: SURFACE RELAY (Cataloged Sectors SP-021 .. SP-030) ---
        SpecimenDef(21, "SP-021", "FOG-RAY", "Buoyant Atmospheric Drifter", "Surface Relay · Dish Array", 3, "Glides silently on damp night thermals between radar pylons.", false, 0.62f, 0.88f, 0.98f),
        SpecimenDef(22, "SP-022", "RAIN-CLICK", "Hydro-Sensitive Amphibian", "Surface Relay · Drainage Yard", 3, "Its call blends identically with heavy rainfall on sheet metal.", false, 0.32f, 0.86f, 0.74f),
        SpecimenDef(23, "SP-023", "ANTENNA-STAG", "EMF-Sensing Hexapod", "Surface Relay · Tower Base", 3, "Antler-like filaments pivot instinctively toward active radio transmitters.", false, 0.92f, 0.78f, 0.40f),
        SpecimenDef(24, "SP-024", "LICHEN-SHROUD", "Camouflage Colony", "Surface Relay · Bunker Roof", 3, "Matches surrounding wet concrete albedo within two seconds of contact.", false, 0.48f, 0.84f, 0.58f),
        SpecimenDef(25, "SP-025", "SIGNAL-CHOIR", "Harmonic Micro-Swarm", "Surface Relay · Broadcast Room", 3, "Reconstructs lost human distress transmissions as eerie wordless chords.", true, 0.68f, 0.64f, 1.0f),
        SpecimenDef(26, "SP-026", "FROST-MITE", "Cryo-Adapted Arthropoid", "Surface Relay · North Fence", 3, "Thrives along chilled steel wire, dimming thermal imaging sensors.", false, 0.72f, 0.94f, 1.0f),
        SpecimenDef(27, "SP-027", "STORM-BULB", "Ion-Harvesting Flora", "Surface Relay · Substation C", 3, "Blooms brightly during lightning strikes to recharge dormant spores.", false, 0.96f, 0.86f, 0.38f),
        SpecimenDef(28, "SP-028", "WIRE-WREN", "Mimetic Avian Organism", "Surface Relay · Fuel Depot", 3, "Copies guard whistle patterns to lure patrol drones away from nests.", false, 0.88f, 0.62f, 0.44f),
        SpecimenDef(29, "SP-029", "BRINE-ORCHID", "Halophilic Bloom", "Surface Relay · Cistern Hall", 3, "Petals secrete a faint blue film that neutralizes tracking hound scent.", false, 0.28f, 0.74f, 0.96f),
        SpecimenDef(30, "SP-030", "HORIZON-MOTE", "Solar-Phobic Glider", "Surface Relay · Watchtower 04", 3, "Descends only under cloud cover; fears direct floodlight exposure.", false, 0.54f, 0.92f, 0.86f),

        // --- CHAPTER 4: BIO-ARCHIVE (Cataloged Sectors SP-031 .. SP-040) ---
        SpecimenDef(31, "SP-031", "GLASS-BLOOM", "Preserved Botanical Hybrid", "Bio-Archive · Specimen Vault A", 4, "Still growing slowly inside cracked formalin cylinders after fourteen years.", false, 0.34f, 0.96f, 0.74f),
        SpecimenDef(32, "SP-032", "INK-FIN", "Shadow-Fluid Swimmer", "Bio-Archive · Wet Storage", 4, "Exhales opaque dark plumes to vanish inside shallow drainage channels.", false, 0.46f, 0.58f, 0.92f),
        SpecimenDef(33, "SP-033", "BONE-CHIME", "Calcified Acoustic Stalk", "Bio-Archive · Osteo Hall", 4, "Rattles faintly whenever living tissue passes close to its pedestal.", false, 0.88f, 0.84f, 0.76f),
        SpecimenDef(34, "SP-034", "AMBER-NODE", "Suspended Neural Cluster", "Bio-Archive · Cryo Rack 09", 4, "Displays synchronized REM patterns with every other captive in the wing.", true, 0.98f, 0.72f, 0.24f),
        SpecimenDef(35, "SP-035", "SILK-VEIL", "Filamentous Weaver", "Bio-Archive · Cleanroom 02", 4, "Spins nearly invisible threads that catch falling debris without snapping.", false, 0.82f, 0.90f, 0.96f),
        SpecimenDef(36, "SP-036", "PALE-MANTA", "Cartilaginous Glider", "Bio-Archive · Atrium Tank", 4, "Follows gentle hand movements through reinforced acrylic glass.", false, 0.52f, 0.88f, 0.96f),
        SpecimenDef(37, "SP-037", "DREAM-LEECH", "Psychic Symbiote", "Bio-Archive · Isolation Cell 7", 4, "Documented causing shared hallucinations among nighttime lab technicians.", true, 0.78f, 0.48f, 1.0f),
        SpecimenDef(38, "SP-038", "SPINE-FERN", "Prehistoric Vascular Host", "Bio-Archive · Seed Library", 4, "Curls protectively around warm objects and releases soothing mist.", false, 0.36f, 0.86f, 0.54f),
        SpecimenDef(39, "SP-039", "ECHO-SHELL", "Acoustic Gastropod", "Bio-Archive · Sound Lab", 4, "Replays the last spoken words heard in its chamber at half speed.", false, 0.92f, 0.64f, 0.48f),
        SpecimenDef(40, "SP-040", "TWIN-SEED", "Linked Dual Organism", "Bio-Archive · Annex 11", 4, "Two halves separated by two hundred meters still pulse in exact lockstep.", false, 0.40f, 0.94f, 0.86f),

        // --- CHAPTER 5: CORE VAULT / SECTOR ZERO (Cataloged Sectors SP-041 .. SP-050) ---
        SpecimenDef(41, "SP-041", "ZERO-LANTERN", "Abyssal Guide Organism", "Sector Zero · Descent Shaft", 5, "Its steady teal glow pierces total darkness without triggering sensors.", false, 0.18f, 0.92f, 0.96f),
        SpecimenDef(42, "SP-042", "MIRROR-CLADE", "Refractive Hive Fragment", "Sector Zero · Optics Chamber", 5, "Splits incoming spotlight beams into harmless geometric halos.", false, 0.76f, 0.88f, 1.0f),
        SpecimenDef(43, "SP-043", "PULSE-ANEMONE", "Gravitic Sea-Analog", "Sector Zero · Pressure Lock", 5, "Sways calmly even in vacuum seals, ignoring air currents entirely.", false, 0.96f, 0.52f, 0.68f),
        SpecimenDef(44, "SP-044", "VOID-URCHIN", "Radiation-Sink Organism", "Sector Zero · Core Buffer", 5, "Absorbs ambient waste emissions and converts them into faint violet light.", false, 0.66f, 0.44f, 1.0f),
        SpecimenDef(45, "SP-045", "ELDER-THREAD", "Origin Mycelial Strand", "Sector Zero · Deep Trench", 5, "DNA fragments overlap faintly with every specimen cataloged in Area 1051.", true, 0.24f, 0.98f, 0.78f),
        SpecimenDef(46, "SP-046", "CHOIR-SEED", "Telemetric Spore Pod", "Sector Zero · Relay Vault", 5, "Activates dormant beacons across the facility when freed from containment.", false, 0.98f, 0.78f, 0.34f),
        SpecimenDef(47, "SP-047", "OBSIDIAN-MOTH", "Deep-Mantle Winged Form", "Sector Zero · Black Hall", 5, "Almost completely absorbs visible light; tracked only by cyan wing edges.", false, 0.42f, 0.74f, 0.96f),
        SpecimenDef(48, "SP-048", "HEART-GLASS", "Biotic Oscillator", "Sector Zero · Vault Pedestal", 5, "Beats once every 2.4 seconds—matching Area 1051's original emergency siren.", true, 1.0f, 0.36f, 0.44f),
        SpecimenDef(49, "SP-049", "CROWN-POLYP", "Apex Colonial Entity", "Sector Zero · Outer Sanctum", 5, "Remained dormant until Specimen 01 escaped Containment Bay 01.", false, 0.62f, 0.92f, 0.98f),
        SpecimenDef(50, "SP-050", "FIRST-SIGNAL", "Progenitor Organism", "Sector Zero · Prime Containment", 5, "The original discovery beneath Area 1051. Everything else was built around it.", true, 0.98f, 0.94f, 0.62f)
    )

    private val byId = all.associateBy { it.id }
    fun get(id: String): SpecimenDef? = byId[id]
}

object TrophyCatalog {
    val all: List<TrophyDef> = listOf(
        TrophyDef("first_contact", "First Contact", "Rescue your first specimen.", TrophyTier.BRONZE, isSecret = false, targetCount = 1),
        TrophyDef("liberator", "Liberator", "Rescue 10 specimens.", TrophyTier.SILVER, isSecret = false, targetCount = 10),
        TrophyDef("species_guardian", "Species Guardian", "Rescue 25 specimens.", TrophyTier.GOLD, isSecret = false, targetCount = 25),
        TrophyDef("great_escape", "The Great Escape", "Rescue all 50 specimens.", TrophyTier.PLATINUM, isSecret = false, targetCount = 50),
        TrophyDef("unusual_biology", "Unusual Biology", "Rescue an anomalous secret specimen.", TrophyTier.SILVER, isSecret = true, targetCount = 1),
        TrophyDef("phantom_subject", "Phantom Subject", "Complete all 8 rooms of Area 1051 undetected.", TrophyTier.GOLD, isSecret = true, targetCount = 8),
        TrophyDef("machine_whisperer", "Machine Whisperer", "Hijack a VOLT-MK3 and bypass 3 threats alive in one escape.", TrophyTier.SILVER, isSecret = true, targetCount = 1)
    )

    private val byId = all.associateBy { it.id }
    fun get(id: String): TrophyDef? = byId[id]
}

/**
 * Persistent Progression Manager for THE UNSEEN:
 * - Unique-ID Specimen Rescue Registry (50 total across facility)
 * - Ghost Performance (rooms completed without detection — never seconds invisible!)
 * - Differentiated Enemy Neutralizations (defeated / disabled / hijacked / bypassed)
 * - Milestone & Secret Trophies (7 meaningful trophies — never 50 spammy trophies)
 * - Cloud Data Store JSON export & lossless union merge
 */
class ProgressionManager(context: Context) {
    private val prefs = context.getSharedPreferences("the_unseen_progression_v1", Context.MODE_PRIVATE)

    val encounteredIds = linkedSetOf<String>()
    val rescuedIds = linkedSetOf<String>()
    val reEncounteredIds = linkedSetOf<String>()
    val unlockedTrophyIds = linkedSetOf<String>()
    val pendingTrophySyncIds = linkedSetOf<String>()

    // Persistent mastery of unique rooms completed undetected
    val ghostRoomIds = linkedSetOf<String>()
    val clearedRoomIds = linkedSetOf<String>()

    // Per-run trackers (reset on NEW GAME; checkpoint restart keeps current room clean)
    var runId: Int = 1
    var runNeutralizedKeys = linkedSetOf<String>()
    var runBypassedKeys = linkedSetOf<String>()
    var runGhostRoomIds = linkedSetOf<String>()
    var runDetectedRooms = linkedSetOf<String>()
    var runHijackedVolt = false
    var currentRoomId: String = "room_1"

    // Career statistics (persistent, union/max merged with Game Jolt Cloud Data Store)
    var totalDefeated: Int = 0
    var totalDisabled: Int = 0
    var totalHijacked: Int = 0
    var totalBypassed: Int = 0
    var totalDetections: Int = 0
    var bestGhostRunRooms: Int = 0
    var runsCompleted: Int = 0

    // Exact definition for Game Jolt "Enemies Neutralized" scoreboard:
    // Defeated (explosions/rogue zap) + Disabled (powered down/shut off) + Hijacked (possessed VOLT-MK3).
    // Bypassed stealth encounters are tracked separately so pacifist play shines independently!
    val totalNeutralized: Int get() = totalDefeated + totalDisabled + totalHijacked
    val rescuedCount: Int get() = rescuedIds.size
    val remainingCount: Int get() = (SpecimenCatalog.TOTAL_SPECIMENS - rescuedIds.size).coerceAtLeast(0)
    val encounteredCount: Int get() = encounteredIds.size
    val ghostRoomsCount: Int get() = ghostRoomIds.size

    // Transient UI banners
    val registryBannerQueue = ArrayDeque<RegistryUpdateBanner>()
    val trophyBannerQueue = ArrayDeque<TrophyUnlockBanner>()
    var activeRegistryBanner: RegistryUpdateBanner? = null
    var activeTrophyBanner: TrophyUnlockBanner? = null

    var onTrophyUnlocked: ((TrophyDef) -> Unit)? = null
    var onStatsChanged: (() -> Unit)? = null

    init {
        load()
    }

    private fun load() {
        encounteredIds.addAll(prefs.getStringSet("encountered", emptySet()) ?: emptySet())
        rescuedIds.addAll(prefs.getStringSet("rescued", emptySet()) ?: emptySet())
        reEncounteredIds.addAll(prefs.getStringSet("re_encountered", emptySet()) ?: emptySet())
        unlockedTrophyIds.addAll(prefs.getStringSet("trophies", emptySet()) ?: emptySet())
        pendingTrophySyncIds.addAll(prefs.getStringSet("trophies_pending", emptySet()) ?: emptySet())
        ghostRoomIds.addAll(prefs.getStringSet("ghost_rooms", emptySet()) ?: emptySet())
        clearedRoomIds.addAll(prefs.getStringSet("cleared_rooms", emptySet()) ?: emptySet())

        runId = prefs.getInt("run_id", 1)
        runNeutralizedKeys.addAll(prefs.getStringSet("run_neut", emptySet()) ?: emptySet())
        runBypassedKeys.addAll(prefs.getStringSet("run_byp", emptySet()) ?: emptySet())
        runGhostRoomIds.addAll(prefs.getStringSet("run_ghost", emptySet()) ?: emptySet())
        runDetectedRooms.addAll(prefs.getStringSet("run_det", emptySet()) ?: emptySet())
        runHijackedVolt = prefs.getBoolean("run_hijacked", false)

        totalDefeated = prefs.getInt("tot_defeated", 0)
        totalDisabled = prefs.getInt("tot_disabled", 0)
        totalHijacked = prefs.getInt("tot_hijacked", 0)
        totalBypassed = prefs.getInt("tot_bypassed", 0)
        totalDetections = prefs.getInt("tot_detections", 0)
        bestGhostRunRooms = prefs.getInt("best_ghost_run", 0)
        runsCompleted = prefs.getInt("runs_completed", 0)
    }

    fun save() {
        prefs.edit()
            .putStringSet("encountered", encounteredIds.toSet())
            .putStringSet("rescued", rescuedIds.toSet())
            .putStringSet("re_encountered", reEncounteredIds.toSet())
            .putStringSet("trophies", unlockedTrophyIds.toSet())
            .putStringSet("trophies_pending", pendingTrophySyncIds.toSet())
            .putStringSet("ghost_rooms", ghostRoomIds.toSet())
            .putStringSet("cleared_rooms", clearedRoomIds.toSet())
            .putInt("run_id", runId)
            .putStringSet("run_neut", runNeutralizedKeys.toSet())
            .putStringSet("run_byp", runBypassedKeys.toSet())
            .putStringSet("run_ghost", runGhostRoomIds.toSet())
            .putStringSet("run_det", runDetectedRooms.toSet())
            .putBoolean("run_hijacked", runHijackedVolt)
            .putInt("tot_defeated", totalDefeated)
            .putInt("tot_disabled", totalDisabled)
            .putInt("tot_hijacked", totalHijacked)
            .putInt("tot_bypassed", totalBypassed)
            .putInt("tot_detections", totalDetections)
            .putInt("best_ghost_run", bestGhostRunRooms)
            .putInt("runs_completed", runsCompleted)
            .apply()
    }

    fun resetAllForNewGame() {
        encounteredIds.clear()
        rescuedIds.clear()
        reEncounteredIds.clear()
        unlockedTrophyIds.clear()
        pendingTrophySyncIds.clear()
        ghostRoomIds.clear()
        clearedRoomIds.clear()

        runId = 1
        runNeutralizedKeys.clear()
        runBypassedKeys.clear()
        runGhostRoomIds.clear()
        runDetectedRooms.clear()
        runHijackedVolt = false
        currentRoomId = "room_1"

        totalDefeated = 0
        totalDisabled = 0
        totalHijacked = 0
        totalBypassed = 0
        totalDetections = 0
        bestGhostRunRooms = 0
        runsCompleted = 0

        registryBannerQueue.clear()
        trophyBannerQueue.clear()
        activeRegistryBanner = null
        activeTrophyBanner = null
        save()
    }

    fun startNewRun() {
        resetAllForNewGame()
    }

    fun updateBanners(dt: Float) {
        activeRegistryBanner?.let {
            it.age += dt
            if (it.age >= it.maxAge) activeRegistryBanner = null
        }
        if (activeRegistryBanner == null && registryBannerQueue.isNotEmpty()) {
            activeRegistryBanner = registryBannerQueue.removeFirst()
        }

        activeTrophyBanner?.let {
            it.age += dt
            if (it.age >= it.maxAge) activeTrophyBanner = null
        }
        if (activeTrophyBanner == null && trophyBannerQueue.isNotEmpty()) {
            activeTrophyBanner = trophyBannerQueue.removeFirst()
        }
    }

    fun markEncountered(specimenId: String): Boolean {
        val def = SpecimenCatalog.get(specimenId) ?: return false
        if (!encounteredIds.add(def.id)) return false
        save()
        return true
    }

    /** Strictly unique-by-specimen-ID rescue recording. Returns true only on FIRST rescue. */
    fun rescueSpecimen(specimenId: String): Boolean {
        val def = SpecimenCatalog.get(specimenId) ?: return false
        encounteredIds.add(def.id)
        val firstTime = rescuedIds.add(def.id)
        if (!firstTime) return false

        registryBannerQueue.addLast(
            RegistryUpdateBanner(
                specimen = def,
                rescuedCount = rescuedIds.size,
                totalCount = SpecimenCatalog.TOTAL_SPECIMENS,
                isReEncounter = false
            )
        )
        evaluateSpecimenMilestones(def)
        save()
        onStatsChanged?.invoke()
        return true
    }

    fun markReEncountered(specimenId: String): Boolean {
        val def = SpecimenCatalog.get(specimenId) ?: return false
        if (def.id !in rescuedIds) return false
        if (!reEncounteredIds.add(def.id)) return false
        registryBannerQueue.addLast(
            RegistryUpdateBanner(
                specimen = def,
                rescuedCount = rescuedIds.size,
                totalCount = SpecimenCatalog.TOTAL_SPECIMENS,
                isReEncounter = true
            )
        )
        save()
        return true
    }

    fun recordNeutralization(entityId: String, kind: NeutralizationKind): Boolean {
        if (kind == NeutralizationKind.BYPASSED) {
            val key = "r${runId}_byp_$entityId"
            if (!runBypassedKeys.add(key)) return false
            totalBypassed += 1
            save()
            return true
        }
        // Per-run deduplication by entity ID (so toggling a light/camera/robot never inflates score!)
        val key = "r${runId}_${entityId}"
        if (!runNeutralizedKeys.add(key)) return false
        when (kind) {
            NeutralizationKind.DEFEATED -> totalDefeated += 1
            NeutralizationKind.DISABLED -> totalDisabled += 1
            NeutralizationKind.HIJACKED -> {
                totalHijacked += 1
                runHijackedVolt = true
            }
            NeutralizationKind.BYPASSED -> {}
        }
        save()
        onStatsChanged?.invoke()
        return true
    }

    fun recordDetection(roomId: String) {
        totalDetections += 1
        runDetectedRooms.add(roomId)
        save()
    }

    /** Called when leaving a room or finishing the final room. Returns true if cleared undetected! */
    fun completeRoom(roomId: String): Boolean {
        clearedRoomIds.add(roomId)
        val undetected = roomId !in runDetectedRooms
        if (undetected) {
            val addedRun = runGhostRoomIds.add(roomId)
            val addedCareer = ghostRoomIds.add(roomId)
            bestGhostRunRooms = max(bestGhostRunRooms, runGhostRoomIds.size)
            if (addedRun || addedCareer) {
                if (runGhostRoomIds.size >= 8) {
                    unlockTrophy("phantom_subject")
                }
                save()
                onStatsChanged?.invoke()
                return true
            }
        }
        save()
        return false
    }

    fun recordChapterComplete(totalRooms: Int = 8) {
        runsCompleted += 1
        completeRoom("room_$totalRooms")
        if (runGhostRoomIds.size >= totalRooms) {
            unlockTrophy("phantom_subject")
        }
        if (runHijackedVolt && runBypassedKeys.size >= 3) {
            unlockTrophy("machine_whisperer")
        }
        save()
        onStatsChanged?.invoke()
    }

    private fun evaluateSpecimenMilestones(justRescued: SpecimenDef) {
        val count = rescuedIds.size
        if (count >= 1) unlockTrophy("first_contact")
        if (count >= 10) unlockTrophy("liberator")
        if (count >= 25) unlockTrophy("species_guardian")
        if (count >= 50) unlockTrophy("great_escape")
        if (justRescued.isSecret) unlockTrophy("unusual_biology")
    }

    fun unlockTrophy(trophyId: String): Boolean {
        val def = TrophyCatalog.get(trophyId) ?: return false
        if (!unlockedTrophyIds.add(def.id)) return false
        pendingTrophySyncIds.add(def.id)
        trophyBannerQueue.addLast(TrophyUnlockBanner(def))
        save()
        onTrophyUnlocked?.invoke(def)
        return true
    }

    fun markTrophySynced(trophyId: String) {
        if (pendingTrophySyncIds.remove(trophyId)) {
            save()
        }
    }

    fun toCloudJson(): String {
        val obj = JSONObject()
        obj.put("schema", 1)
        obj.put("encountered", JSONArray(encounteredIds.toList()))
        obj.put("rescued", JSONArray(rescuedIds.toList()))
        obj.put("reEncountered", JSONArray(reEncounteredIds.toList()))
        obj.put("trophies", JSONArray(unlockedTrophyIds.toList()))
        obj.put("ghostRooms", JSONArray(ghostRoomIds.toList()))
        obj.put("clearedRooms", JSONArray(clearedRoomIds.toList()))
        obj.put("totalDefeated", totalDefeated)
        obj.put("totalDisabled", totalDisabled)
        obj.put("totalHijacked", totalHijacked)
        obj.put("totalBypassed", totalBypassed)
        obj.put("totalDetections", totalDetections)
        obj.put("bestGhostRunRooms", bestGhostRunRooms)
        obj.put("runsCompleted", runsCompleted)
        return obj.toString()
    }

    fun mergeFromCloudJson(jsonStr: String): Boolean {
        return try {
            val obj = JSONObject(jsonStr)
            fun addAll(key: String, target: MutableSet<String>) {
                val arr = obj.optJSONArray(key) ?: return
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "")
                    if (v.isNotEmpty()) target.add(v)
                }
            }
            addAll("encountered", encounteredIds)
            addAll("rescued", rescuedIds)
            addAll("reEncountered", reEncounteredIds)
            addAll("trophies", unlockedTrophyIds)
            addAll("ghostRooms", ghostRoomIds)
            addAll("clearedRooms", clearedRoomIds)

            totalDefeated = max(totalDefeated, obj.optInt("totalDefeated", 0))
            totalDisabled = max(totalDisabled, obj.optInt("totalDisabled", 0))
            totalHijacked = max(totalHijacked, obj.optInt("totalHijacked", 0))
            totalBypassed = max(totalBypassed, obj.optInt("totalBypassed", 0))
            totalDetections = max(totalDetections, obj.optInt("totalDetections", 0))
            bestGhostRunRooms = max(bestGhostRunRooms, obj.optInt("bestGhostRunRooms", 0))
            runsCompleted = max(runsCompleted, obj.optInt("runsCompleted", 0))

            // Ensure milestone trophies remain consistent after cloud rescue merge
            if (rescuedIds.size >= 1) unlockedTrophyIds.add("first_contact")
            if (rescuedIds.size >= 10) unlockedTrophyIds.add("liberator")
            if (rescuedIds.size >= 25) unlockedTrophyIds.add("species_guardian")
            if (rescuedIds.size >= 50) unlockedTrophyIds.add("great_escape")

            save()
            true
        } catch (_: Exception) {
            false
        }
    }
}

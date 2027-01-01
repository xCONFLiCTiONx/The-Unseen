package com.burrowbound.theunseen.game

import com.burrowbound.theunseen.engine.Rect2D
import com.burrowbound.theunseen.gl.SpriteSheetMeta

/**
 * CHAPTER 1 — AREA 1051: CONTAINMENT BREACH ("THE UNSEEN")
 * Seamless 7-zone atmospheric stealth & pursuit escape inspired by INSIDE & LIMBO:
 * 1. Shattered Containment Chamber (0..1150)
 * 2. Dark Laboratory, First Soldier & Search Drone (1150..2450)
 * 3. Security Wing: Blackout Puzzle & Heavy Enforcer (2450..3850)
 * 4. Dry Sub-Level Pipe Conduit & Bio-Growth (3850..5050)
 * 5. K9 Holding Airlock & Breach Warning (5050..6350)
 * 6. THE TRICKY K9 CHASE GAUNTLET — Stormy Close-Call Escape! (6350..9580)
 * 7. Deep Misty Perimeter Forest & Final Searchlight Run (9580..12400)
 */
class Chapter1Containment(
    private val soldierMeta: SpriteSheetMeta,
    private val dogMeta: SpriteSheetMeta,
    private val droneMeta: SpriteSheetMeta,
    private val heavyMeta: SpriteSheetMeta,
    private val voltMeta: SpriteSheetMeta
) {
    val worldWidth = 12400f
    val floorY = 540f
    val ceilingY = 96f
    val exteriorStartX = 6350f
    val exitX = 12120f

    val staticSolids = mutableListOf<Rect2D>()
    val lights = mutableListOf<LightSource>()
    val switches = mutableListOf<ElectricalSwitch>()
    val doors = mutableListOf<SecurityDoor>()
    val crates = mutableListOf<PushableCrate>()
    val ladders = mutableListOf<ClimbableLadder>()
    val hidingZones = mutableListOf<HidingZone>()
    val checkpoints = mutableListOf<Checkpoint>()
    val soldiers = mutableListOf<SoldierAI>()
    val voltRobots = mutableListOf<VoltRobotAI>()
    val dogs = mutableListOf<K9DogAI>()
    val drones = mutableListOf<SearchDroneAI>()
    val heavies = mutableListOf<HeavyEnforcerAI>()
    val cameras = mutableListOf<SecurityCameraAI>()
    val lasers = mutableListOf<LaserBeam>()
    val devices = mutableListOf<ControllableDevice>()
    val outlets = mutableListOf<ElectricalOutlet>()
    val props = mutableListOf<PropVisual>()
    val stencils = mutableListOf<WallStencil>()

    val startX = 200f
    val startY = floorY

    init {
        rebuild()
    }

    fun rebuild() {
        staticSolids.clear(); lights.clear(); switches.clear(); doors.clear()
        crates.clear(); ladders.clear(); hidingZones.clear()
        checkpoints.clear(); soldiers.clear(); voltRobots.clear(); dogs.clear(); drones.clear(); heavies.clear()
        cameras.clear(); lasers.clear(); devices.clear(); outlets.clear(); props.clear(); stencils.clear()

        // Continuous solid main floor (dry throughout — zero swimming!)
        staticSolids += Rect2D(-120f, floorY, worldWidth + 120f, 200f, blocksLight = true)

        // Ceiling (ends cleanly at exteriorStartX -> opens to stormy sky!) & world bounds
        staticSolids += Rect2D(-120f, -60f, exteriorStartX + 120f, ceilingY + 60f, blocksLight = true)
        staticSolids += Rect2D(-120f, -60f, 120f, 900f, blocksLight = true)
        staticSolids += Rect2D(worldWidth, -60f, 120f, 900f, blocksLight = true)

        // =====================================================================
        // ZONE 1: SHATTERED CONTAINMENT CHAMBER (0 .. 1150)
        // Stationary guards ONLY here + first Volt Robot + Devices + Outlets + Locked Exit!
        // =====================================================================
        stencils += WallStencil("AREA 1051", "CONTAINMENT BAY 01", 120f, 178f)
        stencils += WallStencil("CAUTION", "BIO-SPECIMEN BREACH", 650f, 210f, isWarning = true)
        stencils += WallStencil("LOCKED", "LINK RELAY TO OPEN", 1015f, 286f, isWarning = true)

        props += PropVisual("wall_lab_window", 420f, ceilingY + 10f, 320f, 300f, layer = -1)
        props += PropVisual("containment_pod_broken", 145f, floorY - 242f, 182f, 242f, layer = 0)
        props += PropVisual("containment_pod_intact", 340f, floorY - 242f, 182f, 242f, layer = 0)
        props += PropVisual("hazmat_rack", 565f, floorY - 190f, 152f, 190f, layer = 0)
        hidingZones += HidingZone("hide_z1_hazmat", Rect2D(568f, floorY - 64f, 92f, 64f, blocksLight = false))
        props += PropVisual("ceiling_fixture", 190f, ceilingY, 140f, 52f, layer = 0)
        props += PropVisual("fg_girder", 780f, ceilingY - 20f, 110f, 620f, layer = 1)

        // Electrical Outlets in Zone 1 (warp past guards/laser OR past locked exit door!)
        outlets += ElectricalOutlet("outlet_z1_a", "OUTLET 1A", "Z1", 542f, floorY - 76f, floorY)
        outlets += ElectricalOutlet("outlet_z1_b", "OUTLET 1B", "Z1", 1056f, floorY - 76f, floorY)
        outlets += ElectricalOutlet("outlet_z1_c", "OUTLET 1C", "Z1", 1152f, floorY - 76f, floorY)

        // Controllable relay beacon in Zone 1 (LURE enemies, OVERHEAT/EXPLODE, or SHUT DOWN laser/light!)
        devices += ControllableDevice(
            id = "dev_z1_beacon", label = "RELAY 01", kind = DeviceKind.RELAY_BEACON,
            x = 758f, y = floorY - 118f,
            targetLightIds = listOf("l_em1"),
            targetLaserIds = listOf("las_1a"),
            mountedProp = true
        )

        // Stationary Guards (ONLY in the beginning room!)
        soldiers += SoldierAI("soldier_z1_1", 695f, 695f, 695f, floorY, 1f, soldierMeta, isStationary = true)
        soldiers += SoldierAI("soldier_z1_2", 930f, 930f, 930f, floorY, -1f, soldierMeta, isStationary = true)

        // First patrolling Volt Robot (electrocutes & possessable right in Zone 1!)
        voltRobots += VoltRobotAI("volt_z1_1", 730f, 888f, 825f, floorY, -1f, voltMeta)

        // Fair cycling Laser Gate 1 (can also be shut down via RELAY 01!)
        lasers += LaserBeam("las_1a", 968f, ceilingY + 6f, 968f, floorY, cyclePeriodSec = 4.2f, onDurationSec = 1.6f, phaseOffsetSec = 0.0f)

        // Jammed half-open blast bulkhead (crouch/crawl under! gap = 52px)
        staticSolids += Rect2D(1004f, ceilingY, 34f, floorY - ceilingY - 52f, blocksLight = true)

        // Locked Zone 1 Exit Bulkhead Door (must unlock via LOCK 01 or warp via Outlet 1A/1B -> 1C!)
        doors += SecurityDoor("door_z1_exit", 1100f, floorY - 156f, 34f, 156f, isOpen = false, openProgress = 0f, locked = true)
        staticSolids += Rect2D(1094f, ceilingY, 46f, floorY - 156f - ceilingY, blocksLight = true)
        devices += ControllableDevice(
            id = "dev_z1_door_lock", label = "LOCK 01", kind = DeviceKind.DOOR_LOCK,
            x = 1072f, y = floorY - 122f,
            targetDoorIds = listOf("door_z1_exit"),
            mountedProp = true
        )

        lights += LightSource("l_c1", 255f, ceilingY + 42f, (Math.PI * 0.5).toFloat(), 0.72f, 480f, 1.04f, LightType.CEILING_CONE, flickerPhase = 0.5f, flickerRate = 9.0f, r = 0.78f, g = 0.92f, b = 0.98f, canDetectPlayer = false, swayAmp = 0.055f, swaySpeed = 1.05f)
        lights += LightSource("l_pod_intact", 430f, floorY - 190f, (Math.PI * 0.5).toFloat(), 1.25f, 290f, 0.80f, LightType.EMERGENCY_PULSE, flickerPhase = 0.3f, r = 0.22f, g = 0.88f, b = 0.82f, canDetectPlayer = false)
        lights += LightSource("l_em1", 760f, ceilingY + 20f, (Math.PI * 0.5).toFloat(), 0.90f, 390f, 0.72f, LightType.EMERGENCY_PULSE, flickerPhase = 1.2f, r = 0.96f, g = 0.42f, b = 0.26f, canDetectPlayer = false)
        lights += LightSource("l_sp1", 1020f, floorY - 54f, (Math.PI * 0.5).toFloat(), 1.35f, 220f, 1.0f, LightType.SPARK_BURST, flickerPhase = 2.1f, r = 1.0f, g = 0.76f, b = 0.38f, canDetectPlayer = false)

        // =====================================================================
        // ZONE 2: DARK LABORATORY, FIRST SOLDIER & SEARCH DRONE (1150 .. 2450)
        // =====================================================================
        stencils += WallStencil("SECTOR 02", "RESEARCH WING", 1180f, 178f)
        props += PropVisual("wall_pipes", 1200f, ceilingY, 400f, 380f, layer = -1)
        props += PropVisual("lab_console", 1180f, floorY - 130f, 224f, 130f, layer = 0)
        hidingZones += HidingZone("hide_desk_1", Rect2D(1195f, floorY - 54f, 194f, 54f, blocksLight = false))

        crates += PushableCrate("crate_lab_1", 1420f, floorY - 56f)
        staticSolids += Rect2D(1490f, floorY - 95f, 170f, 16f, blocksLight = true, isOneWay = true)
        props += PropVisual("floor_grating", 1490f, floorY - 95f, 170f, 24f, layer = 0)

        staticSolids += Rect2D(1710f, floorY - 165f, 440f, 16f, blocksLight = true, isOneWay = true)
        props += PropVisual("floor_grating", 1710f, floorY - 165f, 440f, 24f, layer = 0)
        ladders += ClimbableLadder(2125f, floorY - 165f, floorY)

        props += PropVisual("machinery_turbine", 1560f, floorY - 190f, 300f, 190f, layer = 0)
        hidingZones += HidingZone("hide_mach_1", Rect2D(1585f, floorY - 68f, 250f, 68f, blocksLight = false))

        cameras += SecurityCameraAI("cam_lab_1", 1890f, ceilingY + 34f, 1.15f, 2.25f, phaseOffset = 0.6f, sweepSpeed = 0.68f)

        props += PropVisual("machinery_turbine", 1980f, floorY - 190f, 300f, 190f, layer = 0)
        hidingZones += HidingZone("hide_mach_2", Rect2D(2005f, floorY - 68f, 250f, 68f, blocksLight = false))

        props += PropVisual("ceiling_fixture", 1460f, ceilingY, 140f, 52f, layer = 0)
        props += PropVisual("ceiling_fixture", 2060f, ceilingY, 140f, 52f, layer = 0)
        props += PropVisual("fg_girder", 1880f, ceilingY - 20f, 110f, 620f, layer = 1)

        lights += LightSource("l_lab1", 1530f, ceilingY + 42f, (Math.PI * 0.5).toFloat(), 0.58f, 460f, 0.88f, LightType.CEILING_CONE, flickerPhase = 2.0f, flickerRate = 4.0f, r = 0.78f, g = 0.90f, b = 0.96f, swayAmp = 0.05f, swaySpeed = 0.92f)
        lights += LightSource("l_lab2", 2130f, ceilingY + 42f, (Math.PI * 0.5).toFloat(), 0.56f, 440f, 0.68f, LightType.CEILING_CONE, r = 0.95f, g = 0.72f, b = 0.44f, canDetectPlayer = false)

        voltRobots += VoltRobotAI("volt_z2_1", 1320f, 1800f, 1600f, floorY, -1f, voltMeta)
        voltRobots += VoltRobotAI("volt_z2_2", 1860f, 2240f, 2060f, floorY, -1f, voltMeta)
        // First aerial Watcher Search Drone sweeping above the lab floor!
        drones += SearchDroneAI("drone_lab_1", 1500f, 2120f, 1740f, 225f, 1f, droneMeta, phaseOffset = 0.4f)

        outlets += ElectricalOutlet("outlet_z2_a", "OUTLET 2A", "Z2", 1455f, floorY - 76f, floorY)
        outlets += ElectricalOutlet("outlet_z2_b", "OUTLET 2B", "Z2", 2265f, floorY - 76f, floorY)
        devices += ControllableDevice(
            id = "dev_z2_relay", label = "RELAY 02", kind = DeviceKind.RELAY_BEACON,
            x = 1835f, y = floorY - 122f,
            targetLightIds = listOf("l_lab1"),
            mountedProp = true
        )

        props += PropVisual("vent_duct", 2290f, floorY - 54f, 140f, 54f, layer = 0)
        staticSolids += Rect2D(2290f, ceilingY, 140f, floorY - ceilingY - 52f, blocksLight = true)
        doors += SecurityDoor("door_z2_exit", 2490f, floorY - 156f, 34f, 156f, isOpen = false, openProgress = 0f, locked = true)
        staticSolids += Rect2D(2484f, ceilingY, 46f, floorY - 156f - ceilingY, blocksLight = true)
        devices += ControllableDevice(
            id = "dev_z2_door_lock", label = "LOCK 02", kind = DeviceKind.DOOR_LOCK,
            x = 2458f, y = floorY - 126f,
            targetDoorIds = listOf("door_z2_exit"),
            mountedProp = true
        )
        checkpoints += Checkpoint("cp_1", 2545f, floorY)

        // =====================================================================
        // ZONE 3: SECURITY WING — BLACKOUT PUZZLE & HEAVY ENFORCER (2450 .. 3850)
        // =====================================================================
        stencils += WallStencil("SECTOR 03", "SECURITY & POWER", 2520f, 178f)
        props += PropVisual("wall_lab_window", 2720f, ceilingY + 10f, 320f, 300f, layer = -1)
        staticSolids += Rect2D(2580f, floorY - 165f, 540f, 18f, blocksLight = true, isOneWay = true)
        props += PropVisual("floor_grating", 2580f, floorY - 165f, 540f, 26f, layer = 0)
        ladders += ClimbableLadder(2640f, floorY - 165f, floorY)

        props += PropVisual("electrical_breaker", 2990f, floorY - 245f, 68f, 80f, layer = 0)
        switches += ElectricalSwitch(
            id = "sw_blackout",
            x = 3024f, y = floorY - 165f,
            targetLightIds = listOf("l_sec_flood"),
            targetCameraIds = listOf("cam_sec_1"),
            targetLaserIds = listOf("las_sec_1", "las_sec_2"),
            targetDoorId = "door_sec_1"
        )
        devices += ControllableDevice(
            id = "dev_z3_breaker", label = "BREAKER 03", kind = DeviceKind.BREAKER,
            x = 3024f, y = floorY - 208f,
            targetLightIds = listOf("l_sec_flood"),
            targetCameraIds = listOf("cam_sec_1"),
            targetLaserIds = listOf("las_sec_1", "las_sec_2"),
            targetDoorIds = listOf("door_sec_1"),
            switchId = "sw_blackout",
            mountedProp = false
        )
        outlets += ElectricalOutlet("outlet_z3_a", "OUTLET 3A", "Z3", 2685f, floorY - 76f, floorY)
        outlets += ElectricalOutlet("outlet_z3_b", "OUTLET 3B", "Z3", 3685f, floorY - 76f, floorY)

        crates += PushableCrate("crate_1", 2750f, floorY - 56f)
        cameras += SecurityCameraAI("cam_sec_1", 3192f, ceilingY + 34f, 1.05f, 2.25f, phaseOffset = 1.4f, sweepSpeed = 0.78f)
        lasers += LaserBeam("las_sec_1", 3110f, ceilingY + 6f, 3110f, floorY, cyclePeriodSec = 4.4f, onDurationSec = 1.7f, phaseOffsetSec = 0.0f)
        lasers += LaserBeam("las_sec_2", 3270f, ceilingY + 6f, 3270f, floorY, cyclePeriodSec = 4.4f, onDurationSec = 1.7f, phaseOffsetSec = 0.6f)

        props += PropVisual("ceiling_fixture", 3300f, ceilingY, 140f, 52f, layer = 0)
        lights += LightSource("l_sec_flood", 3370f, ceilingY + 42f, (Math.PI * 0.5).toFloat(), 0.74f, 490f, 1.05f, LightType.CEILING_CONE, r = 0.86f, g = 0.92f, b = 0.98f)

        props += PropVisual("machinery_turbine", 3360f, floorY - 190f, 300f, 190f, layer = 0)
        hidingZones += HidingZone("hide_mach_3", Rect2D(3385f, floorY - 68f, 250f, 68f, blocksLight = false))

        staticSolids += Rect2D(3320f, floorY - 155f, 340f, 16f, blocksLight = true, isOneWay = true)
        props += PropVisual("floor_grating", 3320f, floorY - 155f, 340f, 24f, layer = 0)
        ladders += ClimbableLadder(3345f, floorY - 155f, floorY)

        voltRobots += VoltRobotAI("volt_z3_1", 2860f, 3400f, 3160f, floorY, -1f, voltMeta)
        // First towering Heavy Containment Enforcer guarding the Sector 3 exit!
        heavies += HeavyEnforcerAI("heavy_sec_1", 3420f, 3760f, 3620f, floorY, -1f, heavyMeta)

        doors += SecurityDoor("door_sec_1", 3792f, floorY - 156f, 34f, 156f, isOpen = false, openProgress = 0f, locked = true)
        staticSolids += Rect2D(3786f, ceilingY, 46f, floorY - 156f - ceilingY, blocksLight = true)
        checkpoints += Checkpoint("cp_2", 3860f, floorY)

        // =====================================================================
        // ZONE 4: DRY SUB-LEVEL PIPE CONDUIT & BIO-GROWTH (3850 .. 5050)
        // =====================================================================
        stencils += WallStencil("SUB-LEVEL 04", "COOLANT CONDUIT", 3940f, 198f)
        props += PropVisual("wall_pipes", 4120f, ceilingY, 420f, 420f, layer = -1)
        // Elevated steel catwalk (raised above turbine so zero clipping; soldier_3 patrols above!)
        staticSolids += Rect2D(4140f, floorY - 196f, 560f, 18f, blocksLight = true, isOneWay = true)
        props += PropVisual("floor_grating", 4140f, floorY - 196f, 560f, 24f, layer = 0)
        ladders += ClimbableLadder(4165f, floorY - 196f, floorY)
        ladders += ClimbableLadder(4675f, floorY - 196f, floorY)
        props += PropVisual("machinery_turbine", 4270f, floorY - 190f, 300f, 190f, layer = 0)
        hidingZones += HidingZone("hide_conduit_1", Rect2D(4295f, floorY - 68f, 250f, 68f, blocksLight = false))
        crates += PushableCrate("crate_conduit_1", 4045f, floorY - 56f)

        voltRobots += VoltRobotAI("volt_z4_1", 4180f, 4660f, 4520f, floorY - 196f, -1f, voltMeta)
        voltRobots += VoltRobotAI("volt_z4_2", 4120f, 4760f, 4340f, floorY, 1f, voltMeta)
        lights += LightSource("l_conduit_1", 4420f, ceilingY + 30f, (Math.PI * 0.5).toFloat(), 0.65f, 540f, 0.85f, LightType.CEILING_CONE, flickerPhase = 0.9f, flickerRate = 5.0f, r = 0.64f, g = 0.90f, b = 0.96f, swayAmp = 0.075f, swaySpeed = 0.82f)

        outlets += ElectricalOutlet("outlet_z4_a", "OUTLET 4A", "Z4", 4085f, floorY - 76f, floorY)
        outlets += ElectricalOutlet("outlet_z4_b", "OUTLET 4B", "Z4", 4955f, floorY - 76f, floorY)
        devices += ControllableDevice(
            id = "dev_z4_relay", label = "RELAY 04", kind = DeviceKind.RELAY_BEACON,
            x = 4420f, y = floorY - 262f,
            targetLightIds = listOf("l_conduit_1"),
            mountedProp = true
        )
        doors += SecurityDoor("door_z4_exit", 4835f, floorY - 156f, 34f, 156f, isOpen = false, openProgress = 0f, locked = true)
        staticSolids += Rect2D(4829f, ceilingY, 46f, floorY - 156f - ceilingY, blocksLight = true)
        devices += ControllableDevice(
            id = "dev_z4_door_lock", label = "LOCK 04", kind = DeviceKind.DOOR_LOCK,
            x = 4798f, y = floorY - 126f,
            targetDoorIds = listOf("door_z4_exit"),
            mountedProp = true
        )

        props += PropVisual("bio_growth", 4885f, floorY - 220f, 224f, 220f, layer = 0)
        props += PropVisual("containment_pod_broken", 5020f, floorY - 242f, 182f, 242f, layer = 0)
        lights += LightSource("l_bio", 4990f, floorY - 120f, (Math.PI * 0.5).toFloat(), 1.35f, 260f, 0.55f, LightType.EMERGENCY_PULSE, r = 0.24f, g = 0.90f, b = 0.72f, canDetectPlayer = false)
        checkpoints += Checkpoint("cp_3", 5140f, floorY)

        // =====================================================================
        // ZONE 5: K9 HOLDING AIRLOCK & BREACH WARNING (5050 .. 6350)
        // =====================================================================
        stencils += WallStencil("K9-HOLDING", "DANGER: ATTACK HOUNDS", 5220f, 190f, isWarning = true)
        stencils += WallStencil("EXIT ->", "PERIMETER SURFACE", 6020f, 200f)

        props += PropVisual("fg_girder", 5420f, ceilingY - 20f, 110f, 620f, layer = 1)
        lasers += LaserBeam("las_exit_1", 5180f, ceilingY + 6f, 5180f, floorY, cyclePeriodSec = 4.0f, onDurationSec = 1.6f, phaseOffsetSec = 0.0f)

        // Teaser K9 dog barking furiously behind steel kennel bars as you sneak past!
        dogs += K9DogAI(
            id = "dog_teaser",
            patrolMinX = 5240f, patrolMaxX = 5400f,
            x = 5320f, y = floorY, groundY = floorY,
            initialFacing = 1f, sheetMeta = dogMeta,
            initialState = DogState.KENNEL_WAIT,
            triggerReleaseX = 999999f, // stays trapped behind bars as foreshadowing!
            kennelId = "ken_teaser"
        )
        props += PropVisual("kennel_cage", 5230f, floorY - 138f, 220f, 138f, layer = 2)
        lights += LightSource("l_ken_teaser", 5340f, floorY - 165f, (Math.PI * 0.5).toFloat(), 0.92f, 220f, 0.72f, LightType.EMERGENCY_PULSE, flickerPhase = 0.6f, r = 0.98f, g = 0.64f, b = 0.34f, canDetectPlayer = false)

        props += PropVisual("machinery_turbine", 5480f, floorY - 190f, 300f, 190f, layer = 0)
        hidingZones += HidingZone("hide_mach_4", Rect2D(5505f, floorY - 68f, 250f, 68f, blocksLight = false))

        cameras += SecurityCameraAI("cam_exit_1", 5990f, ceilingY + 34f, 1.15f, 2.35f, phaseOffset = 2.1f, sweepSpeed = 0.85f)
        drones += SearchDroneAI("drone_airlock", 5520f, 6080f, 5780f, 208f, -1f, droneMeta, phaseOffset = 1.6f)

        staticSolids += Rect2D(5540f, floorY - 170f, 460f, 18f, blocksLight = true, isOneWay = true)
        props += PropVisual("floor_grating", 5540f, floorY - 170f, 460f, 26f, layer = 0)
        ladders += ClimbableLadder(5565f, floorY - 170f, floorY)

        voltRobots += VoltRobotAI("volt_z5_1", 5440f, 6040f, 5880f, floorY, -1f, voltMeta)
        heavies += HeavyEnforcerAI("heavy_airlock", 5600f, 5940f, 5740f, floorY - 170f, 1f, heavyMeta)

        outlets += ElectricalOutlet("outlet_z5_a", "OUTLET 5A", "Z5", 5455f, floorY - 76f, floorY)
        outlets += ElectricalOutlet("outlet_z5_b", "OUTLET 5B", "Z5", 6175f, floorY - 76f, floorY)
        devices += ControllableDevice(
            id = "dev_z5_door_lock", label = "AIRLOCK", kind = DeviceKind.DOOR_LOCK,
            x = 6222f, y = floorY - 126f,
            targetDoorIds = listOf("door_z5_exit"),
            targetLaserIds = listOf("las_exit_1"),
            mountedProp = true
        )
        doors += SecurityDoor("door_z5_exit", 6260f, floorY - 156f, 34f, 156f, isOpen = false, openProgress = 0f, locked = true)
        staticSolids += Rect2D(6254f, ceilingY, 46f, floorY - 156f - ceilingY, blocksLight = true)

        lights += LightSource("l_em_exit", 5760f, ceilingY + 20f, (Math.PI * 0.5).toFloat(), 0.95f, 400f, 0.78f, LightType.EMERGENCY_PULSE, flickerPhase = 0.2f, r = 0.98f, g = 0.36f, b = 0.24f)
        lights += LightSource("l_exit_moon", exteriorStartX - 60f, ceilingY + 10f, (Math.PI * 0.56).toFloat(), 0.62f, 580f, 1.25f, LightType.CEILING_CONE, r = 0.74f, g = 0.88f, b = 0.98f, canDetectPlayer = false)

        // =====================================================================
        // ZONE 6: LONG-DISTANCE K9 CHASE! (6350 .. 9580)
        // Two clean, obstacle-free storm runs: keep moving & you ALWAYS make it;
        // stop or hesitate and the hounds coming from far behind catch you!
        // =====================================================================
        checkpoints += Checkpoint("cp_chase_start", 6480f, floorY)
        stencils += WallStencil("K9 YARD", "KEEP MOVING — DO NOT STOP", 6560f, 240f, isWarning = true)

        // Storm moonlight shafts & perimeter floodlights across the chase yard
        lights += LightSource("l_ext_c1", 6720f, -30f, (Math.PI * 0.53).toFloat(), 0.48f, 700f, 0.95f, LightType.CEILING_CONE, r = 0.68f, g = 0.86f, b = 1.0f, canDetectPlayer = false, swayAmp = 0.03f, swaySpeed = 0.45f)
        lights += LightSource("l_ext_c2", 7560f, -30f, (Math.PI * 0.49).toFloat(), 0.52f, 720f, 0.98f, LightType.CEILING_CONE, r = 0.96f, g = 0.78f, b = 0.48f, canDetectPlayer = false)
        lights += LightSource("l_ext_c3", 8480f, -30f, (Math.PI * 0.51).toFloat(), 0.52f, 720f, 0.96f, LightType.CEILING_CONE, r = 0.68f, g = 0.86f, b = 1.0f, canDetectPlayer = false)
        lights += LightSource("l_ext_c4", 9420f, -30f, (Math.PI * 0.50).toFloat(), 0.54f, 740f, 1.05f, LightType.CEILING_CONE, r = 0.98f, g = 0.44f, b = 0.28f, canDetectPlayer = false)

        // Atmospheric watchtowers & parked armored truck behind the open tarmac
        props += PropVisual("ext_watchtower", 7340f, floorY - 430f, 215f, 430f, layer = -1)
        props += PropVisual("ext_truck_cover", 8650f, floorY - 196f, 348f, 196f, layer = -1)
        props += PropVisual("ext_watchtower", 9280f, floorY - 430f, 215f, 430f, layer = -1)

        // --- CHASE 1: DISTANT HOUND PURSUIT -> SLAMMING BLAST GATE 1 (7940)! ---
        props += PropVisual("kennel_cage", 6360f, floorY - 138f, 220f, 138f, layer = 0)
        props += PropVisual("ext_barrier_cover", 7040f, floorY - 82f, 130f, 82f, layer = -1)
        dogs += K9DogAI(
            id = "hound_a",
            patrolMinX = 6360f, patrolMaxX = 7930f,
            x = 6400f, y = floorY, groundY = floorY,
            initialFacing = 1f, sheetMeta = dogMeta,
            initialState = DogState.KENNEL_WAIT,
            triggerReleaseX = 6880f, // 480px head start — charges from far off in the distance!
            chaseStopX = 7908f,
            chaseStopDoorId = "door_chase_1"
        ).apply { maxChaseSpeed = 275f; minChaseSpeed = 148f }

        // LOCKED blast gate — unlock via GATE 6A relay OR warp straight past hounds using OUTLET 6A -> 6B!
        doors += SecurityDoor(
            id = "door_chase_1",
            x = 7940f, y = floorY - 178f, w = 36f, h = 178f,
            isOpen = false, openProgress = 0f, locked = true,
            slamCloseOnPassX = 7995f, closeSpeed = 8.2f
        )
        devices += ControllableDevice(
            id = "dev_chase_gate_1", label = "GATE 6A", kind = DeviceKind.DOOR_LOCK,
            x = 7886f, y = floorY - 126f,
            targetDoorIds = listOf("door_chase_1"),
            mountedProp = true
        )
        outlets += ElectricalOutlet("outlet_z6_a", "OUTLET 6A", "Z6A", 7785f, floorY - 76f, floorY)
        outlets += ElectricalOutlet("outlet_z6_b", "OUTLET 6B", "Z6A", 8020f, floorY - 76f, floorY)
        staticSolids += Rect2D(7930f, 180f, 56f, floorY - 178f - 180f, blocksLight = true)
        props += PropVisual("bulkhead_door", 7930f, 180f, 56f, floorY - 178f - 180f, layer = 0)

        // Safe breather + Checkpoint right past Blast Gate 1!
        checkpoints += Checkpoint("cp_chase_2", 8065f, floorY)

        // --- CHASE 2: TWO-HOUND PACK FROM FAR OFF -> FLOODGATE SLAM (9540)! ---
        // Straight open sprint past the armored truck & barrels (NO duck/jump/crate required!)
        props += PropVisual("kennel_cage", 7980f, floorY - 138f, 220f, 138f, layer = 0)
        props += PropVisual("ext_barrel_cluster", 9160f, floorY - 86f, 118f, 86f, layer = -1)
        dogs += K9DogAI(
            id = "hound_b",
            patrolMinX = 7980f, patrolMaxX = 9530f,
            x = 8040f, y = floorY, groundY = floorY,
            initialFacing = 1f, sheetMeta = dogMeta,
            initialState = DogState.KENNEL_WAIT,
            triggerReleaseX = 8520f, // 480px behind you out in the rain!
            chaseStopX = 9506f,
            chaseStopDoorId = "door_chase_final"
        ).apply { maxChaseSpeed = 278f; minChaseSpeed = 148f }
        dogs += K9DogAI(
            id = "hound_c",
            patrolMinX = 7940f, patrolMaxX = 9500f,
            x = 7985f, y = floorY, groundY = floorY,
            initialFacing = 1f, sheetMeta = dogMeta,
            initialState = DogState.KENNEL_WAIT,
            triggerReleaseX = 8520f, // pack hound trailing right behind hound_b!
            chaseStopX = 9470f,
            chaseStopDoorId = "door_chase_final"
        ).apply { maxChaseSpeed = 272f; minChaseSpeed = 144f }

        doors += SecurityDoor(
            id = "door_chase_final",
            x = 9540f, y = floorY - 180f, w = 36f, h = 180f,
            isOpen = false, openProgress = 0f, locked = true,
            slamCloseOnPassX = 9600f, closeSpeed = 8.8f
        )
        devices += ControllableDevice(
            id = "dev_chase_gate_2", label = "GATE 6B", kind = DeviceKind.DOOR_LOCK,
            x = 9486f, y = floorY - 126f,
            targetDoorIds = listOf("door_chase_final"),
            mountedProp = true
        )
        outlets += ElectricalOutlet("outlet_z6_c", "OUTLET 6C", "Z6B", 9385f, floorY - 76f, floorY)
        outlets += ElectricalOutlet("outlet_z6_d", "OUTLET 6D", "Z6B", 9620f, floorY - 76f, floorY)
        staticSolids += Rect2D(9530f, 170f, 56f, floorY - 180f - 170f, blocksLight = true)
        props += PropVisual("bulkhead_door", 9530f, 170f, 56f, floorY - 180f - 170f, layer = 0)

        // =====================================================================
        // ZONE 7: DEEP MISTY PERIMETER FOREST & FREEDOM (9580 .. 12400)
        // =====================================================================
        checkpoints += Checkpoint("cp_forest", 9680f, floorY)

        lights += LightSource("l_ext_f1", 10120f, -30f, (Math.PI * 0.52).toFloat(), 0.48f, 720f, 0.92f, LightType.CEILING_CONE, r = 0.70f, g = 0.88f, b = 1.0f, canDetectPlayer = false, swayAmp = 0.03f, swaySpeed = 0.42f)
        lights += LightSource("l_ext_f2", 11260f, -30f, (Math.PI * 0.50).toFloat(), 0.58f, 780f, 1.02f, LightType.CEILING_CONE, r = 0.76f, g = 0.92f, b = 1.0f, canDetectPlayer = false)

        props += PropVisual("ext_boulder_cover", 9840f, floorY - 122f, 168f, 122f, layer = 2)
        hidingZones += HidingZone("hide_ext_rock2", Rect2D(9858f, floorY - 74f, 130f, 74f, blocksLight = false))

        props += PropVisual("ext_bush_cover", 10240f, floorY - 128f, 180f, 128f, layer = 2)
        hidingZones += HidingZone("hide_ext_bush3", Rect2D(10262f, floorY - 76f, 136f, 76f, blocksLight = false))

        props += PropVisual("ext_barrier_cover", 10680f, floorY - 96f, 165f, 96f, layer = 2)
        hidingZones += HidingZone("hide_ext_bar2", Rect2D(10696f, floorY - 68f, 132f, 68f, blocksLight = false))

        props += PropVisual("ext_barrel_cluster", 11080f, floorY - 115f, 155f, 115f, layer = 2)
        hidingZones += HidingZone("hide_ext_barrels2", Rect2D(11098f, floorY - 72f, 118f, 72f, blocksLight = false))

        props += PropVisual("ext_boulder_cover", 11520f, floorY - 124f, 172f, 124f, layer = 2)
        hidingZones += HidingZone("hide_ext_rock3", Rect2D(11540f, floorY - 74f, 132f, 74f, blocksLight = false))

        cameras += SecurityCameraAI("cam_ext_tower2", 10460f, 75f, 1.10f, 2.20f, phaseOffset = 1.8f, sweepSpeed = 0.65f)
        drones += SearchDroneAI("drone_forest", 10720f, 11580f, 11100f, 210f, 1f, droneMeta, phaseOffset = 2.1f)
        voltRobots += VoltRobotAI("volt_z7_1", 9980f, 10840f, 10580f, floorY, -1f, voltMeta)
        voltRobots += VoltRobotAI("volt_z7_2", 10920f, 11520f, 11180f, floorY, 1f, voltMeta)
        heavies += HeavyEnforcerAI("heavy_ext_final", 11220f, 11820f, 11580f, floorY, -1f, heavyMeta)

        outlets += ElectricalOutlet("outlet_z7_a", "OUTLET 7A", "Z7", 9770f, floorY - 76f, floorY)
        outlets += ElectricalOutlet("outlet_z7_b", "OUTLET 7B", "Z7", 11420f, floorY - 76f, floorY)

        doors += SecurityDoor("door_z7_exit", 11960f, floorY - 168f, 36f, 168f, isOpen = false, openProgress = 0f, locked = true)
        staticSolids += Rect2D(11954f, 120f, 48f, floorY - 168f - 120f, blocksLight = true)
        devices += ControllableDevice(
            id = "dev_z7_door_lock", label = "EXIT GATE", kind = DeviceKind.DOOR_LOCK,
            x = 11916f, y = floorY - 126f,
            targetDoorIds = listOf("door_z7_exit"),
            mountedProp = true
        )

        // Foreground framing pine trees spaced cleanly BETWEEN action beats!
        for (tx in listOf(6380f, 7205f, 8045f, 9020f, 9720f, 10820f, 11880f)) {
            props += PropVisual("ext_fg_tree", tx, -50f, 220f, 690f, layer = 1)
        }

        // Auto-register every Security Camera and Search Drone as controllable devices!
        for (c in cameras) {
            devices += ControllableDevice(
                id = "dev_${c.id}",
                label = "CAM ${c.id.takeLast(1).uppercase()}",
                kind = DeviceKind.CAMERA,
                x = c.x, y = c.y,
                targetCameraIds = listOf(c.id),
                mountedProp = false
            )
        }
        for (dr in drones) {
            devices += ControllableDevice(
                id = "dev_${dr.id}",
                label = "DRONE",
                kind = DeviceKind.DRONE,
                x = dr.x, y = dr.y,
                targetDroneIds = listOf(dr.id),
                mountedProp = false
            )
        }
    }

    fun allSolids(): List<Rect2D> {
        val list = ArrayList<Rect2D>(staticSolids.size + doors.size)
        list.addAll(staticSolids)
        for (d in doors) {
            if (d.openProgress < 0.92f) list.add(d.currentCollider())
        }
        return list
    }

    fun allLights(): List<LightSource> {
        val list = ArrayList<LightSource>(lights.size + soldiers.size + voltRobots.size + cameras.size + drones.size + heavies.size + dogs.size)
        list.addAll(lights)
        for (s in soldiers) list.add(s.flashlight)
        for (vr in voltRobots) list.add(vr.headlamp)
        for (c in cameras) list.add(c.light)
        for (dr in drones) list.add(dr.light)
        for (h in heavies) list.add(h.floodlight)
        for (dg in dogs) list.add(dg.beacon)
        return list
    }
}

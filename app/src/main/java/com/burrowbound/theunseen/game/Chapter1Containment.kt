package com.burrowbound.theunseen.game

import com.burrowbound.theunseen.engine.Rect2D
import com.burrowbound.theunseen.gl.SpriteSheetMeta

/**
 * CHAPTER 1 — AREA 1051: CONTAINMENT BREACH ("THE UNSEEN")
 * Seamless 8-room atmospheric stealth & pursuit escape inspired by INSIDE & LIMBO:
 * 1. Shattered Containment Bay 01 (0..1150) — Stealth, crouch & adaptive camouflage
 * 2. The Observation Chamber / Sector 02 (1150..2550) — First device possession!
 * 3. Research Wing / Sector 03 (2550..3850) — Volt Robots, Search Drone & Outlets
 * 4. Security Wing / Sector 04 (3850..5250) — Blackout Puzzle & Heavy Enforcer
 * 5. Dry Sub-Level Pipe Conduit / Sub-Level 05 (5250..6450) — Catwalks & Bio-Growth
 * 6. K9 Holding Airlock (6450..7750) — Teaser Hound & Breach Warning
 * 7. The Tricky K9 Chase Gauntlet (7750..10980) — Stormy Close-Call Escape!
 * 8. Deep Misty Perimeter Forest (10980..13800) — Final Searchlight Run
 */
class Chapter1Containment(
    private val soldierMeta: SpriteSheetMeta,
    private val dogMeta: SpriteSheetMeta,
    private val droneMeta: SpriteSheetMeta,
    private val heavyMeta: SpriteSheetMeta,
    private val voltMeta: SpriteSheetMeta
) {
    val obsShift = 1400f
    private fun sx(x: Float): Float = x + obsShift

    val worldWidth = 12400f + obsShift
    val floorY = 540f
    val ceilingY = 96f
    val exteriorStartX = 6350f + obsShift
    val exitX = 12120f + obsShift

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
    val speakers = mutableListOf<AlarmSpeaker>()
    val outlets = mutableListOf<ElectricalOutlet>()
    val chambers = mutableListOf<SpecimenChamber>()
    val rooms = mutableListOf<RoomDef>()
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
        cameras.clear(); lasers.clear(); devices.clear(); speakers.clear(); outlets.clear(); chambers.clear(); rooms.clear(); props.clear(); stencils.clear()

        // Define exact 8 room boundaries for Ghost Performance & room-bypass tracking
        rooms += RoomDef("room_1", 1, "Containment Bay 01", 0f, 1150f)
        rooms += RoomDef("room_2", 2, "Observation Chamber", 1150f, 2550f)
        rooms += RoomDef("room_3", 3, "Research Wing", 2550f, 3850f)
        rooms += RoomDef("room_4", 4, "Security Wing", 3850f, 5250f)
        rooms += RoomDef("room_5", 5, "Coolant Conduit 05", 5250f, 6450f)
        rooms += RoomDef("room_6", 6, "K9 Holding Airlock", 6450f, 7750f)
        rooms += RoomDef("room_7", 7, "Containment Yard Chase", 7750f, 10980f)
        rooms += RoomDef("room_8", 8, "Perimeter Forest", 10980f, worldWidth)

        // =====================================================================
        // AREA 1051 PLAYABLE SPECIMEN CHAMBERS (SP-001 .. SP-008 of 50!)
        // SP-004 (Security Catwalk) & SP-005 (Bio-Growth) are secret anomalies.
        // Rescuing SP-001 or SP-005 triggers an ally cameo in Room 8 Forest!
        // =====================================================================
        chambers += SpecimenChamber("SP-001", 431f, floorY, w = 182f, h = 242f, interactRadius = 115f)
        chambers += SpecimenChamber("SP-002", 1935f, floorY, w = 122f, h = 166f, interactRadius = 104f)
        chambers += SpecimenChamber("SP-003", sx(1910f), floorY - 165f, w = 104f, h = 142f, interactRadius = 100f)
        chambers += SpecimenChamber("SP-004", sx(2795f), floorY - 165f, w = 104f, h = 142f, interactRadius = 100f)
        chambers += SpecimenChamber("SP-005", sx(5111f), floorY, w = 116f, h = 158f, interactRadius = 104f)
        chambers += SpecimenChamber("SP-006", sx(6075f), floorY, w = 108f, h = 148f, interactRadius = 100f)
        chambers += SpecimenChamber("SP-007", sx(7260f), floorY, w = 108f, h = 148f, interactRadius = 120f, isOutdoorCasing = true)
        chambers += SpecimenChamber("SP-008", sx(10485f), floorY, w = 110f, h = 150f, interactRadius = 108f, isOutdoorCasing = true)

        // Continuous solid main floor (dry throughout — zero swimming!)
        staticSolids += Rect2D(-120f, floorY, worldWidth + 120f, 200f, blocksLight = true)

        // Ceiling (ends cleanly at exteriorStartX -> opens to stormy sky!) & world bounds
        staticSolids += Rect2D(-120f, -60f, exteriorStartX + 120f, ceilingY + 60f, blocksLight = true)
        staticSolids += Rect2D(-120f, -60f, 120f, 900f, blocksLight = true)
        staticSolids += Rect2D(worldWidth, -60f, 120f, 900f, blocksLight = true)

        // =====================================================================
        // ROOM 1: SHATTERED CONTAINMENT BAY 01 (0 .. 1150)
        // Teaches movement, crouch-hiding, laser timing & adaptive camouflage.
        // Device possession is introduced cleanly in The Observation Chamber next!
        // =====================================================================
        stencils += WallStencil("AREA 1051", "CONTAINMENT BAY 01", 120f, 178f)
        stencils += WallStencil("CAUTION", "BIO-SPECIMEN BREACH", 650f, 210f, isWarning = true)
        stencils += WallStencil("EXIT ->", "SECTOR 02 OBSERVATION", 915f, 250f)

        props += PropVisual("wall_lab_window", 420f, ceilingY + 10f, 320f, 300f, layer = -1)
        props += PropVisual("containment_pod_broken", 145f, floorY - 242f, 182f, 242f, layer = 0)
        // SP-001 interactive chamber renders dynamically at (431, floorY) replacing static pod!
        props += PropVisual("hazmat_rack", 565f, floorY - 190f, 152f, 190f, layer = 0)
        hidingZones += HidingZone("hide_z1_hazmat", Rect2D(568f, floorY - 64f, 92f, 64f, blocksLight = false))
        props += PropVisual("ceiling_fixture", 190f, ceilingY, 140f, 52f, layer = 0)
        props += PropVisual("fg_girder", 780f, ceilingY - 20f, 110f, 620f, layer = 1)

        // Stationary Guard (pure stealth & camouflage timing past the beam & cycling laser)
        soldiers += SoldierAI("soldier_z1_1", 695f, 695f, 695f, floorY, 1f, soldierMeta, isStationary = true)

        // Fair cycling Laser Gate 1
        lasers += LaserBeam("las_1a", 968f, ceilingY + 6f, 968f, floorY, cyclePeriodSec = 4.2f, onDurationSec = 1.6f, phaseOffsetSec = 0.0f)

        // Jammed half-open blast bulkhead (crouch/crawl under! gap = 52px)
        staticSolids += Rect2D(1004f, ceilingY, 34f, floorY - ceilingY - 52f, blocksLight = true)

        // Open doorway directly into The Observation Chamber (no hallway!)
        doors += SecurityDoor("door_z1_exit", 1106f, floorY - 156f, 34f, 156f, isOpen = true, openProgress = 1f, locked = false)
        staticSolids += Rect2D(1100f, ceilingY, 46f, floorY - 156f - ceilingY, blocksLight = true)

        lights += LightSource("l_c1", 255f, ceilingY + 42f, (Math.PI * 0.5).toFloat(), 0.72f, 480f, 1.04f, LightType.CEILING_CONE, flickerPhase = 0.5f, flickerRate = 9.0f, r = 0.78f, g = 0.92f, b = 0.98f, canDetectPlayer = false, swayAmp = 0.055f, swaySpeed = 1.05f)
        lights += LightSource("l_pod_intact", 430f, floorY - 190f, (Math.PI * 0.5).toFloat(), 1.25f, 290f, 0.80f, LightType.EMERGENCY_PULSE, flickerPhase = 0.3f, r = 0.22f, g = 0.88f, b = 0.82f, canDetectPlayer = false)
        lights += LightSource("l_em1", 760f, ceilingY + 20f, (Math.PI * 0.5).toFloat(), 0.90f, 390f, 0.72f, LightType.EMERGENCY_PULSE, flickerPhase = 1.2f, r = 0.96f, g = 0.42f, b = 0.26f, canDetectPlayer = false)
        lights += LightSource("l_sp1", 1020f, floorY - 54f, (Math.PI * 0.5).toFloat(), 1.35f, 220f, 1.0f, LightType.SPARK_BURST, flickerPhase = 2.1f, r = 1.0f, g = 0.76f, b = 0.38f, canDetectPlayer = false)

        // =====================================================================
        // ROOM 2: THE OBSERVATION CHAMBER — AREA 1051 · SECTOR 02 (1150 .. 2550)
        // First introduction to DEVICE POSSESSION:
        // Approach the industrial monitoring console -> choose Blackout, Overload,
        // Sound Lure (remote wall speaker), or timed multi-second Door Unlock.
        // Multiple solutions work — zero forced single sequence!
        // =====================================================================
        stencils += WallStencil("SECTOR 02", "OBSERVATION CHAMBER", 1330f, 162f)
        stencils += WallStencil("SURVEILLANCE", "ILLUMINATED ZONE", 1910f, 184f, isWarning = true)
        stencils += WallStencil("LOCKED", "SECURITY DOOR", 2295f, 214f, isWarning = true)

        // Reinforced observation glass wall with clean architectural spacing
        props += PropVisual("wall_pipes", 1152f, ceilingY, 165f, 380f, layer = -1)
        props += PropVisual("wall_lab_window", 1315f, ceilingY + 12f, 320f, 300f, layer = -1)
        props += PropVisual("wall_lab_window", 1685f, ceilingY + 12f, 320f, 300f, layer = -1)
        props += PropVisual("wall_lab_window", 2055f, ceilingY + 12f, 320f, 300f, layer = -1)

        // Remote Alarm Speaker mounted away from the exit on the left wall
        speakers += AlarmSpeaker(
            id = "spk_obs_1",
            x = 1275f,
            y = ceilingY + 94f,
            soundRadius = 1350f
        )

        // Large Industrial Monitoring Console (visual focus of device possession)
        props += PropVisual("lab_console", 1420f, floorY - 134f, 236f, 134f, layer = 0)
        hidingZones += HidingZone("hide_obs_console", Rect2D(1434f, floorY - 54f, 208f, 54f, blocksLight = false))

        // Mid-room shadow alcove for stealth timing between the console and the illuminated zone
        props += PropVisual("hazmat_rack", 1705f, floorY - 190f, 152f, 190f, layer = 0)
        hidingZones += HidingZone("hide_obs_alcove", Rect2D(1708f, floorY - 64f, 92f, 64f, blocksLight = false))

        // Ceiling fixtures & framing transition girders
        props += PropVisual("ceiling_fixture", 1468f, ceilingY, 140f, 52f, layer = 0)
        props += PropVisual("ceiling_fixture", 1935f, ceilingY, 140f, 52f, layer = 0)
        props += PropVisual("ceiling_fixture", 2145f, ceilingY, 140f, 52f, layer = 0)
        props += PropVisual("fg_girder", 1110f, ceilingY - 20f, 88f, 620f, layer = 1)
        props += PropVisual("fg_girder", 2498f, ceilingY - 20f, 88f, 620f, layer = 1)

        // Emergency backup scanner (starts OFF — activates during Security Blackout!)
        cameras += SecurityCameraAI(
            id = "cam_obs_backup",
            x = 2105f,
            y = ceilingY + 34f,
            minAngle = 1.15f,
            maxAngle = 2.08f,
            enabled = false,
            phaseOffset = 0.8f,
            sweepSpeed = 0.56f,
            canBeLinked = false,
            isBackupUnit = true
        )

        // Primary Observation Chamber Console (requires approaching & interacting!)
        devices += ControllableDevice(
            id = "dev_obs_console",
            label = "OBS CONSOLE",
            kind = DeviceKind.OBSERVATION_CONSOLE,
            x = 1538f,
            y = floorY - 68f,
            targetLightIds = listOf("l_obs_flood_1", "l_obs_flood_2"),
            backupLightIds = listOf("l_obs_backup_1", "l_obs_backup_2"),
            backupCameraIds = listOf("cam_obs_backup"),
            targetDoorIds = listOf("door_obs_exit"),
            lureSpeakerId = "spk_obs_1",
            blackoutDurationSec = 10.5f,
            unlockDurationSec = 3.2f,
            requireProximityToLink = true,
            interactRadius = 150f,
            hideInGlobalLink = true,
            mountedProp = false
        )

        // Stationary Security Guard near the sealed exit (walks away to investigate speaker/explosion!)
        soldiers += SoldierAI(
            id = "soldier_obs_1",
            patrolMinX = 1280f,
            patrolMaxX = 2320f,
            x = 2315f,
            y = floorY,
            initialFacing = -1f,
            sheetMeta = soldierMeta,
            isStationary = true,
            leavesPostForSound = true
        )

        // Sealed Electronic Security Door — directly beyond it begins Sector 03 (no hallway!)
        doors += SecurityDoor("door_obs_exit", 2478f, floorY - 156f, 34f, 156f, isOpen = false, openProgress = 0f, locked = true)
        staticSolids += Rect2D(2472f, ceilingY, 46f, floorY - 156f - ceilingY, blocksLight = true)
        checkpoints += Checkpoint("cp_obs_done", 2565f, floorY)

        // Room 2 Lighting: dim speaker accent, console glow, bright illuminated surveillance floor & standby backup pulses
        lights += LightSource("l_obs_entry", 1275f, ceilingY + 34f, (Math.PI * 0.5).toFloat(), 0.58f, 380f, 0.56f, LightType.CEILING_CONE, r = 0.62f, g = 0.84f, b = 0.96f, canDetectPlayer = false)
        lights += LightSource("l_obs_console", 1538f, ceilingY + 42f, (Math.PI * 0.5).toFloat(), 0.64f, 440f, 0.72f, LightType.CEILING_CONE, r = 0.44f, g = 0.88f, b = 0.94f, canDetectPlayer = false)
        lights += LightSource("l_obs_flood_1", 2005f, ceilingY + 42f, (Math.PI * 0.5).toFloat(), 0.60f, 490f, 1.15f, LightType.CEILING_CONE, r = 0.90f, g = 0.95f, b = 1.0f, canDetectPlayer = true)
        lights += LightSource("l_obs_flood_2", 2215f, ceilingY + 42f, (Math.PI * 0.5).toFloat(), 0.60f, 490f, 1.15f, LightType.CEILING_CONE, r = 0.90f, g = 0.95f, b = 1.0f, canDetectPlayer = true)
        lights += LightSource("l_obs_backup_1", 1665f, ceilingY + 24f, (Math.PI * 0.5).toFloat(), 1.18f, 430f, 0.88f, LightType.EMERGENCY_PULSE, enabled = false, flickerPhase = 0.2f, r = 1.0f, g = 0.30f, b = 0.16f, canDetectPlayer = false)
        lights += LightSource("l_obs_backup_2", 2145f, ceilingY + 24f, (Math.PI * 0.5).toFloat(), 1.18f, 440f, 0.92f, LightType.EMERGENCY_PULSE, enabled = false, flickerPhase = 1.8f, r = 1.0f, g = 0.26f, b = 0.14f, canDetectPlayer = false)

        // =====================================================================
        // ROOM 3: RESEARCH WING — SECTOR 03 (2550 .. 3850)
        // Introduces patrolling Volt Robots, Search Drone, Camera & Outlets!
        // =====================================================================
        stencils += WallStencil("SECTOR 03", "RESEARCH WING", sx(1180f), 178f)
        props += PropVisual("wall_pipes", sx(1200f), ceilingY, 400f, 380f, layer = -1)
        props += PropVisual("lab_console", sx(1180f), floorY - 130f, 224f, 130f, layer = 0)
        hidingZones += HidingZone("hide_desk_1", Rect2D(sx(1195f), floorY - 54f, 194f, 54f, blocksLight = false))

        crates += PushableCrate("crate_lab_1", sx(1420f), floorY - 56f)
        staticSolids += Rect2D(sx(1490f), floorY - 95f, 170f, 16f, blocksLight = true, isOneWay = true)
        props += PropVisual("floor_grating", sx(1490f), floorY - 95f, 170f, 24f, layer = 0)

        staticSolids += Rect2D(sx(1710f), floorY - 165f, 440f, 16f, blocksLight = true, isOneWay = true)
        props += PropVisual("floor_grating", sx(1710f), floorY - 165f, 440f, 24f, layer = 0)
        ladders += ClimbableLadder(sx(2125f), floorY - 165f, floorY)

        props += PropVisual("machinery_turbine", sx(1560f), floorY - 190f, 300f, 190f, layer = 0)
        hidingZones += HidingZone("hide_mach_1", Rect2D(sx(1585f), floorY - 68f, 250f, 68f, blocksLight = false))

        cameras += SecurityCameraAI("cam_lab_1", sx(1890f), ceilingY + 34f, 1.15f, 2.25f, phaseOffset = 0.6f, sweepSpeed = 0.68f)

        props += PropVisual("machinery_turbine", sx(1980f), floorY - 190f, 300f, 190f, layer = 0)
        hidingZones += HidingZone("hide_mach_2", Rect2D(sx(2005f), floorY - 68f, 250f, 68f, blocksLight = false))

        props += PropVisual("ceiling_fixture", sx(1460f), ceilingY, 140f, 52f, layer = 0)
        props += PropVisual("ceiling_fixture", sx(2060f), ceilingY, 140f, 52f, layer = 0)
        props += PropVisual("fg_girder", sx(1880f), ceilingY - 20f, 110f, 620f, layer = 1)

        lights += LightSource("l_lab1", sx(1530f), ceilingY + 42f, (Math.PI * 0.5).toFloat(), 0.58f, 460f, 0.88f, LightType.CEILING_CONE, flickerPhase = 2.0f, flickerRate = 4.0f, r = 0.78f, g = 0.90f, b = 0.96f, swayAmp = 0.05f, swaySpeed = 0.92f)
        lights += LightSource("l_lab2", sx(2130f), ceilingY + 42f, (Math.PI * 0.5).toFloat(), 0.56f, 440f, 0.68f, LightType.CEILING_CONE, r = 0.95f, g = 0.72f, b = 0.44f, canDetectPlayer = false)

        voltRobots += VoltRobotAI("volt_z2_1", sx(1320f), sx(1800f), sx(1600f), floorY, -1f, voltMeta)
        voltRobots += VoltRobotAI("volt_z2_2", sx(1860f), sx(2240f), sx(2060f), floorY, -1f, voltMeta)
        // First aerial Watcher Search Drone sweeping above the lab floor!
        drones += SearchDroneAI("drone_lab_1", sx(1500f), sx(2120f), sx(1740f), 225f, 1f, droneMeta, phaseOffset = 0.4f)

        outlets += ElectricalOutlet("outlet_z2_a", "OUTLET 3A", "Z2", sx(1635f), floorY - 76f, floorY)
        outlets += ElectricalOutlet("outlet_z2_b", "OUTLET 3B", "Z2", sx(2265f), floorY - 76f, floorY)
        devices += ControllableDevice(
            id = "dev_z2_relay", label = "RELAY 03", kind = DeviceKind.RELAY_BEACON,
            x = sx(1835f), y = floorY - 122f,
            targetLightIds = listOf("l_lab1"),
            mountedProp = true
        )

        props += PropVisual("vent_duct", sx(2290f), floorY - 54f, 140f, 54f, layer = 0)
        staticSolids += Rect2D(sx(2290f), ceilingY, 140f, floorY - ceilingY - 52f, blocksLight = true)
        doors += SecurityDoor("door_z2_exit", sx(2490f), floorY - 156f, 34f, 156f, isOpen = false, openProgress = 0f, locked = true)
        staticSolids += Rect2D(sx(2484f), ceilingY, 46f, floorY - 156f - ceilingY, blocksLight = true)
        devices += ControllableDevice(
            id = "dev_z2_door_lock", label = "LOCK 03", kind = DeviceKind.DOOR_LOCK,
            x = sx(2458f), y = floorY - 126f,
            targetDoorIds = listOf("door_z2_exit"),
            mountedProp = true
        )
        checkpoints += Checkpoint("cp_1", sx(2545f), floorY)

        // =====================================================================
        // ROOM 4: SECURITY WING — BLACKOUT PUZZLE & HEAVY ENFORCER (3850 .. 5250)
        // =====================================================================
        stencils += WallStencil("SECTOR 04", "SECURITY & POWER", sx(2520f), 178f)
        props += PropVisual("wall_lab_window", sx(2720f), ceilingY + 10f, 320f, 300f, layer = -1)
        staticSolids += Rect2D(sx(2580f), floorY - 165f, 540f, 18f, blocksLight = true, isOneWay = true)
        props += PropVisual("floor_grating", sx(2580f), floorY - 165f, 540f, 26f, layer = 0)
        ladders += ClimbableLadder(sx(2640f), floorY - 165f, floorY)

        props += PropVisual("electrical_breaker", sx(2990f), floorY - 245f, 68f, 80f, layer = 0)
        switches += ElectricalSwitch(
            id = "sw_blackout",
            x = sx(3024f), y = floorY - 165f,
            targetLightIds = listOf("l_sec_flood"),
            targetCameraIds = listOf("cam_sec_1"),
            targetLaserIds = listOf("las_sec_1", "las_sec_2"),
            targetDoorId = "door_sec_1"
        )
        devices += ControllableDevice(
            id = "dev_z3_breaker", label = "BREAKER 04", kind = DeviceKind.BREAKER,
            x = sx(3024f), y = floorY - 208f,
            targetLightIds = listOf("l_sec_flood"),
            targetCameraIds = listOf("cam_sec_1"),
            targetLaserIds = listOf("las_sec_1", "las_sec_2"),
            targetDoorIds = listOf("door_sec_1"),
            switchId = "sw_blackout",
            mountedProp = false
        )
        outlets += ElectricalOutlet("outlet_z3_a", "OUTLET 4A", "Z3", sx(2685f), floorY - 76f, floorY)
        outlets += ElectricalOutlet("outlet_z3_b", "OUTLET 4B", "Z3", sx(3685f), floorY - 76f, floorY)

        crates += PushableCrate("crate_1", sx(2750f), floorY - 56f)
        cameras += SecurityCameraAI("cam_sec_1", sx(3192f), ceilingY + 34f, 1.05f, 2.25f, phaseOffset = 1.4f, sweepSpeed = 0.78f)
        // Floor-mounted cycling laser emitters: push crate_1 over an emitter to completely cap the beam, or cut power via BREAKER 04!
        lasers += LaserBeam("las_sec_1", sx(3110f), floorY - 2f, sx(3110f), ceilingY + 6f, cyclePeriodSec = 4.4f, onDurationSec = 1.7f, phaseOffsetSec = 0.0f)
        lasers += LaserBeam("las_sec_2", sx(3270f), floorY - 2f, sx(3270f), ceilingY + 6f, cyclePeriodSec = 4.4f, onDurationSec = 1.7f, phaseOffsetSec = 0.6f)

        props += PropVisual("ceiling_fixture", sx(3300f), ceilingY, 140f, 52f, layer = 0)
        lights += LightSource("l_sec_flood", sx(3370f), ceilingY + 42f, (Math.PI * 0.5).toFloat(), 0.74f, 490f, 1.05f, LightType.CEILING_CONE, r = 0.86f, g = 0.92f, b = 0.98f)

        props += PropVisual("machinery_turbine", sx(3360f), floorY - 190f, 300f, 190f, layer = 0)
        hidingZones += HidingZone("hide_mach_3", Rect2D(sx(3385f), floorY - 68f, 250f, 68f, blocksLight = false))

        staticSolids += Rect2D(sx(3320f), floorY - 155f, 340f, 16f, blocksLight = true, isOneWay = true)
        props += PropVisual("floor_grating", sx(3320f), floorY - 155f, 340f, 24f, layer = 0)
        ladders += ClimbableLadder(sx(3345f), floorY - 155f, floorY)

        voltRobots += VoltRobotAI("volt_z3_1", sx(2860f), sx(3400f), sx(3160f), floorY, -1f, voltMeta)
        // First towering Heavy Containment Enforcer guarding the Sector 4 exit!
        heavies += HeavyEnforcerAI("heavy_sec_1", sx(3420f), sx(3760f), sx(3620f), floorY, -1f, heavyMeta)

        doors += SecurityDoor("door_sec_1", sx(3792f), floorY - 156f, 34f, 156f, isOpen = false, openProgress = 0f, locked = true)
        staticSolids += Rect2D(sx(3786f), ceilingY, 46f, floorY - 156f - ceilingY, blocksLight = true)
        checkpoints += Checkpoint("cp_2", sx(3860f), floorY)

        // =====================================================================
        // ROOM 5: DRY SUB-LEVEL PIPE CONDUIT & BIO-GROWTH (5250 .. 6450)
        // =====================================================================
        stencils += WallStencil("SUB-LEVEL 05", "COOLANT CONDUIT", sx(3940f), 198f)
        props += PropVisual("wall_pipes", sx(4120f), ceilingY, 420f, 420f, layer = -1)
        // Elevated steel catwalk (raised above turbine so zero clipping!)
        staticSolids += Rect2D(sx(4140f), floorY - 196f, 560f, 18f, blocksLight = true, isOneWay = true)
        props += PropVisual("floor_grating", sx(4140f), floorY - 196f, 560f, 24f, layer = 0)
        ladders += ClimbableLadder(sx(4165f), floorY - 196f, floorY)
        ladders += ClimbableLadder(sx(4675f), floorY - 196f, floorY)
        props += PropVisual("machinery_turbine", sx(4270f), floorY - 190f, 300f, 190f, layer = 0)
        hidingZones += HidingZone("hide_conduit_1", Rect2D(sx(4295f), floorY - 68f, 250f, 68f, blocksLight = false))
        crates += PushableCrate("crate_conduit_1", sx(3960f), floorY - 56f)

        voltRobots += VoltRobotAI("volt_z4_1", sx(4180f), sx(4660f), sx(4520f), floorY - 196f, -1f, voltMeta)
        voltRobots += VoltRobotAI("volt_z4_2", sx(4120f), sx(4760f), sx(4340f), floorY, 1f, voltMeta)
        lights += LightSource("l_conduit_1", sx(4420f), ceilingY + 30f, (Math.PI * 0.5).toFloat(), 0.65f, 540f, 0.85f, LightType.CEILING_CONE, flickerPhase = 0.9f, flickerRate = 5.0f, r = 0.64f, g = 0.90f, b = 0.96f, swayAmp = 0.075f, swaySpeed = 0.82f)

        outlets += ElectricalOutlet("outlet_z4_a", "OUTLET 5A", "Z4", sx(4085f), floorY - 76f, floorY)
        outlets += ElectricalOutlet("outlet_z4_b", "OUTLET 5B", "Z4", sx(4955f), floorY - 76f, floorY)
        devices += ControllableDevice(
            id = "dev_z4_relay", label = "RELAY 05", kind = DeviceKind.RELAY_BEACON,
            x = sx(4420f), y = floorY - 262f,
            targetLightIds = listOf("l_conduit_1"),
            mountedProp = true
        )
        doors += SecurityDoor("door_z4_exit", sx(4835f), floorY - 156f, 34f, 156f, isOpen = false, openProgress = 0f, locked = true)
        staticSolids += Rect2D(sx(4829f), ceilingY, 46f, floorY - 156f - ceilingY, blocksLight = true)
        devices += ControllableDevice(
            id = "dev_z4_door_lock", label = "LOCK 05", kind = DeviceKind.DOOR_LOCK,
            x = sx(4798f), y = floorY - 126f,
            targetDoorIds = listOf("door_z4_exit"),
            mountedProp = true
        )

        props += PropVisual("bio_growth", sx(4885f), floorY - 220f, 224f, 220f, layer = 0)
        // SP-005 anomalous specimen pod renders dynamically at sx(5111f) beside bio_growth!
        lights += LightSource("l_bio", sx(4990f), floorY - 120f, (Math.PI * 0.5).toFloat(), 1.35f, 260f, 0.55f, LightType.EMERGENCY_PULSE, r = 0.24f, g = 0.90f, b = 0.72f, canDetectPlayer = false)
        checkpoints += Checkpoint("cp_3", sx(5140f), floorY)

        // =====================================================================
        // ROOM 6: K9 HOLDING AIRLOCK & BREACH WARNING (6450 .. 7750)
        // =====================================================================
        stencils += WallStencil("K9-HOLDING", "DANGER: ATTACK HOUNDS", sx(5220f), 190f, isWarning = true)
        stencils += WallStencil("EXIT ->", "PERIMETER SURFACE", sx(6020f), 200f)

        props += PropVisual("fg_girder", sx(5420f), ceilingY - 20f, 110f, 620f, layer = 1)
        lasers += LaserBeam("las_exit_1", sx(5180f), ceilingY + 6f, sx(5180f), floorY, cyclePeriodSec = 4.0f, onDurationSec = 1.6f, phaseOffsetSec = 0.0f)

        // Teaser K9 dog barking furiously behind steel kennel bars as you sneak past!
        dogs += K9DogAI(
            id = "dog_teaser",
            patrolMinX = sx(5240f), patrolMaxX = sx(5400f),
            x = sx(5320f), y = floorY, groundY = floorY,
            initialFacing = 1f, sheetMeta = dogMeta,
            initialState = DogState.KENNEL_WAIT,
            triggerReleaseX = 999999f, // stays trapped behind bars as foreshadowing!
            kennelId = "ken_teaser"
        )
        props += PropVisual("kennel_cage", sx(5230f), floorY - 138f, 220f, 138f, layer = 2)
        lights += LightSource("l_ken_teaser", sx(5340f), floorY - 165f, (Math.PI * 0.5).toFloat(), 0.92f, 220f, 0.72f, LightType.EMERGENCY_PULSE, flickerPhase = 0.6f, r = 0.98f, g = 0.64f, b = 0.34f, canDetectPlayer = false)

        props += PropVisual("machinery_turbine", sx(5480f), floorY - 190f, 300f, 190f, layer = 0)
        hidingZones += HidingZone("hide_mach_4", Rect2D(sx(5505f), floorY - 68f, 250f, 68f, blocksLight = false))

        cameras += SecurityCameraAI("cam_exit_1", sx(5990f), ceilingY + 34f, 1.15f, 2.35f, phaseOffset = 2.1f, sweepSpeed = 0.85f)
        drones += SearchDroneAI("drone_airlock", sx(5520f), sx(6080f), sx(5780f), 208f, -1f, droneMeta, phaseOffset = 1.6f)

        staticSolids += Rect2D(sx(5540f), floorY - 170f, 460f, 18f, blocksLight = true, isOneWay = true)
        props += PropVisual("floor_grating", sx(5540f), floorY - 170f, 460f, 26f, layer = 0)
        ladders += ClimbableLadder(sx(5565f), floorY - 170f, floorY)

        voltRobots += VoltRobotAI("volt_z5_1", sx(5440f), sx(6040f), sx(5880f), floorY, -1f, voltMeta)
        heavies += HeavyEnforcerAI("heavy_airlock", sx(5600f), sx(5940f), sx(5740f), floorY - 170f, 1f, heavyMeta)

        outlets += ElectricalOutlet("outlet_z5_a", "OUTLET 6A", "Z5", sx(5455f), floorY - 76f, floorY)
        outlets += ElectricalOutlet("outlet_z5_b", "OUTLET 6B", "Z5", sx(6175f), floorY - 76f, floorY)
        devices += ControllableDevice(
            id = "dev_z5_door_lock", label = "AIRLOCK", kind = DeviceKind.DOOR_LOCK,
            x = sx(6222f), y = floorY - 126f,
            targetDoorIds = listOf("door_z5_exit"),
            targetLaserIds = listOf("las_exit_1"),
            mountedProp = true
        )
        doors += SecurityDoor("door_z5_exit", sx(6260f), floorY - 156f, 34f, 156f, isOpen = false, openProgress = 0f, locked = true)
        staticSolids += Rect2D(sx(6254f), ceilingY, 46f, floorY - 156f - ceilingY, blocksLight = true)

        lights += LightSource("l_em_exit", sx(5760f), ceilingY + 20f, (Math.PI * 0.5).toFloat(), 0.95f, 400f, 0.78f, LightType.EMERGENCY_PULSE, flickerPhase = 0.2f, r = 0.98f, g = 0.36f, b = 0.24f)
        lights += LightSource("l_exit_moon", exteriorStartX - 60f, ceilingY + 10f, (Math.PI * 0.56).toFloat(), 0.62f, 580f, 1.25f, LightType.CEILING_CONE, r = 0.74f, g = 0.88f, b = 0.98f, canDetectPlayer = false)

        // =====================================================================
        // ROOM 7: LONG-DISTANCE K9 CHASE! (7750 .. 10980)
        // =====================================================================
        checkpoints += Checkpoint("cp_chase_start", sx(6480f), floorY)
        stencils += WallStencil("K9 YARD", "KEEP MOVING — DO NOT STOP", sx(6560f), 240f, isWarning = true)

        lights += LightSource("l_ext_c1", sx(6720f), -30f, (Math.PI * 0.53).toFloat(), 0.48f, 700f, 0.95f, LightType.CEILING_CONE, r = 0.68f, g = 0.86f, b = 1.0f, canDetectPlayer = false, swayAmp = 0.03f, swaySpeed = 0.45f)
        lights += LightSource("l_ext_c2", sx(7560f), -30f, (Math.PI * 0.49).toFloat(), 0.52f, 720f, 0.98f, LightType.CEILING_CONE, r = 0.96f, g = 0.78f, b = 0.48f, canDetectPlayer = false)
        lights += LightSource("l_ext_c3", sx(8480f), -30f, (Math.PI * 0.51).toFloat(), 0.52f, 720f, 0.96f, LightType.CEILING_CONE, r = 0.68f, g = 0.86f, b = 1.0f, canDetectPlayer = false)
        lights += LightSource("l_ext_c4", sx(9420f), -30f, (Math.PI * 0.50).toFloat(), 0.54f, 740f, 1.05f, LightType.CEILING_CONE, r = 0.98f, g = 0.44f, b = 0.28f, canDetectPlayer = false)

        props += PropVisual("ext_watchtower", sx(7340f), floorY - 430f, 215f, 430f, layer = -1)
        props += PropVisual("ext_truck_cover", sx(8650f), floorY - 196f, 348f, 196f, layer = -1)
        props += PropVisual("ext_watchtower", sx(9280f), floorY - 430f, 215f, 430f, layer = -1)

        // --- CHASE 1: DISTANT HOUND PURSUIT -> SLAMMING BLAST GATE 1 ---
        props += PropVisual("kennel_cage", sx(6360f), floorY - 138f, 220f, 138f, layer = 0)
        props += PropVisual("ext_barrier_cover", sx(7040f), floorY - 82f, 130f, 82f, layer = -1)
        dogs += K9DogAI(
            id = "hound_a",
            patrolMinX = sx(6360f), patrolMaxX = sx(7930f),
            x = sx(6400f), y = floorY, groundY = floorY,
            initialFacing = 1f, sheetMeta = dogMeta,
            initialState = DogState.KENNEL_WAIT,
            triggerReleaseX = sx(6880f),
            chaseStopX = sx(7908f),
            chaseStopDoorId = "door_chase_1"
        ).apply { maxChaseSpeed = 275f; minChaseSpeed = 148f }

        doors += SecurityDoor(
            id = "door_chase_1",
            x = sx(7940f), y = floorY - 178f, w = 36f, h = 178f,
            isOpen = false, openProgress = 0f, locked = true,
            slamCloseOnPassX = sx(7995f), closeSpeed = 8.2f
        )
        devices += ControllableDevice(
            id = "dev_chase_gate_1", label = "GATE 7A", kind = DeviceKind.DOOR_LOCK,
            x = sx(7886f), y = floorY - 126f,
            targetDoorIds = listOf("door_chase_1"),
            mountedProp = true
        )
        outlets += ElectricalOutlet("outlet_z6_a", "OUTLET 7A", "Z6A", sx(7785f), floorY - 76f, floorY)
        outlets += ElectricalOutlet("outlet_z6_b", "OUTLET 7B", "Z6A", sx(8020f), floorY - 76f, floorY)
        staticSolids += Rect2D(sx(7930f), 180f, 56f, floorY - 178f - 180f, blocksLight = true)
        props += PropVisual("bulkhead_door", sx(7930f), 180f, 56f, floorY - 178f - 180f, layer = 0)

        checkpoints += Checkpoint("cp_chase_2", sx(8065f), floorY)

        // --- CHASE 2: TWO-HOUND PACK FROM FAR OFF -> FLOODGATE SLAM ---
        props += PropVisual("kennel_cage", sx(7980f), floorY - 138f, 220f, 138f, layer = 0)
        props += PropVisual("ext_barrel_cluster", sx(9160f), floorY - 86f, 118f, 86f, layer = -1)
        dogs += K9DogAI(
            id = "hound_b",
            patrolMinX = sx(7980f), patrolMaxX = sx(9530f),
            x = sx(8040f), y = floorY, groundY = floorY,
            initialFacing = 1f, sheetMeta = dogMeta,
            initialState = DogState.KENNEL_WAIT,
            triggerReleaseX = sx(8520f),
            chaseStopX = sx(9506f),
            chaseStopDoorId = "door_chase_final"
        ).apply { maxChaseSpeed = 278f; minChaseSpeed = 148f }
        dogs += K9DogAI(
            id = "hound_c",
            patrolMinX = sx(7940f), patrolMaxX = sx(9500f),
            x = sx(7985f), y = floorY, groundY = floorY,
            initialFacing = 1f, sheetMeta = dogMeta,
            initialState = DogState.KENNEL_WAIT,
            triggerReleaseX = sx(8520f),
            chaseStopX = sx(9470f),
            chaseStopDoorId = "door_chase_final"
        ).apply { maxChaseSpeed = 272f; minChaseSpeed = 144f }

        doors += SecurityDoor(
            id = "door_chase_final",
            x = sx(9540f), y = floorY - 180f, w = 36f, h = 180f,
            isOpen = false, openProgress = 0f, locked = true,
            slamCloseOnPassX = sx(9600f), closeSpeed = 8.8f
        )
        devices += ControllableDevice(
            id = "dev_chase_gate_2", label = "GATE 7B", kind = DeviceKind.DOOR_LOCK,
            x = sx(9486f), y = floorY - 126f,
            targetDoorIds = listOf("door_chase_final"),
            mountedProp = true
        )
        outlets += ElectricalOutlet("outlet_z6_c", "OUTLET 7C", "Z6B", sx(9385f), floorY - 76f, floorY)
        outlets += ElectricalOutlet("outlet_z6_d", "OUTLET 7D", "Z6B", sx(9620f), floorY - 76f, floorY)
        staticSolids += Rect2D(sx(9530f), 170f, 56f, floorY - 180f - 170f, blocksLight = true)
        props += PropVisual("bulkhead_door", sx(9530f), 170f, 56f, floorY - 180f - 170f, layer = 0)

        // =====================================================================
        // ROOM 8: DEEP MISTY PERIMETER FOREST & FREEDOM (10980 .. 13800)
        // =====================================================================
        checkpoints += Checkpoint("cp_forest", sx(9680f), floorY)

        lights += LightSource("l_ext_f1", sx(10120f), -30f, (Math.PI * 0.52).toFloat(), 0.48f, 720f, 0.92f, LightType.CEILING_CONE, r = 0.70f, g = 0.88f, b = 1.0f, canDetectPlayer = false, swayAmp = 0.03f, swaySpeed = 0.42f)
        lights += LightSource("l_ext_f2", sx(11260f), -30f, (Math.PI * 0.50).toFloat(), 0.58f, 780f, 1.02f, LightType.CEILING_CONE, r = 0.76f, g = 0.92f, b = 1.0f, canDetectPlayer = false)

        props += PropVisual("ext_boulder_cover", sx(9840f), floorY - 122f, 168f, 122f, layer = 2)
        hidingZones += HidingZone("hide_ext_rock2", Rect2D(sx(9858f), floorY - 74f, 130f, 74f, blocksLight = false))

        props += PropVisual("ext_bush_cover", sx(10240f), floorY - 128f, 180f, 128f, layer = 2)
        hidingZones += HidingZone("hide_ext_bush3", Rect2D(sx(10262f), floorY - 76f, 136f, 76f, blocksLight = false))

        props += PropVisual("ext_barrier_cover", sx(10680f), floorY - 96f, 165f, 96f, layer = 2)
        hidingZones += HidingZone("hide_ext_bar2", Rect2D(sx(10696f), floorY - 68f, 132f, 68f, blocksLight = false))

        props += PropVisual("ext_barrel_cluster", sx(11080f), floorY - 115f, 155f, 115f, layer = 2)
        hidingZones += HidingZone("hide_ext_barrels2", Rect2D(sx(11098f), floorY - 72f, 118f, 72f, blocksLight = false))

        props += PropVisual("ext_boulder_cover", sx(11520f), floorY - 124f, 172f, 124f, layer = 2)
        hidingZones += HidingZone("hide_ext_rock3", Rect2D(sx(11540f), floorY - 74f, 132f, 74f, blocksLight = false))

        cameras += SecurityCameraAI("cam_ext_tower2", sx(10460f), 75f, 1.10f, 2.20f, phaseOffset = 1.8f, sweepSpeed = 0.65f)
        drones += SearchDroneAI("drone_forest", sx(10720f), sx(11580f), sx(11100f), 210f, 1f, droneMeta, phaseOffset = 2.1f)
        voltRobots += VoltRobotAI("volt_z7_1", sx(9980f), sx(10840f), sx(10580f), floorY, -1f, voltMeta)
        voltRobots += VoltRobotAI("volt_z7_2", sx(10920f), sx(11520f), sx(11180f), floorY, 1f, voltMeta)
        heavies += HeavyEnforcerAI("heavy_ext_final", sx(11220f), sx(11820f), sx(11580f), floorY, -1f, heavyMeta)

        outlets += ElectricalOutlet("outlet_z7_a", "OUTLET 8A", "Z7", sx(9770f), floorY - 76f, floorY)
        outlets += ElectricalOutlet("outlet_z7_b", "OUTLET 8B", "Z7", sx(11420f), floorY - 76f, floorY)

        doors += SecurityDoor("door_z7_exit", sx(11960f), floorY - 168f, 36f, 168f, isOpen = false, openProgress = 0f, locked = true)
        staticSolids += Rect2D(sx(11954f), 120f, 48f, floorY - 168f - 120f, blocksLight = true)
        devices += ControllableDevice(
            id = "dev_z7_door_lock", label = "EXIT GATE", kind = DeviceKind.DOOR_LOCK,
            x = sx(11916f), y = floorY - 126f,
            targetDoorIds = listOf("door_z7_exit"),
            mountedProp = true
        )

        // Foreground framing pine trees spaced cleanly BETWEEN action beats!
        for (tx in listOf(6380f, 7205f, 8045f, 9020f, 9720f, 10820f, 11880f)) {
            props += PropVisual("ext_fg_tree", sx(tx), -50f, 220f, 690f, layer = 1)
        }

        // Auto-register linkable Security Cameras and Search Drones as controllable devices!
        for (c in cameras) {
            if (!c.canBeLinked) continue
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

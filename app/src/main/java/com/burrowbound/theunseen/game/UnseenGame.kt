package com.burrowbound.theunseen.game

import android.content.Context
import android.graphics.*
import android.opengl.GLSurfaceView
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import com.burrowbound.theunseen.engine.*
import com.burrowbound.theunseen.gl.Renderer2D
import com.burrowbound.theunseen.gl.TexturePair
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

enum class ScreenMode {
    MAIN_MENU, PLAYING, PAUSED, SETTINGS, REGISTRY, STATS, GAMEJOLT, CHAPTER_COMPLETE
}

enum class ControlMode {
    ALIEN,
    DEVICE_LINK,
    ROBOT_POSSESS,
    OUTLET_WARP
}

private sealed class LinkTarget {
    abstract val x: Float
    abstract val y: Float
    abstract val label: String
    data class Device(val dev: ControllableDevice) : LinkTarget() {
        override val x get() = dev.x
        override val y get() = dev.y
        override val label get() = dev.label
    }
    data class Robot(val robot: VoltRobotAI) : LinkTarget() {
        override val x get() = robot.x
        override val y get() = robot.centerY()
        override val label get() = "VOLT-MK3"
    }
    data class Outlet(val outlet: ElectricalOutlet) : LinkTarget() {
        override val x get() = outlet.x
        override val y get() = outlet.y
        override val label get() = outlet.label
    }
}

private data class ExplosionFX(
    val x: Float,
    val y: Float,
    var age: Float = 0f,
    val maxAge: Float = 0.65f,
    val radius: Float = 210f
)

class UnseenGLSurfaceView(
    context: Context,
    private val debugStartX: Float = -1f,
    private val debugVision: String = "",
    private val onExitApp: () -> Unit
) : GLSurfaceView(context), GLSurfaceView.Renderer {

    private val prefs = context.getSharedPreferences("the_unseen_v3", Context.MODE_PRIVATE)
    private val progression = ProgressionManager(context)
    private val gameJolt = GameJoltClient(context, progression)
    private val audio = AudioEngine(context)
    private lateinit var renderer: Renderer2D
    private lateinit var level: Chapter1Containment
    private lateinit var player: AlienPlayer
    private lateinit var dummySafePlayer: AlienPlayer
    private lateinit var atmosphere: AtmosphereSystem

    private lateinit var alienTex: TexturePair
    private lateinit var soldierTex: TexturePair
    private lateinit var dogTex: TexturePair
    private lateinit var droneTex: TexturePair
    private lateinit var heavyTex: TexturePair
    private lateinit var voltTex: TexturePair

    private var controlMode = ControlMode.ALIEN
    private var linkTargets = mutableListOf<LinkTarget>()
    private var linkIdx = 0
    private var linkMix = 0f
    private var linkCycleCooldown = 0f
    private var linkAutoReleaseTimer = 0f
    private var possessedRobot: VoltRobotAI? = null
    private var warpFromOutlet: ElectricalOutlet? = null
    private var warpToOutlet: ElectricalOutlet? = null
    private var warpTimer = 0f
    private val warpDuration = 0.72f
    private val explosions = mutableListOf<ExplosionFX>()
    private var linkCyclePrevDir = 0
    private var obsFocusBiasX = 0f
    private var obsFocusBiasTimer = 0f
    private var unlockPulseAccum = 0f
    private val linkRange = 980f
    private var linkPanActive = false
    private var linkPanCamX = 0f
    private var linkPanCamY = 0f
    private var linkDragPointerId = -1
    private var linkDragStartX = 0f
    private var linkDragStartY = 0f
    private var linkDragLastX = 0f
    private var linkDragLastY = 0f
    private var linkDragMoved = false
    private var outOfRangeFocusX = 0f
    private var outOfRangeFocusY = 0f
    private var outOfRangeTimer = 0f

    private var screenW = 1920
    private var screenH = 1080
    private val viewH = 580f
    private var viewW = 1030f

    @Volatile private var screenMode = ScreenMode.MAIN_MENU
    private var prevMenuMode = ScreenMode.MAIN_MENU
    private var prevRegMode = ScreenMode.MAIN_MENU
    private var prevStatsMode = ScreenMode.MAIN_MENU
    private var prevGjMode = ScreenMode.STATS
    private var regPage = 0
    private var regSelectedIdx = 0
    private var allyCameoShown = false
    private var mainPillRegRect = RectF()
    private var mainPillStatsRect = RectF()
    private var mainPillGjRect = RectF()
    private var lastSavedRoomIdx = 1
    private var lastStatsPushTime = 0f

    private var camX = 0f
    private var camY = 60f
    private var shakeAmt = 0f
    private var timeSec = 0f
    private var hitstopTimer = 0f
    private var closeCallFlash = 0f
    private var alarmTimer = 7f
    private var dripTimer = 3f
    private var robotChatterTimer = 5.5f
    private var robotChatterCooldown = 0f
    private var pendingReplyRobotId: String? = null
    private var pendingReplyTimer = 0f
    private var robotArcTimer = 1.6f
    private var glitchSpike = 0f
    private var blackoutMix = 0f
    private var waveWorldX = 0f
    private var waveWorldY = 0f
    private var waveAge = 99f
    private var waveDuration = 0.65f
    private var waveStrength = 0f
    private var waveR = 0.24f
    private var waveG = 0.90f
    private var waveB = 1.0f
    private var possessBoltTimer = 0f
    private var possessBoltTargetX = 0f
    private var possessBoltTargetY = 0f
    private var motionBlurX = 0f
    private var motionBlurY = 0f
    private var deathFade = 0f
    private var chapterFade = 0f
    private var dangerLevel = 0f
    private var brightnessOffset = 0.0f
    private var checkpointX = 210f
    private var checkpointY = 540f
    private var toastMsg = ""
    private var toastTimer = 0f
    private var lastFrameNs = 0L

    private val input = PlayerInput()
    private val activeTouches = mutableMapOf<Int, PointF>()
    private val keysDown = mutableSetOf<Int>()

    private var lastTapTimeMs = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f
    private val tapRipples = mutableListOf<TapRipple>()

    private data class TracerShot(
        val x1: Float, val y1: Float,
        val x2: Float, val y2: Float,
        val r: Float = 1.0f, val g: Float = 0.78f, val b: Float = 0.36f,
        var age: Float = 0f,
        val maxAge: Float = 0.28f
    )
    private val tracerShots = mutableListOf<TracerShot>()

    private var strobeClock = 0f
    private var strobeLevel = 0f
    private var manualStrobeTimer = 0f
    private var hasSaveFile = false

    private var joyX = 0f
    private var joyY = 0f
    private var rJoyX = 0f
    private var rJoyY = 0f
    private var hatX = 0f
    private var hatY = 0f
    private var lTriggerHeld = false
    private var rTriggerHeld = false
    private var lTriggerPrev = false
    private var rTriggerPrev = false
    private var menuNavDirPrev = 0
    private var menuNavXPrev = 0
    private var selectedMenuIdx = 0
    private var settingsDragRow = -1
    private var lastSfxTestMs = 0L

    // Mobile controls: sticky duck toggle + strict hold-to-run!
    private var crouchToggled = false

    // Unified gamepad diamond + shoulder HUD geometry (fixed positions across ALL gameplay modes!)
    private var joyBaseCx = 0f; private var joyBaseCy = 0f
    private var joyOuterR = 88f; private var joyKnobR = 36f
    private var joyPointerId = -1
    private var touchJoyX = 0f; private var touchJoyY = 0f
    private var btnACx = 0f; private var btnACy = 0f; private var btnFaceR = 58f // Bottom: A/✕ (Jump / Primary / Zap)
    private var btnBCx = 0f; private var btnBCy = 0f                            // Right:  B/○ (Duck / Back)
    private var btnXCx = 0f; private var btnXCy = 0f                            // Left:   X/□ (Use / Lure)
    private var btnYCx = 0f; private var btnYCy = 0f                            // Top:    Y/△ (Link / Unlink)
    private var btnLbCx = 0f; private var btnLbCy = 0f; private var btnShR = 54f // Top-left:  LB/L1 (Blend / Power)
    private var btnRbCx = 0f; private var btnRbCy = 0f                           // Top-right: RB/R1 (Explode / Blow Up)
    private var btnRtCx = 0f; private var btnRtCy = 0f; private var btnRtR = 52f // Trigger:   RT/R2 (Run hold)
    private var pauseCx = 0f; private var pauseCy = 0f; private var pauseR = 30f

    private var uiBitmap: Bitmap? = null
    private var uiCanvas: Canvas? = null
    private val stencilType = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    private val progOverlay = ProgressionOverlay(stencilType)

    init {
        setEGLContextClientVersion(3)
        setRenderer(this)
        renderMode = RENDERMODE_CONTINUOUSLY
        isFocusable = true
        isFocusableInTouchMode = true
        loadSettings()
        progression.onTrophyUnlocked = { def ->
            audio.playSfx("unlock_chime", 0.92f)
            gameJolt.onTrophyUnlocked(def)
        }
        progression.onStatsChanged = {
            if (timeSec - lastStatsPushTime >= 5f) {
                lastStatsPushTime = timeSec
                gameJolt.pushProgressSilently()
            }
        }
    }

    private fun defaultMainMenuIdx(): Int = if (hasSaveFile) 0 else 1

    private fun safeUnit(v: Float, fallback: Float): Float = if (v.isFinite()) v.coerceIn(0f, 1f) else fallback

    private fun loadSettings() {
        audio.masterVolume = safeUnit(prefs.getFloat("vol_master", 0.92f), 0.92f)
        audio.ambientVolume = safeUnit(prefs.getFloat("vol_ambient", 0.85f), 0.85f)
        audio.sfxVolume = safeUnit(prefs.getFloat("vol_sfx", 0.96f), 0.96f)
        val rawBrightness = prefs.getFloat("brightness_v2", 0.0f)
        brightnessOffset = if (rawBrightness.isFinite()) rawBrightness.coerceIn(-0.50f, 0.50f) else 0.0f
        hasSaveFile = prefs.getBoolean("has_save_v4", false)
        checkpointX = prefs.getFloat("cp_v4_x", 210f)
        checkpointY = prefs.getFloat("cp_v4_y", 540f)
        selectedMenuIdx = defaultMainMenuIdx()
        audio.applyMusicVolume()
        Log.i("TheUnseenAudio", "Loaded settings: master=${audio.masterVolume}, ambient=${audio.ambientVolume}, sfx=${audio.sfxVolume}")
    }

    private fun saveSettings() {
        prefs.edit()
            .putFloat("vol_master", audio.masterVolume)
            .putFloat("vol_ambient", audio.ambientVolume)
            .putFloat("vol_sfx", audio.sfxVolume)
            .putFloat("brightness_v2", brightnessOffset)
            .apply()
    }

    private fun markHasSaveFile() {
        if (!hasSaveFile) {
            hasSaveFile = true
            prefs.edit().putBoolean("has_save_v4", true).apply()
        }
    }

    private fun saveCheckpoint(cx: Float, cy: Float) {
        checkpointX = cx; checkpointY = cy
        hasSaveFile = true
        prefs.edit()
            .putBoolean("has_save_v4", true)
            .putFloat("cp_v4_x", cx)
            .putFloat("cp_v4_y", cy)
            .apply()
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        renderer = Renderer2D(context)
        val tm = renderer.textures

        // Load ALL 5 Blender 5.3 Albedo + Real Tangent-Space Normal + Emissive Sprite Atlases!
        alienTex = tm.loadPair("alien", "sprites/alien_albedo.png", "sprites/alien_normal.png", "sprites/alien_emissive.png")
        soldierTex = tm.loadPair("soldier", "sprites/soldier_albedo.png", "sprites/soldier_normal.png", "sprites/soldier_emissive.png")
        dogTex = tm.loadPair("dog", "sprites/dog_albedo.png", "sprites/dog_normal.png", "sprites/dog_emissive.png")
        droneTex = tm.loadPair("drone", "sprites/drone_albedo.png", "sprites/drone_normal.png", "sprites/drone_emissive.png")
        heavyTex = tm.loadPair("heavy", "sprites/heavy_albedo.png", "sprites/heavy_normal.png", "sprites/heavy_emissive.png")
        voltTex = tm.loadPair("volt_robot", "sprites/volt_robot_albedo.png", "sprites/volt_robot_normal.png", "sprites/volt_robot_emissive.png")

        val alienMeta = tm.loadSheetMeta("alien", "sprites/alien_sheet.json")
        val soldierMeta = tm.loadSheetMeta("soldier", "sprites/soldier_sheet.json")
        val dogMeta = tm.loadSheetMeta("dog", "sprites/dog_sheet.json")
        val droneMeta = tm.loadSheetMeta("drone", "sprites/drone_sheet.json")
        val heavyMeta = tm.loadSheetMeta("heavy", "sprites/heavy_sheet.json")
        val voltMeta = tm.loadSheetMeta("volt_robot", "sprites/volt_robot_sheet.json")

        val envPairs = listOf(
            "wall_concrete" to true, "wall_lab_window" to false, "wall_pipes" to false,
            "floor_grating" to true, "containment_pod_broken" to false, "containment_pod_intact" to false,
            "machinery_turbine" to false, "lab_console" to false, "hazmat_rack" to false,
            "crate_steel" to false, "bulkhead_door" to false, "electrical_breaker" to false,
            "electrical_outlet" to false, "relay_terminal" to false,
            "ceiling_fixture" to false, "security_camera" to false, "vent_duct" to true,
            "bio_growth" to false, "kennel_cage" to false,
            "ext_boulder_cover" to false, "ext_bush_cover" to false,
            "ext_barrier_cover" to false, "ext_truck_cover" to false,
            "ext_barrel_cluster" to false
        )
        for ((k, rep) in envPairs) {
            tm.loadPair(k, "env/${k}_albedo.png", "env/${k}_normal.png", null, repeat = rep)
        }
        tm.loadPair("fg_girder", "env/fg_girder_albedo.png", null)
        tm.loadPair("bg_facility_far", "env/bg_facility_far_albedo.png", null, repeat = true)
        tm.loadPair("ext_sky_horizon", "env/ext_sky_horizon_albedo.png", null, repeat = true)
        tm.loadPair("ext_forest_mid", "env/ext_forest_mid_albedo.png", null, repeat = true)
        tm.loadPair("ext_watchtower", "env/ext_watchtower_albedo.png", null)
        tm.loadPair("ext_fg_tree", "env/ext_fg_tree_albedo.png", null)

        level = Chapter1Containment(soldierMeta, dogMeta, droneMeta, heavyMeta, voltMeta)
        syncChambersWithProgression()
        player = AlienPlayer(level.startX, level.startY, alienMeta)
        dummySafePlayer = AlienPlayer(-99999f, -99999f, alienMeta).apply { isHidden = true; isDead = true }
        atmosphere = AtmosphereSystem(level.worldWidth, level.ceilingY, level.floorY, level.exteriorStartX, level.obsShift)
        audio.startStems()

        if (debugStartX >= 0f) {
            player.resetTo(debugStartX, level.floorY)
            camX = (debugStartX - viewW * 0.42f).coerceIn(0f, max(0f, level.worldWidth - viewW))
            camY = 60f
            screenMode = ScreenMode.PLAYING
            if (debugVision == "strobe") {
                strobeLevel = 0.72f
            }
        }
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        screenW = max(1, width)
        screenH = max(1, height)
        viewW = viewH * (screenW.toFloat() / screenH.toFloat())
        updateHudMetrics(screenW.toFloat(), screenH.toFloat())
        renderer.resize(screenW, screenH)

        uiBitmap?.recycle()
        uiBitmap = Bitmap.createBitmap(screenW, screenH, Bitmap.Config.ARGB_8888)
        uiCanvas = Canvas(uiBitmap!!)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val rawDt = ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.04f)
        lastFrameNs = now

        val dt = if (hitstopTimer > 0f) {
            hitstopTimer = max(0f, hitstopTimer - rawDt)
            rawDt * 0.22f
        } else rawDt

        if (screenMode == ScreenMode.PLAYING) {
            updateGame(dt)
        } else {
            timeSec += rawDt
            progression.updateBanners(rawDt)
            if (toastTimer > 0f) toastTimer -= rawDt
            if (screenMode == ScreenMode.MAIN_MENU) {
                camX = 0f
                camY = 62f + sin(timeSec * 0.55f) * 3f
            }
            val menuBlackouts = computeBlackoutZones()
            atmosphere.update(rawDt, timeSec, camX, viewW, player.x, player.y, 0f, level.soldiers, menuBlackouts)
            val menuOutBlend = ((camX + viewW * 0.5f - (level.exteriorStartX - 280f)) / 560f).coerceIn(0f, 1f)
            audio.updateDynamicMix(rawDt, 0f, 0f, 0f, menuOutBlend)
        }

        val solids = level.allSolids()
        val lights = level.allLights()
        val shakeX = if (shakeAmt > 0.01f) (sin(timeSec * 58f) * shakeAmt) else 0f
        val shakeY = if (shakeAmt > 0.01f) (cos(timeSec * 71f) * shakeAmt) else 0f
        val breatheX = sin(timeSec * 0.65f) * 1.4f
        val breatheY = cos(timeSec * 0.90f) * 1.1f
        val cX = (camX + shakeX + breatheX).coerceIn(0f, max(0f, level.worldWidth - viewW))
        val cY = camY + shakeY + breatheY

        // 1. G-Buffer MRT Pass (Albedo + Normal + Emissive)
        renderer.beginGBuffer(cX, cY, viewW, viewH)
        renderWorld(cX, cY)

        // 2. Real-Time Shadow-Cast Normal-Mapped Lighting + Volumetric Haze Pass
        val curBlackouts = computeBlackoutZones()
        renderer.renderLightsAndVolumetrics(lights, solids, cX, viewW, timeSec)
        atmosphere.renderVolumetricAtmosphere(renderer, cX, viewW, timeSec, lights, cY, viewH, curBlackouts)
        if (player.camoAmount > 0.02f || tracerShots.isNotEmpty() || explosions.isNotEmpty() || controlMode == ControlMode.OUTLET_WARP || controlMode == ControlMode.DEVICE_LINK || controlMode == ControlMode.ROBOT_POSSESS || level.chambers.isNotEmpty()) {
            renderer.beginVolumetricParticles()
            for (ch in level.chambers) {
                if (ch.x < cX - 180f || ch.x > cX + viewW + 180f) continue
                val spec = SpecimenCatalog.get(ch.specimenId) ?: continue
                if (!ch.released) {
                    val pulse = 0.72f + 0.28f * sin(timeSec * 2.8f + ch.x * 0.01f)
                    val bob = sin(timeSec * 1.9f + ch.x * 0.02f) * (ch.h * 0.045f)
                    val bioY = ch.centerY() + bob
                    renderer.drawSoftGlow(ch.x, bioY, ch.w * 1.45f, ch.h * 1.15f, spec.accentR, spec.accentG, spec.accentB, 0.38f * pulse)
                    renderer.drawSoftGlow(ch.x, bioY, ch.w * 0.56f, ch.h * 0.42f, spec.accentR, spec.accentG, spec.accentB, 0.72f * pulse)
                    renderer.drawSoftGlow(ch.x, bioY, ch.w * 0.26f, ch.h * 0.20f, 0.90f, 1.0f, 0.98f, 0.85f * pulse)
                } else if (ch.releaseAnimTimer > 0f) {
                    val p = (1f - ch.releaseAnimTimer / 1.8f).coerceIn(0f, 1f)
                    renderer.drawSoftGlow(ch.x, ch.centerY() - p * 120f, 110f * (1f - p * 0.4f), 110f * (1f - p * 0.4f), spec.accentR, spec.accentG, spec.accentB, (1f - p) * 0.85f)
                    for (mi in 0 until 6) {
                        val ang = timeSec * 3.8f + mi * 1.047f
                        val mx = ch.x + cos(ang) * (20f + p * 46f)
                        val my = ch.centerY() - p * (60f + mi * 22f) + sin(ang * 1.6f) * 10f
                        renderer.drawSoftGlow(mx, my, 18f, 18f, spec.accentR, spec.accentG, spec.accentB, (1f - p) * 0.72f)
                    }
                } else {
                    // Calm liberated glow pulsing subtly inside opened containment chamber
                    val calm = 0.55f + 0.45f * sin(timeSec * 1.6f + ch.x * 0.01f)
                    renderer.drawSoftGlow(ch.x, ch.floorY - 34f, ch.w * 0.9f, 54f, 0.20f, 0.92f, 0.68f, 0.16f * calm)
                }
            }
            val allyId = getForestAllySpecimenId()
            if (allyId != null) {
                val allySpec = SpecimenCatalog.get(allyId)
                val allyX = level.obsShift + 10940f
                val allyY = level.floorY - 118f + sin(timeSec * 2.4f) * 14f
                if (allySpec != null && allyX in (cX - 160f)..(cX + viewW + 160f)) {
                    val p = 0.78f + 0.22f * sin(timeSec * 4.2f)
                    renderer.drawSoftGlow(allyX, allyY, 130f, 130f, allySpec.accentR, allySpec.accentG, allySpec.accentB, 0.56f * p)
                    renderer.drawSoftGlow(allyX, allyY, 44f, 44f, 0.92f, 1.0f, 0.96f, 0.78f * p)
                }
            }
            if (player.camoAmount > 0.02f && controlMode != ControlMode.OUTLET_WARP) player.renderCamoAura(renderer, timeSec)
            // Subtle directional speed streaks during fast sprints, hard falls, or K9 chases!
            val spdX = if (controlMode == ControlMode.ROBOT_POSSESS && possessedRobot != null) 0f else player.vx
            if (controlMode == ControlMode.ALIEN && (abs(spdX) > 225f || abs(player.vy) > 390f || player.adrenalineBoost > 0.25f)) {
                val sAlpha = max(((abs(spdX) - 210f) / 140f).coerceIn(0f, 1f), ((abs(player.vy) - 360f) / 280f).coerceIn(0f, 1f)) * 0.22f
                val dir = if (spdX >= 0f) -1f else 1f
                for (si in 0 until 5) {
                    val sy = player.y - 16f - si * 18f + sin(timeSec * 19f + si * 2.1f) * 8f
                    val sx = player.x + dir * (28f + ((timeSec * 240f + si * 43f) % 68f))
                    renderer.drawSoftGlow(sx, sy, 68f, 3.2f, 0.72f, 0.88f, 0.96f, sAlpha)
                }
            }
            for (ex in explosions) {
                val p = (ex.age / ex.maxAge).coerceIn(0f, 1f)
                val fade = (1f - p) * (1f - p)
                val r = ex.radius * (0.28f + p * 0.95f)
                renderer.drawSoftGlow(ex.x, ex.y, r * 2.2f, r * 2.2f, 1.0f, 0.56f, 0.16f, 0.85f * fade)
                renderer.drawSoftGlow(ex.x, ex.y, r * 1.1f, r * 1.1f, 1.0f, 0.92f, 0.65f, 0.95f * fade)
            }
            if (controlMode == ControlMode.OUTLET_WARP && warpFromOutlet != null && warpToOutlet != null) {
                val f = (warpTimer / warpDuration).coerceIn(0f, 1f)
                val bx = warpFromOutlet!!.x + (warpToOutlet!!.x - warpFromOutlet!!.x) * f
                val by = warpFromOutlet!!.y + (warpToOutlet!!.y - warpFromOutlet!!.y) * f
                renderer.drawSoftGlow(bx, by, 140f, 140f, 0.22f, 0.90f, 1.0f, 0.90f)
                renderer.drawSoftGlow(bx, by, 68f, 68f, 0.86f, 0.98f, 1.0f, 1.0f)
                for (k in 1..4) {
                    val tf = max(0f, f - k * 0.055f)
                    val tx = warpFromOutlet!!.x + (warpToOutlet!!.x - warpFromOutlet!!.x) * tf
                    val ty = warpFromOutlet!!.y + (warpToOutlet!!.y - warpFromOutlet!!.y) * tf
                    renderer.drawSoftGlow(tx, ty, 82f - k * 12f, 44f - k * 6f, 0.18f, 0.86f, 1.0f, 0.55f - k * 0.1f)
                }
            }
            if (controlMode == ControlMode.DEVICE_LINK || controlMode == ControlMode.ROBOT_POSSESS) {
                val pulse = 0.72f + 0.28f * sin(timeSec * 5.2f)
                renderer.drawSoftGlow(player.centerX(), player.y - 46f, 92f, 92f, 0.16f, 0.84f, 0.98f, 0.34f * pulse)
                currentLinkFocusPoint()?.let { (tx, ty) ->
                    renderer.drawSoftGlow(tx, ty, 128f, 128f, 0.18f, 0.88f, 1.0f, 0.26f * pulse)
                }
            }
            for (shot in tracerShots) {
                val fade = (1f - shot.age / shot.maxAge).coerceIn(0f, 1f)
                renderer.drawSoftGlow(shot.x1, shot.y1, 95f * fade, 95f * fade, shot.r, shot.g, shot.b, 0.88f * fade)
                renderer.drawSoftGlow(shot.x2, shot.y2, 74f * fade, 74f * fade, shot.r, shot.g * 0.55f, shot.b, 0.72f * fade)
                for (k in 1..7) {
                    val f = k / 8f
                    val tx = shot.x1 + (shot.x2 - shot.x1) * f
                    val ty = shot.y1 + (shot.y2 - shot.y1) * f
                    renderer.drawSoftGlow(tx, ty, 24f * fade, 11f * fade, shot.r, shot.g, shot.b, 0.50f * fade)
                }
            }
            renderer.endVolumetricParticles()
        }

        // Dynamic indoor slate-teal <-> outdoor moonlit storm-indigo ambient!
        val outBlend = ((cX + viewW * 0.5f - (level.exteriorStartX - 280f)) / 560f).coerceIn(0f, 1f)
        val ambR = 0.088f + (0.108f - 0.088f) * outBlend
        val ambG = 0.114f + (0.146f - 0.114f) * outBlend
        val ambB = 0.140f + (0.192f - 0.140f) * outBlend

        // 3. UI + In-World Stencils Overlay -> ACES Filmic Composite to Screen
        val floorUvY = (1f - (level.floorY - cY) / viewH).coerceIn(0f, 1f)
        val camoUvX = ((player.centerX() - cX) / viewW).coerceIn(0f, 1f)
        val camoUvY = (1f - (player.centerY() - cY) / viewH).coerceIn(0f, 1f)
        val waveProg = if (waveAge < waveDuration) (waveAge / waveDuration).coerceIn(0f, 1f) else 0f
        val waveUvX = ((waveWorldX - cX) / viewW).coerceIn(-0.2f, 1.2f)
        val waveUvY = (1f - (waveWorldY - cY) / viewH).coerceIn(-0.2f, 1.2f)
        // Subtle sustained signal distortion when linked to powerful devices or overheating!
        val linkDev = (currentLinkTarget() as? LinkTarget.Device)?.dev
        val sustainedGlitch = when {
            controlMode == ControlMode.DEVICE_LINK && linkDev?.overheating == true -> 0.42f
            controlMode == ControlMode.ROBOT_POSSESS && possessedRobot?.overheating == true -> 0.55f
            controlMode == ControlMode.DEVICE_LINK && (linkDev?.kind == DeviceKind.OBSERVATION_CONSOLE || linkDev?.kind == DeviceKind.BREAKER || linkDev?.kind == DeviceKind.DRONE) -> 0.06f
            controlMode == ControlMode.ROBOT_POSSESS -> 0.04f
            else -> 0f
        }
        val effGlitch = max(glitchSpike, sustainedGlitch).coerceIn(0f, 1f)
        drawUiOverlay(cX, cY)
        renderer.compositeToScreen(
            screenW, screenH, timeSec,
            brightnessOffset, dangerLevel, max(deathFade, chapterFade),
            0f, strobeLevel, uiBitmap,
            ambientR = ambR, ambientG = ambG, ambientB = ambB,
            lightning = if (outBlend > 0.05f) atmosphere.lightningLevel * outBlend else 0f,
            closeCall = closeCallFlash,
            linkMix = linkMix,
            floorUvY = floorUvY,
            outBlend = outBlend,
            blackoutMix = blackoutMix,
            glitch = effGlitch,
            motionBlurX = motionBlurX,
            motionBlurY = motionBlurY,
            camoCenterX = camoUvX,
            camoCenterY = camoUvY,
            camoAmount = if (controlMode == ControlMode.OUTLET_WARP) 0f else player.camoAmount,
            waveCenterX = waveUvX,
            waveCenterY = waveUvY,
            waveProgress = waveProg,
            waveStrength = waveStrength,
            waveR = waveR,
            waveG = waveG,
            waveB = waveB
        )
    }

    private fun updateVisionPulses(dt: Float) {
        if (debugVision == "strobe") {
            strobeLevel = 0.72f
            return
        }
        // Strobe effect stays permanently enabled (setting removed per user requirement)
        strobeClock = (strobeClock + dt) % 3.6f
        val p1 = exp(-((strobeClock - 0.10f) / 0.09f).pow(2f)) * 0.65f
        val p2 = exp(-((strobeClock - 0.34f) / 0.14f).pow(2f)) * 0.42f
        var lvl = max(p1, p2)
        if (manualStrobeTimer > 0f) {
            manualStrobeTimer = max(0f, manualStrobeTimer - dt)
            lvl = max(lvl, (manualStrobeTimer / 0.55f) * 0.75f)
        }
        strobeLevel = lvl
    }

    private fun triggerCloseCall(ix: Float, iy: Float) {
        closeCallFlash = 0.85f
        hitstopTimer = 0.06f
        shakeAmt = max(shakeAmt, 10.5f)
        atmosphere.emitImpactSparks(ix, iy, count = 16)
    }

    private fun updateGame(dt: Float) {
        timeSec += dt
        progression.updateBanners(dt)
        gameJolt.tickSession(dt)
        shakeAmt = max(0f, shakeAmt - dt * 18f)
        closeCallFlash = max(0f, closeCallFlash - dt * 2.8f)
        glitchSpike = max(0f, glitchSpike - dt * 2.4f)
        possessBoltTimer = max(0f, possessBoltTimer - dt)
        if (outOfRangeTimer > 0f) outOfRangeTimer = max(0f, outOfRangeTimer - dt)
        if (waveAge < waveDuration) waveAge += dt
        if (toastTimer > 0f) toastTimer -= dt
        updateVisionPulses(dt)

        alarmTimer -= dt
        if (alarmTimer <= 0f) {
            alarmTimer = 17f + (timeSec % 9f)
            audio.playSfx("alarm_distant", 0.32f)
        }
        dripTimer -= dt
        if (dripTimer <= 0f) {
            dripTimer = 4.5f + (timeSec % 5f)
            audio.playSfx("drip_echo", 0.28f, sin(timeSec) * 0.6f)
        }

        val it = tapRipples.iterator()
        while (it.hasNext()) {
            val r = it.next(); r.age += dt
            if (r.age >= r.maxAge) it.remove()
        }
        val shotIt = tracerShots.iterator()
        while (shotIt.hasNext()) {
            val sh = shotIt.next(); sh.age += dt
            if (sh.age >= sh.maxAge) shotIt.remove()
        }
        val exIt = explosions.iterator()
        while (exIt.hasNext()) {
            val ex = exIt.next(); ex.age += dt
            if (ex.age >= ex.maxAge) exIt.remove()
        }
        linkCycleCooldown = max(0f, linkCycleCooldown - dt)
        if (linkAutoReleaseTimer > 0f) {
            linkAutoReleaseTimer -= dt
            if (linkAutoReleaseTimer <= 0f && controlMode == ControlMode.DEVICE_LINK) {
                exitLinkMode()
            }
        }
        val linkTargetMix = if (controlMode == ControlMode.DEVICE_LINK || controlMode == ControlMode.ROBOT_POSSESS) 1f else 0f
        linkMix += (linkTargetMix - linkMix) * min(1f, dt * 6.5f)

        if (player.isCaptured || player.isDead) {
            if (controlMode == ControlMode.DEVICE_LINK || controlMode == ControlMode.ROBOT_POSSESS) {
                for (dev in level.devices) {
                    if (dev.unlocking) {
                        dev.unlocking = false
                        dev.unlockProgress = 0f
                    }
                }
                unlockPulseAccum = 0f
                obsFocusBiasX = 0f
                obsFocusBiasTimer = 0f
                linkAutoReleaseTimer = 0f
                resetLinkPanState()
            }
            controlMode = ControlMode.ALIEN
            possessedRobot?.startReboot()
            possessedRobot = null
            val targetCamX = (player.x - viewW * 0.44f).coerceIn(0f, max(0f, level.worldWidth - viewW))
            val targetCamY = (player.y - viewH * 0.74f).coerceIn(55f, 195f)
            camX += (targetCamX - camX) * min(1f, dt * 8.5f)
            camY += (targetCamY - camY) * min(1f, dt * 7.5f)
            deathFade = min(1f, deathFade + dt * 1.15f)
            audio.updateDynamicMix(dt, 0f, 0f)
            if (deathFade >= 1f) restartAtCheckpoint()
            return
        }

        updateInput()
        val solids = level.allSolids()
        val allLights = level.allLights()
        val emittedSounds = mutableListOf<SoundEvent>()

        // Sync controllable devices, alarm speakers, temporary blackouts & multi-second door unlocks!
        if (obsFocusBiasTimer > 0f) {
            obsFocusBiasTimer = max(0f, obsFocusBiasTimer - dt)
            if (obsFocusBiasTimer <= 0f) obsFocusBiasX = 0f
        }
        for (spk in level.speakers) {
            if (spk.ringTimer > 0f) spk.ringTimer = max(0f, spk.ringTimer - dt)
            if (spk.activeFlash > 0f) spk.activeFlash = max(0f, spk.activeFlash - dt)
        }
        for (dev in level.devices) {
            if (dev.kind == DeviceKind.CAMERA && dev.targetCameraIds.isNotEmpty()) {
                level.cameras.firstOrNull { it.id == dev.targetCameraIds[0] }?.let { dev.x = it.x; dev.y = it.y }
            }
            if (dev.kind == DeviceKind.DRONE && dev.targetDroneIds.isNotEmpty()) {
                level.drones.firstOrNull { it.id == dev.targetDroneIds[0] }?.let { dev.x = it.x; dev.y = it.y }
            }
            if (dev.lureCooldown > 0f) dev.lureCooldown = max(0f, dev.lureCooldown - dt)
            if (dev.lureRingTimer > 0f) dev.lureRingTimer = max(0f, dev.lureRingTimer - dt)
            if (dev.blackoutTimer > 0f && !dev.exploded) {
                dev.blackoutTimer = max(0f, dev.blackoutTimer - dt)
                if (dev.blackoutTimer <= 0f && dev.poweredOff) {
                    applyDevicePower(dev, off = false)
                    audio.playSfx("switch_throw", 0.72f)
                    showToast("POWER RESTORED")
                }
            }
            if (dev.unlocking) {
                val stillFocused = controlMode == ControlMode.DEVICE_LINK &&
                    (currentLinkTarget() as? LinkTarget.Device)?.dev?.id == dev.id &&
                    !dev.exploded && !dev.unlockDone
                if (!stillFocused) {
                    dev.unlocking = false
                    dev.unlockProgress = 0f
                    unlockPulseAccum = 0f
                } else {
                    dev.unlockProgress = min(1f, dev.unlockProgress + dt / max(0.5f, dev.unlockDurationSec))
                    unlockPulseAccum += dt
                    if (unlockPulseAccum >= 0.42f) {
                        unlockPulseAccum = 0f
                        audio.playSfx("switch_throw", 0.24f, 0f, 1.05f + dev.unlockProgress * 0.78f)
                    }
                    if (dev.unlockProgress >= 1f) {
                        dev.unlocking = false
                        unlockPulseAccum = 0f
                        unlockDeviceDoors(dev)
                        // Return camera & control smoothly back to the alien (stay crouched if tucked in cover!)
                        if (dev.kind == DeviceKind.OBSERVATION_CONSOLE) {
                            crouchToggled = true
                            controlMode = ControlMode.ALIEN
                            audio.playSfx("link_exit", 0.62f)
                        }
                    }
                }
            }
            if (dev.overheating) {
                dev.overheatTimer += dt
                if ((dev.overheatTimer * 16f).toInt() != ((dev.overheatTimer - dt) * 16f).toInt()) {
                    atmosphere.emitImpactSparks(dev.x, dev.y, count = 4)
                }
                if (dev.overheatTimer >= dev.overheatDuration) {
                    detonateDevice(dev, emittedSounds)
                }
            } else if (dev.exploded) {
                dev.smokeCooldown -= dt
                if (dev.smokeCooldown <= 0f) {
                    dev.smokeCooldown = 0.9f
                    atmosphere.emitImpactSparks(dev.x, dev.y, count = 3)
                }
            }
        }
        // Apply Observation Chamber blackout sight penalty so the guard truly loses his visual advantage!
        val obsConsole = level.devices.firstOrNull { it.id == "dev_obs_console" }
        val obsBlackout = obsConsole != null && (obsConsole.poweredOff || obsConsole.exploded)
        level.soldiers.firstOrNull { it.id == "soldier_obs_1" }?.sightPenaltyFactor = if (obsBlackout) 0.36f else 1.0f
        // Tick electrical outlet flashes & overheating Volt Robots
        for (o in level.outlets) {
            if (o.flashTimer > 0f) o.flashTimer = max(0f, o.flashTimer - dt)
        }
        for (vr in level.voltRobots) {
            if (vr.overheating) {
                vr.overheatTimer += dt
                if ((vr.overheatTimer * 16f).toInt() != ((vr.overheatTimer - dt) * 16f).toInt()) {
                    atmosphere.emitImpactSparks(vr.x, vr.y - 68f, count = 5)
                }
                if (vr.overheatTimer >= vr.overheatDuration) {
                    detonateRobot(vr, emittedSounds)
                }
            }
        }

        // Animate hydraulic doors + trigger close-call SLAM gates behind the player!
        for (d in level.doors) {
            if (!d.hasSlammed && d.slamCloseOnPassX > -9000f && !d.locked && player.x >= d.slamCloseOnPassX) {
                d.hasSlammed = true
                d.isOpen = false
                audio.playSfx("door_slam", 1.0f)
                shakeAmt = max(shakeAmt, 14f)
                closeCallFlash = 0.90f
                hitstopTimer = 0.065f
                atmosphere.emitImpactSparks(d.x + d.w * 0.5f, d.y + d.h - 4f, count = 24)
                showToast("GATE SEALED!")
            }
            val target = if (d.isOpen && !d.locked) 1f else 0f
            d.openProgress += (target - d.openProgress) * min(1f, dt * d.closeSpeed)
        }

        // --- CONTROL MODE: OUTLET WARP (intangible plasma travel between outlets!) ---
        if (controlMode == ControlMode.OUTLET_WARP) {
            warpTimer += dt
            val from = warpFromOutlet
            val to = warpToOutlet
            if (from != null && to != null) {
                val f = (warpTimer / warpDuration).coerceIn(0f, 1f)
                val bx = from.x + (to.x - from.x) * f
                val by = from.y + (to.y - from.y) * f
                val targetCamX = (bx - viewW * 0.5f).coerceIn(0f, max(0f, level.worldWidth - viewW))
                val targetCamY = (by - viewH * 0.56f).coerceIn(55f, 195f)
                camX += (targetCamX - camX) * min(1f, dt * 12f)
                camY += (targetCamY - camY) * min(1f, dt * 10f)
                if (warpTimer >= warpDuration) {
                    player.x = to.x
                    player.y = to.floorY
                    player.vx = 0f
                    player.vy = 0f
                    player.onGround = true
                    player.isCrouching = true
                    player.camoAmount = 0.72f
                    player.lightExposure = 0f
                    player.cancelAutoMove()
                    to.flashTimer = 0.65f
                    atmosphere.emitImpactSparks(to.x, to.y, count = 16)
                    audio.playSfx("electric_arc", 0.75f, 0f, 1.32f)
                    shakeAmt = max(shakeAmt, 5.5f)
                    triggerRefractionWave(to.x, to.y, strength = 0.85f, dur = 0.58f, r = 0.30f, g = 0.94f, b = 1.0f)
                    glitchSpike = max(glitchSpike, 0.36f)
                    controlMode = ControlMode.ALIEN
                    warpFromOutlet = null
                    warpToOutlet = null
                }
            } else {
                controlMode = ControlMode.ALIEN
            }
            input.jumpPressed = false
            input.interactPressed = false
        }
        // --- CONTROL MODE: DEVICE LINK (Alien exposed in concentration — cannot blend!) ---
        else if (controlMode == ControlMode.DEVICE_LINK) {
            val freezeInput = PlayerInput(moveX = 0f, moveY = 0f, crouch = true, run = false, jumpPressed = false, interactPressed = false, camoHeld = false)
            player.update(
                dt, freezeInput, solids, level.crates, level.ladders,
                level.hidingZones, level.switches, audio,
                emitSound = { emittedSounds += it },
                onAutoInteract = { sw -> triggerSwitch(sw, emittedSounds) }
            )
            // Taking over a device exposes the alien body completely: no blending, no cover immunity!
            player.camoAmount = 0f
            player.isHidden = false
            // Cycle reachable targets left/right using thumbpad or A/D!
            val cycDir = when {
                input.moveX > 0.55f -> 1
                input.moveX < -0.55f -> -1
                else -> 0
            }
            if (cycDir != 0 && (cycDir != linkCyclePrevDir || linkCycleCooldown <= 0f)) {
                refreshLinkTargets()
                if (linkTargets.isNotEmpty()) {
                    linkPanActive = false
                    linkIdx = (linkIdx + cycDir + linkTargets.size) % linkTargets.size
                    audio.playSfx("switch_throw", 0.32f, cycDir * 0.4f, 1.55f)
                    glitchSpike = max(glitchSpike, 0.24f)
                    currentLinkFocusPoint()?.let { (fx, fy) ->
                        possessBoltTargetX = fx; possessBoltTargetY = fy; possessBoltTimer = 0.28f
                    }
                } else {
                    showToast("OUT OF RANGE")
                }
                linkCycleCooldown = 0.32f
            }
            // Right-stick free scan panning inside control mode!
            if (abs(rJoyX) > 0.01f || abs(rJoyY) > 0.01f) {
                if (!linkPanActive) {
                    linkPanActive = true
                    linkPanCamX = camX
                    linkPanCamY = camY
                }
                linkPanCamX = (linkPanCamX + rJoyX * 620f * dt).coerceIn(0f, max(0f, level.worldWidth - viewW))
                linkPanCamY = (linkPanCamY + rJoyY * 360f * dt).coerceIn(55f, 195f)
            }
            linkCyclePrevDir = cycDir
            if (input.interactPressed) {
                triggerLinkPrimaryAction(emittedSounds)
            }
            input.jumpPressed = false
            input.interactPressed = false
        }
        // --- CONTROL MODE: ROBOT POSSESS (Alien exposed in concentration — cannot blend!) ---
        else if (controlMode == ControlMode.ROBOT_POSSESS) {
            val freezeInput = PlayerInput(moveX = 0f, moveY = 0f, crouch = true, run = false, jumpPressed = false, interactPressed = false, camoHeld = false)
            player.update(
                dt, freezeInput, solids, level.crates, level.ladders,
                level.hidingZones, level.switches, audio,
                emitSound = { emittedSounds += it },
                onAutoInteract = { sw -> triggerSwitch(sw, emittedSounds) }
            )
            // Controlling a robot exposes the alien body completely: no blending, no cover immunity!
            player.camoAmount = 0f
            player.isHidden = false
            val vr = possessedRobot
            if (vr == null || vr.isDead) {
                ejectFromRobot(destroyed = vr?.isDead == true)
            } else {
                vr.updatePossessed(dt, input.moveX, input.run, solids, audio)
                if (input.interactPressed || input.jumpPressed) {
                    performPossessedRobotZap(vr, solids, emittedSounds)
                }
            }
            input.jumpPressed = false
            input.interactPressed = false
        }
        // --- CONTROL MODE: NORMAL ALIEN ---
        else {
            val nearChamberNow = level.chambers.any { !it.released && it.isNear(player.x, player.y) }
            val nearConsoleNow = level.devices.any {
                it.kind == DeviceKind.OBSERVATION_CONSOLE && !it.exploded && it.isPlayerInRange(player.x, player.y)
            }
            val nearOutletNow = level.outlets.any { it.isNear(player.x, player.y) }
            player.update(
                dt, input, solids, level.crates, level.ladders,
                level.hidingZones, level.switches, audio,
                emitSound = { emittedSounds += it },
                onAutoInteract = { sw -> triggerSwitch(sw, emittedSounds) },
                onDust = { dx, dy, dirX, cnt, heavy -> atmosphere.emitFootDust(dx, dy, dirX, cnt, heavy) },
                blockCrateGrab = nearChamberNow || nearConsoleNow || nearOutletNow
            )

            if (input.interactPressed) {
                val nearChamber = level.chambers.firstOrNull { !it.released && it.isNear(player.x, player.y) }
                val nearConsole = level.devices.firstOrNull {
                    it.kind == DeviceKind.OBSERVATION_CONSOLE && !it.exploded && it.isPlayerInRange(player.x, player.y)
                }
                val nearOutlet = level.outlets.firstOrNull { it.isNear(player.x, player.y) }
                if (nearChamber != null) {
                    releaseSpecimenChamber(nearChamber)
                } else if (nearConsole != null) {
                    enterLinkMode()
                } else if (nearOutlet != null) {
                    val dest = nextOutletInCircuit(nearOutlet)
                    if (dest != null) {
                        beginOutletWarp(nearOutlet, dest)
                    } else {
                        showToast("NO LINKED OUTLET")
                    }
                } else {
                    for (sw in level.switches) {
                        if (sw.interactRect.contains(player.centerX(), player.centerY())) {
                            triggerSwitch(sw, emittedSounds)
                        }
                    }
                }
            }
            input.jumpPressed = false
            input.interactPressed = false
        }

        val solidsWithCrates = solids + level.crates.map { it.rect() }
        player.visibility = LightSampler.sampleIllumination(
            player.centerX(), player.centerY(), allLights, solidsWithCrates, timeSec
        )

        val detectLight = LightSampler.sampleDetectionIllumination(
            player.centerX(), player.centerY(), allLights, solidsWithCrates, timeSec
        )
        // Only intangible outlet warping protects the alien body.
        // During DEVICE_LINK and ROBOT_POSSESS, the alien body is physically right there (and cannot blend),
        // so floodlights, lasers, cameras, drones, K9 dogs, guards, robots, and heavies can all spot and kill it!
        val alienVulnerable = (controlMode != ControlMode.OUTLET_WARP)
        if (alienVulnerable && !player.isHidden && !player.isCamouflaged && detectLight > 0.36f) {
            val postureRate = if (player.isCrouching) 0.72f else 1.0f
            // >= 1.70s YELLOW warning (0..0.75) followed by ~0.57s RED lock (0.75..1.0) before capture!
            val rate = (0.24f + detectLight * 0.20f) * postureRate
            player.lightExposure = min(1f, player.lightExposure + dt * rate)
            if (player.lightExposure >= 1f) {
                player.isCaptured = true
                progression.recordDetection(currentRoomId())
                shakeAmt = 10f
                audio.playSfx("alert_sting", 0.95f)
                audio.playSfx("alarm_distant", 0.85f)
                audio.playSfx("capture_death", 0.90f)
                audio.triggerDramaticSilence(0.90f)
                for (s in level.soldiers) s.alertFromRadio(player.x)
                for (vr in level.voltRobots) vr.alertFromRadio(player.x)
                for (dg in level.dogs) dg.alertFromBackup(player.x)
                showToast("DETECTED IN LIGHT")
            }
        } else {
            player.lightExposure = max(0f, player.lightExposure - dt * 0.60f)
        }

        if (alienVulnerable && !player.isDead && !player.isCaptured) {
            val pCol = player.collider()
            for (las in level.lasers) {
                if (!las.isActive(timeSec)) continue
                val (ex, ey) = las.clippedEnd(solidsWithCrates)
                if (las.intersectsPlayer(pCol, ex, ey)) {
                    player.isDead = true
                    progression.recordDetection(currentRoomId())
                    shakeAmt = 11f
                    audio.playSfx("alert_sting", 0.95f)
                    audio.playSfx("capture_death", 0.95f)
                    audio.triggerDramaticSilence(0.85f)
                    showToast("LASER TRIPPED")
                    break
                }
            }
        }

        // Security Cameras
        var maxCamDetect = 0f
        for (c in level.cameras) {
            if (alienVulnerable) {
                c.update(dt, player, solidsWithCrates, audio) { alertX ->
                    progression.recordDetection(currentRoomId())
                    for (s in level.soldiers) s.alertFromRadio(alertX)
                    for (vr in level.voltRobots) vr.alertFromRadio(alertX)
                    for (h in level.heavies) h.alertFromRadio(alertX)
                    showToast("CAMERA ALERT")
                }
            } else {
                // While linked or piloting robot, cameras still sweep cleanly without killing alien!
                c.light.enabled = c.enabled && !c.destroyed
            }
            maxCamDetect = max(maxCamDetect, c.detectProgress)
        }

        // Search Drones
        var maxDroneDetect = 0f
        for (dr in level.drones) {
            if (alienVulnerable) {
                dr.update(
                    dt, player, solidsWithCrates, audio,
                    onAlertBackup = { ax ->
                        progression.recordDetection(currentRoomId())
                        for (s in level.soldiers) if (abs(s.x - dr.x) < 900f) s.alertFromRadio(ax)
                        for (vr in level.voltRobots) if (abs(vr.x - dr.x) < 900f) vr.alertFromRadio(ax)
                        for (h in level.heavies) if (abs(h.x - dr.x) < 900f) h.alertFromRadio(ax)
                    },
                    onZapPlayer = { mx, my, tx, ty ->
                        tracerShots += TracerShot(mx, my, tx, ty, r = 0.36f, g = 0.88f, b = 1.0f, maxAge = 0.34f)
                        player.isDead = true
                        shakeAmt = 13f
                        audio.playSfx("electric_arc", 1.0f)
                        audio.playSfx("capture_death", 0.85f)
                        audio.triggerDramaticSilence(0.90f)
                        showToast("STUNNED BY DRONE")
                    }
                )
            } else {
                dr.light.enabled = dr.enabled && !dr.destroyed
                dr.animator.update(dt)
            }
            maxDroneDetect = max(maxDroneDetect, dr.detectProgress)
        }

        var maxTension = max(player.lightExposure * 0.95f, max(maxCamDetect, maxDroneDetect) * 0.95f)
        var maxPursuit = 0f
        var maxProximity = 0f

        // K9 Attack Dogs!
        var anyDogChasing = false
        for (dg in level.dogs) {
            for (ev in emittedSounds) dg.hearSound(ev, audio, player.x, player.y)
            dg.update(
                dt, player, solids, level.doors, audio,
                onAlertPack = { ax ->
                    for (other in level.dogs) {
                        if (other.id != dg.id && abs(other.x - dg.x) < 420f) other.alertFromBackup(ax)
                    }
                    audio.playSfx("fence_rattle", 0.72f)
                    showToast("RUN!!")
                },
                onMaulPlayer = {
                    if (alienVulnerable) {
                        player.isDead = true
                        shakeAmt = 15f
                        audio.playDogSnarl(1.0f, 0f)
                        audio.playDogBark(1.0f, 0f, fierce = true)
                        audio.playSfx("capture_death", 0.95f)
                        audio.triggerDramaticSilence(0.85f)
                        showToast("CAUGHT BY K9")
                    }
                },
                onCloseCall = { cx, cy -> triggerCloseCall(cx, cy) },
                onDoorSlamImpact = { ix, iy ->
                    val d = hypot(ix - player.x, iy - player.y)
                    val g = K9DogAI.distanceAttenuation(d, K9DogAI.DOOR_BLOCKED_MAX_DIST)
                    if (g > 0.01f) {
                        shakeAmt = max(shakeAmt, 7.5f * g)
                        audio.playSfx("fence_rattle", 0.80f * g, ((ix - player.x) / 480f).coerceIn(-1f, 1f))
                    }
                    atmosphere.emitImpactSparks(ix, iy, count = 10)
                }
            )
            if (!dg.isDead) {
                val d = hypot(dg.x - player.x, dg.y - player.y)
                if (dg.state == DogState.CHASE || dg.state == DogState.LEAP_LUNGE) {
                    anyDogChasing = true
                    maxPursuit = 1f
                    if (d < 560f) maxProximity = max(maxProximity, ((1f - d / 560f).coerceIn(0f, 1f)).pow(1.1f))
                } else if (dg.state == DogState.KENNEL_WAIT && d < 360f) {
                    maxTension = max(maxTension, 0.45f)
                }
            }
        }
        player.adrenalineBoost = if (anyDogChasing) min(1f, player.adrenalineBoost + dt * 4f) else max(0f, player.adrenalineBoost - dt * 1.5f)

        // Stationary Guards (Zone 1 ONLY!)
        for (s in level.soldiers) {
            val wasAlert = s.state == SoldierState.ALERT
            for (ev in emittedSounds) s.hearSound(ev)
            if (alienVulnerable) {
                s.update(
                    dt, player, solids, audio,
                    onRadioBackup = { tx ->
                        progression.recordDetection(currentRoomId())
                        for (other in level.soldiers) {
                            if (other.id != s.id && abs(other.x - s.x) < 1200f) other.alertFromRadio(tx)
                        }
                        for (vr in level.voltRobots) if (abs(vr.x - s.x) < 1200f) vr.alertFromRadio(tx)
                        for (h in level.heavies) if (abs(h.x - s.x) < 1200f) h.alertFromRadio(tx)
                    },
                    onCapturePlayer = {
                        player.isCaptured = true
                        shakeAmt = 10f
                        audio.playSfx("capture_death", 0.95f)
                        audio.triggerDramaticSilence(0.90f)
                    },
                    onShootPlayer = { mx, my, tx, ty ->
                        tracerShots += TracerShot(mx, my, tx, ty)
                        player.isDead = true
                        shakeAmt = 14f
                        audio.playSfx("gunshot", 1.0f)
                        audio.playSfx("capture_death", 0.85f)
                        audio.triggerDramaticSilence(0.90f)
                        showToast("SHOT BY GUARD")
                    }
                )
            } else {
                // Guards keep standing watch and visibly pivot their lights toward lure pings!
                s.update(dt, dummySafePlayer, solids, audio, {}, {}, { _, _, _, _ -> })
            }
            if (!wasAlert && s.state == SoldierState.ALERT) {
                progression.recordDetection(currentRoomId())
            }
            if (!s.isDead) {
                val d = hypot(s.x - player.x, s.y - player.y)
                if (d < 680f) maxProximity = max(maxProximity, ((1f - d / 680f).coerceIn(0f, 1f)).pow(1.35f))
                if (d < 520f) maxTension = max(maxTension, (1f - d / 520f) * 0.7f + s.suspicion * 0.6f)
                if (s.state == SoldierState.ALERT) maxPursuit = 1f
            }
        }

        // Volt Robots (patrolling back & forth, electrocute alien, possessable!)
        for (vr in level.voltRobots) {
            if (vr.isPossessed) {
                if (vr.pendingStepDust) {
                    vr.pendingStepDust = false
                    atmosphere.emitFootDust(vr.x, vr.y, vr.facing, count = 3, heavy = false)
                }
                if (vr.pendingLandDust) {
                    vr.pendingLandDust = false
                    atmosphere.emitFootDust(vr.x, vr.y, 0f, count = 8, heavy = true)
                    shakeAmt = max(shakeAmt, 4.5f)
                }
                continue
            }
            val wasAlert = vr.state == SoldierState.ALERT
            for (ev in emittedSounds) vr.hearSound(ev)
            if (alienVulnerable) {
                vr.updateAI(
                    dt, player, solids, audio,
                    onRadioBackup = { tx ->
                        progression.recordDetection(currentRoomId())
                        for (other in level.voltRobots) {
                            if (other.id != vr.id && abs(other.x - vr.x) < 1000f) other.alertFromRadio(tx)
                        }
                        for (h in level.heavies) if (abs(h.x - vr.x) < 1000f) h.alertFromRadio(tx)
                    },
                    onZapPlayer = { mx, my, tx, ty ->
                        tracerShots += TracerShot(mx, my, tx, ty, r = 0.28f, g = 0.90f, b = 1.0f, maxAge = 0.36f)
                        player.isDead = true
                        shakeAmt = 15f
                        audio.playSfx("electric_arc", 1.0f)
                        audio.playSfx("capture_death", 0.88f)
                        audio.triggerDramaticSilence(0.90f)
                        showToast("ELECTROCUTED BY ROBOT")
                    }
                )
            } else {
                // While player is concentrating on a device or driving another robot, keep non-possessed
                // robots patrolling & responding to LURE pings cleanly (never killing the alien body!).
                if (!vr.isDead) {
                    if (vr.state == SoldierState.ALERT) vr.state = SoldierState.PATROL
                    vr.updateAI(dt, dummySafePlayer, solids, audio, {}, { _, _, _, _ -> })
                }
            }
            if (vr.pendingStepDust) {
                vr.pendingStepDust = false
                if (vr.x in (camX - 80f)..(camX + viewW + 80f)) {
                    atmosphere.emitFootDust(vr.x, vr.y, vr.facing, count = 2, heavy = false)
                }
            }
            if (vr.pendingLandDust) {
                vr.pendingLandDust = false
                atmosphere.emitFootDust(vr.x, vr.y, 0f, count = 7, heavy = true)
            }
            if (!wasAlert && vr.state == SoldierState.ALERT) {
                progression.recordDetection(currentRoomId())
            }
            if (!vr.isDead) {
                val d = hypot(vr.x - player.x, vr.y - player.y)
                if (d < 680f) maxProximity = max(maxProximity, ((1f - d / 680f).coerceIn(0f, 1f)).pow(1.30f))
                if (d < 520f) maxTension = max(maxTension, (1f - d / 520f) * 0.65f + vr.suspicion * 0.6f)
                if (vr.state == SoldierState.ALERT) maxPursuit = 1f
            }
        }
        updateRobotAmbientLife(dt)

        // Heavy Containment Enforcers
        for (h in level.heavies) {
            val wasAlert = h.state == SoldierState.ALERT
            for (ev in emittedSounds) h.hearSound(ev)
            if (alienVulnerable) {
                h.update(
                    dt, player, solids, audio,
                    onHeavyStep = { gain -> shakeAmt = max(shakeAmt, gain * 4.2f) },
                    onArcFire = { mx, my, tx, ty ->
                        tracerShots += TracerShot(mx, my, tx, ty, r = 0.42f, g = 0.90f, b = 1.0f, maxAge = 0.36f)
                        player.isDead = true
                        shakeAmt = 16f
                        audio.playSfx("electric_arc", 1.0f)
                        audio.playSfx("capture_death", 0.90f)
                        audio.triggerDramaticSilence(0.90f)
                        showToast("ARC-SHOCKED")
                    },
                    onCapture = {
                        player.isCaptured = true
                        shakeAmt = 12f
                        audio.playSfx("capture_death", 0.95f)
                        audio.triggerDramaticSilence(0.90f)
                    }
                )
            } else {
                h.update(dt, dummySafePlayer, solids, audio, {}, { _, _, _, _ -> }, {})
            }
            if (!wasAlert && h.state == SoldierState.ALERT) {
                progression.recordDetection(currentRoomId())
            }
            if (!h.isDead) {
                val d = hypot(h.x - player.x, h.y - player.y)
                if (d < 680f) maxProximity = max(maxProximity, ((1f - d / 680f).coerceIn(0f, 1f)).pow(1.2f))
                if (h.state == SoldierState.ALERT) maxPursuit = 1f
            }
        }

        // Witness check: if player is piloting a Volt Robot and just attacked/acted rogue,
        // ANY other living enemy with LOS immediately kills the robot and sends player back UNHARMED!
        val activeRogue = possessedRobot
        if (controlMode == ControlMode.ROBOT_POSSESS && activeRogue != null && !activeRogue.isDead && activeRogue.rogueExposedTimer > 0f) {
            checkRogueRobotWitnesses(activeRogue, solidsWithCrates)
        }

        dangerLevel += (max(maxTension, maxPursuit) - dangerLevel) * min(1f, dt * 4f)
        val outMix = ((camX + viewW * 0.5f - (level.exteriorStartX - 280f)) / 560f).coerceIn(0f, 1f)
        audio.updateDynamicMix(dt, maxTension, maxPursuit, maxProximity, outMix)

        // Checkpoints
        for (cp in level.checkpoints) {
            if (!cp.reached && abs(player.x - cp.x) < 52f) {
                cp.reached = true
                saveCheckpoint(cp.x, cp.y)
                showToast("CHECKPOINT")
            }
        }

        // Specimen Chambers encounter detection, release animation & Room 8 returning ally cameo!
        for (ch in level.chambers) {
            if (ch.releaseAnimTimer > 0f) ch.releaseAnimTimer = max(0f, ch.releaseAnimTimer - dt)
            if (!ch.encountered && abs(player.x - ch.x) < 230f && abs(player.y - ch.floorY) < 130f) {
                ch.encountered = true
                progression.markEncountered(ch.specimenId)
            }
        }
        val allyId = getForestAllySpecimenId()
        if (allyId != null && !allyCameoShown && player.x >= level.obsShift + 10620f) {
            allyCameoShown = true
            progression.markReEncountered(allyId)
            atmosphere.emitImpactSparks(level.obsShift + 10940f, level.floorY - 118f, count = 18)
            audio.playSfx("unlock_chime", 0.78f, 0.35f, 1.28f)
            // Rescued ally softly scrambles nearby forest drone/camera lock to help you escape!
            level.drones.firstOrNull { it.id == "drone_forest" }?.let {
                it.detectProgress = max(0f, it.detectProgress - 0.8f)
                it.redLockActive = false
            }
            level.cameras.firstOrNull { it.id == "cam_ext_tower2" }?.let {
                it.detectProgress = 0f
                it.redLockActive = false
            }
        }

        // Room transition & Ghost Performance tracking (never based on seconds invisible!)
        val curRoom = level.rooms.firstOrNull { player.x >= it.minX && player.x < it.maxX } ?: level.rooms.last()
        progression.currentRoomId = curRoom.id
        if (curRoom.number > lastSavedRoomIdx) {
            for (rNum in lastSavedRoomIdx until curRoom.number) {
                val doneRoom = level.rooms.firstOrNull { it.number == rNum } ?: continue
                recordBypassedInRoom(doneRoom)
                val ghostCleared = progression.completeRoom(doneRoom.id)
                if (ghostCleared) {
                    showToast("GHOST CLEAR · ${doneRoom.name.uppercase()}")
                }
            }
            lastSavedRoomIdx = curRoom.number
        }

        // Escape exit
        if (player.x >= level.exitX) {
            chapterFade = min(1f, chapterFade + dt * 0.65f)
            if (chapterFade >= 1f) {
                recordBypassedInRoom(level.rooms.last())
                progression.recordChapterComplete(level.rooms.size)
                gameJolt.pushProgressSilently()
                screenMode = ScreenMode.CHAPTER_COMPLETE
            }
        }

        val activeBlackouts = computeBlackoutZones()
        val camInBlackout = if (activeBlackouts.any { (camX + viewW * 0.5f) in it }) 1f else 0f
        blackoutMix += (camInBlackout - blackoutMix) * min(1f, dt * 3.8f)
        val targetBlurX = if (controlMode == ControlMode.ALIEN && abs(player.vx) > 215f) (player.vx / viewW) * 0.022f else if (shakeAmt > 6f) sin(timeSec * 45f) * 0.004f else 0f
        val targetBlurY = if (controlMode == ControlMode.ALIEN && abs(player.vy) > 360f) (-player.vy / viewH) * 0.016f else 0f
        motionBlurX += (targetBlurX - motionBlurX) * min(1f, dt * 10f)
        motionBlurY += (targetBlurY - motionBlurY) * min(1f, dt * 10f)
        atmosphere.update(dt, timeSec, camX, viewW, player.x, player.y, player.vx, level.soldiers, activeBlackouts)

        // Dynamic Camera: centers directly on controlled device OR possessed robot OR alien!
        val peekX = rJoyX * 145f
        val peekY = rJoyY * 65f
        if (controlMode == ControlMode.DEVICE_LINK) {
            if (linkPanActive) {
                val targetCamX = linkPanCamX.coerceIn(0f, max(0f, level.worldWidth - viewW))
                val targetCamY = linkPanCamY.coerceIn(55f, 195f)
                camX += (targetCamX - camX) * min(1f, dt * 16f)
                camY += (targetCamY - camY) * min(1f, dt * 16f)
            } else {
                val focus = currentLinkFocusPoint()
                val curDev = (currentLinkTarget() as? LinkTarget.Device)?.dev
                if (focus != null) {
                    val offsetX = if (curDev?.kind == DeviceKind.OBSERVATION_CONSOLE) {
                        155f + obsFocusBiasX * 0.50f
                    } else 0f
                    val targetCamX = (focus.first + offsetX - viewW * 0.50f).coerceIn(0f, max(0f, level.worldWidth - viewW))
                    val targetCamY = (focus.second - viewH * (if (curDev?.kind == DeviceKind.OBSERVATION_CONSOLE) 0.58f else 0.48f)).coerceIn(55f, 195f)
                    camX += (targetCamX - camX) * min(1f, dt * 6.8f)
                    camY += (targetCamY - camY) * min(1f, dt * 6.0f)
                }
            }
        } else if (controlMode == ControlMode.ROBOT_POSSESS && possessedRobot != null) {
            val vr = possessedRobot!!
            val targetCamX = (vr.x + vr.facing * 95f + peekX - viewW * 0.50f).coerceIn(0f, max(0f, level.worldWidth - viewW))
            val targetCamY = (vr.y + peekY - viewH * 0.72f).coerceIn(55f, 195f)
            camX += (targetCamX - camX) * min(1f, dt * 5.8f)
            camY += (targetCamY - camY) * min(1f, dt * 5.0f)
        } else if (controlMode == ControlMode.ALIEN) {
            val lookAhead = if (anyDogChasing) 168f else 120f
            val targetCamX = (player.x + player.facing * lookAhead + peekX - viewW * 0.44f).coerceIn(0f, max(0f, level.worldWidth - viewW))
            val targetCamY = (player.y + peekY - viewH * 0.74f).coerceIn(55f, 195f)
            camX += (targetCamX - camX) * min(1f, dt * (if (anyDogChasing) 5.8f else 4.5f))
            camY += (targetCamY - camY) * min(1f, dt * 4.0f)
        }
    }

    private fun currentLinkTarget(): LinkTarget? = linkTargets.getOrNull(linkIdx)

    private fun currentLinkFocusPoint(): Pair<Float, Float>? {
        return when (controlMode) {
            ControlMode.DEVICE_LINK -> currentLinkTarget()?.let { Pair(it.x, it.y) }
            ControlMode.ROBOT_POSSESS -> possessedRobot?.let { Pair(it.x, it.centerY()) }
            else -> null
        }
    }

    private fun refreshLinkTargets() {
        val prevKey = currentLinkTarget()?.let {
            when (it) {
                is LinkTarget.Device -> "d:${it.dev.id}"
                is LinkTarget.Robot -> "r:${it.robot.id}"
                is LinkTarget.Outlet -> "o:${it.outlet.id}"
            }
        }
        val list = mutableListOf<LinkTarget>()
        val px = player.centerX()
        val py = player.centerY()
        for (dev in level.devices) {
            if (dev.exploded) continue
            if ((dev.requireProximityToLink || dev.hideInGlobalLink) && !dev.isPlayerInRange(px, player.y)) continue
            if (hypot(dev.x - px, dev.y - py) <= linkRange) {
                list += LinkTarget.Device(dev)
            }
        }
        for (vr in level.voltRobots) {
            if (vr.isDead) continue
            if (hypot(vr.x - px, vr.centerY() - py) <= linkRange) {
                list += LinkTarget.Robot(vr)
            }
        }
        for (o in level.outlets) {
            if (hypot(o.x - px, o.y - py) <= linkRange) {
                list += LinkTarget.Outlet(o)
            }
        }
        list.sortBy { it.x }
        linkTargets = list
        if (list.isEmpty()) {
            linkIdx = 0
        } else {
            val found = if (prevKey != null) list.indexOfFirst {
                when (it) {
                    is LinkTarget.Device -> "d:${it.dev.id}" == prevKey
                    is LinkTarget.Robot -> "r:${it.robot.id}" == prevKey
                    is LinkTarget.Outlet -> "o:${it.outlet.id}" == prevKey
                }
            } else -1
            if (found >= 0) linkIdx = found
            else {
                // Default to nearest target to the alien!
                linkIdx = list.indices.minByOrNull { hypot(list[it].x - px, list[it].y - py) } ?: 0
            }
        }
    }

    private fun resetLinkPanState() {
        linkPanActive = false
        linkDragPointerId = -1
        linkDragMoved = false
        outOfRangeTimer = 0f
    }

    private fun outOfRangeTargets(): List<LinkTarget> {
        val inRangeKeys = linkTargets.mapTo(HashSet()) {
            when (it) {
                is LinkTarget.Device -> "d:${it.dev.id}"
                is LinkTarget.Robot -> "r:${it.robot.id}"
                is LinkTarget.Outlet -> "o:${it.outlet.id}"
            }
        }
        val list = mutableListOf<LinkTarget>()
        for (dev in level.devices) {
            if (dev.exploded) continue
            if ("d:${dev.id}" !in inRangeKeys) list += LinkTarget.Device(dev)
        }
        for (vr in level.voltRobots) {
            if (vr.isDead) continue
            if ("r:${vr.id}" !in inRangeKeys) list += LinkTarget.Robot(vr)
        }
        for (o in level.outlets) {
            if ("o:${o.id}" !in inRangeKeys) list += LinkTarget.Outlet(o)
        }
        return list
    }

    private fun enterLinkMode() {
        resetLinkPanState()
        refreshLinkTargets()
        // Prioritize nearby Observation Console directly when approached!
        val obsIdx = linkTargets.indexOfFirst {
            it is LinkTarget.Device && it.dev.kind == DeviceKind.OBSERVATION_CONSOLE && !it.dev.exploded && it.dev.isPlayerInRange(player.x, player.y)
        }
        if (obsIdx >= 0) linkIdx = obsIdx
        player.cancelAutoMove()
        player.grabbedCrateId = null
        player.vx = 0f
        if (player.camoAmount > 0f && player.camoEnergy < 0.999f) player.camoDepletedLock = true
        player.camoAmount = 0f
        player.isHidden = false
        controlMode = ControlMode.DEVICE_LINK
        linkCycleCooldown = 0.25f
        linkAutoReleaseTimer = 0f
        obsFocusBiasX = 0f
        obsFocusBiasTimer = 0f
        audio.playSfx("link_enter", 0.72f)
        if (linkTargets.isEmpty()) {
            linkPanActive = true
            linkPanCamX = camX
            linkPanCamY = camY
            showToast("OUT OF RANGE — DRAG TO SCAN")
            return
        }
        currentLinkFocusPoint()?.let { (fx, fy) ->
            triggerRefractionWave(player.centerX(), player.centerY(), strength = 0.72f, dur = 0.52f, r = 0.22f, g = 0.90f, b = 1.0f)
            possessBoltTargetX = fx; possessBoltTargetY = fy; possessBoltTimer = 0.42f
        }
        val linkDev = (currentLinkTarget() as? LinkTarget.Device)?.dev
        glitchSpike = max(glitchSpike, when {
            linkDev?.kind == DeviceKind.OBSERVATION_CONSOLE || linkDev?.kind == DeviceKind.BREAKER -> 0.48f
            currentLinkTarget() is LinkTarget.Robot -> 0.45f
            else -> 0.28f
        })
        showToast(if (obsIdx >= 0) "CONSOLE CONNECTED" else "NEURAL LINK ACTIVE")
    }

    private fun exitLinkMode() {
        if (controlMode == ControlMode.ROBOT_POSSESS) {
            ejectFromRobot(destroyed = false)
            return
        }
        if (controlMode == ControlMode.DEVICE_LINK) {
            for (dev in level.devices) {
                if (dev.unlocking) {
                    dev.unlocking = false
                    dev.unlockProgress = 0f
                }
            }
            unlockPulseAccum = 0f
            obsFocusBiasX = 0f
            obsFocusBiasTimer = 0f
            resetLinkPanState()
            controlMode = ControlMode.ALIEN
            linkAutoReleaseTimer = 0f
            audio.playSfx("link_exit", 0.65f)
        }
    }

    private fun ejectFromRobot(destroyed: Boolean) {
        val vr = possessedRobot
        if (vr != null) {
            if (destroyed) vr.destroy(audio) else vr.startReboot()
        }
        possessedRobot = null
        controlMode = ControlMode.ALIEN
        if (destroyed) {
            // Player returns to alien completely UNHARMED — only the robot dies!
            shakeAmt = max(shakeAmt, 12f)
            hitstopTimer = 0.06f
            showToast("ROBOT DESTROYED — SAFE RETURN")
        } else {
            audio.playSfx("link_exit", 0.65f)
            showToast("LINK RELEASED")
        }
    }

    private fun nextOutletInCircuit(from: ElectricalOutlet): ElectricalOutlet? {
        val group = level.outlets.filter { it.circuit == from.circuit }.sortedBy { it.x }
        if (group.size < 2) return null
        val i = group.indexOfFirst { it.id == from.id }
        return group[(i + 1) % group.size]
    }

    private fun beginOutletWarp(from: ElectricalOutlet, to: ElectricalOutlet) {
        if (from.id == to.id) return
        player.cancelAutoMove()
        player.grabbedCrateId = null
        player.vx = 0f
        player.vy = 0f
        warpFromOutlet = from
        warpToOutlet = to
        warpTimer = 0f
        from.flashTimer = 0.55f
        atmosphere.emitImpactSparks(from.x, from.y, count = 14)
        controlMode = ControlMode.OUTLET_WARP
        triggerRefractionWave(from.x, from.y, strength = 0.90f, dur = 0.56f, r = 0.26f, g = 0.92f, b = 1.0f)
        glitchSpike = max(glitchSpike, 0.38f)
        audio.playSfx("warp_zip", 0.90f)
        shakeAmt = max(shakeAmt, 4.5f)
    }

    private fun applyDevicePower(dev: ControllableDevice, off: Boolean) {
        dev.poweredOff = off
        for (lid in dev.targetLightIds) level.lights.firstOrNull { it.id == lid }?.enabled = !off
        for (lid in dev.backupLightIds) level.lights.firstOrNull { it.id == lid }?.enabled = off
        for (cid in dev.targetCameraIds) level.cameras.firstOrNull { it.id == cid }?.enabled = !off
        for (cid in dev.backupCameraIds) level.cameras.firstOrNull { it.id == cid }?.enabled = off
        for (did in dev.targetDroneIds) level.drones.firstOrNull { it.id == did }?.enabled = !off
        for (lid in dev.targetLaserIds) level.lasers.firstOrNull { it.id == lid }?.enabled = !off
        dev.blackoutTimer = if (off && dev.blackoutDurationSec > 0f) dev.blackoutDurationSec else 0f
        dev.switchId?.let { sid ->
            level.switches.firstOrNull { it.id == sid }?.let { it.activated = off }
        }
        atmosphere.emitImpactSparks(dev.x, dev.y, count = 14)
        glitchSpike = max(glitchSpike, if (off) 0.56f else 0.30f)
        triggerRefractionWave(dev.x, dev.y, strength = 0.58f, dur = 0.46f, r = if (off) 1.0f else 0.30f, g = if (off) 0.36f else 0.92f, b = if (off) 0.20f else 1.0f)
        if (off) {
            progression.recordNeutralization("dev_${dev.id}", NeutralizationKind.DISABLED)
        }
    }

    private fun unlockDeviceDoors(dev: ControllableDevice) {
        var openedAny = false
        for (did in dev.targetDoorIds) {
            level.doors.firstOrNull { it.id == did }?.let { d ->
                if (d.locked || !d.isOpen) {
                    d.locked = false
                    d.isOpen = true
                    openedAny = true
                }
            }
        }
        dev.unlockDone = true
        if (openedAny) {
            audio.playSfx("unlock_chime", 0.90f)
            audio.playSfx("door_hydraulic", 0.85f)
            shakeAmt = max(shakeAmt, 4.0f)
            showToast("DOOR UNLOCKED")
        }
    }

    private fun emitLureFrom(x: Float, y: Float, dev: ControllableDevice? = null) {
        if (dev != null) {
            if (!dev.canLure || dev.lureCooldown > 0f) return
            dev.lureCooldown = 1.6f
            dev.lureRingTimer = 1.05f
        }
        val spk = dev?.lureSpeakerId?.let { sid -> level.speakers.firstOrNull { it.id == sid } }
        val sx = spk?.x ?: x
        val sy = spk?.y ?: y
        val radius = spk?.soundRadius ?: 620f
        val ev = SoundEvent(sx, sy, radius, 1.0f)
        for (s in level.soldiers) s.hearSound(ev)
        for (vr in level.voltRobots) vr.hearSound(ev)
        for (h in level.heavies) h.hearSound(ev)
        for (dg in level.dogs) dg.hearSound(ev, audio, player.x, player.y)
        val pan = ((sx - camX - viewW * 0.5f) / 480f).coerceIn(-1f, 1f)
        if (spk != null) {
            spk.ringTimer = 1.65f
            spk.activeFlash = 2.4f
            obsFocusBiasX = spk.x - dev.x
            obsFocusBiasTimer = 1.35f
            audio.playSfx("alarm_distant", 0.88f, pan, 1.24f)
            audio.playSfx("lure_ping", 0.82f, pan, 1.10f)
            showToast("ALARM SPEAKER ACTIVE")
        } else {
            audio.playSfx("lure_ping", 0.90f, pan)
            showToast("LURE PING SENT")
        }
    }

    private fun applyBlastDamage(bx: Float, by: Float, radius: Float, emittedSounds: MutableList<SoundEvent>) {
        explosions += ExplosionFX(bx, by, age = 0f, maxAge = 0.65f, radius = radius)
        atmosphere.emitImpactSparks(bx, by, count = 32)
        audio.playSfx("explosion", 1.0f)
        shakeAmt = max(shakeAmt, 18f)
        hitstopTimer = 0.06f
        closeCallFlash = 0.72f
        glitchSpike = max(glitchSpike, 0.88f)
        triggerRefractionWave(bx, by, strength = 0.95f, dur = 0.58f, r = 1.0f, g = 0.56f, b = 0.22f)
        val blastSound = SoundEvent(bx, by, 1350f, 1.0f)
        emittedSounds += blastSound
        for (s in level.soldiers) s.hearSound(blastSound)
        for (vr in level.voltRobots) vr.hearSound(blastSound)
        for (h in level.heavies) h.hearSound(blastSound)

        var kills = 0
        for (s in level.soldiers) {
            if (!s.isDead && hypot(s.x - bx, (s.y - 72f) - by) <= radius) { s.kill(); progression.recordNeutralization(s.id, NeutralizationKind.DEFEATED); kills++ }
        }
        for (vr in level.voltRobots) {
            if (!vr.isDead && hypot(vr.x - bx, vr.centerY() - by) <= radius) {
                vr.destroy(null)
                progression.recordNeutralization(vr.id, NeutralizationKind.DEFEATED)
                if (possessedRobot?.id == vr.id) ejectFromRobot(destroyed = true)
                kills++
            }
        }
        for (h in level.heavies) {
            if (!h.isDead && hypot(h.x - bx, (h.y - 90f) - by) <= radius) { h.kill(); progression.recordNeutralization(h.id, NeutralizationKind.DEFEATED); kills++ }
        }
        for (dg in level.dogs) {
            if (!dg.isDead && hypot(dg.x - bx, (dg.y - 32f) - by) <= radius) { dg.kill(); progression.recordNeutralization(dg.id, NeutralizationKind.DEFEATED); kills++ }
        }
        for (dr in level.drones) {
            if (!dr.destroyed && hypot(dr.x - bx, dr.y - by) <= radius) { dr.destroyed = true; dr.light.enabled = false; progression.recordNeutralization(dr.id, NeutralizationKind.DEFEATED); kills++ }
        }
        for (c in level.cameras) {
            if (!c.destroyed && hypot(c.x - bx, c.y - by) <= radius) { c.destroyed = true; c.light.enabled = false; progression.recordNeutralization(c.id, NeutralizationKind.DEFEATED) }
        }
        if (kills > 0) showToast("BOOM — $kills NEUTRALIZED")
        else showToast("OVERHEATED & EXPLODED")
    }

    private fun detonateDevice(dev: ControllableDevice, emittedSounds: MutableList<SoundEvent>) {
        if (dev.exploded) return
        dev.exploded = true
        dev.overheating = false
        dev.unlocking = false
        dev.blackoutTimer = 0f
        applyDevicePower(dev, off = true)
        if (dev.kind == DeviceKind.OBSERVATION_CONSOLE) {
            level.lights.firstOrNull { it.id == "l_obs_console" }?.enabled = false
        }
        for (cid in dev.targetCameraIds) level.cameras.firstOrNull { it.id == cid }?.let { it.destroyed = true; it.light.enabled = false }
        for (did in dev.targetDroneIds) level.drones.firstOrNull { it.id == did }?.let { it.destroyed = true; it.light.enabled = false }
        // Blowing a door-lock relay or console pops the magnetic lock open on power surge (prevents softlocks!)
        val surgeOpened = dev.targetDoorIds.isNotEmpty()
        if (surgeOpened) {
            unlockDeviceDoors(dev)
        }
        applyBlastDamage(dev.x, dev.y, 215f, emittedSounds)
        if (surgeOpened && dev.kind == DeviceKind.OBSERVATION_CONSOLE) {
            showToast("SURGE — DOOR RELEASED!")
        }
        if (controlMode == ControlMode.DEVICE_LINK && (currentLinkTarget() as? LinkTarget.Device)?.dev?.id == dev.id) {
            linkAutoReleaseTimer = 0.65f
        }
    }

    private fun detonateRobot(vr: VoltRobotAI, emittedSounds: MutableList<SoundEvent>) {
        if (vr.isDead) return
        val wasPossessed = (possessedRobot?.id == vr.id)
        vr.destroy(null)
        applyBlastDamage(vr.x, vr.centerY(), 205f, emittedSounds)
        if (wasPossessed) {
            possessedRobot = null
            controlMode = ControlMode.ALIEN
            showToast("ROBOT DETONATED — SAFE")
        } else if (controlMode == ControlMode.DEVICE_LINK && (currentLinkTarget() as? LinkTarget.Robot)?.robot?.id == vr.id) {
            linkAutoReleaseTimer = 0.55f
        }
    }

    private fun triggerLinkLure() {
        when (val t = currentLinkTarget()) {
            is LinkTarget.Device -> emitLureFrom(t.dev.x, t.dev.y, t.dev)
            is LinkTarget.Robot -> emitLureFrom(t.robot.x, t.robot.centerY(), null)
            else -> {}
        }
    }

    private fun triggerLinkTogglePower() {
        when (val t = currentLinkTarget()) {
            is LinkTarget.Device -> {
                if (!t.dev.canShutdown) return
                val nextOff = !t.dev.poweredOff
                applyDevicePower(t.dev, nextOff)
                audio.playSfx("switch_throw", 0.78f)
                showToast(
                    when {
                        t.dev.kind == DeviceKind.OBSERVATION_CONSOLE && nextOff -> "BLACKOUT — BACKUP ACTIVE"
                        nextOff -> "DEVICE SHUT DOWN"
                        else -> "POWER RESTORED"
                    }
                )
            }
            is LinkTarget.Robot -> {
                t.robot.startReboot()
                t.robot.rebootTimer = 5.5f
                progression.recordNeutralization("volt_off_${t.robot.id}", NeutralizationKind.DISABLED)
                audio.playSfx("switch_throw", 0.78f)
                showToast("ROBOT POWERED DOWN")
            }
            else -> {}
        }
    }

    private fun triggerLinkOverheat() {
        when (val t = currentLinkTarget()) {
            is LinkTarget.Device -> {
                if (!t.dev.canExplode) return
                t.dev.overheating = true
                t.dev.overheatTimer = 0f
                glitchSpike = max(glitchSpike, 0.52f)
                audio.playSfx("overheat_warn", 0.92f)
                showToast("OVERHEATING...")
            }
            is LinkTarget.Robot -> {
                if (t.robot.isDead || t.robot.overheating) return
                t.robot.overheating = true
                t.robot.overheatTimer = 0f
                glitchSpike = max(glitchSpike, 0.58f)
                audio.playSfx("overheat_warn", 0.92f)
                showToast("ROBOT OVERHEATING...")
            }
            else -> {}
        }
    }

    private fun triggerLinkPrimaryAction(emittedSounds: MutableList<SoundEvent>) {
        when (val t = currentLinkTarget()) {
            is LinkTarget.Device -> {
                if (t.dev.canUnlock) {
                    if (t.dev.unlockDurationSec > 0f) {
                        if (!t.dev.unlocking) {
                            t.dev.unlocking = true
                            unlockPulseAccum = 0f
                            audio.playSfx("switch_throw", 0.55f, 0f, 1.35f)
                            showToast("UNLOCKING DOOR...")
                        }
                    } else {
                        unlockDeviceDoors(t.dev)
                    }
                }
                // Cameras, drones, and relays have no primary unlock/become action —
                // LURE always stays consistently on X / □ instead of shifting onto A / ✕!
            }
            is LinkTarget.Robot -> {
                if (!t.robot.isDead) {
                    possessedRobot = t.robot
                    t.robot.isPossessed = true
                    t.robot.rebootTimer = 0f
                    t.robot.rogueExposedTimer = 0f
                    progression.recordNeutralization("volt_hijack_${t.robot.id}", NeutralizationKind.HIJACKED)
                    if (player.camoAmount > 0f && player.camoEnergy < 0.999f) player.camoDepletedLock = true
                    player.camoAmount = 0f
                    player.isHidden = false
                    controlMode = ControlMode.ROBOT_POSSESS
                    triggerRefractionWave(t.robot.x, t.robot.centerY(), strength = 0.78f, dur = 0.55f, r = 0.24f, g = 0.98f, b = 0.86f)
                    glitchSpike = max(glitchSpike, 0.65f)
                    possessBoltTargetX = t.robot.x; possessBoltTargetY = t.robot.centerY(); possessBoltTimer = 0.40f
                    audio.playSfx("link_enter", 0.85f, 0f, 1.18f)
                    showToast("PILOTING VOLT-MK3")
                }
            }
            is LinkTarget.Outlet -> {
                val src = level.outlets.firstOrNull { hypot(player.x - it.x, (player.y - 32f) - it.y) <= 130f }
                if (src == null) {
                    showToast("STAND NEAR AN OUTLET")
                } else if (src.id == t.outlet.id) {
                    nextOutletInCircuit(src)?.let { beginOutletWarp(src, it) }
                } else {
                    beginOutletWarp(src, t.outlet)
                }
            }
            null -> {}
        }
    }

    private fun performPossessedRobotZap(vr: VoltRobotAI, solids: List<Rect2D>, emittedSounds: MutableList<SoundEvent>) {
        if (!vr.triggerRogueZap()) return
        val mx = vr.muzzleX()
        val my = vr.muzzleY()
        val range = 245f
        val endDefaultX = mx + vr.facing * range
        var hitX = endDefaultX
        var hitY = my
        var hitSomething = false

        emittedSounds += SoundEvent(mx, my, 420f, 0.90f)
        audio.playSfx("electric_arc", 0.95f)
        shakeAmt = max(shakeAmt, 7.5f)
        atmosphere.emitImpactSparks(mx, my, count = 10)

        fun inArc(tx: Float, ty: Float): Boolean {
            val dx = tx - mx
            val dy = ty - my
            return (dx * vr.facing) in -10f..range && abs(dy) <= 135f &&
                Raycast2D.hasLineOfSight(mx, my, tx, ty, solids)
        }

        // Electrocute any enemy in front of the Tesla prongs!
        for (s in level.soldiers) {
            if (!s.isDead && inArc(s.x, s.y - 72f)) {
                s.kill(); progression.recordNeutralization(s.id, NeutralizationKind.DEFEATED); hitX = s.x; hitY = s.y - 72f; hitSomething = true; break
            }
        }
        if (!hitSomething) {
            for (other in level.voltRobots) {
                if (other.id != vr.id && !other.isDead && inArc(other.x, other.centerY())) {
                    other.destroy(null); progression.recordNeutralization(other.id, NeutralizationKind.DEFEATED); hitX = other.x; hitY = other.centerY(); hitSomething = true; break
                }
            }
        }
        if (!hitSomething) {
            for (h in level.heavies) {
                if (!h.isDead && inArc(h.x, h.y - 90f)) {
                    h.kill(); progression.recordNeutralization(h.id, NeutralizationKind.DEFEATED); hitX = h.x; hitY = h.y - 90f; hitSomething = true; break
                }
            }
        }
        if (!hitSomething) {
            for (dg in level.dogs) {
                if (!dg.isDead && inArc(dg.x, dg.y - 34f)) {
                    dg.kill(); progression.recordNeutralization(dg.id, NeutralizationKind.DEFEATED); hitX = dg.x; hitY = dg.y - 34f; hitSomething = true; break
                }
            }
        }
        if (!hitSomething) {
            for (dr in level.drones) {
                if (!dr.destroyed && inArc(dr.x, dr.y)) {
                    dr.destroyed = true; dr.light.enabled = false; progression.recordNeutralization(dr.id, NeutralizationKind.DEFEATED); hitX = dr.x; hitY = dr.y; hitSomething = true; break
                }
            }
        }
        tracerShots += TracerShot(mx, my, hitX, hitY, r = 0.28f, g = 0.94f, b = 1.0f, maxAge = 0.30f)
        if (hitSomething) {
            atmosphere.emitImpactSparks(hitX, hitY, count = 18)
            showToast("TARGET ELECTROCUTED")
        }
        // Immediately check if another surviving enemy witnessed this rogue attack!
        checkRogueRobotWitnesses(vr, solids)
    }

    private fun checkRogueRobotWitnesses(rogue: VoltRobotAI, solids: List<Rect2D>) {
        if (rogue.isDead || rogue.rogueExposedTimer <= 0f) return
        val onKill: (Float, Float, Float, Float, Float, VoltRobotAI) -> Unit = { wx, wy, cr, cg, cb, target ->
            tracerShots += TracerShot(wx, wy, target.centerX(), target.centerY(), r = cr, g = cg, b = cb, maxAge = 0.36f)
            atmosphere.emitImpactSparks(target.centerX(), target.centerY(), count = 24)
            explosions += ExplosionFX(target.centerX(), target.centerY(), age = 0f, maxAge = 0.42f, radius = 92f)
            ejectFromRobot(destroyed = true)
        }
        for (s in level.soldiers) {
            if (s.checkWitnessRogueRobot(rogue, solids, audio) { wx, wy, r ->
                    audio.playSfx("gunshot", 0.95f)
                    onKill(wx, wy, 1.0f, 0.78f, 0.36f, r)
                }) return
        }
        for (other in level.voltRobots) {
            if (other.checkWitnessRogueRobot(rogue, solids, audio) { wx, wy, r ->
                    audio.playSfx("electric_arc", 0.95f)
                    onKill(wx, wy, 0.28f, 0.92f, 1.0f, r)
                }) return
        }
        for (h in level.heavies) {
            if (h.checkWitnessRogueRobot(rogue, solids, audio) { wx, wy, r ->
                    audio.playSfx("electric_arc", 1.0f)
                    onKill(wx, wy, 0.42f, 0.90f, 1.0f, r)
                }) return
        }
        for (dr in level.drones) {
            if (dr.checkWitnessRogueRobot(rogue, solids, audio) { wx, wy, r ->
                    audio.playSfx("electric_arc", 0.90f)
                    onKill(wx, wy, 1.0f, 0.36f, 0.26f, r)
                }) return
        }
        for (c in level.cameras) {
            if (c.checkWitnessRogueRobot(rogue, solids, audio) { wx, wy, r ->
                    audio.playSfx("electric_arc", 0.85f)
                    onKill(wx, wy, 1.0f, 0.26f, 0.22f, r)
                }) return
        }
    }

    /**
     * Subtle ambient robot communication ("Abe's Exoddus"-style muffled vocoder murmurs,
     * sparse call-and-response between nearby units, and occasional Tesla prong micro-sparks).
     * Audio only — zero visual text or speech icons.
     */
    private fun updateRobotAmbientLife(dt: Float) {
        robotChatterCooldown = max(0f, robotChatterCooldown - dt)
        robotChatterTimer -= dt
        robotArcTimer -= dt

        val listenerX = if (controlMode == ControlMode.ROBOT_POSSESS && possessedRobot != null) possessedRobot!!.x else player.x
        val listenerY = if (controlMode == ControlMode.ROBOT_POSSESS && possessedRobot != null) possessedRobot!!.y else player.y

        // Subtle live electric static crackles on patrolling robot prongs so they feel genuinely powered
        if (robotArcTimer <= 0f) {
            robotArcTimer = 1.4f + ((timeSec * 3.7f) % 1.8f)
            val visRobots = level.voltRobots.filter { !it.isDead && it.rebootTimer <= 0f && abs(it.x - listenerX) < 650f }
            if (visRobots.isNotEmpty()) {
                val pick = visRobots[((timeSec * 11f).toInt().and(0x7FFFFFFF)) % visRobots.size]
                atmosphere.emitMicroArc(pick.muzzleX(), pick.muzzleY())
            }
        }

        // Scheduled sibling ACK reply ("roger") ~1s after an ambient robot call
        val replyId = pendingReplyRobotId
        if (replyId != null) {
            pendingReplyTimer -= dt
            if (pendingReplyTimer <= 0f) {
                pendingReplyRobotId = null
                val replier = level.voltRobots.firstOrNull {
                    it.id == replyId && !it.isDead && !it.isPossessed && it.rebootTimer <= 0f
                }
                if (replier != null) {
                    val d = hypot(replier.x - listenerX, replier.y - listenerY)
                    if (d < 860f) {
                        val atten = (1f - d / 860f).coerceIn(0f, 1f).pow(1.4f)
                        val pan = ((replier.x - listenerX) / 480f).coerceIn(-1f, 1f)
                        audio.playSfx("robot_chatter_ack", 0.42f * atten, pan, replier.voicePitchOffset)
                    }
                }
            }
        }

        // Occasional sparse query murmur when a robot becomes suspicious or hears a lure/sound
        for (vr in level.voltRobots) {
            if (!vr.pendingQueryChatter) continue
            vr.pendingQueryChatter = false
            if (vr.isDead || vr.isPossessed || vr.rebootTimer > 0f || robotChatterCooldown > 0f) continue
            val d = hypot(vr.x - listenerX, vr.y - listenerY)
            if (d < 820f) {
                val atten = (1f - d / 820f).coerceIn(0f, 1f).pow(1.35f)
                val pan = ((vr.x - listenerX) / 480f).coerceIn(-1f, 1f)
                audio.playSfx("robot_chatter_query", 0.48f * atten, pan, vr.voicePitchOffset)
                robotChatterCooldown = 7.5f
                robotChatterTimer = max(robotChatterTimer, 9.5f)
                break
            }
        }

        // Sparse calm ambient chatter ("all clear" feel — every 10.5..18.5s when a robot is nearby)
        if (robotChatterTimer <= 0f && robotChatterCooldown <= 0f) {
            val candidates = level.voltRobots.filter {
                !it.isDead && !it.isPossessed && it.rebootTimer <= 0f &&
                    (it.state == SoldierState.PATROL || it.state == SoldierState.IDLE) &&
                    hypot(it.x - listenerX, it.y - listenerY) < 820f
            }
            if (candidates.isNotEmpty()) {
                val speaker = candidates[((timeSec * 7.3f).toInt().and(0x7FFFFFFF)) % candidates.size]
                val d = hypot(speaker.x - listenerX, speaker.y - listenerY)
                val atten = (1f - d / 820f).coerceIn(0f, 1f).pow(1.4f)
                val pan = ((speaker.x - listenerX) / 480f).coerceIn(-1f, 1f)
                audio.playSfx("robot_chatter_idle", 0.44f * atten, pan, speaker.voicePitchOffset)
                robotChatterCooldown = 9.0f
                robotChatterTimer = 10.5f + ((sin(timeSec * 13.7f) * 0.5f + 0.5f) * 8.0f)

                // ~55% chance a nearby sibling robot gives a quiet brief ACK chirp
                val sibling = candidates.firstOrNull { it.id != speaker.id && abs(it.x - speaker.x) < 580f }
                if (sibling != null && ((timeSec * 19.1f).toInt() and 1) == 0) {
                    pendingReplyRobotId = sibling.id
                    pendingReplyTimer = 0.90f + ((sin(timeSec * 5.3f) * 0.5f + 0.5f) * 0.45f)
                }
            } else {
                robotChatterTimer = 3.5f
            }
        }
    }

    private fun triggerSwitch(sw: ElectricalSwitch, emittedSounds: MutableList<SoundEvent>) {
        sw.activated = !sw.activated
        shakeAmt = 4.5f
        glitchSpike = max(glitchSpike, 0.44f)
        atmosphere.emitImpactSparks(sw.x, sw.y - 36f, count = 16)
        triggerRefractionWave(sw.x, sw.y - 36f, strength = 0.55f, dur = 0.48f, r = if (sw.activated) 1.0f else 0.30f, g = if (sw.activated) 0.34f else 0.92f, b = if (sw.activated) 0.18f else 1.0f)
        audio.playSfx("switch_throw", 0.9f)
        emittedSounds += SoundEvent(sw.x, sw.y, 320f, 0.75f)
        for (lid in sw.targetLightIds) level.lights.firstOrNull { it.id == lid }?.enabled = !sw.activated
        for (cid in sw.targetCameraIds) level.cameras.firstOrNull { it.id == cid }?.enabled = !sw.activated
        for (lid in sw.targetLaserIds) level.lasers.firstOrNull { it.id == lid }?.enabled = !sw.activated
        if (sw.activated) {
            progression.recordNeutralization("sw_${sw.id}", NeutralizationKind.DISABLED)
        }
        sw.targetDoorId?.let { did ->
            val door = level.doors.firstOrNull { it.id == did }
            if (door != null && !door.isOpen) {
                door.locked = false
                door.isOpen = true
                audio.playSfx("unlock_chime", 0.85f)
                audio.playSfx("door_hydraulic", 0.85f)
                showToast("BULKHEAD UNLOCKED")
            }
        }
    }

    private fun renderWorld(cX: Float, cY: Float) {
        val tm = renderer.textures

        // 1. Far Parallax (Bunker Superstructure vs. Stormy Night Sky, Peaks, Cooling Towers & Pine Forest!)
        val outsideBlend = ((cX + viewW * 0.5f - (level.exteriorStartX - 300f)) / 500f).coerceIn(0f, 1f)
        if (outsideBlend < 0.99f) {
            val farTex = tm.getPair("bg_facility_far")
            val farU = (cX * 0.00032f)
            renderer.drawSprite(farTex, cX, cY, viewW, viewH, farU, 0f, farU + 1.1f, 1f, tintR = 0.72f, tintG = 0.80f, tintB = 0.86f)
        }
        if (cX + viewW > level.exteriorStartX - 180f) {
            val extLeft = max(cX, level.exteriorStartX)
            val extW = (cX + viewW) - extLeft
            if (extW > 0f) {
                val skyTex = tm.getPair("ext_sky_horizon")
                val skyU = (extLeft * 0.00014f)
                val skySpan = (extW / viewW) * 0.92f
                renderer.drawSprite(skyTex, extLeft, cY - 24f, extW, viewH + 44f, skyU, 0f, skyU + skySpan, 1f, tintR = 1.0f, tintG = 1.0f, tintB = 1.0f)

                val forestTex = tm.getPair("ext_forest_mid")
                val forU = (extLeft * 0.00038f)
                val forSpan = (extW / viewW) * 1.10f
                renderer.drawSprite(forestTex, extLeft, cY + 18f, extW, viewH + 16f, forU, 0f, forU + forSpan, 1f, tintR = 0.92f, tintG = 0.98f, tintB = 1.0f)
            }
        }

        // 2. Concrete Facility Back Wall (stops cleanly at exteriorStartX!)
        val wallTex = tm.getPair("wall_concrete")
        val tileW = 460f
        val startTile = floor(cX / tileW).toInt()
        val endTile = ceil(min(cX + viewW, level.exteriorStartX) / tileW).toInt()
        for (ti in startTile..endTile) {
            val wx = ti * tileW
            if (wx >= level.exteriorStartX) continue
            val drawW = min(tileW, level.exteriorStartX - wx)
            renderer.drawSprite(wallTex, wx, level.ceilingY, drawW, level.floorY - level.ceilingY + 140f, 0f, 0f, drawW / tileW, 1f, tintR = 0.84f, tintG = 0.89f, tintB = 0.94f)
        }

        // 3. Back-wall props (observation windows framed cleanly with steel pilasters & sills!)
        for (p in level.props) {
            if (p.layer != -1) continue
            if (p.x + p.w < cX - 80f || p.x > cX + viewW + 80f) continue
            val tr = if (p.texKey == "wall_lab_window") 0.72f else 1.0f
            val tg = if (p.texKey == "wall_lab_window") 0.78f else 1.0f
            val tb = if (p.texKey == "wall_lab_window") 0.83f else 1.0f
            renderer.drawSprite(tm.getPair(p.texKey), p.x, p.y, p.w, p.h, tintR = tr, tintG = tg, tintB = tb)
            if (p.texKey == "wall_lab_window" && p.x in 1250f..2400f) {
                // Architectural steel trim concealing tile seams around Observation Chamber glass bays
                renderer.drawSolidRect(p.x - 4f, p.y - 4f, 10f, p.h + 8f, 0.14f, 0.17f, 0.20f)
                renderer.drawSolidRect(p.x + p.w - 6f, p.y - 4f, 10f, p.h + 8f, 0.14f, 0.17f, 0.20f)
                renderer.drawSolidRect(p.x - 6f, p.y + p.h - 4f, p.w + 12f, 9f, 0.18f, 0.21f, 0.25f)
                renderer.drawSolidRect(p.x - 6f, p.y - 4f, p.w + 12f, 6f, 0.16f, 0.19f, 0.22f)
                renderer.drawSolidRect(p.x - 6f, p.y + p.h - 4f, p.w + 12f, 1.5f, 0.36f, 0.42f, 0.48f)
            }
        }

        // 3b. Indoor Architectural Depth: Steel Pilasters, Overhead Conduit Pipes, Baseboard Trim & Spinning Wall Fans
        if (cX < level.exteriorStartX) {
            val indoorEnd = min(cX + viewW + 40f, level.exteriorStartX)
            val indoorStart = max(0f, cX - 40f)
            // Continuous ceiling utility conduit pipes & brackets
            renderer.drawSolidRect(indoorStart, level.ceilingY + 12f, indoorEnd - indoorStart, 6f, 0.14f, 0.17f, 0.20f)
            renderer.drawSolidRect(indoorStart, level.ceilingY + 12f, indoorEnd - indoorStart, 1.6f, 0.34f, 0.40f, 0.45f)
            renderer.drawSolidRect(indoorStart, level.ceilingY + 24f, indoorEnd - indoorStart, 4f, 0.12f, 0.15f, 0.18f)
            // Subtle floor baseboard steel kickplate trim along interior walls
            renderer.drawSolidRect(indoorStart, level.floorY - 12f, indoorEnd - indoorStart, 12f, 0.11f, 0.13f, 0.15f)
            renderer.drawSolidRect(indoorStart, level.floorY - 12f, indoorEnd - indoorStart, 1.5f, 0.28f, 0.34f, 0.38f)
            // Structural vertical steel I-beam pilasters every 360px
            val pilStart = (floor(indoorStart / 360f).toInt() * 360f).coerceAtLeast(30f)
            var px = pilStart
            while (px < indoorEnd) {
                renderer.drawSolidRect(px - 10f, level.ceilingY, 20f, level.floorY - level.ceilingY, 0.11f, 0.13f, 0.16f)
                renderer.drawSolidRect(px - 7f, level.ceilingY, 3f, level.floorY - level.ceilingY, 0.26f, 0.31f, 0.36f, 0.85f)
                renderer.drawSolidRect(px + 6f, level.ceilingY, 3f, level.floorY - level.ceilingY, 0.06f, 0.08f, 0.10f)
                // Ceiling gusset clamp & baseboard plinth
                renderer.drawSolidRect(px - 14f, level.ceilingY, 28f, 34f, 0.15f, 0.18f, 0.21f)
                renderer.drawSolidRect(px - 14f, level.floorY - 22f, 28f, 22f, 0.15f, 0.18f, 0.21f)
                px += 360f
            }
            atmosphere.renderBackWallDetails(renderer, cX, viewW, timeSec, computeBlackoutZones())
        }

        // 4. Solid Architectural Floors / Ceilings / Support Backing (drawn BEFORE detailed doors & shutters!)
        for (s in level.staticSolids) {
            if (s.right < cX - 40f || s.left > cX + viewW + 40f) continue
            if (s.isOneWay) {
                if (s.top < level.floorY - 10f) {
                    val legH = level.floorY - s.bottom
                    renderer.drawSolidRect(s.left + 10f, s.bottom, 8f, legH, 0.16f, 0.19f, 0.22f)
                    renderer.drawSolidRect(s.left + 11f, s.bottom, 2f, legH, 0.36f, 0.40f, 0.44f)
                    renderer.drawSolidRect(s.right - 18f, s.bottom, 8f, legH, 0.16f, 0.19f, 0.22f)
                    renderer.drawSolidRect(s.right - 17f, s.bottom, 2f, legH, 0.36f, 0.40f, 0.44f)
                }
                renderer.drawSolidRect(s.left, s.top, s.w, 4.5f, 0.46f, 0.52f, 0.56f)
                renderer.drawSolidRect(s.left, s.top + 4.5f, s.w, s.h - 4.5f, 0.14f, 0.17f, 0.20f)
                continue
            }
            val isMainFloor = abs(s.top - level.floorY) < 4f && s.w > 300f
            if (isMainFloor) {
                renderer.drawSolidRect(s.left, s.top, s.w, s.h, 0.10f, 0.12f, 0.14f)
                renderer.drawSolidRect(s.left, s.top, s.w, 5f, 0.36f, 0.42f, 0.46f)
                renderer.drawSolidRect(s.left, s.top + 5f, s.w, 9f, 0.17f, 0.20f, 0.23f)
                val visStart = floor(max(s.left, cX) / 120f).toInt() * 120f
                val visEnd = min(s.right, cX + viewW)
                var sx = visStart
                while (sx <= visEnd) {
                    if (sx >= level.exteriorStartX) {
                        renderer.drawSolidRect(sx, s.top + 18f, 44f, 3.5f, 0.36f, 0.34f, 0.24f, 0.45f)
                    } else {
                        renderer.drawSolidRect(sx, s.top + 5f, 2f, 46f, 0.06f, 0.07f, 0.09f)
                    }
                    sx += 120f
                }
            } else {
                renderer.drawSolidRect(s.left, s.top, s.w, s.h, 0.08f, 0.10f, 0.12f)
                renderer.drawSolidRect(s.left, s.bottom - 4f, s.w, 4f, 0.22f, 0.26f, 0.30f)
            }
        }

        // 5. Midground Props (renders cleanly ON TOP of bulkhead backing solids!)
        val obsConsoleDev = level.devices.firstOrNull { it.id == "dev_obs_console" }
        for (p in level.props) {
            if (p.layer != 0) continue
            if (p.x + p.w < cX - 80f || p.x > cX + viewW + 80f) continue
            val isObsConsoleProp = p.texKey == "lab_console" && p.x in 1400f..1450f && obsConsoleDev != null
            if (isObsConsoleProp) {
                val jx = if (obsConsoleDev.overheating) sin(timeSec * 68f) * 3.2f else 0f
                val tr = when { obsConsoleDev.exploded -> 0.24f; obsConsoleDev.overheating -> 1.42f; obsConsoleDev.poweredOff -> 0.68f; else -> 1.0f }
                val tg = when { obsConsoleDev.exploded -> 0.22f; obsConsoleDev.overheating -> 0.58f; obsConsoleDev.poweredOff -> 0.72f; else -> 1.0f }
                val tb = when { obsConsoleDev.exploded -> 0.22f; obsConsoleDev.overheating -> 0.32f; obsConsoleDev.poweredOff -> 0.80f; else -> 1.0f }
                renderer.drawSprite(tm.getPair(p.texKey), p.x + jx, p.y, p.w, p.h, tintR = tr, tintG = tg, tintB = tb)
                if (!obsConsoleDev.exploded) {
                    val pulse = 0.72f + 0.28f * sin(timeSec * (if (obsConsoleDev.overheating) 28f else if (obsConsoleDev.unlocking) 12f else 3.2f))
                    val (sr, sg, sb, sm) = when {
                        obsConsoleDev.overheating -> arrayOf(1.0f, 0.26f, 0.12f, 2.0f * pulse)
                        obsConsoleDev.unlocking -> arrayOf(0.24f, 0.96f, 0.66f, 1.55f * pulse)
                        obsConsoleDev.poweredOff -> arrayOf(1.0f, 0.38f, 0.18f, 1.25f * pulse)
                        else -> arrayOf(0.22f, 0.90f, 1.0f, 1.20f * pulse)
                    }
                    // Subtle integrated status strip along the front console deck (never blocks the 3D monitors!)
                    renderer.drawSolidRect(p.x + 28f + jx, p.y + 72f, 180f, 3.2f, sr, sg, sb, 0.78f, sr * sm, sg * sm, sb * sm)
                    renderer.drawSolidRect(p.x + 58f + jx, p.y + 52f, 8f, 4.5f, sr, sg, sb, 0.95f, sr * sm * 1.15f, sg * sm * 1.15f, sb * sm * 1.15f)
                    renderer.drawSolidRect(p.x + 74f + jx, p.y + 52f, 8f, 4.5f, sr, sg, sb, 0.85f, sr * sm, sg * sm, sb * sm)
                    renderer.drawSolidRect(p.x + 150f + jx, p.y + 52f, 8f, 4.5f, sr, sg, sb, 0.95f, sr * sm * 1.15f, sg * sm * 1.15f, sb * sm * 1.15f)
                }
            } else {
                renderer.drawSprite(tm.getPair(p.texKey), p.x, p.y, p.w, p.h)
                // Glowing emissive fluorescent tube strip underneath ceiling fixtures (tracks room blackouts & flickers!)
                if (p.texKey == "ceiling_fixture") {
                    val fcx = p.x + p.w * 0.5f
                    val nearLight = level.lights.minByOrNull { abs(it.x - fcx) + abs(it.y - (p.y + p.h)) }
                    val nearEff = if (nearLight != null && abs(nearLight.x - fcx) < 120f) nearLight.currentIntensity(timeSec) else 0.72f
                    if (nearEff > 0.05f) {
                        val lr = nearLight?.r ?: 0.78f
                        val lg = nearLight?.g ?: 0.92f
                        val lb = nearLight?.b ?: 0.98f
                        val boost = (nearEff * 1.45f).coerceIn(0.2f, 2.0f)
                        renderer.drawSolidRect(p.x + 22f, p.y + p.h - 14f, p.w - 44f, 5f, lr, lg, lb, 0.96f, lr * boost, lg * boost, lb * boost)
                    }
                }
            }
        }

        // 5b. Interactive Specimen Containment Chambers (SP-001 .. SP-008)
        val intactPodTex = tm.getPair("containment_pod_intact")
        val brokenPodTex = tm.getPair("containment_pod_broken")
        for (ch in level.chambers) {
            if (ch.x + ch.w < cX - 120f || ch.x - ch.w > cX + viewW + 120f) continue
            val spec = SpecimenCatalog.get(ch.specimenId) ?: continue
            val left = ch.x - ch.w * 0.5f
            val top = ch.floorY - ch.h
            renderer.drawContactShadow(ch.x, ch.floorY + 2f, ch.w * 1.05f, 14f, 0.46f)
            if (ch.released) {
                renderer.drawSprite(brokenPodTex, left, top, ch.w, ch.h, tintR = 0.86f, tintG = 0.90f, tintB = 0.92f)
                renderer.drawSolidRect(ch.x - 10f, ch.floorY - 12f, 20f, 4.5f, 0.20f, 0.95f, 0.62f, 1f, 0.22f, 1.1f, 0.72f)
            } else {
                renderer.drawSprite(intactPodTex, left, top, ch.w, ch.h)
                val pulse = 0.68f + 0.32f * sin(timeSec * 3.0f + ch.x * 0.015f)
                val bob = sin(timeSec * 1.9f + ch.x * 0.02f) * (ch.h * 0.045f)
                val bioY = ch.centerY() + bob
                // Soft dark organic core + expressive tiny bioluminescent eyes (zero boxy rect!)
                renderer.drawContactShadow(ch.x, bioY, ch.w * 0.30f, ch.h * 0.24f, alpha = 0.42f)
                renderer.drawSolidRect(ch.x - 5.5f, bioY - 3.5f, 3.2f, 3.2f, 1f, 1f, 1f, 0.96f, spec.accentR * 2.4f * pulse, spec.accentG * 2.4f * pulse, spec.accentB * 2.4f * pulse)
                renderer.drawSolidRect(ch.x + 2.5f, bioY - 3.5f, 3.2f, 3.2f, 1f, 1f, 1f, 0.96f, spec.accentR * 2.4f * pulse, spec.accentG * 2.4f * pulse, spec.accentB * 2.4f * pulse)
                // Containment status lock bar at base
                val lockCol = if (ch.isNear(player.x, player.y)) 1.85f else 1.0f
                renderer.drawSolidRect(
                    ch.x - 14f, ch.floorY - 12f, 28f, 5f,
                    spec.accentR, spec.accentG, spec.accentB, 1f,
                    spec.accentR * lockCol * pulse, spec.accentG * lockCol * pulse, spec.accentB * lockCol * pulse
                )
            }
        }

        // 5c. Returning Rescued Specimen Ally Cameo in Room 8 Perimeter Forest!
        val forestAllyId = getForestAllySpecimenId()
        if (forestAllyId != null) {
            val aSpec = SpecimenCatalog.get(forestAllyId)
            val ax = level.obsShift + 10940f
            val ay = level.floorY - 118f + sin(timeSec * 2.4f) * 14f
            if (aSpec != null && ax in (cX - 100f)..(cX + viewW + 100f)) {
                renderer.drawContactShadow(ax, ay, 22f, 22f, alpha = 0.35f)
                renderer.drawSolidRect(ax - 4.5f, ay - 3f, 3.2f, 3.2f, 1f, 1f, 1f, 1f, 2.2f, 2.2f, 2.2f)
                renderer.drawSolidRect(ax + 1.8f, ay - 3f, 3.2f, 3.2f, 1f, 1f, 1f, 1f, 2.2f, 2.2f, 2.2f)
            }
        }

        // 5d. Remote Alarm Speakers (industrial PA horn mounted high on walls!)
        for (spk in level.speakers) {
            if (spk.x < cX - 80f || spk.x > cX + viewW + 80f) continue
            // Steel mounting bracket & horn housing
            renderer.drawSolidRect(spk.x - 10f, spk.y - 38f, 20f, 28f, 0.16f, 0.19f, 0.22f)
            renderer.drawSolidRect(spk.x - 18f, spk.y - 12f, 36f, 16f, 0.22f, 0.26f, 0.30f)
            renderer.drawSolidRect(spk.x + 14f, spk.y - 18f, 16f, 28f, 0.32f, 0.37f, 0.42f)
            val active = spk.activeFlash > 0f
            val blink = if (active) (0.55f + 0.45f * sin(timeSec * 24f)) else (0.45f + 0.55f * sin(timeSec * 2.2f))
            val sr = if (active) 1.0f else 0.96f
            val sg = if (active) 0.32f else 0.68f
            val sb = if (active) 0.14f else 0.24f
            val mul = if (active) 2.2f * blink else 0.85f * blink
            renderer.drawSolidRect(spk.x - 6f, spk.y - 24f, 12f, 8f, sr, sg, sb, 1f, sr * mul, sg * mul, sb * mul)
        }

        // 6. Ladders
        for (l in level.ladders) {
            val lh = l.bottomY - l.topY
            renderer.drawSolidRect(l.x - 15f, l.topY, 30f, lh, 0.05f, 0.06f, 0.07f, 0.50f)
            renderer.drawSolidRect(l.x - 13f, l.topY, 4.5f, lh, 0.28f, 0.32f, 0.36f)
            renderer.drawSolidRect(l.x - 12.5f, l.topY, 1.5f, lh, 0.56f, 0.62f, 0.68f)
            renderer.drawSolidRect(l.x + 8.5f, l.topY, 4.5f, lh, 0.28f, 0.32f, 0.36f)
            renderer.drawSolidRect(l.x + 9f, l.topY, 1.5f, lh, 0.56f, 0.62f, 0.68f)
            var ry = l.topY + 14f
            while (ry < l.bottomY - 4f) {
                renderer.drawSolidRect(l.x - 10f, ry + 2.5f, 20f, 2f, 0.08f, 0.09f, 0.11f)
                renderer.drawSolidRect(l.x - 10f, ry, 20f, 3.2f, 0.36f, 0.40f, 0.44f)
                renderer.drawSolidRect(l.x - 10f, ry, 20f, 1.1f, 0.64f, 0.70f, 0.76f)
                ry += 20f
            }
        }

        // 7. Electrical Breaker Status Diode, Electrical Outlets & Controllable Relay Terminals
        for (sw in level.switches) {
            val emR = if (sw.activated) 0.12f else 0.90f
            val emG = if (sw.activated) 0.85f else 0.18f
            renderer.drawSolidRect(sw.x - 4f, sw.y - 54f, 8f, 8f, 0.3f, 0.3f, 0.3f, 1f, emR, emG, 0.14f)
        }
        val outletTex = tm.getPair("electrical_outlet")
        for (o in level.outlets) {
            if (o.x < cX - 80f || o.x > cX + viewW + 80f) continue
            if (o.x >= level.exteriorStartX) {
                // Ground exterior outlets on a steel conduit stanchion down to the tarmac
                renderer.drawSolidRect(o.x - 5f, o.y + 18f, 10f, max(0f, o.floorY - (o.y + 18f)), 0.14f, 0.17f, 0.20f)
                renderer.drawSolidRect(o.x - 3f, o.y + 18f, 2f, max(0f, o.floorY - (o.y + 18f)), 0.34f, 0.40f, 0.46f)
            }
            renderer.drawSprite(outletTex, o.x - 28f, o.y - 28f, 56f, 56f)
            val near = o.isNear(player.x, player.y)
            val pulse = 0.55f + 0.45f * sin(timeSec * (if (near || o.flashTimer > 0f) 10f else 3.2f) + o.x * 0.02f)
            val boost = if (o.flashTimer > 0f) 2.2f else if (near || controlMode == ControlMode.DEVICE_LINK) 1.55f else 0.78f
            renderer.drawSolidRect(o.x - 10f, o.y + 12f, 20f, 3.6f, 0.25f, 0.92f, 1.0f, 1f, 0.22f * pulse * boost, 0.92f * pulse * boost, 1.0f * pulse * boost)
        }
        val relayTex = tm.getPair("relay_terminal")
        for (dev in level.devices) {
            if (!dev.mountedProp) continue
            if (dev.x < cX - 80f || dev.x > cX + viewW + 80f) continue
            if (dev.x >= level.exteriorStartX) {
                // Ground exterior relay control boxes on a steel stanchion pole
                renderer.drawSolidRect(dev.x - 5f, dev.y + 18f, 10f, max(0f, level.floorY - (dev.y + 18f)), 0.14f, 0.17f, 0.20f)
                renderer.drawSolidRect(dev.x - 3f, dev.y + 18f, 2f, max(0f, level.floorY - (dev.y + 18f)), 0.34f, 0.40f, 0.46f)
            }
            val jx = if (dev.overheating) sin(timeSec * 68f) * 2.8f else 0f
            val tr = when { dev.exploded -> 0.26f; dev.overheating -> 1.38f; dev.poweredOff -> 0.62f; else -> 1.0f }
            val tg = when { dev.exploded -> 0.24f; dev.overheating -> 0.62f; dev.poweredOff -> 0.66f; else -> 1.0f }
            val tb = when { dev.exploded -> 0.24f; dev.overheating -> 0.36f; dev.poweredOff -> 0.70f; else -> 1.0f }
            renderer.drawSprite(relayTex, dev.x - 28f + jx, dev.y - 28f, 56f, 56f, tintR = tr, tintG = tg, tintB = tb)
            if (!dev.exploded) {
                val (lr, lg, lb, mul) = when {
                    dev.overheating -> arrayOf(1.0f, 0.28f, 0.10f, 2.2f * (0.5f + 0.5f * sin(timeSec * 28f)))
                    dev.unlockDone -> arrayOf(0.18f, 0.95f, 0.52f, 1.35f)
                    dev.poweredOff -> arrayOf(0.32f, 0.38f, 0.42f, 0.45f)
                    dev.kind == DeviceKind.DOOR_LOCK -> arrayOf(1.0f, 0.46f, 0.16f, 1.25f)
                    else -> arrayOf(0.24f, 0.88f, 1.0f, 1.25f)
                }
                renderer.drawSolidRect(dev.x - 10f + jx, dev.y - 10f, 20f, 6f, lr, lg, lb, 1f, lr * mul, lg * mul, lb * mul)
            }
        }

        // 8. Pushable Steel Crates + Contact Shadows
        val crateTex = tm.getPair("crate_steel")
        for (c in level.crates) {
            renderer.drawContactShadow(c.x + c.w * 0.5f, c.y + c.h + 1f, c.w * 1.12f, 12f, 0.48f)
            renderer.drawSprite(crateTex, c.x, c.y, c.w, c.h)
        }

        // 9. Hydraulic Blast Doors (+ locked status LED & warning strobe over Slam Gates!)
        val doorTex = tm.getPair("bulkhead_door")
        for (d in level.doors) {
            val col = d.currentCollider()
            if (col.h > 2f) renderer.drawSprite(doorTex, col.x, col.y, col.w, col.h)
            // Industrial yellow/black hazard threshold stripes flanking security bulkheads
            if (d.x in (cX - 80f)..(cX + viewW + 80f)) {
                val hy = d.y + d.h - 3f
                for (si in 0 until 4) {
                    val hsx = d.x - 42f + si * 28f
                    val isWarn = si % 2 == 0
                    renderer.drawSolidRect(hsx, hy, 18f, 3.5f, if (isWarn) 0.78f else 0.14f, if (isWarn) 0.56f else 0.15f, if (isWarn) 0.12f else 0.16f, 0.85f)
                }
            }
            if (d.locked) {
                val p = 0.55f + 0.45f * sin(timeSec * 5.2f)
                renderer.drawSolidRect(d.x + 6f, d.y + 42f, d.w - 12f, 6f, 1.0f, 0.24f, 0.14f, 1f, 1.2f * p, 0.26f * p, 0.14f * p)
            } else {
                renderer.drawSolidRect(d.x + 6f, d.y - 12f, d.w - 12f, 5f, 0.18f, 0.96f, 0.50f, 1f, 0.22f, 1.15f, 0.58f)
            }
            if (d.slamCloseOnPassX > -9000f) {
                val pulse = 0.45f + 0.55f * sin(timeSec * (if (d.hasSlammed) 18f else 6f))
                val r = if (d.hasSlammed) 1.0f else 0.98f
                val g = if (d.hasSlammed) 0.16f else 0.64f
                renderer.drawSolidRect(d.x + 8f, d.y - 14f, 20f, 8f, r, g, 0.14f, 1f, r * pulse * 1.6f, g * pulse * 1.2f, 0.10f)
            }
        }

        // 10. Security Cameras & Laser Grids
        val camTex = tm.getPair("security_camera")
        for (cam in level.cameras) {
            if (cam.x < cX - 80f || cam.x > cX + viewW + 80f) continue
            cam.render(renderer, camTex, timeSec)
        }
        val solidsWithCrates = level.allSolids() + level.crates.map { it.rect() }
        renderLaserGrids(cX, solidsWithCrates)

        // 12. ALL ENEMY TYPES + VOLT ROBOTS + MAIN ALIEN CHARACTER (Normal-Mapped + Emissive!)
        for (h in level.heavies) h.render(renderer, heavyTex)
        for (s in level.soldiers) s.render(renderer, soldierTex)
        for (vr in level.voltRobots) vr.render(renderer, voltTex, timeSec)
        for (dg in level.dogs) dg.render(renderer, dogTex)
        for (dr in level.drones) dr.render(renderer, droneTex)
        if (controlMode != ControlMode.OUTLET_WARP) {
            player.render(renderer, alienTex, timeSec)
        }

        // 12-fx. Crawling Electrical Possession Aura, Linked Device Arcs & Transition Bolt!
        if (controlMode == ControlMode.ROBOT_POSSESS) {
            possessedRobot?.let { vr ->
                val cx = vr.x
                val cy = vr.centerY()
                val ov = vr.overheating
                val ar = if (ov) 1.0f else 0.34f
                val ag = if (ov) 0.52f else 0.96f
                val ab = if (ov) 0.18f else 1.0f
                atmosphere.drawJaggedArc(renderer, cx - 26f, cy - 32f, cx + 28f, cy + 16f, timeSec, segments = 5, amplitude = 10f, thickness = 1.5f, r = ar, g = ag, b = ab, seed = 1.1f)
                atmosphere.drawJaggedArc(renderer, cx + 24f, cy - 40f, cx - 22f, cy + 28f, timeSec, segments = 5, amplitude = 9f, thickness = 1.3f, r = ar, g = ag, b = ab, seed = 3.7f, alpha = 0.80f)
                atmosphere.drawJaggedArc(renderer, cx - 18f, cy + 22f, vr.muzzleX(), vr.muzzleY(), timeSec, segments = 4, amplitude = 7f, thickness = 1.2f, r = ar, g = ag, b = ab, seed = 5.9f, alpha = 0.72f)
            }
        } else if (controlMode == ControlMode.DEVICE_LINK) {
            currentLinkTarget()?.let { lt ->
                val isOverheat = (lt as? LinkTarget.Device)?.dev?.overheating == true || (lt as? LinkTarget.Robot)?.robot?.overheating == true
                val ar = if (isOverheat) 1.0f else 0.28f
                val ag = if (isOverheat) 0.48f else 0.92f
                val ab = if (isOverheat) 0.18f else 1.0f
                atmosphere.drawJaggedArc(renderer, lt.x - 28f, lt.y - 22f, lt.x + 28f, lt.y + 18f, timeSec, segments = 5, amplitude = if (isOverheat) 13f else 8f, thickness = if (isOverheat) 1.8f else 1.3f, r = ar, g = ag, b = ab, seed = 2.3f, alpha = 0.85f)
            }
        }
        if (possessBoltTimer > 0f) {
            val f = (possessBoltTimer / 0.42f).coerceIn(0f, 1f)
            atmosphere.drawJaggedArc(renderer, player.centerX(), player.y - 52f, possessBoltTargetX, possessBoltTargetY, timeSec, segments = 9, amplitude = 22f * f, thickness = 2.1f, r = 0.30f, g = 0.94f, b = 1.0f, seed = 7.1f, alpha = f)
        }

        // 12a. Hide-Behind Cover & Teaser Kennel Bars (layer = 2 in front of actors!)
        for (p in level.props) {
            if (p.layer != 2) continue
            if (p.x + p.w < cX - 100f || p.x > cX + viewW + 100f) continue
            renderer.drawSprite(tm.getPair(p.texKey), p.x, p.y, p.w, p.h)
        }

        // 12b. Hanging cables, water drips, ripples, LEDs, storm rain streaks
        atmosphere.renderGBufferDetails(renderer, cX, viewW, timeSec)

        // 13. Camera-relative foreground parallax girders & framing pines (never shift over action!)
        val camCenter = cX + viewW * 0.5f
        for (p in level.props) {
            if (p.layer != 1) continue
            val isTree = p.texKey == "ext_fg_tree"
            val factor = if (isTree) 1.12f else 1.10f
            val px = camCenter + (p.x + p.w * 0.5f - camCenter) * factor - p.w * 0.5f
            if (px + p.w < cX - 120f || px > cX + viewW + 120f) continue
            renderer.drawSprite(
                tm.getPair(p.texKey), px, p.y, p.w, p.h,
                tintR = 0.36f, tintG = 0.44f, tintB = 0.50f,
                tintA = if (isTree) 0.70f else 0.90f
            )
        }
    }

    private fun renderLaserGrids(cX: Float, occluders: List<Rect2D>) {
        for (las in level.lasers) {
            val minX = min(las.x1, las.x2); val maxX = max(las.x1, las.x2)
            if (maxX < cX - 80f || minX > cX + viewW + 80f) continue

            val isVert = abs(las.x2 - las.x1) < abs(las.y2 - las.y1)
            val isFloorEmitter = isVert && las.y1 > las.y2
            val active = las.isActive(timeSec)
            val warn = las.warningAlpha(timeSec)
            val hW = if (isVert) (if (isFloorEmitter) 30f else 18f) else 10f
            val hH = if (isVert) (if (isFloorEmitter) 8f else 10f) else 18f
            renderer.drawSolidRect(las.x1 - hW * 0.5f, las.y1 - hH * 0.5f + (if (isFloorEmitter) 2f else 0f), hW, hH, 0.24f, 0.27f, 0.30f)
            renderer.drawSolidRect(las.x2 - 9f, las.y2 - 5f, 18f, 10f, 0.20f, 0.23f, 0.26f)

            if (las.enabled) {
                val ledEm = if (active) 1.35f else if (warn > 0f) 0.9f * warn else 0.34f
                renderer.drawSolidRect(las.x1 - 4f, las.y1 - 2f, 8f, 4f, 1f, 0.18f, 0.14f, 1f, ledEm, 0.12f * ledEm, 0.08f * ledEm)
            }
            if (!active && warn <= 0.01f) continue

            val (ex, ey) = las.clippedEnd(occluders)
            val shimmer = 0.90f + 0.10f * sin(timeSec * 48f + las.x1 * 0.1f)
            if (las.isFullyBlocked(ex, ey)) {
                val flare = if (active) shimmer else 0.5f * warn
                renderer.drawSolidRect(las.x1 - 18f, las.y1 - 2f, 36f, 5f, 1f, 0.20f, 0.12f, 0.34f * flare, 0.90f * flare, 0.16f * flare, 0.08f * flare)
                renderer.drawSolidRect(las.x1 - 6f, las.y1 - 1f, 12f, 3f, 1f, 0.90f, 0.80f, 0.92f * flare, 1.55f * flare, 0.45f * flare, 0.30f * flare)
                continue
            }
            if (!active && warn > 0.01f) {
                val bx = min(las.x1, ex); val by = min(las.y1, ey)
                val bw = if (isVert) 2f else max(2f, abs(ex - las.x1))
                val bh = if (isVert) max(2f, abs(ey - las.y1)) else 2f
                renderer.drawSolidRect(bx - (if (isVert) 1f else 0f), by - (if (isVert) 0f else 1f), bw, bh, 1f, 0.26f, 0.20f, 0.50f * warn, 0.95f * warn, 0.14f * warn, 0.08f * warn)
                continue
            }

            val bx = min(las.x1, ex); val by = min(las.y1, ey)
            val lenX = abs(ex - las.x1); val lenY = abs(ey - las.y1)
            val widths = floatArrayOf(18f, 11f, 6f, 3.2f, 1.4f)
            val alphas = floatArrayOf(0.05f, 0.10f, 0.22f, 0.58f, 0.96f)
            val ems = floatArrayOf(0.12f, 0.24f, 0.50f, 1.15f, 1.85f)
            for (i in widths.indices) {
                val w = widths[i]; val a = alphas[i] * shimmer; val em = ems[i] * shimmer
                val isCore = (i == widths.lastIndex)
                val cg = if (isCore) 0.90f else 0.10f
                val cb = if (isCore) 0.88f else 0.08f
                val emG = if (isCore) em * 0.44f else em * 0.07f
                val emB = if (isCore) em * 0.38f else em * 0.05f
                if (isVert) renderer.drawSolidRect(bx - w * 0.5f, by, w, lenY, 1f, cg, cb, a, em, emG, emB)
                else renderer.drawSolidRect(bx, by - w * 0.5f, lenX, w, 1f, cg, cb, a, em, emG, emB)
            }
            renderer.drawSolidRect(ex - 10f, ey - 3f, 20f, 6f, 1f, 0.14f, 0.10f, 0.20f * shimmer, 0.52f * shimmer, 0.07f, 0.05f)
            renderer.drawSolidRect(ex - 3.5f, ey - 2f, 7f, 4f, 1f, 0.92f, 0.88f, 0.92f, 1.45f * shimmer, 0.50f * shimmer, 0.42f * shimmer)
        }
    }

    private fun drawUiOverlay(cX: Float, cY: Float) {
        val c = uiCanvas ?: return
        c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val w = screenW.toFloat(); val h = screenH.toFloat()
        val scale = screenH / viewH

        // Subtle diegetic Area 1051 painted wall stencils (with soft dark drop shadow for crisp readability!)
        if (screenMode == ScreenMode.PLAYING || screenMode == ScreenMode.MAIN_MENU) {
            for (st in level.stencils) {
                val sx = (st.x - cX) * scale
                val sy = (st.y - cY) * scale
                if (sx < -420f || sx > w + 120f) continue
                val mainCol = if (st.isWarning) Color.argb(192, 245, 152, 68) else Color.argb(176, 198, 224, 236)
                val subCol = if (st.isWarning) Color.argb(158, 232, 166, 98) else Color.argb(145, 168, 198, 214)
                val mp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = mainCol; typeface = stencilType; textSize = h * 0.036f; letterSpacing = 0.22f
                    setShadowLayer(6f, 0f, 2f, Color.argb(175, 0, 0, 0))
                }
                val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = subCol; typeface = stencilType; textSize = h * 0.017f; letterSpacing = 0.16f
                    setShadowLayer(4f, 0f, 1.5f, Color.argb(165, 0, 0, 0))
                }
                c.drawText(st.text, sx, sy, mp)
                c.drawText(st.sub, sx + 2f, sy + h * 0.025f, sp)
            }
        }

        if (screenMode == ScreenMode.PLAYING) {
            drawWorldLinkVisuals(c, cX, cY, scale)
            for (r in tapRipples) {
                val p = r.age / r.maxAge
                val sx = (r.x - cX) * scale; val sy = (r.y - cY) * scale
                val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(((1f - p) * 145).toInt(), 180, 225, 235)
                    style = Paint.Style.STROKE; strokeWidth = 2.5f
                }
                c.drawCircle(sx, sy, 10f + p * 34f, rp)
            }
            drawMinimalTouchHud(c, w, h)
            progOverlay.drawInGameBanners(c, w, h, progression)
        } else if (screenMode == ScreenMode.MAIN_MENU) {
            // Subtle atmospheric gradient scrim on right side — leaves the live alien & pod crystal clear!
            val scrim = Paint().apply {
                shader = LinearGradient(
                    w * 0.30f, 0f, w, 0f,
                    intArrayOf(Color.argb(40, 4, 8, 12), Color.argb(150, 4, 8, 12), Color.argb(205, 4, 8, 12)),
                    floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
                )
            }
            c.drawRect(0f, 0f, w, h, scrim)

            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(230, 238, 244); textAlign = Paint.Align.CENTER; textSize = h * 0.095f; letterSpacing = 0.28f
                setShadowLayer(18f, 0f, 0f, Color.argb(140, 70, 195, 205))
            }
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(122, 198, 204); textAlign = Paint.Align.CENTER; textSize = h * 0.028f; letterSpacing = 0.38f
            }
            c.drawText("THE UNSEEN", w * 0.5f, h * 0.22f, tp)
            c.drawText("AREA 1051", w * 0.5f, h * 0.285f, sp)
            drawMenuButtons(
                c, w, h,
                listOf("CONTINUE", "START GAME", "SETTINGS", "EXIT"),
                startYFrac = 0.35f, bhFrac = 0.082f, gapFrac = 0.018f,
                disabledIndices = if (hasSaveFile) emptySet() else setOf(0)
            )

            // Compact bottom progression bar (Registry, Stats/Trophies, Game Jolt)
            val pillW = min(w * 0.24f, 290f)
            val pillH = h * 0.072f
            val pillGap = w * 0.022f
            val pillY = h * 0.875f
            val rowL = w * 0.5f - (pillW * 3 + pillGap * 2) * 0.5f
            mainPillRegRect = RectF(rowL, pillY, rowL + pillW, pillY + pillH)
            mainPillStatsRect = RectF(rowL + pillW + pillGap, pillY, rowL + pillW * 2 + pillGap, pillY + pillH)
            mainPillGjRect = RectF(rowL + (pillW + pillGap) * 2, pillY, rowL + pillW * 3 + pillGap * 2, pillY + pillH)
            drawMainPill(c, mainPillRegRect, "REGISTRY ${progression.rescuedCount}/50", Color.rgb(74, 228, 216), selected = selectedMenuIdx == 4)
            drawMainPill(c, mainPillStatsRect, "STATS & TROPHIES", Color.rgb(245, 178, 76), selected = selectedMenuIdx == 5)
            drawMainPill(c, mainPillGjRect, if (gameJolt.isAuthenticated) "GJ: ${gameJolt.username.uppercase()}" else "GAME JOLT", if (gameJolt.isAuthenticated) Color.rgb(96, 238, 192) else Color.rgb(122, 204, 236), selected = selectedMenuIdx == 6)
        } else if (screenMode == ScreenMode.PAUSED) {
            c.drawColor(Color.argb(175, 4, 8, 12))
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(225, 234, 240); textAlign = Paint.Align.CENTER; textSize = h * 0.068f; letterSpacing = 0.26f
            }
            c.drawText("PAUSED", w * 0.5f, h * 0.20f, tp)
            drawMenuButtons(
                c, w, h,
                listOf("RESUME", "REGISTRY (${progression.rescuedCount}/50)", "STATS & TROPHIES", "RESTART CHECKPOINT", "SETTINGS", "MAIN MENU"),
                startYFrac = 0.27f, bhFrac = 0.078f, gapFrac = 0.016f
            )
        } else if (screenMode == ScreenMode.SETTINGS) {
            c.drawColor(Color.argb(205, 4, 8, 12))
            drawSettingsMenu(c, w, h)
        } else if (screenMode == ScreenMode.REGISTRY) {
            progOverlay.drawRegistryScreen(c, w, h, progression, regPage, regSelectedIdx)
        } else if (screenMode == ScreenMode.STATS) {
            progOverlay.drawStatsScreen(c, w, h, progression, gameJolt)
        } else if (screenMode == ScreenMode.GAMEJOLT) {
            progOverlay.drawGameJoltScreen(c, w, h, progression, gameJolt)
            if (toastTimer > 0f) {
                val mp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((min(1f, toastTimer) * 235).toInt(), 130, 236, 224)
                    textAlign = Paint.Align.CENTER; textSize = h * 0.024f; letterSpacing = 0.14f; typeface = stencilType
                }
                c.drawText(toastMsg, w * 0.5f, h * 0.955f, mp)
            }
        } else if (screenMode == ScreenMode.CHAPTER_COMPLETE) {
            progOverlay.drawChapterCompleteDebrief(c, w, h, progression, gameJolt)
            progOverlay.drawInGameBanners(c, w, h, progression)
        }
    }

    private fun drawWorldLinkVisuals(c: Canvas, cX: Float, cY: Float, scale: Float) {
        val h = screenH.toFloat()

        // 1. Acoustic Lure Expanding Pulse Rings (from device OR remote alarm speaker!)
        for (spk in level.speakers) {
            if (spk.ringTimer > 0f) {
                val p = 1f - (spk.ringTimer / 1.65f).coerceIn(0f, 1f)
                val sx = (spk.x - cX) * scale
                val sy = (spk.y - cY) * scale
                for (k in 0..3) {
                    val kp = (p + k * 0.22f) % 1f
                    val alpha = ((1f - kp) * 210f).toInt().coerceIn(0, 255)
                    c.drawCircle(sx, sy, (24f + kp * 390f) * scale, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(alpha, 255, 168, 72)
                        style = Paint.Style.STROKE
                        strokeWidth = 3.2f
                    })
                }
            }
        }
        for (dev in level.devices) {
            if (dev.lureRingTimer > 0f && dev.lureSpeakerId == null) {
                val p = 1f - (dev.lureRingTimer / 1.05f).coerceIn(0f, 1f)
                val sx = (dev.x - cX) * scale
                val sy = (dev.y - cY) * scale
                for (k in 0..2) {
                    val kp = (p + k * 0.24f) % 1f
                    val alpha = ((1f - kp) * 180f).toInt().coerceIn(0, 255)
                    c.drawCircle(sx, sy, (28f + kp * 290f) * scale, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(alpha, 96, 228, 252)
                        style = Paint.Style.STROKE
                        strokeWidth = 2.6f
                    })
                }
            }
            if (dev.unlocking) {
                val sx = (dev.x - cX) * scale
                val sy = (dev.y - 102f - cY) * scale
                val barW = 126f * scale
                val barH = 10f * scale
                c.drawRoundRect(sx - barW * 0.5f, sy, sx + barW * 0.5f, sy + barH, barH * 0.5f, barH * 0.5f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(200, 8, 16, 22) })
                c.drawRoundRect(sx - barW * 0.5f, sy, sx - barW * 0.5f + barW * dev.unlockProgress.coerceIn(0f, 1f), sy + barH, barH * 0.5f, barH * 0.5f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(245, 72, 238, 168) })
                c.drawText("UNLOCKING ${(dev.unlockProgress * 100f).toInt()}%", sx, sy - 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(245, 134, 252, 206); textAlign = Paint.Align.CENTER; textSize = h * 0.020f; typeface = stencilType; letterSpacing = 0.14f
                    setShadowLayer(6f, 0f, 2f, Color.argb(220, 0, 0, 0))
                })
                for (did in dev.targetDoorIds) {
                    level.doors.firstOrNull { it.id == did }?.let { d ->
                        val dx = (d.x + d.w * 0.5f - cX) * scale
                        val dy = (d.y + 42f - cY) * scale
                        val rr = 22f * scale
                        c.drawArc(RectF(dx - rr, dy - rr, dx + rr, dy + rr), -90f, dev.unlockProgress * 360f, false,
                            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(240, 72, 238, 168); style = Paint.Style.STROKE; strokeWidth = 3.4f; strokeCap = Paint.Cap.ROUND })
                    }
                }
            }
            if (dev.overheating) {
                val p = (dev.overheatTimer / dev.overheatDuration).coerceIn(0f, 1f)
                val sx = (dev.x - cX) * scale
                val sy = (dev.y - cY) * scale
                c.drawCircle(sx, sy, (28f + p * 44f) * scale, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((180 + 70 * p).toInt(), 255, (140 * (1f - p)).toInt().coerceAtLeast(45), 32)
                    style = Paint.Style.STROKE
                    strokeWidth = 3.8f
                })
            }
        }

        // 2. Subtle diegetic hint tags above nearby consoles & electrical outlets
        if (controlMode == ControlMode.ALIEN) {
            val tagP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(225, 118, 238, 252)
                textAlign = Paint.Align.CENTER
                textSize = h * 0.019f
                typeface = stencilType
                letterSpacing = 0.14f
                setShadowLayer(6f, 0f, 2f, Color.argb(200, 0, 0, 0))
            }
            for (ch in level.chambers) {
                if (ch.released || !ch.isNear(player.x, player.y)) continue
                val sx = (ch.x - cX) * scale
                val sy = (ch.floorY - ch.h - 14f - cY) * scale
                val spec = SpecimenCatalog.get(ch.specimenId)
                val label = if (spec?.isSecret == true) "ANOMALY ${ch.specimenId} [USE]" else "RELEASE ${ch.specimenId} [USE]"
                c.drawText(label, sx, sy, tagP)
            }
            for (dev in level.devices) {
                if (dev.kind != DeviceKind.OBSERVATION_CONSOLE || dev.exploded) continue
                if (!dev.isPlayerInRange(player.x, player.y)) continue
                val sx = (dev.x - cX) * scale
                val sy = (dev.y - 84f - cY) * scale
                c.drawText("CONSOLE [USE]", sx, sy, tagP)
            }
            for (o in level.outlets) {
                if (!o.isNear(player.x, player.y)) continue
                val sx = (o.x - cX) * scale
                val sy = (o.y - 42f - cY) * scale
                c.drawText("WARP [USE]", sx, sy, tagP)
            }
        }

        // 3. Bio-electric Neural Concentration Tether (sine wave filament — NOT green orbs!)
        if (controlMode == ControlMode.DEVICE_LINK || controlMode == ControlMode.ROBOT_POSSESS) {
            val ax = (player.centerX() - cX) * scale
            val ay = (player.y - 46f - cY) * scale
            val focus = currentLinkFocusPoint()

            // Subtle breathing concentration pulse rings around alien head
            val rPulse = (timeSec * 1.15f) % 1f
            c.drawCircle(ax, ay, (18f + rPulse * 38f) * scale, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(((1f - rPulse) * 145).toInt(), 92, 224, 248)
                style = Paint.Style.STROKE
                strokeWidth = 2.0f
            })

            if (focus != null) {
                val tx = (focus.first - cX) * scale
                val ty = (focus.second - cY) * scale
                val dx = tx - ax
                val dy = ty - ay
                val len = hypot(dx, dy).coerceAtLeast(1f)
                val nx = -dy / len
                val ny = dx / len
                val path = Path()
                val segs = 28
                for (i in 0..segs) {
                    val u = i / segs.toFloat()
                    val env = sin(u * Math.PI.toFloat())
                    val wave = sin(u * 14f - timeSec * 11f) * 9.5f * env
                    val px = ax + dx * u + nx * wave
                    val py = ay + dy * u + ny * wave
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(120, 48, 200, 245)
                    style = Paint.Style.STROKE
                    strokeWidth = 4.6f
                    strokeCap = Paint.Cap.ROUND
                })
                c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(225, 195, 248, 255)
                    style = Paint.Style.STROKE
                    strokeWidth = 1.8f
                    strokeCap = Paint.Cap.ROUND
                })
                // Subtle traveling neural signal dash dots along tether
                for (k in 0..2) {
                    val u = (timeSec * 0.9f + k * 0.33f) % 1f
                    val env = sin(u * Math.PI.toFloat())
                    val wave = sin(u * 14f - timeSec * 11f) * 9.5f * env
                    val px = ax + dx * u + nx * wave
                    val py = ay + dy * u + ny * wave
                    c.drawCircle(px, py, 3.8f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(235, 220, 252, 255)
                    })
                }
            }
        }

        // 4. Target Reticles for all reachable linkable devices / Volt Robots / Outlets
        if (controlMode == ControlMode.DEVICE_LINK) {
            val activeTarget = currentLinkTarget()
            val lblP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                textSize = h * 0.020f
                typeface = stencilType
                letterSpacing = 0.14f
                setShadowLayer(6f, 0f, 2f, Color.argb(210, 0, 0, 0))
            }
            for ((i, t) in linkTargets.withIndex()) {
                val sx = (t.x - cX) * scale
                val sy = (t.y - cY) * scale
                if (sx < -100f || sx > screenW + 100f) continue
                val isSel = (i == linkIdx && activeTarget != null)
                val half = (if (isSel) 42f else 28f) * scale
                val col = when {
                    isSel && t is LinkTarget.Robot -> Color.argb(240, 88, 248, 210)
                    isSel && t is LinkTarget.Outlet -> Color.argb(240, 108, 216, 255)
                    isSel && (t as? LinkTarget.Device)?.dev?.canUnlock == true -> Color.argb(240, 255, 198, 92)
                    isSel -> Color.argb(240, 118, 238, 252)
                    else -> Color.argb(115, 138, 206, 222)
                }
                val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = col; style = Paint.Style.STROKE; strokeWidth = if (isSel) 3.2f else 1.8f; strokeCap = Paint.Cap.ROUND
                }
                val arm = half * 0.36f
                // Four crisp corner brackets (clinical surveillance aesthetic!)
                c.drawLine(sx - half, sy - half, sx - half + arm, sy - half, bp)
                c.drawLine(sx - half, sy - half, sx - half, sy - half + arm, bp)
                c.drawLine(sx + half, sy - half, sx + half - arm, sy - half, bp)
                c.drawLine(sx + half, sy - half, sx + half, sy - half + arm, bp)
                c.drawLine(sx - half, sy + half, sx - half + arm, sy + half, bp)
                c.drawLine(sx - half, sy + half, sx - half, sy + half - arm, bp)
                c.drawLine(sx + half, sy + half, sx + half - arm, sy + half, bp)
                c.drawLine(sx + half, sy + half, sx + half, sy + half - arm, bp)
                lblP.color = col
                if ((t as? LinkTarget.Device)?.dev?.unlocking != true) {
                    c.drawText(t.label, sx, sy - half - 10f, lblP)
                }
            }

            // Show OUT OF RANGE brackets on devices, robots & outlets beyond link range (or proximity-gated)!
            val oorLblP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                textSize = h * 0.017f
                typeface = stencilType
                letterSpacing = 0.14f
                setShadowLayer(6f, 0f, 2f, Color.argb(220, 0, 0, 0))
            }
            for (t in outOfRangeTargets()) {
                val sx = (t.x - cX) * scale
                val sy = (t.y - cY) * scale
                if (sx < -120f || sx > screenW + 120f || sy < -100f || sy > screenH + 100f) continue
                val isFlashed = outOfRangeTimer > 0f && hypot(t.x - outOfRangeFocusX, t.y - outOfRangeFocusY) < 20f
                val pulse = if (isFlashed) (0.65f + 0.35f * sin(timeSec * 22f)) else 1f
                val half = (if (isFlashed) 36f else 28f) * scale
                val col = if (isFlashed) {
                    Color.argb((235 * pulse).toInt(), 255, 88, 66)
                } else {
                    Color.argb(150, 232, 108, 76)
                }
                val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = col
                    style = Paint.Style.STROKE
                    strokeWidth = if (isFlashed) 3.0f else 1.8f
                    strokeCap = Paint.Cap.ROUND
                    pathEffect = DashPathEffect(floatArrayOf(8f * scale, 6f * scale), 0f)
                }
                val arm = half * 0.38f
                c.drawLine(sx - half, sy - half, sx - half + arm, sy - half, bp)
                c.drawLine(sx - half, sy - half, sx - half, sy - half + arm, bp)
                c.drawLine(sx + half, sy - half, sx + half - arm, sy - half, bp)
                c.drawLine(sx + half, sy - half, sx + half, sy - half + arm, bp)
                c.drawLine(sx - half, sy + half, sx - half + arm, sy + half, bp)
                c.drawLine(sx - half, sy + half, sx - half, sy + half - arm, bp)
                c.drawLine(sx + half, sy + half, sx + half - arm, sy + half, bp)
                c.drawLine(sx + half, sy + half, sx + half, sy + half - arm, bp)

                lblP.color = col
                c.drawText(t.label, sx, sy - half - 10f, lblP)
                oorLblP.color = Color.argb(if (isFlashed) 250 else 195, 255, 112, 86)
                c.drawText("OUT OF RANGE", sx, sy + half + oorLblP.textSize + 6f, oorLblP)
            }
        }
    }

    private fun updateHudMetrics(w: Float, h: Float) {
        val unit = min(w, h)
        val pad = unit * 0.032f

        // Bottom-left 360° analog thumbpad
        joyOuterR = unit * 0.128f
        joyKnobR = unit * 0.052f
        joyBaseCx = pad + joyOuterR + unit * 0.012f
        joyBaseCy = h - pad - joyOuterR - unit * 0.012f

        // Right-side permanent gamepad diamond + shoulder row (never moves between modes!)
        btnFaceR = unit * 0.056f
        btnShR = unit * 0.052f
        btnRtR = unit * 0.050f
        val diamondR = unit * 0.118f
        val dCx = w - pad - btnFaceR - diamondR
        val dCy = h - pad - btnFaceR - diamondR

        btnACx = dCx;            btnACy = dCy + diamondR  // Bottom: A / ✕
        btnBCx = dCx + diamondR; btnBCy = dCy             // Right:  B / ○
        btnXCx = dCx - diamondR; btnXCy = dCy             // Left:   X / □
        btnYCx = dCx;            btnYCy = dCy - diamondR  // Top:    Y / △

        val shY = dCy - diamondR - btnFaceR - btnShR * 0.90f
        btnLbCx = btnXCx; btnLbCy = shY                   // Top-left shoulder:  LB / L1
        btnRbCx = btnBCx; btnRbCy = shY                   // Top-right shoulder: RB / R1
        btnRtCx = btnBCx; btnRtCy = shY - btnShR - btnRtR - unit * 0.024f // Trigger: RT / R2

        // Top-right pause
        pauseR = unit * 0.032f
        pauseCx = w - pad - pauseR
        pauseCy = pad + pauseR
    }

    private fun drawMinimalTouchHud(c: Canvas, w: Float, h: Float) {
        val unit = min(w, h)
        val pad = unit * 0.032f
        updateHudMetrics(w, h)

        // --- BOTTOM-LEFT: 360° ANALOG THUMBPAD ---
        drawThumbpad(c)

        if (controlMode == ControlMode.DEVICE_LINK) {
            val t = currentLinkTarget()
            val bannerP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(230, 128, 236, 252)
                textAlign = Paint.Align.CENTER; textSize = unit * 0.024f; letterSpacing = 0.20f; typeface = stencilType
            }
            val subLbl = when {
                linkTargets.isEmpty() -> "OUT OF RANGE — DRAG SCREEN TO SCAN"
                linkPanActive -> "SCANNING — TAP DEVICE  (DRAG / < >)"
                else -> when (t) {
                    is LinkTarget.Device -> when {
                        t.dev.kind == DeviceKind.OBSERVATION_CONSOLE && t.dev.unlocking -> "UNLOCKING DOOR ${(t.dev.unlockProgress * 100f).toInt()}% — HOLD CONNECTION"
                        t.dev.kind == DeviceKind.OBSERVATION_CONSOLE && t.dev.blackoutTimer > 0f -> "OBSERVATION CONSOLE  (BACKUP ${ceil(t.dev.blackoutTimer).toInt()}S)"
                        t.dev.kind == DeviceKind.OBSERVATION_CONSOLE -> "OBSERVATION CONSOLE"
                        else -> "LINKED: ${t.label}  (DRAG / < >)"
                    }
                    is LinkTarget.Robot -> "UNIT: VOLT-MK3  (DRAG / < >)"
                    is LinkTarget.Outlet -> "OUTLET: ${t.label}  (DRAG / < >)"
                    null -> "OUT OF RANGE — DRAG SCREEN TO SCAN"
                }
            }
            c.drawText(subLbl, w * 0.5f, h - pad - unit * 0.020f, bannerP)

            // Fixed gamepad layout: Y=UNLINK, B=BACK, X=LURE, A=PRIMARY, LB=POWER, RB=EXPLODE
            drawCircleActionBtn(c, btnYCx, btnYCy, btnFaceR, "UNLINK", pressed = false, active = true, iconType = 9, activeColor = Color.rgb(92, 226, 252), badge = "Y")
            drawCircleActionBtn(c, btnBCx, btnBCy, btnFaceR, "BACK", pressed = false, active = false, iconType = 1, badge = "B")
            when (t) {
                is LinkTarget.Device -> {
                    val isObs = t.dev.kind == DeviceKind.OBSERVATION_CONSOLE
                    val aLbl = when {
                        t.dev.canUnlock && t.dev.unlocking -> "${(t.dev.unlockProgress * 100f).toInt()}%"
                        t.dev.canUnlock -> "UNLOCK"
                        else -> "—"
                    }
                    drawCircleActionBtn(c, btnACx, btnACy, btnFaceR, aLbl, pressed = t.dev.unlocking, active = t.dev.canUnlock, iconType = 2, activeColor = Color.rgb(66, 232, 148), badge = "A", enabled = t.dev.canUnlock)
                    drawCircleActionBtn(c, btnXCx, btnXCy, btnFaceR, "LURE", pressed = false, active = t.dev.canLure && t.dev.lureCooldown <= 0f, iconType = 6, activeColor = Color.rgb(92, 226, 252), badge = "X", enabled = t.dev.canLure)
                    val pwrLbl = when {
                        !t.dev.canShutdown -> "—"
                        isObs && t.dev.poweredOff -> "RESTORE"
                        isObs -> "BLACKOUT"
                        t.dev.poweredOff -> "PWR ON"
                        else -> "SHUT OFF"
                    }
                    drawCircleActionBtn(c, btnLbCx, btnLbCy, btnShR, pwrLbl, pressed = false, active = t.dev.canShutdown && t.dev.poweredOff, iconType = 7, activeColor = if (isObs && t.dev.poweredOff) Color.rgb(252, 134, 62) else Color.rgb(122, 198, 220), badge = "LB", enabled = t.dev.canShutdown)
                    val exLbl = when {
                        t.dev.overheating -> "ARMED!"
                        isObs -> "OVERLOAD"
                        else -> "EXPLODE"
                    }
                    drawCircleActionBtn(c, btnRbCx, btnRbCy, btnShR, exLbl, pressed = false, active = t.dev.canExplode || t.dev.overheating, iconType = 8, activeColor = Color.rgb(252, 96, 52), badge = "RB", enabled = t.dev.canExplode || t.dev.overheating)
                }
                is LinkTarget.Robot -> {
                    drawCircleActionBtn(c, btnACx, btnACy, btnFaceR, "BECOME", pressed = false, active = true, iconType = 9, activeColor = Color.rgb(64, 240, 206), badge = "A")
                    drawCircleActionBtn(c, btnXCx, btnXCy, btnFaceR, "LURE", pressed = false, active = true, iconType = 6, activeColor = Color.rgb(92, 226, 252), badge = "X")
                    drawCircleActionBtn(c, btnLbCx, btnLbCy, btnShR, "SHUT OFF", pressed = false, active = false, iconType = 7, activeColor = Color.rgb(122, 198, 220), badge = "LB")
                    drawCircleActionBtn(c, btnRbCx, btnRbCy, btnShR, if (t.robot.overheating) "ARMED!" else "EXPLODE", pressed = false, active = true, iconType = 8, activeColor = Color.rgb(252, 96, 52), badge = "RB")
                }
                is LinkTarget.Outlet -> {
                    val nearAny = level.outlets.any { hypot(player.x - it.x, (player.y - 32f) - it.y) <= 130f }
                    drawCircleActionBtn(c, btnACx, btnACy, btnFaceR, if (nearAny) "WARP" else "NO SRC", pressed = false, active = nearAny, iconType = 10, activeColor = Color.rgb(96, 224, 255), badge = "A", enabled = nearAny)
                    drawCircleActionBtn(c, btnXCx, btnXCy, btnFaceR, "—", pressed = false, active = false, iconType = 6, badge = "X", enabled = false)
                    drawCircleActionBtn(c, btnLbCx, btnLbCy, btnShR, "—", pressed = false, active = false, iconType = 7, badge = "LB", enabled = false)
                    drawCircleActionBtn(c, btnRbCx, btnRbCy, btnShR, "—", pressed = false, active = false, iconType = 8, badge = "RB", enabled = false)
                }
                null -> {}
            }
        } else if (controlMode == ControlMode.ROBOT_POSSESS) {
            val runHeld = activeTouches.any { (pid, it) -> pid != joyPointerId && hypot(it.x - btnRtCx, it.y - btnRtCy) <= btnRtR * 1.25f } ||
                KeyEvent.KEYCODE_SHIFT_LEFT in keysDown || KeyEvent.KEYCODE_BUTTON_R2 in keysDown || rTriggerHeld
            val bannerP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(230, 88, 248, 210)
                textAlign = Paint.Align.CENTER; textSize = unit * 0.023f; letterSpacing = 0.20f; typeface = stencilType
            }
            c.drawText("PILOTING VOLT-MK3 — DON'T GET SEEN ATTACKING", w * 0.5f, h - pad - unit * 0.020f, bannerP)
            // Exact same gamepad diamond + shoulders!
            drawCircleActionBtn(c, btnYCx, btnYCy, btnFaceR, "UNLINK", pressed = false, active = true, iconType = 9, activeColor = Color.rgb(92, 226, 252), badge = "Y")
            drawCircleActionBtn(c, btnBCx, btnBCy, btnFaceR, "BACK", pressed = false, active = false, iconType = 1, badge = "B")
            drawCircleActionBtn(c, btnXCx, btnXCy, btnFaceR, "LURE", pressed = false, active = true, iconType = 6, activeColor = Color.rgb(92, 226, 252), badge = "X")
            drawCircleActionBtn(c, btnACx, btnACy, btnFaceR, "ZAP", pressed = false, active = true, iconType = 10, activeColor = Color.rgb(72, 232, 255), badge = "A")
            drawCircleActionBtn(c, btnLbCx, btnLbCy, btnShR, "PWR OFF", pressed = false, active = false, iconType = 7, activeColor = Color.rgb(122, 198, 220), badge = "LB")
            drawCircleActionBtn(c, btnRbCx, btnRbCy, btnShR, if (possessedRobot?.overheating == true) "ARMED!" else "BLOW UP", pressed = false, active = true, iconType = 8, activeColor = Color.rgb(252, 96, 52), badge = "RB")
            drawCircleActionBtn(c, btnRtCx, btnRtCy, btnRtR, "RUN", pressed = runHeld, active = runHeld, iconType = 5, activeColor = Color.rgb(245, 166, 62), badge = "RT")
        } else {
            val nearOutlet = level.outlets.any { it.isNear(player.x, player.y) }
            val jumpHeld = activeTouches.any { (pid, it) -> pid != joyPointerId && hypot(it.x - btnACx, it.y - btnACy) <= btnFaceR * 1.15f }
            val useHeld = activeTouches.any { (pid, it) -> pid != joyPointerId && hypot(it.x - btnXCx, it.y - btnXCy) <= btnFaceR * 1.15f }
            val camoHeld = activeTouches.any { (pid, it) -> pid != joyPointerId && hypot(it.x - btnLbCx, it.y - btnLbCy) <= btnShR * 1.20f } || input.camoHeld
            val runHeld = activeTouches.any { (pid, it) -> pid != joyPointerId && hypot(it.x - btnRtCx, it.y - btnRtCy) <= btnRtR * 1.25f } ||
                KeyEvent.KEYCODE_SHIFT_LEFT in keysDown || KeyEvent.KEYCODE_BUTTON_R2 in keysDown || rTriggerHeld

            val nearChamber = level.chambers.any { !it.released && it.isNear(player.x, player.y) }
            val nearConsole = level.devices.any { it.kind == DeviceKind.OBSERVATION_CONSOLE && !it.exploded && it.isPlayerInRange(player.x, player.y) }
            val nearCrate = player.isPushingCrate || player.findGrabbableCrate(level.crates) != null
            val useLbl = when {
                nearChamber -> "RELEASE"
                nearConsole -> "CONSOLE"
                nearOutlet -> "WARP"
                player.isPushingCrate -> "HOLD"
                nearCrate -> "GRAB"
                else -> "USE"
            }
            val useActive = nearChamber || nearOutlet || nearConsole || nearCrate
            val useColor = when {
                nearChamber -> Color.rgb(74, 240, 198)
                player.isPushingCrate || (nearCrate && !nearOutlet && !nearConsole) -> Color.rgb(245, 178, 72)
                else -> Color.rgb(96, 228, 255)
            }
            val camoLbl = when {
                player.isCamouflaged -> "BLENDED"
                player.camoDepletedLock -> "CHARGE"
                else -> "BLEND"
            }

            // Exact same gamepad diamond + shoulders!
            drawCircleActionBtn(c, btnACx, btnACy, btnFaceR, "JUMP", pressed = jumpHeld, active = false, iconType = 0, badge = "A")
            drawCircleActionBtn(c, btnBCx, btnBCy, btnFaceR, if (crouchToggled) "DUCKED" else "DUCK", pressed = false, active = crouchToggled, iconType = 1, badge = "B")
            drawCircleActionBtn(c, btnXCx, btnXCy, btnFaceR, useLbl, pressed = useHeld || player.isPushingCrate, active = useActive, iconType = if (nearOutlet) 10 else if (nearConsole) 9 else 2, activeColor = useColor, badge = "X")
            drawCircleActionBtn(c, btnYCx, btnYCy, btnFaceR, "LINK", pressed = false, active = nearConsole, iconType = 9, activeColor = Color.rgb(92, 226, 252), badge = "Y")
            drawCircleActionBtn(c, btnLbCx, btnLbCy, btnShR, camoLbl, pressed = camoHeld && !player.camoDepletedLock, active = player.camoAmount > 0.2f, iconType = 4, badge = "LB")
            // Adaptive Camouflage energy arc around BLEND button (amber while locked waiting for 100% recharge!)
            if (player.camoEnergy < 0.999f || player.camoAmount > 0.05f || player.camoDepletedLock) {
                val rr = btnShR + 4.5f
                val arcCol = if (player.camoDepletedLock || player.camoEnergy < 0.28f) Color.argb(235, 252, 134, 62) else Color.argb(225, 100, 224, 198)
                c.drawArc(RectF(btnLbCx - rr, btnLbCy - rr, btnLbCx + rr, btnLbCy + rr), -90f, player.camoEnergy.coerceIn(0f, 1f) * 360f, false,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = arcCol; style = Paint.Style.STROKE; strokeWidth = 3.2f; strokeCap = Paint.Cap.ROUND })
            }
            drawCircleActionBtn(c, btnRtCx, btnRtCy, btnRtR, "RUN", pressed = runHeld, active = runHeld, iconType = 5, activeColor = Color.rgb(245, 166, 62), badge = "RT")
        }

        // --- TOP-RIGHT PAUSE ---
        drawCircleActionBtn(c, pauseCx, pauseCy, pauseR, "II", pressed = false, active = false, iconType = -1)

        // Diegetic Exposure / Lock Bar (top-center) — reflects ALL enemy lights & beams:
        // Vivid YELLOW during >= 1.65s warning window, pulsing RED when locked & about to shoot!
        var maxExposure = player.lightExposure
        var maxRed = player.lightExposure >= 0.75f
        var maxLbl = if (maxRed) "EXPOSED — LOCKED" else "EXPOSED IN LIGHT"
        for (cam in level.cameras) {
            val p = if (cam.redLockActive) 1f else cam.detectProgress
            if (p > maxExposure || (cam.redLockActive && !maxRed)) {
                maxExposure = max(maxExposure, p)
                maxRed = cam.redLockActive
                maxLbl = if (cam.redLockActive) "CAMERA LOCK" else "CAMERA SPOTTED"
            }
        }
        for (dr in level.drones) {
            val p = if (dr.redLockActive) 1f else dr.detectProgress
            if (p > maxExposure || (dr.redLockActive && !maxRed)) {
                maxExposure = max(maxExposure, p)
                maxRed = dr.redLockActive
                maxLbl = if (dr.redLockActive) "DRONE LOCK" else "DRONE SPOTTED"
            }
        }
        for (s in level.soldiers) {
            val p = s.confirmProgress
            if (p > maxExposure || (s.isRedAlert && !maxRed)) {
                maxExposure = max(maxExposure, p)
                maxRed = s.isRedAlert
                maxLbl = if (s.isRedAlert) "GUARD LOCK" else "GUARD SPOTTED"
            }
        }
        for (vr in level.voltRobots) {
            val p = vr.confirmProgress
            if (p > maxExposure || (vr.isRedAlert && !maxRed)) {
                maxExposure = max(maxExposure, p)
                maxRed = vr.isRedAlert
                maxLbl = if (vr.isRedAlert) "ROBOT LOCK" else "ROBOT SPOTTED"
            }
        }
        for (he in level.heavies) {
            val p = he.confirmProgress
            if (p > maxExposure || (he.isRedAlert && !maxRed)) {
                maxExposure = max(maxExposure, p)
                maxRed = he.isRedAlert
                maxLbl = if (he.isRedAlert) "ENFORCER LOCK" else "ENFORCER SPOTTED"
            }
        }
        if (maxExposure > 0.04f && !player.isDead && !player.isCaptured) {
            val barW = unit * 0.30f; val barH = unit * 0.013f
            val bx = (w - barW) * 0.5f; val by = pad + unit * 0.018f
            val fillCol = if (maxRed) Color.argb(245, 245, 58, 48) else Color.argb(240, 252, 214, 46)
            c.drawRoundRect(bx, by, bx + barW, by + barH, barH * 0.5f, barH * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(130, 12, 16, 20) })
            c.drawRoundRect(bx, by, bx + barW * maxExposure.coerceIn(0f, 1f), by + barH, barH * 0.5f, barH * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillCol })
            c.drawText(maxLbl, w * 0.5f, by + barH + unit * 0.024f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fillCol; textAlign = Paint.Align.CENTER; textSize = unit * 0.019f; letterSpacing = 0.20f
            })
        }

        if (toastTimer > 0f) {
            val isUrgent = toastMsg.contains("RUN") || toastMsg.contains("SEALED") || toastMsg.contains("K9") || toastMsg.contains("CAUGHT")
            val mp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isUrgent) Color.argb((min(1f, toastTimer) * 235).toInt(), 252, 152, 74) else Color.argb((min(1f, toastTimer) * 215).toInt(), 218, 232, 240)
                textAlign = Paint.Align.CENTER; textSize = unit * (if (isUrgent) 0.036f else 0.026f); letterSpacing = 0.26f
                typeface = stencilType
            }
            c.drawText(toastMsg, w * 0.5f, pad + unit * 0.056f, mp)
        }
    }

    private fun drawThumbpad(c: Canvas) {
        val touchActive = (joyPointerId != -1) || hypot(touchJoyX, touchJoyY) > 0.01f
        val rawDispX = if (touchActive) touchJoyX else input.moveX
        val rawDispY = if (touchActive) touchJoyY else input.moveY
        val rawMag = hypot(rawDispX, rawDispY)
        val dispX = if (rawMag > 1f) rawDispX / rawMag else rawDispX
        val dispY = if (rawMag > 1f) rawDispY / rawMag else rawDispY
        val mag = min(1f, rawMag)

        val engaged = (joyPointerId != -1) || mag > 0.08f
        val maxTravel = max(1f, joyOuterR - joyKnobR * 0.35f)
        val kx = joyBaseCx + dispX * maxTravel
        val ky = joyBaseCy + dispY * maxTravel

        // Soft ambient base glow
        c.drawCircle(joyBaseCx, joyBaseCy, joyOuterR * 1.12f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                joyBaseCx, joyBaseCy, joyOuterR * 1.12f,
                intArrayOf(Color.argb(95, 14, 22, 28), Color.argb(10, 6, 10, 14)),
                null, Shader.TileMode.CLAMP
            )
        })

        // Translucent dark-glass joystick base disc
        c.drawCircle(joyBaseCx, joyBaseCy, joyOuterR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                joyBaseCx, joyBaseCy - joyOuterR * 0.22f, joyOuterR * 1.15f,
                intArrayOf(
                    if (engaged) Color.argb(98, 28, 44, 54) else Color.argb(74, 18, 24, 30),
                    Color.argb(68, 8, 12, 16)
                ), null, Shader.TileMode.CLAMP
            )
        })

        // Outer glass rim ring + inner guide ring
        c.drawCircle(joyBaseCx, joyBaseCy, joyOuterR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (engaged) Color.argb(192, 118, 214, 226) else Color.argb(102, 134, 152, 164)
            style = Paint.Style.STROKE; strokeWidth = if (engaged) 2.5f else 1.7f
        })
        c.drawCircle(joyBaseCx, joyBaseCy, joyOuterR * 0.62f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(42, 186, 212, 224)
            style = Paint.Style.STROKE; strokeWidth = 1.1f
        })

        // Subtle 8 compass ticks (cardinal + diagonal) signaling full 360° analog steering
        val tickP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(110, 178, 206, 218)
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
        }
        for (i in 0 until 8) {
            val ang = i * (Math.PI.toFloat() * 0.25f)
            val isCard = (i % 2 == 0)
            val r0 = joyOuterR - (if (isCard) 12f else 8f)
            val r1 = joyOuterR - 3f
            tickP.strokeWidth = if (isCard) 2.4f else 1.5f
            c.drawLine(
                joyBaseCx + cos(ang) * r0, joyBaseCy + sin(ang) * r0,
                joyBaseCx + cos(ang) * r1, joyBaseCy + sin(ang) * r1,
                tickP
            )
        }

        // Active directional wedge arc + guide tether
        if (mag > 0.08f) {
            val deg = Math.toDegrees(atan2(dispY.toDouble(), dispX.toDouble())).toFloat()
            val arcRect = RectF(joyBaseCx - joyOuterR, joyBaseCy - joyOuterR, joyBaseCx + joyOuterR, joyBaseCy + joyOuterR)
            c.drawArc(arcRect, deg - 28f, 56f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((120 + 115 * mag).toInt(), 112, 226, 236)
                style = Paint.Style.STROKE; strokeWidth = 4.2f; strokeCap = Paint.Cap.ROUND
            })
            c.drawLine(joyBaseCx, joyBaseCy, kx, ky, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(90, 118, 220, 230)
                strokeWidth = 2.6f; strokeCap = Paint.Cap.ROUND
            })
        }

        // Movable tactile glass thumb knob
        c.drawCircle(kx, ky + 3f, joyKnobR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(100, 0, 0, 0)
        })
        c.drawCircle(kx, ky, joyKnobR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                kx - joyKnobR * 0.22f, ky - joyKnobR * 0.28f, joyKnobR * 1.25f,
                intArrayOf(
                    if (engaged) Color.argb(208, 108, 186, 198) else Color.argb(156, 56, 72, 82),
                    if (engaged) Color.argb(176, 36, 78, 88) else Color.argb(132, 22, 30, 36)
                ), null, Shader.TileMode.CLAMP
            )
        })
        c.drawCircle(kx, ky, joyKnobR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (engaged) Color.argb(245, 198, 244, 250) else Color.argb(165, 152, 174, 186)
            style = Paint.Style.STROKE; strokeWidth = if (engaged) 2.8f else 1.8f
        })
        c.drawCircle(kx, ky, joyKnobR * 0.42f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (engaged) Color.argb(145, 220, 250, 255) else Color.argb(65, 196, 214, 224)
            style = Paint.Style.STROKE; strokeWidth = 1.4f
        })
    }

    private fun updateTouchJoystick(px: Float, py: Float) {
        val maxTravel = max(1f, joyOuterR - joyKnobR * 0.35f)
        val dx = px - joyBaseCx
        val dy = py - joyBaseCy
        val dist = hypot(dx, dy)
        val deadzone = maxTravel * 0.10f
        if (dist <= deadzone) {
            touchJoyX = 0f
            touchJoyY = 0f
        } else {
            val clamped = min(dist, maxTravel)
            val norm = (clamped - deadzone) / (maxTravel - deadzone)
            touchJoyX = (dx / dist) * norm
            touchJoyY = (dy / dist) * norm
        }
    }

    private fun drawCircleActionBtn(
        c: Canvas, cx: Float, cy: Float, r: Float,
        label: String, pressed: Boolean, active: Boolean, iconType: Int,
        activeColor: Int = Color.rgb(100, 214, 178),
        badge: String = "",
        enabled: Boolean = true
    ) {
        val alphaScale = if (enabled) 1f else 0.36f
        val ar = Color.red(activeColor); val ag = Color.green(activeColor); val ab = Color.blue(activeColor)
        val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy - r * 0.25f, r * 1.15f,
                intArrayOf(
                    when {
                        active && enabled -> Color.argb((128 * alphaScale).toInt(), (ar * 0.42f).toInt(), (ag * 0.42f).toInt(), (ab * 0.42f).toInt())
                        pressed && enabled -> Color.argb((145 * alphaScale).toInt(), 76, 94, 106)
                        else -> Color.argb((92 * alphaScale).toInt(), 20, 26, 32)
                    },
                    when {
                        active && enabled -> Color.argb((105 * alphaScale).toInt(), (ar * 0.20f).toInt(), (ag * 0.20f).toInt(), (ab * 0.20f).toInt())
                        else -> Color.argb((72 * alphaScale).toInt(), 10, 14, 18)
                    }
                ), null, Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(cx, cy, r, fillP)
        c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when {
                active && enabled -> Color.argb(230, ar, ag, ab)
                pressed && enabled -> Color.argb(215, 210, 232, 240)
                else -> Color.argb((105 * alphaScale).toInt(), 138, 154, 166)
            }
            style = Paint.Style.STROKE; strokeWidth = if (active && enabled || pressed && enabled) 2.6f else 1.6f
        })
        c.drawCircle(cx, cy, r - 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((36 * alphaScale).toInt(), 210, 224, 234); style = Paint.Style.STROKE; strokeWidth = 1.1f
        })

        val iconP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (active && enabled) Color.argb(245, min(255, ar + 50), min(255, ag + 40), min(255, ab + 40)) else Color.argb((200 * alphaScale).toInt(), 212, 224, 232)
            style = Paint.Style.STROKE; strokeWidth = 2.8f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        when (iconType) {
            0 -> c.drawPath(Path().apply { moveTo(cx - r * 0.24f, cy - r * 0.06f); lineTo(cx, cy - r * 0.34f); lineTo(cx + r * 0.24f, cy - r * 0.06f) }, iconP)
            1 -> c.drawPath(Path().apply { moveTo(cx - r * 0.24f, cy - r * 0.28f); lineTo(cx, cy - r * 0.02f); lineTo(cx + r * 0.24f, cy - r * 0.28f) }, iconP)
            2 -> c.drawCircle(cx, cy - r * 0.18f, r * 0.14f, iconP)
            4 -> {
                val eyeW = r * 0.29f; val eyeH = r * 0.16f; val ey = cy - r * 0.16f
                c.drawPath(Path().apply { moveTo(cx - eyeW, ey); quadTo(cx, ey - eyeH * 1.4f, cx + eyeW, ey); quadTo(cx, ey + eyeH * 1.4f, cx - eyeW, ey) }, iconP)
                c.drawCircle(cx, ey, r * 0.075f, iconP)
            }
            5 -> {
                // Double fast-forward chevron sprint icon!
                val p = Path().apply {
                    moveTo(cx - r * 0.24f, cy - r * 0.30f); lineTo(cx - r * 0.02f, cy - r * 0.14f); lineTo(cx - r * 0.24f, cy + r * 0.02f)
                    moveTo(cx + r * 0.02f, cy - r * 0.30f); lineTo(cx + r * 0.24f, cy - r * 0.14f); lineTo(cx + r * 0.02f, cy + r * 0.02f)
                }
                c.drawPath(p, iconP)
            }
            6 -> {
                // Acoustic lure wave rings
                val oy = cy - r * 0.16f
                c.drawCircle(cx, oy, r * 0.06f, iconP)
                c.drawCircle(cx, oy, r * 0.16f, iconP)
                c.drawCircle(cx, oy, r * 0.26f, iconP)
            }
            7 -> {
                // Power toggle symbol
                val oy = cy - r * 0.16f
                val rr = r * 0.19f
                c.drawArc(RectF(cx - rr, oy - rr, cx + rr, oy + rr), -50f, 280f, false, iconP)
                c.drawLine(cx, oy - rr * 1.15f, cx, oy - rr * 0.05f, iconP)
            }
            8 -> {
                // Overheat / Explode starburst
                val oy = cy - r * 0.16f
                for (i in 0 until 6) {
                    val a = i * (Math.PI.toFloat() / 3f)
                    c.drawLine(cx + cos(a) * r * 0.08f, oy + sin(a) * r * 0.08f, cx + cos(a) * r * 0.26f, oy + sin(a) * r * 0.26f, iconP)
                }
            }
            9 -> {
                // Neural Link wave icon (NOT chanting orbs!)
                val oy = cy - r * 0.16f
                c.drawPath(Path().apply {
                    moveTo(cx - r * 0.28f, oy)
                    quadTo(cx - r * 0.14f, oy - r * 0.24f, cx, oy)
                    quadTo(cx + r * 0.14f, oy + r * 0.24f, cx + r * 0.28f, oy)
                }, iconP)
                c.drawCircle(cx - r * 0.28f, oy, r * 0.05f, iconP)
                c.drawCircle(cx + r * 0.28f, oy, r * 0.05f, iconP)
            }
            10 -> {
                // High-voltage lightning bolt (ZAP / WARP)
                val oy = cy - r * 0.16f
                c.drawPath(Path().apply {
                    moveTo(cx + r * 0.06f, oy - r * 0.26f)
                    lineTo(cx - r * 0.16f, oy + r * 0.02f)
                    lineTo(cx + r * 0.02f, oy + r * 0.02f)
                    lineTo(cx - r * 0.08f, oy + r * 0.26f)
                    lineTo(cx + r * 0.18f, oy - r * 0.04f)
                    lineTo(cx, oy - r * 0.04f)
                    close()
                }, iconP)
            }
        }

        val txtP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (active && enabled) Color.argb(240, min(255, ar + 50), min(255, ag + 40), min(255, ab + 40)) else Color.argb((195 * alphaScale).toInt(), 212, 224, 232)
            textAlign = Paint.Align.CENTER; textSize = if (iconType == -1) r * 0.62f else r * 0.25f; letterSpacing = 0.08f
        }
        if (iconType != -1) {
            val maxLblW = r * 1.62f
            val lw = txtP.measureText(label)
            if (lw > maxLblW && lw > 1f) txtP.textSize *= (maxLblW / lw)
        }
        val ty = if (iconType == -1) cy + txtP.textSize * 0.35f else cy + r * 0.44f
        c.drawText(label, cx, ty, txtP)

        if (badge.isNotEmpty()) {
            val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((215 * alphaScale).toInt(), 220, 236, 246)
                textAlign = Paint.Align.CENTER; typeface = stencilType; textSize = r * 0.22f
            }
            val bw = max(r * 0.40f, bp.measureText(badge) + r * 0.22f)
            val bh = r * 0.32f
            val by = cy - r
            val br = RectF(cx - bw * 0.5f, by - bh * 0.5f, cx + bw * 0.5f, by + bh * 0.5f)
            c.drawRoundRect(br, bh * 0.5f, bh * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((220 * alphaScale).toInt(), 10, 16, 22)
            })
            c.drawRoundRect(br, bh * 0.5f, bh * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (active && enabled) Color.argb(225, ar, ag, ab) else Color.argb((150 * alphaScale).toInt(), 138, 160, 174)
                style = Paint.Style.STROKE; strokeWidth = 1.4f
            })
            c.drawText(badge, cx, by + bp.textSize * 0.35f, bp)
        }
    }

    private fun drawMenuButtons(
        c: Canvas, w: Float, h: Float, labels: List<String>,
        startYFrac: Float = 0.42f, bhFrac: Float = 0.090f, gapFrac: Float = 0.022f,
        disabledIndices: Set<Int> = emptySet()
    ) {
        val bw = min(w * 0.36f, 440f); val bh = h * bhFrac; val gap = h * gapFrac
        val pf = Paint(Paint.ANTI_ALIAS_FLAG)
        val ps = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val basePt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(226, 236, 242); textAlign = Paint.Align.CENTER; textSize = bh * 0.33f; letterSpacing = 0.14f
        }
        labels.forEachIndexed { i, lbl ->
            val top = h * startYFrac + i * (bh + gap)
            val r = RectF(w * 0.5f - bw * 0.5f, top, w * 0.5f + bw * 0.5f, top + bh)
            val disabled = i in disabledIndices
            val sel = !disabled && (i == selectedMenuIdx)
            pf.color = when {
                disabled -> Color.argb(95, 10, 14, 18)
                sel -> Color.argb(190, 26, 46, 54)
                else -> Color.argb(150, 10, 16, 22)
            }
            ps.color = when {
                disabled -> Color.argb(58, 86, 98, 108)
                sel -> Color.argb(225, 118, 212, 218)
                else -> Color.argb(110, 88, 108, 118)
            }
            ps.strokeWidth = if (sel) 2.6f else 1.6f
            c.drawRoundRect(r, 10f, 10f, pf)
            c.drawRoundRect(r, 10f, 10f, ps)
            val pt = Paint(basePt).apply {
                color = if (disabled) Color.argb(105, 146, 160, 170) else Color.rgb(226, 236, 242)
            }
            val mw = pt.measureText(lbl)
            val maxTxtW = r.width() - 32f
            if (mw > maxTxtW && mw > 1f) pt.textSize *= (maxTxtW / mw)
            c.drawText(lbl, r.centerX(), r.centerY() + pt.textSize * 0.35f, pt)
        }
    }

    private fun updateInput() {
        input.moveX = 0f; input.moveY = 0f
        input.crouch = crouchToggled
        input.run = false // STRICT hold-to-run: never toggled or auto-forced!
        input.camoHeld = false
        input.interactHeld = false

        if (KeyEvent.KEYCODE_A in keysDown || KeyEvent.KEYCODE_DPAD_LEFT in keysDown) input.moveX -= 1f
        if (KeyEvent.KEYCODE_D in keysDown || KeyEvent.KEYCODE_DPAD_RIGHT in keysDown) input.moveX += 1f
        if (KeyEvent.KEYCODE_W in keysDown || KeyEvent.KEYCODE_DPAD_UP in keysDown) input.moveY -= 1f
        if (KeyEvent.KEYCODE_S in keysDown || KeyEvent.KEYCODE_DPAD_DOWN in keysDown) { input.moveY += 1f; input.crouch = true }
        if (KeyEvent.KEYCODE_SHIFT_LEFT in keysDown || KeyEvent.KEYCODE_BUTTON_R2 in keysDown || rTriggerHeld) input.run = true
        if (controlMode == ControlMode.ALIEN && (KeyEvent.KEYCODE_Q in keysDown || KeyEvent.KEYCODE_C in keysDown || KeyEvent.KEYCODE_BUTTON_L1 in keysDown || KeyEvent.KEYCODE_BUTTON_L2 in keysDown || lTriggerHeld)) input.camoHeld = true
        if (controlMode == ControlMode.ALIEN && (KeyEvent.KEYCODE_E in keysDown || KeyEvent.KEYCODE_BUTTON_X in keysDown || KeyEvent.KEYCODE_BUTTON_THUMBR in keysDown)) input.interactHeld = true

        // Hardware gamepad thumbstick/hat (radial deadzone already applied in handleGenericMotion)
        if (hypot(joyX, joyY) > 0.01f) {
            input.moveX = joyX
            input.moveY = joyY
        }
        if (abs(hatX) > 0.25f) input.moveX = hatX
        if (abs(hatY) > 0.25f) input.moveY = hatY
        if (joyY > 0.65f || hatY > 0.5f) input.crouch = true

        // On-screen 360° analog thumbpad (overrides only when deflected)
        if (hypot(touchJoyX, touchJoyY) > 0.01f) {
            input.moveX = touchJoyX
            input.moveY = touchJoyY
            if (touchJoyY > 0.65f) input.crouch = true
        }

        // Right-side hold buttons (strictly ignore the thumbpad pointer!)
        for ((pid, pt) in activeTouches) {
            if (pid == joyPointerId) continue
            if (controlMode == ControlMode.ROBOT_POSSESS) {
                if (hypot(pt.x - btnRtCx, pt.y - btnRtCy) <= btnRtR * 1.25f) input.run = true
            } else if (controlMode == ControlMode.ALIEN) {
                if (hypot(pt.x - btnRtCx, pt.y - btnRtCy) <= btnRtR * 1.25f) input.run = true
                if (hypot(pt.x - btnLbCx, pt.y - btnLbCy) <= btnShR * 1.20f) input.camoHeld = true
                if (hypot(pt.x - btnXCx, pt.y - btnXCy) <= btnFaceR * 1.15f) input.interactHeld = true
            }
        }
        input.moveX = input.moveX.coerceIn(-1f, 1f)
        input.moveY = input.moveY.coerceIn(-1f, 1f)
    }

    private fun currentRoomId(): String {
        val r = level.rooms.firstOrNull { player.x >= it.minX && player.x < it.maxX } ?: level.rooms.last()
        return r.id
    }

    private fun getForestAllySpecimenId(): String? = when {
        "SP-001" in progression.rescuedIds -> "SP-001"
        "SP-005" in progression.rescuedIds -> "SP-005"
        else -> null
    }

    private fun syncChambersWithProgression() {
        for (ch in level.chambers) {
            ch.released = ch.specimenId in progression.rescuedIds
            ch.encountered = ch.specimenId in progression.encounteredIds || ch.released
        }
    }

    private fun releaseSpecimenChamber(ch: SpecimenChamber) {
        if (ch.released) return
        ch.released = true
        ch.encountered = true
        ch.releaseAnimTimer = 1.8f
        val spec = SpecimenCatalog.get(ch.specimenId)
        atmosphere.emitImpactSparks(ch.x, ch.centerY(), count = 28)
        triggerRefractionWave(
            ch.x, ch.centerY(), strength = 0.82f, dur = 0.72f,
            r = spec?.accentR ?: 0.26f, g = spec?.accentG ?: 0.94f, b = spec?.accentB ?: 0.82f
        )
        shakeAmt = max(shakeAmt, 5.2f)
        // Shift nearby pod illumination calmly toward liberated bioluminescent teal
        if (ch.specimenId == "SP-001") {
            level.lights.firstOrNull { it.id == "l_pod_intact" }?.let { it.r = 0.28f; it.g = 1.0f; it.b = 0.78f; it.intensity = 1.05f }
        }
        audio.playSfx("unlock_chime", 0.94f)
        audio.playSfx("door_hydraulic", 0.58f, 0f, 1.32f)
        progression.rescueSpecimen(ch.specimenId)
        markHasSaveFile()
    }

    private fun recordBypassedInRoom(room: RoomDef) {
        for (s in level.soldiers) {
            if (!s.isDead && s.x in room.minX..room.maxX && s.state != SoldierState.ALERT) {
                progression.recordNeutralization(s.id, NeutralizationKind.BYPASSED)
            }
        }
        for (vr in level.voltRobots) {
            if (!vr.isDead && !vr.isPossessed && vr.x in room.minX..room.maxX && vr.state != SoldierState.ALERT) {
                progression.recordNeutralization(vr.id, NeutralizationKind.BYPASSED)
            }
        }
        for (h in level.heavies) {
            if (!h.isDead && h.x in room.minX..room.maxX && h.state != SoldierState.ALERT) {
                progression.recordNeutralization(h.id, NeutralizationKind.BYPASSED)
            }
        }
        for (dr in level.drones) {
            if (!dr.destroyed && dr.x in room.minX..room.maxX && dr.detectProgress < 0.9f) {
                progression.recordNeutralization(dr.id, NeutralizationKind.BYPASSED)
            }
        }
    }

    private fun drawMainPill(c: Canvas, r: RectF, label: String, accent: Int, selected: Boolean = false) {
        val ar = Color.red(accent); val ag = Color.green(accent); val ab = Color.blue(accent)
        c.drawRoundRect(r, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (selected) Color.argb(218, 24, 46, 56) else Color.argb(176, 10, 18, 24)
        })
        c.drawRoundRect(r, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (selected) Color.argb(255, ar, ag, ab) else Color.argb(205, ar, ag, ab)
            style = Paint.Style.STROKE; strokeWidth = if (selected) 3.4f else 2.0f
        })
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(228, 240, 246); textAlign = Paint.Align.CENTER; typeface = stencilType; textSize = r.height() * 0.27f; letterSpacing = 0.08f
        }
        val mw = tp.measureText(label)
        val maxTxtW = r.width() - 28f
        if (mw > maxTxtW && mw > 1f) tp.textSize *= (maxTxtW / mw)
        c.drawText(label, r.centerX(), r.centerY() + tp.textSize * 0.35f, tp)
    }

    private fun showGameJoltSignInDialog() {
        if (!gameJolt.isAppConfigured) {
            showToast("CLOUD SYNC IS NOT ENABLED IN THIS BUILD")
            return
        }
        post {
            val ctx = context
            val scroll = android.widget.ScrollView(ctx).apply {
                setBackgroundColor(Color.rgb(18, 22, 28))
            }
            val layout = android.widget.LinearLayout(ctx).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(44, 30, 44, 18)
            }
            scroll.addView(layout)

            fun addHint(text: String) {
                layout.addView(android.widget.TextView(ctx).apply {
                    this.text = text
                    setTextColor(Color.rgb(142, 184, 198))
                    textSize = 12f
                    setPadding(0, 8, 0, 4)
                })
            }
            fun addInput(hint: String, initial: String, secret: Boolean = false): android.widget.EditText {
                return android.widget.EditText(ctx).apply {
                    this.hint = hint
                    setText(initial)
                    setTextColor(Color.rgb(236, 244, 248))
                    setHintTextColor(Color.rgb(104, 122, 134))
                    setSingleLine(true)
                    inputType = if (secret) {
                        android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                    } else {
                        android.text.InputType.TYPE_CLASS_TEXT
                    }
                    layout.addView(this)
                }
            }

            addHint("Sign in with your Game Jolt username and Game Token (profile menu -> Game Token, not your password).")
            val userIn = addInput("Game Jolt Username", gameJolt.username)
            val tokenIn = addInput("Game Token", gameJolt.userToken, secret = true)

            android.app.AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Game Jolt Sign In")
                .setView(scroll)
                .setPositiveButton("Sign In & Sync") { _, _ ->
                    queueEvent {
                        gameJolt.saveCredentials(
                            userIn.text.toString(),
                            tokenIn.text.toString()
                        )
                        gameJolt.authenticateAndSync { msg ->
                            queueEvent { showToast(msg.uppercase()) }
                        }
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun startNewGame() {
        audio.stopDogSounds()
        progression.startNewRun()
        allyCameoShown = false
        lastSavedRoomIdx = 1
        level.rebuild()
        syncChambersWithProgression()
        checkpointX = level.startX; checkpointY = level.startY
        saveCheckpoint(checkpointX, checkpointY)
        crouchToggled = false
        obsFocusBiasX = 0f; obsFocusBiasTimer = 0f; unlockPulseAccum = 0f
        controlMode = ControlMode.ALIEN; possessedRobot = null; warpFromOutlet = null; warpToOutlet = null; explosions.clear(); linkTargets.clear(); linkMix = 0f; resetLinkPanState()
        pendingReplyRobotId = null; robotChatterCooldown = 0f; robotChatterTimer = 5.5f
        glitchSpike = 0f; waveAge = 99f; possessBoltTimer = 0f; blackoutMix = 0f; motionBlurX = 0f; motionBlurY = 0f
        joyPointerId = -1; touchJoyX = 0f; touchJoyY = 0f; activeTouches.clear()
        player.resetTo(checkpointX, checkpointY)
        deathFade = 0f; chapterFade = 0f
        screenMode = ScreenMode.PLAYING
        audio.startStems()
        showToast("AREA 1051 — ESCAPE")
    }

    private fun continueGame() {
        if (!hasSaveFile) return
        audio.stopDogSounds()
        level.rebuild()
        syncChambersWithProgression()
        lastSavedRoomIdx = (level.rooms.firstOrNull { checkpointX >= it.minX && checkpointX < it.maxX } ?: level.rooms.first()).number
        crouchToggled = false
        obsFocusBiasX = 0f; obsFocusBiasTimer = 0f; unlockPulseAccum = 0f
        controlMode = ControlMode.ALIEN; possessedRobot = null; warpFromOutlet = null; warpToOutlet = null; explosions.clear(); linkTargets.clear(); linkMix = 0f; resetLinkPanState()
        pendingReplyRobotId = null; robotChatterCooldown = 0f; robotChatterTimer = 5.5f
        glitchSpike = 0f; waveAge = 99f; possessBoltTimer = 0f; blackoutMix = 0f; motionBlurX = 0f; motionBlurY = 0f
        joyPointerId = -1; touchJoyX = 0f; touchJoyY = 0f; activeTouches.clear()
        player.resetTo(checkpointX, checkpointY)
        deathFade = 0f; chapterFade = 0f
        screenMode = ScreenMode.PLAYING
        audio.startStems()
    }

    private fun restartAtCheckpoint() {
        audio.stopDogSounds()
        level.rebuild()
        syncChambersWithProgression()
        lastSavedRoomIdx = (level.rooms.firstOrNull { checkpointX >= it.minX && checkpointX < it.maxX } ?: level.rooms.first()).number
        crouchToggled = false
        obsFocusBiasX = 0f; obsFocusBiasTimer = 0f; unlockPulseAccum = 0f
        controlMode = ControlMode.ALIEN; possessedRobot = null; warpFromOutlet = null; warpToOutlet = null; explosions.clear(); linkTargets.clear(); linkMix = 0f; resetLinkPanState()
        pendingReplyRobotId = null; robotChatterCooldown = 0f; robotChatterTimer = 5.5f
        glitchSpike = 0f; waveAge = 99f; possessBoltTimer = 0f; blackoutMix = 0f; motionBlurX = 0f; motionBlurY = 0f
        joyPointerId = -1; touchJoyX = 0f; touchJoyY = 0f; activeTouches.clear()
        player.resetTo(checkpointX, checkpointY)
        deathFade = 0f
        screenMode = ScreenMode.PLAYING
        audio.startStems()
    }

    private fun triggerRefractionWave(wx: Float, wy: Float, strength: Float, dur: Float, r: Float, g: Float, b: Float) {
        waveWorldX = wx; waveWorldY = wy
        waveAge = 0f; waveDuration = dur; waveStrength = strength
        waveR = r; waveG = g; waveB = b
    }

    private fun computeBlackoutZones(): List<ClosedFloatingPointRange<Float>> {
        val zones = mutableListOf<ClosedFloatingPointRange<Float>>()
        if (level.devices.any { it.id == "dev_obs_console" && (it.poweredOff || it.exploded) }) zones += 1150f..2550f
        if (level.devices.any { it.id == "dev_z2_relay" && (it.poweredOff || it.exploded) }) zones += 2550f..3850f
        if (level.switches.any { it.id == "sw_blackout" && it.activated } ||
            level.devices.any { it.id == "dev_z3_breaker" && (it.poweredOff || it.exploded) }) zones += 3850f..5250f
        if (level.devices.any { it.id == "dev_z4_relay" && (it.poweredOff || it.exploded) }) zones += 5250f..6450f
        return zones
    }

    private fun showToast(m: String) { toastMsg = m; toastTimer = 3.0f }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val idx = event.actionIndex
        val id = event.getPointerId(idx)
        val x = event.getX(idx); val y = event.getY(idx)
        val moved = if (action == MotionEvent.ACTION_MOVE) {
            (0 until event.pointerCount).map { event.getPointerId(it) to PointF(event.getX(it), event.getY(it)) }
        } else emptyList()
        queueEvent {
            if (!::level.isInitialized || !::player.isInitialized) return@queueEvent
            processTouch(action, id, x, y, moved)
        }
        return true
    }

    private fun menuItemCount(): Int = when (screenMode) {
        ScreenMode.SETTINGS -> 5
        ScreenMode.PAUSED -> 6
        ScreenMode.MAIN_MENU -> 7
        else -> 1
    }

    private fun settingsRowRect(i: Int, w: Float, h: Float): RectF {
        val bw = min(w * 0.58f, 820f)
        val bh = h * 0.092f
        val gap = h * 0.022f
        val top = h * 0.23f + i * (bh + gap)
        return RectF(w * 0.5f - bw * 0.5f, top, w * 0.5f + bw * 0.5f, top + bh)
    }

    private fun drawSettingsMenu(c: Canvas, w: Float, h: Float) {
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(228, 238, 244); textAlign = Paint.Align.CENTER; textSize = h * 0.062f; letterSpacing = 0.24f
        }
        c.drawText("SETTINGS", w * 0.5f, h * 0.145f, tp)

        val pf = Paint(Paint.ANTI_ALIAS_FLAG)
        val ps = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val baseLblP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(222, 234, 242); letterSpacing = 0.12f
        }
        val baseValP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(122, 214, 224); textAlign = Paint.Align.RIGHT; letterSpacing = 0.08f
        }
        val rows = listOf("MASTER VOLUME", "MUSIC VOLUME", "SFX VOLUME", "BRIGHTNESS", "BACK")

        rows.forEachIndexed { i, lbl ->
            val r = settingsRowRect(i, w, h)
            val sel = (i == selectedMenuIdx)
            pf.color = if (sel) Color.argb(196, 26, 46, 56) else Color.argb(154, 10, 16, 22)
            ps.color = if (sel) Color.argb(232, 118, 218, 228) else Color.argb(110, 88, 108, 118)
            ps.strokeWidth = if (sel) 2.6f else 1.6f
            c.drawRoundRect(r, 12f, 12f, pf)
            c.drawRoundRect(r, 12f, 12f, ps)

            val lblP = Paint(baseLblP).apply { textSize = r.height() * 0.29f }
            val valP = Paint(baseValP).apply { textSize = r.height() * 0.28f }

            if (i == 4) {
                val centerP = Paint(lblP).apply { textAlign = Paint.Align.CENTER }
                c.drawText(lbl, r.centerX(), r.centerY() + centerP.textSize * 0.36f, centerP)
                return@forEachIndexed
            }

            val padX = r.width() * 0.045f
            val lblMaxW = r.width() * 0.36f
            val lmw = lblP.measureText(lbl)
            if (lmw > lblMaxW && lmw > 1f) lblP.textSize *= (lblMaxW / lmw)
            c.drawText(lbl, r.left + padX, r.centerY() + lblP.textSize * 0.36f, lblP)

            val frac = when (i) {
                0 -> audio.masterVolume
                1 -> audio.ambientVolume
                2 -> audio.sfxVolume
                else -> ((brightnessOffset + 0.50f) / 1.00f).coerceIn(0f, 1f)
            }
            val valTxt = when (i) {
                0 -> "${(audio.masterVolume * 100).roundToInt()}%"
                1 -> "${(audio.ambientVolume * 100).roundToInt()}%"
                2 -> "${(audio.sfxVolume * 100).roundToInt()}%"
                else -> {
                    val pct = (brightnessOffset * 100).roundToInt()
                    "${if (pct > 0) "+" else ""}$pct%"
                }
            }

            val trackL = r.left + r.width() * 0.44f
            val trackR = r.right - r.width() * 0.19f
            val trackH = max(8f, r.height() * 0.14f)
            val cy = r.centerY()
            val knobR = max(11f, r.height() * 0.20f)
            val knobX = trackL + (trackR - trackL) * frac.coerceIn(0f, 1f)

            // Slider groove
            c.drawRoundRect(trackL, cy - trackH * 0.5f, trackR, cy + trackH * 0.5f, trackH * 0.5f, trackH * 0.5f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(180, 6, 10, 14) })
            // Active fill
            val fillCol = if (sel) Color.rgb(112, 226, 236) else Color.rgb(84, 178, 190)
            c.drawRoundRect(trackL, cy - trackH * 0.5f, max(trackL + trackH, knobX), cy + trackH * 0.5f, trackH * 0.5f, trackH * 0.5f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillCol })
            // Tactile thumb knob
            c.drawCircle(knobX, cy, knobR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (sel) Color.rgb(218, 248, 252) else Color.rgb(172, 212, 220)
            })
            c.drawCircle(knobX, cy, knobR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(200, 18, 42, 50); style = Paint.Style.STROKE; strokeWidth = 2.2f
            })

            valP.color = Color.rgb(186, 226, 234)
            c.drawText(valTxt, r.right - padX, cy + valP.textSize * 0.36f, valP)
        }
    }

    private fun applySettingsSlider(row: Int, frac: Float, pingSfx: Boolean) {
        if (!frac.isFinite()) return
        val f = frac.coerceIn(0f, 1f)
        when (row) {
            0 -> { audio.masterVolume = f; audio.applyMusicVolume() }
            1 -> { audio.ambientVolume = f; audio.applyMusicVolume() }
            2 -> {
                audio.sfxVolume = f
                val now = System.currentTimeMillis()
                if (pingSfx && now - lastSfxTestMs > 180L) {
                    lastSfxTestMs = now
                    audio.playSfx("switch_throw", 0.70f)
                }
            }
            3 -> brightnessOffset = (-0.50f + f * 1.00f).coerceIn(-0.50f, 0.50f)
        }
        saveSettings()
    }

    private fun stepSettingRow(row: Int, dir: Int) {
        when (row) {
            0 -> applySettingsSlider(0, ((audio.masterVolume * 20).roundToInt() + dir) / 20f, false)
            1 -> applySettingsSlider(1, ((audio.ambientVolume * 20).roundToInt() + dir) / 20f, false)
            2 -> applySettingsSlider(2, ((audio.sfxVolume * 20).roundToInt() + dir) / 20f, true)
            3 -> { brightnessOffset = (brightnessOffset + dir * 0.05f).coerceIn(-0.50f, 0.50f); saveSettings() }
        }
    }

    private fun processTouch(action: Int, id: Int, x: Float, y: Float, movedPointers: List<Pair<Int, PointF>>) {
        if (screenMode != ScreenMode.PLAYING) {
            if (screenMode == ScreenMode.SETTINGS) {
                val w = screenW.toFloat(); val h = screenH.toFloat()
                when (action) {
                    MotionEvent.ACTION_DOWN -> {
                        settingsDragRow = -1
                        for (i in 0 until 5) {
                            val r = settingsRowRect(i, w, h)
                            if (r.contains(x, y)) {
                                selectedMenuIdx = i
                                if (i in 0..3) {
                                    val tL = r.left + r.width() * 0.44f
                                    val tR = r.right - r.width() * 0.19f
                                    val knobR = max(11f, r.height() * 0.20f)
                                    // Only drag/set when touching the slider track region so tapping the label or value never mutes to 0% or slams to 100%.
                                    if (x >= tL - knobR * 1.4f && x <= tR + knobR * 1.4f) {
                                        settingsDragRow = i
                                        applySettingsSlider(i, (x - tL) / max(1f, tR - tL), true)
                                    }
                                } else {
                                    activateMenuItem(i)
                                }
                                break
                            }
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (settingsDragRow != -1) {
                            val r = settingsRowRect(settingsDragRow, w, h)
                            val tL = r.left + r.width() * 0.44f
                            val tR = r.right - r.width() * 0.19f
                            applySettingsSlider(settingsDragRow, (x - tL) / max(1f, tR - tL), true)
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> settingsDragRow = -1
                }
                return
            }
            if (action == MotionEvent.ACTION_DOWN) handleMenuTap(x, y)
            return
        }
        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                activeTouches[id] = PointF(x, y)
                val hitPause = hypot(x - pauseCx, y - pauseCy) <= pauseR * 1.40f
                if (hitPause) {
                    selectedMenuIdx = 0; joyPointerId = -1; touchJoyX = 0f; touchJoyY = 0f; screenMode = ScreenMode.PAUSED
                    return
                }

                // --- DEVICE LINK TOUCH CONTROLS (same permanent gamepad diamond + shoulders!) ---
                if (controlMode == ControlMode.DEVICE_LINK) {
                    val hitA = hypot(x - btnACx, y - btnACy) <= btnFaceR * 1.15f
                    val hitB = hypot(x - btnBCx, y - btnBCy) <= btnFaceR * 1.15f
                    val hitX = hypot(x - btnXCx, y - btnXCy) <= btnFaceR * 1.15f
                    val hitY = hypot(x - btnYCx, y - btnYCy) <= btnFaceR * 1.15f
                    val hitLb = hypot(x - btnLbCx, y - btnLbCy) <= btnShR * 1.18f
                    val hitRb = hypot(x - btnRbCx, y - btnRbCy) <= btnShR * 1.18f
                    val hitRightBtn = hitA || hitB || hitX || hitY || hitLb || hitRb
                    val claimedJoy = !hitRightBtn && joyPointerId == -1 && hypot(x - joyBaseCx, y - joyBaseCy) <= joyOuterR * 1.48f
                    if (claimedJoy) { joyPointerId = id; updateTouchJoystick(x, y) }
                    val dummySounds = mutableListOf<SoundEvent>()
                    when {
                        hitB || hitY -> exitLinkMode()
                        hitA -> triggerLinkPrimaryAction(dummySounds)
                        hitX -> triggerLinkLure()
                        hitLb -> triggerLinkTogglePower()
                        hitRb -> triggerLinkOverheat()
                        !claimedJoy && !hitRightBtn -> {
                            linkDragPointerId = id
                            linkDragStartX = x
                            linkDragStartY = y
                            linkDragLastX = x
                            linkDragLastY = y
                            linkDragMoved = false
                        }
                    }
                    return
                }

                // --- ROBOT POSSESS TOUCH CONTROLS (same permanent gamepad diamond + shoulders!) ---
                if (controlMode == ControlMode.ROBOT_POSSESS) {
                    val hitA = hypot(x - btnACx, y - btnACy) <= btnFaceR * 1.15f
                    val hitB = hypot(x - btnBCx, y - btnBCy) <= btnFaceR * 1.15f
                    val hitX = hypot(x - btnXCx, y - btnXCy) <= btnFaceR * 1.15f
                    val hitY = hypot(x - btnYCx, y - btnYCy) <= btnFaceR * 1.15f
                    val hitLb = hypot(x - btnLbCx, y - btnLbCy) <= btnShR * 1.18f
                    val hitRb = hypot(x - btnRbCx, y - btnRbCy) <= btnShR * 1.18f
                    val hitRt = hypot(x - btnRtCx, y - btnRtCy) <= btnRtR * 1.25f
                    val hitRightBtn = hitA || hitB || hitX || hitY || hitLb || hitRb || hitRt
                    val claimedJoy = !hitRightBtn && joyPointerId == -1 && hypot(x - joyBaseCx, y - joyBaseCy) <= joyOuterR * 1.48f
                    if (claimedJoy) { joyPointerId = id; updateTouchJoystick(x, y) }
                    when {
                        hitB || hitY -> ejectFromRobot(destroyed = false)
                        hitA -> input.interactPressed = true
                        hitX -> triggerPossessedRobotLure()
                        hitLb -> powerDownPossessedRobot()
                        hitRb -> armPossessedRobotSelfDestruct()
                    }
                    return
                }

                if (controlMode == ControlMode.OUTLET_WARP) return

                // --- NORMAL ALIEN TOUCH CONTROLS (same permanent gamepad diamond + shoulders!) ---
                val hitA = hypot(x - btnACx, y - btnACy) <= btnFaceR * 1.15f
                val hitB = hypot(x - btnBCx, y - btnBCy) <= btnFaceR * 1.15f
                val hitX = hypot(x - btnXCx, y - btnXCy) <= btnFaceR * 1.15f
                val hitY = hypot(x - btnYCx, y - btnYCy) <= btnFaceR * 1.15f
                val hitLb = hypot(x - btnLbCx, y - btnLbCy) <= btnShR * 1.20f
                val hitRt = hypot(x - btnRtCx, y - btnRtCy) <= btnRtR * 1.25f
                val hitRightBtn = hitA || hitB || hitX || hitY || hitLb || hitRt
                val claimedJoy = !hitRightBtn && joyPointerId == -1 && hypot(x - joyBaseCx, y - joyBaseCy) <= joyOuterR * 1.48f
                if (claimedJoy) {
                    joyPointerId = id
                    updateTouchJoystick(x, y)
                }
                val onHud = claimedJoy || hitRightBtn
                if (hitA) input.jumpPressed = true
                if (hitB) crouchToggled = !crouchToggled
                if (hitRt) crouchToggled = false // hold RUN stands up cleanly (ceiling still blocks inside vents!)
                if (hitX) input.interactPressed = true
                if (hitY) enterLinkMode()

                if (!onHud) {
                    val nowMs = System.currentTimeMillis()
                    if (nowMs - lastTapTimeMs < 350L && hypot(x - lastTapX, y - lastTapY) < 72f) {
                        val scale = screenH / viewH
                        val wx = camX + x / scale; val wy = camY + y / scale
                        player.moveTarget = Vec2(wx, wy)
                        player.autoInteractSwitchId = level.switches.firstOrNull { hypot(it.x - wx, it.y - 30f - wy) < 56f }?.id
                        tapRipples += TapRipple(wx, wy)
                        lastTapTimeMs = 0L
                    } else {
                        lastTapTimeMs = nowMs; lastTapX = x; lastTapY = y
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                for ((pid, pt) in movedPointers) {
                    activeTouches[pid] = pt
                    if (pid == joyPointerId) updateTouchJoystick(pt.x, pt.y)
                    if (controlMode == ControlMode.DEVICE_LINK && pid == linkDragPointerId) {
                        val dx = pt.x - linkDragLastX
                        val dy = pt.y - linkDragLastY
                        linkDragLastX = pt.x
                        linkDragLastY = pt.y
                        if (!linkDragMoved && hypot(pt.x - linkDragStartX, pt.y - linkDragStartY) > 10f) {
                            linkDragMoved = true
                            if (!linkPanActive) {
                                linkPanActive = true
                                linkPanCamX = camX
                                linkPanCamY = camY
                            }
                        }
                        if (linkDragMoved) {
                            val scale = screenH / viewH
                            linkPanCamX = (linkPanCamX - dx / scale).coerceIn(0f, max(0f, level.worldWidth - viewW))
                            linkPanCamY = (linkPanCamY - dy / scale).coerceIn(55f, 195f)
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                activeTouches.remove(id)
                if (id == joyPointerId) {
                    joyPointerId = -1; touchJoyX = 0f; touchJoyY = 0f
                }
                if (id == linkDragPointerId) {
                    if (controlMode == ControlMode.DEVICE_LINK && !linkDragMoved) {
                        val scale = screenH / viewH
                        val wx = camX + x / scale
                        val wy = camY + y / scale
                        val hitIdx = linkTargets.indices.minByOrNull { hypot(linkTargets[it].x - wx, linkTargets[it].y - wy) }
                        if (hitIdx != null && hypot(linkTargets[hitIdx].x - wx, linkTargets[hitIdx].y - wy) <= 78f) {
                            linkIdx = hitIdx
                            linkPanActive = false
                            glitchSpike = max(glitchSpike, 0.22f)
                            currentLinkFocusPoint()?.let { (fx, fy) ->
                                possessBoltTargetX = fx; possessBoltTargetY = fy; possessBoltTimer = 0.28f
                            }
                            audio.playSfx("switch_throw", 0.35f, 0f, 1.55f)
                        } else {
                            val oor = outOfRangeTargets()
                            val oorHit = oor.minByOrNull { hypot(it.x - wx, it.y - wy) }
                            if (oorHit != null && hypot(oorHit.x - wx, oorHit.y - wy) <= 86f) {
                                outOfRangeFocusX = oorHit.x
                                outOfRangeFocusY = oorHit.y
                                outOfRangeTimer = 1.8f
                                audio.playSfx("switch_throw", 0.28f, 0f, 0.62f)
                                showToast("OUT OF RANGE")
                            }
                        }
                    }
                    linkDragPointerId = -1
                    linkDragMoved = false
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                activeTouches.clear()
                joyPointerId = -1; touchJoyX = 0f; touchJoyY = 0f
                linkDragPointerId = -1; linkDragMoved = false
            }
        }
    }

    private fun handleMenuTap(x: Float, y: Float) {
        when (screenMode) {
            ScreenMode.CHAPTER_COMPLETE -> {
                when {
                    progOverlay.completeRegRect.contains(x, y) -> {
                        prevRegMode = ScreenMode.MAIN_MENU
                        screenMode = ScreenMode.REGISTRY
                    }
                    progOverlay.completeMenuRect.contains(x, y) -> {
                        selectedMenuIdx = defaultMainMenuIdx()
                        screenMode = ScreenMode.MAIN_MENU
                    }
                }
                return
            }
            ScreenMode.REGISTRY -> {
                when {
                    progOverlay.regBackRect.contains(x, y) -> screenMode = prevRegMode
                    progOverlay.regPrevRect.contains(x, y) && regPage > 0 -> { regPage -= 1; regSelectedIdx = 0 }
                    progOverlay.regNextRect.contains(x, y) && regPage < 4 -> { regPage += 1; regSelectedIdx = 0 }
                    else -> {
                        for (i in 0 until 10) {
                            if (progOverlay.registrySlotRects[i].contains(x, y)) {
                                regSelectedIdx = i
                                audio.playSfx("switch_throw", 0.35f, 0f, 1.45f)
                                break
                            }
                        }
                    }
                }
                return
            }
            ScreenMode.STATS -> {
                when {
                    progOverlay.statsBackRect.contains(x, y) -> screenMode = prevStatsMode
                    progOverlay.statsGjRect.contains(x, y) -> {
                        prevGjMode = ScreenMode.STATS
                        screenMode = ScreenMode.GAMEJOLT
                    }
                }
                return
            }
            ScreenMode.GAMEJOLT -> {
                when {
                    progOverlay.gjBackRect.contains(x, y) -> screenMode = prevGjMode
                    progOverlay.gjSignInRect.contains(x, y) -> showGameJoltSignInDialog()
                    progOverlay.gjSyncRect.contains(x, y) && gameJolt.isReady && !gameJolt.isBusy -> {
                        gameJolt.authenticateAndSync { msg ->
                            queueEvent { showToast(msg.uppercase()) }
                        }
                    }
                    progOverlay.gjSignOutRect.contains(x, y) && gameJolt.hasUserCredentials -> {
                        gameJolt.signOut()
                        showToast("SIGNED OUT")
                    }
                }
                return
            }
            ScreenMode.MAIN_MENU -> {
                when {
                    mainPillRegRect.contains(x, y) -> { prevRegMode = ScreenMode.MAIN_MENU; screenMode = ScreenMode.REGISTRY; return }
                    mainPillStatsRect.contains(x, y) -> { prevStatsMode = ScreenMode.MAIN_MENU; screenMode = ScreenMode.STATS; return }
                    mainPillGjRect.contains(x, y) -> { prevGjMode = ScreenMode.MAIN_MENU; screenMode = ScreenMode.GAMEJOLT; return }
                }
            }
            else -> {}
        }
        val w = screenW.toFloat(); val h = screenH.toFloat()
        val bw = min(w * 0.36f, 440f)
        val bh = h * (if (screenMode == ScreenMode.PAUSED) 0.078f else 0.082f)
        val gap = h * (if (screenMode == ScreenMode.PAUSED) 0.016f else 0.018f)
        val startY = h * (if (screenMode == ScreenMode.PAUSED) 0.27f else 0.35f)
        if (x < w * 0.5f - bw * 0.5f || x > w * 0.5f + bw * 0.5f || y < startY) return
        activateMenuItem(((y - startY) / (bh + gap)).toInt())
    }

    private fun activateMenuItem(idx: Int) {
        when (screenMode) {
            ScreenMode.MAIN_MENU -> when (idx) {
                0 -> if (hasSaveFile) continueGame()
                1 -> startNewGame()
                2 -> { prevMenuMode = ScreenMode.MAIN_MENU; selectedMenuIdx = 0; screenMode = ScreenMode.SETTINGS }
                3 -> onExitApp()
                4 -> { prevRegMode = ScreenMode.MAIN_MENU; screenMode = ScreenMode.REGISTRY }
                5 -> { prevStatsMode = ScreenMode.MAIN_MENU; screenMode = ScreenMode.STATS }
                6 -> { prevGjMode = ScreenMode.MAIN_MENU; screenMode = ScreenMode.GAMEJOLT }
            }
            ScreenMode.PAUSED -> when (idx) {
                0 -> screenMode = ScreenMode.PLAYING
                1 -> { prevRegMode = ScreenMode.PAUSED; screenMode = ScreenMode.REGISTRY }
                2 -> { prevStatsMode = ScreenMode.PAUSED; screenMode = ScreenMode.STATS }
                3 -> restartAtCheckpoint()
                4 -> { prevMenuMode = ScreenMode.PAUSED; selectedMenuIdx = 0; screenMode = ScreenMode.SETTINGS }
                5 -> { selectedMenuIdx = defaultMainMenuIdx(); screenMode = ScreenMode.MAIN_MENU }
            }
            ScreenMode.SETTINGS -> when (idx) {
                0 -> applySettingsSlider(0, if (audio.masterVolume >= 0.99f) 0.10f else audio.masterVolume + 0.10f, false)
                1 -> applySettingsSlider(1, if (audio.ambientVolume >= 0.99f) 0.10f else audio.ambientVolume + 0.10f, false)
                2 -> applySettingsSlider(2, if (audio.sfxVolume >= 0.99f) 0.10f else audio.sfxVolume + 0.10f, true)
                3 -> { brightnessOffset = if (brightnessOffset >= 0.499f) -0.50f else (brightnessOffset + 0.10f).coerceAtMost(0.50f); saveSettings() }
                4 -> {
                    selectedMenuIdx = if (prevMenuMode == ScreenMode.MAIN_MENU) defaultMainMenuIdx() else 0
                    settingsDragRow = -1
                    screenMode = prevMenuMode
                }
            }
            ScreenMode.CHAPTER_COMPLETE -> { selectedMenuIdx = defaultMainMenuIdx(); screenMode = ScreenMode.MAIN_MENU }
            else -> {}
        }
    }

    private fun moveMenuSelection(delta: Int) {
        val count = menuItemCount()
        var next = (selectedMenuIdx + delta + count) % count
        if (screenMode == ScreenMode.MAIN_MENU && !hasSaveFile && next == 0) {
            next = (next + delta + count) % count
        }
        selectedMenuIdx = next
    }

    private fun triggerLeftTriggerAction() {
        if (screenMode == ScreenMode.REGISTRY) {
            if (regPage > 0) { regPage -= 1; regSelectedIdx = 0 }
        }
    }

    private fun triggerRightTriggerAction() {
        if (screenMode == ScreenMode.REGISTRY) {
            if (regPage < 4) { regPage += 1; regSelectedIdx = 0 }
            return
        }
        if (screenMode == ScreenMode.PLAYING && (controlMode == ControlMode.ALIEN || controlMode == ControlMode.ROBOT_POSSESS)) {
            crouchToggled = false
        }
    }

    private fun triggerPossessedRobotLure() {
        possessedRobot?.let { vr ->
            emitLureFrom(vr.x, vr.centerY(), null)
        }
    }

    private fun powerDownPossessedRobot() {
        val vr = possessedRobot ?: return
        vr.startReboot()
        vr.rebootTimer = 5.5f
        progression.recordNeutralization("volt_off_${vr.id}", NeutralizationKind.DISABLED)
        possessedRobot = null
        controlMode = ControlMode.ALIEN
        audio.playSfx("switch_throw", 0.78f)
        showToast("ROBOT POWERED DOWN")
    }

    private fun armPossessedRobotSelfDestruct() {
        possessedRobot?.let { vr ->
            if (!vr.overheating && !vr.isDead) {
                vr.overheating = true
                vr.overheatTimer = 0f
                audio.playSfx("overheat_warn", 0.92f)
                showToast("SELF-DESTRUCT ARMED!")
            }
        }
    }

    fun handleGenericMotion(event: MotionEvent): Boolean {
        val rawX = event.getAxisValue(MotionEvent.AXIS_X)
        val rawY = event.getAxisValue(MotionEvent.AXIS_Y)
        val rawRX = event.getAxisValue(MotionEvent.AXIS_Z)
        val rawRY = event.getAxisValue(MotionEvent.AXIS_RZ)
        val hX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val lt = max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE))
        val rt = max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS))
        queueEvent {
            if (!::level.isInitialized || !::player.isInitialized) return@queueEvent
            val rawMag = hypot(rawX, rawY)
            if (rawMag <= 0.14f) {
                joyX = 0f; joyY = 0f
            } else {
                val clamped = min(rawMag, 1f)
                val norm = (clamped - 0.14f) / (1f - 0.14f)
                joyX = (rawX / rawMag) * norm
                joyY = (rawY / rawMag) * norm
            }
            val rawRMag = hypot(rawRX, rawRY)
            if (rawRMag <= 0.16f) {
                rJoyX = 0f; rJoyY = 0f
            } else {
                val clamped = min(rawRMag, 1f)
                val norm = (clamped - 0.16f) / (1f - 0.16f)
                rJoyX = (rawRX / rawRMag) * norm
                rJoyY = (rawRY / rawRMag) * norm
            }
            hatX = hX; hatY = hY
            lTriggerHeld = lt > 0.35f
            rTriggerHeld = rt > 0.35f
            if (lTriggerHeld && !lTriggerPrev) triggerLeftTriggerAction()
            if (rTriggerHeld && !rTriggerPrev) triggerRightTriggerAction()
            lTriggerPrev = lTriggerHeld
            rTriggerPrev = rTriggerHeld

            if (screenMode != ScreenMode.PLAYING) {
                val navY = when {
                    abs(hatY) > 0.5f -> hatY
                    abs(joyY) > 0.5f -> joyY
                    else -> rJoyY
                }
                val dir = when { navY > 0.55f -> 1; navY < -0.55f -> -1; else -> 0 }
                if (dir != 0 && dir != menuNavDirPrev) {
                    if (screenMode == ScreenMode.REGISTRY) regSelectedIdx = (regSelectedIdx + if (dir > 0) 2 else 8) % 10
                    else moveMenuSelection(dir)
                }
                menuNavDirPrev = dir

                val navX = when {
                    abs(hatX) > 0.5f -> hatX
                    abs(joyX) > 0.5f -> joyX
                    else -> rJoyX
                }
                val xDir = when { navX > 0.55f -> 1; navX < -0.55f -> -1; else -> 0 }
                if (xDir != 0 && xDir != menuNavXPrev) {
                    if (screenMode == ScreenMode.SETTINGS) stepSettingRow(selectedMenuIdx, xDir)
                    else if (screenMode == ScreenMode.REGISTRY) {
                        val nextPage = (regPage + xDir).coerceIn(0, 4)
                        if (nextPage != regPage) { regPage = nextPage; regSelectedIdx = 0 }
                    } else if (screenMode == ScreenMode.MAIN_MENU && selectedMenuIdx in 4..6) {
                        selectedMenuIdx = 4 + ((selectedMenuIdx - 4 + xDir + 3) % 3)
                    }
                }
                menuNavXPrev = xDir
            }
        }
        return true
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        val handledCodes = setOf(
            KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_S,
            KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_F, KeyEvent.KEYCODE_Q, KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_4,
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_ESCAPE,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2,
            KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR,
            KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_MODE
        )
        if (code !in handledCodes) return false
        val action = event.action; val repeatCount = event.repeatCount
        queueEvent {
            if (!::level.isInitialized || !::player.isInitialized) return@queueEvent
            if (action == KeyEvent.ACTION_DOWN) {
                if (repeatCount > 0) return@queueEvent
                keysDown += code
                if (screenMode != ScreenMode.PLAYING) {
                    when (code) {
                        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> {
                            if (screenMode == ScreenMode.REGISTRY) regSelectedIdx = (regSelectedIdx + 8) % 10
                            else moveMenuSelection(-1)
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> {
                            if (screenMode == ScreenMode.REGISTRY) regSelectedIdx = (regSelectedIdx + 2) % 10
                            else moveMenuSelection(1)
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> {
                            if (screenMode == ScreenMode.SETTINGS) stepSettingRow(selectedMenuIdx, -1)
                            else if (screenMode == ScreenMode.REGISTRY && regPage > 0) { regPage -= 1; regSelectedIdx = 0 }
                            else if (screenMode == ScreenMode.MAIN_MENU && selectedMenuIdx in 4..6) {
                                selectedMenuIdx = 4 + ((selectedMenuIdx - 4 + 2) % 3)
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> {
                            if (screenMode == ScreenMode.SETTINGS) stepSettingRow(selectedMenuIdx, 1)
                            else if (screenMode == ScreenMode.REGISTRY && regPage < 4) { regPage += 1; regSelectedIdx = 0 }
                            else if (screenMode == ScreenMode.MAIN_MENU && selectedMenuIdx in 4..6) {
                                selectedMenuIdx = 4 + ((selectedMenuIdx - 4 + 1) % 3)
                            }
                        }
                        KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_L2 -> {
                            if (screenMode == ScreenMode.REGISTRY && regPage > 0) { regPage -= 1; regSelectedIdx = 0 }
                        }
                        KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_R2 -> {
                            if (screenMode == ScreenMode.REGISTRY && regPage < 4) { regPage += 1; regSelectedIdx = 0 }
                        }
                        KeyEvent.KEYCODE_BUTTON_X -> {
                            when (screenMode) {
                                ScreenMode.MAIN_MENU -> { prevRegMode = ScreenMode.MAIN_MENU; screenMode = ScreenMode.REGISTRY }
                                ScreenMode.STATS -> { prevGjMode = ScreenMode.STATS; screenMode = ScreenMode.GAMEJOLT }
                                ScreenMode.GAMEJOLT -> showGameJoltSignInDialog()
                                ScreenMode.CHAPTER_COMPLETE -> { prevRegMode = ScreenMode.MAIN_MENU; screenMode = ScreenMode.REGISTRY }
                                else -> {}
                            }
                        }
                        KeyEvent.KEYCODE_BUTTON_Y -> {
                            when (screenMode) {
                                ScreenMode.MAIN_MENU -> { prevStatsMode = ScreenMode.MAIN_MENU; screenMode = ScreenMode.STATS }
                                ScreenMode.GAMEJOLT -> if (gameJolt.isReady && !gameJolt.isBusy) {
                                    gameJolt.authenticateAndSync { msg -> queueEvent { showToast(msg.uppercase()) } }
                                }
                                else -> {}
                            }
                        }
                        KeyEvent.KEYCODE_BUTTON_THUMBR -> {
                            when (screenMode) {
                                ScreenMode.MAIN_MENU -> { prevGjMode = ScreenMode.MAIN_MENU; screenMode = ScreenMode.GAMEJOLT }
                                ScreenMode.STATS -> { prevGjMode = ScreenMode.STATS; screenMode = ScreenMode.GAMEJOLT }
                                ScreenMode.GAMEJOLT -> if (gameJolt.hasUserCredentials) {
                                    gameJolt.signOut()
                                    showToast("SIGNED OUT")
                                }
                                else -> {}
                            }
                        }
                        KeyEvent.KEYCODE_BUTTON_SELECT -> {
                            when (screenMode) {
                                ScreenMode.REGISTRY -> screenMode = prevRegMode
                                ScreenMode.MAIN_MENU -> { prevRegMode = ScreenMode.MAIN_MENU; screenMode = ScreenMode.REGISTRY }
                                ScreenMode.PAUSED -> { prevRegMode = ScreenMode.PAUSED; screenMode = ScreenMode.REGISTRY }
                                else -> {}
                            }
                        }
                        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_SPACE -> activateMenuItem(selectedMenuIdx)
                        KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_THUMBL,
                        KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_MODE, KeyEvent.KEYCODE_ESCAPE -> {
                            when (screenMode) {
                                ScreenMode.SETTINGS -> {
                                    selectedMenuIdx = if (prevMenuMode == ScreenMode.MAIN_MENU) defaultMainMenuIdx() else 0
                                    settingsDragRow = -1
                                    screenMode = prevMenuMode
                                }
                                ScreenMode.REGISTRY -> screenMode = prevRegMode
                                ScreenMode.STATS -> screenMode = prevStatsMode
                                ScreenMode.GAMEJOLT -> screenMode = prevGjMode
                                ScreenMode.PAUSED -> screenMode = ScreenMode.PLAYING
                                else -> {}
                            }
                        }
                    }
                    return@queueEvent
                }
                when (code) {
                    KeyEvent.KEYCODE_F, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_BUTTON_Y -> {
                        if (controlMode == ControlMode.ALIEN) enterLinkMode()
                        else if (controlMode == ControlMode.DEVICE_LINK || controlMode == ControlMode.ROBOT_POSSESS) exitLinkMode()
                    }
                    KeyEvent.KEYCODE_1 -> if (controlMode == ControlMode.DEVICE_LINK) triggerLinkTogglePower()
                    KeyEvent.KEYCODE_2 -> if (controlMode == ControlMode.DEVICE_LINK) triggerLinkLure()
                    KeyEvent.KEYCODE_3 -> {
                        if (controlMode == ControlMode.DEVICE_LINK) triggerLinkOverheat()
                        else if (controlMode == ControlMode.ROBOT_POSSESS) armPossessedRobotSelfDestruct()
                    }
                    KeyEvent.KEYCODE_4 -> if (controlMode == ControlMode.DEVICE_LINK) triggerLinkPrimaryAction(mutableListOf())
                    KeyEvent.KEYCODE_SPACE -> input.jumpPressed = true
                    KeyEvent.KEYCODE_BUTTON_A -> {
                        when (controlMode) {
                            ControlMode.DEVICE_LINK -> input.interactPressed = true
                            ControlMode.ROBOT_POSSESS -> input.interactPressed = true
                            else -> input.jumpPressed = true
                        }
                    }
                    KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_THUMBL -> {
                        if (controlMode == ControlMode.DEVICE_LINK || controlMode == ControlMode.ROBOT_POSSESS) exitLinkMode()
                        else crouchToggled = !crouchToggled
                    }
                    KeyEvent.KEYCODE_BUTTON_L1 -> {
                        when (controlMode) {
                            ControlMode.DEVICE_LINK -> triggerLinkTogglePower()
                            ControlMode.ROBOT_POSSESS -> powerDownPossessedRobot()
                            else -> {} // ALIEN holds LB for BLEND in updateInput()
                        }
                    }
                    KeyEvent.KEYCODE_BUTTON_L2 -> {} // ALIEN holds LT for BLEND in updateInput()
                    KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_BUTTON_R2 -> crouchToggled = false
                    KeyEvent.KEYCODE_BUTTON_R1 -> {
                        when (controlMode) {
                            ControlMode.DEVICE_LINK -> triggerLinkOverheat()
                            ControlMode.ROBOT_POSSESS -> armPossessedRobotSelfDestruct()
                            else -> {}
                        }
                    }
                    KeyEvent.KEYCODE_E -> input.interactPressed = true
                    KeyEvent.KEYCODE_BUTTON_X -> {
                        when (controlMode) {
                            ControlMode.DEVICE_LINK -> triggerLinkLure()
                            ControlMode.ROBOT_POSSESS -> triggerPossessedRobotLure()
                            else -> input.interactPressed = true
                        }
                    }
                    KeyEvent.KEYCODE_BUTTON_THUMBR -> {
                        when (controlMode) {
                            ControlMode.DEVICE_LINK -> triggerLinkOverheat()
                            ControlMode.ROBOT_POSSESS -> armPossessedRobotSelfDestruct()
                            else -> input.interactPressed = true
                        }
                    }
                    KeyEvent.KEYCODE_BUTTON_SELECT -> {
                        prevRegMode = ScreenMode.PLAYING
                        screenMode = ScreenMode.REGISTRY
                    }
                    KeyEvent.KEYCODE_BUTTON_MODE -> {
                        selectedMenuIdx = 0
                        screenMode = ScreenMode.PAUSED
                    }
                    KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_ESCAPE -> {
                        if (controlMode == ControlMode.DEVICE_LINK || controlMode == ControlMode.ROBOT_POSSESS) exitLinkMode()
                        else { selectedMenuIdx = 0; screenMode = ScreenMode.PAUSED }
                    }
                }
            } else if (action == KeyEvent.ACTION_UP) {
                keysDown -= code
            }
        }
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean = if (event != null) handleKeyEvent(event) else super.onKeyDown(keyCode, event)
    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean = if (event != null) handleKeyEvent(event) else super.onKeyUp(keyCode, event)
    fun onHostPause() { audio.pauseAll(); queueEvent { if (screenMode == ScreenMode.PLAYING) screenMode = ScreenMode.PAUSED } }
    fun onHostResume() { audio.startStems() }
    fun onHostDestroy() { gameJolt.shutdown(); audio.release() }
}

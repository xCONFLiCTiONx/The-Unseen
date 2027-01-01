package com.burrowbound.theunseen.game

import android.content.Context
import android.graphics.*
import android.opengl.GLSurfaceView
import android.view.KeyEvent
import android.view.MotionEvent
import com.burrowbound.theunseen.engine.*
import com.burrowbound.theunseen.gl.Renderer2D
import com.burrowbound.theunseen.gl.TexturePair
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

enum class ScreenMode {
    MAIN_MENU, PLAYING, PAUSED, SETTINGS, CHAPTER_COMPLETE
}

class UnseenGLSurfaceView(
    context: Context,
    private val debugStartX: Float = -1f,
    private val debugVision: String = "",
    private val onExitApp: () -> Unit
) : GLSurfaceView(context), GLSurfaceView.Renderer {

    private val prefs = context.getSharedPreferences("the_unseen_v3", Context.MODE_PRIVATE)
    private val audio = AudioEngine(context)
    private lateinit var renderer: Renderer2D
    private lateinit var level: Chapter1Containment
    private lateinit var player: AlienPlayer
    private lateinit var atmosphere: AtmosphereSystem

    private lateinit var alienTex: TexturePair
    private lateinit var soldierTex: TexturePair
    private lateinit var dogTex: TexturePair
    private lateinit var droneTex: TexturePair
    private lateinit var heavyTex: TexturePair

    private var screenW = 1920
    private var screenH = 1080
    private val viewH = 580f
    private var viewW = 1030f

    @Volatile private var screenMode = ScreenMode.MAIN_MENU
    private var prevMenuMode = ScreenMode.MAIN_MENU

    private var camX = 0f
    private var camY = 60f
    private var shakeAmt = 0f
    private var timeSec = 0f
    private var hitstopTimer = 0f
    private var closeCallFlash = 0f
    private var alarmTimer = 7f
    private var dripTimer = 3f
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

    private var strobeEnabled = false
    private var strobeClock = 0f
    private var strobeLevel = 0f
    private var manualStrobeTimer = 0f

    private var joyX = 0f
    private var joyY = 0f
    private var hatX = 0f
    private var hatY = 0f
    private var rTriggerHeld = false
    private var menuNavDirPrev = 0
    private var menuNavXPrev = 0
    private var selectedMenuIdx = 0
    private var settingsDragRow = -1
    private var lastSfxTestMs = 0L

    // Mobile controls: sticky duck toggle + strict hold-to-run!
    private var crouchToggled = false

    // Minimalist HUD geometry: 360° analog thumbpad + right-side action cluster
    private var joyBaseCx = 0f; private var joyBaseCy = 0f
    private var joyOuterR = 88f; private var joyKnobR = 36f
    private var joyPointerId = -1
    private var touchJoyX = 0f; private var touchJoyY = 0f
    private var jumpCx = 0f; private var jumpCy = 0f; private var jumpR = 64f
    private var duckCx = 0f; private var duckCy = 0f; private var duckR = 52f
    private var runCx = 0f; private var runCy = 0f; private var runR = 48f
    private var useCx = 0f; private var useCy = 0f; private var useR = 46f
    private var camoCx = 0f; private var camoCy = 0f; private var camoR = 48f
    private var pauseCx = 0f; private var pauseCy = 0f; private var pauseR = 30f

    private var uiBitmap: Bitmap? = null
    private var uiCanvas: Canvas? = null
    private val stencilType = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)

    init {
        setEGLContextClientVersion(3)
        setRenderer(this)
        renderMode = RENDERMODE_CONTINUOUSLY
        isFocusable = true
        isFocusableInTouchMode = true
        loadSettings()
    }

    private fun loadSettings() {
        audio.masterVolume = prefs.getFloat("vol_master", 0.92f).coerceIn(0f, 1f)
        audio.ambientVolume = prefs.getFloat("vol_ambient", 0.85f).coerceIn(0f, 1f)
        audio.sfxVolume = prefs.getFloat("vol_sfx", 0.96f).coerceIn(0f, 1f)
        brightnessOffset = prefs.getFloat("brightness_v2", 0.0f).coerceIn(-0.50f, 0.50f)
        strobeEnabled = prefs.getBoolean("strobe_enabled", false)
        checkpointX = prefs.getFloat("cp_x", 210f)
        checkpointY = prefs.getFloat("cp_y", 540f)
        audio.applyMusicVolume()
    }

    private fun saveSettings() {
        prefs.edit()
            .putFloat("vol_master", audio.masterVolume)
            .putFloat("vol_ambient", audio.ambientVolume)
            .putFloat("vol_sfx", audio.sfxVolume)
            .putFloat("brightness_v2", brightnessOffset)
            .putBoolean("strobe_enabled", strobeEnabled)
            .apply()
    }

    private fun saveCheckpoint(cx: Float, cy: Float) {
        checkpointX = cx; checkpointY = cy
        prefs.edit().putFloat("cp_x", cx).putFloat("cp_y", cy).apply()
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

        val alienMeta = tm.loadSheetMeta("alien", "sprites/alien_sheet.json")
        val soldierMeta = tm.loadSheetMeta("soldier", "sprites/soldier_sheet.json")
        val dogMeta = tm.loadSheetMeta("dog", "sprites/dog_sheet.json")
        val droneMeta = tm.loadSheetMeta("drone", "sprites/drone_sheet.json")
        val heavyMeta = tm.loadSheetMeta("heavy", "sprites/heavy_sheet.json")

        val envPairs = listOf(
            "wall_concrete" to true, "wall_lab_window" to false, "wall_pipes" to false,
            "floor_grating" to true, "containment_pod_broken" to false, "containment_pod_intact" to false,
            "machinery_turbine" to false, "lab_console" to false, "hazmat_rack" to false,
            "crate_steel" to false, "bulkhead_door" to false, "electrical_breaker" to false,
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

        level = Chapter1Containment(soldierMeta, dogMeta, droneMeta, heavyMeta)
        player = AlienPlayer(level.startX, level.startY, alienMeta)
        atmosphere = AtmosphereSystem(level.worldWidth, level.ceilingY, level.floorY, level.exteriorStartX)
        audio.startStems()

        if (debugStartX >= 0f) {
            player.resetTo(debugStartX, level.floorY)
            camX = (debugStartX - viewW * 0.42f).coerceIn(0f, max(0f, level.worldWidth - viewW))
            camY = 60f
            screenMode = ScreenMode.PLAYING
            if (debugVision == "strobe") {
                strobeEnabled = true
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
            if (screenMode == ScreenMode.MAIN_MENU) {
                camX = 0f
                camY = 62f + sin(timeSec * 0.55f) * 3f
            }
            atmosphere.update(rawDt, timeSec, camX, viewW, player.x, player.y, 0f, level.soldiers)
            audio.updateDynamicMix(rawDt, 0f, 0f)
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
        renderer.renderLightsAndVolumetrics(lights, solids, cX, viewW, timeSec)
        atmosphere.renderVolumetricAtmosphere(renderer, cX, viewW, timeSec)
        if (player.camoAmount > 0.02f || tracerShots.isNotEmpty()) {
            renderer.beginVolumetricParticles()
            if (player.camoAmount > 0.02f) player.renderCamoAura(renderer, timeSec)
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
        drawUiOverlay(cX, cY)
        renderer.compositeToScreen(
            screenW, screenH, timeSec,
            brightnessOffset, dangerLevel, max(deathFade, chapterFade),
            0f, strobeLevel, uiBitmap,
            ambientR = ambR, ambientG = ambG, ambientB = ambB,
            lightning = if (outBlend > 0.05f) atmosphere.lightningLevel * outBlend else 0f,
            closeCall = closeCallFlash
        )
    }

    private fun updateVisionPulses(dt: Float) {
        if (debugVision == "strobe") {
            strobeLevel = 0.72f
            return
        }
        if (strobeEnabled) {
            strobeClock = (strobeClock + dt) % 3.6f
            val p1 = exp(-((strobeClock - 0.10f) / 0.09f).pow(2f)) * 0.65f
            val p2 = exp(-((strobeClock - 0.34f) / 0.14f).pow(2f)) * 0.42f
            var lvl = max(p1, p2)
            if (manualStrobeTimer > 0f) {
                manualStrobeTimer = max(0f, manualStrobeTimer - dt)
                lvl = max(lvl, (manualStrobeTimer / 0.55f) * 0.75f)
            }
            strobeLevel = lvl
        } else {
            strobeLevel = 0f; manualStrobeTimer = 0f
        }
    }

    private fun triggerCloseCall(ix: Float, iy: Float) {
        closeCallFlash = 0.85f
        hitstopTimer = 0.06f
        shakeAmt = max(shakeAmt, 10.5f)
        atmosphere.emitImpactSparks(ix, iy, count = 16)
    }

    private fun updateGame(dt: Float) {
        timeSec += dt
        shakeAmt = max(0f, shakeAmt - dt * 18f)
        closeCallFlash = max(0f, closeCallFlash - dt * 2.8f)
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

        if (player.isCaptured || player.isDead) {
            deathFade = min(1f, deathFade + dt * 1.15f)
            audio.updateDynamicMix(dt, 0f, 0f)
            if (deathFade >= 1f) restartAtCheckpoint()
            return
        }

        updateInput()
        val solids = level.allSolids()
        val allLights = level.allLights()

        // Animate hydraulic doors + trigger close-call SLAM gates behind the player!
        for (d in level.doors) {
            if (!d.hasSlammed && d.slamCloseOnPassX > -9000f && player.x >= d.slamCloseOnPassX) {
                d.hasSlammed = true
                d.isOpen = false
                audio.playSfx("door_slam", 1.0f)
                shakeAmt = max(shakeAmt, 14f)
                closeCallFlash = 0.90f
                hitstopTimer = 0.065f
                atmosphere.emitImpactSparks(d.x + d.w * 0.5f, d.y + d.h - 4f, count = 24)
                showToast("GATE SEALED!")
            }
            val target = if (d.isOpen) 1f else 0f
            d.openProgress += (target - d.openProgress) * min(1f, dt * d.closeSpeed)
        }

        val emittedSounds = mutableListOf<SoundEvent>()
        player.update(
            dt, input, solids, level.crates, level.ladders,
            level.hidingZones, level.switches, audio,
            emitSound = { emittedSounds += it },
            onAutoInteract = { sw -> triggerSwitch(sw, emittedSounds) }
        )

        if (input.interactPressed) {
            for (sw in level.switches) {
                if (sw.interactRect.contains(player.centerX(), player.centerY())) {
                    triggerSwitch(sw, emittedSounds)
                }
            }
        }
        input.jumpPressed = false
        input.interactPressed = false

        val solidsWithCrates = solids + level.crates.map { it.rect() }
        player.visibility = LightSampler.sampleIllumination(
            player.centerX(), player.centerY(), allLights, solidsWithCrates, timeSec
        )

        val detectLight = LightSampler.sampleDetectionIllumination(
            player.centerX(), player.centerY(), allLights, solidsWithCrates, timeSec
        )
        if (!player.isHidden && !player.isCamouflaged && detectLight > 0.36f) {
            val postureRate = if (player.isCrouching) 0.72f else 1.0f
            val rate = (0.26f + detectLight * 0.38f) * postureRate
            player.lightExposure = min(1f, player.lightExposure + dt * rate)
            if (player.lightExposure >= 1f) {
                player.isCaptured = true
                shakeAmt = 10f
                audio.playSfx("alert_sting", 0.95f)
                audio.playSfx("alarm_distant", 0.85f)
                audio.playSfx("capture_death", 0.90f)
                audio.triggerDramaticSilence(0.90f)
                for (s in level.soldiers) s.alertFromRadio(player.x)
                for (dg in level.dogs) dg.alertFromBackup(player.x)
                showToast("DETECTED IN LIGHT")
            }
        } else {
            player.lightExposure = max(0f, player.lightExposure - dt * 0.60f)
        }

        if (!player.isDead && !player.isCaptured) {
            val pCol = player.collider()
            for (las in level.lasers) {
                if (!las.isActive(timeSec)) continue
                val (ex, ey) = las.clippedEnd(solidsWithCrates)
                if (las.intersectsPlayer(pCol, ex, ey)) {
                    player.isDead = true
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
            c.update(dt, player, solidsWithCrates, audio) { alertX ->
                for (s in level.soldiers) s.alertFromRadio(alertX)
                for (h in level.heavies) h.alertFromRadio(alertX)
                showToast("CAMERA ALERT")
            }
            maxCamDetect = max(maxCamDetect, c.detectProgress)
        }

        // Search Drones
        var maxDroneDetect = 0f
        for (dr in level.drones) {
            dr.update(
                dt, player, solidsWithCrates, audio,
                onAlertBackup = { ax ->
                    for (s in level.soldiers) if (abs(s.x - dr.x) < 900f) s.alertFromRadio(ax)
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
                    player.isDead = true
                    shakeAmt = 15f
                    audio.playDogSnarl(1.0f, 0f)
                    audio.playDogBark(1.0f, 0f, fierce = true)
                    audio.playSfx("capture_death", 0.95f)
                    audio.triggerDramaticSilence(0.85f)
                    showToast("CAUGHT BY K9")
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
            val d = hypot(dg.x - player.x, dg.y - player.y)
            if (dg.state == DogState.CHASE || dg.state == DogState.LEAP_LUNGE) {
                anyDogChasing = true
                maxPursuit = 1f
                if (d < 560f) maxProximity = max(maxProximity, ((1f - d / 560f).coerceIn(0f, 1f)).pow(1.1f))
            } else if (dg.state == DogState.KENNEL_WAIT && d < 360f) {
                maxTension = max(maxTension, 0.45f)
            }
        }
        player.adrenalineBoost = if (anyDogChasing) min(1f, player.adrenalineBoost + dt * 4f) else max(0f, player.adrenalineBoost - dt * 1.5f)

        // Soldiers
        for (s in level.soldiers) {
            for (ev in emittedSounds) s.hearSound(ev)
            s.update(
                dt, player, solids, audio,
                onRadioBackup = { tx ->
                    for (other in level.soldiers) {
                        if (other.id != s.id && abs(other.x - s.x) < 1200f) other.alertFromRadio(tx)
                    }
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
            val d = hypot(s.x - player.x, s.y - player.y)
            if (d < 680f) maxProximity = max(maxProximity, ((1f - d / 680f).coerceIn(0f, 1f)).pow(1.35f))
            if (d < 520f) maxTension = max(maxTension, (1f - d / 520f) * 0.7f + s.suspicion * 0.6f)
            if (s.state == SoldierState.ALERT) maxPursuit = 1f
        }

        // Heavy Containment Enforcers
        for (h in level.heavies) {
            for (ev in emittedSounds) h.hearSound(ev)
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
            val d = hypot(h.x - player.x, h.y - player.y)
            if (d < 680f) maxProximity = max(maxProximity, ((1f - d / 680f).coerceIn(0f, 1f)).pow(1.2f))
            if (h.state == SoldierState.ALERT) maxPursuit = 1f
        }

        dangerLevel += (max(maxTension, maxPursuit) - dangerLevel) * min(1f, dt * 4f)
        audio.updateDynamicMix(dt, maxTension, maxPursuit, maxProximity)

        // Checkpoints
        for (cp in level.checkpoints) {
            if (!cp.reached && abs(player.x - cp.x) < 52f) {
                cp.reached = true
                saveCheckpoint(cp.x, cp.y)
                showToast("CHECKPOINT")
            }
        }

        // Escape exit
        if (player.x >= level.exitX) {
            chapterFade = min(1f, chapterFade + dt * 0.65f)
            if (chapterFade >= 1f) screenMode = ScreenMode.CHAPTER_COMPLETE
        }

        atmosphere.update(dt, timeSec, camX, viewW, player.x, player.y, player.vx, level.soldiers)

        // Dynamic camera: pulls forward slightly wider during dog chase so you see approaching slides/doors!
        val lookAhead = if (anyDogChasing) 168f else 120f
        val targetCamX = (player.x + player.facing * lookAhead - viewW * 0.44f).coerceIn(0f, max(0f, level.worldWidth - viewW))
        val targetCamY = (player.y - viewH * 0.74f).coerceIn(55f, 195f)
        camX += (targetCamX - camX) * min(1f, dt * (if (anyDogChasing) 5.8f else 4.5f))
        camY += (targetCamY - camY) * min(1f, dt * 4.0f)
    }

    private fun triggerSwitch(sw: ElectricalSwitch, emittedSounds: MutableList<SoundEvent>) {
        sw.activated = !sw.activated
        shakeAmt = 4.5f
        audio.playSfx("switch_throw", 0.9f)
        emittedSounds += SoundEvent(sw.x, sw.y, 320f, 0.75f)
        for (lid in sw.targetLightIds) level.lights.firstOrNull { it.id == lid }?.enabled = !sw.activated
        for (cid in sw.targetCameraIds) level.cameras.firstOrNull { it.id == cid }?.enabled = !sw.activated
        for (lid in sw.targetLaserIds) level.lasers.firstOrNull { it.id == lid }?.enabled = !sw.activated
        sw.targetDoorId?.let { did ->
            val door = level.doors.firstOrNull { it.id == did }
            if (door != null && !door.isOpen) {
                door.isOpen = true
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

        // 3. Back-wall props (observation windows blended cleanly, industrial pipes, distant watchtowers!)
        for (p in level.props) {
            if (p.layer != -1) continue
            if (p.x + p.w < cX - 80f || p.x > cX + viewW + 80f) continue
            val tr = if (p.texKey == "wall_lab_window") 0.72f else 1.0f
            val tg = if (p.texKey == "wall_lab_window") 0.78f else 1.0f
            val tb = if (p.texKey == "wall_lab_window") 0.83f else 1.0f
            renderer.drawSprite(tm.getPair(p.texKey), p.x, p.y, p.w, p.h, tintR = tr, tintG = tg, tintB = tb)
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
        for (p in level.props) {
            if (p.layer != 0) continue
            if (p.x + p.w < cX - 80f || p.x > cX + viewW + 80f) continue
            renderer.drawSprite(tm.getPair(p.texKey), p.x, p.y, p.w, p.h)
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

        // 7. Electrical Breaker Status Diode
        for (sw in level.switches) {
            val emR = if (sw.activated) 0.12f else 0.90f
            val emG = if (sw.activated) 0.85f else 0.18f
            renderer.drawSolidRect(sw.x - 4f, sw.y - 54f, 8f, 8f, 0.3f, 0.3f, 0.3f, 1f, emR, emG, 0.14f)
        }

        // 8. Pushable Steel Crates + Contact Shadows
        val crateTex = tm.getPair("crate_steel")
        for (c in level.crates) {
            renderer.drawContactShadow(c.x + c.w * 0.5f, c.y + c.h + 1f, c.w * 1.12f, 12f, 0.48f)
            renderer.drawSprite(crateTex, c.x, c.y, c.w, c.h)
        }

        // 9. Hydraulic Blast Doors (+ pulsing amber warning strobe over Slam Gates!)
        val doorTex = tm.getPair("bulkhead_door")
        for (d in level.doors) {
            val col = d.currentCollider()
            if (col.h > 2f) renderer.drawSprite(doorTex, col.x, col.y, col.w, col.h)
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

        // 12. ALL 4 ENEMY TYPES + MAIN ALIEN CHARACTER (Normal-Mapped + Emissive!)
        for (h in level.heavies) h.render(renderer, heavyTex)
        for (s in level.soldiers) s.render(renderer, soldierTex)
        for (dg in level.dogs) dg.render(renderer, dogTex)
        for (dr in level.drones) dr.render(renderer, droneTex)
        player.render(renderer, alienTex, timeSec)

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
            val active = las.isActive(timeSec)
            val warn = las.warningAlpha(timeSec)
            val hW = if (isVert) 18f else 10f
            val hH = if (isVert) 10f else 18f
            renderer.drawSolidRect(las.x1 - hW * 0.5f, las.y1 - hH * 0.5f, hW, hH, 0.22f, 0.25f, 0.28f)
            renderer.drawSolidRect(las.x2 - hW * 0.5f, las.y2 - hH * 0.5f, hW, hH, 0.22f, 0.25f, 0.28f)

            if (las.enabled) {
                val ledEm = if (active) 1.2f else if (warn > 0f) 0.85f * warn else 0.28f
                renderer.drawSolidRect(las.x1 - 2.5f, las.y1 - 2.5f, 5f, 5f, 1f, 0.18f, 0.14f, 1f, ledEm, 0.12f * ledEm, 0.08f * ledEm)
            }
            if (!active && warn <= 0.01f) continue

            val (ex, ey) = las.clippedEnd(occluders)
            val shimmer = 0.90f + 0.10f * sin(timeSec * 48f + las.x1 * 0.1f)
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
            c.drawText("THE UNSEEN", w * 0.5f, h * 0.25f, tp)
            c.drawText("AREA 1051", w * 0.5f, h * 0.32f, sp)
            drawMenuButtons(c, w, h, listOf("START GAME", "CONTINUE", "SETTINGS", "EXIT"))
        } else if (screenMode == ScreenMode.PAUSED) {
            c.drawColor(Color.argb(175, 4, 8, 12))
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(225, 234, 240); textAlign = Paint.Align.CENTER; textSize = h * 0.072f; letterSpacing = 0.26f
            }
            c.drawText("PAUSED", w * 0.5f, h * 0.26f, tp)
            drawMenuButtons(c, w, h, listOf("RESUME", "RESTART CHECKPOINT", "SETTINGS", "MAIN MENU"))
        } else if (screenMode == ScreenMode.SETTINGS) {
            c.drawColor(Color.argb(205, 4, 8, 12))
            drawSettingsMenu(c, w, h)
        } else if (screenMode == ScreenMode.CHAPTER_COMPLETE) {
            c.drawColor(Color.rgb(4, 8, 12))
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(228, 238, 244); textAlign = Paint.Align.CENTER; textSize = h * 0.072f; letterSpacing = 0.26f
            }
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(122, 198, 204); textAlign = Paint.Align.CENTER; textSize = h * 0.030f; letterSpacing = 0.18f
            }
            c.drawText("ESCAPED AREA 1051", w * 0.5f, h * 0.38f, tp)
            c.drawText("TAP TO RETURN TO MENU", w * 0.5f, h * 0.48f, sp)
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

        // Bottom-right ergonomic action cluster
        jumpR = unit * 0.084f
        duckR = unit * 0.066f
        runR = unit * 0.066f
        useR = unit * 0.058f
        camoR = unit * 0.060f

        jumpCx = w - pad - jumpR
        jumpCy = h - pad - jumpR
        duckCx = jumpCx - jumpR - duckR - unit * 0.022f
        duckCy = h - pad - duckR - unit * 0.008f
        camoCx = duckCx - duckR - camoR - unit * 0.020f
        camoCy = h - pad - camoR - unit * 0.010f
        useCx = jumpCx - unit * 0.010f
        useCy = jumpCy - jumpR - useR - unit * 0.022f
        runCx = duckCx + unit * 0.008f
        runCy = duckCy - duckR - runR - unit * 0.022f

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

        val jumpHeld = activeTouches.any { (pid, it) -> pid != joyPointerId && hypot(it.x - jumpCx, it.y - jumpCy) <= jumpR * 1.15f }
        val useHeld = activeTouches.any { (pid, it) -> pid != joyPointerId && hypot(it.x - useCx, it.y - useCy) <= useR * 1.15f }
        val camoHeld = activeTouches.any { (pid, it) -> pid != joyPointerId && hypot(it.x - camoCx, it.y - camoCy) <= camoR * 1.15f } || input.camoHeld
        val runHeld = activeTouches.any { (pid, it) -> pid != joyPointerId && hypot(it.x - runCx, it.y - runCy) <= runR * 1.25f } ||
            KeyEvent.KEYCODE_SHIFT_LEFT in keysDown || KeyEvent.KEYCODE_BUTTON_R1 in keysDown || rTriggerHeld

        drawCircleActionBtn(c, jumpCx, jumpCy, jumpR, "JUMP", pressed = jumpHeld, active = false, iconType = 0)
        drawCircleActionBtn(c, duckCx, duckCy, duckR, if (crouchToggled) "DUCKED" else "DUCK", pressed = false, active = crouchToggled, iconType = 1)
        drawCircleActionBtn(c, runCx, runCy, runR, "RUN", pressed = runHeld, active = runHeld, iconType = 5, activeColor = Color.rgb(245, 166, 62))
        drawCircleActionBtn(c, camoCx, camoCy, camoR, if (player.isCamouflaged) "BLENDED" else "BLEND", pressed = camoHeld, active = player.camoAmount > 0.2f, iconType = 4)
        drawCircleActionBtn(c, useCx, useCy, useR, "USE", pressed = useHeld, active = false, iconType = 2)

        // --- TOP-RIGHT PAUSE ---
        drawCircleActionBtn(c, pauseCx, pauseCy, pauseR, "II", pressed = false, active = false, iconType = -1)

        // Diegetic Exposure / Lock Bar (top-center)
        var maxCam = 0f
        for (cam in level.cameras) maxCam = max(maxCam, cam.detectProgress)
        var maxDrone = 0f
        for (dr in level.drones) maxDrone = max(maxDrone, dr.detectProgress)
        val exposure = max(player.lightExposure, max(maxCam, maxDrone))
        if (exposure > 0.06f && !player.isDead && !player.isCaptured) {
            val barW = unit * 0.30f; val barH = unit * 0.013f
            val bx = (w - barW) * 0.5f; val by = pad + unit * 0.018f
            val fillCol = if (exposure > 0.65f) Color.argb(235, 245, 72, 58) else Color.argb(220, 242, 178, 72)
            c.drawRoundRect(bx, by, bx + barW, by + barH, barH * 0.5f, barH * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(130, 12, 16, 20) })
            c.drawRoundRect(bx, by, bx + barW * exposure.coerceIn(0f, 1f), by + barH, barH * 0.5f, barH * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillCol })
            val lbl = when {
                maxDrone >= maxCam && maxDrone > player.lightExposure -> "DRONE LOCK"
                maxCam > player.lightExposure -> "CAMERA LOCK"
                else -> "EXPOSED IN LIGHT"
            }
            c.drawText(lbl, w * 0.5f, by + barH + unit * 0.024f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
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
        activeColor: Int = Color.rgb(100, 214, 178)
    ) {
        val ar = Color.red(activeColor); val ag = Color.green(activeColor); val ab = Color.blue(activeColor)
        val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy - r * 0.25f, r * 1.15f,
                intArrayOf(
                    when {
                        active -> Color.argb(128, (ar * 0.42f).toInt(), (ag * 0.42f).toInt(), (ab * 0.42f).toInt())
                        pressed -> Color.argb(145, 76, 94, 106)
                        else -> Color.argb(92, 20, 26, 32)
                    },
                    when {
                        active -> Color.argb(105, (ar * 0.20f).toInt(), (ag * 0.20f).toInt(), (ab * 0.20f).toInt())
                        else -> Color.argb(72, 10, 14, 18)
                    }
                ), null, Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(cx, cy, r, fillP)
        c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when {
                active -> Color.argb(230, ar, ag, ab)
                pressed -> Color.argb(215, 210, 232, 240)
                else -> Color.argb(105, 138, 154, 166)
            }
            style = Paint.Style.STROKE; strokeWidth = if (active || pressed) 2.6f else 1.6f
        })
        c.drawCircle(cx, cy, r - 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(36, 210, 224, 234); style = Paint.Style.STROKE; strokeWidth = 1.1f
        })

        val iconP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (active) Color.argb(245, min(255, ar + 50), min(255, ag + 40), min(255, ab + 40)) else Color.argb(200, 212, 224, 232)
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
        }

        val txtP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (active) Color.argb(240, min(255, ar + 50), min(255, ag + 40), min(255, ab + 40)) else Color.argb(195, 212, 224, 232)
            textAlign = Paint.Align.CENTER; textSize = if (iconType == -1) r * 0.62f else r * 0.25f; letterSpacing = 0.08f
        }
        val ty = if (iconType == -1) cy + txtP.textSize * 0.35f else cy + r * 0.44f
        c.drawText(label, cx, ty, txtP)
    }

    private fun drawMenuButtons(
        c: Canvas, w: Float, h: Float, labels: List<String>,
        startYFrac: Float = 0.42f, bhFrac: Float = 0.090f, gapFrac: Float = 0.022f
    ) {
        val bw = min(w * 0.36f, 440f); val bh = h * bhFrac; val gap = h * gapFrac
        val pf = Paint(Paint.ANTI_ALIAS_FLAG)
        val ps = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val pt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(226, 236, 242); textAlign = Paint.Align.CENTER; textSize = bh * 0.34f; letterSpacing = 0.16f
        }
        labels.forEachIndexed { i, lbl ->
            val top = h * startYFrac + i * (bh + gap)
            val r = RectF(w * 0.5f - bw * 0.5f, top, w * 0.5f + bw * 0.5f, top + bh)
            val sel = (i == selectedMenuIdx)
            pf.color = if (sel) Color.argb(190, 26, 46, 54) else Color.argb(150, 10, 16, 22)
            ps.color = if (sel) Color.argb(225, 118, 212, 218) else Color.argb(110, 88, 108, 118)
            ps.strokeWidth = if (sel) 2.6f else 1.6f
            c.drawRoundRect(r, 10f, 10f, pf)
            c.drawRoundRect(r, 10f, 10f, ps)
            c.drawText(lbl, r.centerX(), r.centerY() + pt.textSize * 0.35f, pt)
        }
    }

    private fun updateInput() {
        input.moveX = 0f; input.moveY = 0f
        input.crouch = crouchToggled
        input.run = false // STRICT hold-to-run: never toggled or auto-forced!
        input.camoHeld = false

        if (KeyEvent.KEYCODE_A in keysDown || KeyEvent.KEYCODE_DPAD_LEFT in keysDown) input.moveX -= 1f
        if (KeyEvent.KEYCODE_D in keysDown || KeyEvent.KEYCODE_DPAD_RIGHT in keysDown) input.moveX += 1f
        if (KeyEvent.KEYCODE_W in keysDown || KeyEvent.KEYCODE_DPAD_UP in keysDown) input.moveY -= 1f
        if (KeyEvent.KEYCODE_S in keysDown || KeyEvent.KEYCODE_DPAD_DOWN in keysDown) { input.moveY += 1f; input.crouch = true }
        if (KeyEvent.KEYCODE_SHIFT_LEFT in keysDown || KeyEvent.KEYCODE_BUTTON_R1 in keysDown || rTriggerHeld) input.run = true
        if (KeyEvent.KEYCODE_Q in keysDown || KeyEvent.KEYCODE_C in keysDown || KeyEvent.KEYCODE_BUTTON_L1 in keysDown) input.camoHeld = true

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
            if (hypot(pt.x - runCx, pt.y - runCy) <= runR * 1.25f) input.run = true
            if (hypot(pt.x - camoCx, pt.y - camoCy) <= camoR * 1.15f) input.camoHeld = true
        }
        input.moveX = input.moveX.coerceIn(-1f, 1f)
        input.moveY = input.moveY.coerceIn(-1f, 1f)
    }

    private fun startNewGame() {
        audio.stopDogSounds()
        level.rebuild()
        checkpointX = level.startX; checkpointY = level.startY
        saveCheckpoint(checkpointX, checkpointY)
        crouchToggled = false
        joyPointerId = -1; touchJoyX = 0f; touchJoyY = 0f; activeTouches.clear()
        player.resetTo(checkpointX, checkpointY)
        deathFade = 0f; chapterFade = 0f
        screenMode = ScreenMode.PLAYING
        audio.startStems()
        showToast("AREA 1051 — ESCAPE")
    }

    private fun continueGame() {
        audio.stopDogSounds()
        level.rebuild()
        crouchToggled = false
        joyPointerId = -1; touchJoyX = 0f; touchJoyY = 0f; activeTouches.clear()
        player.resetTo(checkpointX, checkpointY)
        deathFade = 0f; chapterFade = 0f
        screenMode = ScreenMode.PLAYING
        audio.startStems()
    }

    private fun restartAtCheckpoint() {
        audio.stopDogSounds()
        level.rebuild()
        crouchToggled = false
        joyPointerId = -1; touchJoyX = 0f; touchJoyY = 0f; activeTouches.clear()
        player.resetTo(checkpointX, checkpointY)
        deathFade = 0f
        screenMode = ScreenMode.PLAYING
        audio.startStems()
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
        ScreenMode.SETTINGS -> 6
        ScreenMode.MAIN_MENU, ScreenMode.PAUSED -> 4
        else -> 1
    }

    private fun settingsRowRect(i: Int, w: Float, h: Float): RectF {
        val bw = min(w * 0.58f, 780f)
        val bh = h * 0.088f
        val gap = h * 0.020f
        val top = h * 0.21f + i * (bh + gap)
        return RectF(w * 0.5f - bw * 0.5f, top, w * 0.5f + bw * 0.5f, top + bh)
    }

    private fun drawSettingsMenu(c: Canvas, w: Float, h: Float) {
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(228, 238, 244); textAlign = Paint.Align.CENTER; textSize = h * 0.062f; letterSpacing = 0.24f
        }
        c.drawText("SETTINGS", w * 0.5f, h * 0.145f, tp)

        val pf = Paint(Paint.ANTI_ALIAS_FLAG)
        val ps = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val lblP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(222, 234, 242); letterSpacing = 0.13f
        }
        val valP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(122, 214, 224); textAlign = Paint.Align.RIGHT; letterSpacing = 0.08f
        }
        val rows = listOf("MASTER VOLUME", "MUSIC VOLUME", "SFX VOLUME", "STROBE EFFECT", "BRIGHTNESS", "BACK")

        rows.forEachIndexed { i, lbl ->
            val r = settingsRowRect(i, w, h)
            val sel = (i == selectedMenuIdx)
            pf.color = if (sel) Color.argb(196, 26, 46, 56) else Color.argb(154, 10, 16, 22)
            ps.color = if (sel) Color.argb(232, 118, 218, 228) else Color.argb(110, 88, 108, 118)
            ps.strokeWidth = if (sel) 2.6f else 1.6f
            c.drawRoundRect(r, 12f, 12f, pf)
            c.drawRoundRect(r, 12f, 12f, ps)

            lblP.textSize = r.height() * 0.31f
            valP.textSize = r.height() * 0.30f

            if (i == 5) {
                val centerP = Paint(lblP).apply { textAlign = Paint.Align.CENTER }
                c.drawText(lbl, r.centerX(), r.centerY() + centerP.textSize * 0.36f, centerP)
                return@forEachIndexed
            }

            val padX = r.width() * 0.045f
            c.drawText(lbl, r.left + padX, r.centerY() + lblP.textSize * 0.36f, lblP)

            if (i == 3) {
                valP.color = if (strobeEnabled) Color.rgb(112, 228, 198) else Color.rgb(168, 184, 196)
                c.drawText(if (strobeEnabled) "ON" else "OFF", r.right - padX, r.centerY() + valP.textSize * 0.36f, valP)
                return@forEachIndexed
            }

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
            4 -> brightnessOffset = (-0.50f + f * 1.00f).coerceIn(-0.50f, 0.50f)
        }
        saveSettings()
    }

    private fun stepSettingRow(row: Int, dir: Int) {
        when (row) {
            0 -> applySettingsSlider(0, ((audio.masterVolume * 20).roundToInt() + dir) / 20f, false)
            1 -> applySettingsSlider(1, ((audio.ambientVolume * 20).roundToInt() + dir) / 20f, false)
            2 -> applySettingsSlider(2, ((audio.sfxVolume * 20).roundToInt() + dir) / 20f, true)
            3 -> { strobeEnabled = !strobeEnabled; saveSettings() }
            4 -> { brightnessOffset = (brightnessOffset + dir * 0.05f).coerceIn(-0.50f, 0.50f); saveSettings() }
        }
    }

    private fun processTouch(action: Int, id: Int, x: Float, y: Float, movedPointers: List<Pair<Int, PointF>>) {
        if (screenMode != ScreenMode.PLAYING) {
            if (screenMode == ScreenMode.SETTINGS) {
                val w = screenW.toFloat(); val h = screenH.toFloat()
                when (action) {
                    MotionEvent.ACTION_DOWN -> {
                        settingsDragRow = -1
                        for (i in 0 until 6) {
                            val r = settingsRowRect(i, w, h)
                            if (r.contains(x, y)) {
                                selectedMenuIdx = i
                                if (i in setOf(0, 1, 2, 4)) {
                                    settingsDragRow = i
                                    val tL = r.left + r.width() * 0.44f
                                    val tR = r.right - r.width() * 0.19f
                                    applySettingsSlider(i, (x - tL) / max(1f, tR - tL), true)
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
                val hitJump = hypot(x - jumpCx, y - jumpCy) <= jumpR * 1.15f
                val hitDuck = hypot(x - duckCx, y - duckCy) <= duckR * 1.15f
                val hitRun = hypot(x - runCx, y - runCy) <= runR * 1.25f
                val hitUse = hypot(x - useCx, y - useCy) <= useR * 1.15f
                val hitCamo = hypot(x - camoCx, y - camoCy) <= camoR * 1.15f
                val hitPause = hypot(x - pauseCx, y - pauseCy) <= pauseR * 1.40f
                val hitRightBtn = hitJump || hitDuck || hitRun || hitUse || hitCamo || hitPause
                val claimedJoy = !hitRightBtn && joyPointerId == -1 && hypot(x - joyBaseCx, y - joyBaseCy) <= joyOuterR * 1.48f
                if (claimedJoy) {
                    joyPointerId = id
                    updateTouchJoystick(x, y)
                }
                val onHud = claimedJoy || hitRightBtn
                if (hitJump) input.jumpPressed = true
                if (hitDuck) crouchToggled = !crouchToggled
                if (hitRun) crouchToggled = false // hold RUN stands up cleanly (ceiling still blocks inside vents!)
                if (hitUse) input.interactPressed = true
                if (hitPause) { selectedMenuIdx = 0; joyPointerId = -1; touchJoyX = 0f; touchJoyY = 0f; screenMode = ScreenMode.PAUSED }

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
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                activeTouches.remove(id)
                if (id == joyPointerId) {
                    joyPointerId = -1; touchJoyX = 0f; touchJoyY = 0f
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                activeTouches.clear()
                joyPointerId = -1; touchJoyX = 0f; touchJoyY = 0f
            }
        }
    }

    private fun handleMenuTap(x: Float, y: Float) {
        if (screenMode == ScreenMode.CHAPTER_COMPLETE) { screenMode = ScreenMode.MAIN_MENU; return }
        val w = screenW.toFloat(); val h = screenH.toFloat()
        val bw = min(w * 0.36f, 440f); val bh = h * 0.090f; val gap = h * 0.022f
        val startY = h * (if (screenMode == ScreenMode.SETTINGS) 0.38f else 0.42f)
        if (x < w * 0.5f - bw * 0.5f || x > w * 0.5f + bw * 0.5f || y < startY) return
        activateMenuItem(((y - startY) / (bh + gap)).toInt())
    }

    private fun activateMenuItem(idx: Int) {
        when (screenMode) {
            ScreenMode.MAIN_MENU -> when (idx) {
                0 -> startNewGame(); 1 -> continueGame()
                2 -> { prevMenuMode = ScreenMode.MAIN_MENU; selectedMenuIdx = 0; screenMode = ScreenMode.SETTINGS }
                3 -> onExitApp()
            }
            ScreenMode.PAUSED -> when (idx) {
                0 -> screenMode = ScreenMode.PLAYING; 1 -> restartAtCheckpoint()
                2 -> { prevMenuMode = ScreenMode.PAUSED; selectedMenuIdx = 0; screenMode = ScreenMode.SETTINGS }
                3 -> { selectedMenuIdx = 0; screenMode = ScreenMode.MAIN_MENU }
            }
            ScreenMode.SETTINGS -> when (idx) {
                0 -> applySettingsSlider(0, if (audio.masterVolume >= 0.99f) 0f else audio.masterVolume + 0.10f, false)
                1 -> applySettingsSlider(1, if (audio.ambientVolume >= 0.99f) 0f else audio.ambientVolume + 0.10f, false)
                2 -> applySettingsSlider(2, if (audio.sfxVolume >= 0.99f) 0f else audio.sfxVolume + 0.10f, true)
                3 -> { strobeEnabled = !strobeEnabled; saveSettings() }
                4 -> { brightnessOffset = if (brightnessOffset >= 0.499f) -0.50f else (brightnessOffset + 0.10f).coerceAtMost(0.50f); saveSettings() }
                5 -> { selectedMenuIdx = 0; settingsDragRow = -1; screenMode = prevMenuMode }
            }
            ScreenMode.CHAPTER_COMPLETE -> { selectedMenuIdx = 0; screenMode = ScreenMode.MAIN_MENU }
            else -> {}
        }
    }

    fun handleGenericMotion(event: MotionEvent): Boolean {
        val rawX = event.getAxisValue(MotionEvent.AXIS_X)
        val rawY = event.getAxisValue(MotionEvent.AXIS_Y)
        val hX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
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
            hatX = hX; hatY = hY; rTriggerHeld = rt > 0.35f
            if (screenMode != ScreenMode.PLAYING) {
                val count = menuItemCount()
                val navY = if (abs(hatY) > 0.5f) hatY else joyY
                val dir = when { navY > 0.55f -> 1; navY < -0.55f -> -1; else -> 0 }
                if (dir != 0 && dir != menuNavDirPrev) selectedMenuIdx = (selectedMenuIdx + dir + count) % count
                menuNavDirPrev = dir
                if (screenMode == ScreenMode.SETTINGS) {
                    val navX = if (abs(hatX) > 0.5f) hatX else joyX
                    val xDir = when { navX > 0.55f -> 1; navX < -0.55f -> -1; else -> 0 }
                    if (xDir != 0 && xDir != menuNavXPrev) stepSettingRow(selectedMenuIdx, xDir)
                    menuNavXPrev = xDir
                }
            }
        }
        return true
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        val handledCodes = setOf(
            KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_S,
            KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_Q, KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_ESCAPE,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_THUMBL,
            KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT
        )
        if (code !in handledCodes) return false
        val action = event.action; val repeatCount = event.repeatCount
        queueEvent {
            if (!::level.isInitialized || !::player.isInitialized) return@queueEvent
            if (action == KeyEvent.ACTION_DOWN) {
                if (repeatCount > 0) return@queueEvent
                keysDown += code
                if (screenMode != ScreenMode.PLAYING) {
                    val count = menuItemCount()
                    when (code) {
                        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> selectedMenuIdx = (selectedMenuIdx + count - 1) % count
                        KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> selectedMenuIdx = (selectedMenuIdx + 1) % count
                        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> if (screenMode == ScreenMode.SETTINGS) stepSettingRow(selectedMenuIdx, -1)
                        KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> if (screenMode == ScreenMode.SETTINGS) stepSettingRow(selectedMenuIdx, 1)
                        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_SPACE -> activateMenuItem(selectedMenuIdx)
                        KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_ESCAPE -> {
                            if (screenMode == ScreenMode.SETTINGS) { selectedMenuIdx = 0; settingsDragRow = -1; screenMode = prevMenuMode }
                            else if (screenMode == ScreenMode.PAUSED) screenMode = ScreenMode.PLAYING
                        }
                    }
                    return@queueEvent
                }
                when (code) {
                    KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> input.jumpPressed = true
                    KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_THUMBL -> crouchToggled = !crouchToggled
                    KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_BUTTON_R1 -> crouchToggled = false
                    KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_BUTTON_X -> input.interactPressed = true
                    KeyEvent.KEYCODE_BUTTON_Y -> if (strobeEnabled) manualStrobeTimer = 0.55f
                    KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_ESCAPE -> { selectedMenuIdx = 0; screenMode = ScreenMode.PAUSED }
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
    fun onHostDestroy() { audio.release() }
}

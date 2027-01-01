package com.burrowbound.theunseen.game

import com.burrowbound.theunseen.engine.*
import com.burrowbound.theunseen.gl.Renderer2D
import com.burrowbound.theunseen.gl.SpriteSheetMeta
import com.burrowbound.theunseen.gl.TexturePair
import kotlin.math.*

enum class SoldierState {
    IDLE, PATROL, SUSPICIOUS, INVESTIGATE, SEARCH, ALERT
}

class SoldierAI(
    val id: String,
    val patrolMinX: Float,
    val patrolMaxX: Float,
    var x: Float,
    var y: Float,
    initialFacing: Float,
    sheetMeta: SpriteSheetMeta,
    val isStationary: Boolean = false,
    val leavesPostForSound: Boolean = false
) {
    private val spawnY: Float = y
    var facing: Float = initialFacing
    var vy: Float = 0f
    var onGround: Boolean = true
    private val footHalfW: Float = 14f
    private val postFacing: Float = initialFacing
    private val postX: Float = x
    var sightPenaltyFactor: Float = 1.0f // drops during room blackout so guard loses visual advantage!
    var state: SoldierState = if (isStationary) SoldierState.IDLE else SoldierState.PATROL
    var isDead: Boolean = false
    var suspicion: Float = 0f
    var stateTimer: Float = 0f
    var investigateX: Float = x
    var animTime: Float = 0f
    private var flashSweepAngle: Float = if (initialFacing > 0f) 0.14f else Math.PI.toFloat() - 0.14f
    private var aimTimer: Float = RED_PRE_SHOT_DELAY
    private var confirmTimer: Float = 0f
    private var confirmActive: Boolean = false
    private var confirmMaxDuration: Float = YELLOW_CONFIRM_MIN
    private var confirmedMemoryTimer: Float = 0f
    private var lastSeenX: Float = x
    private var lastSeenY: Float = y - 37f
    private var returningToPost: Boolean = false
    val animator = SpriteAnimator(sheetMeta)

    val isVisualConfirming: Boolean get() = !isDead && confirmActive
    val isRedAlert: Boolean get() = !isDead && state == SoldierState.ALERT && confirmedMemoryTimer > 0f
    val confirmProgress: Float
        get() = when {
            isDead -> 0f
            isRedAlert -> 1f
            confirmActive -> (1f - confirmTimer / max(YELLOW_CONFIRM_MIN, confirmMaxDuration)).coerceIn(0.05f, 1f)
            else -> 0f
        }

    companion object {
        const val YELLOW_CONFIRM_MIN = 1.65f
        const val YELLOW_CONFIRM_MAX = 2.40f
        const val RED_PRE_SHOT_DELAY = 0.55f

        // Per-frame world-space offsets measured from soldier_emissive.png / soldier_albedo.png (drawW=114, drawH=171, yOff=18.0)
        private val FLASH_LENS_X = floatArrayOf(
            30.0f, 30.3f, 30.3f, 30.0f, 29.1f, 29.1f, // idle_scan (0..5)
            30.0f, 30.3f, 30.3f, 30.3f, 30.0f, 29.8f, 29.7f, 29.8f, // patrol_walk (6..13)
            28.7f, 30.7f, 30.7f, 28.7f, 25.1f, 25.1f, // suspicious (14..19)
            30.6f, 31.0f, 31.1f, 31.0f, 30.6f, 30.2f, 29.9f, 30.2f, // alert_run (20..27)
            30.0f, 29.6f, 28.1f, 25.6f // capture (28..31)
        )
        private val FLASH_LENS_Y = floatArrayOf(
            -77.5f, -82.5f, -82.5f, -77.5f, -72.4f, -72.4f, // idle_scan
            -76.2f, -77.0f, -76.5f, -77.0f, -76.2f, -74.3f, -72.6f, -74.3f, // patrol_walk
            -68.1f, -76.0f, -76.0f, -68.1f, -61.0f, -61.0f, // suspicious
            -73.2f, -74.8f, -74.0f, -74.8f, -73.2f, -70.2f, -67.4f, -70.2f, // alert_run
            -80.9f, -74.0f, -67.3f, -60.7f // capture
        )
        private val RIFLE_PITCH_RAD = floatArrayOf(
            0.0f, -0.123f, -0.123f, 0.0f, 0.159f, 0.159f, // idle_scan
            0.040f, -0.002f, -0.003f, -0.002f, 0.040f, 0.067f, 0.106f, 0.067f, // patrol_walk
            0.207f, 0.028f, 0.028f, 0.207f, 0.404f, 0.404f, // suspicious
            0.050f, 0.001f, 0.044f, 0.001f, 0.050f, 0.126f, 0.186f, 0.126f, // alert_run
            -0.072f, 0.076f, 0.242f, 0.420f // capture
        )
        private val MUZZLE_X = floatArrayOf(
            42.8f, 42.8f, 42.8f, 42.8f, 42.3f, 42.3f,
            42.8f, 43.2f, 43.2f, 43.2f, 42.8f, 42.8f, 42.8f, 42.8f,
            41.9f, 43.6f, 43.6f, 41.9f, 38.3f, 38.3f,
            43.6f, 43.6f, 44.1f, 43.6f, 43.6f, 43.2f, 43.2f, 43.2f,
            42.8f, 42.8f, 41.4f, 38.7f
        )
        private val MUZZLE_Y = floatArrayOf(
            -80.9f, -87.5f, -87.5f, -80.9f, -73.7f, -73.7f,
            -79.1f, -80.4f, -80.0f, -80.4f, -79.1f, -76.9f, -74.6f, -76.9f,
            -68.8f, -79.1f, -79.1f, -68.8f, -59.0f, -59.0f,
            -76.0f, -78.2f, -76.9f, -78.2f, -76.0f, -72.0f, -68.4f, -72.0f,
            -85.3f, -76.4f, -67.5f, -58.6f
        )
        private val VISOR_X = floatArrayOf(
            -6.8f, -7.5f, -7.5f, -6.8f, -6.2f, -6.2f,
            -5.4f, -5.4f, -5.3f, -5.4f, -5.4f, -5.4f, -5.3f, -5.4f,
            -2.6f, -3.2f, -3.2f, -2.6f, -2.1f, -2.1f,
            -1.0f, -1.0f, -1.0f, -1.0f, -1.0f, -1.0f, -1.0f, -1.0f,
            -8.0f, -5.7f, -3.5f, -1.3f
        )
        private val VISOR_Y = floatArrayOf(
            -109.8f, -111.3f, -111.3f, -109.8f, -108.2f, -108.2f,
            -110.2f, -109.8f, -108.6f, -109.8f, -110.2f, -109.8f, -108.6f, -109.8f,
            -107.0f, -108.6f, -108.6f, -107.0f, -105.4f, -105.4f,
            -108.7f, -107.9f, -106.0f, -107.9f, -108.7f, -107.9f, -106.0f, -107.9f,
            -110.2f, -109.3f, -108.2f, -107.0f
        )
    }

    private fun frameIdx(): Int = animator.currentFrameIndex().coerceIn(0, FLASH_LENS_X.lastIndex)
    private fun muzzleX(): Float = x + facing * MUZZLE_X[frameIdx()]
    private fun muzzleY(): Float = y + MUZZLE_Y[frameIdx()]
    private fun visorX(): Float = x + facing * VISOR_X[frameIdx()]
    private fun visorY(): Float = y + VISOR_Y[frameIdx()]

    val flashlight = LightSource(
        id = "flash_$id",
        x = x + initialFacing * FLASH_LENS_X[0],
        y = y + FLASH_LENS_Y[0],
        angleRad = if (facing > 0f) RIFLE_PITCH_RAD[0] else Math.PI.toFloat() - RIFLE_PITCH_RAD[0],
        coneHalfAngleRad = 0.34f,
        range = 390f,
        intensity = 1.15f,
        type = LightType.CONE_FLASHLIGHT,
        r = 0.90f, g = 0.93f, b = 0.96f,
        zHeight = 95f,
        canDetectPlayer = false
    )

    init {
        animator.play(if (isStationary) "idle_scan" else "patrol_walk")
        updateFlashlight(0f)
    }

    fun kill() {
        if (isDead) return
        isDead = true
        flashlight.enabled = false
        animator.play("capture")
    }

    fun checkWitnessRogueRobot(
        rogue: VoltRobotAI,
        solids: List<Rect2D>,
        audio: AudioEngine,
        onShootRogue: (Float, Float, VoltRobotAI) -> Unit
    ): Boolean {
        if (isDead || rogue.isDead || rogue.rogueExposedTimer <= 0f) return false
        val eyeX = visorX()
        val eyeY = visorY()
        val dx = rogue.centerX() - eyeX
        val dy = rogue.centerY() - eyeY
        val dist = hypot(dx, dy)
        val inFront = (dx * facing) > -28f
        if ((dist < 490f && inFront) || dist < 175f) {
            if (Raycast2D.hasLineOfSight(eyeX, eyeY, rogue.centerX(), rogue.centerY(), solids)) {
                facing = if (dx >= 0f) 1f else -1f
                audio.playSfx("alert_sting", 0.72f)
                onShootRogue(muzzleX(), muzzleY(), rogue)
                return true
            }
        }
        return false
    }

    fun reset(startX: Float, startFacing: Float) {
        x = startX
        y = spawnY
        vy = 0f
        onGround = true
        facing = startFacing
        isDead = false
        flashlight.enabled = true
        flashlight.r = 0.90f; flashlight.g = 0.93f; flashlight.b = 0.96f
        sightPenaltyFactor = 1.0f
        returningToPost = false
        state = if (isStationary) SoldierState.IDLE else SoldierState.PATROL
        suspicion = 0f
        stateTimer = 0f
        aimTimer = RED_PRE_SHOT_DELAY
        confirmTimer = 0f
        confirmActive = false
        confirmedMemoryTimer = 0f
        investigateX = startX
        animator.play(if (isStationary) "idle_scan" else "patrol_walk")
        updateFlashlight(0f)
    }

    fun hearSound(ev: SoundEvent) {
        if (isDead) return
        val d = hypot(ev.x - x, ev.y - y)
        if (d <= ev.radius && state != SoldierState.ALERT) {
            investigateX = ev.x.coerceIn(patrolMinX - 200f, patrolMaxX + 200f)
            suspicion = min(1f, suspicion + ev.intensity * 0.55f)
            facing = if (investigateX >= x) 1f else -1f
            if (isStationary && leavesPostForSound) {
                returningToPost = false
                investigateX = ev.x.coerceIn(patrolMinX, patrolMaxX)
                state = SoldierState.INVESTIGATE
                stateTimer = 8.5f
            } else if (isStationary) {
                state = SoldierState.SUSPICIOUS
                stateTimer = 4.6f
            } else if (state == SoldierState.IDLE || state == SoldierState.PATROL) {
                state = SoldierState.SUSPICIOUS
                stateTimer = 0.75f
            } else if (state == SoldierState.SUSPICIOUS || state == SoldierState.SEARCH) {
                state = SoldierState.INVESTIGATE
                stateTimer = 5.0f
            }
        }
    }

    fun alertFromRadio(targetX: Float) {
        if (isDead) return
        if (state != SoldierState.ALERT) {
            investigateX = targetX.coerceIn(patrolMinX - 240f, patrolMaxX + 240f)
            facing = if (investigateX >= x) 1f else -1f
            state = if (isStationary) SoldierState.SUSPICIOUS else SoldierState.INVESTIGATE
            stateTimer = 6.0f
            suspicion = max(suspicion, 0.55f)
        }
    }

    fun update(
        dt: Float,
        player: AlienPlayer,
        solids: List<Rect2D>,
        audio: AudioEngine,
        onRadioBackup: (Float) -> Unit,
        onCapturePlayer: () -> Unit,
        onShootPlayer: (Float, Float, Float, Float) -> Unit = { _, _, _, _ -> }
    ) {
        if (isDead) {
            flashlight.enabled = false
            applyVerticalPhysics(dt, solids, audio, player.x)
            return
        }
        flashlight.enabled = true
        animTime += dt
        val dx = player.centerX() - flashlight.x
        val dy = player.centerY() - flashlight.y
        val dist = hypot(dx, dy)
        val inFront = dx * facing > -12f
        val vertAngle = abs(atan2(dy, max(1f, abs(dx))))
        val effRange = 420f * sightPenaltyFactor.coerceIn(0.28f, 1.0f)
        val shootRange = 440f * sightPenaltyFactor.coerceIn(0.45f, 1.0f)
        val playerRunning = abs(player.vx) > 195f
        var seesPlayer = false
        var seenInFlashlight = false

        val alreadyConfirmed = (state == SoldierState.ALERT && confirmedMemoryTimer > 0f)
        val canSpotPosture = !player.isDead && !player.isCaptured && !player.isHidden &&
            (!player.isCamouflaged || alreadyConfirmed)
        if (canSpotPosture) {
            val bodyH = if (player.isCrouching) player.crouchH else player.standH
            val litCenter = LightSampler.sampleSingleLightIllumination(
                player.centerX(), player.centerY(), flashlight, solids
            )
            val litUpper = LightSampler.sampleSingleLightIllumination(
                player.centerX(), player.y - bodyH * 0.82f, flashlight, solids
            )
            val flashLit = max(litCenter, litUpper)
            val closeSameFloor = inFront && abs(player.y - y) < 36f && abs(dx) < 110f &&
                Raycast2D.hasLineOfSight(flashlight.x, flashlight.y, player.centerX(), player.centerY(), solids)
            val hasLOS = if (flashLit > 0.08f || closeSameFloor) true else {
                inFront && vertAngle < 0.50f && Raycast2D.hasLineOfSight(
                    flashlight.x, flashlight.y, player.centerX(), player.centerY(), solids
                )
            }
            val inLitOrOpenSpace = closeSameFloor || (hasLOS && inFront && vertAngle < 0.50f && (
                (player.visibility >= 0.28f && dist < 560f * sightPenaltyFactor.coerceIn(0.45f, 1.0f)) ||
                (!player.isCrouching && dist < effRange * 1.05f && player.visibility >= 0.14f) ||
                (dist < 175f * sightPenaltyFactor.coerceIn(0.5f, 1.0f) && player.visibility >= 0.16f)
            ))
            val trackBlended = alreadyConfirmed && player.isCamouflaged && hasLOS &&
                hypot(player.centerX() - lastSeenX, player.centerY() - lastSeenY) < 95f

            if (flashLit > 0.08f && !player.isCamouflaged) {
                seesPlayer = true
                seenInFlashlight = true
            } else if (inLitOrOpenSpace && !player.isCamouflaged) {
                seesPlayer = true
            } else if (trackBlended) {
                seesPlayer = true
            }
        }

        if (seesPlayer) {
            facing = if (dx >= 0f) 1f else -1f
            investigateX = player.x
            lastSeenX = player.centerX()
            lastSeenY = player.centerY()

            if (state == SoldierState.ALERT) {
                confirmedMemoryTimer = 1.85f
                suspicion = 1f
                confirmActive = false
                confirmTimer = 0f
            } else {
                val distNorm = (dist / 540f).coerceIn(0f, 1f)
                var baseConfirm = (YELLOW_CONFIRM_MIN + distNorm * distNorm * (YELLOW_CONFIRM_MAX - YELLOW_CONFIRM_MIN)) /
                    sightPenaltyFactor.coerceIn(0.45f, 1.0f)
                if (player.isCrouching) baseConfirm += 0.25f
                baseConfirm = baseConfirm.coerceIn(YELLOW_CONFIRM_MIN, 3.20f)

                if (!confirmActive) {
                    confirmActive = true
                    confirmMaxDuration = baseConfirm
                    confirmTimer = baseConfirm
                    if (state == SoldierState.IDLE || state == SoldierState.PATROL) {
                        state = if (isStationary && !leavesPostForSound) SoldierState.SUSPICIOUS else SoldierState.INVESTIGATE
                        stateTimer = 4.5f
                    }
                } else {
                    confirmTimer -= dt
                }
                suspicion = (1f - confirmTimer / max(YELLOW_CONFIRM_MIN, confirmMaxDuration)).coerceIn(0.15f, 1f)
                if (confirmTimer <= 0f) {
                    confirmActive = false
                    confirmedMemoryTimer = 1.85f
                    audio.playSfx("alert_sting", 0.95f)
                    audio.playSfx("soldier_radio", 0.7f, ((x - player.x) / 400f).coerceIn(-1f, 1f))
                    onRadioBackup(player.x)
                    aimTimer = RED_PRE_SHOT_DELAY
                    state = SoldierState.ALERT
                    stateTimer = 5.5f
                }
            }
        } else {
            if (confirmedMemoryTimer > 0f) {
                confirmedMemoryTimer = max(0f, confirmedMemoryTimer - dt)
            }
            if (confirmActive) {
                confirmTimer = min(confirmMaxDuration, confirmTimer + dt * 0.60f)
                if (confirmTimer >= confirmMaxDuration) confirmActive = false
            }
            suspicion = max(0f, suspicion - dt * 0.25f)
        }

        var moveSpeed = 0f
        if (isStationary) {
            when (state) {
                SoldierState.ALERT -> {
                    val hasLock = seesPlayer || (confirmedMemoryTimer > 0f && !player.isDead && !player.isCaptured &&
                        Raycast2D.hasLineOfSight(flashlight.x, flashlight.y, lastSeenX, lastSeenY, solids))
                    val fireTargetX = if (seesPlayer) player.centerX() else lastSeenX
                    val fireTargetY = if (seesPlayer) player.centerY() else lastSeenY
                    val targetDist = hypot(fireTargetX - flashlight.x, fireTargetY - flashlight.y)
                    val inShootRange = targetDist <= shootRange
                    if (hasLock && !player.isDead && !player.isCaptured && inShootRange) {
                        facing = if (fireTargetX >= x) 1f else -1f
                        aimTimer -= dt
                        if (aimTimer <= 0f) {
                            onShootPlayer(muzzleX(), muzzleY(), fireTargetX, fireTargetY)
                            aimTimer = 0.78f
                        }
                        stateTimer = 4.0f
                    } else {
                        aimTimer = RED_PRE_SHOT_DELAY
                        stateTimer -= dt
                        if (stateTimer <= 0f) { state = SoldierState.SEARCH; stateTimer = 3.5f }
                    }
                }
                SoldierState.INVESTIGATE -> {
                    if (leavesPostForSound) {
                        val delta = investigateX - x
                        if (abs(delta) > 26f) {
                            facing = if (delta > 0f) 1f else -1f
                            moveSpeed = 108f
                            val nextX = (x + facing * moveSpeed * dt).coerceIn(patrolMinX, patrolMaxX)
                            val bodyCheck = Rect2D(nextX - 18f, y - 145f, 36f, 140f, blocksLight = false)
                            if (solids.none { !it.isOneWay && it.overlaps(bodyCheck) }) {
                                x = nextX
                            } else {
                                state = SoldierState.SEARCH; stateTimer = 5.5f
                            }
                        } else {
                            if (returningToPost) {
                                returningToPost = false
                                x = postX
                                facing = postFacing
                                state = SoldierState.IDLE
                            } else {
                                state = SoldierState.SEARCH
                                stateTimer = 5.8f
                            }
                        }
                    } else {
                        stateTimer -= dt
                        if (stateTimer <= 0f) {
                            facing = postFacing
                            state = SoldierState.IDLE
                        }
                    }
                }
                SoldierState.SEARCH -> {
                    stateTimer -= dt
                    if (stateTimer <= 0f) {
                        if (leavesPostForSound && abs(x - postX) > 28f) {
                            returningToPost = true
                            investigateX = postX
                            state = SoldierState.INVESTIGATE
                            stateTimer = 10f
                        } else {
                            facing = postFacing
                            state = SoldierState.IDLE
                        }
                    }
                }
                SoldierState.SUSPICIOUS -> {
                    stateTimer -= dt
                    if (stateTimer <= 0f) {
                        if (leavesPostForSound) {
                            state = SoldierState.INVESTIGATE; stateTimer = 8.5f
                        } else {
                            facing = postFacing
                            state = SoldierState.IDLE
                        }
                    }
                }
                else -> {
                    state = SoldierState.IDLE
                    facing = postFacing
                }
            }
        } else {
            when (state) {
                SoldierState.IDLE -> {
                    stateTimer -= dt
                    if (stateTimer <= 0f) {
                        facing = -facing
                        state = SoldierState.PATROL
                    }
                }
                SoldierState.PATROL -> {
                    moveSpeed = 72f
                    val nextX = x + facing * moveSpeed * dt
                    val bodyCheck = Rect2D(nextX - 18f, y - 145f, 36f, 140f, blocksLight = false)
                    if (solids.any { !it.isOneWay && it.overlaps(bodyCheck) }) {
                        facing = -facing; state = SoldierState.IDLE; stateTimer = 1.6f
                    } else {
                        val prevX = x
                        x = nextX
                        if (facing > 0f && x >= patrolMaxX) {
                            if (prevX < patrolMaxX) x = patrolMaxX
                            state = SoldierState.IDLE; stateTimer = 2.0f
                        } else if (facing < 0f && x <= patrolMinX) {
                            if (prevX > patrolMinX) x = patrolMinX
                            state = SoldierState.IDLE; stateTimer = 2.0f
                        }
                    }
                }
                SoldierState.SUSPICIOUS -> {
                    stateTimer -= dt
                    if (stateTimer <= 0f) {
                        state = SoldierState.INVESTIGATE; stateTimer = 4.5f
                    }
                }
                SoldierState.INVESTIGATE -> {
                    val delta = investigateX - x
                    if (abs(delta) > 18f) {
                        facing = if (delta > 0f) 1f else -1f
                        moveSpeed = 98f
                        val nextX = x + facing * moveSpeed * dt
                        val bodyCheck = Rect2D(nextX - 18f, y - 145f, 36f, 140f, blocksLight = false)
                        if (solids.none { !it.isOneWay && it.overlaps(bodyCheck) }) {
                            x = nextX
                        } else {
                            state = SoldierState.SEARCH; stateTimer = 2.8f
                        }
                    } else {
                        state = SoldierState.SEARCH; stateTimer = 3.2f
                    }
                }
                SoldierState.SEARCH -> {
                    stateTimer -= dt
                    if (stateTimer <= 0f) state = SoldierState.PATROL
                }
                SoldierState.ALERT -> {
                    val hasLock = seesPlayer || (confirmedMemoryTimer > 0f && !player.isDead && !player.isCaptured &&
                        Raycast2D.hasLineOfSight(flashlight.x, flashlight.y, lastSeenX, lastSeenY, solids))
                    val fireTargetX = if (seesPlayer) player.centerX() else lastSeenX
                    val fireTargetY = if (seesPlayer) player.centerY() else lastSeenY
                    val targetDist = hypot(fireTargetX - flashlight.x, fireTargetY - flashlight.y)
                    val inShootRange = targetDist <= shootRange
                    val targetX = if (hasLock) fireTargetX else investigateX
                    val delta = targetX - x

                    val shouldMove = when {
                        !hasLock -> abs(delta) > 22f
                        playerRunning && seesPlayer -> abs(delta) > 55f
                        !inShootRange -> true
                        else -> false
                    }
                    if (shouldMove) {
                        facing = if (delta >= 0f) 1f else -1f
                        moveSpeed = if (playerRunning) 198f else 156f
                        val nextX = x + facing * moveSpeed * dt
                        val bodyCheck = Rect2D(nextX - 18f, y - 145f, 36f, 140f, blocksLight = false)
                        if (solids.none { !it.isOneWay && it.overlaps(bodyCheck) }) {
                            x = nextX
                        }
                    }
                    if (hypot(player.x - x, player.y - y) < 48f && !player.isCaptured && !player.isCamouflaged) {
                        onCapturePlayer()
                    }
                    if (hasLock && !player.isDead && !player.isCaptured && inShootRange) {
                        facing = if (fireTargetX >= x) 1f else -1f
                        aimTimer -= dt
                        if (aimTimer <= 0f) {
                            onShootPlayer(muzzleX(), muzzleY(), fireTargetX, fireTargetY)
                            aimTimer = 0.78f
                        }
                        stateTimer = 4.0f
                    } else {
                        aimTimer = RED_PRE_SHOT_DELAY
                        stateTimer -= dt
                        if (stateTimer <= 0f) { state = SoldierState.SEARCH; stateTimer = 3.5f }
                    }
                }
            }
        }
        applyVerticalPhysics(dt, solids, audio, player.x)

        val clip = when (state) {
            SoldierState.ALERT -> when {
                isStationary || moveSpeed <= 10f -> "capture"
                hypot(player.x - x, player.y - y) < 55f -> "capture"
                else -> "alert_run"
            }
            SoldierState.PATROL, SoldierState.INVESTIGATE -> if (isStationary && !leavesPostForSound) "idle_scan" else "patrol_walk"
            SoldierState.SUSPICIOUS, SoldierState.SEARCH -> "suspicious"
            SoldierState.IDLE -> "idle_scan"
        }
        animator.play(clip)
        if (animator.update(dt) && moveSpeed > 10f) {
            val dToPlayer = abs(player.x - x)
            if (dToPlayer < 750f) {
                val gain = ((1f - dToPlayer / 750f) * 0.72f).coerceIn(0.06f, 0.72f)
                val pan = ((x - player.x) / 420f).coerceIn(-1f, 1f)
                audio.playSfx("soldier_boot", gain, pan, if (state == SoldierState.ALERT) 1.15f else 0.94f)
            }
        }

        updateFlashlight(dt)
    }

    private fun applyVerticalPhysics(dt: Float, solids: List<Rect2D>, audio: AudioEngine, listenerX: Float) {
        val wasOnGround = onGround
        val prevY = y
        vy = min(680f, vy + 1280f * dt)
        y += vy * dt
        onGround = false
        for (s in solids) {
            val horizOverlap = (x + footHalfW) > s.left && (x - footHalfW) < s.right
            if (!horizOverlap) continue
            if (vy >= 0f && prevY <= s.top + 14f && y >= s.top) {
                val impact = vy
                y = s.top
                vy = 0f
                onGround = true
                if (!wasOnGround && impact > 220f) {
                    val d = abs(listenerX - x)
                    if (d < 780f) {
                        val gain = ((1f - d / 780f) * 0.80f).coerceIn(0.08f, 0.80f)
                        val pan = ((x - listenerX) / 420f).coerceIn(-1f, 1f)
                        audio.playSfx("soldier_boot", gain, pan, 0.82f)
                    }
                }
            }
        }
    }

    private fun updateFlashlight(dt: Float) {
        val fi = frameIdx()
        val pitch = RIFLE_PITCH_RAD[fi]
        flashSweepAngle = if (facing > 0f) pitch else Math.PI.toFloat() - pitch
        flashlight.x = x + facing * FLASH_LENS_X[fi]
        flashlight.y = y + FLASH_LENS_Y[fi]
        flashlight.angleRad = flashSweepAngle
        val pen = sightPenaltyFactor.coerceIn(0.45f, 1.0f)
        val intPen = sightPenaltyFactor.coerceIn(0.55f, 1.0f)
        flashlight.range = 390f * pen
        when {
            state == SoldierState.ALERT -> {
                flashlight.r = 1.0f; flashlight.g = 0.14f; flashlight.b = 0.10f
                flashlight.intensity = (1.48f + 0.24f * sin(animTime * 28f)) * intPen
            }
            confirmActive -> {
                flashlight.r = 1.0f; flashlight.g = 0.86f; flashlight.b = 0.12f
                flashlight.intensity = 1.38f * intPen
            }
            state == SoldierState.SUSPICIOUS || state == SoldierState.INVESTIGATE || state == SoldierState.SEARCH -> {
                flashlight.r = 1.0f; flashlight.g = 0.78f; flashlight.b = 0.24f
                flashlight.intensity = 1.26f * intPen
            }
            else -> {
                flashlight.r = 0.90f; flashlight.g = 0.93f; flashlight.b = 0.96f
                flashlight.intensity = 1.15f * intPen
            }
        }
    }

    fun render(renderer: Renderer2D, tex: TexturePair) {
        val uv = animator.currentUvRect()
        val drawW = 114f
        val drawH = 171f
        if (isDead) {
            renderer.drawContactShadow(x, y + 4f, 118f, 16f, alpha = 0.45f)
            renderer.drawSprite(
                tex = tex,
                x = x - drawW * 0.5f,
                y = y - drawH * 0.52f + 16f,
                w = drawW,
                h = drawH,
                u0 = uv[0], v0 = uv[1], u1 = uv[2], v1 = uv[3],
                flipX = facing < 0f,
                tintR = 0.30f, tintG = 0.30f, tintB = 0.34f, tintA = 0.90f,
                emissiveScale = 0.05f,
                angleRad = if (facing >= 0f) -1.48f else 1.48f
            )
            return
        }
        if (onGround) {
            renderer.drawContactShadow(x, y + 2f, 68f, 15f, alpha = 0.52f)
        }
        val isAlert = state == SoldierState.ALERT
        val isYellow = !isAlert && confirmActive
        renderer.drawSprite(
            tex = tex,
            x = x - drawW * 0.5f,
            y = y - drawH + 18f,
            w = drawW,
            h = drawH,
            u0 = uv[0], v0 = uv[1], u1 = uv[2], v1 = uv[3],
            flipX = facing < 0f,
            outlineR = if (isAlert) 0.98f else if (isYellow) 1.0f else 0.85f,
            outlineG = if (isAlert) 0.22f else if (isYellow) 0.86f else 0.62f,
            outlineB = if (isAlert) 0.18f else if (isYellow) 0.14f else 0.45f,
            outlineA = if (isAlert) 0.58f else if (isYellow) 0.48f else 0.28f,
            emissiveScale = if (isAlert) 1.85f else if (isYellow) 1.55f else 1.25f
        )
    }
}

class SecurityCameraAI(
    val id: String,
    val x: Float,
    val y: Float,
    val minAngle: Float,
    val maxAngle: Float,
    var enabled: Boolean = true,
    val phaseOffset: Float = 0f,
    val sweepSpeed: Float = 0.72f,
    val canBeLinked: Boolean = true,
    val isBackupUnit: Boolean = false
) {
    private var phase = phaseOffset
    private var animTime = 0f
    var detectProgress = 0f
    var isTracking = false
    var redLockActive = false
    private var redLockTimer = 0f
    private val yellowDurationSec = 1.70f
    private val redTelegraphSec = 0.45f
    var destroyed = false
    val light = LightSource(
        id = "cam_$id",
        x = x,
        y = y + 18f,
        angleRad = (minAngle + maxAngle) * 0.5f,
        coneHalfAngleRad = 0.28f,
        range = 360f,
        intensity = 1.0f,
        type = LightType.CAMERA_SCAN,
        r = 0.92f, g = 0.88f, b = 0.84f,
        zHeight = 80f,
        canDetectPlayer = false
    )

    fun checkWitnessRogueRobot(
        rogue: VoltRobotAI,
        solids: List<Rect2D>,
        audio: AudioEngine,
        onZapRogue: (Float, Float, VoltRobotAI) -> Unit
    ): Boolean {
        if (!enabled || destroyed || rogue.isDead || rogue.rogueExposedTimer <= 0f) return false
        val dx = rogue.centerX() - light.x
        val dy = rogue.centerY() - light.y
        val dist = hypot(dx, dy)
        if (dist < 420f && Raycast2D.hasLineOfSight(light.x, light.y, rogue.centerX(), rogue.centerY(), solids)) {
            light.angleRad = atan2(dy, dx).coerceIn(minAngle, maxAngle)
            audio.playSfx("alarm_distant", 0.75f)
            onZapRogue(light.x, light.y, rogue)
            return true
        }
        return false
    }

    fun update(
        dt: Float,
        player: AlienPlayer,
        solids: List<Rect2D>,
        audio: AudioEngine,
        onTriggerAlarm: (Float) -> Unit
    ) {
        light.enabled = enabled && !destroyed
        if (!enabled || destroyed) {
            detectProgress = 0f
            isTracking = false
            redLockActive = false
            redLockTimer = 0f
            return
        }
        animTime += dt

        // Check if player is inside camera cone & visible
        val dx = player.centerX() - light.x
        val dy = player.centerY() - light.y
        val dist = hypot(dx, dy)
        val ang = atan2(dy, dx)
        val diff = abs(atan2(sin(ang - light.angleRad), cos(ang - light.angleRad)))
        val spotted = !player.isDead && !player.isCaptured && !player.isHidden && !player.isCamouflaged &&
            dist < light.range && diff < light.coneHalfAngleRad &&
            Raycast2D.hasLineOfSight(light.x, light.y, player.centerX(), player.centerY(), solids)

        isTracking = spotted
        if (spotted) {
            // Camera slows sweep and locks toward player while detecting!
            val targetAng = ang.coerceIn(minAngle, maxAngle)
            light.angleRad += (targetAng - light.angleRad) * min(1f, dt * 3.5f)
            if (redLockActive) {
                redLockTimer -= dt
                if (redLockTimer <= 0f) {
                    redLockActive = false
                    detectProgress = 0f
                    audio.playSfx("alarm_distant", 0.85f)
                    onTriggerAlarm(player.x)
                }
            } else {
                detectProgress = min(1f, detectProgress + dt / yellowDurationSec)
                if (detectProgress >= 1f) {
                    redLockActive = true
                    redLockTimer = redTelegraphSec
                    audio.playSfx("alert_sting", 0.85f)
                }
            }
        } else {
            redLockActive = false
            redLockTimer = 0f
            phase += dt * sweepSpeed
            val t = 0.5f + 0.5f * sin(phase)
            val sweepAng = minAngle + (maxAngle - minAngle) * t
            light.angleRad += (sweepAng - light.angleRad) * min(1f, dt * 5.0f)
            detectProgress = max(0f, detectProgress - dt * 0.55f)
        }

        // Clear 3-stage camera beam: normal -> YELLOW (1.70s min) -> pulsing RED (0.45s telegraph) -> alarm!
        when {
            redLockActive -> {
                light.r = 1.0f; light.g = 0.14f; light.b = 0.10f
                light.intensity = 1.38f + 0.28f * sin(animTime * 28f)
            }
            spotted || detectProgress > 0.02f -> {
                light.r = 1.0f; light.g = 0.86f; light.b = 0.12f
                light.intensity = 1.25f
            }
            isBackupUnit -> {
                light.r = 1.0f; light.g = 0.48f; light.b = 0.24f
                light.intensity = 1.0f
            }
            else -> {
                light.r = 0.92f; light.g = 0.88f; light.b = 0.84f
                light.intensity = 1.0f
            }
        }
    }

    fun render(renderer: Renderer2D, camTex: TexturePair, timeSec: Float) {
        val facingLeft = cos(light.angleRad) < 0f
        renderer.drawSprite(
            tex = camTex,
            x = x - 32f,
            y = y - 34f,
            w = 64f,
            h = 64f,
            flipX = facingLeft,
            tintR = if (destroyed) 0.28f else if (!enabled) 0.62f else 1.0f,
            tintG = if (destroyed) 0.28f else if (!enabled) 0.66f else 1.0f,
            tintB = if (destroyed) 0.30f else if (!enabled) 0.70f else 1.0f
        )
        if (!enabled || destroyed) return
        // Glowing emissive camera status LED (dim amber when sweeping, bright YELLOW warning, pulsing RED lock)
        val pulse = if (redLockActive || isTracking || detectProgress > 0.02f) {
            0.55f + 0.45f * sin(timeSec * (if (redLockActive) 28f else 16f))
        } else {
            0.65f + 0.35f * sin(timeSec * 3.2f + phaseOffset)
        }
        val ledX = if (facingLeft) x - 14f else x + 10f
        val ledY = y + 6f
        when {
            redLockActive -> {
                renderer.drawSolidRect(ledX - 3f, ledY - 3f, 10f, 10f, 1f, 0.14f, 0.10f, 0.38f * pulse, 1.1f * pulse, 0.12f, 0.08f)
                renderer.drawSolidRect(ledX, ledY, 4f, 4f, 1f, 0.20f, 0.16f, 1f, 1.3f * pulse, 0.16f, 0.10f)
            }
            isTracking || detectProgress > 0.02f -> {
                renderer.drawSolidRect(ledX - 3f, ledY - 3f, 10f, 10f, 1f, 0.86f, 0.12f, 0.35f * pulse, 1.0f * pulse, 0.84f * pulse, 0.10f)
                renderer.drawSolidRect(ledX, ledY, 4f, 4f, 1f, 0.90f, 0.18f, 1f, 1.2f * pulse, 0.92f * pulse, 0.16f)
            }
            else -> {
                renderer.drawSolidRect(ledX, ledY, 4f, 4f, 0.85f, 0.25f, 0.18f, 0.9f, 0.85f * pulse, 0.22f * pulse, 0.12f)
            }
        }
    }
}

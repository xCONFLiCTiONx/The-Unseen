package com.burrowbound.theunseen.game

import com.burrowbound.theunseen.engine.*
import com.burrowbound.theunseen.gl.Renderer2D
import com.burrowbound.theunseen.gl.SpriteSheetMeta
import com.burrowbound.theunseen.gl.TexturePair
import kotlin.math.*

/**
 * AREA 1051 — VOLT-MK3 Arc Patrol Automaton ("Volt Robot").
 * Patrols corridors back and forth and electrocutes intruders instead of shooting.
 * Can be taken over via bio-electric link: move around in disguise past enemies,
 * electrocute other enemies, or overheat/self-destruct. If another enemy witnesses
 * the possessed robot attacking, they destroy the robot and eject the alien safely!
 */
class VoltRobotAI(
    val id: String,
    val patrolMinX: Float,
    val patrolMaxX: Float,
    var x: Float,
    var y: Float,
    initialFacing: Float,
    sheetMeta: SpriteSheetMeta
) {
    var facing: Float = initialFacing
    var vy: Float = 0f
    var onGround: Boolean = true
    private val footHalfW: Float = 14f
    var state: SoldierState = SoldierState.PATROL
    var suspicion: Float = 0f
    var stateTimer: Float = 0f
    var investigateX: Float = x
    var animTime: Float = 0f

    var isDead: Boolean = false
    var isPossessed: Boolean = false
    var rogueExposedTimer: Float = 0f // >0 right after attacking while possessed -> witnesses kill it!
    var rebootTimer: Float = 0f       // Brief safe reboot after player disconnects
    var zapCooldown: Float = 0f
    var zapAnimTimer: Float = 0f
    var overheating: Boolean = false
    var overheatTimer: Float = 0f
    val overheatDuration: Float = 1.15f
    var pendingQueryChatter: Boolean = false
    var pendingStepDust: Boolean = false
    var pendingLandDust: Boolean = false
    val voicePitchOffset: Float = 0.88f + ((id.hashCode() and 0xFF) / 255f) * 0.24f

    private var aimTimer: Float = RED_PRE_SHOT_DELAY
    private var confirmTimer: Float = 0f
    private var confirmActive: Boolean = false
    private var confirmMaxDuration: Float = YELLOW_CONFIRM_MIN
    private var confirmedMemoryTimer: Float = 0f
    private var lastSeenX: Float = x
    private var lastSeenY: Float = y - 37f
    private var flashSweepAngle: Float = if (initialFacing > 0f) 0.14f else Math.PI.toFloat() - 0.14f
    val animator = SpriteAnimator(sheetMeta)

    val isVisualConfirming: Boolean get() = !isDead && !isPossessed && confirmActive
    val isRedAlert: Boolean get() = !isDead && !isPossessed && state == SoldierState.ALERT && confirmedMemoryTimer > 0f
    val confirmProgress: Float
        get() = when {
            isDead || isPossessed -> 0f
            isRedAlert -> 1f
            confirmActive -> (1f - confirmTimer / max(YELLOW_CONFIRM_MIN, confirmMaxDuration)).coerceIn(0.05f, 1f)
            else -> 0f
        }

    companion object {
        const val YELLOW_CONFIRM_MIN = 1.65f
        const val YELLOW_CONFIRM_MAX = 2.40f
        const val RED_PRE_SHOT_DELAY = 0.55f

        // Per-frame world-space offsets measured from volt_robot_emissive.png (drawW=114, drawH=142, yOff=15.1)
        private val VISOR_FRONT_X = floatArrayOf(
            1.3f, 0.0f, 0.0f, 1.3f, 2.7f, 2.7f, // idle_scan (0..5)
            4.0f, 4.0f, 4.0f, 4.0f, 4.0f, 4.0f, 4.0f, 4.0f, // patrol_walk (6..13)
            5.3f, 3.6f, 3.6f, 5.3f, 7.1f, 7.1f, // suspicious (14..19)
            7.6f, 7.6f, 7.6f, 7.6f, 7.6f, 7.6f, // alert_run (20..25)
            1.3f, 4.9f, 6.7f, // electrocute (26..28)
            1.3f, -8.9f, -13.8f // short_circuit (29..31)
        )
        private val VISOR_Y = floatArrayOf(
            -89.9f, -92.2f, -92.2f, -89.9f, -88.2f, -88.2f, // idle_scan
            -89.2f, -88.8f, -87.3f, -88.8f, -89.2f, -88.8f, -87.3f, -88.8f, // patrol_walk
            -88.3f, -90.4f, -90.4f, -88.3f, -85.0f, -85.0f, // suspicious
            -87.4f, -86.2f, -86.2f, -87.4f, -86.2f, -86.2f, // alert_run
            -89.9f, -88.4f, -87.4f, // electrocute
            -89.9f, -83.5f, -80.0f // short_circuit
        )
        private val PRONG_TIP_X = floatArrayOf(
            40.5f, 41.0f, 41.0f, 40.5f, 40.1f, 40.1f,
            41.0f, 41.4f, 41.4f, 41.4f, 41.0f, 40.5f, 40.5f, 40.5f,
            41.0f, 41.9f, 41.9f, 41.0f, 37.9f, 37.9f,
            42.3f, 42.8f, 42.8f, 42.3f, 41.9f, 41.9f,
            40.5f, 46.8f, 49.4f,
            40.5f, 37.9f, 36.1f
        )
        private val PRONG_TIP_Y = floatArrayOf(
            -64.6f, -69.4f, -69.4f, -64.6f, -59.8f, -59.8f,
            -61.0f, -62.6f, -62.5f, -62.6f, -61.0f, -58.3f, -56.2f, -58.3f,
            -56.3f, -64.4f, -64.4f, -56.3f, -48.7f, -48.7f,
            -60.6f, -62.1f, -62.1f, -60.6f, -56.7f, -56.7f,
            -66.2f, -63.0f, -61.1f,
            -66.2f, -57.8f, -38.9f
        )
    }

    private fun frameIdx(): Int = animator.currentFrameIndex().coerceIn(0, VISOR_FRONT_X.lastIndex)

    val headlamp = LightSource(
        id = "volt_lamp_$id",
        x = x + initialFacing * VISOR_FRONT_X[0],
        y = y + VISOR_Y[0],
        angleRad = if (facing > 0f) 0.14f else Math.PI.toFloat() - 0.14f,
        coneHalfAngleRad = 0.36f,
        range = 390f,
        intensity = 1.15f,
        type = LightType.CONE_FLASHLIGHT,
        r = 0.56f, g = 0.88f, b = 1.0f,
        zHeight = 96f,
        canDetectPlayer = false
    )

    init {
        animator.play("patrol_walk")
        updateHeadlamp(0f)
    }

    fun muzzleX(): Float = x + facing * PRONG_TIP_X[frameIdx()]
    fun muzzleY(): Float = y + PRONG_TIP_Y[frameIdx()]
    fun centerX(): Float = x
    fun centerY(): Float = y - 68f

    fun destroy(audio: AudioEngine? = null) {
        if (isDead) return
        isDead = true
        isPossessed = false
        overheating = false
        rogueExposedTimer = 0f
        headlamp.enabled = false
        animator.play("short_circuit")
        audio?.playSfx("electric_arc", 0.90f)
    }

    fun startReboot() {
        isPossessed = false
        rogueExposedTimer = 0f
        overheating = false
        overheatTimer = 0f
        rebootTimer = 2.6f
        suspicion = 0f
        confirmTimer = 0f
        confirmActive = false
        confirmedMemoryTimer = 0f
        state = SoldierState.IDLE
        stateTimer = 2.6f
    }

    fun triggerRogueZap(): Boolean {
        if (isDead || zapCooldown > 0f) return false
        zapCooldown = 0.48f
        zapAnimTimer = 0.30f
        rogueExposedTimer = 1.9f
        animator.play("electrocute")
        return true
    }

    fun hearSound(ev: SoundEvent) {
        if (isDead || isPossessed || rebootTimer > 0f) return
        val d = hypot(ev.x - x, ev.y - y)
        if (d <= ev.radius && state != SoldierState.ALERT) {
            val wasCalm = (state == SoldierState.IDLE || state == SoldierState.PATROL)
            investigateX = ev.x.coerceIn(patrolMinX - 280f, patrolMaxX + 280f)
            suspicion = min(1f, suspicion + ev.intensity * 0.60f)
            facing = if (investigateX >= x) 1f else -1f
            state = SoldierState.INVESTIGATE
            stateTimer = 5.5f
            if (wasCalm) pendingQueryChatter = true
        }
    }

    fun alertFromRadio(targetX: Float) {
        if (isDead || isPossessed || rebootTimer > 0f) return
        if (state != SoldierState.ALERT) {
            investigateX = targetX.coerceIn(patrolMinX - 280f, patrolMaxX + 280f)
            state = SoldierState.INVESTIGATE
            stateTimer = 6.0f
            suspicion = max(suspicion, 0.55f)
        }
    }

    fun checkWitnessRogueRobot(
        rogue: VoltRobotAI,
        solids: List<Rect2D>,
        audio: AudioEngine,
        onKillRogue: (Float, Float, VoltRobotAI) -> Unit
    ): Boolean {
        if (isDead || isPossessed || rebootTimer > 0f || rogue.id == id || rogue.isDead) return false
        if (rogue.rogueExposedTimer <= 0f) return false
        val fi = frameIdx()
        val eyeX = x + facing * VISOR_FRONT_X[fi]
        val eyeY = y + VISOR_Y[fi]
        val dx = rogue.centerX() - eyeX
        val dy = rogue.centerY() - eyeY
        val dist = hypot(dx, dy)
        val inFront = dx * facing > -30f
        if ((dist < 500f && inFront) || dist < 175f) {
            if (Raycast2D.hasLineOfSight(eyeX, eyeY, rogue.centerX(), rogue.centerY(), solids)) {
                facing = if (dx >= 0f) 1f else -1f
                animator.play("electrocute")
                audio.playSfx("alert_sting", 0.72f)
                onKillRogue(muzzleX(), muzzleY(), rogue)
                return true
            }
        }
        return false
    }

    fun updatePossessed(
        dt: Float,
        moveX: Float,
        runHeld: Boolean,
        solids: List<Rect2D>,
        audio: AudioEngine
    ) {
        animTime += dt
        zapCooldown = max(0f, zapCooldown - dt)
        zapAnimTimer = max(0f, zapAnimTimer - dt)
        if (rogueExposedTimer > 0f) rogueExposedTimer = max(0f, rogueExposedTimer - dt)

        if (isDead) {
            headlamp.enabled = false
            applyVerticalPhysics(dt, solids, audio, listenerX = null)
            animator.play("short_circuit")
            animator.update(dt)
            return
        }

        val speed = if (runHeld) 216f else 132f
        val moving = abs(moveX) > 0.10f
        if (moving) {
            facing = if (moveX > 0f) 1f else -1f
            val nx = x + moveX * speed * dt
            val bodyCheck = Rect2D(nx - 22f, y - 122f, 44f, 118f, blocksLight = false)
            if (solids.none { !it.isOneWay && it.overlaps(bodyCheck) }) {
                x = nx
            }
        }
        applyVerticalPhysics(dt, solids, audio, listenerX = null)

        val clip = when {
            zapAnimTimer > 0f -> "electrocute"
            moving && runHeld -> "alert_run"
            moving -> "patrol_walk"
            else -> "idle_scan"
        }
        animator.play(clip)
        if (animator.update(dt) && moving) {
            audio.playSfx("robot_step", 0.42f, 0f, if (runHeld) 1.15f else 0.96f)
            pendingStepDust = true
        }

        headlamp.enabled = true
        headlamp.canDetectPlayer = false
        headlamp.r = 0.24f
        headlamp.g = 0.98f
        headlamp.b = 0.82f
        headlamp.intensity = if (zapAnimTimer > 0f) 1.6f else 1.05f
        updateHeadlamp(dt)
    }

    fun updateAI(
        dt: Float,
        player: AlienPlayer,
        solids: List<Rect2D>,
        audio: AudioEngine,
        onRadioBackup: (Float) -> Unit,
        onZapPlayer: (Float, Float, Float, Float) -> Unit
    ) {
        animTime += dt
        zapCooldown = max(0f, zapCooldown - dt)
        zapAnimTimer = max(0f, zapAnimTimer - dt)
        if (rogueExposedTimer > 0f) rogueExposedTimer = max(0f, rogueExposedTimer - dt)

        if (isDead) {
            headlamp.enabled = false
            applyVerticalPhysics(dt, solids, audio, listenerX = player.x)
            animator.play("short_circuit")
            animator.update(dt)
            return
        }

        if (rebootTimer > 0f) {
            rebootTimer = max(0f, rebootTimer - dt)
            headlamp.enabled = false
            applyVerticalPhysics(dt, solids, audio, listenerX = player.x)
            animator.play("idle_scan")
            animator.update(dt * 0.35f)
            return
        }

        headlamp.enabled = true
        headlamp.canDetectPlayer = false
        val dx = player.centerX() - headlamp.x
        val dy = player.centerY() - headlamp.y
        val dist = hypot(dx, dy)
        val inFront = dx * facing > -12f
        val vertAngle = abs(atan2(dy, max(1f, abs(dx))))
        val shootRange = 365f
        val playerRunning = abs(player.vx) > 195f
        var seesPlayer = false
        var seenInHeadlamp = false

        // Note: Volt Robot detects via (1) its own headlamp cone at any angle, OR
        // (2) lit/open space ahead within a natural horizontal FOV (never steeply below a catwalk).
        // Already-locked (ALERT) targets cannot evade a fatal shot merely by tapping BLEND!
        val alreadyConfirmed = (state == SoldierState.ALERT && confirmedMemoryTimer > 0f)
        val canSpotPosture = !player.isDead && !player.isCaptured && !player.isHidden &&
            (!player.isCamouflaged || alreadyConfirmed)
        if (canSpotPosture) {
            val bodyH = if (player.isCrouching) player.crouchH else player.standH
            val litCenter = LightSampler.sampleSingleLightIllumination(
                player.centerX(), player.centerY(), headlamp, solids
            )
            val litUpper = LightSampler.sampleSingleLightIllumination(
                player.centerX(), player.y - bodyH * 0.82f, headlamp, solids
            )
            val headlampLit = max(litCenter, litUpper)
            val closeSameFloor = inFront && abs(player.y - y) < 36f && abs(dx) < 105f &&
                Raycast2D.hasLineOfSight(headlamp.x, headlamp.y, player.centerX(), player.centerY(), solids)
            val hasLOS = if (headlampLit > 0.08f || closeSameFloor) true else {
                inFront && vertAngle < 0.50f && Raycast2D.hasLineOfSight(
                    headlamp.x, headlamp.y, player.centerX(), player.centerY(), solids
                )
            }
            val inLitOrOpenSpace = closeSameFloor || (hasLOS && inFront && vertAngle < 0.50f && (
                (player.visibility >= 0.28f && dist < 540f) ||
                (!player.isCrouching && dist < 440f && player.visibility >= 0.14f) ||
                (dist < 175f && player.visibility >= 0.16f)
            ))
            // Once already locked onto player and they blend right in front of us, keep track briefly!
            val trackBlended = alreadyConfirmed && player.isCamouflaged && hasLOS &&
                hypot(player.centerX() - lastSeenX, player.centerY() - lastSeenY) < 95f

            if (headlampLit > 0.08f && !player.isCamouflaged) {
                seesPlayer = true
                seenInHeadlamp = true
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
                // Guaranteed >= 1.65s YELLOW warning before snapping RED and firing!
                val distNorm = (dist / 520f).coerceIn(0f, 1f)
                var baseConfirm = YELLOW_CONFIRM_MIN + distNorm * distNorm * (YELLOW_CONFIRM_MAX - YELLOW_CONFIRM_MIN)
                if (player.isCrouching) baseConfirm += 0.25f
                baseConfirm = baseConfirm.coerceIn(YELLOW_CONFIRM_MIN, 2.65f)

                if (!confirmActive) {
                    confirmActive = true
                    confirmMaxDuration = baseConfirm
                    confirmTimer = baseConfirm
                    if (state == SoldierState.IDLE || state == SoldierState.PATROL) {
                        pendingQueryChatter = true
                        state = SoldierState.INVESTIGATE
                        stateTimer = 4.8f
                    }
                } else {
                    confirmTimer -= dt
                }
                suspicion = (1f - confirmTimer / max(YELLOW_CONFIRM_MIN, confirmMaxDuration)).coerceIn(0.15f, 1f)
                if (confirmTimer <= 0f) {
                    confirmActive = false
                    confirmedMemoryTimer = 1.85f
                    audio.playSfx("alert_sting", 0.85f)
                    audio.playSfx("electric_arc", 0.42f, ((x - player.x) / 420f).coerceIn(-1f, 1f), 1.35f)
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
        when (state) {
            SoldierState.IDLE -> {
                stateTimer -= dt
                if (stateTimer <= 0f) {
                    facing = -facing
                    state = SoldierState.PATROL
                }
            }
            SoldierState.PATROL -> {
                moveSpeed = 76f
                val nx = x + facing * moveSpeed * dt
                val bodyCheck = Rect2D(nx - 22f, y - 122f, 44f, 118f, blocksLight = false)
                if (solids.any { !it.isOneWay && it.overlaps(bodyCheck) }) {
                    facing = -facing
                    state = SoldierState.IDLE
                    stateTimer = 1.4f
                } else {
                    val prevX = x
                    x = nx
                    if (facing > 0f && x >= patrolMaxX) {
                        if (prevX < patrolMaxX) x = patrolMaxX
                        state = SoldierState.IDLE; stateTimer = 1.8f
                    } else if (facing < 0f && x <= patrolMinX) {
                        if (prevX > patrolMinX) x = patrolMinX
                        state = SoldierState.IDLE; stateTimer = 1.8f
                    }
                }
            }
            SoldierState.SUSPICIOUS -> {
                stateTimer -= dt
                if (stateTimer <= 0f) { state = SoldierState.INVESTIGATE; stateTimer = 4.5f }
            }
            SoldierState.INVESTIGATE -> {
                val delta = investigateX - x
                if (abs(delta) > 22f) {
                    facing = if (delta > 0f) 1f else -1f
                    moveSpeed = 104f
                    val nx = x + facing * moveSpeed * dt
                    val bodyCheck = Rect2D(nx - 22f, y - 122f, 44f, 118f, blocksLight = false)
                    if (solids.none { !it.isOneWay && it.overlaps(bodyCheck) }) {
                        x = nx
                    } else {
                        state = SoldierState.SEARCH; stateTimer = 2.6f
                    }
                } else {
                    state = SoldierState.SEARCH; stateTimer = 3.6f
                }
            }
            SoldierState.SEARCH -> {
                stateTimer -= dt
                if (stateTimer <= 0f) state = SoldierState.PATROL
            }
            SoldierState.ALERT -> {
                val hasLock = seesPlayer || (confirmedMemoryTimer > 0f && !player.isDead && !player.isCaptured &&
                    Raycast2D.hasLineOfSight(headlamp.x, headlamp.y, lastSeenX, lastSeenY, solids))
                val fireTargetX = if (seesPlayer) player.centerX() else lastSeenX
                val fireTargetY = if (seesPlayer) player.centerY() else lastSeenY
                val targetDist = hypot(fireTargetX - headlamp.x, fireTargetY - headlamp.y)
                val inShootRange = targetDist <= shootRange
                val targetX = if (hasLock) fireTargetX else investigateX
                val delta = targetX - x

                // Core rule: if confirmed and in range while player is NOT running -> STOP AND FIRE!
                // If player IS running OR out of shooting range -> CHASE / move closer and shoot once in range!
                val shouldMove = when {
                    !hasLock -> abs(delta) > 22f
                    playerRunning && seesPlayer -> abs(delta) > 75f
                    !inShootRange -> true
                    else -> false
                }
                if (shouldMove) {
                    facing = if (delta >= 0f) 1f else -1f
                    moveSpeed = if (playerRunning) 188f else 156f
                    val nx = x + facing * moveSpeed * dt
                    val bodyCheck = Rect2D(nx - 22f, y - 122f, 44f, 118f, blocksLight = false)
                    if (solids.none { !it.isOneWay && it.overlaps(bodyCheck) }) {
                        x = nx
                    }
                }

                if (hasLock && !player.isDead && !player.isCaptured && inShootRange) {
                    facing = if (fireTargetX >= x) 1f else -1f
                    aimTimer -= dt
                    if (aimTimer <= 0f) {
                        zapAnimTimer = 0.34f
                        onZapPlayer(muzzleX(), muzzleY(), fireTargetX, fireTargetY)
                        aimTimer = 0.72f
                    }
                    stateTimer = 4.2f
                } else {
                    aimTimer = RED_PRE_SHOT_DELAY
                    stateTimer -= dt
                    if (stateTimer <= 0f) { state = SoldierState.SEARCH; stateTimer = 3.2f }
                }
            }
        }
        applyVerticalPhysics(dt, solids, audio, listenerX = player.x)

        val clip = when {
            zapAnimTimer > 0f -> "electrocute"
            state == SoldierState.ALERT && moveSpeed > 10f -> "alert_run"
            state == SoldierState.ALERT -> "suspicious"
            state == SoldierState.PATROL || state == SoldierState.INVESTIGATE -> "patrol_walk"
            state == SoldierState.SUSPICIOUS || state == SoldierState.SEARCH -> "suspicious"
            else -> "idle_scan"
        }
        animator.play(clip)
        if (animator.update(dt) && moveSpeed > 10f) {
            pendingStepDust = true
            val dToPlayer = abs(player.x - x)
            if (dToPlayer < 760f) {
                val gain = ((1f - dToPlayer / 760f) * 0.65f).coerceIn(0.05f, 0.65f)
                val pan = ((x - player.x) / 420f).coerceIn(-1f, 1f)
                audio.playSfx("robot_step", gain, pan, if (state == SoldierState.ALERT) 1.18f else 0.96f)
            }
        }

        // Headlamp shifts electric-cyan -> vivid YELLOW (1.65s+ warning) -> pulsing RED (0.55s lock) -> zap!
        when {
            state == SoldierState.ALERT -> {
                headlamp.r = 1.0f; headlamp.g = 0.14f; headlamp.b = 0.10f
                headlamp.intensity = 1.48f + 0.24f * sin(animTime * 28f)
            }
            confirmActive -> {
                headlamp.r = 1.0f; headlamp.g = 0.86f; headlamp.b = 0.12f
                headlamp.intensity = 1.38f
            }
            state == SoldierState.SUSPICIOUS || state == SoldierState.INVESTIGATE || state == SoldierState.SEARCH -> {
                headlamp.r = 1.0f; headlamp.g = 0.78f; headlamp.b = 0.24f
                headlamp.intensity = 1.25f
            }
            else -> { headlamp.r = 0.56f; headlamp.g = 0.88f; headlamp.b = 1.0f; headlamp.intensity = 1.15f }
        }
        updateHeadlamp(dt)
    }

    private fun applyVerticalPhysics(dt: Float, solids: List<Rect2D>, audio: AudioEngine, listenerX: Float?) {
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
                    pendingLandDust = true
                    if (listenerX == null) {
                        audio.playSfx("robot_step", 0.85f, 0f, 0.78f)
                    } else {
                        val d = abs(listenerX - x)
                        if (d < 820f) {
                            val gain = ((1f - d / 820f) * 0.80f).coerceIn(0.08f, 0.80f)
                            val pan = ((x - listenerX) / 420f).coerceIn(-1f, 1f)
                            audio.playSfx("robot_step", gain, pan, 0.78f)
                        }
                    }
                }
            }
        }
    }

    private fun updateHeadlamp(dt: Float) {
        val baseAngle = if (facing > 0f) 0.14f else Math.PI.toFloat() - 0.14f
        val sweep = when {
            isPossessed -> 0f
            state == SoldierState.SEARCH || state == SoldierState.SUSPICIOUS -> sin(animTime * 2.6f) * 0.30f
            state == SoldierState.IDLE -> sin(animTime * 1.2f) * 0.20f
            else -> sin(animTime * 3.4f) * 0.04f
        }
        flashSweepAngle += (baseAngle + sweep - flashSweepAngle) * min(1f, dt * 8f + 0.16f)
        val fi = frameIdx()
        headlamp.x = x + facing * VISOR_FRONT_X[fi]
        headlamp.y = y + VISOR_Y[fi]
        headlamp.angleRad = flashSweepAngle
    }

    fun render(renderer: Renderer2D, tex: TexturePair, timeSec: Float) {
        val uv = animator.currentUvRect()
        val drawW = 114f
        val drawH = 142f
        if (onGround) {
            renderer.drawContactShadow(x, y + 2f, 70f, 15f, alpha = 0.50f)
        }

        val jitterX = if (overheating) sin(timeSec * 65f) * 3.2f else 0f
        val tr = when {
            isDead -> 0.34f
            overheating -> 1.35f
            rebootTimer > 0f -> 0.65f
            else -> 1.0f
        }
        val tg = when {
            isDead -> 0.34f
            overheating -> 0.68f
            rebootTimer > 0f -> 0.72f
            else -> 1.0f
        }
        val tb = when {
            isDead -> 0.38f
            overheating -> 0.42f
            rebootTimer > 0f -> 0.78f
            else -> 1.0f
        }
        val (oR, oG, oB, oA) = when {
            isDead -> arrayOf(0.20f, 0.22f, 0.24f, 0.12f)
            isPossessed -> arrayOf(0.18f, 0.96f, 0.86f, 0.68f)
            overheating -> arrayOf(1.0f, 0.36f, 0.16f, 0.72f)
            state == SoldierState.ALERT -> arrayOf(1.0f, 0.18f, 0.14f, 0.58f)
            confirmActive -> arrayOf(1.0f, 0.86f, 0.14f, 0.52f)
            else -> arrayOf(0.32f, 0.84f, 1.0f, 0.36f)
        }
        val emScale = when {
            isDead -> 0.10f
            isPossessed -> 1.95f + 0.35f * sin(timeSec * 6f)
            overheating -> 2.1f
            rebootTimer > 0f -> 0.32f + 0.25f * sin(timeSec * 14f)
            state == SoldierState.ALERT -> 1.90f
            confirmActive -> 1.55f
            else -> 1.30f
        }

        renderer.drawSprite(
            tex = tex,
            x = x - drawW * 0.5f + jitterX,
            y = y - drawH + 15.1f,
            w = drawW,
            h = drawH,
            u0 = uv[0], v0 = uv[1], u1 = uv[2], v1 = uv[3],
            flipX = facing < 0f,
            tintR = tr, tintG = tg, tintB = tb,
            outlineR = oR, outlineG = oG, outlineB = oB, outlineA = oA,
            emissiveScale = emScale
        )
    }
}

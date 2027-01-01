package com.burrowbound.theunseen.game

import com.burrowbound.theunseen.engine.*
import com.burrowbound.theunseen.gl.Renderer2D
import com.burrowbound.theunseen.gl.SpriteSheetMeta
import com.burrowbound.theunseen.gl.TexturePair
import kotlin.math.*

/**
 * AREA 1051 — Heavy Containment Enforcer ("Aegis Juggernaut").
 * Towering armored bio-hazard trooper with wide intense floodlight cannon,
 * seismic footsteps, and a telegraphed high-voltage Arc-Shock beam!
 */
class HeavyEnforcerAI(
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
    private val footHalfW: Float = 18f
    var state: SoldierState = SoldierState.PATROL
    var suspicion: Float = 0f
    var stateTimer: Float = 0f
    var investigateX: Float = x
    var animTime: Float = 0f
    var isDead: Boolean = false
    private var chargeTimer: Float = RED_PRE_SHOT_DELAY
    private var confirmTimer: Float = 0f
    private var confirmActive: Boolean = false
    private var confirmMaxDuration: Float = YELLOW_CONFIRM_MIN
    private var confirmedMemoryTimer: Float = 0f
    private var lastSeenX: Float = x
    private var lastSeenY: Float = y - 37f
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
        const val YELLOW_CONFIRM_MIN = 1.70f
        const val YELLOW_CONFIRM_MAX = 2.45f
        const val RED_PRE_SHOT_DELAY = 0.55f

        // Per-frame world-space offsets measured from heavy_emissive.png (drawW=144, drawH=192, yOff=19.5)
        private val CANNON_LENS_X = floatArrayOf(
            48.2f, 48.0f, 48.0f, 48.2f, 47.8f, 47.8f, // idle_scan (0..5)
            47.7f, 47.9f, 47.9f, 47.9f, 47.7f, 47.5f, 47.4f, 47.5f, // patrol_walk (6..13)
            46.5f, 47.7f, 47.7f, 46.5f, 42.7f, 42.7f, // suspicious (14..19)
            47.4f, 47.5f, 47.5f, 47.5f, 47.4f, 47.1f, 46.9f, 47.1f, // alert_march (20..27)
            48.2f, 47.9f, 47.5f, 47.9f // arc_fire (28..31)
        )
        private val CANNON_LENS_Y = floatArrayOf(
            -81.0f, -88.1f, -88.1f, -81.0f, -74.6f, -74.6f, // idle_scan
            -76.7f, -78.5f, -78.4f, -78.5f, -76.7f, -74.2f, -72.4f, -74.2f, // patrol_walk
            -68.7f, -80.7f, -80.7f, -68.7f, -57.0f, -57.0f, // suspicious
            -76.6f, -78.9f, -78.4f, -78.9f, -76.6f, -73.4f, -70.3f, -73.4f, // alert_march
            -83.2f, -91.1f, -94.6f, -91.1f // arc_fire
        )
        private val CANNON_PITCH_RAD = floatArrayOf(
            0.035f, -0.071f, -0.071f, 0.035f, 0.141f, 0.141f, // idle_scan
            0.105f, 0.068f, 0.052f, 0.068f, 0.105f, 0.142f, 0.157f, 0.142f, // patrol_walk
            0.227f, 0.015f, 0.015f, 0.227f, 0.439f, 0.439f, // suspicious
            0.087f, 0.038f, 0.017f, 0.038f, 0.087f, 0.137f, 0.157f, 0.137f, // alert_march
            0.0f, -0.151f, -0.151f, 0.0f // arc_fire
        )
        private val VISOR_X = floatArrayOf(
            -3.3f, -3.8f, -3.8f, -3.3f, -2.8f, -2.8f,
            -0.4f, -0.4f, -0.5f, -0.4f, -0.4f, -0.4f, -0.5f, -0.4f,
            1.6f, 1.6f, 1.6f, 1.6f, 1.6f, 1.6f,
            2.8f, 2.9f, 2.8f, 2.9f, 2.8f, 2.9f, 2.8f, 2.9f,
            -3.3f, -6.3f, -7.7f, -6.3f
        )
        private val VISOR_Y = floatArrayOf(
            -126.6f, -128.3f, -128.3f, -126.6f, -124.6f, -124.6f,
            -125.5f, -125.1f, -123.8f, -125.1f, -125.5f, -125.1f, -123.8f, -125.1f,
            -123.9f, -123.9f, -123.9f, -123.9f, -123.9f, -123.9f,
            -123.7f, -122.8f, -121.3f, -122.8f, -123.7f, -122.8f, -121.3f, -122.8f,
            -126.6f, -127.8f, -128.4f, -127.8f
        )
    }

    private fun frameIdx(): Int = animator.currentFrameIndex().coerceIn(0, CANNON_LENS_X.lastIndex)
    private fun lensX(): Float = x + facing * CANNON_LENS_X[frameIdx()]
    private fun lensY(): Float = y + CANNON_LENS_Y[frameIdx()]
    private fun visorX(): Float = x + facing * VISOR_X[frameIdx()]
    private fun visorY(): Float = y + VISOR_Y[frameIdx()]

    val floodlight = LightSource(
        id = "heavy_flood_$id",
        x = x + initialFacing * CANNON_LENS_X[0],
        y = y + CANNON_LENS_Y[0],
        angleRad = if (facing > 0f) CANNON_PITCH_RAD[0] else Math.PI.toFloat() - CANNON_PITCH_RAD[0],
        coneHalfAngleRad = 0.42f,
        range = 460f,
        intensity = 1.22f,
        type = LightType.CONE_FLASHLIGHT,
        r = 0.90f, g = 0.93f, b = 0.96f,
        zHeight = 105f,
        canDetectPlayer = false
    )

    init {
        animator.play("patrol_walk")
        updateFloodlight()
    }

    fun kill() {
        if (isDead) return
        isDead = true
        floodlight.enabled = false
    }

    fun checkWitnessRogueRobot(
        rogue: VoltRobotAI,
        solids: List<Rect2D>,
        audio: AudioEngine,
        onArcRogue: (Float, Float, VoltRobotAI) -> Unit
    ): Boolean {
        if (isDead || rogue.isDead || rogue.rogueExposedTimer <= 0f) return false
        val eyeX = visorX()
        val eyeY = visorY()
        val dx = rogue.centerX() - eyeX
        val dy = rogue.centerY() - eyeY
        val dist = hypot(dx, dy)
        val inFront = dx * facing > -24f
        if ((dist < 510f && inFront) || dist < 180f) {
            if (Raycast2D.hasLineOfSight(eyeX, eyeY, rogue.centerX(), rogue.centerY(), solids)) {
                facing = if (dx >= 0f) 1f else -1f
                audio.playSfx("alert_sting", 0.80f)
                onArcRogue(lensX(), lensY(), rogue)
                return true
            }
        }
        return false
    }

    fun hearSound(ev: SoundEvent) {
        if (isDead) return
        val d = hypot(ev.x - x, ev.y - y)
        if (d <= ev.radius * 1.1f && state != SoldierState.ALERT) {
            investigateX = ev.x.coerceIn(patrolMinX - 180f, patrolMaxX + 180f)
            suspicion = min(1f, suspicion + ev.intensity * 0.55f)
            state = SoldierState.SUSPICIOUS
            stateTimer = 0.85f
            facing = if (investigateX >= x) 1f else -1f
        }
    }

    fun alertFromRadio(targetX: Float) {
        if (isDead) return
        if (state != SoldierState.ALERT) {
            investigateX = targetX.coerceIn(patrolMinX - 200f, patrolMaxX + 200f)
            state = SoldierState.INVESTIGATE
            stateTimer = 6.0f
            suspicion = max(suspicion, 0.55f)
        }
    }

    fun update(
        dt: Float,
        player: AlienPlayer,
        solids: List<Rect2D>,
        audio: AudioEngine,
        onHeavyStep: (Float) -> Unit,
        onArcFire: (Float, Float, Float, Float) -> Unit,
        onCapture: () -> Unit
    ) {
        if (isDead) {
            floodlight.enabled = false
            applyVerticalPhysics(dt, solids, audio, player.x, onHeavyStep)
            return
        }
        floodlight.enabled = true
        animTime += dt
        val dx = player.centerX() - floodlight.x
        val dy = player.centerY() - floodlight.y
        val dist = hypot(dx, dy)
        val inFront = dx * facing > -12f
        val vertAngle = abs(atan2(dy, max(1f, abs(dx))))
        val shootRange = 410f
        val playerRunning = abs(player.vx) > 195f
        var seesPlayer = false
        var seenInFloodlight = false

        val alreadyConfirmed = (state == SoldierState.ALERT && confirmedMemoryTimer > 0f)
        val canSpotPosture = !player.isDead && !player.isCaptured && !player.isHidden &&
            (!player.isCamouflaged || alreadyConfirmed)
        if (canSpotPosture) {
            val bodyH = if (player.isCrouching) player.crouchH else player.standH
            val litCenter = LightSampler.sampleSingleLightIllumination(
                player.centerX(), player.centerY(), floodlight, solids
            )
            val litUpper = LightSampler.sampleSingleLightIllumination(
                player.centerX(), player.y - bodyH * 0.82f, floodlight, solids
            )
            val floodLit = max(litCenter, litUpper)
            val closeSameFloor = inFront && abs(player.y - y) < 36f && abs(dx) < 115f &&
                Raycast2D.hasLineOfSight(floodlight.x, floodlight.y, player.centerX(), player.centerY(), solids)
            val hasLOS = if (floodLit > 0.08f || closeSameFloor) true else {
                inFront && vertAngle < 0.50f && Raycast2D.hasLineOfSight(
                    floodlight.x, floodlight.y, player.centerX(), player.centerY(), solids
                )
            }
            val inLitOrOpenSpace = closeSameFloor || (hasLOS && inFront && vertAngle < 0.50f && (
                (player.visibility >= 0.28f && dist < 560f) ||
                (!player.isCrouching && dist < 460f && player.visibility >= 0.14f) ||
                (dist < 185f && player.visibility >= 0.16f)
            ))
            val trackBlended = alreadyConfirmed && player.isCamouflaged && hasLOS &&
                hypot(player.centerX() - lastSeenX, player.centerY() - lastSeenY) < 95f

            if (floodLit > 0.08f && !player.isCamouflaged) {
                seesPlayer = true
                seenInFloodlight = true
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
                var baseConfirm = YELLOW_CONFIRM_MIN + distNorm * distNorm * (YELLOW_CONFIRM_MAX - YELLOW_CONFIRM_MIN)
                if (player.isCrouching) baseConfirm += 0.25f
                baseConfirm = baseConfirm.coerceIn(YELLOW_CONFIRM_MIN, 2.75f)

                if (!confirmActive) {
                    confirmActive = true
                    confirmMaxDuration = baseConfirm
                    confirmTimer = baseConfirm
                    if (state == SoldierState.IDLE || state == SoldierState.PATROL) {
                        state = SoldierState.INVESTIGATE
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
                    chargeTimer = RED_PRE_SHOT_DELAY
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
                if (stateTimer <= 0f) { facing = -facing; state = SoldierState.PATROL }
            }
            SoldierState.PATROL -> {
                moveSpeed = 52f
                val nx = x + facing * moveSpeed * dt
                val bodyCheck = Rect2D(nx - 26f, y - 165f, 52f, 160f, blocksLight = false)
                if (solids.any { !it.isOneWay && it.overlaps(bodyCheck) }) {
                    facing = -facing; state = SoldierState.IDLE; stateTimer = 2.0f
                } else {
                    val prevX = x
                    x = nx
                    if (facing > 0f && x >= patrolMaxX) {
                        if (prevX < patrolMaxX) x = patrolMaxX
                        state = SoldierState.IDLE; stateTimer = 2.4f
                    } else if (facing < 0f && x <= patrolMinX) {
                        if (prevX > patrolMinX) x = patrolMinX
                        state = SoldierState.IDLE; stateTimer = 2.4f
                    }
                }
            }
            SoldierState.SUSPICIOUS -> {
                stateTimer -= dt
                if (stateTimer <= 0f) { state = SoldierState.INVESTIGATE; stateTimer = 4.5f }
            }
            SoldierState.INVESTIGATE -> {
                val delta = investigateX - x
                if (abs(delta) > 20f) {
                    facing = if (delta > 0f) 1f else -1f
                    moveSpeed = 72f
                    val nx = x + facing * moveSpeed * dt
                    val bodyCheck = Rect2D(nx - 26f, y - 165f, 52f, 160f, blocksLight = false)
                    if (solids.none { !it.isOneWay && it.overlaps(bodyCheck) }) x = nx
                    else { state = SoldierState.SEARCH; stateTimer = 3.0f }
                } else { state = SoldierState.SEARCH; stateTimer = 3.5f }
            }
            SoldierState.SEARCH -> {
                stateTimer -= dt
                if (stateTimer <= 0f) state = SoldierState.PATROL
            }
            SoldierState.ALERT -> {
                val hasLock = seesPlayer || (confirmedMemoryTimer > 0f && !player.isDead && !player.isCaptured &&
                    Raycast2D.hasLineOfSight(floodlight.x, floodlight.y, lastSeenX, lastSeenY, solids))
                val fireTargetX = if (seesPlayer) player.centerX() else lastSeenX
                val fireTargetY = if (seesPlayer) player.centerY() else lastSeenY
                val targetDist = hypot(fireTargetX - floodlight.x, fireTargetY - floodlight.y)
                val inShootRange = targetDist <= shootRange
                val targetX = if (hasLock) fireTargetX else investigateX
                val delta = targetX - x

                val shouldMove = when {
                    !hasLock -> abs(delta) > 22f
                    playerRunning && seesPlayer -> abs(delta) > 58f
                    !inShootRange -> true
                    else -> false
                }
                if (shouldMove) {
                    facing = if (delta >= 0f) 1f else -1f
                    moveSpeed = if (playerRunning) 118f else 92f
                    val nx = x + facing * moveSpeed * dt
                    val bodyCheck = Rect2D(nx - 26f, y - 165f, 52f, 160f, blocksLight = false)
                    if (solids.none { !it.isOneWay && it.overlaps(bodyCheck) }) x = nx
                }

                if (hypot(player.x - x, player.y - y) < 58f && !player.isCaptured && !player.isCamouflaged) onCapture()
                if (hasLock && !player.isDead && !player.isCaptured && inShootRange) {
                    facing = if (fireTargetX >= x) 1f else -1f
                    chargeTimer -= dt
                    if (chargeTimer <= 0f) {
                        onArcFire(lensX(), lensY(), fireTargetX, fireTargetY)
                        chargeTimer = 0.95f
                    }
                    stateTimer = 4.5f
                } else {
                    chargeTimer = RED_PRE_SHOT_DELAY
                    stateTimer -= dt
                    if (stateTimer <= 0f) { state = SoldierState.SEARCH; stateTimer = 3.2f }
                }
            }
        }
        applyVerticalPhysics(dt, solids, audio, player.x, onHeavyStep)

        val clip = when (state) {
            SoldierState.ALERT -> if ((seesPlayer && chargeTimer < 0.25f) || moveSpeed <= 10f) "arc_fire" else "alert_march"
            SoldierState.PATROL, SoldierState.INVESTIGATE -> "patrol_walk"
            SoldierState.SUSPICIOUS, SoldierState.SEARCH -> "suspicious"
            SoldierState.IDLE -> "idle_scan"
        }
        animator.play(clip)
        if (animator.update(dt) && moveSpeed > 10f) {
            val d = abs(player.x - x)
            if (d < 820f) {
                val gain = ((1f - d / 820f) * 0.90f).coerceIn(0.08f, 0.90f)
                val pan = ((x - player.x) / 480f).coerceIn(-1f, 1f)
                audio.playSfx("soldier_boot", gain, pan, 0.68f) // deep booming juggernaut stomp!
                onHeavyStep(gain)
            }
        }

        updateFloodlight()
        when {
            state == SoldierState.ALERT -> {
                floodlight.r = 1.0f; floodlight.g = 0.14f; floodlight.b = 0.10f
                floodlight.intensity = 1.48f + 0.26f * sin(animTime * 28f)
            }
            confirmActive -> {
                floodlight.r = 1.0f; floodlight.g = 0.86f; floodlight.b = 0.12f
                floodlight.intensity = 1.38f
            }
            state == SoldierState.SUSPICIOUS || state == SoldierState.INVESTIGATE || state == SoldierState.SEARCH -> {
                floodlight.r = 1.0f; floodlight.g = 0.78f; floodlight.b = 0.24f
                floodlight.intensity = 1.28f
            }
            else -> {
                floodlight.r = 0.90f; floodlight.g = 0.93f; floodlight.b = 0.96f
                floodlight.intensity = 1.22f
            }
        }
    }

    private fun updateFloodlight() {
        val fi = frameIdx()
        floodlight.x = x + facing * CANNON_LENS_X[fi]
        floodlight.y = y + CANNON_LENS_Y[fi]
        val pitch = CANNON_PITCH_RAD[fi]
        floodlight.angleRad = if (facing > 0f) pitch else Math.PI.toFloat() - pitch
    }

    private fun applyVerticalPhysics(
        dt: Float,
        solids: List<Rect2D>,
        audio: AudioEngine,
        listenerX: Float,
        onHeavyStep: (Float) -> Unit
    ) {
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
                    if (d < 860f) {
                        val gain = ((1f - d / 860f) * 0.96f).coerceIn(0.10f, 0.96f)
                        val pan = ((x - listenerX) / 480f).coerceIn(-1f, 1f)
                        audio.playSfx("soldier_boot", gain, pan, 0.58f)
                        onHeavyStep(gain)
                    }
                }
            }
        }
    }

    fun render(renderer: Renderer2D, tex: TexturePair) {
        val uv = animator.currentUvRect()
        val drawW = 144f
        val drawH = 192f
        if (isDead) {
            renderer.drawContactShadow(x, y + 4f, 145f, 18f, alpha = 0.45f)
            renderer.drawSprite(
                tex = tex,
                x = x - drawW * 0.5f,
                y = y - drawH * 0.52f + 18f,
                w = drawW,
                h = drawH,
                u0 = uv[0], v0 = uv[1], u1 = uv[2], v1 = uv[3],
                flipX = facing < 0f,
                tintR = 0.28f, tintG = 0.28f, tintB = 0.32f, tintA = 0.90f,
                emissiveScale = 0.05f,
                angleRad = if (facing >= 0f) -1.48f else 1.48f
            )
            return
        }
        if (onGround) {
            renderer.drawContactShadow(x, y + 2f, 88f, 18f, alpha = 0.56f)
        }
        val isAlert = state == SoldierState.ALERT
        val isYellow = !isAlert && confirmActive
        renderer.drawSprite(
            tex = tex,
            x = x - drawW * 0.5f,
            y = y - drawH + 19.5f,
            w = drawW,
            h = drawH,
            u0 = uv[0], v0 = uv[1], u1 = uv[2], v1 = uv[3],
            flipX = facing < 0f,
            outlineR = if (isAlert) 1.0f else if (isYellow) 1.0f else 0.96f,
            outlineG = if (isAlert) 0.18f else if (isYellow) 0.86f else 0.62f,
            outlineB = if (isAlert) 0.14f else if (isYellow) 0.14f else 0.22f,
            outlineA = if (isAlert) 0.58f else if (isYellow) 0.48f else 0.32f,
            emissiveScale = if (isAlert) 1.90f else if (isYellow) 1.55f else 1.25f
        )
    }
}

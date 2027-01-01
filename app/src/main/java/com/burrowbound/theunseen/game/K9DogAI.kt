package com.burrowbound.theunseen.game

import com.burrowbound.theunseen.engine.*
import com.burrowbound.theunseen.gl.Renderer2D
import com.burrowbound.theunseen.gl.SpriteSheetMeta
import com.burrowbound.theunseen.gl.TexturePair
import kotlin.math.*
import kotlin.random.Random

enum class DogState {
    KENNEL_WAIT,   // Behind steel bars growling/barking until release trigger fires!
    PATROL,        // Trotting guard zone
    ALERT_BARK,    // Brief fierce bark windup (0.42s) before charging
    CHASE,         // Full-speed bounding shepherd gallop right on your heels!
    LEAP_LUNGE,    // Explosive jaws-open pounce (over trenches or final lunge)
    DOOR_BLOCKED   // Skids & throws itself snarling against slammed door / shutter / ledge!
}

class K9DogAI(
    val id: String,
    val patrolMinX: Float,
    val patrolMaxX: Float,
    var x: Float,
    var y: Float,
    val groundY: Float,
    initialFacing: Float,
    sheetMeta: SpriteSheetMeta,
    var initialState: DogState = DogState.PATROL,
    val triggerReleaseX: Float = -9999f,   // Player crossing this X unleashes kennel hound!
    val chaseStopX: Float = 99999f,        // Solid door/fence where hound gets trapped barking!
    val chaseStopDoorId: String? = null,   // If set, trapped once this door closes or passes!
    val kennelId: String? = null
) {
    var facing: Float = initialFacing
    var state: DogState = initialState
    var vy: Float = 0f
    var vx: Float = 0f
    var animTime: Float = 0f
    var barkCooldown: Float = 0.25f
    var growlCooldown: Float = 0.8f
    var stateTimer: Float = 0f
    var released: Boolean = (initialState != DogState.KENNEL_WAIT)
    var closeCallTriggered: Boolean = false
    var leapCooldown: Float = 0f
    var maxChaseSpeed: Float = 264f
    var minChaseSpeed: Float = 210f
    var lowBlockerMaxX: Float = -9999f     // Optional crouch-duct X range where hound skids underneath!
    val animator = SpriteAnimator(sheetMeta)
    private val rng = Random(id.hashCode())

    // Subtle red harness beacon + glowing eyes reflected faintly on floor!
    val beacon = LightSource(
        id = "dog_led_$id",
        x = x, y = y - 28f,
        angleRad = (Math.PI * 0.5).toFloat(),
        coneHalfAngleRad = Math.PI.toFloat(),
        range = 68f,
        intensity = 0.22f,
        type = LightType.EMERGENCY_PULSE,
        flickerPhase = rng.nextFloat() * 6f,
        r = 1.0f, g = 0.24f, b = 0.14f,
        zHeight = 40f,
        canDetectPlayer = false
    )

    fun unleash(audio: AudioEngine, playerX: Float) {
        if (released) return
        released = true
        state = DogState.ALERT_BARK
        stateTimer = 0.34f
        facing = if (playerX >= x) 1f else -1f
        val pan = ((x - playerX) / 480f).coerceIn(-1f, 1f)
        audio.playDogBark(gain = 1.0f, pan = pan, fierce = true)
        audio.playDogSnarl(gain = 0.72f, pan = pan)
    }

    fun hearSound(ev: SoundEvent, audio: AudioEngine, playerX: Float) {
        if (state == DogState.KENNEL_WAIT || state == DogState.DOOR_BLOCKED) return
        val d = hypot(ev.x - x, ev.y - y)
        if (d <= ev.radius * 1.15f && state == DogState.PATROL) {
            facing = if (ev.x >= x) 1f else -1f
            state = DogState.ALERT_BARK
            stateTimer = 0.40f
            audio.playDogBark(gain = 0.85f, pan = ((x - playerX) / 480f).coerceIn(-1f, 1f), fierce = false)
        }
    }

    fun alertFromBackup(targetX: Float) {
        if (state == DogState.PATROL) {
            facing = if (targetX >= x) 1f else -1f
            state = DogState.CHASE
        }
    }

    fun update(
        dt: Float,
        player: AlienPlayer,
        solids: List<Rect2D>,
        doors: List<SecurityDoor>,
        audio: AudioEngine,
        onAlertPack: (Float) -> Unit,
        onMaulPlayer: () -> Unit,
        onCloseCall: (Float, Float) -> Unit,
        onDoorSlamImpact: (Float, Float) -> Unit
    ) {
        animTime += dt
        barkCooldown = max(0f, barkCooldown - dt)
        growlCooldown = max(0f, growlCooldown - dt)
        leapCooldown = max(0f, leapCooldown - dt)

        val dx = player.x - x
        val dy = player.y - y
        val dist = hypot(dx, dy)
        val pan = ((x - player.x) / 520f).coerceIn(-1f, 1f)
        val distGain = (1f - (dist / 1050f)).coerceIn(0.18f, 1.0f)

        // Check leash release trigger for dramatic ambush scenes!
        if (!released && triggerReleaseX > -9000f && player.x >= triggerReleaseX && !player.isDead && !player.isCaptured) {
            unleash(audio, player.x)
            onAlertPack(player.x)
        }

        // Check if blocked by a closed target door during chase
        val targetDoor = chaseStopDoorId?.let { did -> doors.firstOrNull { it.id == did } }
        val doorNowClosed = targetDoor != null && !targetDoor.isOpen && targetDoor.openProgress < 0.35f

        when (state) {
            DogState.KENNEL_WAIT -> {
                facing = if (dx >= 0f) 1f else -1f
                if (dist < 420f && growlCooldown <= 0f) {
                    growlCooldown = 2.0f + rng.nextFloat() * 1.4f
                    if (dist < 260f) {
                        audio.playDogBark(distGain * 0.78f, pan, fierce = false)
                    } else {
                        audio.playDogGrowl(distGain * 0.72f, pan)
                    }
                }
                animator.play(if (dist < 280f) "alert_bark" else "idle_growl")
            }

            DogState.PATROL -> {
                val spd = 88f
                x += facing * spd * dt
                if (x >= patrolMaxX) { x = patrolMaxX; facing = -1f }
                else if (x <= patrolMinX) { x = patrolMinX; facing = 1f }

                // Keen hound senses: wide sight + close smell even through shadows!
                val inFront = dx * facing > -45f
                val canDetect = !player.isDead && !player.isCaptured && !player.isHidden &&
                    ((!player.isCamouflaged && dist < 390f && inFront && abs(dy) < 120f) || dist < 130f)
                if (canDetect && Raycast2D.hasLineOfSight(x, y - 34f, player.centerX(), player.centerY(), solids)) {
                    facing = if (dx >= 0f) 1f else -1f
                    state = DogState.ALERT_BARK
                    stateTimer = 0.38f
                    audio.playDogBark(distGain * 0.98f, pan, fierce = true)
                    onAlertPack(player.x)
                }
                animator.play("patrol_trot")
            }

            DogState.ALERT_BARK -> {
                stateTimer -= dt
                facing = if (dx >= 0f) 1f else -1f
                if (barkCooldown <= 0f) {
                    barkCooldown = 0.36f
                    audio.playDogBark(distGain, pan, fierce = true)
                }
                if (stateTimer <= 0f) {
                    state = DogState.CHASE
                    barkCooldown = 0.22f
                }
                animator.play("alert_bark")
            }

            DogState.CHASE -> {
                facing = if (dx >= 0f) 1f else -1f

                // Player escaped up onto high roof / truck! Dog snaps wildly from below!
                if (abs(dx) < 130f && player.y < y - 92f) {
                    if (barkCooldown <= 0f) {
                        barkCooldown = 0.42f + rng.nextFloat() * 0.25f
                        audio.playDogBark(distGain * 1.0f, pan, fierce = true)
                    }
                    if (!closeCallTriggered && abs(dx) < 95f) {
                        closeCallTriggered = true
                        onCloseCall(x, y - 48f)
                    }
                    animator.play("skid_snap")
                    vy = min(680f, vy + 1280f * dt)
                    y = min(groundY, y + vy * dt)
                    beacon.x = x; beacon.y = y - 32f
                    animator.update(dt)
                    return
                }

                // Fair cinematic pursuit: charges from far off into view on your heels,
                // ALWAYS lets you make the gate if you keep moving (even walking!),
                // and catches you fast if you stop or hesitate.
                val gapDist = abs(dx)
                val playerMovingAway = (player.vx * facing) > 105f
                val targetSpeed = when {
                    doorNowClosed && facing > 0f -> 340f // slam dramatically into the closed gate!
                    !playerMovingAway -> maxChaseSpeed   // stopped/hesitated -> closes in & catches!
                    gapDist > 420f -> max(295f, abs(player.vx) + 52f) // sprint in from far off-screen!
                    gapDist > 210f -> max(154f, abs(player.vx) * 0.96f)
                    else -> min(minChaseSpeed, abs(player.vx) * 0.88f) // stay menacingly close without unfair catch!
                }
                vx += (facing * targetSpeed - vx) * min(1f, dt * 6.5f)
                val nextX = x + vx * dt

                // Trapped right behind slamming blast door or perimeter gate!
                val hitHardStop = (facing > 0f && nextX >= chaseStopX)
                val hitClosedDoor = targetDoor != null && doorNowClosed && facing > 0f &&
                    nextX >= targetDoor.x - 28f && x <= targetDoor.x + 12f
                if (hitHardStop || hitClosedDoor) {
                    x = if (hitClosedDoor) targetDoor!!.x - 26f else chaseStopX
                    vx = 0f
                    state = DogState.DOOR_BLOCKED
                    stateTimer = 999f
                    audio.playDogBark(1.0f, pan, fierce = true)
                    audio.playDogSnarl(0.85f, pan)
                    onDoorSlamImpact(x + facing * 18f, y - 34f)
                    if (abs(player.x - x) < 165f) onCloseCall(x, y - 38f)
                    animator.play("skid_snap")
                    return
                }

                // Blocked by solid walls?
                val wallBox = Rect2D(nextX - 24f, y - 48f, 48f, 42f, blocksLight = false)
                val hitWall = solids.any { !it.isOneWay && it.overlaps(wallBox) }
                if (hitWall) {
                    // Close-call ducked under duct / low shutter! Hound slams & snarls at the shutter!
                    if (player.x > x + 30f && !closeCallTriggered) {
                        closeCallTriggered = true
                        onCloseCall(x, y - 36f)
                        onDoorSlamImpact(x + facing * 22f, y - 36f)
                    }
                    vx = 0f
                    if (barkCooldown <= 0f) {
                        barkCooldown = 0.44f
                        audio.playDogBark(distGain, pan, fierce = true)
                    }
                    animator.play("skid_snap")
                } else {
                    x = nextX
                    // Only leap-lunge when the player STOPS right in front of the hound!
                    if (!playerMovingAway && abs(dx) in 58f..135f && abs(dy) < 50f && leapCooldown <= 0f && y >= groundY - 2f) {
                        state = DogState.LEAP_LUNGE
                        vy = -310f
                        vx = facing * (maxChaseSpeed + 72f)
                        leapCooldown = 2.4f
                        audio.playDogSnarl(distGain * 0.95f, pan)
                        audio.playDogBark(distGain * 0.95f, pan, fierce = true)
                        animator.play("leap_lunge")
                    } else {
                        animator.play("sprint_gallop")
                        // Ferocious continuous chasing bark cadence (varied real CC0 barks!)
                        if (barkCooldown <= 0f && dist < 850f) {
                            barkCooldown = 0.46f + rng.nextFloat() * 0.34f
                            if (rng.nextFloat() < 0.24f) {
                                audio.playDogSnarl(distGain * 0.85f, pan)
                            } else {
                                audio.playDogBark(distGain * 0.96f, pan, fierce = true)
                            }
                        }
                    }
                }

                // Contact maul check (slightly forgiving hitbox so dodging by inches FEELS awesome!)
                if (!player.isDead && !player.isCaptured && abs(player.x - x) < 34f && abs(player.y - y) < 34f) {
                    onMaulPlayer()
                }
            }

            DogState.LEAP_LUNGE -> {
                vy = min(680f, vy + 1280f * dt)
                val nextX = x + vx * dt
                val hitHardStop = (facing > 0f && nextX >= chaseStopX)
                val hitClosedDoor = targetDoor != null && doorNowClosed && facing > 0f &&
                    nextX >= targetDoor.x - 28f && x <= targetDoor.x + 12f
                val wallBox = Rect2D(nextX - 24f, y - 48f, 48f, 42f, blocksLight = false)
                val hitWall = solids.any { !it.isOneWay && it.overlaps(wallBox) }

                if (hitHardStop || hitClosedDoor || hitWall) {
                    vx = 0f
                    state = if (hitHardStop || hitClosedDoor) DogState.DOOR_BLOCKED else DogState.CHASE
                    if (hitClosedDoor || hitHardStop) {
                        onDoorSlamImpact(x + facing * 18f, y - 34f)
                    }
                    audio.playDogBark(distGain, pan, fierce = true)
                } else {
                    x = nextX
                }
                y += vy * dt
                if (y >= groundY) {
                    y = groundY
                    vy = 0f
                    if (state == DogState.LEAP_LUNGE) {
                        // Missed the player by inches? Trigger close-call adrenaline!
                        if (!player.isDead && abs(player.x - x) < 105f && !closeCallTriggered) {
                            closeCallTriggered = true
                            onCloseCall(x, y - 34f)
                        }
                        state = DogState.CHASE
                    }
                }
                if (!player.isDead && !player.isCaptured && abs(player.x - x) < 36f && abs(player.y - y) < 38f) {
                    onMaulPlayer()
                }
                animator.play("leap_lunge")
            }

            DogState.DOOR_BLOCKED -> {
                // Frenetically jumping and barking against the slammed door/gate behind you!
                if (dist < 760f && barkCooldown <= 0f) {
                    barkCooldown = 0.52f + rng.nextFloat() * 0.48f
                    if (rng.nextFloat() < 0.28f) {
                        audio.playDogSnarl(distGain * 0.90f, pan)
                    } else {
                        audio.playDogBark(distGain * 0.96f, pan, fierce = true)
                    }
                    if (dist < 420f) onDoorSlamImpact(x + facing * 20f, y - 36f)
                }
                animator.play("skid_snap")
            }
        }

        // Gravity fallback for non-leaping states
        if (state != DogState.LEAP_LUNGE && state != DogState.KENNEL_WAIT) {
            if (y < groundY) {
                vy = min(680f, vy + 1280f * dt)
                y = min(groundY, y + vy * dt)
            } else {
                y = groundY
                vy = 0f
            }
        }

        val isPaw = animator.update(dt)
        if (isPaw && (state == DogState.CHASE || state == DogState.PATROL) && dist < 640f) {
            audio.playSfx("alien_step", distGain * (if (state == DogState.CHASE) 0.44f else 0.18f), pan, 1.48f)
        }
        beacon.x = x - facing * 12f
        beacon.y = y - 34f
        beacon.intensity = if (state == DogState.CHASE || state == DogState.DOOR_BLOCKED || state == DogState.LEAP_LUNGE) 0.36f else 0.16f
    }

    fun render(renderer: Renderer2D, tex: TexturePair) {
        val uv = animator.currentUvRect()
        val drawW = 104f
        val drawH = 78f
        renderer.drawContactShadow(x, y + 2f, 76f, 14f, alpha = 0.46f)
        val chasing = state == DogState.CHASE || state == DogState.LEAP_LUNGE || state == DogState.ALERT_BARK || state == DogState.DOOR_BLOCKED
        renderer.drawSprite(
            tex = tex,
            x = x - drawW * 0.5f,
            y = y - drawH + 10f,
            w = drawW,
            h = drawH,
            u0 = uv[0], v0 = uv[1], u1 = uv[2], v1 = uv[3],
            flipX = facing < 0f,
            outlineR = if (chasing) 1.0f else 0.85f,
            outlineG = if (chasing) 0.36f else 0.62f,
            outlineB = if (chasing) 0.22f else 0.42f,
            outlineA = if (chasing) 0.42f else 0.24f,
            emissiveScale = if (chasing) 1.65f else 1.05f
        )
    }
}

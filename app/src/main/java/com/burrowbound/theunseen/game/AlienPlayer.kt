package com.burrowbound.theunseen.game

import com.burrowbound.theunseen.engine.*
import com.burrowbound.theunseen.gl.Renderer2D
import com.burrowbound.theunseen.gl.SpriteSheetMeta
import com.burrowbound.theunseen.gl.TexturePair
import kotlin.math.*

data class PlayerInput(
    var moveX: Float = 0f,
    var moveY: Float = 0f,
    var crouch: Boolean = false,
    var run: Boolean = false,
    var jumpPressed: Boolean = false,
    var interactPressed: Boolean = false,
    var camoHeld: Boolean = false
)

/**
 * The Player Character: Disturbing, hunched extraterrestrial organism.
 * Supports both manual touch/gamepad controls AND double-tap-to-position smart movement!
 */
class AlienPlayer(startX: Float, startY: Float, sheetMeta: SpriteSheetMeta) {
    var x: Float = startX
    var y: Float = startY // bottom-center (feet)
    var vx: Float = 0f
    var vy: Float = 0f
    var facing: Float = 1f

    var onGround: Boolean = false
    var isCrouching: Boolean = false
    var isClimbing: Boolean = false
    var isHidden: Boolean = false
    var isCaptured: Boolean = false
    var isDead: Boolean = false

    var visibility: Float = 0.04f
    var lightExposure: Float = 0f // 0..1 builds up when lingering in bright lights
    var camoAmount: Float = 0f    // 0..1 optical chameleon blend
    var camoEnergy: Float = 1f    // 0..1 limited camouflage reserve
    val isCamouflaged: Boolean get() = camoAmount >= 0.65f
    private var wasCamoHeld: Boolean = false
    var camoDepletedLock: Boolean = false

    // Double-tap-to-position movement target!
    var moveTarget: Vec2? = null
    var autoInteractSwitchId: String? = null
    private var blockedTimer: Float = 0f
    private var scrapeTimer: Float = 0f
    // AAA platforming feel: coyote time + jump buffering + chase adrenaline burst!
    private var coyoteTimer: Float = 0f
    private var jumpBufferTimer: Float = 0f
    var adrenalineBoost: Float = 0f // 0..1 while chased by K9 hounds!

    val animator = SpriteAnimator(sheetMeta)

    val standW = 30f
    val standH = 74f
    val crouchH = 38f

    fun collider(): Rect2D {
        val h = if (isCrouching) crouchH else standH
        return Rect2D(x - standW * 0.5f, y - h, standW, h, blocksLight = false)
    }

    fun centerX(): Float = x
    fun centerY(): Float = y - (if (isCrouching) crouchH else standH) * 0.5f

    fun cancelAutoMove() {
        moveTarget = null
        autoInteractSwitchId = null
        blockedTimer = 0f
    }

    fun resetTo(rx: Float, ry: Float) {
        x = rx
        y = ry
        vx = 0f
        vy = 0f
        facing = 1f
        onGround = false
        isCrouching = false
        isClimbing = false
        isHidden = false
        isCaptured = false
        isDead = false
        lightExposure = 0f
        camoAmount = 0f
        camoEnergy = 1f
        camoDepletedLock = false
        wasCamoHeld = false
        coyoteTimer = 0f
        jumpBufferTimer = 0f
        adrenalineBoost = 0f
        cancelAutoMove()
        animator.play("idle")
    }

    fun update(
        dt: Float,
        input: PlayerInput,
        solids: List<Rect2D>,
        crates: List<PushableCrate>,
        ladders: List<ClimbableLadder>,
        hidingZones: List<HidingZone>,
        switches: List<ElectricalSwitch>,
        audio: AudioEngine,
        emitSound: (SoundEvent) -> Unit,
        onAutoInteract: (ElectricalSwitch) -> Unit,
        onDust: (Float, Float, Float, Int, Boolean) -> Unit = { _, _, _, _, _ -> }
    ) {
        if (isCaptured || isDead) {
            camoAmount = max(0f, camoAmount - dt * 4f)
            animator.play("captured")
            animator.update(dt)
            return
        }

        // Adaptive Camouflage (must fully recharge to 100% before activating again, even if holding button!)
        val canBlend = onGround && !isClimbing && !camoDepletedLock && camoEnergy > 0.02f
        val blendingActive = input.camoHeld && canBlend
        if (blendingActive) {
            if (!wasCamoHeld) {
                audio.playSfx("camo_on", 0.65f)
                cancelAutoMove()
            }
            camoAmount = min(1f, camoAmount + dt * 4.2f)
            val movingUnderCamo = abs(input.moveX) > 0.12f
            val drainRate = if (movingUnderCamo) 0.095f else 0.050f
            camoEnergy = max(0f, camoEnergy - dt * drainRate)
            if (camoEnergy <= 0.001f) {
                camoDepletedLock = true
                camoAmount = min(camoAmount, 0.35f)
            }
        } else {
            if (wasCamoHeld && camoEnergy < 0.999f) {
                // Lock immediately on release too so tapping cannot bypass full recharge!
                camoDepletedLock = true
            }
            camoAmount = max(0f, camoAmount - dt * 4.5f)
            val rechargeRate = if (visibility < 0.25f) 0.38f else 0.26f
            camoEnergy = min(1f, camoEnergy + dt * rechargeRate)
            if (camoDepletedLock && camoEnergy >= 0.999f) {
                camoDepletedLock = false
            }
        }
        wasCamoHeld = blendingActive

        // Manual directional input cancels double-tap target immediately
        if (abs(input.moveX) > 0.1f || abs(input.moveY) > 0.25f || input.jumpPressed) {
            cancelAutoMove()
        }

        // Resolve double-tap-to-position smart input
        var effMoveX = input.moveX
        var effMoveY = if (blendingActive) 0f else input.moveY
        var effCrouch = if (blendingActive) true else input.crouch
        val target = if (blendingActive) null else moveTarget
        if (target != null) {
            val dx = target.x - x
            val dy = target.y - (y - 30f)
            if (abs(dx) <= 12f && abs(dy) <= 42f) {
                // Arrived!
                autoInteractSwitchId?.let { swId ->
                    switches.firstOrNull { it.id == swId }?.let { onAutoInteract(it) }
                }
                cancelAutoMove()
            } else {
                if (abs(dx) > 10f) effMoveX = if (dx > 0f) 1f else -1f
                // Auto-crouch if target is inside a hiding zone or low space
                val targetInHide = hidingZones.any { it.rect.contains(target.x, target.y) }
                if (targetInHide || target.y > y - 28f) {
                    effCrouch = true
                }
                // Auto-climb if target is vertically separated near a ladder
                val nearLadder = ladders.firstOrNull { abs(it.x - x) < 28f && target.y < y - 50f }
                if (nearLadder != null) {
                    effMoveY = if (target.y < y - 20f) -1f else 1f
                }
            }
        }

        // Ladder proximity check (generous vertical & horizontal grab range for diagonal thumbpad grabs!)
        val nearLadder = ladders.firstOrNull {
            abs(x - it.x) <= 30f && y >= it.topY - 12f && y <= it.bottomY + 16f
        }

        // Ceiling clearance check (forces crouch inside vents & beneath machinery)
        val standCheck = Rect2D(x - standW * 0.45f, y - standH, standW * 0.9f, standH - crouchH, blocksLight = false)
        val ceilingBlocked = solids.any { !it.isOneWay && it.overlaps(standCheck) }

        // Start or continue ladder climbing BEFORE crouch eats Down input!
        // Lower Y threshold (0.18f) lets you catch ladders effortlessly when running diagonally forward & slightly up.
        if (nearLadder != null) {
            val wantsUp = effMoveY < -0.18f && y > nearLadder.topY + 2f
            val wantsDown = effMoveY > 0.18f && y < nearLadder.bottomY - 2f
            if (isClimbing || wantsUp || wantsDown) {
                isClimbing = true
                isCrouching = false
                x += (nearLadder.x - x) * min(1f, dt * 14f)
                vy = if (abs(effMoveY) > 0.18f) {
                    val climbFactor = (abs(effMoveY) * 1.45f).coerceIn(0.68f, 1.0f)
                    sign(effMoveY) * climbFactor * 185f
                } else 0f
                vx = 0f

                // Step cleanly onto top platform when reaching top
                if (effMoveY < -0.18f && y <= nearLadder.topY + 6f) {
                    y = nearLadder.topY
                    vy = 0f
                    isClimbing = false
                    onGround = true
                }
                // Release cleanly onto floor when reaching bottom
                else if (effMoveY > 0.18f && y >= nearLadder.bottomY - 4f) {
                    y = nearLadder.bottomY
                    vy = 0f
                    isClimbing = false
                    onGround = true
                }
                // Allow stepping off horizontally ONLY on a pure horizontal pull (not diagonal climb!)
                else if (abs(effMoveX) > 0.72f && abs(effMoveY) < 0.15f) {
                    isClimbing = false
                }
            }
        } else {
            isClimbing = false
        }

        // Allow crouch toggle during sprint (for sprint-sliding under shutters!) while ceilingBlocked always enforces crouch.
        isCrouching = if (blendingActive) {
            true
        } else {
            (effCrouch || (effMoveY > 0.65f && nearLadder == null) || ceilingBlocked) && !isClimbing
        }

        if (!isClimbing) {
            val sprintSpeed = 292f + adrenalineBoost * 22f
            val maxSpeed = when {
                blendingActive -> 92f
                isCamouflaged -> 92f
                isCrouching -> if (input.run && abs(vx) > 150f) 172f else 98f // smooth tactical sprint-slide under shutters!
                input.run -> sprintSpeed
                else -> 168f
            }
            if (onGround) coyoteTimer = 0.11f else coyoteTimer = max(0f, coyoteTimer - dt)
            if (input.jumpPressed) jumpBufferTimer = 0.12f else jumpBufferTimer = max(0f, jumpBufferTimer - dt)

            if (onGround) {
                vx = approach(vx, effMoveX * maxSpeed, 1550f * dt)
            } else {
                if (abs(effMoveX) > 0.1f) {
                    val targetVx = effMoveX * maxSpeed
                    if (!(effMoveX * vx > 0f && abs(vx) > abs(targetVx))) {
                        vx = approach(vx, targetVx, 740f * dt)
                    }
                } else {
                    vx = approach(vx, 0f, 55f * dt)
                }
            }
            if (abs(effMoveX) > 0.1f) facing = if (effMoveX > 0f) 1f else -1f

            if (!blendingActive && jumpBufferTimer > 0f && coyoteTimer > 0f && !ceilingBlocked) {
                isCrouching = false
                vy = -515f
                onGround = false
                coyoteTimer = 0f
                jumpBufferTimer = 0f
                if (abs(vx) > 20f) {
                    vx = (vx * 1.12f).coerceIn(-315f, 315f)
                }
            }
            vy = min(680f, vy + 1280f * dt)
        } else if (input.jumpPressed) {
            isClimbing = false
            vy = -345f
        }

        // Horizontal movement + crate pushing + wall collision
        val prevX = x
        x += vx * dt
        val allSolids = solids + crates.map { it.rect() }
        var col = collider()
        scrapeTimer -= dt
        for (c in crates) {
            if (col.overlaps(c.rect()) && onGround && abs(vx) > 15f) {
                val pushDir = if (vx > 0f) 1f else -1f
                c.x += pushDir * 72f * dt
                for (s in solids) {
                    if (!s.isOneWay && c.rect().overlaps(s)) {
                        c.x = if (pushDir > 0f) s.left - c.w else s.right
                    }
                }
                if (scrapeTimer <= 0f) {
                    emitSound(SoundEvent(c.x + c.w * 0.5f, c.y + c.h, 330f, 0.92f))
                    audio.playSfx("crate_scrape", 0.6f)
                    scrapeTimer = 0.45f
                }
            }
        }
        col = collider()
        var hitWall = false
        for (s in allSolids) {
            if (s.isOneWay) continue
            if (col.overlaps(s)) {
                if (x > prevX) x = s.left - standW * 0.5f - 0.1f
                else if (x < prevX) x = s.right + standW * 0.5f + 0.1f
                vx = 0f
                hitWall = true
                col = collider()
            }
        }

        // Cancel auto-move cleanly if blocked by a wall/closed door
        if (moveTarget != null) {
            if (hitWall && abs(x - prevX) < 0.2f) {
                blockedTimer += dt
                if (blockedTimer > 0.35f) cancelAutoMove()
            } else {
                blockedTimer = 0f
            }
        }

        // Vertical movement + floor/ceiling collision
        val wasOnGround = onGround
        val prevY = y
        y += vy * dt
        onGround = false
        col = collider()
        for (s in allSolids) {
            if (s.isOneWay) {
                if (!isClimbing && vy >= 0f && prevY <= s.top + 14f && col.overlaps(s)) {
                    y = s.top
                    vy = 0f
                    onGround = true
                    col = collider()
                }
                continue
            }
            if (col.overlaps(s)) {
                if (vy > 0f) {
                    val impact = vy
                    y = s.top
                    vy = 0f
                    onGround = true
                    if (!wasOnGround && impact > 260f) {
                        audio.playSfx("alien_land", 0.72f)
                        emitSound(SoundEvent(x, y, 230f, 0.68f))
                        onDust(x, y, 0f, 6, true)
                    }
                } else if (vy < 0f) {
                    y = s.bottom + (if (isCrouching) crouchH else standH)
                    vy = 0f
                }
                col = collider()
            }
        }

        isHidden = isCrouching && hidingZones.any { it.rect.contains(x, y - 16f) }

        // Drive Blender sprite animation clip
        val clip = when {
            blendingActive && abs(vx) > 12f -> "crawl"
            blendingActive -> "crouch_idle"
            isClimbing -> "climb"
            !onGround && vy < 0f -> "jump"
            !onGround -> "fall_land"
            isHidden && abs(vx) < 10f -> "hide"
            isCrouching && abs(vx) > 12f -> "crawl"
            isCrouching -> "crouch_idle"
            abs(vx) > 180f -> "run"
            abs(vx) > 12f -> "walk"
            else -> "idle"
        }
        animator.play(clip)
        // Freeze ladder climb animation completely when stationary; reverse when climbing down
        val animDt = if (isClimbing) {
            when {
                abs(vy) < 5f -> 0f
                vy < 0f -> dt * (abs(vy) / 145f)
                else -> -dt * (abs(vy) / 145f)
            }
        } else {
            dt
        }
        val isFootstep = animator.update(animDt)
        if (isFootstep && isClimbing && abs(vy) > 5f) {
            audio.playSfx("alien_step", 0.24f, 0f, 1.18f)
            emitSound(SoundEvent(x, y, 75f, 0.18f))
        } else if (isFootstep && onGround) {
            when (clip) {
                "crawl" -> {
                    audio.playSfx("alien_crawl", 0.25f)
                    emitSound(SoundEvent(x, y, 55f, 0.14f))
                }
                "run" -> {
                    audio.playSfx("alien_step", 0.68f, 0f, 1.08f)
                    emitSound(SoundEvent(x, y, 300f, 0.85f))
                    onDust(x, y, vx.coerceIn(-1f, 1f), 4, false)
                }
                "walk" -> {
                    audio.playSfx("alien_step", 0.35f)
                    emitSound(SoundEvent(x, y, 115f, 0.30f))
                    onDust(x, y, vx.coerceIn(-1f, 1f), 2, false)
                }
            }
        }
    }

    fun render(renderer: Renderer2D, tex: TexturePair, timeSec: Float = 0f) {
        val uv = animator.currentUvRect()
        val drawSize = 104f
        if (onGround) {
            renderer.drawContactShadow(x, y + 1f, if (isCrouching) 56f else 44f, 12f, alpha = 0.50f)
        }
        val bioPulse = if (isHidden || isCrouching) 0.48f else (0.95f + 0.25f * sin(timeSec * 3.1f))
        renderer.drawSprite(
            tex = tex,
            x = x - drawSize * 0.5f,
            y = y - drawSize + 19f,
            w = drawSize,
            h = drawSize,
            u0 = uv[0], v0 = uv[1], u1 = uv[2], v1 = uv[3],
            flipX = facing < 0f,
            camo = camoAmount,
            timeSec = timeSec,
            outlineR = 0.42f, outlineG = 0.88f, outlineB = 0.92f, outlineA = 0.34f,
            emissiveScale = bioPulse
        )
    }

    /** Renders the subtle iridescent optical-refraction shimmer aura while chameleon-blended. */
    fun renderCamoAura(renderer: Renderer2D, timeSec: Float) {
        if (camoAmount <= 0.02f) return
        val cx = centerX()
        val cy = centerY()
        val pulse = 0.75f + 0.25f * sin(timeSec * 5.2f)
        // Soft cyan-emerald refraction halo around silhouette
        renderer.drawSoftGlow(cx, cy, 82f, 92f, 0.14f, 0.85f, 0.78f, 0.11f * camoAmount * pulse)
        // Orbiting iridescent chromatophore motes
        for (i in 0 until 5) {
            val ang = timeSec * (2.2f + i * 0.35f) + i * 1.256f
            val ox = cx + cos(ang) * (20f + (i % 2) * 8f)
            val oy = cy + sin(ang * 1.3f) * (24f + (i % 3) * 6f)
            val r = if (i % 2 == 0) 0.20f else 0.48f
            val g = if (i % 2 == 0) 0.95f else 0.45f
            val b = if (i % 2 == 0) 0.88f else 0.98f
            renderer.drawSoftGlow(ox, oy, 12f, 12f, r, g, b, 0.28f * camoAmount)
        }
    }

    private fun approach(v: Float, target: Float, delta: Float): Float =
        if (v < target) min(target, v + delta) else max(target, v - delta)
}

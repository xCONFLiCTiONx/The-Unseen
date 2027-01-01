package com.burrowbound.theunseen.game

import com.burrowbound.theunseen.engine.*
import com.burrowbound.theunseen.gl.Renderer2D
import com.burrowbound.theunseen.gl.SpriteSheetMeta
import com.burrowbound.theunseen.gl.TexturePair
import kotlin.math.*

/**
 * AREA 1051 — Autonomous Search & Stun Drone ("Watcher Mk-II").
 * Patrols overhead sweeping a volumetric cone downward. Locking onto the alien
 * alerts nearby soldiers & hounds, then fires a high-voltage stun beam!
 */
class SearchDroneAI(
    val id: String,
    val minX: Float,
    val maxX: Float,
    var x: Float,
    val baseY: Float,
    initialFacing: Float,
    sheetMeta: SpriteSheetMeta,
    var enabled: Boolean = true,
    val phaseOffset: Float = 0f
) {
    var y: Float = baseY
    var facing: Float = initialFacing
    var detectProgress: Float = 0f
    var isLocking: Boolean = false
    var destroyed: Boolean = false
    private var phase: Float = phaseOffset
    private var stunCooldown: Float = 0f
    val animator = SpriteAnimator(sheetMeta)

    val light = LightSource(
        id = "drone_spot_$id",
        x = x,
        y = y + 18f,
        angleRad = (Math.PI * 0.5).toFloat(),
        coneHalfAngleRad = 0.28f,
        range = 420f,
        intensity = 1.05f,
        type = LightType.CAMERA_SCAN,
        r = 0.80f, g = 0.90f, b = 1.0f,
        zHeight = 90f,
        canDetectPlayer = false
    )

    fun checkWitnessRogueRobot(
        rogue: VoltRobotAI,
        solids: List<Rect2D>,
        audio: AudioEngine,
        onZapRogue: (Float, Float, VoltRobotAI) -> Unit
    ): Boolean {
        if (!enabled || destroyed || rogue.isDead || rogue.rogueExposedTimer <= 0f) return false
        val spotX = x + facing * 14f
        val spotY = y + 18f
        val dist = hypot(rogue.centerX() - spotX, rogue.centerY() - spotY)
        if (dist < 460f && Raycast2D.hasLineOfSight(spotX, spotY, rogue.centerX(), rogue.centerY(), solids)) {
            facing = if (rogue.x >= x) 1f else -1f
            audio.playSfx("alert_sting", 0.78f)
            onZapRogue(spotX, spotY, rogue)
            return true
        }
        return false
    }

    fun update(
        dt: Float,
        player: AlienPlayer,
        solids: List<Rect2D>,
        audio: AudioEngine,
        onAlertBackup: (Float) -> Unit,
        onZapPlayer: (Float, Float, Float, Float) -> Unit
    ) {
        light.enabled = enabled && !destroyed
        if (!enabled || destroyed) {
            detectProgress = 0f
            isLocking = false
            return
        }
        phase += dt
        stunCooldown = max(0f, stunCooldown - dt)

        // Smooth figure-8 patrol flight when scanning
        if (!isLocking) {
            val spd = 82f
            x += facing * spd * dt
            if (x >= maxX) { x = maxX; facing = -1f }
            else if (x <= minX) { x = minX; facing = 1f }
        } else {
            // Track slowly overhead while locked!
            val targetX = (player.x - facing * 36f).coerceIn(minX - 180f, maxX + 180f)
            x += (targetX - x) * min(1f, dt * 1.4f)
            facing = if (player.x >= x) 1f else -1f
        }
        y = baseY + sin(phase * 2.1f) * 14f

        val spotX = x + facing * 14f
        val spotY = y + 18f
        light.x = spotX
        light.y = spotY

        // Check cone sightline
        val dx = player.centerX() - spotX
        val dy = player.centerY() - spotY
        val dist = hypot(dx, dy)
        val ang = atan2(dy, dx)
        val diff = abs(atan2(sin(ang - light.angleRad), cos(ang - light.angleRad)))
        val spotted = !player.isDead && !player.isCaptured && !player.isHidden && !player.isCamouflaged &&
            dist < light.range && diff < light.coneHalfAngleRad &&
            Raycast2D.hasLineOfSight(spotX, spotY, player.centerX(), player.centerY(), solids)

        isLocking = spotted
        if (spotted) {
            val targetAng = ang.coerceIn(0.65f, 2.50f)
            light.angleRad += (targetAng - light.angleRad) * min(1f, dt * 5.2f)
            detectProgress = min(1f, detectProgress + dt * 0.65f)
            if (detectProgress >= 0.35f && stunCooldown <= 0f) {
                audio.playSfx("soldier_radio", 0.50f, ((x - player.x) / 480f).coerceIn(-1f, 1f), 1.45f)
                onAlertBackup(player.x)
                stunCooldown = 2.6f
            }
            if (detectProgress >= 1f) {
                detectProgress = 0.2f
                audio.playSfx("alert_sting", 0.90f)
                onZapPlayer(spotX, spotY, player.centerX(), player.centerY())
            }
        } else {
            val sweepBase = if (facing > 0f) (Math.PI * 0.44).toFloat() else (Math.PI * 0.56).toFloat()
            val targetAng = sweepBase + sin(phase * 1.15f) * 0.36f
            light.angleRad += (targetAng - light.angleRad) * min(1f, dt * 3.5f)
            detectProgress = max(0f, detectProgress - dt * 0.42f)
        }

        // Shift beam color from tactical ice-cyan -> warning amber -> crimson lock!
        val w = detectProgress.coerceIn(0f, 1f)
        light.r = 0.78f + 0.22f * w
        light.g = 0.92f * (1f - w * 0.80f)
        light.b = 1.00f * (1f - w * 0.86f)

        animator.play(if (isLocking || detectProgress > 0.2f) "alert_lock" else "hover_patrol")
        animator.update(dt)
    }

    fun render(renderer: Renderer2D, tex: TexturePair) {
        if (destroyed) return
        val uv = animator.currentUvRect()
        val drawW = 112f
        val drawH = 84f
        renderer.drawSprite(
            tex = tex,
            x = x - drawW * 0.5f,
            y = y - drawH * 0.5f,
            w = drawW,
            h = drawH,
            u0 = uv[0], v0 = uv[1], u1 = uv[2], v1 = uv[3],
            flipX = facing < 0f,
            tintR = if (!enabled) 0.55f else 1.0f,
            tintG = if (!enabled) 0.58f else 1.0f,
            tintB = if (!enabled) 0.62f else 1.0f,
            outlineR = if (!enabled) 0.25f else if (isLocking) 1.0f else 0.55f,
            outlineG = if (!enabled) 0.28f else if (isLocking) 0.25f else 0.82f,
            outlineB = if (!enabled) 0.30f else if (isLocking) 0.20f else 0.96f,
            outlineA = if (!enabled) 0.14f else if (isLocking) 0.52f else 0.28f,
            emissiveScale = if (!enabled) 0.08f else if (isLocking) 1.85f else 1.25f
        )
    }
}

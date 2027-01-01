package com.burrowbound.theunseen.game

import com.burrowbound.theunseen.gl.Renderer2D
import kotlin.math.*
import kotlin.random.Random

/**
 * Living environmental atmosphere simulation for Burrowbound / The Unseen.
 * Brings the subterranean facility to life with reactive hanging cables,
 * ceiling water drips & splash ripples, pressurized steam vents, electrical spark
 * showers, organic bio-spores, containment pod bubbles, blinking console LEDs,
 * drifting low-lying ground mist, and multi-depth dust motes.
 */
class AtmosphereSystem(
    private val worldWidth: Float,
    private val ceilingY: Float,
    private val floorY: Float,
    private val exteriorStartX: Float = 7750f,
    private val obsShift: Float = 1400f
) {
    private fun sx(x: Float): Float = if (x >= 1150f) x + obsShift else x
    private val rng = Random(4207)

    // 1. Reactive Hanging Cables (pendulum physics + subterranean draft)
    private data class HangingCable(
        val anchorX: Float,
        val anchorY: Float,
        val length: Float,
        val thickness: Float,
        val phase: Float,
        var angle: Float = 0f,
        var angVel: Float = 0f
    )
    private val cables = mutableListOf<HangingCable>()

    // 2. Ceiling Water Drips & Splash Ripples
    private data class DripEmitter(
        val x: Float,
        val y: Float,
        val targetY: Float,
        val interval: Float,
        var timer: Float
    )
    private data class WaterDrop(
        var x: Float,
        var y: Float,
        var vy: Float,
        val targetY: Float
    )
    private data class SplashRipple(
        val x: Float,
        val y: Float,
        var age: Float = 0f,
        val maxAge: Float = 0.65f,
        val maxRadius: Float = 26f
    )
    private val dripEmitters = mutableListOf<DripEmitter>()
    private val waterDrops = mutableListOf<WaterDrop>()
    private val ripples = mutableListOf<SplashRipple>()

    // 3. Pressurized Steam Vents
    private data class SteamVent(
        val x: Float,
        val y: Float,
        val dirX: Float,
        val dirY: Float,
        val cycleSec: Float,
        val burstSec: Float,
        val phase: Float,
        var emitAccum: Float = 0f
    )
    private data class SteamPuff(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var size: Float,
        val growRate: Float,
        var age: Float = 0f,
        val maxAge: Float = 1.8f,
        val alpha: Float = 0.14f
    )
    private val steamVents = mutableListOf<SteamVent>()
    private val steamPuffs = mutableListOf<SteamPuff>()

    // 4. Live Electrical Spark Showers
    private data class SparkEmitter(
        val x: Float,
        val y: Float,
        val periodSec: Float,
        val phase: Float,
        var cooldown: Float = 0f
    )
    private data class SparkParticle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var age: Float = 0f,
        val maxAge: Float = 0.65f
    )
    private val sparkEmitters = mutableListOf<SparkEmitter>()
    private val sparks = mutableListOf<SparkParticle>()

    // 5. Organic Bioluminescent Spores (near bio_growth & broken containment pods)
    private data class BioSpore(
        var x: Float,
        var y: Float,
        val homeX: Float,
        val homeY: Float,
        val speed: Float,
        val phase: Float,
        val size: Float,
        val r: Float,
        val g: Float,
        val b: Float
    )
    private val spores = mutableListOf<BioSpore>()

    // 6. Intact Containment Pod Fluid Bubbles
    private data class PodBubble(
        val baseX: Float,
        var y: Float,
        val minY: Float,
        val maxY: Float,
        val speed: Float,
        val phase: Float,
        val size: Float
    )
    private val podBubbles = mutableListOf<PodBubble>()

    // 7. Blinking Console & Machinery Status LEDs
    private data class ConsoleLed(
        val x: Float,
        val y: Float,
        val r: Float,
        val g: Float,
        val b: Float,
        val rate: Float,
        val phase: Float
    )
    private val consoleLeds = mutableListOf<ConsoleLed>()

    // 8. Low-Lying Drifting Ground Mist
    private data class MistWisp(
        var x: Float,
        val y: Float,
        val w: Float,
        val h: Float,
        val vx: Float,
        val alpha: Float,
        val r: Float,
        val g: Float,
        val b: Float,
        val minX: Float,
        val maxX: Float
    )
    private val mistWisps = mutableListOf<MistWisp>()

    // 9. Multi-Depth Parallax Dust Motes
    private data class DepthDust(
        var x: Float,
        var y: Float,
        val vx: Float,
        val vy: Float,
        val size: Float,
        val depth: Float, // 0.65 = far, 1.0 = mid, 1.25 = near
        val phase: Float
    )
    private val dust = mutableListOf<DepthDust>()

    // 10. Exterior Storm Rain Streaks & Lightning!
    private data class RainDrop(
        var x: Float,
        var y: Float,
        val speed: Float,
        val len: Float,
        val alpha: Float
    )
    private val rainDrops = mutableListOf<RainDrop>()
    var lightningLevel: Float = 0f
        private set
    private var lightningTimer: Float = 4.5f

    init {
        populateChapter1()
    }

    private fun populateChapter1() {
        // --- Hanging Cables across all rooms (incl. The Observation Chamber) ---
        val cableSpecs = listOf(
            Triple(165f, ceilingY, 130f),
            Triple(340f, ceilingY, 95f),
            Triple(670f, ceilingY, 165f),
            Triple(950f, ceilingY, 115f),
            Triple(1380f, ceilingY, 110f),          // Obs Chamber left edge
            Triple(1885f, ceilingY, 132f),          // Obs Chamber mid edge
            Triple(2385f, ceilingY, 108f),          // Obs Chamber guard side
            Triple(sx(1310f), ceilingY, 145f),
            Triple(sx(1780f), floorY - 149f, 92f),  // Hanging from high catwalk
            Triple(sx(2030f), floorY - 149f, 110f),
            Triple(sx(2490f), ceilingY, 140f),
            Triple(sx(2820f), floorY - 147f, 88f),
            Triple(sx(3100f), floorY - 147f, 105f),
            Triple(sx(3560f), ceilingY, 150f),
            Triple(sx(4110f), ceilingY, 175f),
            Triple(sx(4580f), ceilingY, 135f),
            Triple(sx(4960f), ceilingY, 160f),
            Triple(sx(5390f), ceilingY, 140f),
            Triple(sx(5720f), floorY - 152f, 98f),
            Triple(sx(6080f), ceilingY, 180f)
        )
        for ((i, spec) in cableSpecs.withIndex()) {
            cables += HangingCable(
                anchorX = spec.first,
                anchorY = spec.second,
                length = spec.third,
                thickness = if (i % 3 == 0) 2.5f else 1.8f,
                phase = i * 1.13f
            )
        }

        // --- Water Drip Emitters ---
        val dripXs = listOf(
            240f to floorY, 560f to floorY,
            1335f to floorY, 1825f to floorY, 2265f to floorY,
            sx(1260f) to floorY, sx(1510f) to floorY,
            sx(2340f) to floorY, sx(2740f) to floorY, sx(3440f) to floorY,
            sx(4080f) to floorY, sx(4260f) to floorY, sx(4490f) to floorY,
            sx(4680f) to floorY, sx(4790f) to floorY,
            sx(5040f) to floorY, sx(5640f) to floorY, sx(6160f) to floorY
        )
        for ((i, pair) in dripXs.withIndex()) {
            dripEmitters += DripEmitter(
                x = pair.first,
                y = ceilingY + 6f,
                targetY = pair.second,
                interval = 1.9f + (i % 4) * 0.85f,
                timer = (i * 0.57f) % 2.4f
            )
        }

        // --- Pressurized Steam Vents (pipes, turbines, vents) ---
        steamVents += SteamVent(1195f, ceilingY + 135f, 18f, -20f, cycleSec = 5.8f, burstSec = 1.4f, phase = 0.6f)
        steamVents += SteamVent(sx(1265f), ceilingY + 120f, 18f, -24f, cycleSec = 5.4f, burstSec = 1.7f, phase = 0.4f)
        steamVents += SteamVent(sx(1690f), floorY - 120f, -14f, -36f, cycleSec = 4.6f, burstSec = 1.5f, phase = 1.8f)
        steamVents += SteamVent(sx(2110f), floorY - 120f, 16f, -34f, cycleSec = 6.0f, burstSec = 1.9f, phase = 3.1f)
        steamVents += SteamVent(sx(3490f), floorY - 120f, -12f, -38f, cycleSec = 5.0f, burstSec = 1.6f, phase = 0.9f)
        steamVents += SteamVent(sx(4210f), ceilingY + 140f, 22f, -22f, cycleSec = 4.8f, burstSec = 1.8f, phase = 2.2f)
        steamVents += SteamVent(sx(5480f), floorY - 120f, 14f, -36f, cycleSec = 5.2f, burstSec = 1.7f, phase = 1.4f)

        // --- Electrical Spark Showers ---
        sparkEmitters += SparkEmitter(1008f, floorY - 54f, periodSec = 2.9f, phase = 0.2f)      // Jammed bulkhead
        sparkEmitters += SparkEmitter(225f, floorY - 140f, periodSec = 4.7f, phase = 1.5f)      // Shattered pod
        sparkEmitters += SparkEmitter(sx(3024f), floorY - 210f, periodSec = 5.5f, phase = 2.8f) // Electrical breaker
        sparkEmitters += SparkEmitter(sx(5100f), floorY - 135f, periodSec = 4.1f, phase = 0.9f) // Broken pod 2

        // --- Organic Bioluminescent Spores ---
        repeat(14) { i ->
            val hx = 140f + rng.nextFloat() * 220f
            val hy = floorY - 30f - rng.nextFloat() * 220f
            spores += BioSpore(hx, hy, hx, hy, 8f + rng.nextFloat() * 10f, i * 0.7f, 6f + rng.nextFloat() * 6f, 0.36f, 0.85f, 0.78f)
        }
        repeat(28) { i ->
            val hx = sx(4860f) + rng.nextFloat() * 360f
            val hy = floorY - 20f - rng.nextFloat() * 260f
            spores += BioSpore(hx, hy, hx, hy, 7f + rng.nextFloat() * 12f, i * 0.55f, 7f + rng.nextFloat() * 8f, 0.28f, 0.92f, 0.72f)
        }

        // --- Intact Containment Pod Bubbles (pod at x=360..540, y=300..540) ---
        repeat(10) { i ->
            podBubbles += PodBubble(
                baseX = 415f + (i % 5) * 16f + rng.nextFloat() * 6f,
                y = floorY - 40f - rng.nextFloat() * 150f,
                minY = floorY - 205f,
                maxY = floorY - 45f,
                speed = 18f + rng.nextFloat() * 16f,
                phase = i * 0.9f,
                size = 3f + (i % 3) * 1.5f
            )
        }

        // --- Blinking Console & Machinery Status LEDs ---
        consoleLeds += ConsoleLed(1476f, floorY - 82f, 0.18f, 0.88f, 0.94f, 1.5f, 0.2f)
        consoleLeds += ConsoleLed(1494f, floorY - 82f, 0.95f, 0.58f, 0.16f, 2.8f, 0.9f)
        consoleLeds += ConsoleLed(1572f, floorY - 86f, 0.20f, 0.92f, 0.58f, 1.1f, 1.7f)
        consoleLeds += ConsoleLed(sx(1235f), floorY - 78f, 0.18f, 0.88f, 0.52f, 1.8f, 0.0f)
        consoleLeds += ConsoleLed(sx(1248f), floorY - 78f, 0.95f, 0.32f, 0.20f, 3.4f, 1.1f)
        consoleLeds += ConsoleLed(sx(1310f), floorY - 82f, 0.22f, 0.75f, 0.95f, 0.9f, 2.3f)
        consoleLeds += ConsoleLed(sx(1640f), floorY - 108f, 0.95f, 0.65f, 0.18f, 2.1f, 0.7f)
        consoleLeds += ConsoleLed(sx(2060f), floorY - 108f, 0.95f, 0.65f, 0.18f, 2.4f, 1.9f)
        consoleLeds += ConsoleLed(sx(3440f), floorY - 108f, 0.95f, 0.28f, 0.22f, 3.2f, 0.4f)
        consoleLeds += ConsoleLed(sx(5420f), floorY - 108f, 0.95f, 0.62f, 0.18f, 2.0f, 1.3f)

        // --- Low-Lying Drifting Ground Mist ---
        repeat(26) { i ->
            val mx = (i / 26f) * worldWidth
            mistWisps += MistWisp(
                x = mx,
                y = floorY - 14f - (i % 3) * 14f,
                w = 240f + (i % 4) * 70f,
                h = 54f + (i % 3) * 20f,
                vx = if (i % 2 == 0) 9f + (i % 3) * 4f else -8f - (i % 3) * 3f,
                alpha = 0.045f + (i % 3) * 0.012f,
                r = 0.62f, g = 0.70f, b = 0.76f,
                minX = -200f, maxX = worldWidth + 200f
            )
        }
        repeat(10) { i ->
            mistWisps += MistWisp(
                x = sx(4020f) + i * 88f,
                y = floorY - 16f - (i % 2) * 16f,
                w = 220f + (i % 3) * 65f,
                h = 68f,
                vx = 12f + (i % 3) * 5f,
                alpha = 0.075f,
                r = 0.56f, g = 0.72f, b = 0.78f,
                minX = sx(3960f), maxX = sx(4920f)
            )
        }
        repeat(8) { i ->
            mistWisps += MistWisp(
                x = sx(5920f) + i * 65f,
                y = floorY - 35f - (i % 3) * 45f,
                w = 260f,
                h = 110f,
                vx = -16f - (i % 3) * 4f,
                alpha = 0.095f,
                r = 0.72f, g = 0.82f, b = 0.90f,
                minX = sx(5820f), maxX = sx(6480f)
            )
        }

        // --- Multi-Depth Parallax Dust Motes ---
        repeat(130) { i ->
            val depth = when (i % 3) {
                0 -> 0.70f
                1 -> 1.00f
                else -> 1.25f
            }
            dust += DepthDust(
                x = rng.nextFloat() * worldWidth,
                y = ceilingY + 18f + rng.nextFloat() * (floorY - ceilingY - 36f),
                vx = (-6f + rng.nextFloat() * 14f) * depth,
                vy = -2.5f + rng.nextFloat() * 5.0f,
                size = (3.5f + rng.nextFloat() * 4.5f) * depth,
                depth = depth,
                phase = rng.nextFloat() * 6.28f
            )
        }

        // --- Exterior Storm Rain (Area 1051 Perimeter Yard & Forest!) ---
        repeat(160) {
            val rx = exteriorStartX + rng.nextFloat() * max(1000f, worldWidth - exteriorStartX)
            val ry = rng.nextFloat() * (floorY + 30f)
            rainDrops += RainDrop(
                x = rx,
                y = ry,
                speed = 760f + rng.nextFloat() * 340f,
                len = 20f + rng.nextFloat() * 22f,
                alpha = 0.16f + rng.nextFloat() * 0.22f
            )
        }
    }

    fun update(
        dt: Float,
        timeSec: Float,
        camX: Float,
        viewW: Float,
        playerX: Float,
        playerY: Float,
        playerVx: Float,
        soldiers: List<SoldierAI>
    ) {
        val activeMinX = camX - 260f
        val activeMaxX = camX + viewW + 260f

        // 1. Update Hanging Cables (damped pendulum + ambient breeze + entity brush)
        for (c in cables) {
            if (c.anchorX < activeMinX || c.anchorX > activeMaxX) continue
            val draft = sin(timeSec * 0.95f + c.phase) * 0.11f + sin(timeSec * 2.1f + c.phase * 1.7f) * 0.04f
            val restore = -(c.angle - draft) * 7.5f
            c.angVel += restore * dt
            c.angVel *= exp(-dt * 1.85f)

            // Player brushing past cable tip/shaft
            val tipX = c.anchorX + sin(c.angle) * c.length
            val tipY = c.anchorY + cos(c.angle) * c.length
            if (abs(playerX - tipX) < 34f && playerY > c.anchorY && playerY - 68f < tipY + 12f) {
                val impulse = (playerVx * 0.0045f).coerceIn(-2.2f, 2.2f)
                if (abs(impulse) > 0.05f) c.angVel += impulse * dt * 14f
            }
            // Soldiers brushing past cable
            for (s in soldiers) {
                if (abs(s.x - tipX) < 34f && s.y > c.anchorY && s.y - 80f < tipY + 12f) {
                    c.angVel += (s.facing * 0.65f) * dt * 5f
                }
            }
            c.angle = (c.angle + c.angVel * dt).coerceIn(-0.68f, 0.68f)
        }

        // 2. Update Water Drip Emitters & Falling Drops
        for (e in dripEmitters) {
            if (e.x < activeMinX || e.x > activeMaxX) continue
            e.timer -= dt
            if (e.timer <= 0f) {
                e.timer = e.interval * (0.75f + rng.nextFloat() * 0.5f)
                waterDrops += WaterDrop(e.x, e.y, 25f, e.targetY)
            }
        }
        val dropIt = waterDrops.iterator()
        while (dropIt.hasNext()) {
            val d = dropIt.next()
            d.vy += 680f * dt
            d.y += d.vy * dt
            if (d.y >= d.targetY) {
                ripples += SplashRipple(d.x, d.targetY, maxRadius = 18f + rng.nextFloat() * 14f)
                dropIt.remove()
            }
        }
        val ripIt = ripples.iterator()
        while (ripIt.hasNext()) {
            val r = ripIt.next()
            r.age += dt
            if (r.age >= r.maxAge) ripIt.remove()
        }

        // 3. Update Pressurized Steam Vents & Puffs
        for (v in steamVents) {
            if (v.x < activeMinX || v.x > activeMaxX) continue
            val t = ((timeSec + v.phase) % v.cycleSec + v.cycleSec) % v.cycleSec
            if (t < v.burstSec) {
                v.emitAccum += dt
                while (v.emitAccum >= 0.085f) {
                    v.emitAccum -= 0.085f
                    steamPuffs += SteamPuff(
                        x = v.x + (rng.nextFloat() - 0.5f) * 8f,
                        y = v.y + (rng.nextFloat() - 0.5f) * 8f,
                        vx = v.dirX * (0.7f + rng.nextFloat() * 0.6f) + (rng.nextFloat() - 0.5f) * 14f,
                        vy = v.dirY * (0.7f + rng.nextFloat() * 0.6f),
                        size = 18f + rng.nextFloat() * 12f,
                        growRate = 34f + rng.nextFloat() * 20f,
                        maxAge = 1.3f + rng.nextFloat() * 0.8f,
                        alpha = 0.09f + rng.nextFloat() * 0.05f
                    )
                }
            }
        }
        val puffIt = steamPuffs.iterator()
        while (puffIt.hasNext()) {
            val p = puffIt.next()
            p.age += dt
            if (p.age >= p.maxAge) {
                puffIt.remove()
            } else {
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.vx *= exp(-dt * 1.1f)
                p.vy -= 8f * dt // slight thermal lift
                p.size += p.growRate * dt
            }
        }

        // 4. Update Electrical Spark Showers
        for (e in sparkEmitters) {
            if (e.x < activeMinX || e.x > activeMaxX) continue
            e.cooldown -= dt
            if (e.cooldown <= 0f) {
                e.cooldown = e.periodSec * (0.65f + rng.nextFloat() * 0.7f)
                val count = 7 + rng.nextInt(7)
                repeat(count) {
                    val ang = rng.nextFloat() * Math.PI.toFloat() * 2f
                    val spd = 65f + rng.nextFloat() * 175f
                    sparks += SparkParticle(
                        x = e.x,
                        y = e.y,
                        vx = cos(ang) * spd,
                        vy = sin(ang) * spd - 45f,
                        maxAge = 0.35f + rng.nextFloat() * 0.45f
                    )
                }
            }
        }
        val sparkIt = sparks.iterator()
        while (sparkIt.hasNext()) {
            val s = sparkIt.next()
            s.age += dt
            if (s.age >= s.maxAge) {
                sparkIt.remove()
            } else {
                s.vy += 580f * dt
                s.x += s.vx * dt
                s.y += s.vy * dt
                if (s.y >= floorY - 2f) {
                    s.y = floorY - 2f
                    s.vy = -abs(s.vy) * 0.42f
                    s.vx *= 0.72f
                }
            }
        }

        // 5. Update Organic Spores
        for (s in spores) {
            if (s.homeX < activeMinX || s.homeX > activeMaxX) continue
            s.x = s.homeX + sin(timeSec * 0.65f + s.phase) * 24f
            s.y -= s.speed * dt
            if (s.y < ceilingY + 25f) {
                s.y = floorY - 12f
            }
        }

        // 6. Update Intact Pod Bubbles
        for (b in podBubbles) {
            b.y -= b.speed * dt
            if (b.y < b.minY) b.y = b.maxY
        }

        // 7. Update Drifting Ground Mist
        for (m in mistWisps) {
            m.x += m.vx * dt
            if (m.vx > 0f && m.x > m.maxX) m.x = m.minX
            if (m.vx < 0f && m.x < m.minX) m.x = m.maxX
        }

        // 8. Update Multi-Depth Dust Motes
        for (m in dust) {
            m.x = (m.x + m.vx * dt + worldWidth) % worldWidth
            m.y += (m.vy + sin(timeSec * 0.9f + m.phase) * 3.5f) * dt
            if (m.y < ceilingY + 12f) m.y = floorY - 16f
            if (m.y > floorY - 12f) m.y = ceilingY + 16f
        }

        // 9. Update Exterior Storm Rain & Distant Lightning Flashes
        if (camX + viewW > exteriorStartX - 100f) {
            lightningTimer -= dt
            if (lightningTimer <= 0f) {
                lightningTimer = 7.0f + rng.nextFloat() * 8.5f
                lightningLevel = 0.92f
            }
            for (rd in rainDrops) {
                if (rd.x < activeMinX || rd.x > activeMaxX) continue
                rd.x -= 185f * dt // wind-driven storm angle
                rd.y += rd.speed * dt
                if (rd.y >= floorY) {
                    if (rng.nextFloat() < 0.08f && ripples.size < 45) {
                        ripples += SplashRipple(rd.x, floorY - 1f, maxAge = 0.36f, maxRadius = 11f + rng.nextFloat() * 7f)
                    }
                    rd.y = -30f - rng.nextFloat() * 120f
                    rd.x = (camX - 100f) + rng.nextFloat() * (viewW + 380f)
                    if (rd.x < exteriorStartX) rd.x += (exteriorStartX - rd.x) + rng.nextFloat() * 300f
                }
            }
        }
        lightningLevel = max(0f, lightningLevel - dt * 2.8f)
    }

    /** Spawns a burst of incandescent sparks (used when K9 hounds slam a blast door or gate!). */
    fun emitImpactSparks(x: Float, y: Float, count: Int = 14) {
        repeat(count) {
            val ang = rng.nextFloat() * Math.PI.toFloat() * 2f
            val spd = 90f + rng.nextFloat() * 210f
            sparks += SparkParticle(x, y, cos(ang) * spd, sin(ang) * spd - 65f, maxAge = 0.30f + rng.nextFloat() * 0.42f)
        }
    }

    /**
     * Renders opaque/lit environmental details into the G-Buffer pass
     * (hanging cables, falling water drops, floor ripples, pod bubbles, console LEDs).
     */
    fun renderGBufferDetails(renderer: Renderer2D, camX: Float, viewW: Float, timeSec: Float) {
        val minX = camX - 90f
        val maxX = camX + viewW + 90f

        // 1. Hanging Swaying Cables (silky-smooth rotated line segments — zero stair-stepping!)
        for (c in cables) {
            if (c.anchorX < minX || c.anchorX > maxX) continue
            val segs = 9
            val segLen = c.length / segs
            var px = c.anchorX
            var py = c.anchorY
            for (i in 1..segs) {
                val frac = i / segs.toFloat()
                val segAng = c.angle * (0.75f + 0.35f * frac)
                val nx = px + sin(segAng) * segLen
                val ny = py + cos(segAng) * segLen
                renderer.drawLineSegment(px, py, nx, ny, c.thickness, 0.14f, 0.16f, 0.18f)
                px = nx; py = ny
            }
            renderer.drawSolidRect(px - 2.5f, py - 2f, 5f, 6f, 0.24f, 0.27f, 0.30f)
        }

        // 2. Falling Water Droplets (elongated wet streaks)
        for (d in waterDrops) {
            if (d.x < minX || d.x > maxX) continue
            val stretch = (4f + d.vy * 0.018f).coerceAtMost(14f)
            renderer.drawSolidRect(d.x - 1f, d.y - stretch, 2.2f, stretch, 0.45f, 0.56f, 0.62f, 0.9f, 0.06f, 0.09f, 0.11f)
        }

        // 3. Expanding Splash Ripples on floor & water surface
        for (r in ripples) {
            if (r.x < minX || r.x > maxX) continue
            val p = r.age / r.maxAge
            val rad = 3f + p * r.maxRadius
            val fade = (1f - p)
            renderer.drawSolidRect(r.x - rad, r.y - 1.5f, rad * 2f, 2.2f, 0.36f, 0.46f, 0.52f, fade, 0.08f * fade, 0.12f * fade, 0.15f * fade)
        }

        // 4. Blinking Lab Console & Machinery Status LEDs (tiny crisp diode core)
        for (led in consoleLeds) {
            if (led.x < minX || led.x > maxX) continue
            val pulse = 0.25f + 0.75f * (0.5f + 0.5f * sin(timeSec * led.rate + led.phase))
            renderer.drawSolidRect(led.x, led.y, 3.5f, 3.5f, led.r, led.g, led.b, 1f, led.r * pulse * 0.9f, led.g * pulse * 0.9f, led.b * pulse * 0.9f)
        }

        // 5. Wind-Driven Exterior Rain Streaks (silky-smooth slanted drops!)
        if (camX + viewW > exteriorStartX - 60f) {
            for (rd in rainDrops) {
                if (rd.x < minX || rd.x > maxX || rd.x < exteriorStartX) continue
                val x2 = rd.x - rd.len * 0.22f
                val y2 = rd.y + rd.len
                renderer.drawLineSegment(
                    rd.x, rd.y, x2, y2, 1.35f,
                    0.70f, 0.84f, 0.94f, rd.alpha * 0.92f,
                    0.20f * rd.alpha, 0.28f * rd.alpha, 0.36f * rd.alpha
                )
            }
        }
    }

    /**
     * Renders soft additive atmospheric effects into the Volumetric FBO
     * (drifting ground mist, billowing steam, glowing bio-spores, incandescent sparks, multi-depth dust).
     */
    fun renderVolumetricAtmosphere(renderer: Renderer2D, camX: Float, viewW: Float, timeSec: Float) {
        val minX = camX - 240f
        val maxX = camX + viewW + 240f

        renderer.beginVolumetricParticles()

        // 1. Low-Lying Drifting Ground Mist
        for (m in mistWisps) {
            if (m.x + m.w < minX || m.x - m.w > maxX) continue
            val breathe = 0.85f + 0.15f * sin(timeSec * 0.55f + m.x * 0.005f)
            renderer.drawSoftGlow(m.x, m.y, m.w, m.h, m.r, m.g, m.b, m.alpha * breathe)
        }

        // 2. Pressurized Steam Puffs
        for (p in steamPuffs) {
            if (p.x < minX || p.x > maxX) continue
            val life = p.age / p.maxAge
            val env = sin(life * Math.PI.toFloat()).coerceAtLeast(0f)
            renderer.drawSoftGlow(p.x, p.y, p.size, p.size * 0.85f, 0.72f, 0.78f, 0.82f, p.alpha * env)
        }

        // 3. Organic Bioluminescent Spores
        for (s in spores) {
            if (s.x < minX || s.x > maxX) continue
            val pulse = 0.45f + 0.55f * (0.5f + 0.5f * sin(timeSec * 2.2f + s.phase))
            // Soft outer halo + crisp bright core
            renderer.drawSoftGlow(s.x, s.y, s.size * 2.6f, s.size * 2.6f, s.r, s.g, s.b, 0.14f * pulse)
            renderer.drawSoftGlow(s.x, s.y, s.size * 0.75f, s.size * 0.75f, 0.85f, 1.0f, 0.92f, 0.48f * pulse)
        }

        // 4. Incandescent Electrical Sparks
        for (s in sparks) {
            if (s.x < minX || s.x > maxX) continue
            val fade = (1f - s.age / s.maxAge).coerceIn(0f, 1f)
            renderer.drawSoftGlow(s.x, s.y, 18f * fade, 18f * fade, 1.0f, 0.62f, 0.22f, 0.35f * fade)
            renderer.drawSoftGlow(s.x, s.y, 6f * fade, 6f * fade, 1.0f, 0.95f, 0.80f, 0.85f * fade)
        }

        // 5. Intact Containment Pod Stasis Glow + Smooth Round Rising Bubbles
        if (360f <= maxX && 540f >= minX) {
            val podPulse = 0.85f + 0.15f * sin(timeSec * 1.4f)
            renderer.drawSoftGlow(450f, floorY - 125f, 130f, 195f, 0.16f, 0.62f, 0.58f, 0.18f * podPulse)
            for (b in podBubbles) {
                val bx = b.baseX + sin(timeSec * 2.2f + b.phase) * 4.5f
                val r = b.size * 2.2f
                renderer.drawSoftGlow(bx, b.y, r * 2.2f, r * 2.2f, 0.24f, 0.82f, 0.76f, 0.22f)
                renderer.drawSoftGlow(bx, b.y, r * 0.9f, r * 0.9f, 0.78f, 1.0f, 0.96f, 0.65f)
            }
        }

        // 6. Soft Glow Halos around Console & Machinery LEDs
        for (led in consoleLeds) {
            if (led.x < minX || led.x > maxX) continue
            val pulse = 0.25f + 0.75f * (0.5f + 0.5f * sin(timeSec * led.rate + led.phase))
            renderer.drawSoftGlow(led.x + 1.75f, led.y + 1.75f, 22f, 22f, led.r, led.g, led.b, 0.28f * pulse)
        }

        // 7. Multi-Depth Parallax Dust Motes
        for (m in dust) {
            val drawX = m.x - camX * (m.depth - 1f) * 0.35f
            if (drawX < camX - 20f || drawX > camX + viewW + 20f) continue
            val twinkle = 0.55f + 0.45f * sin(timeSec * 1.6f + m.phase)
            val alpha = (0.14f * m.depth) * twinkle
            renderer.drawSoftGlow(drawX, m.y, m.size * 2.0f, m.size * 2.0f, 0.74f, 0.80f, 0.85f, alpha)
        }

        renderer.endVolumetricParticles()
    }
}

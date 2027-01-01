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

    // 9. Camera-Anchored Multi-Layer Floating Particle Overlay (dust motes, spores, near bokeh!)
    private data class OverlayParticle(
        val baseX: Float,     // 0..1 normalized wrap anchor
        val baseY: Float,     // 0..1 normalized height anchor
        val driftX: Float,    // px/sec horizontal drift
        val driftY: Float,    // px/sec vertical drift
        val size: Float,      // base radius/size in world px
        val parallax: Float,  // 0.25 far .. 1.45 near foreground bokeh
        val layer: Int,       // 0=far, 1=mid crisp dust, 2=near soft bokeh
        val phase: Float,
        val baseAlpha: Float
    )
    private val overlayParticles = mutableListOf<OverlayParticle>()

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

    // 11. Spinning Recessed Exhaust Wall Fans (living industrial backdrop, slow down on blackout!)
    private data class WallFan(
        val x: Float,
        val y: Float,
        val radius: Float,
        val speed: Float,
        val phase: Float,
        val r: Float, val g: Float, val b: Float,
        var angle: Float = 0f,
        var speedMult: Float = 1f
    )
    private val wallFans = mutableListOf<WallFan>()

    // 17. Diagonal Volumetric God-Ray Light Shafts (windows, vents, broken ceilings & storm sky!)
    private data class LightShaft(
        val x: Float,
        val y: Float,
        val w: Float,
        val len: Float,
        val tiltRad: Float,
        val r: Float, val g: Float, val b: Float,
        val alpha: Float,
        val phase: Float,
        val reactiveToBlackout: Boolean = true
    )
    private val lightShafts = mutableListOf<LightShaft>()

    // 18. Periodic Jagged Electrical Arc Bolts (damaged wires, bulkheads, breakers)
    private data class ArcAnchor(
        val x1: Float, val y1: Float,
        val x2: Float, val y2: Float,
        val periodSec: Float,
        val phase: Float,
        var timer: Float = 0f,
        var burstLeft: Float = 0f
    )
    private val arcAnchors = mutableListOf<ArcAnchor>()

    // 19. Layered Atmospheric Background Haze Bands (INSIDE-style depth separation)
    private data class HazeBand(
        var x: Float,
        val y: Float,
        val w: Float,
        val h: Float,
        val vx: Float,
        val alpha: Float,
        val r: Float, val g: Float, val b: Float
    )
    private val hazeBands = mutableListOf<HazeBand>()

    // 12. Wet Reflective Floor Puddles (reflect active lights & rain/drip ripples!)
    private data class FloorPuddle(
        val x: Float,
        val w: Float
    )
    private val puddles = mutableListOf<FloorPuddle>()

    // 13. Wind-Swaying Exterior Grass & Ferns (Rooms 7 & 8)
    private data class GrassTuft(
        val x: Float,
        val height: Float,
        val blades: Int,
        val phase: Float
    )
    private val grassTufts = mutableListOf<GrassTuft>()

    // 14. Perimeter Forest Fireflies (Room 8 — warm-emerald escape contrast!)
    private data class Firefly(
        val homeX: Float,
        val homeY: Float,
        val ampX: Float,
        val ampY: Float,
        val speed: Float,
        val phase: Float,
        val r: Float, val g: Float, val b: Float
    )
    private val fireflies = mutableListOf<Firefly>()

    // 15. Footstep / Landing Dust & Water Splash Puffs
    private data class DustPuff(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var size: Float,
        val growRate: Float,
        var age: Float = 0f,
        val maxAge: Float = 0.52f,
        val alpha: Float = 0.16f,
        val r: Float = 0.68f,
        val g: Float = 0.74f,
        val b: Float = 0.78f
    )
    private val dustPuffs = mutableListOf<DustPuff>()

    // 16. Distant Rotating Facility Beacons (ambient depth, non-detecting)
    private data class FacilityBeacon(
        val x: Float,
        val y: Float,
        val speed: Float,
        val phase: Float,
        val r: Float, val g: Float, val b: Float,
        val beamLen: Float
    )
    private val beacons = mutableListOf<FacilityBeacon>()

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

        // --- Camera-Anchored Multi-Layer Floating Particle Overlay (190 lush motes always on screen!) ---
        repeat(70) {
            overlayParticles += OverlayParticle(
                baseX = rng.nextFloat(),
                baseY = rng.nextFloat(),
                driftX = -4f + rng.nextFloat() * 14f,
                driftY = -4.5f + rng.nextFloat() * 6f,
                size = 3.0f + rng.nextFloat() * 2.5f,
                parallax = 0.25f + rng.nextFloat() * 0.14f,
                layer = 0,
                phase = rng.nextFloat() * 6.283f,
                baseAlpha = 0.16f + rng.nextFloat() * 0.10f
            )
        }
        repeat(90) {
            overlayParticles += OverlayParticle(
                baseX = rng.nextFloat(),
                baseY = rng.nextFloat(),
                driftX = -8f + rng.nextFloat() * 22f,
                driftY = -7.5f + rng.nextFloat() * 9.5f,
                size = 4.0f + rng.nextFloat() * 3.8f,
                parallax = 0.58f + rng.nextFloat() * 0.34f,
                layer = 1,
                phase = rng.nextFloat() * 6.283f,
                baseAlpha = 0.25f + rng.nextFloat() * 0.15f
            )
        }
        repeat(30) {
            overlayParticles += OverlayParticle(
                baseX = rng.nextFloat(),
                baseY = rng.nextFloat(),
                driftX = -12f + rng.nextFloat() * 28f,
                driftY = -5f + rng.nextFloat() * 10f,
                size = 14f + rng.nextFloat() * 15f,
                parallax = 1.24f + rng.nextFloat() * 0.28f,
                layer = 2,
                phase = rng.nextFloat() * 6.283f,
                baseAlpha = 0.048f + rng.nextFloat() * 0.042f
            )
        }

        // --- Spinning Exhaust Wall Fans across indoor sectors ---
        wallFans += WallFan(320f, 250f, 44f, 0.85f, 0.0f, 0.28f, 0.56f, 0.64f)
        wallFans += WallFan(880f, 240f, 38f, 1.35f, 1.2f, 0.58f, 0.34f, 0.22f)
        wallFans += WallFan(1235f, 290f, 34f, 0.95f, 0.4f, 0.24f, 0.54f, 0.62f)
        wallFans += WallFan(sx(1445f), 255f, 46f, 1.10f, 2.1f, 0.30f, 0.58f, 0.66f)
        wallFans += WallFan(sx(2620f), 235f, 44f, 1.40f, 1.7f, 0.30f, 0.56f, 0.66f)
        wallFans += WallFan(sx(2225f), 240f, 42f, 0.72f, 0.8f, 0.56f, 0.44f, 0.24f)
        wallFans += WallFan(sx(3580f), 250f, 48f, 0.92f, 2.8f, 0.60f, 0.30f, 0.20f)
        wallFans += WallFan(sx(4030f), 255f, 42f, 1.25f, 0.5f, 0.24f, 0.60f, 0.64f)
        wallFans += WallFan(sx(4630f), 235f, 46f, 0.78f, 1.9f, 0.24f, 0.64f, 0.58f)
        wallFans += WallFan(sx(5640f), 240f, 42f, 1.50f, 0.9f, 0.62f, 0.30f, 0.18f)

        // --- Wet Reflective Floor Puddles (under drips, Conduit 05, and exterior yard/forest!) ---
        val puddleXs = listOf(
            240f to 110f, 560f to 96f, 1335f to 120f, 1825f to 145f, 2265f to 130f,
            sx(1260f) to 125f, sx(1510f) to 150f, sx(2340f) to 115f, sx(2740f) to 140f,
            sx(3440f) to 155f, sx(4080f) to 180f, sx(4260f) to 190f, sx(4490f) to 210f,
            sx(4680f) to 165f, sx(5040f) to 145f, sx(5640f) to 165f, sx(6160f) to 150f
        )
        for ((px, pw) in puddleXs) puddles += FloorPuddle(px, pw)
        var ex = exteriorStartX + 140f
        var pIdx = 0
        while (ex < worldWidth - 180f) {
            puddles += FloorPuddle(ex, 150f + (pIdx % 4) * 55f)
            ex += 340f + (pIdx % 3) * 110f
            pIdx++
        }

        // --- Wind-Swaying Exterior Grass & Ferns ---
        var gx = exteriorStartX + 35f
        while (gx < worldWidth - 40f) {
            grassTufts += GrassTuft(
                x = gx,
                height = 14f + rng.nextFloat() * 19f,
                blades = 3 + rng.nextInt(4),
                phase = rng.nextFloat() * 6.283f
            )
            gx += 46f + rng.nextFloat() * 72f
        }

        // --- Deep Forest Fireflies (Room 8 escape atmosphere!) ---
        repeat(36) { i ->
            val fx = sx(9720f) + rng.nextFloat() * 2350f
            val fy = floorY - 55f - rng.nextFloat() * 310f
            val warm = (i % 3 == 0)
            fireflies += Firefly(
                homeX = fx, homeY = fy,
                ampX = 24f + rng.nextFloat() * 42f,
                ampY = 14f + rng.nextFloat() * 28f,
                speed = 0.55f + rng.nextFloat() * 0.65f,
                phase = rng.nextFloat() * 6.283f,
                r = if (warm) 0.96f else 0.36f,
                g = if (warm) 0.86f else 0.96f,
                b = if (warm) 0.38f else 0.72f
            )
        }

        // --- Distant Rotating Warning Beacons (watchtowers & sector airlocks) ---
        beacons += FacilityBeacon(760f, ceilingY + 24f, 1.35f, 0.2f, 0.98f, 0.34f, 0.18f, 240f)
        beacons += FacilityBeacon(sx(3190f), ceilingY + 26f, -1.10f, 1.4f, 1.0f, 0.52f, 0.20f, 260f)
        beacons += FacilityBeacon(sx(5760f), ceilingY + 24f, 1.50f, 2.2f, 1.0f, 0.28f, 0.16f, 260f)
        beacons += FacilityBeacon(sx(7448f), floorY - 392f, 0.95f, 0.5f, 1.0f, 0.78f, 0.44f, 420f)
        beacons += FacilityBeacon(sx(9388f), floorY - 392f, -0.82f, 1.9f, 1.0f, 0.34f, 0.22f, 440f)

        // --- Diagonal Volumetric God-Ray Light Shafts (windows, vents, cracks & moonlit sky breaks!) ---
        lightShafts += LightShaft(280f, ceilingY + 6f, 88f, 460f, 0.32f, 0.58f, 0.86f, 0.96f, 0.13f, 0.3f, reactiveToBlackout = false)
        lightShafts += LightShaft(580f, ceilingY + 22f, 130f, 440f, 0.26f, 0.48f, 0.82f, 0.90f, 0.10f, 1.1f)
        lightShafts += LightShaft(1475f, ceilingY + 24f, 128f, 440f, 0.28f, 0.46f, 0.84f, 0.94f, 0.11f, 0.7f)
        lightShafts += LightShaft(1845f, ceilingY + 24f, 132f, 440f, 0.28f, 0.72f, 0.88f, 0.98f, 0.13f, 1.6f)
        lightShafts += LightShaft(2215f, ceilingY + 24f, 128f, 440f, 0.26f, 0.78f, 0.90f, 1.0f, 0.13f, 2.3f)
        lightShafts += LightShaft(sx(1445f), ceilingY + 8f, 96f, 450f, 0.30f, 0.56f, 0.84f, 0.94f, 0.11f, 0.9f)
        lightShafts += LightShaft(sx(2060f), ceilingY + 8f, 92f, 440f, -0.22f, 0.92f, 0.72f, 0.46f, 0.085f, 1.9f)
        lightShafts += LightShaft(sx(2880f), ceilingY + 22f, 145f, 450f, 0.28f, 0.64f, 0.86f, 0.98f, 0.12f, 0.5f)
        lightShafts += LightShaft(sx(3360f), ceilingY + 8f, 108f, 450f, -0.24f, 0.66f, 0.86f, 0.98f, 0.11f, 2.7f)
        lightShafts += LightShaft(sx(4380f), ceilingY + 8f, 135f, 460f, 0.26f, 0.48f, 0.86f, 0.92f, 0.12f, 1.3f)
        lightShafts += LightShaft(sx(4990f), ceilingY + 12f, 106f, 440f, -0.20f, 0.28f, 0.92f, 0.74f, 0.10f, 2.9f, reactiveToBlackout = false)
        lightShafts += LightShaft(sx(5760f), ceilingY + 8f, 118f, 460f, 0.28f, 0.82f, 0.62f, 0.44f, 0.095f, 0.4f)
        // Exterior moonlit storm shafts through cloud breaks
        for (ox in listOf(6680f, 7560f, 8480f, 9380f, 10240f, 11260f)) {
            lightShafts += LightShaft(sx(ox), -10f, 190f, 640f, 0.34f, 0.58f, 0.78f, 1.0f, 0.095f, ox * 0.001f, reactiveToBlackout = false)
        }

        // --- Damaged Wiring / Panel Jagged Electrical Arc Anchors ---
        arcAnchors += ArcAnchor(1002f, floorY - 72f, 1032f, floorY - 38f, periodSec = 2.6f, phase = 0.2f)
        arcAnchors += ArcAnchor(195f, floorY - 165f, 248f, floorY - 122f, periodSec = 4.2f, phase = 1.1f)
        arcAnchors += ArcAnchor(sx(2996f), floorY - 232f, sx(3052f), floorY - 188f, periodSec = 3.8f, phase = 0.7f)
        arcAnchors += ArcAnchor(sx(1816f), floorY - 142f, sx(1856f), floorY - 104f, periodSec = 4.6f, phase = 2.0f)
        arcAnchors += ArcAnchor(sx(4396f), floorY - 280f, sx(4444f), floorY - 244f, periodSec = 4.4f, phase = 1.6f)
        arcAnchors += ArcAnchor(sx(5082f), floorY - 155f, sx(5132f), floorY - 118f, periodSec = 3.9f, phase = 2.5f)
        arcAnchors += ArcAnchor(sx(6204f), floorY - 146f, sx(6242f), floorY - 108f, periodSec = 4.8f, phase = 0.9f)

        // --- Layered Mid-Room Environmental Fog / Haze Sheets ---
        repeat(24) { i ->
            val hx = (i / 24f) * worldWidth
            val isExt = hx >= exteriorStartX
            hazeBands += HazeBand(
                x = hx,
                y = if (isExt) floorY - 120f - (i % 3) * 85f else ceilingY + 185f + (i % 3) * 95f,
                w = 460f + (i % 3) * 140f,
                h = 120f + (i % 2) * 55f,
                vx = if (i % 2 == 0) 6.5f + (i % 3) * 2.5f else -5.5f - (i % 3) * 2f,
                alpha = if (isExt) 0.055f else 0.036f,
                r = if (isExt) 0.50f else 0.42f,
                g = if (isExt) 0.66f else 0.62f,
                b = if (isExt) 0.80f else 0.72f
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
        soldiers: List<SoldierAI>,
        blackoutZones: List<ClosedFloatingPointRange<Float>> = emptyList()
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

        // 8. Update Footstep / Landing Dust & Water Splash Puffs
        val dpIt = dustPuffs.iterator()
        while (dpIt.hasNext()) {
            val dp = dpIt.next()
            dp.age += dt
            if (dp.age >= dp.maxAge) {
                dpIt.remove()
            } else {
                dp.x += dp.vx * dt
                dp.y += dp.vy * dt
                dp.vx *= exp(-dt * 2.8f)
                dp.vy -= 14f * dt
                dp.size += dp.growRate * dt
            }
        }

        // 8b. Update Reactive Wall Fans (physically spin down when their sector loses power!)
        for (f in wallFans) {
            val unpowered = blackoutZones.any { f.x in it }
            val targetMult = if (unpowered) 0f else 1f
            f.speedMult += (targetMult - f.speedMult) * min(1f, dt * (if (unpowered) 1.35f else 1.8f))
            f.angle += f.speed * f.speedMult * dt
        }

        // 8c. Update Damaged Panel Jagged Arc Anchors (more active during blackouts!)
        for (aa in arcAnchors) {
            if (aa.x1 < activeMinX || aa.x1 > activeMaxX) continue
            val boost = if (blackoutZones.any { aa.x1 in it }) 2.2f else 1f
            if (aa.burstLeft > 0f) {
                aa.burstLeft = max(0f, aa.burstLeft - dt)
            } else {
                aa.timer -= dt * boost
                if (aa.timer <= 0f) {
                    aa.timer = aa.periodSec * (0.60f + rng.nextFloat() * 0.80f)
                    aa.burstLeft = 0.14f + rng.nextFloat() * 0.14f
                }
            }
        }

        // 8d. Drift Layered Environmental Haze Bands
        for (hb in hazeBands) {
            hb.x += hb.vx * dt
            if (hb.vx > 0f && hb.x - hb.w > worldWidth + 200f) hb.x = -hb.w
            if (hb.vx < 0f && hb.x + hb.w < -200f) hb.x = worldWidth + hb.w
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

    /** Spawns subtle tiny static crackle sparks on electrified robot prongs. */
    fun emitMicroArc(x: Float, y: Float) {
        repeat(3) {
            val ang = rng.nextFloat() * Math.PI.toFloat() * 2f
            val spd = 40f + rng.nextFloat() * 85f
            sparks += SparkParticle(x, y, cos(ang) * spd, sin(ang) * spd - 20f, maxAge = 0.16f + rng.nextFloat() * 0.16f)
        }
    }

    /** Spawns subtle soft dust puffs or wet rain spray at feet during steps and landings. */
    fun emitFootDust(x: Float, y: Float, dirX: Float = 0f, count: Int = 3, heavy: Boolean = false) {
        if (dustPuffs.size > 90) return
        val wet = x >= exteriorStartX || puddles.any { abs(x - it.x) < it.w * 0.55f }
        val r = if (wet) 0.68f else 0.64f
        val g = if (wet) 0.80f else 0.72f
        val b = if (wet) 0.90f else 0.76f
        repeat(count) {
            val spread = (rng.nextFloat() - 0.5f) * (if (heavy) 115f else 52f)
            dustPuffs += DustPuff(
                x = x + (rng.nextFloat() - 0.5f) * (if (heavy) 28f else 12f),
                y = y - 3f - rng.nextFloat() * 5f,
                vx = spread - dirX * 26f,
                vy = -(if (heavy) 26f + rng.nextFloat() * 34f else 10f + rng.nextFloat() * 18f),
                size = if (heavy) 16f + rng.nextFloat() * 12f else 9f + rng.nextFloat() * 7f,
                growRate = if (heavy) 32f else 18f,
                maxAge = if (heavy) 0.62f else 0.38f,
                alpha = if (heavy) 0.22f else 0.13f,
                r = r, g = g, b = b
            )
        }
    }

    /** Draws a crisp multi-segment jagged electric arc bolt with soft additive glow! */
    fun drawJaggedArc(
        renderer: Renderer2D,
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        timeSec: Float,
        segments: Int = 6,
        amplitude: Float = 11f,
        thickness: Float = 1.6f,
        r: Float = 0.42f, g: Float = 0.92f, b: Float = 1.0f,
        seed: Float = 0f,
        alpha: Float = 0.92f
    ) {
        val dx = x2 - x1
        val dy = y2 - y1
        val len = hypot(dx, dy)
        if (len < 2f) return
        val nx = -dy / len
        val ny = dx / len
        var px = x1
        var py = y1
        val tick = floor(timeSec * 28f)
        for (i in 1..segments) {
            val t = i.toFloat() / segments
            val jitter = if (i == segments) 0f else {
                val h = sin(tick * 12.9898f + i * 78.233f + seed * 31.7f) * 43758.5453f
                ((h - floor(h)) * 2f - 1f) * amplitude * sin(t * Math.PI.toFloat())
            }
            val cx = x1 + dx * t + nx * jitter
            val cy = y1 + dy * t + ny * jitter
            // Soft tinted outer halo + bright white-cyan core filament
            renderer.drawLineSegment(px, py, cx, cy, thickness * 2.8f, r, g, b, alpha * 0.28f, r * 1.1f * alpha, g * 1.1f * alpha, b * 1.1f * alpha)
            renderer.drawLineSegment(px, py, cx, cy, thickness, 0.90f, 0.98f, 1.0f, alpha, r * 2.1f * alpha, g * 2.1f * alpha, b * 2.1f * alpha)
            px = cx; py = cy
        }
    }

    /**
     * Renders living architectural wall details behind props & characters
     * (spinning exhaust wall fans behind steel grilles with soft backlight leak — slow down on blackout!).
     */
    fun renderBackWallDetails(
        renderer: Renderer2D,
        camX: Float,
        viewW: Float,
        timeSec: Float,
        blackoutZones: List<ClosedFloatingPointRange<Float>> = emptyList()
    ) {
        val minX = camX - 100f
        val maxX = camX + viewW + 100f
        for (f in wallFans) {
            if (f.x + f.radius < minX || f.x - f.radius > maxX) continue
            val r = f.radius
            val pwr = f.speedMult.coerceIn(0f, 1f)
            // Recessed steel frame & dark housing cavity
            renderer.drawSolidRect(f.x - r - 6f, f.y - r - 6f, (r + 6f) * 2f, (r + 6f) * 2f, 0.13f, 0.16f, 0.19f)
            renderer.drawSolidRect(f.x - r - 2f, f.y - r - 2f, (r + 2f) * 2f, (r + 2f) * 2f, 0.04f, 0.05f, 0.06f)
            // Backlit air duct glow dims / shifts faintly crimson when sector power shuts down!
            val pulse = 0.78f + 0.22f * sin(timeSec * 1.4f + f.phase)
            val gr = if (pwr < 0.35f) 0.56f else f.r
            val gg = if (pwr < 0.35f) 0.14f else f.g
            val gb = if (pwr < 0.35f) 0.10f else f.b
            val gMul = (0.14f + 0.24f * pwr) * pulse
            renderer.drawSolidRect(f.x - r * 0.78f, f.y - r * 0.78f, r * 1.56f, r * 1.56f, gr * 0.35f, gg * 0.35f, gb * 0.35f, 0.65f, gr * gMul, gg * gMul, gb * gMul)
            // Rotating paddles (4 broad industrial blades driven by live speedMult)
            for (b in 0 until 4) {
                val a = f.angle + b * (Math.PI.toFloat() * 0.5f)
                val bx = f.x + cos(a) * (r * 0.44f)
                val by = f.y + sin(a) * (r * 0.44f)
                renderer.drawLineSegment(f.x, f.y, bx + cos(a) * (r * 0.40f), by + sin(a) * (r * 0.40f), r * 0.26f, 0.16f, 0.19f, 0.22f)
            }
            // Center hub cap + protective horizontal grille louvers
            renderer.drawSolidRect(f.x - 6f, f.y - 6f, 12f, 12f, 0.24f, 0.28f, 0.32f)
            var gy = f.y - r + 10f
            while (gy < f.y + r - 6f) {
                renderer.drawSolidRect(f.x - r - 2f, gy, (r + 2f) * 2f, 2.6f, 0.18f, 0.21f, 0.25f)
                renderer.drawSolidRect(f.x - r - 2f, gy, (r + 2f) * 2f, 0.9f, 0.36f, 0.42f, 0.46f, 0.65f)
                gy += 14f
            }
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

        // 4b. Ambient Damaged-Wire Jagged Electrical Arcs
        for (aa in arcAnchors) {
            if (aa.burstLeft <= 0f || aa.x1 < minX || aa.x1 > maxX) continue
            drawJaggedArc(renderer, aa.x1, aa.y1, aa.x2, aa.y2, timeSec, segments = 5, amplitude = 10f, thickness = 1.4f, seed = aa.phase, alpha = 0.90f)
        }

        // 5. Wind-Driven Exterior Rain Streaks + Swaying Storm Grass Blades!
        if (camX + viewW > exteriorStartX - 60f) {
            for (g in grassTufts) {
                if (g.x < minX || g.x > maxX) continue
                val gust = sin(timeSec * 2.8f + g.phase) * 5.5f + sin(timeSec * 6.4f + g.x * 0.03f) * 2.5f - 4.5f
                for (b in 0 until g.blades) {
                    val ox = (b - g.blades * 0.5f) * 4.2f
                    val bh = g.height * (0.65f + (b % 3) * 0.20f)
                    val sway = gust * (0.75f + (b % 2) * 0.45f)
                    renderer.drawLineSegment(
                        g.x + ox, floorY + 1f,
                        g.x + ox + sway, floorY - bh,
                        2.0f, 0.12f, 0.16f, 0.15f, 0.92f
                    )
                }
            }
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
     * (wet floor light reflections, ground bounce pools, mist, steam, spores, sparks,
     * rotating distant beacons, fireflies, dust puffs, and camera-locked floating dust overlay!).
     */
    fun renderVolumetricAtmosphere(
        renderer: Renderer2D,
        camX: Float,
        viewW: Float,
        timeSec: Float,
        lights: List<LightSource> = emptyList(),
        camY: Float = 60f,
        viewH: Float = 580f,
        blackoutZones: List<ClosedFloatingPointRange<Float>> = emptyList()
    ) {
        val minX = camX - 240f
        val maxX = camX + viewW + 240f

        renderer.beginVolumetricParticles()

        // 0a. Diagonal Volumetric God-Ray Light Shafts (windows, vents, cracks & moonlit sky breaks!)
        for (sh in lightShafts) {
            if (sh.x + sh.w + 140f < minX || sh.x - sh.w - 140f > maxX) continue
            val unpowered = sh.reactiveToBlackout && blackoutZones.any { sh.x in it }
            val breathe = 0.84f + 0.16f * sin(timeSec * 0.65f + sh.phase)
            val sr = if (unpowered) 0.96f else sh.r
            val sg = if (unpowered) 0.24f else sh.g
            val sb = if (unpowered) 0.14f else sh.b
            val sAlpha = if (unpowered) sh.alpha * 0.52f * (0.55f + 0.45f * sin(timeSec * 3.1f + sh.phase)) else sh.alpha * breathe
            // Multi-slice overlapping soft ellipses form a seamless diagonal volumetric light shaft!
            val slices = 7
            for (k in 0 until slices) {
                val f = k.toFloat() / (slices - 1)
                val cx = sh.x + sin(sh.tiltRad) * sh.len * f
                val cy = sh.y + cos(sh.tiltRad) * sh.len * f
                val sw = sh.w * (0.68f + f * 1.12f)
                val sl = (sh.len / slices) * 2.5f
                val env = (1f - f * 0.65f) * (0.55f + 0.45f * sin(f * Math.PI.toFloat()).coerceAtLeast(0f))
                renderer.drawSoftGlow(cx, cy, sw, sl, sr, sg, sb, sAlpha * env)
            }
        }

        // 0a2. Layered Environmental Haze Bands
        for (hb in hazeBands) {
            if (hb.x + hb.w < minX || hb.x - hb.w > maxX) continue
            val breathe = 0.86f + 0.14f * sin(timeSec * 0.38f + hb.x * 0.004f)
            renderer.drawSoftGlow(hb.x, hb.y, hb.w, hb.h, hb.r, hb.g, hb.b, hb.alpha * breathe)
        }

        // 0. Distant Rotating Facility Warning Beacons (soft ambient glow sweeps)
        for (bc in beacons) {
            if (bc.x < minX - 260f || bc.x > maxX + 260f) continue
            val ang = timeSec * bc.speed + bc.phase
            val sweep = 0.5f + 0.5f * cos(ang)
            val core = 0.42f + 0.58f * sweep
            renderer.drawSoftGlow(bc.x, bc.y, 48f, 48f, bc.r, bc.g, bc.b, 0.34f * core)
            val dir = sin(ang)
            val ex = bc.x + dir * bc.beamLen * 0.5f
            val ey = bc.y + abs(cos(ang)) * 18f
            renderer.drawSoftGlow(ex, ey, bc.beamLen * (0.25f + 0.75f * abs(dir)), 26f, bc.r, bc.g, bc.b, 0.10f * abs(dir))
        }

        // 0b. Wet Floor Puddle Light Reflections + Grounded Light Bounce Pools
        for (l in lights) {
            val eff = l.currentIntensity(timeSec)
            if (eff <= 0.04f) continue
            if (l.x + l.range < minX || l.x - l.range > maxX) continue
            val lAng = l.currentAngleRad(timeSec)
            // Ground bounce right under downward-pointing lights reaching the floor
            val sinA = sin(lAng)
            if (sinA > 0.35f) {
                val distToFloor = (floorY - l.y) / sinA
                if (distToFloor in 20f..l.range) {
                    val gx = l.x + cos(lAng) * distToFloor
                    val spread = (distToFloor * tan(l.coneHalfAngleRad)).coerceIn(40f, 340f)
                    val falloff = (1f - distToFloor / l.range).pow(1.1f) * eff
                    renderer.drawSoftGlow(gx, floorY + 2f, spread * 1.9f, 24f, l.r, l.g, l.b, 0.16f * falloff)
                }
            }
        }
        for (pd in puddles) {
            if (pd.x + pd.w < minX || pd.x - pd.w > maxX) continue
            val shimmer = 0.78f + 0.22f * sin(timeSec * 2.1f + pd.x * 0.03f)
            var rr = 0.24f; var rg = 0.38f; var rb = 0.48f; var ri = 0.10f
            if (pd.x >= exteriorStartX && lightningLevel > 0.04f) {
                rr += 0.55f * lightningLevel; rg += 0.68f * lightningLevel; rb += 0.85f * lightningLevel; ri += 0.28f * lightningLevel
            }
            for (l in lights) {
                val eff = l.currentIntensity(timeSec)
                if (eff <= 0.04f) continue
                val d = abs(l.x - pd.x)
                if (d < l.range * 0.85f) {
                    val w = (1f - d / (l.range * 0.85f)) * eff * 0.45f
                    rr += l.r * w; rg += l.g * w; rb += l.b * w; ri += w * 0.38f
                }
            }
            val norm = max(1f, max(rr, max(rg, rb)))
            renderer.drawSoftGlow(pd.x, floorY + 3f, pd.w, 11f, rr / norm, rg / norm, rb / norm, (ri * shimmer).coerceAtMost(0.38f))
            renderer.drawSoftGlow(pd.x, floorY + 1.5f, pd.w * 0.62f, 4.5f, min(1f, rr / norm + 0.2f), min(1f, rg / norm + 0.2f), min(1f, rb / norm + 0.2f), (ri * 0.62f * shimmer).coerceAtMost(0.28f))
        }

        // 1. Low-Lying Drifting Ground Mist
        for (m in mistWisps) {
            if (m.x + m.w < minX || m.x - m.w > maxX) continue
            val breathe = 0.85f + 0.15f * sin(timeSec * 0.55f + m.x * 0.005f)
            renderer.drawSoftGlow(m.x, m.y, m.w, m.h, m.r, m.g, m.b, m.alpha * breathe)
        }

        // 2. Pressurized Steam Puffs & Footstep/Landing Dust Puffs
        for (p in steamPuffs) {
            if (p.x < minX || p.x > maxX) continue
            val life = p.age / p.maxAge
            val env = sin(life * Math.PI.toFloat()).coerceAtLeast(0f)
            renderer.drawSoftGlow(p.x, p.y, p.size, p.size * 0.85f, 0.72f, 0.78f, 0.82f, p.alpha * env)
        }
        for (dp in dustPuffs) {
            if (dp.x < minX || dp.x > maxX) continue
            val life = (dp.age / dp.maxAge).coerceIn(0f, 1f)
            val env = sin(life * Math.PI.toFloat()).coerceAtLeast(0f) * (1f - life * 0.45f)
            renderer.drawSoftGlow(dp.x, dp.y, dp.size, dp.size * 0.62f, dp.r, dp.g, dp.b, dp.alpha * env)
        }

        // 3. Organic Bioluminescent Spores & Forest Fireflies
        for (s in spores) {
            if (s.x < minX || s.x > maxX) continue
            val pulse = 0.45f + 0.55f * (0.5f + 0.5f * sin(timeSec * 2.2f + s.phase))
            renderer.drawSoftGlow(s.x, s.y, s.size * 2.6f, s.size * 2.6f, s.r, s.g, s.b, 0.14f * pulse)
            renderer.drawSoftGlow(s.x, s.y, s.size * 0.75f, s.size * 0.75f, 0.85f, 1.0f, 0.92f, 0.48f * pulse)
        }
        for (ff in fireflies) {
            if (ff.homeX < minX || ff.homeX > maxX) continue
            val fx = ff.homeX + sin(timeSec * ff.speed + ff.phase) * ff.ampX
            val fy = ff.homeY + cos(timeSec * ff.speed * 0.78f + ff.phase * 1.3f) * ff.ampY
            val blink = (0.5f + 0.5f * sin(timeSec * 1.85f + ff.phase * 2.1f)).pow(2.0f)
            if (blink < 0.08f) continue
            renderer.drawSoftGlow(fx, fy, 26f, 26f, ff.r, ff.g, ff.b, 0.24f * blink)
            renderer.drawSoftGlow(fx, fy, 7f, 7f, 0.96f, 1.0f, 0.92f, 0.86f * blink)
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

        // 7. Camera-Anchored Multi-Layer Floating Particle Overlay (dust motes, spores & bokeh!)
        // Always rich & evenly distributed across the entire viewport; catches active light cones!
        val wrapW = viewW + 64f
        val wrapH = viewH + 48f
        val camCenterX = camX + viewW * 0.5f
        val outBlend = ((camCenterX - (exteriorStartX - 240f)) / 480f).coerceIn(0f, 1f)
        val bioBlend = (1f - abs(camCenterX - sx(5020f)) / 420f).coerceIn(0f, 1f)
        // Base biome color: sterile teal-white indoors -> mossy emerald spores in Bio-Growth -> silver-blue outdoors
        var baseR = 0.72f + (0.68f - 0.72f) * outBlend
        var baseG = 0.86f + (0.82f - 0.86f) * outBlend
        var baseB = 0.94f + (0.96f - 0.94f) * outBlend
        if (bioBlend > 0.01f) {
            baseR = baseR + (0.32f - baseR) * bioBlend * 0.65f
            baseG = baseG + (0.96f - baseG) * bioBlend * 0.65f
            baseB = baseB + (0.76f - baseB) * bioBlend * 0.65f
        }

        val visLights = lights.filter {
            it.enabled && it.currentIntensity(timeSec) > 0.06f &&
                it.x + it.range >= camX - 40f && it.x - it.range <= camX + viewW + 40f
        }

        for (p in overlayParticles) {
            val rawX = p.baseX * wrapW + p.driftX * timeSec - camX * p.parallax
            val rawY = p.baseY * wrapH + p.driftY * timeSec + sin(timeSec * 0.72f + p.phase) * 14f - camY * (p.parallax * 0.25f)
            val ux = ((rawX % wrapW) + wrapW) % wrapW - 32f
            val uy = ((rawY % wrapH) + wrapH) % wrapH - 24f
            val wx = camX + ux + cos(timeSec * 0.55f + p.phase) * 9f
            val wy = camY + uy

            val twinkle = 0.58f + 0.42f * sin(timeSec * (1.15f + p.layer * 0.35f) + p.phase * 1.7f)
            var pr = baseR; var pg = baseG; var pb = baseB
            var alpha = p.baseAlpha * twinkle

            // Motes drifting inside any visible light beam catch the beam's color & glint brightly!
            if (p.layer >= 1 && visLights.isNotEmpty()) {
                var litBoost = 0f
                for (l in visLights) {
                    val ldx = wx - l.x
                    val ldy = wy - l.y
                    val d2 = ldx * ldx + ldy * ldy
                    if (d2 > l.range * l.range) continue
                    val dist = sqrt(d2)
                    val ang = atan2(ldy, ldx)
                    val diff = abs(atan2(sin(ang - l.currentAngleRad(timeSec)), cos(ang - l.currentAngleRad(timeSec))))
                    if (diff > l.coneHalfAngleRad) continue
                    val b = l.currentIntensity(timeSec) * (1f - dist / l.range) * (1f - diff / l.coneHalfAngleRad)
                    if (b > litBoost) {
                        litBoost = b
                        pr = pr * 0.35f + l.r * 0.65f
                        pg = pg * 0.35f + l.g * 0.65f
                        pb = pb * 0.35f + l.b * 0.65f
                    }
                }
                if (litBoost > 0.02f) {
                    alpha = min(0.88f, alpha + litBoost * (if (p.layer == 2) 0.14f else 0.56f))
                }
            }

            if (p.layer == 2) {
                // Soft out-of-focus foreground lens bokeh orb
                renderer.drawSoftGlow(wx, wy, p.size * 2.1f, p.size * 2.1f, pr, pg, pb, alpha)
            } else {
                // Soft atmospheric halo + crisp pinpoint dust core so motes read cleanly anywhere!
                renderer.drawSoftGlow(wx, wy, p.size * 2.5f, p.size * 2.5f, pr, pg, pb, alpha * 0.42f)
                renderer.drawSoftGlow(wx, wy, p.size * 0.85f, p.size * 0.85f, min(1f, pr + 0.18f), min(1f, pg + 0.18f), min(1f, pb + 0.18f), min(0.95f, alpha * 1.15f))
            }
        }

        renderer.endVolumetricParticles()
    }
}

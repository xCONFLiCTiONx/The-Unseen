package com.burrowbound.theunseen.game

import com.burrowbound.theunseen.engine.Raycast2D
import com.burrowbound.theunseen.engine.Rect2D
import kotlin.math.*

enum class LightType {
    CONE_FLASHLIGHT,
    CEILING_CONE,
    EMERGENCY_PULSE,
    SPARK_BURST,
    CAMERA_SCAN
}

data class LightSource(
    val id: String,
    var x: Float,
    var y: Float,
    var angleRad: Float,
    var coneHalfAngleRad: Float,
    var range: Float,
    var intensity: Float,
    val type: LightType,
    var enabled: Boolean = true,
    var flickerPhase: Float = 0f,
    var flickerRate: Float = 0f,
    var r: Float = 0.88f,
    var g: Float = 0.91f,
    var b: Float = 0.94f,
    val zHeight: Float = 85f,
    var canDetectPlayer: Boolean = true,
    val swayAmp: Float = 0f,
    val swaySpeed: Float = 1.1f
) {
    fun currentAngleRad(timeSec: Float): Float {
        if (swayAmp <= 0.0001f) return angleRad
        return angleRad + sin(timeSec * swaySpeed + flickerPhase) * swayAmp
    }

    fun currentIntensity(timeSec: Float): Float {
        if (!enabled) return 0f
        return when (type) {
            LightType.EMERGENCY_PULSE -> {
                val pulse = 0.18f + 0.82f * (0.5f + 0.5f * sin(timeSec * 2.5f + flickerPhase))
                intensity * pulse
            }
            LightType.CEILING_CONE -> {
                if (flickerRate > 0f) {
                    val f = sin(timeSec * flickerRate + flickerPhase) * sin(timeSec * flickerRate * 2.7f)
                    if (f > 0.72f) intensity * 0.12f else intensity
                } else intensity
            }
            LightType.SPARK_BURST -> {
                val burst = sin(timeSec * 5.6f + flickerPhase)
                if (burst > 0.91f) intensity else 0f
            }
            LightType.CONE_FLASHLIGHT, LightType.CAMERA_SCAN -> intensity
        }
    }
}

object LightSampler {
    fun sampleIllumination(
        px: Float,
        py: Float,
        lights: List<LightSource>,
        occluders: List<Rect2D>,
        timeSec: Float
    ): Float {
        var total = 0.03f
        for (l in lights) {
            val eff = l.currentIntensity(timeSec)
            if (eff <= 0.01f) continue
            val dx = px - l.x
            val dy = py - l.y
            val dist = hypot(dx, dy)
            if (dist > l.range) continue

            val ang = atan2(dy, dx)
            val lAng = l.currentAngleRad(timeSec)
            val diff = atan2(sin(ang - lAng), cos(ang - lAng))
            if (abs(diff) > l.coneHalfAngleRad) continue

            if (!Raycast2D.hasLineOfSight(l.x, l.y, px, py, occluders)) continue

            val distFalloff = (1f - dist / l.range).pow(1.45f)
            val angFalloff = (1f - abs(diff) / l.coneHalfAngleRad).pow(0.75f)
            total += eff * distFalloff * angFalloff
        }
        return min(1f, total)
    }

    /**
     * Samples illumination from a single light cone, enforcing range, half-angle, and line-of-sight.
     */
    fun sampleSingleLightIllumination(
        px: Float,
        py: Float,
        light: LightSource,
        occluders: List<Rect2D>,
        timeSec: Float = 0f
    ): Float {
        val eff = light.currentIntensity(timeSec)
        if (eff <= 0.05f) return 0f
        val dx = px - light.x
        val dy = py - light.y
        val dist = hypot(dx, dy)
        if (dist > light.range) return 0f

        val ang = atan2(dy, dx)
        val lAng = light.currentAngleRad(timeSec)
        val diff = atan2(sin(ang - lAng), cos(ang - lAng))
        if (abs(diff) > light.coneHalfAngleRad) return 0f

        if (!Raycast2D.hasLineOfSight(light.x, light.y, px, py, occluders)) return 0f

        val distFalloff = (1f - dist / light.range).pow(1.35f)
        val angFalloff = (1f - abs(diff) / light.coneHalfAngleRad).pow(0.70f)
        return min(1f, eff * distFalloff * angFalloff)
    }

    /**
     * Samples illumination specifically from lights that can detect/expose the player
     * (spotlights, ceiling floodlights, camera cones, soldier flashlights).
     */
    fun sampleDetectionIllumination(
        px: Float,
        py: Float,
        lights: List<LightSource>,
        occluders: List<Rect2D>,
        timeSec: Float
    ): Float {
        var total = 0f
        for (l in lights) {
            if (!l.canDetectPlayer) continue
            total += sampleSingleLightIllumination(px, py, l, occluders, timeSec)
        }
        return min(1f, total)
    }
}

data class LaserBeam(
    val id: String,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val cyclePeriodSec: Float = 0f,
    val onDurationSec: Float = 0f,
    val phaseOffsetSec: Float = 0f,
    var enabled: Boolean = true
) {
    fun isActive(timeSec: Float): Boolean {
        if (!enabled) return false
        if (cyclePeriodSec <= 0.01f) return true
        val t = ((timeSec + phaseOffsetSec) % cyclePeriodSec + cyclePeriodSec) % cyclePeriodSec
        return t < onDurationSec
    }

    /** Returns 0..1 pre-activation warning flicker intensity in the 0.45s before turning ON. */
    fun warningAlpha(timeSec: Float): Float {
        if (!enabled || cyclePeriodSec <= 0.01f || isActive(timeSec)) return 0f
        val t = ((timeSec + phaseOffsetSec) % cyclePeriodSec + cyclePeriodSec) % cyclePeriodSec
        val remaining = cyclePeriodSec - t
        if (remaining <= 0.45f) {
            val pulse = 0.5f + 0.5f * sin(timeSec * 42f)
            return ((0.45f - remaining) / 0.45f) * (0.35f + 0.65f * pulse)
        }
        return 0f
    }

    /** Clips the laser beam against solid occluders (e.g., pushed steel crates or doors). */
    fun clippedEnd(occluders: List<Rect2D>): Pair<Float, Float> {
        var bestT = 1f
        val dx = x2 - x1
        val dy = y2 - y1
        for (r in occluders) {
            if (!r.blocksLight || r.isOneWay) continue
            val t = segmentRectHitT(x1, y1, dx, dy, r)
            if (t != null && t in 0f..bestT) {
                bestT = t
            }
        }
        return Pair(x1 + dx * bestT, y1 + dy * bestT)
    }

    /** True when a solid occluder (like a pushed steel crate) completely caps the laser emitter. */
    fun isFullyBlocked(endX: Float, endY: Float): Boolean =
        hypot(endX - x1, endY - y1) < 4f

    fun intersectsPlayer(col: Rect2D, endX: Float, endY: Float): Boolean {
        if (isFullyBlocked(endX, endY)) return false
        // Inset player collider slightly for fair, crisp stealth hitbox
        val fair = Rect2D(col.x + 5f, col.y + 4f, max(4f, col.w - 10f), max(4f, col.h - 8f), blocksLight = false)
        val t = segmentRectHitT(x1, y1, endX - x1, endY - y1, fair)
        return t != null && t in 0f..1f
    }

    private fun segmentRectHitT(ox: Float, oy: Float, dx: Float, dy: Float, r: Rect2D): Float? {
        var tMin = 0f
        var tMax = 1f
        if (abs(dx) < 1e-5f) {
            if (ox < r.left || ox > r.right) return null
        } else {
            var t1 = (r.left - ox) / dx
            var t2 = (r.right - ox) / dx
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            tMin = max(tMin, t1)
            tMax = min(tMax, t2)
            if (tMin > tMax) return null
        }
        if (abs(dy) < 1e-5f) {
            if (oy < r.top || oy > r.bottom) return null
        } else {
            var t1 = (r.top - oy) / dy
            var t2 = (r.bottom - oy) / dy
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            tMin = max(tMin, t1)
            tMax = min(tMax, t2)
            if (tMin > tMax) return null
        }
        return tMin
    }
}

data class SoundEvent(
    val x: Float,
    val y: Float,
    val radius: Float,
    val intensity: Float
)

data class ElectricalSwitch(
    val id: String,
    val x: Float,
    val y: Float,
    val targetLightIds: List<String> = emptyList(),
    val targetCameraIds: List<String> = emptyList(),
    val targetLaserIds: List<String> = emptyList(),
    val targetDoorId: String? = null,
    var activated: Boolean = false
) {
    val interactRect get() = Rect2D(x - 36f, y - 64f, 72f, 72f, blocksLight = false)
}

data class SecurityDoor(
    val id: String,
    val x: Float,
    val y: Float,
    val w: Float = 32f,
    val h: Float = 148f,
    var isOpen: Boolean = false,
    var openProgress: Float = 0f,
    var locked: Boolean = true,
    val slamCloseOnPassX: Float = -9999f, // When player crosses this X, door slams shut fast behind heels!
    var hasSlammed: Boolean = false,
    val closeSpeed: Float = 3.2f
) {
    fun currentCollider(): Rect2D {
        val currentH = h * (1f - openProgress)
        return Rect2D(x, y, w, currentH, blocksLight = !isOpen || openProgress < 0.7f)
    }
}

enum class DeviceKind {
    OBSERVATION_CONSOLE,
    RELAY_BEACON,
    DOOR_LOCK,
    CAMERA,
    DRONE,
    BREAKER
}

data class AlarmSpeaker(
    val id: String,
    val x: Float,
    val y: Float,
    val soundRadius: Float = 1350f,
    var ringTimer: Float = 0f,
    var activeFlash: Float = 0f
)

data class ControllableDevice(
    val id: String,
    val label: String,
    val kind: DeviceKind,
    var x: Float,
    var y: Float,
    val targetLightIds: List<String> = emptyList(),
    val backupLightIds: List<String> = emptyList(),
    val targetCameraIds: List<String> = emptyList(),
    val backupCameraIds: List<String> = emptyList(),
    val targetDroneIds: List<String> = emptyList(),
    val targetLaserIds: List<String> = emptyList(),
    val targetDoorIds: List<String> = emptyList(),
    val switchId: String? = null,
    val lureSpeakerId: String? = null,
    val blackoutDurationSec: Float = 0f,
    val unlockDurationSec: Float = 0f,
    val requireProximityToLink: Boolean = false,
    val interactRadius: Float = 128f,
    val hideInGlobalLink: Boolean = false,
    val mountedProp: Boolean = false,
    var poweredOff: Boolean = false,
    var blackoutTimer: Float = 0f,
    var exploded: Boolean = false,
    var overheating: Boolean = false,
    var overheatTimer: Float = 0f,
    val overheatDuration: Float = 1.35f,
    var lureCooldown: Float = 0f,
    var lureRingTimer: Float = 0f,
    var unlocking: Boolean = false,
    var unlockProgress: Float = 0f,
    var unlockDone: Boolean = false,
    var smokeCooldown: Float = 0f
) {
    val canUnlock: Boolean get() = targetDoorIds.isNotEmpty() && !unlockDone && !exploded
    val canShutdown: Boolean get() = !exploded && (kind != DeviceKind.DOOR_LOCK || targetLightIds.isNotEmpty() || targetLaserIds.isNotEmpty())
    val canLure: Boolean get() = !exploded && !overheating
    val canExplode: Boolean get() = !exploded && !overheating
    fun isPlayerInRange(px: Float, py: Float): Boolean = hypot(px - x, (py - 32f) - y) <= interactRadius
}

data class ElectricalOutlet(
    val id: String,
    val label: String,
    val circuit: String,
    val x: Float,
    val y: Float,
    val floorY: Float,
    var flashTimer: Float = 0f
) {
    fun isNear(px: Float, py: Float): Boolean =
        hypot(px - x, (py - 32f) - y) <= 74f
}

data class PushableCrate(
    val id: String,
    var x: Float,
    var y: Float,
    val w: Float = 56f,
    val h: Float = 56f
) {
    /** Full solid box used for laser clipping and light/AI occlusion. */
    fun rect() = Rect2D(x, y, w, h, blocksLight = true)
    /** Pass-through horizontally so players can walk through crates unless holding Action to grab & push; still standable on top. */
    fun topPlatformRect() = Rect2D(x, y, w, h, blocksLight = true, isOneWay = true)
}

data class HidingZone(
    val id: String,
    val rect: Rect2D
)

data class ClimbableLadder(
    val x: Float,
    val topY: Float,
    val bottomY: Float,
    val w: Float = 34f
) {
    fun rect() = Rect2D(x - w * 0.5f, topY, w, bottomY - topY, blocksLight = false)
}

data class Checkpoint(
    val id: String,
    val x: Float,
    val y: Float,
    var reached: Boolean = false
)

data class PropVisual(
    val texKey: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val layer: Int = 0 // -1 = back wall, 0 = midground, 1 = foreground parallax, 2 = hide-behind cover
)

/** Diegetic industrial Area 1051 wall stencil / directional signage rendered cleanly in-world. */
data class WallStencil(
    val text: String,
    val sub: String,
    val x: Float,
    val y: Float,
    val isWarning: Boolean = false
)

data class TapRipple(
    var x: Float,
    var y: Float,
    var age: Float = 0f,
    val maxAge: Float = 0.45f
)

data class SpecimenChamber(
    val specimenId: String,
    val x: Float,          // center X
    val floorY: Float,     // bottom resting Y
    val w: Float = 112f,
    val h: Float = 152f,
    var released: Boolean = false,
    var releaseAnimTimer: Float = 0f, // >0 plays escaping bioluminescent drift upward!
    var encountered: Boolean = false,
    val interactRadius: Float = 96f,
    val isOutdoorCasing: Boolean = false
) {
    fun centerY(): Float = floorY - h * 0.5f
    fun isNear(px: Float, py: Float): Boolean =
        kotlin.math.hypot(px - x, (py - 36f) - centerY()) <= interactRadius
}

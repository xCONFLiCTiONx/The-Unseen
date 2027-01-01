package com.burrowbound.theunseen.engine

import kotlin.math.*

data class Vec2(var x: Float = 0f, var y: Float = 0f) {
    operator fun plus(o: Vec2) = Vec2(x + o.x, y + o.y)
    operator fun minus(o: Vec2) = Vec2(x - o.x, y - o.y)
    operator fun times(s: Float) = Vec2(x * s, y * s)
    fun length(): Float = hypot(x, y)
    fun distTo(o: Vec2): Float = hypot(x - o.x, y - o.y)
}

data class Rect2D(
    var x: Float,
    var y: Float,
    var w: Float,
    var h: Float,
    val blocksLight: Boolean = true,
    val isOneWay: Boolean = false
) {
    val left get() = x
    val top get() = y
    val right get() = x + w
    val bottom get() = y + h
    val centerX get() = x + w * 0.5f
    val centerY get() = y + h * 0.5f

    fun overlaps(o: Rect2D): Boolean =
        left < o.right && right > o.left && top < o.bottom && bottom > o.top

    fun contains(px: Float, py: Float): Boolean =
        px >= left && px <= right && py >= top && py <= bottom
}

object Raycast2D {
    fun castRay(
        ox: Float,
        oy: Float,
        dx: Float,
        dy: Float,
        maxDist: Float,
        occluders: List<Rect2D>
    ): Float {
        var best = maxDist
        val invDx = if (abs(dx) > 1e-6f) 1f / dx else 1e9f
        val invDy = if (abs(dy) > 1e-6f) 1f / dy else 1e9f

        for (r in occluders) {
            if (!r.blocksLight) continue
            val t1 = (r.left - ox) * invDx
            val t2 = (r.right - ox) * invDx
            val t3 = (r.top - oy) * invDy
            val t4 = (r.bottom - oy) * invDy

            val tmin = max(min(t1, t2), min(t3, t4))
            val tmax = min(max(t1, t2), max(t3, t4))

            if (tmax >= 0f && tmin <= tmax && tmin >= 0f && tmin < best) {
                best = tmin
            }
        }
        return best
    }

    fun hasLineOfSight(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        occluders: List<Rect2D>
    ): Boolean {
        val dx = x2 - x1
        val dy = y2 - y1
        val dist = hypot(dx, dy)
        if (dist < 1e-3f) return true
        val hit = castRay(x1, y1, dx / dist, dy / dist, dist, occluders)
        return hit >= dist - 2f
    }

    /**
     * Builds a corner-accurate 2D visibility triangle fan (x, y pairs) for a directional light cone.
     * Casts rays to every occluder corner ±0.0005 rad inside the cone PLUS evenly spaced sweep rays
     * so shadow edges behind crates, walls, and machinery legs are razor-sharp and jitter-free.
     */
    fun buildVisibilityFan(
        ox: Float,
        oy: Float,
        angleRad: Float,
        halfConeRad: Float,
        range: Float,
        occluders: List<Rect2D>,
        outVerts: FloatArray
    ): Int {
        val angles = ArrayList<Float>(96)
        val steps = 28
        for (i in 0..steps) {
            angles.add(-halfConeRad + (2f * halfConeRad) * (i.toFloat() / steps))
        }

        // Add corner angles of nearby light-blocking occluders
        for (r in occluders) {
            if (!r.blocksLight) continue
            if (r.right < ox - range || r.left > ox + range || r.bottom < oy - range || r.top > oy + range) continue
            val corners = floatArrayOf(r.left, r.top, r.right, r.top, r.right, r.bottom, r.left, r.bottom)
            for (c in 0 until 4) {
                val cx = corners[c * 2]
                val cy = corners[c * 2 + 1]
                val a = atan2(cy - oy, cx - ox)
                val rel = atan2(sin(a - angleRad), cos(a - angleRad))
                if (abs(rel) < halfConeRad) {
                    angles.add(rel - 0.0005f)
                    angles.add(rel)
                    angles.add(rel + 0.0005f)
                }
            }
        }
        angles.sort()

        var count = 0
        val maxVerts = outVerts.size / 2
        if (maxVerts < 3) return 0
        outVerts[0] = ox
        outVerts[1] = oy
        count = 1

        for (rel in angles) {
            if (count >= maxVerts) break
            val a = angleRad + rel
            val dx = cos(a)
            val dy = sin(a)
            val d = castRay(ox, oy, dx, dy, range, occluders)
            outVerts[count * 2] = ox + dx * d
            outVerts[count * 2 + 1] = oy + dy * d
            count++
        }
        return count
    }
}

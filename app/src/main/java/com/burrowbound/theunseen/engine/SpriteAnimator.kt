package com.burrowbound.theunseen.engine

import com.burrowbound.theunseen.gl.SpriteSheetMeta

class SpriteAnimator(private val meta: SpriteSheetMeta) {
    var currentClip: String = "idle"
        private set
    private var timer: Float = 0f
    private var lastFrameInClip: Int = -1

    fun play(clipName: String) {
        if (currentClip != clipName && meta.clips.containsKey(clipName)) {
            currentClip = clipName
            timer = 0f
            lastFrameInClip = -1
        }
    }

    /** Advances animation (supports negative dt for reverse playback and 0f to freeze) and returns true on exact footstep frames. */
    fun update(dt: Float): Boolean {
        val clip = meta.clips[currentClip] ?: return false
        if (dt == 0f) return false
        timer += dt
        val cycleDur = clip.count.toFloat() / clip.fps.toFloat()
        if (clip.loop && cycleDur > 0f) {
            timer = ((timer % cycleDur) + cycleDur) % cycleDur
        } else if (timer < 0f) {
            timer = 0f
        }
        val rawIdx = (timer * clip.fps).toInt()
        val frameInClip = if (clip.loop) ((rawIdx % clip.count) + clip.count) % clip.count else rawIdx.coerceIn(0, clip.count - 1)
        val isFootstep = (frameInClip != lastFrameInClip) && (frameInClip in clip.footFrames)
        lastFrameInClip = frameInClip
        return isFootstep
    }

    /** Returns the active atlas frame index (0..cols*rows-1). */
    fun currentFrameIndex(): Int {
        val clip = meta.clips[currentClip] ?: meta.clips.values.first()
        val rawIdx = (timer * clip.fps).toInt()
        val frameInClip = if (clip.loop) ((rawIdx % clip.count) + clip.count) % clip.count else rawIdx.coerceIn(0, clip.count - 1)
        return clip.start + frameInClip
    }

    /** Returns UV rect (u0, v0, u1, v1) in OpenGL texture coordinates (v=0 bottom, v=1 top). */
    fun currentUvRect(): FloatArray {
        val idx = currentFrameIndex()
        val col = idx % meta.cols
        val rowFromTop = idx / meta.cols
        val u0 = col.toFloat() / meta.cols
        val u1 = (col + 1).toFloat() / meta.cols
        val v0 = rowFromTop.toFloat() / meta.rows
        val v1 = (rowFromTop + 1).toFloat() / meta.rows
        return floatArrayOf(u0, v0, u1, v1)
    }
}

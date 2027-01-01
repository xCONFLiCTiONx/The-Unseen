package com.burrowbound.theunseen.gl

import android.opengl.GLES30
import android.util.Log

/**
 * Manages OpenGL ES 3.0 Offscreen Framebuffers:
 * - G-Buffer MRT FBO: albedoTex (0), normalTex (1), emissiveTex (2)
 * - Light Accumulation FBO: lightTex (additive normal-mapped lights)
 * - Volumetric Fog/Beam FBO: volTex (additive FBM light shafts)
 */
class GBufferFBO {
    var width: Int = 0
        private set
    var height: Int = 0
        private set

    var gFbo = 0
    var albedoTex = 0
    var normalTex = 0
    var emissiveTex = 0

    var lightFbo = 0
    var lightTex = 0

    var volFbo = 0
    var volTex = 0

    fun resize(w: Int, h: Int) {
        if (w <= 0 || h <= 0 || (w == width && h == height)) return
        release()
        width = w
        height = h

        // G-Buffer MRT (3 RGBA8 attachments — guaranteed by OpenGL ES 3.0 spec!)
        albedoTex = createColorTex(w, h)
        normalTex = createColorTex(w, h)
        emissiveTex = createColorTex(w, h)

        val fbos = IntArray(3)
        GLES30.glGenFramebuffers(3, fbos, 0)
        gFbo = fbos[0]
        lightFbo = fbos[1]
        volFbo = fbos[2]

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, gFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, albedoTex, 0)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT1, GLES30.GL_TEXTURE_2D, normalTex, 0)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT2, GLES30.GL_TEXTURE_2D, emissiveTex, 0)
        GLES30.glDrawBuffers(3, intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_COLOR_ATTACHMENT1, GLES30.GL_COLOR_ATTACHMENT2), 0)
        checkStatus("G-Buffer")

        lightTex = createColorTex(w, h)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, lightFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, lightTex, 0)
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_COLOR_ATTACHMENT0), 0)
        checkStatus("LightFBO")

        volTex = createColorTex(w, h)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, volFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, volTex, 0)
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_COLOR_ATTACHMENT0), 0)
        checkStatus("VolFBO")

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun createColorTex(w: Int, h: Int): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return id
    }

    private fun checkStatus(label: String) {
        val st = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        if (st != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            Log.e("TheUnseenGL", "FBO $label incomplete: 0x${Integer.toHexString(st)}")
        }
    }

    fun release() {
        if (gFbo != 0) {
            GLES30.glDeleteFramebuffers(3, intArrayOf(gFbo, lightFbo, volFbo), 0)
            GLES30.glDeleteTextures(5, intArrayOf(albedoTex, normalTex, emissiveTex, lightTex, volTex), 0)
            gFbo = 0; lightFbo = 0; volFbo = 0
            albedoTex = 0; normalTex = 0; emissiveTex = 0; lightTex = 0; volTex = 0
        }
    }
}

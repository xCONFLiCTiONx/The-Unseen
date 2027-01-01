package com.burrowbound.theunseen.gl

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLUtils
import android.opengl.Matrix
import com.burrowbound.theunseen.engine.Raycast2D
import com.burrowbound.theunseen.engine.Rect2D
import com.burrowbound.theunseen.game.LightSource
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

class Renderer2D(context: Context) {
    val textures = TextureManager(context)
    val fbo = GBufferFBO()

    private val gbufferShader = ShaderProgram(context, "gbuffer.vert", "gbuffer.frag")
    private val lightShader = ShaderProgram(context, "light2d.vert", "light2d.frag")
    private val volShader = ShaderProgram(context, "light2d.vert", "volumetric.frag")
    private val particleShader = ShaderProgram(context, "gbuffer.vert", "particle.frag")
    private val compositeShader = ShaderProgram(context, "composite.vert", "composite.frag")
    private val uiShader = ShaderProgram(context, "composite.vert", "ui.frag")

    private val projMatrix = FloatArray(16)
    private val quadVbo: Int
    private val fanVbo: Int
    private val fanVerts = FloatArray(512)
    private val fanBuf: FloatBuffer = ByteBuffer.allocateDirect(512 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    private var uiTexId = 0

    init {
        textures.initDefaults()
        // Unit quad: (posX, posY, uvX, uvY) — top-left (0,0) to bottom-right (1,1)
        val quadData = floatArrayOf(
            0f, 0f, 0f, 0f,
            1f, 0f, 1f, 0f,
            0f, 1f, 0f, 1f,
            1f, 1f, 1f, 1f
        )
        val qb = ByteBuffer.allocateDirect(quadData.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        qb.put(quadData).position(0)

        val vbos = IntArray(2)
        GLES30.glGenBuffers(2, vbos, 0)
        quadVbo = vbos[0]
        fanVbo = vbos[1]

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, quadData.size * 4, qb, GLES30.GL_STATIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, fanVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, fanVerts.size * 4, null, GLES30.GL_DYNAMIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        uiTexId = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, uiTexId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    }

    fun resize(w: Int, h: Int) {
        fbo.resize(w, h)
    }

    fun beginGBuffer(camX: Float, camY: Float, viewW: Float, viewH: Float) {
        Matrix.orthoM(projMatrix, 0, camX, camX + viewW, camY + viewH, camY, -1f, 1f)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo.gFbo)
        GLES30.glViewport(0, 0, fbo.width, fbo.height)
        GLES30.glClearColor(0.015f, 0.017f, 0.020f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        // Smooth hardware alpha blending preserves anti-aliased sprite edges and soft outlines!
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        gbufferShader.use()
        gbufferShader.setMat4("uProj", projMatrix)
        gbufferShader.setInt("uAlbedoTex", 0)
        gbufferShader.setInt("uNormalTex", 1)
        gbufferShader.setInt("uEmissiveTex", 2)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, 8)
    }

    fun drawSprite(
        tex: TexturePair,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        u0: Float = 0f,
        v0: Float = 0f,
        u1: Float = 1f,
        v1: Float = 1f,
        flipX: Boolean = false,
        tintR: Float = 1f,
        tintG: Float = 1f,
        tintB: Float = 1f,
        tintA: Float = 1f,
        emissiveR: Float = 0f,
        emissiveG: Float = 0f,
        emissiveB: Float = 0f,
        camo: Float = 0f,
        timeSec: Float = 0f,
        outlineR: Float = 0f,
        outlineG: Float = 0f,
        outlineB: Float = 0f,
        outlineA: Float = 0f,
        emissiveScale: Float = 1.0f,
        angleRad: Float = 0f
    ) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex.albedoId)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (tex.hasNormal) tex.normalId else textures.flatNormalTexId)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (tex.hasEmissive) tex.emissiveId else textures.blackTexId)

        gbufferShader.setVec4("uRect", x, y, w, h)
        gbufferShader.setVec4("uUvRect", u0, v0, u1, v1)
        gbufferShader.setFloat("uFlipX", if (flipX) -1f else 1f)
        gbufferShader.setFloat("uAngle", angleRad)
        gbufferShader.setFloat("uHasNormal", if (tex.hasNormal) 1f else 0f)
        gbufferShader.setFloat("uHasEmissive", if (tex.hasEmissive) 1f else 0f)
        gbufferShader.setFloat("uEmissiveScale", emissiveScale)
        gbufferShader.setVec4("uTint", tintR, tintG, tintB, tintA)
        gbufferShader.setVec3("uEmissive", emissiveR, emissiveG, emissiveB)
        gbufferShader.setVec4("uOutline", outlineR, outlineG, outlineB, outlineA)
        gbufferShader.setFloat("uCamo", camo)
        gbufferShader.setFloat("uTime", timeSec)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    /** Soft oval contact drop shadow grounded directly underneath characters, crates & enemies. */
    fun drawContactShadow(cx: Float, groundY: Float, w: Float, h: Float, alpha: Float = 0.52f) {
        drawSprite(
            TexturePair(textures.softGlowTexId, 0, 64, 64),
            cx - w * 0.5f, groundY - h * 0.5f, w, h,
            tintR = 0.0f, tintG = 0.0f, tintB = 0.0f, tintA = alpha
        )
    }

    fun drawSolidRect(
        x: Float, y: Float, w: Float, h: Float,
        r: Float, g: Float, b: Float, a: Float = 1f,
        emR: Float = 0f, emG: Float = 0f, emB: Float = 0f
    ) {
        drawSprite(
            TexturePair(textures.whiteTexId, 0, 2, 2),
            x, y, w, h, 0f, 0f, 1f, 1f, false, r, g, b, a, emR, emG, emB
        )
    }

    /** Silky-smooth rotated line segment quad (zero stair-stepping for cables & rain!). */
    fun drawLineSegment(
        x1: Float, y1: Float, x2: Float, y2: Float, thickness: Float,
        r: Float, g: Float, b: Float, a: Float = 1f,
        emR: Float = 0f, emG: Float = 0f, emB: Float = 0f
    ) {
        val dx = x2 - x1
        val dy = y2 - y1
        val len = kotlin.math.hypot(dx, dy)
        if (len < 0.01f) return
        val cx = (x1 + x2) * 0.5f
        val cy = (y1 + y2) * 0.5f
        val ang = kotlin.math.atan2(dy, dx)
        drawSprite(
            TexturePair(textures.whiteTexId, 0, 2, 2),
            cx - len * 0.5f - 0.5f, cy - thickness * 0.5f, len + 1f, thickness,
            0f, 0f, 1f, 1f, false, r, g, b, a, emR, emG, emB, angleRad = ang
        )
    }

    fun renderLightsAndVolumetrics(
        lights: List<LightSource>,
        occluders: List<Rect2D>,
        camX: Float,
        viewW: Float,
        timeSec: Float
    ) {
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)

        // 1. Clear Light & Volumetric FBOs to pure black
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo.lightFbo)
        GLES30.glViewport(0, 0, fbo.width, fbo.height)
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo.volFbo)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, fanVbo)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0)

        for (l in lights) {
            val eff = l.currentIntensity(timeSec)
            if (eff <= 0.01f) continue
            if (l.x + l.range < camX - 120f || l.x - l.range > camX + viewW + 120f) continue

            val curAngle = l.currentAngleRad(timeSec)
            val vertCount = Raycast2D.buildVisibilityFan(
                l.x, l.y, curAngle, l.coneHalfAngleRad, l.range, occluders, fanVerts
            )
            if (vertCount < 3) continue

            fanBuf.clear()
            fanBuf.put(fanVerts, 0, vertCount * 2).position(0)
            GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, vertCount * 8, fanBuf)

            // Pass A: Normal-Mapped 2D Light
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo.lightFbo)
            lightShader.use()
            lightShader.setMat4("uProj", projMatrix)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fbo.normalTex)
            lightShader.setInt("uNormalTex", 0)
            lightShader.setVec2("uResolution", fbo.width.toFloat(), fbo.height.toFloat())
            lightShader.setVec2("uLightPos", l.x, l.y)
            lightShader.setFloat("uLightZ", l.zHeight)
            lightShader.setFloat("uLightRange", l.range)
            lightShader.setFloat("uLightAngle", curAngle)
            lightShader.setFloat("uLightHalfCone", l.coneHalfAngleRad)
            lightShader.setFloat("uLightIntensity", eff)
            lightShader.setVec3("uLightColor", l.r, l.g, l.b)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_FAN, 0, vertCount)

            // Pass B: Volumetric FBM Haze Shaft
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo.volFbo)
            volShader.use()
            volShader.setMat4("uProj", projMatrix)
            volShader.setVec2("uLightPos", l.x, l.y)
            volShader.setFloat("uLightRange", l.range)
            volShader.setFloat("uLightAngle", curAngle)
            volShader.setFloat("uLightHalfCone", l.coneHalfAngleRad)
            volShader.setFloat("uLightIntensity", eff)
            volShader.setVec3("uLightColor", l.r, l.g, l.b)
            volShader.setFloat("uTime", timeSec)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_FAN, 0, vertCount)
        }
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /**
     * Additive soft-glow particle pass directly into the Volumetric FBO.
     * Used for billowing steam, drifting ground mist, glowing bio-spores,
     * incandescent spark trails, and illuminated depth-layered dust motes.
     */
    fun beginVolumetricParticles() {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo.volFbo)
        GLES30.glViewport(0, 0, fbo.width, fbo.height)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)

        particleShader.use()
        particleShader.setMat4("uProj", projMatrix)
        particleShader.setInt("uAlbedoTex", 0)
        particleShader.setVec4("uUvRect", 0f, 0f, 1f, 1f)
        particleShader.setFloat("uFlipX", 1f)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures.softGlowTexId)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, 8)
    }

    fun drawSoftGlow(
        cx: Float, cy: Float, w: Float, h: Float,
        r: Float, g: Float, b: Float, a: Float
    ) {
        if (a <= 0.002f) return
        particleShader.setVec4("uRect", cx - w * 0.5f, cy - h * 0.5f, w, h)
        particleShader.setVec4("uTint", r, g, b, a)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    fun endVolumetricParticles() {
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    fun compositeToScreen(
        screenW: Int,
        screenH: Int,
        timeSec: Float,
        brightness: Float,
        danger: Float,
        fade: Float,
        nvgMix: Float,
        strobeLevel: Float,
        uiBitmap: Bitmap?,
        ambientR: Float = 0.125f,
        ambientG: Float = 0.155f,
        ambientB: Float = 0.180f,
        lightning: Float = 0f,
        closeCall: Float = 0f,
        linkMix: Float = 0f,
        floorUvY: Float = 0.17f,
        outBlend: Float = 0f,
        blackoutMix: Float = 0f,
        glitch: Float = 0f,
        motionBlurX: Float = 0f,
        motionBlurY: Float = 0f,
        camoCenterX: Float = 0.5f,
        camoCenterY: Float = 0.5f,
        camoAmount: Float = 0f,
        waveCenterX: Float = 0.5f,
        waveCenterY: Float = 0.5f,
        waveProgress: Float = 0f,
        waveStrength: Float = 0f,
        waveR: Float = 0.24f,
        waveG: Float = 0.90f,
        waveB: Float = 1.0f
    ) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, screenW, screenH)
        GLES30.glDisable(GLES30.GL_BLEND)

        compositeShader.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fbo.albedoTex); compositeShader.setInt("uAlbedoTex", 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fbo.lightTex); compositeShader.setInt("uLightTex", 1)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fbo.volTex); compositeShader.setInt("uVolTex", 2)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fbo.emissiveTex); compositeShader.setInt("uEmissiveTex", 3)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE4); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fbo.normalTex); compositeShader.setInt("uNormalTex", 4)

        compositeShader.setVec2("uResolution", screenW.toFloat(), screenH.toFloat())
        compositeShader.setVec3("uAmbientColor", ambientR, ambientG, ambientB)
        compositeShader.setFloat("uNvgMix", nvgMix)
        compositeShader.setFloat("uStrobeLevel", strobeLevel)
        compositeShader.setFloat("uLightning", lightning)
        compositeShader.setFloat("uCloseCall", closeCall)
        compositeShader.setFloat("uLinkMix", linkMix)
        compositeShader.setFloat("uTime", timeSec)
        compositeShader.setFloat("uBrightness", brightness)
        compositeShader.setFloat("uDanger", danger)
        compositeShader.setFloat("uFade", fade)
        compositeShader.setFloat("uFloorY", floorUvY)
        compositeShader.setFloat("uOutBlend", outBlend)
        compositeShader.setFloat("uBlackoutMix", blackoutMix)
        compositeShader.setFloat("uGlitch", glitch)
        compositeShader.setVec2("uMotionBlur", motionBlurX, motionBlurY)
        compositeShader.setVec2("uCamoCenter", camoCenterX, camoCenterY)
        compositeShader.setFloat("uCamoAmount", camoAmount)
        compositeShader.setVec2("uWaveCenter", waveCenterX, waveCenterY)
        compositeShader.setFloat("uWaveProgress", waveProgress)
        compositeShader.setFloat("uWaveStrength", waveStrength)
        compositeShader.setVec3("uWaveColor", waveR, waveG, waveB)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, 8)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        // Minimal UI / Menu Overlay
        if (uiBitmap != null) {
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            uiShader.use()
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, uiTexId)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, uiBitmap, 0)
            uiShader.setInt("uUiTex", 0)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
            GLES30.glDisable(GLES30.GL_BLEND)
        }
    }
}

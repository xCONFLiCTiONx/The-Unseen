package com.burrowbound.theunseen.gl

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import org.json.JSONObject

data class TexturePair(
    val albedoId: Int,
    val normalId: Int,
    val width: Int,
    val height: Int,
    val emissiveId: Int = 0
) {
    val hasNormal: Boolean get() = normalId != 0
    val hasEmissive: Boolean get() = emissiveId != 0
}

data class AnimClip(
    val name: String,
    val start: Int,
    val count: Int,
    val fps: Float,
    val loop: Boolean,
    val footFrames: Set<Int>
)

data class SpriteSheetMeta(
    val frameWidth: Int,
    val frameHeight: Int,
    val cols: Int,
    val rows: Int,
    val clips: Map<String, AnimClip>,
    val flashlightOffsetX: Float = 0.32f,
    val flashlightOffsetY: Float = 0.62f
)

class TextureManager(private val context: Context) {
    private val pairs = mutableMapOf<String, TexturePair>()
    private val sheets = mutableMapOf<String, SpriteSheetMeta>()
    var whiteTexId: Int = 0
        private set
    var blackTexId: Int = 0
        private set
    var flatNormalTexId: Int = 0
        private set
    var softGlowTexId: Int = 0
        private set

    fun initDefaults() {
        whiteTexId = createSolidTex(255, 255, 255, 255)
        blackTexId = createSolidTex(0, 0, 0, 255)
        flatNormalTexId = createSolidTex(128, 128, 255, 255)
        softGlowTexId = createSoftGlowTex(64)
    }

    private fun createSoftGlowTex(size: Int): Int {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val half = (size - 1) * 0.5f
        for (y in 0 until size) {
            val dy = (y - half) / half
            for (x in 0 until size) {
                val dx = (x - half) / half
                val d = kotlin.math.sqrt(dx * dx + dy * dy).coerceIn(0f, 1f)
                val falloff = (1f - d) * (1f - d) * (1f - d * 0.35f)
                val a = (falloff * 255f).toInt().coerceIn(0, 255)
                bmp.setPixel(x, y, android.graphics.Color.argb(a, 255, 255, 255))
            }
        }
        val id = uploadBitmap(bmp, repeat = false)
        bmp.recycle()
        return id
    }

    private fun createSolidTex(r: Int, g: Int, b: Int, a: Int): Int {
        val bmp = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.argb(a, r, g, b))
        val id = uploadBitmap(bmp, repeat = false)
        bmp.recycle()
        return id
    }

    fun uploadBitmap(bmp: Bitmap, repeat: Boolean = false): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        val wrap = if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        return id
    }

    private fun tryLoadAssetTex(assetPath: String, opts: BitmapFactory.Options, repeat: Boolean): Triple<Int, Int, Int> {
        return try {
            context.assets.open(assetPath).use { s ->
                val bmp = BitmapFactory.decodeStream(s, null, opts) ?: return Triple(0, 64, 64)
                val w = bmp.width
                val h = bmp.height
                val id = uploadBitmap(bmp, repeat)
                bmp.recycle()
                Triple(id, w, h)
            }
        } catch (_: Exception) {
            Triple(0, 64, 64)
        }
    }

    fun loadPair(
        key: String,
        albedoAsset: String,
        normalAsset: String? = null,
        emissiveAsset: String? = null,
        repeat: Boolean = false
    ): TexturePair {
        pairs[key]?.let { return it }
        val opts = BitmapFactory.Options().apply { inScaled = false; inPremultiplied = false }
        val (albIdRaw, w, h) = tryLoadAssetTex(albedoAsset, opts, repeat)
        val albId = if (albIdRaw != 0) albIdRaw else whiteTexId
        val nrmId = if (normalAsset != null) tryLoadAssetTex(normalAsset, opts, repeat).first else 0
        val emId = if (emissiveAsset != null) tryLoadAssetTex(emissiveAsset, opts, repeat).first else 0
        val pair = TexturePair(albId, nrmId, w, h, emId)
        pairs[key] = pair
        return pair
    }

    fun getPair(key: String): TexturePair = pairs[key] ?: TexturePair(whiteTexId, 0, 2, 2, 0)

    fun loadSheetMeta(key: String, jsonAsset: String): SpriteSheetMeta {
        sheets[key]?.let { return it }
        val text = context.assets.open(jsonAsset).bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        val clipsObj = root.getJSONObject("clips")
        val clips = mutableMapOf<String, AnimClip>()
        val keys = clipsObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val c = clipsObj.getJSONObject(k)
            val ffArr = c.optJSONArray("footFrames")
            val ffSet = mutableSetOf<Int>()
            if (ffArr != null) {
                for (i in 0 until ffArr.length()) ffSet.add(ffArr.getInt(i))
            }
            clips[k] = AnimClip(
                name = k,
                start = c.getInt("start"),
                count = c.getInt("count"),
                fps = c.getDouble("fps").toFloat(),
                loop = c.getBoolean("loop"),
                footFrames = ffSet
            )
        }
        val meta = SpriteSheetMeta(
            frameWidth = root.getInt("frameWidth"),
            frameHeight = root.getInt("frameHeight"),
            cols = root.getInt("cols"),
            rows = root.getInt("rows"),
            clips = clips,
            flashlightOffsetX = root.optDouble("flashlightOffsetX", 0.32).toFloat(),
            flashlightOffsetY = root.optDouble("flashlightOffsetY", 0.62).toFloat()
        )
        sheets[key] = meta
        return meta
    }
}

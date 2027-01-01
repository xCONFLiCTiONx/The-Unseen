package com.burrowbound.theunseen.gl

import android.content.Context
import android.opengl.GLES30
import android.util.Log

class ShaderProgram(context: Context, vertAsset: String, fragAsset: String) {
    val programId: Int
    private val uniformCache = mutableMapOf<String, Int>()

    init {
        val vSrc = context.assets.open("shaders/$vertAsset").bufferedReader().use { it.readText() }
        val fSrc = context.assets.open("shaders/$fragAsset").bufferedReader().use { it.readText() }
        val vShader = compile(GLES30.GL_VERTEX_SHADER, vSrc, vertAsset)
        val fShader = compile(GLES30.GL_FRAGMENT_SHADER, fSrc, fragAsset)
        programId = GLES30.glCreateProgram()
        GLES30.glAttachShader(programId, vShader)
        GLES30.glAttachShader(programId, fShader)
        GLES30.glLinkProgram(programId)

        val status = IntArray(1)
        GLES30.glGetProgramiv(programId, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(programId)
            Log.e("TheUnseenGL", "Link error ($vertAsset/$fragAsset): $log")
            throw RuntimeException("Shader link error: $log")
        }
        GLES30.glDeleteShader(vShader)
        GLES30.glDeleteShader(fShader)
    }

    private fun compile(type: Int, src: String, name: String): Int {
        val id = GLES30.glCreateShader(type)
        GLES30.glShaderSource(id, src)
        GLES30.glCompileShader(id)
        val status = IntArray(1)
        GLES30.glGetShaderiv(id, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(id)
            Log.e("TheUnseenGL", "Compile error ($name): $log")
            throw RuntimeException("Shader compile error ($name): $log")
        }
        return id
    }

    fun use() = GLES30.glUseProgram(programId)

    fun loc(name: String): Int = uniformCache.getOrPut(name) {
        GLES30.glGetUniformLocation(programId, name)
    }

    fun setInt(name: String, v: Int) = GLES30.glUniform1i(loc(name), v)
    fun setFloat(name: String, v: Float) = GLES30.glUniform1f(loc(name), v)
    fun setVec2(name: String, x: Float, y: Float) = GLES30.glUniform2f(loc(name), x, y)
    fun setVec3(name: String, x: Float, y: Float, z: Float) = GLES30.glUniform3f(loc(name), x, y, z)
    fun setVec4(name: String, x: Float, y: Float, z: Float, w: Float) = GLES30.glUniform4f(loc(name), x, y, z, w)
    fun setMat4(name: String, m: FloatArray) = GLES30.glUniformMatrix4fv(loc(name), 1, false, m, 0)
}

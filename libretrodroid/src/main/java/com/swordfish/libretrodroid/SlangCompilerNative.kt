package com.swordfish.libretrodroid

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20

/**
 * The slang compiler (glslang and SPIRV-Cross) without a GL context, for use off the GL thread.
 */
object SlangCompilerNative {

    /**
     * The compiler and artifact layout this build produces; artifacts made under another value
     * cannot be read.
     */
    val version: String by lazy { LibretroDroid.slangCompilerVersion() }

    @Volatile
    private var probedGlslVersion: Int = 0

    /**
     * The GLSL ES version to emit, read once from a throwaway OpenGL ES 3 context the way
     * RetroArch's GL core driver reads it from GL_VERSION: 100 x major + 10 x minor, 300 when the
     * string does not parse. Call off the GL and main threads.
     */
    fun targetGlslVersion(): Int {
        probedGlslVersion.takeIf { it > 0 }?.let { return it }
        val probed = parseGlslVersion(probeGlVersion())
        probedGlslVersion = probed
        return probed
    }

    /**
     * Compiles one preprocessed slang pass. [aliases] holds one entry per chain pass, empty for
     * none; [textureNames] the pass's lookup textures in order; [parameterNames] the parameters its
     * pass carries, in order. Null when it does not compile; the reason is in logcat under [Slang].
     */
    fun compilePass(
        vertex: String,
        fragment: String,
        passNumber: Int,
        aliases: List<String>,
        textureNames: List<String>,
        parameterNames: List<String>,
        glslVersion: Int
    ): ByteArray? = LibretroDroid.compileSlangPass(
        vertex,
        fragment,
        passNumber,
        aliases.toTypedArray(),
        textureNames.toTypedArray(),
        parameterNames.toTypedArray(),
        glslVersion
    )

    fun parseGlslVersion(glVersion: String?): Int {
        val match = GL_ES_VERSION.find(glVersion.orEmpty()) ?: return DEFAULT_GLSL_VERSION
        val major = match.groupValues[1].toInt()
        val minor = match.groupValues[2].toInt()
        if (major == 2 && minor == 0) return 100
        return 100 * major + 10 * minor
    }

    private fun probeGlVersion(): String? {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) return null
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        val attributes = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE
        )
        if (!EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) || count[0] == 0) return null
        val config = configs[0] ?: return null
        val context = EGL14.eglCreateContext(
            display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0
        )
        val surface = EGL14.eglCreatePbufferSurface(
            display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0
        )
        return try {
            if (context == EGL14.EGL_NO_CONTEXT || surface == EGL14.EGL_NO_SURFACE) return null
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return null
            GLES20.glGetString(GLES20.GL_VERSION)
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
        }
    }

    private const val EGL_OPENGL_ES3_BIT = 0x40
    private const val DEFAULT_GLSL_VERSION = 300
    private val GL_ES_VERSION = Regex("""OpenGL ES (\d+)\.(\d+)""")
}

package com.nendo.argosy.libretro.shader

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLES30
import android.opengl.GLUtils
import android.util.Log
import com.swordfish.libretrodroid.ShaderConfig
import com.swordfish.libretrodroid.ShaderConfig.Custom.Filter
import com.swordfish.libretrodroid.ShaderConfig.Custom.ScaleType
import com.swordfish.libretrodroid.ShaderConfig.Custom.Wrap
import com.swordfish.libretrodroid.ShaderPreviewNative
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Renders a still frame through a shader chain off screen, following the native pipeline's rules:
 * scale types with the output as viewport, per-pass input filtering and wrapping, framebuffer
 * formats, lookup textures, pass, alias and original samplers, and parameter uniforms. Prev samplers
 * read the input frame and FrameCount stays 0. A chain with any slang pass renders through the native
 * pipeline itself, so OriginalHistory and PassFeedback read black there.
 */
class ShaderPreviewRenderer {

    private val glDispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ShaderPreviewGL").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var eglConfig: EGLConfig? = null
    private var contextWidth = 0
    private var contextHeight = 0

    suspend fun render(
        inputBitmap: Bitmap,
        shaderConfig: ShaderConfig.Custom,
        outputWidth: Int,
        outputHeight: Int
    ): Bitmap? {
        return withContext(glDispatcher) {
            try {
                ensureContext(outputWidth, outputHeight)
                renderInternal(inputBitmap, shaderConfig, outputWidth, outputHeight)
            } catch (e: Exception) {
                Log.e(TAG, "Shader preview render failed", e)
                null
            }
        }
    }

    private fun renderInternal(
        inputBitmap: Bitmap,
        shaderConfig: ShaderConfig.Custom,
        outputWidth: Int,
        outputHeight: Int
    ): Bitmap {
        if (shaderConfig.passes.any { it.slang }) {
            return renderNative(inputBitmap, shaderConfig, outputWidth, outputHeight)
        }
        val passes = withFinalPass(shaderConfig.passes)
        val inputTexture = createTexture(inputBitmap)
        val luts = mutableListOf<Int>()
        val programs = mutableListOf<CompiledPass>()
        val targets = mutableListOf<Target>()

        try {
            shaderConfig.textures.forEach { luts += createLut(it) }
            passes.forEach { programs += compilePass(it) }

            val inputWidth = inputBitmap.width.toFloat()
            val inputHeight = inputBitmap.height.toFloat()
            var previousWidth = inputWidth
            var previousHeight = inputHeight
            for (i in 0 until passes.size - 1) {
                val pass = passes[i]
                val width = scaledSize(pass.scaleTypeX, pass.scaleX, previousWidth, outputWidth.toFloat(), inputWidth)
                val height = scaledSize(pass.scaleTypeY, pass.scaleY, previousHeight, outputHeight.toFloat(), inputHeight)
                val nextNeedsMips = passes[i + 1].mipmapInput
                targets += createTarget(width, height, pass, nextNeedsMips)
                previousWidth = width.toFloat()
                previousHeight = height.toFloat()
            }

            for (i in programs.indices) {
                drawPass(i, passes, programs[i], targets, luts, shaderConfig, inputTexture, inputBitmap, outputWidth, outputHeight)
            }

            return readPixels(outputWidth, outputHeight)
        } finally {
            deleteTexture(inputTexture)
            luts.forEach { deleteTexture(it) }
            programs.forEach { GLES20.glDeleteProgram(it.program) }
            targets.forEach { deleteTarget(it) }
        }
    }

    private fun drawPass(
        index: Int,
        passes: List<ShaderConfig.Custom.ShaderPass>,
        compiled: CompiledPass,
        targets: List<Target>,
        luts: List<Int>,
        shaderConfig: ShaderConfig.Custom,
        inputTexture: Int,
        inputBitmap: Bitmap,
        outputWidth: Int,
        outputHeight: Int
    ) {
        val pass = passes[index]
        val isLast = index == passes.lastIndex
        val originalWidth = inputBitmap.width.toFloat()
        val originalHeight = inputBitmap.height.toFloat()

        val outW: Float
        val outH: Float
        if (isLast) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, outputWidth, outputHeight)
            outW = outputWidth.toFloat()
            outH = outputHeight.toFloat()
        } else {
            val target = targets[index]
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target.framebuffer)
            GLES20.glViewport(0, 0, target.width, target.height)
            outW = target.width.toFloat()
            outH = target.height.toFloat()
        }
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        val input = if (index > 0) targets[index - 1].texture else inputTexture
        val inW = if (index > 0) targets[index - 1].width.toFloat() else originalWidth
        val inH = if (index > 0) targets[index - 1].height.toFloat() else originalHeight
        val inputMipmapped = index > 0 && pass.mipmapInput
        applySampling(input, pass.filter == Filter.LINEAR, pass.wrap, inputMipmapped)

        GLES20.glUseProgram(compiled.program)

        val enabled = mutableListOf<Int>()
        fun enable(attribute: Int, buffer: FloatBuffer) {
            if (attribute < 0) return
            GLES20.glVertexAttribPointer(attribute, 2, GLES20.GL_FLOAT, false, 0, buffer)
            GLES20.glEnableVertexAttribArray(attribute)
            enabled += attribute
        }
        enable(compiled.attribute("vPosition", "VertexCoord"), POSITION_BUFFER)
        enable(compiled.attribute("vCoordinate", "TexCoord"), TEX_COORD_BUFFER)
        enable(compiled.attribute("LUTTexCoord"), TEX_COORD_BUFFER)
        compiled.attribute("Color").takeIf { it >= 0 }?.let { GLES20.glVertexAttrib4f(it, 1f, 1f, 1f, 1f) }

        val units = mutableListOf<Int>()
        var nextUnit = 1
        fun bindAt(unit: Int, uniform: Uniform?, texture: Int) {
            if (uniform == null) return
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
            GLES20.glUniform1i(uniform.location, unit)
            units += unit
        }
        fun bind(uniform: Uniform?, texture: Int) {
            if (uniform != null) bindAt(nextUnit++, uniform, texture)
        }
        bindAt(0, compiled.uniform("texture", "Texture"), input)

        compiled.setVec2(compiled.uniform("textureSize", "TextureSize"), inW, inH)
        compiled.setVec2(compiled.uniform("InputSize"), inW, inH)
        compiled.setVec2(compiled.uniform("OutputSize"), outW, outH)
        compiled.setVec2(compiled.uniform("FinalViewportSize"), outputWidth.toFloat(), outputHeight.toFloat())
        compiled.setScalar(compiled.uniform("FrameCount"), 0f)
        compiled.setScalar(compiled.uniform("FrameDirection"), 1f)
        compiled.setScalar(compiled.uniform("Rotation"), 0f)
        compiled.setScalar(compiled.uniform("OriginalAspect"), originalWidth / originalHeight)
        compiled.setScalar(compiled.uniform("OriginalAspectRotated"), originalWidth / originalHeight)
        compiled.setScalar(compiled.uniform("screenDensity"), outH / originalHeight)
        listOf("Gyroscope", "Accelerometer", "AccelerometerRest").forEach { name ->
            compiled.uniform(name)?.let { GLES20.glUniform3f(it.location, 0f, 0f, 0f) }
        }
        compiled.uniform("MVPMatrix")?.let { GLES20.glUniformMatrix4fv(it.location, 1, false, IDENTITY_MATRIX, 0) }
        for ((name, value) in pass.parameters) {
            compiled.setScalar(compiled.uniform(name), value)
        }

        fun frameSet(base: String, texture: Int, width: Float, height: Float) {
            bind(compiled.uniform("${base}Texture"), texture)
            compiled.setVec2(compiled.uniform("${base}InputSize"), width, height)
            compiled.setVec2(compiled.uniform("${base}TextureSize"), width, height)
            enable(compiled.attribute("${base}TexCoord"), TEX_COORD_BUFFER)
        }
        frameSet("Orig", inputTexture, originalWidth, originalHeight)
        bind(compiled.uniform("previousPass"), inputTexture)
        if (shaderConfig.feedbackPass in 0 until targets.size) {
            val feedback = targets[shaderConfig.feedbackPass]
            frameSet("Feedback", feedback.texture, feedback.width.toFloat(), feedback.height.toFloat())
        } else if (shaderConfig.feedbackPass >= 0) {
            frameSet("Feedback", inputTexture, originalWidth, originalHeight)
        }
        if (index > 0) {
            frameSet("PassPrev${index + 1}", inputTexture, originalWidth, originalHeight)
        }
        for (n in 1..index) {
            val output = targets[n - 1]
            frameSet("Pass$n", output.texture, output.width.toFloat(), output.height.toFloat())
            val previous = targets[index - n]
            frameSet("PassPrev$n", previous.texture, previous.width.toFloat(), previous.height.toFloat())
        }
        for (j in 0 until index) {
            val alias = passes[j].alias
            if (alias.isNotBlank()) {
                frameSet(alias, targets[j].texture, targets[j].width.toFloat(), targets[j].height.toFloat())
            }
        }
        for (k in 0 until MAX_HISTORY) {
            frameSet(if (k == 0) "Prev" else "Prev$k", inputTexture, originalWidth, originalHeight)
        }
        for (textureIndex in pass.textures) {
            val lut = shaderConfig.textures.getOrNull(textureIndex) ?: continue
            bind(compiled.uniform(lut.name), luts[textureIndex])
        }

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)

        enabled.forEach { GLES20.glDisableVertexAttribArray(it) }
        units.forEach { unit ->
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUseProgram(0)
    }

    private fun renderNative(
        inputBitmap: Bitmap,
        shaderConfig: ShaderConfig.Custom,
        outputWidth: Int,
        outputHeight: Int
    ): Bitmap {
        val source = if (inputBitmap.config == Bitmap.Config.ARGB_8888) {
            inputBitmap
        } else {
            inputBitmap.copy(Bitmap.Config.ARGB_8888, false)
        }
        val rgba = ByteBuffer.allocate(source.width * source.height * 4)
        source.copyPixelsToBuffer(rgba)
        val pixels = ShaderPreviewNative.render(
            shaderConfig,
            rgba.array(),
            source.width,
            source.height,
            outputWidth,
            outputHeight
        ) ?: throw IllegalStateException("The native pipeline could not load the shader chain")
        val packed = ByteBuffer.wrap(pixels).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer()
        val result = IntArray(outputWidth * outputHeight) { opaqueArgb(packed.get(it)) }
        return Bitmap.createBitmap(result, outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
    }

    private fun withFinalPass(passes: List<ShaderConfig.Custom.ShaderPass>): List<ShaderConfig.Custom.ShaderPass> {
        val last = passes.lastOrNull() ?: return passes
        val scaled = last.scaleTypeX != ScaleType.NONE || last.scaleTypeY != ScaleType.NONE
        return if (scaled) passes + PASSTHROUGH_PASS else passes
    }

    private fun scaledSize(type: ScaleType, scale: Float, input: Float, viewport: Float, original: Float): Int {
        val size = when (type) {
            ScaleType.SOURCE -> input * scale
            ScaleType.VIEWPORT -> viewport * scale
            ScaleType.ABSOLUTE -> scale
            ScaleType.ORIGINAL -> original * scale
            ScaleType.NONE -> input
        }
        return size.roundToInt().coerceIn(1, MAX_TARGET_SIZE)
    }

    private fun ensureContext(width: Int, height: Int) {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY && contextWidth == width && contextHeight == height) {
            EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
            return
        }
        destroyContext()

        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        EGL14.eglInitialize(eglDisplay, version, 0, version, 1)

        val configAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0)
        eglConfig = configs[0]!!

        val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
        eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)

        val surfaceAttribs = intArrayOf(EGL14.EGL_WIDTH, width, EGL14.EGL_HEIGHT, height, EGL14.EGL_NONE)
        eglSurface = EGL14.eglCreatePbufferSurface(eglDisplay, eglConfig, surfaceAttribs, 0)

        EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)

        contextWidth = width
        contextHeight = height
    }

    private fun destroyContext() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
            EGL14.eglTerminate(eglDisplay)
        }
        eglDisplay = EGL14.EGL_NO_DISPLAY
        eglContext = EGL14.EGL_NO_CONTEXT
        eglSurface = EGL14.EGL_NO_SURFACE
        eglConfig = null
        contextWidth = 0
        contextHeight = 0
    }

    fun destroy() {
        destroyContext()
        glDispatcher.close()
    }

    private fun createTexture(bitmap: Bitmap): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[0])
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        applySampling(textures[0], linear = false, wrap = Wrap.EDGE, mipmap = false)
        return textures[0]
    }

    private fun createLut(texture: ShaderConfig.Custom.ShaderTexture): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[0])
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
        val pixels = ByteBuffer.allocateDirect(texture.rgba.size).order(ByteOrder.nativeOrder())
        pixels.put(texture.rgba).position(0)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, texture.width, texture.height, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels
        )
        if (texture.mipmap) GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        applySampling(textures[0], texture.filter == Filter.LINEAR, texture.wrap, texture.mipmap)
        return textures[0]
    }

    private fun applySampling(texture: Int, linear: Boolean, wrap: Wrap, mipmap: Boolean) {
        val magFilter = if (linear) GLES20.GL_LINEAR else GLES20.GL_NEAREST
        val minFilter = when {
            !mipmap -> magFilter
            linear -> GLES20.GL_LINEAR_MIPMAP_LINEAR
            else -> GLES20.GL_NEAREST_MIPMAP_NEAREST
        }
        val glWrap = when (wrap) {
            Wrap.REPEAT -> GLES20.GL_REPEAT
            Wrap.MIRRORED_REPEAT -> GLES20.GL_MIRRORED_REPEAT
            Wrap.BORDER, Wrap.EDGE -> GLES20.GL_CLAMP_TO_EDGE
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
        if (mipmap) GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, minFilter)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, magFilter)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, glWrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, glWrap)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
    }

    private fun deleteTexture(texture: Int) {
        GLES20.glDeleteTextures(1, intArrayOf(texture), 0)
    }

    private fun createTarget(width: Int, height: Int, pass: ShaderConfig.Custom.ShaderPass, mipmapped: Boolean): Target {
        val levels = if (mipmapped) mipLevels(width, height) else 1
        val formats = when {
            pass.floatFramebuffer && supportsFloat32Framebuffers() ->
                listOf(GLES30.GL_RGBA32F, GLES30.GL_RGBA16F, GLES30.GL_RGBA8)
            pass.floatFramebuffer -> listOf(GLES30.GL_RGBA16F, GLES30.GL_RGBA8)
            pass.srgbFramebuffer -> listOf(GLES30.GL_SRGB8_ALPHA8, GLES30.GL_RGBA8)
            else -> listOf(GLES30.GL_RGBA8)
        }
        return formats.firstNotNullOfOrNull { createTarget(width, height, it, levels) }
            ?: throw IllegalStateException("Cannot create a $width x $height preview framebuffer")
    }

    private fun supportsFloat32Framebuffers(): Boolean {
        val extensions = GLES20.glGetString(GLES20.GL_EXTENSIONS).orEmpty().split(' ')
        return "GL_EXT_color_buffer_float" in extensions && "GL_OES_texture_float_linear" in extensions
    }

    private fun createTarget(width: Int, height: Int, format: Int, levels: Int): Target? {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[0])
        GLES30.glTexStorage2D(GLES20.GL_TEXTURE_2D, levels, format, width, height)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        applySampling(textures[0], linear = false, wrap = Wrap.EDGE, mipmap = false)

        val framebuffers = IntArray(1)
        GLES20.glGenFramebuffers(1, framebuffers, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, framebuffers[0])
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, textures[0], 0
        )
        val complete = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)

        val target = Target(framebuffers[0], textures[0], width, height)
        if (!complete) {
            deleteTarget(target)
            return null
        }
        return target
    }

    private fun mipLevels(width: Int, height: Int): Int {
        var largest = max(width, height)
        var levels = 1
        while (largest > 1) {
            largest = largest shr 1
            levels++
        }
        return levels
    }

    private fun deleteTarget(target: Target) {
        GLES20.glDeleteFramebuffers(1, intArrayOf(target.framebuffer), 0)
        GLES20.glDeleteTextures(1, intArrayOf(target.texture), 0)
    }

    private fun compilePass(pass: ShaderConfig.Custom.ShaderPass): CompiledPass {
        val directive = ShaderConfig.Custom.versionDirective(pass.glslVersion, PREVIEW_GLES_VERSION)
        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, directive + pass.vertex)
        val fragmentShader = try {
            compileShader(GLES20.GL_FRAGMENT_SHADER, directive + pass.fragment)
        } catch (e: RuntimeException) {
            GLES20.glDeleteShader(vertexShader)
            throw e
        }

        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertexShader)
        GLES20.glAttachShader(program, fragmentShader)
        GLES20.glLinkProgram(program)
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)

        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            throw RuntimeException("Program link failed: $log")
        }
        return CompiledPass(program, activeUniforms(program), activeAttributes(program))
    }

    private fun activeUniforms(program: Int): Map<String, Uniform> {
        val count = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_ACTIVE_UNIFORMS, count, 0)
        val size = IntArray(1)
        val type = IntArray(1)
        return (0 until count[0]).mapNotNull { index ->
            val name = GLES20.glGetActiveUniform(program, index, size, 0, type, 0).substringBefore('[')
            val location = GLES20.glGetUniformLocation(program, name)
            if (location >= 0) name to Uniform(location, type[0]) else null
        }.toMap()
    }

    private fun activeAttributes(program: Int): Map<String, Int> {
        val count = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_ACTIVE_ATTRIBUTES, count, 0)
        val size = IntArray(1)
        val type = IntArray(1)
        return (0 until count[0]).mapNotNull { index ->
            val name = GLES20.glGetActiveAttrib(program, index, size, 0, type, 0)
            val location = GLES20.glGetAttribLocation(program, name)
            if (location >= 0) name to location else null
        }.toMap()
    }

    private fun compileShader(type: Int, source: String): Int {
        val typeStr = if (type == GLES20.GL_VERTEX_SHADER) "vertex" else "fragment"
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) {
            Log.e(TAG, "glCreateShader returned 0, glError=${GLES20.glGetError()}")
            throw RuntimeException("$typeStr glCreateShader returned 0")
        }
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)

        val compileStatus = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compileStatus, 0)
        if (compileStatus[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            Log.e(TAG, "compileShader failed: $typeStr, log='$log', glError=${GLES20.glGetError()}")
            GLES20.glDeleteShader(shader)
            throw RuntimeException("$typeStr shader compile failed: $log")
        }
        return shader
    }

    private fun readPixels(width: Int, height: Int): Bitmap {
        val buffer = IntBuffer.allocate(width * height)
        GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buffer)

        val pixels = buffer.array()
        val result = IntArray(width * height) { opaqueArgb(pixels[it]) }

        return Bitmap.createBitmap(result, width, height, Bitmap.Config.ARGB_8888)
    }

    private data class Uniform(val location: Int, val type: Int)

    private class CompiledPass(
        val program: Int,
        private val uniforms: Map<String, Uniform>,
        private val attributes: Map<String, Int>
    ) {
        fun uniform(vararg names: String): Uniform? =
            names.firstNotNullOfOrNull { name -> NAME_PREFIXES.firstNotNullOfOrNull { uniforms[it + name] } }

        fun attribute(vararg names: String): Int =
            names.firstNotNullOfOrNull { name -> NAME_PREFIXES.firstNotNullOfOrNull { attributes[it + name] } } ?: -1

        fun setScalar(uniform: Uniform?, value: Float) {
            when (uniform?.type) {
                null -> Unit
                GLES20.GL_INT, GLES20.GL_BOOL -> GLES20.glUniform1i(uniform.location, value.toInt())
                GLES30.GL_UNSIGNED_INT -> GLES30.glUniform1ui(uniform.location, value.coerceAtLeast(0f).toInt())
                else -> GLES20.glUniform1f(uniform.location, value)
            }
        }

        fun setVec2(uniform: Uniform?, x: Float, y: Float) {
            when (uniform?.type) {
                null -> Unit
                GLES20.GL_INT_VEC2 -> GLES20.glUniform2i(uniform.location, x.toInt(), y.toInt())
                GLES20.GL_FLOAT_VEC4 -> GLES20.glUniform4f(uniform.location, x, y, 1f / x, 1f / y)
                else -> GLES20.glUniform2f(uniform.location, x, y)
            }
        }
    }

    private data class Target(
        val framebuffer: Int,
        val texture: Int,
        val width: Int,
        val height: Int
    )

    companion object {
        private const val TAG = "ShaderPreview"
        private const val EGL_OPENGL_ES3_BIT = 0x40
        private const val PREVIEW_GLES_VERSION = 3
        private const val MAX_HISTORY = 63
        private const val MAX_TARGET_SIZE = 4096
        private val NAME_PREFIXES = listOf("", "ruby")

        /**
         * An Android ARGB pixel from one RGBA pixel as `glReadPixels` packs it into an int, with
         * alpha forced opaque the way the game's window surface ignores it.
         */
        fun opaqueArgb(readPixel: Int): Int {
            val r = readPixel and 0xFF
            val g = (readPixel shr 8) and 0xFF
            val b = (readPixel shr 16) and 0xFF
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        private val PASSTHROUGH_PASS = ShaderConfig.Custom.ShaderPass(
            vertex = """
                attribute vec4 VertexCoord;
                attribute vec2 TexCoord;
                varying vec2 coords;
                void main() {
                    coords = TexCoord;
                    gl_Position = VertexCoord;
                }
            """.trimIndent(),
            fragment = """
                precision mediump float;
                uniform sampler2D Texture;
                varying vec2 coords;
                void main() {
                    gl_FragColor = vec4(texture2D(Texture, coords).rgb, 1.0);
                }
            """.trimIndent()
        )

        private val POSITIONS = floatArrayOf(
            -1f, -1f,   1f, -1f,  -1f,  1f,
            -1f,  1f,   1f, -1f,   1f,  1f
        )

        private val TEX_COORDS = floatArrayOf(
            0f, 0f,  1f, 0f,  0f, 1f,
            0f, 1f,  1f, 0f,  1f, 1f
        )

        private val IDENTITY_MATRIX = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f
        )

        private val POSITION_BUFFER: FloatBuffer = ByteBuffer
            .allocateDirect(POSITIONS.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(POSITIONS); position(0) }

        private val TEX_COORD_BUFFER: FloatBuffer = ByteBuffer
            .allocateDirect(TEX_COORDS.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(TEX_COORDS); position(0) }
    }
}

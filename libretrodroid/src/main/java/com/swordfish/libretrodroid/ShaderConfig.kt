/*
 *     Copyright (C) 2022  Filippo Scognamiglio
 *
 *     This program is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     This program is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.swordfish.libretrodroid

sealed interface ShaderConfig {

    object Default : ShaderConfig
    object CRT : ShaderConfig
    object LCD : ShaderConfig
    object Sharp : ShaderConfig

    data class CUT(
        val useDynamicBlend: Boolean = true,
        val blendMinContrastEdge: Float = 0.0f,
        val blendMaxContrastEdge: Float = 1.0f,
        val blendMinSharpness: Float = 0.0f,
        val blendMaxSharpness: Float = 1.0f,
        val staticSharpness: Float = 0.5f,
        val edgeUseFastLuma: Boolean = true,
        val edgeMinValue: Float = 0.05f,
        val edgeMinContrast: Float = 2.00f,
    ) : ShaderConfig

    data class CUT2(
        val useDynamicBlend: Boolean = true,
        val blendMinContrastEdge: Float = 0.00f,
        val blendMaxContrastEdge: Float = 0.50f,
        val blendMinSharpness: Float = 0.0f,
        val blendMaxSharpness: Float = 0.75f,
        val staticSharpness: Float = 0.75f,
        val edgeUseFastLuma: Boolean = false,
        val softEdgesSharpening: Boolean = true,
        val softEdgesSharpeningAmount: Float = 1.0f,
        val hardEdgesSearchMaxError: Float = 0.25f,
    ) : ShaderConfig

    /**
     * A RetroArch-style shader chain. [feedbackPass] indexes [passes]; -1 disables feedback.
     */
    data class Custom(
        val passes: List<ShaderPass>,
        val textures: List<ShaderTexture> = emptyList(),
        val feedbackPass: Int = -1
    ) : ShaderConfig {

        enum class Filter(val nativeValue: Int) { UNSET(-1), NEAREST(0), LINEAR(1) }

        enum class ScaleType(val nativeValue: Int) { NONE(0), SOURCE(1), VIEWPORT(2), ABSOLUTE(3), ORIGINAL(4) }

        enum class Wrap(val nativeValue: Int) { BORDER(0), EDGE(1), REPEAT(2), MIRRORED_REPEAT(3) }

        /**
         * One program of the chain. [vertex] and [fragment] carry no #version line: [glslVersion] is the
         * number the source declared (0 for none) and the renderer prepends the matching GLES directive.
         * [filter] and [wrap] apply to this pass's own input. [textures] index [Custom.textures].
         * A [slang] pass instead carries the preprocessed Vulkan GLSL of each stage, #version line
         * included, and its [format] is the slang name of its framebuffer format, empty for
         * R8G8B8A8_UNORM. The renderer runs a slang pass only from its [compiled] artifact, made off
         * the GL thread by [SlangCompilerNative]; a slang pass without one fails to load.
         */
        data class ShaderPass(
            val vertex: String,
            val fragment: String,
            val filter: Filter = Filter.UNSET,
            val scaleTypeX: ScaleType = ScaleType.NONE,
            val scaleTypeY: ScaleType = ScaleType.NONE,
            val scaleX: Float = 1.0f,
            val scaleY: Float = 1.0f,
            val wrap: Wrap = Wrap.BORDER,
            val mipmapInput: Boolean = false,
            val floatFramebuffer: Boolean = false,
            val srgbFramebuffer: Boolean = false,
            val frameCountMod: Int = 0,
            val alias: String = "",
            val glslVersion: Int = 0,
            val textures: List<Int> = emptyList(),
            val parameters: Map<String, Float> = emptyMap(),
            val slang: Boolean = false,
            val format: String = "",
            val compiled: CompiledSlang? = null
        )

        /**
         * A slang pass cross-compiled for GLES with its binding table, opaque outside the native
         * renderer. Equal when the bytes are.
         */
        class CompiledSlang(val bytes: ByteArray) {
            override fun equals(other: Any?): Boolean = other is CompiledSlang && bytes.contentEquals(other.bytes)

            override fun hashCode(): Int = bytes.contentHashCode()
        }

        /**
         * A lookup texture decoded to tightly packed RGBA rows, top row first, sampled by the
         * uniform named [name].
         */
        class ShaderTexture(
            val name: String,
            val width: Int,
            val height: Int,
            val rgba: ByteArray,
            val filter: Filter = Filter.UNSET,
            val mipmap: Boolean = false,
            val wrap: Wrap = Wrap.BORDER
        ) {
            override fun equals(other: Any?): Boolean =
                other is ShaderTexture && name == other.name && width == other.width &&
                    height == other.height && filter == other.filter && mipmap == other.mipmap &&
                    wrap == other.wrap && rgba.contentEquals(other.rgba)

            override fun hashCode(): Int =
                listOf(name, width, height, filter, mipmap, wrap, rgba.contentHashCode()).hashCode()
        }

        companion object {
            /**
             * The #version line for a source that declared [version] (0 for none) on a GLES [glesVersion]
             * context, mapped the way RetroArch maps desktop GLSL versions onto GLES. Empty when none is due.
             */
            fun versionDirective(version: Int, glesVersion: Int): String = when {
                version <= 0 -> ""
                glesVersion < 3 -> "#version 100\n"
                version in 130..329 -> "#version 300 es\n"
                version == 330 -> "#version 310 es\n"
                version > 330 -> "#version 320 es\n"
                else -> "#version 100\n"
            }
        }
    }

    data class CUT3(
        val useDynamicBlend: Boolean = true,
        val blendMinContrastEdge: Float = 0.00f,
        val blendMaxContrastEdge: Float = 0.50f,
        val blendMinSharpness: Float = 0.0f,
        val blendMaxSharpness: Float = 0.75f,
        val staticSharpness: Float = 0.75f,
        val edgeUseFastLuma: Boolean = false,
        val softEdgesSharpening: Boolean = true,
        val softEdgesSharpeningAmount: Float = 1.0f,
        val hardEdgesSearchMaxError: Float = 0.25f,
        val hardEdgesSearchMaxDistance: Int = 4,
    ) : ShaderConfig
}

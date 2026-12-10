package com.nendo.argosy.libretro.shader

import com.swordfish.libretrodroid.ShaderConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GlslParserTest {
    @Test
    fun parsedStagesAdvertiseSensorsAndPreservePrecision() {
        for (precision in listOf("", "precision mediump float;")) {
            val parsed = GlslParser.parse(
                """
                    #version 130
                    #ifdef _HAS_SENSOR_UNIFORMS
                    uniform vec3 Accelerometer;
                    #endif
                    #if defined(VERTEX)
                    void main() { gl_Position = vec4(Accelerometer, 1.0); }
                    #elif defined(FRAGMENT)
                    $precision
                    void main() { gl_FragColor = vec4(Accelerometer, 1.0); }
                    #endif
                """.trimIndent()
            )
            for (source in listOf(parsed.vertex, parsed.fragment)) {
                assertTrue(source.contains("#define _HAS_SENSOR_UNIFORMS\n"))
                assertFalse(source.contains("#version"))
                assertTrue(source.indexOf("#define _HAS_SENSOR_UNIFORMS") < source.indexOf("#ifdef _HAS_SENSOR_UNIFORMS"))
            }
            assertTrue(parsed.fragment.contains(precision.ifEmpty { "precision highp float;" }))
            assertEquals(precision.isEmpty(), parsed.fragment.contains("precision highp float;"))
            assertFalse(parsed.vertex.contains("#ifdef GL_FRAGMENT_PRECISION_HIGH"))
        }
    }

    @Test
    fun `each stage compiles the whole file behind its stage define`() {
        val parsed = GlslParser.parse(SOURCE)

        assertTrue(parsed.vertex.startsWith("#define VERTEX\n#define PARAMETER_UNIFORM\n"))
        assertTrue(parsed.fragment.startsWith("#define FRAGMENT\n#define PARAMETER_UNIFORM\n"))
        for (source in listOf(parsed.vertex, parsed.fragment)) {
            assertTrue(source.contains("#if defined(VERTEX)"))
            assertTrue(source.contains("#elif defined(FRAGMENT)"))
            assertTrue(source.contains("uniform COMPAT_PRECISION float GRID;"))
            assertTrue(source.contains("#define _HAS_ORIGINALASPECT_UNIFORMS\n"))
        }
    }

    @Test
    fun `the version line is removed and reported`() {
        val parsed = GlslParser.parse(SOURCE)

        assertEquals(130, parsed.version)
        assertFalse(parsed.vertex.contains("#version"))
        assertEquals(0, GlslParser.parse(SOURCE.replace("#version 130\n", "")).version)
    }

    @Test
    fun `parameters stay runtime uniforms and their pragma lines are removed`() {
        val parsed = GlslParser.parse(SOURCE)

        assertFalse(parsed.fragment.contains("#pragma parameter"))
        assertFalse(parsed.fragment.contains("const float GRID"))
        assertEquals(listOf("GRID", "SPACING"), parsed.parameters.map { it.name })
        val grid = parsed.parameters[0]
        assertEquals("Grid strength", grid.description)
        assertEquals(0.5f, grid.initial)
        assertEquals(0.0f, grid.min)
        assertEquals(1.0f, grid.max)
        assertEquals(0.05f, grid.step)
    }

    @Test
    fun `a parameter without a step steps by a tenth of its range`() {
        val spacing = GlslParser.parse(SOURCE).parameters[1]

        assertEquals(-2.0f, spacing.min)
        assertEquals(2.0f, spacing.max)
        assertEquals(0.4f, spacing.step, 1e-6f)
    }

    @Test
    fun `every preset alias becomes an alias define in both stages`() {
        val parsed = GlslParser.parse(SOURCE, aliases = listOf("LinearizePass", "", "MaskPass"))

        for (source in listOf(parsed.vertex, parsed.fragment)) {
            assertTrue(source.contains("#define LinearizePass_ALIAS\n#define MaskPass_ALIAS\n"))
            assertFalse(source.contains("#define _ALIAS"))
            assertTrue(source.indexOf("MaskPass_ALIAS") < source.indexOf("#if defined(VERTEX)"))
        }
    }

    @Test
    fun `a file without stage markers is refused`() {
        assertThrows(IllegalArgumentException::class.java) { GlslParser.parse("void main() {}") }
    }

    @Test
    fun `includes are expanded relative to the including file`() {
        val files = mapOf(
            "crt/shaders/inc/common.inc" to "#include \"../../../shared/math.inc\"\nfloat common() { return 1.0; }",
            "shared/math.inc" to "float math() { return 2.0; }"
        )
        val source = "#include \"inc/common.inc\"\nvoid main() {}"

        val expanded = GlslParser.expandIncludes(source, "crt/shaders/pass.glsl", read = { files[it] })

        assertEquals("float math() { return 2.0; }\nfloat common() { return 1.0; }\nvoid main() {}", expanded)
        assertEquals(listOf("inc/common.inc"), GlslParser.includePaths(source))
        assertThrows(IllegalArgumentException::class.java) {
            GlslParser.expandIncludes("#include \"missing.inc\"", "a.glsl", read = { null })
        }
    }

    @Test
    fun `version directives follow the RetroArch GLES mapping`() {
        assertEquals("", ShaderConfig.Custom.versionDirective(0, 3))
        assertEquals("#version 100\n", ShaderConfig.Custom.versionDirective(120, 3))
        assertEquals("#version 300 es\n", ShaderConfig.Custom.versionDirective(130, 3))
        assertEquals("#version 300 es\n", ShaderConfig.Custom.versionDirective(329, 3))
        assertEquals("#version 310 es\n", ShaderConfig.Custom.versionDirective(330, 3))
        assertEquals("#version 320 es\n", ShaderConfig.Custom.versionDirective(450, 3))
        assertEquals("#version 100\n", ShaderConfig.Custom.versionDirective(130, 2))
    }

    private companion object {
        val SOURCE = """
            #version 130
            #pragma parameter GRID "Grid strength" 0.5 0.0 1.0 0.05
            #pragma parameter SPACING "Spacing" 0.0 -2.0 2.0
            #if defined(VERTEX)
            attribute vec4 VertexCoord;
            void main() { gl_Position = VertexCoord; }
            #elif defined(FRAGMENT)
            #ifdef PARAMETER_UNIFORM
            uniform COMPAT_PRECISION float GRID;
            #else
            #define GRID 0.5
            #endif
            void main() { gl_FragColor = vec4(GRID); }
            #endif
        """.trimIndent() + "\n"
    }
}

package com.nendo.argosy.libretro.shader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SlangPreprocessorTest {

    private val shader = """
        #version 450
        #pragma name Blur
        #pragma format R16G16B16A16_SFLOAT
        #pragma parameter STRENGTH "Strength" 0.5 0.0 1.0 0.05
        #include "common.inc"
        #pragma stage vertex
        void vertexMain() {}
        #pragma stage fragment
        void fragmentMain() {}
    """.trimIndent()

    private val files = mapOf(
        "shaders/blur.slang" to shader,
        "shaders/common.inc" to "layout(push_constant) uniform Push { float STRENGTH; } params;"
    )

    @Test
    fun `stages keep the shared part and only their own section`() {
        val stages = SlangPreprocessor.load("shaders/blur.slang") { files[it] }

        assertTrue(stages.vertex.startsWith("#version 450\n"))
        assertTrue(stages.vertex.contains("void vertexMain() {}"))
        assertFalse(stages.vertex.contains("void fragmentMain() {}"))
        assertTrue(stages.fragment.contains("void fragmentMain() {}"))
        assertFalse(stages.fragment.contains("void vertexMain() {}"))
        assertTrue(stages.vertex.contains("uniform Push { float STRENGTH; } params;"))
        assertTrue(stages.fragment.contains("uniform Push { float STRENGTH; } params;"))
    }

    @Test
    fun `stages drop name, format and stage pragmas but keep parameter pragmas`() {
        val stages = SlangPreprocessor.load("shaders/blur.slang") { files[it] }

        for (source in listOf(stages.vertex, stages.fragment)) {
            assertFalse(source.contains("#pragma name"))
            assertFalse(source.contains("#pragma format"))
            assertFalse(source.contains("#pragma stage"))
            assertTrue(source.contains("#pragma parameter STRENGTH"))
        }
    }

    @Test
    fun `the root file gets the line directive extension, feature defines and line markers`() {
        val lines = SlangPreprocessor.readShaderFile("shaders/blur.slang", { files[it] }, root = true, optional = false, depth = 0)!!

        assertEquals(
            listOf(
                "#version 450",
                "#extension GL_GOOGLE_cpp_style_line_directive : require",
                "#define _HAS_ORIGINALASPECT_UNIFORMS",
                "#define _HAS_FRAMETIME_UNIFORMS",
                "#line 2 \"blur.slang\"",
                "#pragma name Blur",
                "#line 3 \"blur.slang\""
            ),
            lines.take(7)
        )
        val includeStart = lines.indexOf("#line 1 \"common.inc\"")
        assertTrue(includeStart > 0)
        assertEquals("#define _HAS_FRAMETIME_UNIFORMS", lines[includeStart - 1])
        assertEquals("#line 5 \"blur.slang\"", lines[includeStart + 2])
    }

    @Test
    fun `includes resolve against the including file`() {
        val nested = mapOf(
            "a/main.slang" to "#version 450\n#include \"../lib/one.inc\"\nvoid main() {}",
            "lib/one.inc" to "#include \"two.inc\"\nfloat one;",
            "lib/two.inc" to "float two;"
        )

        val stages = SlangPreprocessor.load("a/main.slang") { nested[it] }

        assertTrue(stages.fragment.contains("float one;"))
        assertTrue(stages.fragment.contains("float two;"))
    }

    @Test
    fun `a missing optional include is skipped and a missing include fails`() {
        val optional = mapOf("main.slang" to "#version 450\n#pragma include_optional \"user.inc\"\nvoid main() {}")
        val required = mapOf("main.slang" to "#version 450\n#include \"user.inc\"\nvoid main() {}")

        assertTrue(SlangPreprocessor.load("main.slang") { optional[it] }.fragment.contains("void main() {}"))
        assertThrows(SlangPreprocessor.SlangException::class.java) {
            SlangPreprocessor.load("main.slang") { required[it] }
        }
    }

    @Test
    fun `a root slang file must start with a version line`() {
        val files = mapOf("main.slang" to "precision highp float;\n#version 450\nvoid main() {}")

        assertThrows(SlangPreprocessor.SlangException::class.java) {
            SlangPreprocessor.load("main.slang") { files[it] }
        }
    }

    @Test
    fun `carriage returns are removed`() {
        val files = mapOf("main.slang" to "#version 450\r\n#pragma stage fragment\r\nvoid main() {}\r\n")

        val stages = SlangPreprocessor.load("main.slang") { files[it] }

        assertFalse(stages.fragment.contains('\r'))
        assertTrue(stages.fragment.contains("void main() {}"))
    }

    @Test
    fun `meta reads name, format and parameters`() {
        val meta = SlangPreprocessor.load("shaders/blur.slang") { files[it] }.meta

        assertEquals("Blur", meta.name)
        assertEquals("R16G16B16A16_SFLOAT", meta.format)
        assertEquals(listOf(SlangPreprocessor.Parameter("STRENGTH", "Strength", 0.5f, 0.0f, 1.0f, 0.05f)), meta.parameters)
    }

    @Test
    fun `a parameter without a step defaults to a tenth of its range`() {
        val meta = SlangPreprocessor.parseMeta(listOf("#pragma parameter GAIN \"Gain\" 1.0 0.0 2.0"))

        assertEquals(0.2f, meta.parameters.single().step, 1e-6f)
    }

    @Test
    fun `an identical duplicate parameter is kept once and a different one fails`() {
        val line = "#pragma parameter GAIN \"Gain\" 1.0 0.0 2.0 0.1"

        assertEquals(1, SlangPreprocessor.parseMeta(listOf(line, line)).parameters.size)
        assertThrows(SlangPreprocessor.SlangException::class.java) {
            SlangPreprocessor.parseMeta(listOf(line, "#pragma parameter GAIN \"Gain\" 0.5 0.0 2.0 0.1"))
        }
    }

    @Test
    fun `an invalid parameter line, an unknown format and a second name fail`() {
        assertThrows(SlangPreprocessor.SlangException::class.java) {
            SlangPreprocessor.parseMeta(listOf("#pragma parameter GAIN Gain 1.0"))
        }
        assertThrows(SlangPreprocessor.SlangException::class.java) {
            SlangPreprocessor.parseMeta(listOf("#pragma format R9G9B9_WHATEVER"))
        }
        assertThrows(SlangPreprocessor.SlangException::class.java) {
            SlangPreprocessor.parseMeta(listOf("#pragma name One", "#pragma name Two"))
        }
    }

    @Test
    fun `includes lists required and optional targets`() {
        val source = "#include \"a.inc\"\n#pragma include_optional \"b.inc\"\n  #include \"indented.inc\""

        assertEquals(listOf("a.inc" to false, "b.inc" to true), SlangPreprocessor.includes(source))
    }
}

package com.nendo.argosy.libretro.shader

import com.swordfish.libretrodroid.ShaderConfig
import com.swordfish.libretrodroid.ShaderConfig.Custom.CompiledSlang
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class SlangCompileCacheTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val input = SlangPassInput(
        vertex = "#version 450\nvoid main() {}",
        fragment = "#version 450\nvoid main() {}",
        format = "R16G16B16A16_SFLOAT",
        passNumber = 1,
        aliases = listOf("First", ""),
        textureNames = listOf("Mask"),
        parameterNames = listOf("GAIN"),
        glslVersion = 320
    )

    private fun cache(directory: File, version: String = "v1", compile: (SlangPassInput) -> ByteArray?) =
        SlangCompileCache(directory, version, compile = compile)

    @Test
    fun `a miss compiles and stores, the next lookup hits without compiling`() = runBlocking<Unit> {
        val directory = File(tempFolder.root, "compiled")
        val compiles = AtomicInteger()
        val cache = cache(directory) { compiles.incrementAndGet(); byteArrayOf(1, 2, 3) }

        val first = cache.get(input)
        val second = cache.get(input)

        assertFalse(first.hit)
        assertTrue(second.hit)
        assertArrayEquals(byteArrayOf(1, 2, 3), second.artifact)
        assertEquals(1, compiles.get())
    }

    @Test
    fun `a new cache over the same folder hits what an earlier one stored`() = runBlocking<Unit> {
        val directory = File(tempFolder.root, "compiled")
        cache(directory) { byteArrayOf(7) }.get(input)

        val relaunched = cache(directory) { throw AssertionError("compiled despite a cached artifact") }.get(input)

        assertTrue(relaunched.hit)
        assertArrayEquals(byteArrayOf(7), relaunched.artifact)
    }

    @Test
    fun `cached only reports a miss without compiling`() = runBlocking<Unit> {
        val lookup = cache(File(tempFolder.root, "compiled")) { throw AssertionError("compiled") }.get(input, cachedOnly = true)

        assertFalse(lookup.hit)
        assertNull(lookup.artifact)
    }

    @Test
    fun `a failed compile stores nothing`() = runBlocking<Unit> {
        val directory = File(tempFolder.root, "compiled")
        cache(directory) { null }.get(input)

        val retry = cache(directory) { byteArrayOf(9) }.get(input)

        assertFalse(retry.hit)
        assertArrayEquals(byteArrayOf(9), retry.artifact)
    }

    @Test
    fun `a new compiler version empties the folder and misses`() = runBlocking<Unit> {
        val directory = File(tempFolder.root, "compiled")
        cache(directory, version = "v1") { byteArrayOf(1) }.get(input)
        val stale = File(directory, "orphan.bin").apply { writeBytes(byteArrayOf(5)) }

        val compiles = AtomicInteger()
        val upgraded = cache(directory, version = "v2") { compiles.incrementAndGet(); byteArrayOf(2) }.get(input)

        assertFalse(upgraded.hit)
        assertEquals(1, compiles.get())
        assertFalse(stale.exists())
        assertEquals("v2", File(directory, SlangCompileCache.VERSION_FILE).readText())
    }

    @Test
    fun `the key changes with every input and the compiler version`() {
        val cache = cache(File(tempFolder.root, "compiled")) { null }
        val base = cache.key(input)

        val variants = listOf(
            input.copy(vertex = input.vertex + " "),
            input.copy(fragment = input.fragment + " "),
            input.copy(format = ""),
            input.copy(passNumber = 2),
            input.copy(aliases = listOf("Other", "")),
            input.copy(textureNames = emptyList()),
            input.copy(parameterNames = listOf("LEVEL")),
            input.copy(glslVersion = 300)
        )
        for (variant in variants) assertNotEquals(base, cache.key(variant))
        assertNotEquals(base, cache(File(tempFolder.root, "other"), version = "v2") { null }.key(input))
        assertEquals(base, cache.key(input.copy()))
        assertEquals(64, base.length)
    }

    @Test
    fun `field boundaries are part of the key`() {
        val cache = cache(File(tempFolder.root, "compiled")) { null }

        assertNotEquals(
            cache.key(input.copy(aliases = listOf("ab", "c"))),
            cache.key(input.copy(aliases = listOf("a", "bc")))
        )
    }

    @Test
    fun `the chain compiler fills slang passes and leaves glsl passes alone`() = runBlocking<Unit> {
        val glsl = ShaderConfig.Custom.ShaderPass(vertex = "v", fragment = "f")
        val slang = ShaderConfig.Custom.ShaderPass(vertex = "sv", fragment = "sf", slang = true, alias = "Blur")
        val seen = Collections.synchronizedList(mutableListOf<SlangPassInput>())
        val compiler = SlangChainCompiler(cache(File(tempFolder.root, "compiled")) { seen += it; byteArrayOf(4) }) { 310 }

        val compiled = compiler.compile(ShaderConfig.Custom(listOf(glsl, slang))) as ShaderConfig.Custom

        assertSame(glsl, compiled.passes[0])
        assertEquals(CompiledSlang(byteArrayOf(4)), compiled.passes[1].compiled)
        assertEquals(listOf(1), seen.map { it.passNumber })
        assertEquals(listOf("", "Blur"), seen.single().aliases)
        assertEquals(310, seen.single().glslVersion)
    }

    @Test
    fun `the chain compiler fails the whole chain when a pass does not compile or is not cached`() = runBlocking<Unit> {
        val slang = ShaderConfig.Custom.ShaderPass(vertex = "sv", fragment = "sf", slang = true)
        val config = ShaderConfig.Custom(listOf(slang))

        assertNull(SlangChainCompiler(cache(File(tempFolder.root, "a")) { null }) { 300 }.compile(config))
        assertNull(SlangChainCompiler(cache(File(tempFolder.root, "b")) { byteArrayOf(1) }) { 300 }.compile(config, cachedOnly = true))
        assertSame(ShaderConfig.Default, SlangChainCompiler(cache(File(tempFolder.root, "c")) { null }) { 300 }.compile(ShaderConfig.Default))
    }

    @Test
    fun `the reporting compile names the first pass that did not compile`() = runBlocking<Unit> {
        val good = ShaderConfig.Custom.ShaderPass(vertex = "gv", fragment = "gf", slang = true)
        val bad = ShaderConfig.Custom.ShaderPass(vertex = "bv", fragment = "bf", slang = true)
        val config = ShaderConfig.Custom(listOf(good, bad, good))
        val compiler = SlangChainCompiler(cache(File(tempFolder.root, "r")) { if (it.vertex == "bv") null else byteArrayOf(2) }) { 300 }

        assertEquals(SlangCompileOutcome.Failed(1), compiler.compileReporting(config))
        assertEquals(
            SlangCompileOutcome.NotCached,
            SlangChainCompiler(cache(File(tempFolder.root, "n")) { byteArrayOf(1) }) { 300 }.compileReporting(config, cachedOnly = true)
        )
    }

    @Test
    fun `two concurrent compiles of the same chain compile each pass once`() = runBlocking<Unit> {
        val directory = File(tempFolder.root, "compiled")
        val passes = (0 until 3).map { index ->
            ShaderConfig.Custom.ShaderPass(vertex = "v$index", fragment = "f$index", slang = true)
        }
        val config = ShaderConfig.Custom(passes)
        val compiles = ConcurrentHashMap<Int, AtomicInteger>()
        val slowCompile: (SlangPassInput) -> ByteArray? = { pass ->
            compiles.getOrPut(pass.passNumber) { AtomicInteger() }.incrementAndGet()
            Thread.sleep(COMPILE_MILLIS)
            byteArrayOf(pass.passNumber.toByte())
        }
        val editor = SlangChainCompiler(cache(directory, compile = slowCompile)) { 320 }
        val preview = SlangChainCompiler(cache(directory, compile = slowCompile)) { 320 }

        val first = async(Dispatchers.IO) { editor.compile(config) }
        val second = async(Dispatchers.IO) { preview.compile(config) }

        assertEquals(first.await(), second.await())
        assertNotNull(first.await())
        assertEquals(mapOf(0 to 1, 1 to 1, 2 to 1), compiles.mapValues { it.value.get() })
    }

    @Test
    fun `the custom shader loader reads nothing on the calling thread`() = runBlocking<Unit> {
        val io = Executors.newSingleThreadExecutor { Thread(it, IO_THREAD) }.asCoroutineDispatcher()
        val callingThread = threadName()
        val chainThreads = Collections.synchronizedList(mutableListOf<String>())
        val resolveThreads = Collections.synchronizedList(mutableListOf<String>())
        val delivered = CompletableDeferred<Pair<ShaderConfig, String>>()
        val loader = CustomShaderLoader(
            scope = this,
            ioDispatcher = io,
            resolve = { resolveThreads += threadName(); ShaderConfig.CRT },
            onReady = { delivered.complete(it to threadName()) }
        )

        loader.request { chainThreads += threadName(); ShaderChainConfig() }
        val (config, deliveredOn) = withTimeout(TIMEOUT_MILLIS) { delivered.await() }
        io.close()

        assertSame(ShaderConfig.CRT, config)
        assertEquals(listOf(IO_THREAD), chainThreads)
        assertEquals(listOf(IO_THREAD), resolveThreads)
        assertEquals(callingThread, deliveredOn)
    }

    @Test
    fun `a chain that does not resolve is never delivered`() = runBlocking<Unit> {
        var delivered = false
        val loader = CustomShaderLoader(this, Dispatchers.IO, resolve = { null }, onReady = { delivered = true })

        loader.request { ShaderChainConfig() }
        coroutineContext[Job]?.children?.forEach { it.join() }

        assertFalse(delivered)
    }

    private companion object {
        const val COMPILE_MILLIS = 50L
        const val TIMEOUT_MILLIS = 5_000L
        const val IO_THREAD = "fake-io"

        fun threadName(): String = Thread.currentThread().name.substringBefore(" @coroutine#")
    }
}

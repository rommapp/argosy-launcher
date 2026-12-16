package com.nendo.argosy.libretro.shader

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Compiled slang pass artifacts under [directory], keyed per [SlangPassInput] and [compilerVersion].
 * Each artifact compiles once per process; concurrent callers await that one compile in [compileScope].
 */
class SlangCompileCache(
    private val directory: File,
    private val compilerVersion: String,
    private val compileScope: CoroutineScope = SHARED_COMPILE_SCOPE,
    private val compile: (SlangPassInput) -> ByteArray?
) {

    /**
     * [artifact] is the compiled pass, or null when it did not compile, or when only the cache was
     * asked and it had none; [hit] is whether it came from disk without waiting on a compile.
     */
    class Lookup(val artifact: ByteArray?, val hit: Boolean)

    @Volatile
    private var prepared = false

    /**
     * Reads and writes files; call from an I/O dispatcher.
     */
    suspend fun get(input: SlangPassInput, cachedOnly: Boolean = false): Lookup {
        prepare()
        val file = File(directory, "${key(input)}$ARTIFACT_SUFFIX")
        readArtifact(file)?.let { return Lookup(it, hit = true) }
        if (cachedOnly) return Lookup(null, hit = false)
        return Lookup(inFlightCompile(file, input).await(), hit = false)
    }

    private fun inFlightCompile(file: File, input: SlangPassInput): Deferred<ByteArray?> {
        val flightKey = file.path
        IN_FLIGHT[flightKey]?.let { return it }
        lateinit var self: Deferred<ByteArray?>
        val candidate = compileScope.async(start = CoroutineStart.LAZY) {
            try {
                readArtifact(file) ?: compile(input)?.also { writeArtifact(file, it) }
            } finally {
                IN_FLIGHT.remove(flightKey, self)
            }
        }
        self = candidate
        val winner = IN_FLIGHT.putIfAbsent(flightKey, candidate) ?: candidate
        if (winner !== candidate) candidate.cancel()
        winner.start()
        return winner
    }

    /**
     * The cache file name stem for [input]: SHA-256, in hex, over the compiler version and every
     * input field, each length-prefixed.
     */
    fun key(input: SlangPassInput): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val fields = listOf(compilerVersion, input.glslVersion.toString(), input.format, input.passNumber.toString()) +
            listOf(input.aliases.size.toString()) + input.aliases +
            listOf(input.textureNames.size.toString()) + input.textureNames +
            listOf(input.parameterNames.size.toString()) + input.parameterNames +
            listOf(input.vertex, input.fragment)
        for (field in fields) {
            val bytes = field.toByteArray(Charsets.UTF_8)
            digest.update(bytes.size.toString().toByteArray(Charsets.UTF_8))
            digest.update(SEPARATOR)
            digest.update(bytes)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun prepare() {
        if (prepared) return
        synchronized(this) {
            if (prepared) return
            val marker = File(directory, VERSION_FILE)
            val stored = runCatching { marker.takeIf { it.isFile }?.readText() }.getOrNull()
            if (stored != compilerVersion) {
                directory.deleteRecursively()
                directory.mkdirs()
                runCatching { marker.writeText(compilerVersion) }
            }
            prepared = true
        }
    }

    private fun readArtifact(file: File): ByteArray? =
        runCatching { file.takeIf { it.isFile }?.readBytes()?.takeIf { it.isNotEmpty() } }.getOrNull()

    private fun writeArtifact(file: File, artifact: ByteArray) {
        runCatching {
            directory.mkdirs()
            val staging = File(directory, file.name + STAGING_SUFFIX)
            staging.writeBytes(artifact)
            if (!staging.renameTo(file)) staging.delete()
        }
    }

    companion object {
        const val VERSION_FILE = "compiler-version"
        private val SHARED_COMPILE_SCOPE = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val IN_FLIGHT = ConcurrentHashMap<String, Deferred<ByteArray?>>()
        private const val ARTIFACT_SUFFIX = ".bin"
        private const val STAGING_SUFFIX = ".tmp"
        private val SEPARATOR = byteArrayOf(0)
    }
}

/**
 * Everything one slang pass compiles from: its preprocessed stage sources, its framebuffer format,
 * its index in the chain, every pass alias of the chain, its lookup texture names and parameter
 * names in order, and the GLSL ES version to emit.
 */
data class SlangPassInput(
    val vertex: String,
    val fragment: String,
    val format: String,
    val passNumber: Int,
    val aliases: List<String>,
    val textureNames: List<String>,
    val parameterNames: List<String>,
    val glslVersion: Int
)

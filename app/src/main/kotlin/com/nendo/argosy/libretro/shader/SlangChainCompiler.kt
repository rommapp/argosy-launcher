package com.nendo.argosy.libretro.shader

import android.util.Log
import com.swordfish.libretrodroid.ShaderConfig
import com.swordfish.libretrodroid.ShaderConfig.Custom.CompiledSlang

/**
 * Gives every slang pass of a chain its compiled artifact, from [cache] or by compiling it, so the
 * GL thread only links. Reads files and compiles on the calling dispatcher; call it on an I/O one.
 */
class SlangChainCompiler(
    private val cache: SlangCompileCache,
    private val glslVersion: () -> Int
) {

    /**
     * [config] with every slang pass compiled; anything other than a custom chain with slang passes
     * comes back unchanged. Null when a pass does not compile, or with [cachedOnly] when a pass has
     * no cached artifact.
     */
    suspend fun compile(config: ShaderConfig, cachedOnly: Boolean = false): ShaderConfig? =
        (compileReporting(config, cachedOnly) as? SlangCompileOutcome.Compiled)?.config

    /**
     * As [compile], but says which pass stopped it: [SlangCompileOutcome.Failed] names the first
     * pass that did not compile, and [SlangCompileOutcome.NotCached] is a [cachedOnly] miss.
     */
    suspend fun compileReporting(config: ShaderConfig, cachedOnly: Boolean = false): SlangCompileOutcome {
        if (config !is ShaderConfig.Custom) return SlangCompileOutcome.Compiled(config)
        if (config.passes.none { it.slang && it.compiled == null }) return SlangCompileOutcome.Compiled(config)

        val started = System.nanoTime()
        val version = glslVersion()
        val aliases = config.passes.map { it.alias }
        var hits = 0
        var misses = 0

        val passes = config.passes.mapIndexed { index, pass ->
            if (!pass.slang || pass.compiled != null) return@mapIndexed pass
            val input = SlangPassInput(
                vertex = pass.vertex,
                fragment = pass.fragment,
                format = pass.format,
                passNumber = index,
                aliases = aliases,
                textureNames = pass.textures.mapNotNull { config.textures.getOrNull(it)?.name },
                parameterNames = pass.parameters.keys.toList(),
                glslVersion = version
            )
            val lookup = cache.get(input, cachedOnly)
            if (lookup.hit) hits++ else misses++
            val artifact = lookup.artifact
            if (artifact == null) {
                if (cachedOnly) {
                    Log.i(TAG, "[Slang] pass $index is not cached yet")
                    return SlangCompileOutcome.NotCached
                }
                Log.e(TAG, "[Slang] pass $index did not compile, see the [Slang] native errors above")
                return SlangCompileOutcome.Failed(index)
            }
            pass.copy(compiled = CompiledSlang(artifact))
        }

        val elapsedMs = (System.nanoTime() - started) / NANOS_PER_MILLI
        Log.i(TAG, "[Slang] compiled ${hits + misses} passes in $elapsedMs ms ($hits cache hits, $misses misses)")
        return SlangCompileOutcome.Compiled(config.copy(passes = passes))
    }

    private companion object {
        const val TAG = "SlangChainCompiler"
        const val NANOS_PER_MILLI = 1_000_000L
    }
}

sealed interface SlangCompileOutcome {
    data class Compiled(val config: ShaderConfig) : SlangCompileOutcome
    data class Failed(val passIndex: Int) : SlangCompileOutcome
    data object NotCached : SlangCompileOutcome
}

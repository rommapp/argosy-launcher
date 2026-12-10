package com.nendo.argosy.libretro.shader

import android.util.Log
import com.swordfish.libretrodroid.ShaderConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Turns a custom shader chain into a renderer config on [ioDispatcher] and hands it to [onReady] in
 * [scope], so the caller's thread never reads presets, the compile cache or the GL version. A newer
 * request replaces an older one still running; a chain that does not resolve leaves the current
 * shader in place.
 */
class CustomShaderLoader(
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val resolve: suspend (ShaderChainConfig) -> ShaderConfig?,
    private val onReady: (ShaderConfig) -> Unit
) {
    private var job: Job? = null

    /**
     * Resolves the chain [chain] returns, itself evaluated on [ioDispatcher].
     */
    fun request(chain: suspend () -> ShaderChainConfig) {
        job?.cancel()
        job = scope.launch {
            val config = withContext(ioDispatcher) { resolve(chain()) }
            if (config == null) {
                Log.w(TAG, "[Slang] custom chain did not compile, keeping the current shader")
                return@launch
            }
            onReady(config)
        }
    }

    private companion object {
        const val TAG = "CustomShaderLoader"
    }
}

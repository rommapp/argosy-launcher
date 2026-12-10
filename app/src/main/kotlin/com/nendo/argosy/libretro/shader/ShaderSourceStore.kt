package com.nendo.argosy.libretro.shader

/**
 * The user-added shader sources, persisted as the JSON [ShaderSource.listToJson] writes through
 * [read] and [write], which wrap the builtin emulator preference key.
 */
class ShaderSourceStore(
    private val read: suspend () -> String,
    private val write: suspend (String) -> Unit
) {
    suspend fun load(): List<ShaderSource> = ShaderSource.listFromJson(read()).filterNot { it.isLibretro }

    suspend fun save(sources: List<ShaderSource>) {
        write(ShaderSource.listToJson(sources.filterNot { it.isLibretro }.distinctBy { it.key }))
    }
}

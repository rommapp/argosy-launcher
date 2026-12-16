package com.nendo.argosy.libretro.shader

/**
 * Where the shader chain preview stands. [NO_SOURCE] has no frame to shade; [FAILED] had a frame
 * but no pass of the chain loaded or compiled.
 */
enum class ShaderPreviewState { RENDERING, READY, FAILED, NO_SOURCE }

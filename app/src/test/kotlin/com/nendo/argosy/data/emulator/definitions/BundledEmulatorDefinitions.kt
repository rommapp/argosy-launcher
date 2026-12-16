package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.emulator.CustomEmulatorOverlay
import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorDefinitionLayer
import java.io.File

/**
 * The bundled trusted emulator definitions, read from the asset the app ships, so a JVM test
 * sees the same built-ins as a device after the startup load.
 */
object BundledEmulatorDefinitions {

    val file: File = listOf(
        File("src/main/assets/${TrustedDefinitionStore.ASSET_NAME}"),
        File("app/src/main/assets/${TrustedDefinitionStore.ASSET_NAME}")
    ).first { it.isFile }

    fun text(): String = file.readText()

    fun result(): DefinitionLoadResult = TrustedDefinitionStore.loadBundled(text())

    fun layer(): EmulatorDefinitionLayer = CustomEmulatorOverlayBuilder.buildLayer(result(), DefinitionTier.Trusted)

    fun publish(): EmulatorDefinitionLayer =
        layer().also { CustomEmulatorOverlays.publish(CustomEmulatorOverlay(it, EmulatorDefinitionLayer.EMPTY)) }
}

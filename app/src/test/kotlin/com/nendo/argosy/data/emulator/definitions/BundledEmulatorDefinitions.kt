package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.emulator.CustomEmulatorOverlay
import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorDefinitionLayer
import java.io.File

/**
 * The bundled trusted emulator definitions and save rules, read from the assets the app ships, so
 * a JVM test sees the same built-ins as a device after the startup load.
 */
object BundledEmulatorDefinitions {

    fun text(file: TrustedFile = TrustedFile.EMULATORS): String = listOf(
        File("src/main/assets/${file.assetName}"),
        File("app/src/main/assets/${file.assetName}")
    ).first { it.isFile }.readText()

    fun result(): DefinitionLoadResult =
        TrustedDefinitionStore.loadBundled(text(), text(TrustedFile.SAVE_RULES))

    fun layer(): EmulatorDefinitionLayer = CustomEmulatorOverlayBuilder.buildLayer(result(), DefinitionTier.Trusted)

    fun publish(): EmulatorDefinitionLayer =
        layer().also { CustomEmulatorOverlays.publish(CustomEmulatorOverlay(it, EmulatorDefinitionLayer.EMPTY)) }
}

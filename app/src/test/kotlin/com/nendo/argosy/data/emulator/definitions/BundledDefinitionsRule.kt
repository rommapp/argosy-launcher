package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import org.junit.rules.ExternalResource

/**
 * Publishes the bundled emulator definitions and save rules around each test, as the app does at
 * startup.
 */
class BundledDefinitionsRule : ExternalResource() {

    override fun before() {
        BundledEmulatorDefinitions.publish()
    }

    override fun after() {
        CustomEmulatorOverlays.clear()
    }
}

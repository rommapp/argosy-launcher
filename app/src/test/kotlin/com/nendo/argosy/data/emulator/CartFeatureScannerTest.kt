package com.nendo.argosy.data.emulator

import io.mockk.mockk
import org.junit.Assert.assertTrue
import org.junit.Test

class CartFeatureScannerTest {

    private val scanner = CartFeatureScanner(
        gameDao = mockk(relaxed = true),
        titleIdExtractor = mockk(relaxed = true),
        baseRomFileResolver = mockk(relaxed = true)
    )

    @Test
    fun `GBA carts are scanned for save features`() {
        assertTrue("gba" in CartFeatureScanner.CART_FEATURE_PLATFORMS)
        assertTrue(scanner.appliesTo("gba"))
    }
}

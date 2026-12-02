package com.nendo.argosy.ui.common

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class CoverGlowSeedsTest {

    private val held = listOf(Color(0xFFD03020), Color(0xFF20A0A0))
    private val sampled = Color(0xFF2040D0) to Color(0xFFE08020)

    @Test
    fun sampledGameReplacesHeldColours() {
        assertEquals(sampled.toList(), nextCoverGlowSeeds(held, gradient = sampled, hasCover = true))
    }

    @Test
    fun sampledColoursWinEvenWithoutACoverPath() {
        assertEquals(sampled.toList(), nextCoverGlowSeeds(held, gradient = sampled, hasCover = false))
    }

    @Test
    fun coverStillSamplingKeepsHeldColours() {
        assertEquals(held, nextCoverGlowSeeds(held, gradient = null, hasCover = true))
    }

    @Test
    fun gameWithoutCoverFallsBackToTheme() {
        assertEquals(emptyList<Color>(), nextCoverGlowSeeds(held, gradient = null, hasCover = false))
    }
}

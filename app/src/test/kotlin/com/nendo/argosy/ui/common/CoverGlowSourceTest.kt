package com.nendo.argosy.ui.common

import androidx.compose.ui.graphics.Color
import com.nendo.argosy.ui.screens.common.GradientExtractionDelegate
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test

class CoverGlowSourceTest {

    private val red = Color(0xFFD03020) to Color(0xFFE08020)
    private val blue = Color(0xFF2040D0) to Color(0xFF20A0A0)
    private val gradients = MutableStateFlow(mapOf(1L to red, 2L to blue))
    private val source = CoverGlowSource(
        mockk<GradientExtractionDelegate>(relaxed = true).also {
            every { it.gradients } returns gradients
            every { it.hasGradient(any()) } returns true
        }
    )
    private val library = Any()
    private val details = Any()

    private fun awaitSeeds(expected: List<Color>) = runBlocking {
        withTimeout(SETTLE_MS) { source.seeds.first { it == expected } }
        Unit
    }

    @Test
    fun `a screen that leaves gives the glow back to the theme colour`() {
        source.focus(library, 1L, "/cover")
        awaitSeeds(red.toList())

        source.release(library)
        awaitSeeds(emptyList())
    }

    @Test
    fun `no game is focused once the screen showing it leaves`() = runBlocking {
        source.focus(library, 1L, "/cover")
        withTimeout(SETTLE_MS) { source.focusedGame.first { it == 1L } }

        source.release(library)
        withTimeout(SETTLE_MS) { source.focusedGame.first { it == null } }
        Unit
    }

    @Test
    fun `a screen that leaves gives the glow back to the screen still open`() {
        source.focus(library, 1L, "/cover")
        source.focus(details, 2L, "/cover")
        awaitSeeds(blue.toList())

        source.release(details)
        awaitSeeds(red.toList())
    }

    @Test
    fun `an old screen leaving late does not take the new screen's colours`() {
        source.focus(library, 1L, "/cover")
        source.focus(details, 2L, "/cover")
        source.release(library)
        awaitSeeds(blue.toList())

        source.release(details)
        awaitSeeds(emptyList())
    }

    @Test
    fun `moving focus on one screen holds a single entry for it`() {
        source.focus(library, 1L, "/cover")
        source.focus(library, 2L, "/cover")
        awaitSeeds(blue.toList())

        source.release(library)
        awaitSeeds(emptyList())
    }

    private companion object {
        const val SETTLE_MS = 5_000L
    }
}

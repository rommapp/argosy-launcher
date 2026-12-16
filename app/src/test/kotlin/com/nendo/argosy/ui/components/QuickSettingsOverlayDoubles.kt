package com.nendo.argosy.ui.components

import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.ResolvedOverlayLayout
import com.nendo.argosy.data.repository.GameOverlayLayoutRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf

internal fun overlayLayoutsOf(layout: GameOverlayLayout = GameOverlayLayout()): GameOverlayLayoutRepository =
    mockk(relaxed = true) {
        every { resolved(any()) } returns flowOf(ResolvedOverlayLayout(layout))
        every { universal } returns flowOf(layout)
    }

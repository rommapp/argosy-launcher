package com.nendo.argosy.ui.screens.setup.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.nendo.argosy.ui.theme.reducedMotion
import kotlinx.coroutines.flow.Flow

private const val SCROLL_FRACTION = 0.5f

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.scrolledToWhen(focused: Boolean): Modifier {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(focused) {
        if (focused) requester.bringIntoView()
    }
    return bringIntoViewRequester(requester)
}

@Composable
internal fun ScrollBySteps(scroll: ScrollState, steps: Flow<Int>) {
    val reduced = reducedMotion()
    LaunchedEffect(scroll, steps, reduced) {
        steps.collect { direction ->
            val distance = scroll.viewportSize * SCROLL_FRACTION * direction
            if (reduced) scroll.scrollBy(distance) else scroll.animateScrollBy(distance)
        }
    }
}

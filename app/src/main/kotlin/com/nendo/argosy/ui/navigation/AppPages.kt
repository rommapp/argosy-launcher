package com.nendo.argosy.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.nendo.argosy.ui.DrawerItem
import kotlinx.coroutines.flow.StateFlow

/**
 * The drawer's pages in drawer order, for a screen that draws its own way to them.
 */
data class AppPages(
    val items: List<DrawerItem> = emptyList(),
    val open: (route: String) -> Unit = {},
    val openQuickPanel: () -> Unit = {}
)

val LocalAppPages = staticCompositionLocalOf { AppPages() }

@Composable
fun rememberAppPages(
    availability: StateFlow<NavAvailability>,
    open: (route: String) -> Unit,
    openQuickPanel: () -> Unit
): AppPages {
    val available by availability.collectAsState()
    return remember(available, open, openQuickPanel) { AppPages(available.pages(), open, openQuickPanel) }
}

package com.nendo.argosy.ui.navigation

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Opens the pattern editor at the route it is given.
 */
val LocalOpenPatternEditor = staticCompositionLocalOf<(String) -> Unit> { {} }

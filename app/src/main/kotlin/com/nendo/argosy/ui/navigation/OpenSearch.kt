package com.nendo.argosy.ui.navigation

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Opens the game search with the query it is given, or with an empty field for null.
 */
val LocalOpenSearch = staticCompositionLocalOf<(String?) -> Unit> { {} }

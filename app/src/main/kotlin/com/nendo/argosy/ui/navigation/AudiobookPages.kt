package com.nendo.argosy.ui.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.nendo.argosy.ui.screens.audiobooks.BookKey
import com.nendo.argosy.ui.screens.audiobooks.BooksScreen
import com.nendo.argosy.ui.screens.audiobooks.page.BookPageScreen

internal fun NavGraphBuilder.audiobookPages(navController: NavHostController, onLeave: () -> Unit) {
    composable(Screen.Audiobooks.route) {
        BooksScreen(
            onBack = onLeave,
            onOpenBook = { navController.navigate(Screen.Audiobook.createRoute(it.serverId, it.itemId)) }
        )
    }
    composable(
        route = Screen.Audiobook.route,
        arguments = listOf(
            navArgument(Screen.Audiobook.ARG_SERVER_ID) { type = NavType.StringType },
            navArgument(Screen.Audiobook.ARG_ITEM_ID) { type = NavType.StringType }
        )
    ) { entry ->
        val serverId = entry.arguments?.getString(Screen.Audiobook.ARG_SERVER_ID) ?: return@composable
        val itemId = entry.arguments?.getString(Screen.Audiobook.ARG_ITEM_ID) ?: return@composable
        BookPageScreen(
            book = BookKey(serverId, itemId),
            onBack = { if (!navController.popBackStack()) onLeave() }
        )
    }
}

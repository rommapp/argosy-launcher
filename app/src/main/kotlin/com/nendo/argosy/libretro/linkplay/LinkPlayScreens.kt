package com.nendo.argosy.libretro.linkplay

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/**
 * The link match screens that are open, each until its save is settled.
 */
@Singleton
class LinkPlayScreens @Inject constructor() {
    private val open = MutableStateFlow<Map<Any, () -> Unit>>(emptyMap())

    fun opened(screen: Any, close: () -> Unit) = open.update { it + (screen to close) }

    fun settled(screen: Any) = open.update { it - screen }

    /**
     * Leaves every match still open. False when one didn't settle in time.
     */
    suspend fun closeAll(): Boolean {
        open.value.values.forEach { it() }
        return withTimeoutOrNull(CLOSE_LIMIT) { open.first { it.isEmpty() } } != null
    }

    private companion object {
        val CLOSE_LIMIT = 20.seconds
    }
}

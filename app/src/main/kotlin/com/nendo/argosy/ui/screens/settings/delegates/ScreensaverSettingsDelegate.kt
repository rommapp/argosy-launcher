package com.nendo.argosy.ui.screens.settings.delegates

import com.nendo.argosy.data.local.entity.CollectionType
import com.nendo.argosy.data.preferences.ScreensaverPreferencesRepository
import com.nendo.argosy.data.repository.CollectionRepository
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.domain.model.ScreensaverSettings
import com.nendo.argosy.ui.screensaver.ScreensaverScene
import com.nendo.argosy.ui.screensaver.ScreensaverSlides
import com.nendo.argosy.ui.theme.PixelLook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ScreensaverPlatform(val slug: String, val name: String)

data class ScreensaverCollection(val id: Long?, val name: String)

/**
 * The Screensaver page. [matches] is how many games it can show, or null while that is counted, and
 * [scene] is what its preview draws.
 */
data class ScreensaverPageState(
    val settings: ScreensaverSettings = ScreensaverSettings(),
    val platforms: List<ScreensaverPlatform> = emptyList(),
    val collections: List<ScreensaverCollection> = listOf(NO_COLLECTION),
    val matches: Int? = null,
    val scene: ScreensaverScene? = null
) {
    val collection: ScreensaverCollection get() = collections.firstOrNull { it.id == settings.collectionId } ?: NO_COLLECTION

    companion object {
        val NO_COLLECTION = ScreensaverCollection(id = null, name = "")
    }
}

class ScreensaverSettingsDelegate @Inject constructor(
    private val preferences: ScreensaverPreferencesRepository,
    private val slides: ScreensaverSlides,
    private val platforms: PlatformRepository,
    private val collections: CollectionRepository
) {
    private val _state = MutableStateFlow(ScreensaverPageState())
    val state: StateFlow<ScreensaverPageState> = _state.asStateFlow()

    fun start(scope: CoroutineScope) {
        scope.launch { preferences.settings.collect { settings -> _state.update { it.copy(settings = settings) } } }
    }

    fun change(scope: CoroutineScope, change: ScreensaverSettings.() -> ScreensaverSettings) {
        scope.launch { preferences.update { it.change() } }
    }

    /**
     * Fills the page's lists and runs its preview for as long as the page is open.
     */
    suspend fun runPage() {
        val offered = platforms.getPlatformsWithGames().map { ScreensaverPlatform(it.slug, it.name) }.distinctBy { it.slug }
        val own = collections.getAllByType(CollectionType.REGULAR).map { ScreensaverCollection(it.id, it.name) }
        _state.update { it.copy(platforms = offered, collections = listOf(ScreensaverPageState.NO_COLLECTION) + own) }
        preferences.settings.collectLatest { settings ->
            _state.update { it.copy(matches = null) }
            val count = slides.matching(settings).size
            _state.update { state -> state.copy(matches = count, scene = state.scene.takeIf { count > 0 }) }
            slides.scenes(settings, PixelLook.isOn).collect { scene -> _state.update { it.copy(scene = scene) } }
        }
    }
}

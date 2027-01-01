package com.nendo.argosy.ui.cardart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.data.preferences.CardArt
import com.nendo.argosy.data.preferences.CardArtRepository
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.ui.ModalResetSignal
import com.nendo.argosy.ui.screens.pattern.PatternChooser
import com.nendo.argosy.ui.screens.pattern.PatternTarget
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class CardArtRow { CHOOSE, SHOW_NAME, REMOVE, PATTERN }

/**
 * The card being given a picture, and the [rows] of its menu. [isBrowsing] is while the player picks the
 * file.
 */
data class CardArtTarget(
    val key: HomeSectionKey,
    val title: String,
    val rows: List<CardArtRow>,
    val focusIndex: Int = 0,
    val isBrowsing: Boolean = false
)

@HiltViewModel
class CardArtViewModel @Inject constructor(
    private val repository: CardArtRepository,
    val pattern: PatternChooser,
    modalResetSignal: ModalResetSignal
) : ViewModel() {

    val arts: StateFlow<Map<HomeSectionKey, CardArt>> =
        repository.arts.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _target = MutableStateFlow<CardArtTarget?>(null)
    val target: StateFlow<CardArtTarget?> = _target.asStateFlow()

    init {
        modalResetSignal.signal.onEach { close() }.launchIn(viewModelScope)
    }

    /**
     * Opens the menu of a card, and goes straight to picking a picture when that is all there is to do.
     * [offersPattern] adds the platform's backdrop pattern.
     */
    fun open(key: HomeSectionKey, title: String, offersPattern: Boolean = false) {
        val rows = CardArtRow.entries.filter { row ->
            when (row) {
                CardArtRow.CHOOSE -> true
                CardArtRow.SHOW_NAME, CardArtRow.REMOVE -> key in arts.value
                CardArtRow.PATTERN -> offersPattern && key.platformSlug != null
            }
        }
        _target.value = CardArtTarget(key, title, rows, isBrowsing = rows.size == 1)
    }

    fun close() {
        _target.value = null
    }

    fun moveFocus(delta: Int): Boolean {
        val target = _target.value ?: return false
        val next = target.focusIndex + delta
        if (next !in target.rows.indices) return false
        _target.value = target.copy(focusIndex = next)
        return true
    }

    fun confirmFocused() {
        _target.value?.let { run(it.rows[it.focusIndex]) }
    }

    fun run(row: CardArtRow) {
        val target = _target.value ?: return
        when (row) {
            CardArtRow.CHOOSE -> _target.update { it?.copy(isBrowsing = true) }
            CardArtRow.SHOW_NAME -> change(target.key) { it?.copy(showName = !it.showName) }
            CardArtRow.REMOVE -> {
                change(target.key) { null }
                close()
            }
            CardArtRow.PATTERN -> {
                close()
                target.key.platformSlug?.let { pattern.open(viewModelScope, PatternTarget.platform(it, target.title)) }
            }
        }
    }

    fun choose(path: String) {
        val target = _target.value ?: return
        if (path.isNotBlank()) change(target.key) { it?.copy(path = path) ?: CardArt(path) }
        close()
    }

    private fun change(key: HomeSectionKey, transform: (CardArt?) -> CardArt?) {
        viewModelScope.launch { repository.update(key, transform) }
    }
}

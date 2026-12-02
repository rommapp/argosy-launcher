package com.nendo.argosy.ui.home.grid

import com.nendo.argosy.data.local.entity.PageAudioKind
import com.nendo.argosy.data.local.entity.PageBackgroundKind
import com.nendo.argosy.data.repository.HomeGridPageRepository
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.GridPageSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal class GridSectionController(
    private val scope: CoroutineScope,
    private val pageRepository: HomeGridPageRepository?,
    private val ownerUserId: suspend () -> Long?,
    private val read: () -> CustomGridState,
    private val write: ((CustomGridState) -> CustomGridState) -> Unit
) {

    fun createAtCursor(): Boolean {
        val current = read()
        val start = current.newSectionStart ?: return false
        val from = current.currentSectionStart ?: return false
        val carried = current.sectionSettings[from] ?: GridPageSettings()
        write { it.copy(sectionSettings = it.sectionSettings + (start to carried)) }
        scope.launch { pageRepository?.createSection(ownerUserId(), start, copyFrom = from) }
        return true
    }

    fun deleteCurrent(): Boolean {
        val current = read()
        if (!current.canDeleteSection) return false
        val start = current.currentSectionStart ?: return false
        write { it.copy(sectionSettings = it.sectionSettings - start) }
        scope.launch { pageRepository?.removeSection(ownerUserId(), start) }
        return true
    }

    fun update(start: Int, transform: (GridPageSettings) -> GridPageSettings) = write { state ->
        val existing = state.sectionSettings[start] ?: GridPageSettings()
        state.copy(sectionSettings = state.sectionSettings + (start to transform(existing)))
    }

    fun setBackdrop(start: Int, kind: PageBackgroundKind, path: String?, gameId: Long?) {
        update(start) { it.copy(backgroundKind = kind, backgroundPath = path, backgroundGameId = gameId) }
        scope.launch { pageRepository?.setSectionBackground(ownerUserId(), start, kind, path, gameId) }
    }

    fun setAudio(start: Int, kind: PageAudioKind, path: String?) {
        update(start) { it.copy(audioKind = kind, audioPath = path ?: it.audioPath) }
        scope.launch { pageRepository?.setSectionAudio(ownerUserId(), start, kind, path) }
    }

    fun setLook(start: Int, transform: (GridPageSettings) -> GridPageSettings) {
        val updated = transform(read().sectionSettings[start] ?: GridPageSettings())
        update(start) { updated }
        scope.launch {
            pageRepository?.setSectionLook(ownerUserId(), start, updated.blurPercent, updated.dimPercent)
        }
    }
}

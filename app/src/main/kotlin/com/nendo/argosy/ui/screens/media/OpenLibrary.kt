package com.nendo.argosy.ui.screens.media

import com.nendo.argosy.data.local.entity.MediaItemEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest

internal data class OpenLibrary(val libraryId: String? = null, val opening: Int = 0) {
    fun reopenedAs(libraryId: String?): OpenLibrary = OpenLibrary(libraryId, opening + 1)
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun Flow<OpenLibrary>.items(
    observeLibrary: (String) -> Flow<List<MediaItemEntity>>
): Flow<List<MediaItemEntity>> =
    filter { it.libraryId != null }
        .distinctUntilChanged()
        .flatMapLatest { open ->
            open.libraryId?.let(observeLibrary)?.distinctUntilChanged(::sameApartFromGradients) ?: emptyFlow()
        }

internal fun sameApartFromGradients(old: List<MediaItemEntity>, new: List<MediaItemEntity>): Boolean =
    old.size == new.size && old.indices.all { i ->
        old[i] == new[i] || old[i].copy(gradientColors = null) == new[i].copy(gradientColors = null)
    }

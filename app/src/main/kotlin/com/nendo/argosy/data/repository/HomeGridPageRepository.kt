package com.nendo.argosy.data.repository

import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.data.local.dao.HomeGridPageDao
import com.nendo.argosy.data.local.entity.HomeGridPageEntity
import com.nendo.argosy.data.local.entity.PageAudioKind
import com.nendo.argosy.data.local.entity.PageBackgroundKind
import com.nendo.argosy.domain.model.HomeGridKind
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The settings a curated grid page carries: what it shows behind the tiles and what it does about
 * sound. A page row is created on demand, so a page that has never been given either costs nothing.
 */
@Singleton
class HomeGridPageRepository @Inject constructor(
    private val pageDao: HomeGridPageDao,
    private val imageCacheManager: ImageCacheManager
) {

    /**
     * A [PageBackgroundKind.GAME_ART] page with a game and no stored path follows that game's
     * displayed background; the emitted row carries the resolved path.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observePages(ownerUserId: Long?): Flow<List<HomeGridPageEntity>> =
        pageDao.observeAll(ownerUserId).flatMapLatest { pages ->
            val followedGameIds = pages.filter { it.followsGameBackground }
                .mapNotNull { it.backgroundGameId }
                .distinct()
            if (followedGameIds.isEmpty()) {
                flowOf(pages)
            } else {
                combine(followedGameIds.map { id -> imageCacheManager.observeArt(id).map { id to it } }) { art ->
                    val backgrounds = art.associate { (id, resolved) -> id to resolved?.backgroundPath }
                    pages.map { page ->
                        if (page.followsGameBackground) {
                            page.copy(backgroundPath = backgrounds[page.backgroundGameId])
                        } else {
                            page
                        }
                    }
                }
            }
        }

    private val HomeGridPageEntity.followsGameBackground: Boolean
        get() = backgroundKind == PageBackgroundKind.GAME_ART.name &&
            backgroundGameId != null &&
            backgroundPath == null

    suspend fun pageAt(ownerUserId: Long?, sortOrder: Int): HomeGridPageEntity? =
        pageDao.getAt(ownerUserId, HomeGridKind.PAGED.name, sortOrder, 0)

    private suspend fun ensurePage(ownerUserId: Long?, sortOrder: Int): HomeGridPageEntity =
        ensureRow(ownerUserId, HomeGridKind.PAGED.name, sortOrder, 0)

    private suspend fun ensureSection(ownerUserId: Long?, startLine: Int): HomeGridPageEntity =
        ensureRow(ownerUserId, HomeGridKind.SCROLL.name, 0, startLine)

    private suspend fun ensureDefaultBackdrop(ownerUserId: Long?): HomeGridPageEntity =
        ensureRow(ownerUserId, DEFAULT_BACKDROP_KIND, 0, 0)

    private suspend fun ensureRow(
        ownerUserId: Long?,
        gridKind: String,
        sortOrder: Int,
        startLine: Int
    ): HomeGridPageEntity {
        pageDao.getAt(ownerUserId, gridKind, sortOrder, startLine)?.let { return it }
        val created = HomeGridPageEntity(
            ownerUserId = ownerUserId,
            sortOrder = sortOrder,
            gridKind = gridKind,
            startLine = startLine
        )
        val id = pageDao.insert(created)
        return created.copy(id = id)
    }

    /**
     * Stores a page's blur and dim, each a percentage; null follows the default.
     */
    suspend fun setLook(ownerUserId: Long?, sortOrder: Int, blurPercent: Int?, dimPercent: Int?) {
        val page = ensurePage(ownerUserId, sortOrder)
        pageDao.update(page.copy(blurPercent = blurPercent, dimPercent = dimPercent))
    }

    /**
     * Stores the blur and dim of the scrolling grid's section starting at [startLine], creating the
     * section when none starts there.
     */
    suspend fun setSectionLook(ownerUserId: Long?, startLine: Int, blurPercent: Int?, dimPercent: Int?) {
        val section = ensureSection(ownerUserId, startLine)
        pageDao.update(section.copy(blurPercent = blurPercent, dimPercent = dimPercent))
    }

    suspend fun removeSection(ownerUserId: Long?, startLine: Int) {
        pageDao.getAt(ownerUserId, HomeGridKind.SCROLL.name, 0, startLine)?.let { pageDao.delete(it) }
    }

    /**
     * Stores a section starting at [startLine] carrying the look and sound of the section at
     * [copyFrom], or the defaults when that section was never stored.
     */
    suspend fun createSection(ownerUserId: Long?, startLine: Int, copyFrom: Int) {
        val created = ensureSection(ownerUserId, startLine)
        val source = pageDao.getAt(ownerUserId, HomeGridKind.SCROLL.name, 0, copyFrom) ?: return
        pageDao.update(
            created.copy(
                backgroundKind = source.backgroundKind,
                backgroundPath = source.backgroundPath,
                backgroundGameId = source.backgroundGameId,
                audioKind = source.audioKind,
                audioPath = source.audioPath,
                blurPercent = source.blurPercent,
                dimPercent = source.dimPercent
            )
        )
    }

    suspend fun setSectionBackground(
        ownerUserId: Long?,
        startLine: Int,
        kind: PageBackgroundKind,
        path: String? = null,
        gameId: Long? = null
    ) {
        val section = ensureSection(ownerUserId, startLine)
        pageDao.update(section.copy(backgroundKind = kind.name, backgroundPath = path, backgroundGameId = gameId))
    }

    suspend fun setSectionAudio(ownerUserId: Long?, startLine: Int, kind: PageAudioKind, path: String? = null) {
        val section = ensureSection(ownerUserId, startLine)
        pageDao.update(section.copy(audioKind = kind.name, audioPath = path))
    }

    suspend fun setBackground(
        ownerUserId: Long?,
        sortOrder: Int,
        kind: PageBackgroundKind,
        path: String? = null,
        gameId: Long? = null
    ) {
        val page = ensurePage(ownerUserId, sortOrder)
        pageDao.update(
            page.copy(
                backgroundKind = kind.name,
                backgroundPath = path,
                backgroundGameId = gameId
            )
        )
    }

    suspend fun setAudio(
        ownerUserId: Long?,
        sortOrder: Int,
        kind: PageAudioKind,
        path: String? = null
    ) {
        val page = ensurePage(ownerUserId, sortOrder)
        pageDao.update(page.copy(audioKind = kind.name, audioPath = path))
    }

    suspend fun setName(ownerUserId: Long?, sortOrder: Int, name: String?) {
        val page = ensurePage(ownerUserId, sortOrder)
        pageDao.update(page.copy(name = name?.takeIf { it.isNotBlank() }))
    }

    /**
     * Drops the settings for a removed page and closes the gap, so the page after it does not
     * inherit a background it was never given.
     */
    suspend fun removePage(ownerUserId: Long?, sortOrder: Int) {
        pageAt(ownerUserId, sortOrder)?.let { pageDao.delete(it) }
        pageDao.closeGapAfter(ownerUserId, HomeGridKind.PAGED.name, sortOrder)
    }

    /**
     * Makes the stored backdrop, blur and dim of the page at [sortOrder] the shared backdrop. A page
     * following its game's background shares the following, not the image it resolves to today.
     */
    suspend fun copyPageBackdropToDefault(ownerUserId: Long?, sortOrder: Int) =
        copyBackdropToDefault(ownerUserId, pageDao.getAt(ownerUserId, HomeGridKind.PAGED.name, sortOrder, 0))

    suspend fun copySectionBackdropToDefault(ownerUserId: Long?, startLine: Int) =
        copyBackdropToDefault(ownerUserId, pageDao.getAt(ownerUserId, HomeGridKind.SCROLL.name, 0, startLine))

    private suspend fun copyBackdropToDefault(ownerUserId: Long?, source: HomeGridPageEntity?) {
        if (source == null || source.backgroundKind == PageBackgroundKind.NONE.name) return
        val target = ensureDefaultBackdrop(ownerUserId)
        pageDao.update(
            target.copy(
                backgroundKind = source.backgroundKind,
                backgroundPath = source.backgroundPath,
                backgroundGameId = source.backgroundGameId,
                blurPercent = source.blurPercent,
                dimPercent = source.dimPercent
            )
        )
    }

    suspend fun setDefaultBackdropLook(ownerUserId: Long?, blurPercent: Int?, dimPercent: Int?) {
        val target = pageDao.getAt(ownerUserId, DEFAULT_BACKDROP_KIND, 0, 0) ?: return
        pageDao.update(target.copy(blurPercent = blurPercent, dimPercent = dimPercent))
    }

    suspend fun clearDefaultBackdrop(ownerUserId: Long?) {
        pageDao.getAt(ownerUserId, DEFAULT_BACKDROP_KIND, 0, 0)?.let { pageDao.delete(it) }
    }

    companion object {
        /**
         * The [HomeGridPageEntity.gridKind] of the one row per account holding the backdrop shared by
         * every page and section without its own. Never the name of a [HomeGridKind].
         */
        const val DEFAULT_BACKDROP_KIND = "DEFAULT_BACKDROP"
    }
}

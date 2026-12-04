package com.nendo.argosy.ui.home.grid

import android.content.Context
import com.nendo.argosy.R
import com.nendo.argosy.data.local.entity.GameScreenshotEntity
import com.nendo.argosy.data.model.ResolvedGameArt
import com.nendo.argosy.data.music.BgmPlaylistRepository
import com.nendo.argosy.data.repository.CollectionRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.TileArtSlot
import com.nendo.argosy.domain.usecase.music.GetBgmTrackGamesUseCase
import com.nendo.argosy.ui.components.PageChooserAction
import com.nendo.argosy.ui.components.PageChooserEntry
import com.nendo.argosy.ui.components.PageChooserKind
import com.nendo.argosy.ui.components.PageChooserState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

private const val ART_SEARCH_LIMIT = 60

/**
 * The rows the page chooser offers, built once for every home surface.
 *
 * The question the chooser asks does not change with the display it is shown on, so the answers do
 * not either. Built per surface they drifted: one screen offered a game its artwork and the other
 * offered nothing at all.
 */
@Singleton
class PageChooserEntrySource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gameRepository: GameRepository,
    private val platformRepository: PlatformRepository,
    private val collectionRepository: CollectionRepository,
    private val bgmPlaylistRepository: BgmPlaylistRepository,
    private val getBgmTrackGames: GetBgmTrackGamesUseCase
) {

    /**
     * [offersTileAudio] answers whether the Music chooser offers the page's video sound,
     * [sharedBackdropActions] the rows closing the backdrop chooser's first list, and
     * [canBrowseFiles] whether the surface can open the file browser.
     */
    suspend fun entriesFor(
        chooser: PageChooserState,
        focusedCollection: HomeTileTargetRef.Collection?,
        offersTileAudio: Boolean,
        sharedBackdropActions: List<PageChooserAction>,
        canBrowseFiles: Boolean = true
    ): List<PageChooserEntry> = when {
        chooser.kind == PageChooserKind.FOCUS_GAME -> focusGameEntries(focusedCollection)
        chooser.kind == PageChooserKind.MUSIC -> musicEntries(offersTileAudio)
        chooser.kind == PageChooserKind.DECOR && chooser.gameId != null -> decorArtEntries(chooser.gameId)
        chooser.gameId != null -> gameArtEntries(chooser.gameId)
        chooser.gameTitle != null -> gameArtSourceEntries(chooser.query)
        chooser.kind == PageChooserKind.DECOR -> decorRootEntries(canBrowseFiles)
        else -> backdropRootEntries(canBrowseFiles, sharedBackdropActions)
    }

    private fun decorRootEntries(canBrowseFiles: Boolean): List<PageChooserEntry> = buildList {
        add(
            PageChooserEntry(
                label = context.getString(R.string.ui_page_chooser_decor_source_game_art),
                subtitle = context.getString(R.string.ui_page_chooser_decor_source_game_art_subtitle),
                action = PageChooserAction.BrowseGameArt
            )
        )
        if (canBrowseFiles) {
            add(
                PageChooserEntry(
                    label = context.getString(R.string.ui_page_chooser_decor_source_file),
                    subtitle = context.getString(R.string.ui_page_chooser_decor_source_file_subtitle),
                    action = PageChooserAction.OpenFileBrowser
                )
            )
        }
    }

    private suspend fun decorArtEntries(gameId: Long): List<PageChooserEntry> {
        val art = gameRepository.getArt(gameId) ?: return emptyList()
        return listOfNotNull(
            art.logoPath?.takeIf { it.startsWith("/") }?.let {
                PageChooserEntry(
                    label = context.getString(R.string.ui_page_chooser_art_logo),
                    previewPath = it,
                    action = PageChooserAction.UseDecorArt(TileArtSlot.LOGO)
                )
            },
            art.coverPath?.takeIf { it.startsWith("/") }?.let {
                PageChooserEntry(
                    label = context.getString(R.string.ui_page_chooser_decor_art_cover),
                    previewPath = it,
                    action = PageChooserAction.UseDecorArt(TileArtSlot.COVER)
                )
            },
            art.backgroundPath?.takeIf { it.startsWith("/") }?.let {
                PageChooserEntry(
                    label = context.getString(R.string.ui_page_chooser_decor_art_background),
                    previewPath = it,
                    action = PageChooserAction.UseDecorArt(TileArtSlot.BACKGROUND)
                )
            }
        )
    }

    private suspend fun focusGameEntries(
        collection: HomeTileTargetRef.Collection?
    ): List<PageChooserEntry> {
        if (collection == null) return emptyList()
        val games = collectionRepository.getGamesInCollection(collection.collectionId)
        val art = gameRepository.getArt(games.map { it.id })
        return games.map { game ->
            PageChooserEntry(
                label = game.title,
                subtitle = if (game.id == collection.focusGameId) {
                    context.getString(R.string.ui_page_chooser_focus_game_current)
                } else {
                    null
                },
                previewPath = art[game.id]?.coverPath,
                action = PageChooserAction.UseFocusGame(game.id)
            )
        }
    }

    private fun backdropRootEntries(
        canBrowseFiles: Boolean,
        sharedActions: List<PageChooserAction>
    ): List<PageChooserEntry> = buildList {
        add(
            PageChooserEntry(
                label = context.getString(R.string.ui_page_chooser_source_game_art),
                subtitle = context.getString(R.string.ui_page_chooser_source_game_art_subtitle),
                action = PageChooserAction.BrowseGameArt
            )
        )
        if (canBrowseFiles) {
            add(
                PageChooserEntry(
                    label = context.getString(R.string.ui_page_chooser_source_file),
                    subtitle = context.getString(R.string.ui_page_chooser_source_file_subtitle),
                    action = PageChooserAction.OpenFileBrowser
                )
            )
        }
        add(
            PageChooserEntry(
                label = context.getString(R.string.ui_page_chooser_source_cover_glow),
                subtitle = context.getString(R.string.ui_page_chooser_source_cover_glow_subtitle),
                action = PageChooserAction.UseCoverGlow
            )
        )
        sharedActions.mapNotNullTo(this, ::sharedBackdropEntry)
    }

    private fun sharedBackdropEntry(action: PageChooserAction): PageChooserEntry? = when (action) {
        PageChooserAction.ClearBackdrop -> PageChooserEntry(
            label = context.getString(R.string.ui_page_chooser_source_none),
            subtitle = context.getString(R.string.ui_page_chooser_source_none_subtitle),
            action = action,
            themeLabel = context.getString(R.string.ui_page_chooser_source_theme),
            themeSubtitle = context.getString(R.string.ui_page_chooser_source_theme_subtitle)
        )
        PageChooserAction.UseBackdropForAllPages -> PageChooserEntry(
            label = context.getString(R.string.ui_page_chooser_source_use_for_all),
            subtitle = context.getString(R.string.ui_page_chooser_source_use_for_all_subtitle),
            action = action
        )
        PageChooserAction.UseDefaultBackdrop -> PageChooserEntry(
            label = context.getString(R.string.ui_page_chooser_source_use_default),
            subtitle = context.getString(R.string.ui_page_chooser_source_use_default_subtitle),
            action = action
        )
        PageChooserAction.ClearDefaultBackdrop -> PageChooserEntry(
            label = context.getString(R.string.ui_page_chooser_source_remove_default),
            subtitle = context.getString(R.string.ui_page_chooser_source_remove_default_subtitle),
            action = action
        )
        else -> null
    }

    private suspend fun gameArtSourceEntries(query: String): List<PageChooserEntry> {
        val matches = gameRepository.searchForQuickMenu(query.trim(), ART_SEARCH_LIMIT).first()
        val platformNames = platformRepository.getAllPlatforms().associate { it.id to it.name }
        val art = gameRepository.getArt(matches.map { it.id })
        val screenshots = gameRepository.getScreenshots(matches.map { it.id })
        return matches.filter { artworkOf(art[it.id], screenshots[it.id].orEmpty()).isNotEmpty() }.map { game ->
            PageChooserEntry(
                label = game.title,
                subtitle = platformNames[game.platformId].orEmpty(),
                previewPath = art[game.id]?.coverPath,
                action = PageChooserAction.OpenGameArt(gameId = game.id, title = game.title)
            )
        }
    }

    private suspend fun gameArtEntries(gameId: Long): List<PageChooserEntry> {
        gameRepository.getById(gameId) ?: return emptyList()
        return artworkOf(gameRepository.getArt(gameId), gameRepository.getScreenshots(gameId)).map { art ->
            PageChooserEntry(
                label = art.label,
                previewPath = art.path,
                action = art.action
            )
        }
    }

    private fun artworkOf(art: ResolvedGameArt?, screenshots: List<GameScreenshotEntity>): List<PageArtwork> = buildList {
        art?.backgroundPath?.takeIf { it.startsWith("/") }?.let {
            add(
                PageArtwork(
                    context.getString(R.string.ui_page_chooser_art_background),
                    it,
                    PageChooserAction.UseGameBackground
                )
            )
        }
        art?.coverPath?.takeIf { it.startsWith("/") }?.let {
            add(PageArtwork(context.getString(R.string.ui_page_chooser_art_cover), it, PageChooserAction.UseArt(it)))
        }
        screenshots
            .mapNotNull { row -> row.cachedPath?.takeIf { it.startsWith("/") } }
            .forEachIndexed { index, path ->
                val number: Int = index + 1
                val label = context.getString(R.string.ui_page_chooser_art_screenshot, number)
                add(PageArtwork(label, path, PageChooserAction.UseArt(path)))
            }
    }.distinctBy { it.path }

    private suspend fun musicEntries(offersTileAudio: Boolean): List<PageChooserEntry> = buildList {
        add(
            PageChooserEntry(
                label = context.getString(R.string.ui_page_chooser_music_launcher),
                action = PageChooserAction.UseLauncherMusic
            )
        )
        add(
            PageChooserEntry(
                label = context.getString(R.string.ui_page_chooser_music_silent),
                action = PageChooserAction.UseSilence
            )
        )
        if (offersTileAudio) {
            add(
                PageChooserEntry(
                    label = context.getString(R.string.ui_page_chooser_music_tile_audio),
                    action = PageChooserAction.UseTileAudio
                )
            )
        }
        val tracks = bgmPlaylistRepository.playableTracks()
        if (tracks.isEmpty()) return@buildList
        val games = getBgmTrackGames(tracks.mapNotNull { it.gameFileId })
        add(
            PageChooserEntry(
                label = context.getString(R.string.ui_page_chooser_music_soundtracks_header),
                isHeader = true
            )
        )
        tracks.forEach { track ->
            add(
                PageChooserEntry(
                    label = track.displayName,
                    subtitle = track.gameFileId?.let { games[it]?.title },
                    action = PageChooserAction.UseTrack(track.filePath)
                )
            )
        }
    }
}

private data class PageArtwork(val label: String, val path: String, val action: PageChooserAction)

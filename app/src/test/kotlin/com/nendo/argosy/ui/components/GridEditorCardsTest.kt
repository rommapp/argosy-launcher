package com.nendo.argosy.ui.components

import com.nendo.argosy.R
import com.nendo.argosy.data.local.entity.PageAudioKind
import com.nendo.argosy.data.local.entity.PageBackgroundKind
import com.nendo.argosy.domain.model.CustomGridConfig
import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.FolderAccent
import com.nendo.argosy.domain.model.FolderAppearance
import com.nendo.argosy.domain.model.FolderBackdropStyle
import com.nendo.argosy.domain.model.FolderCoverStyle
import com.nendo.argosy.domain.model.FolderMemberSize
import com.nendo.argosy.domain.model.GridAxis
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.HomeGridKind
import com.nendo.argosy.domain.model.HomeScrollAxis
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.LibraryLinkFilters
import com.nendo.argosy.domain.model.StickerOutline
import com.nendo.argosy.domain.model.StickerOutlineColor
import com.nendo.argosy.domain.model.TileCoverScale
import com.nendo.argosy.domain.model.TileImageSource
import com.nendo.argosy.domain.model.TileLook
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.domain.model.stepIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GridEditorCardsTest {

    private val game = HomeTileTargetRef.Game(7L)
    private val picture = TileImageSource.File("/p.png")

    private fun tile(
        target: HomeTileTargetRef,
        rect: TileRect = TileRect(0, 0),
        coverScale: TileCoverScale = TileCoverScale.CROP,
        fillRow: Boolean = false,
        kind: HomeGridKind = HomeGridKind.PAGED
    ) = HomeTile(
        id = 1L,
        pageIndex = 0,
        rect = rect,
        target = target,
        coverScale = coverScale,
        kind = kind,
        fillRow = fillRow
    )

    private fun state(
        tiles: List<HomeTile>,
        pages: Int = 2,
        level: EditorLevel = EditorLevel.TILE,
        scrollAxis: HomeScrollAxis? = null,
        supportsRaTileSetup: Boolean = true,
        supportsFolderRules: Boolean = true
    ) = CustomGridState(
        tiles = tiles,
        page = 0,
        cell = GridCell(0, 0),
        columns = 4,
        rows = 4,
        storedPages = pages,
        scrollAxis = scrollAxis,
        supportsRaTileSetup = supportsRaTileSetup,
        supportsFolderRules = supportsFolderRules,
        editor = GridEditorState(level = level)
    )

    private fun ids(target: HomeTileTargetRef, supportsRaTileSetup: Boolean = true): List<EditorCardId> {
        val grid = state(listOf(tile(target)), supportsRaTileSetup = supportsRaTileSetup)
        return grid.editorStrip.map { it.id }
    }

    @Test
    fun `a game tile offers size, look, folder and remove`() {
        assertEquals(
            listOf(EditorCardId.WIDTH, EditorCardId.HEIGHT, EditorCardId.LOOK, EditorCardId.FOLDER, EditorCardId.REMOVE),
            ids(game)
        )
    }

    @Test
    fun `the look card selects the tile's own cover scale`() {
        val crop = lookCard(tile(game, coverScale = TileCoverScale.CROP))!!
        val fit = lookCard(tile(game, coverScale = TileCoverScale.FIT))!!

        assertEquals(LOOK_COVER_SCALES.indexOf(TileCoverScale.CROP), crop.selected)
        assertEquals(LOOK_COVER_SCALES.indexOf(TileCoverScale.FIT), fit.selected)
    }

    @Test
    fun `a sticker's look covers its outline, and width appears only while outlined`() {
        val plain = HomeTileTargetRef.Sticker(picture)
        val outlined = HomeTileTargetRef.Sticker(
            picture,
            outline = StickerOutline(enabled = true, color = StickerOutlineColor.BLACK)
        )

        assertEquals(0, lookCard(tile(plain))!!.selected)
        assertTrue(EditorCardId.OUTLINE_WIDTH !in ids(plain))
        assertEquals(LOOK_STICKER_OUTLINES.indexOf(StickerOutlineColor.BLACK), lookCard(tile(outlined))!!.selected)
        assertTrue(EditorCardId.OUTLINE_WIDTH in ids(outlined))
    }

    @Test
    fun `an app tile has no look card`() {
        assertNull(lookCard(tile(HomeTileTargetRef.App("com.example"))))
    }

    @Test
    fun `a collection's look offers its cover then the stack, selecting the stored look`() {
        val cover = lookCard(tile(HomeTileTargetRef.Collection(collectionId = 3L)))!!
        val stacked = lookCard(
            tile(HomeTileTargetRef.Collection(collectionId = 3L, look = TileLook.STACK))
        )!!

        assertEquals(
            listOf(R.string.home_editor_value_look_cover, R.string.home_editor_value_look_stack),
            cover.options
        )
        assertEquals(0, cover.selected)
        assertEquals(1, stacked.selected)
    }

    @Test
    fun `a collection with a chosen picture offers crop and fit before the stack`() {
        val choices = tileLookChoices(HomeTileTargetRef.Collection(collectionId = 3L, coverSource = picture))
        val fit = lookCard(
            tile(HomeTileTargetRef.Collection(collectionId = 3L, coverSource = picture), coverScale = TileCoverScale.FIT)
        )!!
        val stacked = lookCard(
            tile(
                HomeTileTargetRef.Collection(collectionId = 3L, coverSource = picture, look = TileLook.STACK),
                coverScale = TileCoverScale.FIT
            )
        )!!

        assertEquals(
            listOf(
                TileLookChoice(TileLook.COVER, TileCoverScale.CROP),
                TileLookChoice(TileLook.COVER, TileCoverScale.FIT),
                TileLookChoice(TileLook.STACK)
            ),
            choices
        )
        assertEquals(1, fit.selected)
        assertEquals(2, stacked.selected)
    }

    @Test
    fun `a library link's look offers its cover then the stack, starting on the stack`() {
        val link = lookCard(tile(HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK)))!!
        val cover = lookCard(
            tile(HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK, look = TileLook.COVER))
        )!!

        assertEquals(
            listOf(R.string.home_editor_value_look_cover, R.string.home_editor_value_look_stack),
            link.options
        )
        assertEquals(1, link.selected)
        assertEquals(0, cover.selected)
    }

    @Test
    fun `a library link with a chosen picture offers crop and fit before the stack`() {
        val pictured = HomeTileTargetRef.Feature(
            FeatureTileKind.LIBRARY_LINK,
            coverSource = picture,
            look = TileLook.COVER
        )
        val fit = lookCard(tile(pictured, coverScale = TileCoverScale.FIT))!!
        val crop = lookCard(tile(pictured, coverScale = TileCoverScale.CROP))!!
        val stacked = lookCard(tile(pictured.copy(look = TileLook.STACK), coverScale = TileCoverScale.FIT))!!

        assertEquals(
            listOf(
                TileLookChoice(TileLook.COVER, TileCoverScale.CROP),
                TileLookChoice(TileLook.COVER, TileCoverScale.FIT),
                TileLookChoice(TileLook.STACK)
            ),
            tileLookChoices(pictured)
        )
        assertEquals(0, crop.selected)
        assertEquals(1, fit.selected)
        assertEquals(2, stacked.selected)
    }

    @Test
    fun `the cover picture card shows only while the tile draws its cover`() {
        val linkStack = HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK)
        val linkCover = HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK, look = TileLook.COVER)
        val collectionStack = HomeTileTargetRef.Collection(collectionId = 3L, coverSource = picture, look = TileLook.STACK)
        val collectionCover = HomeTileTargetRef.Collection(collectionId = 3L, coverSource = picture)

        assertTrue(EditorCardId.COVER !in ids(linkStack))
        assertTrue(EditorCardId.COVER in ids(linkCover))
        assertTrue(EditorCardId.COVER !in ids(collectionStack))
        assertTrue(EditorCardId.NAME !in ids(collectionStack))
        assertTrue(EditorCardId.COVER in ids(collectionCover))
        assertTrue(EditorCardId.NAME in ids(collectionCover))
    }

    @Test
    fun `a library link inside a folder keeps the crop and fit look`() {
        val member = tile(HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK)).copy(parentTileId = 2L)

        assertNull(stackableLook(member))
        assertEquals(
            listOf(R.string.home_editor_value_crop, R.string.home_editor_value_fit),
            lookCard(member)!!.options
        )
    }

    @Test
    fun `a queue collection or one inside a folder is not offered the stack`() {
        val queue = tile(HomeTileTargetRef.Collection(collectionId = 3L, focusGameId = 11L))
        val member = tile(HomeTileTargetRef.Collection(collectionId = 3L)).copy(parentTileId = 2L)

        assertNull(stackableLook(queue))
        assertNull(stackableLook(member))
        assertNull(lookCard(queue))
        assertNull(lookCard(member))
    }

    @Test
    fun `a collection playing through offers finishing and choosing next, not starting`() {
        val playing = ids(HomeTileTargetRef.Collection(collectionId = 3L, focusGameId = 11L))
        val idle = ids(HomeTileTargetRef.Collection(collectionId = 3L))

        assertTrue(EditorCardId.QUEUE_FINISHED in playing)
        assertTrue(EditorCardId.QUEUE_NEXT in playing)
        assertTrue(EditorCardId.QUEUE_START !in playing)
        assertTrue(EditorCardId.QUEUE_START in idle)
    }

    @Test
    fun `the cover card reads custom only when a picture is chosen`() {
        val plain = state(listOf(tile(HomeTileTargetRef.Collection(collectionId = 3L))))
        val custom = state(listOf(tile(HomeTileTargetRef.Collection(collectionId = 3L, coverSource = picture))))

        assertEquals(0, (plain.editorStrip.first { it.id == EditorCardId.COVER } as EditorCard.Choice).selected)
        assertEquals(1, (custom.editorStrip.first { it.id == EditorCardId.COVER } as EditorCard.Choice).selected)
    }

    @Test
    fun `the name card appears only where a collection draws its name over a picture`() {
        val named = HomeTileTargetRef.Collection(3L, coverSource = picture, showName = false)

        assertFalse(
            (state(listOf(tile(named))).editorStrip.first { it.id == EditorCardId.NAME } as EditorCard.Toggle).on
        )
        assertTrue(EditorCardId.NAME !in ids(HomeTileTargetRef.Collection(3L)))
        assertTrue(EditorCardId.NAME !in ids(HomeTileTargetRef.Collection(3L, focusGameId = 11L, coverSource = picture)))
    }

    @Test
    fun `the retroachievements tile offers its mode only where the surface can list games`() {
        val ra = HomeTileTargetRef.Feature(FeatureTileKind.RA_SUMMARY)
        val tracking = HomeTileTargetRef.Feature(FeatureTileKind.RA_SUMMARY, pickedGameId = 4L)
        val card = state(listOf(tile(ra))).editorStrip.first { it.id == EditorCardId.RA_MODE } as EditorCard.Choice
        val tracked = state(listOf(tile(tracking))).editorStrip.first { it.id == EditorCardId.RA_MODE } as EditorCard.Choice

        assertEquals(R.string.home_editor_card_tile_setup, card.labelRes)
        assertEquals(0, card.selected)
        assertEquals(RA_MODE_TRACK, tracked.selected)
        assertTrue(EditorCardId.RA_MODE !in ids(ra, supportsRaTileSetup = false))
    }

    @Test
    fun `a followed game's card names the game over how much of it is earned`() {
        val shown = raSetupShown(
            followsGame = true,
            status = RaTileStatus(signedIn = true, tracksGame = true, gameTitle = "Super Mario Bros. 3", earned = 11, total = 89)
        )

        assertEquals(EditorValue.Named("Super Mario Bros. 3"), shown.value)
        assertEquals(EditorValue.Formatted(R.string.home_editor_value_ra_earned, listOf(11, 89)), shown.detail)
    }

    @Test
    fun `an account card suggests the game of the newest unlock`() {
        val shown = raSetupShown(
            followsGame = false,
            status = RaTileStatus(signedIn = true, latestUnlockGame = "Super Mario Bros. 3")
        )

        assertEquals(EditorValue.Text(R.string.ui_feature_setup_mode_account), shown.value)
        assertEquals(EditorValue.Formatted(R.string.home_editor_value_ra_suggested, listOf("Super Mario Bros. 3")), shown.detail)
    }

    @Test
    fun `an account card with no unlocks suggests nothing`() {
        val shown = raSetupShown(followsGame = false, status = RaTileStatus(signedIn = true))

        assertEquals(EditorValue.Text(R.string.ui_feature_setup_mode_account), shown.value)
        assertNull(shown.detail)
    }

    @Test
    fun `a followed game whose content has not loaded reads as the plain choice`() {
        val unloaded = raSetupShown(followsGame = true, status = RaTileStatus())
        val stale = raSetupShown(
            followsGame = true,
            status = RaTileStatus(signedIn = true, latestUnlockGame = "Super Mario Bros. 3")
        )

        assertEquals(EditorValue.Text(R.string.ui_feature_setup_mode_track), unloaded.value)
        assertNull(unloaded.detail)
        assertEquals(EditorValue.Text(R.string.ui_feature_setup_mode_track), stale.value)
        assertNull(stale.detail)
    }

    @Test
    fun `the card shows the followed game until a draft moves off it`() {
        val tracking = HomeTileTargetRef.Feature(FeatureTileKind.RA_SUMMARY, pickedGameId = 4L)
        val status = RaTileStatus(signedIn = true, tracksGame = true, gameTitle = "Metroid", earned = 3, total = 20)
        val resting = state(listOf(tile(tracking))).copy(raTiles = mapOf(1L to status))
        val engaged = resting.copy(
            editor = GridEditorState(solo = EditorSolo(EditorCardId.RA_MODE, entryValue = RA_MODE_TRACK, draft = RA_MODE_TRACK))
        )
        val moved = resting.copy(
            editor = GridEditorState(solo = EditorSolo(EditorCardId.RA_MODE, entryValue = RA_MODE_TRACK, draft = 0))
        )

        fun card(grid: CustomGridState) = grid.editorStrip.first { it.id == EditorCardId.RA_MODE } as EditorCard.Choice

        assertEquals(EditorValue.Named("Metroid"), card(resting).display)
        assertEquals(EditorValue.Named("Metroid"), card(engaged).display)
        assertNull(card(moved).display)
        assertNull(card(moved).detail)
        assertEquals(0, card(moved).selected)
    }

    @Test
    fun `each filter tile kind offers one card per filter it stores`() {
        assertEquals(
            listOf(
                EditorCardId.FILTER_DOWNLOADED_ONLY,
                EditorCardId.FILTER_NEVER_PLAYED,
                EditorCardId.FILTER_PLATFORMS,
                EditorCardId.FILTER_GENRES
            ),
            ids(HomeTileTargetRef.Feature(FeatureTileKind.RANDOM_GAME)).filter { it.filterRow != null }
        )
        assertEquals(
            listOf(
                EditorCardId.FILTER_SOURCE,
                EditorCardId.FILTER_PLATFORMS,
                EditorCardId.FILTER_GENRES,
                EditorCardId.FILTER_SERIES,
                EditorCardId.FILTER_PLAYERS,
                EditorCardId.FILTER_SORT,
                EditorCardId.FILTER_SORT_ORDER
            ),
            ids(HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK)).filter { it.filterRow != null }
        )
        assertEquals(
            listOf(
                EditorCardId.FILTER_SOURCE,
                EditorCardId.FILTER_PLATFORMS,
                EditorCardId.FILTER_GENRES,
                EditorCardId.FILTER_SERIES,
                EditorCardId.FILTER_DEVELOPERS,
                EditorCardId.FILTER_PLAYERS,
                EditorCardId.FILTER_RELEASE_YEAR,
                EditorCardId.FILTER_PLAY_STATUS,
                EditorCardId.FILTER_RECENTLY_ADDED,
                EditorCardId.FILTER_RA_PROGRESS
            ),
            ids(HomeTileTargetRef.Folder(name = "A", rule = LibraryLinkFilters())).filter { it.filterRow != null }
        )
        assertTrue(ids(HomeTileTargetRef.Folder(name = "A")).none { it.filterRow != null })
        assertTrue(ids(HomeTileTargetRef.Feature(FeatureTileKind.CONTINUE)).none { it.filterRow != null })
    }

    @Test
    fun `list filters open the picker, single choices adjust in place`() {
        val link = HomeTileTargetRef.Feature(
            FeatureTileKind.LIBRARY_LINK,
            libraryLink = LibraryLinkFilters(genres = setOf("RPG", "Action"))
        )
        val strip = state(listOf(tile(link))).editorStrip

        val genres = strip.first { it.id == EditorCardId.FILTER_GENRES } as EditorCard.Picker
        assertEquals(EditorValue.Count(2), genres.display)
        assertTrue(strip.first { it.id == EditorCardId.FILTER_SORT } is EditorCard.Choice)
        assertTrue(strip.first { it.id == EditorCardId.FILTER_SOURCE }.isAdjustable)
    }

    @Test
    fun `auto folder filters need a surface that resolves rules`() {
        val folder = HomeTileTargetRef.Folder(name = "A", rule = LibraryLinkFilters())
        val grid = state(listOf(tile(folder)), supportsFolderRules = false)

        assertTrue(grid.editorStrip.none { it.id.filterRow != null })
    }

    @Test
    fun `a mosaic folder offers open, its look cards and rename instead of moving into a folder`() {
        assertEquals(
            listOf(
                EditorCardId.WIDTH,
                EditorCardId.HEIGHT,
                EditorCardId.LOOK,
                EditorCardId.OPEN,
                EditorCardId.FOLDER_COVER,
                EditorCardId.FOLDER_NAME,
                EditorCardId.FOLDER_BACKDROP,
                EditorCardId.FOLDER_ACCENT,
                EditorCardId.FOLDER_SIZE,
                EditorCardId.RENAME,
                EditorCardId.REMOVE
            ),
            ids(HomeTileTargetRef.Folder(name = "RPGs"))
        )
        assertTrue(EditorCardId.OPEN !in ids(game))
    }

    @Test
    fun `an image cover adds its picture card and a sticker cover adds the outline too`() {
        val image = ids(HomeTileTargetRef.Folder(name = "A", appearance = FolderAppearance(cover = FolderCoverStyle.IMAGE)))
        val sticker = ids(
            HomeTileTargetRef.Folder(name = "A", appearance = FolderAppearance(cover = FolderCoverStyle.STICKER))
        )

        assertEquals(image.indexOf(EditorCardId.FOLDER_COVER) + 1, image.indexOf(EditorCardId.FOLDER_COVER_PICTURE))
        assertTrue(EditorCardId.FOLDER_OUTLINE !in image)
        assertEquals(sticker.indexOf(EditorCardId.FOLDER_COVER_PICTURE) + 1, sticker.indexOf(EditorCardId.FOLDER_OUTLINE))
    }

    @Test
    fun `an image backdrop adds its picture card`() {
        val plain = ids(HomeTileTargetRef.Folder(name = "A"))
        val image = ids(
            HomeTileTargetRef.Folder(name = "A", appearance = FolderAppearance(backdrop = FolderBackdropStyle.IMAGE))
        )

        assertTrue(EditorCardId.FOLDER_BACKDROP_PICTURE !in plain)
        assertEquals(image.indexOf(EditorCardId.FOLDER_BACKDROP) + 1, image.indexOf(EditorCardId.FOLDER_BACKDROP_PICTURE))
    }

    @Test
    fun `folder look cards read the stored appearance`() {
        val appearance = FolderAppearance(
            cover = FolderCoverStyle.STICKER,
            coverSource = picture,
            coverOutline = StickerOutline(enabled = true, color = StickerOutlineColor.ACCENT),
            showName = false,
            accent = FolderAccent.SKY,
            memberSize = FolderMemberSize.LARGE
        )
        val cards = folderCards(appearance).associateBy { it.id }

        assertEquals(FolderCoverStyle.STICKER.ordinal, (cards.getValue(EditorCardId.FOLDER_COVER) as EditorCard.Choice).selected)
        assertEquals(
            EditorValue.Text(R.string.ui_folder_appearance_picture_chosen),
            (cards.getValue(EditorCardId.FOLDER_COVER_PICTURE) as EditorCard.Picker).display
        )
        assertEquals(
            LOOK_STICKER_OUTLINES.indexOf(StickerOutlineColor.ACCENT),
            (cards.getValue(EditorCardId.FOLDER_OUTLINE) as EditorCard.Choice).selected
        )
        assertFalse((cards.getValue(EditorCardId.FOLDER_NAME) as EditorCard.Toggle).on)
        assertEquals(FolderAccent.SKY.ordinal, (cards.getValue(EditorCardId.FOLDER_ACCENT) as EditorCard.Choice).selected)
        assertEquals(FolderMemberSize.LARGE.ordinal, (cards.getValue(EditorCardId.FOLDER_SIZE) as EditorCard.Choice).selected)
    }

    @Test
    fun `an auto folder cannot be opened from a card`() {
        assertTrue(EditorCardId.OPEN !in ids(HomeTileTargetRef.Folder(name = "A", rule = LibraryLinkFilters())))
    }

    @Test
    fun `image and sticker tiles offer their picture and look but no folder`() {
        assertEquals(
            listOf(EditorCardId.WIDTH, EditorCardId.HEIGHT, EditorCardId.LOOK, EditorCardId.PICTURE, EditorCardId.REMOVE),
            ids(HomeTileTargetRef.Image(picture))
        )
        assertEquals(
            listOf(EditorCardId.WIDTH, EditorCardId.HEIGHT, EditorCardId.LOOK, EditorCardId.PICTURE, EditorCardId.REMOVE),
            ids(HomeTileTargetRef.Sticker(picture))
        )
        assertEquals(
            LOOK_COVER_SCALES.indexOf(TileCoverScale.FIT),
            lookCard(tile(HomeTileTargetRef.Image(picture), coverScale = TileCoverScale.FIT))!!.selected
        )
    }

    @Test
    fun `a folder member offers its look, taking it out and removing it`() {
        val member = tile(game).copy(parentTileId = 5L)

        assertEquals(
            listOf(EditorCardId.LOOK, EditorCardId.TAKE_OUT, EditorCardId.REMOVE),
            memberCards(member).map { it.id }
        )
    }

    @Test
    fun `the folder level shows the focused member's cards and nothing for an empty folder`() {
        val folderTile = HomeTile(id = 5L, pageIndex = 0, rect = TileRect(0, 0), target = HomeTileTargetRef.Folder(name = "A"))
        val member = HomeTile(id = 6L, pageIndex = -1, rect = TileRect(0, 0), target = game, parentTileId = 5L)
        val zoomed = state(listOf(folderTile, member), level = EditorLevel.FOLDER)
            .copy(folderOverlay = FolderOverlayState(folderId = 5L))

        assertEquals(listOf(EditorCardId.LOOK, EditorCardId.TAKE_OUT, EditorCardId.REMOVE), zoomed.editorStrip.map { it.id })
        assertTrue(zoomed.copy(tiles = listOf(folderTile)).editorStrip.isEmpty())
    }

    @Test
    fun `remove is always the last tile card`() {
        listOf(game, HomeTileTargetRef.Folder(name = "A"), HomeTileTargetRef.Sticker(picture)).forEach {
            assertEquals(EditorCardId.REMOVE, ids(it).last())
        }
    }

    @Test
    fun `width steps up to the room left in the row, then fill row`() {
        val grid = state(listOf(tile(game, rect = TileRect(0, 0, 2, 1))))
        val width = grid.editorStrip.first { it.id == EditorCardId.WIDTH } as EditorCard.Stepper

        assertEquals(2, width.value)
        assertEquals(5, width.max)
        assertEquals(EditorValue.Count(2), width.display)
    }

    @Test
    fun `a fill row tile reads as fill row at the top of the width steps`() {
        val grid = state(listOf(tile(game, fillRow = true)))
        val width = grid.editorStrip.first { it.id == EditorCardId.WIDTH } as EditorCard.Stepper

        assertEquals(width.max, width.value)
        assertEquals(EditorValue.Text(R.string.home_editor_value_fill_row), width.display)
    }

    @Test
    fun `a grid whose columns scroll offers no fill row step and caps width at the visible columns`() {
        val grid = state(listOf(tile(game, kind = HomeGridKind.SCROLL)), scrollAxis = HomeScrollAxis.HORIZONTAL)
        val width = grid.editorStrip.first { it.id == EditorCardId.WIDTH } as EditorCard.Stepper

        assertEquals(grid.columns, width.max)
        assertEquals(EditorValue.Count(1), width.display)
    }

    @Test
    fun `a scrolling tile already wider than the screen keeps its width as the card's top`() {
        val wide = tile(game, rect = TileRect(0, 0, 7, 1), kind = HomeGridKind.SCROLL)
        val grid = state(listOf(wide), scrollAxis = HomeScrollAxis.HORIZONTAL)
        val width = grid.editorStrip.first { it.id == EditorCardId.WIDTH } as EditorCard.Stepper

        assertEquals(7, width.value)
        assertEquals(7, width.max)
    }

    @Test
    fun `span ceilings are the room to the edge on a paged grid and the screen on a scrolling one`() {
        val paged = state(emptyList())
        val scrolling = state(emptyList(), scrollAxis = HomeScrollAxis.HORIZONTAL)

        assertEquals(4, paged.columnSpanCeiling(0))
        assertEquals(1, paged.columnSpanCeiling(3))
        assertEquals(4, scrolling.columnSpanCeiling(0))
        assertEquals(4, scrolling.columnSpanCeiling(12))
    }

    @Test
    fun `backdrop and music cards read the page's current choice`() {
        val page = { look: GridPageSettings ->
            state(listOf(tile(game)), level = EditorLevel.PAGE).copy(pageSettings = mapOf(0 to look))
        }
        fun picker(grid: CustomGridState, id: EditorCardId) =
            (grid.editorStrip.first { it.id == id } as EditorCard.Picker).display

        assertEquals(
            EditorValue.ThemeOrNone(R.string.home_editor_value_backdrop_theme, R.string.home_editor_value_backdrop_none),
            picker(state(listOf(tile(game)), level = EditorLevel.PAGE), EditorCardId.BACKDROP)
        )
        assertEquals(
            EditorValue.Text(R.string.home_editor_value_backdrop_cover_glow),
            picker(page(GridPageSettings(backgroundKind = PageBackgroundKind.COVER_GLOW)), EditorCardId.BACKDROP)
        )
        assertEquals(
            EditorValue.Text(R.string.home_editor_value_backdrop_game_art),
            picker(page(GridPageSettings(backgroundKind = PageBackgroundKind.GAME_ART, backgroundGameId = 3L)), EditorCardId.BACKDROP)
        )
        assertEquals(
            EditorValue.Text(R.string.home_editor_value_backdrop_image),
            picker(page(GridPageSettings(backgroundKind = PageBackgroundKind.FILE, backgroundPath = "/b.png")), EditorCardId.BACKDROP)
        )
        assertEquals(
            EditorValue.Text(R.string.home_editor_value_music_launcher),
            picker(page(GridPageSettings()), EditorCardId.MUSIC)
        )
        assertEquals(
            EditorValue.Text(R.string.home_editor_value_music_tile),
            picker(page(GridPageSettings(audioKind = PageAudioKind.TILE)), EditorCardId.MUSIC)
        )
        assertEquals(
            EditorValue.Named("Green Hill"),
            picker(page(GridPageSettings(audioKind = PageAudioKind.THEME, audioPath = "/music/Green Hill.ogg")), EditorCardId.MUSIC)
        )
        assertEquals(
            EditorValue.Text(R.string.home_editor_value_music_silent),
            picker(page(GridPageSettings(audioKind = PageAudioKind.SILENT)), EditorCardId.MUSIC)
        )
    }

    @Test
    fun `blur needs a picture and dim needs any backdrop of the page's own`() {
        fun sliders(look: GridPageSettings): Pair<EditorCard.Slider, EditorCard.Slider> {
            val grid = state(listOf(tile(game)), level = EditorLevel.PAGE).copy(pageSettings = mapOf(0 to look))
            return grid.editorStrip.first { it.id == EditorCardId.BLUR } as EditorCard.Slider to
                grid.editorStrip.first { it.id == EditorCardId.DIM } as EditorCard.Slider
        }

        val (noneBlur, noneDim) = sliders(GridPageSettings())
        assertEquals(R.string.home_editor_value_blur_images_only, noneBlur.disabledRes)
        assertEquals(R.string.home_editor_value_dim_no_backdrop, noneDim.disabledRes)
        assertFalse(noneBlur.engages)
        assertFalse(noneDim.engages)

        val (glowBlur, glowDim) = sliders(GridPageSettings(backgroundKind = PageBackgroundKind.COVER_GLOW))
        assertEquals(R.string.home_editor_value_blur_images_only, glowBlur.disabledRes)
        assertNull(glowDim.disabledRes)

        listOf(PageBackgroundKind.FILE, PageBackgroundKind.GAME_ART).forEach { kind ->
            val (blur, dim) = sliders(GridPageSettings(backgroundKind = kind, backgroundPath = "/b.png"))
            assertNull(blur.disabledRes)
            assertNull(dim.disabledRes)
            assertTrue(blur.engages)
            assertTrue(dim.engages)
        }
    }

    @Test
    fun `all pages cards show a pending draft over the applied config`() {
        val applied = CustomGridConfig(columns = GridAxis.Fixed(4), rows = GridAxis.Fixed(2))
        val draft = applied.copy(columns = GridAxis.Fixed(6))
        val grid = state(emptyList(), level = EditorLevel.ALL).copy(gridConfig = applied)
        val drafted = grid.copy(editor = grid.editor?.copy(draftConfig = draft))

        fun columns(state: CustomGridState) =
            (state.editorStrip.first { it.id == EditorCardId.COLUMNS } as EditorCard.Stepper).display

        assertEquals(EditorValue.Count(4), columns(grid))
        assertEquals(EditorValue.Count(6), columns(drafted))
        assertEquals(applied, drafted.gridConfig)
    }

    @Test
    fun `a draft choice card shows its draft while engaged`() {
        val grid = state(listOf(tile(HomeTileTargetRef.Collection(collectionId = 3L, coverSource = picture))))
        val cover = grid.editorStrip.first { it.id == EditorCardId.COVER } as EditorCard.Choice
        val engaged = grid.copy(
            editor = grid.editor?.copy(solo = EditorSolo(EditorCardId.COVER, cover.selected, draft = 0))
        )

        assertEquals(COVER_CUSTOM, cover.selected)
        assertEquals(0, (engaged.editorStrip.first { it.id == EditorCardId.COVER } as EditorCard.Choice).selected)
    }

    @Test
    fun `a scrolling section's backdrop card reads the section the cursor is in`() {
        val scrolling = state(emptyList(), scrollAxis = HomeScrollAxis.VERTICAL, level = EditorLevel.PAGE)
            .copy(
                sectionSettings = mapOf(2 to GridPageSettings(backgroundKind = PageBackgroundKind.COVER_GLOW)),
                cell = GridCell(0, 3)
            )
        val backdrop = scrolling.editorStrip.first { it.id == EditorCardId.BACKDROP } as EditorCard.Picker

        assertEquals(EditorValue.Text(R.string.home_editor_value_backdrop_cover_glow), backdrop.display)
    }

    @Test
    fun `a horizontally scrolling grid offers a new section at the column band under the cursor`() {
        val narrow = { id: Long, column: Int, row: Int ->
            HomeTile(
                id = id,
                pageIndex = 0,
                rect = TileRect(column, row),
                target = HomeTileTargetRef.Game(id),
                kind = HomeGridKind.SCROLL
            )
        }
        val grid = state(
            listOf(narrow(1L, 0, 0), narrow(2L, 1, 1), narrow(3L, 2, 2)),
            scrollAxis = HomeScrollAxis.HORIZONTAL,
            level = EditorLevel.PAGE
        )

        assertNull(grid.newSectionStart)
        assertEquals(2, grid.copy(cell = GridCell(2, 0)).newSectionStart)
        assertTrue(EditorCardId.NEW_SECTION in grid.copy(cell = GridCell(2, 3)).editorStrip.map { it.id })
    }

    @Test
    fun `a tile spanning the cursor's column joins the bands, so no section starts inside it`() {
        val wide = HomeTile(
            id = 1L,
            pageIndex = 0,
            rect = TileRect(0, 0, 3, 1),
            target = game,
            kind = HomeGridKind.SCROLL
        )
        val grid = state(listOf(wide), scrollAxis = HomeScrollAxis.HORIZONTAL, level = EditorLevel.PAGE)

        assertNull(grid.copy(cell = GridCell(2, 1)).newSectionStart)
        assertEquals(3, grid.copy(cell = GridCell(3, 1)).newSectionStart)
    }

    @Test
    fun `the page level offers backdrop, blur, dim, music and deleting the page`() {
        val grid = state(listOf(tile(game)), level = EditorLevel.PAGE)

        assertEquals(
            listOf(
                EditorCardId.BACKDROP,
                EditorCardId.BLUR,
                EditorCardId.DIM,
                EditorCardId.MUSIC,
                EditorCardId.DELETE_PAGE
            ),
            grid.editorStrip.map { it.id }
        )
    }

    @Test
    fun `the only page cannot be deleted and a scrolling grid offers its section look and music`() {
        val single = state(listOf(tile(game)), pages = 1, level = EditorLevel.PAGE)
        val scrolling = state(
            listOf(tile(game, kind = HomeGridKind.SCROLL)),
            scrollAxis = HomeScrollAxis.VERTICAL,
            level = EditorLevel.PAGE
        )
        val scrollIds = scrolling.editorStrip.map { it.id }

        assertTrue(EditorCardId.DELETE_PAGE !in single.editorStrip.map { it.id })
        assertTrue(EditorCardId.BACKDROP in scrollIds)
        assertTrue(EditorCardId.MUSIC in scrollIds)
        assertTrue(EditorCardId.BLUR in scrollIds)
        assertTrue(EditorCardId.DELETE_PAGE !in scrollIds)
    }

    @Test
    fun `unset blur and dim both read as default one step below zero`() {
        val grid = state(listOf(tile(game)), level = EditorLevel.PAGE)
        val blur = grid.editorStrip.first { it.id == EditorCardId.BLUR } as EditorCard.Slider
        val dim = grid.editorStrip.first { it.id == EditorCardId.DIM } as EditorCard.Slider

        assertNull(blur.value)
        assertEquals(R.string.home_editor_value_blur_default, blur.unsetRes)
        assertEquals(R.string.home_editor_value_dim_default, dim.unsetRes)
        assertEquals(-blur.step, blur.position)
        assertNull(blur.valueAt(blur.lowest))
        assertEquals(0, blur.valueAt(0))
        assertEquals(-dim.step, dim.position)
        assertNull(dim.valueAt(dim.lowest))
    }

    @Test
    fun `the page sliders read the page's stored blur and dim`() {
        val grid = state(listOf(tile(game)), level = EditorLevel.PAGE)
            .copy(pageSettings = mapOf(0 to GridPageSettings(blurPercent = 30, dimPercent = 55)))

        assertEquals(30, (grid.editorStrip.first { it.id == EditorCardId.BLUR } as EditorCard.Slider).value)
        assertEquals(55, (grid.editorStrip.first { it.id == EditorCardId.DIM } as EditorCard.Slider).value)
    }

    @Test
    fun `the focus game card appears only on a collection being played through`() {
        val playing = state(
            listOf(tile(HomeTileTargetRef.Collection(collectionId = 3L, focusGameId = 11L))),
            level = EditorLevel.PAGE
        )
        val idle = state(listOf(tile(HomeTileTargetRef.Collection(collectionId = 3L))), level = EditorLevel.PAGE)

        assertTrue(EditorCardId.FOCUS_GAME in playing.editorStrip.map { it.id })
        assertTrue(EditorCardId.FOCUS_GAME !in idle.editorStrip.map { it.id })
    }

    @Test
    fun `a stored section other than the first can be deleted, and a new one starts below it`() {
        val scrolling = state(emptyList(), scrollAxis = HomeScrollAxis.VERTICAL, level = EditorLevel.PAGE)
            .copy(sectionSettings = mapOf(2 to GridPageSettings()))
        val inFirst = scrolling.copy(cell = GridCell(0, 1))
        val inSecond = scrolling.copy(cell = GridCell(0, 2))
        val belowSecond = scrolling.copy(cell = GridCell(0, 3))

        assertTrue(EditorCardId.DELETE_SECTION !in inFirst.editorStrip.map { it.id })
        assertTrue(EditorCardId.NEW_SECTION in inFirst.editorStrip.map { it.id })
        assertTrue(EditorCardId.DELETE_SECTION in inSecond.editorStrip.map { it.id })
        assertTrue(EditorCardId.NEW_SECTION !in inSecond.editorStrip.map { it.id })
        assertEquals(3, belowSecond.newSectionStart)
    }

    @Test
    fun `hidden tiles are offered at the page level with their count`() {
        val hidden = HomeTile(id = 2L, pageIndex = 0, rect = TileRect(6, 0), target = HomeTileTargetRef.Game(8L))
        val grid = state(listOf(tile(game), hidden), level = EditorLevel.PAGE)
        val card = grid.editorStrip.first { it.id == EditorCardId.HIDDEN_TILES } as EditorCard.Picker

        assertEquals(EditorValue.Count(1), card.display)
    }

    @Test
    fun `the all pages level offers the grid's shared settings and the strip is empty outside edit mode`() {
        assertEquals(
            listOf(
                EditorCardId.COLUMNS,
                EditorCardId.ROWS,
                EditorCardId.EMPTY_SLOTS,
                EditorCardId.AUTO_FIT,
                EditorCardId.AUTO_ADD,
                EditorCardId.KEEP_PAGES,
                EditorCardId.BUTTONS
            ),
            state(listOf(tile(game)), level = EditorLevel.ALL).editorStrip.map { it.id }
        )
        assertTrue(state(listOf(tile(game))).copy(editor = null).editorStrip.isEmpty())
    }

    @Test
    fun `keeping blank pages is not offered while the grid scrolls`() {
        val scrolling = state(emptyList(), level = EditorLevel.ALL)
            .copy(gridConfig = CustomGridConfig(columns = GridAxis.Fixed(4), rows = GridAxis.Scroll))

        assertTrue(EditorCardId.KEEP_PAGES !in scrolling.editorStrip.map { it.id })
    }

    @Test
    fun `the axis cards read their step and show fit screen, scroll or a count`() {
        val grid = state(emptyList(), level = EditorLevel.ALL)
            .copy(gridConfig = CustomGridConfig(columns = GridAxis.Fill, rows = GridAxis.Fixed(3)))
        val columns = grid.editorStrip.first { it.id == EditorCardId.COLUMNS } as EditorCard.Stepper
        val rows = grid.editorStrip.first { it.id == EditorCardId.ROWS } as EditorCard.Stepper

        assertEquals(GridAxis.Fill.stepIndex, columns.value)
        assertEquals(EditorValue.Text(R.string.home_editor_value_axis_fill), columns.display)
        assertEquals(EditorValue.Count(3), rows.display)
    }

    @Test
    fun `a paged grid shows a thumbnail per page then a new page`() {
        val thumbs = pageThumbs(state(listOf(tile(game)), pages = 3))

        assertEquals(listOf(0, 1, 2, 3), thumbs.map { it.page })
        assertEquals(listOf(false, false, false, true), thumbs.map { it.isNew })
        assertEquals(listOf(TileRect(0, 0)), thumbs.first().tiles)
    }

    @Test
    fun `a scrolling grid shows its whole canvas as one thumbnail`() {
        val scrolling = state(
            listOf(tile(game, kind = HomeGridKind.SCROLL)),
            scrollAxis = HomeScrollAxis.VERTICAL
        )
        val thumbs = pageThumbs(scrolling)

        assertEquals(1, thumbs.size)
        assertFalse(thumbs.single().isNew)
        assertEquals(scrolling.canvasRows, thumbs.single().rows)
    }

    @Test
    fun `an empty cell has no tile cards`() {
        assertTrue(state(emptyList()).editorStrip.isEmpty())
    }

    @Test
    fun `the hold target is the focused destructive card while nothing covers the strip`() {
        val grid = state(listOf(tile(game)))
        val removeIndex = grid.editorStrip.indexOfFirst { it.id == EditorCardId.REMOVE }
        val onRemove = grid.copy(editor = GridEditorState(area = EditorArea.STRIP, cardIndex = removeIndex))

        assertEquals(EditorCardId.REMOVE, onRemove.editorHoldTarget)
        assertNull(onRemove.copy(editor = onRemove.editor?.copy(area = EditorArea.GRID)).editorHoldTarget)
        assertNull(onRemove.copy(editor = onRemove.editor?.copy(cardIndex = 0)).editorHoldTarget)
        assertNull(onRemove.copy(showPicker = true).editorHoldTarget)
        assertNull(onRemove.copy(folderChooser = FolderChooserState(tileId = 1L)).editorHoldTarget)
        assertNull(onRemove.copy(editMode = TileEditMode.MOVE, editingTileId = 1L).editorHoldTarget)
    }
}

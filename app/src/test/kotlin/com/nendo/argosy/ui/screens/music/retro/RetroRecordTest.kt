package com.nendo.argosy.ui.screens.music.retro

import com.nendo.argosy.domain.model.MusicAlbum
import com.nendo.argosy.domain.model.MusicArt
import com.nendo.argosy.domain.model.MusicColumnKind
import com.nendo.argosy.domain.model.MusicSourceKind
import com.nendo.argosy.ui.screens.music.MusicContentsUiState
import com.nendo.argosy.ui.screens.music.MusicStackUi
import com.nendo.argosy.ui.screens.music.fixtureColumn
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RetroRecordTest {

    private val side = 96
    private val label = RecordLabel(intArrayOf(1, 2, 3, 4), 2)

    private fun art(name: String) = MusicArt.Remote(url = "https://music/$name", cacheKey = name)

    private fun album(name: String, art: MusicArt?) = MusicAlbum(
        key = name,
        source = MusicSourceKind.NAVIDROME,
        id = name,
        title = name,
        artist = null,
        artistId = null,
        year = null,
        genre = null,
        trackCount = 1,
        durationSec = 0,
        art = art,
        playCount = 0,
        downloaded = false
    )

    @Test
    fun `a record is round with a hole in the middle`() {
        val pixels = recordPixels(label, side, step = 0)

        assertEquals(0, pixels[0])
        assertEquals(0, pixels[side * side - 1])
        assertEquals(0, pixels[side / 2 * side + side / 2])
        assertNotEquals(0, pixels[side / 2 * side + 1])
    }

    @Test
    fun `the label turns and the grooves stay`() {
        val still = recordPixels(label, side, step = 0)
        val half = recordPixels(label, side, step = RECORD_STEPS / 2)
        val onLabel = (side / 2 - 10) * side + side / 2 - 10

        assertEquals(1, still[onLabel])
        assertEquals(4, half[onLabel])
        assertEquals(still[side / 2 * side + 5], half[side / 2 * side + 5])
        assertFalse(still.contentEquals(recordPixels(label, side, step = 1)))
        assertArrayEquals(still, recordPixels(label, side, step = 0))
    }

    @Test
    fun `an artist's photo is on the front and an album on the record`() {
        val column = fixtureColumn(kind = MusicColumnKind.ARTIST, key = "artist:1")
            .copy(photo = art("photo"), sleeves = listOf(art("a"), art("b"), art("c")))
        val sleeves = shelfSleeves(column, null)

        assertEquals(art("photo"), sleeves.front)
        assertEquals(art("a"), sleeves.record)
        assertEquals(listOf(art("a"), art("b")), sleeves.behind)
    }

    @Test
    fun `an album column has no sleeve behind it`() {
        val column = fixtureColumn(kind = MusicColumnKind.ALBUM, key = "album:1").copy(sleeves = listOf(art("a")))

        assertEquals(RetroSleeves(art("a"), emptyList(), art("a")), shelfSleeves(column, null))
    }

    @Test
    fun `flipping puts the chosen album on the front, with or without a picture`() {
        val albums = listOf(album("a", art("a")), album("b", null), album("c", art("c")))
        val column = fixtureColumn(kind = MusicColumnKind.ARTIST, key = "artist:1").copy(photo = art("photo"))

        assertEquals(art("a"), shelfSleeves(column, MusicStackUi(column.key, albums, 0)).front)
        val flipped = shelfSleeves(column, MusicStackUi(column.key, albums, 1))
        assertNull(flipped.front)
        assertEquals(listOf(art("c")), flipped.behind)
    }

    @Test
    fun `an opened column shows the album under the cursor and a playlist its own sleeves`() {
        val artist = fixtureColumn(kind = MusicColumnKind.ARTIST, key = "artist:1")
        val opened = MusicContentsUiState(artist, albums = listOf(album("a", art("a")), album("b", art("b"))), albumIndex = 1)
        val playlist = MusicContentsUiState(fixtureColumn().copy(sleeves = listOf(art("p"))))

        assertEquals(art("b"), openedSleeves(opened).front)
        assertEquals(art("p"), openedSleeves(playlist).front)
    }

    @Test
    fun `a sleeve without a picture keeps its color`() {
        assertEquals(plainSleeveColor("Road"), plainSleeveColor("Road"))
        assertNotEquals(plainSleeveColor("Road"), plainSleeveColor("Sunday"))
    }
}

package com.nendo.argosy.data.remote.jellyfin

import com.nendo.argosy.data.local.entity.MediaItemEntity
import com.nendo.argosy.data.local.entity.MediaItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JellyfinSeasonPlacementTest {

    private fun row(itemId: String, type: MediaItemType, number: Int?) = MediaItemEntity(
        ownerUserId = OWNER,
        itemId = itemId,
        parentId = SERIES,
        seriesId = SERIES,
        itemType = type.wireValue,
        name = itemId,
        sortName = itemId,
        indexNumber = number
    )

    @Test
    fun `an episode reporting its series as parent is never filed under the series`() {
        val placement = JellyfinSeasonPlacement.EMPTY

        assertNull(placement.parentFor(seasonNumber = 5, reportedParent = SERIES, seriesId = SERIES))
    }

    @Test
    fun `an unnumbered episode reporting its series as parent is never filed under the series`() {
        val placement = JellyfinSeasonPlacement.of(
            listOf(row("s1", MediaItemType.SEASON, 1), row("s2", MediaItemType.SEASON, 2))
        )

        assertNull(placement.parentFor(seasonNumber = null, reportedParent = SERIES, seriesId = SERIES))
    }

    @Test
    fun `an episode reporting its series as parent is placed by its season number`() {
        val placement = JellyfinSeasonPlacement.of(
            listOf(row("s1", MediaItemType.SEASON, 1), row("s5", MediaItemType.SEASON, 5))
        )

        assertEquals("s5", placement.parentFor(seasonNumber = 5, reportedParent = SERIES, seriesId = SERIES))
    }

    @Test
    fun `a reported season id stands when the number has no container`() {
        val placement = JellyfinSeasonPlacement.of(listOf(row("s1", MediaItemType.SEASON, 1)))

        assertEquals("s9", placement.parentFor(seasonNumber = 9, reportedParent = "s9", seriesId = SERIES))
    }

    @Test
    fun `episodes among the rows read are not taken for season containers`() {
        val placement = JellyfinSeasonPlacement.of(
            listOf(row("s1", MediaItemType.SEASON, 1), row("e5", MediaItemType.EPISODE, 5))
        )

        assertNull(placement.parentFor(seasonNumber = 5, reportedParent = SERIES, seriesId = SERIES))
    }

    private companion object {
        const val OWNER = "owner"
        const val SERIES = "series"
    }
}

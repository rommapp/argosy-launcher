package com.nendo.argosy.data.local.dao

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MissingLocalGameListingTest {

    private val excluded = "NOT $LOCAL_FILE_MISSING_SQL"

    @Test
    fun `the missing predicate names only local games without their file`() {
        assertEquals("(source = 'LOCAL_ONLY' AND hasFileOnDisk = 0)", LOCAL_FILE_MISSING_SQL)
    }

    @Test
    fun `every library scope leaves missing local games out`() {
        listOf(
            LISTED_SQL,
            ALL_LIST_SCOPE_SQL,
            PLAYABLE_LIST_SCOPE_SQL,
            FAVORITES_LIST_SCOPE_SQL,
            PLATFORM_LIST_SCOPE_SQL,
            PLATFORM_PLAYABLE_LIST_SCOPE_SQL,
            PLATFORM_FAVORITES_LIST_SCOPE_SQL,
            CATEGORY_SCOPE_SQL,
            LIBRARY_LINK_CANDIDATE_SCOPE_SQL
        ).forEach { scope -> assertTrue(scope, excluded in scope) }
    }

    @Test
    fun `no game query filters hidden games without also leaving missing local games out`() {
        val source = File(GAME_DAO_SOURCE).readText()
        assertTrue(
            "GameDao filters hidden games inline; use LISTED_SQL",
            INLINE_NOT_HIDDEN !in source
        )
    }

    private companion object {
        const val GAME_DAO_SOURCE = "src/main/kotlin/com/nendo/argosy/data/local/dao/GameDao.kt"
        const val INLINE_NOT_HIDDEN =
            "NOT EXISTS (SELECT 1 FROM user_roms_hidden h WHERE h.gameId = games.id"
    }
}

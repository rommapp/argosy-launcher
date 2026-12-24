package com.nendo.argosy.data.local.dao

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every `save_cache` query about one game names the account it is for, or is on [EVERY_ACCOUNT].
 */
class SaveCacheOwnerScopeTest {

    private data class DaoQuery(val sql: String, val function: String, val parameters: String)

    private val source = listOf(
        File("src/main/kotlin/com/nendo/argosy/data/local/dao/SaveCacheDao.kt"),
        File("app/src/main/kotlin/com/nendo/argosy/data/local/dao/SaveCacheDao.kt")
    ).first { it.exists() }.readText()

    private val gameQueries = QUERY.findAll(source)
        .map { DaoQuery(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }
        .filter { query -> ONE_GAME.any { it in query.sql.substringAfter("WHERE", "") } }
        .toList()

    @Test
    fun `a query about one game takes the account and uses it`() {
        assertTrue("found only ${gameQueries.size} queries", gameQueries.size > 20)

        val unscoped = gameQueries
            .filterNot { "ownerUserId" in it.parameters && ":ownerUserId" in it.sql }
            .map { it.function }
            .toSet()

        assertEquals(EVERY_ACCOUNT, unscoped)
    }

    private companion object {
        val ONE_GAME = listOf("gameId = :gameId", "\$OF_VERSION_SQL")

        val EVERY_ACCOUNT = setOf(
            "getByGameForEveryOwner",
            "countByGame",
            "countByVersion",
            "deleteByGame",
            "countNeedingRemoteSyncForGame"
        )

        val QUERY = Regex("""@Query\(((?:(?!@Query\().)*?)\)\s*(?:suspend\s+)?fun\s+(\w+)\(([^)]*)\)""", RegexOption.DOT_MATCHES_ALL)
    }
}

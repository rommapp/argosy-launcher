package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class Migration240To241Test {

    private fun statements(): List<String> {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_240_241.migrate(db)
        return captured
    }

    @Test
    fun `the romm steam games table is created keyed by rom id with one row per steam app`() {
        assertEquals(
            listOf(
                "CREATE TABLE IF NOT EXISTS `romm_steam_games` (" +
                    "`rommId` INTEGER NOT NULL, `steamAppId` INTEGER NOT NULL, `name` TEXT NOT NULL, " +
                    "`rommPlatformId` INTEGER NOT NULL, `lastBackupChangeNumber` INTEGER, " +
                    "PRIMARY KEY(`rommId`))",
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_romm_steam_games_steamAppId` " +
                    "ON `romm_steam_games` (`steamAppId`)"
            ),
            statements()
        )
    }

    @Test
    fun `the migration is registered and leaves no gap`() {
        assertEquals(Migration_240_241, MigrationRegistry.byKey(240, 241))
        MigrationRegistry.assertContiguous(MigrationRegistry.ALL.last().endVersion)
    }
}

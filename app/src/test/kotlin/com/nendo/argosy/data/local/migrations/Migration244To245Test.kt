package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class Migration244To245Test {

    private fun statements(): List<String> {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_244_245.migrate(db)
        return captured
    }

    @Test
    fun `profiles gain an Auto target and games gain an Auto tuning table`() {
        assertEquals(
            listOf(
                "ALTER TABLE `performance_profiles` ADD COLUMN `autoTargetFps` INTEGER",
                "CREATE TABLE IF NOT EXISTS `auto_tuning_games` (" +
                    "`gameId` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `targetFps` INTEGER NOT NULL, " +
                    "`board` TEXT NOT NULL, `fingerprint` TEXT NOT NULL, `ceilingKey` TEXT, `memory` TEXT, " +
                    "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`gameId`))"
            ),
            statements()
        )
    }

    @Test
    fun `the migration is registered and ends the chain`() {
        assertEquals(Migration_244_245, MigrationRegistry.byKey(244, 245))
        MigrationRegistry.assertContiguous(245)
    }
}

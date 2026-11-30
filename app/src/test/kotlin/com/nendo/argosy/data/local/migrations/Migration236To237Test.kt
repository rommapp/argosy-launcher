package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class Migration236To237Test {

    private fun statements(): List<String> {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_236_237.migrate(db)
        return captured
    }

    @Test
    fun `games gain an unset playable in Peanuts flag`() {
        assertEquals(
            listOf("ALTER TABLE `games` ADD COLUMN `playableInPeanuts` INTEGER NOT NULL DEFAULT 0"),
            statements()
        )
    }

    @Test
    fun `the migration is registered`() {
        assertEquals(Migration_236_237, MigrationRegistry.byKey(236, 237))
    }
}

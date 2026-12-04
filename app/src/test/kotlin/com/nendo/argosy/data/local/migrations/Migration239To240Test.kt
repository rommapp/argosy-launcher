package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class Migration239To240Test {

    private fun statements(): List<String> {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_239_240.migrate(db)
        return captured
    }

    @Test
    fun `firmware rows gain a local flag that existing rows read as server rows`() {
        assertEquals(
            listOf("ALTER TABLE `firmware` ADD COLUMN `isLocal` INTEGER NOT NULL DEFAULT 0"),
            statements()
        )
    }

    @Test
    fun `the migration is registered`() {
        assertEquals(Migration_239_240, MigrationRegistry.byKey(239, 240))
    }
}

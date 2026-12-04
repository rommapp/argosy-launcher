package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class Migration238To239Test {

    private fun statements(): List<String> {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_238_239.migrate(db)
        return captured
    }

    @Test
    fun `games gain a nullable metadata state and nothing else changes`() {
        assertEquals(listOf("ALTER TABLE `games` ADD COLUMN `metadataState` INTEGER"), statements())
    }

    @Test
    fun `the migration is registered`() {
        assertEquals(Migration_238_239, MigrationRegistry.byKey(238, 239))
    }
}

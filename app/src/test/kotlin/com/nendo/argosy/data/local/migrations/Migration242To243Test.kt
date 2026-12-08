package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class Migration242To243Test {

    private fun statements(): List<String> {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_242_243.migrate(db)
        return captured
    }

    @Test
    fun `existing platforms keep converting compressed switch dumps`() {
        assertEquals(
            listOf("ALTER TABLE platforms ADD COLUMN decompressNsw INTEGER NOT NULL DEFAULT 1"),
            statements()
        )
    }

    @Test
    fun `the migration is registered and leaves no gap`() {
        assertEquals(Migration_242_243, MigrationRegistry.byKey(242, 243))
        MigrationRegistry.assertContiguous(MigrationRegistry.ALL.last().endVersion)
    }
}

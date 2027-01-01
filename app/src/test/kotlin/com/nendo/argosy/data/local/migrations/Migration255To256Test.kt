package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class Migration255To256Test {

    @Test
    fun `platforms and queued downloads get a format, none of them set`() {
        val statements = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { statements += firstArg<String>() }

        Migration_255_256.migrate(db)

        assertEquals(
            listOf(
                "ALTER TABLE `platforms` ADD COLUMN `downloadFormat` TEXT",
                "ALTER TABLE `download_queue` ADD COLUMN `format` TEXT",
                "ALTER TABLE `download_queue` ADD COLUMN `sourceFileName` TEXT"
            ),
            statements
        )
    }

    @Test
    fun `the migration is registered and keeps the chain contiguous`() {
        assertEquals(Migration_255_256, MigrationRegistry.byKey(255, 256))
        MigrationRegistry.assertContiguous(MigrationRegistry.ALL.last().endVersion)
    }
}

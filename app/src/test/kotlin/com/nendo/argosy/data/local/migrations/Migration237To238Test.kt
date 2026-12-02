package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration237To238Test {

    private fun statements(): List<String> {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_237_238.migrate(db)
        return captured
    }

    @Test
    fun `grid pages gain a kind, a section start, a blur and a dim`() {
        val sql = statements()

        assertTrue("ALTER TABLE `home_grid_pages` ADD COLUMN `gridKind` TEXT NOT NULL DEFAULT 'PAGED'" in sql)
        assertTrue("ALTER TABLE `home_grid_pages` ADD COLUMN `startLine` INTEGER NOT NULL DEFAULT 0" in sql)
        assertTrue("ALTER TABLE `home_grid_pages` ADD COLUMN `blurPercent` INTEGER" in sql)
        assertTrue("ALTER TABLE `home_grid_pages` ADD COLUMN `dimPercent` INTEGER" in sql)
    }

    @Test
    fun `the page index is re-keyed after the kind and start columns exist`() {
        val sql = statements()
        val drop = sql.indexOf("DROP INDEX IF EXISTS `index_home_grid_pages_ownerUserId_sortOrder`")
        val index = "`index_home_grid_pages_ownerUserId_gridKind_sortOrder_startLine`"
        val create = sql.indexOfFirst {
            it.startsWith("CREATE UNIQUE INDEX IF NOT EXISTS $index") &&
                it.endsWith("(`ownerUserId`, `gridKind`, `sortOrder`, `startLine`)")
        }
        val lastColumn = sql.indexOfFirst { "`startLine`" in it && it.startsWith("ALTER") }

        assertTrue(drop > lastColumn)
        assertTrue(create > drop)
    }

    @Test
    fun `tiles gain an unset fill row flag`() {
        assertTrue("ALTER TABLE `home_tiles` ADD COLUMN `fillRow` INTEGER NOT NULL DEFAULT 0" in statements())
    }

    @Test
    fun `the migration is registered`() {
        assertEquals(Migration_237_238, MigrationRegistry.byKey(237, 238))
    }
}

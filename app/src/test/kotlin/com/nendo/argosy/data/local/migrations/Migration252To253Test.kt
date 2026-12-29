package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Migration252To253Test {

    private val statements: List<String> by lazy {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_252_253.migrate(db)
        captured
    }

    private val table: JSONObject by lazy {
        val json = JSONObject(File("schemas/com.nendo.argosy.data.local.ALauncherDatabase/253.json").readText())
        val entities = json.getJSONObject("database").getJSONArray("entities")
        (0 until entities.length()).map { entities.getJSONObject(it) }
            .single { it.getString("tableName") == "emulator_save_config" }
    }

    @Test
    fun `folders from before the update belong to the whole emulator`() {
        val fields = table.getJSONArray("fields")
        val column = (0 until fields.length()).map { fields.getJSONObject(it) }
            .single { it.getString("columnName") == "platformSlug" }

        assertEquals("''", column.getString("defaultValue"))
        assertTrue(column.getBoolean("notNull"))
        assertTrue("ALTER TABLE `emulator_save_config` ADD COLUMN `platformSlug` TEXT NOT NULL DEFAULT ''" in statements)
    }

    @Test
    fun `the index is replaced by the one the schema declares`() {
        val indices = table.getJSONArray("indices")
        val declared = (0 until indices.length()).map {
            indices.getJSONObject(it).getString("createSql").replace("\${TABLE_NAME}", "emulator_save_config")
        }

        assertEquals(declared, statements.filter { it.startsWith("CREATE") })
        assertTrue("DROP INDEX IF EXISTS `index_emulator_save_config_emulatorId`" in statements)
    }

    @Test
    fun `the migration is registered and keeps the chain contiguous`() {
        assertEquals(Migration_252_253, MigrationRegistry.byKey(252, 253))
        MigrationRegistry.assertContiguous(MigrationRegistry.ALL.last().endVersion)
    }
}

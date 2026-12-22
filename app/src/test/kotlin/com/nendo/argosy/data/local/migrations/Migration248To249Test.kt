package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class Migration248To249Test {

    private fun statements(): List<String> {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_248_249.migrate(db)
        return captured
    }

    @Test
    fun `the column the migration adds is the nullable integer the schema declares`() {
        val schema = JSONObject(File("schemas/com.nendo.argosy.data.local.ALauncherDatabase/249.json").readText())
        val entities = schema.getJSONObject("database").getJSONArray("entities")
        val table = (0 until entities.length()).map { entities.getJSONObject(it) }
            .single { it.getString("tableName") == "platform_libretro_settings" }
        val fields = table.getJSONArray("fields")
        val column = (0 until fields.length()).map { fields.getJSONObject(it) }
            .single { it.getString("columnName") == "blurredFill" }

        assertEquals("INTEGER", column.getString("affinity"))
        assertFalse(column.optBoolean("notNull", false))
        assertEquals(listOf("ALTER TABLE platform_libretro_settings ADD COLUMN blurredFill INTEGER"), statements())
    }

    @Test
    fun `the migration is registered in a contiguous chain`() {
        assertEquals(Migration_248_249, MigrationRegistry.byKey(248, 249))
        MigrationRegistry.assertContiguous(MigrationRegistry.ALL.last().endVersion)
    }
}

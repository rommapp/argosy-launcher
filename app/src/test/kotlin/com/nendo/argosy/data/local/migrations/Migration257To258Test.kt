package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class Migration257To258Test {

    private fun statements(): List<String> {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_257_258.migrate(db)
        return captured
    }

    @Test
    fun `the migration creates the table the schema declares`() {
        val schema = JSONObject(File("schemas/com.nendo.argosy.data.local.ALauncherDatabase/258.json").readText())
        val entities = schema.getJSONObject("database").getJSONArray("entities")
        val declared = (0 until entities.length()).map { entities.getJSONObject(it) }
            .single { it.getString("tableName") == "audiobook_libraries" }
            .getString("createSql").replace("\${TABLE_NAME}", "audiobook_libraries")

        assertEquals(listOf(declared), statements())
    }

    @Test
    fun `the migration is registered and keeps the chain contiguous`() {
        assertEquals(Migration_257_258, MigrationRegistry.byKey(257, 258))
        MigrationRegistry.assertContiguous(MigrationRegistry.ALL.last().endVersion)
    }
}

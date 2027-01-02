package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class Migration258To259Test {

    private fun statements(): List<String> {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_258_259.migrate(db)
        return captured
    }

    @Test
    fun `the migration creates the tables the schema declares`() {
        val schema = JSONObject(File("schemas/com.nendo.argosy.data.local.ALauncherDatabase/259.json").readText())
        val entities = schema.getJSONObject("database").getJSONArray("entities")
        val declared = listOf("audiobook_files", "audiobook_downloads").map { table ->
            (0 until entities.length()).map { entities.getJSONObject(it) }
                .single { it.getString("tableName") == table }
                .getString("createSql").replace("\${TABLE_NAME}", table)
        }

        assertEquals(declared, statements().filter { it.startsWith("CREATE") })
    }

    @Test
    fun `the migration is registered and keeps the chain contiguous`() {
        assertEquals(Migration_258_259, MigrationRegistry.byKey(258, 259))
        MigrationRegistry.assertContiguous(MigrationRegistry.ALL.last().endVersion)
    }
}

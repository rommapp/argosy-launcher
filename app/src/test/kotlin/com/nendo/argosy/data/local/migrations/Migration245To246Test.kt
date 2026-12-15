package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class Migration245To246Test {

    private fun statements(): List<String> {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_245_246.migrate(db)
        return captured
    }

    @Test
    fun `the table the migration creates is the one the schema declares`() {
        val schema = JSONObject(File("schemas/com.nendo.argosy.data.local.ALauncherDatabase/246.json").readText())
        val entities = schema.getJSONObject("database").getJSONArray("entities")
        val declared = (0 until entities.length()).map { entities.getJSONObject(it) }
            .single { it.getString("tableName") == "steam_achievements" }

        assertEquals(
            listOf(declared.getString("createSql").replace("\${TABLE_NAME}", "steam_achievements")),
            statements()
        )
        assertEquals(0, declared.optJSONArray("indices")?.length() ?: 0)
    }

    @Test
    fun `the migration is registered and leaves no gap`() {
        assertEquals(Migration_245_246, MigrationRegistry.byKey(245, 246))
        MigrationRegistry.assertContiguous(MigrationRegistry.ALL.last().endVersion)
    }
}

package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class Migration246To247Test {

    private fun statements(): List<String> {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_246_247.migrate(db)
        return captured
    }

    @Test
    fun `the table the migration creates is the one the schema declares`() {
        val schema = JSONObject(File("schemas/com.nendo.argosy.data.local.ALauncherDatabase/247.json").readText())
        val entities = schema.getJSONObject("database").getJSONArray("entities")
        val declared = (0 until entities.length()).map { entities.getJSONObject(it) }
            .single { it.getString("tableName") == "game_overlay_layouts" }

        assertEquals(
            listOf(declared.getString("createSql").replace("\${TABLE_NAME}", "game_overlay_layouts")),
            statements()
        )
        assertEquals(0, declared.optJSONArray("indices")?.length() ?: 0)
    }

    @Test
    fun `the migration is registered and ends the chain`() {
        assertEquals(Migration_246_247, MigrationRegistry.byKey(246, 247))
        MigrationRegistry.assertContiguous(247)
    }
}

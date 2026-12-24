package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class Migration249To250Test {

    private fun statements(): List<String> {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_249_250.migrate(db)
        return captured
    }

    @Test
    fun `the migration creates the games index the schema declares`() {
        val schema = JSONObject(File("schemas/com.nendo.argosy.data.local.ALauncherDatabase/250.json").readText())
        val entities = schema.getJSONObject("database").getJSONArray("entities")
        val games = (0 until entities.length()).map { entities.getJSONObject(it) }
            .single { it.getString("tableName") == "games" }
        val indices = games.getJSONArray("indices")
        val index = (0 until indices.length()).map { indices.getJSONObject(it) }
            .single { it.getString("name") == "index_games_igdbId_platformSlug" }
        val expected = index.getString("createSql").replace("\${TABLE_NAME}", "games")

        assertEquals(listOf(expected), statements())
    }

    @Test
    fun `the migration is registered and keeps the chain contiguous`() {
        assertEquals(Migration_249_250, MigrationRegistry.byKey(249, 250))
        MigrationRegistry.assertContiguous(MigrationRegistry.ALL.last().endVersion)
    }
}

package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Migration251To252Test {

    private val statements: List<String> by lazy {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_251_252.migrate(db)
        captured
    }

    private val schema: Map<String, JSONObject> by lazy {
        val json = JSONObject(File("schemas/com.nendo.argosy.data.local.ALauncherDatabase/252.json").readText())
        val entities = json.getJSONObject("database").getJSONArray("entities")
        (0 until entities.length()).map { entities.getJSONObject(it) }.associateBy { it.getString("tableName") }
    }

    @Test
    fun `sessions from before the update read as not measured`() {
        val fields = schema.getValue("play_sessions").getJSONArray("fields")
        val column = (0 until fields.length()).map { fields.getJSONObject(it) }
            .single { it.getString("columnName") == "playTimeMeasured" }

        assertEquals("0", column.getString("defaultValue"))
        assertTrue(column.getBoolean("notNull"))
        assertTrue("ALTER TABLE `play_sessions` ADD COLUMN `playTimeMeasured` INTEGER NOT NULL DEFAULT 0" in statements)
    }

    @Test
    fun `the runs table is created as the schema declares it`() {
        val runs = schema.getValue("game_runs")
        val index = runs.getJSONArray("indices").getJSONObject(0).getString("createSql")
        val declared = listOf(runs.getString("createSql"), index).map { it.replace("\${TABLE_NAME}", "game_runs") }

        assertEquals(declared, statements.filter { it.startsWith("CREATE") })
    }

    @Test
    fun `the migration is registered and keeps the chain contiguous`() {
        assertEquals(Migration_251_252, MigrationRegistry.byKey(251, 252))
        MigrationRegistry.assertContiguous(MigrationRegistry.ALL.last().endVersion)
    }
}

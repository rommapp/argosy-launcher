package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Migration250To251Test {

    private val statements: List<String> by lazy {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_250_251.migrate(db)
        captured
    }

    private val schema: Map<String, JSONObject> by lazy {
        val json = JSONObject(File("schemas/com.nendo.argosy.data.local.ALauncherDatabase/251.json").readText())
        val entities = json.getJSONObject("database").getJSONArray("entities")
        (0 until entities.length()).map { entities.getJSONObject(it) }.associateBy { it.getString("tableName") }
    }

    private fun uniqueIndexOf(table: String): String {
        val indices = schema.getValue(table).getJSONArray("indices")
        return (0 until indices.length()).map { indices.getJSONObject(it) }
            .single { it.getBoolean("unique") }
            .getString("createSql")
            .replace("\${TABLE_NAME}", table)
    }

    @Test
    fun `the widened unique indices are the ones the schema declares`() {
        val created = statements.filter { it.startsWith("CREATE UNIQUE INDEX") }.toSet()
        val declared = listOf("save_sync", "save_channels", "state_cache", "pending_conflicts").map(::uniqueIndexOf).toSet()

        assertEquals(declared, created)
    }

    @Test
    fun `snapshot channels are rebuilt as the schema declares them`() {
        val declared = schema.getValue("snapshot_channels").getString("createSql")
            .replace("\${TABLE_NAME}", "snapshot_channels_new")

        assertEquals(declared, statements.single { it.startsWith("CREATE TABLE") })
    }

    @Test
    fun `the main files are known before a record is filled and before the channels move`() {
        val lastMainFile = statements.indexOfLast { it.startsWith("UPDATE `games`") }
        val firstRecord = statements.indexOfFirst { it.startsWith("UPDATE `save_cache`") }
        val channelsDropped = statements.indexOf("DROP TABLE `snapshot_channels`")

        assertTrue(lastMainFile in 0 until firstRecord)
        assertTrue(firstRecord < channelsDropped)
    }

    @Test
    fun `no statement deletes or replaces a row`() {
        assertTrue(statements.none { it.startsWith("DELETE") || it.contains("REPLACE") || it.contains("IGNORE") })
        assertEquals(listOf("DROP TABLE `snapshot_channels`"), statements.filter { it.startsWith("DROP TABLE") })
    }

    @Test
    fun `the migration is registered and keeps the chain contiguous`() {
        assertEquals(Migration_250_251, MigrationRegistry.byKey(250, 251))
        MigrationRegistry.assertContiguous(MigrationRegistry.ALL.last().endVersion)
    }
}

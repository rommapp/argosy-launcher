package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class Migration256To257Test {

    private val tables = setOf(
        "audiobook_servers", "audiobooks", "audiobook_files", "audiobook_chapters", "audiobook_progress",
        "audiobook_sessions"
    )

    private fun statements(): Set<String> {
        val captured = mutableSetOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_256_257.migrate(db)
        return captured
    }

    @Test
    fun `the migration creates the audiobook tables the schema declares`() {
        val schema = JSONObject(File("schemas/com.nendo.argosy.data.local.ALauncherDatabase/257.json").readText())
        val entities = schema.getJSONObject("database").getJSONArray("entities")
        val declared = (0 until entities.length()).map { entities.getJSONObject(it) }
            .filter { it.getString("tableName") in tables }
            .flatMap { entity ->
                val indices = entity.optJSONArray("indices")
                val creates = (0 until (indices?.length() ?: 0)).map { indices!!.getJSONObject(it).getString("createSql") }
                (creates + entity.getString("createSql"))
                    .map { it.replace("\${TABLE_NAME}", entity.getString("tableName")) }
            }

        assertEquals(declared.toSet(), statements())
    }

    @Test
    fun `the migration is registered and keeps the chain contiguous`() {
        assertEquals(Migration_256_257, MigrationRegistry.byKey(256, 257))
        MigrationRegistry.assertContiguous(MigrationRegistry.ALL.last().endVersion)
    }
}

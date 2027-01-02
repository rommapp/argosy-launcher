package com.nendo.argosy.data.local.migrations

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class Migration259To260Test {

    @Test
    fun `a download's folder is a text that may be missing`() {
        val schema = JSONObject(File("schemas/com.nendo.argosy.data.local.ALauncherDatabase/260.json").readText())
        val entities = schema.getJSONObject("database").getJSONArray("entities")
        val fields = (0 until entities.length()).map { entities.getJSONObject(it) }
            .single { it.getString("tableName") == "audiobook_downloads" }.getJSONArray("fields")
        val folder = (0 until fields.length()).map { fields.getJSONObject(it) }.single { it.getString("columnName") == "folder" }

        assertEquals("TEXT", folder.getString("affinity"))
        assertFalse(folder.optBoolean("notNull"))
    }

    @Test
    fun `the migration is registered and keeps the chain contiguous`() {
        assertEquals(Migration_259_260, MigrationRegistry.byKey(259, 260))
        MigrationRegistry.assertContiguous(MigrationRegistry.ALL.last().endVersion)
    }
}

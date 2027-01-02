package com.nendo.argosy.data.local.migrations

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class Migration260To261Test {

    @Test
    fun `a server's second address is a text that may be missing`() {
        val schema = JSONObject(File("schemas/com.nendo.argosy.data.local.ALauncherDatabase/261.json").readText())
        val entities = schema.getJSONObject("database").getJSONArray("entities")
        val fields = (0 until entities.length()).map { entities.getJSONObject(it) }
            .single { it.getString("tableName") == "audiobook_servers" }.getJSONArray("fields")
        val second = (0 until fields.length()).map { fields.getJSONObject(it) }.single { it.getString("columnName") == "secondAddress" }

        assertEquals("TEXT", second.getString("affinity"))
        assertFalse(second.optBoolean("notNull"))
    }

    @Test
    fun `the migration is registered and keeps the chain contiguous`() {
        assertEquals(Migration_260_261, MigrationRegistry.byKey(260, 261))
        MigrationRegistry.assertContiguous(MigrationRegistry.ALL.last().endVersion)
    }
}

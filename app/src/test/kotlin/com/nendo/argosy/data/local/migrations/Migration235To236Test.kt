package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration235To236Test {

    private fun statements(): List<String> {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_235_236.migrate(db)
        return captured
    }

    @Test
    fun `game boy carts lose their stored features so the scratch bits are scanned`() {
        val reset = statements().single()
        assertTrue(reset.startsWith("UPDATE `games` SET `saveFeatures` = NULL"))
        listOf("'gb'", "'gbc'", "'gameboy'", "'game_boy'", "'game-boy'", "'gameboycolor'", "'game_boy_color'", "'game-boy-color'")
            .forEach { assertTrue(it, reset.contains(it)) }
        assertFalse(reset.contains("'gba'"))
    }

    @Test
    fun `the migration is registered`() {
        assertEquals(Migration_235_236, MigrationRegistry.byKey(235, 236))
    }
}

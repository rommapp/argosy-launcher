package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import com.nendo.argosy.data.launcher.SteamLaunchers
import com.nendo.argosy.data.local.entity.GameEntity
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration253To254Test {

    private val statement: String by lazy {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_253_254.migrate(db)
        captured.single()
    }

    @Test
    fun `Steam games marked as installed in GameHub go back to having no launcher`() {
        assertTrue("`steamLauncher` = '${GameEntity.LAUNCHER_UNSPECIFIED}', `launcherSetManually` = 0" in statement)
        listOf("com.xiaoji.egggame", "gamehub.lite", "com.antutu.ABenchMark", "com.ludashi.benchmark", "com.tencent.ig")
            .forEach { assertTrue(it, "'$it'" in statement) }
        assertTrue("`source` = 'STEAM'" in statement)
    }

    @Test
    fun `games in a launcher Argosy still supports keep it`() {
        SteamLaunchers.all.forEach { assertFalse(it.packageName, it.packageName in statement) }
    }

    @Test
    fun `the migration is registered and keeps the chain contiguous`() {
        assertEquals(Migration_253_254, MigrationRegistry.byKey(253, 254))
        MigrationRegistry.assertContiguous(MigrationRegistry.ALL.last().endVersion)
    }
}

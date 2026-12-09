package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class Migration241To242Test {

    private fun statements(): List<String> {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_241_242.migrate(db)
        return captured
    }

    @Test
    fun `profiles and their assignments get their own tables`() {
        assertEquals(
            listOf(
                "CREATE TABLE IF NOT EXISTS `performance_profiles` (" +
                    "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `board` TEXT NOT NULL, `deviceModel` TEXT NOT NULL, " +
                    "`cpuMaxKhz` TEXT NOT NULL, `gpuMaxHz` INTEGER NOT NULL, `performanceMode` TEXT, " +
                    "`fanMode` INTEGER, `fanDuty` INTEGER, `refreshRateHz` INTEGER, `targetFps` INTEGER, " +
                    "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                "CREATE TABLE IF NOT EXISTS `performance_profile_assignments` (" +
                    "`tier` TEXT NOT NULL, `scopeKey` TEXT NOT NULL, `profileId` TEXT NOT NULL, " +
                    "PRIMARY KEY(`tier`, `scopeKey`))",
                "CREATE INDEX IF NOT EXISTS `index_performance_profile_assignments_profileId` " +
                    "ON `performance_profile_assignments` (`profileId`)"
            ),
            statements()
        )
    }

    @Test
    fun `the migration is registered and leaves no gap`() {
        assertEquals(Migration_241_242, MigrationRegistry.byKey(241, 242))
        MigrationRegistry.assertContiguous(MigrationRegistry.ALL.last().endVersion)
    }
}

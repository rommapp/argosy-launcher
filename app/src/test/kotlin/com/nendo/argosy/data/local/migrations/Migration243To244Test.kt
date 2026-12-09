package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class Migration243To244Test {

    private fun statements(): List<String> {
        val captured = mutableListOf<String>()
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        every { db.execSQL(any<String>()) } answers { captured += firstArg<String>() }
        Migration_243_244.migrate(db)
        return captured
    }

    @Test
    fun `romm steam games are re-keyed by owner and carried to the active or only account`() {
        assertEquals(
            listOf(
                "CREATE TABLE IF NOT EXISTS `romm_steam_games_new` (" +
                    "`ownerUserId` INTEGER NOT NULL, `rommId` INTEGER NOT NULL, `steamAppId` INTEGER NOT NULL, " +
                    "`name` TEXT NOT NULL, `rommPlatformId` INTEGER NOT NULL, `lastBackupChangeNumber` INTEGER, " +
                    "PRIMARY KEY(`ownerUserId`, `rommId`))",
                "INSERT INTO `romm_steam_games_new` " +
                    "(`ownerUserId`, `rommId`, `steamAppId`, `name`, `rommPlatformId`, `lastBackupChangeNumber`) " +
                    "SELECT a.`rommUserId`, g.`rommId`, g.`steamAppId`, g.`name`, g.`rommPlatformId`, " +
                    "g.`lastBackupChangeNumber` FROM `romm_steam_games` g " +
                    "JOIN (SELECT `rommUserId` FROM `romm_accounts` " +
                    "WHERE `isActive` = 1 OR (SELECT COUNT(*) FROM `romm_accounts`) = 1 " +
                    "ORDER BY `isActive` DESC LIMIT 1) a",
                "DROP TABLE `romm_steam_games`",
                "ALTER TABLE `romm_steam_games_new` RENAME TO `romm_steam_games`",
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_romm_steam_games_ownerUserId_steamAppId` " +
                    "ON `romm_steam_games` (`ownerUserId`, `steamAppId`)",
                "CREATE TABLE IF NOT EXISTS `performance_profiles_new` (" +
                    "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `board` TEXT NOT NULL, `deviceModel` TEXT NOT NULL, " +
                    "`cpuMaxKhz` TEXT NOT NULL, `gpuMaxHz` INTEGER NOT NULL, `performanceMode` TEXT, " +
                    "`fanMode` INTEGER, `fanDuty` INTEGER, `refreshRateHz` INTEGER, " +
                    "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                "INSERT INTO `performance_profiles_new` " +
                    "(`id`, `name`, `board`, `deviceModel`, `cpuMaxKhz`, `gpuMaxHz`, `performanceMode`, " +
                    "`fanMode`, `fanDuty`, `refreshRateHz`, `createdAt`) " +
                    "SELECT `id`, `name`, `board`, `deviceModel`, `cpuMaxKhz`, `gpuMaxHz`, `performanceMode`, " +
                    "`fanMode`, `fanDuty`, `refreshRateHz`, `createdAt` FROM `performance_profiles`",
                "DROP TABLE `performance_profiles`",
                "ALTER TABLE `performance_profiles_new` RENAME TO `performance_profiles`"
            ),
            statements()
        )
    }

    @Test
    fun `the migration is registered and ends the chain`() {
        assertEquals(Migration_243_244, MigrationRegistry.byKey(243, 244))
        MigrationRegistry.assertContiguous(244)
    }
}

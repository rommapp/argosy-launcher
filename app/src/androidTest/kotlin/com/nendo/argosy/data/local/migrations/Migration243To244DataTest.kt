package com.nendo.argosy.data.local.migrations

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.ALauncherDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TEST_DB = "steam-records-owner-migration-test.db"

@RunWith(AndroidJUnit4::class)
class Migration243To244DataTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ALauncherDatabase::class.java
    )

    private fun ownersAfterMigration(vararg accounts: Pair<Long, Boolean>): List<Long> {
        helper.createDatabase(TEST_DB, 243).use { db ->
            accounts.forEach { (userId, active) ->
                db.execSQL(
                    "INSERT INTO romm_accounts (rommUserId, username, baseUrl, token, isActive, lastLoginAt, createdAt) " +
                        "VALUES ($userId, 'u$userId', 'http://romm', 't', ${if (active) 1 else 0}, 0, 0)"
                )
            }
            db.execSQL(
                "INSERT INTO romm_steam_games (rommId, steamAppId, name, rommPlatformId, lastBackupChangeNumber) " +
                    "VALUES (42, 620, 'Hades', 3, 17)"
            )
        }
        helper.runMigrationsAndValidate(TEST_DB, 244, true, Migration_243_244).use { db ->
            db.query("SELECT ownerUserId, lastBackupChangeNumber FROM romm_steam_games").use { row ->
                val owners = mutableListOf<Long>()
                while (row.moveToNext()) {
                    owners += row.getLong(0)
                    assertEquals(17L, row.getLong(1))
                }
                return owners
            }
        }
    }

    @Test
    fun rows_move_to_the_active_account_when_another_account_is_inactive() {
        assertEquals(listOf(8L), ownersAfterMigration(5L to false, 8L to true))
    }

    @Test
    fun rows_move_to_the_only_account_when_it_is_inactive() {
        assertEquals(listOf(5L), ownersAfterMigration(5L to false))
    }

    @Test
    fun rows_are_dropped_when_several_accounts_exist_and_none_is_active() {
        assertEquals(emptyList<Long>(), ownersAfterMigration(5L to false, 8L to false))
    }

    @Test
    fun rows_are_dropped_when_no_account_exists() {
        assertEquals(emptyList<Long>(), ownersAfterMigration())
    }
}

package com.nendo.argosy.data.local.migrations

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.ALauncherDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TEST_DB = "save-version-migration-test.db"
private const val CERTAIN = 1L
private const val DISC_SET = 2L
private const val NO_FILE_RECORD = 3L
private const val TWO_FILE_RECORDS = 4L
private const val MIXED_DISC_SET = 5L

@RunWith(AndroidJUnit4::class)
class Migration250To251DataTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ALauncherDatabase::class.java
    )

    private val gameIds = listOf(CERTAIN, DISC_SET, NO_FILE_RECORD, TWO_FILE_RECORDS, MIXED_DISC_SET)
    private val channels = listOf("NULL", "'autosave'", "'Boss'")
    private val owners = listOf("NULL", "3", "4")

    private fun pathOf(gameId: Long) =
        if (gameId == DISC_SET || gameId == MIXED_DISC_SET) "/roms/$gameId/game.m3u" else "/roms/$gameId.sfc"

    private fun SupportSQLiteDatabase.insertGame(id: Long) = execSQL(
        "INSERT INTO games (id, platformId, platformSlug, title, sortTitle, searchTitle, localPath, rommId, " +
            "launcherSetManually, source, hasManual, remoteHasSoundtrack, isIdentified, userRating, userDifficulty, " +
            "completion, backlogged, nowPlaying, isFavorite, playCount, playTimeMinutes, addedAt, isMultiDisc, " +
            "achievementCount, earnedAchievementCount, titleIdLocked, hasFileOnDisk, storeEnrichStatus, cheatsFetched, " +
            "raIdVerified, perGameSettingsEnabled, perGameControlsEnabled, syncDirty) " +
            "VALUES ($id, 1, 'snes', 'g', 'g', 'g', '${pathOf(id)}', ${700 + id}, " +
            "0, 'ROMM_SYNCED', 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0)"
    )

    private fun SupportSQLiteDatabase.insertFile(gameId: Long, rommFileId: Long?, localPath: String?) = execSQL(
        "INSERT INTO game_files (gameId, rommFileId, romId, fileName, filePath, category, fileSize, localPath, " +
            "isLaunchTarget, isMultiDisc) VALUES ($gameId, $rommFileId, 0, 'f', 'p', 'game', 1, " +
            "${localPath?.let { "'$it'" } ?: "NULL"}, 1, 0)"
    )

    private fun SupportSQLiteDatabase.insertSnapshotChannel(gameId: Long, owner: Long, label: String, romFileId: Long) = execSQL(
        "INSERT INTO snapshot_channels (ownerUserId, gameId, label, channelId, romFileId, heldSnapshotId, heldSaveHash, " +
            "updatedAt, heldByChoice) VALUES ($owner, $gameId, '$label', 'c-$label', $romFileId, 41, 'hash', 9, 1)"
    )

    private fun SupportSQLiteDatabase.insertRecords(gameId: Long) {
        for (channel in channels) for (owner in owners) {
            val key = "$gameId-${channel.trim('\'')}-$owner"
            execSQL(
                "INSERT INTO save_cache (gameId, emulatorId, cachedAt, saveSize, cachePath, isLocked, cheatsUsed, " +
                    "isHardcore, isRollback, channelName, needsRemoteSync, ownerUserId) " +
                    "VALUES ($gameId, 'e', 0, 1, '$key', 0, 0, 0, 0, $channel, 0, $owner)"
            )
            execSQL(
                "INSERT INTO save_sync (gameId, rommId, emulatorId, channelName, syncStatus, userSelectedRestorePoint, " +
                    "ownerUserId) VALUES ($gameId, 1, 'e', $channel, 'SYNCED', 0, $owner)"
            )
            execSQL(
                "INSERT INTO state_cache (gameId, platformSlug, emulatorId, slotNumber, channelName, cachedAt, stateSize, " +
                    "cachePath, isLocked, ownerUserId) VALUES ($gameId, 'snes', 'e', 1, $channel, 0, 1, '$key', 0, $owner)"
            )
            execSQL(
                "INSERT INTO save_ownership (savePath, emulatorId, ownerUserId, transitionState, updatedAt, gameId, " +
                    "channelName) VALUES ('$key', 'e', $owner, 'stable', 0, $gameId, $channel)"
            )
            execSQL(
                "INSERT INTO state_ownership (statePath, emulatorId, ownerUserId, transitionState, updatedAt, gameId, " +
                    "channelName) VALUES ('$key', 'e', $owner, 'stable', 0, $gameId, $channel)"
            )
            execSQL(
                "INSERT INTO pending_sync_queue (gameId, rommId, syncType, priority, payloadJson, status, retryCount, " +
                    "maxRetries, createdAt, updatedAt, ownerUserId) " +
                    "VALUES ($gameId, 1, 'SAVE_FILE', 0, '{}', 'PENDING', 0, 3, 0, 0, $owner)"
            )
            if (channel != "NULL") {
                execSQL(
                    "INSERT INTO save_channels (ownerUserId, gameId, channelName, isActive, createdAt) " +
                        "VALUES ($owner, $gameId, $channel, 0, 0)"
                )
            }
        }
        for (owner in listOf(0, 3)) for (rommSaveId in listOf("NULL", "50")) {
            execSQL(
                "INSERT INTO pending_conflicts (gameId, rommSaveId, fileName, reason, discoveredAt, dismissed, ownerUserId) " +
                    "VALUES ($gameId, $rommSaveId, 'f', '', 0, 0, $owner)"
            )
        }
    }

    private fun SupportSQLiteDatabase.seed() {
        execSQL(
            "INSERT INTO platforms (id, slug, name, shortName, sortOrder, isVisible, romExtensions, gameCount, syncEnabled, " +
                "combineContent, decompressNsw, skipFullSync) VALUES (1, 'snes', 'SNES', 'SNES', 0, 1, 'sfc', 0, 1, 0, 1, 0)"
        )
        gameIds.forEach { insertGame(it) }
        insertFile(CERTAIN, rommFileId = 61L, localPath = pathOf(CERTAIN))
        insertFile(CERTAIN, rommFileId = 62L, localPath = "/roms/other.sfc")
        insertFile(CERTAIN, rommFileId = 63L, localPath = null)
        insertFile(DISC_SET, rommFileId = 71L, localPath = pathOf(DISC_SET))
        insertFile(NO_FILE_RECORD, rommFileId = null, localPath = pathOf(NO_FILE_RECORD))
        insertFile(TWO_FILE_RECORDS, rommFileId = 81L, localPath = pathOf(TWO_FILE_RECORDS))
        insertFile(TWO_FILE_RECORDS, rommFileId = 82L, localPath = pathOf(TWO_FILE_RECORDS))
        insertSnapshotChannel(CERTAIN, owner = 3L, label = "default", romFileId = 62L)
        insertSnapshotChannel(CERTAIN, owner = 4L, label = "default", romFileId = 61L)
        insertSnapshotChannel(DISC_SET, owner = 3L, label = "default", romFileId = 72L)
        insertSnapshotChannel(DISC_SET, owner = 4L, label = "Boss", romFileId = 72L)
        insertSnapshotChannel(NO_FILE_RECORD, owner = 3L, label = "default", romFileId = 77L)
        insertSnapshotChannel(MIXED_DISC_SET, owner = 3L, label = "default", romFileId = 91L)
        insertSnapshotChannel(MIXED_DISC_SET, owner = 3L, label = "Boss", romFileId = 92L)
        gameIds.forEach { insertRecords(it) }
        execSQL(
            "INSERT INTO save_ownership (savePath, emulatorId, transitionState, updatedAt) VALUES ('/orphan', 'e', 'stable', 0)"
        )
        execSQL(
            "INSERT INTO state_cache (gameId, platformSlug, emulatorId, slotNumber, cachedAt, stateSize, cachePath, isLocked) " +
                "VALUES (-$CERTAIN, 'snes', 'e', 1, 0, 1, 'detached', 0)"
        )
    }

    private fun SupportSQLiteDatabase.longs(sql: String): List<Long> = query(sql).use { row ->
        buildList { while (row.moveToNext()) add(row.getLong(0)) }
    }

    private fun SupportSQLiteDatabase.counts(): Map<String, Long> =
        RECORD_TABLES.associateWith { longs("SELECT COUNT(*) FROM $it").single() }

    private fun migrated(check: (SupportSQLiteDatabase) -> Unit) {
        val before = helper.createDatabase(TEST_DB, 250).use { db ->
            db.seed()
            db.counts()
        }
        helper.runMigrationsAndValidate(TEST_DB, 251, true, Migration_250_251).use { db ->
            assertEquals(before, db.counts())
            check(db)
        }
    }

    @Test
    fun a_main_file_is_filled_only_where_it_is_certain() = migrated { db ->
        assertEquals(listOf(61L, 72L, 0L, 0L, 0L), db.longs("SELECT mainRomFileId FROM games ORDER BY id"))
    }

    @Test
    fun every_record_takes_its_game_s_main_file() = migrated { db ->
        val expected = mapOf(CERTAIN to 61L, DISC_SET to 72L, NO_FILE_RECORD to 0L, TWO_FILE_RECORDS to 0L, MIXED_DISC_SET to 0L)
        for (table in RECORD_TABLES - "snapshot_channels") for ((gameId, romFileId) in expected) {
            assertEquals(
                "$table of game $gameId",
                listOf(romFileId),
                db.longs("SELECT DISTINCT romFileId FROM $table WHERE gameId = $gameId")
            )
        }
        assertEquals(listOf(0L), db.longs("SELECT romFileId FROM save_ownership WHERE gameId IS NULL"))
        assertEquals(listOf(0L), db.longs("SELECT romFileId FROM state_cache WHERE gameId < 0"))
    }

    @Test
    fun a_record_in_a_version_s_folder_belongs_to_that_version() {
        helper.createDatabase(TEST_DB, 250).use { db ->
            db.seed()
            db.execSQL("DELETE FROM state_ownership")
            db.execSQL(
                "INSERT INTO game_files (id, gameId, rommFileId, romId, fileName, filePath, category, fileSize, isLaunchTarget, " +
                    "isMultiDisc) VALUES (140, $CERTAIN, NULL, 0, 'f', 'p', 'game', 1, 1, 0), (14, $CERTAIN, 64, 0, 'f', 'p', 'game', 1, 1, 0)"
            )
            for (path in listOf("/s/a.state", "/s/variants/14/a.state", "/s/variants/140/a.state")) {
                db.execSQL(
                    "INSERT INTO state_ownership (statePath, emulatorId, transitionState, updatedAt, gameId) " +
                        "VALUES ('$path', 'e', 'stable', 0, $CERTAIN)"
                )
            }
        }
        helper.runMigrationsAndValidate(TEST_DB, 251, true, Migration_250_251).use { db ->
            assertEquals(listOf(61L, 64L, -140L), db.longs("SELECT romFileId FROM state_ownership ORDER BY id"))
        }
    }

    @Test
    fun snapshot_channels_keep_the_file_and_the_snapshot_they_hold() = migrated { db ->
        assertEquals(
            listOf(62L, 61L, 72L, 72L, 77L, 92L, 91L),
            db.longs("SELECT romFileId FROM snapshot_channels ORDER BY gameId, ownerUserId, label")
        )
        assertEquals(
            7L,
            db.longs(
                "SELECT COUNT(*) FROM snapshot_channels WHERE heldSnapshotId = 41 AND heldSaveHash = 'hash' " +
                    "AND heldByChoice = 1 AND updatedAt = 9 AND channelId = 'c-' || label"
            ).single()
        )
    }

    private companion object {
        val RECORD_TABLES = listOf(
            "save_cache", "save_sync", "save_channels", "snapshot_channels", "save_ownership", "state_cache",
            "state_ownership", "pending_sync_queue", "pending_conflicts"
        )
    }
}

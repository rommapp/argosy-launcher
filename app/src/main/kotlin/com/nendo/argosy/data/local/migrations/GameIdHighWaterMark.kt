package com.nendo.argosy.data.local.migrations

import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Holds the `games` AUTOINCREMENT counter at or above every game id in [REFERENCING_TABLES], none
 * of which has a foreign key to `games`. A migration that rebuilds `games` reads the `games` row of
 * `sqlite_sequence` before its DROP and writes that `seq` back after its RENAME.
 */
object GameIdHighWaterMark {

    val REFERENCING_TABLES: List<String> = listOf(
        "save_cache",
        "state_cache",
        "play_sessions",
        "game_runs",
        "home_tiles",
        "save_sync",
        "save_channels",
        "pending_sync_queue",
        "save_ownership",
        "state_ownership"
    )

    fun raiseStatements(): List<String> = listOf(
        "INSERT INTO sqlite_sequence (name, seq) SELECT 'games', 0 " +
            "WHERE NOT EXISTS (SELECT 1 FROM sqlite_sequence WHERE name = 'games')",
        "UPDATE sqlite_sequence SET seq = MAX(seq, ${highestReferencedIdSql()}) WHERE name = 'games'"
    )

    fun raise(db: SupportSQLiteDatabase) {
        raiseStatements().forEach(db::execSQL)
    }

    private fun highestReferencedIdSql(): String =
        REFERENCING_TABLES.joinToString(", ", prefix = "MAX(0, ", postfix = ")") { table ->
            "COALESCE((SELECT MAX(gameId) FROM $table), 0)"
        }
}

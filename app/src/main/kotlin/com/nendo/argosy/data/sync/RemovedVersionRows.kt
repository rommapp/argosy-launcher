package com.nendo.argosy.data.sync

import android.content.Context
import android.content.SharedPreferences
import com.nendo.argosy.data.local.entity.GameFileEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A `game_files` row that was removed: its [rowId], and the file it stood for.
 */
data class RemovedVersionRow(
    val gameId: Long,
    val rowId: Long,
    val rommFileId: Long?,
    val fileName: String
) {
    /**
     * The `romFileId` the records of this file carry.
     */
    val romFileKey: Long get() = rommFileId ?: -rowId
}

@Singleton
class RemovedVersionRows @Inject constructor(@ApplicationContext private val context: Context) {
    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun of(gameId: Long): List<RemovedVersionRow> =
        prefs.all.mapNotNull { (key, value) -> read(key, value as? String) }.filter { it.gameId == gameId }

    /**
     * Written to disk by the time this returns.
     */
    fun add(files: List<GameFileEntity>) {
        if (files.isEmpty()) return
        val editor = prefs.edit()
        files.forEach { editor.putString("${it.gameId}$SEPARATOR${it.id}", "${it.rommFileId ?: ""}$SEPARATOR${it.fileName}") }
        editor.commit()
    }

    fun forget(rows: Collection<RemovedVersionRow>) {
        val editor = prefs.edit()
        rows.forEach { editor.remove("${it.gameId}$SEPARATOR${it.rowId}") }
        editor.apply()
    }

    private fun read(key: String, value: String?): RemovedVersionRow? {
        val gameId = key.substringBefore(SEPARATOR).toLongOrNull() ?: return null
        val rowId = key.substringAfter(SEPARATOR).toLongOrNull() ?: return null
        val fileName = value?.substringAfter(SEPARATOR) ?: return null
        return RemovedVersionRow(gameId, rowId, value.substringBefore(SEPARATOR).toLongOrNull(), fileName)
    }

    private companion object {
        const val PREFS_NAME = "removed_version_rows"
        const val SEPARATOR = '|'
    }
}

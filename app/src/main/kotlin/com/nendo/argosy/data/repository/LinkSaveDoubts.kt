package com.nendo.argosy.data.repository

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The saves in the history that a link match's other player may not have on their side, by content
 * hash, so a copy in another slot is known too.
 */
@Singleton
class LinkSaveDoubts @Inject constructor(@ApplicationContext context: Context) {
    private val doubts by lazy { context.getSharedPreferences("link_save_doubts", Context.MODE_PRIVATE) }

    suspend fun add(contentHash: String, match: String, partnerName: String): Boolean = withContext(Dispatchers.IO) {
        doubts.edit().putString(contentHash, JSONObject().put(MATCH, match).put(PARTNER, partnerName).toString()).commit()
    }

    suspend fun clear(match: String): Unit = withContext(Dispatchers.IO) {
        val edit = doubts.edit()
        read().filterValues { it.getString(MATCH) == match }.keys.forEach(edit::remove)
        edit.commit()
    }

    /**
     * The other player's name for each content hash in doubt.
     */
    suspend fun partners(): Map<String, String> = withContext(Dispatchers.IO) {
        read().mapValues { it.value.getString(PARTNER) }
    }

    private fun read(): Map<String, JSONObject> = doubts.all.mapValues { JSONObject(it.value as String) }

    private companion object {
        const val MATCH = "match"
        const val PARTNER = "partner"
    }
}

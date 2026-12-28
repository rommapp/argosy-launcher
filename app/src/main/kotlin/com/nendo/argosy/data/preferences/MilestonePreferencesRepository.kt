package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nendo.argosy.data.social.milestones.MilestoneList
import com.nendo.argosy.data.social.milestones.MilestoneWire
import com.nendo.argosy.data.social.milestones.OwnMilestones
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * How milestone notices look: [FULL] deals every icon in a row, [COMPACT] shows one at a time.
 */
enum class MilestoneNoticeMode {
    OFF,
    FULL,
    COMPACT;

    companion object {
        val DEFAULT = FULL

        fun fromName(name: String?): MilestoneNoticeMode = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/**
 * Where an account stands with the one notice about milestones it had before the app knew them.
 */
enum class MilestoneIntroduction { WAITING, DONE }

/**
 * The milestone settings and the last copy of the player's list, each for one Social account.
 */
@Singleton
class MilestonePreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val NOTICES = stringPreferencesKey("social_milestone_notices")
        val INTRODUCTION = stringPreferencesKey("social_milestone_introduction")
        val LIST = stringPreferencesKey("social_milestone_list")
    }

    val noticeMode: Flow<MilestoneNoticeMode> = dataStore.data
        .map { MilestoneNoticeMode.fromName(it[Keys.NOTICES]) }
        .distinctUntilChanged()

    suspend fun setNoticeMode(mode: MilestoneNoticeMode) {
        dataStore.edit { it[Keys.NOTICES] = mode.name }
    }

    suspend fun introduction(userId: String): MilestoneIntroduction? {
        val stored = dataStore.data.first()[Keys.INTRODUCTION]?.split(SEPARATOR) ?: return null
        return MilestoneIntroduction.entries.firstOrNull { stored == listOf(userId, it.name) }
    }

    suspend fun setIntroduction(userId: String, introduction: MilestoneIntroduction) {
        dataStore.edit { it[Keys.INTRODUCTION] = userId + SEPARATOR + introduction.name }
    }

    suspend fun storedList(userId: String): OwnMilestones? {
        val text = dataStore.data.first()[Keys.LIST] ?: return null
        return runCatching {
            val stored = JSONObject(text)
            if (stored.getString(USER_ID) != userId) return null
            MilestoneWire.list(stored.getJSONObject(LIST))
                ?.let { OwnMilestones(it, stored.getLong(UPDATED_AT), isLive = false) }
        }.onFailure { Logger.warn(TAG, "The stored milestones can't be read", it) }.getOrNull()
    }

    suspend fun storeList(userId: String, list: MilestoneList, updatedAtMillis: Long) {
        val stored = JSONObject()
            .put(USER_ID, userId)
            .put(UPDATED_AT, updatedAtMillis)
            .put(LIST, MilestoneWire.toJson(list))
        dataStore.edit { it[Keys.LIST] = stored.toString() }
    }

    suspend fun forgetList() {
        dataStore.edit { it.remove(Keys.LIST) }
    }

    private companion object {
        const val TAG = "MilestonePreferences"
        const val SEPARATOR = ":"
        const val USER_ID = "user_id"
        const val UPDATED_AT = "updated_at"
        const val LIST = "list"
    }
}

package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nendo.argosy.BuildConfig
import com.nendo.argosy.data.social.milestones.MilestoneList
import com.nendo.argosy.data.social.milestones.MilestoneStepKey
import com.nendo.argosy.data.social.milestones.MilestoneWire
import com.nendo.argosy.data.social.milestones.OwnMilestones
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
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
 * What this device did about notices: the amount up to which each milestone was [shown] in one, and
 * up to which it was [skipped].
 */
data class MilestoneNoticeRecord(val shown: Map<String, Int> = emptyMap(), val skipped: Map<String, Int> = emptyMap())

/**
 * The pins the player chose here, [keys], while the server had one of [basedOn]: its last known
 * pins, or an earlier choice from here that it never confirmed.
 */
data class PinChange(val keys: List<String>, val basedOn: Set<List<String>>)

/**
 * What the server still has to hear: the steps [seen] here, and a change of the [pins] unless null.
 */
data class UnsentMilestones(val seen: Set<MilestoneStepKey> = emptySet(), val pins: PinChange? = null)

/**
 * The milestone settings, the last copy of the player's list and what this device keeps beside it,
 * each for one Social account.
 */
@Singleton
class MilestonePreferencesRepository(
    private val dataStore: DataStore<Preferences>,
    isTestServer: Boolean
) {
    @Inject
    constructor(dataStore: DataStore<Preferences>) : this(dataStore, BuildConfig.SOCIAL_IS_TEST_SERVER)

    private class Keys(private val isTestServer: Boolean) {
        val notices = key("social_milestone_notices")
        val introduction = key("social_milestone_introduction")
        val list = key("social_milestone_list")
        val noticeRecord = key("social_milestone_notice_record")
        val unsent = key("social_milestone_unsent")

        private fun key(name: String) =
            stringPreferencesKey(if (isTestServer) AccountScopedPreferenceKeys.socialTestServerName(name) else name)
    }

    private val keys = Keys(isTestServer)

    val noticeMode: Flow<MilestoneNoticeMode> = dataStore.data
        .map { MilestoneNoticeMode.fromName(it[keys.notices]) }
        .distinctUntilChanged()

    suspend fun setNoticeMode(mode: MilestoneNoticeMode) {
        dataStore.edit { it[keys.notices] = mode.name }
    }

    suspend fun introduction(userId: String): MilestoneIntroduction? {
        val stored = dataStore.data.first()[keys.introduction]?.split(SEPARATOR) ?: return null
        return MilestoneIntroduction.entries.firstOrNull { stored == listOf(userId, it.name) }
    }

    suspend fun setIntroduction(userId: String, introduction: MilestoneIntroduction) {
        dataStore.edit { it[keys.introduction] = userId + SEPARATOR + introduction.name }
    }

    suspend fun storedList(userId: String): OwnMilestones? = stored(keys.list, userId) { stored ->
        MilestoneWire.list(stored.getJSONObject(LIST))
            ?.let { OwnMilestones(it, stored.getLong(UPDATED_AT), isLive = false) }
    }

    suspend fun storeList(userId: String, list: MilestoneList, updatedAtMillis: Long) = store(
        keys.list,
        userId,
        JSONObject().put(UPDATED_AT, updatedAtMillis).put(LIST, MilestoneWire.toJson(list))
    )

    suspend fun forgetList() {
        dataStore.edit { it.remove(keys.list) }
    }

    suspend fun noticeRecord(userId: String): MilestoneNoticeRecord = stored(keys.noticeRecord, userId) { stored ->
        MilestoneNoticeRecord(amounts(stored.getJSONObject(SHOWN)), amounts(stored.getJSONObject(SKIPPED)))
    } ?: MilestoneNoticeRecord()

    suspend fun storeNoticeRecord(userId: String, record: MilestoneNoticeRecord) = store(
        keys.noticeRecord,
        userId,
        JSONObject().put(SHOWN, JSONObject(record.shown)).put(SKIPPED, JSONObject(record.skipped))
    )

    suspend fun unsent(userId: String): UnsentMilestones = stored(keys.unsent, userId) { stored ->
        val basedOn = stored.optJSONArray(BASED_ON)
        val pins = MilestoneWire.pins(stored)?.takeIf { basedOn != null }
        UnsentMilestones(
            seen = MilestoneWire.steps(stored).orEmpty().toSet(),
            pins = pins?.let { keys -> PinChange(keys, basedOn?.let(::pinSets).orEmpty()) }
        )
    } ?: UnsentMilestones()

    suspend fun storeUnsent(userId: String, unsent: UnsentMilestones) {
        if (unsent == UnsentMilestones()) {
            dataStore.edit { it.remove(keys.unsent) }
            return
        }
        val pins = unsent.pins?.let { change ->
            MilestoneWire.pinsPayload(change.keys) + (BASED_ON to JSONArray(change.basedOn.map { JSONArray(it) }))
        }.orEmpty()
        store(keys.unsent, userId, JSONObject(MilestoneWire.stepsPayload(unsent.seen) + pins))
    }

    private fun pinSets(stored: JSONArray): Set<List<String>> = (0 until stored.length()).mapTo(LinkedHashSet()) { at ->
        stored.getJSONArray(at).let { keys -> List(keys.length(), keys::getString) }
    }

    private fun amounts(stored: JSONObject): Map<String, Int> = stored.keys().asSequence().associateWith(stored::getInt)

    private suspend fun store(key: Preferences.Key<String>, userId: String, content: JSONObject) {
        dataStore.edit { it[key] = content.put(USER_ID, userId).toString() }
    }

    private suspend fun <T> stored(key: Preferences.Key<String>, userId: String, read: (JSONObject) -> T?): T? {
        val text = dataStore.data.first()[key] ?: return null
        return runCatching { JSONObject(text).takeIf { it.getString(USER_ID) == userId }?.let(read) }
            .onFailure { Logger.warn(TAG, "What ${key.name} holds can't be read", it) }
            .getOrNull()
    }

    private companion object {
        const val TAG = "MilestonePreferences"
        const val SEPARATOR = ":"
        const val USER_ID = "user_id"
        const val UPDATED_AT = "updated_at"
        const val LIST = "list"
        const val SHOWN = "shown"
        const val SKIPPED = "skipped"
        const val BASED_ON = "based_on"
    }
}

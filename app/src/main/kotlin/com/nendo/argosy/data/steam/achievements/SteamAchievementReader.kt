package com.nendo.argosy.data.steam.achievements

import com.nendo.argosy.data.steam.SteamConnectionManager
import com.nendo.argosy.util.Logger
import `in`.dragonbra.javasteam.enums.EResult
import `in`.dragonbra.javasteam.protobufs.steamclient.SteammessagesPlayerSteamclient.CPlayer_GetAchievementsProgress_Request
import `in`.dragonbra.javasteam.protobufs.steamclient.SteammessagesPlayerSteamclient.CPlayer_GetGameAchievements_Request
import `in`.dragonbra.javasteam.rpc.service.Player
import `in`.dragonbra.javasteam.steam.handlers.steamunifiedmessages.SteamUnifiedMessages
import `in`.dragonbra.javasteam.steam.steamclient.SteamClient
import `in`.dragonbra.javasteam.types.KeyValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.future.await
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SteamAchievementReader"
private const val SIGN_IN_TIMEOUT_MS = 20_000L
private const val ANSWER_TIMEOUT_MS = 15_000L
private const val PROGRESS_BATCH = 100

/**
 * Read-only access to the signed-in Steam account's achievements. Every call signs in with the saved
 * account when needed and answers null when Steam could not be reached or refused.
 */
@Singleton
class SteamAchievementReader @Inject constructor(
    private val steamConnection: dagger.Lazy<SteamConnectionManager>
) {
    private class Link(val client: SteamClient, val stats: SteamUserStatsHandler)

    private val statsRequest = Mutex()

    @Volatile
    private var link: Link? = null

    fun attach(client: SteamClient) {
        val stats = SteamUserStatsHandler()
        client.addHandler(stats)
        link = Link(client, stats)
    }

    /**
     * Every achievement of [appId] with the account's unlocks. Empty for a game without any.
     */
    suspend fun achievements(appId: Int, language: String): List<SteamAchievement>? = signedIn("achievements") { link ->
        val request = CPlayer_GetGameAchievements_Request.newBuilder().setAppid(appId).setLanguage(language).build()
        val answer = playerOf(link).getGameAchievements(request).toFuture().await()
        if (answer.result != EResult.OK) {
            Logger.warn(TAG, "achievements: app $appId answered ${answer.result}")
            return@signedIn null
        }
        val listed = answer.body.achievementsList
        if (listed.isEmpty()) return@signedIn emptyList()
        val unlocks = unlocksFor(link, appId, language) ?: return@signedIn null
        listed.map { row ->
            val unlock = unlocks[row.internalName]
            SteamAchievement(
                apiName = row.internalName,
                title = row.localizedName.ifBlank { row.internalName },
                description = row.localizedDesc.ifBlank { unlock?.description },
                isSecret = row.hidden,
                iconUrl = steamIconUrl(appId, row.icon),
                iconLockedUrl = steamIconUrl(appId, row.iconGray),
                globalPercent = row.playerPercentUnlocked.toFloatOrNull(),
                isUnlocked = unlock?.isUnlocked == true,
                unlockedAtSeconds = unlock?.unlockedAtSeconds
            )
        }
    }

    /**
     * Earned and total counts by app id. An app Steam gives no count for is left out.
     */
    suspend fun progress(appIds: List<Int>): Map<Int, SteamProgress>? = signedIn("progress", appIds.size / PROGRESS_BATCH + 1) { link ->
        val steamId = link.client.steamID ?: return@signedIn null
        val counts = mutableMapOf<Int, SteamProgress>()
        for (batch in appIds.chunked(PROGRESS_BATCH)) {
            val request = CPlayer_GetAchievementsProgress_Request.newBuilder()
                .setSteamid(steamId.convertToUInt64())
                .setIncludeUnvettedApps(true)
                .addAllAppids(batch)
                .build()
            val answer = playerOf(link).getAchievementsProgress(request).toFuture().await()
            if (answer.result != EResult.OK) {
                Logger.warn(TAG, "progress: ${batch.size} apps answered ${answer.result}")
                return@signedIn null
            }
            answer.body.achievementProgressList.filter { it.total > 0 }.forEach {
                counts[it.appid] = SteamProgress(unlocked = it.unlocked, total = it.total)
            }
        }
        counts
    }

    private suspend fun unlocksFor(link: Link, appId: Int, language: String): Map<String, SteamUnlock>? {
        val answer = statsRequest.withLock { link.stats.statsOf(appId) } ?: return null
        val schema = KeyValue()
        if (answer.eresult != EResult.OK.code() || !schema.tryReadAsBinary(ByteArrayInputStream(answer.schema.toByteArray()))) {
            Logger.warn(TAG, "achievements: app $appId stats answered ${answer.eresult}, schemaBytes=${answer.schema.size()}")
            return null
        }
        return unlocksOf(
            schema = schema,
            valueByStat = answer.statsList.associate { it.statId to it.statValue },
            unlockTimesByStat = answer.achievementBlocksList.associate { it.achievementId to it.unlockTimeList },
            language = language
        )
    }

    private fun playerOf(link: Link): Player =
        link.client.getHandler(SteamUnifiedMessages::class.java)!!.createService(Player::class.java)

    private suspend fun <T> signedIn(call: String, rounds: Int = 1, read: suspend (Link) -> T?): T? =
        withContext(Dispatchers.IO) {
            val connection = steamConnection.get()
            if (!connection.acquire(SIGN_IN_TIMEOUT_MS)) {
                Logger.debug(TAG, "$call: not signed in to Steam")
                return@withContext null
            }
            connection.hold().use {
                val current = link ?: return@withContext null
                try {
                    withTimeoutOrNull(ANSWER_TIMEOUT_MS * rounds) { read(current) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.warn(TAG, "$call: ${e::class.simpleName} ${e.message}")
                    null
                }
            }
        }
}

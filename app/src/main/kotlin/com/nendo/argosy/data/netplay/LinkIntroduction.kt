package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.social.NetplayOpenPayload
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

enum class LinkAnswer(val wire: Byte) {
    READY(1),
    NO_GAME(2),
    OTHER_CORE(3),
    IMPOSSIBLE_TIME(4),
    CANNOT_LINK(5);

    companion object {
        fun of(wire: Byte): LinkAnswer? = entries.firstOrNull { it.wire == wire }
    }
}

/**
 * The game a player brings to a link match, and the build of the core they run it on.
 */
data class LinkGameCard(
    val title: String,
    val igdbId: Long?,
    val platformSlug: String,
    val romHashPrefix: String,
    val romSize: Long,
    val coreHash: String
) {
    fun toJson(): JSONObject = JSONObject()
        .put("title", title).put("igdb_id", igdbId ?: JSONObject.NULL).put("platform", platformSlug)
        .put("rom_hash_prefix", romHashPrefix).put("rom_size", romSize).put("core_hash", coreHash)

    fun toOpenPayload(coreId: String) = NetplayOpenPayload(igdbId?.toInt(), title, coreId, romHashPrefix, coreHash)

    companion object {
        fun of(json: JSONObject) = LinkGameCard(
            title = json.getString("title").take(MAX_TITLE),
            igdbId = if (json.isNull("igdb_id")) null else json.getLong("igdb_id"),
            platformSlug = json.getString("platform"),
            romHashPrefix = json.getString("rom_hash_prefix"),
            romSize = json.getLong("rom_size"),
            coreHash = json.getString("core_hash")
        )

        private const val MAX_TITLE = 200
    }
}

/**
 * Tells two devices about each other's game before a link match, over [link], and lets each check
 * that it has what the other brings. The match gets the higher of both devices' [lowestNumber], and
 * each player's game gets that player's [clock] on both devices.
 */
class LinkIntroduction(
    private val link: RoomLink,
    private val own: LinkGameCard,
    private val lowestNumber: Int,
    private val clock: PlayerClock
) {

    sealed class Result {
        class Ready(val partner: LinkGameCard, val number: Int, val partnerClock: PlayerClock) : Result()

        /**
         * [isOwnAnswer] is true when this device lacks something, false when the partner's does.
         */
        class Refused(val partner: LinkGameCard, val answer: LinkAnswer, val isOwnAnswer: Boolean) : Result()
        data object NoAnswer : Result()
    }

    @Volatile private var ownAnswer: LinkAnswer? = null

    suspend fun run(check: suspend (LinkGameCard) -> LinkAnswer): Result = withTimeoutOrNull(LIMIT) { exchange(check) } ?: Result.NoAnswer

    private suspend fun exchange(check: suspend (LinkGameCard) -> LinkAnswer): Result = coroutineScope {
        val sending = launch {
            while (true) {
                sendCard()
                delay(RESEND)
            }
        }
        val card = link.incoming.first { it is LockstepPacket.Card } as LockstepPacket.Card
        val partner = card.game
        val partnerClock = card.clock
        val mine = (if (partnerClock == null) LinkAnswer.IMPOSSIBLE_TIME else check(partner)).also { ownAnswer = it }
        val theirs = link.incoming.first { it is NetplayPacket.SnapshotChunk || (it as? LockstepPacket.Card)?.answer != null }
            .let { (it as? LockstepPacket.Card)?.answer ?: LinkAnswer.READY }
        sending.cancel()
        repeat(LAST_SENDS) {
            sendCard()
            delay(LAST_PAUSE)
        }
        when {
            partnerClock == null || mine != LinkAnswer.READY -> Result.Refused(partner, mine, isOwnAnswer = true)
            theirs != LinkAnswer.READY -> Result.Refused(partner, theirs, isOwnAnswer = false)
            else -> Result.Ready(partner, maxOf(lowestNumber, card.match), partnerClock)
        }
    }

    private suspend fun sendCard() {
        runCatching { link.send(LockstepPacket.Card(own, ownAnswer, lowestNumber, clock)) }
    }

    private companion object {
        val LIMIT = 60.seconds
        val RESEND = 250.milliseconds
        val LAST_PAUSE = 60.milliseconds
        const val LAST_SENDS = 12
    }
}

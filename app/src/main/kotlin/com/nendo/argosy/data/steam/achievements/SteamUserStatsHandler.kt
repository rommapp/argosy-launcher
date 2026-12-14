package com.nendo.argosy.data.steam.achievements

import `in`.dragonbra.javasteam.base.ClientMsgProtobuf
import `in`.dragonbra.javasteam.base.IPacketMsg
import `in`.dragonbra.javasteam.enums.EMsg
import `in`.dragonbra.javasteam.protobufs.steamclient.SteammessagesClientserverUserstats.CMsgClientGetUserStats
import `in`.dragonbra.javasteam.protobufs.steamclient.SteammessagesClientserverUserstats.CMsgClientGetUserStatsResponse
import `in`.dragonbra.javasteam.steam.handlers.ClientMsgHandler
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.ConcurrentHashMap

private const val NO_LOCAL_SCHEMA = -1

internal class SteamUserStatsHandler : ClientMsgHandler() {
    private val waiting = ConcurrentHashMap<Long, CompletableDeferred<CMsgClientGetUserStatsResponse>>()

    suspend fun statsOf(appId: Int): CMsgClientGetUserStatsResponse? {
        val steamId = client.steamID ?: return null
        val answer = CompletableDeferred<CMsgClientGetUserStatsResponse>()
        val key = appId.toLong()
        waiting[key] = answer
        try {
            val request = ClientMsgProtobuf<CMsgClientGetUserStats.Builder>(
                CMsgClientGetUserStats::class.java,
                EMsg.ClientGetUserStats
            )
            request.body.gameId = key
            request.body.crcStats = 0
            request.body.schemaLocalVersion = NO_LOCAL_SCHEMA
            request.body.steamIdForUser = steamId.convertToUInt64()
            client.send(request)
            return answer.await()
        } finally {
            waiting.remove(key, answer)
        }
    }

    override fun handleMsg(packetMsg: IPacketMsg) {
        if (packetMsg.msgType != EMsg.ClientGetUserStatsResponse) return
        val message = ClientMsgProtobuf<CMsgClientGetUserStatsResponse.Builder>(
            CMsgClientGetUserStatsResponse::class.java,
            packetMsg
        )
        val body = message.body.build()
        waiting[body.gameId]?.complete(body)
    }
}

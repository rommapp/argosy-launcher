package com.nendo.argosy.data.steam

import com.nendo.argosy.util.Logger
import `in`.dragonbra.javasteam.networking.steam3.ProtocolTypes
import `in`.dragonbra.javasteam.steam.discovery.IServerListProvider
import `in`.dragonbra.javasteam.steam.discovery.ServerRecord
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.Instant

internal class SteamServerListProvider(
    private val httpClient: OkHttpClient,
    private val directoryUrl: HttpUrl = DIRECTORY_URL.toHttpUrl()
) : IServerListProvider {

    override val lastServerListRefresh: Instant get() = Instant.now()

    override fun fetchServerList(): List<ServerRecord> = try {
        httpClient.newCall(Request.Builder().url(directoryUrl).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            parse(response.body?.string().orEmpty())
        }
    } catch (e: Exception) {
        Logger.warn(TAG, "Steam server directory unavailable: ${e.message}")
        emptyList()
    }

    override fun updateServerList(endpoints: List<ServerRecord>) = Unit

    private fun parse(body: String): List<ServerRecord> {
        val response = JSONObject(body).getJSONObject("response")
        val tcp = records(response.optJSONArray("serverlist"), ProtocolTypes.TCP)
        val webSocket = records(response.optJSONArray("serverlist_websockets"), ProtocolTypes.WEB_SOCKET)
        return (0 until maxOf(tcp.size, webSocket.size)).flatMap { listOfNotNull(tcp.getOrNull(it), webSocket.getOrNull(it)) }
    }

    private fun records(addresses: JSONArray?, protocol: ProtocolTypes): List<ServerRecord> {
        if (addresses == null) return emptyList()
        return (0 until addresses.length()).mapNotNull { index ->
            val address = addresses.optString(index)
            val host = address.substringBeforeLast(':', "")
            val port = address.substringAfterLast(':', "").toIntOrNull()
            if (host.isEmpty() || port == null || port !in VALID_PORTS) return@mapNotNull null
            ServerRecord.createServer(host, port, protocol)
        }
    }

    private companion object {
        const val TAG = "SteamServerListProvider"
        const val DIRECTORY_URL = "https://api.steampowered.com/ISteamDirectory/GetCMList/v1/?cellid=0&maxcount=20"
        val VALID_PORTS = 1..65535
    }
}

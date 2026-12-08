package com.nendo.argosy.data.steam.cloud

import com.nendo.argosy.data.steam.SteamAuthManager
import com.nendo.argosy.data.steam.SteamConnectionManager
import `in`.dragonbra.javasteam.steam.handlers.steamcloud.SteamCloud
import `in`.dragonbra.javasteam.steam.steamclient.SteamClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Read-only access to an app's Steam Cloud files. Nothing here uploads to Steam Cloud.
 * [archive] writes one zip whose entries are named by cloud path (`%Prefix%relative/path`)
 * and moves it onto the target only when every live file downloaded intact.
 */
@Singleton
class SteamCloudReader @Inject constructor(
    private val steamAuthManager: SteamAuthManager,
    private val steamConnection: dagger.Lazy<SteamConnectionManager>
) {
    private class Connection(val client: SteamClient, val archiver: SteamCloudArchiver)

    @Volatile
    private var connection: Connection? = null

    fun attach(client: SteamClient, cloud: SteamCloud, httpClient: OkHttpClient) {
        connection = Connection(client, SteamCloudArchiver(JavaSteamCloudSource(cloud), httpClient))
    }

    fun detach() {
        connection = null
    }

    suspend fun changeNumber(appId: Int): SteamCloudChangeNumberResult = withContext(Dispatchers.IO) {
        steamConnection.get().hold().use {
            val current = connection ?: return@withContext SteamCloudFailure.NotConnected
            unavailable(current) ?: current.archiver.changeNumber(appId)
        }
    }

    suspend fun archive(appId: Int, target: File): SteamCloudArchiveResult = withContext(Dispatchers.IO) {
        steamConnection.get().hold().use {
            val current = connection ?: return@withContext SteamCloudFailure.NotConnected
            unavailable(current) ?: current.archiver.archive(appId, target)
        }
    }

    private fun unavailable(current: Connection): SteamCloudFailure? = when {
        !current.client.isConnected -> SteamCloudFailure.NotConnected
        !steamAuthManager.isLoggedIn.value -> SteamCloudFailure.NotSignedIn
        else -> null
    }
}

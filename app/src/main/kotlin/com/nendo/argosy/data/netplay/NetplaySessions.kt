package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.social.JoinRequest
import com.nendo.argosy.data.social.NetplayOpenPayload
import com.nendo.argosy.data.social.NetplaySessionMode
import com.nendo.argosy.data.social.NetplaySessionState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * A netplay session of either server version, as the in-game menus use it.
 */
interface NetplaySessions {
    val sessionState: StateFlow<NetplaySessionState>
    val joinRequestQueue: StateFlow<List<JoinRequest>>
    val guestLeftEvents: SharedFlow<NetplaySessionManager.GuestLeftEvent>
    val progressHint: StateFlow<NetplaySessionManager.ProgressHint?>
    val qualityWarningPending: StateFlow<NetplaySessionManager.PendingQualityWarning?>

    /**
     * This device's part in a session where somebody spectates, or null when everybody plays.
     */
    val seat: StateFlow<NetplaySeat?>
    val initialRttMs: Int?
    var sessionMode: NetplaySessionMode

    fun currentDriver(): NetplayDriver?
    suspend fun openServer(payload: NetplayOpenPayload, seats: Int = MAX_NETPLAY_SEATS): Result<String>
    suspend fun joinSession(sessionId: String, hostUserId: String)
    suspend fun acceptJoin(guestUserId: String)
    fun declineJoin(guestUserId: String, reason: String? = null)
    suspend fun closeServer()
    suspend fun leaveSession()
    suspend fun reserveSession(reservedForUserId: String?): Boolean
    suspend fun onHostKeepSession()
    suspend fun onHostCloseAfterDisconnect()
    fun acceptQualityWarning()
    fun declineQualityWarning()
    fun passController()
    fun takeController()
    fun shutdown()
}

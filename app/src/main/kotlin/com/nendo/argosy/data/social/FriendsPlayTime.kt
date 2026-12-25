package com.nendo.argosy.data.social

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

data class FriendPlayTime(val user: SocialUser, val totalMinutes: Int)

/**
 * How long friends played a game, per IGDB ID. A server that doesn't know the question is asked
 * once per connection.
 */
class FriendsPlayTime(private val ask: (igdbId: Int) -> Boolean) {
    private val _byGame = MutableStateFlow<Map<Int, List<FriendPlayTime>>>(emptyMap())
    val byGame: StateFlow<Map<Int, List<FriendPlayTime>>> = _byGame.asStateFlow()

    private var isWaiting = false
    private var isUnknownToServer = false

    @Synchronized
    fun request(igdbId: Int) {
        if (igdbId <= 0 || isUnknownToServer) return
        isWaiting = ask(igdbId)
    }

    @Synchronized
    fun onAnswer(igdbId: Int, friends: List<FriendPlayTime>) {
        isWaiting = false
        _byGame.update { it + (igdbId to friends) }
    }

    /**
     * Whether an unknown-type error from the server answers this question.
     */
    @Synchronized
    fun takesUnknownType(): Boolean {
        if (!isWaiting) return false
        isWaiting = false
        isUnknownToServer = true
        return true
    }

    @Synchronized
    fun onConnected() {
        isWaiting = false
        isUnknownToServer = false
    }

    @Synchronized
    fun clear() {
        onConnected()
        _byGame.value = emptyMap()
    }

    companion object {
        fun parse(payload: JSONObject, users: Map<String, SocialUser>): List<FriendPlayTime> {
            val rows = payload.optJSONArray("friends") ?: return emptyList()
            return (0 until rows.length()).mapNotNull { index ->
                val row = rows.optJSONObject(index) ?: return@mapNotNull null
                val user = users[row.optString("user_id")] ?: return@mapNotNull null
                FriendPlayTime(user, row.optInt("total_minutes")).takeIf { it.totalMinutes > 0 }
            }
        }
    }
}

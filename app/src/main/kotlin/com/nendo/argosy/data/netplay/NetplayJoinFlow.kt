package com.nendo.argosy.data.netplay

import android.content.Intent
import com.nendo.argosy.data.social.Friend
import com.nendo.argosy.data.social.NetplaySession

sealed class NetplayJoinState {
    val showsJoinWindow: Boolean
        get() = when (this) {
            Idle, Cancelled, LaunchingOwnGame, is AskingAboutPeople, is LaunchReady -> false
            is MatchingCore, is VerifyingGame, is JoiningSession, is Failed -> true
        }

    data object Idle : NetplayJoinState()

    /**
     * Somebody here may not be the player's friend, so they are asked before joining.
     */
    data class AskingAboutPeople(
        val session: NetplaySession,
        val friend: Friend
    ) : NetplayJoinState()

    data class MatchingCore(
        val session: NetplaySession,
        val friend: Friend,
        val sub: CoreSubState
    ) : NetplayJoinState()

    data class VerifyingGame(
        val session: NetplaySession,
        val friend: Friend,
        val corePath: String?,
        val sub: VerifySubState
    ) : NetplayJoinState()

    data class JoiningSession(
        val session: NetplaySession,
        val friend: Friend
    ) : NetplayJoinState()

    /**
     * The player's own game is being launched for a link match. The launch shows its own progress and
     * questions, so the join window steps aside.
     */
    data object LaunchingOwnGame : NetplayJoinState()

    data class LaunchReady(
        val intent: Intent,
        val gameId: Long
    ) : NetplayJoinState()

    data class Failed(
        val session: NetplaySession,
        val friend: Friend,
        val failure: NetplayJoinFailure
    ) : NetplayJoinState()

    data object Cancelled : NetplayJoinState()
}

enum class NetplayJoinFailure {
    CORE_DOWNLOAD,
    CORE_UNSUPPORTED,
    CORE_VERSION,
    GAME_NOT_FOUND,
    GAME_NOT_DOWNLOADABLE,
    GAME_DOWNLOAD,
    OTHER_EMULATOR,
    ROOM_CLOSED,
    LAUNCH
}

sealed class CoreSubState {
    data object Resolving : CoreSubState()
    data class Downloading(val pct: Float) : CoreSubState()
    data class Ready(val corePath: String) : CoreSubState()
}

sealed class VerifySubState {
    data object Probing : VerifySubState()

    /**
     * Games to pick the host's from, or with [isOwnGame] the one to play in a link room.
     */
    data class AmbiguousCandidates(
        val candidates: List<JoinCandidate>,
        val selectedGameId: Long? = null,
        val downloadProgress: Float? = null,
        val focusIndex: Int = 0,
        val isOwnGame: Boolean = false
    ) : VerifySubState()

    data class HashMismatchVariants(
        val gameId: Long,
        val gameTitle: String,
        val variants: List<JoinVariant>,
        val tryingFileId: Long? = null,
        val focusIndex: Int = 0
    ) : VerifySubState()

    data class Confirmed(
        val gameId: Long,
        val localPath: String
    ) : VerifySubState()
}

data class JoinCandidate(
    val gameId: Long,
    val title: String,
    val platformSlug: String,
    val platformName: String,
    val coverPath: String?,
    val isInstalled: Boolean,
    val rommId: Long?
)

data class JoinVariant(
    val fileId: Long,
    val fileName: String,
    val category: String?,
    val isInstalled: Boolean
)

package com.nendo.argosy.libretro.linkplay

import android.content.Context
import android.content.Intent
import com.nendo.argosy.libretro.LibretroActivity
import com.nendo.argosy.util.AppPaths

/**
 * The game this player brings to a link match, as a normal launch prepared it. [coreName] is the
 * core they usually play it with, which its save belongs to.
 */
data class LinkPlayGame(
    val gameId: Long,
    val variantFileId: Long?,
    val title: String,
    val platformSlug: String,
    val romPath: String,
    val savesDir: String,
    val coreName: String?
)

/**
 * A room to join, and the build of the core it runs on.
 */
data class LinkRoomToJoin(val sessionId: String, val hostName: String, val coreHash: String, val hasConfirmed: Boolean)

object LinkPlayIntents {
    private const val EXTRA_ROOM = "link_room"
    private const val EXTRA_HOST = "link_host_name"
    private const val EXTRA_CORE_HASH = "link_core_hash"

    /**
     * The intent of a normal built-in launch turned into one for a link match, or null for another
     * emulator's.
     */
    fun from(context: Context, launch: Intent, room: LinkRoomToJoin? = null): Intent? {
        if (launch.component?.className?.startsWith(LibretroActivity::class.java.`package`!!.name) != true) return null
        return Intent(launch).setClass(context, LinkPlayActivity::class.java).apply {
            room ?: return@apply
            putExtra(EXTRA_ROOM, room.sessionId)
            putExtra(EXTRA_HOST, room.hostName)
            putExtra(EXTRA_CORE_HASH, room.coreHash)
            putExtra(LibretroActivity.EXTRA_NETPLAY_JOIN_CONFIRMED, room.hasConfirmed)
        }
    }

    fun gameOf(context: Context, intent: Intent): LinkPlayGame? {
        val gameId = intent.getLongExtra(LibretroActivity.EXTRA_GAME_ID, -1L).takeIf { it >= 0 } ?: return null
        return LinkPlayGame(
            gameId = gameId,
            variantFileId = intent.getLongExtra(LibretroActivity.EXTRA_VARIANT_FILE_ID, -1L).takeIf { it >= 0 },
            title = intent.getStringExtra(LibretroActivity.EXTRA_GAME_NAME).orEmpty(),
            platformSlug = intent.getStringExtra(LibretroActivity.EXTRA_PLATFORM_SLUG) ?: return null,
            romPath = intent.getStringExtra(LibretroActivity.EXTRA_ROM_PATH) ?: return null,
            savesDir = intent.getStringExtra(LibretroActivity.EXTRA_SAVES_DIR) ?: AppPaths.libretroSavesDir(context.filesDir).path,
            coreName = intent.getStringExtra(LibretroActivity.EXTRA_CORE_NAME)
        )
    }

    fun roomOf(intent: Intent): LinkRoomToJoin? {
        return LinkRoomToJoin(
            sessionId = intent.getStringExtra(EXTRA_ROOM) ?: return null,
            hostName = intent.getStringExtra(EXTRA_HOST).orEmpty(),
            coreHash = intent.getStringExtra(EXTRA_CORE_HASH) ?: return null,
            hasConfirmed = intent.getBooleanExtra(LibretroActivity.EXTRA_NETPLAY_JOIN_CONFIRMED, false)
        )
    }
}

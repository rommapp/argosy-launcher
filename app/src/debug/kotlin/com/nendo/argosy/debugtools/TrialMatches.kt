package com.nendo.argosy.debugtools

import com.nendo.argosy.BuildConfig
import com.nendo.argosy.libretro.linkplay.LinkMatch
import com.nendo.argosy.libretro.linkplay.LinkMatchFolder
import com.nendo.argosy.libretro.linkplay.LinkMatchFolder.Settled
import com.nendo.argosy.libretro.linkplay.LinkMatchKeeper
import com.nendo.argosy.libretro.linkplay.LinkPlayGame
import com.nendo.argosy.libretro.linkplay.LinkPlayerSave
import com.nendo.argosy.libretro.linkplay.LinkSaveSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI

/**
 * Whether this build talks to a test server for Social instead of the live one.
 */
object TestServer {
    val isUsed: Boolean get() = isTest(BuildConfig.SOCIAL_IS_TEST_SERVER, BuildConfig.SOCIAL_API_URL)

    fun isTest(isMarked: Boolean, url: String): Boolean {
        val host = runCatching { URI(url).host }.getOrNull()?.lowercase()?.trimEnd('.')
        return isMarked && !host.isNullOrEmpty() && host != LIVE_HOST
    }

    private const val LIVE_HOST = "api.argosy.dev"
}

/**
 * Reads the made-up save in the folder a test names, and nothing of the app's own saves.
 */
object TrialSaves : LinkSaveSource {
    override suspend fun load(game: LinkPlayGame): LinkPlayerSave = withContext(Dispatchers.IO) {
        val name = File(game.romPath).nameWithoutExtension
        val save = File(game.savesDir, "$name.srm")
        val clock = File(game.savesDir, "$name.rtc")
        LinkPlayerSave(save, save.takeIf(File::isFile)?.readBytes(), clock, clock.takeIf(File::isFile)?.readBytes(), isHardcore = false)
    }
}

/**
 * Keeps test matches in [root], with every save they replace, and tells nobody about them.
 */
class TrialMatches(private val root: File) : LinkMatchKeeper {

    override fun nextNumber(room: String): Int =
        root.list().orEmpty().mapNotNull { it.takeIf { name -> name.startsWith("$room-") }?.substringAfterLast('-')?.toIntOrNull() }.maxOrNull()?.plus(1) ?: 1

    override suspend fun begin(match: LinkMatch, live: ByteArray?): LinkMatchFolder = withContext(Dispatchers.IO) {
        LinkMatchFolder(File(root, match.key)).also { it.begin(match, live) }
    }

    override suspend fun finish(folder: LinkMatchFolder): Settled = withContext(Dispatchers.IO) { folder.settle(::keep, ::keep) }

    private fun keep(match: LinkMatch): Boolean {
        val live = File(match.savePath)
        if (live.isFile) live.copyTo(File(root, "kept/${match.key}-${System.nanoTime()}.sav"))
        return true
    }
}

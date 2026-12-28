package com.nendo.argosy.libretro.linkplay

import android.content.Context
import com.nendo.argosy.data.emulator.ArchiveRomNaming
import com.nendo.argosy.data.netplay.CoreHashCache
import com.nendo.argosy.data.netplay.GameVerifyResult
import com.nendo.argosy.data.netplay.LinkAnswer
import com.nendo.argosy.data.netplay.LinkGameCard
import com.nendo.argosy.data.netplay.NetplayPreflightChecker
import com.nendo.argosy.data.netplay.RomHashComputer
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.social.NetplaySession
import com.nendo.argosy.data.social.NETPLAY_ROOM_VERSION
import com.nendo.argosy.libretro.CoreUpdateCheck
import com.nendo.argosy.libretro.LibretroCoreManager
import com.nendo.argosy.libretro.LibretroCoreRegistry
import com.nendo.argosy.libretro.NetplayCoreResolution
import com.nendo.argosy.util.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.zip.ZipFile
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

/**
 * Finds the games and the core a link match needs on this device.
 */
class LinkGames @Inject constructor(
    @ApplicationContext private val context: Context,
    private val coreManager: LibretroCoreManager,
    private val updateCheck: CoreUpdateCheck,
    private val coreHashes: CoreHashCache,
    private val preflight: NetplayPreflightChecker,
    private val games: GameRepository
) {
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    internal var longestUpdateCheck = 3.seconds

    /**
     * What the partner brings, with its file on this device when [answer] is ready.
     */
    class Checked(val answer: LinkAnswer, val romPath: String? = null)

    /**
     * The core's newest build for a host, or the installed one while the newest can't be had. With
     * [wantedHash] it is the very build a room uses. Null when there is none. [onDownload] tells that
     * a download begins, which goes on to its end even when nobody waits for it any more.
     */
    suspend fun corePath(core: LinkCore, wantedHash: String?, onDownload: () -> Unit): String? = background.async {
        if (wantedHash != null) buildOf(core, wantedHash, onDownload) else newestBuild(core, onDownload)
    }.await()

    private suspend fun buildOf(core: LinkCore, wantedHash: String, onDownload: () -> Unit): String? {
        val installed = coreManager.getCorePathForCoreId(core.coreId)?.let { coreHashes.getHashForCore(it) }
        if (!wantedHash.equals(installed, ignoreCase = true)) onDownload()
        return when (val found = coreManager.resolveNetplayCorePath(core.coreId, wantedHash)) {
            is NetplayCoreResolution.Matched -> found.corePath
            is NetplayCoreResolution.Updated -> found.corePath
            is NetplayCoreResolution.CompatFound -> found.corePath
            NetplayCoreResolution.Unresolvable -> null
        }
    }

    private suspend fun newestBuild(core: LinkCore, onDownload: () -> Unit): String? {
        val info = LibretroCoreRegistry.getCoreById(core.coreId) ?: return coreManager.getCorePathForCoreId(core.coreId)
        val isInstalled = coreManager.getCorePathForCoreId(core.coreId) != null
        val hasUpdate = isInstalled && withTimeoutOrNull(longestUpdateCheck) { background.async { updateCheck.hasUpdate(info) }.await() } == true
        if (!isInstalled || hasUpdate) {
            onDownload()
            coreManager.downloadCore(info).onFailure { Logger.warn(TAG, "link core ${core.coreId}: ${it.message}") }
        }
        return coreManager.getCorePathForCoreId(core.coreId)
    }

    /**
     * What this player tells the partner about their game, or null for one that can't be linked.
     */
    suspend fun cardOf(gameId: Long, romPath: String, corePath: String, core: LinkCore): LinkGameCard? = withContext(Dispatchers.IO) {
        val game = games.getById(gameId) ?: return@withContext null
        val rom = File(romPath).takeIf { LinkCartridge.canLink(it, core) } ?: return@withContext null
        LinkGameCard(
            title = game.title,
            igdbId = game.igdbId,
            platformSlug = game.platformSlug,
            romHashPrefix = RomHashComputer.computeRomHashPrefix(rom) ?: return@withContext null,
            romSize = rom.length(),
            coreHash = coreHashes.getHashForCore(corePath) ?: return@withContext null
        )
    }

    suspend fun check(partner: LinkGameCard, own: LinkGameCard, ownRomPath: String, core: LinkCore): Checked = withContext(Dispatchers.IO) {
        when {
            partner.coreHash != own.coreHash -> Checked(LinkAnswer.OTHER_CORE)
            partner.romHashPrefix == own.romHashPrefix && partner.romSize == own.romSize -> Checked(LinkAnswer.READY, ownRomPath)
            else -> find(partner, core)?.let { rom ->
                if (LinkCartridge.canLink(rom, core)) Checked(LinkAnswer.READY, rom.path) else Checked(LinkAnswer.CANNOT_LINK)
            } ?: Checked(LinkAnswer.NO_GAME)
        }
    }

    private suspend fun find(card: LinkGameCard, core: LinkCore): File? {
        if (!core.supports(card.platformSlug)) return null
        val wanted = NetplaySession(
            sessionId = "",
            gameIgdbId = card.igdbId?.toInt(),
            gameTitle = card.title,
            coreId = core.coreId,
            romHashPrefix = card.romHashPrefix,
            coreHash = card.coreHash,
            protocolVersion = NETPLAY_ROOM_VERSION
        )
        return preflight.findCandidatesStep(wanted).firstNotNullOfOrNull { game ->
            (preflight.verifyGameStep(game, card.romHashPrefix) as? GameVerifyResult.Matched)
                ?.let { unpacked(File(it.localPath)) }
                ?.takeIf { it.length() == card.romSize }
        }
    }

    private fun unpacked(file: File): File {
        if (!file.extension.equals("zip", ignoreCase = true)) return file
        return ZipFile(file).use { zip ->
            val entry = ArchiveRomNaming.primaryZipEntry(zip) ?: return file
            val target = File(partnerGame(), ArchiveRomNaming.launchFileName(entry.name))
            zip.getInputStream(entry).use { input -> target.outputStream().use { input.copyTo(it) } }
            target
        }
    }

    private fun partnerGame(): File = File(context.cacheDir, "link_play").apply {
        deleteRecursively()
        mkdirs()
    }

    private companion object {
        const val TAG = "LinkGames"
    }
}

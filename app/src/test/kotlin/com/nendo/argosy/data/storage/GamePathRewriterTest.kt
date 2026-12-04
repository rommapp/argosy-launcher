package com.nendo.argosy.data.storage

import com.nendo.argosy.data.local.dao.DownloadQueueDao
import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameDiscDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.SaveOwnershipDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.dao.StateOwnershipDao
import com.nendo.argosy.data.remote.romm.inlineTransactionDatabase
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class GamePathRewriterTest {

    private val gameDao: GameDao = mockk(relaxed = true)
    private val gameDiscDao: GameDiscDao = mockk(relaxed = true)
    private val gameFileDao: GameFileDao = mockk(relaxed = true)
    private val saveSyncDao: SaveSyncDao = mockk(relaxed = true)
    private val saveOwnershipDao: SaveOwnershipDao = mockk(relaxed = true)
    private val stateOwnershipDao: StateOwnershipDao = mockk(relaxed = true)
    private val downloadQueueDao: DownloadQueueDao = mockk(relaxed = true)
    private val emulatorConfigDao: EmulatorConfigDao = mockk(relaxed = true)

    private val rewriter = GamePathRewriter(
        inlineTransactionDatabase(), gameDao, gameDiscDao, gameFileDao,
        saveSyncDao, saveOwnershipDao, stateOwnershipDao, downloadQueueDao, emulatorConfigDao
    )

    private val old = "/roms/switch/Diablo III_ Eternal Collection"
    private val new = "/roms/switch/Diablo III Eternal Collection"

    @Test
    fun `a game folder rewrite repoints every table that stores a path inside it`() = runTest {
        rewriter.rewriteGameFolder(GAME_ID, listOf(old to new))

        coVerify(exactly = 1) { gameDao.relocateLocalPaths(old, new) }
        coVerify(exactly = 1) { gameDao.relocateM3uPaths(old, new) }
        coVerify(exactly = 1) { gameDiscDao.relocateLocalPaths(old, new) }
        coVerify(exactly = 1) { gameFileDao.relocateLocalPaths(old, new) }
        coVerify(exactly = 1) { gameFileDao.relocateM3uPaths(old, new) }
        coVerify(exactly = 1) { saveSyncDao.relocateLocalSavePaths(old, new) }
        coVerify(exactly = 1) { saveOwnershipDao.relocateSavePaths(old, new) }
        coVerify(exactly = 1) { stateOwnershipDao.relocateStatePaths(old, new) }
        coVerify(exactly = 1) { downloadQueueDao.relocateTempFilePaths(old, new) }
        coVerify(exactly = 1) { emulatorConfigDao.relocateSavePathsForGame(GAME_ID, old, new) }
        coVerify(exactly = 1) { emulatorConfigDao.relocateMemcardPathsForGame(GAME_ID, old, new) }
    }

    @Test
    fun `a playlist renamed after its folder is repointed after the folder`() = runTest {
        val playlistOld = "$new.m3u/Diablo III_ Eternal Collection.m3u"
        val playlistNew = "$new.m3u/Diablo III Eternal Collection.m3u"

        rewriter.rewriteGameFolder(GAME_ID, listOf("$old.m3u" to "$new.m3u", playlistOld to playlistNew))

        coVerifyOrder {
            gameDao.relocateLocalPaths("$old.m3u", "$new.m3u")
            gameDao.relocateLocalPaths(playlistOld, playlistNew)
        }
    }

    @Test
    fun `a plain rewrite leaves save and download records alone`() = runTest {
        rewriter.rewrite(listOf(old to new))

        coVerify(exactly = 1) { gameDao.relocateLocalPaths(old, new) }
        coVerify(exactly = 0) { saveSyncDao.relocateLocalSavePaths(any(), any()) }
        coVerify(exactly = 0) { saveOwnershipDao.relocateSavePaths(any(), any()) }
        coVerify(exactly = 0) { stateOwnershipDao.relocateStatePaths(any(), any()) }
        coVerify(exactly = 0) { downloadQueueDao.relocateTempFilePaths(any(), any()) }
    }

    private companion object {
        const val GAME_ID = 4L
    }
}

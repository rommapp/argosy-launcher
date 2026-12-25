package com.nendo.argosy.ui.screens.common

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.data.download.DownloadFailureReason
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.remote.romm.RomMResult
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.scanner.AndroidAppMetadataFetcher
import com.nendo.argosy.data.update.ApkInstallManager
import com.nendo.argosy.domain.usecase.download.DownloadGameUseCase
import com.nendo.argosy.domain.usecase.download.DownloadResult
import com.nendo.argosy.domain.usecase.game.DeleteGameUseCase
import com.nendo.argosy.domain.usecase.game.RemoveServerRemovedGameUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameActionsDelegateTest {
    private val gameRepository = mockk<GameRepository>(relaxed = true)
    private val deleteGame = mockk<DeleteGameUseCase>(relaxed = true)
    private val removeServerRemoved = mockk<RemoveServerRemovedGameUseCase>(relaxed = true)
    private val downloadGame = mockk<DownloadGameUseCase>(relaxed = true)
    private val romM = mockk<RomMRepository>(relaxed = true)
    private val androidMetadata = mockk<AndroidAppMetadataFetcher>(relaxed = true)
    private val apkInstall = mockk<ApkInstallManager>(relaxed = true)
    private val notices = mutableListOf<Pair<NotificationType, NotificationText?>>()
    private val notifications = mockk<NotificationManager>(relaxed = true) {
        every { show(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } answers {
            val type = thirdArg<NotificationType>()
            notices += type to if (type == NotificationType.ERROR) secondArg() else firstArg<NotificationText>()
            "notice"
        }
    }

    private val downloads = GameDownloadActions(
        downloadGameUseCase = downloadGame,
        downloadManager = mockk(relaxed = true),
        apkInstallManager = apkInstall,
        notificationManager = notifications
    )

    private val removal = GameRemovalActions(
        gameRepository = gameRepository,
        deleteGameUseCase = deleteGame,
        removeServerRemovedGame = removeServerRemoved,
        storageBreakdown = mockk(relaxed = true),
        filePickerFlowUseCase = mockk(relaxed = true),
        removeOriginalDump = mockk(relaxed = true),
        notificationManager = notifications
    )

    private val delegate = GameActionsDelegate(
        downloads = downloads,
        removal = removal,
        gameRepository = gameRepository,
        soundManager = mockk(relaxed = true),
        romMRepository = romM,
        androidAppMetadata = androidMetadata,
        notificationManager = notifications
    )

    private fun game(source: GameSource, packageName: String? = null) = GameEntity(
        id = GAME_ID,
        platformId = 1L,
        platformSlug = "snes",
        title = "Example",
        sortTitle = "example",
        localPath = null,
        rommId = null,
        igdbId = null,
        packageName = packageName,
        source = source
    )

    private fun success(res: Int) = NotificationType.SUCCESS to NotificationText.Res(res)

    private fun error(res: Int) = NotificationType.ERROR to NotificationText.Res(res)

    @Test
    fun `a queued download says nothing`() = runTest {
        coEvery { downloadGame(GAME_ID) } returns DownloadResult.Queued

        downloads.queueDownload(GAME_ID)

        assertTrue(notices.isEmpty())
    }

    @Test
    fun `a multi-disc download says how many discs are coming`() = runTest {
        coEvery { downloadGame(GAME_ID) } returns DownloadResult.MultiDiscQueued(3)

        downloads.queueDownload(GAME_ID)

        assertEquals(
            listOf(
                NotificationType.SUCCESS to
                    NotificationText.Plural(R.plurals.common_notice_discs_queued, 3, listOf(3))
            ),
            notices
        )
    }

    @Test
    fun `a failed extraction shows the notice unless the screen offers its own prompt`() = runTest {
        val failure = DownloadResult.ExtractionFailed(GAME_ID, "game.zip", mockk<DownloadFailureReason>())
        coEvery { downloadGame(GAME_ID) } returns failure

        downloads.queueDownload(GAME_ID)
        assertEquals(listOf(error(R.string.common_notice_extraction_failed)), notices)

        notices.clear()
        var prompted: DownloadResult.ExtractionFailed? = null
        downloads.queueDownload(GAME_ID) { prompted = it }
        assertEquals(failure, prompted)
        assertTrue(notices.isEmpty())
    }

    @Test
    fun `an android game refreshes from the app store and any other from the server`() = runTest {
        coEvery { gameRepository.getById(GAME_ID) } returns game(GameSource.ANDROID_APP, "com.example")
        coEvery { androidMetadata.fetch(GAME_ID, "com.example") } returns true

        assertTrue(delegate.refreshData(GAME_ID))
        coVerify(exactly = 0) { romM.refreshGameData(any()) }

        coEvery { gameRepository.getById(GAME_ID) } returns game(GameSource.ROMM_SYNCED)
        coEvery { romM.refreshGameData(GAME_ID) } returns RomMResult.Success(Unit)

        assertTrue(delegate.refreshData(GAME_ID))
        assertEquals(
            listOf(
                success(R.string.common_notice_android_data_refreshed),
                success(R.string.common_notice_game_data_refreshed)
            ),
            notices
        )
    }

    @Test
    fun `an android game the app store does not know reports the failure`() = runTest {
        coEvery { gameRepository.getById(GAME_ID) } returns game(GameSource.ANDROID_APP, "com.example")
        coEvery { androidMetadata.fetch(GAME_ID, "com.example") } returns false

        assertFalse(delegate.refreshData(GAME_ID))

        assertEquals(listOf(error(R.string.common_notice_app_data_failed)), notices)
    }

    @Test
    fun `removing from the library reports both outcomes`() = runTest {
        coEvery { removeServerRemoved(GAME_ID) } returns false
        coEvery { deleteGame.removeFromLibrary(GAME_ID) } returns true
        assertTrue(removal.removeFromLibrary(GAME_ID))

        coEvery { deleteGame.removeFromLibrary(GAME_ID) } returns false
        assertFalse(removal.removeFromLibrary(GAME_ID))

        assertEquals(
            listOf(
                success(R.string.common_notice_removed_from_library),
                error(R.string.common_notice_remove_failed)
            ),
            notices
        )
    }

    @Test
    fun `only a failed install is reported`() = runTest {
        coEvery { apkInstall.installApkForGame(GAME_ID) } returns true
        downloads.installApk(GAME_ID)
        assertTrue(notices.isEmpty())

        coEvery { apkInstall.installApkForGame(GAME_ID) } returns false
        downloads.installApk(GAME_ID)
        assertEquals(listOf(error(R.string.common_notice_apk_install_failed)), notices)
    }

    private companion object {
        const val GAME_ID = 7L
    }
}

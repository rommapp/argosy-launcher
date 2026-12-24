package com.nendo.argosy.data.emulator

import android.app.Application
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NoticeImage
import com.nendo.argosy.core.notification.NotificationCategory
import com.nendo.argosy.core.notification.NotificationDuration
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.data.local.dao.GameArtDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameArtEntity
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.ArtSlot
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncFailure
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.sync.SaveLookup
import com.nendo.argosy.data.sync.VersionNames
import com.nendo.argosy.domain.usecase.save.SyncSaveOnSessionEndUseCase
import com.nendo.argosy.ui.common.SessionEndNoticeCopyResources
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.Instant

class SessionEndNoticesTest {
    private val gameId = 7L
    private val gameTitle = "Synthetic Quest"
    private val syncKey = "sync-$gameId"

    private val gameDao: GameDao = mockk(relaxed = true)
    private val gameArtDao: GameArtDao = mockk(relaxed = true)
    private val notificationManager: NotificationManager = mockk(relaxed = true)
    private val game: GameEntity = mockk(relaxed = true)
    private val application: Application = mockk(relaxed = true)
    private val versionNames: VersionNames = mockk { coEvery { nameOfSession(any(), any()) } returns null }

    private val notices = SessionEndNotices(
        application = application,
        gameDao = gameDao,
        gameArtDao = gameArtDao,
        notificationManager = notificationManager,
        copy = SessionEndNoticeCopyResources(),
        versionNames = versionNames
    )

    @Before
    fun setup() {
        every { game.title } returns gameTitle
        coEvery { gameDao.getById(gameId) } returns game
        coEvery { gameArtDao.getForGame(gameId) } returns emptyList()
    }

    private fun synced(sync: SyncSaveOnSessionEndUseCase.Result) =
        SessionSaveOutcome.Synced(SaveCacheManager.CacheResult.Created(timestamp = 1L), sync, conflictId = null)

    private fun verifyToast(
        titleRes: Int,
        type: NotificationType,
        duration: NotificationDuration,
        category: NotificationCategory = NotificationCategory.SAVE
    ) {
        verify(exactly = 1) {
            notificationManager.show(
                title = NotificationText.Res(titleRes),
                subtitle = NotificationText.Raw(gameTitle),
                type = type,
                images = emptyList(),
                platformSlug = null,
                duration = duration,
                key = syncKey,
                immediate = true,
                accentColor = null,
                category = category
            )
        }
    }

    private fun verifyNoToast() {
        verify(exactly = 0) {
            notificationManager.show(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `an uploaded save at session end toasts save uploaded under the game's sync key`() = runTest {
        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.Uploaded())

        verifyToast(R.string.sync_session_save_uploaded, NotificationType.SUCCESS, NotificationDuration.MEDIUM)
    }

    @Test
    fun `a game with more than one version names the one that was played`() = runTest {
        coEvery { versionNames.nameOfSession(gameId, 12L) } returns "Japan"
        val subtitles = mutableListOf<NotificationText?>()
        every {
            notificationManager.show(any(), captureNullable(subtitles), any(), any(), any(), any(), any(), any(), any(), any())
        } returns "id"

        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.Uploaded(), variantFileId = 12L)

        assertEquals(
            listOf<NotificationText?>(NotificationText.Res(R.string.save_channels_row_fact_joined, listOf(gameTitle, "Japan"))),
            subtitles
        )
    }

    @Test
    fun `a save RomM has no file for says so instead of blaming the connection`() = runTest {
        every { application.getString(R.string.save_versions_session_not_matched) } returns "No match"
        val subtitles = mutableListOf<NotificationText?>()
        every {
            notificationManager.show(any(), captureNullable(subtitles), any(), any(), any(), any(), any(), any(), any(), any())
        } returns "id"

        notices.sessionSaveSynced(
            gameId,
            SyncSaveOnSessionEndUseCase.Result.Error("RomM has no file", SaveSyncFailure.NO_MATCHING_FILE)
        )

        assertEquals(
            listOf<NotificationText?>(
                NotificationText.Res(R.string.sync_session_save_upload_failed_subtitle, listOf(gameTitle, "No match"))
            ),
            subtitles
        )
    }

    @Test
    fun `an unchanged save at session end toasts no save changes briefly`() = runTest {
        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.NoChange)

        verifyToast(R.string.sync_session_save_unchanged, NotificationType.INFO, NotificationDuration.SHORT)
    }

    @Test
    fun `a queued upload at session end toasts that the save is on this device and not uploaded yet`() = runTest {
        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.Queued)

        verifyToast(R.string.sync_session_save_queued, NotificationType.INFO, NotificationDuration.MEDIUM)
    }

    @Test
    fun `a conflict at session end posts no toast and leaves it to the conflict modal`() = runTest {
        val conflict = SyncSaveOnSessionEndUseCase.Result.Conflict(
            gameId = gameId,
            emulatorId = "test-emulator",
            channelName = null,
            upload = SaveSyncResult.Conflict(gameId, Instant.EPOCH, Instant.EPOCH)
        )

        notices.sessionSaveSynced(gameId, conflict)

        verifyNoToast()
    }

    @Test
    fun `no save found or sync not configured at session end posts no toast`() = runTest {
        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.NoSaveFound)
        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.NotConfigured)

        verifyNoToast()
    }

    @Test
    fun `a session end that cannot find its game toasts upload failed with the reason`() = runTest {
        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.Error("Game not found"))

        verify(exactly = 1) {
            notificationManager.show(
                title = NotificationText.Res(R.string.sync_session_save_upload_failed),
                subtitle = NotificationText.Res(
                    R.string.sync_session_save_upload_failed_subtitle,
                    listOf(gameTitle, "Game not found")
                ),
                type = NotificationType.ERROR,
                images = emptyList(),
                platformSlug = null,
                duration = NotificationDuration.MEDIUM,
                key = syncKey,
                immediate = true,
                accentColor = null,
                category = NotificationCategory.SAVE
            )
        }
    }

    @Test
    fun `a save the session end could not back up toasts that it could not back it up`() = runTest {
        notices.sessionSaveNotKept(gameId)

        verifyToast(R.string.sync_session_save_not_kept, NotificationType.ERROR, NotificationDuration.LONG)
    }

    @Test
    fun `an orphaned save that uploads toasts save uploaded`() = runTest {
        notices.orphanSaveRecovered(gameId, synced(SyncSaveOnSessionEndUseCase.Result.Uploaded()))

        verifyToast(
            R.string.sync_session_save_uploaded_orphan,
            NotificationType.SUCCESS,
            NotificationDuration.MEDIUM,
            NotificationCategory.GENERAL
        )
    }

    @Test
    fun `an orphaned save whose upload is queued toasts that it is on this device and not uploaded yet`() = runTest {
        notices.orphanSaveRecovered(gameId, synced(SyncSaveOnSessionEndUseCase.Result.Queued))

        verifyToast(
            R.string.sync_session_save_queued_orphan,
            NotificationType.INFO,
            NotificationDuration.MEDIUM,
            NotificationCategory.GENERAL
        )
    }

    @Test
    fun `any other orphan recovery outcome posts no toast`() = runTest {
        listOf(
            SessionSaveOutcome.CacheFailed,
            SessionSaveOutcome.Exempt,
            SessionSaveOutcome.NothingToSave,
            SessionSaveOutcome.Unreadable(SaveLookup.Unreadable("/saves/test"), "test-emulator"),
            synced(SyncSaveOnSessionEndUseCase.Result.NoChange),
            synced(SyncSaveOnSessionEndUseCase.Result.NoSaveFound),
            synced(SyncSaveOnSessionEndUseCase.Result.NotConfigured),
            synced(
                SyncSaveOnSessionEndUseCase.Result.Conflict(
                    gameId = gameId,
                    emulatorId = "test-emulator",
                    channelName = null,
                    upload = SaveSyncResult.Conflict(gameId, Instant.EPOCH, Instant.EPOCH)
                )
            ),
            synced(SyncSaveOnSessionEndUseCase.Result.Error("Game not found"))
        ).forEach { notices.orphanSaveRecovered(gameId, it) }

        verifyNoToast()
    }

    @Test
    fun `every session-end toast uses the sync key of its game`() = runTest {
        val keys = mutableListOf<String?>()
        every {
            notificationManager.show(any(), any(), any(), any(), any(), any(), captureNullable(keys), any(), any(), any())
        } returns "id"

        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.Uploaded())
        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.NoChange)
        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.Queued)
        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.Error("Game not found"))
        notices.sessionSaveNotKept(gameId)
        notices.orphanSaveRecovered(gameId, synced(SyncSaveOnSessionEndUseCase.Result.Uploaded()))
        notices.orphanSaveRecovered(gameId, synced(SyncSaveOnSessionEndUseCase.Result.Queued))

        assertEquals(List(7) { syncKey }, keys)
    }

    @Test
    fun `a toast that fails to post never throws into the session end`() = runTest {
        every {
            notificationManager.show(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } throws IllegalStateException("host gone")

        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.Uploaded())
        notices.sessionSaveNotKept(gameId)
        notices.orphanSaveRecovered(gameId, synced(SyncSaveOnSessionEndUseCase.Result.Uploaded()))
    }

    @Test
    fun `a session end that cannot name its game puts the fallback name on the upload failed toast`() = runTest {
        coEvery { gameDao.getById(gameId) } returns null
        every { application.getString(R.string.sync_session_save_upload_failed_name_fallback) } returns "Save"

        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.Error("Game not found"))

        verify(exactly = 1) {
            notificationManager.show(
                title = NotificationText.Res(R.string.sync_session_save_upload_failed),
                subtitle = NotificationText.Res(
                    R.string.sync_session_save_upload_failed_subtitle,
                    listOf("Save", "Game not found")
                ),
                type = NotificationType.ERROR,
                images = emptyList(),
                platformSlug = null,
                duration = NotificationDuration.MEDIUM,
                key = syncKey,
                immediate = true,
                accentColor = null,
                category = NotificationCategory.SAVE
            )
        }
    }

    @Test
    fun `every session-end toast shows the game's cover`() = runTest {
        coEvery { gameArtDao.getForGame(gameId) } returns listOf(
            GameArtEntity(gameId = gameId, slot = ArtSlot.COVER.name, cachedPath = "/covers/7.png")
        )
        val images = mutableListOf<List<NoticeImage>>()
        every {
            notificationManager.show(any(), any(), any(), capture(images), any(), any(), any(), any(), any(), any())
        } returns "id"

        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.Uploaded())
        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.NoChange)
        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.Queued)
        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.Error("Game not found"))
        notices.sessionSaveNotKept(gameId)
        notices.orphanSaveRecovered(gameId, synced(SyncSaveOnSessionEndUseCase.Result.Uploaded()))
        notices.orphanSaveRecovered(gameId, synced(SyncSaveOnSessionEndUseCase.Result.Queued))

        assertEquals(List(7) { listOf(NoticeImage.Cover("/covers/7.png")) }, images)
    }

    @Test
    fun `a cancelled session end passes through the notice guard`() = runTest {
        coEvery { gameDao.getById(gameId) } throws CancellationException("cancelled")

        val thrown = runCatching { notices.sessionSaveNotKept(gameId) }.exceptionOrNull()

        assertTrue(thrown is CancellationException)
    }

    @Test
    fun `an input-output error while posting a notice never throws into the session end`() = runTest {
        coEvery { gameArtDao.getForGame(gameId) } throws IOException("disk I/O error")

        notices.sessionSaveSynced(gameId, SyncSaveOnSessionEndUseCase.Result.Uploaded())
        notices.sessionSaveNotKept(gameId)
        notices.orphanSaveRecovered(gameId, synced(SyncSaveOnSessionEndUseCase.Result.Uploaded()))

        verifyNoToast()
    }
}

package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.repository.SaveSyncFailure
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.sync.fixtures.approveHardcoreDowngrade
import com.nendo.argosy.data.sync.fixtures.download
import com.nendo.argosy.data.sync.fixtures.getActiveChannel
import com.nendo.argosy.data.sync.fixtures.isEligible
import com.nendo.argosy.data.sync.fixtures.keepLocal
import com.nendo.argosy.data.sync.fixtures.keepServer
import com.nendo.argosy.data.sync.fixtures.launchChannel
import com.nendo.argosy.data.sync.fixtures.preLaunch
import com.nendo.argosy.data.sync.fixtures.sessionChannel
import com.nendo.argosy.data.sync.fixtures.sync
import com.nendo.argosy.data.sync.fixtures.upload
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapshotSyncRouterTest {

    private val engine = mockk<SnapshotSyncEngine>()
    private val activeSaves = mockk<com.nendo.argosy.data.repository.ActiveSaveRepository>()
    private val router = SnapshotSyncRouter(engine, activeSaves, mockk(relaxed = true), mockk(relaxed = true))

    @Test
    fun `a launch with no channel asked for syncs the active channel on a snapshot server`() = runBlocking {
        coEvery { engine.isEligible(5) } returns true
        coEvery { activeSaves.getActiveChannel(5) } returns "speedrun"

        org.junit.Assert.assertEquals("speedrun", router.launchChannel(5, null))
        org.junit.Assert.assertEquals("slot1", router.launchChannel(5, "slot1"))
    }

    @Test
    fun `a hardcore session keeps its channel on a snapshot server and drops it on an older one`() = runBlocking {
        coEvery { engine.isEligible(5) } returns true
        coEvery { engine.isEligible(6) } returns false

        org.junit.Assert.assertEquals("speedrun", router.sessionChannel(5, isHardcore = true, activeChannel = "speedrun"))
        org.junit.Assert.assertEquals(null, router.sessionChannel(6, isHardcore = true, activeChannel = "speedrun"))
        org.junit.Assert.assertEquals("speedrun", router.sessionChannel(6, isHardcore = false, activeChannel = "speedrun"))
    }

    @Test
    fun `a server save that can't be placed is asked about before the game starts`() = runBlocking {
        coEvery { engine.isEligible(5) } returns true
        coEvery { engine.sync(5, "argosy", null, pushesStates = false) } returnsMany listOf(
            SnapshotSyncResult.Failed("memory card is damaged", SnapshotFailure.NOT_PLACED),
            SnapshotSyncResult.Failed("push refused", SnapshotFailure.OFFLINE)
        )

        val notPlaced = router.preLaunch(5, "argosy", null) as com.nendo.argosy.data.repository.PreLaunchSyncResult.LocalModified
        assertTrue(notPlaced.restoreFailed)
        org.junit.Assert.assertEquals(
            com.nendo.argosy.data.repository.PreLaunchSyncResult.LocalIsNewer,
            router.preLaunch(5, "argosy", null)
        )
    }

    @Test
    fun `an empty channel with no local save hands the launch to the server-save negotiation`() = runBlocking {
        coEvery { engine.isEligible(5) } returns true
        coEvery { engine.sync(5, "argosy", null, pushesStates = false) } returns SnapshotSyncResult.Empty

        org.junit.Assert.assertEquals(null, router.preLaunch(5, "argosy", null))
    }

    @Test
    fun `a download from an empty channel places a save outside it only when asked to`() = runBlocking {
        coEvery { engine.isEligible(5) } returns true
        coEvery { engine.keepServer(5, "argosy", null) } returns SnapshotSyncResult.Empty

        org.junit.Assert.assertEquals(null, router.download(5, "argosy", null, placeOutsideChannel = true))
        org.junit.Assert.assertEquals(
            com.nendo.argosy.data.repository.SaveSyncResult.Success(noOp = true),
            router.download(5, "argosy", null)
        )
    }

    @Test
    fun `a launch on an older server keeps syncing autosave`() = runBlocking {
        coEvery { engine.isEligible(5) } returns false

        org.junit.Assert.assertEquals(null, router.launchChannel(5, null))
    }

    @Test
    fun `an upload that loses the server is an error to retry, not a sync that is off`() = runBlocking {
        coEvery { engine.isEligible(5) } returns true
        coEvery { engine.sync(5, "argosy", null, false, placesServerSave = false) } returns SnapshotSyncResult.NoConnection

        val result = router.upload(5, "argosy", null, keepLocal = false, isHardcore = false)

        assertTrue(result is SaveSyncResult.Error)
    }

    @Test
    fun `a file RomM can't match is told apart from a server that doesn't answer`(): Unit = runBlocking {
        coEvery { engine.isEligible(5) } returns true
        coEvery { engine.sync(5, "argosy", null, false, placesServerSave = false) } returnsMany
            listOf(SnapshotSyncResult.NotMatched, SnapshotSyncResult.NoConnection)

        val unmatched = router.upload(5, "argosy", null, keepLocal = false, isHardcore = false) as SaveSyncResult.Error
        val offline = router.upload(5, "argosy", null, keepLocal = false, isHardcore = false) as SaveSyncResult.Error

        org.junit.Assert.assertEquals(SaveSyncFailure.NO_MATCHING_FILE, unmatched.reason)
        org.junit.Assert.assertEquals(SaveSyncFailure.SERVER_UNREACHABLE, offline.reason)
    }

    @Test
    fun `a launch of a file RomM can't match starts with the local save and no offline question`() = runBlocking {
        coEvery { engine.isEligible(5) } returns true
        coEvery { engine.sync(5, "argosy", null, pushesStates = false) } returns SnapshotSyncResult.NotMatched

        org.junit.Assert.assertEquals(
            com.nendo.argosy.data.repository.PreLaunchSyncResult.LocalIsNewer,
            router.preLaunch(5, "argosy", null)
        )
    }

    @Test
    fun `a launch or download that loses the server never falls back to the older endpoints`() = runBlocking {
        coEvery { engine.isEligible(5) } returns true
        coEvery { engine.sync(5, "argosy", null, pushesStates = false) } returns SnapshotSyncResult.NoConnection
        coEvery { engine.keepServer(5, "argosy", null) } returns SnapshotSyncResult.NoConnection

        org.junit.Assert.assertEquals(
            com.nendo.argosy.data.repository.PreLaunchSyncResult.NoConnection,
            router.preLaunch(5, "argosy", null)
        )
        assertTrue(router.download(5, "argosy", null, placeOutsideChannel = true) is SaveSyncResult.Error)
    }

    @Test
    fun `a refused softcore push over a hardcore current parks as a hardcore conflict`() = runBlocking {
        coEvery { engine.isEligible(5) } returns true
        coEvery { engine.sync(5, "argosy", null, false, placesServerSave = false) } returns SnapshotSyncResult.HardcoreDowngrade(41)

        val result = router.upload(5, "argosy", null, keepLocal = false, isHardcore = false)

        assertTrue((result as SaveSyncResult.Conflict).isHardcoreDowngrade)
    }

    @Test
    fun `approving the downgrade pushes the local save with the approval`() = runBlocking {
        coEvery { engine.isEligible(5) } returns true
        coEvery { engine.keepLocal(5, "argosy", null, approveHardcoreDowngrade = true) } returns SnapshotSyncResult.Pushed(42)

        router.approveHardcoreDowngrade(5, "argosy", null)

        coVerify { engine.keepLocal(5, "argosy", null, false, true) }
    }

    @Test
    fun `a pre-launch snapshot conflict asks with the snapshot choices`() = runBlocking {
        coEvery { engine.isEligible(5) } returns true
        coEvery { engine.sync(5, "argosy", null, pushesStates = false) } returns SnapshotSyncResult.Conflict(null, 43, "/saves/lunar.srm")

        val result = router.preLaunch(5, "argosy", null)

        val modified = result as com.nendo.argosy.data.repository.PreLaunchSyncResult.LocalModified
        assertTrue(modified.snapshotConflict)
        org.junit.Assert.assertEquals("/saves/lunar.srm", modified.localSavePath)
    }

    @Test
    fun `a pre-launch snapshot sync with nothing to do reports it settled`() = runBlocking {
        coEvery { engine.isEligible(5) } returns true
        coEvery { engine.sync(5, "argosy", null, pushesStates = false) } returns SnapshotSyncResult.UpToDate

        val result = router.preLaunch(5, "argosy", null)

        org.junit.Assert.assertEquals(com.nendo.argosy.data.repository.PreLaunchSyncResult.SnapshotSettled, result)
    }

    @Test
    fun `a failed pre-launch snapshot sync launches the local save`() = runBlocking {
        coEvery { engine.isEligible(5) } returns true
        coEvery { engine.sync(5, "argosy", null, pushesStates = false) } returns SnapshotSyncResult.Failed("offline")

        val result = router.preLaunch(5, "argosy", null)

        org.junit.Assert.assertEquals(com.nendo.argosy.data.repository.PreLaunchSyncResult.LocalIsNewer, result)
    }
}

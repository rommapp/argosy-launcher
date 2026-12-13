package com.nendo.argosy.data.storage

import android.os.Environment
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AndroidDataRouteTest {

    private val mirror = mockk<AndroidDataMirror>(relaxed = true)
    private val accessor = AndroidDataAccessor(mockk(relaxed = true), mirror, mockk(relaxed = true))

    private val save = "/storage/emulated/0/Android/data/com.github.stenzek.duckstation/files/memcards/Game_1.mcd"
    private val copy = "/data/user/0/com.nendo.argosy/files/android-data-mirror/0/Android/data/com.github.stenzek.duckstation/files/memcards/Game_1.mcd"
    private val sdCardSave = "/storage/2C32-CEEB/Android/data/com.armsx2/files/memcards/Mcd001.ps2"

    @Before
    fun setUp() {
        mockkStatic(Environment::class)
        every { Environment.isExternalStorageManager() } returns true
        every { mirror.isActive } returns false
        every { mirror.canClaim } returns false
        every { mirror.realPathOf(any()) } returns null
        every { mirror.realPathOf(copy) } returns save
        every { mirror.isMirrorPath(any()) } answers { firstArg<String>() == copy }
        every { mirror.claimedPathFor(any()) } returns null
        every { mirror.mirrorPathFor(save) } returns copy
        every { mirror.mirrorPathFor(sdCardSave) } returns null
    }

    @After
    fun tearDown() {
        unmockkStatic(Environment::class)
    }

    @Test
    fun `a claimed save is read from the copy`() {
        every { mirror.isClaimed(save) } returns true
        every { mirror.claimedPathFor(save) } returns copy

        assertEquals(copy, accessor.getFile(save).path)
        assertTrue(accessor.reaches(save))
        assertTrue(accessor.isMirrored(save))
    }

    @Test
    fun `a claimed save that root stops reaching falls back to its direct path`() {
        every { mirror.isClaimed(save) } returns true

        assertEquals(save, accessor.getFile(save).path)
    }

    @Test
    fun `a path inside the copy leads back to the real save once nothing claims it`() {
        assertEquals(save, accessor.getFile(copy).path)

        every { mirror.claimedPathFor(save) } returns copy
        assertEquals(copy, accessor.getFile(copy).path)
    }

    @Test
    fun `everything goes through root when no other route works`() {
        every { mirror.canClaim } returns true

        assertTrue(accessor.mirrorsEverything())
        assertTrue(accessor.reaches(save))
        assertEquals(copy, accessor.getFile(save).path)
        assertEquals(copy, accessor.getLiveFile(save).path)
    }

    @Test
    fun `root is left alone until storage access is granted`() {
        every { Environment.isExternalStorageManager() } returns false
        every { mirror.canClaim } returns true

        assertFalse(accessor.mirrorsEverything())
    }

    @Test
    fun `a device with neither root nor another route mirrors nothing`() {
        assertFalse(accessor.mirrorsEverything())
        assertFalse(accessor.reaches(save))
        assertEquals(save, accessor.getFile(save).path)
    }

    @Test
    fun `an sd card save never leaves its plain path`() {
        every { mirror.canClaim } returns true

        assertEquals(sdCardSave, accessor.getFile(sdCardSave).path)
        assertFalse(accessor.isMirrored(sdCardSave))
        assertFalse(accessor.reachesThroughRoot(sdCardSave))
    }

    @Test
    fun `the watched file is the real one while the save itself is claimed`() {
        every { mirror.claimedPathFor(save) } returns copy

        assertEquals(save, accessor.getLiveFile(save).path)
        assertEquals(save, accessor.getLiveFile(copy).path)
    }

    @Test
    fun `claims are made only where a root route allows them`() {
        accessor.claimForRoot(listOf(save))
        verify(exactly = 0) { mirror.claim(any()) }

        every { mirror.canClaim } returns true
        accessor.claimForRoot(listOf(copy))
        verify(exactly = 1) { mirror.claim(listOf(save)) }
    }

    @Test
    fun `a device outside the owning group keeps mirroring every path and never claims`() {
        every { mirror.isActive } returns true
        every { mirror.sync(listOf(save)) } returns true

        assertEquals(true, accessor.syncMirror(listOf(copy)))
        assertEquals(copy, accessor.getFile(save).path)
        accessor.claimForRoot(listOf(save))

        verify(exactly = 0) { mirror.syncClaims(any()) }
        verify(exactly = 0) { mirror.claim(any()) }
    }

    @Test
    fun `carrying out an unclaimed path has nothing to report`() {
        every { mirror.syncClaims(listOf(save)) } returns null

        assertNull(accessor.syncMirror(listOf(save)))
    }
}

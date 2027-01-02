package com.nendo.argosy.ui.screens.settings.cores

import com.nendo.argosy.data.emulator.BuiltinCores
import com.nendo.argosy.data.emulator.CorePlatform
import com.nendo.argosy.data.emulator.DownloadedCore
import com.nendo.argosy.data.emulator.MissingBios
import com.nendo.argosy.data.emulator.PlatformCores
import com.nendo.argosy.libretro.CoreDownloadFailure
import com.nendo.argosy.libretro.CoreQueueState
import com.nendo.argosy.libretro.LibretroCoreRegistry
import com.nendo.argosy.libretro.QueuedCore
import com.nendo.argosy.ui.screens.settings.sections.coreBuildDate
import com.nendo.argosy.ui.screens.settings.sections.formatCoreBuildStamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.util.Locale

class ManageCoresStateTest {

    private val gba = CorePlatform(1L, "gba")

    private fun row(
        inUse: String = "mgba",
        isPicked: Boolean = false,
        missingBios: Map<String, MissingBios> = emptyMap()
    ) = PlatformCores(
        platform = gba,
        name = "Game Boy Advance",
        cores = LibretroCoreRegistry.getCoresForPlatform("gba"),
        inUseId = inUse,
        defaultId = "mgba",
        isPicked = isPicked,
        missingBios = missingBios
    )

    private fun downloaded(coreId: String, isDamaged: Boolean = false) =
        DownloadedCore(checkNotNull(LibretroCoreRegistry.getCoreById(coreId)), sizeBytes = 1L, isDamaged = isDamaged)

    private fun state(
        vararg cores: DownloadedCore,
        row: PlatformCores = row(),
        queue: CoreQueueState = CoreQueueState()
    ) = ManageCoresState(
        cores = BuiltinCores(listOf(row), cores.toList(), cores.map { it.info.coreId }.toSet()),
        queue = queue
    )

    @Test
    fun `a platform says nothing while all is well or the core is just not there yet`() {
        assertNull(state(downloaded("mgba")).noteOf(row()))
        assertNull(state().noteOf(row()))
    }

    @Test
    fun `a platform shows the download it waits for over anything else`() {
        val first = CoreQueueState(jobs = listOf(QueuedCore("vbam", percent = 45, platforms = listOf(gba))))
        assertEquals(CoreNote.Downloading("VBA-M", 45), state(downloaded("mgba", isDamaged = true), queue = first).noteOf(row()))

        val second = first.copy(jobs = listOf(QueuedCore("fceumm")) + first.jobs)
        assertEquals(CoreNote.Waiting("VBA-M"), state(downloaded("mgba"), queue = second).noteOf(row()))
    }

    @Test
    fun `a platform whose missing core downloads for another one shows that too`() {
        val queue = CoreQueueState(jobs = listOf(QueuedCore("mgba", percent = 10)))
        assertEquals(CoreNote.Downloading("mGBA", 10), state(queue = queue).noteOf(row()))
        assertNull(state(downloaded("mgba"), queue = queue).noteOf(row()))
    }

    @Test
    fun `a failed pick, a damaged file and a missing BIOS are told`() {
        val failed = CoreQueueState(
            failures = mapOf("vbam" to CoreDownloadFailure.Offline),
            failedPicks = mapOf("gba" to "vbam")
        )
        assertEquals(
            CoreNote.Failed("VBA-M", CoreDownloadFailure.Offline),
            state(downloaded("mgba"), queue = failed).noteOf(row())
        )
        assertEquals(CoreNote.Damaged, state(downloaded("mgba", isDamaged = true)).noteOf(row()))
        val needsBios = row(missingBios = mapOf("mgba" to MissingBios(listOf("gba_bios.bin"))))
        assertEquals(CoreNote.NeedsBios, state(downloaded("mgba"), row = needsBios).noteOf(needsBios))
    }

    @Test
    fun `each core of a platform offers what pressing it does`() {
        val queue = CoreQueueState(
            jobs = listOf(QueuedCore("gambatte"), QueuedCore("vba_next")),
            failures = mapOf("gpsp" to CoreDownloadFailure.TimedOut)
        )
        val state = state(downloaded("mgba"), downloaded("vbam"), downloaded("gba_ds", isDamaged = true), queue = queue)
        assertEquals(CoreOffer.IN_USE, state.offerOf(row(), "mgba"))
        assertEquals(CoreOffer.USE, state.offerOf(row(), "vbam"))
        assertEquals(CoreOffer.DOWNLOAD_AGAIN, state.offerOf(row(), "gba_ds"))
        assertEquals(CoreOffer.TRY_AGAIN, state.offerOf(row(), "gpsp"))
        assertEquals(CoreOffer.BUSY, state.offerOf(row(), "vba_next"))
        assertEquals(CoreOffer.DOWNLOAD, state().offerOf(row(), "mgba"))
    }

    @Test
    fun `reset is offered only for another pick while the default is downloaded`() {
        val picked = row(inUse = "vbam", isPicked = true)
        assertTrue(state(downloaded("mgba"), downloaded("vbam"), row = picked).canReset(picked))
        assertFalse(state(downloaded("vbam"), row = picked).canReset(picked))
        val automatic = row(inUse = "vbam")
        assertFalse(state(downloaded("vbam"), downloaded("mgba"), row = automatic).canReset(automatic))
    }

    @Test
    fun `popup focus falls back to the first row when its row is gone`() {
        val state = state(downloaded("mgba"))
        val open = OpenCorePopup(CorePopup.Core("mgba"), focusedKey = ManageCoresState.KEY_OLDER)
        assertEquals(listOf(ManageCoresState.KEY_DOWNLOAD, ManageCoresState.KEY_DELETE), state.keysOf(open.popup))
        assertEquals(ManageCoresState.KEY_DOWNLOAD, state.focusedKeyOf(open))
        assertTrue(state.keysOf(CorePopup.Core("vbam")).isEmpty())
    }

    @Test
    fun `an http date renders as a localized date and anything else as is`() {
        val raw = "Sun, 11 Oct 2026 03:09:01 GMT"
        assertEquals("Oct 11, 2026", coreBuildDate(raw, ZoneOffset.UTC, Locale.US))
        assertTrue(formatCoreBuildStamp(raw, ZoneOffset.UTC, Locale.US).startsWith("Oct 11, 2026"))
        assertNull(coreBuildDate("v1.4", ZoneOffset.UTC, Locale.US))
        assertEquals("v1.4", formatCoreBuildStamp("v1.4", ZoneOffset.UTC, Locale.US))
    }
}

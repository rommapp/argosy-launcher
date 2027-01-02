package com.nendo.argosy.libretro

import com.nendo.argosy.data.emulator.BuiltinCoreChoice
import com.nendo.argosy.data.emulator.CorePlatform
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
class CoreDownloadQueueTest {

    private val gba = CorePlatform(1L, "gba")
    private val gb = CorePlatform(2L, "gb")
    private val choice = mockk<BuiltinCoreChoice>(relaxed = true)
    private val answers = mutableMapOf<String, CompletableDeferred<Result<File>>>()
    private val started = mutableListOf<String>()
    private val manager = mockk<LibretroCoreManager> {
        coEvery { downloadCore(any(), any()) } coAnswers {
            val id = firstArg<LibretroCoreRegistry.CoreInfo>().coreId
            started += id
            secondArg<((Float) -> Unit)?>()?.invoke(0.45f)
            answerFor(id).await()
        }
    }

    private fun answerFor(coreId: String) = answers.getOrPut(coreId) { CompletableDeferred() }

    private fun TestScope.finish(coreId: String, result: Result<File> = Result.success(File(coreId))) {
        answerFor(coreId).complete(result)
        answers.remove(coreId)
        runCurrent()
    }

    private val offline = Result.failure<File>(UnknownHostException("no network"))

    private fun queueTest(body: suspend TestScope.(CoreDownloadQueue) -> Unit) = runTest {
        val queue = CoreDownloadQueue(manager, choice, backgroundScope)
        runCurrent()
        body(queue)
    }

    @Test
    fun `a second core waits for the first and then downloads`() = queueTest { queue ->
        queue.download("mgba")
        queue.download("vbam")
        runCurrent()
        assertEquals(listOf("mgba"), started)
        assertEquals(listOf(45, 0), queue.state.value.jobs.map { it.percent })

        finish("mgba")
        assertEquals(listOf("mgba", "vbam"), started)
        finish("vbam")
        assertTrue(queue.state.value.jobs.isEmpty())
        assertEquals(2, queue.state.value.finished)
    }

    @Test
    fun `a platform gets its core only once the download ends`() = queueTest { queue ->
        queue.downloadFor(gba, "vbam")
        runCurrent()
        coVerify(exactly = 0) { choice.use(any(), any()) }
        finish("vbam")
        coVerify(exactly = 1) { choice.use(gba, "vbam") }
    }

    @Test
    fun `two platforms can wait for the same download`() = queueTest { queue ->
        queue.downloadFor(gba, "vbam")
        queue.downloadFor(gb, "vbam")
        runCurrent()
        finish("vbam")
        assertEquals(listOf("vbam"), started)
        coVerify(exactly = 1) { choice.use(gba, "vbam") }
        coVerify(exactly = 1) { choice.use(gb, "vbam") }
    }

    @Test
    fun `a later pick for a platform replaces the earlier one`() = queueTest { queue ->
        queue.downloadFor(gba, "vbam")
        queue.downloadFor(gba, "gpsp")
        runCurrent()
        finish("vbam")
        finish("gpsp")
        coVerify(exactly = 0) { choice.use(gba, "vbam") }
        coVerify(exactly = 1) { choice.use(gba, "gpsp") }
    }

    @Test
    fun `using another core meanwhile keeps a finished download from taking over`() = queueTest { queue ->
        queue.downloadFor(gba, "vbam")
        runCurrent()
        queue.dropPick("gba")
        finish("vbam")
        coVerify(exactly = 0) { choice.use(any(), any()) }
    }

    @Test
    fun `a failure is kept with its reason until the core is asked for again`() = queueTest { queue ->
        queue.downloadFor(gba, "vbam")
        runCurrent()
        finish("vbam", offline)
        assertEquals(CoreDownloadFailure.Offline, queue.state.value.failures["vbam"])
        assertEquals("vbam", queue.state.value.failedPicks["gba"])
        coVerify(exactly = 0) { choice.use(any(), any()) }

        queue.downloadFor(gba, "vbam")
        assertNull(queue.state.value.failures["vbam"])
        assertNull(queue.state.value.failedPicks["gba"])
    }

    @Test
    fun `updating everything counts along and remembers what failed`() = queueTest { queue ->
        queue.updateAll(listOf("mgba", "vbam"))
        runCurrent()
        assertEquals(CoreUpdateAll(total = 2), queue.state.value.updateAll)
        finish("mgba", offline)
        assertEquals(2, queue.state.value.updateAll?.position)
        finish("vbam")
        assertNull(queue.state.value.updateAll)
        assertEquals(setOf("mgba"), queue.state.value.failedUpdates)
    }

    @Test
    fun `updating everything skips a core that is already downloading`() = queueTest { queue ->
        queue.download("mgba")
        queue.updateAll(listOf("mgba", "vbam"))
        runCurrent()
        finish("mgba")
        assertEquals(CoreUpdateAll(total = 1), queue.state.value.updateAll)
        finish("vbam")
        assertNull(queue.state.value.updateAll)
    }
}

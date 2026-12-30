package com.nendo.argosy.data.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SelfUpdateInstallerTest {

    private val apk = File("argosy.apk")
    private val context: Context = mockk(relaxed = true)
    private val session: UpdateSession = mockk()
    private val screen: AppInstaller = mockk(relaxed = true)
    private val reopen: UpdateReopen = mockk(relaxed = true)
    private val installer = SelfUpdateInstaller(context, session, screen, reopen)
    private val confirmation: Intent = mockk(relaxed = true) {
        every { addFlags(any()) } returns this
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun status(code: Int, confirmation: Intent? = null) = InstallStatus(code, "message", confirmation)

    private fun install(answers: Flow<InstallStatus>) = runBlocking {
        every { session.install(any()) } returns answers
        withTimeout(TIMEOUT_MS) { installer.install(apk) }
    }

    private fun verifyScreenOpened(times: Int) = verify(exactly = times) { screen.installApk(any(), apk) }

    @Test
    fun `an install Android accepts opens nothing`() {
        install(flowOf(status(PackageInstaller.STATUS_SUCCESS)))

        verifyScreenOpened(0)
        verify(exactly = 0) { context.startActivity(any()) }
        verify(exactly = 1) { reopen.request() }
        verify(exactly = 0) { reopen.cancel() }
    }

    @Test
    fun `Android's question is shown without waiting for its answer`() {
        install(
            flow {
                emit(status(PackageInstaller.STATUS_PENDING_USER_ACTION, confirmation))
                awaitCancellation()
            }
        )

        verify(exactly = 1) { context.startActivity(confirmation) }
        verifyScreenOpened(0)
    }

    @Test
    fun `a refused install opens the installer screen`() {
        install(flowOf(status(PackageInstaller.STATUS_FAILURE_INVALID)))

        verifyScreenOpened(1)
    }

    @Test
    fun `an install refused after the player agreed opens the installer screen`() {
        val answers = Channel<InstallStatus>(Channel.UNLIMITED)
        answers.trySend(status(PackageInstaller.STATUS_PENDING_USER_ACTION, confirmation))
        install(answers.receiveAsFlow())
        verifyScreenOpened(0)

        answers.trySend(status(PackageInstaller.STATUS_FAILURE))

        verify(timeout = TIMEOUT_MS, exactly = 1) { screen.installApk(any(), apk) }
    }

    @Test
    fun `an install the player cancels does not ask again`() {
        install(flowOf(status(PackageInstaller.STATUS_FAILURE_ABORTED)))

        verifyScreenOpened(0)
        verify(exactly = 1) { reopen.cancel() }
    }

    @Test
    fun `an install service that fails opens the installer screen`() {
        install(flow { throw IOException("no space") })

        verifyScreenOpened(1)
    }

    @Test
    fun `an installer screen that cannot open reports the failure`() {
        every { screen.installApk(any(), any()) } throws ActivityNotFoundException()

        val result = runCatching { install(flowOf(status(PackageInstaller.STATUS_FAILURE))) }

        assertTrue(result.exceptionOrNull() is ActivityNotFoundException)
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}

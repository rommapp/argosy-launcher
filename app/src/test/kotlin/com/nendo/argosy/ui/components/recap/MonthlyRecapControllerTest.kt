package com.nendo.argosy.ui.components.recap

import com.nendo.argosy.domain.model.MonthlyDigest
import com.nendo.argosy.domain.model.SessionUnlock
import com.nendo.argosy.domain.usecase.recap.GetMonthlyRecapUseCase
import com.nendo.argosy.domain.usecase.recap.RecapGate
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class MonthlyRecapControllerTest {

    private val month = YearMonth.of(2026, 9)
    private val dispatcher = UnconfinedTestDispatcher()
    private val controllerScope = CoroutineScope(SupervisorJob() + dispatcher)

    private val gate: RecapGate = mockk {
        coEvery { monthlyDigestDue(any(), any()) } returns month
        coEvery { markDigestShown(any()) } returns Unit
    }
    private val useCase: GetMonthlyRecapUseCase = mockk()
    private val controller = MonthlyRecapController(gate, useCase, emptySet(), controllerScope, dispatcher)

    @After
    fun tearDown() {
        controllerScope.cancel()
    }

    private fun digest(sessionCount: Int) = MonthlyDigest(
        month = month,
        totalActiveMs = 60_000L * sessionCount,
        sessionCount = sessionCount,
        longestSessionMs = 60_000L * sessionCount,
        days = emptyList(),
        topGames = emptyList(),
        unlocks = emptyList(),
        awards = emptyList()
    )

    @Test
    fun `a ready load shows the card and marks the month shown`() {
        coEvery { useCase(month, any()) } returns digest(sessionCount = 3)

        controller.onHomeShown()

        assertEquals(MonthlyRecapCardState.Ready(month, digest(sessionCount = 3)), controller.state.value)
        coVerify(exactly = 1) { gate.markDigestShown(month) }
    }

    @Test
    fun `nothing shows while the recap waits, and the card appears once it is ready`() {
        val pending = CompletableDeferred<MonthlyDigest>()
        coEvery { useCase(month, any()) } coAnswers { pending.await() }

        controller.onHomeShown()

        assertNull(controller.state.value)
        coVerify(exactly = 0) { gate.markDigestShown(any()) }

        pending.complete(digest(sessionCount = 1))

        assertEquals(MonthlyRecapCardState.Ready(month, digest(sessionCount = 1)), controller.state.value)
        coVerify(exactly = 1) { gate.markDigestShown(month) }
    }

    @Test
    fun `a failed automatic load shows nothing and leaves the month eligible for the next home resume`() {
        coEvery { useCase(month, any()) } throws IllegalStateException("pull failed")

        controller.onHomeShown()

        assertNull(controller.state.value)
        coVerify(exactly = 0) { gate.markDigestShown(any()) }

        coEvery { useCase(month, any()) } returns digest(sessionCount = 2)
        controller.onHomeShown()

        assertEquals(MonthlyRecapCardState.Ready(month, digest(sessionCount = 2)), controller.state.value)
        coVerify(exactly = 1) { gate.markDigestShown(month) }
    }

    @Test
    fun `an empty automatic load shows nothing and leaves the month eligible`() {
        coEvery { useCase(month, any()) } returns digest(sessionCount = 0)

        controller.onHomeShown()

        assertNull(controller.state.value)
        coVerify(exactly = 0) { gate.markDigestShown(any()) }
    }

    @Test
    fun `leaving home while the automatic recap loads never shows it`() {
        val pending = CompletableDeferred<MonthlyDigest>()
        coEvery { useCase(month, any()) } coAnswers { pending.await() }

        controller.onHomeShown()
        controller.onHomeHidden()
        pending.complete(digest(sessionCount = 1))

        assertNull(controller.state.value)
        coVerify(exactly = 0) { gate.markDigestShown(any()) }
    }

    @Test
    fun `a reopened month shows only once loaded, and says so when it is empty`() {
        val pending = CompletableDeferred<MonthlyDigest>()
        coEvery { useCase(any(), any()) } coAnswers { pending.await() }

        controller.openLastMonth()

        assertNull(controller.state.value)

        pending.complete(digest(sessionCount = 0))

        assertTrue(controller.state.value is MonthlyRecapCardState.Empty)
    }

    @Test
    fun `reopening while the same month loads keeps the one load`() {
        val pending = CompletableDeferred<MonthlyDigest>()
        coEvery { useCase(any(), any()) } coAnswers { pending.await() }

        controller.openLastMonth()
        controller.openLastMonth()
        pending.complete(digest(sessionCount = 2))

        coVerify(exactly = 1) { useCase(any(), any()) }
        assertTrue(controller.state.value is MonthlyRecapCardState.Ready)
    }

    @Test
    fun `closing the card mid-load leaves the month eligible`() {
        coEvery { useCase(month, any()) } coAnswers { CompletableDeferred<MonthlyDigest>().await() }

        controller.onHomeShown()
        controller.close()

        coVerify(exactly = 0) { gate.markDigestShown(any()) }
    }

    @Test
    fun `reopening last month by hand never marks it shown`() {
        coEvery { useCase(any(), any()) } returns digest(sessionCount = 3)

        controller.openLastMonth()

        coVerify(exactly = 0) { gate.markDigestShown(any()) }
        coVerify(exactly = 0) { gate.monthlyDigestDue(any(), any()) }
    }

    private fun openWithUnlocks(count: Int) {
        val unlocks = List(count) { mockk<SessionUnlock>(relaxed = true) }
        coEvery { useCase(any(), any()) } returns digest(sessionCount = 1).copy(unlocks = unlocks)
        controller.openLastMonth()
    }

    @Test
    fun `right and left move the unlock spotlight and stop at either end`() {
        openWithUnlocks(3)

        controller.inputHandler.onRight()
        assertEquals(1, controller.cursor.value.currentIndex)

        controller.inputHandler.onRight()
        controller.inputHandler.onRight()
        assertEquals(2, controller.cursor.value.currentIndex)

        controller.inputHandler.onLeft()
        controller.inputHandler.onLeft()
        controller.inputHandler.onLeft()
        assertEquals(0, controller.cursor.value.currentIndex)
    }

    @Test
    fun `every scrub is counted so the row follows a press at either end`() {
        openWithUnlocks(2)

        controller.inputHandler.onLeft()
        controller.inputHandler.onRight()

        assertEquals(2, controller.cursor.value.scrubs)
    }

    @Test
    fun `the reveal reports the tile it is on and the spotlight follows`() {
        openWithUnlocks(4)

        controller.centered(2)

        assertEquals(2, controller.cursor.value.currentIndex)
        assertEquals(0, controller.cursor.value.scrubs)
    }

    @Test
    fun `a month with no unlocks has no spotlight to move`() {
        openWithUnlocks(0)

        controller.inputHandler.onRight()

        assertEquals(0, controller.cursor.value.currentIndex)
        assertEquals(0, controller.cursor.value.scrubs)
    }

    @Test
    fun `up and down scroll the card and leave the spotlight alone`() {
        openWithUnlocks(3)

        controller.inputHandler.onDown()

        assertEquals(1, controller.cursor.value.bodyScrolls)
        assertEquals(0, controller.cursor.value.currentIndex)
    }
}

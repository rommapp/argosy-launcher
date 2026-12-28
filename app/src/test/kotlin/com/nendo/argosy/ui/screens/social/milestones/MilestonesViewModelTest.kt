package com.nendo.argosy.ui.screens.social.milestones

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.nendo.argosy.core.notification.NoticeGlyph
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.data.social.milestones.Milestone
import com.nendo.argosy.data.social.milestones.MilestoneList
import com.nendo.argosy.data.social.milestones.MilestoneRepository
import com.nendo.argosy.data.social.milestones.MilestoneStep
import com.nendo.argosy.data.social.milestones.MilestoneStepKey
import com.nendo.argosy.data.social.milestones.OwnMilestones
import com.nendo.argosy.ui.input.ConfirmSource
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.screens.social.NavDirection
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MilestonesViewModelTest {

    private fun milestone(key: String, isEarned: Boolean = true, isNew: Boolean = false) =
        Milestone(key, key, "", "", 1, listOf(MilestoneStep(1, 1, isEarned, isNew = isNew)))

    private val list = MilestoneList(
        milestones = listOf(
            milestone("a"), milestone("b"), milestone("c", isNew = true), milestone("d", isNew = true), milestone("x", isEarned = false)
        ),
        pinned = listOf("a", "b"),
        recent = listOf("c", "d", "b", "a"),
        maxPins = 2
    )
    private val own = MutableStateFlow<OwnMilestones?>(OwnMilestones(list, 5L, isLive = true))
    private val friends = MutableStateFlow<Map<String, MilestoneList>>(emptyMap())
    private val repository = mockk<MilestoneRepository>(relaxed = true)
    private val notifications = mockk<NotificationManager>(relaxed = true)
    private var isDetailPage = false

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { repository.own } returns own
        every { repository.friends } returns friends
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(userId: String? = null, signedIn: String? = "me"): MilestonesViewModel {
        val social = mockk<SocialRepository>()
        every { social.friends } returns MutableStateFlow(emptyList())
        every { social.userProfile } returns MutableStateFlow(null)
        val preferences = mockk<SyncPreferencesRepository>()
        every { preferences.preferences } returns flowOf(SyncPreferences(socialUserId = signedIn))
        val handle = SavedStateHandle(if (userId == null) emptyMap() else mapOf("userId" to userId))
        return MilestonesViewModel(repository, social, preferences, notifications, handle).also { it.setColumns(2) }
    }

    private fun input(viewModel: MilestonesViewModel, onBack: () -> Unit = {}) =
        MilestonesInputHandler(viewModel, { isDetailPage }, onScroll = {}, onBack = onBack)

    @Test
    fun `a new one is marked when focus moves off it, not before`() {
        val viewModel = viewModel()
        viewModel.move(NavDirection.DOWN)
        assertEquals("c", viewModel.uiState.value.focused?.key)
        verify(exactly = 0) { repository.reportSeen(listOf(MilestoneStepKey("c", 1))) }

        viewModel.move(NavDirection.RIGHT)

        verify(exactly = 1) { repository.reportSeen(listOf(MilestoneStepKey("c", 1))) }
        verify(exactly = 0) { repository.reportSeen(match { MilestoneStepKey("d", 1) in it }) }
    }

    @Test
    fun `leaving marks only what was on the screen`() {
        val viewModel = viewModel()
        viewModel.onShown(listOf("a", "b", "c"))

        ViewModelStore().apply { put("milestones", viewModel) }.clear()

        verify { repository.reportSeen(listOf(MilestoneStepKey("c", 1))) }
        verify(exactly = 0) { repository.reportSeen(match { MilestoneStepKey("d", 1) in it }) }
    }

    @Test
    fun `a friend's page marks nothing and pins nothing`() {
        friends.value = mapOf("friend" to list)
        val viewModel = viewModel(userId = "friend")
        viewModel.onShown(listOf("c", "d"))
        viewModel.move(NavDirection.DOWN)
        input(viewModel).onSecondaryAction()
        ViewModelStore().apply { put("milestones", viewModel) }.clear()

        assertFalse(viewModel.uiState.value.isOwn)
        verify(exactly = 0) { repository.reportSeen(any()) }
        verify(exactly = 0) { repository.changePins(any()) }
    }

    @Test
    fun `the player's own id opens the player's own page`() {
        assertTrue(viewModel(userId = "me").uiState.value.isOwn)
    }

    @Test
    fun `Y unpins, and says so when there is no room to pin`() {
        val viewModel = viewModel()
        input(viewModel).onSecondaryAction()
        verify { repository.changePins(listOf("b")) }

        viewModel.tap("c", opensDetail = false)
        input(viewModel).onSecondaryAction()

        verify(exactly = 1) { repository.changePins(any()) }
        verify { notifications.post(match { it.glyph == NoticeGlyph.PIN }) }
    }

    @Test
    fun `the grid stays under the finger after a tap and follows the cursor again after a button`() {
        val viewModel = viewModel()

        viewModel.tap("c", opensDetail = false)
        viewModel.togglePin()
        assertTrue(viewModel.uiState.value.isTouchMode)

        input(viewModel).onRight()
        assertFalse(viewModel.uiState.value.isTouchMode)
    }

    @Test
    fun `X lifts a pin, A keeps the new place and B puts it back`() {
        val viewModel = viewModel()
        val input = input(viewModel)

        input.onContextMenu()
        input.onRight()
        input.onDown()
        assertEquals(listOf("b", "a"), viewModel.uiState.value.pins)
        input.onBack()
        assertEquals(listOf("a", "b"), viewModel.uiState.value.pins)
        verify(exactly = 0) { repository.changePins(any()) }

        input.onContextMenu()
        input.onRight()
        input.onConfirm()
        verify { repository.changePins(listOf("b", "a")) }
        assertFalse(viewModel.uiState.value.isLifted)
    }

    @Test
    fun `a tap moves the lifted pin onto another pin and nothing else`() {
        val viewModel = viewModel()
        viewModel.lift()

        viewModel.tap("c", opensDetail = true)
        assertEquals(listOf("a", "b"), viewModel.uiState.value.pins)
        viewModel.tap("b", opensDetail = true)

        assertEquals(listOf("b", "a"), viewModel.uiState.value.pins)
        assertEquals("a", viewModel.uiState.value.focused?.key)
        assertFalse(viewModel.uiState.value.isDetailOpen)
    }

    @Test
    fun `on a small screen A opens one milestone and B comes back to the grid first`() {
        isDetailPage = true
        var left = 0
        val viewModel = viewModel()
        val input = input(viewModel) { left++ }

        input.onConfirm()
        assertTrue(viewModel.uiState.value.isDetailOpen)
        input.onBack()
        assertFalse(viewModel.uiState.value.isDetailOpen)
        assertEquals(0, left)
        input.onBack()
        assertEquals(1, left)
    }

    @Test
    fun `a remote pins with OK and lifts by holding it, and a pad's A does neither`() {
        val viewModel = viewModel()
        val input = input(viewModel)
        assertFalse(input.onConfirm().handled)
        assertFalse(input.onLongConfirm().handled)

        InputDispatcher.currentConfirmSource = ConfirmSource.REMOTE
        try {
            input.onLongConfirm()
            assertTrue(viewModel.uiState.value.isLifted)
            input.onConfirm()
            assertFalse(viewModel.uiState.value.isLifted)
            input.onConfirm()
        } finally {
            InputDispatcher.currentConfirmSource = ConfirmSource.GAMEPAD
        }

        verify { repository.changePins(listOf("b")) }
    }

    @Test
    fun `signed out, out of reach and still loading are told apart`() {
        own.value = null

        assertEquals(MilestoneGap.SIGNED_OUT, viewModel(signedIn = null).uiState.value.gap)
        assertEquals(MilestoneGap.UNREACHABLE, viewModel().uiState.value.gap)
        assertNull(viewModel().uiState.value.focused)
    }
}

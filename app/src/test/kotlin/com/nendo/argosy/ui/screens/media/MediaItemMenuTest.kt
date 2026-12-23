package com.nendo.argosy.ui.screens.media

import com.nendo.argosy.data.repository.MediaRepository
import com.nendo.argosy.ui.screens.media.delegates.MediaItemMenu
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaItemMenuTest {

    private val repository = mockk<MediaRepository>(relaxed = true)
    private var changes = 0
    private val menu = MediaItemMenu(
        context = mockk(relaxed = true),
        mediaRepository = repository,
        downloadDelegate = mockk(relaxed = true),
        availabilityVerifier = mockk(relaxed = true),
        notificationManager = mockk(relaxed = true)
    ).apply {
        bind(CoroutineScope(Dispatchers.Unconfined), onChanged = { changes++ }, onRefreshLibrary = {})
    }

    private fun item(id: String, resumeTicks: Long = 0, isSeries: Boolean = false, isFavorite: Boolean = false) =
        MediaItemUi(
            itemId = id,
            title = id,
            posterUrl = "",
            backdropUrl = "",
            thumbUrl = "",
            resumeTicks = resumeTicks,
            isSeries = isSeries,
            isFavorite = isFavorite
        )

    private val actions get() = menu.state.value.menu?.actions.orEmpty()

    private fun choose(action: MediaMenuAction, onStartOver: (String) -> Unit = {}) {
        menu.focus(actions.indexOf(action))
        menu.confirm(onOpenDetails = {}, onStartOver = onStartOver)
    }

    @Test
    fun `Start Over is offered only for something stopped part way`() {
        menu.open(item("film", resumeTicks = 100))
        assertTrue(MediaMenuAction.StartOver in actions)

        menu.open(item("film"))
        assertFalse(MediaMenuAction.StartOver in actions)

        menu.open(item("show", isSeries = true))
        assertFalse(MediaMenuAction.StartOver in actions)
    }

    @Test
    fun `a show's Start Over plays the episode it was left on`() {
        var started: String? = null
        menu.open(item("show", isSeries = true), startOverItemId = "episode")

        choose(MediaMenuAction.StartOver) { started = it }

        assertEquals("episode", started)
        assertFalse(menu.state.value.isOpen)
    }

    @Test
    fun `removing a favorite is stored before the screen is told`() {
        coEvery { repository.setFavorite("film", false) } answers { assertEquals(0, changes) }
        menu.open(item("film", isFavorite = true))

        choose(MediaMenuAction.ToggleFavorite)

        coVerify(exactly = 1) { repository.setFavorite("film", false) }
        assertEquals(1, changes)
    }
}

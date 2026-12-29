package com.nendo.argosy.domain.usecase.home

import com.nendo.argosy.data.local.entity.MediaLibraryEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.model.PlatformSystem
import com.nendo.argosy.data.platform.LocalPlatformIds
import com.nendo.argosy.data.preferences.DisplayPreferences
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.repository.MediaRepository
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.domain.model.HomeColumnTheme
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.domain.model.HomeSections
import com.nendo.argosy.domain.model.PinnedCollection
import com.nendo.argosy.domain.usecase.collection.GetPinnedCollectionsUseCase
import com.nendo.argosy.domain.usecase.platform.ReorderPlatformsUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeSectionsUseCaseTest {

    private fun platform(id: Long, slug: String) = PlatformSystem(
        PlatformEntity(id = id, slug = slug, name = slug, shortName = slug, romExtensions = "", isVisible = true),
        memberIds = listOf(id)
    )

    private var platforms = listOf(platform(4, "snes"), platform(LocalPlatformIds.ANDROID, "android"), platform(5, "gba"))
    private var layout = HomeLayoutSettings()
    private var signedIn = true

    private val platformRepository = mockk<PlatformRepository> {
        every { observePlatformSystemsWithGames() } answers { flowOf(platforms) }
        coEvery { applyPlatformOrder(any()) } answers {
            platforms = firstArg<List<Long>>().map { id -> platforms.first { it.platform.id == id } }
            true
        }
    }
    private val displayPreferences = mockk<DisplayPreferencesRepository> {
        every { preferences } answers { flowOf(DisplayPreferences(homeLayout = layout)) }
        coEvery { updateHomeSections(any()) } answers {
            layout = layout.copy(sections = firstArg<(HomeSections) -> HomeSections>()(layout.sections))
        }
    }
    private val useCase = HomeSectionsUseCase(
        platformRepository = platformRepository,
        getPinnedCollections = mockk<GetPinnedCollectionsUseCase> {
            every { this@mockk.invoke() } returns flowOf(
                listOf(PinnedCollection.Regular(id = 1, collectionId = 9, displayName = "Couch", displayOrder = 0, gameCount = 1))
            )
        },
        mediaRepository = mockk<MediaRepository> {
            every { isSignedIn } answers { flowOf(signedIn) }
            every { observeLibraries() } returns
                flowOf(listOf(MediaLibraryEntity(ownerUserId = "me", libraryId = "tv", name = "Shows")))
        },
        displayPreferences = displayPreferences
    )

    private suspend fun offered(kind: HomeLayoutKind) = useCase.offered(kind).first().map { it.key.value }

    @Test
    fun `each layout offers its sections in its own order`() = runTest {
        assertEquals(
            listOf(
                "overview", "theme:CONTINUE", "theme:RECOMMENDATIONS", "theme:FAVORITES", "platform:android", "platform:snes",
                "platform:gba", "collection:9", "library:tv", "media:CONTINUE_WATCHING", "media:NEXT_UP"
            ),
            offered(HomeLayoutKind.CAROUSEL)
        )
        assertEquals(
            HomeColumnTheme.entries.take(8).map { "theme:${it.name}" } + listOf(
                "collection:9", "theme:MOST_PLAYED_GENRE", "platform:snes", "platform:android", "platform:gba",
                "media:CONTINUE_WATCHING", "media:NEXT_UP"
            ),
            offered(HomeLayoutKind.COLUMNS)
        )
    }

    @Test
    fun `media sections need a media account`() = runTest {
        signedIn = false

        assertEquals(emptyList<String>(), offered(HomeLayoutKind.CAROUSEL).filter { it.startsWith("media") || it.startsWith("library") })
    }

    @Test
    fun `ordering the Library's platforms leaves Home as it was`() = runTest {
        val reorder = ReorderPlatformsUseCase(platformRepository, mockk(relaxed = true), useCase)
        val before = layout.sections.shown(useCase.offered(HomeLayoutKind.CAROUSEL).first().map { it.key })

        reorder(listOf(5, 4, LocalPlatformIds.ANDROID))

        assertEquals(before, layout.sections.shown(useCase.offered(HomeLayoutKind.CAROUSEL).first().map { it.key }))
        assertEquals(listOf("gba", "snes", "android"), platforms.map { it.platform.slug })
    }

    @Test
    fun `an order the player chose is not written over`() = runTest {
        val chosen = HomeSections(order = listOf(HomeSectionKey.platform("gba", null)))
        layout = HomeLayoutSettings(sections = chosen)

        useCase.settle()

        assertEquals(chosen, layout.sections)
    }
}

package com.nendo.argosy.data.social

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.nendo.argosy.data.local.dao.AppCategoryDao
import com.nendo.argosy.data.local.dao.GameArtDao
import com.nendo.argosy.data.local.entity.AppCategoryEntity
import com.nendo.argosy.data.local.entity.GameArtEntity
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.ArtSlot
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.playstore.PlayStoreAppDetails
import com.nendo.argosy.data.remote.playstore.PlayStoreService
import com.nendo.argosy.data.repository.AppsRepository
import com.nendo.argosy.data.scanner.AndroidAppMetadataFetcher
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class AndroidEntryFactsTest {

    private val installed = mutableMapOf<String, ApplicationInfo>()
    private val stored = mutableMapOf<String, AppCategoryEntity>()
    private val covers = mutableMapOf<Long, GameArtEntity>()

    private val packages: PackageManager = mockk {
        every { getApplicationInfo(any<String>(), any<Int>()) } answers {
            installed[firstArg()] ?: throw PackageManager.NameNotFoundException()
        }
    }
    private val categoryDao: AppCategoryDao = mockk {
        coEvery { getByPackageName(any()) } answers { stored[firstArg()] }
    }
    private val artDao: GameArtDao = mockk {
        coEvery { get(any(), ArtSlot.COVER.name) } answers { covers[firstArg()] }
    }
    private val reader = AndroidEntryFactsReader(
        AppsRepository(mockk<Context> { every { packageManager } returns packages }), categoryDao, artDao
    )

    private fun install(name: String, declares: Int = ApplicationInfo.CATEGORY_UNDEFINED, oldGameFlag: Boolean = false) {
        installed[name] = ApplicationInfo().apply {
            packageName = name
            category = declares
            @Suppress("DEPRECATION")
            if (oldGameFlag) flags = ApplicationInfo.FLAG_IS_GAME
        }
    }

    private fun storeSays(name: String, category: String) {
        stored[name] = AppCategoryEntity(packageName = name, category = category, isGame = true, fetchedAt = 0L)
    }

    private fun cover(source: String? = null, cached: String? = null, from: String? = source, override: String? = null) {
        covers[GAME_ID] = GameArtEntity(
            GAME_ID, ArtSlot.COVER.name, sourceUrl = source, cachedPath = cached, cachedFromUrl = from, overridePath = override
        )
    }

    private fun entry(packageName: String?, source: GameSource = GameSource.ANDROID_APP, platform: String = "android") = GameEntity(
        id = GAME_ID, platformId = 1L, platformSlug = platform, title = "Game", sortTitle = "game",
        localPath = null, rommId = null, igdbId = null, source = source, packageName = packageName
    )

    @Test
    fun `Chrome declares nothing, so only the store can name it`() = runTest {
        install("com.android.chrome")
        cover(source = STORE_ICON, cached = "/art/cover_1.jpg")

        assertEquals(mapOf("has_image" to false), reader.of(entry("com.android.chrome")).toWire())

        storeSays("com.android.chrome", "COMMUNICATION")
        assertEquals(
            mapOf("android_category" to "communication", "has_image" to false),
            reader.of(entry("com.android.chrome")).toWire()
        )
    }

    @Test
    fun `a video app goes by the store's name, and by Android's without one`() = runTest {
        install("com.netflix.mediaclient", ApplicationInfo.CATEGORY_VIDEO)
        assertEquals("video", reader.of(entry("com.netflix.mediaclient")).category)

        storeSays("com.netflix.mediaclient", "ENTERTAINMENT")
        assertEquals("entertainment", reader.of(entry("com.netflix.mediaclient")).category)
    }

    @Test
    fun `every store game category is game`() = runTest {
        for (category in listOf("GAME_ACTION", "GAME_ROLE_PLAYING", "game_puzzle", "GAME")) {
            storeSays("com.example.game", category)
            assertEquals("game", reader.of(entry("com.example.game")).category)
        }
    }

    @Test
    fun `GameNative declares game, and that wins over the store`() = runTest {
        install("app.gamenative", ApplicationInfo.CATEGORY_GAME)
        assertEquals("game", reader.of(entry("app.gamenative")).category)

        storeSays("app.gamenative", "TOOLS")
        assertEquals("game", reader.of(entry("app.gamenative")).category)
    }

    @Test
    fun `the old game flag counts as game`() = runTest {
        install("com.old.game", oldGameFlag = true)

        assertEquals("game", reader.of(entry("com.old.game")).category)
    }

    @Test
    fun `an uninstalled app keeps what the store said and is otherwise unknown`() = runTest {
        assertEquals(null, reader.of(entry("com.gone")).category)

        storeSays("com.gone", "GAME_ARCADE")
        assertEquals("game", reader.of(entry("com.gone")).category)
    }

    @Test
    fun `only a real cover is an image`() = runTest {
        suspend fun hasImage() = reader.of(entry("com.example.game")).hasImage

        assertEquals(false, hasImage())
        cover(cached = "/covers/android/icons/appicon_12.png", from = null)
        assertEquals(false, hasImage())
        cover(source = STORE_ICON)
        assertEquals(false, hasImage())
        cover(source = ROMM_COVER, cached = "/covers/android/icons/appicon_12.png", from = null)
        assertEquals(false, hasImage())

        cover(source = ROMM_COVER)
        assertEquals(true, hasImage())
        cover(source = ROMM_COVER, cached = "/covers/cover_1.jpg")
        assertEquals(true, hasImage())
        cover(source = STORE_ICON, cached = "/covers/cover_1.jpg", override = "/covers/chosen.png")
        assertEquals(true, hasImage())
    }

    @Test
    fun `a RomM Android game without a package sends its image and no category`() = runTest {
        cover(source = ROMM_COVER)
        val game = entry(packageName = null, source = GameSource.ROMM_REMOTE)

        assertEquals(mapOf("has_image" to true), reader.of(game).toWire())
        assertEquals(emptyMap<String, Any>(), GameIds.of(game).toWire())
    }

    @Test
    fun `a game from another platform sends neither`() = runTest {
        install("com.retroarch", ApplicationInfo.CATEGORY_GAME)
        cover(source = ROMM_COVER)

        val game = entry("com.retroarch", source = GameSource.ROMM_SYNCED, platform = "snes")
        assertEquals(emptyMap<String, Any>(), reader.of(game).toWire())
    }

    @Test
    fun `the store's category is kept when its page is read, and an unread page changes nothing`() = runTest {
        val store: PlayStoreService = mockk()
        val dao: AppCategoryDao = mockk(relaxed = true)
        val fetcher = AndroidAppMetadataFetcher(
            store, dao, mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true)
        )
        coEvery { store.getAppDetails("com.example.game") } returns Result.success(
            PlayStoreAppDetails(
                title = "Game", category = "GAME_ACTION", description = null, developer = null, genre = null,
                rating = null, iconUrl = null, coverUrls = emptyList(), screenshotUrls = emptyList()
            )
        )
        coEvery { store.getAppDetails("com.offline") } returns Result.failure(IllegalStateException("offline"))

        fetcher.fetch(GAME_ID, "com.example.game")
        fetcher.fetch(GAME_ID, "com.offline")

        coVerify(exactly = 1) { dao.rememberCategory(any(), any(), any()) }
        coVerify(exactly = 1) { dao.rememberCategory("com.example.game", "GAME_ACTION", any()) }
    }

    private companion object {
        const val GAME_ID = 9L
        const val STORE_ICON = "https://play-lh.googleusercontent.com/abc=s512"
        const val ROMM_COVER = "https://romm.example/assets/cover/big.png"
    }
}

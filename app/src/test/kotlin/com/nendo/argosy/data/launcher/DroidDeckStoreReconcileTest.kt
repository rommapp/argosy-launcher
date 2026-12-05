package com.nendo.argosy.data.launcher

import android.content.Context
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.platform.LocalPlatformIds
import com.nendo.argosy.data.preferences.StoragePreferences
import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DroidDeckStoreReconcileTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val rows = linkedMapOf<Long, GameEntity>()
    private var nextId = 100L
    private val insertedPlatforms = mutableListOf<PlatformEntity>()

    private val gameDao = mockk<GameDao>(relaxed = true).also { dao ->
        coEvery { dao.getBySource(any()) } answers { rows.values.filter { it.source == firstArg<GameSource>() } }
        coEvery { dao.getBySourcesForOwner(any(), any(), any()) } returns emptyList()
        coEvery { dao.insert(any()) } answers {
            val id = nextId++
            rows[id] = firstArg<GameEntity>().copy(id = id)
            id
        }
        coEvery { dao.update(any<GameEntity>()) } answers {
            val row = firstArg<GameEntity>()
            rows[row.id] = row
            Unit
        }
        coEvery { dao.delete(any<Long>()) } answers {
            rows.remove(firstArg<Long>())
            Unit
        }
    }

    private val platformDao = mockk<PlatformDao>(relaxed = true).also { dao ->
        coEvery { dao.getById(any()) } answers { insertedPlatforms.find { it.id == firstArg<Long>() } }
        val inserted = slot<PlatformEntity>()
        coEvery { dao.insert(capture(inserted)) } answers {
            insertedPlatforms += inserted.captured
            Unit
        }
    }

    private val metadata = mockk<StoreMetadataSource>().also { source ->
        coEvery { source.fetch(any(), any(), any()) } answers { StoreGameMetadata(title = thirdArg()) }
    }

    private fun storeRow(
        id: Long,
        source: GameSource,
        store: StorePlatform,
        storeId: Long,
        title: String = "Game $id"
    ) {
        rows[id] = GameEntity(
            id = id,
            platformId = store.platformId,
            platformSlug = store.slug,
            title = title,
            sortTitle = title.lowercase(),
            localPath = null,
            rommId = null,
            igdbId = null,
            steamAppId = storeId,
            steamLauncher = StoreLauncher.forSource(source)!!.launcherTag,
            source = source
        )
    }

    private fun folder(vararg markers: Pair<String, String>): String {
        val dir = tempFolder.newFolder()
        markers.forEach { (name, content) -> File(dir, name).writeText(content) }
        return dir.absolutePath
    }

    private suspend fun scan(dirs: Map<GameNativeSyncFolder, String>): GameNativeStoreSync.ScanSummary {
        val storagePrefs = mockk<StoragePreferencesRepository>(relaxed = true)
        every { storagePrefs.preferences } returns flowOf(StoragePreferences(gameNativeSyncDirs = dirs))
        val userPrefs = mockk<UserPreferencesRepository>(relaxed = true)
        every { userPrefs.userPreferences } returns flowOf(UserPreferences())
        val syncPrefs = mockk<SyncPreferencesRepository>(relaxed = true)
        coEvery { syncPrefs.getRommUserId() } returns 1L
        return GameNativeStoreSync(
            context = mockk<Context>(relaxed = true),
            appsRepository = mockk(relaxed = true),
            gameDao = gameDao,
            platformDao = platformDao,
            imageCacheManager = mockk(relaxed = true),
            storagePrefs = storagePrefs,
            preferencesRepository = userPrefs,
            syncPreferencesRepository = syncPrefs,
            steamLibraryRepair = mockk(relaxed = true),
            gameArtDao = mockk(relaxed = true),
            gameScreenshotDao = mockk(relaxed = true),
            storeMetadataSource = metadata,
            steamRecords = dagger.Lazy { mockk(relaxed = true) }
        ).scan()
    }

    private fun rowsOn(store: StorePlatform) = rows.values.filter { it.platformId == store.platformId }

    private fun rowsOf(source: GameSource, store: StorePlatform) = rowsOn(store).filter { it.source == source }

    @Test
    fun `a droiddeck gog marker adds a droiddeck-owned row on the gog platform with its exact id`() = runTest {
        storeRow(1, GameSource.GAMENATIVE, StorePlatform.GOG, 42)

        val summary = scan(mapOf(GameNativeSyncFolder.DROIDDECK to folder("The Witcher 3.gog" to "18446744073709551615")))

        val added = rowsOf(GameSource.DROIDDECK, StorePlatform.GOG).single()
        assertEquals("18446744073709551615", added.steamAppId!!.toULong().toString())
        assertEquals("gog", added.platformSlug)
        assertEquals(DroidDeckLauncher.packageName, added.steamLauncher)
        assertEquals("The Witcher 3", added.title)
        assertEquals(StoreScanResult.Library(markers = 1, added = 1, removed = 0), summary.droidDeckStores[StorePlatform.GOG])
        assertEquals(42L, rows.getValue(1).steamAppId)
        coVerify { metadata.fetch(StorePlatform.GOG, null, "The Witcher 3") }
    }

    @Test
    fun `gamenative and droiddeck markers with the same title make one row`() = runTest {
        scan(
            mapOf(
                GameNativeSyncFolder.GOG to folder("The Witcher 3: Wild Hunt.gog" to "1207664663"),
                GameNativeSyncFolder.DROIDDECK to folder("THE WITCHER™ 3 - Wild Hunt.gog" to "18446744073709551615")
            )
        )

        val row = rowsOn(StorePlatform.GOG).single()
        assertEquals(GameSource.GAMENATIVE, row.source)
        assertEquals(1207664663L, row.steamAppId)
    }

    @Test
    fun `a droiddeck marker joins an existing gamenative row with the same title`() = runTest {
        storeRow(1, GameSource.GAMENATIVE, StorePlatform.GOG, 1207664663, title = "The Witcher 3: Wild Hunt")

        val summary = scan(
            mapOf(
                GameNativeSyncFolder.GOG to folder("The Witcher 3: Wild Hunt.gog" to "1207664663"),
                GameNativeSyncFolder.DROIDDECK to folder("The Witcher 3 Wild Hunt.gog" to "18446744073709551615")
            )
        )

        assertEquals(listOf(1L), rowsOn(StorePlatform.GOG).map { it.id })
        assertEquals(StoreScanResult.Library(markers = 1, added = 0, removed = 0), summary.droidDeckStores[StorePlatform.GOG])
    }

    @Test
    fun `markers with different titles stay two rows`() = runTest {
        storeRow(1, GameSource.GAMENATIVE, StorePlatform.GOG, 42, title = "Cyberpunk 2077")

        scan(
            mapOf(
                GameNativeSyncFolder.GOG to folder("Cyberpunk 2077.gog" to "42"),
                GameNativeSyncFolder.DROIDDECK to folder("Cyberpunk 2078.gog" to "42")
            )
        )

        assertEquals(listOf(42L), rowsOf(GameSource.GAMENATIVE, StorePlatform.GOG).map { it.steamAppId })
        assertEquals(listOf("Cyberpunk 2078"), rowsOf(GameSource.DROIDDECK, StorePlatform.GOG).map { it.title })
    }

    @Test
    fun `when the owner drops a merged game the row stays and passes to the launcher still reporting it`() = runTest {
        storeRow(1, GameSource.GAMENATIVE, StorePlatform.GOG, 42, title = "Witcher")

        scan(
            mapOf(
                GameNativeSyncFolder.GOG to folder("Other.gog" to "7"),
                GameNativeSyncFolder.DROIDDECK to folder("Witcher.gog" to "18446744073709551611")
            )
        )

        val row = rows.getValue(1)
        assertEquals(GameSource.DROIDDECK, row.source)
        assertEquals(-5L, row.steamAppId)
        assertEquals(DroidDeckLauncher.packageName, row.steamLauncher)
        assertEquals(listOf(1L), rowsOf(GameSource.DROIDDECK, StorePlatform.GOG).map { it.id })
    }

    @Test
    fun `a droiddeck-owned merged row passes to gamenative when droiddeck drops it`() = runTest {
        storeRow(1, GameSource.DROIDDECK, StorePlatform.EPIC, -5, title = "Fortnite")

        scan(
            mapOf(
                GameNativeSyncFolder.EPIC to folder("Fortnite.epic" to "99"),
                GameNativeSyncFolder.DROIDDECK to folder("Portal.steam" to "400")
            )
        )

        val row = rows.getValue(1)
        assertEquals(GameSource.GAMENATIVE, row.source)
        assertEquals(99L, row.steamAppId)
        assertEquals(1, rowsOn(StorePlatform.EPIC).size)
    }

    @Test
    fun `the row is deleted once no launcher reports it`() = runTest {
        storeRow(1, GameSource.GAMENATIVE, StorePlatform.GOG, 42, title = "Witcher")

        scan(
            mapOf(
                GameNativeSyncFolder.GOG to folder("Other.gog" to "7"),
                GameNativeSyncFolder.DROIDDECK to folder("Portal.steam" to "400")
            )
        )

        assertNull(rows[1])
    }

    @Test
    fun `a row its owner dropped stays while the other launcher's folder cannot be read`() = runTest {
        storeRow(1, GameSource.GAMENATIVE, StorePlatform.GOG, 42, title = "Witcher")

        scan(
            mapOf(
                GameNativeSyncFolder.GOG to folder("Other.gog" to "7"),
                GameNativeSyncFolder.DROIDDECK to File(tempFolder.root, "unmounted").absolutePath
            )
        )

        assertEquals(GameSource.GAMENATIVE, rows.getValue(1).source)
        assertEquals(42L, rows.getValue(1).steamAppId)
    }

    @Test
    fun `a droiddeck gog game that leaves the folder is removed and the gamenative gog row with the same id stays`() = runTest {
        storeRow(1, GameSource.GAMENATIVE, StorePlatform.GOG, 42)
        storeRow(2, GameSource.DROIDDECK, StorePlatform.GOG, 42)

        val summary = scan(mapOf(GameNativeSyncFolder.DROIDDECK to folder("Portal.steam" to "400")))

        assertNull(rows[2])
        assertEquals(GameSource.GAMENATIVE, rows.getValue(1).source)
        assertEquals(StoreScanResult.Library(markers = 0, added = 0, removed = 1), summary.droidDeckStores[StorePlatform.GOG])
    }

    @Test
    fun `a gamenative gog scan never removes or duplicates a droiddeck gog row`() = runTest {
        storeRow(1, GameSource.GAMENATIVE, StorePlatform.GOG, 42)
        storeRow(2, GameSource.DROIDDECK, StorePlatform.GOG, 42)

        scan(mapOf(GameNativeSyncFolder.GOG to folder("Other.gog" to "7")))

        assertNull(rows[1])
        assertEquals(GameSource.DROIDDECK, rows.getValue(2).source)
        assertEquals(listOf(7L), rowsOf(GameSource.GAMENATIVE, StorePlatform.GOG).map { it.steamAppId })
        coVerify { metadata.fetch(StorePlatform.GOG, 7L, "Other") }
    }

    @Test
    fun `an empty droiddeck folder keeps droiddeck store rows`() = runTest {
        storeRow(2, GameSource.DROIDDECK, StorePlatform.EPIC, 5)

        scan(mapOf(GameNativeSyncFolder.DROIDDECK to folder()))

        assertTrue(rows.containsKey(2))
    }

    @Test
    fun `an xbox marker becomes a row on the xbox pc platform`() = runTest {
        scan(mapOf(GameNativeSyncFolder.DROIDDECK to folder("Halo Infinite.xbox" to "9223372036854775808")))

        val row = rowsOf(GameSource.DROIDDECK, StorePlatform.XBOX).single()
        assertEquals(LocalPlatformIds.XBOX_PC, row.platformId)
        assertEquals("xbox-pc", row.platformSlug)
        assertEquals("9223372036854775808", row.steamAppId!!.toULong().toString())
        val platform = insertedPlatforms.single { it.id == LocalPlatformIds.XBOX_PC }
        assertEquals("xbox-pc", platform.slug)
        assertEquals("Xbox (PC)", platform.name)
    }

    @Test
    fun `every droiddeck store extension is imported onto its own platform`() = runTest {
        val markers = StorePlatform.entries.mapIndexed { i, store -> "Game $i${store.markerExtension}" to "${i + 1}" }

        scan(mapOf(GameNativeSyncFolder.DROIDDECK to folder(*markers.toTypedArray())))

        for (store in StorePlatform.entries) {
            assertEquals(store.name, 1, rowsOf(GameSource.DROIDDECK, store).size)
        }
        assertFalse(rows.values.any { it.source == GameSource.GAMENATIVE })
    }
}

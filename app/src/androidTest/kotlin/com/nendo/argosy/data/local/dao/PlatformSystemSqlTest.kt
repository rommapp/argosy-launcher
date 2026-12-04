package com.nendo.argosy.data.local.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.entity.EmulatorConfigEntity
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.local.entity.PlatformLibretroSettingsEntity
import com.nendo.argosy.data.model.GameSource
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlatformSystemSqlTest {

    private lateinit var db: ALauncherDatabase

    private val server = 7L
    private val local = -1001L
    private val arcadeA = 20L
    private val arcadeB = 21L
    private val localArcade = -1002L

    private fun platform(id: Long, slug: String) =
        PlatformEntity(id = id, slug = slug, name = slug, shortName = slug, romExtensions = "zip")

    private fun game(id: Long, platformId: Long, slug: String) = GameEntity(
        id = id,
        platformId = platformId,
        platformSlug = slug,
        title = "Game $id",
        sortTitle = "game $id",
        localPath = "/roms/$id.zip",
        rommId = if (platformId > 0) 100L + id else null,
        igdbId = null,
        source = if (platformId > 0) GameSource.ROMM_SYNCED else GameSource.LOCAL_ONLY
    )

    private fun platformDefault(platformId: Long, packageName: String) = EmulatorConfigEntity(
        platformId = platformId,
        gameId = null,
        packageName = packageName,
        displayName = packageName,
        coreName = null,
        isDefault = true
    )

    @Before
    fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ALauncherDatabase::class.java
        ).allowMainThreadQueries().build()
        db.platformDao().insertAll(
            listOf(
                platform(server, "snes"),
                platform(local, "snes"),
                platform(arcadeA, "arcade"),
                platform(arcadeB, "arcade"),
                platform(localArcade, "arcade")
            )
        )
        db.gameDao().insert(game(1, server, "snes"))
        db.gameDao().insert(game(2, local, "snes"))
        db.gameDao().insert(game(3, arcadeA, "arcade"))
        db.gameDao().insert(game(4, localArcade, "arcade"))
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun a_local_row_and_its_single_romm_row_share_a_system() = runBlocking {
        val systems = db.platformDao().getSystemIds().associate { it.platformId to it.systemId }

        assertEquals(systems[server], systems[local])
        assertEquals(3, setOf(systems[arcadeA], systems[arcadeB], systems[localArcade]).size)
    }

    @Test
    fun settings_land_on_the_local_row_until_a_row_holds_an_emulator_default() = runBlocking {
        val configs = db.emulatorConfigDao()
        assertEquals(local, configs.getSettingsPlatformId(server))

        configs.insert(platformDefault(server, "com.snes9x"))

        assertEquals(server, configs.getSettingsPlatformId(local))
        assertEquals("com.snes9x", configs.getDefaultForPlatform(local)?.packageName)
    }

    @Test
    fun a_slug_split_across_romm_rows_keeps_each_row_on_its_own_settings() = runBlocking {
        val configs = db.emulatorConfigDao()
        configs.insert(platformDefault(arcadeA, "com.fbneo"))

        assertEquals(localArcade, configs.getSettingsPlatformId(localArcade))
        assertNull(configs.getDefaultForPlatform(localArcade))
    }

    @Test
    fun clearing_a_platform_default_clears_it_across_the_system() = runBlocking {
        val configs = db.emulatorConfigDao()
        configs.insert(platformDefault(server, "com.snes9x"))

        configs.clearPlatformDefaults(local)

        assertNull(configs.getDefaultForPlatform(server))
    }

    @Test
    fun libretro_settings_written_through_either_row_land_on_the_settings_row() = runBlocking {
        val libretro = db.platformLibretroSettingsDao()
        db.emulatorConfigDao().insert(platformDefault(server, "com.snes9x"))

        libretro.upsert(PlatformLibretroSettingsEntity(platformId = local))

        assertEquals(server, libretro.getByPlatformId(local)?.platformId)
    }

    @Test
    fun deleting_an_empty_row_moves_its_settings_to_the_surviving_member() = runBlocking {
        db.emulatorConfigDao().insert(platformDefault(server, "com.snes9x"))
        db.platformLibretroSettingsDao().upsertRow(PlatformLibretroSettingsEntity(platformId = server, shader = "crt"))
        db.gameDao().deleteBySources(listOf(GameSource.ROMM_SYNCED))

        db.platformDao().deleteEmptyPlatforms()

        assertNull(db.platformDao().getById(server))
        assertEquals("com.snes9x", db.emulatorConfigDao().getDefaultForPlatformRow(local)?.packageName)
        assertEquals("crt", db.platformLibretroSettingsDao().getByPlatformIdRow(local)?.shader)
    }

    @Test
    fun a_platform_list_covers_every_enabled_row_of_its_system() = runBlocking {
        val games = db.gameDao()

        assertEquals(setOf(1L, 2L), games.getByPlatformSorted(server, null, 20).map { it.id }.toSet())
        assertEquals(setOf(3L), games.getByPlatformSorted(arcadeA, null, 20).map { it.id }.toSet())

        db.platformDao().updateVisibility(local, false)

        assertEquals(setOf(1L), games.getByPlatformSorted(server, null, 20).map { it.id }.toSet())
    }
}

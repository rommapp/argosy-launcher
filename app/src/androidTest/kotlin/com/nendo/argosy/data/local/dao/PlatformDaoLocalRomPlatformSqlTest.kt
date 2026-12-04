package com.nendo.argosy.data.local.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.platform.LocalPlatformIds
import com.nendo.argosy.data.platform.PlatformDefinitions
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlatformDaoLocalRomPlatformSqlTest {
    private lateinit var db: ALauncherDatabase

    @Before
    fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ALauncherDatabase::class.java
        ).allowMainThreadQueries().build()
        db.platformDao().insertAll(PlatformDefinitions.getLocalPlatformEntities())
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun each_slug_gets_its_own_id_below_the_ceiling_and_keeps_it() = runBlocking {
        val dao = db.platformDao()
        val snes = dao.getOrCreateLocalRomPlatform(PlatformDefinitions.getBySlug("snes")!!)
        val gba = dao.getOrCreateLocalRomPlatform(PlatformDefinitions.getBySlug("gba")!!)

        assertEquals(LocalPlatformIds.LOCAL_ROM_CEILING - 1, snes.id)
        assertEquals(LocalPlatformIds.LOCAL_ROM_CEILING - 2, gba.id)
        assertEquals(snes.id, dao.getOrCreateLocalRomPlatform(PlatformDefinitions.getBySlug("snes")!!).id)
        assertEquals(1, dao.getAllPlatforms().count { it.slug == "snes" })
    }

    @Test
    fun allocation_reads_rows_written_after_any_caller_snapshot() = runBlocking {
        val dao = db.platformDao()
        dao.insert(PlatformDefinitions.toEntity(-1005L, PlatformDefinitions.getBySlug("n64")!!))

        val snes = dao.getOrCreateLocalRomPlatform(PlatformDefinitions.getBySlug("snes")!!)

        assertEquals(-1006L, snes.id)
        assertEquals("snes", dao.getById(-1006L)?.slug)
    }

    @Test
    fun a_fixed_id_slug_resolves_to_its_fixed_row() = runBlocking {
        val dao = db.platformDao()

        val android = dao.getOrCreateLocalRomPlatform(PlatformDefinitions.getBySlug("android")!!)

        assertEquals(LocalPlatformIds.ANDROID, android.id)
        assertEquals(1, dao.getAllPlatforms().count { it.slug == "android" })
    }
}

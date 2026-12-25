package com.nendo.argosy.data.repository

import com.nendo.argosy.data.emulator.VariantResolver
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.sync.SaveVersionKeys
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActiveVersionRepositoryTest {

    private val gameDao = mockk<GameDao>()
    private val variantResolver = mockk<VariantResolver>()
    private val versions = ActiveVersionRepository(gameDao, variantResolver, SaveVersionKeys(mockk(), mockk()))

    @Test
    fun `a game that is gone has no known version and stands for its main file`() = runTest {
        coEvery { gameDao.getById(GAME) } returns null

        assertNull(versions.ofKnownGame(GAME))
        assertEquals(SaveVersionKeys.mainOf(GAME), versions.of(GAME))
    }

    @Test
    fun `a game with no other version to play is its main file`() = runTest {
        coEvery { gameDao.getById(GAME) } returns mockk<GameEntity> { io.mockk.every { id } returns GAME }
        coEvery { variantResolver.resolveVariant(any()) } returns null

        assertEquals(SaveVersionKeys.mainOf(GAME), versions.ofKnownGame(GAME))
        assertEquals(SaveVersionKeys.mainOf(GAME), versions.of(GAME))
    }

    private companion object {
        const val GAME = 7L
    }
}

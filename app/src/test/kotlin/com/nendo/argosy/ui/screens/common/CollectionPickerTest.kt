package com.nendo.argosy.ui.screens.common

import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CollectionPickerTest {

    private val modal = CollectionModalDelegate(
        collectionRepository = mockk(relaxed = true),
        romMRepository = mockk(relaxed = true),
        soundManager = mockk(relaxed = true)
    )

    private fun TestScope.picker() = CollectionPicker(backgroundScope, modal)

    @Test
    fun `only the screen that opened the picker sees it`() = runTest(UnconfinedTestDispatcher()) {
        val search = picker()
        val collections = picker()

        search.show(gameId = 7)

        assertTrue(search.isOpen)
        assertEquals(7L, search.state.value?.gameId)
        assertFalse(collections.isOpen)
        assertNull(collections.state.value)
    }

    @Test
    fun `back closes the picker and gives it up for the next screen`() = runTest(UnconfinedTestDispatcher()) {
        val search = picker()
        val collections = picker()
        search.show(gameId = 7)

        search.input.onBack()
        collections.show(gameId = 9)

        assertFalse(search.isOpen)
        assertNull(search.state.value)
        assertTrue(collections.isOpen)
    }
}

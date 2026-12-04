package com.nendo.argosy.data.model

import com.nendo.argosy.data.local.converter.Converters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalMetadataStateTest {

    @Test
    fun `every state stores its explicit code`() {
        val codes = LocalMetadataState.entries.associateWith { it.code }
        assertEquals(
            mapOf(
                LocalMetadataState.PENDING to 0,
                LocalMetadataState.MATCHED_HASH to 1,
                LocalMetadataState.MATCHED_TITLE_ID to 2,
                LocalMetadataState.MATCHED_NAME to 3,
                LocalMetadataState.MANUAL to 4,
                LocalMetadataState.NO_MATCH to 5
            ),
            codes
        )
    }

    @Test
    fun `every code reads back as its state`() {
        LocalMetadataState.entries.forEach { state ->
            assertEquals(state, LocalMetadataState.fromCode(state.code))
        }
    }

    @Test
    fun `an unknown code reads as pending`() {
        assertEquals(LocalMetadataState.PENDING, LocalMetadataState.fromCode(6))
        assertEquals(LocalMetadataState.PENDING, LocalMetadataState.fromCode(-1))
        assertEquals(LocalMetadataState.PENDING, LocalMetadataState.fromCode(99))
    }

    @Test
    fun `refresh re-runs pending, name matches and misses only`() {
        assertEquals(listOf(0, 3, 5), LocalMetadataState.REFRESHABLE.map { it.code })
    }

    @Test
    fun `the room converter keeps null as not a local game`() {
        val converters = Converters()
        assertNull(converters.fromLocalMetadataState(null))
        assertNull(converters.toLocalMetadataState(null))
        assertEquals(4, converters.fromLocalMetadataState(LocalMetadataState.MANUAL))
        assertEquals(LocalMetadataState.NO_MATCH, converters.toLocalMetadataState(5))
        assertEquals(LocalMetadataState.PENDING, converters.toLocalMetadataState(42))
    }
}

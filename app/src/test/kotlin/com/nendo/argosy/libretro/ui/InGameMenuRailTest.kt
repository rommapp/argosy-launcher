package com.nendo.argosy.libretro.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class InGameMenuRailTest {

    @Test
    fun `the list stays beside an open section that keeps a usable width`() {
        listOf(832.dp, 604.dp, 527.dp).forEach { panel -> assertEquals(196.dp, inGameMenuRailWidth(panel)) }
    }

    @Test
    fun `an open section takes the whole panel where the list would squeeze it`() {
        listOf(450.dp, 377.dp, 329.dp).forEach { panel -> assertEquals(0.dp, inGameMenuRailWidth(panel)) }
    }
}

package com.nendo.argosy.ui.components

import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PickerDrawerWidthTest {

    private val minimum = ComponentDefaults.FullScreenPicker.drawerMinWidthDp.dp

    @Test
    fun `a 1280 pixel handheld at density 2 gets the 40 percent drawer`() {
        assertEquals(256.dp, pickerDrawerWidth(640.dp))
    }

    @Test
    fun `a wide screen gets 40 percent`() {
        assertEquals(384.dp, pickerDrawerWidth(960.dp))
    }

    @Test
    fun `a narrow screen keeps the minimum`() {
        assertEquals(minimum, pickerDrawerWidth(400.dp))
    }

    @Test
    fun `a screen narrower than the minimum gets the whole width`() {
        assertEquals(200.dp, pickerDrawerWidth(200.dp))
    }

    @Test
    fun `the minimum sits below 40 percent of a 640dp screen`() {
        assertTrue(minimum <= 640.dp * ComponentDefaults.FullScreenPicker.drawerWidthRatio)
    }
}

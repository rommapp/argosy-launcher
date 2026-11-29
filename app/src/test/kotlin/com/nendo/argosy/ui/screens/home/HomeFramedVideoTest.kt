package com.nendo.argosy.ui.screens.home

import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeFramedVideoTest {

    private val tokens = ComponentDefaults.HomeVideoFrame

    @Test
    fun `on a wide screen the frame takes its share of the width`() {
        val size = framedVideoSize(width = 800.dp, height = 480.dp)

        assertEquals(800f * tokens.widthRatio, size.width.value, 0.5f)
        assertEquals(size.width.value / tokens.aspectRatio, size.height.value, 0.01f)
    }

    @Test
    fun `on a very wide screen the frame stops at its share of the height`() {
        val size = framedVideoSize(width = 1200.dp, height = 400.dp)

        assertEquals(400f * tokens.heightRatio, size.height.value, 0.5f)
    }
}

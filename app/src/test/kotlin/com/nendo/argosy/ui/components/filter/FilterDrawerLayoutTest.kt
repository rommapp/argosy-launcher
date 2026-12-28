package com.nendo.argosy.ui.components.filter

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class FilterDrawerLayoutTest {

    @Test
    fun `the categories keep their full width while the options have room`() {
        assertEquals(269.dp, filterCategoryWidth(630.dp))
        assertEquals(269.dp, filterCategoryWidth(535.dp))
    }

    @Test
    fun `the categories narrow to their names where the options would be squeezed`() {
        assertEquals(140.dp, filterCategoryWidth(408.dp))
        assertEquals(140.dp, filterCategoryWidth(351.dp))
    }
}

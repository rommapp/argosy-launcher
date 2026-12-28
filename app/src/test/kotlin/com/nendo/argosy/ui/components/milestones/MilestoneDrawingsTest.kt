package com.nendo.argosy.ui.components.milestones

import com.nendo.argosy.data.social.milestones.MilestoneCatalog
import com.nendo.argosy.ui.common.milestoneNameRes
import com.nendo.argosy.ui.common.milestonePurposeRes
import com.nendo.argosy.ui.common.milestoneUnitRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MilestoneDrawingsTest {

    @Test
    fun `every milestone the app knows has a drawing, a name, a purpose and a unit`() {
        assertEquals(MilestoneCatalog.keys, drawnMilestones)
        MilestoneCatalog.keys.forEach { key ->
            assertNotNull(key, milestoneNameRes(key))
            assertNotNull(key, milestonePurposeRes(key))
            assertNotNull(key, milestoneUnitRes(checkNotNull(MilestoneCatalog[key]).unit))
        }
    }

    @Test
    fun `one it doesn't know has no words of its own`() {
        assertNull(milestoneNameRes("moon_walk"))
        assertNull(milestonePurposeRes("moon_walk"))
        assertNull(milestoneUnitRes("walks"))
    }
}

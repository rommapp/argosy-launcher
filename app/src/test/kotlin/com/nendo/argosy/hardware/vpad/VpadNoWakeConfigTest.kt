package com.nendo.argosy.hardware.vpad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VpadNoWakeConfigTest {

    @Test
    fun `each pad and the key device get the idc name android looks up`() {
        val names = VirtualPadLayout.productIds().map { VpadFiles.idcFileName(VirtualPadLayout.VENDOR_ID, it) }
        assertEquals(
            listOf(
                "Vendor_e1c4_Product_0001.idc",
                "Vendor_e1c4_Product_0002.idc",
                "Vendor_e1c4_Product_0003.idc",
                "Vendor_e1c4_Product_0004.idc",
                "Vendor_e1c4_Product_0010.idc"
            ),
            names
        )
    }

    @Test
    fun `the loop writes every idc file under the system idc folder`() {
        val line = VpadLoopScript.noWakeConfig()
        VirtualPadLayout.productIds().forEach {
            assertTrue(line.contains("${VpadFiles.IDC_DIR}/${VpadFiles.idcFileName(VirtualPadLayout.VENDOR_ID, it)}"))
        }
        assertTrue(line.contains(VpadFiles.IDC_NO_WAKE))
    }
}

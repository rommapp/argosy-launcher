package com.swordfish.libretrodroid

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShaderPipelineNativeTest {
    @Test
    fun presetFeaturesReachTheShaders() {
        System.loadLibrary("libretrodroid")
        assertNull(verifyPipeline())
    }

    private external fun verifyPipeline(): String?
}

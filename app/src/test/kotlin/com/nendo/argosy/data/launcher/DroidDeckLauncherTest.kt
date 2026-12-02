package com.nendo.argosy.data.launcher

import android.content.Intent
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.unmockkConstructor
import io.mockk.verify
import org.junit.After
import org.junit.Before
import org.junit.Test

class DroidDeckLauncherTest {

    @Before
    fun setUp() {
        mockkConstructor(Intent::class)
        every { anyConstructed<Intent>().setClassName(any<String>(), any<String>()) } returns mockk(relaxed = true)
        every { anyConstructed<Intent>().setAction(any()) } returns mockk(relaxed = true)
        every { anyConstructed<Intent>().putExtra(any<String>(), any<String>()) } returns mockk(relaxed = true)
    }

    @After
    fun tearDown() {
        unmockkConstructor(Intent::class)
    }

    private fun verifyLaunch(appId: String, gameSource: String) {
        verify { anyConstructed<Intent>().setClassName("com.droiddeck.launcher", "com.droiddeck.launcher.FrontEndActivity") }
        verify { anyConstructed<Intent>().setAction("com.droiddeck.launcher.LAUNCH_GAME") }
        verify { anyConstructed<Intent>().putExtra("app_id", appId) }
        verify { anyConstructed<Intent>().putExtra("game_source", gameSource) }
        verify(exactly = 0) { anyConstructed<Intent>().putExtra("app_id", any<Int>()) }
        verify(exactly = 0) { anyConstructed<Intent>().putExtra("app_id", any<Long>()) }
        verify(exactly = 0) { anyConstructed<Intent>().setClassName(any<String>(), "com.droiddeck.launcher.MainActivity") }
    }

    @Test
    fun `a store game above Long MAX launches FrontEndActivity with its unsigned id as a string`() {
        DroidDeckLauncher.createStoreLaunchIntent(-1L, StorePlatform.GOG)

        verifyLaunch(appId = "18446744073709551615", gameSource = "GOG")
    }

    @Test
    fun `each store sends its own game_source token`() {
        DroidDeckLauncher.createStoreLaunchIntent(17L, StorePlatform.BATTLENET)

        verifyLaunch(appId = "17", gameSource = "BATTLENET")
    }

    @Test
    fun `a steam game launches FrontEndActivity with a string app id and the STEAM source`() {
        DroidDeckLauncher.createLaunchIntent(620L)

        verifyLaunch(appId = "620", gameSource = "STEAM")
    }
}

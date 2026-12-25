package com.nendo.argosy.hardware

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class ScreenColorFramesTest {

    private val warm = SideColors(Color(0xFF330000), Color(0xFF880000), Color(0xFFFF8800))
    private val cold = SideColors(Color(0xFF000033), Color(0xFF000088), Color(0xFF0088FF))

    @Test
    fun `a frame keeps its sides and shades`() {
        val bytes = ScreenColorFrames.encode(warm, cold)
        assertEquals(ScreenColorFrames.BYTES, bytes.size)
        assertEquals(warm to cold, ScreenColorFrames.newest(bytes, bytes.size))
    }

    @Test
    fun `only the newest of several waiting frames is used`() {
        val bytes = ScreenColorFrames.encode(warm, warm) + ScreenColorFrames.encode(warm, cold) + ByteArray(ScreenColorFrames.BYTES)
        assertEquals(warm to cold, ScreenColorFrames.newest(bytes, 2 * ScreenColorFrames.BYTES))
    }

    @Test
    fun `an empty or cut off read has no frame`() {
        assertNull(ScreenColorFrames.newest(ByteArray(64), 0))
        assertNull(ScreenColorFrames.newest(ByteArray(64), ScreenColorFrames.BYTES - 1))
    }

    @Test
    fun `a panel id is read from the display's unique id`() {
        assertEquals(4630946482288158084L, DisplayPictures.panelIdIn("local:4630946482288158084"))
        assertNull(DisplayPictures.panelIdIn("virtual:com.example,10,game,0"))
        assertNull(DisplayPictures.panelIdIn(null))
    }

    @Test
    fun `only the last value of each LED setting is put`() {
        val sent = LedSettingPipe.lineOf("color", "#ff000000,#ff000000") +
            LedSettingPipe.lineOf("brightness", "0.5") +
            LedSettingPipe.lineOf("color", "#ff112233,#ff445566")
        assertEquals(
            mapOf("color" to "#ff112233,#ff445566", "brightness" to "0.5"),
            LedSettingPipe.lastValuesIn(String(sent))
        )
    }

    @Test
    fun `LED settings are not taken while no reader runs`() {
        assertFalse(LedSettingPipe.put("color", "#ff000000,#ff000000"))
    }

    @Test
    fun `the reader runs from the installed APK with every path quoted and is left running`() {
        assertEquals(
            "setsid nohup app_process -Djava.class.path='/data/app/a b/base.apk' /system/bin " +
                "com.nendo.argosy.hardware.ScreenColorMain 4 '/cache/colors' '/cache/settings' > /dev/null 2>&1 < /dev/null &",
            RootScreenColors.startCommand("/data/app/a b/base.apk", 4, File("/cache/colors"), File("/cache/settings"))
        )
    }
}

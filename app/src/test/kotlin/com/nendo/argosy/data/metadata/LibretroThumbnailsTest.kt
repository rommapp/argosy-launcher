package com.nendo.argosy.data.metadata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibretroThumbnailsTest {

    @Test
    fun `every character libretro cannot store becomes an underscore`() {
        assertEquals("a_b_c_d_e_f_g_h_i_j_k", LibretroThumbnails.sanitize("a&b*c/d:e`f<g>h?i\\j|k"))
        assertEquals("say _hi_", LibretroThumbnails.sanitize("say \"hi\""))
    }

    @Test
    fun `other punctuation is kept`() {
        val name = "Legend of Zelda, The - A Link to the Past (USA) [!] 'n' (Rev 1) #2 +"
        assertEquals(name, LibretroThumbnails.sanitize(name))
    }

    @Test
    fun `a box art url names the libretro system repository and the sanitized game`() {
        assertEquals(
            "https://raw.githubusercontent.com/libretro-thumbnails/Nintendo_-_Super_Nintendo_Entertainment_System/" +
                "master/Named_Boxarts/Street%20Fighter%20II_%20The%20World%20Warrior%20%28USA%29.png",
            LibretroThumbnails.url("snes", "Street Fighter II: The World Warrior (USA)", LibretroThumbnailKind.BOXART)
        )
    }

    @Test
    fun `an alias slug resolves to its canonical system`() {
        assertEquals(LibretroThumbnails.systemName("genesis"), LibretroThumbnails.systemName("megadrive"))
        assertEquals("Sega - Mega Drive - Genesis", LibretroThumbnails.systemName("megadrive"))
    }

    @Test
    fun `a platform without a libretro system has no url`() {
        assertNull(LibretroThumbnails.url("switch", "Anything", LibretroThumbnailKind.BOXART))
    }
}

package com.nendo.argosy.data.emulator.config.binding

import com.nendo.argosy.data.emulator.RetroArchLaunchPaths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RetroArchBindingSpecTest {

    private val pkg = "com.retroarch"

    @Test
    fun `each player reserves its Argosy pad by vendor and product id`() {
        val keys = RetroArchBindingSpec.reservationKeys()

        assertEquals("e1c4:0001", keys["input_player1_reserved_device"])
        assertEquals("e1c4:0004", keys["input_player4_reserved_device"])
        (1..4).forEach { player ->
            assertEquals("1", keys["input_player${player}_device_reservation_type"])
            assertEquals((player - 1).toString(), keys["input_player${player}_joypad_index"])
        }
        assertEquals("true", keys["android_input_disconnect_workaround"])
        assertEquals(13, keys.size)
    }

    @Test
    fun `a profile names its pad and carries decimal ids`() {
        val profile = RetroArchBindingSpec.profileValues(3)

        assertEquals("android", profile["input_driver"])
        assertEquals("Argosy P3", profile["input_device"])
        assertEquals("57796", profile["input_vendor_id"])
        assertEquals("3", profile["input_product_id"])
        assertEquals("96", profile["input_a_btn"])
        assertEquals("97", profile["input_b_btn"])
        assertEquals("108", profile["input_start_btn"])
        assertEquals("109", profile["input_select_btn"])
        assertEquals("h0up", profile["input_up_btn"])
        assertEquals("-1", profile["input_l_y_minus_axis"])
        assertEquals("+7", profile["input_r2_axis"])
    }

    @Test
    fun `profiles go in the android folder of the autoconfig dir`() {
        assertEquals(
            "/data/user/0/com.retroarch/autoconfig/android/Argosy_P2.cfg",
            RetroArchBindingSpec.profilePath("/data/user/0/com.retroarch/autoconfig/", 2)
        )
    }

    @Test
    fun `bound per-player binds become nul and Plays As keys are removed`() {
        val overrides = RetroArchBindingSpec.mainConfigOverrides(
            mapOf(
                "input_player1_a_btn" to "99",
                "input_player2_l_x_plus_axis" to "+0",
                "input_player3_b_btn" to "nul",
                "input_player1_a" to "z",
                "input_plays_as_device_1" to "2",
                "input_player5_a_btn" to "99",
                "video_driver" to "gl"
            )
        )

        assertEquals(
            mapOf(
                "input_player1_a_btn" to "nul",
                "input_player2_l_x_plus_axis" to "nul",
                "input_plays_as_device_1" to null
            ),
            overrides
        )
    }

    @Test
    fun `a remap loses its button remaps and keeps the device type`() {
        val keys = RetroArchBindingSpec.remapFileKeys(
            mapOf(
                "input_player1_btn_a" to "8",
                "input_player2_stk_l_x+" to "3",
                "input_remap_port_p1" to "1",
                "input_libretro_device_p1" to "1",
                "input_player1_analog_dpad_mode" to "1"
            )
        )

        assertEquals(setOf("input_player1_btn_a", "input_player2_stk_l_x+", "input_remap_port_p1"), keys.keys)
        assertTrue(keys.values.all { it == null })
    }

    @Test
    fun `a missing main config is planned as a new file and no remap folder is scanned`() {
        val files = FakeBindingFiles().apply {
            put("/sdcard/RetroArch/config/remaps/Core/Core.rmp", "input_player1_btn_a = \"8\"\n")
        }
        val plan = RetroArchBindingSpec.plan(files, pkg) as BindingPlan.Ready

        val main = plan.files.first { it.path == RetroArchLaunchPaths.configFile(pkg) }
        assertEquals(null, main.current)
        assertEquals(MissingFilePolicy.CREATE_MINIMAL, main.onMissing)
        assertEquals(5, plan.files.size)
        assertTrue(plan.files.drop(1).all { it.path.startsWith(RetroArchBindingSpec.defaultAutoconfigDir(pkg)) })
    }

    @Test
    fun `remaps are found under the remap folder the config names`() {
        val remap = "/sdcard/RetroArch/config/remaps/Core/Core.rmp"
        val files = FakeBindingFiles().apply {
            put(RetroArchLaunchPaths.configFile(pkg), "input_remapping_directory = \"/sdcard/RetroArch/config/remaps\"\n")
            put(remap, "input_player1_btn_a = \"8\"\n")
        }

        val plan = RetroArchBindingSpec.plan(files, pkg) as BindingPlan.Ready

        val file = plan.files.first { it.path == remap }
        assertEquals(MissingFilePolicy.BIND_AFTER_FIRST_EXIT, file.onMissing)
        assertEquals(mapOf("input_player1_btn_a" to null), file.values)
        assertEquals(
            listOf(Neutralised(remap, listOf("input_player1_btn_a"))),
            RetroArchBindingSpec.neutralised(plan).filter { it.path == remap }
        )
    }

    @Test
    fun `an unreadable remap folder blocks the plan`() {
        val files = FakeBindingFiles().apply {
            put(RetroArchLaunchPaths.configFile(pkg), "input_remapping_directory = \"/sdcard/remaps\"\n")
            unreadable += "/sdcard/remaps"
        }

        assertEquals(BindingPlan.Blocked(BindingFailure.UNREADABLE), RetroArchBindingSpec.plan(files, pkg))
    }

    @Test
    fun `every RetroArch build shares the spec`() {
        listOf("retroarch", "retroarch_64", "retroarch_32").forEach {
            assertSame(RetroArchBindingSpec, ControllerBindingSpecs.forEmulator(it))
        }
        assertEquals(null, ControllerBindingSpecs.forEmulator("dolphin"))
    }
}

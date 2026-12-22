package com.nendo.argosy.data.emulator.config.binding

import com.nendo.argosy.data.emulator.RetroArchLaunchPaths
import com.nendo.argosy.data.emulator.config.EmulatorEditLocks
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ControllerBindingEngineTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val pkg = "com.retroarch"
    private val configPath = RetroArchLaunchPaths.configFile(pkg)
    private val autoconfigDir = "/data/user/0/com.retroarch/autoconfig"
    private val overridePath = "/storage/emulated/0/RetroArch/config/Snes9x/Snes9x.cfg"
    private val remapPath = "/storage/emulated/0/RetroArch/config/remaps/Snes9x/Snes9x.rmp"

    private val originalConfig = """
        android_input_disconnect_workaround = "false"
        input_player1_reserved_device = ""
        input_player1_device_reservation_type = "0"
        input_player1_joypad_index = "0"
        input_player2_joypad_index = "1"
        input_player1_a_btn = "99"
        input_player2_b_btn = "nul"
        input_plays_as_device_1 = "2"
        joypad_autoconfig_dir = "$autoconfigDir"
        rgui_config_directory = "/storage/emulated/0/RetroArch/config"
        input_remapping_directory = "/storage/emulated/0/RetroArch/config/remaps"
        video_driver = "gl"
    """.trimIndent() + "\n"
    private val originalOverride = "input_player1_joypad_index = \"1\"\nvideo_scale = \"3\"\n"
    private val originalRemap = "input_player1_btn_a = \"8\"\ninput_libretro_device_p1 = \"1\"\n"

    private fun fixture(): Triple<FakeBindingFiles, BindingUndoStore, ControllerBindingEngine> {
        val files = FakeBindingFiles().apply {
            put(configPath, originalConfig)
            put(overridePath, originalOverride)
            put(remapPath, originalRemap)
            addDir("$autoconfigDir/android")
        }
        val store = BindingUndoStore(temp.newFolder("undo"))
        return Triple(files, store, ControllerBindingEngine(files, store, EmulatorEditLocks()))
    }

    @Test
    fun `binding writes the reservations, the profiles and neutralises remaps and overrides`() = runTest {
        val (files, _, engine) = fixture()

        val outcome = engine.bind(RetroArchBindingSpec, pkg)

        assertEquals(BindOutcome.Written(7), outcome)
        val config = RetroArchCfg.parse(files.text(configPath)!!)
        assertEquals("e1c4:0001", config["input_player1_reserved_device"])
        assertEquals("1", config["input_player1_device_reservation_type"])
        assertEquals("e1c4:0004", config["input_player4_reserved_device"])
        assertEquals("3", config["input_player4_joypad_index"])
        assertEquals("true", config["android_input_disconnect_workaround"])
        assertEquals("nul", config["input_player1_a_btn"])
        assertNull(config["input_plays_as_device_1"])
        assertEquals("gl", config["video_driver"])
        assertNull(RetroArchCfg.parse(files.text(overridePath)!!)["input_player1_joypad_index"])
        assertEquals("3", RetroArchCfg.parse(files.text(overridePath)!!)["video_scale"])
        val remap = RetroArchCfg.parse(files.text(remapPath)!!)
        assertNull(remap["input_player1_btn_a"])
        assertEquals("1", remap["input_libretro_device_p1"])
        val profile = "$autoconfigDir/android/Argosy_P2.cfg"
        assertEquals(RetroArchBindingSpec.profileValues(2), RetroArchCfg.parse(files.text(profile)!!))
        assertEquals(RetroArchBindingSpec.PROFILE_MODE, files.modes[profile])
        assertEquals(BindingCheck.Bound, engine.check(RetroArchBindingSpec, pkg))
    }

    @Test
    fun `a bound emulator is not stopped again`() = runTest {
        val (files, _, engine) = fixture()
        engine.bind(RetroArchBindingSpec, pkg)
        val stops = files.stops

        assertEquals(BindOutcome.Bound, engine.bind(RetroArchBindingSpec, pkg))
        assertEquals(stops, files.stops)
    }

    @Test
    fun `a deleted profile is written again at the next bind`() = runTest {
        val (files, _, engine) = fixture()
        engine.bind(RetroArchBindingSpec, pkg)
        files.delete("$autoconfigDir/android/Argosy_P3.cfg")

        assertEquals(BindOutcome.Written(1), engine.bind(RetroArchBindingSpec, pkg))
        assertEquals(BindingCheck.Bound, engine.check(RetroArchBindingSpec, pkg))
    }

    @Test
    fun `restore returns every key and deletes the profiles Argosy created`() = runTest {
        val (files, store, engine) = fixture()
        engine.bind(RetroArchBindingSpec, pkg)

        val outcome = engine.restore(RetroArchFormat, pkg)

        assertNull(outcome.failure)
        assertEquals(0, outcome.userChanged)
        assertEquals(RetroArchCfg.parse(originalConfig), RetroArchCfg.parse(files.text(configPath)!!))
        assertEquals(RetroArchCfg.parse(originalOverride), RetroArchCfg.parse(files.text(overridePath)!!))
        assertEquals(RetroArchCfg.parse(originalRemap), RetroArchCfg.parse(files.text(remapPath)!!))
        (1..4).forEach { assertNull(files.text("$autoconfigDir/android/Argosy_P$it.cfg")) }
        assertTrue(store.load(pkg).isEmpty())
        assertTrue(store.packages().isEmpty())
    }

    @Test
    fun `restore leaves a key the user changed after the bind`() = runTest {
        val (files, _, engine) = fixture()
        engine.bind(RetroArchBindingSpec, pkg)
        files.replace(
            configPath,
            RetroArchCfg.set(files.text(configPath)!!, mapOf("input_player3_joypad_index" to "0")).toByteArray()
        )

        val outcome = engine.restore(RetroArchFormat, pkg)

        assertEquals(1, outcome.userChanged)
        val config = RetroArchCfg.parse(files.text(configPath)!!)
        assertEquals("0", config["input_player3_joypad_index"])
        assertNull(config["input_player3_reserved_device"])
        assertEquals("", config["input_player1_reserved_device"])
        assertEquals("false", config["android_input_disconnect_workaround"])
        assertEquals("99", config["input_player1_a_btn"])
    }

    @Test
    fun `restore keeps a profile the user edited and removes only Argosy's keys`() = runTest {
        val (files, _, engine) = fixture()
        engine.bind(RetroArchBindingSpec, pkg)
        val profile = "$autoconfigDir/android/Argosy_P1.cfg"
        files.replace(profile, (files.text(profile)!! + "input_menu_toggle_btn = \"110\"\n").toByteArray())

        engine.restore(RetroArchFormat, pkg)

        assertEquals(mapOf("input_menu_toggle_btn" to "110"), RetroArchCfg.parse(files.text(profile)!!))
    }

    @Test
    fun `a second bind keeps the value the key held before Argosy's first write`() = runTest {
        val (files, _, engine) = fixture()
        engine.bind(RetroArchBindingSpec, pkg)
        files.replace(
            configPath,
            RetroArchCfg.set(files.text(configPath)!!, mapOf("input_player1_a_btn" to "98")).toByteArray()
        )
        engine.bind(RetroArchBindingSpec, pkg)

        engine.restore(RetroArchFormat, pkg)

        assertEquals("99", RetroArchCfg.parse(files.text(configPath)!!)["input_player1_a_btn"])
    }

    @Test
    fun `an emulator that will not stop is left untouched`() = runTest {
        val (files, _, engine) = fixture()
        files.stopSucceeds = false

        assertEquals(BindOutcome.Failed(BindingFailure.EMULATOR_RUNNING), engine.bind(RetroArchBindingSpec, pkg))
        assertEquals(originalConfig, files.text(configPath))
    }

    @Test
    fun `an unreadable config blocks the bind`() = runTest {
        val (files, _, engine) = fixture()
        files.unreadable += configPath

        assertEquals(BindOutcome.Failed(BindingFailure.UNREADABLE), engine.bind(RetroArchBindingSpec, pkg))
        assertEquals(0, files.stops)
    }

    @Test
    fun `a missing config is created holding only the reservation keys`() = runTest {
        val files = FakeBindingFiles().apply {
            addDir(RetroArchLaunchPaths.externalDir(pkg))
            addDir("${RetroArchBindingSpec.defaultAutoconfigDir(pkg)}/android")
        }
        val engine = ControllerBindingEngine(files, BindingUndoStore(temp.newFolder("undo")), EmulatorEditLocks())

        assertEquals(BindOutcome.Written(5), engine.bind(RetroArchBindingSpec, pkg))
        assertEquals(RetroArchBindingSpec.reservationKeys(), RetroArchCfg.parse(files.text(configPath)!!))
        assertEquals(RetroArchBindingSpec.CONFIG_MODE, files.modes[configPath])

        engine.restore(RetroArchFormat, pkg)

        assertNull(files.text(configPath))
    }

    @Test
    fun `an emulator that never ran is pending and nothing is written`() = runTest {
        val files = FakeBindingFiles()
        val store = BindingUndoStore(temp.newFolder("undo"))
        val engine = ControllerBindingEngine(files, store, EmulatorEditLocks())

        assertEquals(BindOutcome.Pending, engine.bind(RetroArchBindingSpec, pkg))
        assertTrue(files.files.isEmpty())
        assertTrue(store.packages().isEmpty())
    }

    @Test
    fun `profiles wait while the autoconfig folder's parent is missing`() = runTest {
        val files = FakeBindingFiles().apply {
            put(configPath, "video_driver = \"gl\"\n")
        }
        val engine = ControllerBindingEngine(files, BindingUndoStore(temp.newFolder("undo")), EmulatorEditLocks())

        assertEquals(BindOutcome.Written(1), engine.bind(RetroArchBindingSpec, pkg))
        assertFalse(files.files.keys.any { it.endsWith("Argosy_P1.cfg") })
    }

    @Test
    fun `a missing file follows its policy`() {
        val engine = ControllerBindingEngine(FakeBindingFiles(), BindingUndoStore(temp.newFolder("undo")), EmulatorEditLocks())
        val values = mapOf("a" to "1", "b" to null)
        val plan = BindingPlan.Ready(
            listOf(
                FileKeys("/x/create.cfg", null, values, MissingFilePolicy.CREATE_MINIMAL, "600"),
                FileKeys("/x/wait.cfg", null, values, MissingFilePolicy.BIND_AFTER_FIRST_EXIT, "600"),
                FileKeys("/x/removals.cfg", null, mapOf("b" to null), MissingFilePolicy.CREATE_MINIMAL, "600")
            )
        )

        val changes = engine.changesOf(RetroArchFormat, plan)

        assertEquals(2, changes.size)
        val create = changes[0] as FileChange.Create
        assertEquals(mapOf("a" to "1"), RetroArchCfg.parse(create.text))
        assertTrue(create.undo.any { it is CreatedFileUndo })
        assertEquals(FileChange.Pending("/x/wait.cfg"), changes[1])
    }
}

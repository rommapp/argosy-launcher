package com.nendo.argosy.data.emulator.config.binding

import com.nendo.argosy.data.emulator.RetroArchLaunchPaths
import com.nendo.argosy.data.emulator.config.ConfigRead
import com.nendo.argosy.hardware.vpad.VirtualPadLayout
import java.util.Locale

internal object RetroArchBindingSpec : ControllerBindingSpec {
    override val emulatorIds: Set<String> = setOf("retroarch", "retroarch_64", "retroarch_32")
    override val format: BindingFormat = RetroArchFormat

    const val CONFIG_MODE = "660"
    const val PROFILE_MODE = "600"
    const val RESERVATION_PREFERRED = "1"
    const val UNBOUND = "nul"
    const val DISCONNECT_WORKAROUND_KEY = "android_input_disconnect_workaround"
    private const val AUTOCONFIG_DIR_KEY = "joypad_autoconfig_dir"
    private const val REMAP_DIR_KEY = "input_remapping_directory"
    private const val CONFIG_DIR_KEY = "rgui_config_directory"
    private const val ANDROID_DRIVER = "android"
    private const val REMAP_SUFFIX = ".rmp"
    private const val CONFIG_SUFFIX = ".cfg"
    private const val PLAYERS = VirtualPadLayout.PAD_COUNT

    private val RETROPAD_BASES = listOf(
        "b", "y", "select", "start", "up", "down", "left", "right", "a", "x", "l", "r", "l2", "r2", "l3", "r3",
        "l_x_plus", "l_x_minus", "l_y_plus", "l_y_minus", "r_x_plus", "r_x_minus", "r_y_plus", "r_y_minus"
    )
    private val PLAYER_BIND = Regex("^input_player([1-$PLAYERS])_(${RETROPAD_BASES.joinToString("|")})_(btn|axis)$")
    private val PLAYER_RESERVATION = Regex("^input_player[1-$PLAYERS]_(reserved_device|device_reservation_type|joypad_index)$")
    private val PLAYS_AS = Regex("^input_plays_as_(device|player)_\\d+$")
    private val REMAP_KEY = Regex("^(input_player[1-$PLAYERS]_(btn|stk|key)_.+|input_remap_port_p[1-$PLAYERS])$")

    private val PROFILE_BINDS: Map<String, String> = linkedMapOf(
        "input_a_btn" to "96",
        "input_b_btn" to "97",
        "input_x_btn" to "99",
        "input_y_btn" to "100",
        "input_l_btn" to "102",
        "input_r_btn" to "103",
        "input_l2_btn" to "104",
        "input_r2_btn" to "105",
        "input_l3_btn" to "106",
        "input_r3_btn" to "107",
        "input_select_btn" to "109",
        "input_start_btn" to "108",
        "input_up_btn" to "h0up",
        "input_down_btn" to "h0down",
        "input_left_btn" to "h0left",
        "input_right_btn" to "h0right",
        "input_l_x_plus_axis" to "+0",
        "input_l_x_minus_axis" to "-0",
        "input_l_y_plus_axis" to "+1",
        "input_l_y_minus_axis" to "-1",
        "input_r_x_plus_axis" to "+2",
        "input_r_x_minus_axis" to "-2",
        "input_r_y_plus_axis" to "+3",
        "input_r_y_minus_axis" to "-3",
        "input_l2_axis" to "+6",
        "input_r2_axis" to "+7"
    )

    fun reservationOf(player: Int): String =
        String.format(Locale.ROOT, "%04x:%04x", VirtualPadLayout.VENDOR_ID, player)

    fun reservationKeys(): Map<String, String> = buildMap {
        (1..PLAYERS).forEach { player ->
            put("input_player${player}_reserved_device", reservationOf(player))
            put("input_player${player}_device_reservation_type", RESERVATION_PREFERRED)
            put("input_player${player}_joypad_index", (player - 1).toString())
        }
        put(DISCONNECT_WORKAROUND_KEY, "true")
    }

    fun profileValues(player: Int): Map<String, String> = linkedMapOf(
        "input_driver" to ANDROID_DRIVER,
        "input_device" to VirtualPadLayout.padName(player),
        "input_vendor_id" to VirtualPadLayout.VENDOR_ID.toString(),
        "input_product_id" to player.toString()
    ) + PROFILE_BINDS

    fun profilePath(autoconfigDir: String, player: Int): String =
        "${autoconfigDir.trimEnd('/')}/$ANDROID_DRIVER/Argosy_P$player$CONFIG_SUFFIX"

    fun defaultAutoconfigDir(packageName: String): String = "${RetroArchLaunchPaths.dataDir(packageName)}/autoconfig"

    /**
     * The keys of a `retroarch.cfg` that override Argosy's binding, each set to the value that
     * neutralises it: a per-player bind that is not `nul` becomes `nul`, a Plays As key is removed.
     */
    fun mainConfigOverrides(values: Map<String, String>): Map<String, String?> = buildMap {
        values.forEach { (key, value) ->
            when {
                PLAYER_BIND.matches(key) && value.isNotEmpty() && value != UNBOUND -> put(key, UNBOUND)
                PLAYS_AS.matches(key) -> put(key, null)
            }
        }
    }

    /**
     * The keys of a core or game override file that would replace Argosy's binding, each mapped to
     * null, which removes it so the main config applies.
     */
    fun overrideFileKeys(values: Map<String, String>): Map<String, String?> = values
        .filter { (key, value) ->
            PLAYER_RESERVATION.matches(key) || PLAYS_AS.matches(key) || key == DISCONNECT_WORKAROUND_KEY ||
                (PLAYER_BIND.matches(key) && value.isNotEmpty() && value != UNBOUND)
        }
        .mapValues { null }

    fun remapFileKeys(values: Map<String, String>): Map<String, String?> =
        values.keys.filter { REMAP_KEY.matches(it) }.associateWith { null }

    override fun plan(files: BindingFiles, packageName: String): BindingPlan {
        val configPath = RetroArchLaunchPaths.configFile(packageName)
        val configText = when (val read = files.read(configPath)) {
            is ConfigRead.Found -> read.bytes.toString(Charsets.UTF_8)
            ConfigRead.Missing -> null
            ConfigRead.Unreadable -> return BindingPlan.Blocked(BindingFailure.UNREADABLE)
        }
        val config = configText?.let(RetroArchCfg::parse).orEmpty()
        val autoconfigDir = usableDir(config[AUTOCONFIG_DIR_KEY]) ?: defaultAutoconfigDir(packageName)
        val configDir = usableDir(config[CONFIG_DIR_KEY])
        val remapDir = usableDir(config[REMAP_DIR_KEY]) ?: configDir?.let { "$it/remaps" }

        val main = FileKeys(
            path = configPath,
            current = configText,
            values = reservationKeys() + mainConfigOverrides(config),
            onMissing = MissingFilePolicy.CREATE_MINIMAL,
            mode = CONFIG_MODE
        )
        val profiles = (1..PLAYERS).map { player ->
            val path = profilePath(autoconfigDir, player)
            val current = when (val read = files.read(path)) {
                is ConfigRead.Found -> read.bytes.toString(Charsets.UTF_8)
                ConfigRead.Missing -> null
                ConfigRead.Unreadable -> return BindingPlan.Blocked(BindingFailure.UNREADABLE)
            }
            FileKeys(path, current, profileValues(player), MissingFilePolicy.CREATE_MINIMAL, PROFILE_MODE)
        }
        val overrides = configDir?.let { dir ->
            val listed = files.list(dir, setOf(CONFIG_SUFFIX)) ?: return BindingPlan.Blocked(BindingFailure.UNREADABLE)
            neutralisingFiles(files, listed.filter { isCoreOverride(dir, it) && it != configPath }, ::overrideFileKeys)
                ?: return BindingPlan.Blocked(BindingFailure.UNREADABLE)
        }.orEmpty()
        val remaps = remapDir?.let { dir ->
            val listed = files.list(dir, setOf(REMAP_SUFFIX)) ?: return BindingPlan.Blocked(BindingFailure.UNREADABLE)
            neutralisingFiles(files, listed, ::remapFileKeys) ?: return BindingPlan.Blocked(BindingFailure.UNREADABLE)
        }.orEmpty()
        return BindingPlan.Ready(listOf(main) + profiles + overrides + remaps)
    }

    override fun neutralised(plan: BindingPlan.Ready): List<Neutralised> = plan.files.mapNotNull { file ->
        val keys = file.values.filter { (key, value) ->
            value == null || (value == UNBOUND && PLAYER_BIND.matches(key))
        }.keys.toList()
        keys.takeIf { it.isNotEmpty() }?.let { Neutralised(file.path, it) }
    }

    private fun neutralisingFiles(
        files: BindingFiles,
        paths: List<String>,
        keysOf: (Map<String, String>) -> Map<String, String?>
    ): List<FileKeys>? = paths.mapNotNull { path ->
        val text = when (val read = files.read(path)) {
            is ConfigRead.Found -> read.bytes.toString(Charsets.UTF_8)
            ConfigRead.Missing -> return@mapNotNull null
            ConfigRead.Unreadable -> return null
        }
        val keys = keysOf(RetroArchCfg.parse(text)).takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        FileKeys(path, text, keys, MissingFilePolicy.BIND_AFTER_FIRST_EXIT, CONFIG_MODE)
    }

    private fun isCoreOverride(configDir: String, path: String): Boolean {
        val relative = path.removePrefix(configDir.trimEnd('/') + "/")
        return relative != path && relative.count { it == '/' } == 1
    }

    private fun usableDir(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() && it != "default" && it.startsWith("/") }?.trimEnd('/')
}

package com.nendo.argosy.data.emulator

import android.content.Intent
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.libretro.LibretroCoreRegistry
import java.io.File

sealed class ReleaseSource {
    data class GitHub(val repo: String) : ReleaseSource()
    data class Gitea(val baseUrl: String, val repo: String) : ReleaseSource()
    data class GitLab(val baseUrl: String, val projectPath: String) : ReleaseSource()

    /**
     * A project's own site serving its newest release at [latestUrl] in GitHub's release JSON
     * shape, assets carrying `browser_download_url`.
     */
    data class ReleaseFeed(val latestUrl: String) : ReleaseSource()
}

data class EmulatorDef(
    val id: String,
    val packageName: String,
    val displayName: String,
    val supportedPlatforms: Set<String>,
    val launchAction: String = Intent.ACTION_VIEW,
    val launchConfig: LaunchConfig = LaunchConfig.FileUri,
    /**
     * Default method used to dispatch the launch intent. `SHELL` uses `am start`, bypassing
     * caller-side URI permission delegation -- more reliable on scoped storage for emulators that
     * already hold MANAGE_EXTERNAL_STORAGE. Users can override per-platform via the Launch Args
     * modal.
     */
    val defaultLaunchMethod: LaunchMethod = LaunchMethod.INTENT,
    val downloadUrl: String? = null,
    val releaseSource: ReleaseSource? = null,
    val packagePatterns: List<String> = emptyList(),
    /**
     * Set when the emulator draws its own second screen. Its game always opens on the default
     * display, the panel that hosts DS mode, whatever the screen roles or display target say, and
     * the emulator takes the other display for its second screen.
     */
    val drawsBothScreens: Boolean = false
)

data class EmulatorFamily(
    val baseId: String,
    val displayNamePrefix: String,
    val packagePatterns: List<String>,
    val supportedPlatforms: Set<String>,
    val launchAction: String = Intent.ACTION_VIEW,
    val launchConfig: LaunchConfig = LaunchConfig.FileUri,
    val defaultLaunchMethod: LaunchMethod = LaunchMethod.INTENT,
    val downloadUrl: String? = null,
    val drawsBothScreens: Boolean = false
)

/**
 * Polymorphic per-subtype defaults for emulator launch dispatch. Centralized here so call sites can
 * read traits (`defaultIntentFlags`, `isCoreSelectable`, etc.) without re-fanning out a `when` block
 * over the sealed class.
 *
 * Categorical flags:
 *  - [defaultIntentFlags]: intent flags applied to a fresh launch when no user override is set.
 *  - [defaultMimeType]: mime applied to data URI when one is set; `null` means "do not set mime".
 *  - [defaultDataBinding]: ROM binding baked into the default launch (e.g. MelonDualDS needs a
 *     FileProvider data URI even when the ROM rides via extras).
 *  - [isInProcess]: this launch runs inside Argosy (the built-in libretro path) -- no external
 *     intent dispatch, no Launch Args modal.
 *  - [isCoreSelectable]: launches choose a libretro core (RetroArch + BuiltIn). Drives the
 *     core-picker UI in game/platform settings.
 *  - [requiresEmulatorKill]: external emulator that does not accept a fresh-launch intent while
 *     a prior session is still alive (Vita3K). The session tracker must `forceStop` before relaunch.
 *  - [bindingDefaults]: per-launch-config binding labels for the Launch Args modal.
 */
sealed class LaunchConfig {

    protected abstract val defaultIntentFlags: Int

    /**
     * The flags a fresh launch actually carries, which is what the Launch Args editor shows as the
     * default and what [GameLauncher] sends when the user has set no override. A subtype whose
     * flags depend on the emulator's launch action overrides this rather than the val.
     */
    open fun defaultIntentFlags(emulator: EmulatorDef): Int = defaultIntentFlags

    open val defaultMimeType: String? get() = null

    open val defaultDataBinding: RomBindingFormat? get() = null

    open val isInProcess: Boolean get() = false

    open val isCoreSelectable: Boolean get() = false

    open val requiresEmulatorKill: Boolean get() = false

    abstract fun bindingDefaults(emulator: EmulatorDef): BindingDefaults

    object FileUri : LaunchConfig() {
        override val defaultIntentFlags: Int =
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TASK or
                Intent.FLAG_GRANT_READ_URI_PERMISSION

        override val defaultMimeType: String = "application/octet-stream"

        override fun bindingDefaults(emulator: EmulatorDef): BindingDefaults = BindingDefaults(
            data = "FileProvider URI",
            extras = "None",
            clipData = "FileProvider URI"
        )
    }

    data class FilePathExtra(
        val extraKeys: List<String> = listOf("ROM", "rom", "romPath")
    ) : LaunchConfig() {
        override val defaultIntentFlags: Int =
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK

        override fun bindingDefaults(emulator: EmulatorDef): BindingDefaults = BindingDefaults(
            data = "None",
            extras = "Absolute path (${extraKeys.joinToString()})",
            clipData = "None"
        )
    }

    data class RetroArch(
        val activityClass: String = "com.retroarch.browser.retroactivity.RetroActivityFuture"
    ) : LaunchConfig() {
        override val defaultIntentFlags: Int =
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TASK or
                Intent.FLAG_ACTIVITY_NO_HISTORY

        override val isCoreSelectable: Boolean = true

        override fun bindingDefaults(emulator: EmulatorDef): BindingDefaults = BindingDefaults(
            data = "None",
            extras = "Absolute path (ROM)",
            clipData = "None"
        )
    }

    data class Custom(
        val activityClass: String? = null,
        val intentExtras: Map<String, ExtraValue> = emptyMap(),
        val mimeTypeOverride: String? = null,
        val useAbsolutePath: Boolean = false,
        val useFileUri: Boolean = false,
        val useShellLaunch: Boolean = false,
        // Bake a data-URI binding into the default launch command. Equivalent
        // to a user-set Launch Args data-binding override for this emulator,
        // applied when no per-(platform, emulator) override exists. Needed for
        // emulators (e.g. MelonDualDS) that require Intent.setData() with a
        // FileProvider URI alongside their custom action+extras.
        override val defaultDataBinding: RomBindingFormat? = null,
        /**
         * With [RomBindingFormat.DOCUMENT_URI], names the ROM through a document tree rooted at its
         * own folder, for an emulator that reads its ROMs through a folder grant the user gave it.
         */
        val documentInRomFolderTree: Boolean = false
    ) : LaunchConfig() {
        override val defaultIntentFlags: Int =
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TASK or
                Intent.FLAG_GRANT_READ_URI_PERMISSION

        /**
         * A ROM that rides on the intent's data URI hands the emulator a grant and leaves it in
         * recents; one that rides on extras is launched as a one-shot instead.
         */
        override fun defaultIntentFlags(emulator: EmulatorDef): Int =
            if (emulator.launchAction == Intent.ACTION_VIEW) {
                defaultIntentFlags
            } else {
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK or
                    Intent.FLAG_ACTIVITY_NO_HISTORY
            }

        override val defaultMimeType: String
            get() = mimeTypeOverride ?: "application/octet-stream"

        override fun bindingDefaults(emulator: EmulatorDef): BindingDefaults {
            val action = emulator.launchAction
            return when {
                useFileUri && action == Intent.ACTION_VIEW -> BindingDefaults(
                    data = "Absolute path (shell)",
                    extras = "None",
                    clipData = "None"
                )
                useShellLaunch && action == Intent.ACTION_VIEW -> BindingDefaults(
                    data = "FileProvider URI (shell)",
                    extras = "None",
                    clipData = "None"
                )
                action == Intent.ACTION_VIEW && defaultDataBinding == RomBindingFormat.ABSOLUTE_PATH -> BindingDefaults(
                    data = "Absolute path",
                    extras = "None",
                    clipData = "None"
                )
                action == Intent.ACTION_VIEW && defaultDataBinding == RomBindingFormat.DOCUMENT_URI -> BindingDefaults(
                    data = "Document URI (SAF)",
                    extras = "None",
                    clipData = "None"
                )
                action == Intent.ACTION_VIEW -> BindingDefaults(
                    data = "FileProvider URI",
                    extras = "None",
                    clipData = "FileProvider URI"
                )
                else -> {
                    val hasDocUri = intentExtras.values.any { it is ExtraValue.DocumentUri }
                    val hasFileUri = intentExtras.values.any { it is ExtraValue.FileUri }
                    val hasFileUriString = intentExtras.values.any { it is ExtraValue.FileUriString }
                    val hasPathFromBuild = intentExtras.values.any { it is ExtraValue.PathFromBuild }
                    val hasPathOrTitle = intentExtras.values.any { it is ExtraValue.PathOrInstalledTitle }
                    val hasFilePath = intentExtras.values.any { it is ExtraValue.FilePath }
                    val hasAbsPath = useAbsolutePath

                    val extrasLabel = when {
                        hasDocUri -> "Document URI (SAF)"
                        hasFileUri -> "FileProvider URI"
                        hasFileUriString -> "FileProvider URI (string)"
                        hasPathFromBuild -> "Absolute path (FileProvider URI on older builds)"
                        hasPathOrTitle -> "Absolute path (title id for installed packages)"
                        hasFilePath || hasAbsPath -> "Absolute path"
                        else -> "None"
                    }
                    val extraKeys = intentExtras.entries
                        .filter {
                            it.value is ExtraValue.FilePath ||
                                it.value is ExtraValue.FileUri ||
                                it.value is ExtraValue.FileUriString ||
                                it.value is ExtraValue.PathFromBuild ||
                                it.value is ExtraValue.PathOrInstalledTitle ||
                                it.value is ExtraValue.DocumentUri
                        }
                        .map { it.key }
                    val extrasWithKeys = if (extraKeys.isNotEmpty()) {
                        "$extrasLabel (${extraKeys.joinToString()})"
                    } else if (hasAbsPath) {
                        "$extrasLabel (path/file/filePath)"
                    } else {
                        extrasLabel
                    }

                    val clipLabel = when {
                        hasDocUri -> "Document URI"
                        hasFileUri -> "FileProvider URI"
                        else -> "None"
                    }

                    BindingDefaults(
                        data = "None",
                        extras = extrasWithKeys,
                        clipData = clipLabel
                    )
                }
            }
        }
    }

    data class CustomScheme(
        val scheme: String,
        val authority: String,
        val pathPrefix: String = ""
    ) : LaunchConfig() {
        override val defaultIntentFlags: Int =
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TASK or
                Intent.FLAG_ACTIVITY_NO_HISTORY

        override fun bindingDefaults(emulator: EmulatorDef): BindingDefaults = BindingDefaults(
            data = "$scheme:// scheme URI",
            extras = "None",
            clipData = "None",
            dataLocked = true
        )
    }

    data class Vita3K(
        val activityClass: String = "org.vita3k.emulator.Emulator"
    ) : LaunchConfig() {
        override val defaultIntentFlags: Int =
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TASK or
                Intent.FLAG_ACTIVITY_NO_HISTORY

        override val requiresEmulatorKill: Boolean = true

        override fun bindingDefaults(emulator: EmulatorDef): BindingDefaults = BindingDefaults(
            data = "None",
            extras = "Title ID (AppStartParameters)",
            clipData = "None",
            extrasLocked = true
        )
    }

    data class Peanuts(
        val activityClass: String = PeanutsNative.LAUNCH_ACTIVITY,
        val titleIdExtra: String = PeanutsNative.EXTRA_TITLE_ID,
        val gameExtra: String = PeanutsNative.EXTRA_GAME
    ) : LaunchConfig() {
        override val defaultIntentFlags: Int =
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK

        override fun bindingDefaults(emulator: EmulatorDef): BindingDefaults = BindingDefaults(
            data = "None",
            extras = "Title ID ($titleIdExtra) or game path ($gameExtra)",
            clipData = "None",
            dataLocked = true,
            extrasLocked = true
        )
    }

    object BuiltIn : LaunchConfig() {
        override val defaultIntentFlags: Int = Intent.FLAG_ACTIVITY_NEW_TASK

        override val isInProcess: Boolean = true

        override val isCoreSelectable: Boolean = true

        override fun bindingDefaults(emulator: EmulatorDef): BindingDefaults = BindingDefaults(
            data = "N/A (in-process)",
            extras = "N/A (in-process)",
            clipData = "N/A (in-process)"
        )
    }

    object ScummVM : LaunchConfig() {
        override val defaultIntentFlags: Int =
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK

        override fun bindingDefaults(emulator: EmulatorDef): BindingDefaults = BindingDefaults(
            data = "scummvm: game ID",
            extras = "None",
            clipData = "None",
            dataLocked = true
        )
    }
}

/**
 * Per-launch-config UI labels for the Launch Args modal default-row text. Lives in `data/emulator/`
 * because each [LaunchConfig] subtype owns its own labels (avoids a separate `when` in UI code).
 */
data class BindingDefaults(
    val data: String,
    val extras: String,
    val clipData: String,
    val dataLocked: Boolean = false,
    val extrasLocked: Boolean = false
)

sealed class ExtraValue {
    object FilePath : ExtraValue()
    object FileUri : ExtraValue()
    object FileUriString : ExtraValue()
    object DocumentUri : ExtraValue()
    object Platform : ExtraValue()
    data class Literal(val value: String) : ExtraValue()
    data class BooleanLiteral(val value: Boolean) : ExtraValue()

    /**
     * A ROM path extra that is the plain absolute path when the installed build number is at least
     * [minBuild], and a FileProvider URI string below it or when the build cannot be read.
     */
    data class PathFromBuild(val minBuild: Int) : ExtraValue()

    /**
     * The ROM's absolute path. A PSN package (a .pkg, or a folder holding one) whose game has a
     * title id is sent as that title id under [titleIdKey] instead, naming the game the emulator
     * installed from the package.
     */
    data class PathOrInstalledTitle(val titleIdKey: String) : ExtraValue()
}

private val BUILD_NUMBER = Regex("""^\d+\.\d+-(\d+)""")

private const val PSN_PACKAGE_EXTENSION = "pkg"

internal fun isPsnPackage(romFile: File): Boolean =
    romFile.extension.equals(PSN_PACKAGE_EXTENSION, ignoreCase = true) ||
        (romFile.isDirectory && romFile.listFiles()?.any { it.extension.equals(PSN_PACKAGE_EXTENSION, ignoreCase = true) } == true)

internal fun pathOrInstalledTitle(
    key: String,
    extra: ExtraValue.PathOrInstalledTitle,
    romFile: File,
    titleId: String?
): ResolvedExtra.StringExtra {
    val installedTitle = titleId?.trim()?.takeIf { it.isNotEmpty() && isPsnPackage(romFile) }
    return if (installedTitle != null) {
        ResolvedExtra.StringExtra(extra.titleIdKey, installedTitle)
    } else {
        ResolvedExtra.StringExtra(key, romFile.absolutePath)
    }
}

fun buildNumberOf(versionName: String?): Int? =
    versionName?.let { BUILD_NUMBER.find(it)?.groupValues?.get(1)?.toIntOrNull() }

const val DUCKSTATION_PLAIN_PATH_MIN_BUILD = 10_000

data class RetroArchCore(
    val id: String,
    val displayName: String
)

data class ExtensionOption(
    val extension: String,
    val label: String
)

@Deprecated("Use LaunchConfig instead", ReplaceWith("LaunchConfig"))
enum class LaunchType {
    FILE_URI,
    FILE_PATH_EXTRA,
    RETROARCH_CORE
}

object EmulatorRegistry {

    const val BUILTIN_PACKAGE = "argosy.builtin.libretro"
    const val BUILTIN_ID = "argosy"
    const val JOEY64_ID = "joey64"
    const val SUPER_ZSNES_ID = "super_zsnes"

    /** Id older builds sent for the built-in emulator; server rows written by them still carry it. */
    const val LEGACY_BUILTIN_ID = "builtin"

    private fun pizzaBoyLaunch(packageName: String) = LaunchConfig.Custom(
        activityClass = "$packageName.MainActivity",
        intentExtras = mapOf("rom_uri" to ExtraValue.FileUriString)
    )

    private val builtinEmulator = EmulatorDef(
        id = BUILTIN_ID,
        packageName = BUILTIN_PACKAGE,
        displayName = "Built-in",
        supportedPlatforms = LibretroCoreRegistry.getSupportedPlatforms(),
        launchConfig = LaunchConfig.BuiltIn
    )

    private val emulators = listOf(
        builtinEmulator,
        EmulatorDef(
            id = "retroarch",
            packageName = "com.retroarch",
            displayName = "RetroArch",
            supportedPlatforms = setOf(
                "nes", "fds", "snes", "n64", "gc", "wii", "gb", "gbc", "gba", "nds", "3ds",
                "genesis", "sms", "sg1000", "gg", "scd", "32x",
                "psx", "psp", "saturn", "dreamcast",
                "ps2", "ps3", "vita", "wiiu", "xbox360",
                "tg16", "tgcd", "pcfx", "3do",
                "atari2600", "atari5200", "atari7800", "atari8bit", "lynx", "jaguar",
                "ngp", "ngpc", "neogeo", "neogeocd",
                "msx", "msx2", "coleco",
                "wonderswan", "wsc", "pokemini", "gameandwatch",
                "arcade", "fbneo", "mame", "cps1", "cps2", "cps3", "model2", "model3", "supergrafx",
                "naomi", "atomiswave", "cannonball",
                "c64", "c128", "plus4", "cpet", "vic20", "amiga", "dos", "windows", "win3x", "win9x", "zx", "pc9800",
                "pc8800", "amstradcpc", "pico8", "scummvm", "appleii", "mac", "enterprise",
                "ti83", "j2me", "intellivision", "megaduck", "cdi"
            ),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.RetroArch(),
            downloadUrl = "https://www.retroarch.com/?page=platforms"
        ),
        EmulatorDef(
            id = "retroarch_64",
            packageName = "com.retroarch.aarch64",
            displayName = "RetroArch (64-bit)",
            supportedPlatforms = setOf(
                "nes", "fds", "snes", "n64", "gc", "wii", "gb", "gbc", "gba", "nds", "3ds",
                "genesis", "sms", "sg1000", "gg", "scd", "32x",
                "psx", "psp", "saturn", "dreamcast",
                "ps2", "ps3", "vita", "wiiu", "xbox360",
                "tg16", "tgcd", "pcfx", "3do",
                "atari2600", "atari5200", "atari7800", "atari8bit", "lynx", "jaguar",
                "ngp", "ngpc", "neogeo", "neogeocd",
                "msx", "msx2", "coleco",
                "wonderswan", "wsc", "pokemini", "gameandwatch",
                "arcade", "fbneo", "mame", "cps1", "cps2", "cps3", "model2", "model3", "supergrafx",
                "naomi", "atomiswave", "cannonball",
                "c64", "c128", "plus4", "cpet", "vic20", "amiga", "dos", "windows", "win3x", "win9x", "zx", "pc9800",
                "pc8800", "amstradcpc", "pico8", "scummvm", "appleii", "mac", "enterprise",
                "ti83", "j2me", "intellivision", "megaduck", "cdi"
            ),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.RetroArch(),
            downloadUrl = "https://www.retroarch.com/?page=platforms"
        ),
        EmulatorDef(
            id = "retroarch_32",
            packageName = "com.retroarch.ra32",
            displayName = "RetroArch (32-bit)",
            supportedPlatforms = setOf(
                "nes", "fds", "snes", "n64", "gc", "wii", "gb", "gbc", "gba", "nds", "3ds",
                "genesis", "sms", "sg1000", "gg", "scd", "32x",
                "psx", "psp", "saturn", "dreamcast",
                "tg16", "tgcd", "pcfx", "3do",
                "atari2600", "atari5200", "atari7800", "atari8bit", "lynx", "jaguar",
                "ngp", "ngpc", "neogeo", "neogeocd",
                "msx", "msx2", "coleco",
                "wonderswan", "wsc", "pokemini", "gameandwatch",
                "arcade", "fbneo", "mame", "cps1", "cps2", "cps3", "model2", "model3", "supergrafx",
                "naomi", "atomiswave", "cannonball",
                "c64", "c128", "plus4", "cpet", "vic20", "amiga", "dos", "windows", "win3x", "win9x", "zx", "pc9800",
                "pc8800", "amstradcpc", "pico8", "scummvm", "appleii", "mac", "enterprise",
                "ti83", "j2me", "intellivision", "megaduck", "cdi"
            ),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.RetroArch(),
            downloadUrl = "https://www.retroarch.com/?page=platforms"
        ),

        EmulatorDef(
            id = "mupen64plus_fz",
            packageName = "org.mupen64plusae.v3.fzurita",
            displayName = "Mupen64Plus FZ",
            supportedPlatforms = setOf("n64"),
            launchAction = Intent.ACTION_VIEW,
            launchConfig = LaunchConfig.Custom(
                activityClass = "paulscode.android.mupen64plusae.SplashActivity"
            ),
            downloadUrl = "https://play.google.com/store/apps/details?id=org.mupen64plusae.v3.fzurita"
        ),
        EmulatorDef(
            id = "mupen64plus_fz_pro",
            packageName = "org.mupen64plusae.v3.fzurita.pro",
            displayName = "M64Plus FZ Pro",
            supportedPlatforms = setOf("n64"),
            launchAction = Intent.ACTION_VIEW,
            launchConfig = LaunchConfig.Custom(
                activityClass = "paulscode.android.mupen64plusae.SplashActivity"
            ),
            downloadUrl = "https://play.google.com/store/apps/details?id=org.mupen64plusae.v3.fzurita.pro"
        ),
        EmulatorDef(
            id = "m64pro_fzx_plus",
            packageName = "com.m64.fx.plus.emulate",
            displayName = "M64Pro FZX Plus+",
            supportedPlatforms = setOf("n64"),
            launchAction = Intent.ACTION_VIEW,
            launchConfig = LaunchConfig.Custom(
                activityClass = "paulscode.android.mupen64plusae.SplashActivity"
            ),
            downloadUrl = "https://play.google.com/store/apps/details?id=com.m64.fx.plus.emulate"
        ),
        EmulatorDef(
            id = JOEY64_ID,
            packageName = "com.joeysretro.joey64",
            displayName = "Joey64",
            supportedPlatforms = setOf("n64"),
            launchAction = Intent.ACTION_VIEW,
            launchConfig = LaunchConfig.FileUri,
            downloadUrl = "https://github.com/JoeysRetroHandhelds/Joey64/releases",
            releaseSource = ReleaseSource.GitHub("JoeysRetroHandhelds/Joey64")
        ),
        EmulatorDef(
            id = "picpic",
            packageName = "com.sa_moo_rai.picpic",
            displayName = "PicPic",
            supportedPlatforms = setOf("pico8"),
            launchAction = Intent.ACTION_VIEW,
            launchConfig = LaunchConfig.Custom(
                activityClass = "com.sa_moo_rai.picpic.MainActivity"
            ),
            downloadUrl = "https://play.google.com/store/apps/details?id=com.sa_moo_rai.picpic"
        ),
        EmulatorDef(
            id = "pico8_android",
            packageName = "io.wip.pico8",
            displayName = "PICO-8 for Android",
            supportedPlatforms = setOf("pico8"),
            launchAction = Intent.ACTION_VIEW,
            launchConfig = LaunchConfig.Custom(
                activityClass = "com.godot.game.GodotAppLauncher",
                defaultDataBinding = RomBindingFormat.ABSOLUTE_PATH
            ),
            downloadUrl = "https://github.com/Macs75/pico8-android/releases",
            releaseSource = ReleaseSource.GitHub("Macs75/pico8-android")
        ),

        EmulatorDef(
            id = "cemu",
            packageName = "info.cemu.cemu",
            displayName = "Cemu",
            supportedPlatforms = setOf("wiiu"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "info.cemu.cemu.emulation.EmulationActivity"
            ),
            downloadUrl = "https://github.com/SSimco/Cemu/releases",
            releaseSource = ReleaseSource.GitHub("SSimco/Cemu"),
            drawsBothScreens = true
        ),
        // NOTE: Dual-screen fork uses same package name as official Cemu - only one can be installed
        EmulatorDef(
            id = "cemu_dualscreen",
            packageName = "info.cemu.cemu",
            displayName = "Cemu (Dual Screen)",
            supportedPlatforms = setOf("wiiu"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "info.cemu.cemu.emulation.EmulationActivity"
            ),
            downloadUrl = "https://github.com/SapphireRhodonite/Cemu/releases",
            releaseSource = ReleaseSource.GitHub("SapphireRhodonite/Cemu"),
            drawsBothScreens = true
        ),
        // NOTE: Original Citra is discontinued - use Azahar or Borked3DS instead
        EmulatorDef(
            id = "citra",
            packageName = "org.citra.citra_emu",
            displayName = "Citra",
            supportedPlatforms = setOf("3ds"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "org.citra.citra_emu.activities.EmulationActivity",
                intentExtras = mapOf("SelectedGame" to ExtraValue.FilePath)
            )
        ),
        EmulatorDef(
            id = "citra_mmj",
            packageName = "org.citra.emu",
            displayName = "Citra MMJ",
            supportedPlatforms = setOf("3ds"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "org.citra.emu.ui.EmulationActivity",
                intentExtras = mapOf("GamePath" to ExtraValue.FilePath)
            ),
            downloadUrl = "https://github.com/weihuoya/citra/releases",
            releaseSource = ReleaseSource.GitHub("weihuoya/citra")
        ),
        // NOTE: Azahar vanilla APK changed package from io.github.lime3ds.android
        // to org.azahar_emu.azahar. Play Store variant may keep old package.
        // Uses Citra's internal namespace for activities.
        EmulatorDef(
            id = "azahar",
            packageName = "org.azahar_emu.azahar",
            displayName = "Azahar",
            supportedPlatforms = setOf("3ds"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "org.citra.citra_emu.activities.EmulationActivity",
                intentExtras = mapOf("SelectedGame" to ExtraValue.FilePath)
            ),
            defaultLaunchMethod = LaunchMethod.SHELL,
            downloadUrl = "https://github.com/azahar-emu/azahar/releases",
            releaseSource = ReleaseSource.GitHub("azahar-emu/azahar"),
            drawsBothScreens = true
        ),
        EmulatorDef(
            id = "borked3ds",
            packageName = "io.github.borked3ds.android",
            displayName = "Borked3DS",
            supportedPlatforms = setOf("3ds"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "io.github.borked3ds.android.activities.EmulationActivity"
            ),
            downloadUrl = "https://github.com/Borked3DS/Borked3DS/releases",
            releaseSource = ReleaseSource.GitHub("Borked3DS/Borked3DS")
        ),
        EmulatorDef(
            id = "yuzu",
            packageName = "org.yuzu.yuzu_emu",
            displayName = "Yuzu",
            supportedPlatforms = setOf("switch"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "org.yuzu.yuzu_emu.activities.EmulationActivity",
            )
        ),
        EmulatorDef(
            id = "ryujinx",
            packageName = "org.ryujinx.android",
            displayName = "Ryujinx",
            supportedPlatforms = setOf("switch")
        ),
        EmulatorDef(
            id = "skyline",
            packageName = "skyline.emu",
            displayName = "Skyline",
            supportedPlatforms = setOf("switch")
        ),
        EmulatorDef(
            id = "eden",
            packageName = "dev.eden.eden_emulator",
            displayName = "Eden",
            supportedPlatforms = setOf("switch"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "org.yuzu.yuzu_emu.activities.EmulationActivity",
            ),
            defaultLaunchMethod = LaunchMethod.SHELL,
            downloadUrl = "https://git.eden-emu.dev/eden-emu/eden/releases",
            releaseSource = ReleaseSource.Gitea("https://git.eden-emu.dev", "eden-emu/eden")
        ),
        EmulatorDef(
            id = "eden_nx2",
            packageName = "dev.eden.nx2",
            displayName = "Eden NX2",
            supportedPlatforms = setOf("switch2"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "org.yuzu.yuzu_emu.activities.EmulationActivity",
            ),
            defaultLaunchMethod = LaunchMethod.SHELL,
            downloadUrl = "https://github.com/JaviiDeveloper/eden-nx2-android/releases",
            releaseSource = ReleaseSource.GitHub("JaviiDeveloper/eden-nx2-android")
        ),
        EmulatorDef(
            id = BananaNative.EMULATOR_ID,
            packageName = BananaNative.PACKAGE,
            displayName = "Banana Native",
            supportedPlatforms = setOf(BananaNative.PLATFORM_SLUG),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.Custom(
                activityClass = BananaNative.LAUNCH_ACTIVITY,
                intentExtras = mapOf(BananaNative.EXTRA_GAME to ExtraValue.FilePath)
            ),
            downloadUrl = "https://git.eden-emu.dev/Wick3dPhant0m/BananaNative/releases",
            releaseSource = ReleaseSource.Gitea("https://git.eden-emu.dev", "Wick3dPhant0m/BananaNative")
        ),
        EmulatorDef(
            id = "eden_duo",
            packageName = "dev.igawa6.edenduo",
            displayName = "Eden Duo",
            supportedPlatforms = setOf("switch"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "org.yuzu.yuzu_emu.activities.EmulationActivity",
            ),
            defaultLaunchMethod = LaunchMethod.SHELL,
            downloadUrl = "https://github.com/igawa6/eden-duo/releases",
            releaseSource = ReleaseSource.GitHub("igawa6/eden-duo")
        ),
        EmulatorDef(
            id = PeanutsNative.EMULATOR_ID,
            packageName = PeanutsNative.PACKAGE,
            displayName = "Peanuts Native",
            supportedPlatforms = setOf(PeanutsNative.PLATFORM_SLUG),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.Peanuts(),
            downloadUrl = "https://github.com/igawa6/peanuts-native/releases",
            releaseSource = ReleaseSource.GitHub("igawa6/peanuts-native"),
            drawsBothScreens = true
        ),
        EmulatorDef(
            id = "lemon",
            packageName = "dev.lemon.lemon_emulator",
            displayName = "Lemon",
            supportedPlatforms = setOf("switch"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "dev.lemon.lemon_emu.activities.EmulationActivity",
            ),
            defaultLaunchMethod = LaunchMethod.SHELL,
            downloadUrl = "https://git.lemon-emu.org/lemon/Lemon-Project/releases",
            releaseSource = ReleaseSource.Gitea("https://git.lemon-emu.org", "lemon/Lemon-Project")
        ),
        EmulatorDef(
            id = "strato",
            packageName = "org.stratoemu.strato",
            displayName = "Strato",
            supportedPlatforms = setOf("switch")
        ),
        EmulatorDef(
            id = "citron",
            packageName = "org.citron.emu",
            displayName = "Citron",
            supportedPlatforms = setOf("switch"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "org.citron.citron_emu.activities.EmulationActivity",
            )
        ),
        // NOTE: Kenji-NX is an active fork of Ryujinx for Android
        EmulatorDef(
            id = "kenjinx",
            packageName = "org.kenjinx.android",
            displayName = "Kenji-NX",
            supportedPlatforms = setOf("switch"),
            downloadUrl = "https://git.ryujinx.app/kenji-nx/android/-/releases",
            releaseSource = ReleaseSource.GitLab("https://git.ryujinx.app", "kenji-nx/android")
        ),
        EmulatorDef(
            id = "sudachi",
            packageName = "org.sudachi.sudachi_emu",
            displayName = "Sudachi",
            supportedPlatforms = setOf("switch"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "org.sudachi.sudachi_emu.activities.EmulationActivity",
            )
        ),
        EmulatorDef(
            id = "drastic",
            packageName = "com.dsemu.drastic",
            displayName = "DraStic",
            supportedPlatforms = setOf("nds"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "com.dsemu.drastic.DraSticActivity",
                useShellLaunch = true,
                useFileUri = true
            ),
            downloadUrl = "https://play.google.com/store/apps/details?id=com.dsemu.drastic"
        ),
        EmulatorDef(
            id = "melonds",
            packageName = "me.magnum.melonds",
            displayName = "melonDS",
            supportedPlatforms = setOf("nds"),
            launchAction = "me.magnum.melonds.LAUNCH_ROM",
            launchConfig = LaunchConfig.Custom(
                activityClass = "me.magnum.melonds.ui.emulator.EmulatorActivity",
                intentExtras = mapOf("uri" to ExtraValue.FileUri),
                defaultDataBinding = RomBindingFormat.FILE_PROVIDER
            ),
            downloadUrl = "https://github.com/rafaelvcaetano/melonDS-android/releases/tag/nightly-release",
            releaseSource = ReleaseSource.GitHub("rafaelvcaetano/melonDS-android")
        ),
        EmulatorDef(
            id = "melondualds",
            packageName = "me.magnum.melondualds",
            displayName = "MelonDualDS",
            supportedPlatforms = setOf("nds"),
            launchAction = "me.magnum.melondualds.LAUNCH_ROM",
            launchConfig = LaunchConfig.Custom(
                activityClass = "me.magnum.melonds.ui.emulator.EmulatorActivity",
                intentExtras = mapOf("uri" to ExtraValue.FileUri),
                defaultDataBinding = RomBindingFormat.FILE_PROVIDER
            ),
            downloadUrl = "https://github.com/SapphireRhodonite/melonDS-android/releases",
            releaseSource = ReleaseSource.GitHub("SapphireRhodonite/melonDS-android"),
            drawsBothScreens = true
        ),
        EmulatorDef(
            id = "seedlessds",
            packageName = "com.seedlessds.app",
            displayName = "SeedlessDS",
            supportedPlatforms = setOf("nds"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "com.seedlessds.app.LaunchGame",
                intentExtras = mapOf("rom_path" to ExtraValue.FilePath)
            ),
            downloadUrl = "https://github.com/SapphireRhodonite/SeedlessDS/releases",
            releaseSource = ReleaseSource.GitHub("SapphireRhodonite/SeedlessDS")
        ),
        EmulatorDef(
            id = "pokedaisy",
            packageName = "com.pokedaisy.app",
            displayName = "PokeDaisy",
            supportedPlatforms = setOf("gb", "gbc", "gba", "nds", "3ds"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.Custom(
                activityClass = "com.pokedaisy.app.LaunchActivity",
                intentExtras = mapOf("rom" to ExtraValue.FilePath)
            ),
            downloadUrl = "https://pokedaisy.com/releases/",
            releaseSource = ReleaseSource.ReleaseFeed("https://pokedaisy.com/api/releases/v1/latest.json"),
            drawsBothScreens = true
        ),
        EmulatorDef(
            id = "pizza_boy_gba",
            packageName = "it.dbtecno.pizzaboygba",
            displayName = "Pizza Boy GBA",
            supportedPlatforms = setOf("gba"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = pizzaBoyLaunch("it.dbtecno.pizzaboygba"),
            downloadUrl = "https://play.google.com/store/apps/details?id=it.dbtecno.pizzaboygba"
        ),
        EmulatorDef(
            id = "pizza_boy_ds",
            packageName = "com.pizzaemulators.pbds",
            displayName = "Pizza Boy Double Slice",
            supportedPlatforms = setOf("nds"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = pizzaBoyLaunch("com.pizzaemulators.pbds"),
            downloadUrl = "https://play.google.com/store/apps/details?id=com.pizzaemulators.pbds"
        ),
        EmulatorDef(
            id = "pizza_boy_gb",
            packageName = "it.dbtecno.pizzaboy",
            displayName = "Pizza Boy GB",
            supportedPlatforms = setOf("gb", "gbc"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = pizzaBoyLaunch("it.dbtecno.pizzaboy"),
            downloadUrl = "https://play.google.com/store/apps/details?id=it.dbtecno.pizzaboy"
        ),
        EmulatorDef(
            id = "pizza_boy_gba_pro",
            packageName = "it.dbtecno.pizzaboygbapro",
            displayName = "Pizza Boy GBA Pro",
            supportedPlatforms = setOf("gba"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = pizzaBoyLaunch("it.dbtecno.pizzaboygbapro"),
            downloadUrl = "https://play.google.com/store/apps/details?id=it.dbtecno.pizzaboygbapro"
        ),
        EmulatorDef(
            id = "pizza_boy_gb_pro",
            packageName = "it.dbtecno.pizzaboypro",
            displayName = "Pizza Boy GB Pro",
            supportedPlatforms = setOf("gb", "gbc"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = pizzaBoyLaunch("it.dbtecno.pizzaboypro"),
            downloadUrl = "https://play.google.com/store/apps/details?id=it.dbtecno.pizzaboypro"
        ),
        EmulatorDef(
            id = "linkboy",
            packageName = "com.pixelrespawn.linkboy",
            displayName = "LinkBoy",
            supportedPlatforms = setOf("gb", "gbc", "gba"),
            launchConfig = LaunchConfig.CustomScheme(
                scheme = "linkboy",
                authority = "emulator"
            ),
            downloadUrl = "https://play.google.com/store/apps/details?id=com.pixelrespawn.linkboy"
        ),
        EmulatorDef(
            id = SUPER_ZSNES_ID,
            packageName = "com.zsnes.superzsnes",
            displayName = "SUPER ZSNES",
            supportedPlatforms = setOf("snes", "sfc"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "com.unity3d.player.UnityPlayerActivity",
                defaultDataBinding = RomBindingFormat.DOCUMENT_URI,
                documentInRomFolderTree = true
            ),
            downloadUrl = "https://play.google.com/store/apps/details?id=com.zsnes.superzsnes"
        ),

        // NOTE: Lemuroid does NOT support intent launching from external apps
        // https://github.com/Swordfish90/Lemuroid/issues/803

        EmulatorDef(
            id = "duckstation",
            packageName = "com.github.stenzek.duckstation",
            displayName = "DuckStation",
            supportedPlatforms = setOf("psx"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.Custom(
                activityClass = "com.github.stenzek.duckstation.EmulationActivity",
                intentExtras = mapOf(
                    "bootPath" to ExtraValue.PathFromBuild(DUCKSTATION_PLAIN_PATH_MIN_BUILD),
                    "resumeState" to ExtraValue.BooleanLiteral(false)
                )
            ),
            downloadUrl = "https://play.google.com/store/apps/details?id=com.github.stenzek.duckstation"
        ),
        EmulatorDef(
            id = "armsx1",
            packageName = "com.nanodata.armsx",
            displayName = "ARMSX1",
            supportedPlatforms = setOf("psx"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.Custom(
                activityClass = "com.armsx2.BootSplashActivity",
                intentExtras = mapOf("path" to ExtraValue.FilePath)
            ),
            downloadUrl = "https://github.com/ARMSX2/ARMSX1/releases",
            releaseSource = ReleaseSource.GitHub("ARMSX2/ARMSX1")
        ),
        EmulatorDef(
            id = "nethersx2",
            packageName = "xyz.aethersx2.android",
            displayName = "NetherSX2",
            supportedPlatforms = setOf("ps2"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.Custom(
                activityClass = "xyz.aethersx2.android.EmulationActivity",
                intentExtras = mapOf("bootPath" to ExtraValue.FileUriString)
            ),
            downloadUrl = "https://github.com/Trixarian/NetherSX2-patch/releases",
            releaseSource = ReleaseSource.GitHub("Trixarian/NetherSX2-patch")
        ),
        // AetherSX2 is discontinued - shares package with NetherSX2, kept for detection
        EmulatorDef(
            id = "aethersx2",
            packageName = "xyz.aethersx2.android",
            displayName = "AetherSX2",
            supportedPlatforms = setOf("ps2"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.Custom(
                activityClass = "xyz.aethersx2.android.EmulationActivity",
                intentExtras = mapOf("bootPath" to ExtraValue.FileUriString)
            )
        ),
        EmulatorDef(
            id = "armsx2_refresh",
            packageName = "com.armsx2",
            displayName = "ARMSX2",
            supportedPlatforms = setOf("ps2"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "com.armsx2.MainActivity"
            ),
            defaultLaunchMethod = LaunchMethod.SHELL,
            downloadUrl = "https://github.com/ARMSX2/ARMSX2/releases",
            releaseSource = ReleaseSource.GitHub("ARMSX2/ARMSX2")
        ),
        EmulatorDef(
            id = "armsx2",
            packageName = "come.nanodata.armsx2",
            displayName = "ARMSX2 (Play Store)",
            supportedPlatforms = setOf("ps2"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "kr.co.iefriends.pcsx2.activities.MainActivity"
            ),
            defaultLaunchMethod = LaunchMethod.SHELL,
            downloadUrl = "https://github.com/ARMSX2/ARMSX2/releases"
        ),
        EmulatorDef(
            id = "pcsx2",
            packageName = "net.pcsx2.emulator",
            displayName = "PCSX2",
            supportedPlatforms = setOf("ps2"),
            downloadUrl = "https://github.com/PCSX2/pcsx2/releases",
            releaseSource = ReleaseSource.GitHub("PCSX2/pcsx2")
        ),
        EmulatorDef(
            id = "psx2",
            packageName = "com.izzy2lost.psx2",
            displayName = "PSX2",
            supportedPlatforms = setOf("ps2"),
            downloadUrl = "https://github.com/izzy2lost/PSX2/releases",
            releaseSource = ReleaseSource.GitHub("izzy2lost/PSX2")
        ),
        EmulatorDef(
            id = "ppsspp",
            packageName = "org.ppsspp.ppsspp",
            displayName = "PPSSPP",
            supportedPlatforms = setOf("psp"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "org.ppsspp.ppsspp.PpssppActivity",
            ),
            defaultLaunchMethod = LaunchMethod.SHELL,
            downloadUrl = "https://play.google.com/store/apps/details?id=org.ppsspp.ppsspp"
        ),
        EmulatorDef(
            id = "ppsspp_gold",
            packageName = "org.ppsspp.ppssppgold",
            displayName = "PPSSPP Gold",
            supportedPlatforms = setOf("psp"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "org.ppsspp.ppsspp.PpssppActivity",
            ),
            defaultLaunchMethod = LaunchMethod.SHELL,
            downloadUrl = "https://play.google.com/store/apps/details?id=org.ppsspp.ppssppgold"
        ),
        EmulatorDef(
            id = "ppsspp_legacy",
            packageName = "org.ppsspp.ppsspplegacy",
            displayName = "PPSSPP Legacy",
            supportedPlatforms = setOf("psp"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "org.ppsspp.ppsspp.PpssppActivity",
            ),
            defaultLaunchMethod = LaunchMethod.SHELL,
            downloadUrl = "https://www.ppsspp.org/docs/reference/legacy-edition/"
        ),
        EmulatorDef(
            id = "vita3k",
            packageName = "org.vita3k.emulator",
            displayName = "Vita3K",
            supportedPlatforms = setOf("vita"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.Vita3K(),
            downloadUrl = "https://github.com/Vita3K/Vita3K-Android/releases",
            releaseSource = ReleaseSource.GitHub("Vita3K/Vita3K-Android")
        ),
        EmulatorDef(
            id = "vita3k-zx",
            packageName = "org.vita3k.emulator.ikhoeyZX",
            displayName = "Vita3K ZX",
            supportedPlatforms = setOf("vita"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.Vita3K(),
            downloadUrl = "https://github.com/ikhoeyZX/Vita3K-Android/releases",
            releaseSource = ReleaseSource.GitHub("ikhoeyZX/Vita3K-Android")
        ),
        EmulatorDef(
            id = "vita3k-plus",
            packageName = "org.vita3kplus.emulator",
            displayName = "Vita3K+",
            supportedPlatforms = setOf("vita"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.Vita3K(),
            downloadUrl = "https://github.com/nckstwrt/Vita3K-Plus/releases",
            releaseSource = ReleaseSource.GitHub("nckstwrt/Vita3K-Plus")
        ),

        // NOTE: Redream has known Android 13+ issues - explicit activity launches fail
        // https://github.com/TapiocaFox/Daijishou/issues/487
        // https://github.com/TapiocaFox/Daijishou/issues/579
        EmulatorDef(
            id = "redream",
            packageName = "io.recompiled.redream",
            displayName = "Redream",
            supportedPlatforms = setOf("dreamcast"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "io.recompiled.redream.MainActivity",
                useAbsolutePath = false
            ),
            downloadUrl = "https://play.google.com/store/apps/details?id=io.recompiled.redream"
        ),
        EmulatorDef(
            id = "flycast",
            packageName = "com.flycast.emulator",
            displayName = "Flycast",
            supportedPlatforms = setOf("dreamcast", "naomi", "atomiswave"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "com.flycast.emulator.MainActivity",
                defaultDataBinding = RomBindingFormat.ABSOLUTE_PATH
            ),
            defaultLaunchMethod = LaunchMethod.SHELL,
            downloadUrl = "https://play.google.com/store/apps/details?id=com.flycast.emulator"
        ),
        EmulatorDef(
            id = "saturn_emu",
            packageName = "com.explusalpha.SaturnEmu",
            displayName = "Saturn.emu",
            supportedPlatforms = setOf("saturn"),
            downloadUrl = "https://play.google.com/store/apps/details?id=com.explusalpha.SaturnEmu"
        ),
        EmulatorDef(
            id = "yabasanshiro",
            packageName = "org.devmiyax.yabasanshioro2",
            displayName = "Yaba Sanshiro 2",
            supportedPlatforms = setOf("saturn"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "org.uoyabause.android.Yabause",
                intentExtras = mapOf(
                    "org.uoyabause.android.FileNameEx" to ExtraValue.FilePath,
                    "org.uoyabause.android.FileNameUri" to ExtraValue.FileUriString
                )
            ),
            downloadUrl = "https://play.google.com/store/apps/details?id=org.devmiyax.yabasanshioro2"
        ),
        EmulatorDef(
            id = "yabasanshiro_pro",
            packageName = "org.devmiyax.yabasanshioro2.pro",
            displayName = "Yaba Sanshiro 2 Pro",
            supportedPlatforms = setOf("saturn"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "org.uoyabause.android.Yabause",
                intentExtras = mapOf(
                    "org.uoyabause.android.FileNameEx" to ExtraValue.FilePath,
                    "org.uoyabause.android.FileNameUri" to ExtraValue.FileUriString
                )
            )
        ),
        EmulatorDef(
            id = "md_emu",
            packageName = "com.explusalpha.MdEmu",
            displayName = "MD.emu",
            supportedPlatforms = setOf("genesis", "sms", "gg", "scd", "32x"),
            downloadUrl = "https://play.google.com/store/apps/details?id=com.explusalpha.MdEmu"
        ),

        EmulatorDef(
            id = "mame4droid",
            packageName = "com.seleuco.mame4droid",
            displayName = "MAME4droid",
            supportedPlatforms = setOf("arcade", "mame"),
            downloadUrl = "https://play.google.com/store/apps/details?id=com.seleuco.mame4droid"
        ),
        EmulatorDef(
            id = "fbalpha",
            packageName = "com.bangkokfusion.finalburn",
            displayName = "FinalBurn Alpha",
            supportedPlatforms = setOf("arcade", "fbneo", "neogeo", "cps1", "cps2", "cps3"),
            downloadUrl = "https://play.google.com/store/apps/details?id=com.bangkokfusion.finalburn"
        ),

        EmulatorDef(
            id = "scummvm",
            packageName = "org.scummvm.scummvm",
            displayName = "ScummVM",
            supportedPlatforms = setOf("scummvm"),
            launchConfig = LaunchConfig.ScummVM,
            downloadUrl = "https://play.google.com/store/apps/details?id=org.scummvm.scummvm"
        ),
        EmulatorDef(
            id = "dosbox_turbo",
            packageName = "com.fishstix.dosbox",
            displayName = "DosBox Turbo",
            supportedPlatforms = setOf("dos"),
            downloadUrl = "https://play.google.com/store/apps/details?id=com.fishstix.dosbox"
        ),
        EmulatorDef(
            id = "magic_dosbox",
            packageName = "bruenor.magicbox",
            displayName = "Magic DosBox",
            supportedPlatforms = setOf("dos"),
            downloadUrl = "https://play.google.com/store/apps/details?id=bruenor.magicbox"
        ),

        EmulatorDef(
            id = "hakux",
            packageName = "com.rfandango.haku_x",
            displayName = "hakuX",
            supportedPlatforms = setOf("xbox"),
            downloadUrl = "https://github.com/rfandango/hakuX/releases",
            releaseSource = ReleaseSource.GitHub("rfandango/hakuX")
        ),

        EmulatorDef(
            id = "xendroid",
            packageName = "xendroid.compose",
            displayName = "XenDroid",
            supportedPlatforms = setOf("xbox360"),
            launchAction = "xendroid.intent.action.xendroid",
            launchConfig = LaunchConfig.Custom(
                activityClass = "xendroid.compose.EmulatorHostActivity",
                intentExtras = mapOf("game_uri" to ExtraValue.FilePath)
            ),
            defaultLaunchMethod = LaunchMethod.SHELL,
            downloadUrl = "https://github.com/rfandango/XenDroid/releases",
            releaseSource = ReleaseSource.GitHub("rfandango/XenDroid"),
            packagePatterns = listOf("xendroid.compose*")
        ),
        EmulatorDef(
            id = "xendroid-plus",
            packageName = "xendroid.compose.fork",
            displayName = "XenDroid+",
            supportedPlatforms = setOf("xbox360"),
            launchAction = "xendroid.intent.action.xendroid",
            launchConfig = LaunchConfig.Custom(
                activityClass = "xendroid.compose.EmulatorHostActivity",
                intentExtras = mapOf("game_uri" to ExtraValue.FilePath)
            ),
            defaultLaunchMethod = LaunchMethod.SHELL,
            downloadUrl = "https://github.com/phforner0/Xendroid-Plus/releases",
            releaseSource = ReleaseSource.GitHub("phforner0/Xendroid-Plus")
        ),
        EmulatorDef(
            id = "ax360e",
            packageName = "aenu.ax360e",
            displayName = "AX360E",
            supportedPlatforms = setOf("xbox360"),
            launchAction = "aenu.intent.action.AX360E",
            launchConfig = LaunchConfig.Custom(
                activityClass = "aenu.ax360e.EmulatorActivity",
                intentExtras = mapOf("game_uri" to ExtraValue.FileUriString)
            ),
            downloadUrl = "https://play.google.com/store/apps/details?id=aenu.ax360e"
        ),
        EmulatorDef(
            id = "ax360e_free",
            packageName = "aenu.ax360e.free",
            displayName = "AX360E (Free)",
            supportedPlatforms = setOf("xbox360"),
            launchAction = "aenu.intent.action.AX360E",
            launchConfig = LaunchConfig.Custom(
                activityClass = "aenu.ax360e.EmulatorActivity",
                intentExtras = mapOf("game_uri" to ExtraValue.FileUriString)
            ),
            downloadUrl = "https://play.google.com/store/apps/details?id=aenu.ax360e.free"
        ),

        EmulatorDef(
            id = "aps3e",
            packageName = "aenu.aps3e",
            displayName = "aPS3e",
            supportedPlatforms = setOf("ps3"),
            launchAction = "aenu.intent.action.APS3E",
            launchConfig = LaunchConfig.Custom(
                activityClass = "aenu.aps3e.EmulatorActivity",
                intentExtras = mapOf("iso_uri" to ExtraValue.FileUriString)
            ),
            downloadUrl = "https://play.google.com/store/apps/details?id=aenu.aps3e"
        ),
        EmulatorDef(
            id = "armsx3",
            packageName = "com.armsx3",
            displayName = "ARMSX3",
            supportedPlatforms = setOf("ps3"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.Custom(
                activityClass = "com.armsx2.BootSplashActivity",
                intentExtras = mapOf("path" to ExtraValue.PathOrInstalledTitle("title_id"))
            ),
            downloadUrl = "https://github.com/ARMSX2/ARMSX3/releases",
            releaseSource = ReleaseSource.GitHub("ARMSX2/ARMSX3")
        ),
        EmulatorDef(
            id = "armsx3_play",
            packageName = "com.armsx3.play",
            displayName = "ARMSX3 (Play Store)",
            supportedPlatforms = setOf("ps3"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.Custom(
                activityClass = "com.armsx2.BootSplashActivity",
                intentExtras = mapOf("path" to ExtraValue.PathOrInstalledTitle("title_id"))
            ),
            downloadUrl = "https://play.google.com/store/apps/details?id=com.armsx3.play"
        ),

        EmulatorDef(
            id = "phobos",
            packageName = "com.phobos.emulator",
            displayName = "Phobos",
            supportedPlatforms = setOf(
                "nes", "fds", "snes", "n64", "n64dd", "gb", "gbc", "gba",
                "sg1000", "sms", "genesis", "scd", "gg", "psx",
                "tg16", "supergrafx", "neogeo", "neogeocd", "ngp", "ngpc",
                "atari2600", "coleco", "wonderswan", "wsc", "msx", "msx2", "zx"
            ),
            launchConfig = LaunchConfig.Custom(
                activityClass = "com.phobos.emulator.MainActivity",
                intentExtras = mapOf("platform" to ExtraValue.Platform)
            ),
            downloadUrl = "https://github.com/pwnedbygary/phobos/releases",
            releaseSource = ReleaseSource.GitHub("pwnedbygary/phobos")
        ),

        // Steam launchers
        EmulatorDef(
            id = "gamehub",
            packageName = "com.xiaoji.egggame",
            displayName = "GameHub",
            supportedPlatforms = setOf("steam"),
            downloadUrl = "https://play.google.com/store/apps/details?id=com.xiaoji.egggame"
        ),
        EmulatorDef(
            id = "gamehub_lite",
            packageName = "com.antutu.ABenchMark",
            displayName = "GameHub Lite",
            supportedPlatforms = setOf("steam"),
            downloadUrl = "https://github.com/Producdevity/gamehub-lite/releases",
            releaseSource = ReleaseSource.GitHub("Producdevity/gamehub-lite")
        ),
        EmulatorDef(
            id = "gamenative",
            packageName = "app.gamenative",
            displayName = "GameNative",
            supportedPlatforms = setOf("steam", "windows", "pc"),
            downloadUrl = "https://github.com/utkarshdalal/GameNative/releases",
            releaseSource = ReleaseSource.GitHub("utkarshdalal/GameNative")
        )
    )

    private class Builtins(
        val source: EmulatorDefinitionLayer?,
        val emulators: List<EmulatorDef>,
        val emulatorMap: Map<String, EmulatorDef>,
        val packageMap: Map<String, EmulatorDef>,
        val families: List<EmulatorFamily>
    )

    private class Merged(
        val source: CustomEmulatorOverlay?,
        val allEmulators: List<EmulatorDef>,
        val emulatorMap: Map<String, EmulatorDef>,
        val packageMap: Map<String, EmulatorDef>
    )

    @Volatile
    private var builtins: Builtins? = null

    @Volatile
    private var merged: Merged? = null

    private fun builtins(trusted: EmulatorDefinitionLayer?): Builtins {
        builtins?.takeIf { it.source === trusted }?.let { return it }
        val layer = trusted ?: EmulatorDefinitionLayer.EMPTY
        val kotlinIds = emulators.mapTo(HashSet()) { it.id }
        val kept = emulators.filterNot { it.id in layer.emulatorsById }
        val all = emulators.map { layer.emulatorsById[it.id] ?: it } +
            layer.emulators.filterNot { it.id in kotlinIds }
        return Builtins(
            source = trusted,
            emulators = all,
            emulatorMap = kept.associateBy { it.id } + layer.emulatorsById,
            packageMap = kept.associateBy { it.packageName } + layer.emulatorsByPackage,
            families = layer.families + emulatorFamilies.filterNot { it.baseId in layer.familiesByBaseId }
        ).also { builtins = it }
    }

    private fun merged(): Merged {
        val source = CustomEmulatorOverlays.current
        merged?.takeIf { it.source === source }?.let { return it }
        val builtin = builtins(source?.trusted)
        val user = source?.user ?: EmulatorDefinitionLayer.EMPTY
        return Merged(
            source = source,
            allEmulators = builtin.emulators + user.emulators.filterNot { builtin.emulatorMap.containsKey(it.id) },
            emulatorMap = user.emulatorsById + builtin.emulatorMap,
            packageMap = user.emulatorsByPackage + builtin.packageMap
        ).also { merged = it }
    }

    internal fun familiesFor(overlay: CustomEmulatorOverlay?): List<EmulatorFamily> {
        val builtin = builtins(overlay?.trusted).families
        return if (overlay == null) builtin else builtin + overlay.user.families
    }

    @Volatile
    private var detectedVariantPackages: Map<String, String> = emptyMap()

    fun setDetectedVariantPackages(packages: Map<String, String>) {
        detectedVariantPackages = packages
    }

    fun getPackageForId(id: String): String? =
        getById(id)?.packageName ?: detectedVariantPackages[id]

    /**
     * Built-in means a Kotlin entry or a [trusted] definition; [trusted] defaults to the published
     * trusted tier. The same applies to every `builtin*` lookup below.
     */
    fun isBuiltinId(id: String, trusted: EmulatorDefinitionLayer? = CustomEmulatorOverlays.trusted): Boolean =
        builtins(trusted).emulatorMap.containsKey(id)

    fun isBuiltinPackage(packageName: String, trusted: EmulatorDefinitionLayer? = CustomEmulatorOverlays.trusted): Boolean =
        builtins(trusted).packageMap.containsKey(packageName)

    fun builtinById(id: String, trusted: EmulatorDefinitionLayer? = CustomEmulatorOverlays.trusted): EmulatorDef? =
        builtins(trusted).emulatorMap[id]

    fun builtinByPackage(packageName: String, trusted: EmulatorDefinitionLayer? = CustomEmulatorOverlays.trusted): EmulatorDef? =
        builtins(trusted).packageMap[packageName]

    fun isCustom(id: String): Boolean {
        if (isBuiltinId(id)) return false
        val source = CustomEmulatorOverlays.current ?: return false
        return id in source.user.ids || familyBaseIdFor(id, familiesFor(source)) in source.user.ids
    }

    fun builtinPackages(trusted: EmulatorDefinitionLayer? = CustomEmulatorOverlays.trusted): Set<String> =
        builtins(trusted).packageMap.keys

    fun builtinFamilyPatterns(trusted: EmulatorDefinitionLayer? = CustomEmulatorOverlays.trusted): List<String> =
        builtins(trusted).families.flatMap { it.packagePatterns }

    fun builtinFamilyForPackage(
        packageName: String,
        trusted: EmulatorDefinitionLayer? = CustomEmulatorOverlays.trusted
    ): EmulatorFamily? = builtins(trusted).families.find { matchesFamily(packageName, it) }

    fun builtinFamilyBaseIds(trusted: EmulatorDefinitionLayer? = CustomEmulatorOverlays.trusted): Set<String> =
        builtins(trusted).families.mapTo(LinkedHashSet()) { it.baseId }

    fun getAll(): List<EmulatorDef> = merged().allEmulators

    fun getById(id: String): EmulatorDef? = merged().emulatorMap[id]

    fun getByPackage(packageName: String): EmulatorDef? = merged().packageMap[packageName]

    fun isKnownPackage(packageName: String): Boolean = merged().packageMap.containsKey(packageName)

    fun isAdHoc(def: EmulatorDef): Boolean = def.id.startsWith(ADHOC_ID_PREFIX)

    private const val ADHOC_ID_PREFIX = "adhoc_"

    /**
     * Synthesize an [EmulatorDef] for an ad-hoc app binding. The `id` is deterministic per
     * package so [EmulatorLaunchArgsEntity] overrides persist across restarts.
     */
    fun synthesizeAdHocEmulatorDef(
        packageName: String,
        displayName: String,
        platformSlug: String
    ): EmulatorDef = EmulatorDef(
        id = "$ADHOC_ID_PREFIX$packageName",
        packageName = packageName,
        displayName = displayName,
        supportedPlatforms = setOf(platformSlug),
        launchAction = Intent.ACTION_VIEW,
        launchConfig = LaunchConfig.FileUri
    )

    fun getAlternatives(packageName: String): List<EmulatorDef> =
        getAll().filter { it.packageName == packageName }

    fun getUpdateCheckable(): List<EmulatorDef> = getAll().filter { it.releaseSource != null }

    fun getForPlatform(platformId: String): List<EmulatorDef> {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformId)
        return getAll().filter { canonical in it.supportedPlatforms }
    }

    fun getCustomForPlatform(platformId: String): List<EmulatorDef> {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformId)
        return CustomEmulatorOverlays.user?.emulators?.filter { canonical in it.supportedPlatforms }.orEmpty()
    }

    /**
     * Each platform's recommendation order: trusted emulators marked `preferredFor` it, the
     * built-in host, the remaining trusted emulators in file order, then the Kotlin list.
     */
    fun getRecommendedEmulators(
        trusted: EmulatorDefinitionLayer? = CustomEmulatorOverlays.trusted
    ): Map<String, List<String>> {
        if (trusted == null || trusted.emulators.isEmpty()) return recommendedEmulators
        val slugs = recommendedEmulators.keys + trusted.emulators.flatMap { it.supportedPlatforms }
        return slugs.associateWith { slug ->
            val kotlinOrder = recommendedEmulators[slug].orEmpty()
            val fromFile = trusted.emulators.filter { slug in it.supportedPlatforms }.map { it.id }
            val preferred = fromFile.filter { slug in trusted.preferredFor[it].orEmpty() }
            val leadingBuiltin = kotlinOrder.takeWhile { it == BUILTIN_ID }
            (preferred + leadingBuiltin + fromFile + kotlinOrder).distinct()
        }
    }

    private val recommendedEmulators: Map<String, List<String>> = mapOf(
        "psx" to listOf(BUILTIN_ID, "duckstation", "armsx1", "retroarch", "retroarch_64", "retroarch_32"),
        "ps2" to listOf(BUILTIN_ID, "nethersx2", "armsx2_refresh", "armsx2", "psx2", "pcsx2"),
        "psp" to listOf(
            BUILTIN_ID, "ppsspp", "ppsspp_gold", "ppsspp_legacy", "retroarch", "retroarch_64", "retroarch_32"
        ),
        "vita" to listOf("vita3k-zx", "vita3k", "vita3k-plus"),
        "n64" to listOf(
            BUILTIN_ID, JOEY64_ID, "mupen64plus_fz", "mupen64plus_fz_pro", "retroarch", "retroarch_64", "retroarch_32"
        ),
        "nds" to listOf(BUILTIN_ID, "drastic", "seedlessds", "melonds", "melondualds", "pizza_boy_ds", "retroarch", "retroarch_64", "retroarch_32", "pokedaisy"),
        "3ds" to listOf(
            BUILTIN_ID, "azahar", "citra_mmj", "borked3ds", "citra",
            "retroarch", "retroarch_64", "retroarch_32", "pokedaisy"
        ),
        "gc" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "wii" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "wiiu" to listOf("cemu", "cemu_dualscreen"),
        "switch" to listOf("eden", "eden_duo", PeanutsNative.EMULATOR_ID, "lemon", "citron", "sudachi", "ryujinx", "yuzu", "strato", "skyline"),
        "switch2" to listOf("eden_nx2", BananaNative.EMULATOR_ID),
        "gba" to listOf(BUILTIN_ID, "pizza_boy_gba_pro", "pizza_boy_gba", "linkboy", "retroarch", "retroarch_64", "retroarch_32", "pokedaisy"),
        "gb" to listOf(BUILTIN_ID, "pizza_boy_gb_pro", "pizza_boy_gb", "linkboy", "retroarch", "retroarch_64", "retroarch_32", "pokedaisy"),
        "gbc" to listOf(BUILTIN_ID, "pizza_boy_gb_pro", "pizza_boy_gb", "linkboy", "retroarch", "retroarch_64", "retroarch_32", "pokedaisy"),
        "nes" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "snes" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32", SUPER_ZSNES_ID),
        "genesis" to listOf(BUILTIN_ID, "md_emu", "retroarch", "retroarch_64", "retroarch_32"),
        "sms" to listOf(BUILTIN_ID, "md_emu", "retroarch", "retroarch_64", "retroarch_32"),
        "sg1000" to listOf(BUILTIN_ID, "md_emu", "retroarch", "retroarch_64", "retroarch_32"),
        "gg" to listOf(BUILTIN_ID, "md_emu", "retroarch", "retroarch_64", "retroarch_32"),
        "scd" to listOf(BUILTIN_ID, "md_emu", "retroarch", "retroarch_64", "retroarch_32"),
        "32x" to listOf(BUILTIN_ID, "md_emu", "retroarch", "retroarch_64", "retroarch_32"),
        "dreamcast" to listOf(BUILTIN_ID, "redream", "flycast"),
        "saturn" to listOf(
            BUILTIN_ID, "yabasanshiro", "yabasanshiro_pro", "saturn_emu", "retroarch", "retroarch_64", "retroarch_32"
        ),
        "arcade" to listOf(BUILTIN_ID, "flycast", "mame4droid", "fbalpha", "retroarch", "retroarch_64", "retroarch_32"),
        "fbneo" to listOf(BUILTIN_ID, "fbalpha", "retroarch", "retroarch_64", "retroarch_32"),
        "mame" to listOf(BUILTIN_ID, "mame4droid", "retroarch", "retroarch_64", "retroarch_32"),
        "cps1" to listOf(BUILTIN_ID, "fbalpha", "retroarch", "retroarch_64", "retroarch_32"),
        "cps2" to listOf(BUILTIN_ID, "fbalpha", "retroarch", "retroarch_64", "retroarch_32"),
        "cps3" to listOf(BUILTIN_ID, "fbalpha", "retroarch", "retroarch_64", "retroarch_32"),
        "model2" to listOf("retroarch", "retroarch_64", "retroarch_32"),
        "model3" to listOf("retroarch", "retroarch_64", "retroarch_32"),
        "naomi" to listOf(BUILTIN_ID, "flycast", "retroarch", "retroarch_64", "retroarch_32"),
        "atomiswave" to listOf(BUILTIN_ID, "flycast", "retroarch", "retroarch_64", "retroarch_32"),
        "cannonball" to listOf("retroarch", "retroarch_64", "retroarch_32"),
        "neogeo" to listOf(BUILTIN_ID, "fbalpha", "retroarch", "retroarch_64", "retroarch_32"),
        "dos" to listOf(BUILTIN_ID, "magic_dosbox", "dosbox_turbo"),
        "win3x" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "win9x" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "scummvm" to listOf(BUILTIN_ID, "scummvm", "retroarch", "retroarch_64", "retroarch_32"),
        "ps3" to listOf("armsx3", "armsx3_play", "aps3e"),
        "atari2600" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "lynx" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "tg16" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "tgcd" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "pcfx" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "cdi" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "jaguar" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "3do" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "ngp" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "ngpc" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "wonderswan" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "wsc" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "pokemini" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "gameandwatch" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "xbox" to listOf("hakux"),
        "xbox360" to listOf("xendroid", "ax360e", "ax360e_free", "xendroid-plus"),
        "steam" to listOf("gamehub", "gamehub_lite", "gamenative"),
        "windows" to listOf("gamenative"),
        "pc" to listOf("gamenative"),
        "c64" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "vic20" to listOf("retroarch", "retroarch_64", "retroarch_32"),
        "amiga" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "pc9800" to listOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32"),
        "pico8" to listOf(BUILTIN_ID, "picpic", "pico8_android", "retroarch", "retroarch_64", "retroarch_32")
    )

    fun getPreferredCore(platformId: String): String? {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformId)
        return preferredCores[canonical]
    }

    private val preferredCores = mapOf(
        "nes" to "fceumm",
        "snes" to "snes9x",
        "n64" to "mupen64plus_next_gles3",
        "gc" to "dolphin",
        "ngc" to "dolphin",
        "gb" to "gambatte",
        "gbc" to "gambatte",
        "gba" to "mgba",
        "nds" to "melonds",
        "3ds" to "citra",
        "genesis" to "genesis_plus_gx",
        "sms" to "genesis_plus_gx",
        "gg" to "genesis_plus_gx",
        "scd" to "genesis_plus_gx",
        "32x" to "picodrive",
        "psx" to "pcsx_rearmed",
        "psp" to "ppsspp",
        "saturn" to "yabasanshiro",
        "dreamcast" to "flycast",
        "dc" to "flycast",
        "naomi" to "flycast",
        "atomiswave" to "flycast",
        "cannonball" to "cannonball",
        "tg16" to "mednafen_pce_fast",
        "tgcd" to "mednafen_pce_fast",
        "pcfx" to "mednafen_pcfx",
        "cdi" to "same_cdi",
        "3do" to "opera",
        "atari2600" to "stella",
        "jaguar" to "virtualjaguar",
        "atari5200" to "atari800",
        "atari7800" to "prosystem",
        "lynx" to "handy",
        "ngp" to "mednafen_ngp",
        "ngpc" to "mednafen_ngp",
        "neogeo" to "fbneo",
        "arcade" to "fbneo",
        "fbneo" to "fbneo",
        "mame" to "mame2003_plus",
        "cps1" to "fbneo",
        "cps2" to "fbneo",
        "cps3" to "fbneo",
        "model2" to "mamearcade",
        "model3" to "supermodel",
        "dos" to "dosbox_pure",
        "win3x" to "dosbox_pure",
        "win9x" to "dosbox_pure",
        "msx" to "bluemsx",
        "msx2" to "bluemsx",
        "wonderswan" to "mednafen_wswan",
        "wsc" to "mednafen_wswan",
        "pokemini" to "pokemini",
        "gameandwatch" to "gw",
        "c64" to "vice_x64",
        "vic20" to "vice_xvic",
        "amiga" to "puae",
        "pc9800" to "np2kai",
        "pico8" to "retro8"
    )

    fun getRetroArchCorePatterns(): Map<String, List<String>> = retroArchCorePatterns

    private val retroArchCorePatterns: Map<String, List<String>> = mapOf(
        "nes" to listOf("fceumm", "nestopia", "quicknes", "mesen", "mesen2"),
        "snes" to listOf("snes9x", "bsnes", "mesen", "mesen2"),
        "n64" to listOf("mupen64plus_next_gles3", "mupen64plus_next_gles2", "parallel_n64"),
        "gc" to listOf("dolphin"),
        "ngc" to listOf("dolphin"),
        "wii" to listOf("dolphin"),
        "gb" to listOf("gambatte", "mgba", "sameboy", "gearboy", "tgbdual", "armgba", "mesen2", "gba_ds"),
        "gbc" to listOf("gambatte", "mgba", "sameboy", "gearboy", "tgbdual", "armgba", "mesen2", "gba_ds"),
        "gba" to listOf("mgba", "vbam", "gpsp", "armgba", "mesen2", "skyemu", "gba_ds"),
        "nds" to listOf("melondsds", "melonds", "desmume", "noods", "skyemu"),
        "3ds" to listOf("citra", "panda3ds", "citra2018"),
        "ps2" to listOf("pcsx2", "play", "armsx2"),
        "ps3" to listOf("rpcs3"),
        "vita" to listOf("vita3k"),
        "wiiu" to listOf("cemu"),
        "xbox360" to listOf("xenia_edge"),
        "genesis" to listOf("genesis_plus_gx", "picodrive"),
        "sms" to listOf("genesis_plus_gx", "picodrive", "gearsystem", "mesen2"),
        "sg1000" to listOf("genesis_plus_gx", "gearsystem", "bluemsx"),
        "gg" to listOf("genesis_plus_gx", "gearsystem", "mesen2"),
        "scd" to listOf("genesis_plus_gx", "picodrive"),
        "32x" to listOf("picodrive"),
        "psx" to listOf("pcsx_rearmed", "swanstation", "mednafen_psx"),
        "psp" to listOf("ppsspp"),
        "saturn" to listOf("yabasanshiro", "yabause", "mednafen_saturn", "ymir"),
        "dreamcast" to listOf("flycast"),
        "dc" to listOf("flycast"),
        "naomi" to listOf("flycast"),
        "atomiswave" to listOf("flycast"),
        "cannonball" to listOf("cannonball"),
        "tg16" to listOf("mednafen_pce", "geargrafx", "mesen2"),
        "tgcd" to listOf("mednafen_pce", "geargrafx", "mesen2"),
        "pcfx" to listOf("mednafen_pcfx"),
        "3do" to listOf("opera"),
        "atari2600" to listOf("stella"),
        "atari5200" to listOf("atari800", "a5200"),
        "atari7800" to listOf("prosystem"),
        "jaguar" to listOf("virtualjaguar"),
        "lynx" to listOf("handy", "mednafen_lynx", "gearlynx"),
        "ngp" to listOf("mednafen_ngp"),
        "ngpc" to listOf("mednafen_ngp"),
        "neogeo" to listOf("fbneo", "fbalpha", "geolith"),
        "neogeocd" to listOf("neocd", "fbneo", "geolith"),
        "supergrafx" to listOf("mednafen_supergrafx", "geargrafx"),
        "arcade" to listOf("fbneo", "mame", "mamearcade", "mame2003_plus", "mame2010", "fbalpha", "fbalpha2012"),
        "fbneo" to listOf("fbneo", "fbalpha"),
        "mame" to listOf("mame", "mamearcade", "mame2003_plus", "mame2010", "fbneo"),
        "cps1" to listOf("fbneo", "fbalpha2012_cps1"),
        "cps2" to listOf("fbneo", "fbalpha2012_cps2"),
        "cps3" to listOf("fbneo", "fbalpha2012_cps3"),
        "model2" to listOf("mamearcade"),
        "model3" to listOf("supermodel"),
        "amstradcpc" to listOf("cap32", "crocods"),
        "dos" to listOf("dosbox_pure", "dosbox_core", "dosbox_svn"),
        "windows" to listOf("dosbox_pure", "dosbox_core"),
        "win3x" to listOf("dosbox_pure", "dosbox_core"),
        "win9x" to listOf("dosbox_pure", "dosbox_core"),
        "c128" to listOf("vice_x128"),
        "plus4" to listOf("vice_xplus4"),
        "cpet" to listOf("vice_xpet"),
        "appleii" to listOf("applewin"),
        "mac" to listOf("minivmac"),
        "enterprise" to listOf("ep128emu_core"),
        "ti83" to listOf("numero"),
        "j2me" to listOf("squirreljme"),
        "megaduck" to listOf("sameduck"),
        "cdi" to listOf("same_cdi"),
        "pc8800" to listOf("quasi88"),
        "msx" to listOf("bluemsx", "fmsx"),
        "msx2" to listOf("bluemsx", "fmsx"),
        "wonderswan" to listOf("mednafen_wswan", "mesen2"),
        "wsc" to listOf("mednafen_wswan", "mesen2"),
        "pokemini" to listOf("pokemini"),
        "gameandwatch" to listOf("gw", "mamemess"),
        "pico8" to listOf("retro8"),
        "c64" to listOf("vice_x64", "vice_x64sc"),
        "vic20" to listOf("vice_xvic"),
        "amiga" to listOf("puae", "puae2021"),
        "pc9800" to listOf("np2kai")
    )

    private val platformCores: Map<String, List<RetroArchCore>> = mapOf(
        "scummvm" to listOf(RetroArchCore("scummvm", "ScummVM")),
        "nes" to listOf(
            RetroArchCore("fceumm", "FCEUmm"),
            RetroArchCore("nestopia", "Nestopia"),
            RetroArchCore("mesen", "Mesen"),
            RetroArchCore("quicknes", "QuickNES"),
            RetroArchCore("mesen2", "MesenCE")
        ),
        "fds" to listOf(
            RetroArchCore("fceumm", "FCEUmm"),
            RetroArchCore("nestopia", "Nestopia"),
            RetroArchCore("mesen", "Mesen"),
            RetroArchCore("mesen2", "MesenCE")
        ),
        "intellivision" to listOf(RetroArchCore("freeintv", "FreeIntv")),
        "snes" to listOf(
            RetroArchCore("snes9x", "Snes9x"),
            RetroArchCore("snes9x2010", "Snes9x 2010"),
            RetroArchCore("bsnes", "bsnes"),
            RetroArchCore("bsnes2014_accuracy", "bsnes 2014 Accuracy"),
            RetroArchCore("mesen-s", "Mesen-S"),
            RetroArchCore("mesen2", "MesenCE")
        ),
        "n64" to listOf(
            RetroArchCore("mupen64plus_next_gles3", "Mupen64Plus-Next (GLES3)"),
            RetroArchCore("mupen64plus_next_gles2", "Mupen64Plus-Next (GLES2)"),
            RetroArchCore("parallel_n64", "ParaLLEl N64")
        ),
        "gb" to listOf(
            RetroArchCore("gambatte", "Gambatte"),
            RetroArchCore("mgba", "mGBA"),
            RetroArchCore("sameboy", "SameBoy"),
            RetroArchCore("gearboy", "Gearboy"),
            RetroArchCore("tgbdual", "TGB Dual"),
            RetroArchCore("armgba", "armGBA"),
            RetroArchCore("mesen2", "MesenCE"),
            RetroArchCore("gba_ds", "GBA DS")
        ),
        "gbc" to listOf(
            RetroArchCore("gambatte", "Gambatte"),
            RetroArchCore("mgba", "mGBA"),
            RetroArchCore("sameboy", "SameBoy"),
            RetroArchCore("gearboy", "Gearboy"),
            RetroArchCore("tgbdual", "TGB Dual"),
            RetroArchCore("armgba", "armGBA"),
            RetroArchCore("mesen2", "MesenCE"),
            RetroArchCore("gba_ds", "GBA DS")
        ),
        "gba" to listOf(
            RetroArchCore("mgba", "mGBA"),
            RetroArchCore("vba_next", "VBA Next"),
            RetroArchCore("vbam", "VBA-M"),
            RetroArchCore("gpsp", "gpSP"),
            RetroArchCore("armgba", "armGBA"),
            RetroArchCore("mesen2", "MesenCE"),
            RetroArchCore("skyemu", "SkyEmu"),
            RetroArchCore("gba_ds", "GBA DS")
        ),
        "nds" to listOf(
            RetroArchCore("melondsds", "melonDS DS"),
            RetroArchCore("melonds", "melonDS"),
            RetroArchCore("desmume", "DeSmuME"),
            RetroArchCore("desmume2015", "DeSmuME 2015"),
            RetroArchCore("noods", "NooDS"),
            RetroArchCore("skyemu", "SkyEmu")
        ),
        "3ds" to listOf(
            RetroArchCore("citra", "Citra"),
            RetroArchCore("panda3ds", "Panda3DS"),
            RetroArchCore("citra2018", "Citra 2018")
        ),
        "ps2" to listOf(
            RetroArchCore("pcsx2", "LRPS2"),
            RetroArchCore("play", "Play!"),
            RetroArchCore("armsx2", "ARMSX2")
        ),
        "ps3" to listOf(
            RetroArchCore("rpcs3", "RPCS3")
        ),
        "vita" to listOf(
            RetroArchCore("vita3k", "Vita3K")
        ),
        "wiiu" to listOf(
            RetroArchCore("cemu", "Cemu")
        ),
        "xbox360" to listOf(
            RetroArchCore("xenia_edge", "Xenia Edge")
        ),
        "gc" to listOf(
            RetroArchCore("dolphin", "Dolphin")
        ),
        "wii" to listOf(
            RetroArchCore("dolphin", "Dolphin")
        ),
        "genesis" to listOf(
            RetroArchCore("genesis_plus_gx", "Genesis Plus GX"),
            RetroArchCore("picodrive", "PicoDrive")
        ),
        "sms" to listOf(
            RetroArchCore("genesis_plus_gx", "Genesis Plus GX"),
            RetroArchCore("picodrive", "PicoDrive"),
            RetroArchCore("gearsystem", "Gearsystem"),
            RetroArchCore("mesen2", "MesenCE")
        ),
        "sg1000" to listOf(
            RetroArchCore("genesis_plus_gx", "Genesis Plus GX"),
            RetroArchCore("gearsystem", "Gearsystem"),
            RetroArchCore("bluemsx", "blueMSX")
        ),
        "gg" to listOf(
            RetroArchCore("genesis_plus_gx", "Genesis Plus GX"),
            RetroArchCore("gearsystem", "Gearsystem"),
            RetroArchCore("mesen2", "MesenCE")
        ),
        "scd" to listOf(
            RetroArchCore("genesis_plus_gx", "Genesis Plus GX"),
            RetroArchCore("picodrive", "PicoDrive")
        ),
        "32x" to listOf(
            RetroArchCore("picodrive", "PicoDrive")
        ),
        "psx" to listOf(
            RetroArchCore("pcsx_rearmed", "PCSX-ReARMed"),
            RetroArchCore("swanstation", "SwanStation"),
            RetroArchCore("mednafen_psx", "Beetle PSX"),
            RetroArchCore("mednafen_psx_hw", "Beetle PSX HW")
        ),
        "psp" to listOf(
            RetroArchCore("ppsspp", "PPSSPP")
        ),
        "saturn" to listOf(
            RetroArchCore("yabasanshiro", "YabaSanshiro"),
            RetroArchCore("yabause", "Yabause"),
            RetroArchCore("mednafen_saturn", "Beetle Saturn"),
            RetroArchCore("ymir", "Emir")
        ),
        "dreamcast" to listOf(
            RetroArchCore("flycast", "Flycast")
        ),
        "dc" to listOf(
            RetroArchCore("flycast", "Flycast")
        ),
        "naomi" to listOf(
            RetroArchCore("flycast", "Flycast")
        ),
        "atomiswave" to listOf(
            RetroArchCore("flycast", "Flycast")
        ),
        "cannonball" to listOf(
            RetroArchCore("cannonball", "Cannonball")
        ),
        "tg16" to listOf(
            RetroArchCore("mednafen_pce_fast", "Beetle PCE Fast"),
            RetroArchCore("mednafen_pce", "Beetle PCE"),
            RetroArchCore("geargrafx", "Geargrafx"),
            RetroArchCore("mesen2", "MesenCE")
        ),
        "tgcd" to listOf(
            RetroArchCore("mednafen_pce_fast", "Beetle PCE Fast"),
            RetroArchCore("mednafen_pce", "Beetle PCE"),
            RetroArchCore("geargrafx", "Geargrafx"),
            RetroArchCore("mesen2", "MesenCE")
        ),
        "pcfx" to listOf(
            RetroArchCore("mednafen_pcfx", "Beetle PC-FX")
        ),
        "3do" to listOf(
            RetroArchCore("opera", "Opera")
        ),
        "atari2600" to listOf(
            RetroArchCore("stella", "Stella"),
            RetroArchCore("stella2014", "Stella 2014")
        ),
        "atari5200" to listOf(
            RetroArchCore("atari800", "Atari800"),
            RetroArchCore("a5200", "a5200")
        ),
        "dos" to listOf(
            RetroArchCore("dosbox_pure", "DOSBox-pure"),
            RetroArchCore("dosbox_core", "DOSBox-core"),
            RetroArchCore("dosbox_svn", "DOSBox-SVN")
        ),
        "atari7800" to listOf(
            RetroArchCore("prosystem", "ProSystem")
        ),
        "lynx" to listOf(
            RetroArchCore("handy", "Handy"),
            RetroArchCore("mednafen_lynx", "Beetle Lynx"),
            RetroArchCore("gearlynx", "Gearlynx")
        ),
        "ngp" to listOf(
            RetroArchCore("mednafen_ngp", "Beetle NeoPop")
        ),
        "ngpc" to listOf(
            RetroArchCore("mednafen_ngp", "Beetle NeoPop")
        ),
        "neogeo" to listOf(
            RetroArchCore("fbneo", "FinalBurn Neo"),
            RetroArchCore("fbalpha2012_neogeo", "FB Alpha 2012 Neo Geo"),
            RetroArchCore("geolith", "Geolith")
        ),
        "neogeocd" to listOf(
            RetroArchCore("neocd", "NeoCD"),
            RetroArchCore("fbneo", "FinalBurn Neo"),
            RetroArchCore("geolith", "Geolith")
        ),
        "supergrafx" to listOf(
            RetroArchCore("mednafen_supergrafx", "Beetle SuperGrafx"),
            RetroArchCore("geargrafx", "Geargrafx")
        ),
        "amstradcpc" to listOf(
            RetroArchCore("cap32", "Caprice32"),
            RetroArchCore("crocods", "CrocoDS")
        ),
        "windows" to listOf(
            RetroArchCore("dosbox_pure", "DOSBox-pure"),
            RetroArchCore("dosbox_core", "DOSBox-core")
        ),
        "win3x" to listOf(
            RetroArchCore("dosbox_pure", "DOSBox-pure"),
            RetroArchCore("dosbox_core", "DOSBox-core")
        ),
        "win9x" to listOf(
            RetroArchCore("dosbox_pure", "DOSBox-pure"),
            RetroArchCore("dosbox_core", "DOSBox-core")
        ),
        "c128" to listOf(
            RetroArchCore("vice_x128", "VICE x128")
        ),
        "plus4" to listOf(
            RetroArchCore("vice_xplus4", "VICE xplus4")
        ),
        "cpet" to listOf(
            RetroArchCore("vice_xpet", "VICE xpet")
        ),
        "appleii" to listOf(
            RetroArchCore("applewin", "AppleWin")
        ),
        "mac" to listOf(
            RetroArchCore("minivmac", "Mini vMac")
        ),
        "enterprise" to listOf(
            RetroArchCore("ep128emu_core", "ep128emu")
        ),
        "ti83" to listOf(
            RetroArchCore("numero", "Numero")
        ),
        "j2me" to listOf(
            RetroArchCore("squirreljme", "SquirrelJME")
        ),
        "megaduck" to listOf(
            RetroArchCore("sameduck", "SameDuck")
        ),
        "cdi" to listOf(
            RetroArchCore("same_cdi", "SAME CDi")
        ),
        "pc8800" to listOf(
            RetroArchCore("quasi88", "QUASI88")
        ),
        "arcade" to listOf(
            RetroArchCore("fbneo", "FinalBurn Neo"),
            RetroArchCore("mamearcade", "MAME (Git)"),
            RetroArchCore("mame2003_plus", "MAME 2003-Plus"),
            RetroArchCore("mame2010", "MAME 2010 (0.139)"),
            RetroArchCore("fbalpha2012", "FB Alpha 2012")
        ),
        "fbneo" to listOf(
            RetroArchCore("fbneo", "FinalBurn Neo"),
            RetroArchCore("fbalpha2012", "FB Alpha 2012")
        ),
        "mame" to listOf(
            RetroArchCore("mame2003_plus", "MAME 2003-Plus"),
            RetroArchCore("mamearcade", "MAME (Git)"),
            RetroArchCore("mame2010", "MAME 2010 (0.139)"),
            RetroArchCore("fbneo", "FinalBurn Neo")
        ),
        "model2" to listOf(
            RetroArchCore("mamearcade", "MAME (Git)")
        ),
        "cps1" to listOf(
            RetroArchCore("fbneo", "FinalBurn Neo"),
            RetroArchCore("fbalpha2012_cps1", "FB Alpha 2012 CPS-1")
        ),
        "cps2" to listOf(
            RetroArchCore("fbneo", "FinalBurn Neo"),
            RetroArchCore("fbalpha2012_cps2", "FB Alpha 2012 CPS-2")
        ),
        "cps3" to listOf(
            RetroArchCore("fbneo", "FinalBurn Neo"),
            RetroArchCore("fbalpha2012_cps3", "FB Alpha 2012 CPS-3")
        ),
        "model3" to listOf(
            RetroArchCore("supermodel", "Supermodel")
        ),
        "msx" to listOf(
            RetroArchCore("bluemsx", "blueMSX"),
            RetroArchCore("fmsx", "fMSX")
        ),
        "msx2" to listOf(
            RetroArchCore("bluemsx", "blueMSX"),
            RetroArchCore("fmsx", "fMSX")
        ),
        "wonderswan" to listOf(
            RetroArchCore("mednafen_wswan", "Beetle WonderSwan"),
            RetroArchCore("mesen2", "MesenCE")
        ),
        "wsc" to listOf(
            RetroArchCore("mednafen_wswan", "Beetle WonderSwan"),
            RetroArchCore("mesen2", "MesenCE")
        ),
        "pokemini" to listOf(
            RetroArchCore("pokemini", "PokeMini")
        ),
        "gameandwatch" to listOf(
            RetroArchCore("gw", "Handheld Electronic (GW)"),
            RetroArchCore("mamemess", "Multi (MAME/MESS)")
        ),
        "c64" to listOf(
            RetroArchCore("vice_x64", "VICE x64"),
            RetroArchCore("vice_x64sc", "VICE x64 (Accurate)")
        ),
        "vic20" to listOf(
            RetroArchCore("vice_xvic", "VICE VIC-20")
        ),
        "amiga" to listOf(
            RetroArchCore("puae", "PUAE"),
            RetroArchCore("puae2021", "PUAE 2021")
        ),
        "jaguar" to listOf(
            RetroArchCore("virtualjaguar", "Virtual Jaguar")
        ),
        "atari8bit" to listOf(
            RetroArchCore("atari800", "Atari800")
        ),
        "coleco" to listOf(
            RetroArchCore("bluemsx", "blueMSX"),
            RetroArchCore("gearcoleco", "Gearcoleco")
        ),
        "zx" to listOf(
            RetroArchCore("fuse", "Fuse"),
            RetroArchCore("81", "EightyOne")
        ),
        "pc9800" to listOf(
            RetroArchCore("np2kai", "Neko Project II Kai")
        ),
        "pico8" to listOf(
            RetroArchCore("retro8", "Retro8")
        )
    )

    fun getCoresForPlatform(platformId: String): List<RetroArchCore> {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformId)
        val curated = platformCores[canonical] ?: emptyList()
        val curatedIds = curated.map { it.id }.toSet()
        val builtIn = com.nendo.argosy.libretro.LibretroCoreRegistry
            .getCoresForPlatform(canonical)
            .filter { it.coreId !in curatedIds }
            .map { RetroArchCore(it.coreId, it.displayName) }
        return curated + builtIn
    }

    fun getDefaultCore(platformId: String): RetroArchCore? =
        getCoresForPlatform(platformId).firstOrNull()

    /**
     * Cores selectable for a game given its emulator mode: the built-in path can only run
     * cores from [LibretroCoreRegistry]; external RetroArch uses the curated RetroArch cores.
     */
    fun getSelectableCores(platformId: String, isBuiltIn: Boolean): List<RetroArchCore> {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformId)
        return if (isBuiltIn) {
            com.nendo.argosy.libretro.LibretroCoreRegistry.getCoresForPlatform(canonical)
                .map { RetroArchCore(it.coreId, it.displayName) }
        } else {
            platformCores[canonical] ?: emptyList()
        }
    }

    fun getDefaultSelectableCore(platformId: String, isBuiltIn: Boolean): RetroArchCore? =
        if (isBuiltIn) {
            val canonical = PlatformDefinitions.getCanonicalSlug(platformId)
            com.nendo.argosy.libretro.LibretroCoreRegistry.getDefaultCoreForPlatform(canonical)
                ?.let { RetroArchCore(it.coreId, it.displayName) }
        } else {
            getSelectableCores(platformId, false).firstOrNull()
        }

    private val retroArchSaveDirByCore: Map<String, String> = mapOf(
        "snes9x2010" to "Snes9x 2010",
        "bsnes2014_accuracy" to "bsnes 2014 Accuracy",
        "mupen64plus_next" to "Mupen64Plus-Next",
        "mupen64plus_next_gles3" to "Mupen64Plus-Next",
        "mupen64plus_next_gles2" to "Mupen64Plus-Next",
        "parallel_n64" to "ParaLLEl N64",
        "tgbdual" to "TGB Dual",
        "armgba" to "armGBA",
        "gba_ds" to "GBA DS",
        "vba_next" to "VBA Next",
        "vbam" to "VBA-M",
        "desmume2015" to "DeSmuME 2015",
        "melondsds" to "melonDS DS",
        "genesis_plus_gx" to "Genesis Plus GX",
        "pcsx_rearmed" to "PCSX-ReARMed",
        "mednafen_psx" to "Beetle PSX",
        "mednafen_psx_hw" to "Beetle PSX HW",
        "mednafen_saturn" to "Beetle Saturn",
        "mednafen_pce" to "Beetle PCE",
        "mednafen_pce_fast" to "Beetle PCE Fast",
        "mednafen_pcfx" to "Beetle PC-FX",
        "mednafen_lynx" to "Beetle Lynx",
        "mednafen_ngp" to "Beetle NeoPop",
        "mednafen_supergrafx" to "Beetle SuperGrafx",
        "mednafen_wswan" to "Beetle WonderSwan",
        "stella2014" to "Stella 2014",
        "dosbox_pure" to "DOSBox-pure",
        "dosbox_core" to "DOSBox-core",
        "dosbox_svn" to "DOSBox-SVN",
        "fbneo" to "FinalBurn Neo",
        "fbalpha2012" to "FB Alpha 2012",
        "fbalpha2012_neogeo" to "FB Alpha 2012 Neo Geo",
        "fbalpha2012_cps1" to "FB Alpha 2012 CPS-1",
        "fbalpha2012_cps2" to "FB Alpha 2012 CPS-2",
        "fbalpha2012_cps3" to "FB Alpha 2012 CPS-3",
        "supermodel" to "Supermodel",
        "cannonball" to "Cannonball",
        "mamearcade" to "MAME",
        "mame2003_plus" to "MAME 2003-Plus",
        "mame2010" to "MAME 2010 (0.139)",
        "cap32" to "Caprice32",
        "vice_x64" to "VICE x64",
        "vice_x64sc" to "VICE x64sc",
        "vice_xvic" to "VICE xvic",
        "virtualjaguar" to "Virtual Jaguar",
        "np2kai" to "Neko Project II Kai",
        "mesen2" to "MesenCE",
        "citra2018" to "Citra 2018",
        "ymir" to "Emir",
        "pcsx2" to "LRPS2",
        "play" to "Play!",
        "xenia_edge" to "Xenia Edge"
    )

    /**
     * On-disk save/state folder name RetroArch uses for a core when sort-into-folders is on: the
     * libretro `corename`, which is decoupled from the core id used for config/server identity.
     * Falls back to the id for cores whose folder differs by no more than case (case-insensitive FS).
     * Upstream sources for each entry: docs/save-id-to-path.md.
     */
    fun getRetroArchSaveDirName(coreId: String): String =
        retroArchSaveDirByCore[coreId] ?: coreId

    private val retroArchSideloadedCores = setOf("gba_ds")

    /**
     * Whether RetroArch's core downloader lacks [coreId], so the player installs it from
     * RetroArch's downloads folder through Load Core > Install or Restore a Core.
     */
    fun isSideloadedRetroArchCore(coreId: String): Boolean = coreId in retroArchSideloadedCores

    private val retroArchCoresWithoutSaveSync = setOf(
        "mesen2", "skyemu", "noods", "panda3ds", "citra2018", "ymir", "geolith",
        "pcsx2", "play", "armsx2", "rpcs3", "vita3k", "cemu", "xenia_edge"
    )

    /**
     * Whether Argosy syncs saves for a RetroArch core. False for cores whose save location is not
     * verified (docs/save-id-to-path.md).
     */
    fun retroArchCoreSyncsSaves(coreId: String): Boolean = coreId !in retroArchCoresWithoutSaveSync

    private val libretroHostEmulators = setOf(BUILTIN_ID, "retroarch", "retroarch_64", "retroarch_32")

    /**
     * Server-side save emulator label: for libretro hosts (built-in + RetroArch) the libretro core
     * slug, matching RomM's EmulatorJS naming. Joey64 runs a Mupen64Plus-Next fork that reads and
     * writes that core's saves, so it shares the core's label. Other emulators keep their own id.
     */
    fun toServerEmulator(emulatorId: String, coreId: String?): String {
        if (emulatorId == JOEY64_ID) return MUPEN64PLUS_NEXT
        if (emulatorId !in libretroHostEmulators) return emulatorId
        val core = coreId ?: return emulatorId
        return when (core) {
            "mupen64plus_next_gles2", "mupen64plus_next_gles3" -> MUPEN64PLUS_NEXT
            else -> core
        }
    }

    private const val MUPEN64PLUS_NEXT = "mupen64plus_next"

    private val emulatorFamilies = listOf(
        EmulatorFamily(
            baseId = "vita3k",
            displayNamePrefix = "Vita3K",
            packagePatterns = listOf("org.vita3k.emulator*"),
            supportedPlatforms = setOf("vita"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.Vita3K(),
            downloadUrl = "https://vita3k.org/"
        ),
        EmulatorFamily(
            baseId = "citra",
            displayNamePrefix = "Citra",
            packagePatterns = listOf("org.citra.*", "org.gamerytb.citra.*"),
            supportedPlatforms = setOf("3ds"),
            downloadUrl = "https://citra-emu.org/"
        ),
        EmulatorFamily(
            baseId = "mupen64plus",
            displayNamePrefix = "Mupen64Plus",
            packagePatterns = listOf("org.mupen64plusae.*", "com.m64.fx.plus.emulate"),
            supportedPlatforms = setOf("n64"),
            launchAction = Intent.ACTION_VIEW,
            launchConfig = LaunchConfig.FileUri,
            downloadUrl = "https://play.google.com/store/apps/details?id=org.mupen64plusae.v3.fzurita"
        ),
        EmulatorFamily(
            baseId = "azahar",
            displayNamePrefix = "Azahar",
            packagePatterns = listOf(
                "org.azahar_emu.*",
                "io.github.lime3ds.*",
                "io.github.azahar_emu.*",
                "io.github.rfandango.azahar*"
            ),
            supportedPlatforms = setOf("3ds"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "org.citra.citra_emu.activities.EmulationActivity",
                intentExtras = mapOf("SelectedGame" to ExtraValue.FilePath)
            ),
            downloadUrl = "https://github.com/azahar-emu/azahar/releases",
            drawsBothScreens = true
        ),
        EmulatorFamily(
            baseId = "borked3ds",
            displayNamePrefix = "Borked3DS",
            packagePatterns = listOf("io.github.borked3ds.*"),
            supportedPlatforms = setOf("3ds"),
            downloadUrl = "https://github.com/Borked3DS/Borked3DS/releases"
        ),
        EmulatorFamily(
            baseId = "yuzu",
            displayNamePrefix = "Yuzu",
            packagePatterns = listOf("org.yuzu.*"),
            supportedPlatforms = setOf("switch")
        ),
        EmulatorFamily(
            baseId = "sudachi",
            displayNamePrefix = "Sudachi",
            packagePatterns = listOf("org.sudachi.*"),
            supportedPlatforms = setOf("switch")
        ),
        EmulatorFamily(
            baseId = "citron",
            displayNamePrefix = "Citron",
            packagePatterns = listOf("org.citron.*"),
            supportedPlatforms = setOf("switch")
        ),
        EmulatorFamily(
            baseId = "eden",
            displayNamePrefix = "Eden",
            packagePatterns = listOf(
                "dev.eden.*",
                "dev.legacy.eden*",
                "org.eden.*",
                "com.miHoYo.Yuanshen"
            ),
            supportedPlatforms = setOf("switch"),
            downloadUrl = "https://git.eden-emu.dev/eden-emu/eden/releases"
        ),
        EmulatorFamily(
            baseId = "strato",
            displayNamePrefix = "Strato",
            packagePatterns = listOf("org.stratoemu.*"),
            supportedPlatforms = setOf("switch")
        ),
        EmulatorFamily(
            baseId = "skyline",
            displayNamePrefix = "Skyline",
            packagePatterns = listOf("skyline.*", "emu.skyline.*"),
            supportedPlatforms = setOf("switch")
        ),
        EmulatorFamily(
            baseId = "ryujinx",
            displayNamePrefix = "Ryujinx",
            packagePatterns = listOf("org.ryujinx.*"),
            supportedPlatforms = setOf("switch")
        ),
        EmulatorFamily(
            baseId = "kenjinx",
            displayNamePrefix = "Kenji-NX",
            packagePatterns = listOf("org.kenjinx.*"),
            supportedPlatforms = setOf("switch"),
            downloadUrl = "https://git.ryujinx.app/kenji-nx/android/-/releases"
        ),
        EmulatorFamily(
            baseId = "ppsspp",
            displayNamePrefix = "PPSSPP",
            packagePatterns = listOf("org.ppsspp.*"),
            supportedPlatforms = setOf("psp"),
            downloadUrl = "https://www.ppsspp.org/download/"
        ),
        EmulatorFamily(
            baseId = "nethersx2",
            displayNamePrefix = "NetherSX2",
            packagePatterns = listOf("xyz.aethersx2.*"),
            supportedPlatforms = setOf("ps2"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.Custom(
                activityClass = "xyz.aethersx2.android.EmulationActivity",
                intentExtras = mapOf("bootPath" to ExtraValue.FileUriString)
            ),
            downloadUrl = "https://github.com/Trixarian/NetherSX2-patch/releases"
        ),
        EmulatorFamily(
            baseId = "armsx2_refresh",
            displayNamePrefix = "ARMSX2",
            packagePatterns = listOf("com.armsx2", "com.armsx2.*"),
            supportedPlatforms = setOf("ps2"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "com.armsx2.MainActivity"
            ),
            downloadUrl = "https://github.com/ARMSX2/ARMSX2/releases"
        ),
        EmulatorFamily(
            baseId = "armsx2",
            displayNamePrefix = "ARMSX2",
            packagePatterns = listOf("come.nanodata.armsx2", "come.nanodata.armsx2.*"),
            supportedPlatforms = setOf("ps2"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "kr.co.iefriends.pcsx2.activities.MainActivity"
            ),
            downloadUrl = "https://github.com/ARMSX2/ARMSX2/releases"
        ),
        EmulatorFamily(
            baseId = "psx2",
            displayNamePrefix = "PSX2",
            packagePatterns = listOf("com.izzy2lost.*"),
            supportedPlatforms = setOf("ps2"),
            downloadUrl = "https://github.com/izzy2lost/PSX2/releases"
        ),
        EmulatorFamily(
            baseId = "duckstation",
            displayNamePrefix = "DuckStation",
            packagePatterns = listOf("com.github.stenzek.duckstation*"),
            supportedPlatforms = setOf("psx"),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.Custom(
                activityClass = "com.github.stenzek.duckstation.EmulationActivity",
                intentExtras = mapOf(
                    "bootPath" to ExtraValue.PathFromBuild(DUCKSTATION_PLAIN_PATH_MIN_BUILD),
                    "resumeState" to ExtraValue.BooleanLiteral(false)
                )
            ),
            downloadUrl = "https://www.duckstation.org/android/"
        ),
        EmulatorFamily(
            baseId = "melonds",
            displayNamePrefix = "melonDS",
            packagePatterns = listOf("me.magnum.melonds*", "me.magnum.melondualds*"),
            supportedPlatforms = setOf("nds"),
            launchConfig = LaunchConfig.Custom(
                activityClass = "me.magnum.melonds.ui.emulator.EmulatorActivity",
                intentExtras = mapOf("PATH" to ExtraValue.FilePath)
            ),
            downloadUrl = "https://github.com/rafaelvcaetano/melonDS-android/releases/tag/nightly-release"
        ),
        EmulatorFamily(
            baseId = "ax360e",
            displayNamePrefix = "AX360E",
            packagePatterns = listOf("aenu.ax360e*"),
            supportedPlatforms = setOf("xbox360"),
            launchAction = "aenu.intent.action.AX360E",
            launchConfig = LaunchConfig.Custom(
                activityClass = "aenu.ax360e.EmulatorActivity",
                intentExtras = mapOf("game_uri" to ExtraValue.FileUriString)
            )
        ),
        EmulatorFamily(
            baseId = "retroarch",
            displayNamePrefix = "RetroArch",
            packagePatterns = listOf("com.retroarch*"),
            supportedPlatforms = setOf(
                "nes", "fds", "snes", "n64", "gc", "gb", "gbc", "gba", "nds",
                "genesis", "sms", "sg1000", "gg", "scd", "32x",
                "psx", "psp", "saturn", "dreamcast",
                "tg16", "tgcd", "pcfx", "3do",
                "atari2600", "atari5200", "atari7800", "atari8bit", "lynx", "jaguar",
                "ngp", "ngpc", "neogeo", "neogeocd",
                "msx", "msx2", "coleco",
                "wonderswan", "wsc", "pokemini", "gameandwatch",
                "arcade", "fbneo", "mame", "cps1", "cps2", "cps3", "model2", "model3", "supergrafx",
                "naomi", "atomiswave", "cannonball",
                "c64", "c128", "plus4", "cpet", "vic20", "amiga", "dos", "windows", "win3x", "win9x", "zx", "pc9800",
                "pc8800", "amstradcpc", "pico8", "scummvm", "appleii", "mac", "enterprise",
                "ti83", "j2me", "intellivision", "megaduck", "cdi"
            ),
            launchAction = Intent.ACTION_MAIN,
            launchConfig = LaunchConfig.RetroArch(),
            downloadUrl = "https://www.retroarch.com/?page=platforms"
        )
    )

    fun getEmulatorFamilies(): List<EmulatorFamily> = familiesFor(CustomEmulatorOverlays.current)

    private val platformExtensionOptions: Map<String, List<ExtensionOption>> = emptyMap()

    fun getExtensionOptionsForPlatform(platformSlug: String): List<ExtensionOption> {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformSlug)
        return platformExtensionOptions[canonical] ?: emptyList()
    }

    fun hasExtensionOptions(platformSlug: String): Boolean {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformSlug)
        return platformExtensionOptions.containsKey(canonical)
    }

    private val genericPackageSegments = setOf("android", "app", "apk", "release", "main")

    private fun matchesPattern(packageName: String, pattern: String): Boolean {
        val regex = pattern.split("*").joinToString(".*") { Regex.escape(it) }
        return packageName.matches(Regex(regex))
    }

    fun matchesFamily(packageName: String, family: EmulatorFamily): Boolean {
        return family.packagePatterns.any { matchesPattern(packageName, it) }
    }

    fun findFamilyForPackage(packageName: String): EmulatorFamily? {
        return getEmulatorFamilies().find { matchesFamily(packageName, it) }
    }

    /**
     * The id a variant shares with the build it forked from, or the id itself when it is not one.
     *
     * Variant ids are the base id joined to the package, and base ids contain underscores of their
     * own, so the split has to come from the family list rather than from the shape of the string.
     */
    fun familyBaseIdFor(emulatorId: String): String = familyBaseIdFor(emulatorId, getEmulatorFamilies())

    private fun familyBaseIdFor(emulatorId: String, families: List<EmulatorFamily>): String =
        families
            .map { it.baseId }
            .filter { emulatorId == it || emulatorId.startsWith(it + "_") }
            .maxByOrNull { it.length }
            ?: emulatorId

    private fun normalizePackageSegment(segment: String): String =
        segment.lowercase()
            .filter { it.isLetterOrDigit() }
            .removeSuffix("emulator")
            .removeSuffix("emu")

    private fun titleCasePackageSegment(segment: String): String =
        segment.split('_', '-')
            .filter { it.isNotEmpty() }
            .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }

    private fun variantSuffix(family: EmulatorFamily, packageName: String, baseName: String): String? {
        val pattern = family.packagePatterns.firstOrNull { matchesPattern(packageName, it) } ?: return null
        if (!pattern.contains("*")) return null

        val baseTokens = setOf(normalizePackageSegment(family.baseId), normalizePackageSegment(baseName))
        val distinguishing = packageName
            .removePrefix(pattern.substringBefore("*"))
            .split(".")
            .filter { segment ->
                val normalized = normalizePackageSegment(segment)
                normalized.isNotEmpty() &&
                    normalized !in genericPackageSegments &&
                    normalized !in baseTokens
            }

        if (distinguishing.isEmpty()) return null
        return distinguishing.joinToString(" ") { titleCasePackageSegment(it) }
    }

    /**
     * Build a variant [EmulatorDef] for a package matched by family pattern. The label inherits the
     * canonical base def's display name and only carries a parenthesized suffix when the package
     * holds a segment that actually distinguishes it from the base (e.g. a fork or nightly channel);
     * generic segments such as `android` never become part of the name.
     */
    fun createDefFromFamily(family: EmulatorFamily, packageName: String): EmulatorDef {
        val baseName = getById(family.baseId)?.displayName ?: family.displayNamePrefix
        val suffix = variantSuffix(family, packageName, baseName)
        val displayName = if (suffix != null) "$baseName ($suffix)" else baseName

        return EmulatorDef(
            id = "${family.baseId}_${packageName.replace(".", "_")}",
            packageName = packageName,
            displayName = displayName,
            supportedPlatforms = family.supportedPlatforms,
            launchAction = family.launchAction,
            launchConfig = family.launchConfig,
            defaultLaunchMethod = family.defaultLaunchMethod,
            downloadUrl = family.downloadUrl,
            drawsBothScreens = family.drawsBothScreens
        )
    }
}

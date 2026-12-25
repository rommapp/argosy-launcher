package com.nendo.argosy.data.emulator.savepath

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.config.ConfigEntry
import com.nendo.argosy.data.emulator.config.ConfigFileLocation
import com.nendo.argosy.data.emulator.config.ConfigFileReaders

internal class ConfigSaveRule(
    val location: ConfigFileLocation,
    val relativePaths: (packageName: String) -> List<String>,
    val saveRoot: (text: String, dataRoot: String) -> String?
)

internal object ConfigSaveRules {
    private const val WII_SUFFIX = "_wii"

    private val n3ds = { key: String ->
        ConfigSaveRule(
            location = ConfigFileLocation.PACKAGE_DATA,
            relativePaths = { packageName -> listOf("shared_prefs/${N3dsUserFolder.prefsFileName(packageName)}") },
            saveRoot = { text, _ -> N3dsUserFolder.saveRoot(text, key) }
        )
    }

    private val yuzu = ConfigSaveRule(
        location = ConfigFileLocation.DATA_ROOT,
        relativePaths = { listOf("config/config.ini") },
        saveRoot = { text, dataRoot -> YuzuDataStorage.saveRoot(text, dataRoot) }
    )

    private val dolphinWii = ConfigSaveRule(
        location = ConfigFileLocation.DATA_ROOT,
        relativePaths = { listOf("Config/Dolphin.ini") },
        saveRoot = { text, _ ->
            IniSections.entries(text, "General")["NANDRootPath"]
                ?.let(::folder)
                ?.let { "$it/title/00010000" }
        }
    )

    private val duckStation = ConfigSaveRule(
        location = ConfigFileLocation.DATA_ROOT,
        relativePaths = { listOf("settings.ini") },
        saveRoot = { text, dataRoot ->
            IniSections.entries(text, "MemoryCards")["Directory"]?.let { against(dataRoot, it) }
        }
    )

    private val pcsx2 = ConfigSaveRule(
        location = ConfigFileLocation.DATA_ROOT,
        relativePaths = { listOf("inis/${Pcsx2DataFolder.INI_NAME}", Pcsx2DataFolder.INI_NAME) },
        saveRoot = { text, dataRoot ->
            Pcsx2DataFolder.parse(text).memoryCardsFolder?.let { against(dataRoot, it) }
        }
    )

    private val armsx2Refresh = ConfigSaveRule(
        location = ConfigFileLocation.PACKAGE_DATA,
        relativePaths = { listOf("shared_prefs/ARMSX2.xml") },
        saveRoot = { text, _ ->
            ConfigFileReaders.prefsJson(text)
                ?.let { value(it, "", "systemDir") }
                ?.let(::folder)
                ?.let { "$it/memcards" }
        }
    )

    private val ppsspp = ConfigSaveRule(
        location = ConfigFileLocation.PACKAGE_DATA,
        relativePaths = { listOf("files/memstick_dir.txt") },
        saveRoot = { text, _ -> PpssppMemoryStick.saveDataOf(text) }
    )

    private val vita3k = ConfigSaveRule(
        location = ConfigFileLocation.DATA_ROOT,
        relativePaths = { listOf("config.yml") },
        saveRoot = { text, dataRoot ->
            val prefPath = value(ConfigFileReaders.yaml(text), "", "pref-path")?.let(::folder)
                ?: "${dataRoot.trimEnd('/')}/vita"
            "$prefPath/ux0/user/00/savedata"
        }
    )

    private val cemu = ConfigSaveRule(
        location = ConfigFileLocation.DATA_ROOT,
        relativePaths = { listOf("settings.xml") },
        saveRoot = { text, _ ->
            ConfigFileReaders.xml(text)
                ?.let { value(it, "", "mlc_path") }
                ?.let(::folder)
                ?.let { "$it/usr/save/00050000" }
        }
    )

    private val rules: Map<String, ConfigSaveRule> = buildMap {
        put("azahar", n3ds("CITRA_DIRECTORY"))
        put("azaharplus", n3ds("CITRA_DIRECTORY"))
        put("borked3ds", n3ds("BORKED3DS_DIRECTORY"))
        listOf("eden", "eden_duo", "eden_nx2", "citron", "sudachi", "yuzu", "lemon").forEach { put(it, yuzu) }
        listOf("dolphin", "dolphin_mmjr").forEach { put(it + WII_SUFFIX, dolphinWii) }
        put("duckstation", duckStation)
        listOf("nethersx2", "aethersx2", "armsx2", "psx2", "pcsx2").forEach { put(it, pcsx2) }
        put("armsx2_refresh", armsx2Refresh)
        listOf("ppsspp", "ppsspp_gold").forEach { put(it, ppsspp) }
        listOf("vita3k", "vita3k-zx", "vita3k-plus").forEach { put(it, vita3k) }
        listOf("cemu", "cemu_watermelonu", "cemu_dualscreen").forEach { put(it, cemu) }
    }

    fun ruleFor(configId: String): ConfigSaveRule? {
        rules[configId]?.let { return it }
        val suffix = if (configId.endsWith(WII_SUFFIX)) WII_SUFFIX else ""
        val base = EmulatorRegistry.familyBaseIdFor(configId.removeSuffix(suffix))
        return rules[base + suffix]
    }

    fun emulatorIdOf(configId: String): String =
        if (configId.endsWith(WII_SUFFIX) && EmulatorRegistry.getById(configId) == null) {
            configId.removeSuffix(WII_SUFFIX)
        } else {
            configId
        }

    private fun value(entries: List<ConfigEntry>, section: String, key: String): String? =
        entries.lastOrNull { it.section == section && it.key == key }?.value

    private fun folder(value: String): String? =
        value.trim().takeIf { it.isNotEmpty() }?.let { ExternalStorageUri.pathOf(it) }?.trimEnd('/')?.ifEmpty { null }

    private fun against(dataRoot: String, value: String): String? {
        val trimmed = value.trim().takeIf { it.isNotEmpty() } ?: return null
        if (trimmed.startsWith("/") || trimmed.contains("://")) return folder(trimmed)
        return "${dataRoot.trimEnd('/')}/${trimmed.trimEnd('/')}"
    }
}

internal object YuzuDataStorage {
    private val DATA_STORAGE_SECTIONS = setOf("Data Storage", "Data%20Storage")

    fun saveRoot(text: String, dataRoot: String): String {
        val entries = IniSections.allEntries(text)
        fun valueOf(sections: Set<String>, key: String): String? =
            entries.lastOrNull { it.section in sections && it.key == key }
                ?.value?.trim()?.trimEnd('/')?.takeIf { it.startsWith("/") }
        val base = valueOf(setOf("UI"), "Paths\\save_directory")
            ?: valueOf(setOf("UI"), "Paths\\nand_directory")
            ?: valueOf(DATA_STORAGE_SECTIONS, "save_directory")
            ?: valueOf(DATA_STORAGE_SECTIONS, "nand_directory")
            ?: "${dataRoot.trimEnd('/')}/nand"
        return "$base/user/save"
    }
}

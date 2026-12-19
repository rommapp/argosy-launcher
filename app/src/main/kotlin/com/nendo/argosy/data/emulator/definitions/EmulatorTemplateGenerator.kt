package com.nendo.argosy.data.emulator.definitions

import android.content.Intent
import com.nendo.argosy.data.emulator.BananaNative
import com.nendo.argosy.data.emulator.EmulatorDef
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.platform.PlatformDefinitions
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.security.MessageDigest

data class GeneratedEmulatorTemplate(
    val id: String,
    val fileName: String,
    val json: String
)

object EmulatorTemplateGenerator {

    private const val MAX_ID_LENGTH = 50
    private const val PACKAGE_HASH_LENGTH = 6
    private const val HEX_DIGITS = "0123456789abcdef"
    private val NON_ALNUM = Regex("[^a-z0-9]+")
    private val NON_APP_EMULATORS = setOf(
        EmulatorRegistry.BUILTIN_ID,
        "retroarch",
        "retroarch_64",
        "retroarch_32"
    )
    private val CARTRIDGE_SAVE_PATHS = listOf("{extStorage}/Android/data/{package}/files/saves")
    private val CARTRIDGE_SAVE_EXTENSIONS = listOf("sav", "srm")

    internal val BUILTIN_SAVE_HANDLERS: Map<String, CustomSaveHandler> = buildMap {
        listOf("cemu", "cemu_dualscreen").forEach { put(it, CustomSaveHandler.WIIU_MLC) }
        listOf("dolphin", "dolphin_mmjr").forEach { put(it, CustomSaveHandler.GC_GCI) }
        listOf("dolphin_wii", "dolphin_mmjr_wii").forEach { put(it, CustomSaveHandler.WII_NAND) }
        listOf("yuzu", "eden", "eden_duo", "citron", "sudachi", "lemon")
            .forEach { put(it, CustomSaveHandler.SWITCH_YUZU) }
        listOf("ryujinx", "kenjinx").forEach { put(it, CustomSaveHandler.SWITCH_RYUJINX) }
        listOf("peanuts", BananaNative.EMULATOR_ID).forEach { put(it, CustomSaveHandler.SWITCH_PEANUTS) }
        listOf("azahar", "citra", "citra_mmj", "lime3ds", "borked3ds", "thread3d")
            .forEach { put(it, CustomSaveHandler.N3DS_SDMC) }
        listOf("nethersx2", "aethersx2", "pcsx2", "armsx2_refresh", "armsx2")
            .forEach { put(it, CustomSaveHandler.PS2_MEMCARD) }
        listOf("ppsspp", "ppsspp_gold").forEach { put(it, CustomSaveHandler.PSP_SAVEDATA) }
        listOf("aps3e", "armsx3", "armsx3_play").forEach { put(it, CustomSaveHandler.PS3_SAVEDATA) }
        listOf("vita3k", "vita3k-zx", "vita3k-plus").forEach { put(it, CustomSaveHandler.VITA_FOLDER) }
        listOf("xendroid", "xendroid-plus", "ax360e", "ax360e_free")
            .forEach { put(it, CustomSaveHandler.XBOX360_CONTENT) }
        listOf("mupen64plus_fz", "mupen64plus_fz_pro", "m64pro_fzx_plus")
            .forEach { put(it, CustomSaveHandler.N64_GAMEDATA) }
        put("flycast", CustomSaveHandler.DREAMCAST_VMU)
        listOf(
            "drastic", "melonds", "melondualds", "pizza_boy_ds", "pizza_boy_gba", "pizza_boy_gba_pro",
            "pizza_boy_gb", "pizza_boy_gb_pro", "md_emu", "pokedaisy"
        ).forEach { put(it, CustomSaveHandler.SRAM_FILE) }
    }

    fun generate(
        platformSlug: String,
        packageName: String,
        displayName: String,
        uniqueViewActivity: String? = null
    ): GeneratedEmulatorTemplate {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformSlug)
        val id = buildProfileId(canonical, displayName, packageName)
        val saveSpec = defaultSaveSpec(canonical)

        val launchObj = JSONObject().apply {
            put("action", Intent.ACTION_VIEW)
            if (!uniqueViewActivity.isNullOrBlank()) {
                put("activity", uniqueViewActivity)
            }
            put("uriType", CustomUriType.FILE_PROVIDER.token)
        }

        val savesObj = buildSavesJson(saveSpec)

        val root = JSONObject().apply {
            put("schemaVersion", com.nendo.argosy.BuildConfig.VERSION_NAME)
            put("id", id)
            put(
                "displayName",
                displayName.trim().take(EmulatorDefinitionLoader.MAX_DISPLAY_NAME_LENGTH).ifEmpty { packageName }
            )
            put("platforms", JSONArray().put(canonical))
            put("packageName", packageName)
            put("launch", launchObj)
            put("saves", savesObj)
        }

        return GeneratedEmulatorTemplate(
            id = id,
            fileName = "$id.json",
            json = root.toString(2) + "\n"
        )
    }

    /**
     * Extends an existing standalone or bundle JSON definition for [emulatorId] to include
     * [platformSlug], adding a `platformSaves` entry when that platform's default save spec
     * differs from the profile's generic `saves` block.
     */
    fun addPlatformToJson(
        existingJson: String,
        emulatorId: String,
        platformSlug: String
    ): String? {
        val root = try {
            JSONObject(Jsonc.toJson(existingJson))
        } catch (_: JSONException) {
            return null
        }
        val target = findTargetObject(root, emulatorId) ?: return null
        val canonical = PlatformDefinitions.getCanonicalSlug(platformSlug)

        val platforms = target.optJSONArray("platforms") ?: JSONArray().also { target.put("platforms", it) }
        val existingPlatforms = (0 until platforms.length())
            .mapNotNull { platforms.optString(it).takeIf(String::isNotBlank) }
            .map(PlatformDefinitions::getCanonicalSlug)
            .toSet()
        if (canonical !in existingPlatforms) {
            platforms.put(canonical)
        }

        val defaultSpec = defaultSaveSpec(canonical)
        if (!matchesGenericSaves(defaultSpec, target.optJSONObject("saves"))) {
            val platformSaves = target.optJSONObject("platformSaves")
                ?: JSONObject().also { target.put("platformSaves", it) }
            val hasEntry = platformSaves.keys().asSequence().any {
                PlatformDefinitions.getCanonicalSlug(it) == canonical
            }
            if (!hasEntry) {
                platformSaves.put(canonical, buildSavesJson(defaultSpec))
            }
        }

        return root.toString(2) + "\n"
    }

    private fun matchesGenericSaves(spec: SaveSpecDefinition, saves: JSONObject?): Boolean {
        val token = saves?.optString("handler")?.trim()?.takeIf(String::isNotEmpty)
            ?: CustomSaveHandler.NONE.token
        val handler = CustomSaveHandler.fromToken(token) ?: CustomSaveHandler.NONE
        val besideRom = saves?.optBoolean("savesBesideRom", false) ?: false
        return handler == spec.handler &&
            savedPaths(saves) == spec.defaultPaths &&
            stringList(saves, "extensions") == spec.extensions.orEmpty() &&
            besideRom == spec.savesBesideRom
    }

    private fun savedPaths(obj: JSONObject?): List<String> {
        val listed = stringList(obj, "defaultPaths")
        if (listed.isNotEmpty()) return listed
        val relative = obj?.optString("defaultRelativePath")?.trim().orEmpty()
        return if (relative.isNotEmpty()) listOf(relative) else emptyList()
    }

    private fun stringList(obj: JSONObject?, key: String): List<String> {
        val array = obj?.optJSONArray(key) ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            array.optString(index).trim().takeIf(String::isNotEmpty)
        }
    }

    private fun findTargetObject(root: JSONObject, emulatorId: String): JSONObject? {
        val emulators = root.optJSONArray("emulators")
        if (emulators != null) {
            for (i in 0 until emulators.length()) {
                val item = emulators.optJSONObject(i) ?: continue
                if (item.optString("id") == emulatorId) return item
            }
            return null
        }
        return if (root.optString("id") == emulatorId) root else null
    }

    internal fun defaultSaveSpec(platformSlug: String): SaveSpecDefinition {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformSlug)
        return candidateEmulators(canonical).firstNotNullOfOrNull { builtinSaveSpec(it, canonical) }
            ?: cartridgeSaveSpec(canonical)
    }

    private fun candidateEmulators(canonical: String): List<EmulatorDef> {
        val recommended = EmulatorRegistry.getRecommendedEmulators()[canonical]
        val ids = recommended ?: EmulatorRegistry.getAll()
            .filter { EmulatorRegistry.isBuiltinId(it.id) && canonical in it.supportedPlatforms }
            .map { it.id }
        return ids.filterNot { it in NON_APP_EMULATORS }.mapNotNull { EmulatorRegistry.getById(it) }
    }

    private fun builtinSaveSpec(emulator: EmulatorDef, canonical: String): SaveSpecDefinition? {
        val config = SavePathRegistry.getConfigForPlatformIncludingUnsupported(emulator.id, canonical) ?: return null
        val handler = BUILTIN_SAVE_HANDLERS[config.emulatorId] ?: return null
        if (!handler.isValidFor(canonical) || handler.requiresBuiltin) return null
        if (!config.savesSupported || config.usesInternalStorage || config.requiresRoot) return null
        val paths = templatePaths(emulator.packageName, config.defaultPaths)
        if (paths.isEmpty()) return null
        val extensions = when (handler) {
            CustomSaveHandler.SRAM_FILE, CustomSaveHandler.N64_GAMEDATA -> config.saveExtensions
            else -> null
        }
        return SaveSpecDefinition(
            handler = handler,
            defaultPaths = paths,
            extensions = extensions,
            savesBesideRom = config.savesBesideRom
        )
    }

    private fun cartridgeSaveSpec(canonical: String): SaveSpecDefinition =
        if (CustomSaveHandler.SRAM_FILE.isValidFor(canonical)) {
            SaveSpecDefinition(
                handler = CustomSaveHandler.SRAM_FILE,
                defaultPaths = CARTRIDGE_SAVE_PATHS,
                extensions = CARTRIDGE_SAVE_EXTENSIONS
            )
        } else {
            SaveSpecDefinition(CustomSaveHandler.NONE)
        }

    private fun templatePaths(packageName: String, paths: List<String>): List<String> {
        val ownData = "/Android/data/$packageName/"
        return paths.mapNotNull { path ->
            when {
                "{package}" in path -> path
                ownData in path -> path.replace(packageName, "{package}")
                else -> null
            }
        }.distinct()
    }

    private fun buildSavesJson(spec: SaveSpecDefinition): JSONObject = JSONObject().apply {
        put("handler", spec.handler.token)
        if (spec.defaultPaths.isNotEmpty()) {
            val pathsArray = JSONArray()
            spec.defaultPaths.forEach { pathsArray.put(it) }
            put("defaultPaths", pathsArray)
        }
        spec.extensions?.takeIf { it.isNotEmpty() }?.let { extensions ->
            val extensionsArray = JSONArray()
            extensions.forEach { extensionsArray.put(it) }
            put("extensions", extensionsArray)
        }
        if (spec.savesBesideRom) put("savesBesideRom", true)
    }

    internal fun buildProfileId(
        canonicalPlatformSlug: String,
        displayName: String,
        packageName: String
    ): String {
        val platformPart = sanitizeToken(canonicalPlatformSlug).ifEmpty { "emu" }
        val appPart = sanitizeToken(displayName)
            .ifEmpty { sanitizeToken(packageName.substringAfterLast('.')) }
            .ifEmpty { "app" }
        val prefix = "custom-$platformPart-"
        val suffix = "-${packageHash(packageName)}"
        val maxAppLen = (MAX_ID_LENGTH - prefix.length - suffix.length).coerceAtLeast(1)
        val trimmedApp = appPart.take(maxAppLen).trimEnd('-', '_').ifEmpty { "app" }
        return "$prefix$trimmedApp$suffix"
    }

    private fun packageHash(packageName: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(packageName.lowercase().toByteArray(Charsets.UTF_8))
        return buildString(PACKAGE_HASH_LENGTH) {
            for (i in 0 until PACKAGE_HASH_LENGTH / 2) {
                val b = digest[i].toInt() and 0xFF
                append(HEX_DIGITS[b ushr 4])
                append(HEX_DIGITS[b and 0x0F])
            }
        }
    }

    private fun sanitizeToken(raw: String): String =
        NON_ALNUM.replace(raw.lowercase(), "-").trim('-')
}

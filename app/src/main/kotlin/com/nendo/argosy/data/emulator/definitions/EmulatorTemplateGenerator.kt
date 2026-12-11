package com.nendo.argosy.data.emulator.definitions

import android.content.Intent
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

    /**
     * Builds a portable v1 JSON profile pre-populated for [platformSlug] and [packageName].
     */
    fun generate(
        platformSlug: String,
        packageName: String,
        displayName: String,
        uniqueViewActivity: String? = null
    ): GeneratedEmulatorTemplate {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformSlug)
        val id = buildProfileId(canonical, displayName, packageName)
        val saveHandler = CustomSaveHandler.defaultForPlatform(canonical)

        val launchObj = JSONObject().apply {
            put("action", Intent.ACTION_VIEW)
            if (!uniqueViewActivity.isNullOrBlank()) {
                put("activity", uniqueViewActivity)
            }
            put("uriType", CustomUriType.FILE_PROVIDER.token)
        }

        val savesObj = buildSavesJson(saveHandler)

        val root = JSONObject().apply {
            put("schemaVersion", EmulatorDefinitionLoader.SUPPORTED_SCHEMA_VERSION)
            put("id", id)
            put("displayName", displayName.trim().take(64).ifEmpty { packageName })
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
     * [platformSlug], adding a `platformSaves` entry when its default save handler differs from
     * the profile's generic `saves` handler.
     */
    fun addPlatformToJson(
        existingJson: String,
        emulatorId: String,
        platformSlug: String
    ): String? {
        val root = try {
            JSONObject(existingJson)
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

        val genericHandlerToken = target.optJSONObject("saves")
            ?.optString("handler")
            ?.takeIf(String::isNotBlank)
            ?: CustomSaveHandler.NONE.token
        val genericHandler = CustomSaveHandler.fromToken(genericHandlerToken) ?: CustomSaveHandler.NONE
        val defaultHandler = CustomSaveHandler.defaultForPlatform(canonical)
        if (defaultHandler != genericHandler) {
            val platformSaves = target.optJSONObject("platformSaves")
                ?: JSONObject().also { target.put("platformSaves", it) }
            val hasEntry = platformSaves.keys().asSequence().any {
                PlatformDefinitions.getCanonicalSlug(it) == canonical
            }
            if (!hasEntry) {
                platformSaves.put(canonical, buildSavesJson(defaultHandler))
            }
        }

        return root.toString(2) + "\n"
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

    private fun buildSavesJson(saveHandler: CustomSaveHandler): JSONObject = JSONObject().apply {
        put("handler", saveHandler.token)
        if (saveHandler.defaultTemplatePaths.isNotEmpty()) {
            val pathsArray = JSONArray()
            saveHandler.defaultTemplatePaths.forEach { pathsArray.put(it) }
            put("defaultPaths", pathsArray)
        }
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

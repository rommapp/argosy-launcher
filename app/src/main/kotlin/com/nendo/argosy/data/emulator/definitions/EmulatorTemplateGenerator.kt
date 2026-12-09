package com.nendo.argosy.data.emulator.definitions

import android.content.Intent
import com.nendo.argosy.data.platform.PlatformDefinitions
import org.json.JSONArray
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

        val savesObj = JSONObject().apply {
            put("handler", saveHandler.token)
            if (saveHandler.defaultTemplatePaths.isNotEmpty()) {
                val pathsArray = JSONArray()
                saveHandler.defaultTemplatePaths.forEach { pathsArray.put(it) }
                put("defaultPaths", pathsArray)
            }
        }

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

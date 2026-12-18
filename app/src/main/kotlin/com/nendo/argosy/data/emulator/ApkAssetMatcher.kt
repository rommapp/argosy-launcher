package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.remote.github.GitHubAsset
import com.nendo.argosy.libretro.LibretroBuildbot

sealed class ApkMatchResult {
    data class SingleMatch(val asset: GitHubAsset, val variant: String?) : ApkMatchResult()
    data class MultipleMatches(val assets: List<GitHubAsset>) : ApkMatchResult()
    data object NoMatch : ApkMatchResult()
}

object ApkAssetMatcher {

    private val ABI_PATTERNS = mapOf(
        "arm64-v8a" to listOf("arm64-v8a", "arm64", "aarch64", "64bit", "a64"),
        "armeabi-v7a" to listOf("armeabi-v7a", "armeabi", "arm32", "armv7", "32bit", "a32"),
        "x86_64" to listOf("x86_64", "x86-64", "x64"),
        "x86" to listOf("x86", "i686", "i386")
    )

    private val UNIVERSAL_PATTERNS = listOf("universal", "all", "fat", "multi")

    private val VERSION_IN_NAME = Regex("""v?\d+(?:\.\d+)+""")

    /**
     * Picks the APK among [assets] of the release tagged [releaseTag]. A [storedVariant] picks
     * the asset it names, either an ABI token or the version-free name [variantOf] gave an
     * earlier release's asset.
     */
    fun matchApk(
        assets: List<GitHubAsset>,
        deviceAbi: String = LibretroBuildbot.deviceAbi,
        storedVariant: String? = null,
        releaseTag: String? = null
    ): ApkMatchResult {
        val apkAssets = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }

        if (apkAssets.isEmpty()) return ApkMatchResult.NoMatch
        if (apkAssets.size == 1) return ApkMatchResult.SingleMatch(apkAssets.first(), null)

        if (storedVariant != null) {
            val storedMatch = apkAssets.find { asset ->
                asset.name.contains(storedVariant, ignoreCase = true)
            } ?: storedVariantKey(storedVariant).let { key ->
                apkAssets.singleOrNull { versionlessName(it.name, releaseTag) == key }
            }
            if (storedMatch != null) {
                return ApkMatchResult.SingleMatch(storedMatch, storedVariant)
            }
        }

        if (hasDeviceTypeVariants(apkAssets)) {
            return ApkMatchResult.MultipleMatches(apkAssets)
        }

        val patterns = ABI_PATTERNS[deviceAbi] ?: ABI_PATTERNS["arm64-v8a"]!!

        for (pattern in patterns) {
            val matches = apkAssets.filter { asset ->
                asset.name.contains(pattern, ignoreCase = true)
            }
            if (matches.size == 1) {
                return ApkMatchResult.SingleMatch(matches.first(), pattern)
            }
        }

        for (pattern in UNIVERSAL_PATTERNS) {
            val match = apkAssets.find { asset ->
                asset.name.contains(pattern, ignoreCase = true)
            }
            if (match != null) {
                return ApkMatchResult.SingleMatch(match, "universal")
            }
        }

        return ApkMatchResult.MultipleMatches(apkAssets)
    }

    private fun hasDeviceTypeVariants(apkAssets: List<GitHubAsset>): Boolean {
        val deviceVariantKeywords = listOf(
            "chromeos", "handheld", "tablet", "phone", "tv", "desktop",
            "performance", "accuracy", "balanced",
            "mainline", "legacy", "experimental"
        )

        val matchCount = apkAssets.count { asset ->
            val nameLower = asset.name.lowercase()
            deviceVariantKeywords.any { keyword -> nameLower.contains(keyword) }
        }

        return matchCount >= 2
    }

    /**
     * The variant to store for [assetName] from the release tagged [releaseTag]: its ABI token
     * when the name carries one, else the lower-cased name with the release's version taken out.
     */
    fun variantOf(assetName: String, releaseTag: String?): String =
        extractVariantFromAssetName(assetName) ?: versionlessName(assetName, releaseTag)

    internal fun versionlessName(assetName: String, releaseTag: String?): String {
        val name = assetName.lowercase()
        val tag = releaseTag?.lowercase()?.trim().orEmpty()
        val tagInName = listOf(tag, tag.removePrefix("v")).firstOrNull { it.isNotEmpty() && name.contains(it) }
        return tagInName?.let { name.replace(it, "") } ?: name.replace(VERSION_IN_NAME, "")
    }

    private fun storedVariantKey(storedVariant: String): String =
        storedVariant.lowercase().replace(VERSION_IN_NAME, "")

    fun extractVariantFromAssetName(assetName: String): String? {
        val nameLower = assetName.lowercase()

        for ((abi, patterns) in ABI_PATTERNS) {
            if (patterns.any { nameLower.contains(it) }) {
                return abi
            }
        }

        if (UNIVERSAL_PATTERNS.any { nameLower.contains(it) }) {
            return "universal"
        }

        return null
    }
}

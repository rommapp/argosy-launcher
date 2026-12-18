package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.remote.github.GitHubAsset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkVariantReuseTest {

    private fun asset(name: String) = GitHubAsset(name, "https://example/$name", 1L)

    private fun release(tag: String, version: String = tag) = listOf(
        asset("gamenative-$version-legacy-xr.apk"),
        asset("gamenative-$version.apk")
    )

    private fun pickNextRelease(chosen: String, chosenTag: String, nextTag: String): ApkMatchResult {
        val stored = ApkAssetMatcher.variantOf(chosen, chosenTag)
        return ApkAssetMatcher.matchApk(
            release(nextTag),
            deviceAbi = "arm64-v8a",
            storedVariant = stored,
            releaseTag = nextTag
        )
    }

    @Test
    fun `a fresh install with two builds offers the choice`() {
        val match = ApkAssetMatcher.matchApk(release("v1.4.2"), deviceAbi = "arm64-v8a", releaseTag = "v1.4.2")

        assertTrue(match is ApkMatchResult.MultipleMatches)
    }

    @Test
    fun `the plain build chosen once is picked again in the next release`() {
        val match = pickNextRelease("gamenative-v1.4.2.apk", "v1.4.2", "v1.4.3")

        assertEquals("gamenative-v1.4.3.apk", (match as ApkMatchResult.SingleMatch).asset.name)
    }

    @Test
    fun `the legacy build chosen once is picked again in the next release`() {
        val match = pickNextRelease("gamenative-v1.4.2-legacy-xr.apk", "v1.4.2", "v1.4.3")

        assertEquals("gamenative-v1.4.3-legacy-xr.apk", (match as ApkMatchResult.SingleMatch).asset.name)
    }

    @Test
    fun `a build chosen from a prerelease is picked again in the final release`() {
        val match = pickNextRelease("gamenative-v1.4.2-prerelease-legacy-xr.apk", "v1.4.2-prerelease", "v1.4.2")

        assertEquals("gamenative-v1.4.2-legacy-xr.apk", (match as ApkMatchResult.SingleMatch).asset.name)
    }

    @Test
    fun `a full asset name stored before version-free variants still matches the next release`() {
        val match = ApkAssetMatcher.matchApk(
            release("v1.4.3"),
            deviceAbi = "arm64-v8a",
            storedVariant = "gamenative-v1.4.2-legacy-xr.apk",
            releaseTag = "v1.4.3"
        )

        assertEquals("gamenative-v1.4.3-legacy-xr.apk", (match as ApkMatchResult.SingleMatch).asset.name)
    }

    @Test
    fun `an abi variant is stored as its abi token`() {
        assertEquals("arm64-v8a", ApkAssetMatcher.variantOf("emu-2.0-arm64-v8a.apk", "2.0"))
    }
}

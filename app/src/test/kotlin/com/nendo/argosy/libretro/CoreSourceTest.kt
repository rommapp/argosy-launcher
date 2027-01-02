package com.nendo.argosy.libretro

import android.content.Context
import android.content.pm.ApplicationInfo
import com.nendo.argosy.data.remote.github.GitHubAsset
import com.nendo.argosy.data.remote.github.GitHubRelease
import com.nendo.argosy.data.remote.github.GitHubReleaseClient
import com.nendo.argosy.data.remote.github.ReleaseLookup
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CoreSourceTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val armgba = LibretroCoreRegistry.getCoreById("armgba")!!
    private val source = armgba.source as CoreSource.GitHubRelease
    private val releaseClient: GitHubReleaseClient = mockk()

    private val publishedNames = listOf(
        "arqGBA-2.4-aarch64.AppImage",
        "arqGBA-2.4-android-arm64.apk",
        "arqGBA-2.4-shaders.zip",
        "arqGBA-2.4-x86_64.AppImage",
        "arq_gba_libretro-2.4-aarch64.zip",
        "arq_gba_libretro-2.4-android-arm64-v8a.zip",
        "arq_gba_libretro-2.4-android-armeabi-v7a.zip",
        "arq_gba_libretro-2.4-android-x86_64.zip",
        "arq_gba_libretro-2.4-armv7.zip",
        "arq_gba_libretro-2.4-x86_64.zip",
        "SHA256SUMS"
    )

    private fun release(names: List<String> = publishedNames) = GitHubRelease(
        tagName = "v2.4",
        name = "arqGBA 2.4",
        body = null,
        prerelease = false,
        draft = false,
        htmlUrl = "https://github.com/Arqulation/arqGBA/releases/tag/v2.4",
        targetCommitish = null,
        assets = names.map { name ->
            GitHubAsset(
                name = name,
                downloadUrl = "https://github.com/Arqulation/arqGBA/releases/download/v2.4/$name",
                size = 1L,
                digest = "sha256:" + "ab".repeat(32)
            )
        }
    )

    private fun manager(): LibretroCoreManager {
        val context: Context = mockk(relaxed = true) {
            every { filesDir } returns folder.root
            every { applicationInfo } returns ApplicationInfo().apply { nativeLibraryDir = folder.root.path }
        }
        return LibretroCoreManager(
            context = context,
            coreVersionDao = mockk(relaxed = true),
            coreVersionHistoryDao = mockk(relaxed = true),
            coreSystemDataManager = mockk(relaxed = true),
            compatCoreCache = mockk(relaxed = true),
            attributionRepository = mockk(relaxed = true),
            releaseClient = releaseClient
        )
    }

    @Test
    fun `arqGBA comes from its author's renamed GitHub releases for every Game Boy platform`() {
        assertEquals(
            CoreSource.GitHubRelease("Arqulation", "arqGBA", "-android-", "arq_gba_libretro_android.so"),
            armgba.source
        )
        assertEquals("armgba_libretro_android.so", armgba.fileName)
        assertEquals(setOf("gb", "gbc", "gba"), armgba.platforms)
        assertFalse(armgba.isDefault)
    }

    @Test
    fun `the renamed library is read from the zip and kept under the installed file name`() {
        assertEquals("arq_gba_libretro_android.so", armgba.archiveEntryName)
        assertEquals("armgba_libretro_android.so", armgba.fileName)
        val buildbot = LibretroCoreRegistry.getCoreById("mgba")!!
        assertEquals(buildbot.fileName, buildbot.archiveEntryName)
    }

    @Test
    fun `each ABI matches only its own Android zip`() {
        fun match(abi: String) = source.assetFor(release().assets, abi)?.name

        assertEquals("arq_gba_libretro-2.4-android-arm64-v8a.zip", match("arm64-v8a"))
        assertEquals("arq_gba_libretro-2.4-android-armeabi-v7a.zip", match("armeabi-v7a"))
        assertEquals("arq_gba_libretro-2.4-android-x86_64.zip", match("x86_64"))
        assertNull(match("x86"))
    }

    @Test
    fun `a zip that names its ABI another way still matches, and another system's never does`() {
        fun match(abi: String, vararg names: String) = source.assetFor(release(names.toList()).assets, abi)?.name

        val renamed = arrayOf(
            "arqGBA-3.0-shaders.zip", "arqGBA-3.0-android-arm64.apk", "arq_gba_libretro-3.0-aarch64.zip",
            "arq_gba_libretro_android_arm64-3.0.zip", "arq_gba_libretro_android_armv7-3.0.zip"
        )
        assertEquals("arq_gba_libretro_android_arm64-3.0.zip", match("arm64-v8a", *renamed))
        assertEquals("arq_gba_libretro_android_armv7-3.0.zip", match("armeabi-v7a", *renamed))
        assertNull(match("x86_64", *renamed))
        assertNull(match("arm64-v8a", "arq_gba_libretro-nightly-aarch64.zip"))
    }

    @Test
    fun `a GitHub core downloads its ABI zip at the release tag with the asset digest`() = runBlocking {
        coEvery { releaseClient.latestRelease("Arqulation", "arqGBA") } returns ReleaseLookup.Found(release())

        val target = manager().resolveDownload(armgba, abi = "arm64-v8a")

        assertEquals(
            "https://github.com/Arqulation/arqGBA/releases/download/v2.4/arq_gba_libretro-2.4-android-arm64-v8a.zip",
            target.url
        )
        assertEquals("v2.4", target.version)
        assertEquals("ab".repeat(32), target.sha256)
    }

    @Test
    fun `a release without this ABI reads as not published`() = runBlocking {
        coEvery { releaseClient.latestRelease(any(), any()) } returns
            ReleaseLookup.Found(release(publishedNames.filterNot { it.contains("armeabi") }))

        try {
            manager().resolveDownload(armgba, abi = "armeabi-v7a")
            fail("expected a not-published failure")
        } catch (e: CoreDownloadException) {
            assertEquals(CoreDownloadFailure.NotPublished, e.failure)
        }
    }

    @Test
    fun `an unanswered release lookup is a server error and leaves no version`() = runBlocking {
        coEvery { releaseClient.latestRelease(any(), any()) } returns ReleaseLookup.RateLimited(null)

        try {
            manager().resolveDownload(armgba)
            fail("expected a server failure")
        } catch (e: CoreDownloadException) {
            assertEquals(CoreDownloadFailure.ServerError, e.failure)
        }
        assertNull(manager().latestVersion(armgba))
    }

    @Test
    fun `the release tag is the version the update check compares`() = runBlocking {
        coEvery { releaseClient.latestRelease(any(), any()) } returns ReleaseLookup.Found(release())

        assertEquals("v2.4", manager().latestVersion(armgba))
        assertTrue(LibretroCoreManager.isUpdateAvailable("v2.0", "v2.4", blockedVersion = null))
    }

    @Test
    fun `buildbot cores keep their nightly zip url and read the version from the download`() = runBlocking {
        val mgba = LibretroCoreRegistry.getCoreById("mgba")!!

        val target = manager().resolveDownload(mgba, abi = "armeabi-v7a")

        assertEquals(CoreSource.Buildbot, mgba.source)
        assertEquals(
            "https://buildbot.libretro.com/nightly/android/latest/armeabi-v7a/mgba_libretro_android.so.zip",
            target.url
        )
        assertNull(target.version)
        assertNull(target.sha256)
    }
}

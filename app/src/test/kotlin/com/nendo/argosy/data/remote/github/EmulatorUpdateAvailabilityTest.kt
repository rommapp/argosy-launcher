package com.nendo.argosy.data.remote.github

import com.nendo.argosy.data.remote.github.EmulatorUpdateRepository.Companion.extractVersionFromRelease
import com.nendo.argosy.data.remote.github.EmulatorUpdateRepository.Companion.isUpdateAvailable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class EmulatorUpdateAvailabilityTest {

    @Test
    fun `an unresolved build installed after the release is current`() {
        assertFalse(hashUpdate(installedAt = PUBLISHED.plusSeconds(60)))
    }

    @Test
    fun `an unresolved build installed before the release is outdated`() {
        assertTrue(hashUpdate(installedAt = PUBLISHED.minusSeconds(60)))
    }

    @Test
    fun `an unresolved build installed the moment the release published is current`() {
        assertFalse(hashUpdate(installedAt = PUBLISHED))
    }

    @Test
    fun `an unresolved build with no install time is outdated`() {
        assertTrue(hashUpdate(installedAt = null))
    }

    @Test
    fun `an unresolved build against a release with no publish date is outdated`() {
        assertTrue(
            isUpdateAvailable(HASH, "0.2.1", PUBLISHED.plusSeconds(60), releasePublishedAt = null)
        )
    }

    @Test
    fun `semver versions compare by version whatever the install time`() {
        assertTrue(isUpdateAvailable("0.2.0", "0.2.1", PUBLISHED.plusSeconds(60), PUBLISHED_TEXT))
        assertFalse(isUpdateAvailable("0.2.1", "0.2.1", PUBLISHED.minusSeconds(60), PUBLISHED_TEXT))
    }

    @Test
    fun `nothing installed is never an update`() {
        assertFalse(isUpdateAvailable(null, "0.2.1", null, PUBLISHED_TEXT))
    }

    @Test
    fun `a fork that puts the upstream commit first compares by its own version`() {
        val installed = "2.6.097020d-0.0.1"
        assertFalse(isUpdateAvailable(installed, "0.0.1", null, PUBLISHED_TEXT))
        assertTrue(isUpdateAvailable(installed, "0.0.2", null, PUBLISHED_TEXT))
        assertTrue(isUpdateAvailable("2.6.0970201-0.0.1", "0.0.2", null, PUBLISHED_TEXT))
    }

    @Test
    fun `a fork release gives its own version whichever field carries it`() {
        val tag = "2.7.1234567-0.0.2"
        assertEquals("0.0.2", extractVersionFromRelease(release(tag, name = "WatermelonU 0.0.2")))
        assertEquals("0.0.2", extractVersionFromRelease(release(tag, name = "WatermelonU")))
        assertEquals("0.0.2", extractVersionFromRelease(release(tag, name = tag)))
        assertEquals("0.0.2", VersionFormatter.formatForDisplay(tag))
    }

    @Test
    fun `ordinary versions with a suffix keep it`() {
        assertEquals("1.2.3-beta.1", extractVersionFromRelease(release("v1.2.3-beta.1", name = "")))
        assertEquals("0.5.2", extractVersionFromRelease(release("0.5.2", name = "CEMU Android v0.5.2: Fix")))
    }

    private fun release(tag: String, name: String) = GitHubRelease(
        tagName = tag,
        name = name,
        body = null,
        prerelease = false,
        draft = false,
        htmlUrl = "",
        targetCommitish = null,
        assets = emptyList()
    )

    private fun hashUpdate(installedAt: Instant?) =
        isUpdateAvailable(HASH, "0.2.1", installedAt, PUBLISHED_TEXT)

    private companion object {
        const val HASH = "1f6734c"
        const val PUBLISHED_TEXT = "2026-10-12T18:30:00+02:00"
        val PUBLISHED: Instant = Instant.parse("2026-10-12T16:30:00Z")
    }
}

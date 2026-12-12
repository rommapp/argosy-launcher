package com.nendo.argosy.domain.model

object Changelog {
    private val entries = listOf(
        ChangelogEntry(
            version = "3.6",
            highlights = ReleaseHighlight.entries,
            offer = ReleaseOffer.SEE_CONTROLS
        )
    )

    fun getEntry(version: String): ChangelogEntry? {
        val baseVersion = version.substringBefore("-")
        return entries.find { it.version == baseVersion || baseVersion.startsWith("${it.version}.") }
    }

    /**
     * The entry to show on [currentVersion], or null when there is none. A null [lastSeenVersion]
     * is a first install, and [lastShown] is the version of the entry last shown.
     */
    fun entryToShow(currentVersion: String, lastSeenVersion: String?, lastShown: String?): ChangelogEntry? {
        if (lastSeenVersion == null || lastSeenVersion == currentVersion) return null
        return getEntry(currentVersion)?.takeIf { it.version != lastShown }
    }
}

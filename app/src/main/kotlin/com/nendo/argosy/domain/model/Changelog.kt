package com.nendo.argosy.domain.model

object Changelog {
    private val released = emptyList<ChangelogEntry>()

    fun getEntry(version: String, entries: List<ChangelogEntry> = released): ChangelogEntry? {
        val baseVersion = version.substringBefore("-")
        return entries.find { it.version == baseVersion || baseVersion.startsWith("${it.version}.") }
    }

    /**
     * The entry to show on [currentVersion], or null when there is none. A null [lastSeenVersion]
     * is a first install, and [lastShown] is the version of the entry last shown.
     */
    fun entryToShow(
        currentVersion: String,
        lastSeenVersion: String?,
        lastShown: String?,
        entries: List<ChangelogEntry> = released
    ): ChangelogEntry? {
        if (lastSeenVersion == null || lastSeenVersion == currentVersion) return null
        return getEntry(currentVersion, entries)?.takeIf { it.version != lastShown }
    }
}

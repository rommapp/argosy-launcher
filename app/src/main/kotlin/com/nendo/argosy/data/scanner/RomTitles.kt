package com.nendo.argosy.data.scanner

import com.nendo.argosy.data.platform.PlatformDefinitions

object RomTitles {
    private val PAREN_TAG = Regex("\\s*\\([^)]*\\)")
    private val BRACKET_TAG = Regex("\\s*\\[[^]]*\\]")
    private val SPACE_RUN = Regex("\\s{2,}")
    private val TRAILING_VERSION = Regex("[\\s._]+(?:v\\d+(?:\\.\\d+)+|\\d+(?:\\.\\d+){2,})$", RegexOption.IGNORE_CASE)
    private val MOVED_ARTICLE = Regex("^(.+?),\\s+(the|a|an)(?=\\s+-\\s|$)", RegexOption.IGNORE_CASE)

    /**
     * A ROM file name without its `(...)` and `[...]` tags or a trailing version (`v1.2`, `1.7.3`),
     * underscores read as spaces and a trailing ", The" / ", A" / ", An" moved to the front. A name
     * with no spaces also reads dots and hyphens as spaces and loses a trailing tag naming
     * [platformSlug]'s platform. A name that is nothing but tags is returned unchanged.
     */
    fun clean(fileNameWithoutExtension: String, platformSlug: String? = null): String {
        val untagged = fileNameWithoutExtension
            .replace(PAREN_TAG, "")
            .replace(BRACKET_TAG, "")
            .trim()
            .replace(TRAILING_VERSION, "")
        val separatorOnly = ' ' !in fileNameWithoutExtension.trim()
        val spaced = (if (separatorOnly) untagged.replace('.', ' ').replace('-', ' ') else untagged)
            .replace('_', ' ')
            .replace(SPACE_RUN, " ")
            .trim()
        val title = (if (separatorOnly) withoutPlatformTag(spaced, platformSlug) else spaced)
            .replace(MOVED_ARTICLE) { "${it.groupValues[2]} ${it.groupValues[1]}" }
        return title.ifEmpty { fileNameWithoutExtension }
    }

    private fun withoutPlatformTag(title: String, platformSlug: String?): String {
        val platform = platformSlug?.let(PlatformDefinitions::getBySlug) ?: return title
        val tag = listOf(platform.name, platform.shortName)
            .sortedByDescending { it.length }
            .firstOrNull { title.endsWith(" $it", ignoreCase = true) }
            ?: return title
        return title.dropLast(tag.length + 1).trimEnd()
    }
}

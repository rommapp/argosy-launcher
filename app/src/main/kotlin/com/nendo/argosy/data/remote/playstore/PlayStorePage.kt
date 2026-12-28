package com.nendo.argosy.data.remote.playstore

import com.nendo.argosy.util.plainText
import org.json.JSONObject

data class PlayStoreAppDetails(
    val title: String?,
    val category: String?,
    val description: String?,
    val developer: String?,
    val genre: String?,
    val rating: Float?,
    val iconUrl: String?,
    /**
     * The pictures that can stand as the game's cover, best first: its icon, then a screenshot.
     */
    val coverUrls: List<String>,
    val screenshotUrls: List<String>
) {
    val isGame: Boolean get() = category?.startsWith("GAME_", ignoreCase = true) == true
    val ratingPercent: Float? get() = rating?.let { it / 5f * 100f }
}

/**
 * Reads an app's page on the Play Store. Google changes the markup without notice, so each thing is
 * looked for in every place the page is known to carry it.
 */
class PlayStorePage(private val html: String) {

    private val metaTags: Map<String, String> by lazy {
        META_TAG.findAll(html).flatMap { tag ->
            val attributes = ATTRIBUTE.findAll(tag.value).associate { it.groupValues[1] to it.groupValues[2] }
            val content = attributes["content"].orEmpty()
            META_KEYS.mapNotNull { key -> attributes[key]?.let { it to content } }
        }.filter { it.second.isNotBlank() }.toList().asReversed().toMap()
    }

    fun details(): PlayStoreAppDetails {
        val category = find(""""applicationCategory":\s*"([^"]+)"""")
        val icon = icon()
        val screenshots = screenshots()
        return PlayStoreAppDetails(
            title = (metaTags["og:title"] ?: metaTags["twitter:title"])?.let { withoutStoreName(plainText(it)) },
            category = category,
            description = fullDescription() ?: tagline(),
            developer = find(""""author":\{"@type":"Person","name":"([^"]+)"""") ?: find(""""developer":\s*"([^"]+)""""),
            genre = find(""""genre":\s*"([^"]+)"""")
                ?: category?.removePrefix("GAME_")?.replace("_", " ")?.lowercase()?.replaceFirstChar { it.uppercase() },
            rating = find(""""ratingValue":\s*"?([0-9.]+)"?""")?.toFloatOrNull(),
            iconUrl = icon,
            coverUrls = listOfNotNull(icon, screenshots.firstOrNull()),
            screenshotUrls = screenshots
        )
    }

    private fun icon(): String? =
        (metaTags["og:image"] ?: images("""alt="Icon image"""").firstOrNull() ?: metaTags["twitter:image"])
            ?.let { PlayStoreImage.atSize(it, PlayStoreImage.ICON_SIZE) }

    private fun screenshots(): List<String> {
        val numbered = Regex("""data-screenshot-index="\d+"[^>]*>\s*<img[^>]*?\ssrc="([^"]+)"""").findAll(html).map { it.groupValues[1] }.toList()
        return numbered.ifEmpty { images("""alt="Screenshot""") }
            .map { PlayStoreImage.atSize(it, PlayStoreImage.SCREENSHOT_SIZE) }
            .distinct()
            .take(MAX_SCREENSHOTS)
    }

    private fun images(marker: String): List<String> =
        Regex("""<img(?=[^>]*$marker)[^>]*?\ssrc="([^"]+)"""").findAll(html).map { it.groupValues[1] }.toList()

    private fun fullDescription(): String? =
        find("""data-g-id="description"[^>]*>(.*?)</div>""")?.let(::plainText)?.takeIf { it.isNotBlank() }

    private fun tagline(): String? {
        val listed = find("""<script type="application/ld\+json"[^>]*>(.*?)</script>""")
            ?.let { runCatching { JSONObject(it).optString("description") }.getOrNull() }
        return (listed?.takeIf { it.isNotBlank() } ?: metaTags["og:description"] ?: metaTags["description"])?.let(::plainText)
    }

    private fun find(pattern: String): String? =
        Regex(pattern, RegexOption.DOT_MATCHES_ALL).find(html)?.groupValues?.getOrNull(1)

    private fun withoutStoreName(title: String): String {
        val suffix = STORE_SUFFIXES.firstOrNull { title.endsWith(it, ignoreCase = true) } ?: return title.trim()
        return title.dropLast(suffix.length).trim()
    }

    private companion object {
        const val MAX_SCREENSHOTS = 10
        val META_TAG = Regex("""<meta\s[^>]*>""")
        val ATTRIBUTE = Regex("""([\w:-]+)="([^"]*)"""")
        val META_KEYS = listOf("property", "name", "itemprop")
        val STORE_SUFFIXES = listOf(" - Android Apps on Google Play", " - Apps on Google Play", " - Google Play", " on Google Play")
    }
}

/**
 * Links to the Play Store's pictures. A link ends in the size it asks for, and asking for two sizes
 * in one link is refused.
 */
object PlayStoreImage {
    const val ICON_SIZE = "s512"
    const val SCREENSHOT_SIZE = "w1280-rw"
    private const val HOST = "play-lh.googleusercontent.com"
    private val SIZE = Regex("""=[swh]\d.*$""")

    fun atSize(url: String, size: String): String {
        val picture = SIZE.replace(url, "")
        return (if (picture.startsWith("//")) "https:$picture" else picture) + "=$size"
    }

    fun isFromStore(url: String): Boolean = HOST in url

    /**
     * [url] as an icon link that loads when it asks for two sizes, else null.
     */
    fun repairedIcon(url: String): String? =
        url.takeIf { HOST in it && it.count { char -> char == '=' } > 1 }?.let { atSize(it, ICON_SIZE) }
}

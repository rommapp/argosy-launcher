package com.nendo.argosy.domain.model

import com.nendo.argosy.util.Logger
import org.json.JSONArray
import org.json.JSONObject

enum class VideoOverlayPart { COVER, ROW_NAME, NAME, LOGO, PLATFORM, DESCRIPTION }

/**
 * What the caption over a full-screen home video shows.
 *
 * Parts and stats are stored as the ones hidden, so anything added later shows by default.
 */
data class VideoOverlayStyle(
    val hiddenParts: Set<VideoOverlayPart> = DEFAULT_HIDDEN_PARTS,
    val hiddenStats: Set<PresentationStat> = DEFAULT_HIDDEN_STATS
) {
    fun shows(part: VideoOverlayPart): Boolean = part !in hiddenParts

    fun showsLogo(): Boolean = shows(VideoOverlayPart.NAME) && shows(VideoOverlayPart.LOGO)

    fun shows(stat: PresentationStat): Boolean = stat !in hiddenStats

    fun withPart(part: VideoOverlayPart, shown: Boolean): VideoOverlayStyle =
        copy(hiddenParts = if (shown) hiddenParts - part else hiddenParts + part)

    fun withStat(stat: PresentationStat, shown: Boolean): VideoOverlayStyle =
        copy(hiddenStats = if (shown) hiddenStats - stat else hiddenStats + stat)

    fun toJson(): String = JSONObject().apply {
        put(KEY_HIDDEN_PARTS, JSONArray(hiddenParts.map { it.name }))
        put(KEY_HIDDEN_STATS, JSONArray(hiddenStats.map { it.name }))
    }.toString()

    companion object {
        val DEFAULT_HIDDEN_PARTS: Set<VideoOverlayPart> = setOf(VideoOverlayPart.DESCRIPTION)
        val DEFAULT_HIDDEN_STATS: Set<PresentationStat> = emptySet()

        private const val TAG = "VideoOverlayStyle"
        private const val KEY_HIDDEN_PARTS = "hiddenParts"
        private const val KEY_HIDDEN_STATS = "hiddenStats"

        fun fromJson(raw: String?): VideoOverlayStyle {
            if (raw.isNullOrBlank()) return VideoOverlayStyle()
            val root = runCatching { JSONObject(raw) }
                .onFailure { Logger.warn(TAG, "Unreadable video caption setting, using defaults", it) }
                .getOrNull() ?: return VideoOverlayStyle()
            return VideoOverlayStyle(
                hiddenParts = root.namesIn<VideoOverlayPart>(KEY_HIDDEN_PARTS) ?: DEFAULT_HIDDEN_PARTS,
                hiddenStats = root.namesIn<PresentationStat>(KEY_HIDDEN_STATS) ?: DEFAULT_HIDDEN_STATS
            )
        }

        private inline fun <reified T : Enum<T>> JSONObject.namesIn(key: String): Set<T>? =
            optJSONArray(key)?.let { array ->
                (0 until array.length())
                    .mapNotNull { index -> enumValues<T>().firstOrNull { it.name == array.optString(index) } }
                    .toSet()
            }
    }
}

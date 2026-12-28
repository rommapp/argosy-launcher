package com.nendo.argosy.data.social

import org.json.JSONArray
import org.json.JSONObject

internal fun JSONObject.toPlainMap(): Map<String, Any?> = keys().asSequence().associateWith { plain(get(it)) }

private fun plain(value: Any?): Any? = when (value) {
    JSONObject.NULL -> null
    is JSONObject -> value.toPlainMap()
    is JSONArray -> (0 until value.length()).map { plain(value.get(it)) }
    else -> value
}

/**
 * What changed about a feed event. [type] and [payload] are there only when the post became
 * another one, which keeps its id, time, likes and comments.
 */
data class FeedEventChange(
    val eventId: String,
    val likeCount: Int,
    val commentCount: Int,
    val type: String? = null,
    val payload: Map<String, Any?>? = null
) {
    fun appliedTo(event: FeedEventDto): FeedEventDto {
        if (event.id != eventId) return event
        val counted = event.copy(likeCount = likeCount, commentCount = commentCount)
        return if (type == null || payload == null) counted else counted.copy(type = type, payload = payload)
    }

    companion object {
        fun fromWire(message: JSONObject) = FeedEventChange(
            eventId = message.getString("event_id"),
            likeCount = message.getInt("like_count"),
            commentCount = message.getInt("comment_count"),
            type = (message.opt("type") as? String)?.ifBlank { null },
            payload = message.optJSONObject("payload")?.toPlainMap()
        )
    }
}

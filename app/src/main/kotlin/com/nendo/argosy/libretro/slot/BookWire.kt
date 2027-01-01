package com.nendo.argosy.libretro.slot

import com.nendo.argosy.ui.audio.book.BookChapter
import com.nendo.argosy.ui.audio.book.BookControls
import com.nendo.argosy.ui.audio.book.BookPlaybackState
import com.nendo.argosy.ui.audio.book.SleepTimer
import org.json.JSONArray
import org.json.JSONObject

private const val MS_PER_SECOND = 1000.0
private const val END_OF_CHAPTER = -1

internal data class BookSnapshot(val book: BookPlaybackState, val positionSeconds: Double?, val atMs: Long) {
    fun positionAt(nowMs: Long): Double? {
        val from = positionSeconds ?: return null
        if (!book.isPlaying) return from
        return (from + (nowMs - atMs) / MS_PER_SECOND * book.speed).coerceIn(0.0, maxOf(from, book.durationSeconds))
    }
}

internal sealed interface BookCall {
    data class Start(val serverId: String, val itemId: String, val fromSeconds: Double?) : BookCall
    data object TogglePlay : BookCall
    data class Skip(val seconds: Double) : BookCall
    data class Chapter(val index: Int) : BookCall
    data class Speed(val speed: Float) : BookCall
    data class Sleep(val timer: SleepTimer?) : BookCall
    data class GameVolume(val percent: Int) : BookCall
    data object Close : BookCall

    fun runOn(controls: BookControls) = when (this) {
        is Start -> controls.start(serverId, itemId, fromSeconds)
        TogglePlay -> controls.togglePlay()
        is Skip -> controls.skip(seconds)
        is Chapter -> controls.playChapter(index)
        is Speed -> controls.setSpeed(speed)
        is Sleep -> controls.setSleepTimer(timer)
        is GameVolume -> controls.setGameVolume(percent)
        Close -> controls.close()
    }
}

internal object BookWire {
    private const val OP = "op"
    private const val VALUE = "value"
    private const val SERVER = "server"
    private const val ITEM = "item"

    fun toText(call: BookCall): String = when (call) {
        is BookCall.Start -> op("start").put(SERVER, call.serverId).put(ITEM, call.itemId).putOpt(VALUE, call.fromSeconds)
        BookCall.TogglePlay -> op("toggle")
        is BookCall.Skip -> op("skip").put(VALUE, call.seconds)
        is BookCall.Chapter -> op("chapter").put(VALUE, call.index)
        is BookCall.Speed -> op("speed").put(VALUE, call.speed.toDouble())
        is BookCall.Sleep -> op("sleep").putOpt(VALUE, call.timer?.let(::timerValue))
        is BookCall.GameVolume -> op("volume").put(VALUE, call.percent)
        BookCall.Close -> op("close")
    }.toString()

    fun toCall(text: String): BookCall? {
        val json = JSONObject(text)
        return when (json.getString(OP)) {
            "start" -> BookCall.Start(json.getString(SERVER), json.getString(ITEM), json.optionalDouble(VALUE))
            "toggle" -> BookCall.TogglePlay
            "skip" -> BookCall.Skip(json.getDouble(VALUE))
            "chapter" -> BookCall.Chapter(json.getInt(VALUE))
            "speed" -> BookCall.Speed(json.getDouble(VALUE).toFloat())
            "sleep" -> BookCall.Sleep(json.timer(VALUE))
            "volume" -> BookCall.GameVolume(json.getInt(VALUE))
            "close" -> BookCall.Close
            else -> null
        }
    }

    /**
     * [snapshot] as text. Without [hasChapters] it leaves them out, as they stay the same while the
     * rest changes every second.
     */
    fun toText(snapshot: BookSnapshot, hasChapters: Boolean): String = with(snapshot.book) {
        JSONObject()
            .put(SERVER, serverId)
            .put(ITEM, itemId)
            .put("title", title)
            .putOpt("author", author)
            .putOpt("cover", coverUrl)
            .put("duration", durationSeconds)
            .put("chapter", chapterIndex)
            .put("playing", isPlaying)
            .put("loading", isLoading)
            .put("failed", hasFailed)
            .put("speed", speed.toDouble())
            .putOpt("sleep", sleepTimer?.let(::timerValue))
            .put("inGame", isInGame)
            .putOpt("position", snapshot.positionSeconds)
            .put("at", snapshot.atMs)
            .putOpt("chapters", if (hasChapters) JSONArray(chapters.map(::toJson)) else null)
            .toString()
    }

    /**
     * Reads a snapshot, with the chapters of [last] when it was sent without its own.
     */
    fun toSnapshot(text: String, last: BookSnapshot?): BookSnapshot {
        val json = JSONObject(text)
        val chapters = json.optJSONArray("chapters")
        return BookSnapshot(
            book = BookPlaybackState(
                serverId = json.getString(SERVER),
                itemId = json.getString(ITEM),
                title = json.getString("title"),
                author = json.optionalString("author"),
                coverUrl = json.optionalString("cover"),
                durationSeconds = json.getDouble("duration"),
                chapters = if (chapters == null) {
                    last?.book?.chapters.orEmpty()
                } else {
                    List(chapters.length()) { toChapter(it, chapters.getJSONObject(it)) }
                },
                chapterIndex = json.getInt("chapter"),
                isPlaying = json.getBoolean("playing"),
                isLoading = json.getBoolean("loading"),
                hasFailed = json.getBoolean("failed"),
                speed = json.getDouble("speed").toFloat(),
                sleepTimer = json.timer("sleep"),
                isInGame = json.getBoolean("inGame")
            ),
            positionSeconds = json.optionalDouble("position"),
            atMs = json.getLong("at")
        )
    }

    private fun op(name: String) = JSONObject().put(OP, name)

    private fun toJson(chapter: BookChapter): JSONObject =
        JSONObject().putOpt("title", chapter.title).put("from", chapter.startSeconds).put("to", chapter.endSeconds)

    private fun toChapter(index: Int, json: JSONObject) =
        BookChapter(index, json.optionalString("title"), json.getDouble("from"), json.getDouble("to"))

    private fun timerValue(timer: SleepTimer): Int = when (timer) {
        is SleepTimer.Countdown -> timer.remainingSeconds
        SleepTimer.EndOfChapter -> END_OF_CHAPTER
    }

    private fun JSONObject.timer(key: String): SleepTimer? = when {
        !has(key) -> null
        getInt(key) == END_OF_CHAPTER -> SleepTimer.EndOfChapter
        else -> SleepTimer.Countdown(getInt(key))
    }

    private fun JSONObject.optionalString(key: String): String? = if (has(key)) getString(key) else null

    private fun JSONObject.optionalDouble(key: String): Double? = if (has(key)) getDouble(key) else null
}

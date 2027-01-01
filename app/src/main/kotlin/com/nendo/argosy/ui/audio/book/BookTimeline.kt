package com.nendo.argosy.ui.audio.book

import com.nendo.argosy.data.local.entity.AudiobookChapterEntity
import com.nendo.argosy.data.local.entity.AudiobookFileEntity

private const val MS_PER_SECOND = 1000.0

/**
 * A chapter of a book in seconds from its start. [title] is null for a file standing in for a
 * chapter in a book that lists none.
 */
data class BookChapter(val index: Int, val title: String?, val startSeconds: Double, val endSeconds: Double) {
    val lengthSeconds: Double get() = (endSeconds - startSeconds).coerceAtLeast(0.0)
}

data class FilePosition(val fileIndex: Int, val offsetMs: Long)

/**
 * Places in a book that is one or more audio files, as seconds from its start.
 */
class BookTimeline(files: List<AudiobookFileEntity>, chapters: List<AudiobookChapterEntity>) {
    private val starts: List<Double>
    private val lengths = files.map { it.durationSeconds }

    val durationSeconds: Double = lengths.sum()

    val chapters: List<BookChapter>

    init {
        var start = 0.0
        starts = lengths.map { length -> start.also { start += length } }
        this.chapters = if (chapters.isNotEmpty()) {
            chapters.sortedBy { it.startSeconds }.mapIndexed { index, chapter ->
                BookChapter(index, chapter.title.takeIf { it.isNotBlank() }, chapter.startSeconds, chapter.endSeconds)
            }
        } else {
            starts.mapIndexed { index, from -> BookChapter(index, null, from, from + lengths[index]) }
        }
    }

    fun clamp(seconds: Double): Double = seconds.coerceIn(0.0, durationSeconds)

    fun locate(seconds: Double): FilePosition {
        val place = clamp(seconds)
        val file = starts.indexOfLast { it <= place }.coerceAtLeast(0)
        return FilePosition(file, ((place - (starts.getOrNull(file) ?: 0.0)) * MS_PER_SECOND).toLong())
    }

    fun secondsAt(position: FilePosition): Double =
        clamp((starts.getOrNull(position.fileIndex) ?: 0.0) + position.offsetMs / MS_PER_SECOND)

    fun chapterAt(seconds: Double): BookChapter? = chapters.chapterAt(seconds)
}

fun List<BookChapter>.chapterAt(seconds: Double): BookChapter? =
    lastOrNull { it.startSeconds <= seconds } ?: firstOrNull()

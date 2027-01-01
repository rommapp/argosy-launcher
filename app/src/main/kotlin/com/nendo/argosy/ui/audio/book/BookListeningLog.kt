package com.nendo.argosy.ui.audio.book

import com.nendo.argosy.data.model.AudiobookListening
import java.time.Instant
import java.util.UUID

/**
 * Adds up one stretch of listening, from the first second heard until [take] is called with `ends`.
 */
class BookListeningLog(private val clock: () -> Long) {
    private var id: String? = null
    private var startSeconds = 0.0
    private var startedAt = 0L
    private var heardMs = 0L
    private var playingSince: Long? = null

    fun onPlaying(seconds: Double) {
        if (playingSince != null) return
        val now = clock()
        playingSince = now
        if (id != null) return
        id = UUID.randomUUID().toString()
        startSeconds = seconds
        startedAt = now
        heardMs = 0L
    }

    fun onPaused() {
        heardMs += elapsed()
        playingSince = null
    }

    /**
     * What was heard so far, or null when it is nothing yet.
     */
    fun take(seconds: Double, ends: Boolean): AudiobookListening? {
        val current = id ?: return null
        val heard = heardMs + elapsed()
        if (ends) {
            id = null
            playingSince = null
        }
        if (heard < 1000L) return null
        return AudiobookListening(current, startSeconds, seconds, heard / 1000.0, Instant.ofEpochMilli(startedAt))
    }

    private fun elapsed(): Long = playingSince?.let { clock() - it } ?: 0L
}

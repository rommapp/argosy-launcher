package com.nendo.argosy.data.model

import java.time.Instant

enum class AudiobookDownloadState { NONE, QUEUED, DOWNLOADING, DONE, FAILED }

/**
 * An Audiobookshelf account whose books are listed. [needsSignIn] is true once the server has ended
 * its sign-in, with its books and progress still here.
 */
data class AudiobookServer(
    val id: String,
    val address: String,
    val username: String,
    val version: String?,
    val needsSignIn: Boolean
) {
    override fun toString(): String = "AudiobookServer(version=$version, needsSignIn=$needsSignIn)"
}

data class AudiobookPosition(
    val seconds: Double,
    val durationSeconds: Double,
    val isFinished: Boolean = false
)

/**
 * One stretch of listening. Recording the same [id] again replaces what was recorded for it.
 */
data class AudiobookListening(
    val id: String,
    val startSeconds: Double,
    val currentSeconds: Double,
    val listenedSeconds: Double,
    val startedAt: Instant
)

package com.nendo.argosy.ui.screens.audiobooks

internal fun book(
    title: String,
    author: String? = "Ann Lee",
    sortTitle: String = title,
    authorSort: String? = null,
    series: String? = null,
    sequence: String? = null,
    hours: Double = 5.0,
    year: Int? = null,
    genres: List<String> = emptyList(),
    position: Double = 0.0,
    isFinished: Boolean = false,
    narrator: String? = null
) = BookUi(
    key = BookKey("s", title),
    title = title,
    sortTitle = sortTitle,
    author = author,
    authorSort = authorSort,
    narrator = narrator,
    seriesName = series,
    seriesSequence = sequence,
    description = null,
    genres = genres,
    year = year,
    durationSeconds = hours * 3600,
    addedAtMillis = 0L,
    coverUrl = null,
    positionSeconds = position,
    isFinished = isFinished
)

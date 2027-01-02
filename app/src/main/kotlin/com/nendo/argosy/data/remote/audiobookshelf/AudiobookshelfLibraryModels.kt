package com.nendo.argosy.data.remote.audiobookshelf

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class AudiobookshelfLibrariesDto(val libraries: List<AudiobookshelfLibraryDto>? = null)

@JsonClass(generateAdapter = true)
data class AudiobookshelfLibraryDto(
    val id: String? = null,
    val mediaType: String? = null,
    val settings: AudiobookshelfLibrarySettingsDto? = null
) {
    val isPodcasts: Boolean get() = mediaType == MEDIA_TYPE_PODCAST
}

@JsonClass(generateAdapter = true)
data class AudiobookshelfLibrarySettingsDto(val coverAspectRatio: Int? = null)

@JsonClass(generateAdapter = true)
data class AudiobookshelfItemPageDto(
    val total: Int? = null,
    val results: List<AudiobookshelfItemDto>? = null
)

@JsonClass(generateAdapter = true)
data class AudiobookshelfItemsInProgressDto(val libraryItems: List<AudiobookshelfItemDto>? = null)

@JsonClass(generateAdapter = true)
data class AudiobookshelfItemDto(
    val id: String? = null,
    val libraryId: String? = null,
    val mediaType: String? = null,
    val addedAt: Long? = null,
    val updatedAt: Long? = null,
    val media: AudiobookshelfMediaDto? = null
) {
    val isPodcast: Boolean get() = mediaType == MEDIA_TYPE_PODCAST
}

@JsonClass(generateAdapter = true)
data class AudiobookshelfMediaDto(
    val id: String? = null,
    val metadata: AudiobookshelfMetadataDto? = null,
    val duration: Double? = null,
    val size: Long? = null,
    val numTracks: Int? = null,
    val tracks: List<AudiobookshelfTrackDto>? = null,
    val chapters: List<AudiobookshelfChapterDto>? = null
)

@JsonClass(generateAdapter = true)
data class AudiobookshelfMetadataDto(
    val title: String? = null,
    val titleIgnorePrefix: String? = null,
    val subtitle: String? = null,
    val authorName: String? = null,
    val authorNameLF: String? = null,
    val narratorName: String? = null,
    val seriesName: String? = null,
    val series: List<AudiobookshelfSeriesDto>? = null,
    val description: String? = null,
    val genres: List<String?>? = null,
    val publishedYear: String? = null,
    val language: String? = null
)

@JsonClass(generateAdapter = true)
data class AudiobookshelfSeriesDto(val name: String? = null, val sequence: String? = null)

@JsonClass(generateAdapter = true)
data class AudiobookshelfTrackDto(
    val index: Int? = null,
    val ino: String? = null,
    val duration: Double? = null,
    val startOffset: Double? = null,
    val mimeType: String? = null,
    val contentUrl: String? = null,
    val metadata: AudiobookshelfFileDto? = null
)

@JsonClass(generateAdapter = true)
data class AudiobookshelfFileDto(val size: Long? = null)

@JsonClass(generateAdapter = true)
data class AudiobookshelfChapterDto(
    val start: Double? = null,
    val end: Double? = null,
    val title: String? = null
)

@JsonClass(generateAdapter = true)
data class AudiobookshelfMeDto(val mediaProgress: List<AudiobookshelfProgressDto>? = null)

@JsonClass(generateAdapter = true)
data class AudiobookshelfProgressDto(
    val libraryItemId: String? = null,
    val episodeId: String? = null,
    val duration: Double? = null,
    val currentTime: Double? = null,
    val isFinished: Boolean? = null,
    val hideFromContinueListening: Boolean? = null,
    val lastUpdate: Long? = null
)

/**
 * A change to one book's progress. A null field is left out, and the server keeps what it has for it.
 */
@JsonClass(generateAdapter = true)
data class AudiobookshelfProgressUpdate(
    val isFinished: Boolean,
    val lastUpdate: Long,
    val duration: Double? = null,
    val currentTime: Double? = null,
    val progress: Double? = null,
    val hideFromContinueListening: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class AudiobookshelfSessionsRequest(
    val sessions: List<AudiobookshelfSessionDto>,
    val deviceInfo: AudiobookshelfDeviceDto
)

@JsonClass(generateAdapter = true)
data class AudiobookshelfSessionDto(
    val id: String,
    val libraryId: String,
    val libraryItemId: String,
    val bookId: String?,
    val mediaMetadata: AudiobookshelfMetadataDto,
    val displayTitle: String,
    val displayAuthor: String?,
    val duration: Double,
    val timeListening: Double,
    val startTime: Double,
    val currentTime: Double,
    val startedAt: Long,
    val updatedAt: Long,
    val mediaType: String = MEDIA_TYPE_BOOK,
    val playMethod: Int = PLAY_METHOD_LOCAL,
    val mediaPlayer: String = CLIENT_NAME
)

@JsonClass(generateAdapter = true)
data class AudiobookshelfDeviceDto(
    val deviceId: String,
    val clientVersion: String,
    val manufacturer: String?,
    val model: String?,
    val sdkVersion: Int,
    val clientName: String = CLIENT_NAME
)

@JsonClass(generateAdapter = true)
data class AudiobookshelfSessionResultsDto(val results: List<AudiobookshelfSessionResultDto>? = null)

@JsonClass(generateAdapter = true)
data class AudiobookshelfSessionResultDto(val id: String? = null, val success: Boolean? = null)

private const val MEDIA_TYPE_BOOK = "book"
private const val MEDIA_TYPE_PODCAST = "podcast"
private const val PLAY_METHOD_LOCAL = 3
private const val CLIENT_NAME = "Argosy"

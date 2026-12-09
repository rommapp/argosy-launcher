package com.nendo.argosy.data.steam.cloud

data class SteamCloudFile(
    val filename: String,
    val pathPrefixIndex: Int,
    val live: Boolean,
    val timestampMillis: Long
)

data class SteamCloudListing(
    val changeNumber: Long,
    val pathPrefixes: List<String>,
    val files: List<SteamCloudFile>
)

data class SteamCloudDownload(
    val urlHost: String,
    val urlPath: String,
    val useHttps: Boolean,
    val headers: List<Pair<String, String>>,
    val fileSize: Int,
    val rawFileSize: Int,
    val encrypted: Boolean
) {
    val url: String
        get() = "${if (useHttps) "https" else "http"}://$urlHost$urlPath"

    val zippedTransfer: Boolean
        get() = fileSize != rawFileSize
}

data class SteamCloudEntry(
    val rpcFilename: String,
    val entryName: String,
    val timestampMillis: Long
)

enum class SteamCloudDownloadError {
    NO_URL,
    HTTP_STATUS,
    EMPTY_BODY,
    EMPTY_ARCHIVE,
    EXTRA_ARCHIVE_ENTRIES,
    SIZE_MISMATCH,
    TRANSFER
}

sealed interface SteamCloudArchiveResult {
    data class Archived(
        val changeNumber: Long,
        val fileCount: Int,
        val totalBytes: Long
    ) : SteamCloudArchiveResult

    data class NothingToBackUp(val changeNumber: Long) : SteamCloudArchiveResult
}

sealed interface SteamCloudChangeNumberResult {
    data class Current(val changeNumber: Long) : SteamCloudChangeNumberResult
}

sealed interface SteamCloudFailure : SteamCloudArchiveResult, SteamCloudChangeNumberResult {
    data object NotSignedIn : SteamCloudFailure
    data object NotConnected : SteamCloudFailure
    data class RpcFailed(val call: String) : SteamCloudFailure
    data class DownloadFailed(val cloudPath: String, val error: SteamCloudDownloadError) : SteamCloudFailure
    data class EncryptedFile(val cloudPath: String) : SteamCloudFailure
    data class WriteFailed(val message: String?) : SteamCloudFailure
}

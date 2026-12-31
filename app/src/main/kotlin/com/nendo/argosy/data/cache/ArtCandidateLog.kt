package com.nendo.argosy.data.cache

import com.nendo.argosy.util.Logger

private const val TAG = "ImageCacheManager"

internal fun logCandidateRejected(
    kind: String,
    idLabel: String,
    index: Int,
    total: Int,
    url: String,
    reason: String
) {
    Logger.warn(TAG, "$kind candidate ${index + 1}/$total rejected for $idLabel ($reason): $url")
}

internal fun logAllCandidatesRejected(kind: String, idLabel: String, request: ImageCacheRequest) {
    if (request.urls.isEmpty()) {
        Logger.warn(TAG, "No $kind url offered for $idLabel (${request.gameTitle})")
    } else {
        Logger.warn(
            TAG,
            "No $kind candidate loaded for $idLabel (${request.gameTitle}), " +
                "${request.urls.size} tried: ${request.urls.joinToString(", ")}"
        )
    }
}

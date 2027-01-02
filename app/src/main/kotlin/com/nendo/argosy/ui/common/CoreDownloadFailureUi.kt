package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.libretro.CoreDownloadFailure

@get:StringRes
val CoreDownloadFailure.reasonRes: Int
    get() = when (this) {
        CoreDownloadFailure.NotPublished -> R.string.settings_cores_failure_not_published
        CoreDownloadFailure.ServerError -> R.string.settings_cores_failure_server
        CoreDownloadFailure.Corrupted -> R.string.settings_cores_failure_damaged
        CoreDownloadFailure.TimedOut -> R.string.settings_cores_failure_timeout
        CoreDownloadFailure.Offline -> R.string.settings_cores_failure_offline
        is CoreDownloadFailure.Unknown -> R.string.settings_cores_failure_unknown
    }

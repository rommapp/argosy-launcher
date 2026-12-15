package com.nendo.argosy.data.sync.snapshot

import androidx.annotation.StringRes

interface SnapshotNoticeCopy {
    @get:StringRes val saveTooLargeTitle: Int
    @get:StringRes val saveTooLargeSubtitle: Int
}

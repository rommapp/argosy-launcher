package com.nendo.argosy.ui.common

import com.nendo.argosy.R
import com.nendo.argosy.data.sync.snapshot.SnapshotNoticeCopy
import javax.inject.Inject

class SnapshotNoticeCopyResources @Inject constructor() : SnapshotNoticeCopy {
    override val saveTooLargeTitle = R.string.sync_save_too_large_title
    override val saveTooLargeSubtitle = R.string.sync_save_too_large_subtitle
}

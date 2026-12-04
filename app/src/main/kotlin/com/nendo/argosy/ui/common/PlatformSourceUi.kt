package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.platform.LocalPlatformIds

@get:StringRes
val PlatformEntity.sourceLabelRes: Int?
    get() = when {
        LocalPlatformIds.isLocalRomPlatform(id) -> R.string.settings_emulators_platform_source_device
        id > 0 -> R.string.settings_emulators_platform_source_server
        else -> null
    }

/**
 * Where each of [this] rows comes from, keyed by platform id, for the rows whose slug another
 * listed row shares. A slug listed once needs no source and is absent.
 */
fun List<PlatformEntity>.sourceLabelsWhereShared(): Map<Long, Int> {
    val shared = groupingBy { it.slug }.eachCount().filterValues { it > 1 }.keys
    return filter { it.slug in shared }
        .mapNotNull { platform -> platform.sourceLabelRes?.let { platform.id to it } }
        .toMap()
}

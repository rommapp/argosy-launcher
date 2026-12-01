package com.nendo.argosy.core.notification

import androidx.annotation.StringRes

/**
 * The first two of [names] formatted by [twoRes] (two string args), and when more follow, by
 * [moreRes] (two string args, then the leftover count). One name stands alone; none gives null.
 */
fun truncatedNames(names: List<String>, @StringRes twoRes: Int, @StringRes moreRes: Int): NotificationText? =
    when (names.size) {
        0 -> null
        1 -> NotificationText.Raw(names[0])
        2 -> NotificationText.Res(twoRes, listOf(names[0], names[1]))
        else -> NotificationText.Res(moreRes, listOf(names[0], names[1], names.size - 2))
    }

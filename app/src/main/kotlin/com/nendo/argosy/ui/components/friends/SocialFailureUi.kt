package com.nendo.argosy.ui.components.friends

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.social.SocialFailure

@get:StringRes
val SocialFailure.messageRes: Int
    get() = when (this) {
        SocialFailure.TIMED_OUT -> R.string.social_error_timed_out
        SocialFailure.UNREACHABLE -> R.string.social_error_unreachable
    }

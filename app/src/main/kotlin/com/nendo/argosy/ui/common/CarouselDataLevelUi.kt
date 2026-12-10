package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.CarouselDataLevel

@get:StringRes
val CarouselDataLevel.labelRes: Int
    get() = when (this) {
        CarouselDataLevel.RATINGS -> R.string.ui_home_layout_carousel_data_ratings
        CarouselDataLevel.RATINGS_AND_PLAY -> R.string.ui_home_layout_carousel_data_ratings_and_play
    }

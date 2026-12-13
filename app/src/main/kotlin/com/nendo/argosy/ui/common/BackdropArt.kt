package com.nendo.argosy.ui.common

import com.nendo.argosy.data.model.ResolvedGameArt

/**
 * The art to fill a screen with for one game: [background] when it is on disk, else [cover] when
 * it is on disk, else whichever of the two exists.
 */
fun backdropArtPath(background: String?, cover: String?): String? = when {
    background?.startsWith("/") == true -> background
    cover?.startsWith("/") == true -> cover
    else -> background ?: cover
}

val ResolvedGameArt.backdropPath: String?
    get() = backdropArtPath(backgroundPath, coverPath)

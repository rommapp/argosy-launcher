package com.nendo.argosy.data.metadata

/**
 * Maps a Sigil title id on [platformSlug] to an IGDB game id, or null when it has no answer.
 * The metadata chain asks it for disc and modern platforms before falling back to a name search.
 */
interface TitleIdResolver {
    suspend fun resolve(platformSlug: String, titleId: String): Long?
}

object UnboundTitleIdResolver : TitleIdResolver {
    override suspend fun resolve(platformSlug: String, titleId: String): Long? = null
}

package com.nendo.argosy.data.model

enum class ArtProvider { ROMM, SCREENSCRAPER, LAUNCHBOX, IGDB, RETROACHIEVEMENTS, LIBRETRO_THUMBNAILS }

data class ServerArt(val url: String, val provider: ArtProvider)

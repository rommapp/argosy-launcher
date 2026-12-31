package com.nendo.argosy.data.model

/**
 * The kinds of picture a game keeps. [COLUMNS] is only ever one the player picked for the Columns
 * Home; it has no source of its own and offers the [BACKGROUND] candidates.
 */
enum class ArtSlot { COVER, BACKGROUND, LOGO, BOX_3D, BOX_SPINE, BOX_BACK, COLUMNS }

val ArtSlot.candidateSlot: ArtSlot get() = if (this == ArtSlot.COLUMNS) ArtSlot.BACKGROUND else this

const val TITLE_CARD_KEY = "titlecard"

fun isTitleCardPick(path: String): Boolean = path.substringBeforeLast('.').endsWith("_$TITLE_CARD_KEY")

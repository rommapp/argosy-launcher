package com.nendo.argosy.data.model

/**
 * Where a local game stands in the metadata chain, stored as [code] in `games.metadataState`.
 * A null column means the game is not a local game. [MANUAL] is never touched by the chain again.
 */
enum class LocalMetadataState(val code: Int) {
    PENDING(LocalMetadataCodes.PENDING),
    MATCHED_HASH(LocalMetadataCodes.MATCHED_HASH),
    MATCHED_TITLE_ID(LocalMetadataCodes.MATCHED_TITLE_ID),
    MATCHED_NAME(LocalMetadataCodes.MATCHED_NAME),
    MANUAL(LocalMetadataCodes.MANUAL),
    NO_MATCH(LocalMetadataCodes.NO_MATCH);

    companion object {
        val REFRESHABLE: List<LocalMetadataState> = listOf(PENDING, MATCHED_NAME, NO_MATCH)

        /**
         * The state stored as [code]; a code no entry carries reads as [PENDING].
         */
        fun fromCode(code: Int): LocalMetadataState = entries.firstOrNull { it.code == code } ?: PENDING
    }
}

object LocalMetadataCodes {
    const val PENDING = 0
    const val MATCHED_HASH = 1
    const val MATCHED_TITLE_ID = 2
    const val MATCHED_NAME = 3
    const val MANUAL = 4
    const val NO_MATCH = 5
}

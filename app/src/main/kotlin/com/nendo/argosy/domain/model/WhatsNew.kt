package com.nendo.argosy.domain.model

/**
 * The one What's New popup Home opens: the input tour, or the bullet entry of a release.
 */
sealed interface WhatsNew {
    data object InputTour : WhatsNew

    data class Release(val entry: ChangelogEntry) : WhatsNew

    companion object {
        /**
         * The popup to open now, never two at once. [entry] is the release entry already due on
         * this launch, [tourSeen] records a finished tour, and [setupPending] holds the tour back
         * until the setup wizard is done. An entry with required actions goes first; otherwise the
         * tour takes the release entry's place.
         */
        fun pick(entry: ChangelogEntry?, tourSeen: Boolean, setupPending: Boolean): WhatsNew? {
            val tourDue = !tourSeen && !setupPending
            return when {
                entry != null && entry.requiredActions.isNotEmpty() -> Release(entry)
                tourDue -> InputTour
                entry != null -> Release(entry)
                else -> null
            }
        }
    }
}

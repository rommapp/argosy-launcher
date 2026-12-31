package com.nendo.argosy.domain.model

/**
 * The one What's New popup Home opens: the input tour, the offer of the Classic style, or the
 * bullet entry of a release.
 */
sealed interface WhatsNew {
    data object InputTour : WhatsNew

    data object ClassicOffer : WhatsNew

    data class Release(val entry: ChangelogEntry) : WhatsNew

    companion object {
        /**
         * The popup to open now, never two at once. An [entry] with required actions goes first, then
         * a tour not yet seen, any other [entry], and a [classicDue] offer. [setupPending] holds back
         * the tour and the offer.
         */
        fun pick(
            entry: ChangelogEntry?,
            tourSeen: Boolean,
            setupPending: Boolean,
            classicDue: Boolean = false
        ): WhatsNew? {
            val tourDue = !tourSeen && !setupPending
            return when {
                entry != null && entry.requiredActions.isNotEmpty() -> Release(entry)
                tourDue -> InputTour
                entry != null -> Release(entry)
                classicDue && !setupPending -> ClassicOffer
                else -> null
            }
        }
    }
}

package com.nendo.argosy.hardware

/**
 * Which app is in front, from accessibility window-state events. An activity of another package,
 * as [isActivity] reports, marks that app as in front; one of [inputSurfaces] in [ownPackage]
 * clears it. System UI, another package's keyboard as [imePackage] names, and floating overlay
 * windows change nothing.
 */
class ForegroundAppTracker(
    private val ownPackage: String,
    private val inputSurfaces: Set<String>,
    private val imePackage: () -> String?,
    private val isActivity: (packageName: String, className: String?) -> Boolean
) {
    var foregroundPackage: String? = null
        private set

    var otherAppInFront: Boolean = false
        private set

    fun onWindowStateChanged(source: String, className: String?) {
        if (source == SYSTEM_UI_PACKAGE) return
        if (source != ownPackage) {
            if (source == imePackage()) return
            if (!isActivity(source, className)) return
            foregroundPackage = source
            otherAppInFront = true
        } else if (className in inputSurfaces) {
            otherAppInFront = false
        }
    }

    companion object {
        const val SYSTEM_UI_PACKAGE = "com.android.systemui"
    }
}

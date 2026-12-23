package com.nendo.argosy.debugtools

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nendo.argosy.util.PServerExecutor
import com.nendo.argosy.util.RootShell

/**
 * Debug-only seam that hides or restores the PServer root route until the process dies, logged
 * under `RootRouteHarness`.
 *
 * `am broadcast -n com.nendo.argosy.debug/com.nendo.argosy.debugtools.RootRouteHarnessReceiver
 * [--ez hidePserver <bool>]`
 */
class RootRouteHarnessReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.hasExtra(EXTRA_HIDE)) {
            PServerExecutor.hiddenForTesting = intent.getBooleanExtra(EXTRA_HIDE, false)
            RootShell.checkRoutes()
        }
        android.util.Log.i(
            TAG,
            "pserverHidden=${PServerExecutor.hiddenForTesting} rootAvailable=${RootShell.isAvailable}"
        )
    }

    private companion object {
        const val TAG = "RootRouteHarness"
        const val EXTRA_HIDE = "hidePserver"
    }
}

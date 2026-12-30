package com.nendo.argosy.data.update

import android.content.Context
import android.content.Intent
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SecondaryHomeComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject

/**
 * Brings Argosy back on screen after an update the player started from inside it. The request
 * survives the update as a file and expires. Every call does blocking file I/O.
 */
class UpdateReopen(private val marker: File, private val now: () -> Long, private val open: () -> Unit) {

    @Inject
    constructor(@ApplicationContext context: Context) : this(
        marker = File(context.filesDir, MARKER_NAME),
        now = System::currentTimeMillis,
        open = { openArgosy(context) }
    )

    fun request() {
        runCatching { marker.writeText(now().toString()) }
            .onFailure { Logger.warn(TAG, "Argosy will not reopen after the update: ${it.message}") }
    }

    fun cancel() {
        marker.delete()
    }

    fun openIfRequested() {
        val requestedAt = runCatching { marker.readText().toLong() }.getOrNull()
        marker.delete()
        if (requestedAt != null && now() - requestedAt in 0..EXPIRY_MS) open()
    }

    companion object {
        const val EXPIRY_MS = 5 * 60 * 1000L
        private const val TAG = "UpdateReopen"
        private const val MARKER_NAME = "update_reopen"

        private fun openArgosy(context: Context) {
            val intent = if (SecondaryHomeComponent.isDefaultHome(context)) {
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(context.packageName)
            } else {
                context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
            }
            runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { Logger.warn(TAG, "Argosy could not reopen after the update: ${it.message}") }
        }
    }
}

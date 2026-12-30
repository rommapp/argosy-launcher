package com.nendo.argosy.data.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SafeCoroutineScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Installs Argosy's own update through Android's install service, and opens the system installer
 * screen instead when the service refuses it.
 */
@Singleton
class SelfUpdateInstaller @Inject constructor(
    @ApplicationContext private val context: Context,
    private val session: UpdateSession,
    private val appInstaller: AppInstaller,
    private val reopen: UpdateReopen
) {
    private val scope = SafeCoroutineScope(Dispatchers.IO, TAG)
    private var running: Job? = null

    /**
     * Returns once Android has taken over: its confirmation or installer screen is open, or the
     * install has ended. Throws when no installer screen can be opened either.
     */
    suspend fun install(apk: File) {
        running?.cancelAndJoin()
        val handedOver = CompletableDeferred<Unit>()
        val job = scope.launch { follow(apk, handedOver) }
        running = job
        try {
            handedOver.await()
        } catch (e: CancellationException) {
            job.cancel()
            throw e
        }
    }

    private suspend fun follow(apk: File, handedOver: CompletableDeferred<Unit>) {
        try {
            try {
                reopen.request()
                session.install(apk).collect { status ->
                    answer(status, apk)
                    handedOver.complete(Unit)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.error(TAG, "The install service could not take the update", e)
                openInstallerScreen(apk)
            }
            handedOver.complete(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!handedOver.completeExceptionally(e)) Logger.error(TAG, "No installer screen could be opened", e)
        }
    }

    private suspend fun answer(status: InstallStatus, apk: File) {
        when (status.code) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmation = status.confirmation ?: return openInstallerScreen(apk)
                withContext(Dispatchers.Main) {
                    context.startActivity(confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            PackageInstaller.STATUS_SUCCESS -> Logger.info(TAG, "Update installed")
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                Logger.info(TAG, "Update cancelled: ${status.message}")
                reopen.cancel()
            }
            else -> {
                Logger.warn(TAG, "Update refused with status ${status.code}: ${status.message}")
                openInstallerScreen(apk)
            }
        }
    }

    private suspend fun openInstallerScreen(apk: File) {
        reopen.cancel()
        withContext(Dispatchers.Main) { appInstaller.installApk(context, apk) }
    }

    private companion object {
        const val TAG = "SelfUpdateInstaller"
    }
}

package com.nendo.argosy.data.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.nendo.argosy.data.preferences.SessionStateStore
import com.nendo.argosy.util.SecondaryHomeComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import javax.inject.Inject

/**
 * One answer from Android's install service. [code] is a `PackageInstaller.STATUS_*` value, and
 * [confirmation] is the screen to open when the player has to agree first.
 */
data class InstallStatus(val code: Int, val message: String?, val confirmation: Intent?)

class UpdateSession @Inject constructor(@ApplicationContext private val context: Context) {

    /**
     * Installs [apk] over this app, replacing a session left from an earlier try, and emits each
     * answer until the last one. Cancelling the collection drops the session.
     */
    fun install(apk: File): Flow<InstallStatus> = callbackFlow {
        val installer = context.packageManager.packageInstaller
        installer.mySessions.forEach { installer.abandonQuietly(it.sessionId) }
        val sessionId = installer.createSession(paramsFor(apk))
        val action = "${context.packageName}.UPDATE_SESSION_$sessionId"
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val status = intent.toInstallStatus()
                trySend(status)
                if (status.code != PackageInstaller.STATUS_PENDING_USER_ACTION) close()
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        try {
            installer.openSession(sessionId).use { session ->
                session.write(apk)
                session.commit(statusSender(sessionId, action))
            }
        } catch (e: Exception) {
            close(e)
        }
        awaitClose {
            context.unregisterReceiver(receiver)
            installer.abandonQuietly(sessionId)
        }
    }.flowOn(Dispatchers.IO)

    private fun skipsConfirmation(): Boolean = UpdatePromptRules.canSkipConfirmation(
        isHomeApp = SecondaryHomeComponent.isDefaultHome(context),
        isInFront = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),
        isGameRunning = SessionStateStore(context).hasActiveSession()
    )

    private fun paramsFor(apk: File): PackageInstaller.SessionParams =
        PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(
                    if (skipsConfirmation()) PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED
                    else PackageInstaller.SessionParams.USER_ACTION_REQUIRED
                )
            }
        }

    private fun PackageInstaller.Session.write(apk: File) {
        openWrite(APK_ENTRY, 0, apk.length()).use { output ->
            apk.inputStream().use { it.copyTo(output) }
            fsync(output)
        }
    }

    private fun statusSender(sessionId: Int, action: String): IntentSender {
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(
            context,
            sessionId,
            Intent(action).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or mutable
        ).intentSender
    }

    private fun Intent.toInstallStatus() = InstallStatus(
        code = getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE),
        message = getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE),
        confirmation = IntentCompat.getParcelableExtra(this, Intent.EXTRA_INTENT, Intent::class.java)
    )

    private fun PackageInstaller.abandonQuietly(sessionId: Int) {
        runCatching { abandonSession(sessionId) }
    }

    private companion object {
        const val APK_ENTRY = "argosy.apk"
    }
}

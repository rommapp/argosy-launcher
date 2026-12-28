package com.nendo.argosy.debugtools

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nendo.argosy.data.preferences.SessionStateStore
import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.util.RootCommandRunner
import com.nendo.argosy.util.RootShell
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Debug-only milestone harness with a made-up Social account and no server,
 * `am broadcast -n <pkg>/.debugtools.MilestoneHarnessReceiver --es op <op>`.
 * Ops: `start` signs the made-up player in and connects, with `state` `some`, `all`, `new` or
 * `none`, as another account when `user` names one; `offline` and `online` drop and restore the connection; `fill` changes `state`;
 * `reach` reaches the next step of the comma-separated `keys` and pushes it, `miss` does so without
 * a push; `without` answers like a server that has no milestones; `post` turns a post into a
 * milestone post; `refuse` leaves pin changes unanswered until sent again with `state` `done`;
 * `root` makes the app believe it has root, with every command failing, until sent again with
 * `state` `done`; `screens` turns dual-screen mode on for the next start, or off with `state`
 * `done`; `end` signs the player out.
 */
class MilestoneHarnessReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface MilestoneHarnessEntryPoint {
        fun socialService(): ArgosSocialService
        fun dataStore(): DataStore<Preferences>
    }

    override fun onReceive(context: Context, intent: Intent) {
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            MilestoneHarnessEntryPoint::class.java
        )
        val fake = server ?: FakeSocialServer(entryPoint.socialService()).also { server = it }
        val state = intent.getStringExtra("state") ?: "some"
        val keys = intent.getStringExtra("keys").orEmpty().split(',').filter { it.isNotBlank() }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (val op = intent.getStringExtra("op")) {
                    "start", "without" -> {
                        fake.knowsMilestones = op == "start"
                        fake.fill(state)
                        signIn(entryPoint.dataStore(), intent.getStringExtra("user") ?: FakeSocialServer.OWN_ID)
                        fake.disconnect()
                        fake.connect()
                    }
                    "offline" -> fake.disconnect()
                    "online" -> fake.connect()
                    "fill" -> fake.fill(state)
                    "reach", "miss" -> fake.reach(keys, isPushed = op == "reach")
                    "post" -> fake.changePost()
                    "refuse" -> fake.refusePins(state != "done")
                    "root" -> RootShell.adopt(PretendRoot.takeIf { state != "done" }, appData = null)
                    "screens" -> {
                        entryPoint.dataStore().edit { prefs -> prefs[booleanPreferencesKey("dual_screen_enabled")] = state != "done" }
                        SessionStateStore(context).setDualScreenEnabled(state != "done")
                    }
                    "end" -> {
                        fake.disconnect()
                        entryPoint.dataStore().edit { prefs -> ACCOUNT_KEYS.forEach { prefs.remove(stringPreferencesKey(it)) } }
                    }
                    else -> Log.w("MilestoneHarness", "unknown op $op")
                }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun signIn(dataStore: DataStore<Preferences>, userId: String) {
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("social_user_id")] = userId
            prefs[stringPreferencesKey("social_username")] = FakeSocialServer.OWN_NAME
            prefs[stringPreferencesKey("social_display_name")] = "Marlow"
        }
    }

    private object PretendRoot : RootCommandRunner {
        override val isInstalled = true
        override val isGranted = true
        override fun requestGrant(): Boolean = true
        override fun execute(command: String): Result<String> = Result.failure(IllegalStateException("No root here"))
        override fun runScript(script: String): RootShell.Result? = null
    }

    private companion object {
        val ACCOUNT_KEYS = listOf("social_user_id", "social_username", "social_display_name")
        var server: FakeSocialServer? = null
    }
}

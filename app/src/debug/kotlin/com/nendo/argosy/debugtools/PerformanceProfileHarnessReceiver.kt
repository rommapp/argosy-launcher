package com.nendo.argosy.debugtools

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.data.model.ProfileTier
import com.nendo.argosy.data.preferences.PerformancePreferencesRepository
import com.nendo.argosy.data.repository.PerformanceProfileRepository
import com.nendo.argosy.hardware.PerformanceProfileSession
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Debug-only seam for performance profiles before their UI exists, logged under `ProfileHarness`.
 *
 * `am broadcast -n com.nendo.argosy.debug/com.nendo.argosy.debugtools.PerformanceProfileHarnessReceiver`
 * with `--es op tuning --ez on <bool>`, `--es op save --es id <id> --es cpu <kHz,...> --ei gpu <Hz>
 * [--es mode <MODE>] [--ei fan <value>] [--ei duty <value>]`, `--es op assign --es tier <token>
 * --es key <scope> [--es id <id>]` (no id unassigns), or `--es op state`.
 */
class PerformanceProfileHarnessReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface HarnessEntryPoint {
        fun profiles(): PerformanceProfileRepository
        fun preferences(): PerformancePreferencesRepository
        fun session(): PerformanceProfileSession
    }

    override fun onReceive(context: Context, intent: Intent) {
        val op = intent.getStringExtra("op") ?: return
        val deps = EntryPointAccessors.fromApplication(context.applicationContext, HarnessEntryPoint::class.java)
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (op) {
                    "tuning" -> deps.preferences().setPerformanceTuning(intent.getBooleanExtra("on", false))
                    "save" -> deps.profiles().saveProfile(profileFrom(intent) ?: return@launch)
                    "assign" -> {
                        val tier = ProfileTier.entries.firstOrNull { it.token == intent.getStringExtra("tier") }
                            ?: return@launch
                        deps.profiles().assign(tier, intent.getStringExtra("key").orEmpty(), intent.getStringExtra("id"))
                    }
                    "state" -> Unit
                    else -> Log.w(TAG, "unknown op $op")
                }
                Log.i(
                    TAG,
                    "op=$op tuning=${deps.preferences().performanceTuning.first()} " +
                        "restore=${deps.preferences().getTuningRestorePoint()} active=${deps.session().active.value} " +
                        "profiles=${deps.profiles().profiles.first().map { it.id }}"
                )
            } finally {
                pending.finish()
            }
        }
    }

    private fun profileFrom(intent: Intent): PerformanceProfile? {
        val id = intent.getStringExtra("id") ?: return null
        val cpu = intent.getStringExtra("cpu")?.split(',')?.mapNotNull { it.trim().toIntOrNull() } ?: return null
        return PerformanceProfile(
            id = id,
            name = id,
            board = Build.BOARD,
            deviceModel = Build.MODEL,
            cpuMaxKhz = cpu,
            gpuMaxHz = intent.getIntExtra("gpu", 0),
            performanceMode = intent.getStringExtra("mode"),
            fanMode = intent.getIntExtra("fan", -1).takeIf { it >= 0 },
            fanDuty = intent.getIntExtra("duty", -1).takeIf { it >= 0 }
        )
    }

    private companion object {
        const val TAG = "ProfileHarness"
    }
}

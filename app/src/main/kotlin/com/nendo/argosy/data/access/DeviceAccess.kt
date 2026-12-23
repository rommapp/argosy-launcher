package com.nendo.argosy.data.access

import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.nendo.argosy.data.model.AccessLevel
import com.nendo.argosy.data.model.DeviceAccessState
import com.nendo.argosy.data.storage.AndroidDataAccessor
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.RootShell
import com.nendo.argosy.util.SecondaryHomeComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the device lets Argosy do and whether Argosy is the home app. Checked at launch, whenever a
 * root route comes or goes, and each time Argosy returns to the screen.
 */
@Singleton
class DeviceAccess @Inject constructor(
    @ApplicationContext private val context: Context,
    private val androidData: AndroidDataAccessor
) {
    private val checking = Mutex()
    private val _state = MutableStateFlow(DeviceAccessState())
    val state: StateFlow<DeviceAccessState> = _state.asStateFlow()

    /**
     * Must be called on the main thread.
     */
    fun start(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) { RootShell.routes.collect { check() } }
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) {
                scope.launch(Dispatchers.IO) {
                    RootShell.checkRoutes()
                    check()
                }
            }
        })
    }

    private suspend fun check() = checking.withLock {
        val next = DeviceAccessState(
            level = accessLevelOf(RootShell.isAvailable) { androidData.isAltAccessSupported() },
            isHomeApp = SecondaryHomeComponent.isDefaultHome(context)
        )
        if (next != _state.value) Logger.info(TAG, "access=${next.level} homeApp=${next.isHomeApp}")
        _state.value = next
    }

    private companion object {
        const val TAG = "DeviceAccess"
    }
}

internal fun accessLevelOf(hasRoot: Boolean, reachesAppData: () -> Boolean): AccessLevel = when {
    hasRoot -> AccessLevel.ROOT
    reachesAppData() -> AccessLevel.APP_DATA
    else -> AccessLevel.STANDARD
}

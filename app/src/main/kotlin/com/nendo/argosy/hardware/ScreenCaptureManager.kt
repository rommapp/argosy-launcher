package com.nendo.argosy.hardware

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import com.nendo.argosy.util.RootShell
import com.nendo.argosy.util.SafeCoroutineScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Starts and stops reading the screen's colors for the LEDs, through root where the device has it
 * and through Android's screen recording everywhere else.
 */
@Singleton
class ScreenCaptureManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val rootScreenColors: RootScreenColors
) {
    private val scope = SafeCoroutineScope(Dispatchers.Default, TAG)

    private val _isCapturing = MutableStateFlow(false)
    val isCapturing: StateFlow<Boolean> = _isCapturing.asStateFlow()

    private val _hasPermission = MutableStateFlow(usesRoot)
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    val usesRoot: Boolean get() = RootScreenColors.isSupported && !rootScreenColors.isUnusable.value

    private var pendingResultCode: Int? = null
    private var pendingData: Intent? = null
    private var isRecording = false

    init {
        scope.launch { RootShell.routes.collect { refreshPermission() } }
        scope.launch { rootScreenColors.isUnusable.filter { it }.collect { onRootUnusable() } }
    }

    fun requestPermission(activity: Activity, launcher: ActivityResultLauncher<Intent>) {
        val projectionManager = activity.getSystemService(MediaProjectionManager::class.java)
        launcher.launch(projectionManager.createScreenCaptureIntent())
    }

    fun onPermissionResult(resultCode: Int, data: Intent?) {
        if (resultCode == Activity.RESULT_OK && data != null) {
            pendingResultCode = resultCode
            pendingData = data
            Log.i(TAG, "Screen capture permission granted")
        } else {
            Log.w(TAG, "Screen capture permission denied")
        }
        refreshPermission()
    }

    @Synchronized
    fun startCapture() {
        val resultCode = pendingResultCode
        val data = pendingData

        if (usesRoot) {
            rootScreenColors.start()
            _isCapturing.value = true
            Log.i(TAG, "Screen colors come through root")
        } else if (resultCode != null && data != null) {
            ScreenCaptureService.start(context, resultCode, data)
            isRecording = true
            _isCapturing.value = true
            Log.i(TAG, "Screen capture started")
        } else {
            Log.w(TAG, "Cannot start capture: no permission data available")
        }
    }

    @Synchronized
    fun stopCapture() {
        rootScreenColors.stop()
        if (isRecording) {
            ScreenCaptureService.stop(context)
            isRecording = false
        }
        if (_isCapturing.value) {
            _isCapturing.value = false
            Log.i(TAG, "Screen capture stopped")
        }
    }

    @Synchronized
    private fun onRootUnusable() {
        refreshPermission()
        if (!isRecording) stopCapture()
    }

    private fun refreshPermission() {
        _hasPermission.value = usesRoot || pendingData != null
    }

    companion object {
        private const val TAG = "ScreenCaptureManager"
    }
}

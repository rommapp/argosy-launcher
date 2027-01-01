package com.nendo.argosy.hardware

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.os.Build
import android.os.Looper
import android.os.Process
import android.system.Os
import androidx.annotation.RequiresApi
import kotlin.system.exitProcess

/**
 * Entry point of a one-shot root process, run through `app_process` with Argosy's APK on the class
 * path. Connects or disconnects a paired Bluetooth device as Android's shell user, which holds the
 * permissions for it. Arguments are [CONNECT] or [DISCONNECT] and the device's address. Exits 0 when
 * Android accepted the request, and prints why it didn't.
 */
object BluetoothLinkMain {

    const val CONNECT = "connect"
    const val DISCONNECT = "disconnect"

    private const val SUCCESS = 0

    @JvmStatic
    fun main(args: Array<String>) {
        val accepted = runCatching {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && link(connects = args[0] == CONNECT, address = args[1])
        }.onFailure { println(it.cause ?: it) }.getOrDefault(false)
        exitProcess(if (accepted) 0 else 1)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    @SuppressLint("PrivateApi", "MissingPermission")
    @Suppress("DEPRECATION")
    private fun link(connects: Boolean, address: String): Boolean {
        if (Process.myUid() == Process.ROOT_UID) becomeShell()
        Looper.prepareMainLooper()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Class.forName("android.app.ActivityThread").getMethod("initializeMainlineModules").invoke(null)
        }
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return false
        val device = adapter.getRemoteDevice(address)
        val answer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            BluetoothDevice::class.java.getMethod(if (connects) CONNECT else DISCONNECT).invoke(device)
        } else {
            val name = if (connects) "connectAllEnabledProfiles" else "disconnectAllEnabledProfiles"
            BluetoothAdapter::class.java.getMethod(name, BluetoothDevice::class.java).invoke(adapter, device)
        }
        println("answer $answer")
        return answer == true || answer == SUCCESS
    }

    private fun becomeShell() {
        Os.setgid(Process.SHELL_UID)
        Os.setuid(Process.SHELL_UID)
    }
}

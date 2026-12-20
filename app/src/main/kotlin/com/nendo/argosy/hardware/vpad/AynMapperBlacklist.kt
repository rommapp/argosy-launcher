package com.nendo.argosy.hardware.vpad

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.Parcel
import com.nendo.argosy.util.Logger
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Transaction codes of the blacklist calls in one `com.odin.mapping` build: [set] takes
 * `(int op, String name)` with op 1 to add and 0 to remove; [list] returns the names.
 */
data class MapperTransactions(val list: Int, val set: Int)

/**
 * The pad names AYN's `com.odin.mapping` never clones, set through its exported `IServerApi`
 * binder with codes pinned per decompiled build. An unlisted build gets no binder call. Blocking;
 * call it off the main thread.
 */
object AynMapperBlacklist {
    const val PACKAGE = "com.odin.mapping"
    private const val ACTION = "com.ro.mapping.action.MAPPING_SERVICE"
    private const val DESCRIPTOR = "com.ro.mapping.sdk.IServerApi"
    private val TRANSACTIONS_BY_BUILD = mapOf(
        "3.0(20251231_115513)" to MapperTransactions(list = 35, set = 36),
        "3.0(20260429_153600)" to MapperTransactions(list = 37, set = 38)
    )
    private const val OP_ADD = 1
    private const val OP_REMOVE = 0
    private const val BIND_TIMEOUT_MS = 3_000L
    private const val TAG = "AynMapperBlacklist"

    fun isPresent(context: Context): Boolean =
        runCatching { context.packageManager.getPackageInfo(PACKAGE, 0) }.isSuccess

    /**
     * The pinned codes for the installed mapper build, or null when no mapper is installed or its
     * build was never decompiled.
     */
    fun transactions(context: Context): MapperTransactions? {
        val build = runCatching { context.packageManager.getPackageInfo(PACKAGE, 0).versionName }.getOrNull()
        return TRANSACTIONS_BY_BUILD[build]
    }

    fun add(context: Context, names: Collection<String>): Boolean = withBinder(context) { binder, codes ->
        names.all { set(binder, codes, OP_ADD, it) }
    } == true

    fun remove(context: Context, names: Collection<String>): Boolean = withBinder(context) { binder, codes ->
        names.all { set(binder, codes, OP_REMOVE, it) }
    } == true

    fun list(context: Context): List<String>? = withBinder(context) { binder, codes ->
        transact(binder, codes.list, {}) { it.createStringArrayList().orEmpty() }
    }

    private fun set(binder: IBinder, codes: MapperTransactions, op: Int, name: String): Boolean =
        transact(binder, codes.set, { it.writeInt(op); it.writeString(name) }) { true } == true

    private fun <T> transact(binder: IBinder, code: Int, write: (Parcel) -> Unit, read: (Parcel) -> T): T? {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(DESCRIPTOR)
            write(data)
            binder.transact(code, data, reply, 0)
            reply.readException()
            read(reply)
        } catch (e: Exception) {
            Logger.warn(TAG, "transaction $code failed: ${e.message}")
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun <T> withBinder(caller: Context, block: (IBinder, MapperTransactions) -> T): T? {
        val context = caller.applicationContext
        val codes = transactions(context) ?: run {
            Logger.warn(TAG, "mapper build not pinned, no binder call")
            return null
        }
        val latch = CountDownLatch(1)
        var service: IBinder? = null
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                service = binder
                latch.countDown()
            }

            override fun onServiceDisconnected(name: ComponentName?) = Unit
        }
        val intent = Intent(ACTION).setPackage(PACKAGE)
        val bound = runCatching { context.bindService(intent, connection, Context.BIND_AUTO_CREATE) }.getOrDefault(false)
        if (!bound) {
            Logger.warn(TAG, "bind refused")
            return null
        }
        return try {
            latch.await(BIND_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            service?.let { block(it, codes) }
        } finally {
            runCatching { context.unbindService(connection) }
        }
    }
}

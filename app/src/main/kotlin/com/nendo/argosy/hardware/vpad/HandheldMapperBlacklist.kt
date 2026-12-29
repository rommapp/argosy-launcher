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
 * Transaction codes of the blacklist calls in one mapper build: [set] takes
 * `(int op, String name)` with op 1 to add and 0 to remove; [list] returns the names.
 */
data class MapperTransactions(val list: Int, val set: Int)

/**
 * The pad names a handheld vendor's mapper never clones, set through its exported `IServerApi`
 * binder with codes pinned per decompiled build: AYN's `com.odin.mapping` and Retroid's
 * `com.rp.mapping` share the SDK. An unlisted build gets no binder call. Blocking; call it off
 * the main thread.
 */
object HandheldMapperBlacklist {
    private const val AYN_PACKAGE = "com.odin.mapping"
    private const val RETROID_PACKAGE = "com.rp.mapping"
    private val PACKAGES = listOf(AYN_PACKAGE, RETROID_PACKAGE)
    private const val ACTION = "com.ro.mapping.action.MAPPING_SERVICE"
    private const val DESCRIPTOR = "com.ro.mapping.sdk.IServerApi"
    private val TRANSACTIONS_BY_BUILD = mapOf(
        (AYN_PACKAGE to "3.0(20251231_115513)") to MapperTransactions(list = 35, set = 36),
        (AYN_PACKAGE to "3.0(20260429_153600)") to MapperTransactions(list = 37, set = 38),
        (RETROID_PACKAGE to "3.0(20260615_164638)") to MapperTransactions(list = 37, set = 38)
    )
    private const val OP_ADD = 1
    private const val OP_REMOVE = 0
    private const val BIND_TIMEOUT_MS = 3_000L
    private const val TAG = "HandheldMapperBlacklist"

    fun isPresent(context: Context): Boolean = installedPackage(context) != null

    /**
     * The pinned codes for the installed mapper build, or null when no mapper is installed or its
     * build was never decompiled.
     */
    fun transactions(context: Context): MapperTransactions? {
        val pkg = installedPackage(context) ?: return null
        return TRANSACTIONS_BY_BUILD[pkg to versionOf(context, pkg)]
    }

    private fun versionOf(context: Context, pkg: String): String? =
        runCatching { context.packageManager.getPackageInfo(pkg, 0).versionName }.getOrNull()

    /**
     * The installed mapper's skip list, usable only on a build whose calls are pinned.
     */
    fun names(context: Context): MapperNames = object : MapperNames {
        override val build: String? by lazy {
            transactions(context)?.let { installedPackage(context) }?.let { "$it ${versionOf(context, it)}" }
        }

        override fun list(): List<String>? = list(context)
        override fun add(name: String): Boolean = add(context, listOf(name))
        override fun remove(name: String): Boolean = remove(context, listOf(name))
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

    private fun installedPackage(context: Context): String? =
        PACKAGES.firstOrNull { runCatching { context.packageManager.getPackageInfo(it, 0) }.isSuccess }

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
        val pkg = installedPackage(context) ?: return null
        val codes = transactions(context) ?: run {
            Logger.warn(TAG, "mapper build not pinned, no binder call | package=$pkg")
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
        val intent = Intent(ACTION).setPackage(pkg)
        val bound = runCatching { context.bindService(intent, connection, Context.BIND_AUTO_CREATE) }.getOrDefault(false)
        if (!bound) {
            Logger.warn(TAG, "bind refused | package=$pkg")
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

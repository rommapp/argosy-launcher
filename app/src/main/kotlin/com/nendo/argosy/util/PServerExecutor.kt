package com.nendo.argosy.util

import android.os.IBinder
import android.os.Parcel
import java.nio.charset.Charset

object PServerExecutor {

    private const val TAG = "PServerExecutor"
    private const val USER_ID_COMMAND = "id -u"
    private const val ROOT_USER_ID = 0

    private val binder: IBinder? by lazy {
        runCatching {
            val serviceManager = Class.forName("android.os.ServiceManager")
            val getService = serviceManager.getDeclaredMethod("getService", String::class.java)
            getService.invoke(serviceManager, "PServerBinder") as IBinder
        }.getOrNull()
    }

    /**
     * Debug builds set this to make [isAvailable] report no PServer while [execute] still reaches
     * it, so a rooted handheld can exercise the paths a device without root takes.
     */
    @Volatile
    var hiddenForTesting: Boolean = false

    @Volatile
    private var refusesRoot: Boolean = false

    val isAvailable: Boolean
        get() = binder != null && !refusesRoot && !hiddenForTesting

    /**
     * Runs a command to see whether the service really answers as root, which decides
     * [isAvailable]. Blocks on the service.
     */
    fun checkRoot() {
        if (binder == null) return
        val answer = execute(USER_ID_COMMAND).recoverCatching { execute(USER_ID_COMMAND).getOrThrow() }
        val refused = provesNoRoot(answer)
        if (refused != refusesRoot) Logger.info(TAG, "PServer refusesRoot=$refused answer=$answer")
        refusesRoot = refused
    }

    internal fun provesNoRoot(answer: Result<String?>): Boolean = answer.fold(
        onSuccess = { userId -> userId?.trim()?.toIntOrNull()?.let { it != ROOT_USER_ID } ?: false },
        onFailure = { true }
    )

    fun execute(cmd: String): Result<String?> {
        val b = binder ?: return Result.failure(IllegalStateException("PServerBinder not available"))

        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeStringArray(arrayOf(cmd, "1"))
            val transacted = b.transact(0, data, reply, 0)
            if (!transacted) {
                return Result.failure(IllegalStateException("PServerBinder rejected transaction"))
            }
            val result = reply.createByteArray()?.toString(Charset.defaultCharset())?.trim()
            Result.success(if (result == "null") null else result)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    fun getSystemSetting(key: String, default: Int): Int {
        return execute("settings get system $key")
            .mapCatching { it?.toIntOrNull() ?: default }
            .getOrDefault(default)
    }

    fun setSystemSetting(key: String, value: Int): Boolean {
        return execute("settings put system $key $value").isSuccess
    }

    fun setSystemSetting(key: String, value: String): Boolean {
        return execute("settings put system $key '$value'").isSuccess
    }

    fun getSystemSettingFloat(key: String, default: Float): Float {
        return execute("settings get system $key")
            .mapCatching { it?.toFloatOrNull() ?: default }
            .getOrDefault(default)
    }

    fun setSystemSettingFloat(key: String, value: Float): Boolean {
        return execute("settings put system $key $value").isSuccess
    }
}
